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
import java.util.List;

/**
 * Build 18 blocks that live outside MainActivity: the itinerary timeline, the photo strip and its
 * full-screen view, the articles list and article page, the FAQ, the packing list, favourites,
 * the two-currency price line, the last-three-seats badge, the map and WhatsApp share buttons.
 * Every helper reaches back into MainActivity for the shared type scale, spacing and colours.
 */
class Extras {
    static final int GOLD = 0xFFC8A24A;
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
        return "\u2248 " + m.nd(String.valueOf(v)) + " " + m.curName("EGP");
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

    static void itinerary(MainActivity m, LinearLayout b, Store.Trip t) {
        String[][] rows = TripContent.plan(t.id, m.li);
        if (rows == null || rows.length == 0) return;
        section(m, b, m.T("itinerary"));
        LinearLayout c = cardBox(m, 16);
        for (int i = 0; i < rows.length; i++) {
            LinearLayout row = new LinearLayout(m);
            row.setGravity(Gravity.TOP);
            TextView dot = m.tv("\u25CF", 10, GOLD, true);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(m.dp(20),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            dl.topMargin = m.dp(2);
            row.addView(dot, dl);
            LinearLayout col = new LinearLayout(m);
            col.setOrientation(LinearLayout.VERTICAL);
            if (rows[i].length > 0 && !rows[i][0].isEmpty())
                col.addView(m.tv(rows[i][0], 12, GOLD, true));
            if (rows[i].length > 1) {
                TextView tt = m.tv(rows[i][1], 14, MainActivity.INK, true);
                tt.setLineSpacing(0, 0.9f);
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
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(m.dp(124), m.dp(92));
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
        } catch (Exception e) { }
    }

    static void openWhatsApp(MainActivity m, String number, String msg) {
        if (number == null) return;
        String digits = Store.cleanPhone(number);
        if (digits.isEmpty()) return;
        String url = "https://wa.me/" + digits + (msg == null || msg.isEmpty() ? "" : "?text=" + Uri.encode(msg));
        try {
            m.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) { }
    }

    /** The share text that goes out on WhatsApp: what the trip is, when, and the price. */
    static String shareText(MainActivity m, Store.Trip t) {
        StringBuilder sb = new StringBuilder();
        sb.append(t.title(m.li));
        String when = Dates.fmt(t.nextStart(), MainActivity.LN[m.li]);
        if (when != null && !when.isEmpty()) sb.append("\n").append(when);
        sb.append("\n").append(m.money(t.price)).append(" ").append(m.T("per_person"));
        sb.append("\nJoe Sharm Travel");
        return sb.toString();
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
            final TextView sign = m.tv("+", 20, GOLD, true);
            head.addView(sign, new LinearLayout.LayoutParams(m.dp(24), ViewGroup.LayoutParams.WRAP_CONTENT));
            if (m.rtl()) m.mirrorRow(head);
            c.addView(head);
            final TextView a = m.tv(TripContent.faqA(i, m.li), 14, MainActivity.MUTED, false);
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
        LinearLayout c = cardBox(m, 14);
        for (int i = 0; i < items.length; i++) {
            CheckBox cb = new CheckBox(m);
            cb.setText(items[i]);
            cb.setTextSize(14);
            cb.setTextColor(MainActivity.INK);
            cb.setTypeface(m.fontR());
            cb.setPadding(m.dp(2), m.dp(8), m.dp(2), m.dp(8));
            cb.setChecked(m.sp.getBoolean("pack_" + t.id + "_" + i, false));
            final String key = "pack_" + t.id + "_" + i;
            final MainActivity mm = m;
            cb.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
                public void onCheckedChanged(android.widget.CompoundButton v, boolean on) {
                    mm.sp.edit().putBoolean(key, on).apply();
                }
            });
            c.addView(cb);
        }
        b.addView(c, m.lp(8));
    }

    // ---------- articles ----------

    static void articles(MainActivity m, LinearLayout b) {
        TextView intro = m.tv(m.T("articles_intro"), 14, MainActivity.MUTED, false);
        intro.setLineSpacing(0, 1.0f);
        intro.setGravity(m.rtl() ? Gravity.RIGHT : Gravity.LEFT);
        b.addView(intro, m.lp(10));
        for (String id : TripContent.ARTICLE_IDS) {
            final String fid = id;
            LinearLayout c = cardBox(m, 14);
            c.addView(m.tv(TripContent.articleKicker(id, m.li), 11, GOLD, true));
            TextView t = m.tv(TripContent.articleTitle(id, m.li), 17, MainActivity.INK, true);
            t.setLineSpacing(0, 0.9f);
            c.addView(t, m.lp(6));
            c.addView(m.tv(m.T("read_more"), 13, MainActivity.CORAL, true), m.lp(8));
            m.tap(c, new Runnable() { public void run() { m.openArticle(fid); } });
            b.addView(c, m.lp(12));
        }
    }

    static void article(MainActivity m, LinearLayout b, String id) {
        b.addView(m.tv(TripContent.articleKicker(id, m.li), 12, GOLD, true), m.lp(4));
        TextView t = m.tv(TripContent.articleTitle(id, m.li), 23, MainActivity.INK, true);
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
}
