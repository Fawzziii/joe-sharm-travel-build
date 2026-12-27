package com.joesharm.travel;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.view.Window;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.content.Intent;
import android.net.Uri;
import android.provider.CalendarContract;
import android.graphics.BitmapFactory;
import java.util.ArrayList;
import java.util.List;

/**
 * Prices and currency, articles and the FAQ, compare, near me, the WhatsApp buttons and the support chat.
 */
abstract class ExtraScreens extends TouristScreens {

    /** A titled card holding one item per line, with a coloured tick or cash mark in front. */
    View priceList(String heading, String items, int colour) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(Color.WHITE, 20));
        c.setPadding(dp(14), dp(13), dp(14), dp(13));
        int g = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        TextView h = tv(heading, 15, TEAL, true);
        h.setGravity(g);
        c.addView(h);
        for (String line : items.split("\n")) {
            String v = line.trim();
            if (v.isEmpty()) continue;
            TextView row = tv((colour == CORAL ? "\u2022 " : "\u2713 ") + v, 13, INK, false);
            row.setGravity(g);
            c.addView(row, lp(6));
        }
        return c;
    }

    void tripScreen(LinearLayout b) {

        final Store.Trip t = store.trip(curTrip);
        if (t == null) { go("home"); return; }
        Store.User u = store.session();

        final boolean cu = customerTrip();
        final int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        if (cu) {
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.setMinimumHeight(dp(56));
            TextView bk = tv((rtl() ? "\u2192" : "\u2190"), 24, NAVY, false);
            bk.setGravity(Gravity.CENTER);
            bk.setContentDescription(T("back"));
            tap(bk, new Runnable() { public void run() { go("home"); } });
            top.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
            top.addView(bk, new LinearLayout.LayoutParams(dp(44), dp(44)));
            TextView bkLabel = tv(t.title(li), 20, NAVY, true);
            bkLabel.setSingleLine(true);
            bkLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, -2, 1f);
            blp.leftMargin = dp(12); blp.rightMargin = dp(12);
            top.addView(bkLabel, blp);
            b.addView(top, new LinearLayout.LayoutParams(-1, -2));
        }
        FrameLayout hero = new FrameLayout(this);
        hero.addView(new Gallery(this, t.photos(), dp(20), motion),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));
        if (!cu) {
            scrim(hero, 96, true);
            TextView backChip = chip((rtl() ? "\u2192" : "\u2190") + "  " + T("back"), 0xB3000000, Color.WHITE, 13);
            FrameLayout.LayoutParams bc = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | (rtl() ? Gravity.RIGHT : Gravity.LEFT));
            bc.topMargin = dp(10); bc.leftMargin = dp(10); bc.rightMargin = dp(10);
            hero.addView(backChip, bc);
            tap(backChip, new Runnable() { public void run() { go("home"); } });
        }
        Extras.seatsBadge((MainActivity) this, hero, t);
        if (cu) {
            // A9-01: one way to save, not a heart and a Save chip. A9-02: navy on white, so it reads.
            final FrameLayout favBox = new FrameLayout(this);
            GradientDrawable fbg = new GradientDrawable();
            fbg.setColor(0xFFFFFFFF);
            fbg.setCornerRadius(dp(12));
            favBox.setBackground(fbg);
            favBox.setContentDescription(T("fav"));
            TextView heart = tv(Extras.isFav((MainActivity) this, t.id) ? "\u2665" : "\u2661", 20, NAVY, false);
            heart.setGravity(Gravity.CENTER);
            favBox.addView(heart, new FrameLayout.LayoutParams(dp(44), dp(44)));
            FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(dp(44), dp(44),
                    Gravity.TOP | (rtl() ? Gravity.LEFT : Gravity.RIGHT));
            fp.topMargin = dp(12); fp.leftMargin = dp(12); fp.rightMargin = dp(12);
            hero.addView(favBox, fp);
            tap(favBox, new Runnable() { public void run() { Extras.toggleFav((MainActivity) ExtraScreens.this, t.id); } });
            // A9-01: sharing is an icon beside the heart, not a second full-width press.
            final FrameLayout shareBox = new FrameLayout(this);
            GradientDrawable sbg2 = new GradientDrawable();
            sbg2.setColor(0xFFFFFFFF);
            sbg2.setCornerRadius(dp(12));
            shareBox.setBackground(sbg2);
            shareBox.setContentDescription(T("share"));
            TextView shareMark = tv("\u2197", 20, NAVY, false);
            shareMark.setGravity(Gravity.CENTER);
            shareBox.addView(shareMark, new FrameLayout.LayoutParams(dp(44), dp(44)));
            // A9-04: both actions share the trailing corner, 8dp apart; the leading corner is the back arrow.
            FrameLayout.LayoutParams shp = new FrameLayout.LayoutParams(dp(44), dp(44),
                    Gravity.TOP | (rtl() ? Gravity.LEFT : Gravity.RIGHT));
            shp.topMargin = dp(12); shp.leftMargin = dp(64); shp.rightMargin = dp(64);
            hero.addView(shareBox, shp);
            tap(shareBox, new Runnable() { public void run() {
                android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(android.content.Intent.EXTRA_TEXT, Extras.shareText((MainActivity) ExtraScreens.this, t));
                try { i.setPackage("com.whatsapp"); startActivity(i); }
                catch (Exception e) { i.setPackage(null); startActivity(android.content.Intent.createChooser(i, T("share"))); }
            } });
        }
        b.addView(hero, cu ? lp(12) : new LinearLayout.LayoutParams(-1, -2));
        enter(hero, 0);

        // A short summary right under the title: what it costs, what is left, and the way in.
        LinearLayout sum = new LinearLayout(this);
        sum.setOrientation(LinearLayout.VERTICAL);
        sum.setBackground(round(Color.WHITE, 20));
        sum.setPadding(dp(14), dp(12), dp(14), dp(12));
        // 192-AR-29: the seats badge and the cancellation line share one row, so the card is 56dp
        // instead of 89dp with 60% of its width empty.
        LinearLayout srow = new LinearLayout(this);
        srow.setOrientation(LinearLayout.HORIZONTAL);
        srow.setGravity(Gravity.CENTER_VERTICAL);
        srow.setMinimumHeight(dp(56));
        // The price and the way to book live in the pinned bar under the page, once. This card says
        // only what the bar cannot: how the next departure stands and how cancellation works.
        Store.Departure sdep = store.departure(t.id, t.nextStart());
        int sleft = sdep == null ? t.seatsTotal : sdep.seatsLeft;
        if (!t.nextStart().isEmpty()) {
            TextView srem = tv(seatsLeftLine(t), 12, sleft > 0 ? 0xFF157347 : RED, true);
            srem.setGravity(ga);
            GradientDrawable sbg = new GradientDrawable();
            sbg.setColor(sleft > 0 ? 0xFFE6F0E9 : 0xFFFBEAEA);
            sbg.setCornerRadius(dp(8));
            srem.setBackground(sbg);
            srem.setPadding(dp(8), dp(4), dp(8), dp(4));
            LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(-2, -2);
            srlp.gravity = ga;
            srow.addView(srem, srlp);
        }
        if (t.am != null && ("," + t.am + ",").contains(",cancel,")) {
            // Two states, computed now: while the window is open it says how long, and after it
            // closes it says so plainly instead of repeating a promise that has expired.
            int winHours = cancelHours();
            String winLine = winHours <= 0 ? T("cancel_free_until_start")
                    : String.format(java.util.Locale.US,
                        T(Store.cancelWindowOpen(t, winHours) ? "free_cancel_12" : "free_cancel_over"),
                        cancelHoursText(winHours));
            TextView sfree = tv(winLine, 13, 0xFF4A5560, false);
            sfree.setGravity(ga);
            LinearLayout.LayoutParams sflp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            sflp.leftMargin = dp(10);
            sflp.rightMargin = dp(10);
            srow.addView(sfree, sflp);
        }
        if (srow.getChildCount() > 0) {
            if (rtl()) mirrorRow(srow);
            sum.addView(srow);
        }
        b.addView(sum, lp(10));

        // 192-AR-10: the chips stay on one row at every font scale. They used to wrap into two rows
        // at 1.3 and push the whole page down, so the row scrolls sideways instead of reflowing.
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setMinimumHeight(dp(44));
        String[] meta = {Dates.fmt(t.nextStart(), LN[li]), T(t.durKey), T(t.lvlKey)};
        for (int i = 0; i < meta.length; i++) {
            if (meta[i] == null || meta[i].trim().isEmpty()) continue;
            TextView c = tv(meta[i], 13, i == 0 ? Color.WHITE : NAVY, true);
            c.setGravity(Gravity.CENTER);
            c.setPadding(dp(12), dp(4), dp(12), dp(4));
            c.setMinHeight(dp(36));
            GradientDrawable mg = new GradientDrawable();
            mg.setColor(i == 0 ? NAVY : Color.WHITE);
            mg.setCornerRadius(dp(18));
            mg.setStroke(dp(1), i == 0 ? NAVY : 0xFFEDE6D6);
            c.setBackground(mg);
            c.setSingleLine(true);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, dp(36));
            if (rtl()) clp.leftMargin = dp(6); else clp.rightMargin = dp(6);
            chipRow.addView(c, clp);
        }
        android.widget.HorizontalScrollView chipScroll = new android.widget.HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setMinimumHeight(dp(44));
        chipScroll.addView(chipRow);
        b.addView(chipScroll, lp(10));

        TextView about = tv(T("about"), 20, NAVY, true);
        about.setGravity(ga);
        b.addView(about, lp(18));
        String longDesc = t.desc(li);
        if (longDesc == null || longDesc.trim().isEmpty()) longDesc = TripContent.desc(t.id, li);
        final TextView body = tv(longDesc, 15, INK, false);
        body.setGravity(ga);
        // 1.45 read as a blank line between the lines of a paragraph on this block; 1.15 keeps
        // the text tight and still leaves the Arabic tails their room.
        body.setMaxLines(6);
        body.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.addView(body, lp(6));
        final TextView moreBtn = tv(T("read_more"), 13, GOLDTX, true);
        moreBtn.setGravity(ga);
        moreBtn.setPadding(0, dp(6), 0, dp(6));
        moreBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            boolean closed = body.getMaxLines() != Integer.MAX_VALUE;
            body.setMaxLines(closed ? Integer.MAX_VALUE : 6);
            body.setEllipsize(closed ? null : android.text.TextUtils.TruncateAt.END);
            moreBtn.setText(closed ? T("read_less") : T("read_more"));
        } });
        b.addView(moreBtn);

        

        // What the price covers, and what is paid extra in cash. Both come from the trip document.
        String incTxt = t.inc(li) == null ? "" : t.inc(li).trim();
        String exTxt = t.ex(li) == null ? "" : t.ex(li).trim();
        if (!incTxt.isEmpty()) b.addView(priceList(L4("Included in the price", "\u0412 \u0446\u0435\u043d\u0443 \u0432\u0445\u043e\u0434\u0438\u0442", "Incluso nel prezzo", "\u062f\u0627\u062e\u0644 \u0627\u0644\u0633\u0639\u0631"), incTxt, GREENOK), lp(10));
        if (!exTxt.isEmpty()) b.addView(priceList(L4("Paid extra, in cash", "\u0414\u043e\u043f\u043b\u0430\u0442\u0430 \u043d\u0430\u043b\u0438\u0447\u043d\u044b\u043c\u0438", "Da pagare in contanti", "\u0645\u062f\u0641\u0648\u0639 \u0632\u064a\u0627\u062f\u0629 \u0643\u0627\u0634"), exTxt, CORAL), lp(10));

        LinearLayout info = (LinearLayout) card(16);
        info.setBackground(round(Color.WHITE, 20));
        TextView amT = tv(T("amen"), 15, TEAL, true);
        amT.setGravity(ga);
        info.addView(amT);
        String[] am = t.am.isEmpty() ? new String[0] : t.am.split(",");
        for (String k : am) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView ck = tv("\u2713", 15, GREEN_TXT, true);
            ck.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams ckp = new LinearLayout.LayoutParams(dp(24),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            ckp.rightMargin = dp(6);
            row.addView(ck, ckp);
            TextView amx = tv(T("am_" + k), 15, INK, false);
            amx.setGravity(ga);
            row.addView(amx, new LinearLayout.LayoutParams(0, -2, 1f));
            if (rtl()) { ckp.width = dp(26); mirrorRow(row); }
            info.addView(row, lp(8));
        }
        b.addView(info, lp(16));
        Extras.itinerary((MainActivity) this, b, t);
        Extras.gallery((MainActivity) this, b, t);
        Extras.packing((MainActivity) this, b, t);
        Extras.mapButton((MainActivity) this, b, t);
        Extras.guideCard((MainActivity) this, b, t);
        Extras.pickups((MainActivity) this, b, t);

        LinearLayout bookingCard = (LinearLayout) card(16);
        bookingCard.setElevation(dp(3));
        LinearLayout priceRow = new LinearLayout(this);
        priceRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout priceCol = new LinearLayout(this);
        priceCol.setOrientation(LinearLayout.VERTICAL);
        priceCol.addView(tv(tripMoney(t), 24, NAVY, true));
        // One currency only: the tourist never sees a second, approximate amount beside the price.
        priceCol.addView(tv(T("per_person") + " \u00B7 " + T("pay_cash"), 12, MUTED, false), lp(1));
        List<Store.Departure> tDeps = store.departures(t.id);
        Store.Departure tNext = tDeps.isEmpty() ? null : tDeps.get(0);
        TextView seatsTxt = tv(String.format(java.util.Locale.US, T("dep_left"),
                tNext == null ? 0 : tNext.seatsLeft, Math.max(1, t.seatsTotal)), 12,
                tNext != null && tNext.seatsLeft > 0 ? GREENOK : RED, true);
        LinearLayout.LayoutParams priceLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (rtl()) {
            priceRow.addView(seatsTxt);
            priceRow.addView(priceCol, priceLp);
        } else {
            priceRow.addView(priceCol, priceLp);
            priceRow.addView(seatsTxt);
        }
        bookingCard.addView(priceRow);

        if ("tourist".equals(u.role) || "guest".equals(u.role)) {
            boolean freeCancel = ("," + t.am + ",").contains(",cancel,");
            int polHours = cancelHours();
            String polLine = !freeCancel ? T("cancel_no_free")
                    : polHours <= 0 ? T("cancel_free_until_start")
                    : String.format(java.util.Locale.US, T("cancel_policy"), cancelHoursText(polHours));
            TextView pol = tv(polLine, 12, MUTED, false);
            bookingCard.addView(pol, lp(12));
            boolean open = !firstOpenStart(t.id).isEmpty();
            // A9-01: the pinned bar at the bottom is the only Book press on this page.
            if (!open) {
                TextView noDates = tv(T("no_dates"), 12, MUTED, false);
                noDates.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
                bookingCard.addView(noDates, lp(6));
            }
        }
        b.addView(departuresCard(t), lp(16));
        b.addView(bookingCard, lp(16));
        if (adminUi() || t.companyId.equals(u.email)) {
            Button edit = btn(T("edit_trip"), TEAL);
            edit.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { draftOpen = false; editTripId = t.id; screen = "publish"; render(); }
            });
            b.addView(edit, lp(12));
            LinearLayout acts = new LinearLayout(this);
            acts.setGravity(Gravity.CENTER_VERTICAL);
            Button stop = btn(t.active ? T("hide") : T("unhide"), MUTED);
            stop.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { setTripVisibility(t); }
            });
            Button tripBook = btn(T("trip_bookings"), NAVY);
            tripBook.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { bookingTripFilter = t.id; tab = 2; screen = "home"; render(); }
            });
            LinearLayout.LayoutParams h1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            h1.topMargin = dp(10);
            LinearLayout.LayoutParams h2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            h2.topMargin = dp(10); h2.leftMargin = dp(8); h2.rightMargin = dp(8);
            acts.addView(stop, h1);
            acts.addView(tripBook, h2);
            b.addView(acts);
            // This trip's own reviews, with the two numbers that make them worth opening.
            int revCount = store.reviewCount(t.id);
            TextView revRow = tv(T("reviews") + "  \u00b7  " + revCount + "  \u00b7  \u2605 "
                    + String.format(java.util.Locale.US, "%.1f", store.avgRating(t.id)), 13, TEAL, true);
            revRow.setPadding(0, dp(12), 0, 0);
            revRow.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { reviewsTripId = t.id; screen = "reviews"; render(); }
            });
            b.addView(revRow);
            b.addView(tv(T("admin_note2"), 12, MUTED, false), lp(8));
        }
        // A9-01: one call to action. Compare and the WhatsApp share button are gone, and the
        // questions are a quiet link rather than the loudest element on the page.
        reviewsBlock(b, t, u);
        TextView faqLink = tv(T("faq"), 13, 0xFF8A6A1F, true);
        faqLink.setGravity(ga);
        faqLink.setPadding(0, dp(10), 0, dp(10));
        faqLink.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { screen = "faq"; render(); }
        });
        b.addView(faqLink);
    }


    /** The confirmation: the check, the code, the date, the people, the money, then My Bookings. */
    // TODO(card-payments): cash to the guide only. Card payment is Fawzi's decision, untouched.
    void confirmScreen(LinearLayout b) {
        final Store.Trip t = store.trip(curTrip);
        final int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER);
        TextView wm = tv("Joe Sharm Travel", 13, 0xFF4A5560, true);
        wm.setLetterSpacing(0.04f);
        top.addView(wm, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams wmlp = new LinearLayout.LayoutParams(-1, -2);
        wmlp.topMargin = dp(16);
        b.addView(top, wmlp);

        LinearLayout hero = whiteCard(18);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        // 144-A14f-02: a 96dp disc with a 32dp check, in the palette's green - not a 70dp pill.
        FrameLayout disc = new FrameLayout(this);
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(0xFFE6F0E9);
        disc.setBackground(dg);
        ImageView chk = new ImageView(this);
        chk.setImageResource(R.drawable.ic_check);
        chk.setColorFilter(0xFF157347);
        disc.addView(chk, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(96), dp(96));
        dlp.gravity = Gravity.CENTER_HORIZONTAL;
        hero.addView(disc, dlp);
        TextView h1 = tv(L4("Booking confirmed", "\u0411\u0440\u043e\u043d\u0438\u0440\u043e\u0432\u0430\u043d\u0438\u0435 \u043f\u043e\u0434\u0442\u0432\u0435\u0440\u0436\u0434\u0435\u043d\u043e", "Prenotazione confermata", "\u062a\u0645 \u062a\u0623\u0643\u064a\u062f \u0627\u0644\u062d\u062c\u0632"), 24, NAVY, true);
        h1.setGravity(Gravity.CENTER);
        hero.addView(h1, lp(6));
        TextView h2 = tv(t == null ? "" : t.title(li), 15, 0xFF4A5560, false);
        h2.setGravity(Gravity.CENTER);
        hero.addView(h2, lp(2));
        TextView code = tv(lastCode, 24, INK, true);
        code.setLetterSpacing(0.12f);
        code.setGravity(Gravity.CENTER);
        code.setGravity(Gravity.CENTER);
        LinearLayout codeRow = new LinearLayout(this);
        codeRow.setGravity(Gravity.CENTER);
        codeRow.addView(code);
        TextView copy = tv(L4("Copy", "\u041a\u043e\u043f\u0438\u044f", "Copia", "\u0646\u0633\u062e"), 13, 0xFF8A6A1F, true);
        copy.setPaintFlags(copy.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        copy.setPadding(dp(10), dp(4), dp(10), dp(4));
        copy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("code", lastCode));
                toast(L4("Booking code copied", "\u041a\u043e\u0434 \u0441\u043a\u043e\u043f\u0438\u0440\u043e\u0432\u0430\u043d", "Codice copiato", "\u0627\u062a\u0646\u0633\u062e \u0643\u0648\u062f \u0627\u0644\u062d\u062c\u0632"));
            }
        });
        LinearLayout.LayoutParams cplp = new LinearLayout.LayoutParams(-2, -2);
        cplp.leftMargin = dp(6);
        codeRow.addView(copy, cplp);
        hero.addView(codeRow, lp(8));
        TextView cl = tv(L4("Booking code", "\u041a\u043e\u0434 \u0431\u0440\u043e\u043d\u0438", "Codice prenotazione", "\u0643\u0648\u062f \u0627\u0644\u062d\u062c\u0632"), 12, MUTED, false);
        cl.setGravity(Gravity.CENTER);
        hero.addView(cl);
        b.addView(hero, lp(10));

        LinearLayout dc = whiteCard(14);
        TextView dl = tv(L4("Your booking", "\u0412\u0430\u0448\u0430 \u0431\u0440\u043e\u043d\u044c", "La tua prenotazione", "\u062d\u062c\u0632\u0643"), 13, TEAL, true);
        dl.setGravity(ga);
        dc.addView(dl);
        dc.addView(kvRow(L4("Date and departure", "\u0414\u0430\u0442\u0430 \u0438 \u0432\u0440\u0435\u043c\u044f", "Data e partenza", "\u0627\u0644\u062a\u0627\u0631\u064a\u062e \u0648\u0627\u0644\u0645\u0648\u0639\u062f"),
                tv(Dates.fmt(lastWhen, LN[li]), 15, NAVY, true)), lp(10));
        dc.addView(kvRow(L4("Number of people", "\u0421\u043a\u043e\u043b\u044c\u043a\u043e \u0447\u0435\u043b\u043e\u0432\u0435\u043a", "Numero di persone", "\u0639\u062f\u062f \u0627\u0644\u0623\u0634\u062e\u0627\u0635"),
                tv(peopleCount(lastCount), 15, NAVY, true)), lp(8));
        if (!lastPickup.isEmpty()) {
            // The place the guest chose, and the time when it is known. A place the trip does not
            // run has no time yet: "to be confirmed" is the honest line, not a blank.
            String confirmed = "";
            Store.Booking just = null;
            for (Store.Booking bb : store.bookings()) {
                if (lastBookingId != null && lastBookingId.equals(bb.id)) { just = bb; break; }
            }
            if (just != null && just.pickupTime != null && just.pickupTime.matches("\\d{1,2}:\\d{2}")) confirmed = just.pickupTime;
            // 192-AR-21 / AR-22: the key stays on one line at the start and the value gets two lines
            // with 44dp reserved, so a long hotel name wraps inside the card instead of pushing into
            // the pinned bar. The value no longer repeats the key word ("\u0627\u0644\u0627\u0633\u062a\u0642\u0628\u0627\u0644:") - the
            // label above it already says \u00ab\u0645\u0643\u0627\u0646 \u0627\u0644\u0627\u0633\u062a\u0644\u0627\u0645\u00bb.
            String pickupVal = confirmed.isEmpty()
                    ? ltrBlock(lastPickup) + "  \u00b7  " + T("pickup_tbc_short")
                    : ltrBlock(lastPickup) + "  \u00b7  " + confirmed;
            dc.addView(kvRowTall(T("pickup"), tv(pickupVal, 15, NAVY, true)), lp(8));
        }
        b.addView(dc, lp(10));

        LinearLayout pc = whiteCard(14);
        TextView pl = tv(L4("Payment", "\u041e\u043f\u043b\u0430\u0442\u0430", "Pagamento", "\u0627\u0644\u062f\u0641\u0639"), 13, TEAL, true);
        pl.setGravity(ga);
        pc.addView(pl);
        final String perOne = tripMoney(t);
        pc.addView(kvRow(L4("Price per person", "\u0426\u0435\u043d\u0430 \u0437\u0430 \u0447\u0435\u043b\u043e\u0432\u0435\u043a\u0430", "Prezzo a persona", "\u0633\u0639\u0631 \u0627\u0644\u0641\u0631\u062f"),
                tv(perOne, 13, MUTED, true)), lp(10));
        pc.addView(kvRow(L4("Total", "\u0418\u0442\u043e\u0433\u043e", "Totale", "\u0627\u0644\u0625\u062c\u0645\u0627\u0644\u064a"),
                tv(tripMoneyTimes(t, lastCount), 15, NAVY, true)), lp(8));
        // 144-A14f-03: a cash booking says what it costs and how it is paid, not a paid/remaining split.

        TextView note = tv(L4("Cash only \u00b7 pay the guide on the day of the trip.",
                "\u0422\u043e\u043b\u044c\u043a\u043e \u043d\u0430\u043b\u0438\u0447\u043d\u044b\u0435 \u2014 \u0433\u0438\u0434\u0443 \u0432 \u0434\u0435\u043d\u044c \u043f\u043e\u0435\u0437\u0434\u043a\u0438.",
                "Solo contanti \u2014 alla guida il giorno del viaggio.",
                "\u0643\u0627\u0634 \u0628\u0633 \u2014 \u062a\u062f\u0641\u0639 \u0644\u0644\u0645\u0631\u0634\u062f \u064a\u0648\u0645 \u0627\u0644\u0631\u062d\u0644\u0629."), 13, 0xFF4A5560, false);
        note.setGravity(ga);
        pc.addView(note, lp(12));
        b.addView(pc, lp(10));

        // The ways out live in the pinned bar now, so the body ends with the guide.
        final String cc = lastCode, ti = t == null ? "" : t.title(li), wh = lastWhen, pk = lastPickup;
        final int nn = lastCount;
        // 192-AR-27: 24dp of clearance under the last card, so a value that wraps at font scale 1.3
        // ends above the pinned bar instead of running under it.
        b.addView(new View(this), new LinearLayout.LayoutParams(-1, dp(24)));
        // Communication lives in the booking details screen; the confirmation screen only confirms.
    }


    // TODO(guest-booking): a signed-out tourist is sent to sign in; guest checkout is a product
    // decision, not a bug to fix here.
    void bookScreen(LinearLayout b) {
        final Store.Trip t = store.trip(curTrip);
        if (t == null) { go("home"); return; }
        // The form's own reference price: a later change is compared against this, not the last trip's.
        bkPriceSeen = usdOf(t);
        bkPickupErr = null; bkPhoneErr = null;
        final int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setMinimumHeight(dp(56));
        TextView bk = tv((rtl() ? "\u2192" : "\u2190"), 24, NAVY, false);
        bk.setGravity(Gravity.CENTER);
        bk.setContentDescription(T("back"));
        tap(bk, new Runnable() { public void run() { screen = "trip"; render(); } });
        top.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        top.addView(bk, new LinearLayout.LayoutParams(dp(44), dp(44)));
        // A12-05: one page title in the header, the trip name under it, nothing repeated.
        TextView pageTitle = tv(L4("Book your trip", "\u0411\u0440\u043e\u043d\u0438\u0440\u043e\u0432\u0430\u043d\u0438\u0435", "Prenota il viaggio", "\u0627\u062d\u062c\u0632 \u0631\u062d\u0644\u062a\u0643"), 20, NAVY, true);
        pageTitle.setSingleLine(true);
        pageTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams ptp = new LinearLayout.LayoutParams(0, -2, 1f);
        ptp.leftMargin = dp(12); ptp.rightMargin = dp(12);
        top.addView(pageTitle, ptp);
        b.addView(top, new LinearLayout.LayoutParams(-1, -2));

        TextView sub = tv(t.title(li), 15, 0xFF4A5560, false);
        sub.setGravity(ga);
        // 192-AR-11 / 193-SU-03: the subtitle starts where the page title starts - past the 44dp back
        // arrow and its 12dp gap - instead of at the page edge, in both languages.
        LinearLayout.LayoutParams subLp = lp(4);
        if (rtl()) subLp.rightMargin = dp(56); else subLp.leftMargin = dp(56);
        b.addView(sub, subLp);

        // A trip with nothing bookable gets an honest empty state instead of a live confirm button.
        if (!staffUi() && !hasBookableDeparture(t.id)) {
            LinearLayout ec = (LinearLayout) card(16);
            TextView eh = tv(T("no_departures_now"), 15, INK, true);
            eh.setGravity(ga);
            ec.addView(eh);
            TextView eb = tv(T("check_back_later"), 13, MUTED, false);
            eb.setGravity(ga);
            ec.addView(eb, lp(6));
            if (!isGuest()) {
                TextView sup = tv(T("support_title"), 13, TEAL, true);
                sup.setGravity(ga);
                tap(sup, new Runnable() { public void run() { screen = "support"; render(); } });
                ec.addView(sup, lp(10));
            }
            b.addView(ec, lp(14));
            return;
        }

        // A14: after sign-in the form says who the booking is for, read-only, from the account.
        Store.User me = store.session();
        if (me != null && !isGuest() && me.phone != null && !me.phone.trim().isEmpty()) {
            LinearLayout idc = new LinearLayout(this);
            idc.setGravity(Gravity.CENTER_VERTICAL);
            idc.setBackground(glass(Color.WHITE, dp(16), 0xFFEDE6D6));
            idc.setPadding(dp(14), dp(12), dp(14), dp(12));
            idc.addView(vicon(R.drawable.ic_person, 0xFF8A6A1F, 18), new LinearLayout.LayoutParams(dp(18), dp(18)));
            String who = me.name == null ? "" : me.name.trim();
            android.text.SpannableStringBuilder idb = new android.text.SpannableStringBuilder();
            String label = L4("Booking for", "\u0411\u0440\u043e\u043d\u044c \u0434\u043b\u044f", "Prenotazione per", "\u0627\u0644\u062d\u062c\u0632 \u0628\u0627\u0633\u0645") + "  \u00b7  ";
            idb.append(label);
            idb.setSpan(new android.text.style.ForegroundColorSpan(0xFF4A5560), 0, idb.length(), 0);
            int ns = idb.length();
            idb.append(who);
            idb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), ns, idb.length(), 0);
            idb.setSpan(new android.text.style.ForegroundColorSpan(NAVY), ns, idb.length(), 0);
            idb.append("  \u00b7  ");
            int ps = idb.length();
            // 192-AR-25: the phone is a Latin run inside an Arabic line, so it carries its own
            // isolate - without it the bidi algorithm moved the number in front of the name.
            idb.append("\u2066" + fmtPhone(me.phone.trim()) + "\u2069");
            idb.setSpan(new android.text.style.ForegroundColorSpan(0xFF4A5560), ps, idb.length(), 0);
            TextView idt = tv("", 13, NAVY, false);
            idt.setText(idb);
            // 192-AR-26: a cut phone number cannot be dialled, so the line wraps to a second row
            // (44dp reserved) at font scale 1.3 instead of ellipsising the digits away.
            idt.setMaxLines(2);
            idt.setMinHeight(dp(44));
            LinearLayout.LayoutParams idlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            idlp.leftMargin = dp(10);
            idc.addView(idt, idlp);
            if (rtl()) mirrorRow(idc);
            b.addView(idc, lp(10));
        }

        // 1. the day and the departure, straight from the trip schedule
        LinearLayout dc = (LinearLayout) card(14);
        dc.setBackground(round(Color.WHITE, 20));
        LinearLayout dlRow = new LinearLayout(this);
        dlRow.setGravity(Gravity.CENTER_VERTICAL);
        dlRow.addView(vicon(R.drawable.ic_calendar_month, 0xFF8A6A1F, 20),
                new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView dl = tv(L4("Date and departure", "\u0414\u0430\u0442\u0430 \u0438 \u0432\u0440\u0435\u043c\u044f", "Data e partenza", "\u0627\u0644\u062a\u0627\u0631\u064a\u062e \u0648\u0627\u0644\u0645\u0648\u0639\u062f"), 15, NAVY, true);
        LinearLayout.LayoutParams dllp = new LinearLayout.LayoutParams(-2, -2);
        dllp.leftMargin = dp(8);
        dlRow.addView(dl, dllp);
        if (rtl()) mirrorRow(dlRow);
        dc.addView(dlRow);
        // Dates wrap onto a second line instead of scrolling, so no date is ever cut off.
        bkDatesRow = new LinearLayout(this);
        bkDatesRow.setOrientation(LinearLayout.VERTICAL);
        // A12-03: the grid says which month it is showing.
        // 192-AR-24: the month is named once, by the muted separator row above its dates. A bold
        // 15sp header here printed "\u062f\u064a\u0633\u0645\u0628\u0631 2026" twice in a row.
        bkMonthLbl = tv("", 15, NAVY, true);
        bkMonthLbl.setGravity(ga);
        bkMonthLbl.setVisibility(View.GONE);
        dc.addView(bkDatesRow, lp(10));
        bkMoreBox = new LinearLayout(this);
        bkMoreBox.setOrientation(LinearLayout.VERTICAL);
        dc.addView(bkMoreBox);
        TextView depLbl = tv(L4("Departure time", "\u0412\u0440\u0435\u043c\u044f \u043e\u0442\u043f\u0440\u0430\u0432\u043b\u0435\u043d\u0438\u044f", "Ora di partenza", "\u0645\u0648\u0639\u062f \u0627\u0644\u0645\u063a\u0627\u062f\u0631\u0629"), 13, NAVY, true);
        depLbl.setGravity(ga);
        dc.addView(depLbl, lp(12));
        bkTimesBox = new Flow(this, rtl(), dp(6));
        dc.addView(bkTimesBox, lp(8));
        bkLeftTxt = tv("", 12, GREEN_TXT, true);
        bkLeftTxt.setGravity(ga);
        dc.addView(bkLeftTxt, lp(8));
        b.addView(dc, lp(14));

        // 2. how many people
        LinearLayout qc = (LinearLayout) card(14);
        qc.setBackground(round(Color.WHITE, 20));
        LinearLayout qrow = new LinearLayout(this);
        qrow.setGravity(Gravity.CENTER_VERTICAL);
        qrow.addView(tv(L4("Number of people", "\u0421\u043a\u043e\u043b\u044c\u043a\u043e \u0447\u0435\u043b\u043e\u0432\u0435\u043a", "Numero di persone", "\u0639\u062f\u062f \u0627\u0644\u0623\u0634\u062e\u0627\u0635"),
                13, INK, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView minus = tv("\u2212", 20, NAVY, true);
        GradientDrawable mg1 = new GradientDrawable();
        mg1.setColor(0xFFF7F2E8);
        mg1.setCornerRadius(dp(14));
        mg1.setStroke(dp(1), 0xFFEDE6D6);
        minus.setBackground(mg1);
        minus.setGravity(Gravity.CENTER);
        tap(minus, new Runnable() { public void run() {
            if (bkSeats > 1) { bkSeats--; paintBooking(); }
        } });
        bkSeatsTxt = tv("1", 20, NAVY, true);
        bkSeatsTxt.setGravity(Gravity.CENTER);
        TextView plus = tv("+", 20, NAVY, true);
        GradientDrawable mg2 = new GradientDrawable();
        mg2.setColor(0xFFF7F2E8);
        mg2.setCornerRadius(dp(14));
        mg2.setStroke(dp(1), 0xFFEDE6D6);
        plus.setBackground(mg2);
        plus.setGravity(Gravity.CENTER);
        bkPlusBtn = plus;
        tap(plus, new Runnable() { public void run() {
            Store.Departure d = store.departure(t.id, bkSlot());
            int left = d == null ? t.seatsTotal : d.seatsLeft;
            if (bkSeats < Math.max(1, left)) { bkSeats++; paintBooking(); }
            else toast(L4("That is the most seats left on this departure.", "\u042d\u0442\u043e \u043c\u0430\u043a\u0441\u0438\u043c\u0443\u043c \u0441\u0432\u043e\u0431\u043e\u0434\u043d\u044b\u0445 \u043c\u0435\u0441\u0442.", "E' il massimo dei posti liberi.", "\u062f\u0647 \u0623\u0643\u0628\u0631 \u0639\u062f\u062f \u0645\u062a\u0627\u062d \u0639\u0644\u0649 \u0627\u0644\u0645\u0648\u0639\u062f \u062f\u0647."));
        } });
        qrow.addView(minus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        qrow.addView(bkSeatsTxt, new LinearLayout.LayoutParams(dp(36), dp(48)));
        qrow.addView(plus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        if (rtl()) mirrorRow(qrow);
        qc.addView(qrow);
        // Child seats are priced by the trip itself, so the stepper only exists where the trip
        // has a child price, and it can never go past the people on the booking.
        if (t.childPrice > 0) {
            LinearLayout krow = new LinearLayout(this);
            krow.setGravity(Gravity.CENTER_VERTICAL);
            krow.addView(tv(T("children"), 13, INK, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            GradientDrawable kd1 = new GradientDrawable();
            kd1.setColor(0xFFF7F2E8); kd1.setCornerRadius(dp(14)); kd1.setStroke(dp(1), 0xFFEDE6D6);
            TextView kminus = tv("\u2212", 20, NAVY, true);
            kminus.setBackground(kd1); kminus.setGravity(Gravity.CENTER);
            tap(kminus, new Runnable() { public void run() {
                if (bkChildren > 0) { bkChildren--; paintBooking(); }
            } });
            bkKidsTxt = tv("0", 20, NAVY, true);
            bkKidsTxt.setGravity(Gravity.CENTER);
            GradientDrawable kd2 = new GradientDrawable();
            kd2.setColor(0xFFF7F2E8); kd2.setCornerRadius(dp(14)); kd2.setStroke(dp(1), 0xFFEDE6D6);
            TextView kplus = tv("+", 20, NAVY, true);
            kplus.setBackground(kd2); kplus.setGravity(Gravity.CENTER);
            bkKidsPlus = kplus;
            tap(kplus, new Runnable() { public void run() {
                if (bkChildren < bkSeats) { bkChildren++; paintBooking(); }
                else toast(kidsMaxText(bkSeats));
            } });
            krow.addView(kminus, new LinearLayout.LayoutParams(dp(48), dp(48)));
            krow.addView(bkKidsTxt, new LinearLayout.LayoutParams(dp(36), dp(48)));
            krow.addView(kplus, new LinearLayout.LayoutParams(dp(48), dp(48)));
            if (rtl()) mirrorRow(krow);
            qc.addView(krow);
        }
        b.addView(qc, lp(10));

        // 3. the price in the chosen currency, with the paid and remaining split
        LinearLayout pc = (LinearLayout) card(14);
        pc.setBackground(round(Color.WHITE, 20));
        TextView pl = tv(L4("Price", "\u0426\u0435\u043d\u0430", "Prezzo", "\u0627\u0644\u0633\u0639\u0631"), 13, TEAL, true);
        pl.setGravity(ga);
        pc.addView(pl);
        pc.addView(kvRow(T("per_person"), tv(tripMoney(t), 13, MUTED, true)), lp(10));
        if (t.childPrice > 0) pc.addView(kvRow(T("child_price_lbl"), tv(tripChildMoney(t), 15, NAVY, true)), lp(6));
        if (t.seasonPercent > 0) {
            String win = t.seasonFrom + "  -  " + t.seasonTo;
            pc.addView(tv(T("season_lbl") + ": " + t.seasonPercent + "%  " + win, 12, TEAL, false), lp(6));
        }
        View dv = new View(this);
        dv.setBackgroundColor(0x140A1F33);
        LinearLayout.LayoutParams dvlp = new LinearLayout.LayoutParams(-1, dp(1));
        dvlp.topMargin = dp(12);
        pc.addView(dv, dvlp);
        LinearLayout totalRow = new LinearLayout(this);
        totalRow.setGravity(Gravity.CENTER_VERTICAL);
        bkTotalLbl = tv("", 13, MUTED, false);
        bkTotalTxt = tv("", 20, NAVY, true);
        totalRow.addView(bkTotalLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        totalRow.addView(bkTotalTxt);
        if (rtl()) mirrorRow(totalRow);
        pc.addView(totalRow, lp(12));
        TextView note = tv(L4("No online payment. Pay the guide in cash on the day of the trip, the full amount before the trip ends.",
                "\u0411\u0435\u0437 \u043e\u043d\u043b\u0430\u0439\u043d-\u043e\u043f\u043b\u0430\u0442\u044b. \u041e\u043f\u043b\u0430\u0442\u0430 \u043d\u0430\u043b\u0438\u0447\u043d\u044b\u043c\u0438 \u0433\u0438\u0434\u0443 \u0432 \u0434\u0435\u043d\u044c \u043f\u043e\u0435\u0437\u0434\u043a\u0438, \u0432\u0441\u044f \u0441\u0443\u043c\u043c\u0430 \u0434\u043e \u043a\u043e\u043d\u0446\u0430 \u043f\u043e\u0435\u0437\u0434\u043a\u0438.",
                "Nessun pagamento online. Si paga in contanti alla guida il giorno del viaggio, l'intero importo entro la fine del viaggio.",
                "\u0645\u0641\u064a\u0634 \u062f\u0641\u0639 \u0623\u0648\u0646\u0644\u0627\u064a\u0646 \u2014 \u0628\u062a\u062f\u0641\u0639 \u0643\u0627\u0634 \u0644\u0644\u0645\u0631\u0634\u062f \u064a\u0648\u0645 \u0627\u0644\u0631\u062d\u0644\u0629\u060c \u0648\u0627\u0644\u0645\u0628\u0644\u063a \u0643\u0627\u0645\u0644 \u0642\u0628\u0644 \u0646\u0647\u0627\u064a\u0629 \u0627\u0644\u0631\u062d\u0644\u0629."), 12, MUTED, false);
        note.setGravity(ga);
        pc.addView(note, lp(12));
        b.addView(pc, lp(10));

        // 4. where the guide picks them up
        LinearLayout kc = (LinearLayout) card(14);
        kc.setBackground(round(Color.WHITE, 20));
        TextView kl = tv(T("pickup") + "  \u00b7  " + T("required_lbl"), 13, TEAL, true);
        kl.setGravity(ga);
        kc.addView(kl);
        // The office already runs a fixed set of pickup places for this trip, so the tourist taps
        // one instead of typing it. Typing stays available for anyone staying somewhere else.
        final java.util.List<String> placeNames = new java.util.ArrayList<String>();
        if (t != null && t.pickups != null) {
            for (String raw : t.pickups.split("\n")) {
                String ln = raw.trim();
                if (ln.isEmpty()) continue;
                int bar = ln.indexOf('|');
                String nm = (bar > 0 ? ln.substring(0, bar) : ln).trim();
                if (!nm.isEmpty()) placeNames.add(nm);
            }
        }
        if (!placeNames.isEmpty()) {
            Flow pf = new Flow(this, rtl(), dp(6));
            final java.util.List<TextView> placeChips = new java.util.ArrayList<TextView>();
            for (final String nm : placeNames) {
                final TextView ch = tv(nm, 13, NAVY, true);
                ch.setPadding(dp(12), dp(8), dp(12), dp(8));
                boolean on = nm.equalsIgnoreCase(bkPickupText);
                ch.setBackground(round(on ? 0xFFE2D3B4 : 0xFFEFE8D8, 18));
                ch.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        bkPickupText = nm;
                        if (bkPickup != null) bkPickup.setText(nm);
                        for (TextView x : placeChips) x.setBackground(round(0xFFEFE8D8, 18));
                        ch.setBackground(round(0xFFE2D3B4, 18));
                    }
                });
                placeChips.add(ch);
                pf.addView(ch);
            }
            kc.addView(pf, lp(8));
        }
        bkPickup = field(T("pickup_hint"), false);
        if (!bkPickupText.isEmpty()) bkPickup.setText(bkPickupText);
        bkPickup.addTextChangedListener(new android.text.TextWatcher() {
            public void afterTextChanged(android.text.Editable e2) {
                bkPickupText = e2.toString();
                // The refusal disappears the moment the field stops being empty.
                if (bkPickupErr != null && !e2.toString().trim().isEmpty()) bkPickupErr.setVisibility(View.GONE);
                paintBookBar();
                saveBookDraft();
            }
            public void beforeTextChanged(CharSequence s2, int a, int b, int c) { }
            public void onTextChanged(CharSequence s2, int a, int b, int c) { }
        });
        kc.addView(bkPickup, lp(8));
        // A refusal belongs under the box it is about, not in a toast that leaves the screen.
        bkPickupErr = tv(T("pickup_need"), 13, RED, false);
        bkPickupErr.setGravity(ga);
        bkPickupErr.setVisibility(View.GONE);
        kc.addView(bkPickupErr, lp(4));
        TextView pickHelp = tv(L4("We'll confirm the pickup time the day before.",
                "\u0412\u0440\u0435\u043c\u044f \u043f\u043e\u0434\u0431\u043e\u0440\u0430 \u043f\u043e\u0434\u0442\u0432\u0435\u0440\u0434\u0438\u043c \u043d\u0430\u043a\u0430\u043d\u0443\u043d\u0435.",
                "Confermiamo l'orario di pick-up il giorno prima.",
                "\u0647\u0646\u0623\u0643\u062f \u0645\u064a\u0639\u0627\u062f \u0627\u0644\u0627\u0633\u062a\u0642\u0628\u0627\u0644 \u064a\u0648\u0645 \u0642\u0628\u0644\u0647\u0627."), 13, 0xFF4A5560, false);
        pickHelp.setGravity(ga);
        kc.addView(pickHelp, lp(6));
        // L-08: the guide needs a number. A profile that has none gets the field, and it is required.
        final String profilePhone = store.session() == null || store.session().phone == null ? "" : store.session().phone;
        bkPhone = field("+20 100 000 0000", false);
        if (!profilePhone.isEmpty()) bkPhone.setText(fmtPhone(profilePhone));
        bkPhone.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        bkPhone.setTextDirection(View.TEXT_DIRECTION_RTL);
        bkPhone.setGravity(ga | Gravity.CENTER_VERTICAL);
        if (profilePhone.isEmpty()) {
            TextView phl = tv(T("phone") + "  \u00b7  " + T("required_lbl"), 13, TEAL, true);
            phl.setGravity(ga);
            b.addView(phl, lp(14));
            b.addView(bkPhone, lp(6));
            bkPhoneErr = tv(T("phone_need"), 13, RED, false);
            bkPhoneErr.setGravity(ga);
            bkPhoneErr.setVisibility(View.GONE);
            b.addView(bkPhoneErr, lp(4));
            bkPhone.addTextChangedListener(new android.text.TextWatcher() {
                public void afterTextChanged(android.text.Editable x) {
                    if (bkPhoneErr != null && !x.toString().trim().isEmpty()) bkPhoneErr.setVisibility(View.GONE);
                    paintBookBar();
                }
                public void beforeTextChanged(CharSequence x, int a2, int b2, int c2) { }
                public void onTextChanged(CharSequence x, int a2, int b2, int c2) { }
            });
        }
        b.addView(kc, lp(14));

        // A12-01: the confirm press lives in the pinned bar, not at the end of a long form.
        final Button okb = btn(T("confirm"), CORAL);
        tap(okb, new Runnable() { public void run() {
            if (bkPhone != null) {
                String typed = bkPhone.getText().toString().trim();
                boolean known = store.session() != null && store.session().phone != null
                        && !store.session().phone.isEmpty();
                if (typed.isEmpty() && !known) {
                    if (bkPhoneErr != null) bkPhoneErr.setText(T("phone_need"));
                    showFieldError(bkPhoneErr, bkPhone);
                    return;
                }
                if (!typed.isEmpty() && CloudStore.e164(typed).isEmpty()) {
                    if (bkPhoneErr != null) bkPhoneErr.setText(T("phone_bad"));
                    showFieldError(bkPhoneErr, bkPhone);
                    return;
                }
                if (!typed.isEmpty() && !typed.equals(store.session() == null ? "" : store.session().phone)
                        && store.cloud != null) {
                    store.cloud.savePhone(typed, new CloudStore.Done<Void>() {
                        public void ok(Void x) { confirmBooking(t, okb); }
                        public void fail(Exception e) { showError(e); }
                    });
                    return;
                }
            }
            confirmBooking(t, okb);
        } });
        okb.setVisibility(View.GONE);
        bkConfirmAction = new Runnable() { public void run() { okb.performClick(); } };
        paintBookBar();

        paintBooking();
    }


    /** The month picker behind "Show more dates": pick any day, jump straight to its departures. */
    void monthPicker(final java.util.LinkedHashMap<String, List<String>> days) {
        java.util.Date start = Dates.parse(bkDate);
        java.util.Calendar c = java.util.Calendar.getInstance();
        if (start != null) c.setTime(start);
        android.app.DatePickerDialog d = new android.app.DatePickerDialog(locCtx(), new android.app.DatePickerDialog.OnDateSetListener() {
            public void onDateSet(android.widget.DatePicker view, int y, int m, int d2) {
                String iso = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, d2);
                if (!days.containsKey(iso)) {
                    toast(L4("No departures that day.", "\u0412 \u044d\u0442\u043e\u0442 \u0434\u0435\u043d\u044c \u0432\u044b\u0435\u0437\u0434\u043e\u0432 \u043d\u0435\u0442.", "Nessuna partenza quel giorno.", "\u0645\u0641\u064a\u0634 \u0645\u063a\u0627\u062f\u0631\u0627\u062a \u0627\u0644\u064a\u0648\u0645 \u062f\u0647."));
                    return;
                }
                bkDate = iso;
                List<String> ts = days.get(iso);
                bkTime = ts == null || ts.isEmpty() ? "" : ts.get(0);
                bkSeats = 1;
                paintBooking();
            }
        }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH));
        d.show();
    }


    /** The day of the month, digits only: the month name lives in the row above the grid. */
    String dayNumber(String iso) {
        if (iso == null || iso.length() < 10) return iso == null ? "" : iso;
        String d = iso.substring(8, 10);
        return d.startsWith("0") ? d.substring(1) : d;
    }


    /** Repaints the day chips, the departure chips and the money, without rebuilding the screen. */
    void paintBooking() {
        saveBookDraft();
        Store.Trip t = store.trip(curTrip);
        if (t == null || bkDatesRow == null) return;
        final java.util.LinkedHashMap<String, List<String>> days = bkDays(t);
        // Seats per day, so each date can say how it stands before it is tapped.
        final java.util.HashMap<String, Integer> dayLeft = new java.util.HashMap<String, Integer>();
        final java.util.HashMap<String, Integer> dayTotal = new java.util.HashMap<String, Integer>();
        for (String day : days.keySet()) {
            List<String> ts0 = days.get(day);
            int l0 = 0, tot0 = 0;
            if (ts0 == null || ts0.isEmpty()) {
                Store.Departure d0 = store.departure(t.id, day);
                if (d0 != null) { l0 += d0.seatsLeft; tot0 += d0.seatsTotal; }
            } else {
                for (String tm0 : ts0) {
                    Store.Departure d0 = store.departure(t.id, day + " " + tm0);
                    if (d0 != null) { l0 += d0.seatsLeft; tot0 += d0.seatsTotal; }
                }
            }
            dayLeft.put(day, l0);
            dayTotal.put(day, tot0);
        }
        // Start on the first day that still has seats, not on a closed one.
        if (days.isEmpty()) {
            bkDate = "";
        } else if (bkDate.isEmpty() || !days.containsKey(bkDate) || dayLeft.get(bkDate) <= 0) {
            String pick = "";
            for (String day : days.keySet()) { if (dayLeft.get(day) > 0) { pick = day; break; } }
            if (pick.isEmpty()) pick = days.keySet().iterator().next();
            if (!pick.equals(bkDate)) {
                bkDate = pick;
                List<String> pts = days.get(pick);
                bkTime = pts == null || pts.isEmpty() ? "" : pts.get(0);
                bkSeats = 1;
            }
        }
        bkDatesRow.removeAllViews();
        // Fifteen dates fill the grid; the rest sit behind one month picker.
        final int dayKeysAll = days.size();
        java.util.List<String> dayKeys = new java.util.ArrayList<String>(days.keySet());
        final boolean more = dayKeys.size() > 15;
        if (more && !datesExpanded) dayKeys = dayKeys.subList(0, 15);
        // 193-SU-01: the cell carries only the weekday and the day number. The month leaves the cell
        // and becomes a full-width row before the first date of each month, so no language can break
        // a month name inside a 63dp box.
        String shownMonth = "";
        Flow monthGrid = null;
        for (final String day : dayKeys) {
            int dLeft = dayLeft.get(day) == null ? 0 : dayLeft.get(day);
            boolean full = dLeft <= 0;
            boolean sel = day.equals(bkDate);
            java.util.Date dt = Dates.parse(day);
            String monthKey = day.length() >= 7 ? day.substring(0, 7) : day;
            if (!monthKey.equals(shownMonth)) {
                shownMonth = monthKey;
                TextView sep = tv(dt == null ? monthKey
                        : new java.text.SimpleDateFormat("LLLL yyyy", loc()).format(dt), 12, 0xFF4A5560, true);
                sep.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
                slp.topMargin = dp(monthGrid == null ? 0 : 12);
                slp.bottomMargin = dp(6);
                bkDatesRow.addView(sep, slp);
                monthGrid = new Flow(this, rtl(), dp(8));
                LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -2);
                glp.bottomMargin = dp(2);
                bkDatesRow.addView(monthGrid, glp);
            }
            // A12-08: the weekday sits over the day number. A12-03: a date only talks about seats
            // when they are nearly gone, and never when chosen.
            String dow = dt == null ? "" : new java.text.SimpleDateFormat("EEE", loc()).format(dt);
            String top = dow;
            int topColor = sel ? NAVY : 0xFF4A5560;
            if (!sel && (full || (dLeft > 0 && dLeft <= 5))) {
                top = full ? L4("Full", "\u041c\u0435\u0441\u0442 \u043d\u0435\u0442", "Completo", "\u0645\u0643\u062a\u0645\u0644")
                        : dLeft + " " + L4("left", "\u0441\u0432\u043e\u0431.", "liberi", "\u0645\u062a\u0627\u062d");
                topColor = 0xFFC0392B;
            }
            TextView c = tv("", 13, full ? MUTED : NAVY, true);
            c.setSingleLine(false);
            c.setMaxLines(2);
            c.setGravity(Gravity.CENTER);
            c.setIncludeFontPadding(false);
            c.setMinWidth(dp(63));
            c.setMinHeight(dp(76));
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                c.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            }
            c.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
            c.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
            if (sel) {
                c.setBackground(round(0xFFC8A24A, 14));
            } else {
                GradientDrawable dbg = new GradientDrawable();
                dbg.setColor(full ? 0xFFF2EEE6 : Color.WHITE);
                dbg.setCornerRadius(dp(14));
                dbg.setStroke(dp(1), full ? 0xFFE7E1D4 : 0xFFEDE6D6);
                c.setBackground(dbg);
            }
            c.setPadding(dp(6), dp(8), dp(6), dp(8));
            if (full) c.setAlpha(0.55f);
            android.text.SpannableString two = new android.text.SpannableString(top + "\n" + dayNumber(day));
            two.setSpan(new android.text.style.ForegroundColorSpan(topColor), 0, top.length(), 0);
            two.setSpan(new android.text.style.RelativeSizeSpan(0.9f), 0, top.length(), 0);
            two.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.NORMAL), 0, top.length(), 0);
            two.setSpan(new android.text.style.ForegroundColorSpan(full ? MUTED : NAVY), top.length() + 1, two.length(), 0);
            two.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), top.length() + 1, two.length(), 0);
            c.setText(two);
            if (!full) {
                c.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        bkDate = day;
                        List<String> ts = bkDays(store.trip(curTrip)).get(day);
                        bkTime = ts == null || ts.isEmpty() ? "" : ts.get(0);
                        bkSeats = 1;
                        paintBooking();
                    }
                });
            }
            monthGrid.addView(c);
        }
        if (bkMonthLbl != null) {
            java.util.Date md = Dates.parse(bkDate);
            bkMonthLbl.setText(md == null ? "" : new java.text.SimpleDateFormat("LLLL yyyy", loc()).format(md));
        }
        if (bkMoreBox != null) {
            bkMoreBox.removeAllViews();
            if (more && !datesExpanded) {
                View mrule = new View(this);
                mrule.setBackgroundColor(0xFFEDE6D6);
                LinearLayout.LayoutParams mrl = new LinearLayout.LayoutParams(-1, dp(1));
                mrl.topMargin = dp(12); mrl.bottomMargin = dp(12);
                bkMoreBox.addView(mrule, mrl);
                LinearLayout sm = new LinearLayout(this);
                sm.setGravity(Gravity.CENTER);
                sm.setMinimumHeight(dp(48));
                TextView smt = tv(String.format(L4("Show all %d dates", "\u0412\u0441\u0435 %d \u0434\u0430\u0442", "Mostra tutte le %d date", "\u0627\u0639\u0631\u0636 \u0643\u0644 \u0627\u0644\u062a\u0648\u0627\u0631\u064a\u062e (%d)"), dayKeysAll), 15, NAVY, true);
                ImageView cal = new ImageView(this);
                cal.setImageResource(R.drawable.ic_doc);
                cal.setColorFilter(NAVY);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(20), dp(20));
                if (rtl()) clp.leftMargin = dp(8); else clp.rightMargin = dp(8);
                if (rtl()) { sm.addView(smt); sm.addView(cal, clp); } else { sm.addView(cal, clp); sm.addView(smt); }
                sm.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { monthPicker(days); }
                });
                bkMoreBox.addView(sm, new LinearLayout.LayoutParams(-1, dp(48)));
            }
        }
        bkTimesBox.removeAllViews();
        List<String> ts = days.get(bkDate);
        if (ts == null || ts.isEmpty()) {
            bkTimesBox.addView(tv(L4("Whole day", "\u0412\u0435\u0441\u044c \u0434\u0435\u043d\u044c", "Tutto il giorno", "\u0627\u0644\u064a\u0648\u0645 \u0643\u0644\u0647"), 12, MUTED, false));
        } else {
            if (ts.size() == 1) {
                // A13-02: one departure is a fact, not a choice - read it as a line.
                TextView one = tv(L4("Departure", "\u041e\u0442\u043f\u0440\u0430\u0432\u043b\u0435\u043d\u0438\u0435", "Partenza", "\u0627\u0644\u0645\u063a\u0627\u062f\u0631\u0629")
                        + "  \u00b7  " + Dates.time(ts.get(0), LN[li]), 15, NAVY, true);
                one.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
                bkTimesBox.addView(one);
            } else {
                for (final String tm : ts) {
                    boolean sel = tm.equals(bkTime);
                    TextView c = tv(Dates.time(tm, LN[li]), 13, NAVY, true);
                    c.setBackground(round(sel ? CORAL : 0xFFEFE8D8, 16));
                    c.setPadding(dp(14), dp(8), dp(14), dp(8));
                    c.setGravity(Gravity.CENTER);
                    c.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { bkTime = tm; bkSeats = 1; paintBooking(); }
                    });
                    bkTimesBox.addView(c);
                }
            }
        }
        Store.Departure d = store.departure(t.id, bkSlot());
        int left = d == null ? t.seatsTotal : d.seatsLeft;
        if (bkSeats < 1) bkSeats = 1;
        if (left > 0 && bkSeats > left) bkSeats = left;
        boolean noSlot = bkSlot().isEmpty();
        if (noSlot) {
            // A tourist never sees the admin wording about setting the schedule.
            bkLeftTxt.setText(adminUi() ? T("no_departures")
                    : L4("No departures available right now", "\u0421\u0432\u043e\u0431\u043e\u0434\u043d\u044b\u0445 \u0434\u0430\u0442 \u043f\u043e\u043a\u0430 \u043d\u0435\u0442",
                         "Nessuna data disponibile al momento", "\u0645\u0641\u064a\u0634 \u0645\u0648\u0627\u0639\u064a\u062f \u0645\u062a\u0627\u062d\u0629 \u062d\u0627\u0644\u064a\u064b\u0627"));
        } else {
            bkLeftTxt.setText(String.format(java.util.Locale.US, T("dep_left"), left, Math.max(1, t.seatsTotal)));
        }
        bkLeftTxt.setTextColor(noSlot ? MUTED : (left > 0 ? GREENOK : RED));
        bkLeftTxt.setVisibility(noSlot ? View.VISIBLE : View.GONE);
        bkSeatsTxt.setText(nd(String.valueOf(bkSeats)));
        if (bkPlusBtn != null) bkPlusBtn.setAlpha(bkSeats >= Math.max(1, left) ? 0.45f : 1f);
        if (bkKidsTxt != null) {
            if (bkChildren > bkSeats) bkChildren = bkSeats;
            bkKidsTxt.setText(nd(String.valueOf(bkChildren)));
            if (bkKidsPlus != null) bkKidsPlus.setAlpha(bkChildren >= bkSeats ? 0.45f : 1f);
        }
        // The label is the total, full stop: the number of people sits on its own row above.
        if (bkPriceSeen <= 0) bkPriceSeen = usdOf(t);
        bkTotalLbl.setText(nd(L4("Total", "\u0418\u0442\u043e\u0433\u043e", "Totale", "\u0627\u0644\u0625\u062c\u0645\u0627\u0644\u064a")));
        bkTotalTxt.setText(tripMoneySeatsKids(t, bkSeats, bkChildren));
        if (bkBarTotal != null) bkBarTotal.setText(tripMoneySeatsKids(t, bkSeats, bkChildren));
    }


    void bookDialog(final Store.Trip t) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(10), dp(20), dp(0));
        final List<Store.Departure> deps = store.departures(t.id);
        chosenSlot = firstOpenStart(t.id);
        f.addView(tv(t.title(li), 20, NAVY, true));
        Extras.couponBlock((MainActivity) this, f);
        f.addView(tv(tripMoney(t) + "  \u00b7  " + T("per_person") + "  \u00b7  " + T("pay_cash"),
                12, MUTED, false), lp(4));
        f.addView(tv(T("pick_dep"), 13, INK, true), lp(14));
        final TextView chosenView = tv(chosenSlot.isEmpty() ? T("no_departures") : Dates.fmt(chosenSlot, LN[li]), 15, TEAL, true);
        final LinearLayout depBox = new LinearLayout(this);
        depBox.setOrientation(LinearLayout.VERTICAL);
        for (final Store.Departure d : deps) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(round(d.start.equals(chosenSlot) ? 0x33C8A24A : 0xFFEFE8D8, 12));
            row.setPadding(dp(12), dp(9), dp(12), dp(9));
            row.addView(tv(Dates.fmt(d.start, LN[li]), 13, d.soldOut() ? MUTED : INK, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tv(String.format(java.util.Locale.US, T("dep_left"), d.seatsLeft, d.seatsTotal),
                    11, d.soldOut() ? RED : GREENOK, true));
            if (!d.soldOut()) {
                row.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        chosenSlot = d.start;
                        chosenView.setText(Dates.fmt(d.start, LN[li]));
                        for (int k = 0; k < depBox.getChildCount(); k++) {
                            Store.Departure dd = deps.get(k);
                            depBox.getChildAt(k).setBackground(round(dd.start.equals(chosenSlot) ? 0x33C8A24A : 0xFFEFE8D8, 12));
                        }
                    }
                });
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.topMargin = dp(6);
            depBox.addView(row, rp);
        }
        if (deps.isEmpty()) depBox.addView(tv(T("no_departures"), 12, MUTED, false));
        f.addView(depBox, lp(8));
        f.addView(chosenView, lp(8));
        final EditText pickup = field(T("pickup_hint"), false);
        // A trip that runs pickup points asks for one. A trip that runs none does not: asking for a
        // place the office never collects from is a question with no answer, so the field is not
        // drawn and the trip's own meeting note takes its place.
        final boolean runsPickups = t.pickups != null && !t.pickups.trim().isEmpty();
        if (runsPickups) {
            f.addView(tv(T("pickup"), 15, INK, true), lp(14));
            f.addView(pickup, lp(6));
        } else {
            String meet = t.meet(li);
            if (meet != null && !meet.trim().isEmpty()) {
                f.addView(tv(String.format(java.util.Locale.US, T("meeting_point"), meet), 13, INK, true), lp(14));
            }
        }
        f.addView(tv(T("seats"), 13, INK, true), lp(14));
        final EditText seats = field(T("seats"), false);
        seats.setInputType(InputType.TYPE_CLASS_NUMBER);
        seats.setText("1");
        f.addView(seats, lp(8));
        final EditText kids = field(T("children_hint"), false);
        kids.setInputType(InputType.TYPE_CLASS_NUMBER);
        kids.setText("0");
        // A number of children larger than the seats is not silently turned into zero: it is said
        // under the field, the button that would book it goes quiet, and one press fixes it.
        final TextView kidsErr = tv("", 13, RED, false);
        kidsErr.setVisibility(View.GONE);
        final TextView kidsFix = tv("", 13, TEAL, true);
        kidsFix.setVisibility(View.GONE);
        if (t.childPrice > 0) {
            f.addView(tv(T("children") + "  ·  " + tripChildMoney(t), 13, INK, true), lp(14));
            f.addView(kids, lp(8));
            f.addView(kidsErr, lp(4));
            f.addView(kidsFix, lp(4));
        }
        kidsFix.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            int n;
            try { n = Integer.parseInt(seats.getText().toString().trim()); } catch (Exception x) { n = 0; }
            kids.setText(String.valueOf(Math.max(0, n)));
        } });
        // L-08: the guide needs a number, and a booking made from the app carried none.
        f.addView(tv(T("phone"), 13, INK, true), lp(14));
        final EditText phoneF = field("+20 100 000 0000", false);
        phoneF.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        String havePhone = store.session() == null ? "" : store.session().phone;
        if (havePhone != null && !havePhone.isEmpty()) phoneF.setText(havePhone);
        f.addView(phoneF, lp(8));
        ScrollView sc = new ScrollView(this);
        sc.addView(f);
        final Dialog dlg = sheet(sc);
        // DS-23.1: the button that commits the booking states the total it commits, from the same
        // function the confirmation card reads, and it follows the seat field.
        final Button bookBtn = btn(String.format(java.util.Locale.US, T("book_for_btn"), tripMoneyTimes(t, 1)), CORAL);
        // The same test the confirm runs, drawn as the fields are typed, so the answer is on screen
        // before the press instead of after it.
        final Runnable checkKids = new Runnable() { public void run() {
            int n;
            try { n = Integer.parseInt(seats.getText().toString().trim()); } catch (Exception x) { n = 0; }
            int k;
            try { k = Integer.parseInt(kids.getText().toString().trim()); } catch (Exception x) { k = 0; }
            boolean over = k > n;
            kidsErr.setVisibility(over ? View.VISIBLE : View.GONE);
            kidsFix.setVisibility(over && n > 0 ? View.VISIBLE : View.GONE);
            if (over) {
                kidsErr.setText(kidsMaxText(n));
                kidsFix.setText(String.format(java.util.Locale.US, T("kids_set_max"), n));
            }
            bookBtn.setEnabled(!over);
            bookBtn.setAlpha(over ? 0.45f : 1f);
        } };
        seats.addTextChangedListener(new android.text.TextWatcher() {
            public void afterTextChanged(android.text.Editable e) {
                int n;
                try { n = Integer.parseInt(e.toString().trim()); } catch (Exception x) { n = 0; }
                bookBtn.setText(String.format(java.util.Locale.US, T("book_for_btn"), tripMoneyTimes(t, Math.max(1, n))));
                checkKids.run();
            }
            public void beforeTextChanged(CharSequence s2, int a2, int b2, int c2) { }
            public void onTextChanged(CharSequence s2, int a2, int b2, int c2) { }
        });
        kids.addTextChangedListener(new android.text.TextWatcher() {
            public void afterTextChanged(android.text.Editable e) { checkKids.run(); }
            public void beforeTextChanged(CharSequence s2, int a2, int b2, int c2) { }
            public void onTextChanged(CharSequence s2, int a2, int b2, int c2) { }
        });
        f.addView(dialogActionsOf(bookBtn, new Runnable() {
            public void run() {
                int n;
                try { n = Integer.parseInt(seats.getText().toString().trim()); }
                catch (Exception e) { n = 0; }
                if (n < 1) { toast(T("bad_data")); return; }
                Store.Departure picked = store.departure(t.id, chosenSlot);
                if (picked == null || n > picked.seatsLeft) { toast(T("no_seats")); return; }
                String pk = runsPickups ? pickup.getText().toString().trim() : "";
                if (runsPickups && pk.isEmpty()) { toast(T("pickup_need")); return; }
                int k;
                try { k = Integer.parseInt(kids.getText().toString().trim()); }
                catch (Exception e) { k = 0; }
                if (k < 0) k = 0;
                // Checked again at the press: the field is checked as it is typed, but the confirm
                // is the write, and the write is what has to be right.
                if (k > n) { toast(kidsMaxText(n)); return; }
                if (busy) return;
                busy = true;
                final int count = n;
                final int kidsCount = k;
                final String selected = chosenSlot;
                final String typedPhone = phoneF.getText().toString().trim();
                final Runnable doBook = new Runnable() { public void run() {
                    store.book(t.id, count, kidsCount, li, pk, selected, new CloudStore.Done<Store.Booking>() {
                        public void ok(Store.Booking b) { busy = false; dlg.dismiss(); showConfirm(t, b, count, pk, selected); }
                        public void fail(Exception e) { busy = false; showError(e); }
                    });
                } };
                boolean known = store.session() != null && store.session().phone != null
                        && !store.session().phone.isEmpty();
                if (typedPhone.isEmpty() && !known) { busy = false; toast(T("phone_need")); return; }
                if (!typedPhone.isEmpty() && CloudStore.e164(typedPhone).isEmpty()) { busy = false; toast(T("phone_bad")); return; }
                if (typedPhone.isEmpty() || typedPhone.equals(store.session() == null ? "" : store.session().phone)) {
                    doBook.run();
                    return;
                }
                // The number goes on the profile first, so the booking copies it.
                if (store.cloud == null) { doBook.run(); return; }
                store.cloud.savePhone(typedPhone, new CloudStore.Done<Void>() {
                    public void ok(Void x) { doBook.run(); }
                    public void fail(Exception e) { busy = false; showError(e); }
                });
            }
        }, dlg));
        dlg.show();
    }


    // ---- every review of one trip: twenty at a time, newest or best first ----
    String allRevTripId = "";
    final java.util.List<Store.Review> allRevRows = new java.util.ArrayList<>();
    com.google.firebase.firestore.DocumentSnapshot allRevLast;
    boolean allRevTop = false, allRevHasMore = true, allRevBusy = false, allRevFailed = false;
    String allRevLoadedFor = "";

    void openAllReviews(String tripId) {
        allRevTripId = tripId == null ? "" : tripId;
        allRevRows.clear(); allRevLast = null;
        allRevTop = false; allRevHasMore = true; allRevBusy = false; allRevFailed = false;
        allRevLoadedFor = "";
        screen = "allrev";
        render();
    }

    private void reloadAllReviews() {
        allRevRows.clear(); allRevLast = null;
        allRevHasMore = true; allRevFailed = false; allRevLoadedFor = "";
        render();
    }

    private void loadAllReviews() {
        if (allRevBusy || !allRevHasMore || allRevTripId.isEmpty()) return;
        allRevBusy = true;
        allRevLoadedFor = allRevTripId + (allRevTop ? "|top" : "|new");
        final String want = allRevLoadedFor;
        store.loadReviewsPage(allRevTripId, allRevTop, allRevLast, new CloudStore.Done<CloudStore.RevPage>() {
            public void ok(CloudStore.RevPage page) {
                allRevBusy = false;
                if (!want.equals(allRevLoadedFor)) return;   // the sort changed while this was in flight
                allRevRows.addAll(page.rows);
                allRevLast = page.last;
                allRevHasMore = page.hasMore;
                render();
            }
            public void fail(Exception e) {
                allRevBusy = false;
                allRevFailed = true;
                render();
            }
        });
    }

    void allReviewsScreen(LinearLayout b) {
        final Store.Trip t = store.trip(allRevTripId);
        if (t == null) {
            b.addView(emptyState(R.drawable.ic_star, T("no_reviews"), "", null, null), lp(6));
            return;
        }
        b.addView(tv(t.title(li), 16, NAVY, true), lp(10));
        double avg = store.avgRating(t.id);
        if (avg > 0) b.addView(tv(String.format(java.util.Locale.US, "\u2605 %.1f  \u00b7  %d",
                avg, store.reviewCount(t.id)), 14, GOLDTX, true), lp(8));

        // Two chips, the same shape as the notification filters: 32dp, radius 16, the chosen one navy.
        LinearLayout srt = new LinearLayout(this);
        final TextView cNew = chip(T("rev_newest"), allRevTop ? 0xFFEFE8D8 : NAVY, allRevTop ? 0xFF4A5560 : 0xFFFFFFFF, 12);
        final TextView cLow = chip(T("rev_low"), allRevTop ? NAVY : 0xFFEFE8D8, allRevTop ? 0xFFFFFFFF : 0xFF4A5560, 12);
        cNew.setMinHeight(dp(32));
        cLow.setMinHeight(dp(32));
        cNew.setGravity(android.view.Gravity.CENTER);
        cLow.setGravity(android.view.Gravity.CENTER);
        cNew.setTypeface(cNew.getTypeface(), android.graphics.Typeface.BOLD);
        cLow.setTypeface(cLow.getTypeface(), android.graphics.Typeface.BOLD);
        cNew.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (allRevTop) { allRevTop = false; reloadAllReviews(); } }
        });
        cLow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (!allRevTop) { allRevTop = true; reloadAllReviews(); } }
        });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, -2, 1);
        l2.leftMargin = dp(6);
        srt.addView(cNew, l1);
        srt.addView(cLow, l2);
        b.addView(srt, lp(10));

        if (allRevFailed) {
            b.addView(tv(T("load_failed"), 14, NAVY, true), lp(4));
            b.addView(tv(T("load_failed_sub"), 13, MUTED, false), lp(2));
            Button again = btn(T("retry"), CORAL);
            again.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { allRevFailed = false; allRevLoadedFor = ""; render(); }
            });
            b.addView(again, lp(10));
            return;
        }
        if (allRevRows.isEmpty()) {
            b.addView(tv(L4("Loading reviews...", "\u0417\u0430\u0433\u0440\u0443\u0437\u043a\u0430 \u043e\u0442\u0437\u044b\u0432\u043e\u0432...", "Caricamento recensioni...", "\u0628\u0646\u062d\u0645\u0651\u0644 \u0627\u0644\u062a\u0642\u064a\u064a\u0645\u0627\u062a..."),
                    13, MUTED, false), lp(6));
        }
        for (final Store.Review r : allRevRows) b.addView(reviewCard(r), lp(6));
        if (!allRevRows.isEmpty() && allRevHasMore) {
            Button more = btn(L4("Show more reviews", "\u041f\u043e\u043a\u0430\u0437\u0430\u0442\u044c \u0435\u0449\u0451", "Mostra altre", "\u0634\u0648\u0641 \u062a\u0642\u064a\u064a\u0645\u0627\u062a \u0623\u0643\u062a\u0631"), NAVY);
            more.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { loadAllReviews(); }
            });
            b.addView(more, lp(10));
        }
        // The first page is asked for once the screen exists, not on every redraw.
        if (!allRevBusy && !allRevFailed && allRevLoadedFor.isEmpty()) loadAllReviews();
    }

    /** One review as a card, shared by the trip page and the all-reviews screen. */
    View reviewCard(final Store.Review r) {
        LinearLayout c = (LinearLayout) card(12);
        c.addView(tv(r.name + "  " + stars(r.rating) + (r.hidden ? "  [" + T("hidden_tag") + "]" : ""),
                13, INK, true));
        if (r.ts > 0) c.addView(tv(Dates.ts(r.ts, LN[li]), 12, MUTED, false), lp(2));
        if (r.editedAt > 0) c.addView(tv(T("edited_tag"), 11, MUTED, false), lp(2));
        if (!r.comment.isEmpty()) c.addView(tv(r.comment, 13, INK, false), lp(4));
        if (!r.photos.isEmpty()) {
            LinearLayout ph = new LinearLayout(this);
            for (String p : r.photos) {
                ImageView iv = new ImageView(this);
                try {
                    byte[] raw = android.util.Base64.decode(p.startsWith("b64:") ? p.substring(4) : p, android.util.Base64.DEFAULT);
                    iv.setImageBitmap(BitmapFactory.decodeByteArray(raw, 0, raw.length));
                } catch (Exception e) { android.util.Log.w("JSPhoto", "photo thumbnail could not be decoded", e); }
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(80), dp(80));
                pp.rightMargin = dp(6);
                ph.addView(iv, pp);
            }
            c.addView(ph, lp(4));
        }
        return c;
    }

    void reviewsBlock(LinearLayout b, final Store.Trip t, Store.User u) {
        boolean admin = adminUi();
        // Ten reviews of this trip, read while the page is open. The list is no longer downloaded
        // for the whole app, so this is the only place that reads review documents.
        store.watchTripReviews(t.id);
        b.addView(tv(T("reviews"), 15, NAVY, true), lp(22));
        double avg = store.avgRating(t.id);
        if (avg > 0) {
            b.addView(tv(String.format(java.util.Locale.US, "\u2605 %.1f  \u00b7  %d", avg,
                    store.reviewCount(t.id)), 14, GOLDTX, true), lp(4));
        }
        List<Store.Review> rs = new ArrayList<Store.Review>(store.reviews(t.id, admin));
        // A failed load is not "no reviews yet": the second sentence is what made an empty screen
        // look like a healthy one for hours.
        if (rs.isEmpty() && store.cloud != null && store.cloud.reviewsFailed) {
            b.addView(tv(T("load_failed"), 14, NAVY, true), lp(4));
            b.addView(tv(T("load_failed_sub"), 13, MUTED, false), lp(2));
            Button again = btn(T("retry"), CORAL);
            again.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { store.cloud.reloadTrips(); render(); }
            });
            b.addView(again, lp(10));
            return;
        }
        if (rs.size() > 1) {
            LinearLayout srt = new LinearLayout(this);
            final Button bNew = btn(T("rev_newest"), reviewSort == 0 ? NAVY : MUTED);
            final Button bTop = btn(T("rev_top"), reviewSort == 1 ? NAVY : MUTED);
            bNew.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { reviewSort = 0; render(); } });
            bTop.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { reviewSort = 1; render(); } });
            LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, -2, 1);
            LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, -2, 1);
            l2.leftMargin = dp(6);
            srt.addView(bNew, l1);
            srt.addView(bTop, l2);
            b.addView(srt, lp(6));
        }
        java.util.Collections.sort(rs, new java.util.Comparator<Store.Review>() {
            public int compare(Store.Review x, Store.Review y) {
                if (reviewSort == 1 && x.rating != y.rating) return y.rating - x.rating;
                return Long.compare(y.ts, x.ts);
            }
        });
        if (rs.isEmpty()) b.addView(emptyState(R.drawable.ic_star, T("no_reviews"),
                L4("Reviews will appear here once tourists write them.", "\u041e\u0442\u0437\u044b\u0432\u044b \u043f\u043e\u044f\u0432\u044f\u0442\u0441\u044f \u0437\u0434\u0435\u0441\u044c, \u043a\u043e\u0433\u0434\u0430 \u0442\u0443\u0440\u0438\u0441\u0442\u044b \u0438\u0445 \u043d\u0430\u043f\u0438\u0448\u0443\u0442.", "Le recensioni appariranno qui quando i turisti le scrivono.", "\u0627\u0644\u062a\u0642\u064a\u064a\u0645\u0627\u062a \u0647\u062a\u0638\u0647\u0631 \u0647\u0646\u0627 \u0644\u0645\u0627 \u0627\u0644\u0632\u0648\u0627\u0631 \u064a\u0643\u062a\u0628\u0648\u0647\u0627."), null, null), lp(6));
        if (store.reviewCount(t.id) > rs.size()) {
            // Ten fit on the page; the rest live on their own screen, ten at a time.
            LinearLayout all = new LinearLayout(this);
            all.setOrientation(LinearLayout.HORIZONTAL);
            all.setGravity(android.view.Gravity.CENTER_VERTICAL);
            all.setMinimumHeight(dp(44));
            all.setClickable(true);
            all.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openAllReviews(t.id); }
            });
            TextView label = tv(T("all_reviews_word"), 13, 0xFF8A6A1F, true);
            label.setTypeface(label.getTypeface(), android.graphics.Typeface.BOLD);
            all.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            TextView num = tv("(" + store.reviewCount(t.id) + ")", 13, 0xFF8A6A1F, true);
            num.setTypeface(num.getTypeface(), android.graphics.Typeface.BOLD);
            num.setPadding(0, 0, dp(8), 0);
            all.addView(num);
            TextView arrow = tv(rtl() ? "‹" : "›", 16, 0xFF8A6A1F, true);
            all.addView(arrow);
            b.addView(all, lp(8));
        }
        for (final Store.Review r : rs) {
            LinearLayout c = (LinearLayout) card(12);
            c.addView(tv(r.name + "  " + stars(r.rating) + (r.hidden ? "  [" + T("hidden_tag") + "]" : ""),
                    13, INK, true));
            if (r.ts > 0) c.addView(tv(Dates.ts(r.ts, LN[li]), 12, MUTED, false), lp(2));
            if (r.editedAt > 0) c.addView(tv(T("edited_tag"), 11, MUTED, false), lp(2));
            if (!r.comment.isEmpty()) c.addView(tv(r.comment, 13, INK, false), lp(4));
            if (!r.photos.isEmpty()) {
                LinearLayout ph = new LinearLayout(this);
                for (String p : r.photos) {
                    ImageView iv = new ImageView(this);
                    try {
                        byte[] raw = android.util.Base64.decode(p.startsWith("b64:")?p.substring(4):p, android.util.Base64.DEFAULT);
                        iv.setImageBitmap(BitmapFactory.decodeByteArray(raw, 0, raw.length));
                    } catch (Exception e) { android.util.Log.w("JSPhoto", "photo thumbnail could not be decoded", e); }
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(80), dp(80));
                    pp.rightMargin = dp(6);
                    ph.addView(iv, pp);
                }
                c.addView(ph, lp(6));
            }
            if (r.reply != null && !r.reply.isEmpty()) c.addView(replyBox(r), lp(6));
            if (admin) {
                Button hb = btn(r.hidden ? T("unhide") : T("hide"), MUTED);
                hb.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { store.setReviewHidden(r.id, !r.hidden,saved()); }
                });
                c.addView(hb, lp(6));
            }
            b.addView(c, lp(8));
        }
        // A9-01/A9-11: a review is written after a completed trip, not from the trip page.
    }


    void reviewDialog(final Store.Trip t) { reviewDialog(t == null ? "" : t.id, ""); }

    void reviewDialog(final String tripId, final String bookingId) {
        draftOpen=true;
        pendingPhotos = new ArrayList<String>();
        final int[] rating = {5};
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(10), dp(20), 0);
        final TextView st = tv(stars(5), 24, GOLDTX, false);
        f.addView(st);
        st.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, android.view.MotionEvent e) {
                int n = (int) Math.ceil(5.0 * Math.max(1, Math.min(v.getWidth(), e.getX())) / Math.max(1, v.getWidth()));
                rating[0] = Math.max(1, Math.min(5, n));
                st.setText(stars(rating[0]));
                return true;
            }
        });
        final EditText cm = field(T("review_hint"), false);
        cm.setSingleLine(false);
        cm.setMinLines(3);
        f.addView(cm, lp(8));
        photoCount = tv("0/3", 12, MUTED, false);
        Button ap = btn(T("add_photo"), NAVY);
        ap.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (pendingPhotos.size() >= 3) { toast(T("photo_max")); return; }
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("image/*");
                startActivityForResult(i, 41);
            }
        });
        f.addView(ap, lp(8));
        f.addView(photoCount, lp(4));
        ScrollView sc = new ScrollView(this);
        sc.addView(f);
        final AlertDialog review=new AlertDialog.Builder(this).setTitle(T("write_review")).setView(sc)
                .setPositiveButton(T("send"),null).setNegativeButton(T("cancel"),null).create();
        review.setOnDismissListener(di->{draftOpen=false;});
        review.setOnShowListener(di->review.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(busy)return;busy=true;review.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            String comment=cm.getText().toString().trim();
            if(comment.length()>1000){busy=false;review.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);toast(T("bad_data"));return;}
            store.addReview(bookingId,tripId,rating[0],comment,new ArrayList<>(pendingPhotos),new CloudStore.Done<Void>(){
                public void ok(Void n){busy=false;draftOpen=false;review.dismiss();toast(T("review_ok"));render();}
                public void fail(Exception e){busy=false;review.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);showError(e);}
            });
        }));review.show();
    }


    /** Seven days from the first write: after that the review is history. */
    static boolean reviewEditable(Store.Review r) {
        return r != null && r.ts > 0 && System.currentTimeMillis() - r.ts <= 7L * 24 * 3600 * 1000;
    }

    /**
     * The review the tourist already wrote: read back, and still theirs to change for seven days.
     * ts never moves, so the window closes on the first write and not on the last edit.
     */
    void showMyReview(final Store.Review r) {
        if (reviewEditable(r) && r.id != null && !r.id.isEmpty()) { editReviewDialog(r); return; }
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(10), dp(20), 0);
        f.addView(tv(stars(r.rating), 24, GOLDTX, false));
        if (r.editedAt > 0) f.addView(tv(T("edited_tag"), 11, MUTED, false), lp(2));
        if (r.comment != null && !r.comment.isEmpty()) f.addView(tv(r.comment, 14, INK, false), lp(8));
        if (r.reply != null && !r.reply.isEmpty()) f.addView(replyBox(r), lp(10));
        new AlertDialog.Builder(this).setTitle(T("see_review")).setView(f)
                .setPositiveButton(T("close"), null).show();
    }

    /** The same stars and words, opened on what was already written. One save, no second entry. */
    void editReviewDialog(final Store.Review r) {
        draftOpen = true;
        final int[] rating = {Math.max(1, Math.min(5, r.rating))};
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(10), dp(20), 0);
        final TextView st = tv(stars(rating[0]), 24, GOLDTX, false);
        f.addView(st);
        st.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, android.view.MotionEvent e) {
                int n = (int) Math.ceil(5.0 * Math.max(1, Math.min(v.getWidth(), e.getX())) / Math.max(1, v.getWidth()));
                rating[0] = Math.max(1, Math.min(5, n));
                st.setText(stars(rating[0]));
                return true;
            }
        });
        if (r.editedAt > 0) f.addView(tv(T("edited_tag"), 11, MUTED, false), lp(2));
        final EditText cm = field(T("review_hint"), false);
        cm.setSingleLine(false);
        cm.setMinLines(3);
        cm.setText(r.comment == null ? "" : r.comment);
        f.addView(cm, lp(8));
        ScrollView sc = new ScrollView(this);
        sc.addView(f);
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle(T("rate_trip")).setView(sc)
                .setPositiveButton(T("cfg_save"), null).setNegativeButton(T("cancel"), null).create();
        dlg.setOnDismissListener(di -> { draftOpen = false; });
        dlg.setOnShowListener(di -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (busy) return;
            busy = true;
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            String text = cm.getText().toString().trim();
            if (text.length() > 1000) { busy = false; dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true); toast(T("bad_data")); return; }
            store.cloud.editReview(r.id, rating[0], text, new CloudStore.Done<Void>() {
                public void ok(Void n) { busy = false; draftOpen = false; dlg.dismiss(); toast(T("review_ok")); render(); }
                public void fail(Exception e) { busy = false; dlg.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true); showError(e); }
            });
        }));
        dlg.show();
    }

    void ticketsList(LinearLayout b) {
        Store.User u = store.session();
        List<Store.Booking> all = store.bookings();
        java.util.Collections.sort(all, new java.util.Comparator<Store.Booking>() { public int compare(Store.Booking x, Store.Booking y) { if (x.ts != y.ts) return x.ts > y.ts ? -1 : 1; return y.code.compareTo(x.code); } });
        int shown = 0;
        for (final Store.Booking k : all) {
            if (!k.uid.equals(store.cloud==null?u.email:u.uid)) continue;
            shown++;
            LinearLayout c = (LinearLayout) card(14);
            c.addView(tv(k.title, 15, INK, true));
            c.addView(tv(Dates.fmt(k.date, LN[li]) + "  \u00b7  " + seatCount(k.seats), 13, MUTED, false), lp(4));
            c.addView(tv(k.code, 20, TEAL, true), lp(6));
            c.addView(tv(k.cancelled() ? T("cancelled_tag") : T("st_booked"), 12,
                    !k.cancelled() ? GREEN_TXT : RED, true), lp(4));
            // A boarded booking says so, so the review it earns reads as earned.
            c.addView(moneyBlock(k), lp(8));
            if (!k.payments.isEmpty()) {
                StringBuilder ph = new StringBuilder();
                for (Store.Payment p : k.payments) {
                    if (ph.length() > 0) ph.append("    ");
                    ph.append("+").append(bookingPayMoney(k, p.amount, p.amountUsd));
                }
                c.addView(tv(T("pay_history") + ":  " + ph, 12, MUTED, false), lp(3));
            }
            LinearLayout row = new LinearLayout(this);
            // One primary button, and it changes with the trip: the ticket before, the review after,
            // and the review once written. There is no fourth button and no review entry anywhere else.
            final Store.Review mine = store.cloud == null ? null : store.cloud.reviewFor(k.id);
            if (reviewOpen(k)) {
                // 192-AR-09: one primary per card. The review is the outline action, never a second
                // filled button beside the ticket.
                Button rv = mine == null ? btnOutline(T("rate_trip"), 0xFFC8A24A) : btnOutline(T("see_review"), 0xFFC8A24A);
                rv.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (mine != null) { showMyReview(mine); return; }
                        reviewDialog(k.tripId, k.id);
                    }
                });
                row.addView(rv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            } else {
                Button q = btn(T("show_qr"), 0xFFC8A24A);
                q.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { showQr(k.code, k.title, k.date, k.seats); }
                });
                row.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            c.addView(row, lp(10));
            // 192-AR-09: cancelling is a quiet red link under the actions, not a third button
            // competing with the ticket.
            if (!k.cancelled()) {
                // 192-AR-18: the same red link as the details screen, underlined in both places.
                TextView cx = tv(T("cancel_book"), 14, RED, true);
                cx.setPaintFlags(cx.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
                cx.setGravity(Gravity.CENTER);
                cx.setPadding(0, dp(10), 0, dp(4));
                cx.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        confirmCancelBooking(k, false);
                    }
                });
                c.addView(cx);
            }
            b.addView(c, lp(12));
        }
        if (shown == 0) b.addView(emptyState(R.drawable.ic_ticket, T("no_bookings"),
                L4("Bookings will appear here as they come in.", "\u0411\u0440\u043e\u043d\u0438 \u043f\u043e\u044f\u0432\u044f\u0442\u0441\u044f \u0437\u0434\u0435\u0441\u044c \u043f\u043e \u043c\u0435\u0440\u0435 \u043f\u043e\u0441\u0442\u0443\u043f\u043b\u0435\u043d\u0438\u044f.", "Le prenotazioni appariranno qui man mano.", "\u0627\u0644\u062d\u062c\u0648\u0632\u0627\u062a \u0647\u062a\u0638\u0647\u0631 \u0647\u0646\u0627 \u0623\u0648\u0644 \u0645\u0627 \u062a\u064a\u062c\u064a."), null, null), lp(20));
    }
                    }

