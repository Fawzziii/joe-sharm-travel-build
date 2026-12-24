package com.joesharm.travel;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One local alarm per upcoming booking, fired twenty hours before the trip. Nothing here touches the
 * network: the alarm is set on the phone and the receiver posts an ordinary notification, so a guest
 * with no signal still gets the reminder.
 *
 * The alarm has to outlive more than the app process. Every armed alarm is written down as a small
 * record, and ReminderBoot re-arms them after the phone restarts, because the system drops every
 * alarm on a reboot and a reminder that only works until the next restart is not a reminder.
 */
public class Reminder extends BroadcastReceiver {
    static final String PREF = "reminders";
    static final String CHANNEL = "jst_booking_v2";
    /** Twenty hours before departure: the day before, early enough to still change plans. */
    static final long LEAD = 20L * 3600L * 1000L;
    /** A booking made inside that window still gets one, this far ahead, instead of none at all. */
    static final long SOON = 2L * 60L * 1000L;
    /** Inside the last quarter hour there is nothing left to act on, so no reminder is set at all. */
    static final long FLOOR = 15L * 60L * 1000L;
    /** Fields of one stored record, in order: fire, start, title, body, booking id. */
    private static final String SEP = "\u0001";

    @Override public void onReceive(Context c, Intent i) {
        try {
            String title = i.getStringExtra("title");
            String body = i.getStringExtra("body");
            if (title == null || title.isEmpty()) return;
            String code = i.getStringExtra("code") == null ? "" : i.getStringExtra("code");
            String bk = i.getStringExtra("bk");
            int id = 4400 + Math.abs(code.hashCode() % 500);
            Bundle extras = null;
            if (bk != null && !bk.isEmpty()) {
                extras = new Bundle();
                extras.putString("jst_bk", bk);
            }
            Notif.post(c, title, body == null ? "" : body, id, CHANNEL, extras);
            // The alarm has fired, so its record goes: a later sync must not think it is still coming.
            if (!code.isEmpty()) c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().remove(code).apply();
        } catch (Exception e) { android.util.Log.w("JSReminder", "reminder notification could not be posted", e); }
    }

    static long at(String when) {
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(when).getTime();
        } catch (Exception e) { return 0; }
    }

    /** The departure moment: the start time when the booking carries one, the date otherwise. */
    static long startOf(Store.Booking k) {
        long s = at(k.startAt);
        if (s <= 0) s = at(k.date);
        return s;
    }

    /** "Tiran Island boat trip · 2026-12-26 08:30 · ABC123", and the pickup point on its own line. */
    /** The language the reminder is written in: set by sync() from the saved app language. */
    static String lang = "en";

    static String bodyOf(Store.Booking k, String pickupLabel) {
        // The guest reads a local date, never the stored ISO string. Muse, 2026-12-24.
        String body = k.title + "  \u00b7  " + Dates.fmt(k.date, lang) + "  \u00b7  " + k.code;
        if (k.pickup != null && !k.pickup.trim().isEmpty()) {
            String label = pickupLabel == null || pickupLabel.isEmpty() ? "Pickup" : pickupLabel;
            body = body + "\n" + label + ": " + k.pickup.trim();
        }
        return body;
    }

    private static int req(String code) { return Math.abs(code.hashCode()); }

    private static String record(long fire, long start, String title, String body, String bk) {
        return fire + SEP + start + SEP + title + SEP + body + SEP + (bk == null ? "" : bk);
    }

    /** Arms one alarm, exact when the phone allows it, so Doze cannot hold it back for hours. */
    private static void arm(Context c, String code, long fire, String record) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(c, Reminder.class);
        String[] p = record.split(SEP, -1);
        if (p.length >= 5) {
            i.putExtra("title", p[2]);
            i.putExtra("body", p[3]);
            i.putExtra("bk", p[4]);
        }
        i.putExtra("code", code);
        PendingIntent pi = PendingIntent.getBroadcast(c, req(code), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        // Exact when the phone allows it without asking for a permission, and the inexact alarm
        // otherwise: setExactAndAllowWhileIdle on Android 12+ throws unless the app may schedule
        // exact alarms, and USE_EXACT_ALARM is reserved for alarm and calendar apps. A reminder that
        // lands within a few minutes of the hour it promised is worth more than a crash.
        boolean exact = true;
        if (Build.VERSION.SDK_INT >= 31) {
            try { exact = am.canScheduleExactAlarms(); } catch (Throwable t) { exact = false; }
        }
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fire, pi);
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fire, pi);
    }

    /**
     * Sets one alarm per live booking, twenty hours before its start. A booking whose reminder time
     * already passed while it was still ahead of us gets one two minutes from now instead of none,
     * but never later than fifteen minutes before the trip; closer than that, no alarm is set.
     * The time it was set for is stored, not a yes/no flag, so a booking that moves to another date
     * gets its reminder moved with it.
     */
    static void sync(Context c, List<Store.Booking> bookings, String title, String pickupLabel) {
        try {
            if (bookings == null) return;
            SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            try { lang = c.getSharedPreferences("jst", Context.MODE_PRIVATE).getString("lang", "en"); } catch (Exception ignore) { }
            long now = System.currentTimeMillis();
            String head = title == null || title.isEmpty() ? "Your trip is tomorrow" : title;
            for (Store.Booking k : bookings) {
                if (k.code == null || k.code.isEmpty()) continue;
                if (k.cancelled()) { cancel(c, sp, k.code); continue; }
                long start = startOf(k);
                if (start - now <= FLOOR) continue;       // too close to departure to be any use
                long fire = start - LEAD;
                // Late booking: two minutes from now, but never inside the last quarter hour before
                // the trip, where the reminder would land after the departure it is meant to precede.
                if (fire <= now + 60000L) fire = Math.min(now + SOON, start - FLOOR);
                String want = record(fire, start, head, bodyOf(k, pickupLabel), k.id);
                if (want.equals(sp.getString(k.code, ""))) continue;   // same alarm, already set
                arm(c, k.code, fire, want);
                sp.edit().putString(k.code, want).apply();
            }
        } catch (Exception e) { android.util.Log.w("JSReminder", "reminder state could not be saved", e); }
    }

    /** After a restart the alarms are gone but the records are not: arm every one that is still ahead. */
    static void rearm(Context c) {
        try {
            SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            for (java.util.Map.Entry<String, ?> e : new ArrayList<java.util.Map.Entry<String, ?>>(sp.getAll().entrySet())) {
                Object v = e.getValue();
                if (!(v instanceof String)) continue;
                String[] p = ((String) v).split(SEP, -1);
                if (p.length < 5) continue;
                long fire, start;
                try { fire = Long.parseLong(p[0]); start = Long.parseLong(p[1]); }
                catch (Exception bad) { continue; }
                if (start - now <= FLOOR) { sp.edit().remove(e.getKey()).apply(); continue; }
                // The phone was off when it should have fired: two minutes from now, but never
                // inside the last quarter hour before the trip.
                if (fire <= now) fire = Math.min(now + SOON, start - FLOOR);
                arm(c, e.getKey(), fire, (String) v);
            }
        } catch (Exception e) { android.util.Log.w("JSReminder", "reminders could not be re-armed", e); }
    }

    /** One booking's alarm goes, and its record with it. */
    private static void cancel(Context c, SharedPreferences sp, String code) {
        if (code == null || code.isEmpty()) return;
        if (sp.getString(code, null) == null) return;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            PendingIntent pi = PendingIntent.getBroadcast(c, req(code), new Intent(c, Reminder.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.cancel(pi);
            pi.cancel();
        }
        sp.edit().remove(code).apply();
    }

    /** Turning the switch off has to silence the alarms that are already set, not just future ones. */
    static void cancelAll(Context c) {
        SharedPreferences sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        for (String code : new ArrayList<String>(sp.getAll().keySet())) cancel(c, sp, code);
    }
}
