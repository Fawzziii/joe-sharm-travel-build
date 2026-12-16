package com.joesharm.travel;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Build 18 blocks that live outside MainActivity: the itinerary timeline, the photo strip and its
 * full-screen view, the articles list and article page, the FAQ, the packing list, favourites,
 * the two-currency price line, the last-three-seats badge, the map and WhatsApp share buttons.
 * Every helper reaches back into MainActivity for the shared type scale, spacing and colours.
 */
class Extras {
    static final int GOLD = 0xFFC8A24A;
    /** The same gold, darkened for text: 4.5:1 on sand and white instead of 2.2:1. */
    static final int GOLD_TEXT = 0xFF8A6A1E;
    static final int LINE = 0x220A1F33;

    private Extras() {}

    // ---------- shared pieces ----------

    static LinearLayout cardBox(MainActivity m, int pad) {
        LinearLayout c = new LinearLayout(m);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(m.dp(pad), m.dp(pad), m.dp(pad), m.dp(pad));
        c.setBackground(m.round(0xFFFFFFFF, 20));
        c.setElevation(m.dp(2));
        return c;
    }

    static TextView sectionTitle(MainActivity m, String text) {
        TextView t = m.tv(text, 13, MainActivity.TEAL, true);
        t.setLetterSpacing(0.06f);
        t.setAllCaps(true);
        t.setGravity(m.rtl() ? Gravity.RIGHT : Gravity.LEFT);
        return t;
    }

    static void section(MainActivity m, LinearLayout b, String text) {
        b.addView(sectionTitle(m, text), m.lp(18));
    }

    // ---------- money in two currencies ----------

    /** The EGP line that sits under the chosen-currency price. Empty when the viewer already reads EGP. */
    static String egpLine(MainActivity m, long eur) {
        if ("EGP".equals(m.curCode())) return "";
        double r = m.rateOf("EGP");
        if (r <= 0) r = 50.0;
        long v = Math.round(eur * r);
        return "\u2248 " + m.amountWithCode(v, "EGP");
    }

    // ---------- last three seats ----------

    /** Gold flag on the card photo when the next departure has three seats or fewer left. */
    static void seatsBadge(MainActivity m, FrameLayout ph, Store.Trip t) {
        List<Store.Departure> ds = m.store.departures(t.id);
        if (ds.isEmpty()) return;
        int left = ds.get(0).seatsLeft;
        if (left <= 0 || left > 3) return;
        TextView b = m.chip(m.T("last3"), GOLD, MainActivity.NAVY, 11);
        b.setSingleLine(true);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | (m.rtl() ? Gravity.LEFT : Gravity.RIGHT));
        p.topMargin = m.dp(8);
        p.leftMargin = m.dp(8);
        p.rightMargin = m.dp(8);
        ph.addView(b, p);
    }

    // ---------- favourites ----------

    static List<String> favs(MainActivity m) {
        List<String> out = new ArrayList<String>();
        String s = m.sp.getString("favs", "");
        if (s == null) return out;
        for (String x : s.split(",")) if (!x.trim().isEmpty()) out.add(x.trim());
        return out;
    }

    static boolean isFav(MainActivity m, String id) {
        return favs(m).contains(id);
    }

    static void toggleFav(MainActivity m, String id) {
        List<String> f = favs(m);
        if (f.contains(id)) f.remove(id); else f.add(id);
        StringBuilder sb = new StringBuilder();
        for (String x : f) { if (sb.length() > 0) sb.append(","); sb.append(x); }
        m.sp.edit().putString("favs", sb.toString()).apply();
        m.render();
    }

    // ---------- itinerary ----------

    /** The admin's own programme, "time|title|detail" per line; null when the trip has none. */
    static String[][] planRows(Store.Trip t, int li) {
        if (t == null || t.plan == null || t.plan.trim().isEmpty()) return null;
        java.util.List<String[]> out = new java.util.ArrayList<String[]>();
        for (String raw : t.plan.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String[] parts = line.split("\\|", -1);
            String a = parts.length > 0 ? parts[0].trim() : "";
            String b = parts.length > 1 ? parts[1].trim() : "";
            String c = parts.length > 2 ? parts[2].trim() : "";
            if (a.isEmpty() && b.isEmpty() && c.isEmpty()) continue;
            if (b.isEmpty() && !a.isEmpty()) { b = a; a = ""; }
            out.add(new String[]{a, b, c});
        }
        if (out.isEmpty()) return null;
        return out.toArray(new String[0][]);
    }

    static void itinerary(MainActivity m, LinearLayout b, Store.Trip t) {
        String[][] rows = planRows(t, m.li);
        if (rows == null) rows = TripContent.plan(t.id, m.li);
        if (rows == null || rows.length == 0) return;
        section(m, b, m.T("itinerary"));
        LinearLayout c = cardBox(m, 16);
        for (int i = 0; i < rows.length; i++) {
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.TOP);
            TextView dot = m.tv("\u25CF", 10, GOLD_TEXT, true);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(m.dp(20),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            dl.topMargin = m.dp(2);
            row.addView(dot, dl);
            LinearLayout col = new LinearLayout(m);
            col.setOrientation(LinearLayout.VERTICAL);
            if (rows[i].length > 0 && !rows[i][0].isEmpty())
                col.addView(m.tv(rows[i][0], 13, GOLD_TEXT, true));
            if (rows[i].length > 1) {
                TextView tt = m.tv(rows[i][1], 15, MainActivity.INK, true);
                col.addView(tt, m.lp(2));
            }
            if (rows[i].length > 2 && !rows[i][2].isEmpty()) {
                TextView dd = m.tv(rows[i][2], 13, MainActivity.MUTED, false);
                dd.setLineSpacing(0, 0.95f);
                col.addView(dd, m.lp(3));
            }
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (m.rtl()) m.mirrorRow(row);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rl.bottomMargin = m.dp(i == rows.length - 1 ? 0 : 14);
            c.addView(row, rl);
        }
        b.addView(c, m.lp(8));
    }

    // ---------- photo strip and full screen ----------

    static void gallery(MainActivity m, LinearLayout b, Store.Trip t) {
        List<String> ph = t.photos();
        if (ph.size() < 2) return;
        section(m, b, m.T("gallery"));
        HorizontalScrollView hs = new HorizontalScrollView(m);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(m);
        for (int i = 0; i < ph.size(); i++) {
            final String src = ph.get(i);
            FrameLayout cell = new FrameLayout(m);
            RoundedImage im = new RoundedImage(m);
            im.setSource(src, m.dp(14), false);
            cell.addView(im, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            cell.setElevation(m.dp(1));
            cell.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { fullPhoto(m, src); }
            });
            // A9-06: 120x90 with an 8dp gap, so the next photo peeks and the row reads as a strip.
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(m.dp(120), m.dp(90));
            cl.rightMargin = m.dp(8);
            row.addView(cell, cl);
        }
        hs.addView(row);
        b.addView(hs, m.lp(8));
    }

    static void fullPhoto(MainActivity m, String src) {
        Dialog d = new Dialog(m, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout f = new FrameLayout(m);
        f.setBackgroundColor(Color.BLACK);
        RoundedImage im = new RoundedImage(m);
        im.setSource(src, 0, false);
        f.addView(im, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        f.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { }
        });
        d.setContentView(f);
        d.show();
    }

    // ---------- map and WhatsApp ----------

    static void mapButton(MainActivity m, LinearLayout b, Store.Trip t) {
        String meet = t.meet(m.li);
        if (meet == null || meet.trim().isEmpty()) return;
        Button btn = m.btn(m.T("open_map"), MainActivity.NAVY);
        btn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openMap(m, t.meet(m.li)); }
        });
        b.addView(btn, m.lp(10));
    }

    static void openMap(MainActivity m, String where) {
        try {
            m.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(where))));
        } catch (Exception e) { android.util.Log.w("JSExtras", "could not open the maps app for the pickup place", e); }
    }

    static void openWhatsApp(MainActivity m, String number, String msg) {
        if (number == null) return;
        String digits = Store.cleanPhone(number);
        if (digits.isEmpty()) return;
        String url = "https://wa.me/" + digits + (msg == null || msg.isEmpty() ? "" : "?text=" + Uri.encode(msg));
        try {
            m.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) { android.util.Log.w("JSExtras", "could not open the link", e); }
    }

    /** The share text that goes out on WhatsApp: what the trip is, when, and the price. */
    static String shareText(MainActivity m, Store.Trip t) {
        StringBuilder sb = new StringBuilder();
        sb.append(t.title(m.li));
        String when = Dates.fmt(t.nextStart(), MainActivity.LN[m.li]);
        if (when != null && !when.isEmpty()) sb.append("\n").append(when);
        sb.append("\n").append(m.money(t.price)).append(" ").append(m.T("per_person"));
        sb.append("\n").append(m.T("book_in_app"));
        sb.append("\nJoe Sharm Travel");
        return sb.toString();
    }

    /** The public link for one trip. The same host the app's App Link filter names. */
    static final String WEB_HOST = "joe-sharm-travel-demo.web.app";

    static String tripLink(String tripId) {
        return "https://" + WEB_HOST + "/trip/" + tripId;
    }

    static Button shareButton(MainActivity m, final Store.Trip t) {
        Button b = m.btn(m.T("share_wa"), MainActivity.GREENOK);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT, shareText(m, t));
                try {
                    i.setPackage("com.whatsapp");
                    m.startActivity(i);
                } catch (Exception e) {
                    i.setPackage(null);
                    m.startActivity(Intent.createChooser(i, m.T("share")));
                }
            }
        });
        return b;
    }

    // ---------- FAQ ----------

    static void faq(MainActivity m, LinearLayout b) {
        for (int i = 0; i < TripContent.FAQ_COUNT; i++) {
            LinearLayout c = cardBox(m, 14);
            LinearLayout head = new LinearLayout(m);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView q = m.tv(TripContent.faqQ(i, m.li), 15, MainActivity.INK, true);
            q.setLineSpacing(0, 0.9f);
            head.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final TextView sign = m.tv("+", 20, GOLD_TEXT, true);
            head.addView(sign, new LinearLayout.LayoutParams(m.dp(24), ViewGroup.LayoutParams.WRAP_CONTENT));
            if (m.rtl()) m.mirrorRow(head);
            c.addView(head);
            final TextView a = m.tv(TripContent.faqA(i, m.li), 15, MainActivity.MUTED, false);
            a.setLineSpacing(0, 1.0f);
            a.setVisibility(View.GONE);
            c.addView(a, m.lp(10));
            final LinearLayout cardRef = c;
            m.tap(head, new Runnable() { public void run() {
                boolean open = a.getVisibility() == View.VISIBLE;
                a.setVisibility(open ? View.GONE : View.VISIBLE);
                sign.setText(open ? "+" : "\u2212");
                cardRef.requestLayout();
            } });
            b.addView(c, m.lp(10));
        }
    }

    // ---------- packing list ----------

    static void packing(MainActivity m, LinearLayout b, Store.Trip t) {
        section(m, b, m.T("packing"));
        String[] items = TripContent.packing(Store.catOf(t), m.li);
        LinearLayout c = cardBox(m, 16);
        // A9-05: a bulleted list. Nothing here is a task to tick before booking, and a 39dp
        // checkbox was smaller than a finger anyway.
        for (int i = 0; i < items.length; i++) {
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(m.dp(32));
            View dot = new View(m);
            android.graphics.drawable.GradientDrawable dg = new android.graphics.drawable.GradientDrawable();
            dg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            dg.setColor(0xFFC8A24A);
            dot.setBackground(dg);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(m.dp(4), m.dp(4));
            dl.leftMargin = m.dp(2); dl.rightMargin = m.dp(12);
            row.addView(dot, dl);
            TextView line = m.tv(items[i], 15, MainActivity.INK, false);
            row.addView(line, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (m.rtl()) m.mirrorRow(row);
            c.addView(row);
        }
        b.addView(c, m.lp(8));
    }

    // ---------- articles ----------

    static void articles(MainActivity m, LinearLayout b) {
        TextView intro = m.tv(m.T("articles_intro"), 15, MainActivity.MUTED, false);
        intro.setLineSpacing(0, 1.0f);
        intro.setGravity(m.rtl() ? Gravity.RIGHT : Gravity.LEFT);
        b.addView(intro, m.lp(10));
        for (String id : TripContent.ARTICLE_IDS) {
            final String fid = id;
            LinearLayout c = cardBox(m, 14);
            c.addView(m.tv(TripContent.articleKicker(id, m.li), 12, GOLD_TEXT, true));
            TextView t = m.tv(TripContent.articleTitle(id, m.li), 20, MainActivity.INK, true);
            t.setLineSpacing(0, 0.9f);
            c.addView(t, m.lp(6));
            c.addView(m.tv(m.T("read_more"), 13, MainActivity.CORAL, true), m.lp(8));
            m.tap(c, new Runnable() { public void run() { m.openArticle(fid); } });
            b.addView(c, m.lp(12));
        }
    }

    static void article(MainActivity m, LinearLayout b, String id) {
        b.addView(m.tv(TripContent.articleKicker(id, m.li), 12, GOLD_TEXT, true), m.lp(4));
        TextView t = m.tv(TripContent.articleTitle(id, m.li), 24, MainActivity.INK, true);
        t.setLineSpacing(0, 0.9f);
        b.addView(t, m.lp(10));
        String body = TripContent.articleBody(id, m.li);
        String[] paras = body.split("\n\n");
        for (int i = 0; i < paras.length; i++) {
            if (paras[i].trim().isEmpty()) continue;
            TextView p = m.tv(paras[i].trim(), 15, MainActivity.INK, false);
            p.setLineSpacing(0, 1.05f);
            b.addView(p, m.lp(12));
        }
    }

    // ---------- build 18 part 2: near me, compare, the guide card, referral, support ----------

    /** On: the chat reads and writes support/{uid}/messages, live. Off falls back to WhatsApp only. */
    static final boolean SUPPORT_ON = true;

    static double[] destOf(Store.Trip t) {
        String cat = Store.catOf(t);
        if ("sea-excursions".equals(cat)) return new double[]{27.7300, 34.2500};
        if ("safari-excursions".equals(cat)) return new double[]{27.9700, 34.3600};
        if ("adventures-trips".equals(cat)) return new double[]{27.8600, 34.3000};
        if ("spa-turkish-bath".equals(cat)) return new double[]{27.9100, 34.3300};
        return new double[]{27.9157, 34.3300};
    }

    static double km(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1), dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    static String kmLine(MainActivity m, Store.Trip t, double[] me) {
        if (me == null) return "";
        double[] d = destOf(t);
        return m.nd(String.valueOf(Math.round(km(me[0], me[1], d[0], d[1])))) + " " + m.T("near_km");
    }

    // ---------- compare two trips ----------

    static void comparePicker(MainActivity m, final Store.Trip a) {
        LinearLayout f = new LinearLayout(m);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(m.dp(20), m.dp(18), m.dp(20), m.dp(8));
        f.addView(m.tv(m.T("compare_pick"), 20, MainActivity.NAVY, true));
        android.widget.ScrollView sv = new android.widget.ScrollView(m);
        LinearLayout list = new LinearLayout(m);
        list.setOrientation(LinearLayout.VERTICAL);
        Store.User u = m.store.session();
        for (final Store.Trip t : m.store.trips()) {
            if (t.id.equals(a.id)) continue;
            if (!m.tripVisible(t, u)) continue;
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(m.dp(4), m.dp(12), m.dp(4), m.dp(12));
            TextView nm = m.tv(t.title(m.li), 15, MainActivity.INK, true);
            row.addView(nm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(m.tv(m.money(t.price), 13, MainActivity.NAVY, true));
            m.tap(row, new Runnable() { public void run() {
                m.openCompare(a.id, t.id);
            } });
            list.addView(row);
            View line = new View(m);
            line.setBackgroundColor(LINE);
            list.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(1)));
        }
        sv.addView(list);
        f.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(320)));
        final Dialog d = m.sheet(f);
        Button close = m.btn(m.T("close"), MainActivity.NAVY);
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        f.addView(close, m.lp(10));
        d.show();
    }

    static void compare(MainActivity m, LinearLayout b, Store.Trip a, Store.Trip c) {
        LinearLayout head = new LinearLayout(m);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(m);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(m.tv(a.title(m.li), 15, MainActivity.INK, true));
        left.addView(m.tv(m.money(a.price), 15, MainActivity.NAVY, true), m.lp(4));
        LinearLayout right = new LinearLayout(m);
        right.setOrientation(LinearLayout.VERTICAL);
        right.addView(m.tv(c.title(m.li), 15, MainActivity.INK, true));
        right.addView(m.tv(m.money(c.price), 15, MainActivity.NAVY, true), m.lp(4));
        head.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        b.addView(head, m.lp(6));
        row(m, b, m.T("cmp_duration"), m.T(a.durKey), m.T(c.durKey));
        row(m, b, m.T("cmp_level"), m.T(a.lvlKey), m.T(c.lvlKey));
        row(m, b, m.T("cmp_rating"), m.ratingText(a), m.ratingText(c));
        row(m, b, m.T("cmp_seats"), seats(m, a), seats(m, c));
        row(m, b, m.T("cmp_next"), Dates.fmt(a.nextStart(), MainActivity.LN[m.li]), Dates.fmt(c.nextStart(), MainActivity.LN[m.li]));
        row(m, b, m.T("cmp_egp"), egpLine(m, a.price), egpLine(m, c.price));
    }

    static String seats(MainActivity m, Store.Trip t) {
        List<Store.Departure> ds = m.store.departures(t.id);
        if (ds.isEmpty()) return "\u2014";
        return m.nd(String.valueOf(ds.get(0).seatsLeft));
    }

    static void row(MainActivity m, LinearLayout b, String label, String x, String y) {
        LinearLayout r = new LinearLayout(m);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, m.dp(10), 0, m.dp(10));
        TextView l = m.tv(label, 12, MainActivity.MUTED, false);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f));
        TextView a1 = m.tv(x == null || x.isEmpty() ? "\u2014" : x, 13, MainActivity.INK, true);
        r.addView(a1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f));
        TextView a2 = m.tv(y == null || y.isEmpty() ? "\u2014" : y, 13, MainActivity.INK, true);
        r.addView(a2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f));
        b.addView(r);
        View line = new View(m);
        line.setBackgroundColor(LINE);
        b.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.dp(1)));
    }

    // ---------- the guide card ----------

    static void guideCard(MainActivity m, LinearLayout b, Store.Trip t) {
        String company = t.companyId == null ? "" : t.companyId;
        String name = company.contains("@") ? company.substring(0, company.indexOf('@')) : "";
        if (name.trim().isEmpty()) name = "Joe Sharm Travel";
        if (t.guideName != null && !t.guideName.trim().isEmpty()) name = t.guideName.trim();
        int cnt = 0;
        double sum = 0;
        for (Store.Trip x : m.store.trips()) {
            if (!company.equals(x.companyId)) continue;
            int c = m.store.reviewCount(x.id);
            if (c > 0) { sum += m.store.avgRating(x.id) * c; cnt += c; }
        }
        section(m, b, m.T("guide"));
        LinearLayout c = cardBox(m, 14);
        LinearLayout row = new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView av = m.tv(name.substring(0, 1).toUpperCase(), 20, MainActivity.NAVY, true);
        av.setGravity(Gravity.CENTER);
        av.setBackground(m.round(0x33C8A24A, 40));
        row.addView(av, new LinearLayout.LayoutParams(m.dp(48), m.dp(48)));
        LinearLayout col = new LinearLayout(m);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(m.dp(12), 0, 0, 0);
        col.addView(m.tv(name, 15, MainActivity.INK, true));
        if (cnt > 0) {
            col.addView(m.tv("\u2605 " + String.format(java.util.Locale.US, "%.1f", sum / cnt)
                    + "  \u00b7  " + m.nd(String.valueOf(cnt)) + " " + m.T("reviews_word"),
                    12, MainActivity.CORAL, true), m.lp(3));
        } else {
            col.addView(m.tv(m.T("new_guide"), 12, MainActivity.MUTED, false), m.lp(3));
        }
        row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (m.rtl()) m.mirrorRow(row);
        c.addView(row);
        final String direct = t.guidePhone == null ? "" : t.guidePhone.trim();
        if (!direct.isEmpty()) {
            Button call = m.btn(m.T("guide_call"), MainActivity.NAVY);
            call.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + direct));
                    m.startActivity(i);
                } catch (Exception e) { m.toast(m.T("guide_call")); }
            } });
            c.addView(call, m.lp(10));
        }
        final String number = m.store.contacts().get("guide");
        if (number != null && !number.isEmpty()) {
            Button wa = m.btn(m.T("contact_wa"), MainActivity.WA);
            wa.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                openWhatsApp(m, number, "");
            } });
            c.addView(wa, m.lp(12));
        }
        b.addView(c, m.lp(8));
    }

    /** Pickup points written by the admin, one per line as "place|time". Nothing when empty. */
    static void pickups(MainActivity m, LinearLayout b, Store.Trip t) {
        if (t.pickups == null || t.pickups.trim().isEmpty()) return;
        section(m, b, m.T("pickups_title"));
        LinearLayout c = cardBox(m, 14);
        for (String raw : t.pickups.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            String place = line, time = "";
            int bar = line.indexOf('|');
            if (bar > 0) { place = line.substring(0, bar).trim(); time = line.substring(bar + 1).trim(); }
            row(m, c, place, time, "");
        }
        b.addView(c, m.lp(8));
    }

    // ---------- referral code ----------

    static String refCode(MainActivity m) {
        Store.User u = m.store.session();
        if (u == null || u.uid == null) return "";
        String s = u.uid.replaceAll("[^A-Za-z0-9]", "").toUpperCase(java.util.Locale.US);
        if (s.length() < 5) return "";
        return "JS" + s.substring(s.length() - 5);
    }

    static void referralCard(MainActivity m, LinearLayout b) {
        String code = refCode(m);
        if (code.isEmpty()) return;
        LinearLayout c = cardBox(m, 14);
        c.addView(m.tv(m.T("referral"), 13, MainActivity.TEAL, true));
        // The code sits in its own box with a copy button, so it reads as a value, not as text.
        LinearLayout box = new LinearLayout(m);
        box.setGravity(android.view.Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xFFF7F2E8);
        bg.setCornerRadius(m.dp(12));
        box.setBackground(bg);
        box.setPadding(m.dp(16), 0, m.dp(12), 0);
        box.setMinimumHeight(m.dp(56));
        TextView cd = m.tv(code, 20, MainActivity.NAVY, true);
        cd.setTextDirection(View.TEXT_DIRECTION_LTR);
        box.addView(cd, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView copy = m.tv("\u2398", 20, MainActivity.MUTED, false);
        copy.setPadding(m.dp(8), m.dp(8), m.dp(8), m.dp(8));
        box.addView(copy);
        box.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) m.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("code", code));
            m.toast(m.T("copied"));
        } });
        c.addView(box, m.lp(8));
        c.addView(m.tv(m.T("referral_note"), 12, MainActivity.MUTED, false), m.lp(4));
        final String msg = m.T("referral_msg") + " " + code;
        Button sh = m.btn(m.T("share_wa"), 0xFF128C7E);
        sh.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, msg);
            try { i.setPackage("com.whatsapp"); m.startActivity(i); }
            catch (Exception e) { i.setPackage(null); m.startActivity(Intent.createChooser(i, m.T("share"))); }
        } });
        c.addView(sh, m.lp(12));
        b.addView(c, m.lp(10));
    }

    // ---------- support ----------

    // TODO(whatsapp-cancel): trips without free cancellation send the tourist to WhatsApp instead
    // of a cancel button. That is a policy choice, left as is.
    static void support(MainActivity m, LinearLayout b) {
        if (!SUPPORT_ON) {
            LinearLayout c = cardBox(m, 16);
            c.addView(m.tv(m.T("support_soon"), 15, MainActivity.INK, false));
            final String number = m.store.contacts().get("support");
            if (number != null && !number.isEmpty()) {
                Button wa = m.btn(m.T("wa_help"), MainActivity.WA);
                wa.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                    openWhatsApp(m, number, "");
                } });
                c.addView(wa, m.lp(12));
            }
            b.addView(c, m.lp(10));
            return;
        }
        m.supportChat(b);
    }

    // ---------- a new trip in a favourited category ----------

    /** Once a day, a local notice when a new trip shows up in a category the guest favourited. */
    static void newTripAlert(MainActivity m) {
        try {
            List<String> favs = favs(m);
            if (favs.isEmpty()) return;
            String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new Date());
            if (today.equals(m.sp.getString("seen_day", ""))) return;
            List<String> cats = new ArrayList<String>();
            for (String id : favs) {
                Store.Trip f = m.store.trip(id);
                if (f != null && !cats.contains(Store.catOf(f))) cats.add(Store.catOf(f));
            }
            String seen = m.sp.getString("seen_trips", "");
            List<String> known = new ArrayList<String>();
            for (String x : seen.split(",")) if (!x.trim().isEmpty()) known.add(x.trim());
            int fresh = 0;
            StringBuilder all = new StringBuilder();
            for (Store.Trip t : m.store.trips()) {
                if (all.length() > 0) all.append(",");
                all.append(t.id);
                if (!cats.contains(Store.catOf(t))) continue;
                if (known.contains(t.id)) continue;
                fresh++;
            }
            m.sp.edit().putString("seen_trips", all.toString()).putString("seen_day", today).apply();
            if (known.isEmpty()) return;
            if (fresh > 0) {
                Notif.post(m, m.T("new_trip_title"), m.T("new_trip_body"), 4900, "jst_booking_v2");
            }
        } catch (Exception e) { android.util.Log.w("JSExtras", "new trip alert could not be posted", e); }
    }

    // ---------- discount code: built and switched off ----------

    /** Off until the coupons rules are deployed. The server checks the code; the app only asks for it. */
    static final boolean COUPON_ON = false;

    static void couponBlock(final MainActivity m, LinearLayout b) {
        if (!COUPON_ON) return;
        LinearLayout box = new LinearLayout(m);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, m.dp(12), 0, 0);
        box.addView(m.tv(m.T("coupon"), 13, MainActivity.TEAL, true));
        LinearLayout row = new LinearLayout(m);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final android.widget.EditText f = new android.widget.EditText(m);
        f.setHint(m.T("coupon"));
        f.setTextSize(15);
        f.setSingleLine(true);
        row.addView(f, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button ap = m.btn(m.T("coupon_apply"), MainActivity.NAVY);
        ap.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            m.applyCoupon(f.getText().toString().trim().toUpperCase(java.util.Locale.US));
        } });
        LinearLayout.LayoutParams apl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        apl.leftMargin = m.dp(8);
        row.addView(ap, apl);
        box.addView(row, m.lp(6));
        b.addView(box);
    }
}
