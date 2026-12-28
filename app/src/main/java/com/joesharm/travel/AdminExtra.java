package com.joesharm.travel;

import android.app.Dialog;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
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
        List<Store.Booking> all = m.staffBookings();
        String t0 = today(), t1 = tomorrow();
        int todayCount = 0, tomorrowCount = 0, owed = 0;
        long owedAmount = 0;
        // A19-04: the admin's morning answer is "who is going today", so the panel lists today's
        // departures as rows with their money, then offers the two things done at the dock.
        final java.util.LinkedHashMap<String, int[]> todayRows = new java.util.LinkedHashMap<String, int[]>();
        for (Store.Booking k : all) {
            if (k.cancelled()) continue;
            String day = k.date != null && k.date.length() >= 10 ? k.date.substring(0, 10) : "";
            if (day.equals(t0)) {
                todayCount += k.seats;
                String tm = k.date != null && k.date.length() > 11 ? k.date.substring(11, 16) : "";
                String key = tm + "|" + m.tripName(k);
                int[] v = todayRows.get(key);
                if (v == null) { v = new int[]{0, 0, 0, 0}; todayRows.put(key, v); }
                v[0] += k.seats;
                v[1] += (int) Math.max(0, k.totalShown() - k.paidUsd());
                v[2] += 1;
                if (k.usedAt > 0) v[3] += 1;
            }
            if (day.equals(t1)) tomorrowCount += k.seats;
            long left = k.totalShown() - k.paidUsd();
            if (left > 0) { owed++; owedAmount += left; }
        }
        TextView when = m.tv(String.format("%s  \u00b7  %s", m.T("today_panel"),
                new java.text.SimpleDateFormat("EEE d MMM", m.loc()).format(new java.util.Date())), 13, 0xFF4A5560, true);
        b.addView(when, m.lp(12));

        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        if (todayRows.isEmpty()) {
            c.addView(m.tv(m.T("no_bookings_today"), 15, MainActivity.INK, true));
            c.addView(m.tv(m.T("tomorrow_bookings") + ": " + m.peopleCount(tomorrowCount), 13, 0xFF4A5560, false), m.lp(6));
        } else {
            int shown = 0;
            for (java.util.Map.Entry<String, int[]> e : todayRows.entrySet()) {
                if (shown++ >= 4) break;
                String[] parts = e.getKey().split("\\|", 2);
                LinearLayout row = new LinearLayout(m);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(m.dp(56));
                LinearLayout col = new LinearLayout(m);
                col.setOrientation(LinearLayout.VERTICAL);
                // H04: the time is what the desk reads first, so it leads at 20sp; the trip names
                // the card under it, and the third line is the same attendance count as the manifest.
                TextView head = m.tv(parts[0].isEmpty() ? "" : Dates.time(parts[0], m.LN[m.li]), 20, MainActivity.NAVY, true);
                head.setMaxLines(1);
                head.setEllipsize(android.text.TextUtils.TruncateAt.END);
                col.addView(head);
                if (parts.length > 1 && !parts[1].isEmpty()) {
                    TextView nm = m.tv(parts[1], 14, 0xFF4A5560, false);
                    nm.setMaxLines(1);
                    nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    col.addView(nm, m.lp(2));
                }
                boolean allIn = e.getValue()[2] > 0 && e.getValue()[3] >= e.getValue()[2];
                col.addView(m.tv(String.format(m.T("manifest_count"), m.nd(String.valueOf(e.getValue()[3])),
                        m.nd(String.valueOf(e.getValue()[2]))), 12, allIn ? MainActivity.TEAL : 0xFF4A5560, false), m.lp(2));
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (e.getValue()[1] > 0) {
                    TextView cash = m.tv(m.money(e.getValue()[1]), 13, MainActivity.INK, true);
                    row.addView(cash);
                }
                if (m.rtl()) m.mirrorRow(row);
                row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                    m.tab = 2; m.bookingDateFilter = "today"; m.bookingPayFilter = ""; m.screen = "home"; m.render();
                } });
                c.addView(row);
            }
        }
        // H02: a departure card names the trip, its time and its party - the money lives in the
        // Money card, and repeating the desk total here made the same number look like the trip's.
        b.addView(c, m.lp(8));

        // The desk total used to be repeated here under another name. One quantity, one name: what
        // the desk still has to collect is E in the money block, so this card is gone.

        // An action is not a figure: prices get their own row under the card, not a line inside it.
        LinearLayout priceRow = new LinearLayout(m);
        priceRow.setGravity(Gravity.CENTER_VERTICAL);
        priceRow.setMinimumHeight(m.dp(48));
        priceRow.setPadding(m.dp(16), m.dp(10), m.dp(16), m.dp(10));
        priceRow.setBackground(m.round(0xFFFFFFFF, 16));
        priceRow.setElevation(m.dp(2));
        priceRow.addView(m.tv(m.T("manage_prices"), 15, MainActivity.NAVY, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        priceRow.addView(m.tv(m.rtl() ? "\u2039" : "\u203a", 20, 0xFF4A5560, false));
        if (m.rtl()) m.mirrorRow(priceRow);
        priceRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { m.screen = "prices"; m.render(); }
        });
        b.addView(priceRow, m.lp(8));

        LinearLayout acts = new LinearLayout(m);
        acts.setGravity(Gravity.CENTER_VERTICAL);
        TextView scan = m.tv(m.T("scan_ticket"), 15, MainActivity.NAVY, true);
        scan.setGravity(Gravity.CENTER);
        // One line, both buttons: a label that wraps made this row taller than the one beside it.
        scan.setSingleLine(true);
        scan.setPadding(m.dp(16), 0, m.dp(16), 0);
        scan.setEllipsize(android.text.TextUtils.TruncateAt.END);
        android.graphics.drawable.GradientDrawable sg = new android.graphics.drawable.GradientDrawable();
        sg.setColor(android.graphics.Color.WHITE);
        sg.setCornerRadius(m.dp(16));
        sg.setStroke(m.dp(1), 0xFFEDE6D6);
        scan.setBackground(sg);
        scan.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { m.scanTicketSheet(); } });
        int unpaidCount = 0;
        for (Store.Booking k : all) if (!k.cancelled() && k.totalShown() - k.paidUsd() > 0) unpaidCount++;
        TextView cash2 = m.tv(unpaidCount > 0
                ? m.T("collect_cash") + "  \u00b7  " + m.nd(String.valueOf(unpaidCount))
                : m.T("confirm_cash_short"), 15, MainActivity.NAVY, true);
        cash2.setGravity(Gravity.CENTER);
        cash2.setSingleLine(true);
        cash2.setPadding(m.dp(16), 0, m.dp(16), 0);
        cash2.setEllipsize(android.text.TextUtils.TruncateAt.END);
        android.graphics.drawable.GradientDrawable cg2 = new android.graphics.drawable.GradientDrawable();
        cg2.setColor(android.graphics.Color.WHITE);
        cg2.setCornerRadius(m.dp(16));
        cg2.setStroke(m.dp(1), 0xFFEDE6D6);
        cash2.setBackground(cg2);
        cash2.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            m.tab = 2; m.bookingDateFilter = ""; m.bookingPayFilter = "unpaid"; m.screen = "home"; m.render();
        } });
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, m.dp(48), 1f);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, m.dp(48), 1f);
        acts.addView(scan, a1);
        // The 12dp gap is a spacer, not a margin on one button: a margin made that button narrower.
        View gap = new View(m);
        acts.addView(gap, new LinearLayout.LayoutParams(m.dp(12), 1));
        acts.addView(cash2, a2);
        if (m.rtl()) m.mirrorRow(acts);
        b.addView(acts, m.lp(12));
    }

    /** ADM-02: at most two lines at the top of the desk's morning, only when there is something to say. */
    static void opsAlerts(final MainActivity m, LinearLayout b) {
        String t0 = today(), t1 = tomorrow();
        int unpaidToday = 0;
        java.util.LinkedHashSet<String> tomorrowOpen = new java.util.LinkedHashSet<String>();
        for (Store.Booking k : m.staffBookings()) {
            if (k.cancelled()) continue;
            String day = k.date == null ? "" : k.date.substring(0, Math.min(10, k.date.length()));
            if (day.equals(t0) && k.totalShown() - k.paidUsd() > 0) unpaidToday++;
            if (day.equals(t1)) tomorrowOpen.add(k.title + "|" + (k.date.length() > 11 ? k.date.substring(11, 16) : ""));
        }
        if (unpaidToday == 0 && tomorrowOpen.isEmpty()) return;
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(16), m.dp(6), m.dp(16), m.dp(6));
        c.setBackground(m.round(0xFFFFF8E8, 16));
        if (unpaidToday > 0) {
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(m.dp(40));
            TextView line = m.tv(String.format(m.T(unpaidToday == 1 ? "ops_unpaid_one" : "ops_unpaid"), m.nd(String.valueOf(unpaidToday))),
                    13, 0xFF8A6A1F, true);
            row.addView(line, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(m.tv(m.rtl() ? "\u2039" : "\u203a", 18, 0xFF8A6A1F, false));
            if (m.rtl()) m.mirrorRow(row);
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                m.tab = 2; m.bookingDateFilter = "today"; m.bookingPayFilter = "unpaid"; m.screen = "home"; m.render();
            } });
            c.addView(row);
        }
        // H02: "still has seats" is true of every departure, so the line names the trip, its
        // seats left and how many others there are.
        String firstTrip = ""; int firstLeft = 0, moreCount = 0; long bestMs = Long.MAX_VALUE;
        for (Store.Trip t : m.store.trips()) {
            for (Store.Departure d : m.store.departures(t.id)) {
                if (d.start == null || !d.start.startsWith(t1) || d.seatsLeft <= 0) continue;
                java.util.Date dd = Dates.parse(d.start);
                long ms = dd == null ? Long.MAX_VALUE - 1 : dd.getTime();
                if (ms < bestMs) { bestMs = ms; firstTrip = t.title(m.li); firstLeft = d.seatsLeft; }
                moreCount++;
            }
        }
        if (!firstTrip.isEmpty()) {
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(m.dp(40));
            String msg = String.format(m.T("ops_tomorrow_seats"), firstTrip, m.nd(String.valueOf(firstLeft)) + " " + m.seatsWord(firstLeft));
            if (moreCount > 1) msg = msg + "  \u00b7  " + String.format(m.T("ops_more"), m.nd(String.valueOf(moreCount - 1)));
            TextView line = m.tv(msg, 13, 0xFF8A6A1F, true);
            row.addView(line, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(m.tv(m.rtl() ? "\u2039" : "\u203a", 18, 0xFF8A6A1F, false));
            if (m.rtl()) m.mirrorRow(row);
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                m.tab = 2; m.bookingDateFilter = "tomorrow"; m.bookingPayFilter = ""; m.screen = "home"; m.render();
            } });
            c.addView(row);
        }
        b.addView(c, m.lp(8));
    }


    /** A row of the summary: plain when there is nowhere to go, a way in when there is. */
    static void line(MainActivity m, LinearLayout c, String label, String value, final Runnable go) {
        line(m, c, label, value);
        if (go == null) return;
        View last = c.getChildAt(c.getChildCount() - 1);
        last.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { go.run(); } });
    }
    /** A figure that is the point of the row: label 14sp grey, number 24sp navy. */
    static void moneyLine(MainActivity m, LinearLayout c, String label, String value, final Runnable go) {
        LinearLayout r = new LinearLayout(m);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, m.dp(6), 0, m.dp(6));
        r.addView(m.atStart(m.tv(label, 14, 0xFF4A5560, false)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(m.atEnd(m.tv(value, 24, MainActivity.NAVY, true)));
        if (m.rtl()) m.mirrorRow(r);
        if (go != null) r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { go.run(); } });
        c.addView(r);
    }


    static void line(MainActivity m, LinearLayout c, String label, String value) {
        LinearLayout r = new LinearLayout(m);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, m.dp(5), 0, m.dp(5));
        r.addView(m.atStart(m.tv(label, 13, MainActivity.MUTED, false)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(m.atEnd(m.tv(value, 13, MainActivity.INK, true)));
        if (m.rtl()) m.mirrorRow(r);
        c.addView(r);
    }

    /** Every booking as CSV, shared through any app that takes text: mail, Drive, WhatsApp. */
    static String csv(MainActivity m) {
        StringBuilder sb = new StringBuilder();
        sb.append("code,trip,date,seats,name,phone,pickup,status,amount,paid,currency\n");
        List<Store.Booking> all = m.staffBookings();
        // The file is the screen: the date chips on the bookings list narrow what is exported too,
        // otherwise the desk mails the accountant a month when it meant to send one day.
        if (!m.bookingDateFilter.isEmpty()) {
            String day = "today".equals(m.bookingDateFilter) ? today() : tomorrow();
            List<Store.Booking> keep = new java.util.ArrayList<Store.Booking>();
            for (Store.Booking k : all)
                if (k.date != null && k.date.length() >= 10 && k.date.substring(0, 10).equals(day)) keep.add(k);
            all = keep;
        }
        for (Store.Booking k : all) {
            sb.append(q(k.code)).append(",")
              .append(q(k.title)).append(",")
              .append(q(k.date)).append(",")
              .append(k.seats).append(",")
              .append(q(k.name)).append(",")
              .append(q(phoneOf(m, k))).append(",")
              .append(q(k.pickup)).append(",")
              .append(q(k.status)).append(",")
              .append(k.totalShown()).append(",")
              .append(k.paidUsd()).append(",")
              .append("USD").append("\n");
        }
        return sb.toString();
    }

    /** The number the desk can actually call: the booking's own, or the one saved on this phone. */
    static String phoneOf(MainActivity m, Store.Booking k) {
        if (k.phone != null && !k.phone.isEmpty()) return k.phone;
        return m.store.localPhone(k.id);
    }

    static String q(String v) {
        if (v == null) return "\"\"";
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    /** Which trips actually sell: seats and money per trip, best first. Built from the live booking list. */
    static void bestSellers(final MainActivity m, LinearLayout b) {
        List<Store.Booking> all = m.staffBookings();
        java.util.LinkedHashMap<String, long[]> byTrip = new java.util.LinkedHashMap<String, long[]>();
        java.util.HashMap<String, String> names = new java.util.HashMap<String, String>();
        for (Store.Booking k : all) {
            if (k.cancelled()) continue;
            String key = k.tripId == null || k.tripId.isEmpty() ? k.title : k.tripId;
            long[] agg = byTrip.get(key);
            if (agg == null) { agg = new long[]{0, 0}; byTrip.put(key, agg); }
            agg[0] += k.seats;
            agg[1] += k.totalShown();
            if (!names.containsKey(key)) names.put(key, k.title);
        }
        if (byTrip.isEmpty()) return;
        java.util.List<java.util.Map.Entry<String, long[]>> rows =
                new java.util.ArrayList<java.util.Map.Entry<String, long[]>>(byTrip.entrySet());
        java.util.Collections.sort(rows, new java.util.Comparator<java.util.Map.Entry<String, long[]>>() {
            public int compare(java.util.Map.Entry<String, long[]> a, java.util.Map.Entry<String, long[]> c) {
                return Long.compare(c.getValue()[0], a.getValue()[0]);
            }
        });
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        c.addView(m.tv(m.T("best_sellers"), 15, MainActivity.INK, true));
        int shown = 0;
        for (java.util.Map.Entry<String, long[]> e : rows) {
            if (shown++ >= 5) break;
            String name = names.get(e.getKey());
            if (name == null || name.isEmpty()) name = e.getKey();
            line(m, c, name, m.nd(String.valueOf(e.getValue()[0])) + " " + m.T("seats_booked")
                    + "  \u00b7  " + m.money(e.getValue()[1]));
        }
        b.addView(c, m.lp(10));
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

    /** Admin: every signed-in customer with their booking history and a block switch. */
    static void usersCard(final MainActivity m, LinearLayout b) {
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        TextView usersNote = m.tv(m.T("users_note"), 12, MainActivity.MUTED, false);
        usersNote.setPadding(m.dp(16), 0, m.dp(16), m.dp(12));
        c.addView(usersNote);
        c.addView(m.navRow(R.drawable.ic_person, m.T("users"), new Runnable() {
            public void run() {
                final LinearLayout f = new LinearLayout(m);
                f.setOrientation(LinearLayout.VERTICAL);
                f.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(10));
                f.addView(m.tv(m.T("users"), 20, MainActivity.NAVY, true));
                ScrollView sc = new ScrollView(m);
                sc.addView(f);
                final android.app.Dialog dlg = m.sheet(sc);
                final com.google.firebase.firestore.ListenerRegistration[] reg =
                        new com.google.firebase.firestore.ListenerRegistration[2];
                dlg.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                    public void onDismiss(android.content.DialogInterface d) {
                        for (com.google.firebase.firestore.ListenerRegistration r : reg) if (r != null) r.remove();
                    }
                });
                final List<Store.User>[] shown = new List[1];
                // The role is not on the profile document: it lives in the admins collection. Without
                // this read every row claimed "Tourist", the admin included.
                reg[1] = m.store.watchAdmins(new CloudStore.Done<java.util.Set<String>>() {
                    public void ok(java.util.Set<String> ids) {
                        adminIds = ids;
                        if (shown[0] != null) fillUsers(m, f, shown[0]);
                    }
                    public void fail(Exception e) {
                        adminIds = null;
                        if (shown[0] != null) fillUsers(m, f, shown[0]);
                    }
                });
                reg[0] = m.store.cloud.watchUsers(new CloudStore.Done<List<Store.User>>() {
                    public void ok(List<Store.User> users) { shown[0] = users; fillUsers(m, f, users); }
                    public void fail(Exception e) { m.showError(e); }
                });
                dlg.show();
            }
        }));
        b.addView(c, m.lp(12));
    }

    /** Admin: every account that wrote to support, one tap from its thread. */
    static void supportInbox(final MainActivity m, LinearLayout b) {
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        c.addView(m.navRow(R.drawable.ic_mail, m.T("support_inbox"),
                m.supportHeadTs > 0 ? m.msgClock(m.supportHeadTs) : "", m.supportHasNew(),
                new Runnable() {
            public void run() { openSupportInbox(m); }
        }));
        b.addView(c, m.lp(12));
    }

    /** The staff support inbox, opened from the Manage tab and from its own card. */
    static void openSupportInbox(final MainActivity m) {
        final LinearLayout f = new LinearLayout(m);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(m.dp(18), m.dp(16), m.dp(18), m.dp(8));
        f.addView(m.tv(m.T("support_inbox"), 20, MainActivity.NAVY, true));
        final android.app.Dialog dlg = m.sheet(f);
        final com.google.firebase.firestore.ListenerRegistration[] reg =
                new com.google.firebase.firestore.ListenerRegistration[1];
        dlg.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            public void onDismiss(android.content.DialogInterface d) { if (reg[0] != null) reg[0].remove(); }
        });
        reg[0] = m.store.cloud.watchSupportThreads(new CloudStore.Done<List<Map<String, Object>>>() {
            public void ok(List<Map<String, Object>> threads) { fillThreads(m, f, dlg, threads); }
            public void fail(Exception e) { m.showError(e); }
        });
        dlg.show();
    }

    /** Draws the thread list into the open sheet, and redraws it whenever the list changes. */
    static void fillThreads(final MainActivity m, LinearLayout f, final android.app.Dialog dlg,
                            List<Map<String, Object>> threads) {
        while (f.getChildCount() > 1) f.removeViewAt(f.getChildCount() - 1);
        if (threads.isEmpty()) {
            f.addView(m.tv(m.T("support_empty"), 13, MainActivity.MUTED, false), m.lp(10));
            return;
        }
        for (Map<String, Object> t : threads) {
            final String uid = String.valueOf(t.get("uid"));
            TextView row = m.tv(uid, 13, MainActivity.INK, false);
            row.setPadding(0, m.dp(12), 0, m.dp(12));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { dlg.dismiss(); dlgCloseAndOpen(m, uid); }
            });
            f.addView(row, m.lp(2));
        }
    }

    static void dlgCloseAndOpen(MainActivity m, String uid) { m.openSupport(uid); }

    /** The list: name, how many bookings, how much they paid, and whether the account is blocked. */
    /** Draws the user list into the open sheet, and redraws it whenever a profile changes. */
    static void fillUsers(final MainActivity m, LinearLayout f, final List<Store.User> users) {
        while (f.getChildCount() > 1) f.removeViewAt(f.getChildCount() - 1);
        if (users.isEmpty()) f.addView(m.emptyState(R.drawable.ic_person, m.T("no_users"),
                m.L4("New accounts will appear here.", "\u041d\u043e\u0432\u044b\u0435 \u0430\u043a\u043a\u0430\u0443\u043d\u0442\u044b \u043f\u043e\u044f\u0432\u044f\u0442\u0441\u044f \u0437\u0434\u0435\u0441\u044c.", "I nuovi account appariranno qui.", "\u0627\u0644\u062d\u0633\u0627\u0628\u0627\u062a \u0627\u0644\u062c\u062f\u064a\u062f\u0629 \u0647\u062a\u0638\u0647\u0631 \u0647\u0646\u0627."), null, null), m.lp(10));
        for (final Store.User u : users) {
            int count = 0;
            long paid = 0;
            for (Store.Booking k : m.staffBookings()) {
                if (u.uid == null || !u.uid.equals(k.uid)) continue;
                if (k.cancelled()) continue;
                count++;
                paid += k.paidUsd();
            }
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, m.dp(9), 0, m.dp(9));
            LinearLayout mid = new LinearLayout(m);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.addView(m.tv(u.name == null || u.name.isEmpty() ? u.email : u.name, 15, MainActivity.INK, true));
            // 192-AR-31: a counter, not the possessive "my bookings".
            mid.addView(m.tv(LocalizedLabels.bookingCount(count, m.li) + "  \u00b7  " + m.money(paid)
                    + (u.blocked ? "  \u00b7  " + m.T("blocked_tag") : ""),
                    11, u.blocked ? MainActivity.RED : MainActivity.MUTED, false), m.lp(2));
            row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            // 192-AR-31: the role is a badge at the end of the row - 24dp tall, 8dp of side padding,
            // 12dp corners, 11sp bold. Before this the list never said who was an admin.
            // Same test as the roles screen: an admin is whoever has an admin document. The profile
            // carries no role, so reading it alone labelled every account "Tourist".
            boolean isAdmin = "admin".equals(u.role)
                    || (adminIds != null && u.uid != null && adminIds.contains(u.uid));
            String roleKey = isAdmin ? "admin" : ("company".equals(u.role) ? "company" : "tourist");
            if (!isAdmin && adminIds == null && (u.role == null || u.role.isEmpty())) roleKey = "";
            TextView roleBadge = m.tv(roleKey.isEmpty() ? "" : m.T("r_" + roleKey),
                    11, isAdmin ? 0xFF0A1F33 : 0xFF4A5560, true);
            roleBadge.setGravity(Gravity.CENTER);
            android.graphics.drawable.GradientDrawable rbg = new android.graphics.drawable.GradientDrawable();
            rbg.setCornerRadius(m.dp(12));
            rbg.setColor(isAdmin ? 0xFFEDE6D6 : 0xFFF2EFE8);
            roleBadge.setBackground(rbg);
            roleBadge.setPadding(m.dp(8), 0, m.dp(8), 0);
            LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, m.dp(24));
            rblp.leftMargin = m.dp(10);
            rblp.rightMargin = m.dp(10);
            // Nothing is drawn while the roles are unread: an empty pill would still read as a label.
            if (!roleKey.isEmpty()) row.addView(roleBadge, rblp);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showUserBookings(m, u); }
            });
            if (m.rtl()) m.mirrorRow(row);
            f.addView(row);
        }
    }

    /** One customer: their bookings, and the switch that stops them booking again. */
    static void showUserBookings(final MainActivity m, final Store.User u) {
        LinearLayout f = new LinearLayout(m);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(10));
        f.addView(m.tv(u.name == null || u.name.isEmpty() ? u.email : u.name, 20, MainActivity.NAVY, true));
        if (u.email != null && !u.email.isEmpty()) f.addView(m.tv(u.email, 12, MainActivity.MUTED, false), m.lp(3));
        int shown = 0;
        for (Store.Booking k : m.staffBookings()) {
            if (u.uid == null || !u.uid.equals(k.uid)) continue;
            shown++;
            f.addView(m.tv(m.tripName(k) + "  \u00b7  " + k.code + "  \u00b7  " + Dates.fmt(k.date, MainActivity.LN[m.li]),
                    12, MainActivity.INK, false), m.lp(6));
            f.addView(m.tv((k.cancelled() ? m.T("cancelled_tag") : m.T("st_booked"))
                    + "  \u00b7  " + m.money(k.paidUsd()) + " / " + m.bookingTotalMoney(k),
                    11, k.cancelled() ? MainActivity.RED : MainActivity.GREENOK, false), m.lp(2));
        }
        if (shown == 0) f.addView(m.emptyState(R.drawable.ic_ticket, m.T("no_bookings"),
                m.L4("Bookings will appear here as they come in.", "\u0411\u0440\u043e\u043d\u0438 \u043f\u043e\u044f\u0432\u044f\u0442\u0441\u044f \u0437\u0434\u0435\u0441\u044c \u043f\u043e \u043c\u0435\u0440\u0435 \u043f\u043e\u0441\u0442\u0443\u043f\u043b\u0435\u043d\u0438\u044f.", "Le prenotazioni appariranno qui man mano.", "\u0627\u0644\u062d\u062c\u0648\u0632\u0627\u062a \u0647\u062a\u0638\u0647\u0631 \u0647\u0646\u0627 \u0623\u0648\u0644 \u0645\u0627 \u062a\u064a\u062c\u064a."), null, null), m.lp(10));
        Button blk = m.btn(u.blocked ? m.T("unblock") : m.T("block"), u.blocked ? MainActivity.GREENOK : MainActivity.RED);
        final boolean next = !u.blocked;
        blk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                m.store.cloud.setBlocked(u.uid, next, new CloudStore.Done<Void>() {
                    public void ok(Void x) { u.blocked = next; m.toast(m.T("saved")); m.render(); }
                    public void fail(Exception e) { m.showError(e); }
                });
            }
        });
        f.addView(blk, m.lp(14));
        ScrollView sc = new ScrollView(m);
        sc.addView(f);
        m.sheet(sc).show();
    }

    /** The admin activity log: who did what, newest first. */
    static void activityCard(final MainActivity m, LinearLayout b) {
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        TextView actNote = m.tv(m.T("activity_note"), 12, MainActivity.MUTED, false);
        actNote.setPadding(m.dp(16), 0, m.dp(16), m.dp(12));
        c.addView(actNote);
        c.addView(m.navRow(R.drawable.ic_stat, m.T("activity_log"), new Runnable() {
            public void run() {
                final LinearLayout f = new LinearLayout(m);
                f.setOrientation(LinearLayout.VERTICAL);
                f.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(10));
                f.addView(m.tv(m.T("activity_log"), 20, MainActivity.NAVY, true));
                ScrollView sc = new ScrollView(m);
                sc.addView(f);
                final android.app.Dialog dlg = m.sheet(sc);
                final com.google.firebase.firestore.ListenerRegistration[] reg =
                        new com.google.firebase.firestore.ListenerRegistration[1];
                dlg.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                    public void onDismiss(android.content.DialogInterface d) { if (reg[0] != null) reg[0].remove(); }
                });
                // ADM-03: one fetch, filtered on the phone by kind and by date.
                reg[0] = m.store.cloud.watchActivity(200, new CloudStore.Done<List<Map<String, Object>>>() {
                    public void ok(List<Map<String, Object>> rows) { actRows = rows; drawActivity(m, f); }
                    public void fail(Exception e) { m.showError(e); }
                });
                dlg.show();
            }
        }));
        b.addView(c, m.lp(12));
    }


    private static List<Map<String, Object>> actRows = new ArrayList<Map<String, Object>>();
    private static String actKind = "";
    private static int actDays = 0;


    /** The filter chips, then the lines they let through. */
    static void drawActivity(final MainActivity m, LinearLayout host) {
        host.removeAllViews();
        host.addView(m.tv(m.T("activity_log"), 20, MainActivity.NAVY, true));
        String[][] kinds = {{"", "all_kinds"}, {"trips", "act_kind_trips"}, {"departures", "act_kind_departures"},
                {"money", "act_kind_money"}, {"users", "act_kind_users"}, {"checkin", "act_kind_checkin"}};
        android.widget.HorizontalScrollView ks = new android.widget.HorizontalScrollView(m);
        ks.setHorizontalScrollBarEnabled(false);
        LinearLayout krow = new LinearLayout(m);
        krow.setGravity(Gravity.CENTER_VERTICAL);
        for (final String[] k : kinds) {
            TextView c = m.pickChip(m.T(k[1]), actKind.equals(k[0]));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { actKind = k[0]; drawActivity(m, host); }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = m.dp(6);
            krow.addView(c, p);
        }
        ks.addView(krow);
        host.addView(ks, m.lp(10));

        int[][] days = {{0, 0}, {1, 1}, {7, 7}, {30, 30}};
        android.widget.HorizontalScrollView ds = new android.widget.HorizontalScrollView(m);
        ds.setHorizontalScrollBarEnabled(false);
        LinearLayout drow = new LinearLayout(m);
        drow.setGravity(Gravity.CENTER_VERTICAL);
        for (final int[] d : days) {
            // 195-AR-42: the period row is all periods, so its first chip is not "All dates" -
            // that word already sits 60dp above it as the section filter.
            String label = d[0] == 0 ? m.T("all_period")
                    : d[0] == 1 ? m.T("today_bookings") : d[0] + " " + m.T("days_word");
            TextView c = m.pickChip(label, actDays == d[0]);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { actDays = d[0]; drawActivity(m, host); }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = m.dp(6);
            drow.addView(c, p);
        }
        ds.addView(drow);
        host.addView(ds, m.lp(8));

        long from = actDays == 0 ? 0 : System.currentTimeMillis() - actDays * 86400000L;
        if (actDays == 1) {
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.set(java.util.Calendar.HOUR_OF_DAY, 0);
            c.set(java.util.Calendar.MINUTE, 0);
            c.set(java.util.Calendar.SECOND, 0);
            c.set(java.util.Calendar.MILLISECOND, 0);
            from = c.getTimeInMillis();
        }
        // 197-AR-41: one snapshot of the loaded bookings for the whole screen. The code lookup below
        // is a loop over a list already in memory - no Firestore read per row, and no read at all.
        final java.util.List<Store.Booking> codeBook =
                (m.store == null || m.store.cloud == null) ? null : m.store.cloud.bookings();
        int shown = 0;
        for (Map<String, Object> r : actRows) {
            String action = r.get("action") == null ? "" : String.valueOf(r.get("action"));
            Object tsObj = r.get("ts");
            long ts = tsObj instanceof Number ? ((Number) tsObj).longValue() : 0L;
            if (!actKind.isEmpty() && !actKindOf(action).equals(actKind)) continue;
            if (from > 0 && ts < from) continue;
            if (shown++ >= 80) break;
            String ref = r.get("ref") == null ? "" : String.valueOf(r.get("ref"));
            // 197-AR-41: the line used to print the booking's Firestore id, which the desk cannot
            // match to anything. It prints the code the customer holds, and the amount when one was
            // stored (cash collected, a price change).
            String refShown = bookingCodeOf(codeBook, ref);
            long amt = 0;
            Object amtObj = r.get("amount");
            if (amtObj instanceof Number) amt = ((Number) amtObj).longValue();
            // 1.99: the log line's amount is plain text. m.money() wraps it in bidi isolates for a card,
            // and beside the Arabic label and the Latin code those isolates lost the gap: the desk read
            // "50دولار". Same number, a normal space, no isolates.
            String amtShown = amt > 0 ? "  \u00b7  " + m.moneyPlain(amt) : "";
            String whoEmail = r.get("email") == null ? "" : String.valueOf(r.get("email"));
            // 1.99: the desk writes its reason inside the action ("booking_cancelled: <reason>"),
            // so a prefix test would read every desk cancel as the customer's. The guest's line is
            // the one whose action is exactly the bare string and whose actor is empty; an equality,
            // never startsWith/contains.
            boolean guestCancel = guestCancelLine(action, whoEmail);
            String label = guestCancel ? m.T("act_cancelled_by_guest") : activityLabel(m, action);
            String who = guestCancel ? "" : actorName(m, whoEmail);
            LinearLayout row = new LinearLayout(m);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, m.dp(7), 0, m.dp(7));
            row.addView(m.tv(label + (refShown.isEmpty() ? "" : "  \u00b7  " + refShown) + amtShown, 13, MainActivity.INK, true));
            row.addView(m.tv((ts > 0 ? Dates.ts(ts, MainActivity.LN[m.li]) : "") + (who.isEmpty() ? "" : "  \u00b7  " + who),
                    12, MainActivity.MUTED, false), m.lp(2));
            host.addView(row);
        }
        if (shown == 0) host.addView(m.tv(m.T("no_activity"), 13, MainActivity.MUTED, false), m.lp(10));
    }


    /**
     * 197-AR-41: a booking id in the log becomes the code the customer holds, whenever the booking is
     * still in the loaded list. An old line that stored the id keeps showing it when nothing matches.
     */
    static String bookingCodeOf(java.util.List<Store.Booking> list, String ref) {
        if (ref == null || ref.isEmpty()) return "";
        if (list == null) return ref;
        for (Store.Booking b : list)
            if (b != null && ref.equals(b.id) && b.code != null && !b.code.isEmpty()) return b.code;
        return ref;
    }

    /** Which filter a log line belongs to, read off its code. */
    static String actKindOf(String action) {
        if (action.startsWith("trip_")) return "trips";
        if (action.startsWith("departure_")) return "departures";
        if (action.startsWith("cash_collected") || action.startsWith("price_changed")
                || action.startsWith("booking_cancelled")) return "money";
        // 1.100: the no-show lines had no filter at all, so they only ever appeared under "All".
        // They belong with the trips, where the desk goes looking for what happened to a departure.
        if (action.startsWith("booking_no_show")) return "trips";
        if (action.startsWith("user_") || action.startsWith("guide_")) return "users";
        if (action.startsWith("ticket_checked_in") || action.startsWith("check_in_reset")) return "checkin";
        return "";
    }


    /** Plain words for the log codes, in the app language. */
    static String activityLabel(MainActivity m, String action) {
        if ("trip_created".equals(action)) return m.T("act_trip_created");
        if ("trip_saved".equals(action)) return m.T("act_trip_saved");
        if ("departure_done".equals(action)) return m.T("act_dep_done");
        if ("departure_moved".equals(action)) return m.T("act_dep_moved");
        if ("price_changed".equals(action)) return m.T("act_price_changed");
        if ("cash_collected".equals(action)) return m.T("act_cash_collected");
        if ("user_blocked".equals(action)) return m.T("act_user_blocked");
        if ("user_unblocked".equals(action)) return m.T("act_user_unblocked");
        if ("guide_saved".equals(action)) return m.T("act_guide_saved");
        if ("support_delete".equals(action)) return m.T("act_support_delete");
        if ("settings_saved".equals(action)) return m.T("act_settings_saved");
        if ("ticket_checked_in".equals(action)) return m.T("act_ticket_checked_in");
        if ("booking_no_show".equals(action)) return m.T("act_booking_no_show");
        if ("booking_no_show_undo".equals(action)) return m.T("act_booking_no_show_undo");
        // The cancel line carries the reason after a colon: a key is translated here, and a
        // reason written as plain words by an older build is shown exactly as it was written.
        if (action.startsWith("booking_cancelled")) {
            int c = action.indexOf((char) 58);
            String why = c < 0 ? "" : action.substring(c + 1).trim();
            if (why.isEmpty()) return m.T("act_booking_cancelled");
            return m.T("act_booking_cancelled") + "  \u00b7  "
                    + (why.startsWith("reason_") ? m.T(why) : why);
        }
        return action;
    }

    /** Guides and drivers the office works with: name, number, and who is still active. */
    /** One message to every phone, with ready-made templates so nothing has to be typed twice. */
    static void broadcastCard(final MainActivity m, LinearLayout b) {
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        c.addView(m.tv(m.T("bcast_title"), 15, MainActivity.INK, true));
        c.addView(m.tv(m.T("bcast_note"), 12, MainActivity.MUTED, false), m.lp(3));
        final EditText title = m.field(m.T("bcast_head"), false);
        title.setText(m.T("bcast_default_head"));
        final EditText body = m.field(m.T("bcast_body"), false);
        body.setSingleLine(false);
        body.setMinLines(3);
        c.addView(title, m.lp(8));
        c.addView(body, m.lp(6));
        LinearLayout tpl = new LinearLayout(m);
        tpl.setOrientation(LinearLayout.HORIZONTAL);
        final String[] keys = {"bcast_t1", "bcast_t2", "bcast_t3"};
        for (int i = 0; i < keys.length; i++) {
            final String key = keys[i];
            TextView chip = m.tv(m.T(key), 12, MainActivity.TEAL, true);
            chip.setPadding(m.dp(10), m.dp(6), m.dp(10), m.dp(6));
            chip.setBackground(m.round(0xFFF3EEE2, 14));
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    body.setText(m.T(key + "_body"));
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = m.dp(6);
            tpl.addView(chip, clp);
        }
        c.addView(tpl, m.lp(8));
        Button send = m.btn(m.T("bcast_send"), MainActivity.NAVY);
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String h = title.getText().toString().trim();
                String t = body.getText().toString().trim();
                if (h.isEmpty()) { m.toast(m.T("bcast_head")); return; }
                if (t.isEmpty()) { m.toast(m.T("bcast_body")); return; }
                if (t.length() > 500) { m.toast(m.T("bcast_long")); return; }
                if (m.store.cloud == null) return;
                m.store.cloud.sendBroadcast(h, t, new CloudStore.Done<Void>() {
                    public void ok(Void x) { m.toast(m.T("bcast_ok")); m.render(); }
                    public void fail(Exception e) { m.showError(e); }
                });
            }
        });
        c.addView(send, m.lp(10));
        String last = m.store.cloud == null ? "" : m.store.cloud.lastBroadcastTitle();
        if (last != null && !last.isEmpty()) {
            c.addView(m.tv(m.T("bcast_last") + ": " + last, 12, MainActivity.MUTED, false), m.lp(8));
        }
        b.addView(c, m.lp(10));
    }

    /** Where the cash stands: collected, still owed, and owed back after cancellations. */
    static void moneyCard(final MainActivity m, LinearLayout b) {
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        c.addView(m.tv(m.T("money_title"), 15, MainActivity.INK, true));
        // Five numbers, one name each, and nothing else:
        //   A collected  = every payment, cancelled bookings included
        //   B refunded   = refunds actually paid out
        //   C net        = A - B
        //   D owed back  = refunds still owed to guests
        //   E to collect = what live bookings still owe
        long A = 0, B = 0, D = 0, E = 0, unknown = 0, unknownMax = 0;
        for (Store.Booking k : m.staffBookings()) {
            A += k.paidUsd();
            if (k.refundAmount > 0) { if (k.refunded) B += k.refundAmount; else D += k.refundAmount; }
            if (!k.cancelled()) E += k.dueUsd();
            // A cancel nobody decided is owed at worst case, so D never understates what may leave.
            if (k.cancelled() && !k.refundKnown && k.paidUsd() > 0) {
                unknown++;
                unknownMax += k.paidUsd();
                D += k.paidUsd();
            }
        }
        long C = A - B;
        c.addView(m.tv(m.T("money_collected") + ": " + m.money(A), 13, MainActivity.TEAL, true), m.lp(8));
        c.addView(m.tv(m.T("money_refunded_paid") + ": " + m.money(B), 13, MainActivity.INK, true), m.lp(4));
        // The net is the point of the block, so it is the one number that is larger than the rest.
        c.addView(m.tv(m.T("money_net") + ": " + m.money(C), 24, MainActivity.NAVY, true), m.lp(8));
        c.addView(m.tv(m.T("money_owed_back") + ": " + m.money(D), 13, D > 0 ? MainActivity.CORAL : MainActivity.MUTED, true), m.lp(4));
        c.addView(m.tv(m.T("money_still") + ": " + m.money(E), 13, MainActivity.INK, true), m.lp(4));
        // Not a sixth number: what part of D is undecided, said under D.
        if (unknown > 0) {
            c.addView(m.tv(String.format(java.util.Locale.US, m.T("money_unknown_line"),
                    m.nd(String.valueOf(unknown)), m.money(unknownMax)), 11, MainActivity.MUTED, false), m.lp(3));
        }
        // The invariant, checked where the money is read: D is zero only when nothing is undecided.
        if (D == 0 && unknown > 0) {
            c.addView(m.tv(String.format(java.util.Locale.US, m.T("money_health_warn"), m.nd(String.valueOf(unknown))),
                    11, MainActivity.RED, true), m.lp(4));
        }
        Button open = m.btn(m.T("money_open"), MainActivity.NAVY);
        open.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showMoney(m); }
        });
        c.addView(open, m.lp(10));
        b.addView(c, m.lp(10));
    }

    /** Every movement in one list, newest first: each cash instalment and each cancellation. */
    static void showMoney(final MainActivity m) {
        final class Row {
            long ts; String text; long amount; boolean out;
            Row(long ts, String text, long amount, boolean out) { this.ts = ts; this.text = text; this.amount = amount; this.out = out; }
        }
        List<Row> rows = new java.util.ArrayList<Row>();
        for (Store.Booking k : m.staffBookings()) {
            for (Store.Payment p : k.payments) {
                rows.add(new Row(p.ts, k.code + "  \u00b7  " + k.name + "  \u00b7  " + p.by,
                        p.amountUsd > 0 ? p.amountUsd : p.amount, false));
            }
            if (k.cancelled() && k.refundAmount > 0) {
                rows.add(new Row(k.ts, k.code + "  \u00b7  " + k.name + "  \u00b7  "
                        + (k.refunded ? m.T("money_refunded") : m.T("money_refund_owed")), k.refundAmount, true));
            } else if (k.cancelled() && !k.refundKnown) {
                // No decision was ever recorded. Saying nothing would read as "nothing owed", which is
                // a claim nobody made; this row is an instruction instead.
                rows.add(new Row(k.ts, k.code + "  \u00b7  " + k.name + "  \u00b7  " + m.T("refund_unknown"), 0, true));
            }
        }
        java.util.Collections.sort(rows, new java.util.Comparator<Row>() {
            public int compare(Row a, Row b) { return Long.compare(b.ts, a.ts); }
        });
        LinearLayout f = new LinearLayout(m);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(m.dp(20), m.dp(20), m.dp(20), 0);
        f.addView(m.tv(m.T("money_title"), 20, MainActivity.NAVY, true));
        f.addView(m.tv(m.T("money_note"), 12, MainActivity.MUTED, false), m.lp(4));
        final Dialog dlg = m.sheet(f);
        java.text.SimpleDateFormat raw = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        int shown = 0;
        for (Row r : rows) {
            if (shown >= 200) break;
            LinearLayout line = new LinearLayout(m);
            line.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout left = new LinearLayout(m);
            left.setOrientation(LinearLayout.VERTICAL);
            left.addView(m.tv(r.text, 12, MainActivity.INK, true));
            left.addView(m.tv(r.ts > 0 ? raw.format(new Date(r.ts)) : "", 12, MainActivity.MUTED, false), m.lp(2));
            line.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            line.addView(m.tv((r.out ? "-" : "+") + m.money(r.amount), 13,
                    r.out ? MainActivity.CORAL : MainActivity.TEAL, true));
            f.addView(line, m.lp(10));
            shown++;
        }
        if (shown == 0) f.addView(m.tv(m.T("money_none"), 13, MainActivity.MUTED, false), m.lp(10));
        f.addView(m.dialogActions(m.T("close"), MainActivity.MUTED, new Runnable() {
            public void run() { dlg.dismiss(); }
        }, dlg), m.lp(10));
        dlg.show();
    }

    static void guidesCard(final MainActivity m, LinearLayout b) {
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        c.addView(m.tv(m.T("guides_title"), 15, MainActivity.INK, true));
        c.addView(m.tv(m.T("guides_note"), 12, MainActivity.MUTED, false), m.lp(3));
        Button open = m.btn(m.T("guides_title"), MainActivity.NAVY);
        open.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final LinearLayout f = new LinearLayout(m);
                f.setOrientation(LinearLayout.VERTICAL);
                f.setPadding(m.dp(20), m.dp(10), m.dp(20), m.dp(10));
                f.addView(m.tv(m.T("guides_title"), 20, MainActivity.NAVY, true));
                ScrollView sc = new ScrollView(m);
                sc.addView(f);
                final android.app.Dialog dlg = m.sheet(sc);
                final com.google.firebase.firestore.ListenerRegistration[] reg =
                        new com.google.firebase.firestore.ListenerRegistration[1];
                dlg.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                    public void onDismiss(android.content.DialogInterface d) { if (reg[0] != null) reg[0].remove(); }
                });
                reg[0] = m.store.cloud.watchGuides(new CloudStore.Done<List<Store.Guide>>() {
                    public void ok(List<Store.Guide> rows) { fillGuides(m, f, rows); }
                    public void fail(Exception e) { m.showError(e); }
                });
                dlg.show();
            }
        });
        c.addView(open, m.lp(10));
        b.addView(c, m.lp(10));
    }

    /** Draws the guide list into the open sheet, and redraws it whenever a guide changes. */
    static void fillGuides(final MainActivity m, LinearLayout f, final List<Store.Guide> rows) {
        while (f.getChildCount() > 1) f.removeViewAt(f.getChildCount() - 1);
        if (rows.isEmpty()) f.addView(m.tv(m.T("no_guides"), 13, MainActivity.MUTED, false), m.lp(10));
        for (final Store.Guide g : rows) {
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, m.dp(9), 0, m.dp(9));
            LinearLayout mid = new LinearLayout(m);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.addView(m.tv(g.name + "  \u00b7  " + ("driver".equals(g.role) ? m.T("driver") : m.T("guide")),
                    14, g.active ? MainActivity.INK : MainActivity.MUTED, true));
            mid.addView(m.tv(g.phone, 12, MainActivity.MUTED, false), m.lp(2));
            row.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView ed = m.actionPill(m.T("edit"), MainActivity.TEAL);
            ed.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { guideDialog(m, g); }
            });
            row.addView(ed);
            if (m.rtl()) m.mirrorRow(row);
            f.addView(row);
        }
        Button add = m.btn("+ " + m.T("add_guide"), MainActivity.TEAL);
        add.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { guideDialog(m, null); }
        });
        f.addView(add, m.lp(14));
    }

    /** Add or edit one guide or driver. */
    static void guideDialog(final MainActivity m, final Store.Guide g) {
        LinearLayout f = new LinearLayout(m);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(m.dp(20), m.dp(10), m.dp(20), 0);
        final EditText name = m.field(m.T("guide_name"), false);
        final EditText phone = m.field(m.T("guide_phone"), false);
        if (g != null) { name.setText(g.name); phone.setText(g.phone); }
        f.addView(name, m.lp(8));
        f.addView(phone, m.lp(8));
        final boolean[] isDriver = {g != null && "driver".equals(g.role)};
        final boolean[] active = {g == null || g.active};
        LinearLayout row = new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final TextView role = m.tv(isDriver[0] ? m.T("driver") : m.T("guide"), 13, MainActivity.NAVY, true);
        role.setBackground(m.round(0xFFEFE8D8, 16));
        role.setPadding(m.dp(14), m.dp(8), m.dp(14), m.dp(8));
        role.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                isDriver[0] = !isDriver[0];
                role.setText(isDriver[0] ? m.T("driver") : m.T("guide"));
            }
        });
        final TextView act = m.tv(active[0] ? m.T("visible") : m.T("hidden_tag"), 13, MainActivity.NAVY, true);
        act.setBackground(m.round(0xFFEFE8D8, 16));
        act.setPadding(m.dp(14), m.dp(8), m.dp(14), m.dp(8));
        act.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                active[0] = !active[0];
                act.setText(active[0] ? m.T("visible") : m.T("hidden_tag"));
            }
        });
        row.addView(role);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.leftMargin = m.dp(8);
        row.addView(act, rp);
        f.addView(row, m.lp(10));
        ScrollView sc = new ScrollView(m);
        sc.addView(f);
        final Dialog dlg = m.sheet(sc);
        f.addView(m.dialogActions(m.T("save"), MainActivity.CORAL, new Runnable() {
            public void run() {
                String nm = name.getText().toString().trim();
                String ph = phone.getText().toString().trim();
                if (nm.isEmpty() || ph.length() < 8) { m.toast(m.T("bad_data")); return; }
                Store.Guide out = g == null ? new Store.Guide() : g;
                out.name = nm; out.phone = ph;
                out.role = isDriver[0] ? "driver" : "guide";
                out.active = active[0];
                m.store.cloud.saveGuide(out, new CloudStore.Done<Void>() {
                    public void ok(Void x) { dlg.dismiss(); m.toast(m.T("saved")); }
                    public void fail(Exception e) { m.showError(e); }
                });
            }
        }, dlg));
        dlg.show();
    }


    // ---------- the screens the desk asked for that were missing (ADM-01 / 07 / 09 / 10) ----------

    /** Admins only: a closed notification switch is invisible until someone says it out loud. */
    static void notifsOffBanner(final MainActivity m, LinearLayout b) {
        CloudStore cs = m.store.cloud;
        if (cs == null || !cs.configLoaded() || cs.notificationsOn()) return;
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(m.dp(16), m.dp(12), m.dp(16), m.dp(12));
        c.setBackground(m.round(0xFFFBEAEA, 14));
        c.addView(m.tv(m.T("notifs_off_banner"), 13, 0xFFC0392B, true), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView open = m.tv(m.T("open_it"), 13, MainActivity.NAVY, true);
        open.setPadding(m.dp(10), m.dp(4), m.dp(10), m.dp(4));
        open.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { m.go("appcfg"); } });
        c.addView(open);
        b.addView(c, m.lp(6));
    }

    /** The way into the app settings from حسابي: the summary says the state without opening it. */
    static void appSettingsRow(final MainActivity m, LinearLayout b) {
        CloudStore cs = m.store.cloud;
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(12));
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        LinearLayout r = new LinearLayout(m);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(m.tv(m.T("app_settings"), 15, MainActivity.INK, true), new LinearLayout.LayoutParams(0, -2, 1f));
        // A red dot only when something on that page needs a decision, never as decoration.
        boolean risky = cs != null && cs.configLoaded() && ((cs.minVersionCode() > 0 && BuildConfig.VERSION_CODE < cs.minVersionCode())
                || !cs.notificationsOn());
        if (risky) {
            View dot = new View(m);
            dot.setBackground(m.round(0xFFC0392B, 4));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(m.dp(8), m.dp(8));
            dlp.rightMargin = m.dp(8);
            r.addView(dot, dlp);
        }
        r.addView(m.tv("\u203a", 18, MainActivity.MUTED, false));
        c.addView(r);
        String sum;
        if (cs == null || !cs.configLoaded()) sum = "";
        // Two values straight off the document: no arithmetic, so a wrong build number shows up as
        // the wrong build number instead of being dressed up as a version nobody typed.
        else if (cs.minVersionCode() > 0) sum = String.format(Locale.US, m.T("cfg_summary"), cs.latestVersionName(), String.valueOf(cs.minVersionCode()));
        else sum = m.T("cfg_summary_none");
        if (sum.length() > 0) c.addView(m.tv(sum, 12, MainActivity.MUTED, false), m.lp(4));
        r.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { m.go("appcfg"); } });
        b.addView(c, m.lp(8));
    }

    /** The old settings screen is the notifications screen: that is what it actually holds. */
    static void notifSettingsRow(final MainActivity m, LinearLayout b) {
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(6));
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        line(m, c, m.T("notifs_screen"), "\u203a", new Runnable() { public void run() { m.screen = "settings"; m.render(); } });
        b.addView(c, m.lp(8));
    }

    /** One card with the way in to each of them. */
    static void toolsCard(final MainActivity m, LinearLayout b) {
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(6));
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        c.addView(m.tv(m.T("admin_tools"), 15, MainActivity.INK, true));
        line(m, c, m.T("add_booking"), "\u203a", new Runnable() { public void run() { m.screen = "walkin"; m.render(); } });
        // One reviews screen, opened unfiltered here: the trip filter lives inside it.
        line(m, c, m.T("reviews"), "\u203a", new Runnable() { public void run() { m.reviewsTripId = ""; m.screen = "reviews"; m.render(); } });
        line(m, c, m.T("manifest"), "\u203a", new Runnable() { public void run() { m.screen = "manifest"; m.render(); } });
        line(m, c, m.T("scan_log"), "\u203a", new Runnable() { public void run() { m.screen = "scanlog"; m.render(); } });
        line(m, c, m.T("roles"), "\u203a", new Runnable() { public void run() { m.screen = "roles"; m.render(); } });
        line(m, c, m.T("export_csv"), "\u203a", new Runnable() { public void run() {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "Joe Sharm Travel bookings " + today());
            i.putExtra(Intent.EXTRA_TEXT, csv(m));
            m.startActivity(Intent.createChooser(i, m.T("export_csv")));
        } });
        b.addView(c, m.lp(8));
    }



    /** One tap at the end of a departure records everyone still unaccounted for as a no-show.
     *  One confirmation for the whole boat, and every write reports its own failure. */
    static void confirmNoShows(final MainActivity m, final List<Store.Booking> left) {
        if (left.isEmpty()) return;
        if (m.store.cloud == null) { m.toast(m.T("err_generic")); return; }
        LinearLayout f = new LinearLayout(m);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(m.dp(24), m.dp(24), m.dp(24), m.dp(20));
        f.addView(m.tv(m.T("mark_no_shows"), 20, MainActivity.NAVY, true));
        f.addView(m.tv(m.T("mark_no_shows_q"), 13, 0xFF4A5560, false), m.lp(8));
        final android.app.Dialog dlg = m.sheet(f);
        Button keep = m.btn(m.T("keep_booking"), MainActivity.CORAL);
        keep.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        f.addView(keep, m.lp(16));
        TextView yes = m.textLink(m.T("mark_no_shows_yes"));
        yes.setTextColor(0xFFC0392B);
        yes.setGravity(Gravity.CENTER);
        yes.setPadding(0, m.dp(14), 0, 0);
        yes.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.dismiss();
                Store.User me = m.store.session();
                final String by = me == null || me.name == null ? "" : me.name;
                final int[] leftToWrite = {left.size()};
                final int[] okCount = {0};
                // 1.100: "done" is said when every write landed, not when the taps were made. The
                // local booking is only marked in ok(), so a failed write leaves it confirmed here
                // and on the server - and the desk hears about it instead of a success it did not get.
                final Exception[] firstFail = {null};
                for (final Store.Booking k : left) {
                    m.store.cloud.markNoShow(k.id, by, new CloudStore.Done<Void>() {
                        public void ok(Void x) {
                            k.status = "noShow";
                            k.noShowBy = by;
                            k.noShowAt = System.currentTimeMillis();
                            okCount[0]++;
                            if (--leftToWrite[0] == 0) finishNoShows(m, okCount[0], left.size(), firstFail[0]);
                        }
                        public void fail(Exception e) {
                            android.util.Log.e("JSNoShow", "mark failed for " + k.id + ": " + e);
                            if (firstFail[0] == null) firstFail[0] = e;
                            if (--leftToWrite[0] == 0) finishNoShows(m, okCount[0], left.size(), firstFail[0]);
                        }
                    });
                }
            }
        });
        f.addView(yes, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dlg.show();
    }

    /**
     * 1.100: the result of a bulk no-show, said once, after every write has answered. A partial
     * failure shows the same error sheet every other write shows, so nothing is reported as done
     * that the server refused.
     */
    static void finishNoShows(final MainActivity m, int okCount, int total, Exception firstFail) {
        if (okCount == total) m.toast(m.T("no_show_done"));
        else if (firstFail != null) m.showError(firstFail);
        m.render();
    }


    /** ADM-01: who is on the boat, one card per departure under its day, with the boarding count. */
    static void manifestScreen(final MainActivity m, LinearLayout b) {
        List<Store.Booking> all = m.staffBookings();
        // The dock works today and tomorrow: the manifest never turns into a history list.
        String today = today(), tomorrow = tomorrow();
        java.util.TreeMap<String, List<Store.Booking>> byStart = new java.util.TreeMap<String, List<Store.Booking>>();
        for (Store.Booking k : all) {
            if (k.cancelled()) continue;
            String day = k.date == null ? "" : k.date.substring(0, Math.min(10, k.date.length()));
            if (!day.equals(today) && !day.equals(tomorrow)) continue;
            List<Store.Booking> row = byStart.get(k.date);
            if (row == null) { row = new java.util.ArrayList<Store.Booking>(); byStart.put(k.date, row); }
            row.add(k);
        }
        if (byStart.isEmpty()) {
            // DS-11: an empty screen explains itself with the app's own empty state.
            b.addView(m.emptyState(R.drawable.ic_check, m.T("manifest_empty"),
                    m.L4("Bookings for today and tomorrow show up here.",
                            "\u0411\u0440\u043e\u043d\u0438 \u043d\u0430 \u0441\u0435\u0433\u043e\u0434\u043d\u044f \u0438 \u0437\u0430\u0432\u0442\u0440\u0430 \u043f\u043e\u044f\u0432\u044f\u0442\u0441\u044f \u0437\u0434\u0435\u0441\u044c.",
                            "Le prenotazioni di oggi e domani compaiono qui.",
                            "\u062d\u062c\u0632\u0648\u062a \u0627\u0644\u0646\u0647\u0627\u0631\u062f\u0629 \u0648\u0628\u0643\u0631\u0629 \u0647\u062a\u0638\u0647\u0631 \u0647\u0646\u0627."),
                    null, null), m.lp(8));
            return;
        }
        String lastDay = "";
        for (java.util.Map.Entry<String, List<Store.Booking>> e : byStart.entrySet()) {
            List<Store.Booking> rows = e.getValue();
            String day = e.getKey().length() >= 10 ? e.getKey().substring(0, 10) : e.getKey();
            // The list runs over more than one day, so each day gets its own heading.
            if (!day.equals(lastDay)) {
                lastDay = day;
                // A day heading is a date. A time of 12:00 AM in it is the parser, not the schedule.
                TextView dh = m.tv(Dates.dayHead(day, m.LN[m.li]), 13, 0xFF4A5560, true);
                dh.setPadding(0, m.dp(10), 0, m.dp(2));
                b.addView(dh);
            }
            // People, not bookings: a party of three boards three.
            // Three numbers, not two: a party that never turned up is neither boarded nor waiting.
            int people = 0, in = 0, gone = 0;
            for (Store.Booking k : rows) {
                people += k.seats;
                if (k.usedAt > 0) in += k.seats;
                else if ("noShow".equals(k.status)) gone += k.seats;
            }
            int pending = Math.max(0, people - in - gone);
            LinearLayout c = new LinearLayout(m);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(10));
            c.setBackground(m.round(0xFFFFFFFF, 20));
            c.setElevation(m.dp(2));
            LinearLayout head = new LinearLayout(m);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = m.atStart(m.tv(m.tripName(rows.get(0)), 15, MainActivity.INK, true));
            title.setMaxLines(2);
            head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView count = m.atEnd(m.tv(m.T("attended_n") + " " + m.nd(String.valueOf(in))
                            + "  \u00b7  " + m.T("no_show_n") + " " + m.nd(String.valueOf(gone))
                            + "  \u00b7  " + m.T("pending_n") + " " + m.nd(String.valueOf(pending)),
                    13, pending == 0 && people > 0 ? 0xFF157347 : 0xFF4A5560, true));
            head.addView(count);
            if (m.rtl()) m.mirrorRow(head);
            c.addView(head);
            // The dock's last job of the day: everyone still unaccounted for did not come.
            if (pending > 0) {
                final List<Store.Booking> left = new java.util.ArrayList<Store.Booking>();
                for (Store.Booking k : rows)
                    if (k.usedAt <= 0 && !"noShow".equals(k.status) && !k.cancelled()) left.add(k);
                TextView ns = m.tv(m.T("mark_no_shows"), 13, 0xFFC0392B, true);
                ns.setPadding(0, m.dp(8), 0, m.dp(2));
                ns.setMinHeight(m.dp(44));
                ns.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { confirmNoShows(m, left); }
                });
                c.addView(ns);
            }
            // A 4dp bar says the same thing at a glance: how much of the boat has boarded.
            FrameLayout track = new FrameLayout(m);
            track.setBackground(m.round(0xFFEDE6D6, 2));
            final View fill = new View(m);
            fill.setBackground(m.round(0xFF157347, 2));
            track.addView(fill, new FrameLayout.LayoutParams(0, m.dp(4)));
            final int pct = people <= 0 ? 0 : Math.min(100, in * 100 / people);
            final FrameLayout trackF = track;
            track.post(new Runnable() { public void run() {
                fill.getLayoutParams().width = trackF.getWidth() * pct / 100;
                fill.requestLayout();
            } });
            c.addView(track, m.lp(8));
            // Which boat: the departure's own time. Without it the gate has no time to work to.
            String startIso = rows.get(0).date == null ? "" : rows.get(0).date;
            String clock = startIso.length() >= 16 ? Dates.time(startIso.substring(11, 16), m.LN[m.li]) : "";
            if (!clock.isEmpty()) {
                // Time first, isolated, and its own view: the gate acts on it, so it must not move.
                c.addView(metaRow(m, clock, m.peopleCount(people)), m.lp(6));
            }
            boolean firstRow = true;
            for (final Store.Booking k : rows) {
                if (!firstRow) {
                    View hr = new View(m);
                    hr.setBackgroundColor(0xFFEDE6D6);
                    c.addView(hr, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(1)));
                }
                firstRow = false;
                // Two lines: the name with its state beside it, then who and when underneath.
                LinearLayout row = new LinearLayout(m);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setMinimumHeight(m.dp(56));
                row.setPadding(0, m.dp(8), 0, m.dp(8));
                LinearLayout top = new LinearLayout(m);
                top.setGravity(Gravity.CENTER_VERTICAL);
                TextView who = m.atStart(m.tv(m.friendlyName(k.name), 17, MainActivity.INK, true));
                who.setMaxLines(1);
                who.setEllipsize(android.text.TextUtils.TruncateAt.END);
                top.addView(who, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView mark = k.usedAt > 0
                        ? m.atEnd(m.tv(m.T("checked_in"), 13, 0xFF157347, true))
                        : m.atEnd(m.tv(m.T("not_checked_in"), 13, 0xFF8A6A1F, false));
                LinearLayout.LayoutParams mkp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                mkp.leftMargin = m.dp(10);
                mkp.rightMargin = m.dp(10);
                top.addView(mark, mkp);
                if (m.rtl()) m.mirrorRow(top);
                row.addView(top);
                if (k.usedAt > 0) {
                    row.addView(metaRow(m, m.clockTime(k.usedAt), m.peopleCount(k.seats)), m.lp(2));
                } else {
                    row.addView(m.atStart(m.tv(m.peopleCount(k.seats), 13, 0xFF4A5560, false)), m.lp(2));
                }
                row.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { m.bookingDetailSheet(k); }
                });
                c.addView(row);
            }
            b.addView(c, m.lp(8));
        }
    }


    /** ADM-07: who was checked in, when, on which trip, and by whom. */
    static void scanLogScreen(final MainActivity m, LinearLayout b) {
        final LinearLayout list = new LinearLayout(m);
        list.setOrientation(LinearLayout.VERTICAL);
        String[][] kinds = {{"today", "scanlog_today"}, {"week", "this_week"}, {"all", "all_kinds"}};
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(m);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(m);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        for (final String[] k : kinds) {
            TextView c = m.pickChip(m.T(k[1]), scanLogRange.equals(k[0]));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { scanLogRange = k[0]; m.render(); }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = m.dp(6);
            chips.addView(c, p);
        }
        hs.addView(chips);
        b.addView(hs, m.lp(8));
        b.addView(list);
        if (m.store.cloud == null) {
            list.addView(scanLogEmpty(m), m.lp(8));
            return;
        }
        if (scanWatch != null) { scanWatch.remove(); scanWatch = null; }
        scanWatch = m.store.cloud.watchActivity(200, new CloudStore.Done<List<Map<String, Object>>>() {
            public void ok(List<Map<String, Object>> rows) { fillScanLog(m, list, rows); }
            public void fail(Exception e) { m.showError(e); }
        });
    }


    static View scanLogEmpty(MainActivity m) {
        return m.emptyState(R.drawable.ic_check, m.T("scanlog_empty"),
                m.L4("Every check-in and reset lands here.",
                        "\u041a\u0430\u0436\u0434\u0430\u044f \u043f\u043e\u0441\u0430\u0434\u043a\u0430 \u0438 \u0441\u0431\u0440\u043e\u0441 \u043f\u043e\u044f\u0432\u044f\u0442\u0441\u044f \u0437\u0434\u0435\u0441\u044c.",
                        "Ogni check-in e ripristino finisce qui.",
                        "\u0643\u0644 \u062d\u0636\u0648\u0631 \u0648\u0625\u0644\u063a\u0627\u0621 \u062d\u0636\u0648\u0631 \u0647\u064a\u062a\u0633\u062c\u0644 \u0647\u0646\u0627."),
                null, null);
    }


    /**
     * 1.99: true only for the customer's own cancel line. The desk writes its reason inside the
     * action ("booking_cancelled: <reason>"), so a prefix test would read every desk cancel as the
     * customer's - this compares the bare action by equality and also needs an empty actor, because
     * a desk cancel written before the reason sheet existed has no reason but does have an email.
     */
    static boolean guestCancelLine(String action, String email) {
        return "booking_cancelled".equals(action == null ? "" : action.trim())
                && (email == null || email.trim().isEmpty());
    }


    /** The readable name behind an activity row's email: the account's own name, else the address. */
    static String actorName(MainActivity m, String email) {
        if (email == null || email.isEmpty()) return "";
        for (Store.User u : m.store.users()) {
            if (u.email != null && u.email.equalsIgnoreCase(email)) {
                String nm = u.name == null ? "" : u.name.trim();
                if (!nm.isEmpty() && nm.indexOf(64) < 0) return nm;
                String pretty = m.friendlyName(nm.isEmpty() ? email : nm);
                if (!pretty.isEmpty()) return pretty;
            }
        }
        String pretty = m.friendlyName(email);
        return pretty.isEmpty() ? "" : pretty;
    }


    private static com.google.firebase.firestore.ListenerRegistration scanWatch = null;
    private static String scanLogRange = "today";

    static void stopScanWatch() {
        if (scanWatch != null) { scanWatch.remove(); scanWatch = null; }
    }


    static void fillScanLog(final MainActivity m, LinearLayout list, List<Map<String, Object>> rows) {
        list.removeAllViews();
        long from = 0;
        if ("today".equals(scanLogRange)) {
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.set(java.util.Calendar.HOUR_OF_DAY, 0);
            c.set(java.util.Calendar.MINUTE, 0);
            c.set(java.util.Calendar.SECOND, 0);
            c.set(java.util.Calendar.MILLISECOND, 0);
            from = c.getTimeInMillis();
        } else if ("week".equals(scanLogRange)) {
            from = System.currentTimeMillis() - 7 * 86400000L;
        }
        final java.util.List<Store.Booking> allBookings = m.staffBookings();
        // Newest first, grouped by day, and only the two boarding actions.
        java.util.TreeMap<String, List<Map<String, Object>>> byDay = new java.util.TreeMap<String, List<Map<String, Object>>>(
                java.util.Collections.<String>reverseOrder());
        for (Map<String, Object> r : rows) {
            String action = r.get("action") == null ? "" : String.valueOf(r.get("action"));
            if (!action.startsWith("ticket_checked_in") && !action.startsWith("check_in_reset")) continue;
            Object tsObj = r.get("ts");
            long ts = tsObj instanceof Number ? ((Number) tsObj).longValue() : 0L;
            if (from > 0 && ts < from) continue;
            String day = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date(ts));
            List<Map<String, Object>> bucket = byDay.get(day);
            if (bucket == null) { bucket = new java.util.ArrayList<Map<String, Object>>(); byDay.put(day, bucket); }
            bucket.add(r);
        }
        if (byDay.isEmpty()) {
            list.addView(scanLogEmpty(m), m.lp(8));
            return;
        }
        int shown = 0;
        for (java.util.Map.Entry<String, List<Map<String, Object>>> e : byDay.entrySet()) {
            TextView dh = m.tv(Dates.dayHead(e.getKey(), m.LN[m.li]), 13, 0xFF4A5560, true);
            dh.setPadding(0, m.dp(10), 0, m.dp(2));
            list.addView(dh);
            LinearLayout card = new LinearLayout(m);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(m.dp(16), m.dp(4), m.dp(16), m.dp(4));
            card.setBackground(m.round(0xFFFFFFFF, 20));
            card.setElevation(m.dp(2));
            boolean first = true;
            for (final Map<String, Object> r : e.getValue()) {
                if (shown++ >= 60) break;
                String action = r.get("action") == null ? "" : String.valueOf(r.get("action"));
                String ref = r.get("ref") == null ? "" : String.valueOf(r.get("ref"));
                String whoEmail = r.get("email") == null ? "" : String.valueOf(r.get("email"));
                Object tsObj = r.get("ts");
                long ts = tsObj instanceof Number ? ((Number) tsObj).longValue() : 0L;
                Store.Booking bk = null;
                // One copy of the list for the whole render: the screen can hold a full day of scans.
                for (Store.Booking x : allBookings) if (x.id.equals(ref)) { bk = x; break; }
                // One source for a person's name: the name the check-in itself recorded, then the
                // account behind the email, then the email's readable part. Never the raw address first.
                String who = "";
                if (bk != null && !bk.scannedBy.isEmpty() && !action.startsWith("check_in_reset")) who = bk.scannedBy;
                if (who.isEmpty()) who = actorName(m, whoEmail);
                if (!first) {
                    View rule = new View(m);
                    rule.setBackgroundColor(0xFFEDE6D6);
                    card.addView(rule, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(1)));
                }
                first = false;
                LinearLayout row = new LinearLayout(m);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setMinimumHeight(m.dp(56));
                row.setPadding(0, m.dp(8), 0, m.dp(8));
                LinearLayout top = new LinearLayout(m);
                top.setGravity(Gravity.CENTER_VERTICAL);
                String nm = bk != null ? m.friendlyName(bk.name) : ref;
                top.addView(m.atStart(m.tv(nm + (bk != null ? "  \u00b7  " + m.ltrBlock(bk.code) : ""), 15, MainActivity.INK, true)),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (action.startsWith("check_in_reset")) {
                    TextView rb = m.atEnd(m.tv(m.T("reset_tag"), 12, 0xFF8A6A1F, true));
                    rb.setBackground(m.round(0xFFFBF3DF, 8));
                    rb.setPadding(m.dp(8), m.dp(4), m.dp(8), m.dp(4));
                    top.addView(rb);
                }
                if (m.rtl()) m.mirrorRow(top);
                row.addView(top);
                if (bk != null) row.addView(m.tv(m.tripName(bk) + "  \u00b7  " + m.peopleCount(bk.seats), 13, 0xFF4A5560, false), m.lp(2));
                String time = m.clockTime(ts);
                // The person comes first in the sentence, the time after it: one order in every language.
                String meta = (who.isEmpty() ? "" : m.T("by_word") + " " + who + "  \u00b7  ") + time;
                TextView metaTv = m.tv(meta, 13, 0xFF4A5560, false);
                metaTv.setGravity(Gravity.START);
                metaTv.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
                row.addView(metaTv, m.lp(2));
                if (bk != null) {
                    final Store.Booking target = bk;
                    row.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { m.bookingDetailSheet(target); }
                    });
                }
                card.addView(row);
            }
            list.addView(card, m.lp(8));
        }
    }


    /** ADM-09: who is an admin and who is not. Read only: an admin document is written in the console. */
    private static com.google.firebase.firestore.ListenerRegistration rolesWatch = null;
    private static com.google.firebase.firestore.ListenerRegistration adminWatch = null;
    /** null until the admin documents have been read: until then a role is unknown, not "Tourist". */
    private static java.util.Set<String> adminIds = null;

    static void rolesScreen(final MainActivity m, LinearLayout b) {
        b.addView(m.tv(m.T("roles_note"), 13, 0xFF4A5560, false), m.lp(8));
        final LinearLayout list = new LinearLayout(m);
        list.setOrientation(LinearLayout.VERTICAL);
        b.addView(list, m.lp(0));
        if (m.store.cloud == null) {
            list.addView(m.tv(m.T("no_users"), 13, MainActivity.MUTED, false), m.lp(12));
            return;
        }
        // One watch at a time: every render rebuilds this screen.
        if (rolesWatch != null) { rolesWatch.remove(); rolesWatch = null; }
        if (adminWatch == null) {
            adminWatch = m.store.watchAdmins(new CloudStore.Done<java.util.Set<String>>() {
                public void ok(java.util.Set<String> ids) {
                    adminIds = ids;
                    fillRoles(m, list, lastUsers);
                }
                public void fail(Exception e) {
                    // No read access to the admin documents: say "unknown" rather than guess.
                    adminIds = null;
                    fillRoles(m, list, lastUsers);
                }
            });
        }
        rolesWatch = m.store.cloud.watchUsers(new CloudStore.Done<List<Store.User>>() {
            public void ok(List<Store.User> users) { fillRoles(m, list, users); }
            public void fail(Exception e) { m.showError(e); }
        });
    }


    private static List<Store.User> lastUsers = new java.util.ArrayList<Store.User>();

    static void fillRoles(final MainActivity m, LinearLayout list, List<Store.User> users) {
        lastUsers = users;
        list.removeAllViews();
        // The search sits on the sheet, not on this list: it filters what is drawn below it.
        // RO01: the same field, with the magnifier the bookings search already has.
        LinearLayout searchBox = new LinearLayout(m);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable sbg = m.round(0xFFFFFFFF, 14);
        sbg.setStroke(m.dp(1), 0xFFEDE6D6);
        searchBox.setBackground(sbg);
        searchBox.setMinimumHeight(m.dp(56));
        searchBox.setPadding(m.dp(16), 0, m.dp(16), 0);
        searchBox.addView(m.vicon(R.drawable.ic_search, 0xFF4A5560, 20));
        EditText search = m.field(m.T("search_people"), false);
        search.setBackground(null);
        search.setPadding(0, m.dp(14), 0, m.dp(14));
        LinearLayout.LayoutParams sfp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sfp.leftMargin = m.dp(12);
        sfp.rightMargin = m.dp(12);
        searchBox.addView(search, sfp);
        if (m.rtl()) m.mirrorRow(searchBox);
        list.addView(searchBox, m.lp(8));
        final LinearLayout body = new LinearLayout(m);
        body.setOrientation(LinearLayout.VERTICAL);
        list.addView(body);
        search.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b2, int c2, int d2) { }
            public void onTextChanged(CharSequence a, int b2, int c2, int d2) { }
            public void afterTextChanged(android.text.Editable a) { drawRoleRows(m, body, a.toString()); }
        });
        drawRoleRows(m, body, "");
    }


    /** Admins first with their count, then the tourists, each row separated by a hairline. */
    static void drawRoleRows(final MainActivity m, LinearLayout body, String query) {
        body.removeAllViews();
        if (lastUsers.isEmpty()) {
            body.addView(m.tv(m.T("no_users"), 13, MainActivity.MUTED, false), m.lp(12));
            return;
        }
        String q = query == null ? "" : query.trim().toLowerCase(java.util.Locale.US);
        java.util.List<Store.User> admins = new java.util.ArrayList<Store.User>();
        java.util.List<Store.User> others = new java.util.ArrayList<Store.User>();
        java.util.List<Store.User> unknown = new java.util.ArrayList<Store.User>();
        for (Store.User u : lastUsers) {
            String name = u.name == null ? "" : u.name;
            String mail = u.email == null ? "" : u.email;
            if (!q.isEmpty() && !name.toLowerCase(java.util.Locale.US).contains(q)
                    && !mail.toLowerCase(java.util.Locale.US).contains(q)) continue;
            // The role lives in the admins collection: until it is read, a role is unknown, not "tourist".
            if (adminIds == null) { unknown.add(u); continue; }
            if (adminIds.contains(u.uid) || "admin".equals(u.role)) admins.add(u); else others.add(u);
        }
        java.util.Comparator<Store.User> byName = new java.util.Comparator<Store.User>() {
            public int compare(Store.User a, Store.User b) {
                String an = a.name == null || a.name.isEmpty() ? a.email : a.name;
                String bn = b.name == null || b.name.isEmpty() ? b.email : b.name;
                return an.compareToIgnoreCase(bn);
            }
        };
        java.util.Collections.sort(admins, byName);
        java.util.Collections.sort(others, byName);
        java.util.Collections.sort(unknown, byName);
        if (!admins.isEmpty()) roleSection(m, body, m.T("roles_admins") + "  " + admins.size(), admins, true);
        if (!others.isEmpty()) roleSection(m, body, m.T("roles_tourists") + "  " + others.size(), others, false);
        if (!unknown.isEmpty()) roleSection(m, body, m.T("roles_unknown") + "  " + unknown.size(), unknown, null);
        body.addView(m.tv(m.T("roles_console"), 12, MainActivity.MUTED, false), m.lp(10));
    }


    static void roleSection(MainActivity m, LinearLayout body, String title, List<Store.User> users, Boolean admin) {
        TextView h = m.tv(title, 13, 0xFF4A5560, true);
        h.setPadding(0, m.dp(10), 0, m.dp(2));
        body.addView(h);
        LinearLayout card = new LinearLayout(m);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(m.dp(16), m.dp(4), m.dp(16), m.dp(4));
        card.setBackground(m.round(0xFFFFFFFF, 20));
        card.setElevation(m.dp(2));
        boolean first = true;
        for (Store.User u : users) {
            if (!first) {
                View rule = new View(m);
                rule.setBackgroundColor(0xFFEDE6D6);
                card.addView(rule, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(1)));
            }
            first = false;
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(m.dp(56));
            LinearLayout col = new LinearLayout(m);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(m.atStart(m.tv(u.name == null || u.name.isEmpty() ? u.email : u.name, 15, MainActivity.INK, true)));
            col.addView(m.atStart(m.tv(u.email, 13, 0xFF4A5560, false)), m.lp(2));
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            // A role badge states a fact, so it never borrows the green that means money or boarding.
            String label = admin == null ? "\u2014" : (admin ? m.T("r_admin") : m.T("r_tourist"));
            TextView badge = m.atEnd(m.tv(label, 12, admin != null && admin ? 0xFFFFFFFF : MainActivity.NAVY, true));
            badge.setBackground(m.round(admin != null && admin ? MainActivity.NAVY : 0xFFEDE6D6, 8));
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(m.dp(10), 0, m.dp(10), 0);
            row.addView(badge, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, m.dp(24)));
            if (m.rtl()) m.mirrorRow(row);
            card.addView(row);
        }
        body.addView(card, m.lp(8));
    }


    /** Leaving the roles screen drops both watches, so nothing keeps listening in the background. */
    static void stopRolesWatch() {
        if (rolesWatch != null) { rolesWatch.remove(); rolesWatch = null; }
        if (adminWatch != null) { adminWatch.remove(); adminWatch = null; }
        stopScanWatch();
    }


    private static String walkTripId = "", walkDate = "";

    /** ADM-04: a guest at the marina with no booking. Trip, departure, party, name and phone, then
     *  the cash - which has to be a second write, because a booking is created with no payments. */
    static void walkInScreen(final MainActivity m, LinearLayout b) {
        // Each render starts with no pinned action: the trip and date steps have nothing to commit,
        // so the bar must not carry the previous step's button.
        m.walkInAction = null;
        m.walkInLabel = "";
        m.walkInBar = null;
        Store.Trip sel = walkTripId.isEmpty() ? null : m.store.trip(walkTripId);
        if (sel == null) { walkTripId = ""; walkDate = ""; }
        if (sel == null) {
            // Step one: which trip. 56dp rows with a hairline between them, the same row as Settings.
            b.addView(m.sectionHead(m.T("walkin_pick_trip")), m.lp(4));
            LinearLayout c = m.cardPlain(0, 4);
            boolean first = true;
            for (final Store.Trip t : m.store.trips()) {
                if (!t.active) continue;
                if (!first) c.addView(sdiv(m));
                first = false;
                LinearLayout row = m.plainRow();
                // The name is a real trip name: two lines before it shortens, and the price keeps its
                // own fixed column at the end so the two never touch. Every row is the same height.
                row.setMinimumHeight(m.dp(64));
                TextView nm = m.tv(t.title(m.li), 15, MainActivity.INK, true);
                nm.setMaxLines(2);
                nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
                row.addView(m.atStart(nm), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(m.dp(72), ViewGroup.LayoutParams.WRAP_CONTENT);
                pp.leftMargin = m.dp(12);
                pp.rightMargin = m.dp(12);
                TextView price = m.atEnd(m.tv(m.tripMoney(t), 15, MainActivity.INK, true));
                row.addView(price, pp);

                row.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { walkTripId = t.id; walkDate = ""; m.render(); }
                });
                c.addView(row);
            }
            b.addView(c, m.lp(0));
            return;
        }
        // Step two and three: the trip is chosen, so it sits on one line with a way back to it.
        LinearLayout head = new LinearLayout(m);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView tn = m.tv(sel.title(m.li), 15, MainActivity.INK, true);
        tn.setMaxLines(1);
        tn.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(tn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView changeTrip = m.textLink(m.T("walkin_change_trip"));
        changeTrip.setPadding(0, m.dp(4), 0, m.dp(4));
        // DS-4.3: the touch area is at least 44dp, whatever the glyph measures.
        changeTrip.setMinHeight(m.dp(44));
        changeTrip.setGravity(Gravity.CENTER_VERTICAL);
        changeTrip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { walkTripId = ""; walkDate = ""; m.render(); }
        });
        head.addView(changeTrip);
        if (m.rtl()) m.mirrorRow(head);
        b.addView(head, m.lp(4));

        if (walkDate.isEmpty()) {
            b.addView(m.sectionHead(m.T("walkin_pick_date")), m.lp(10));
            LinearLayout c = m.cardPlain(0, 4);
            int shown = 0;
            boolean first = true;
            long now = System.currentTimeMillis();
            for (final Store.Departure d : m.store.departures(walkTripId)) {
                if (d.seatsLeft <= 0) continue;
                // Only a departure that has not left yet can take a walk-in.
                java.util.Date when = Dates.parse(d.start);
                if (when == null || when.getTime() <= now) continue;
                if (shown++ >= 12) break;
                if (!first) c.addView(sdiv(m));
                first = false;
                LinearLayout row = m.plainRow();
                TextView depWhen = m.tv(Dates.fmt(d.start, m.LN[m.li]), 15, MainActivity.INK, true);
                depWhen.setMaxLines(1);
                depWhen.setEllipsize(android.text.TextUtils.TruncateAt.END);
                row.addView(m.atStart(depWhen), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(m.dp(96), ViewGroup.LayoutParams.WRAP_CONTENT);
                sp.leftMargin = m.dp(12);
                sp.rightMargin = m.dp(12);
                TextView left = m.atEnd(m.tv(m.seatsLeftPhrase(d.seatsLeft), 13, MainActivity.MUTED, false));
                row.addView(left, sp);

                row.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { walkDate = d.start; m.render(); }
                });
                c.addView(row);
            }
            if (shown == 0) {
                // DS-11.1: an empty list says why it is empty, and the trip line above is the way out.
                b.addView(m.tv(m.T("walkin_no_dep"), 13, MainActivity.MUTED, false), m.lp(12));
                return;
            }
            b.addView(c, m.lp(0));
            return;
        }

        b.addView(m.sectionHead(Dates.fmt(walkDate, m.LN[m.li])), m.lp(10));
        TextView changeDate = m.textLink(m.T("walkin_change_date"));
        changeDate.setPadding(0, m.dp(2), 0, m.dp(2));
        changeDate.setMinHeight(m.dp(44));
        changeDate.setGravity(Gravity.CENTER_VERTICAL);
        changeDate.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { walkDate = ""; m.render(); }
        });
        b.addView(changeDate, m.lp(0));

        // DS-5: every field carries its own 13sp label, and the placeholder is only an example.
        b.addView(m.tv(m.T("name_lbl"), 13, MainActivity.NAVY, true), m.lp(14));
        final EditText name = m.field(m.T("name_ph"), false);
        b.addView(name, m.lp(6));
        b.addView(m.tv(m.T("phone"), 13, MainActivity.NAVY, true), m.lp(14));
        final EditText phone = m.field("+20 100 000 0000", false);
        phone.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        // The field opens on the reading edge like every other field; the digits stay Latin.
        phone.setTextDirection(View.TEXT_DIRECTION_RTL);
        phone.setGravity((m.rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        b.addView(phone, m.lp(6));
        b.addView(m.tv(m.T("pickup"), 13, MainActivity.NAVY, true), m.lp(14));
        final EditText pickup = m.field(m.T("pickup_hint"), false);
        b.addView(pickup, m.lp(6));
        b.addView(m.tv(m.T("seats"), 13, MainActivity.NAVY, true), m.lp(14));
        final EditText seats = m.field("1", false);
        seats.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        seats.setText("1");
        b.addView(seats, m.lp(6));

        // What the desk has to collect for this walk-in, in the same unit as the trip's own price.
        final LinearLayout totalCard = m.cardPlain(0, 4);
        // The price this screen is showing, so a change underneath it is caught before the booking.
        final long[] shownPrice = new long[]{sel.price};
        final TextView totalValue = m.tv(m.tripMoney(sel), 15, MainActivity.INK, true);
        // AR-20: a money button says the number it commits.
        final Button go = m.btn(String.format(m.T("book_for_amount"), m.tripMoney(sel)), MainActivity.CORAL);
        LinearLayout tr = m.plainRow();
        TextView totalLabel = m.tv(m.T("walkin_total"), 13, MainActivity.MUTED, false);
        totalLabel.setSingleLine(true);
        totalLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        totalValue.setSingleLine(true);
        tr.addView(totalLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tr.addView(totalValue);
        if (m.rtl()) m.mirrorRow(tr);
        totalCard.addView(tr);
        b.addView(totalCard, m.lp(16));
        seats.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            public void afterTextChanged(android.text.Editable e) {
                int n;
                try { n = Integer.parseInt(e.toString().trim()); } catch (Exception x) { n = 0; }
                // The price this screen shows is the dollar price the booking will carry, so the
                // number on the button and the number in the document are the same number.
                totalValue.setText(n < 1 ? m.tripMoney(sel) : m.tripMoneyTimes(sel, n));
                // AR-20: a money button says the number it commits.
                go.setText(String.format(m.T("book_for_amount"),
                        n < 1 ? m.tripMoney(sel) : m.tripMoneyTimes(sel, n)));
                m.walkInLabel = go.getText().toString();
                if (m.walkInBar != null) m.walkInBar.setText(go.getText());
            }
        });

        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (m.busy) return;
                int n;
                try { n = Integer.parseInt(seats.getText().toString().trim()); } catch (Exception e) { n = 0; }
                if (n < 1 || n > 20) { m.toast(m.T("bad_seats")); return; }
                String nm = name.getText().toString().trim();
                if (nm.isEmpty()) { m.toast(m.T("name_lbl")); return; }
                // A number the app cannot turn into a full international one is refused here, not
                // stored half-written: WhatsApp and the guide both need the whole number.
                String typedPhone = phone.getText().toString().trim();
                if (!typedPhone.isEmpty() && Store.cleanPhone(typedPhone).isEmpty()) {
                    m.toast(m.T("bad_phone"));
                    return;
                }
                // The price may have moved while this screen was open. The booking itself is written
                // from the trip document inside the transaction, so it can never be booked at an old
                // price, but the number on screen must not be the old one either: show the new total
                // and let the desk read it before the tap that books.
                Store.Trip fresh = m.store.trip(walkTripId);
                if (fresh == null) { m.toast(m.T("bad_data")); return; }
                if (fresh.price != shownPrice[0]) {
                    shownPrice[0] = fresh.price;
                    totalValue.setText(n < 1 ? m.tripMoney(fresh) : m.tripMoneyTimes(fresh, n));
                    m.toast(m.T("walkin_price_changed"));
                    return;
                }
                m.busy = true;
                m.store.bookWalkIn(walkTripId, n, walkDate, nm, phone.getText().toString(),
                        pickup.getText().toString().trim(), m.li,
                        new CloudStore.Done<Store.Booking>() {
                    public void ok(Store.Booking b2) {
                        m.busy = false;
                        // The number stays on this device with the booking, whatever the server keeps.
                        if (b2 != null) m.store.saveLocalPhone(b2.id, phone.getText().toString());
                        walkTripId = ""; walkDate = "";
                        m.render();
                        // DS-23.2: a booking is not a payment. The sheet used to open by itself here and
                        // one stray tap recorded the whole remaining amount. Now it ends on the code.
                        if (b2 != null) m.bookingDoneSheet(b2);
                    }
                    public void fail(Exception e) { m.busy = false; m.showError(e); }
                });
            }
        });
        // The button is a pinned footer, not the last line of a long form: it is whole on the
        // first frame instead of half under the navigation bar.
        m.walkInAction = new Runnable() { public void run() { go.performClick(); } };
        m.walkInLabel = go.getText().toString();
    }


    /** ADM-10: the numbers the tourists call, and what this build is. */

    // ------------------------------------------------------------------ app settings (1.76)
    // One scrollable page, four sections, one save button. Every value here is written to
    // settings/config, and the page refuses to draw from a guess: it waits for that document.

    /** A 13sp/600 label, the field under it, and the last change line under that. */
    private static void cfgField(final MainActivity m, LinearLayout c, String label,
                                 EditText e, String metaLine) {
        c.addView(m.tv(label, 13, UiBase.NAVY, true), m.lp(14));
        c.addView(e, m.lp(6));
        c.addView(m.tv(metaLine == null ? "" : metaLine, 11, UiBase.MUTED, false), m.lp(4));
    }

    /** Always a line. No record is "—", so a missing record reads as missing, not as no feature. */
    private static String metaText(MainActivity m, CloudStore cs, String field) {
        Map<String,Object> mv = cs.configMeta().get(field);
        String by = "", at = "";
        if (mv != null) {
            if (mv.get("by") != null) by = String.valueOf(mv.get("by"));
            Object ts = mv.get("at");
            if (ts instanceof java.util.Date) {
                at = new SimpleDateFormat("d MMM yyyy, h:mm a", Locale.US).format((java.util.Date) ts);
            }
        }
        if (by.trim().isEmpty()) by = "\u2014";
        if (at.trim().isEmpty()) at = "\u2014";
        return String.format(Locale.US, m.T("cfg_last_change"), at, by);
    }

    static void appConfigScreen(final MainActivity m, LinearLayout b) {
        final CloudStore cs = m.store.cloud;
        final Runnable[] dirtyRun = new Runnable[1];
        if (cs == null || !cs.configLoaded()) {
            b.addView(m.tv(m.T("loading"), 14, UiBase.MUTED, false), m.lp(24));
            return;
        }
        // ---- 1. activity data, which used to live on its own card in حسابي
        b.addView(m.sectionHead(m.T("activity_lbl")), m.lp(4));
        activityCard(m, b);
        b.addView(new View(m), new LinearLayout.LayoutParams(1, m.dp(18)));

        // ---- 2. contact numbers: the editor that already validates every number keeps its own save
        b.addView(m.sectionHead(m.T("cfg_contacts")), m.lp(18));
        // The numbers are fields in this one form, not an editor with its own save: two primary
        // buttons on one page is how an admin saves one thing and loses the other.
        final LinearLayout cc = m.cardPlain(20, 20);
        final Map<String, EditText> cfs = new java.util.LinkedHashMap<String, EditText>();
        Map<String, String> cur = m.store.contacts();
        cc.addView(m.tv(m.T("biz_name"), 13, UiBase.NAVY, true));
        final EditText bizF = m.field(Store.DEFAULT_BUSINESS, false);
        bizF.setText(cur.get("business"));
        cc.addView(bizF, m.lp(6));
        for (String r : Store.CONTACT_ROLES) {
            cc.addView(m.tv(m.T("contact_" + r), 13, UiBase.NAVY, true), m.lp(14));
            final EditText e = m.field("+20 100 000 0000", false);
            e.setText(cur.get(r));
            e.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
            e.setTextDirection(View.TEXT_DIRECTION_LTR);
            cfs.put(r, e);
            cc.addView(e, m.lp(6));
            // The E.164 check moves with the field: a number the app cannot store says so here.
            final TextView err = m.tv(m.T("bad_phone_short"), 13, UiBase.RED, false);
            err.setVisibility(View.GONE);
            cc.addView(err, m.lp(4));
            e.addTextChangedListener(new android.text.TextWatcher() {
                boolean rewriting = false;
                public void beforeTextChanged(CharSequence x, int y, int z, int w) { }
                public void onTextChanged(CharSequence x, int y, int z, int w) { }
                public void afterTextChanged(android.text.Editable x) {
                    if (rewriting) return;
                    String raw = x.toString();
                    String clean = Store.cleanPhone(raw);
                    err.setVisibility(!raw.trim().isEmpty() && clean.isEmpty() ? View.VISIBLE : View.GONE);
                    String pretty = clean.isEmpty() ? raw : m.fmtPhone(clean);
                    if (!pretty.equals(raw)) {
                        rewriting = true;
                        e.setText(pretty);
                        e.setSelection(pretty.length());
                        rewriting = false;
                    }
                }
            });
        }
        b.addView(cc, m.lp(8));

        // ---- 3. booking
        b.addView(m.sectionHead(m.T("cfg_booking")), m.lp(18));
        final LinearLayout book = m.cardPlain(20, 20);
        final EditText chF = m.field("\u2014", false);
        chF.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        if (cs.cancelHours() > 0) chF.setText(String.valueOf(cs.cancelHours()));
        cfgField(m, book, m.T("cfg_cancel_hours"), chF, metaText(m, cs, "cancelHours"));
        final EditText capF = m.field("\u2014", false);
        capF.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        if (cs.adminDeviceCap() > 0) capF.setText(String.valueOf(cs.adminDeviceCap()));
        cfgField(m, book, m.T("cfg_device_cap"), capF, metaText(m, cs, "adminDeviceCap"));
        b.addView(book, m.lp(8));

        // ---- 4. notifications
        b.addView(m.sectionHead(m.T("cfg_notifs")), m.lp(18));
        final LinearLayout nc = m.cardPlain(20, 20);
        final boolean[] onVal = new boolean[]{cs.notificationsOn()};
        final Button onBtn = m.btn(cs.notificationsOn() ? m.T("cfg_notifs_on") : m.T("off"), cs.notificationsOn() ? UiBase.CORAL : UiBase.MUTED);
        onBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                onVal[0] = !onVal[0];
                onBtn.setText(onVal[0] ? m.T("cfg_notifs_on") : m.T("off"));
                onBtn.setBackgroundColor(onVal[0] ? UiBase.CORAL : UiBase.MUTED);
                if (dirtyRun[0] != null) dirtyRun[0].run();
            }
        });
        nc.addView(onBtn, m.lp(0));
        nc.addView(m.tv(metaText(m, cs, "notificationsOn"), 11, UiBase.MUTED, false), m.lp(4));
        b.addView(nc, m.lp(8));

        // ---- 5. update, last and tinted so it never reads like an everyday field
        b.addView(m.sectionHead(m.T("cfg_update")), m.lp(24));
        final LinearLayout up = m.cardPlain(20, 20);
        up.setBackgroundColor(0xFFFBEAEA);
        // What this phone is running, read from the build itself. Never from a stored value.
        TextView installed = m.tv(String.format(Locale.US, m.T("cfg_installed"),
                BuildConfig.VERSION_NAME, String.valueOf(BuildConfig.VERSION_CODE)), 15, UiBase.NAVY, true);
        up.addView(installed, m.lp(0));
        // Where the numbers below came from, said out loud instead of drawn as if current.
        String state;
        if (cs.configReadFailed()) state = m.T("cfg_read_failed");
        else if (cs.configAbsent()) state = m.T("cfg_absent");
        else if (cs.configFromCache() && cs.configReadAt() > 0) state = String.format(Locale.US,
                m.T("cfg_cached_at"), new SimpleDateFormat("d MMM yyyy, h:mm a", Locale.US).format(new java.util.Date(cs.configReadAt())));
        else state = "";
        if (!state.isEmpty()) {
            TextView st = m.tv(state, 12, 0xFFB26A00, false);
            up.addView(st, m.lp(6));
            TextView retry = m.tv(m.T("retry"), 13, UiBase.TEAL, true);
            retry.setPadding(0, m.dp(6), 0, m.dp(6));
            retry.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { cs.reloadConfig(); }
            });
            up.addView(retry, m.lp(2));
        }
        LinearLayout verRow = new LinearLayout(m);
        verRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout left = new LinearLayout(m);
        left.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lw = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        left.setLayoutParams(lw);
        final EditText nameF = m.field("\u2014", false);
        nameF.setText(cs.latestVersionName());
        left.addView(m.tv(m.T("cfg_version"), 13, UiBase.NAVY, true), m.lp(0));
        left.addView(nameF, m.lp(6));
        LinearLayout right = new LinearLayout(m);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rw = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rw.leftMargin = m.dp(10);
        right.setLayoutParams(rw);
        final EditText codeF = m.field("\u2014", false);
        codeF.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        if (cs.latestVersionCode() > 0) codeF.setText(String.valueOf(cs.latestVersionCode()));
        right.addView(m.tv(m.T("cfg_build"), 13, UiBase.NAVY, true), m.lp(0));
        right.addView(codeF, m.lp(6));
        verRow.addView(left); verRow.addView(right);
        up.addView(verRow, m.lp(0));
        String shownName = cs.latestVersionName() == null || cs.latestVersionName().trim().isEmpty() ? "\u2014" : cs.latestVersionName().trim();
        String shownCode = cs.latestVersionCode() > 0 ? String.valueOf(cs.latestVersionCode()) : "\u2014";
        up.addView(m.tv(String.format(Locale.US, m.T("cfg_version_hint"), shownName, shownCode), 11, UiBase.MUTED, false), m.lp(6));
        // The two boxes above are a release somebody typed in. This says who and when.
        String vmeta = metaText(m, cs, "latestVersionCode");
        if (cs.configMeta().get("latestVersionCode") == null) vmeta = metaText(m, cs, "latestVersionName");
        up.addView(m.tv(vmeta, 11, UiBase.MUTED, false), m.lp(4));
        final TextView amber = m.tv(m.T("cfg_old_build"), 11, 0xFFB26A00, false);
        amber.setVisibility(cs.latestVersionCode() > 0 && cs.latestVersionCode() <= BuildConfig.VERSION_CODE ? View.VISIBLE : View.GONE);
        up.addView(amber, m.lp(4));
        // إجباري من: the gate reads it, so the page has to be able to write it.
        final EditText minF = m.field("\u2014", false);
        minF.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        if (cs.minVersionCode() > 0) minF.setText(String.valueOf(cs.minVersionCode()));
        cfgField(m, up, m.T("cfg_min_version"), minF, metaText(m, cs, "minVersionCode"));
        final EditText noteF = m.field("", true);
        noteF.setText(cs.updateNote());
        cfgField(m, up, m.T("cfg_note"), noteF, metaText(m, cs, "updateNote"));
        b.addView(up, m.lp(8));

        // ---- 6. the app itself: the facts the desk asks about this phone, under the version row
        b.addView(m.sectionHead(m.T("settings_app")), m.lp(18));
        LinearLayout appc = m.cardPlain(0, 4);
        srow(m, appc, m.T("currency_lbl"), "USD");
        appc.addView(sdiv(m));
        String vcode = BuildConfig.VERSION_CODE > 0 ? " (" + BuildConfig.VERSION_CODE + ")" : "";
        srow(m, appc, m.T("version_word"), m.appVersion() + vcode);
        appc.addView(sdiv(m));
        if (cs != null) {
            srow(m, appc, m.T("session_reads"), m.nd(String.valueOf(cs.sessionReads())));
        }
        b.addView(appc, m.lp(8));

        // ---- the one save button lives in the pinned footer, not in the scroll
        m.cfgSaveEnabled = false;
        m.cfgSaveBtn = null;
        final LinearLayout undoRow = new LinearLayout(m);
        undoRow.setOrientation(LinearLayout.HORIZONTAL);
        undoRow.setVisibility(View.GONE);
        b.addView(undoRow, m.lp(8));
        final android.text.TextWatcher tw = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int x, int y, int z) { }
            public void onTextChanged(CharSequence a, int x, int y, int z) { }
            public void afterTextChanged(android.text.Editable a) { if (dirtyRun[0] != null) dirtyRun[0].run(); }
        };
        nameF.addTextChangedListener(tw); codeF.addTextChangedListener(tw);
        bizF.addTextChangedListener(tw);
        for (EditText ce : cfs.values()) ce.addTextChangedListener(tw);
        chF.addTextChangedListener(tw); capF.addTextChangedListener(tw); noteF.addTextChangedListener(tw);
        dirtyRun[0] = new Runnable() {
            public void run() {
                boolean d = !nameF.getText().toString().trim().equals(cs.latestVersionName())
                        || !codeF.getText().toString().trim().equals(String.valueOf(cs.latestVersionCode()))
                        || !chF.getText().toString().trim().equals(String.valueOf(cs.cancelHours()))
                        || !capF.getText().toString().trim().equals(String.valueOf(cs.adminDeviceCap()))
                        || !minF.getText().toString().trim().equals(String.valueOf(cs.minVersionCode()))
                        || !noteF.getText().toString().trim().equals(cs.updateNote() == null ? "" : cs.updateNote().trim())
                        || onVal[0] != cs.notificationsOn();
                // a changed phone number is a change too, or the button lies about it
                boolean cdiff = !bizF.getText().toString().trim().equals(m.store.contacts().get("business"));
                for (String r : Store.CONTACT_ROLES) {
                    if (!Store.cleanPhone(cfs.get(r).getText().toString()).equals(m.store.contacts().get(r))) cdiff = true;
                }
                d = d || cdiff;
                cfgEnable(m, d);
            }
        };
        // typing a version must warn while typing, not after saving
        codeF.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int x, int y, int z) { }
            public void onTextChanged(CharSequence a, int x, int y, int z) { }
            public void afterTextChanged(android.text.Editable a) {
                int v = num(a.toString(), 0);
                amber.setVisibility(v > 0 && v <= BuildConfig.VERSION_CODE ? View.VISIBLE : View.GONE);
            }
        });

        final boolean[] saving = new boolean[]{false};
        final Runnable[] commit = new Runnable[1];
        commit[0] = new Runnable() {
            public void run() {
                if (saving[0]) return;
                final Map<String,Object> fields = new java.util.LinkedHashMap<String,Object>();
                String nm = nameF.getText().toString().trim();
                int cd = num(codeF.getText().toString(), cs.latestVersionCode());
                int chv = num(chF.getText().toString(), cs.cancelHours());
                int capv = num(capF.getText().toString(), cs.adminDeviceCap());
                String note = noteF.getText().toString().trim();
                int minv = num(minF.getText().toString(), cs.minVersionCode());
                if (!nm.equals(cs.latestVersionName())) fields.put("latestVersionName", nm);
                if (cd != cs.latestVersionCode()) fields.put("latestVersionCode", Integer.valueOf(cd));
                if (chv != cs.cancelHours()) fields.put("cancelHours", Integer.valueOf(chv));
                if (capv != cs.adminDeviceCap()) fields.put("adminDeviceCap", Integer.valueOf(capv));
                if (onVal[0] != cs.notificationsOn()) fields.put("notificationsOn", Boolean.valueOf(onVal[0]));
                if (minv != cs.minVersionCode()) fields.put("minVersionCode", Integer.valueOf(minv));
                if (!note.equals(cs.updateNote() == null ? "" : cs.updateNote().trim())) fields.put("updateNote", note);
                // the old values, so تراجع can put them back without asking again
                final Map<String,Object> prev = new java.util.LinkedHashMap<String,Object>();
                prev.put("latestVersionName", cs.latestVersionName());
                prev.put("latestVersionCode", Integer.valueOf(cs.latestVersionCode()));
                prev.put("cancelHours", Integer.valueOf(cs.cancelHours()));
                prev.put("adminDeviceCap", Integer.valueOf(cs.adminDeviceCap()));
                prev.put("notificationsOn", Boolean.valueOf(cs.notificationsOn()));
                prev.put("minVersionCode", Integer.valueOf(cs.minVersionCode()));
                prev.put("updateNote", cs.updateNote() == null ? "" : cs.updateNote());
                final Map<String, String> cm = new java.util.LinkedHashMap<String, String>();
                for (String r : Store.CONTACT_ROLES) {
                    String n = Store.cleanPhone(cfs.get(r).getText().toString());
                    if (n.isEmpty()) { m.toast(m.T("contacts_bad")); return; }
                    cm.put(r, n);
                }
                String bname = bizF.getText().toString().trim();
                if (bname.isEmpty()) { m.toast(m.T("contacts_bad")); return; }
                cm.put("business", bname);
                boolean cChanged = !cm.equals(m.store.contacts());
                if (fields.isEmpty() && !cChanged) return;
                saving[0] = true;
                cfgEnable(m, false);
                final Runnable writeCfg = new Runnable() {
                    public void run() {
                        if (fields.isEmpty()) { saving[0] = false; m.toast(m.T("cfg_saved")); m.render(); return; }
                        cs.saveConfig(fields, "admin", new CloudStore.Done<Void>() {
                            public void ok(Void x) {
                                saving[0] = false;
                                m.toast(m.T("cfg_saved"));
                                showUndo(m, undoRow, cs, prev);
                                m.render();
                            }
                            public void fail(Exception e) {
                                saving[0] = false;
                                cfgEnable(m, true);
                                m.showError(e);
                            }
                        });
                    }
                };
                if (cChanged) {
                    m.store.setContacts(cm, new CloudStore.Done<Void>() {
                        public void ok(Void x) { writeCfg.run(); }
                        public void fail(Exception e) {
                            saving[0] = false;
                            cfgEnable(m, true);
                            m.showError(e);
                        }
                    });
                } else writeCfg.run();
            }
        };

        m.cfgSaveAction = new Runnable() {
            public void run() {
                if (saving[0]) return;
                int chv = num(chF.getText().toString(), cs.cancelHours());
                int capv = num(capF.getText().toString(), cs.adminDeviceCap());
                String nm = nameF.getText().toString().trim();
                int minv = num(minF.getText().toString(), cs.minVersionCode());
                // a gate that closes the app on other people is never a silent save
                if (minv > cs.minVersionCode() && minv > 0) {
                    String what = nameF.getText().toString().trim();
                    if (what.length() == 0) what = String.valueOf(minv);
                    ask(m, String.format(Locale.US, m.T("cfg_confirm_min"), "v" + what), m.T("cfg_yes_close"), commit[0]);
                    return;
                }
                // only three things are worth a question, and this page carries two of them
                if (onVal[0] != cs.notificationsOn() && !onVal[0]) {
                    ask(m, m.T("cfg_confirm_off"), m.T("cfg_yes_off"), commit[0]);
                    return;
                }
                if (capv < cs.adminDeviceCap()) {
                    ask(m, String.format(Locale.US, m.T("cfg_confirm_cap"), String.valueOf(cs.adminDeviceCap()), String.valueOf(capv)), m.T("cfg_yes"), commit[0]);
                    return;
                }
                // a link that 404s is a broken update for every device: check it before saving
                if (!nm.isEmpty() && !nm.equals(cs.latestVersionName())) {
                    checkLink(m, nm, commit[0]);
                    return;
                }
                commit[0].run();
            }
        };
    }

    /** One place that decides whether the pinned save button is live. */
    static void cfgEnable(MainActivity m, boolean on) {
        m.cfgSaveEnabled = on;
        if (m.cfgSaveBtn != null) {
            m.cfgSaveBtn.setEnabled(on);
            m.cfgSaveBtn.setAlpha(on ? 1f : 0.5f);
        }
    }

    private static int num(String s, int fallback) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return fallback; }
    }

    /** A yes/no the admin can back out of, with the result stated in the question. */
    private static void ask(final MainActivity m, String msg, String yes, final Runnable then) {
        final Dialog d = new Dialog(m);
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(20), m.dp(20), m.dp(20), m.dp(16));
        c.setBackgroundColor(0xFFFFFFFF);
        c.addView(m.tv(msg, 15, UiBase.NAVY, false));
        Button go = m.btn(yes, UiBase.RED);
        c.addView(go, m.lp(18));
        Button back = m.btn(m.T("back"), UiBase.MUTED);
        c.addView(back, m.lp(8));
        go.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); then.run(); } });
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        d.setContentView(c);
        d.show();
    }

    /** HEAD on the download link the update dialog would hand out. */
    private static void checkLink(final MainActivity m, final String name, final Runnable then) {
        final String url = Update.url(name);
        new Thread(new Runnable() {
            public void run() {
                boolean ok = false;
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setRequestMethod("HEAD");
                    c.setInstanceFollowRedirects(true);
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.connect();
                    ok = c.getResponseCode() == 200;
                    c.disconnect();
                } catch (Exception e) { ok = false; }
                final boolean good = ok;
                m.runOnUiThread(new Runnable() {
                    public void run() {
                        if (good) then.run();
                        else m.toast(m.T("cfg_link_missing"));
                    }
                });
            }
        }).start();
    }

    /** Five seconds to take it back, and the write back carries its own meta. */
    private static void showUndo(final MainActivity m, LinearLayout row, final CloudStore cs, final Map<String,Object> prev) {
        row.removeAllViews();
        row.setVisibility(View.VISIBLE);
        Button u = m.btn(m.T("cfg_undo"), UiBase.MUTED);
        u.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                row.setVisibility(View.GONE);
                cs.saveConfig(prev, "admin", new CloudStore.Done<Void>() {
                    public void ok(Void x) { m.render(); }
                    public void fail(Exception e) { m.showError(e); }
                });
            }
        });
        row.addView(u);
        row.postDelayed(new Runnable() { public void run() { row.setVisibility(View.GONE); } }, 5000);
    }

    static void settingsScreen(final MainActivity m, LinearLayout b) {
        // 1.76: the settings page is its own screen, and this is the only way in from حسابي.
        Button openCfg = m.btn(m.T("app_settings"), UiBase.CORAL);
        openCfg.setMinHeight(m.dp(54));
        openCfg.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { m.go("appcfg"); }
        });
        b.addView(openCfg, m.lp(4));
        b.addView(m.sectionHead(m.T("settings_biz")), m.lp(16));
        m.contactsEditor(b);
        b.addView(m.sectionHead(m.T("settings_app")), m.lp(12));
        // DS-9: read-only facts are 56dp rows with a 1dp hairline between them.
        LinearLayout c = m.cardPlain(0, 4);
        srow(m, c, m.T("currency_lbl"), "USD");
        c.addView(sdiv(m));
        srow(m, c, m.T("version_word"), m.appVersion());
        b.addView(c, m.lp(0));
        // The sample notifications: the desk's own list only, nothing is sent to anybody else.
        // To retire it, delete this one block and the testNotifs() method.
        b.addView(m.sectionHead(m.T("test_notifs")), m.lp(12));
        LinearLayout tc = m.cardPlain(0, 12);
        tc.addView(m.tv(m.T("test_notifs_note"), 13, MainActivity.MUTED, false));
        Button send = m.btn(m.T("test_notifs"), MainActivity.NAVY);
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { testNotifs(m, 0); }
        });
        tc.addView(send, m.lp(10));
        Button send4 = m.btn(m.T("test_notifs_more"), MainActivity.NAVY);
        send4.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { testNotifs(m, 10); }
        });
        tc.addView(send4, m.lp(8));
        b.addView(tc, m.lp(0));
    }

    /**
     * Fourteen sample notifications, one every three seconds: the ten push shapes the worker sends
     * plus the four cases the log adds. Written into the desk's own list only, with TEST everywhere
     * and no real money. Delete this method and its block above to retire the button.
     */
    static void testNotifs(final MainActivity m, final int from) {
        if (m.store.cloud == null) { m.toast(m.T("price_offline")); return; }
        // type, title key, code, trip - the same shapes the worker writes, with TEST everywhere.
        final String[][] shapes = {
            {"booking",      "notif_new_t",        "TEST01", "TEST TRIP"},
            {"cancel",       "notif_cancel_t",     "TEST02", "TEST TRIP"},
            {"pay",          "notif_pay_t",        "TEST03", "TEST TRIP"},
            {"review",       "notif_review_t",     "TEST04", "TEST TRIP"},
            {"full",         "notif_full_t",       "TEST05", "TEST TRIP"},
            {"cancel_you",   "notif_cancel_you_t", "TEST06", "TEST TRIP"},
            {"trip_change",  "notif_trip_change_t","TEST07", "TEST TRIP"},
            {"chat_reply",   "notif_chat_t",       "TEST08", "TEST TRIP"},
            {"pickup",       "notif_pickup_t",     "TEST09", "TEST TRIP"},
            {"trip_time",    "notif_trip_time_t",  "TEST10", "TEST TRIP"},
            {"trip_new",     "notif_trip_new_t",   "TEST11", "TEST TRIP"},
            {"trip_moved",   "notif_move_t",       "TEST12", "TEST TRIP"},
            {"support_new",  "notif_support_new_t","TEST13", "TEST TRIP"},
            {"refund",       "notif_refund_t",     "TEST14", "TEST TRIP"}
        };
        // Ten shapes in one press, the other four in the next: two seconds apart, so the phone
        // shows them one after another without asking anyone to watch it for a minute.
        final int upto = Math.min(shapes.length, from + 10);
        for (int i = from; i < upto; i++) {
            final String[] sh = shapes[i];
            final int idx = i;
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                public void run() {
                    java.util.Map<String,Object> args = new java.util.HashMap<String,Object>();
                    args.put("name", "TEST");
                    args.put("code", sh[2]);
                    args.put("trip", sh[3]);
                    args.put("amount", "0");
                    args.put("cur", "USD");
                    java.util.Map<String,Object> n = new java.util.HashMap<String,Object>();
                    n.put("type", sh[0]);
                    n.put("role", m.store.cloud != null && m.store.cloud.isAdmin() ? "admin" : "tourist");
                    n.put("refId", sh[2]);
                    n.put("titleKey", sh[1]);
                    n.put("args", args);
                    n.put("test", true);
                    n.put("needsReply", false);
                    // One bucket per sample, so pressing the button twice replaces the rows instead
                    // of doubling them: the same dedupe rule the real writer follows.
                    m.store.cloud.writeNotif(n, "test|" + sh[0] + "|" + idx);
                    // Ungrouped: the samples must stand as separate lines, not fold into one summary.
                    Notif.post(m, m.T("test_notifs"), sh[2] + " \u00B7 " + sh[3],
                            7000 + idx, Notif.CH_NEWS, null, false);
                }
            }, (i - from) * 2000L);
        }
        m.toast(m.T("test_notifs_done"));
    }

    /** One read-only row: a 13sp muted label and its 15sp bold value, on a 56dp line. */
    static void srow(MainActivity m, LinearLayout c, String label, String value) {
        LinearLayout r = m.plainRow();
        r.addView(m.atStart(m.tv(label, 13, MainActivity.MUTED, false)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(m.atEnd(m.tv(value, 15, MainActivity.INK, true)));
        if (m.rtl()) m.mirrorRow(r);
        c.addView(r);
    }


    static View sdiv(MainActivity m) {
        View v = new View(m);
        v.setBackgroundColor(0xFFEDE6D6);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(1));
        p.leftMargin = m.dp(16);
        p.rightMargin = m.dp(16);
        v.setLayoutParams(p);
        return v;
    }



    /**
     * Time, a dot and a count as three views. One bidi string reordered itself differently on every
     * row, so the same line read two ways on the same screen. Each piece is its own view and the
     * clock is isolated, which leaves the layout direction to do the flipping.
     */
    static LinearLayout metaRow(final MainActivity m, String clock, String count) {
        LinearLayout row = new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(m.tv(m.ltrBlock(clock), 13, 0xFF4A5560, false));
        row.addView(m.tv("  \u00b7  ", 13, 0xFF4A5560, false));
        row.addView(m.tv(count, 13, 0xFF4A5560, false));
        return row;
    }
}
