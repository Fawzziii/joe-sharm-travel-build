package com.joesharm.travel;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * One local alarm per upcoming booking, fired the day before the trip. Nothing here touches the
 * network: the alarm is set on the phone and the receiver posts an ordinary notification, so a
 * guest with no signal still gets the reminder.
 */
public class Reminder extends BroadcastReceiver {
    static final String PREF = "reminders";
    static final String CHANNEL = "jst_booking_v2";

    @Override public void onReceive(Context c, Intent i) {
        try {
            String title = i.getStringExtra("title");
            String body = i.getStringExtra("body");
            if (title == null || title.isEmpty()) return;
            int id = 4400 + Math.abs((i.getStringExtra("code") == null ? "" : i.getStringExtra("code")).hashCode() % 500);
            Notif.post(c, title, body == null ? "" : body, id, CHANNEL);
        } catch (Exception e) { android.util.Log.w("JSReminder", "reminder notification could not be posted", e); }
    }

    static long at(String when) {
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(when).getTime();
        } catch (Exception e) { return 0; }
    }

    /** Sets one alarm per live booking, 20 hours before its start, and never twice for the same code. */
    static void sync(MainActivity m, List<Store.Booking> bookings) {
        try {
            AlarmManager am = (AlarmManager) m.getSystemService(Context.ALARM_SERVICE);
            if (am == null || bookings == null) return;
            SharedPreferences sp = m.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            for (Store.Booking k : bookings) {
                if (!"confirmed".equals(k.status)) continue;
                if (k.code == null || k.code.isEmpty()) continue;
                if (sp.getBoolean(k.code, false)) continue;
                long start = at(k.date);
                if (start <= 0) continue;
                long fire = start - 20L * 3600L * 1000L;
                if (fire <= now + 60000L) continue;
                Intent i = new Intent(m, Reminder.class);
                i.putExtra("title", m.T("reminder_title"));
                i.putExtra("body", k.title + "  \u00b7  " + k.date + "  \u00b7  " + k.code);
                i.putExtra("code", k.code);
                PendingIntent pi = PendingIntent.getBroadcast(m, Math.abs(k.code.hashCode()), i,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                am.set(AlarmManager.RTC_WAKEUP, fire, pi);
                sp.edit().putBoolean(k.code, true).apply();
            }
        } catch (Exception e) { android.util.Log.w("JSReminder", "reminder state could not be saved", e); }
    }
}
