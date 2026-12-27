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
 * Fields and the small widgets every screen builds with: cards, buttons, chips, text, dialogs, money and time labels.
 */
abstract class UiHelpers extends UiWidgets {


    /** Compact card for the Top rated row: photo, title, stars, price. */
    View topCard(final Store.Trip t) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(glassBg(18));
        c.setClipToOutline(true);
        c.setElevation(dp(2));
        FrameLayout ph = photo(t.photos().get(0), 110, 16, true);
        c.addView(ph, new LinearLayout.LayoutParams(dp(190), dp(110)));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(10), dp(8), dp(10), dp(10));
        TextView nm = tv(t.title(li), 13, INK, true);
        nm.setMaxLines(1);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        body.addView(nm);
        // A trip with no reviews has no rating yet; printing 0.0 makes a new trip look badly rated.
        int rvc = store.reviewCount(t.id);
        if (rvc > 0) {
            // 197-AR-06: the card carries the average only; the count is on the trip screen.
            body.addView(tv(String.format(java.util.Locale.US, "\u2605 %.1f",
                    store.avgRating(t.id)), 11, 0xFFF0A22E, true), lp(3));
        } else {
            // A new trip has no rating yet, so say that instead of a word the tourist has to guess.
            body.addView(tv(T("no_reviews"), 12, MUTED, false), lp(3));
        }
        body.addView(tv(tripMoney(t), 12, TEAL, true), lp(3));
        c.addView(body);
        tap(c, new Runnable() {
            public void run() { curTrip = t.id; screen = "trip"; render(); }
        });
        return c;
    }



    void homeTopList(LinearLayout b) {
        Store.User u = store.session();
        java.util.List<Store.Trip> rated = new java.util.ArrayList<Store.Trip>();
        for (Store.Trip t : store.trips())
            if (tripVisible(t, u) && store.reviewCount(t.id) > 0 && matchesQuery(t)
                    && (homeCat.isEmpty() || homeCat.equals(Store.catOf(t)))) rated.add(t);
        java.util.Collections.sort(rated, new java.util.Comparator<Store.Trip>() {
            public int compare(Store.Trip a, Store.Trip c) {
                int d = Double.compare(store.avgRating(c.id), store.avgRating(a.id));
                return d != 0 ? d : Integer.compare(store.reviewCount(c.id), store.reviewCount(a.id));
            }
        });
        if (rated.isEmpty()) { b.addView(emptyState(R.drawable.ic_star, T("no_reviews"), L4("Reviews from tourists will show up here.", "\u041e\u0442\u0437\u044b\u0432\u044b \u0442\u0443\u0440\u0438\u0441\u0442\u043e\u0432 \u043f\u043e\u044f\u0432\u044f\u0442\u0441\u044f \u0437\u0434\u0435\u0441\u044c.", "Le recensioni dei turisti appariranno qui.", "\u062a\u0642\u064a\u064a\u0645\u0627\u062a \u0627\u0644\u0632\u0648\u0627\u0631 \u0647\u062a\u0638\u0647\u0631 \u0647\u0646\u0627."), null, null), lp(6)); return; }
        int n = 0;
        for (Store.Trip t : rated) { View c = tripCard(t); b.addView(c, lp(12)); enter(c, 60 * Math.min(++n, 4)); }
    }



    /** Trips grouped by site category. A selected Explore chip narrows this to one group. */
    void homeGroups(LinearLayout b) {
        Store.User u = store.session();
        int shown = 0;
        for (String cat : Store.CATS) {
            if (!homeCat.isEmpty() && !homeCat.equals(cat)) continue;
            java.util.List<Store.Trip> group = new java.util.ArrayList<Store.Trip>();
            for (Store.Trip t : store.trips())
                if (tripVisible(t, u) && Store.catOf(t).equals(cat) && matchesQuery(t)) group.add(t);
            if (group.isEmpty()) continue;
            if (homeSort == 1 || homeSort == 2) {
                final int dir = homeSort == 1 ? 1 : -1;
                java.util.Collections.sort(group, new java.util.Comparator<Store.Trip>() {
                    public int compare(Store.Trip a, Store.Trip c) { return dir * Long.compare(a.price, c.price); }
                });
            } else if (homeSort == 3) {
                java.util.Collections.sort(group, new java.util.Comparator<Store.Trip>() {
                    public int compare(Store.Trip a, Store.Trip c) { return Double.compare(store.avgRating(c.id), store.avgRating(a.id)); }
                });
            }
            b.addView(tv(T(Store.catKey(cat)), 15, NAVY, true), lp(10));
            for (Store.Trip t : group) {
                View card = tripCard(t);
                b.addView(card, lp(8));
                enter(card, 60 * Math.min(shown + 1, 4));
                shown++;
            }
        }
        if (shown == 0) b.addView(tripsEmptyState(), lp(6));
    }



    /** Wraps whole children onto new lines. Right to left when rtl is set. */



    // ---------- build 18: search, filters, the articles and the FAQ, and the WhatsApp button ----------

    /**
     * A search field with its placeholder drawn as a label, because an EditText hint is not painted by
     * every renderer (screenshots came out with an empty box). The label hides as soon as text is typed.
     */
    View searchField(final EditText q, String placeholder, int radius, int bgColor) {
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        if (radius > 0) f.setBackground(round(bgColor, radius));
        q.setBackground(null);
        q.setHint(null);
        f.addView(q, new android.widget.FrameLayout.LayoutParams(-1, dp(46)));
        final TextView ph = tv(placeholder, 15, MUTED, false);
        ph.setPadding(dp(14), 0, dp(14), 0);
        ph.setGravity(Gravity.CENTER_VERTICAL | (rtl() ? Gravity.RIGHT : Gravity.LEFT));
        ph.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { q.requestFocus(); }
        });
        f.addView(ph, new android.widget.FrameLayout.LayoutParams(-1, dp(46)));
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            public void onTextChanged(CharSequence s, int a, int c, int d) { }
            public void afterTextChanged(android.text.Editable s) {
                ph.setVisibility(s == null || s.length() == 0 ? View.VISIBLE : View.GONE);
            }
        });
        ph.setVisibility(q.getText() == null || q.getText().length() == 0 ? View.VISIBLE : View.GONE);
        return f;
    }


    /** WhatsApp stays reachable without covering a title, a price or a card tap target. */
    void addWhatsAppHelp(LinearLayout b) {
        final String number = store.contacts().get("support");
        if (number == null || number.isEmpty()) return;
        Button help = btnOutline(T("wa_help"), GREENOK);
        help.setOnClickListener(v -> Extras.openWhatsApp((MainActivity) UiHelpers.this, number, ""));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.gravity = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        p.topMargin = dp(6);
        b.addView(help, p);
    }



    void openArticle(String id) { curArticle = id; screen = "article"; render(); }



    void articlesScreen(LinearLayout b) {
        tabWordmark(b);
        tabTitle(b, T("articles"));
        Extras.articles((MainActivity) this, b);
    }



    void articleScreen(LinearLayout b) {
        tabWordmark(b);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView bk = tv((rtl() ? "\u2192  " : "\u2190  ") + T("back"), 13, NAVY, true);
        bk.setBackground(round(Color.WHITE, 20));
        bk.setPadding(dp(14), dp(8), dp(14), dp(8));
        bk.setElevation(dp(1));
        tap(bk, new Runnable() { public void run() { screen = "articles"; render(); } });
        top.addView(bk, new LinearLayout.LayoutParams(-2, -2));
        if (rtl()) mirrorRow(top);
        b.addView(top, lp(10));
        Extras.article((MainActivity) this, b, curArticle);
    }



    void faqScreen(LinearLayout b) {
        tabWordmark(b);
        tabTitle(b, T("faq_title"));
        Extras.faq((MainActivity) this, b);
    }



    void fillResults() {
        if (exploreResults == null) return;
        exploreResults.removeAllViews();
        if (exploreQuery.isEmpty() && exploreFilter.isEmpty()) return;
        Store.User u = store.session();
        java.util.List<Store.Trip> hits = new java.util.ArrayList<Store.Trip>();
        for (Store.Trip t : store.trips()) {
            if (!tripVisible(t, u)) continue;
            if (!matches(t)) continue;
            hits.add(t);
        }
        if ("cheap".equals(exploreFilter)) java.util.Collections.sort(hits, new java.util.Comparator<Store.Trip>() {
            public int compare(Store.Trip a, Store.Trip c) { return Long.compare(a.price, c.price); }
        });
        if ("soon".equals(exploreFilter)) java.util.Collections.sort(hits, new java.util.Comparator<Store.Trip>() {
            public int compare(Store.Trip a, Store.Trip c) { return a.nextStart().compareTo(c.nextStart()); }
        });
        if ("near".equals(exploreFilter)) {
            final double[] me = myLoc();
            if (me != null) java.util.Collections.sort(hits, new java.util.Comparator<Store.Trip>() {
                public int compare(Store.Trip a, Store.Trip c) {
                    double[] da = Extras.destOf(a), dc = Extras.destOf(c);
                    // A trip with no coordinates cannot be compared: it goes last, never first.
                    if (da == null && dc == null) return 0;
                    if (da == null) return 1;
                    if (dc == null) return -1;
                    return Double.compare(Extras.km(me[0], me[1], da[0], da[1]),
                            Extras.km(me[0], me[1], dc[0], dc[1]));
                }
            });
            for (Store.Trip t : hits) {
                exploreResults.addView(tripCardH(t), lp(10));
                String kml = Extras.kmLine((MainActivity) this, t, me);
                if (!kml.isEmpty()) exploreResults.addView(tv(kml, 12, MUTED, false), lp(2));
            }
        } else {
            for (Store.Trip t : hits) exploreResults.addView(tripCardH(t), lp(10));
        }
        if (hits.isEmpty()) exploreResults.addView(tv(T("no_results"), 13, MUTED, false), lp(10));
    }



    boolean matches(Store.Trip t) {
        if ("fav".equals(exploreFilter) && !Extras.isFav((MainActivity) this, t.id)) return false;
        if (exploreQuery.isEmpty()) return true;
        String q = exploreQuery.toLowerCase();
        if (t.title(li).toLowerCase().contains(q)) return true;
        if (t.desc(li).toLowerCase().contains(q)) return true;
        return T(Store.catKey(Store.catOf(t))).toLowerCase().contains(q);
    }



    // ---------- build 18 part 2: compare, support, near me ----------

    void openCompare(String a, String b) { cmpA = a; cmpB = b; screen = "compare"; render(); }



    void compareScreen(LinearLayout b) {
        tabWordmark(b);
        tabTitle(b, T("compare"));
        Store.Trip a = store.trip(cmpA), c = store.trip(cmpB);
        if (a == null || c == null) { b.addView(tv(T("no_results"), 13, MUTED, false), lp(10)); return; }
        Extras.compare((MainActivity) this, b, a, c);
        Button again = btn(T("compare_pick"), NAVY);
        again.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Extras.comparePicker((MainActivity) UiHelpers.this, store.trip(cmpA)); }
        });
        b.addView(again, lp(14));
    }



    void supportScreen(LinearLayout b) {
        tabWordmark(b);
        tabTitle(b, T("support_chat"));
        Extras.support((MainActivity) this, b);
    }



    void openSupport(String uid) {
        supportUid = uid == null ? "" : uid;
        supportMsgs = null;
        stopSupportWatch();
        screen = "support";
        render();
    }



    void stopSupportWatch() {
        if (supportWatch != null) { supportWatch.remove(); supportWatch = null; }
    }



    /** The last admin reply the tourist has already looked at, kept between launches. */
    long supportSeenTs() { return sp.getLong("supportSeen", 0L); }



    /** True when the admin answered after the tourist last opened the chat. */
    boolean supportHasNew() { return !adminUi() && supportHeadTs > supportSeenTs(); }



    void markSupportSeen() { if (supportHeadTs > 0) sp.edit().putLong("supportSeen", supportHeadTs).apply(); }



    /** A message time in the reader's own language. */
    String msgClock(long ts) {
        String[] codes = {"en", "ru", "it", "ar"};
        java.util.Locale loc = new java.util.Locale(li >= 0 && li < codes.length ? codes[li] : "en");
        return new java.text.SimpleDateFormat("d MMM, HH:mm", loc).format(new java.util.Date(ts));
    }



    /** The phone's last known position, or null when it has none or the permission is off. */
    double[] myLoc() {
        try {
            if (checkSelfPermission("android.permission.ACCESS_COARSE_LOCATION")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) return null;
            android.location.LocationManager lm =
                    (android.location.LocationManager) getSystemService(android.content.Context.LOCATION_SERVICE);
            if (lm == null) return null;
            android.location.Location best = null;
            String[] ps = {android.location.LocationManager.GPS_PROVIDER,
                    android.location.LocationManager.NETWORK_PROVIDER};
            for (String p : ps) {
                android.location.Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
            if (best == null) return null;
            return new double[]{best.getLatitude(), best.getLongitude()};
        } catch (Exception e) { return null; }
    }



    void toggleNearMe() {
        if (myLoc() == null) {
            requestPermissions(new String[]{"android.permission.ACCESS_COARSE_LOCATION"}, 78);
            toast(T("near_ask"));
            return;
        }
        exploreFilter = "near".equals(exploreFilter) ? "" : "near";
        render();
    }

    /**
     * The answer to the location question. Without this the permission was asked and its answer
     * went nowhere: the tourist allowed location and the screen did not move.
     */
    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req != 78) return;
        boolean granted = res != null && res.length > 0
                && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;
        if (!granted) { toast(T("near_denied")); return; }
        if (myLoc() == null) { toast(T("near_none")); return; }
        exploreFilter = "near";
        render();
    }



    /** A half-filled booking form must survive Android killing the app in the background. */
    void saveBookDraft() {
        if (sp == null || curTrip == null || curTrip.isEmpty()) return;
        sp.edit().putString("bk_trip", curTrip)
                .putString("bk_date", bkDate).putString("bk_time", bkTime)
                .putInt("bk_seats", bkSeats).putInt("bk_children", bkChildren).putString("bk_pickup", bkPickupText).apply();
    }



    /**
     * A14-01: the way out of the sign-in gate. The form comes back exactly as it was left, because
     * openBooking reads the draft that confirmBooking saved before the gate opened.
     */
    /**
     * Where a finished sign-in or sign-up goes when it was started from the booking flow. The trip
     * cache is emptied by logout and refilled by an async listener, so the trip can be missing for a
     * moment right after auth: this waits for it instead of dropping the tourist on Home with their
     * booking gone, which is exactly what used to happen.
     */
    @Override void afterAuth() {
        if (!bkReturnAfterAuth) { screen = "home"; tab = 0; render(); maybeTour(); return; }
        bkReturnAfterAuth = false;
        bkAutoConfirm = true;
        String back = sp == null ? "" : sp.getString("bk_trip", "");
        if (back.isEmpty()) { bkAutoConfirm = false; screen = "home"; tab = 0; render(); return; }
        openBookingWhenReady(back, 0);
    }


    /** Opens the saved booking form as soon as the trip list has it, up to about four seconds. */
    void openBookingWhenReady(final String tripId, final int tries) {
        Store.Trip bt = store.trip(tripId);
        if (bt != null) { openBooking(bt); return; }
        if (tries >= 10) {
            bkAutoConfirm = false;
            screen = "home"; tab = 0; render();
            toast(L4("Your booking details are saved. Open the trip to finish booking.",
                    "\u0414\u0430\u043d\u043d\u044b\u0435 \u0431\u0440\u043e\u043d\u0438 \u0441\u043e\u0445\u0440\u0430\u043d\u0435\u043d\u044b. \u041e\u0442\u043a\u0440\u043e\u0439\u0442\u0435 \u043f\u043e\u0435\u0437\u0434\u043a\u0443, \u0447\u0442\u043e\u0431\u044b \u0437\u0430\u0432\u0435\u0440\u0448\u0438\u0442\u044c \u0431\u0440\u043e\u043d\u044c.",
                    "I dati della prenotazione sono salvati. Apri la gita per completarla.",
                    "\u0628\u064a\u0627\u0646\u0627\u062a \u0627\u0644\u062d\u062c\u0632 \u0645\u062d\u0641\u0648\u0638\u0629. \u0627\u0641\u062a\u062d \u0627\u0644\u0631\u062d\u0644\u0629 \u0639\u0634\u0627\u0646 \u062a\u0643\u0645\u0651\u0644 \u0627\u0644\u062d\u062c\u0632."));
            return;
        }
        new android.os.Handler(getMainLooper()).postDelayed(new Runnable() {
            public void run() { openBookingWhenReady(tripId, tries + 1); }
        }, 400);
    }


    void backToBooking() {
        bkReturnAfterAuth = false;
        String back = sp == null ? "" : sp.getString("bk_trip", "");
        Store.Trip bt = back.isEmpty() ? null : store.trip(back);
        if (bt != null) { openBooking(bt); return; }
        screen = "home"; tab = 0; render();
    }


    /** A14-03: what the gate is for, in one line built from the booking that opened it. */
    String bookingContextLine() {
        Store.Trip t = store.trip(curTrip);
        String lead = L4("Sign in to confirm your booking", "\u0412\u043e\u0439\u0434\u0438\u0442\u0435, \u0447\u0442\u043e\u0431\u044b \u043f\u043e\u0434\u0442\u0432\u0435\u0440\u0434\u0438\u0442\u044c \u0431\u0440\u043e\u043d\u044c", "Accedi per confermare la prenotazione", "\u0633\u062c\u0651\u0644 \u062f\u062e\u0648\u0644\u0643 \u0639\u0634\u0627\u0646 \u062a\u0623\u0643\u062f \u0627\u0644\u062d\u062c\u0632");
        StringBuilder sb = new StringBuilder(lead);
        if (!bkCtxTitle.isEmpty()) sb.append("  \u00b7  ").append(bkCtxTitle);
        String day = bkDate == null ? "" : bkDate.trim();
        try {
            day = new java.text.SimpleDateFormat("d MMM", java.util.Locale.ENGLISH)
                    .format(new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(day));
        } catch (Exception e) { }
        if (!day.isEmpty()) sb.append("  \u00b7  ").append(day);
        if (bkCtxUsd > 0) sb.append("  \u00b7  ").append(amountWithCode(bkCtxUsd, "USD"));
        return sb.toString();
    }



    /** The booking went through, so there is no draft left to keep. */
    void clearBookDraft() {
        if (sp != null) sp.edit().remove("bk_trip").remove("bk_pickup").apply();
    }



    /**
     * A booking the office made while testing carries ZZTEST in the name or the pickup point.
     * The desk must never see one, and the data itself stays where it is.
     */
    static boolean isTestBooking(Store.Booking k) {
        if (k == null) return false;
        String p = k.pickup == null ? "" : k.pickup.toUpperCase(java.util.Locale.US);
        String n = k.name == null ? "" : k.name.toUpperCase(java.util.Locale.US);
        return p.contains("ZZTEST") || n.contains("ZZTEST");
    }



    /** Every booking the desk should see: the real ones. */
    java.util.List<Store.Booking> staffBookings() {
        java.util.List<Store.Booking> out = new java.util.ArrayList<Store.Booking>();
        for (Store.Booking k : store.bookings()) if (!isTestBooking(k)) out.add(k);
        return out;
    }



    boolean customerBook() { return "book".equals(screen) && !staffUi(); }



    /** After a booking goes through: the ticket in full, ending in My Bookings. */
    boolean customerConfirm() { return "confirm".equals(screen) && !staffUi(); }



    /** Remembers the booking that just went through, then opens the confirmation screen. */
    void showConfirm(Store.Trip t, Store.Booking b, int n, String pk, String when) {
        curTrip = t.id;
        lastCode = b.code;
        lastBookingId = b.id;
        lastCount = Math.max(1, n);
        lastPickup = pk == null ? "" : pk;
        lastWhen = when == null ? "" : when;
        clearBookDraft();
        screen = "confirm";
        render();
    }



    void openBooking(Store.Trip t) {
        curTrip = t.id;
        String first = firstOpenStart(t.id);
        bkDate = first.length() >= 10 ? first.substring(0, 10) : "";
        bkTime = first.length() > 11 ? first.substring(11).trim() : "";
        bkSeats = 1;
        bkChildren = 0;
        bkPickup = null;
        bkPickupText = "";
        // Android may have killed the app while this form was half filled: put it back.
        if (sp != null && t.id != null && t.id.equals(sp.getString("bk_trip", ""))) {
            String d = sp.getString("bk_date", ""), tm = sp.getString("bk_time", "");
            String slot = tm == null || tm.isEmpty() ? d : d + " " + tm;
            if (!d.isEmpty() && store.departure(t.id, slot) != null) { bkDate = d; bkTime = tm; }
            bkSeats = Math.max(1, sp.getInt("bk_seats", 1));
            bkChildren = Math.max(0, Math.min(bkSeats, sp.getInt("bk_children", 0)));
            bkPickupText = sp.getString("bk_pickup", "");
        }
        screen = "book";
        saveBookDraft();
        render();
        // A14-01: back from the sign-in gate, the field that was being typed in takes the cursor again.
        if (bkFocusPickup) {
            bkFocusPickup = false;
            if (bkPickup != null) bkPickup.requestFocus();
        }
        // The tourist already pressed Confirm: the gate only asked who they are, so the booking
        // carries on by itself instead of waiting for a second press.
        if (bkAutoConfirm) {
            bkAutoConfirm = false;
            final Store.Trip again = store.trip(curTrip);
            if (again != null) runOnUiThread(new Runnable() { public void run() { confirmBooking(again); } });
        }
    }



    String bkSlot() {
        if (bkDate.isEmpty()) return "";
        return bkTime.isEmpty() ? bkDate : bkDate + " " + bkTime;
    }



    /** The trip schedule grouped by day, today and later only, in the order the guide set it. */
    java.util.LinkedHashMap<String, List<String>> bkDays(Store.Trip t) {
        java.util.LinkedHashMap<String, List<String>> m = new java.util.LinkedHashMap<String, List<String>>();
        String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
        // The departures the app actually sells, not the schedule string on the trip: the trip page,
        // Manage and this form must all read the same list, or a trip can look bookable and be empty.
        java.util.List<String> slots = new java.util.ArrayList<String>();
        for (Store.Departure d : store.departures(t.id)) if (d != null && d.start != null) slots.add(d.start);
        if (slots.isEmpty()) slots = slotList(t);
        for (String s : slots) {
            if (pastSlot(s)) continue;
            String day = s.length() >= 10 ? s.substring(0, 10) : s;
            if (day.compareTo(today) < 0) continue;
            String tm = s.length() > 11 ? s.substring(11).trim() : "";
            List<String> ts = m.get(day);
            if (ts == null) { ts = new ArrayList<String>(); m.put(day, ts); }
            if (!tm.isEmpty() && !ts.contains(tm)) ts.add(tm);
        }
        return m;
    }



    /** One row: a muted label on the start side, a value on the other side. */
    LinearLayout kvRow(String label, TextView value) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(tv(label, 13, MUTED, false), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(value);
        if (rtl()) mirrorRow(r);
        return r;
    }

    /**
     * 192-AR-21: the same row for a value that can run long. The key keeps one line, the value
     * keeps two with 44dp reserved and the row is 66dp, so a wrapped value at font scale 1.3 grows
     * inside the card instead of being covered by the pinned bar.
     */
    LinearLayout kvRowTall(String label, TextView value) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(66));
        TextView k = tv(label, 13, MUTED, false);
        k.setSingleLine(true);
        k.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(k, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        value.setMaxLines(2);
        value.setEllipsize(null);
        value.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        r.addView(value, new LinearLayout.LayoutParams(0, dp(44), 1.4f));
        if (rtl()) mirrorRow(r);
        return r;
    }


    void applyCoupon(String code) {
        if (code == null || code.isEmpty()) { toast(T("coupon_bad")); return; }
        couponCode = code;
        toast(T("coupon_bad"));
    }



    void confirmBooking(final Store.Trip t) { confirmBooking(t, null); }

    /** The same press, with the button that started it so it can say it is working. */
    void confirmBooking(final Store.Trip t, final android.widget.Button go) {
        if (isGuest()) {
            // Everything is chosen first; the account is the last step, and the draft brings the form back.
            bkFocusPickup = bkPickup != null && bkPickup.hasFocus();
            saveBookDraft();
            bkReturnAfterAuth = true;
            toast(T("auth_need"));
            promptSignIn();
            return;
        }
        if (bkSlot().isEmpty()) { toast(T("pick_dep")); return; }
        if (pastSlot(bkSlot())) { toast(T("dep_passed")); render(); return; }
        Store.Departure d = store.departure(t.id, bkSlot());
        if (d == null || d.soldOut()) { toast(T("no_seats")); return; }
        final int count = Math.max(1, Math.min(bkSeats, d.seatsLeft));
        final String place = bkPickup == null ? "" : bkPickup.getText().toString().trim();
        if (place.isEmpty()) { showFieldError(bkPickupErr, bkPickup); paintBookBar(); return; }
        final String selected = bkSlot();
        // ADM-15: the price the tourist was shown is the price they pay, or they are told first.
        final long nowPrice = usdOf(t);
        if (bkPriceSeen > 0 && nowPrice != bkPriceSeen) {
            priceChangedSheet(t, bkPriceSeen, nowPrice);
            return;
        }
        ((Runnable) new Runnable() {
            public void run() {
                if (busy) return;
                busy = true;
                setBusy(go, true, T("busy_booking"));
                store.book(t.id, count, Math.max(0, Math.min(bkChildren, count)), li, place, selected, new CloudStore.Done<Store.Booking>() {
                    public void ok(Store.Booking b) {
                        busy = false;
                        setBusy(go, false, null);
                        showConfirm(t, b, count, place, selected);
                        verifyAfterBooking();
                    }
                    public void fail(Exception e) {
                        busy = false;
                        setBusy(go, false, null);
                        showError(e, new Runnable() { public void run() { confirmBooking(t, go); } });
                    }
                });
            }
        }).run();
    }



    /** The price moved while the form was open: say the number out loud before taking the booking. */
    void priceChangedSheet(final Store.Trip t, long was, final long now) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(24), dp(24), dp(24), dp(20));
        TextView msg = tv(String.format(java.util.Locale.US, T("price_now"), amountWithCode(now, "USD"),
                amountWithCode(was, "USD")), 15, 0xFF4A5560, false);
        f.addView(msg);
        final Dialog dlg = cardDialog(f, 312);
        Button pay = btn(String.format(java.util.Locale.US, T("pay_now"), amountWithCode(now, "USD")), CORAL);
        pay.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.dismiss();
                bkPriceSeen = now;
                confirmBooking(t, null);
            }
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        pp.topMargin = dp(20);
        f.addView(pay, pp);
        TextView cx = textLink(T("cancel"));
        cx.setGravity(Gravity.CENTER);
        cx.setPadding(0, dp(16), 0, 0);
        cx.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        f.addView(cx, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dlg.show();
    }


    /** The email confirmation is asked for once the booking exists, never before it. */
    void verifyAfterBooking() {
        if (store.cloud == null || store.cloud.isVerified()) return;
        store.cloud.sendVerification(new CloudStore.Done<Void>() {
            public void ok(Void v) { toast(T("verify_sent")); }
            public void fail(Exception e) { }
        });
    }


    List<String> slotList(Store.Trip t) {
        List<String> out = new ArrayList<String>();
        if (!t.slots.isEmpty()) for (String x : t.slots.split("\\|")) if (!x.trim().isEmpty()) out.add(x.trim());
        if (out.isEmpty() && !t.date.isEmpty()) out.add(t.date);
        return out;
    }



    /** Fades the list out, rebuilds only that list, and fades it back. The bar above it never redraws. */
    void softSwap(final LinearLayout box, final Runnable rebuild) {
        if (!motion || box.getWindowToken() == null) { rebuild.run(); return; }
        box.animate().cancel();
        box.animate().alpha(0f).setDuration(90).withEndAction(new Runnable() {
            public void run() {
                rebuild.run();
                box.setAlpha(0f);
                box.animate().alpha(1f).setDuration(160).start();
            }
        }).start();
    }


    void styleChip(TextView c, boolean sel, int offColor) {
        c.setTextColor(sel ? Color.WHITE : TEAL);
        c.setBackground(round(sel ? TEAL : offColor, c.getTag() instanceof Integer ? (Integer) c.getTag() : 12));
    }


    /** Home list under the Explore chips: Top rated (when All) and the grouped trips. */
    void fillHome(LinearLayout box) {
        box.removeAllViews();
        if (!staffUi()) homeSections(box);
        else if (homeSeg == 1) homeTopList(box); else homeGroups(box);
    }


    void homeListSection(LinearLayout b) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        b.addView(box);
        homeListBox = box;
        fillHome(box);
    }



    void paintSlot(TextView c, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(on ? 0x33C8A24A : 0xFFEFE8D8);
        g.setCornerRadius(dp(12));
        g.setStroke(dp(on ? 2 : 1), on ? TEAL : 0x22000000);
        c.setBackground(g);
        c.setTextColor(on ? NAVY : MUTED);
    }



    /** Success card: animated check and confetti, the ticket, and the WhatsApp message to the guide. */
    void bookedDialog(final Store.Trip t, final String code, final int n, final String pk, final String when) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setGravity(Gravity.CENTER_HORIZONTAL);
        f.setPadding(dp(16), dp(6), dp(16), dp(6));
        f.addView(new Fx.Done(this, motion), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
        TextView ok = tv(T("book_done"), 24, NAVY, true);
        ok.setGravity(Gravity.CENTER);
        f.addView(ok, lp(0));
        TextView sub = tv(t.title(li) + "  \u00b7  " + when, 13, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        f.addView(sub, lp(4));
        TextView cd = tv(code, 24, TEAL, true);
        cd.setGravity(Gravity.CENTER);
        f.addView(cd, lp(8));
        Store.User me = store.session();
        if (me != null && me.phone != null && !me.phone.trim().isEmpty()) {
            TextView ph = tv(T("phone") + ": " + fmtPhone(me.phone.trim()), 12, MUTED, false);
            ph.setGravity(Gravity.CENTER);
            f.addView(ph, lp(2));
        }
        final String waMsg = String.format(T("wa_msg"), t.title(li), when, n + " " + peopleWord(n), pk, code);
        Button wa = btn(T("contact_wa"), GREENOK);
        wa.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openWhatsApp(store.contacts().get("guide"), waMsg); }
        });
        f.addView(wa, lp(8));
        Button q = btn(T("show_qr"), NAVY);
        q.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showQr(code, t.title(li), when, n); }
        });
        f.addView(q, lp(8));
        contactBlock(f, "guide", String.format(T("wa_msg"), t.title(li), when, n + " " + peopleWord(n), pk, code));
        new AlertDialog.Builder(this).setView(f).setPositiveButton(T("close"), null).show();
    }



    // ---------- reviews ----------



    /** A square 256 px JPEG at quality 80 in the b64: form: about 6-8 KB, small enough to keep on the profile. */
    String avatarB64(Bitmap bm) throws Exception {
        if (bm == null) return null;
        int side = Math.min(bm.getWidth(), bm.getHeight());
        Bitmap sq = Bitmap.createBitmap(bm, (bm.getWidth() - side) / 2, (bm.getHeight() - side) / 2, side, side);
        Bitmap out = Bitmap.createScaledBitmap(sq, 256, 256, true);
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        out.compress(Bitmap.CompressFormat.JPEG, 80, bo);
        if (bo.size() > 60000) { bo.reset(); out.compress(Bitmap.CompressFormat.JPEG, 60, bo); }
        if (bo.size() > 60000) throw new IllegalArgumentException(T("photo_too_big"));
        return "b64:" + android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP);
    }

    /** The profile photo came back from the camera (43) or the gallery (44). */
    void saveAvatarResult(int req, Intent data) {
        Bitmap bm = null;
        try {
            if (req == 43) {
                Object o = data == null || data.getExtras() == null ? null : data.getExtras().get("data");
                if (o instanceof Bitmap) bm = (Bitmap) o;
            } else if (data != null && data.getData() != null) {
                java.io.InputStream in = getContentResolver().openInputStream(data.getData());
                bm = BitmapFactory.decodeStream(in);
                if (in != null) in.close();
            }
            String b64 = avatarB64(bm);
            if (b64 == null || store.cloud == null) { toast(T("photo_failed")); return; }
            store.cloud.savePhoto(b64, new CloudStore.Done<Void>() {
                public void ok(Void x) { toast(T("photo_saved")); render(); }
                public void fail(Exception e) { showError(e); }
            });
        } catch (Exception e) { toast(T("photo_failed")); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        // The camera returns the picture in the extras, not as a Uri, so it is read before the guard.
        if ((req == 43 || req == 44) && res == RESULT_OK) { saveAvatarResult(req, data); return; }
        if ((req != 41 && req != 42) || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            // A review carries one photo and never more: three photos of 130 KB put half a megabyte
            // in one document, and every tourist who opened the page paid for it in mobile data.
            boolean review = req != 42;
            String b64 = review ? compressReview(data.getData()) : compress(data.getData());
            List<String> dest = review ? pendingPhotos : pendingTripPhotos;
            int cap = review ? 1 : 3;
            if (b64 != null && dest.size() < cap) dest.add(b64);
            if (photoCount != null) photoCount.setText(dest.size() + "/" + cap);
        } catch (IllegalArgumentException big) { toast(big.getMessage()); }
          catch (Exception e) { toast(T("bad_data")); }
    }



    /**
     * A review photo: at most 480 px, JPEG 45, and never more than 28,000 bytes before base64.
     * The old cap was 640 px and 60 KB, which made every review page three times heavier than it
     * needs to be: a review photo is a thumbnail beside a comment, not a print (2026-12-24).
     */
    String compressReview(Uri u) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        java.io.InputStream in = getContentResolver().openInputStream(u);
        BitmapFactory.decodeStream(in, null, o);
        in.close();
        int ss = 1;
        while (o.outWidth / ss > 1280 || o.outHeight / ss > 1280) ss *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = ss;
        in = getContentResolver().openInputStream(u);
        Bitmap bm = BitmapFactory.decodeStream(in, null, o);
        in.close();
        if (bm == null) return null;
        float k = Math.min(1f, 480f / Math.max(bm.getWidth(), bm.getHeight()));
        if (k < 1f) bm = Bitmap.createScaledBitmap(bm, Math.round(bm.getWidth() * k), Math.round(bm.getHeight() * k), true);
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        bm.compress(Bitmap.CompressFormat.JPEG, 45, bo);
        if (bo.size() > 28000) { bo.reset(); bm.compress(Bitmap.CompressFormat.JPEG, 35, bo); }
        if (bo.size() > 28000) throw new IllegalArgumentException(T("photo_too_big"));
        return "b64:" + android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP);
    }

    /** Shrinks a picked photo to at most 640 px and JPEG 70, so about 40-90 KB as base64. */
    String compress(Uri u) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        java.io.InputStream in = getContentResolver().openInputStream(u);
        BitmapFactory.decodeStream(in, null, o);
        in.close();
        int ss = 1;
        while (o.outWidth / ss > 1280 || o.outHeight / ss > 1280) ss *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = ss;
        in = getContentResolver().openInputStream(u);
        Bitmap bm = BitmapFactory.decodeStream(in, null, o);
        in.close();
        if (bm == null) return null;
        float k = Math.min(1f, 640f / Math.max(bm.getWidth(), bm.getHeight()));
        if (k < 1f) bm = Bitmap.createScaledBitmap(bm, Math.round(bm.getWidth() * k), Math.round(bm.getHeight() * k), true);
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        bm.compress(Bitmap.CompressFormat.JPEG, 70, bo);
        if(bo.size()>130000){bo.reset();bm.compress(Bitmap.CompressFormat.JPEG,45,bo);}
        if(bo.size()>130000)throw new IllegalArgumentException(T("photo_too_big"));
        return "b64:"+android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP);
    }



    /** Admin bookings filter: a payment-state chip plus a name/code/title search. Pure, so tests cover it. */
    static boolean bookingMatches(Store.Booking k, String payFilter, String q) {
        return bookingMatches(k, payFilter, q, "");
    }

    /** The same filter, plus the number on this phone for a booking the database never carried. */
    static boolean bookingMatches(Store.Booking k, String payFilter, String q, String localPhone) {
        if ("cancelled".equals(payFilter)) {
            if (!k.cancelled()) return false;
        } else if ("paid".equals(payFilter)) {
            if (k.cancelled() || !k.fullyPaid()) return false;
        } else if ("deposit".equals(payFilter)) {
            if (k.cancelled() || !k.depositOnly()) return false;
        } else if ("unpaid".equals(payFilter)) {
            if (k.cancelled() || k.paidTotal() > 0) return false;
        }
        if (q == null) return true;
        q = q.trim().toLowerCase();
        if (q.isEmpty()) return true;
        if (k.name.toLowerCase().contains(q) || k.code.toLowerCase().contains(q)
                || k.title.toLowerCase().contains(q)) return true;
        // A number typed with its country code, spaces or dashes still finds the booking.
        String want = digitsOnly(q);
        if (want.isEmpty()) return false;
        return digitsOnly(k.phone).contains(want) || digitsOnly(localPhone).contains(want);
    }

    /** Digits only, so "+20 100-000-0001" and "01000000001" can meet. */
    static String digitsOnly(String v) {
        if (v == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
        }
        return sb.toString();
    }



    /** Payment-state filter chips for the admin bookings list, scrolled sideways when they overflow. */
    View payFilterChips() {
        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final String[] keys = {"", "unpaid", "deposit", "paid", "cancelled"};
        String[] labels = {T("all"), T("unpaid_chip"), T("deposit_chip"), T("paid_tag"), T("cancelled_tag")};
        payChipViews.clear();
        for (int i = 0; i < keys.length; i++) {
            final String key = keys[i];
            boolean sel = bookingPayFilter.equals(key);
            TextView c = tv(labels[i], 12, sel ? Color.WHITE : TEAL, true);
            c.setTag(12);
            c.setBackground(round(sel ? TEAL : 0x1FC8A24A, 12));
            c.setPadding(dp(8), dp(6), dp(8), dp(6));
            payChipViews.put(key, c);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (bookingPayFilter.equals(key)) return;
                    bookingPayFilter = key; bookingLimit = 20;
                    updateGuestsVisibility();
                    for (java.util.Map.Entry<String, TextView> en : payChipViews.entrySet())
                        styleChip(en.getValue(), bookingPayFilter.equals(en.getKey()), 0x1FC8A24A);
                    softSwap(bookingListBox, new Runnable() { public void run() { fillBookingCards(bookingListBox, true); } });
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = dp(6); p.leftMargin = 0;
            row.addView(c, p);
        }
        scroll.addView(row);
        return scroll;
    }



    /** Full booking sheet: ticket facts, the cash instalments with time and collector, and who cancelled. */
    /** Hands the pickup point to whatever maps app the phone has. */
    void openMaps(String place) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place))));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(place))));
            } catch (Exception e2) { toast(T("no_maps")); }
        }
    }



    /** Opens the phone's calendar with the trip prefilled; nothing is saved until the user confirms. */
    void addToCalendar(Store.Booking k) {
        java.util.Date d = Dates.parse(k.date);
        if (d == null) { toast(T("no_calendar")); return; }
        try {
            long begin = d.getTime();
            long end = begin + 3L * 60L * 60L * 1000L;
            java.util.Date e2 = k.endsAt.isEmpty() ? null : Dates.parse(k.endsAt);
            if (e2 != null && e2.getTime() > begin) end = e2.getTime();
            Intent i = new Intent(Intent.ACTION_INSERT);
            i.setData(CalendarContract.Events.CONTENT_URI);
            i.putExtra(CalendarContract.Events.TITLE, k.title);
            i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin);
            i.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end);
            i.putExtra(CalendarContract.Events.EVENT_LOCATION, k.pickup);
            i.putExtra(CalendarContract.Events.DESCRIPTION, k.code);
            startActivity(i);
        } catch (Exception e) { toast(T("no_calendar")); }
    }


    LinearLayout section(LinearLayout parent, String title) {
        parent.addView(tv(title, 12, MUTED, true), lp(12));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(round(0xFFF3EEE2, 12));
        box.setPadding(dp(12), dp(8), dp(12), dp(8));
        parent.addView(box, lp(4));
        return box;
    }


    void kv(LinearLayout box, String key, String val, int valColor) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView kt = atStart(tv(key, 13, MUTED, false));
        row.addView(kt, new LinearLayout.LayoutParams(-2, -2));
        TextView v = atEnd(tv(val, 15, valColor, true));
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0, -2, 1f);
        vp.leftMargin = dp(10); vp.rightMargin = dp(10);
        row.addView(v, vp);
        box.addView(row, lp(5));
    }


    /** Reverses a horizontal row's children so Arabic reads right to left even without framework mirroring. */
    /**
     * The screen tree already carries the layout direction: applyDirection() sets it on the root, so
     * every horizontal LinearLayout lays its children out right to left in Arabic by itself.
     * Reversing the children here as well flipped every row back to left to right, which is why this
     * is now a no-op. Dialogs set their own direction in sheet() and cardDialog() for the same reason.
     */
    void mirrorRow(LinearLayout row) {
    }



    /** The booking cards under the admin search and filters; rebuilt in place on every keystroke. */
    // ---------- build 18: book again, change the number of people, ask for a review after the trip ----------

    /** One tap from an old booking back into the booking screen, on the same day when it is still open. */
    void rebook(Store.Booking k) {
        Store.Trip t = store.trip(k.tripId);
        if (t == null) return;
        openBooking(t);
        String day = k.date != null && k.date.length() >= 10 ? k.date.substring(0, 10) : "";
        String tm = k.date != null && k.date.length() > 11 ? k.date.substring(11).trim() : "";
        java.util.LinkedHashMap<String, List<String>> days = bkDays(t);
        if (days.containsKey(day)) { bkDate = day; bkTime = tm; }
        if (k.seats > 0) bkSeats = k.seats;
        render();
    }



    boolean tripEnded(Store.Booking k) {
        String now = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                .format(new java.util.Date());
        String end = k.endsAt == null || k.endsAt.isEmpty() ? k.date : k.endsAt;
        return end != null && end.length() >= 10 && end.compareTo(now) < 0;
    }



    /**
     * The review opens from the departure time, not the end: by the end the phone is in a bag.
     * A booking with no startAt falls back to endsAt, then to date, and never opens without a time.
     * A no-show never opens: someone who never came cannot rate a trip they never saw.
     */
    boolean reviewOpen(Store.Booking k) {
        if (k == null || k.cancelled() || k.noShowAt > 0) return false;
        String at = k.startAt != null && !k.startAt.isEmpty() ? k.startAt
                : (k.endsAt != null && !k.endsAt.isEmpty() ? k.endsAt : k.date);
        if (at == null || at.length() < 10) return false;
        String now = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(new java.util.Date());
        return at.compareTo(now) <= 0;
    }

    boolean reviewed(String tripId) {
        Store.User u = store.session();
        if (u == null || u.uid.isEmpty()) return true;
        for (Store.Review r : store.reviews(tripId, false)) if (u.uid.equals(r.uid)) return true;
        return false;
    }



    void addArabicBookingDateLine(LinearLayout card, String value, int top, int direction) {
        TextView line = tv(value, 12, MUTED, false);
        line.setTextDirection(direction);
        line.setGravity(Gravity.RIGHT);
        card.addView(line, lp(top));
    }



    // ---------- guide cash collection ----------
    String payLabel(Store.Booking k) {
        if (k.fullyPaid()) return T("paid_tag");
        return k.depositOnly() ? T("deposit_tag") : T("unpaid_tag");
    }


    /** Full cash has to be in before the trip ends; a trip day already gone means the balance is late. */
    boolean overdue(Store.Booking k) {
        if (k.fullyPaid()) return false;
        if (k.endsAt == null || k.endsAt.isEmpty()) return false; // end not specified: never guess lateness
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US);
            java.util.Date end = f.parse(k.endsAt);
            return end != null && end.getTime() < System.currentTimeMillis();
        } catch (Exception e) { return false; }
    }


    int payColor(Store.Booking k) {
        if (k.fullyPaid()) return GREENOK;
        if (overdue(k)) return RED;
        return k.depositOnly() ? TEAL : CORAL;
    }



    /** Guide enters the code from the tourist's QR, gets the booking, then confirms the cash. */
    void scanTicketSheet() {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), 0);
        f.addView(tv(T("scan_ticket"), 20, NAVY, true));
        f.addView(tv(T("scan_hint"), 12, MUTED, false), lp(4));
        final EditText code = field(T("code_hint"), false);
        code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        f.addView(code, lp(12));
        final Dialog dlg = sheet(f);
        Button cam = btn(T("scan_camera"), CORAL);
        cam.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { scanWithCamera(dlg); }
        });
        f.addView(cam, lp(8));
        Button find = btnQuiet(T("find_booking"));
        find.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openByCode(code.getText().toString(), dlg); }
        });
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        flp.topMargin = dp(4);
        f.addView(find, flp);
        dlg.show();
    }



    /** The booking code inside a ticket QR ("JST-CODE | title | date | seats") or a typed code. */
    static String ticketCode(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        int bar = t.indexOf('|');
        if (bar >= 0) t = t.substring(0, bar).trim();
        if (t.toUpperCase(java.util.Locale.US).startsWith("JST-")) t = t.substring(4);
        return t.trim().toUpperCase(java.util.Locale.US);
    }



    /** Finds the booking for a scanned or typed code and shows what the gate needs to know. */
    boolean openByCode(String raw, Dialog dlg) {
        String c = ticketCode(raw);
        Store.Booking found = null;
        for (Store.Booking k : store.bookings()) if (!c.isEmpty() && k.code.equalsIgnoreCase(c)) found = k;
        if (dlg != null) dlg.dismiss();
        if (found == null) {
            scanCode = c;
            scanBookingId = "";
            scanState = "notfound";
        } else {
            scanCode = found.code;
            scanBookingId = found.id;
            scanState = found.cancelled() ? "cancelled" : (found.usedAt > 0 ? "used" : "ready");
        }
        screen = "scanresult";
        render();
        return true;
    }


    /** ADM-23: the scan answers one question - can this person board - and takes no money. */
    void scanResultScreen(LinearLayout b) {
        final Store.Booking k = scanBooking();
        boolean notFound = "notfound".equals(scanState) || k == null;
        boolean used = k != null && k.usedAt > 0 && !"done".equals(scanState);
        boolean cancelled = k != null && k.cancelled();
        boolean done = "done".equals(scanState);

        // The close glyph sits 16dp from the edge, the way out of a full screen.
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView x = tv("\u00d7", 24, NAVY, true);
        x.setGravity(Gravity.CENTER);
        x.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { screen = "home"; tab = 2; render(); }
        });
        top.addView(x, new LinearLayout.LayoutParams(dp(48), dp(48)));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        if (rtl()) mirrorRow(top);
        // A finished boarding shows no close button: Scan next and Done are the only two ways on.
        if (!done) b.addView(top);

        int discBg; int markColor; String mark; int titleColor = NAVY;
        String title; String sub;
        if (notFound) { discBg = 0xFFEDE6D6; markColor = 0xFF4A5560; mark = "?"; title = T("scan_not_found"); sub = scanCode; }
        else if (cancelled) { discBg = 0xFFFBEAE9; markColor = 0xFFC0392B; mark = "\u00d7"; title = T("scan_cancelled"); sub = ltrBlock(k.code); }
        else if (used) { discBg = 0xFFFBF3DF; markColor = 0xFF8A6A1F; mark = "!"; title = T("scan_used"); sub = ltrBlock(k.code); }
        else if (done) { discBg = 0xFF157347; markColor = 0xFFFFFFFF; mark = "\u2713"; title = T("scan_checked_in"); sub = k == null ? "" : ltrBlock(k.code); }
        else { discBg = 0xFFE6F0E9; markColor = 0xFF157347; mark = "\u2713"; title = T("scan_ready"); sub = k == null ? "" : ltrBlock(k.code); }

        LinearLayout centre = new LinearLayout(this);
        centre.setOrientation(LinearLayout.VERTICAL);
        centre.setGravity(Gravity.CENTER_HORIZONTAL);
        if (!notFound && !cancelled && !used) {
            // A clean 40dp tick inside the disc, the same stroke in every direction.
            ImageView tick = new ImageView(this);
            tick.setImageResource(R.drawable.ic_check);
            tick.setColorFilter(markColor);
            android.widget.FrameLayout discBox = new android.widget.FrameLayout(this);
            discBox.setBackground(round(discBg, 48));
            android.widget.FrameLayout.LayoutParams tp = new android.widget.FrameLayout.LayoutParams(dp(40), dp(40));
            tp.gravity = Gravity.CENTER;
            discBox.addView(tick, tp);
            centre.addView(discBox, new LinearLayout.LayoutParams(dp(96), dp(96)));
        } else {
            TextView disc = tv(mark, 44, markColor, true);
            disc.setGravity(Gravity.CENTER);
            disc.setBackground(round(discBg, 48));
            centre.addView(disc, new LinearLayout.LayoutParams(dp(96), dp(96)));
        }
        TextView tt = tv(title, 24, titleColor, true);
        tt.setGravity(Gravity.CENTER);
        centre.addView(tt, lp(20));
        TextView ss = tv(sub, 15, 0xFF4A5560, false);
        ss.setGravity(Gravity.CENTER);
        ss.setSingleLine(true);
        centre.addView(ss, lp(6));
        b.addView(centre, lp(24));

        if (k != null && !notFound) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable cg = new GradientDrawable();
            cg.setColor(android.graphics.Color.WHITE);
            cg.setCornerRadius(dp(20));
            cg.setStroke(dp(1), 0xFFEDE6D6);
            card.setBackground(cg);
            card.setPadding(dp(16), dp(16), dp(16), dp(16));
            card.addView(tv(k.title, 17, INK, true));
            card.addView(tv(friendlyName(k.name) + "  \u00b7  " + peopleCount(k.seats), 15, 0xFF4A5560, false), lp(4));
            card.addView(tv(Dates.fmt(k.date, LN[li]), 15, 0xFF4A5560, false), lp(2));
            // No pickup point here: the guest is standing in front of the gate.
            // The money is stated on the card, never offered as a button.
            TextView pay = tv(k.fullyPaid() ? T("paid_tag")
                    : T("unpaid_tag") + "  \u00b7  " + bookingPayMoney(k, k.due(), k.dueUsd()),
                    15, k.fullyPaid() ? 0xFF157347 : 0xFF8A6A1F, true);
            card.addView(pay, lp(8));
            if (done && k.usedAt > 0) {
                // The proof that the boarding was recorded: time and the admin who did it.
                String by = k.scannedBy == null || k.scannedBy.isEmpty() ? "" : k.scannedBy;
                card.addView(tv(String.format(java.util.Locale.US, T("checked_in_proof"),
                        clockTime(k.usedAt), by),
                        13, 0xFF157347, true), lp(6));
            }
            if (cancelled) {
                // The gate needs to know when and by whom, not only that the ticket is dead.
                String when = k.cancelledAt > 0 ? Dates.ts(k.cancelledAt, LN[li]) : "";
                // A uid is not a person: the tourist reads as the guest, an admin by their name.
                String by = k.cancelledBy == null ? "" : k.cancelledBy;
                if ("tourist".equals(by)) by = friendlyName(k.name);
                else by = adminName(by);
                if (!when.isEmpty()) {
                    card.addView(tv(by.isEmpty()
                            ? String.format(java.util.Locale.US, T("scan_cancelled_on"), when, "")
                            : String.format(java.util.Locale.US, T("scan_cancelled_on"), when, by),
                            15, 0xFFC0392B, true), lp(8));
                }
            }
            if (used && k.usedAt > 0)
                card.addView(tv(T("checked_in_at") + "  " + Dates.ts(k.usedAt, LN[li])
                        + (k.scannedBy == null || k.scannedBy.isEmpty() ? "" : "  \u00b7  " + k.scannedBy),
                        15, 0xFF8A6A1F, true), lp(8));
            b.addView(card, lp(16));
        }

        if (!notFound && !cancelled && !used && !done && k != null) {
            Button in = btn(T("check_in"), CORAL);
            in.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { doCheckIn(k, (Button) v); }
            });
            b.addView(in, btnLp(16, 54));
            // A ready ticket ends with a way out, not with "scan next": nobody has boarded yet.
            TextView close0 = textLink(T("close"));
            close0.setGravity(Gravity.CENTER);
            close0.setPadding(0, dp(16), 0, 0);
            close0.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { screen = "home"; tab = 2; render(); }
            });
            b.addView(close0, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else if (done) {
            Button next = btn(T("scan_next"), CORAL);
            next.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { scanTicketSheet(); }
            });
            b.addView(next, btnLp(16, 54));
            TextView finish = tv(T("done_word"), 15, NAVY, true);
            finish.setGravity(Gravity.CENTER);
            finish.setPadding(0, dp(16), 0, 0);
            finish.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { screen = "home"; tab = 2; render(); }
            });
            b.addView(finish, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else if (notFound) {
            Button again = btn(T("scan_try_again"), CORAL);
            again.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { scanTicketSheet(); }
            });
            b.addView(again, btnLp(16, 54));
            TextView close = textLink(T("close"));
            close.setGravity(Gravity.CENTER);
            close.setPadding(0, dp(16), 0, 0);
            close.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { screen = "home"; tab = 2; render(); }
            });
            b.addView(close, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            // Already in or cancelled: no second check-in and no way past it from here.
            TextView close = textLink(T("close"));
            close.setGravity(Gravity.CENTER);
            close.setPadding(0, dp(16), 0, 0);
            close.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { screen = "home"; tab = 2; render(); }
            });
            b.addView(close, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        // A good ticket and a problem sound different, so the gate can keep counting people.
        beep(!notFound && !cancelled && !used);
        // One nudge on arrival: a short buzz for a ready ticket, two for a problem.
        try { b.performHapticFeedback(done || (!used && !cancelled && !notFound)
                ? android.view.HapticFeedbackConstants.CONFIRM : android.view.HapticFeedbackConstants.REJECT); } catch (Throwable ignored) { }
    }


    /** One rising note for a good ticket, two falling ones for a problem. */
    void beep(final boolean good) {
        try {
            final android.media.ToneGenerator tg = new android.media.ToneGenerator(
                    android.media.AudioManager.STREAM_NOTIFICATION, 80);
            tg.startTone(good ? android.media.ToneGenerator.TONE_PROP_BEEP
                    : android.media.ToneGenerator.TONE_PROP_NACK, 160);
            final android.os.Handler h = new android.os.Handler(getMainLooper());
            if (!good) h.postDelayed(new Runnable() {
                public void run() { try { tg.startTone(android.media.ToneGenerator.TONE_PROP_NACK, 160); } catch (Throwable ignored) { } }
            }, 220);
            h.postDelayed(new Runnable() {
                public void run() { try { tg.release(); } catch (Throwable ignored) { } }
            }, 600);
        } catch (Throwable ignored) { }
    }


    /** The booking the scan result is about. */
    Store.Booking scanBooking() {
        for (Store.Booking k : store.bookings()) if (k.id.equals(scanBookingId)) return k;
        return null;
    }


    /** Boarding is the only write the scan makes, and it happens once. */
    void doCheckIn(final Store.Booking k, final Button in) {
        in.setEnabled(false);
        in.setAlpha(0.55f);
        in.setText(T("saving"));
        Store.User me = store.session();
        final String by = me == null || me.name == null ? "" : me.name;
        if (store.cloud == null) { in.setEnabled(true); in.setAlpha(1f); in.setText(T("check_in")); toast(T("err_generic")); return; }
        store.cloud.checkIn(k.id, by, new CloudStore.Done<Void>() {
            public void ok(Void x) {
                k.usedAt = System.currentTimeMillis();
                k.scannedBy = by;
                scanState = "done";
                render();
            }
            public void fail(Exception e) {
                in.setEnabled(true);
                in.setAlpha(1f);
                in.setText(T("check_in"));
                showError(e);
            }
        });
    }


    /** A code nobody has: said plainly, and nothing else opens. */
    void notFoundSheet(String code) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(24), dp(24), dp(24), dp(20));
        TextView t = tv(T("code_not_found"), 20, NAVY, true);
        t.setGravity(Gravity.CENTER);
        f.addView(t);
        TextView sub = tv(code, 15, 0xFF4A5560, false);
        sub.setGravity(Gravity.CENTER);
        f.addView(sub, lp(8));
        final Dialog d = cardDialog(f, 312);
        Button ok = btn(T("close"), CORAL);
        ok.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { d.dismiss(); } });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        lp2.topMargin = dp(20);
        f.addView(ok, lp2);
        d.show();
    }


    /** From the moment the trip starts until a week after it: the window for writing somebody off. */
    boolean noShowWindow(Store.Booking k) {
        String now = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                .format(new java.util.Date());
        String start = k.date == null ? "" : k.date;
        if (start.length() < 16) return false;
        if (start.compareTo(now) > 0) return false;
        java.util.Date d = Dates.parse(start);
        if (d == null) return false;
        return System.currentTimeMillis() <= d.getTime() + 7L * 24L * 60L * 60L * 1000L;
    }

    /** Writes the mark, or takes it back. No money moves either way: the seat stays burned. */
    void writeNoShow(final Store.Booking k, final boolean mark, final Dialog dlg) {
        if (store.cloud == null) { toast(T("err_generic")); return; }
        Store.User me = store.session();
        final String by = me == null || me.name == null ? "" : me.name;
        CloudStore.Done<Void> done = new CloudStore.Done<Void>() {
            public void ok(Void v) {
                k.status = mark ? "noShow" : "confirmed";
                k.noShowBy = mark ? by : "";
                k.noShowAt = mark ? System.currentTimeMillis() : 0L;
                dlg.dismiss();
                toast(mark ? T("no_show_done") : T("st_booked"));
                render();
            }
            public void fail(Exception e) { showError(e); }
        };
        if (mark) store.cloud.markNoShow(k.id, by, done);
        else store.cloud.clearNoShow(k.id, done);
    }

    /** The gate: a valid ticket offers a check-in, a used or cancelled one offers nothing. */
    void ticketSheet(final Store.Booking k) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(24), dp(24), dp(24), dp(20));
        f.addView(tv(k.title, 20, NAVY, true));
        f.addView(tv(ltrBlock(k.code) + "  \u00b7  " + friendlyName(k.name) + "  \u00b7  " + peopleCount(k.seats),
                13, 0xFF4A5560, false), lp(4));
        f.addView(tv(Dates.fmt(k.date, LN[li]), 13, 0xFF4A5560, false), lp(2));
        final boolean cancelled = k.cancelled();
        final boolean used = k.usedAt > 0;
        if (cancelled) {
            TextView w = tv(T("cancelled_tag"), 15, RED, true);
            f.addView(w, lp(14));
        } else if (used) {
            TextView w = tv(T("ticket_used"), 15, RED, true);
            f.addView(w, lp(14));
            f.addView(tv(T("checked_in_at") + "  " + Dates.ts(k.usedAt, LN[li])
                    + (k.scannedBy == null || k.scannedBy.isEmpty() ? "" : "  \u00b7  " + k.scannedBy),
                    13, 0xFF4A5560, false), lp(6));
        }
        final Dialog dlg = cardDialog(f, 312);
        if (!cancelled && !used) {
            Button in = btn(T("check_in"), CORAL);
            in.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    in.setEnabled(false);
                    in.setAlpha(0.55f);
                    in.setText(T("saving"));
                    Store.User me = store.session();
                    final String by = me == null || me.name == null ? "" : me.name;
                    if (store.cloud == null) { dlg.dismiss(); toast(T("err_generic")); return; }
                    store.cloud.checkIn(k.id, by, new CloudStore.Done<Void>() {
                        public void ok(Void x) {
                            k.usedAt = System.currentTimeMillis();
                            k.scannedBy = by;
                            dlg.dismiss();
                            toast(T("checked_in_done"));
                            render();
                        }
                        public void fail(Exception e) {
                            in.setEnabled(true);
                            in.setAlpha(1f);
                            in.setText(T("check_in"));
                            showError(e);
                        }
                    });
                }
            });
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
            ip.topMargin = dp(20);
            f.addView(in, ip);
            // No money on the scan screen: the gate is counting people in the sun, and a cash
            // button there is a wrong tap waiting to happen. Cash lives in the booking details.
        }
        // "Did not show up" is plain text under the boarding button, never beside it: boarding is the
        // action, this is the exception. It appears only after the trip has started, and only for a
        // week: before that the desk cancels, and long after it nobody remembers who was on the bus.
        if (!cancelled && noShowWindow(k)) {
            final boolean marked = "noShow".equals(k.status);
            TextView ns = tv(marked ? T("no_show_undo") : T("no_show"), 12, 0xFF4A5560, true);
            ns.setGravity(Gravity.CENTER);
            ns.setSingleLine(true);
            ns.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (marked) { writeNoShow(k, false, dlg); return; }
                    final AlertDialog ask = new AlertDialog.Builder(UiHelpers.this)
                            .setTitle(T("no_show_q"))
                            .setPositiveButton(T("no_show_yes"), new android.content.DialogInterface.OnClickListener() {
                                public void onClick(android.content.DialogInterface d2, int w2) { writeNoShow(k, true, dlg); }
                            })
                            .setNegativeButton(T("back"), null).create();
                    ask.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
                        public void onShow(android.content.DialogInterface d2) {
                            ask.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(RED);
                        }
                    });
                    ask.show();
                }
            });
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
            np.topMargin = dp(12);
            f.addView(ns, np);
        }
        TextView close = textLink(T("close"));
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, dp(16), 0, 0);
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); } });
        f.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dlg.show();
    }



    /** Real camera scan through the Google Play services code scanner (free, no camera permission). */
    void scanWithCamera(final Dialog dlg) {
        try {
            com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions opts =
                    new com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder()
                            .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE)
                            .build();
            com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(this, opts).startScan()
                    .addOnSuccessListener(new com.google.android.gms.tasks.OnSuccessListener<com.google.mlkit.vision.barcode.common.Barcode>() {
                        public void onSuccess(com.google.mlkit.vision.barcode.common.Barcode bc) {
                            String raw = bc.getRawValue();
                            if (raw == null || !raw.trim().toUpperCase(java.util.Locale.US).startsWith("JST-")) {
                                toast(T("scan_bad_qr"));
                                return;
                            }
                            openByCode(raw, dlg);
                        }
                    })
                    .addOnFailureListener(new com.google.android.gms.tasks.OnFailureListener() {
                        public void onFailure(Exception e) { toast(T("scan_failed")); }
                    });
        } catch (Throwable e) {
            toast(T("scan_failed"));
        }
    }



    View moneyRow(String label, String value, int color) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = atStart(tv(label, 13, MUTED, false));
        TextView v = atEnd(tv(value, 15, color, true));
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(v);
        return r;
    }



    /** Total, paid and remaining each on their own line: label on one side, value on the other, like the collect sheet. */
    View moneyBlock(Store.Booking k) {
        LinearLayout m = new LinearLayout(this);
        m.setOrientation(LinearLayout.VERTICAL);
        m.setBackground(round(0xFFF3EEE2, 18));
        m.setPadding(dp(16), dp(14), dp(16), dp(14));
        m.addView(moneyRow(T("total_lbl"), bookingTotalMoney(k), NAVY));
        m.addView(moneyRow(T("paid_lbl"), bookingPayMoney(k, k.paidTotal(), k.paidUsd()), TEAL), lp(6));
        // The third line always answers with a number: what is left, or - on a cancelled booking -
        // what goes back. Zero is a value; a blank line would read as "nobody knows".
        if (k.cancelled()) {
            if (!k.refundKnown) m.addView(moneyRow(T("refund_lbl"), T("refund_unknown"), GOLDTX), lp(6));
            else if (k.refundAmount > 0) m.addView(moneyRow(k.refunded ? T("refund_back_lbl") : T("refund_owed"),
                    bookingPayMoney(k, k.refundAmount, k.refundAmount), k.refunded ? GREENOK : RED), lp(6));
            else m.addView(moneyRow(T("no_refund_lbl"), amountWithCode(0, "USD"), MUTED), lp(6));
        } else {
            m.addView(moneyRow(T("due_lbl"), bookingPayMoney(k, k.due(), k.dueUsd()), k.dueUsd() > 0 ? GOLDTX : GREENOK), lp(6));
        }
        return m;
    }



    void usersList(LinearLayout b) {
        if(store.cloud!=null){
            Store.User u=store.session();b.addView(tv(T("admin_note"),14,INK,false),lp(12));
            b.addView(tv("UID: "+u.uid,12,MUTED,false),lp(8));return;
        }
        for (final Store.User u : store.users()) {
            LinearLayout c = (LinearLayout) card(12);
            c.addView(tv(u.name + "  \u00b7  " + u.email, 15, INK, true));
            c.addView(tv(T("r_" + u.role), 12, TEAL, true), lp(3));
            Button ch = btn(T("role_change"), MUTED);
            ch.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    String next = "tourist".equals(u.role) ? "company"
                            : "company".equals(u.role) ? "admin" : "tourist";
                    store.setRole(u.email, next);
                    toast(T("role_ok"));
                    render();
                }
            });
            c.addView(ch, lp(8));
            b.addView(c, lp(12));
        }
    }



    // ---------- publish ----------
    void publishScreen(LinearLayout b) { tripForm(b); }



    /** Label on the left, current value in teal on the right, whole row tappable. */
    View schedRow(String label, String value, final Runnable action) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(round(Color.WHITE, 13));
        r.setPadding(dp(12), dp(11), dp(12), dp(11));
        r.addView(tv(label, 12, INK, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(tv(value, 12, TEAL, true));
        tap(r, action);
        return r;
    }



    /** Adds or removes one ISO weekday from the stored list. */
    String toggleWeekday(String csv, int iso) {
        List<Integer> days = new ArrayList<Integer>();
        if (csv != null) for (String p : csv.split(",")) {
            try { days.add(Integer.parseInt(p.trim())); } catch (Exception e) { android.util.Log.w("JSTripForm", "weekday is not a number, skipped", e); }
        }
        if (days.contains(iso)) days.remove(Integer.valueOf(iso)); else days.add(iso);
        java.util.Collections.sort(days);
        StringBuilder sb = new StringBuilder();
        for (int d : days) { if (sb.length() > 0) sb.append(","); sb.append(d); }
        return sb.toString();
    }



    /** A throwaway trip used only to preview what the rule produces while the admin edits it. */
    Store.Trip draft(String mode, String weekdays, String time, String until, List<String> slots) {
        Store.Trip t = new Store.Trip();
        t.mode = mode;
        t.weekdays = weekdays;
        t.time = time;
        t.repeatUntil = until == null ? "" : until;
        StringBuilder sl = new StringBuilder();
        for (String x : slots) { if (sl.length() > 0) sl.append("|"); sl.append(x); }
        t.slots = sl.toString();
        return t;
    }



    /** Departures with the seats each one still has. Seats never pool across dates. */
    View departuresCard(final Store.Trip t) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(Color.WHITE, 18));
        card.setPadding(dp(14), dp(13), dp(14), dp(13));
        final int dg = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        TextView dT = tv(T("departures"), 15, NAVY, true); dT.setGravity(dg);
        card.addView(dT);
        TextView dN = tv(T("dep_note"), 12, MUTED, false); dN.setGravity(dg);
        card.addView(dN, lp(2));
        // A9-09: one source of dates, and it starts from today - a departure that has gone is not
        // something a tourist can book, and the booking form never showed them.
        String nowIso = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(new java.util.Date());
        java.util.List<Store.Departure> all = store.departures(t.id);
        List<Store.Departure> deps = new java.util.ArrayList<Store.Departure>();
        for (Store.Departure d : all) if (d.start != null && d.start.compareTo(nowIso) >= 0) deps.add(d);
        int shown = 0;
        for (Store.Departure d : deps) {
            if (shown++ >= 4) break;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView dd = tv(Dates.fmt(d.start, LN[li]), 12, INK, true); dd.setGravity(dg);
            row.addView(dd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView ds = tv(String.format(java.util.Locale.US, T("dep_left"), d.seatsLeft, d.seatsTotal),
                    11, d.seatsLeft > 0 ? GREENOK : RED, true);
            ds.setPadding(dp(8), 0, dp(8), 0);
            row.addView(ds);
            if (rtl()) mirrorRow(row);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.topMargin = dp(8);
            card.addView(row, rp);
        }
        if (deps.isEmpty()) card.addView(tv(T("no_departures"), 12, MUTED, false), lp(6));
        else if (deps.size() > 4) {
            // A9-10: the count is a real press that opens every date, not a dead "+ 88".
            TextView all2 = tv(String.format(L4("Show all %d dates", "\u0412\u0441\u0435 %d \u0434\u0430\u0442", "Mostra tutte le %d date", "\u0627\u0639\u0631\u0636 \u0643\u0644 \u0627\u0644\u062a\u0648\u0627\u0631\u064a\u062e (%d)"), deps.size()), 15, NAVY, true);
            all2.setGravity(Gravity.CENTER);
            GradientDrawable og = new GradientDrawable();
            og.setColor(Color.WHITE);
            og.setCornerRadius(dp(16));
            og.setStroke(dp(1), 0xFFEDE6D6);
            all2.setBackground(og);
            all2.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openBooking(t); } });
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, dp(44));
            alp.topMargin = dp(12);
            card.addView(all2, alp);
        }
        return card;
    }



    void stopLoadingAnim() {
        try {
            if (loadingAnim instanceof android.graphics.drawable.AnimatedImageDrawable) {
                ((android.graphics.drawable.AnimatedImageDrawable) loadingAnim).stop();
            }
        } catch (Throwable ignored) { }
        loadingAnim = null;
    }



    /**
     * The launch logo: an animated WebP with a transparent background, so the mark sits straight on the
     * screen colour with no card, border or square behind it. Old devices get one still frame.
     */
    android.graphics.drawable.Drawable loadingLogo() {
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                java.io.InputStream in = getResources().openRawResource(R.raw.loading_anim);
                android.graphics.drawable.Drawable d =
                        android.graphics.drawable.AnimatedImageDrawable.createFromStream(in, "loading_anim");
                in.close();
                if (d instanceof android.graphics.drawable.AnimatedImageDrawable) {
                    android.graphics.drawable.AnimatedImageDrawable a =
                            (android.graphics.drawable.AnimatedImageDrawable) d;
                    a.setRepeatCount(android.graphics.drawable.AnimatedImageDrawable.REPEAT_INFINITE);
                    a.start();
                    loadingAnim = a;
                    return a;
                }
            } catch (Throwable ignored) { }
        }
        return getResources().getDrawable(R.drawable.loading_still, null);
    }



    /** The agreed launch state: the animated mark and one line, inside the screen that is loading. */
    void loadingBlock(LinearLayout b) {
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        stopLoadingAnim();
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setGravity(Gravity.CENTER_HORIZONTAL);
        brand.setPadding(0, dp(56), 0, 0);
        ImageView logo = new ImageView(this);
        logo.setImageDrawable(loadingLogo());
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brand.addView(logo, new LinearLayout.LayoutParams(dp(132), dp(128)));
        TextView msg = tv(T("loading_now"), 15, MUTED, false);
        msg.setGravity(Gravity.CENTER);
        brand.addView(msg, lp(14));
        b.addView(brand);
        // Card skeletons in the shape of a trip card, so the first load already looks like the screen.
        for (int i = 0; i < 2; i++) b.addView(skeletonCard(), lp(12));
        final TextView slow = tv(T("slow_net"), 13, MUTED, false);
        slow.setGravity(Gravity.CENTER);
        slow.setVisibility(View.GONE);
        b.addView(slow, lp(14));
        final Button retry = btn(T("retry"), CORAL);
        retry.setVisibility(View.GONE);
        retry.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (store.cloud != null) store.cloud.reloadTrips();
                render();
            }
        });
        b.addView(retry, lp(10));
        // Ten seconds with nothing on screen is long enough to say the network is the problem.
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            public void run() {
                slow.setVisibility(View.VISIBLE);
                retry.setVisibility(View.VISIBLE);
            }
        }, 10000);
    }


    /** One grey card in the shape of a trip card, pulsing while the real list loads. */
    View skeletonCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(glass(Color.WHITE, dp(18), 0x22000000));
        View photo = new View(this);
        photo.setBackground(round(0xFFEDE6D8, dp(14)));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(150));
        pp.setMargins(dp(10), dp(10), dp(10), dp(10));
        card.addView(photo, pp);
        for (int i = 0; i < 2; i++) {
            View line = new View(this);
            line.setBackground(round(0xFFEDE6D8, dp(6)));
            LinearLayout.LayoutParams lpx = new LinearLayout.LayoutParams(
                    i == 0 ? dp(210) : dp(140), dp(12));
            lpx.setMargins(dp(14), i == 0 ? 0 : dp(8), dp(14), i == 1 ? dp(14) : 0);
            card.addView(line, lpx);
        }
        android.animation.ObjectAnimator pulse = android.animation.ObjectAnimator.ofFloat(card, "alpha", 1f, 0.55f);
        pulse.setDuration(900);
        pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        pulse.start();
        return card;
    }



    void loadingScreen(LinearLayout b) { loadingBlock(b); }



    // ---------- QR ticket ----------
    /**
     * What the ticket QR carries: the code, then the trip, the departure and the seats, dropping whole
     * parts from the end until it fits. It used to be cut at a character count, which could leave a
     * guide scanning "Tiran Island boat tr" or a half-written date.
     */
    String qrText(String code, String title, String date, int seats) {
        String base = "JST-" + code;
        String trip = title == null ? "" : title.trim();
        String when = date == null ? "" : date.trim();
        String full = base + " | " + trip + " | " + when + " | " + seats;
        if (!trip.isEmpty() && !when.isEmpty() && full.length() < 90) return full;
        String noPeople = base + " | " + trip + " | " + when;
        if (!trip.isEmpty() && !when.isEmpty() && noPeople.length() < 90) return noPeople;
        String noDate = base + " | " + trip;
        if (!trip.isEmpty() && noDate.length() < 90) return noDate;
        return base;
    }



    Bitmap qrBitmap(String text, int px) {
        int[] info = new int[2];
        int[][] m = qre.encode(text, -1, info);
        if (m == null) return null;
        int n = m.length;
        int q = 3;
        int total = n + q * 2;
        int scale = Math.max(2, px / total);
        int w = total * scale;
        int[] pix = new int[w * w];
        for (int y = 0; y < w; y++) {
            for (int x = 0; x < w; x++) {
                int mx = x / scale - q;
                int my = y / scale - q;
                boolean dark = mx >= 0 && my >= 0 && mx < n && my < n && m[my][mx] == 1;
                pix[y * w + x] = dark ? 0xFF000000 : 0xFFFFFFFF;
            }
        }
        Bitmap bm = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888);
        bm.setPixels(pix, 0, w, 0, 0, w, w);
        return bm;
    }



    void showQr(String code, String title, String date, int seats) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setGravity(Gravity.CENTER);
        f.setPadding(dp(16), dp(10), dp(16), dp(10));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Bitmap bm = qrBitmap(qrText(code, title, date, seats), (int) (260 * d));
        if (bm != null) iv.setImageBitmap(bm);
        f.addView(iv, new LinearLayout.LayoutParams(dp(250), dp(250)));
        TextView cd = tv(code, 24, TEAL, true);
        cd.setGravity(Gravity.CENTER);
        f.addView(cd, lp(10));
        TextView sub = tv(title + "  \u00b7  " + Dates.fmt(date, LN[li]), 13, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        f.addView(sub, lp(4));
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(20), dp(20), 0);
        wrap.addView(tv(T("ticket"), 20, NAVY, true), lp(0));
        wrap.addView(f, lp(10));
        final Dialog dlg = sheet(wrap);
        Button close = btn(T("close"), TEAL);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        LinearLayout closeRow = new LinearLayout(this);
        closeRow.setPadding(dp(20), dp(6), dp(20), dp(20));
        closeRow.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        wrap.addView(closeRow, lp(6));
        dlg.show();
    }
                                              }
