package com.joesharm.travel;

import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Admin side of build 18: the today panel and the bookings export. */
class AdminExtra {
    private AdminExtra() {}

    static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    static String tomorrow() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                .format(new Date(System.currentTimeMillis() + 86400000L));
    }

    /** What the desk needs at a glance: trips running today, trips leaving tomorrow, cash still owed. */
    static void todayPanel(final MainActivity m, LinearLayout b) {
        List<Store.Booking> all = m.store.bookings();
        String t0 = today(), t1 = tomorrow();
        int todayCount = 0, tomorrowCount = 0, owed = 0;
        long owedAmount = 0;
        StringBuilder todayList = new StringBuilder();
        for (Store.Booking k : all) {
            if (!"confirmed".equals(k.status)) continue;
            String day = k.date != null && k.date.length() >= 10 ? k.date.substring(0, 10) : "";
            if (day.equals(t0)) {
                todayCount += k.seats;
                if (todayList.length() > 0) todayList.append(" \u00b7 ");
                todayList.append(k.title);
            }
            if (day.equals(t1)) tomorrowCount += k.seats;
            long left = k.amount - k.paidTotal();
            if (left > 0) { owed++; owedAmount += left; }
        }
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        c.addView(m.tv(m.T("today_panel"), 14, MainActivity.INK, true));
        line(m, c, m.T("today_bookings"), m.nd(String.valueOf(todayCount)) + " " + m.T("seat_word"));
        line(m, c, m.T("tomorrow_bookings"), m.nd(String.valueOf(tomorrowCount)) + " " + m.T("seat_word"));
        line(m, c, m.T("owed"), m.nd(String.valueOf(owed)) + "  \u00b7  " + m.money(owedAmount));
        if (todayList.length() > 0) {
            TextView tl = m.tv(todayList.toString(), 12, MainActivity.MUTED, false);
            tl.setLineSpacing(0, 0.95f);
            c.addView(tl, m.lp(8));
        }
        b.addView(c, m.lp(10));
    }

    static void line(MainActivity m, LinearLayout c, String label, String value) {
        LinearLayout r = new LinearLayout(m);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, m.dp(5), 0, m.dp(5));
        TextView l = m.tv(label, 13, MainActivity.MUTED, false);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(m.tv(value, 13, MainActivity.INK, true));
        if (m.rtl()) m.mirrorRow(r);
        c.addView(r);
    }

    /** Every booking as CSV, shared through any app that takes text: mail, Drive, WhatsApp. */
    static String csv(MainActivity m) {
        StringBuilder sb = new StringBuilder();
        sb.append("code,trip,date,seats,name,phone,pickup,status,amount,paid,currency\n");
        List<Store.Booking> all = m.store.bookings();
        for (Store.Booking k : all) {
            sb.append(q(k.code)).append(",")
              .append(q(k.title)).append(",")
              .append(q(k.date)).append(",")
              .append(k.seats).append(",")
              .append(q(k.name)).append(",")
              .append(q(k.pickup)).append(",")
              .append(q(k.status)).append(",")
              .append(k.amount).append(",")
              .append(k.paidTotal()).append(",")
              .append(m.curCode()).append("\n");
        }
        return sb.toString();
    }

    static String q(String v) {
        if (v == null) return "\"\"";
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    static void exportButton(final MainActivity m, LinearLayout b) {
        Button ex = m.btn(m.T("export_csv"), MainActivity.NAVY);
        ex.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "Joe Sharm Travel bookings " + today());
            i.putExtra(Intent.EXTRA_TEXT, csv(m));
            m.startActivity(Intent.createChooser(i, m.T("export_csv")));
        } });
        b.addView(ex, m.lp(10));
    }
}
