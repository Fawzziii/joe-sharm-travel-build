package com.joesharm.travel;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.view.Window;
import android.view.WindowManager;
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
abstract class UiWidgets extends UiBase {

    abstract void tripForm(LinearLayout b);
    abstract void collectSheet( Store.Booking k);
    abstract void fillBookingCards(LinearLayout b,  boolean staff);
    abstract View tripCard( Store.Trip t);
    abstract void departuresDialog( Store.Trip t);
    abstract void loadSupportNow();
    /** The brand gold is 2.2:1 on sand, so gold text that carries meaning uses this darker tone (4.8:1). */
    static final int GOLDTX = 0xFF8A6A1F;
    QRE qre = new QRE();
    final android.os.Handler uiH = new android.os.Handler(android.os.Looper.getMainLooper());
    /** Listener snapshots arrive in bursts (one per write). Redraw at most about 3 times a second, never once per snapshot. */
    void scheduleRender() {
        if (renderQueued) return;
        renderQueued = true;
        long wait = Math.max(0, 350 - (System.currentTimeMillis() - lastCloudRender));
        uiH.postDelayed(new Runnable() { public void run() {
            renderQueued = false;
            lastCloudRender = System.currentTimeMillis();
            if (!draftOpen && !busy && !"login".equals(screen)) {
                if (svRef != null) { pendingScrollY = svRef.getScrollY(); soft = true; }
                render();
            }
        } }, wait);
    }
    String bookedAt(Store.Booking k) {
        if (k.ts <= 0) return "";
        return T("booked_at") + ": " + bookedOnValue(k);
    }
    /** The booked-on value alone: A17 already prints the label, so the value carries no label. */
    String bookedOnValue(Store.Booking k) {
        if (k.ts <= 0) return "";
        // 12-hour everywhere, with the am/pm the reader's language uses.
        String pat; java.util.Locale lc;
        if (li == 3) { pat = "d MMMM yyyy \u00B7 h:mm a"; lc = java.util.Locale.forLanguageTag("ar-u-nu-latn"); }
        else if (li == 1) { pat = "d MMM yyyy \u00B7 h:mm a"; lc = new java.util.Locale("ru"); }
        else if (li == 2) { pat = "d MMM yyyy \u00B7 h:mm a"; lc = java.util.Locale.ITALIAN; }
        else { pat = "d MMM yyyy \u00B7 h:mm a"; lc = java.util.Locale.ENGLISH; }
        return new java.text.SimpleDateFormat(pat, lc).format(new java.util.Date(k.ts));
    }


    void bookingNotification(BookingEvents.Ev ev) {
        Store.User u = store.session();
        // The row in the bell, from the event that just happened. The banner is not drawn here:
        // the worker sends a push for every one of these kinds, and a local post next to it gave
        // one event two notifications with two different ids. A kind with no push still posts.
        NotifLog.fromEvent((MainActivity) this, ev);
        if (ev.kind == BookingEvents.BROADCAST) {
            // A broadcast is written by the admin's own app and never sent as a push.
            Notif.post((MainActivity) this, ev.bcastTitle, ev.bcastBody, nid(ev), Notif.CH_NEWS);
            return;
        }
    }
    abstract View topCard( Store.Trip t);

    abstract void softSwap( LinearLayout box,  Runnable rebuild);

    abstract void fillHome(LinearLayout box);

    abstract List<String> slotList(Store.Trip t);

    abstract java.util.List<Store.Booking> staffBookings();

    abstract void mirrorRow(LinearLayout row);



    /** Delete confirm sheet: only a tap on Delete removes the trip and its departures. */
    void confirmDeleteTrip(final Store.Trip t) {
        if (busy) return;
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), 0);
        f.addView(tv(T("delete"), 20, NAVY, true));
        f.addView(tv(T("delete_trip_q"), 13, MUTED, false), lp(6));
        final Dialog dlg = sheet(f);
        f.addView(dialogActions(T("delete"), RED, new Runnable() {
            public void run() {
                dlg.dismiss();
                if (busy) return;
                busy = true;
                store.deleteTrip(t.id, new CloudStore.Done<Void>() {
                    public void ok(Void x) { busy = false; render(); }
                    public void fail(Exception e) { busy = false; showError(e); }
                });
            }
        }, dlg));
        dlg.show();
    }



    /**
     * A phone field that accepts any country. The sample lives in the hint and never in the value:
     * a fixed +20 typed into the box rewrote a Russian number into an Egyptian one and saved it.
     */
    void phoneField(EditText e) {
        e.setHint(T("phone_hint"));
        e.setInputType(InputType.TYPE_CLASS_PHONE);
        // 195-AR-36: the box read 201000000001. The digits are typed as they are, and the field
        // says +20 100 000 0001 as soon as it loses focus - never while the caret is in it.
        e.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) {
                if (has || !(v instanceof EditText)) return;
                EditText t = (EditText) v;
                String shown = fmtPhone(t.getText().toString().trim());
                if (!shown.equals(t.getText().toString())) t.setText(shown);
            }
        });
    }


    /** Full-width press with a chosen height, and its gap above. */
    LinearLayout.LayoutParams btnLp(int topDp, int hDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(hDp));
        p.topMargin = dp(topDp);
        return p;
    }


    /** One number format everywhere: +20 then 3-3-4. Anything else is left as it is. */
    static String fmtPhone(String raw) {
        if (raw == null) return "";
        String digits = raw.replaceAll("[^0-9]", "");
        if (!digits.startsWith("20") || digits.length() != 12) return raw;
        String rest = digits.substring(2);
        return "+20 " + rest.substring(0, 3) + " " + rest.substring(3, 6) + " " + rest.substring(6);
    }


    /** Puts a booking in the phone's own calendar, with the code in the notes. */
    void addToCalendar(Store.Booking k, String title, String place) {
        try {
            java.util.Date dt = Dates.parse(k.date);
            if (dt == null) { toast(T("err_generic")); return; }
            java.util.Calendar st = java.util.Calendar.getInstance();
            st.setTime(dt);
            Intent i = new Intent(Intent.ACTION_INSERT);
            i.setData(CalendarContract.Events.CONTENT_URI);
            i.putExtra(CalendarContract.Events.TITLE, title);
            i.putExtra(CalendarContract.Events.EVENT_LOCATION, place == null ? "" : place);
            i.putExtra(CalendarContract.Events.DESCRIPTION, T("booking_code") + ": " + k.code);
            i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, st.getTimeInMillis());
            i.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, st.getTimeInMillis() + 4L * 60 * 60 * 1000);
            startActivity(i);
        } catch (Exception e) { toast(T("err_generic")); }
    }


    /** Opens WhatsApp (or the browser fallback) on a number, optionally with a message. */
    void openWhatsApp(String number, String msg) {
        String digits = number.replace("+", "");
        String url = "https://wa.me/" + digits + (msg == null || msg.isEmpty() ? "" : "?text=" + Uri.encode(msg));
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception e) { toast(T("contact_fail")); }
    }


    void dialNumber(String number) {
        try { startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number))); } catch (Exception e) { toast(T("contact_fail")); }
    }


    /** A labelled number with a WhatsApp button and a Call button. Role is guide, support or cancel. */
    void contactBlock(LinearLayout parent, String role, final String msg) {
        final String number = store.contacts().get(role);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        c.setBackground(round(0xFFF3EEE2, 14));
        c.addView(tv(T("contact_" + role), 13, NAVY, true));
        TextView num = tv(number, 15, INK, true);
        num.setTextDirection(View.TEXT_DIRECTION_LTR);
        num.setGravity(Gravity.START);
        c.addView(num, lp(2));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button wa = btn(T("contact_wa"), WA);
        wa.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openWhatsApp(number, msg); }
        });
        Button call = btn(T("contact_call"), NAVY);
        call.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dialNumber(number); }
        });
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p1.setMargins(0, 0, dp(6), 0);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p2.setMargins(dp(6), 0, 0, 0);
        row.addView(wa, p1);
        row.addView(call, p2);
        c.addView(row, lp(10));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.setMargins(0, dp(12), 0, 0);
        parent.addView(c, cp);
    }



    /** Cancel confirm sheet: only a tap on Cancel booking cancels, and the seats go back. */
    /** Admin: the tourist typed the wrong hotel, so the desk fixes the pickup point on the booking. */
    void pickupDialog(final Store.Booking k) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), 0);
        f.addView(tv(T("edit_pickup"), 20, NAVY, true));
        f.addView(tv(T("edit_pickup_note"), 12, MUTED, false), lp(6));
        final EditText field = field(T("pickup_hint"), false);
        field.setText(k.pickup);
        f.addView(field, lp(10));
        final Dialog dlg = sheet(f);
        // 1.100 (Muse): the line the waiting state writes into, under the button.
        // 1.100 (Muse): 12sp, muted, regular, opening at the start of the sheet - the wait is not
        // money and not an action, and a centred line is the one thing this sheet never does.
        final TextView waitLine = tv("", 12, MUTED, false);
        waitLine.setVisibility(View.GONE);
        Button save = btn(T("save_changes"), TEAL);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String pv = field.getText().toString().trim();
                if (pv.isEmpty()) { toast(T("pickup_hint")); return; }
                save.setEnabled(false);
                waitLine.setVisibility(View.GONE);
                final Runnable waiting = startWaiting(waitLine, null);
                store.cloud.updatePickup(k.id, pv, new CloudStore.Done<Void>() {
                    public void ok(Void x) {
                        stopWaiting(waiting);
                        waitLine.setVisibility(View.GONE);
                        dlg.dismiss();
                        toast(T("saved"));
                        render();
                    }
                    public void fail(Exception e) {
                        stopWaiting(waiting);
                        waitLine.setVisibility(View.GONE);
                        save.setEnabled(true);
                        showError(e);
                    }
                });
            }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(0, dp(10), 0, 0);
        f.addView(save, sp);
        f.addView(waitLine, lp(6));
        dlg.show();
    }



    /** DS-10.2: the More-actions list wears the same 320dp card as the confirmations. */
    void showTripActions(final Store.Trip t) {
        // Three rows and no fourth: the trip editor owns dates, the price screen owns price.
        String[] items = {T("edit_trip"), T("change_price"), T(t.active ? "hide_from_guests" : "show_to_guests")};
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), dp(8));
        f.addView(tv(T("trip_actions"), 20, NAVY, true), lp(10));
        View rule = new View(this);
        rule.setBackgroundColor(0xFFEDE6D6);
        f.addView(rule, new LinearLayout.LayoutParams(-1, dp(1)));
        final Dialog dlg = cardDialog(f);
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            TextView row = tv(items[i], 15, INK, false);
            row.setGravity(Gravity.CENTER_VERTICAL | (rtl() ? Gravity.RIGHT : Gravity.LEFT));
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                dlg.dismiss();
                if (index == 0) { draftOpen = false; editTripId = t.id; screen = "publish"; render(); }
                else if (index == 1) { screen = "prices"; render(); }
                else setTripVisibility(t);
            } });
            f.addView(row, new LinearLayout.LayoutParams(-1, dp(44)));
        }
        dlg.show();
    }



    void setTripVisibility(final Store.Trip t) {
        if (busy) return;
        if (t.active) {
            // Hiding takes the trip off the catalogue, so say how many bookings ride on it first.
            int onTrip = 0;
            for (Store.Booking k : store.bookings())
                if (t.id.equals(k.tripId) && !k.cancelled()) onTrip++;
            String msg = onTrip > 0 ? String.format(T("hide_trip_bk"), onTrip) : T("hide_trip_ask");
            android.app.AlertDialog d = new android.app.AlertDialog.Builder(this).setMessage(msg)
                    .setPositiveButton(T("hide_from_guests"), new android.content.DialogInterface.OnClickListener() {
                        public void onClick(android.content.DialogInterface di, int w) { applyVisibility(t); }
                    })
                    .setNegativeButton(T("cancel"), null).create();
            d.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
                public void onShow(android.content.DialogInterface di) {
                    // Hiding is not a danger: nothing is cancelled, so the button is navy, not red.
                    ((android.app.AlertDialog) di).getButton(android.app.AlertDialog.BUTTON_POSITIVE).setTextColor(NAVY);
                }
            });
            d.show();
            return;
        }
        applyVisibility(t);
    }


    void applyVisibility(Store.Trip t) {
        if (busy) return;
        busy = true;
        t.active = !t.active;
        store.updateTrip(t, new CloudStore.Done<Void>() {
            public void ok(Void x) { busy = false; render(); }
            public void fail(Exception e) { busy = false; t.active = !t.active; showError(e); }
        });
    }



    /** One tap copy of a trip: same content, photos, guide and pickup points, no bookings. */
    void duplicateTrip(final Store.Trip t) {
        new android.app.AlertDialog.Builder(this)
                .setMessage(T("duplicate") + " \u00B7 " + t.title(li))
                .setPositiveButton(T("duplicate"), new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface di, int w) {
                        if (busy) return;
                        busy = true;
                        Store.Trip n;
                        try {
                            org.json.JSONObject o = t.j();
                            o.put("id", "");
                            n = Store.Trip.from(o);
                        } catch (Exception e) { busy = false; showError(e); return; }
                        n.tEn = t.tEn + " (copy)";
                        n.tRu = t.tRu + " (\u043a\u043e\u043f\u0438\u044f)";
                        n.tIt = t.tIt + " (copia)";
                        n.tAr = t.tAr + " (\u0646\u0633\u062e\u0629)";
                        n.active = false;
                        store.cloud.saveTrip(n, true, new CloudStore.Done<Void>() {
                            public void ok(Void x) { busy = false; toast(T("trip_copied")); render(); }
                            public void fail(Exception e) { busy = false; showError(e); }
                        });
                    }
                })
                .setNegativeButton(T("cancel"), null).show();
    }



    /** The new time for one departure, typed as yyyy-MM-dd HH:mm. */
    void postponeDialog(final Store.Trip t, final Store.Departure d) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(10), dp(20), 0);
        f.addView(tv(Dates.fmt(d.start, LN[li]), 15, NAVY, true));
        final EditText in = field(T("new_date_hint"), false);
        in.setText(d.start);
        f.addView(in, lp(8));
        ScrollView sc = new ScrollView(this);
        sc.addView(f);
        final Dialog dlg = sheet(sc);
        f.addView(dialogActions(T("dep_postpone"), CORAL, new Runnable() {
            public void run() {
                final String v = in.getText().toString().trim();
                if (Dates.parse(v) == null || v.equals(d.start)) { toast(T("bad_data")); return; }
                if (busy) return;
                busy = true;
                store.cloud.moveDeparture(t.id, d.start, v, new CloudStore.Done<Void>() {
                    public void ok(Void x) { busy = false; dlg.dismiss(); toast(T("dep_moved_ok")); render(); }
                    public void fail(Exception e) { busy = false; showError(e); }
                });
            }
        }, dlg));
        dlg.show();
    }



    void addTripButton(LinearLayout b) {
        Button add = btn("+ " + T("add_trip"), TEAL);
        add.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { draftOpen = false; editTripId = ""; screen = "publish"; render(); }
        });
        b.addView(add, lp(14));
    }



    void langRow(LinearLayout parent) {
        LinearLayout lr = new LinearLayout(this);
        lr.setPadding(0, dp(8), 0, 0);
        for (int i = 0; i < LN.length; i++) {
            final int idx = i;
            TextView c = pickChip(LNAME[i], idx == li);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    li = idx;
                    sp.edit().putString("lang", LN[idx]).apply();
                    render();
                }
            });
            // A19-02: four equal 44dp cells with a 12dp gap, the same rule as the currency row.
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(44), 1f);
            if (i > 0) { if (rtl()) p.rightMargin = dp(12); else p.leftMargin = dp(12); }
            c.setGravity(Gravity.CENTER);
            lr.addView(c, p);
        }
        if (rtl()) { lr.setGravity(Gravity.RIGHT); mirrorRow(lr); }
        parent.addView(lr);
    }



    /** A white rounded card on the cream background, the same card the tourist screens use. */
    LinearLayout whiteCard(int pad) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        c.setBackground(round(Color.WHITE, 20));
        c.setElevation(dp(2));
        return c;
    }



    /** One chip of a pick-one row: gold when chosen, sand when not. */
    TextView pickChip(String label, boolean sel) {
        TextView c = tv(label, 13, NAVY, true);
        if (sel) {
            // The chosen choice is navy, like the filter chips: gold belongs to actions.
            c.setBackground(round(NAVY, 18));
            c.setTextColor(android.graphics.Color.WHITE);
        } else {
            GradientDrawable g = new GradientDrawable();
            g.setColor(Color.WHITE);
            g.setCornerRadius(dp(18));
            g.setStroke(dp(1), 0xFFEDE6D6);
            c.setBackground(g);
        }
        c.setPadding(dp(14), dp(8), dp(14), dp(8));
        c.setSingleLine(true);
        c.setGravity(Gravity.CENTER);
        // A chip is a target: 44dp minimum, same as every other control.
        c.setMinHeight(dp(44));
        c.setMinWidth(dp(44));
        return c;
    }



    /** The admin can rename the business; every screen header shows the same name. */
    String business() {
        String n = store == null ? "" : store.contacts().get("business");
        return n == null || n.trim().isEmpty() ? Store.DEFAULT_BUSINESS : n.trim();
    }



    /** Shortcuts to the main staff tabs. */
    void quickLinksCard(LinearLayout b) {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("quick_links"), 15, INK, true));
        linkRow(c, T("manage_t"), 1);
        linkRow(c, T("nav_bookings"), 2);

        b.addView(c, lp(12));
    }



    void linkRow(LinearLayout c, String label, final int target) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView lb = atStart(tv(label, 15, INK, false));
        LinearLayout.LayoutParams lbp = new LinearLayout.LayoutParams(0, -2, 1f);
        lbp.rightMargin = dp(10); lbp.leftMargin = dp(10);
        row.addView(lb, lbp);
        TextView ch = tv(rtl() ? "\u2039" : "\u203A", 20, TEAL, true);
        row.addView(ch);
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { tab = target; screen = "home"; render(); }
        });
        c.addView(row, lp(8));
    }



    /** Per-type switches plus a test button that posts a real sample notification. */
    void notifCard(LinearLayout b) {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("notif_settings"), 15, INK, true));
        notifRow(c, T("notif_new_t"), Notif.CH_BOOKING);
        notifRow(c, T("notif_review_t"), Notif.CH_REVIEW);
        notifRow(c, T("notif_cancel"), Notif.CH_CANCEL);
        b.addView(c, lp(12));
    }



    void notifRow(LinearLayout c, final String label, final String ch) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView lb = atStart(tv(label, 13, INK, false));
        LinearLayout.LayoutParams lbp = new LinearLayout.LayoutParams(0, -2, 1f);
        lbp.rightMargin = dp(10); lbp.leftMargin = dp(10);
        row.addView(lb, lbp);
        TextView test = tv(T("notif_test"), 12, TEAL, true);
        test.setPadding(dp(10), dp(4), dp(10), dp(4));
        test.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Notif.post((MainActivity) UiWidgets.this, label, T("notif_test_body"),
                        7000 + (Math.abs(ch.hashCode()) % 500), ch);
            }
        });
        android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(Notif.enabled((MainActivity) this, ch));
        final String key = "notif_" + ch;
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                sp.edit().putBoolean(key, on).apply();
            }
        });
        row.addView(test);
        row.addView(sw);
        c.addView(row, lp(4));
    }



    /** Change-password entry point; the work itself is Firebase Auth, free on every plan. */
    void securityCard(LinearLayout b) {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("sec_title"), 15, INK, true));
        Button cp = btn(T("sec_change_pw"), NAVY);
        cp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { changePasswordDialog(); }
        });
        c.addView(cp, lp(8));
        b.addView(c, lp(12));
    }



    void changePasswordDialog() {
        final EditText p1 = field(T("sec_new_pw"), true);
        p1.setPadding(dp(14), 0, dp(14), 0);
        new AlertDialog.Builder(this).setTitle(T("sec_change_pw")).setView(p1)
                .setPositiveButton(T("sec_change_pw"), new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        String pw = p1.getText().toString();
                        if (pw.length() < 6) { toast(T("bad_data")); return; }
                        store.changePassword(pw, new CloudStore.Done<Void>() {
                            public void ok(Void v) { toast(T("sec_pw_changed")); }
                            public void fail(Exception e) { showError(e); }
                        });
                    }
                })
                .setNegativeButton(T("cancel"), null).show();
    }



    /** One row in a list of ways out of a screen: 64dp, icon, title, chevron, hairline under it. */
    LinearLayout navRow(int icon, String title, final Runnable onTap) {
        return navRow(icon, title, null, false, onTap);
    }

    LinearLayout navRow(int icon, String title, String subtitle, boolean badge, final Runnable onTap) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(64));
        r.setPadding(dp(16), dp(10), dp(16), dp(10));
        if (icon != 0) {
            ImageView ic = new ImageView(this);
            ic.setImageResource(icon);
            ic.setColorFilter(NAVY);
            r.addView(ic, new LinearLayout.LayoutParams(dp(24), dp(24)));
        }
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = tv(title, 15, NAVY, false);
        col.addView(t);
        if (subtitle != null && !subtitle.isEmpty()) col.addView(tv(subtitle, 12, 0xFF8A94A0, false));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(16);
        r.addView(col, tp);
        if (badge) {
            View dot = new View(this);
            dot.setBackground(round(CORAL, 5));
            LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(dp(10), dp(10));
            dp2.rightMargin = dp(8);
            r.addView(dot, dp2);
        }
        TextView chev = tv(rtl() ? "\u2039" : "\u203a", 20, 0xFF8A94A0, false);
        r.addView(chev);
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onTap.run(); }
        });
        return r;
    }

    /** A hairline between rows, the way the rest of the app separates list items. */
    View hairline() {
        View v = new View(this);
        v.setBackgroundColor(0xFFEDE6D6);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        return v;
    }

    /** Privacy and terms links, shown wherever the app shows its version. */
    void legalLinks(LinearLayout c) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(Color.WHITE, 16));
        card.addView(navRow(R.drawable.ic_shield, T("privacy_title"), new Runnable() {
            public void run() { screen = "privacy"; render(); }
        }));
        card.addView(hairline());
        card.addView(navRow(R.drawable.ic_doc, T("terms_title"), new Runnable() {
            public void run() { screen = "terms"; render(); }
        }));
        card.addView(hairline());
        card.addView(navRow(R.drawable.ic_replay, T("replay_tour"), new Runnable() {
            public void run() { maybeTour(); }
        }));
        c.addView(card, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }



    /** Version line, so support questions can name the exact build. */
    void aboutCard(LinearLayout b) {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("about_title"), 15, INK, true));
        String v;
        try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Exception e) { v = null; }
        if (v == null || v.isEmpty()) v = "1.0";
        int dash = v.indexOf('-');
        if (dash > 0) v = v.substring(0, dash);
        c.addView(tv(Store.DEFAULT_BUSINESS + " \u00B7 v" + v, 12, MUTED, false), lp(4));
        legalLinks(c);
        b.addView(c, lp(12));
    }



    /** Full statistics for the admin: bookings, cancellations, money and reviews from the live lists. */
    void statsCard(LinearLayout b) {
        List<Store.Booking> bs = staffBookings();
        int total = bs.size(), cancelled = 0, boarded = 0;
        for (Store.Booking k : bs) {
            if (k.cancelled()) { cancelled++; continue; }
            if (k.usedAt > 0) boarded++;
        }
        // The average of every review, asked as one aggregate instead of summing the collection.
        store.ensureGlobalRating();
        double avg = store.globalRating();
        int reviewsSeen = store.globalCount();
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("stat_title"), 15, INK, true));
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        statRow(g, T("stat_bookings"), "" + total);
        // Active, boarded and cancelled are three disjoint piles that add up to the total: a booking
        // that boarded is no longer waiting for anything, so it must not sit inside "active" too.
        statRow(g, T("stat_active"), "" + (total - cancelled - boarded));
        statRow(g, T("stat_boarded"), "" + boarded);
        statRow(g, T("stat_cancelled"), "" + cancelled);
        // No money on this screen: the desk's five money numbers live in one block on the
        // dashboard, under one name each. A second copy here is how 231 and 341 happened.
        statRow(g, T("stat_trips"), "" + store.trips().size());
        statRow(g, T("stat_users"), "" + store.users().size());
        c.addView(g, lp(6));
        b.addView(c, lp(12));
    }



    void statRow(LinearLayout g, String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(tv(label, 13, MUTED, false), new LinearLayout.LayoutParams(-2, -2));
        TextView vl = tv(value, 13, INK, true);
        vl.setGravity(Gravity.END);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0, -2, 1f);
        vp.leftMargin = dp(12); vp.rightMargin = dp(12);
        row.addView(vl, vp);
        if (rtl()) { vl.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY); vl.setGravity(Gravity.LEFT); mirrorRow(row); }
        g.addView(row, lp(6));
    }



    /** Faint separator between the parts of a card. */
    void hairline(LinearLayout c) {
        View v = new View(this);
        v.setBackgroundColor(0x140A1F33);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        p.topMargin = dp(8);
        c.addView(v, p);
    }



    /** Up to 3 review photos, small squares in one row. */
    LinearLayout reviewPhotos(Store.Review r) {
        LinearLayout ph = new LinearLayout(this);
        for (String p : r.photos) {
            ImageView iv = new ImageView(this);
            try {
                byte[] raw = android.util.Base64.decode(p.startsWith("b64:") ? p.substring(4) : p, android.util.Base64.DEFAULT);
                iv.setImageBitmap(BitmapFactory.decodeByteArray(raw, 0, raw.length));
            } catch (Exception e) { android.util.Log.w("JSPhoto", "trip photo could not be decoded", e); }
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(80), dp(80));
            pp.rightMargin = dp(6);
            ph.addView(iv, pp);
        }
        return ph;
    }



    /** The owner answer under a review, in the same cream box on both sides of the app. */
    View replyBox(Store.Review r) {
        LinearLayout rb = new LinearLayout(this);
        rb.setOrientation(LinearLayout.VERTICAL);
        rb.setBackground(round(0xFFF3EEE2, 14));
        rb.setPadding(dp(12), dp(10), dp(12), dp(10));
        rb.addView(tv(T("reply_lbl"), 12, TEAL, true));
        rb.addView(tv(r.reply, 13, INK, false), lp(3));
        return rb;
    }






    /** Rounded white dialog that replaces the stock AlertDialog frame. */
    /** DS-10.2: the one centred dialog - 320dp wide, 24dp corners, 40% navy scrim. */
    Dialog cardDialog(View content) { return cardDialog(content, 320); }


    /** A18: the cancel dialog is 312dp wide, everything else keeps the 320dp dialog. */
    Dialog cardDialog(View content, int widthDp) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(24));
        card.setBackground(g);
        card.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        card.addView(content);
        d.setContentView(card);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            int sw = getResources().getDisplayMetrics().widthPixels;
            w.setLayout(Math.min(dp(widthDp), sw - dp(40)), ViewGroup.LayoutParams.WRAP_CONTENT);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.4f);
        }
        return d;
    }


    Dialog sheet(View content) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        // S02: a bottom sheet is rounded at the top only, and it sits on the bottom edge.
        float r = dp(24);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        root.setBackground(g);
        // A dialog is its own window and does not inherit the activity's direction: set it here.
        root.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        // 192-AR-33: a 40x4dp handle in the middle of the top edge, so the sheet says it can be
        // dismissed. It was a full-height panel with nothing to grab.
        LinearLayout handleRow = new LinearLayout(this);
        handleRow.setGravity(Gravity.CENTER_HORIZONTAL);
        View handle = new View(this);
        GradientDrawable hg = new GradientDrawable();
        hg.setCornerRadius(dp(2));
        hg.setColor(0xFFD9D2C4);
        handle.setBackground(hg);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(40), dp(4));
        hlp.topMargin = dp(8);
        hlp.bottomMargin = dp(4);
        handleRow.addView(handle, hlp);
        root.addView(handleRow);
        root.addView(content);
        d.setContentView(root);
        // The sheet hugs the bottom edge: lift its last button clear of the system navigation bar.
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                int b = in.getSystemWindowInsetBottom();
                if (b != v.getPaddingBottom()) { v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), b); }
                return in;
            }
        });
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return d;
    }



    /**
     * 1.100 (Muse): eight seconds behind a disabled button is not a failure, it is a wait for the
     * network. The sheet says so under the button, gives the way out back, and the write carries on
     * in the background: nothing is cancelled and no failure is claimed. When the phone already
     * knows there is no connection it says so at once instead of waiting the eight seconds.
     */
    static final long WAIT_MS = 8000;
    final android.os.Handler waitHandler = new android.os.Handler(android.os.Looper.getMainLooper());

    boolean onlineNow() {
        try {
            android.net.ConnectivityManager cm =
                    (android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            android.net.NetworkInfo n = cm.getActiveNetworkInfo();
            return n != null && n.isConnected();
        } catch (Throwable t) {
            // No permission or no service: assume there is a connection and let the timer decide.
            return true;
        }
    }

    /**
     * 1.100: the confirm dialog lives in AuthScreens, a child of this class, so the
     * signature is declared here and the behaviour stays there. One definition, no copy.
     */
    abstract void confirmCancelBooking(Store.Booking k, boolean byAdmin);

    /**
     * 1.100: one rule for every card that draws the guest's cancel link. Three cards draw it today;
     * a fourth that invents its own condition is how the closed window ends up saying "cancel" again.
     */
    boolean cancelLinkOpen(final Store.Booking k) {
        return Store.cancelAllowed(k, cancelHours());
    }

    /** The link itself: red and centred while cancelling is allowed, gold at the start once it is not. */
    TextView cancelLink(final Store.Booking k, boolean open) {
        TextView cx = textLink(T(open ? "cancel_book" : "cancel_link_closed"));
        cx.setTextColor(open ? 0xFFC0392B : 0xFF8A6A1F);
        cx.setGravity(open ? Gravity.CENTER : Gravity.START);
        cx.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { confirmCancelBooking(k, false); }
        });
        return cx;
    }

    /** 1.100: the queue entry for a cancel the phone cannot send yet. One builder, two sheets. */
    Store.PendingCancel queuedCancel(final Store.Booking k, boolean desk, String reasonKey,
                                     String reason, String note, long refundChoice) {
        Store.PendingCancel pc = new Store.PendingCancel();
        pc.bookingId = k.id;
        pc.desk = desk;
        pc.reasonKey = reasonKey == null ? "" : reasonKey;
        pc.reason = reason == null ? "" : reason;
        pc.note = note == null ? "" : note;
        pc.refundChoice = refundChoice;
        pc.ts = System.currentTimeMillis();
        return pc;
    }

    Runnable startWaiting(final TextView line, final View wayOut) {
        // 1.100 (Muse, and Fawzi's own rule that nothing moves under the hand): the line's space is
        // held from the moment the button is pressed, empty, so the words appearing eight seconds
        // later land in a slot that is already there and nothing below them moves.
        line.setMinHeight(dp(18));
        line.setVisibility(View.INVISIBLE);
        final Runnable show = new Runnable() {
            public void run() {
                line.setText(T("cancel_waiting_network"));
                line.setVisibility(View.VISIBLE);
                if (wayOut != null) wayOut.setEnabled(true);
            }
        };
        if (onlineNow()) waitHandler.postDelayed(show, WAIT_MS); else waitHandler.post(show);
        return show;
    }

    void stopWaiting(Runnable show) {
        if (show != null) waitHandler.removeCallbacks(show);
    }


    /** Filled confirm plus a quiet cancel, in one row. */
    View dialogActions(String confirmLabel, int confirmColor, final Runnable onConfirm, final Dialog dlg) {
        return dialogActions(confirmLabel, confirmColor, T("cancel"), onConfirm, dlg);
    }


    /** The action row with a button the caller already built, so a money label can follow its field. */
    View dialogActionsOf(Button ok, final Runnable onConfirm, final Dialog dlg) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(6), dp(18), dp(18));
        TextView cancel = tv(T("cancel"), 15, MUTED, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(16), dp(12), dp(16), dp(12));
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onConfirm.run(); }
        });
        cancel.setMinHeight(dp(48));
        ok.setMinHeight(dp(48));
        row.addView(cancel, new LinearLayout.LayoutParams(0, dp(48), 1f));
        row.addView(ok, new LinearLayout.LayoutParams(0, dp(48), 1.4f));
        return row;
    }


    View dialogActions(String confirmLabel, int confirmColor, String dismissLabel, final Runnable onConfirm, final Dialog dlg) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(6), dp(18), dp(18));
        TextView cancel = tv(dismissLabel, 15, MUTED, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(16), dp(12), dp(16), dp(12));
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        Button ok = btn(confirmLabel, confirmColor);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onConfirm.run(); }
        });
        cancel.setMinHeight(dp(48));
        ok.setMinHeight(dp(48));
        row.addView(cancel, new LinearLayout.LayoutParams(0, dp(48), 1f));
        row.addView(ok, new LinearLayout.LayoutParams(0, dp(48), 1.4f));
        return row;
    }



    LinearLayout newRow() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }



    LinearLayout.LayoutParams cellLp() {
        return new LinearLayout.LayoutParams(0, dp(34), 1f);
    }



    long todayStart() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.HOUR_OF_DAY, 0);
        c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }



    boolean dayHasSlots(Store.Trip t, String iso) {
        if (t == null) return true;
        for (String s : slotList(t)) if (s.startsWith(iso)) return true;
        return false;
    }



    void tripsList(LinearLayout b, boolean mine) {
        Store.User u = store.session();
        List<Store.Trip> all = store.trips();
        int shown = 0;
        for (final Store.Trip t : all) {
            if (!tripVisible(t, u)) continue;
            if (mine && !t.companyId.equals(u.email) && !"admin".equals(u.role)) continue;
            shown++;
            View card = tripCardH(t);
            LinearLayout.LayoutParams cp = lp(12);
            b.addView(card, cp);
            enter(card, 60 * Math.min(shown, 4));
        }
        if (shown == 0) b.addView(tripsEmptyState(), lp(6));
    }



    /** A trip shows when it is active, or to the admin, or to the company that owns it. */
    boolean tripVisible(Store.Trip t, Store.User u) {
        return t.active || adminUi() || (u != null && t.companyId.equals(u.email));
    }



    /** Small vertical card: photo with price chip, then name and a rating line. */
    View tripCardV(final Store.Trip t, int widthDp) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        FrameLayout ph = photo(t.photos().get(0), 112, 20, false);
        scrim(ph, 64, false);
        TextView pr = badge(tripMoney(t), CORAL, NAVY);
        pr.setTextSize(12);
        pr.setPadding(dp(9), dp(4), dp(9), dp(4));
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | (rtl() ? Gravity.LEFT : Gravity.RIGHT));
        pl.bottomMargin = dp(8); pl.leftMargin = dp(8); pl.rightMargin = dp(8);
        ph.addView(pr, pl);
        Extras.seatsBadge((MainActivity) this, ph, t);
        c.addView(ph);
        TextView nm = tv(t.title(li), 15, INK, true);
        nm.setMaxLines(2);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(nm, lp(8));
        String rt = store.reviewCount(t.id) > 0
                ? String.format(java.util.Locale.US, "\u2605 %.1f", store.avgRating(t.id)) + "  \u00b7  " : "";
        c.addView(tv(rt + T(t.durKey), 12, MUTED, false), lp(2));
        if (widthDp > 0) c.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), ViewGroup.LayoutParams.WRAP_CONTENT));
        tap(c, new Runnable() { public void run() { curTrip = t.id; screen = "trip"; render(); } });
        return c;
    }



    /** The whole card opens the trip. The chevron is a hint, not a second tap target. */
    View tripOpenHint(TextView primary, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView arrow = tv(rtl() ? "\u2039" : "\u203a", 20, color, true);
        arrow.setTextDirection(View.TEXT_DIRECTION_LTR);
        arrow.setGravity(Gravity.CENTER);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams icon = new LinearLayout.LayoutParams(dp(26), -2);
        LinearLayout.LayoutParams text = new LinearLayout.LayoutParams(0, -2, 1f);
        if (rtl()) { row.addView(arrow, icon); row.addView(primary, text); }
        else { row.addView(primary, text); row.addView(arrow, icon); }
        return row;
    }



    /** The wide card in the All trips list: 72dp photo, name, duration and seats, then price and rating. */
    View tripCardH(final Store.Trip t) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable wbg = new GradientDrawable();
        wbg.setColor(Color.WHITE);
        wbg.setCornerRadius(dp(20));
        wbg.setStroke(dp(1), 0xFFEDE6D6);
        c.setBackground(wbg);
        c.setElevation(dp(2));
        // A2-02: 328x104, 16dp padding, a 72dp photo, a single-line title and the price at 20sp.
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        // 197-AR-06: 130dp, and the meta keeps two lines instead of cutting the rating.
        c.setMinimumHeight(dp(130));
        LinearLayout summary = new LinearLayout(this);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout ph = photo(t.photos().get(0), 72, 14, false);
        summary.addView(ph, new LinearLayout.LayoutParams(dp(72), dp(72)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), 0, dp(0), 0);
        int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        TextView nm = tv(t.title(li).trim(), 15, INK, true);
        nm.setMaxLines(1); nm.setGravity(ga);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(nm, new LinearLayout.LayoutParams(-1, -2));
        // A3-02/A8-03: the rating belongs on the meta line, not floating at the far edge.
        // QA: the same star was drawn twice on this card - once here and once in the badge beside
        // it. The line keeps the star and takes the count the badge used to carry.
        // 197-AR-06: two lines on the wide card, and no count - the rating reads "* 3.5" and the
        // number of reviews stays on the trip screen.
        String wideMeta = T(t.durKey) + "  \u00b7  " + seatsLeftLine(t)
                + (store.reviewCount(t.id) > 0
                   ? "  \u00b7  \u2605 " + String.format(java.util.Locale.US, "%.1f", store.avgRating(t.id)) : "");
        TextView ty = tv(wideMeta, 13, MUTED, false);
        ty.setGravity(ga); ty.setMaxLines(2);
        ty.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout metaRow2 = new LinearLayout(this);
        metaRow2.setGravity(Gravity.CENTER_VERTICAL);
        metaRow2.addView(ty, new LinearLayout.LayoutParams(0, -2, 1f));
        if (rtl()) mirrorRow(metaRow2);
        ty.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(metaRow2, lp(4));
        LinearLayout last = new LinearLayout(this);
        last.setGravity(Gravity.CENTER_VERTICAL);
        TextView price = tv(tripMoney(t), 20, NAVY, true);
        price.setGravity(ga);
        price.setSingleLine(true);
        last.addView(price, new LinearLayout.LayoutParams(-1, -2));
        col.addView(last, lp(6));
        summary.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (rtl()) mirrorRow(summary);
        c.addView(summary, lp(0));
        tap(c, () -> { curTrip = t.id; screen = "trip"; render(); });
        return c;
    }



    /** The meta line under a trip name: seats with a small chair, then the rating or "New". */
    LinearLayout metaLine(Store.Trip t) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (rtl()) row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ImageView seat = new ImageView(this);
        seat.setImageResource(R.drawable.ic_seat);
        seat.setColorFilter(TEAL);
        row.addView(seat, new LinearLayout.LayoutParams(dp(14), dp(14)));
        TextView n = tv(String.valueOf(seatsLeftCount(t)), 12, TEAL, false);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.leftMargin = dp(4); nl.rightMargin = dp(10);
        row.addView(n, nl);
        int count = store.reviewCount(t.id);
        if (true) {
            TextView star = tv("\u2605", 12, GOLDTX, false);
            row.addView(star);
            TextView avg = tv(String.format(java.util.Locale.US, "%.1f", store.avgRating(t.id)), 12, NAVY, true);
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2);
            al.leftMargin = dp(3);
            row.addView(avg, al);
            TextView cnt = tv("(" + count + ")", 12, MUTED, false);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.leftMargin = dp(4);
            row.addView(cnt, cl);
        }
        return row;
    }

    /** Seats left on the next departure, 0 when nothing is bookable. */
    int seatsLeftCount(Store.Trip t) {
        java.util.List<Store.Departure> deps = store.departures(t.id);
        Store.Departure next = null;
        for (Store.Departure d : deps) if (next == null || d.start.compareTo(next.start) < 0) next = d;
        return next == null ? 0 : Math.max(0, next.seatsLeft);
    }

    /** "12 seats left" from the next departure, or "no departures" when the trip is not bookable. */
    String seatsLeftLine(Store.Trip t) {
        java.util.List<Store.Departure> deps = store.departures(t.id);
        Store.Departure next = null;
        for (Store.Departure d : deps) if (next == null || d.start.compareTo(next.start) < 0) next = d;
        if (next == null) return T("no_departures_btn");
        return seatsLeftPhrase(Math.max(0, next.seatsLeft));
    }

    boolean customerTrip() { return "trip".equals(screen) && !staffUi() && store.session() != null; }


    boolean customerTabs() { return "home".equals(screen) && tab >= 1 && tab <= 3 && !staffUi() && store.session() != null; }


    /** Circular avatars, keyed by photo URL, so a list of names does not refetch the same face. */
    static final java.util.HashMap<String, android.graphics.Bitmap> PHOTO_CACHE = new java.util.HashMap<String, android.graphics.Bitmap>();

    /** The first letter of a name, in the reader's script. */
    String initial(String name) {
        String n = name == null ? "" : name.trim();
        if (n.isEmpty()) return "J";
        return n.substring(0, 1).toUpperCase(loc());
    }

    /**
     * The one avatar in the app: the Google photo when the account has one, the first letter when it
     * does not. A failed download leaves the letter in place, so the circle is never empty.
     */
    android.view.View avatar(String photo, String name, int sizeDp) {
        final int sz = dp(sizeDp);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(NAVY);
        box.setBackground(g);
        final String ini = name == null || name.trim().isEmpty() ? "" : initial(name);
        final TextView letter = tv(ini, sizeDp >= 40 ? 18 : 15, Color.WHITE, true);
        letter.setGravity(Gravity.CENTER);
        letter.setIncludeFontPadding(false);
        letter.setMaxLines(1);
        letter.setSingleLine(true);
        if (ini.isEmpty()) letter.setVisibility(android.view.View.GONE);
        box.addView(letter, new android.widget.FrameLayout.LayoutParams(sz, sz, Gravity.CENTER));
        if (photo != null && !photo.isEmpty()) {
            final ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            box.addView(iv, new android.widget.FrameLayout.LayoutParams(sz, sz));
            loadCirclePhoto(photo, sz, new CloudStore.Done<android.graphics.Bitmap>() {
                public void ok(android.graphics.Bitmap b) {
                    if (b == null) return;
                    iv.setImageBitmap(b);
                    letter.setVisibility(android.view.View.GONE);
                }
                public void fail(Exception e) { }
            });
        }
        box.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        return box;
    }

    /**
     * Loads once, crops to a circle at the size asked for, and remembers the result. Two sources:
     * a link (the Google photo) or a b64: JPEG the tourist shot themselves. Anything unreadable
     * leaves the letter in place rather than breaking the circle.
     */
    void loadCirclePhoto(final String url, final int px, final CloudStore.Done<android.graphics.Bitmap> done) {
        final String key = url + "@" + px;
        android.graphics.Bitmap hit = PHOTO_CACHE.get(key);
        if (hit != null) { done.ok(hit); return; }
        new Thread(new Runnable() { public void run() {
            android.graphics.Bitmap out = null;
            try {
                android.graphics.Bitmap raw = null;
                if (url.startsWith("b64:")) {
                    byte[] bytes = android.util.Base64.decode(url.substring(4), android.util.Base64.DEFAULT);
                    raw = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                } else {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                    c.setConnectTimeout(8000); c.setReadTimeout(8000);
                    c.setInstanceFollowRedirects(true);
                    java.io.InputStream in = c.getInputStream();
                    raw = android.graphics.BitmapFactory.decodeStream(in);
                    in.close();
                }
                if (raw != null) {
                    int side = Math.min(raw.getWidth(), raw.getHeight());
                    android.graphics.Bitmap sq = android.graphics.Bitmap.createBitmap(raw, (raw.getWidth()-side)/2, (raw.getHeight()-side)/2, side, side);
                    out = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
                    android.graphics.Canvas cv = new android.graphics.Canvas(out);
                    android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    android.graphics.BitmapShader sh = new android.graphics.BitmapShader(sq, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
                    android.graphics.Matrix mx = new android.graphics.Matrix();
                    float k = px / (float) side;
                    mx.setScale(k, k);
                    sh.setLocalMatrix(mx);
                    pt.setShader(sh);
                    cv.drawCircle(px / 2f, px / 2f, px / 2f, pt);
                    PHOTO_CACHE.put(key, out);
                }
            } catch (Exception e) { out = null; }
            final android.graphics.Bitmap res = out;
            runOnUiThread(new Runnable() { public void run() { if (res != null) done.ok(res); else done.fail(new Exception("photo")); } });
        } }).start();
    }

    /** True when the phone has at least one saved trip, for the heart's gold dot. */
    boolean isFavAny() {
        for (Store.Trip t : store.trips()) if (isFav(t.id)) return true;
        return false;
    }

    /** The chips for whatever is on right now, with a way to clear them in one tap. */
    void activeFilterChips(LinearLayout b) {
        if (activeFilterCount() == 0) return;
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (onlyFavs) row.addView(filterChip(T("favs"), new Runnable() { public void run() { onlyFavs = false; render(); } }), chipLp());
        // (kept as a chip so the active state is still visible when the heart is off screen)
        if (onlyTopRated) row.addView(filterChip(T("top_rated_4"), new Runnable() { public void run() { onlyTopRated = false; render(); } }), chipLp());
        if (priceBand > 0) row.addView(filterChip(priceBandLabel(), new Runnable() { public void run() { priceBand = 0; render(); } }), chipLp());
        if (fFullDay) row.addView(filterChip(T("full_day"), new Runnable() { public void run() { fFullDay = false; render(); } }), chipLp());
        if (fHalfDay) row.addView(filterChip(T("half_day"), new Runnable() { public void run() { fHalfDay = false; render(); } }), chipLp());
        if (fSunset) row.addView(filterChip(T("sunset"), new Runnable() { public void run() { fSunset = false; render(); } }), chipLp());
        if (fMultiDay) row.addView(filterChip(T("multi_day"), new Runnable() { public void run() { fMultiDay = false; render(); } }), chipLp());
        if (fSeatsOnly) row.addView(filterChip(T("seats_available"), new Runnable() { public void run() { fSeatsOnly = false; render(); } }), chipLp());
        hs.addView(row);
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(hs, new LinearLayout.LayoutParams(0, dp(36), 1f));
        TextView clear = tv(T("clear_all"), 13, GOLDTX, true);
        clear.setPadding(dp(8), 0, dp(4), 0);
        clear.setOnClickListener(v -> { clearAllFilters(); render(); });
        line.addView(clear);
        if (rtl()) mirrorRow(line);
        b.addView(line, lp(0));
    }

    /** A row of chips that scrolls sideways instead of squeezing the labels into "Full". */
    android.widget.HorizontalScrollView chipScroll(final View row) {
        final android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(row);
        if (rtl()) hs.post(new Runnable() { public void run() { hs.fullScroll(View.FOCUS_RIGHT); } });
        return hs;
    }

    LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(36));
        p.rightMargin = dp(8);
        return p;
    }

    /** One removable chip: 36dp, 13sp, a quiet outline and an x. */
    View filterChip(String label, final Runnable onRemove) {
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.TRANSPARENT);
        g.setCornerRadius(dp(18));
        g.setStroke(dp(1), 0xFFEDE6D6);
        c.setBackground(g);
        c.setPadding(dp(12), 0, dp(12), 0);
        c.addView(tv(label, 13, NAVY, false));
        TextView x = tv("\u00d7", 15, 0xFF4A5560, false);
        LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(-2, -2);
        xl.leftMargin = dp(8);
        c.addView(x, xl);
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onRemove.run(); } });
        return c;
    }

    String priceBandLabel() {
        String code = "USD";
        String lo = amountWithCode(bandLimit(40) + 1, code), hi = amountWithCode(bandLimit(55), code);
        if (priceBand == 1) return "\u2264 " + amountWithCode(bandLimit(40), code);
        if (priceBand == 2) return lo + " \u2013 " + hi;
        return "\u2265 " + amountWithCode(bandLimit(55) + 1, code);
    }

    /** A filter chip: white with a 1dp edge at rest, gold with navy bold text when chosen. */
    GradientDrawable fchip(boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(on ? 0xFFC8A24A : Color.WHITE);
        g.setCornerRadius(dp(18));
        g.setStroke(dp(1), on ? 0xFFC8A24A : 0xFFEDE6D6);
        return g;
    }


    /** A 20dp radio: a 1dp ring at rest, a gold fill with a navy dot when chosen. */
    View fradio(boolean on) {
        FrameLayout box = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(on ? 0xFFC8A24A : Color.WHITE);
        g.setStroke(dp(1), on ? 0xFFC8A24A : 0xFFC9C3B4);
        box.setBackground(g);
        if (on) {
            View dot = new View(this);
            GradientDrawable dg = new GradientDrawable();
            dg.setShape(GradientDrawable.OVAL);
            dg.setColor(NAVY);
            dot.setBackground(dg);
            FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER);
            box.addView(dot, dl);
        }
        return box;
    }


    /** The filter sheet: sort, price, type, seats, and one gold button that says how many trips are left. */
    void filtersSheet() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(20));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(tv(T("filters"), 20, NAVY, true), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = tv("\u00d7", 20, NAVY, false);
        close.setGravity(Gravity.CENTER);
        // DS-10.2: the glyph stays 20sp but its touch target is 44dp.
        head.addView(close, new LinearLayout.LayoutParams(dp(44), dp(44)));
        root.addView(head);

        final Dialog[] dlgRef = new Dialog[1];
        final Button show = btn("", CORAL);
        show.setClickable(true);
        show.setFocusable(true);
        final Runnable refresh = new Runnable() { public void run() {
            show.setText(String.format(T("show_trips"), matchCount()));
        } };

        root.addView(tv(T("sort_by"), 15, NAVY, true), lp(12));
        Flow sortRow = new Flow(this, rtl(), dp(8));
        final String[] sorts = {T("recommended"), T("cheapest"), T("shortest")};
        final java.util.List<TextView> sortChips = new java.util.ArrayList<TextView>();
        for (int i = 0; i < sorts.length; i++) {
            final int idx = i;
            TextView c = tv(sorts[i], 13, NAVY, sortMode == i);
            c.setGravity(Gravity.CENTER);
            c.setPadding(dp(12), 0, dp(12), 0);
            c.setMinWidth(dp(64));
            c.setBackground(fchip(sortMode == i));
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                sortMode = idx;
                for (int k = 0; k < sortChips.size(); k++) {
                    TextView t = sortChips.get(k);
                    boolean on = k == sortMode;
                    t.setBackground(fchip(on));
                    t.setTextColor(NAVY);
                    t.setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                }
                if (homeListBox != null) fillHome(homeListBox);
                refresh.run();
            } });
            sortRow.addView(c);
            sortChips.add(c);
        }
        root.addView(chipScroll(sortRow), lp(4));

        root.addView(tv(T("price_range"), 15, NAVY, true), lp(12));
        String code = "USD";
        String lo = amountWithCode(bandLimit(40) + 1, code), hi = amountWithCode(bandLimit(55), code);
        String loTop = amountWithCode(bandLimit(40), code), hiTop = amountWithCode(bandLimit(55), code);
        // A4-02: the bands do not overlap. 54 used to sit in "27-54" and in ">= 54" at once.
        final String[] bands = {T("any_price"), "\u2264 " + loTop, lo + " \u2013 " + hiTop, "\u2265 " + hi};
        for (int i = 0; i < 4; i++) {
            final int band = i;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(44));
            row.addView(fradio(priceBand == band), new LinearLayout.LayoutParams(dp(24), dp(24)));
            row.addView(tv(bands[i], 15, INK, false), new LinearLayout.LayoutParams(0, -2, 1f));
            row.addView(tv(String.valueOf(bandCount(band)), 13, MUTED, false));
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                priceBand = band;
                if (homeListBox != null) fillHome(homeListBox);
                refresh.run();
                render();
            } });
            root.addView(row, lp(4));
        }

        root.addView(tv(T("trip_type"), 15, NAVY, true), lp(12));
        Flow types = new Flow(this, rtl(), dp(6));
        final String[] tNames = {T("full_day"), T("half_day"), T("sunset"), T("multi_day")};
        final boolean[] tState = {fFullDay, fHalfDay, fSunset, fMultiDay};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            final TextView c = tv(tNames[i], 13, NAVY, tState[i]);
            c.setGravity(Gravity.CENTER);
            c.setPadding(dp(12), dp(4), dp(12), dp(4));
            c.setSingleLine(true);
            c.setMinHeight(dp(36));
            c.setMinWidth(dp(64));
            c.setBackground(fchip(tState[i]));
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                boolean on = !tState[idx];
                tState[idx] = on;
                if (idx == 0) fFullDay = on; else if (idx == 1) fHalfDay = on;
                else if (idx == 2) fSunset = on; else fMultiDay = on;
                c.setBackground(fchip(on));
                c.setTextColor(NAVY);
                if (homeListBox != null) fillHome(homeListBox);
                refresh.run();
            } });
            types.addView(c);
        }
        root.addView(types, lp(4));

        // DS-10.2: a 1dp rule separates the actions from the filter list.
        View rule = new View(this);
        rule.setBackgroundColor(0xFFEDE6D6);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, dp(1));
        rlp.topMargin = dp(12); rlp.bottomMargin = dp(12);
        root.addView(rule, rlp);

        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        TextView clear = tv(T("clear_all"), 15, 0xFF8A6A1F, true);
        clear.setGravity(Gravity.CENTER_VERTICAL);
        clear.setMinHeight(dp(44));
        clear.setPadding(0, 0, dp(12), 0);
        clear.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            clearAllFilters();
            if (homeListBox != null) fillHome(homeListBox);
            if (dlgRef[0] != null) dlgRef[0].dismiss();
            render();
        } });
        footer.addView(clear);
        show.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (dlgRef[0] != null) dlgRef[0].dismiss();
            render();
        } });
        footer.addView(show, new LinearLayout.LayoutParams(0, dp(48), 1f));
        root.addView(footer, lp(14));

        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final android.widget.ScrollView sc = new android.widget.ScrollView(this);
        sc.setFillViewport(false);
        sc.addView(root);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cbg = new GradientDrawable();
        cbg.setColor(Color.WHITE);
        cbg.setCornerRadius(dp(24));
        card.setBackground(cbg);
        card.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        card.addView(sc);
        dlg.setContentView(card);
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            // DS-10.2: a 320dp window, never wider than the screen minus its 20dp margins.
            // A4-01: 312dp (the screen minus 48) so three sort chips fit, and the flow wraps anyway.
            int sw = getResources().getDisplayMetrics().widthPixels;
            win.setLayout(Math.min(dp(312), sw - dp(48)), ViewGroup.LayoutParams.WRAP_CONTENT);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setDimAmount(0.4f);
        }
        // Only a content taller than the screen scrolls; on a normal phone the whole card fits.
        sc.post(new Runnable() { public void run() {
            int cap = (int) (getResources().getDisplayMetrics().heightPixels * 0.80f);
            if (sc.getHeight() > cap) {
                ViewGroup.LayoutParams p = sc.getLayoutParams();
                p.height = cap;
                sc.setLayoutParams(p);
            }
        } });
        dlgRef[0] = dlg;
        refresh.run();
        close.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); render(); } });
        dlg.show();
    }


    /** How many trips survive every filter on right now, so the button never lies. */
    int matchCount() {
        Store.User u = store.session();
        int n = 0;
        for (Store.Trip t : store.trips()) {
            if (!tripVisible(t, u)) continue;
            if (!matchesQuery(t)) continue;
            if (!matchesFilters(t)) continue;
            n++;
        }
        return n;
    }

    /** Trips in one price band, ignoring the band itself, for the count beside each option. */
    int bandCount(int band) {
        Store.User u = store.session();
        int n = 0;
        for (Store.Trip t : store.trips()) {
            if (!tripVisible(t, u) || !matchesQuery(t)) continue;
            long shown = usdOf(t);
            boolean ok = band == 0 || (band == 1 && shown <= bandLimit(40))
                    || (band == 2 && shown > bandLimit(40) && shown <= bandLimit(55))
                    || (band == 3 && shown > bandLimit(55));
            if (ok) n++;
        }
        return n;
    }

    /** The Egypt guide at the end of Explore: 328x96, an 80dp picture, a title and one line. */
    void guideCard(LinearLayout b) {
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackground(glassBg(20));
        c.setElevation(dp(1));
        c.setPadding(dp(8), dp(8), dp(16), dp(8));
        c.setMinimumHeight(dp(96));
        FrameLayout ph = photo(guidePhoto(), 80, 12, false);
        c.addView(ph, new LinearLayout.LayoutParams(dp(80), dp(80)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(12), 0, 0, 0);
        col.addView(tv(L4("Egypt guide", "\u0413\u0438\u0434 \u043f\u043e \u0415\u0433\u0438\u043f\u0442\u0443", "Guida Egitto", "\u062f\u0644\u064a\u0644 \u0645\u0635\u0631"), 15, NAVY, true));
        col.addView(tv(L4("Where to go and what to see", "\u041a\u0443\u0434\u0430 \u043f\u043e\u0435\u0445\u0430\u0442\u044c \u0438 \u0447\u0442\u043e \u0441\u043c\u043e\u0442\u0440\u0435\u0442\u044c", "Dove andare e cosa vedere", "\u062a\u0631\u0648\u062d \u0641\u064a\u0646 \u0648\u062a\u0634\u0648\u0641 \u0625\u064a\u0647"), 13, MUTED, false), lp(4));
        c.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        // 192-AR-32: U+2039/U+203A are a mirrored pair, so a right-to-left paragraph flipped the
        // "\u2039" this line already chose back to "\u203a". The arrow sits in its own LTR isolate, where
        // no mirroring applies, and the glyph is picked by hand.
        c.addView(tv("\u2066" + (rtl() ? "\u2039" : "\u203a") + "\u2069", 20, GOLDTX, false));
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { screen = "articles"; render(); } });
        b.addView(c, lp(12));
    }

    String guidePhoto() {
        for (Store.Trip t : store.trips()) if (t.photos() != null && !t.photos().isEmpty()) return t.photos().get(0);
        return "";
    }

    void tabWordmark(LinearLayout b) {
        // The app icon already says the name; a second wordmark on every tab was noise.
    }


    TextView tabTitle(LinearLayout b, String text) {
        TextView t = tv(text, 24, NAVY, true);
        t.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        b.addView(t, lp(14));
        return t;
    }


    boolean customerSettings() { return "home".equals(screen) && tab == 3 && !staffUi() && store.session() != null; }


    boolean customerHome() { return "home".equals(screen) && tab == 0 && !staffUi() && store.session() != null; }


    /** What a tourist sees before choosing: Italian readers get EUR, Arabic gets EGP, the rest USD. */
    String defaultCur() {
        if (li == 2) return "EUR";
        if (li == 3) return "EGP";
        return "USD";
    }



    /**
     * One currency for the whole app. The tourist always reads USD; the desk keeps the euro number
     * that the data itself holds, because that is what it settles in.
     */
    /** Money on screen keeps the unit it was stored in; a trip price is always the dollar price. */
    /** A trip's adult price in USD: the price the data carries when it has one, else the fixed rate. */
    long usdOf(Store.Trip t) { return t == null ? 0 : t.usdPrice(); }


    long usdChildOf(Store.Trip t) {
        if (t == null) return 0;
        return t.childUsd > 0 ? t.childUsd : Math.round(t.childPrice * Store.EUR_TO_USD);
    }


    /** The price of a trip as every screen shows it. */
    String tripMoney(Store.Trip t) { return amountWithCode(usdOf(t), "USD"); }


    String tripMoneyTimes(Store.Trip t, int seats) { return amountWithCode(usdOf(t) * Math.max(1, seats), "USD"); }
    /** The same total, with the child seats priced at the trip's own child price. */
    String tripMoneySeatsKids(Store.Trip t, int seats, int kids) {
        int n = Math.max(1, seats);
        long usd = usdOf(t) * n;
        int k = Math.max(0, Math.min(kids, n));
        if (t != null && t.childPrice > 0 && k > 0) usd -= Math.max(0, usdOf(t) - usdChildOf(t)) * k;
        return amountWithCode(usd, "USD");
    }


    String tripChildMoney(Store.Trip t) { return amountWithCode(usdChildOf(t), "USD"); }


    /**
     * A booking's total as the desk should read it: the USD the guest pays when the booking carries
     * one, and the euro total it always had for everything booked before 1.44.
     */
    String bookingTotalMoney(Store.Booking k) {
        if (k == null) return "";
        return amountWithCode(k.totalShown(), "USD");
    }


    /** Paid, due and refund amounts in the same unit as that booking's total. Never a mixed row. */
    String bookingPayMoney(Store.Booking k, long eur, long usd) {
        return amountWithCode(k != null && k.usdLedger() ? usd : eur, "USD");
    }


    /**
     * True when the currency the tourist picked has no rate yet, so every price falls back to euro.
     * USD keeps its own fallback rate, so it is never in this state.
     */
    boolean fxStale() { return false; }


    /** The line that says why the price is in euro, in the app's four languages. */
    String fxNote() {
        return L4("The daily exchange rate is unavailable, so prices are shown in euro.",
                "\u041a\u0443\u0440\u0441 \u0432\u0430\u043b\u044e\u0442 \u0441\u0435\u0439\u0447\u0430\u0441 \u043d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u0435\u043d, \u043f\u043e\u044d\u0442\u043e\u043c\u0443 \u0446\u0435\u043d\u044b \u0432 \u0435\u0432\u0440\u043e.",
                "Il cambio del giorno non \u00e8 disponibile, quindi i prezzi sono in euro.",
                "\u0633\u0639\u0631 \u0627\u0644\u0635\u0631\u0641 \u0645\u0634 \u0645\u062a\u0627\u062d \u062f\u0644\u0648\u0642\u062a\u064a\u060c \u0641\u0627\u0644\u0623\u0633\u0639\u0627\u0631 \u0645\u0639\u0631\u0648\u0636\u0629 \u0628\u0627\u0644\u064a\u0648\u0631\u0648.");
    }


    /** Euro is the stored currency; every other amount is the fixed-rate USD the app shows. */


    /**
     * A time of day in the reader's own language: "8:30 AM" in English, "8:30 ص" in Arabic.
     * The hardcoded English formatter put "3:31 PM" inside Arabic screens.
     */
    String clockTime(long millis) {
        if (millis <= 0) return "";
        String pat; java.util.Locale lc;
        if (li == 1) { pat = "H:mm"; lc = new java.util.Locale("ru"); }
        else if (li == 2) { pat = "H:mm"; lc = java.util.Locale.ITALIAN; }
        else if (li == 3) { pat = "h:mm a"; lc = java.util.Locale.forLanguageTag("ar-u-nu-latn"); }
        else { pat = "h:mm a"; lc = java.util.Locale.ENGLISH; }
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(pat, lc);
        java.util.TimeZone z = Dates.displayZone();
        if (z != null) f.setTimeZone(z);
        return f.format(new java.util.Date(millis));
    }


    /**
     * DS-14.5: a code, a phone number or a price is one left-to-right block. Wrapping it keeps the
     * "+" on the left of the number and stops the code from being reordered inside an Arabic line.
     * In English the marks are invisible and harmless, so they are only added when the app is Arabic.
     */
    String ltrBlock(String s) {
        if (s == null || s.isEmpty() || !rtl()) return s == null ? "" : s;
        return "\u202A" + s + "\u202C";
    }


    /** Numbers stay in Latin digits in every language. */
    String nd(String x) { return LocalizedLabels.latinDigits(x); }


    /** A trip price as the tourist sees it, in the currency on screen. */
    /** A price-band edge in the currency on screen. The bands are stated in dollars: 40 / 55. */
    long bandLimit(int usd) { return usd; }

    /** One amount format across trip cards, details and booking screens. */
    String money(long amount) { return moneyTimes(amount, 1); }


    /** 1.99: the log line's amount, plain: a normal space, no bidi isolates. See priceWithCodePlain. */
    String moneyPlain(long amount) { return LocalizedLabels.priceWithCodePlain(amount, "USD", rtl()); }


    String cardMoney(long eur) { return money(eur); }


    String cardMoneyTimes(long eur, int seats) { return moneyTimes(eur, seats); }


    /**
     * One unit, no rate: every number the app stores is already the number it shows. A booking total
     * is the USD the guest was quoted, and a trip price is its own dollar price. Multiplying here is
     * what made the guest read 40 and the desk read 44 for the same booking.
     */
    String moneyTimes(long amount, int seats) {
        return amountWithCode(amount * Math.max(1, seats), "USD");
    }


    String amountWithCode(long amount, String code) {
        return LocalizedLabels.priceWithCode(amount, code, rtl());
    }


    String ratingText(Store.Trip t) {
        return store.reviewCount(t.id) > 0 ? nd(String.format(java.util.Locale.US, "%.1f", store.avgRating(t.id))) : "";
    }


    /**
     * There is no exchange feed any more. Every price is the data's own euro number at the fixed rate
     * the trip carries, so the same trip shows the same price in every build, on every screen, offline or not.
     */
    void refreshRates() { }


    /** The profile name, or the readable part of the email; null when there is no usable name. */
    /** Turns an email-looking value into a readable name: "sam.smith+tag@x" -> "Sam Smith". */
    String friendlyName(String raw) {
        if (raw == null) return "";
        String nm = raw.trim();
        if (nm.isEmpty()) return "";
        if (nm.indexOf(64) > 0) {
            nm = nm.substring(0, nm.indexOf(64));
            int plus = nm.indexOf(43);
            if (plus > 0) nm = nm.substring(0, plus);
            nm = nm.replace((char) 46, (char) 32).replace((char) 95, (char) 32).trim();
            StringBuilder sb = new StringBuilder();
            for (String w : nm.split(" ")) {
                if (w.isEmpty()) continue;
                if (sb.length() > 0) sb.append((char) 32);
                sb.append(Character.toUpperCase(w.charAt(0)));
                if (w.length() > 1) sb.append(w.substring(1));
            }
            nm = sb.toString();
        }
        return nm;
    }



    /**
     * One answer to "who is this uid", for every screen that has to name a person:
     * the account behind the uid, then the signed-in admin, then a neutral word. A raw uid or a
     * raw email never reaches the desk.
     */
    String adminName(String uid) {
        if (uid == null || uid.isEmpty()) return "";
        android.util.Log.d("JSCancel", "resolving cancelledBy=" + uid);
        for (Store.User u : store.users()) {
            if (u.uid != null && u.uid.equals(uid)) {
                String nm = displayName(u);
                if (nm != null && !nm.isEmpty()) return nm;
            }
        }
        Store.User me = store.session();
        if (me != null && uid.equals(me.uid)) {
            String nm = displayName(me);
            if (nm != null && !nm.isEmpty()) return nm;
        }
        android.util.Log.d("JSCancel", "cancelledBy " + uid + " matched no profile, showing the generic name");
        return T("admin_generic");
    }


    String displayName(Store.User u) {
        if (u == null || isGuest() || u.name == null) return null;
        String nm = u.name.trim();
        if (nm.isEmpty()) return null;
        // A deleted account keeps the anonymous name the worker writes on the document. The stored
        // word never changes; the desk reads it in the app's own language.
        if ("Deleted user".equals(nm)) return T("deleted_user");
        if (nm.indexOf(64) > 0) {
            nm = nm.substring(0, nm.indexOf(64));
            int plus = nm.indexOf(43);
            if (plus > 0) nm = nm.substring(0, plus);
            nm = nm.replace((char) 46, (char) 32).replace((char) 95, (char) 32).trim();
            if (nm.isEmpty()) return null;
            StringBuilder sb = new StringBuilder();
            for (String w : nm.split(" ")) {
                if (w.isEmpty()) continue;
                if (sb.length() > 0) sb.append((char) 32);
                sb.append(Character.toUpperCase(w.charAt(0)));
                if (w.length() > 1) sb.append(w.substring(1));
            }
            nm = sb.toString();
        }
        return nm;
    }



    /** Greeting block: small wordmark, then welcome line and name beside a round avatar. */
    void homeGreeting(LinearLayout b) {
        Store.User u = store.session();
        String rawNm = (u == null || isGuest() || u.name == null || u.name.trim().isEmpty())
                ? L4("Guest", "\u0413\u043e\u0441\u0442\u044c", "Ospite", "\u0636\u064a\u0641") : u.name.trim();
        String nm = displayName(u);
        if (nm == null) nm = rawNm;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // The home tab has no back arrow either: the same start margin the other screens get.
        row.setPaddingRelative(dp(20), 0, dp(20), 0);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        TextView hi = tv(L4("Welcome", "\u0414\u043e\u0431\u0440\u043e \u043f\u043e\u0436\u0430\u043b\u043e\u0432\u0430\u0442\u044c", "Benvenuto", "\u0623\u0647\u0644\u0627 \u0628\u064a\u0643"), 13, 0xFF4A5560, false);
        hi.setGravity(ga);
        TextView name = tv(nm, 20, NAVY, true);
        name.setGravity(ga);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(hi, new LinearLayout.LayoutParams(-1, -2));
        col.addView(name, lp(2));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        // Favourites moved out of the chip row: one heart next to the avatar, with a gold dot when
        // there is something saved.
        android.widget.FrameLayout heartWrap = new android.widget.FrameLayout(this);
        TextView heart = tv(onlyFavs ? "\u2665" : "\u2661", 24, NAVY, false);
        heart.setGravity(Gravity.CENTER);
        heartWrap.addView(heart, new android.widget.FrameLayout.LayoutParams(dp(44), dp(44)));
        if (isFavAny()) {
            TextView dot = tv("", 12, Color.WHITE, false);
            dot.setBackground(round(CORAL, 4));
            android.widget.FrameLayout.LayoutParams dl = new android.widget.FrameLayout.LayoutParams(dp(8), dp(8), Gravity.TOP | Gravity.RIGHT);
            dl.topMargin = dp(6); dl.rightMargin = dp(6);
            heartWrap.addView(dot, dl);
        }
        heartWrap.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onlyFavs = !onlyFavs; render(); }
        });
        heartWrap.setContentDescription(T("favs"));
        // H03: a heart means nothing to the desk, so the admin header carries no favourites.
        if (!staffUi()) {
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(44), dp(44));
            if (rtl()) hlp.leftMargin = dp(4); else hlp.rightMargin = dp(4);
            row.addView(heartWrap, hlp);
        }
        // The bell is for both roles: a tourist reads their own log, the desk reads everything.
        if (u != null) {
            LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(dp(44), dp(44));
            if (rtl()) blp2.leftMargin = dp(4); else blp2.rightMargin = dp(4);
            row.addView(bellButton(), blp2);
        }
        android.view.View av = avatar(u == null ? "" : u.photo, nm, 44);
        LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(dp(44), dp(44));
        // A gap, so the name never touches the avatar in either direction.
        if (rtl()) avlp.leftMargin = dp(8); else avlp.rightMargin = dp(8);
        row.addView(av, avlp);
        b.addView(row, lp(6));
    }



    // ---------- the bell and the notification log ----------

    /**
     * The row's title comes from the stored key, never from stored text: a tourist who switches
     * language must not find yesterday's notifications in the language they left behind.
     */
    String notifTitle(java.util.Map<String,Object> m) {
        String key = m.get("titleKey") == null ? "" : String.valueOf(m.get("titleKey"));
        if (!key.isEmpty()) return T(key);
        String type = m.get("type") == null ? "" : String.valueOf(m.get("type"));
        if ("booking".equals(type)) return T("notif_new_t");
        if ("cancel".equals(type)) return T("notif_cancel_t");
        if ("cancel_you".equals(type)) return T("notif_cancel_you_t");
        if ("pay".equals(type)) return T("notif_pay_t");
        if ("review".equals(type)) return T("notif_review_t");
        if ("full".equals(type)) return T("notif_full_t");
        if ("trip_change".equals(type)) return T("notif_trip_change_t");
        if ("trip_moved".equals(type)) return T("notif_move_t");
        if ("trip_new".equals(type)) return T("notif_trip_new_t");
        if ("chat_reply".equals(type)) return T("notif_chat_t");
        if ("support_new".equals(type)) return T("notif_support_new_t");
        if ("pickup".equals(type)) return T("notif_pickup_t");
        if ("trip_time".equals(type)) return T("notif_trip_time_t");
        return T("notifs");
    }

    /** The second line: the stored arguments, joined the way the push joins them. */
    String notifBody(java.util.Map<String,Object> m) {
        Object raw = m.get("args");
        java.util.Map<?,?> args = raw instanceof java.util.Map ? (java.util.Map<?,?>) raw : null;
        String name = arg(args, "name"), code = arg(args, "code"), trip = arg(args, "trip");
        String date = arg(args, "date"), amount = arg(args, "amount"), cur = arg(args, "cur");
        StringBuilder sb = new StringBuilder();
        if (!name.isEmpty()) sb.append(name);
        if (!code.isEmpty()) sb.append(sb.length() > 0 ? " \u00B7 " : "").append(code);
        if (!trip.isEmpty()) sb.append(sb.length() > 0 ? " \u00B7 " : "").append(trip);
        if (!date.isEmpty()) sb.append(sb.length() > 0 ? " \u00B7 " : "").append(date);
        if (!amount.isEmpty() && !"0".equals(amount)) {
            sb.append(sb.length() > 0 ? " \u00B7 " : "").append(amount);
            if (!cur.isEmpty()) sb.append(" ").append(cur);
        }
        return sb.toString();
    }

    static String arg(java.util.Map<?,?> args, String key) {
        if (args == null) return "";
        Object v = args.get(key);
        return v == null ? "" : String.valueOf(v);
    }

    /**
     * The relative time the log shows: now, minutes, one hour, then the clock, then yesterday,
     * then a date. Never "5 days ago": a number that big stops meaning anything.
     */
    String relTime(long ts) {
        if (ts <= 0) return "";
        long now = System.currentTimeMillis();
        long s = Math.max(0, (now - ts) / 1000);
        if (s < 60) return T("t_now");
        if (s < 3600) return String.format(java.util.Locale.US, T("t_min"), nd(String.valueOf(s / 60)));
        if (s < 7200) return T("t_hour1");
        String today = Dates.dayKey(now), that = Dates.dayKey(ts);
        if (today.equals(that)) {
            java.util.Date d = new java.util.Date(ts);
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("h:mm a", java.util.Locale.ENGLISH);
            return f.format(d);
        }
        if (Dates.dayKey(now - 86400000L).equals(that)) return T("t_yesterday");
        return Dates.dayMonth(ts, li);
    }

    /** The bell: unread count as a badge, tap opens the log. */
    android.view.View bellButton() {
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.addView(vicon(R.drawable.ic_bell, NAVY, 24),
                new android.widget.FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        // A refund decision nobody made is work in the same counter: it is not read until decided.
        int n = store.cloud == null ? 0 : store.cloud.unreadNotifs();
        if (store.cloud != null && adminUi()) n += store.cloud.pendingRefundDecisions();
        if (n > 0) {
            TextView badge = tv(n > 9 ? "9+" : String.valueOf(n), 11, Color.WHITE, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(round(0xFFC0392B, 20));
            badge.setIncludeFontPadding(false);
            android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams(
                    dp(18), dp(18), Gravity.TOP | Gravity.END);
            blp.topMargin = dp(2);
            blp.rightMargin = dp(2);
            box.addView(badge, blp);
        }
        box.setContentDescription(T("notifs"));
        box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openNotifs(); }
        });
        return box;
    }

    /** One place decides where the bell goes, so the two headers cannot drift apart. */
    void openNotifs() {
        if (isGuest()) { promptSignIn(); return; }
        screen = "notifs";
        render();
    }

    /** The log itself: newest first, unread marked, one tap reads a row. */
    void notifsScreen(LinearLayout b) {
        // Opening the bell is a good moment to clear what has already expired, off the main thread.
        if (store.cloud != null) store.cloud.cleanupExpiredNotifs();
        final java.util.List<java.util.Map<String,Object>> list =
                store.cloud == null ? new java.util.ArrayList<java.util.Map<String,Object>>() : store.cloud.notifs();
        if (list.isEmpty() && store.cloud != null && store.cloud.notifsFailed) {
            // A failed load is not an empty log. Saying "nothing yet" here is how a broken screen
            // passes for a working one.
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER);
            TextView t1 = tv(T("load_failed"), 16, NAVY, true);
            t1.setGravity(Gravity.CENTER);
            c.addView(t1, lp(10));
            TextView t2 = tv(T("load_failed_sub"), 13, MUTED, false);
            t2.setGravity(Gravity.CENTER);
            c.addView(t2, lp(4));
            Button again = btn(T("retry"), CORAL);
            again.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { store.cloud.retryNotifs(); render(); }
            });
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(dp(160), dp(48));
            alp.topMargin = dp(14);
            c.addView(again, alp);
            LinearLayout wrap = (LinearLayout) card(24);
            wrap.addView(c);
            b.addView(wrap, lp(24));
            return;
        }
        // A cancel nobody decided is not a message: it is work waiting. It sits above the log and
        // it is the one row that cannot be marked read, because nothing was decided yet.
        final int pendingRefunds = adminUi() && store.cloud != null ? store.cloud.pendingRefundDecisions() : 0;
        if (pendingRefunds > 0) {
            LinearLayout c = (LinearLayout) card(16);
            c.setBackground(round(0xFFFBEAEA, 18));
            TextView head = tv(String.format(java.util.Locale.US, T("refund_needed_row"), nd(String.valueOf(pendingRefunds))), 15, 0xFFC0392B, true);
            c.addView(head);
            c.addView(tv(T("refund_needed_sub"), 12, MUTED, false), lp(4));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { tab = 2; bookingDateFilter = ""; bookingPayFilter = "cancelled"; screen = "home"; render(); }
            });
            b.addView(c, lp(8));
        }
        if (list.isEmpty()) {
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER);
            c.addView(vicon(R.drawable.ic_bell, 0xFFEDE6D6, 48), new LinearLayout.LayoutParams(dp(48), dp(48)));
            TextView t1 = tv(T("no_notifs"), 16, NAVY, true);
            t1.setGravity(Gravity.CENTER);
            c.addView(t1, lp(10));
            TextView t2 = tv(T("no_notifs_sub"), 13, MUTED, false);
            t2.setGravity(Gravity.CENTER);
            c.addView(t2, lp(4));
            LinearLayout wrap = (LinearLayout) card(24);
            wrap.addView(c);
            b.addView(wrap, lp(24));
            return;
        }
        if (store.cloud != null && store.cloud.unreadNotifs() > 0) {
            TextView all = textLink(T("mark_all_read"));
            all.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
            all.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { store.cloud.markAllNotifsRead(); render(); }
            });
            b.addView(all, lp(6));
        }
        for (final java.util.Map<String,Object> m : list) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(72));
            row.setPadding(0, dp(12), 0, dp(12));
            boolean read = CloudStore.isNotifRead(m);
            if (!read) {
                View dot = new View(this);
                dot.setBackground(round(0xFFC8A24A, 8));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(8), dp(8));
                if (rtl()) dlp.leftMargin = dp(8); else dlp.rightMargin = dp(8);
                row.addView(dot, dlp);
            }
            String type = m.get("type") == null ? "" : String.valueOf(m.get("type"));
            boolean money = "booking".equals(type) || "pay".equals(type);
            boolean bad = "cancel".equals(type) || "cancel_you".equals(type) || "refund".equals(type);
            boolean chat = "chat_reply".equals(type) || "support_new".equals(type);
            int bg = money ? 0xFFE6F0E9 : bad ? 0xFFFBEAEA : chat ? 0xFFEDF2F7 : 0xFFF7F2E8;
            LinearLayout ic = new LinearLayout(this);
            ic.setGravity(Gravity.CENTER);
            ic.setBackground(round(bg, 36));
            ic.addView(vicon(chat ? R.drawable.ic_bell : R.drawable.ic_ticket,
                    money ? 0xFF157347 : bad ? 0xFFC0392B : chat ? NAVY : 0xFF8A6A1F, 18),
                    new LinearLayout.LayoutParams(dp(18), dp(18)));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(36), dp(36));
            if (rtl()) ilp.leftMargin = dp(10); else ilp.rightMargin = dp(10);
            row.addView(ic, ilp);
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout trow = new LinearLayout(this);
            trow.setGravity(Gravity.CENTER_VERTICAL);
            trow.addView(tv(notifTitle(m), 14, NAVY, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Object created = m.get("createdAt");
            long ts = created instanceof Number ? ((Number) created).longValue() : 0;
            trow.addView(tv(relTime(ts), 11, 0xFF4A5560, false));
            if (rtl()) mirrorRow(trow);
            col.addView(trow);
            String body = notifBody(m);
            Object cnt = m.get("count");
            int n = cnt instanceof Number ? ((Number) cnt).intValue() : 1;
            if (n > 1) body = body + "  \u00D7" + n;
            if (!body.isEmpty()) {
                TextView bv = tv(body, 13, 0xFF4A5560, false);
                bv.setMaxLines(2);
                bv.setEllipsize(android.text.TextUtils.TruncateAt.END);
                col.addView(bv, lp(2));
            }
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Object id = m.get("id");
                    if (id != null && store.cloud != null) store.cloud.markNotifRead(String.valueOf(id));
                }
            });
            b.addView(row);
            View hair = new View(this);
            hair.setBackgroundColor(0xFFEDE6D6);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
            hlp.leftMargin = dp(16);
            b.addView(hair, hlp);
        }
        // Thirty rows are read on open; the older ones cost a press, not thirty reads on every open.
        if (store.cloud != null && store.cloud.notifsHasMore) {
            TextView older = textLink(T("show_older"));
            older.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
            older.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { store.cloud.moreNotifs(); render(); }
            });
            b.addView(older, lp(10));
        }
    }


    /** Section title with a gold "see all" link on the far side. */
    void homeSectionHead(LinearLayout b, String title, int top) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = tv(title, 20, NAVY, true);
        t.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView all = tv(L4("See all", "\u0412\u0441\u0435 \u0440\u0430\u0437\u0434\u0435\u043b\u044b", "Vedi tutto", "\u0634\u0648\u0641 \u0627\u0644\u0643\u0644"), 13, 0xFF8A6A1F, true);
        // A 13sp label with no padding measured 27dp: under the 48dp touch target. The height comes
        // from the row, not the font, so the words look the same and the finger gets a real target.
        all.setMinHeight(dp(48));
        all.setGravity(Gravity.CENTER_VERTICAL);
        all.setOnClickListener(v -> { tab = 1; render(); });
        row.addView(all);
        if (rtl()) mirrorRow(row);
        b.addView(row, lp(top));
    }



    /** Big featured card: photo, dark fade at the bottom, small label, white title, translucent chip with duration and price. */
    View heroCard(final Store.Trip t) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        // DS-7: white card, 20dp corners, 1dp BORDER edge and a 2dp lift on the cream page.
        GradientDrawable hbg = new GradientDrawable();
        hbg.setColor(Color.WHITE);
        hbg.setCornerRadius(dp(20));
        hbg.setStroke(dp(1), 0xFFEDE6D6);
        f.setBackground(hbg);
        f.setElevation(dp(2));
        f.setClipToOutline(true);
        // 194-AR-01: 150dp photo + a 104dp footer = 254dp at every font scale. The footer was
        // 85.4dp and the title ended on the card edge with no padding under it at 1.3.
        FrameLayout ph = photo(t.photos().get(0), 150, 0, false);
        scrim(ph, 86, false);
        // Arabic reads right to left, so the duration has to come last in the string to sit first on screen.
        String chipText = rtl()
                ? "\u2067" + tripMoney(t) + "  \u00b7  " + T(t.durKey) + "\u2069"
                : T(t.durKey) + "  \u00b7  " + tripMoney(t);
        TextView chip = tv(chipText, 12, Color.WHITE, true);
        GradientDrawable cg = new GradientDrawable();
        cg.setColor(0x990A1F33); cg.setCornerRadius(dp(14)); cg.setStroke(dp(1), 0x4DFFFFFF);
        chip.setBackground(cg);
        chip.setPadding(dp(12), dp(5), dp(12), dp(5));
        FrameLayout.LayoutParams chl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | (rtl() ? Gravity.RIGHT : Gravity.LEFT));
        chl.leftMargin = dp(16); chl.rightMargin = dp(16); chl.bottomMargin = dp(16);
        ph.addView(chip, chl);
        f.addView(ph, new LinearLayout.LayoutParams(-1, dp(150)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(12), dp(16), dp(12));
        col.setMinimumHeight(dp(104));
        GradientDrawable navy = new GradientDrawable();
        navy.setColor(NAVY);
        navy.setCornerRadii(new float[]{0, 0, 0, 0, dp(20), dp(20), dp(20), dp(20)});
        col.setBackground(navy);
        int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        // "Top rated" only once a review exists; before that the card carries no claim at all.
        if (hasRatings()) {
            // The card sits inside the "Top rated" section, so its own tag must say something
            // else: the section head already carries the ranking.
            TextView lab = tv(T("our_pick"), 12, GOLDTX, true);
            lab.setGravity(ga);
            lab.setSingleLine(true);
            lab.setEllipsize(android.text.TextUtils.TruncateAt.END);
            // The label has its own 20dp box: 12 + 20 + 4 + 56 + 12 = 104dp, so the title sits at the
            // same place on every font scale and the label never clips at 1.3.
            col.addView(lab, new LinearLayout.LayoutParams(-1, dp(20)));
        }
        TextView nm = tv(t.title(li).trim(), 18, Color.WHITE, true);
        nm.setGravity(ga | Gravity.CENTER_VERTICAL);
        nm.setMaxLines(2);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        // 56dp holds two lines at 1.3 (2 x 27dp = 54dp), so the title never ends on the edge.
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-1, dp(56));
        nlp.topMargin = dp(4);
        col.addView(nm, nlp);
        // 150 + 104 = the 254dp hero card: 12 + 20 + 4 + 56 + 12 = 104dp of content, never cut.
        f.addView(col, new LinearLayout.LayoutParams(-1, dp(104)));
        tap(f, new Runnable() { public void run() { curTrip = t.id; screen = "trip"; render(); } });
        return f;
    }



    /**
     * The card width in DP, not pixels. It used to return pixels and every caller turned it into dp a
     * second time, so a 158dp card was laid out at 415dp: one card filled the screen and the carousel
     * stopped showing two plus a peek. Every caller already wraps it in dp(), so it answers in dp.
     */
    int rowCardW() {
        float density = getResources().getDisplayMetrics().density;
        int swDp = Math.round(getResources().getDisplayMetrics().widthPixels / density);
        // 198: 20dp at each side, a 12dp gap, and the two cards split what is left: at 411dp that is
        // 178.5dp each. The old 158dp cap left 68dp of dead space on the reading edge.
        return (swDp - 40 - 12) / 2;
    }

    /** "\u2605 0.0 (0)": the star, the average and the count, exactly as Fawzi asked for it. */
    LinearLayout ratingBadge(Store.Trip t) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        // X-04: no reviews yet is not a zero rating - the card says New until a review exists.
        if (store.reviewCount(t.id) <= 0) {
            // A2-03: 22dp, radius 11, #F3EEE1, 11sp bold gold - the card keeps a social signal.
            TextView nw = tv(L4("New", "\u041d\u043e\u0432\u043e\u0435", "Nuovo", "\u062c\u062f\u064a\u062f"), 12, 0xFF8A6A1F, true);
            nw.setGravity(Gravity.CENTER);
            nw.setPadding(dp(8), 0, dp(8), 0);
            GradientDrawable ng = new GradientDrawable();
            ng.setColor(0xFFF3EEE1);
            ng.setCornerRadius(dp(11));
            nw.setBackground(ng);
            r.addView(nw, new LinearLayout.LayoutParams(-2, dp(22)));
            return r;
        }
        r.addView(tv("\u2605", 12, GOLDTX, false));
        TextView avg = tv(String.format(java.util.Locale.US, "%.1f", store.avgRating(t.id)), 12, NAVY, true);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2);
        al.leftMargin = dp(3);
        r.addView(avg, al);
        TextView cnt = tv("(" + store.reviewCount(t.id) + ")", 12, MUTED, false);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.leftMargin = dp(4);
        r.addView(cnt, cl);
        return r;
    }



    /**
     * 198: a phrase that must never break across two lines. The words inside a label are joined with
     * U+00A0, so only the separator between the parts is a place the line can wrap.
     */
    static String nb(String s) { return s == null ? "" : s.replace(' ', '\u00A0'); }


    /** Card for the sideways rows: rounded photo with a white price chip, then title and meta on the sand. */
    View rowCard(final Store.Trip t) { return rowCard(t, rowCardW()); }


    View rowCard(final Store.Trip t, int widthDp) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable gbg = new GradientDrawable();
        gbg.setColor(Color.WHITE);
        gbg.setCornerRadius(dp(20));
        gbg.setStroke(dp(1), 0xFFEDE6D6);
        c.setBackground(gbg);
        c.setElevation(dp(2));
        // 197-AR-06: the card is 312dp: 150 photo + 10 + 56 title + 6 + 44 meta + 6 + 28 price + 12.
        // Muse measured the old card at 289dp carrying 312dp of content at font scale 1.3, so the box
        // is the sum of its own parts now.
        c.setMinimumHeight(dp(312));
        int w = dp(widthDp);
        FrameLayout ph = photoTop(t.photos().get(0), 150, 20, true);
        scrim(ph, 64, false);
        // 198: the rating is a pill on the photo - 26dp tall, radius 13, navy at 78%, 8dp in from the
        // reading edge. A fixed height means a bigger font can never cut it.
        if (store.reviewCount(t.id) > 0) {
            TextView pill = tvExact("\u2605\u00A0" + String.format(java.util.Locale.US, "%.1f", store.avgRating(t.id)), 12f, Color.WHITE, true);
            GradientDrawable pg = new GradientDrawable();
            pg.setColor(0xC70A1F33);
            pg.setCornerRadius(dp(13));
            pill.setBackground(pg);
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setPadding(dp(8), 0, dp(8), 0);
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(26), Gravity.BOTTOM | (rtl() ? Gravity.LEFT : Gravity.RIGHT));
            plp.bottomMargin = dp(8); plp.leftMargin = dp(8); plp.rightMargin = dp(8);
            ph.addView(pill, plp);
        }
        c.addView(ph, new LinearLayout.LayoutParams(w, dp(150)));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12), dp(10), dp(12), dp(12));
        int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        TextView nm = tv(t.title(li).trim(), 15, INK, true);
        nm.setGravity(ga);
        // wrap_content, two lines at most, no reserved second line and no margins: the meta line sits
        // 2dp under the title whether the title runs to one line or two.
        nm.setMaxLines(2);
        nm.setMinLines(2);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        // 198: every box inside a fixed card is a fixed height, so no line is ever cut by a measurement.
        // 56dp holds two title lines at 1.3.
        body.addView(nm, new LinearLayout.LayoutParams(-1, dp(56)));
        // 134dp of card cannot hold "Full day - 20 seats left", so the narrow card says "20 left".
        // 192-AR-06: the meta keeps two lines - the duration, then the seat count in full. At one
        // line the count was cut to "\u0641\u0627\u0636\u0644 ..." and the number disappeared.
        String narrowMeta = nb(T(t.durKey)) + "  \u00b7  " + nb(seatsLeftLine(t));
        TextView meta = tv(narrowMeta, 13, MUTED, false);
        meta.setMaxLines(2);
        meta.setGravity(ga);
        meta.setEllipsize(null);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, dp(44));
        ml.topMargin = dp(6);
        body.addView(meta, ml);
        // The price has its own 24dp line, and the New badge follows it 8dp later - never in its place.
        LinearLayout priceRow = new LinearLayout(this);
        priceRow.setGravity(Gravity.CENTER_VERTICAL);
        // 198: the price line carries the price and nothing else - 16sp, no separator, no ellipsis.
        // The rating moved to a pill on the photo, so it can never take width from the price. The row
        // is 28dp and the font padding is off, so the ink sits inside the box at 1.3 instead of being
        // clipped by it.
        TextView price = tvExact(nb(tripMoney(t)), 16f, NAVY, true);
        price.setGravity(ga | Gravity.CENTER_VERTICAL);
        price.setSingleLine(true);
        price.setMaxLines(1);
        price.setEllipsize(null);
        price.setIncludeFontPadding(false);
        priceRow.addView(price, new LinearLayout.LayoutParams(-1, -1));
        if (rtl()) mirrorRow(priceRow);
        LinearLayout.LayoutParams lpz = new LinearLayout.LayoutParams(-1, dp(28));
        lpz.topMargin = dp(6);
        body.addView(priceRow, lpz);
        // The body is as tall as its own lines, not a fixed 120dp: the price row was landing on the
        // card's bottom edge and being cut in half. The title always takes two lines, so every card
        // in a row still comes out the same height.
        c.addView(body, new LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT));
        tap(c, new Runnable() { public void run() { curTrip = t.id; screen = "trip"; render(); } });
        return c;
    }



    /** A sideways card row that always lands on a card edge, one card at a time. */
    static class SnapRow extends android.widget.HorizontalScrollView {
        final int step;
        SnapRow(Context c, int stepPx) {
            super(c);
            this.step = Math.max(1, stepPx);
            setHorizontalScrollBarEnabled(false);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            boolean handled = super.onTouchEvent(e);
            int a = e.getActionMasked();
            if (a == android.view.MotionEvent.ACTION_UP || a == android.view.MotionEvent.ACTION_CANCEL) {
                final int target = Math.round(getScrollX() / (float) step) * step;
                post(new Runnable() { public void run() { smoothScrollTo(target, 0); } });
            }
            return handled;
        }
    }


    void cardRow(LinearLayout b, java.util.List<Store.Trip> list, int top) {
        java.util.List<Store.Trip> l = new java.util.ArrayList<Store.Trip>(list);
        if (rtl()) java.util.Collections.reverse(l);
        // A3-01: the carousel card is 146dp, not the 158dp of the 2xN grid. 146 + 12 + 146 + 24 = 328,
        // so two cards fit and 24dp of the third shows, which is what tells a tourist the row scrolls.
        final int cardW = rowCardW();
        final android.widget.HorizontalScrollView hs = new SnapRow(this, dp(cardW + 12));
        // 198: the row body already pads 16dp; 4 more makes the 20dp the card width assumes.
        hs.setPadding(dp(4), 0, dp(4), 0);
        hs.setClipToPadding(false);
        LinearLayout row = new LinearLayout(this);
        for (int k = 0; k < l.size(); k++) {
            // Equal heights across the row come from here, so no card needs a minimum of its own.
            LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(dp(cardW), ViewGroup.LayoutParams.MATCH_PARENT);
            if (k < l.size() - 1) { if (rtl()) m.leftMargin = dp(12); else m.rightMargin = dp(12); }
            row.addView(rowCard(l.get(k), cardW), m);
        }
        hs.addView(row);
        if (rtl()) hs.post(new Runnable() { public void run() { hs.fullScroll(View.FOCUS_RIGHT); } });
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        wrap.addView(hs, new android.widget.FrameLayout.LayoutParams(-1, -2));
        if (l.size() > 2) {
            // The 24dp fade says "there is more" without cutting a card in half.
            View fade = new View(this);
            GradientDrawable fg = rtl()
                    ? new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, new int[]{0x00F7F2E8, 0xFFF7F2E8})
                    : new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0x00F7F2E8, 0xFFF7F2E8});
            fade.setBackground(fg);
            fade.setClickable(false);
            wrap.addView(fade, new android.widget.FrameLayout.LayoutParams(dp(24), -1,
                    (rtl() ? Gravity.LEFT : Gravity.RIGHT) | Gravity.TOP));
        }
        b.addView(wrap, lp(top));
        if (l.size() > 1) {
            final int n = l.size();
            final LinearLayout dots = new LinearLayout(this);
            dots.setGravity(Gravity.CENTER);
            final View[] dd = new View[n];
            for (int k = 0; k < n; k++) {
                dd[k] = new View(this);
                GradientDrawable dg = new GradientDrawable();
                dg.setCornerRadius(dp(4));
                dg.setColor(k == 0 ? NAVY : 0x330A1F33);
                dd[k].setBackground(dg);
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(k == 0 ? dp(16) : dp(6), dp(6));
                dl.leftMargin = dp(3); dl.rightMargin = dp(3);
                dots.addView(dd[k], dl);
            }
            final int step = dp(rowCardW() + 12);
            hs.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                public void onScrollChange(View v, int sx, int sy, int ox, int oy) {
                    int cur = Math.max(0, Math.min(n - 1, (sx + step / 2) / step));
                    for (int k = 0; k < n; k++) {
                        GradientDrawable dg = new GradientDrawable();
                        dg.setCornerRadius(dp(4));
                        dg.setColor(k == cur ? NAVY : 0x330A1F33);
                        dd[k].setBackground(dg);
                        ViewGroup.LayoutParams lp0 = dd[k].getLayoutParams();
                        lp0.width = k == cur ? dp(16) : dp(6);
                        dd[k].setLayoutParams(lp0);
                    }
                }
            });
            b.addView(dots, lp(12));
        }
    }



    /** Customer home: featured card, Top rated row, Nearby trips row, then all trips. A search shows plain results. */
    /** Trip ids the tourist starred. Kept on the phone, so it needs no account and no rules. */
    java.util.Set<String> favs() {
        java.util.Set<String> out = new java.util.HashSet<String>();
        for (String p : sp.getString("favs", "").split(",")) if (!p.trim().isEmpty()) out.add(p.trim());
        return out;
    }


    boolean isFav(String id) { return favs().contains(id); }


    void toggleFav(String id) {
        java.util.Set<String> s = favs();
        if (!s.remove(id)) s.add(id);
        StringBuilder sb = new StringBuilder();
        for (String p : s) { if (sb.length() > 0) sb.append(','); sb.append(p); }
        sp.edit().putString("favs", sb.toString()).apply();
    }


    boolean matchesFilters(Store.Trip t) {
        if (onlyFavs && !isFav(t.id)) return false;
        // Trip type: the same slugs the catalogue uses, so a chip never hides a trip by accident.
        boolean anyType = fFullDay || fHalfDay || fSunset || fMultiDay;
        if (anyType) {
            // The duration key is what the card prints ("Full day", "Half day", ...); the category
            // slug is something else entirely, which is why every type filter used to match nothing.
            String d = t.durKey == null ? "" : t.durKey;
            boolean ok = (fFullDay && "day_trip".equals(d)) || (fHalfDay && "half_day".equals(d))
                    || (fSunset && "sunset".equals(d)) || (fMultiDay && "multi_day".equals(d));
            if (!ok) return false;
        }
        if (fSeatsOnly && !hasBookableDeparture(t.id)) return false;
        if (onlyTopRated && store.avgRating(t.id) < 4.0) return false;
        // The band is a limit in the currency on screen, converted with the same rate the prices use,
        // so a chip can never say one currency while the list shows another.
        long shown = usdOf(t);
        if (priceBand == 1 && shown > bandLimit(40)) return false;
        // The band is [min, max): the same test the counter uses, so the list and the count agree.
        if (priceBand == 2 && (shown <= bandLimit(40) || shown > bandLimit(55))) return false;
        if (priceBand == 3 && shown <= bandLimit(55)) return false;
        return true;
    }


    /** One row of filter chips above the list: favourites, 4 stars and up, and a price band. */
    View filterRow() {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView fv = chip("\u2665  " + T("favs"), onlyFavs ? NAVY : 0x14000000, onlyFavs ? Color.WHITE : NAVY, 12);
        if (isGuest()) {
            // A guest has nowhere to keep a favourite: the tap asks for the account instead of
            // showing an empty list that looks like the app has no trips.
            fv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { toast(T("signin_to_save")); promptSignIn(); }
            });
        } else {
            fv.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onlyFavs = !onlyFavs; render(); } });
        }
        final boolean rated = hasRatings();
        if (!rated) onlyTopRated = false;
        TextView tr = chip("\u2605  " + T("top_rated_4"), onlyTopRated ? NAVY : 0x14000000, onlyTopRated ? Color.WHITE : INK, 12);
        tr.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onlyTopRated = !onlyTopRated; render(); } });
        // A band nobody can read is worse than no band: the euro limit is converted to the currency
        // the tourist is actually shown, and that currency is named in the chip.
        String code = "USD";
        String lo = amountWithCode(bandLimit(40), code), hi = amountWithCode(bandLimit(55), code);
        final String[] bands = {T("any_price"), "\u2264 " + lo,
                amountWithCode(bandLimit(40) + 1, code) + " \u2013 " + hi,
                "\u2265 " + amountWithCode(bandLimit(55) + 1, code)};
        // The caret says "this opens a choice" instead of looking like one more filter.
        TextView pr = chip(bands[priceBand] + "  \u25be", priceBand > 0 ? NAVY : 0x14000000, priceBand > 0 ? Color.WHITE : INK, 12);
        pr.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { priceBand = (priceBand + 1) % 4; render(); } });
        row.addView(fv);
        if (rated) {
            LinearLayout.LayoutParams g1 = new LinearLayout.LayoutParams(-2, -2);
            g1.leftMargin = dp(6);
            row.addView(tr, g1);
        }
        LinearLayout.LayoutParams g2 = new LinearLayout.LayoutParams(-2, -2);
        g2.leftMargin = dp(6);
        row.addView(pr, g2);
        hs.addView(row);
        return hs;
    }



    void homeSections(LinearLayout b) {
        Store.User u = store.session();
        java.util.List<Store.Trip> vis = new java.util.ArrayList<Store.Trip>();
        for (Store.Trip t : store.trips()) if (tripVisible(t, u) && matchesQuery(t) && matchesFilters(t)) vis.add(t);
        // The filters live in the sheet behind the search button now; no second row of chips here.
        if (vis.isEmpty()) {
            // A6: the block is centred and always offers the way out of the filter that emptied it.
            final boolean narrowed = activeFilterCount() > 0 || !homeQuery.trim().isEmpty();
            String title = narrowed
                    ? L4("No trips match your filters", "\u041d\u0435\u0442 \u043f\u043e\u0435\u0437\u0434\u043e\u043a \u043f\u043e \u0444\u0438\u043b\u044c\u0442\u0440\u0430\u043c", "Nessuna gita con questi filtri", "\u0645\u0641\u064a\u0634 \u0631\u062d\u0644\u0627\u062a \u0628\u062a\u0637\u0627\u0628\u0642 \u0627\u0644\u0641\u0644\u0627\u062a\u0631")
                    : T("no_trips");
            String sub = narrowed
                    ? L4("Try a different price range or clear the filters.", "\u041f\u043e\u043f\u0440\u043e\u0431\u0443\u0439\u0442\u0435 \u0434\u0440\u0443\u0433\u043e\u0439 \u0434\u0438\u0430\u043f\u0430\u0437\u043e\u043d \u0446\u0435\u043d \u0438\u043b\u0438 \u0441\u0431\u0440\u043e\u0441\u044c\u0442\u0435 \u0444\u0438\u043b\u044c\u0442\u0440\u044b.", "Prova un altro intervallo di prezzo o azzera i filtri.", "\u062c\u0631\u0651\u0628 \u0646\u0637\u0627\u0642 \u0633\u0639\u0631 \u062a\u0627\u0646\u064a \u0623\u0648 \u0634\u064a\u0644 \u0627\u0644\u0641\u0644\u0627\u062a\u0631.")
                    : L4("Trips will appear here once they are published.", "\u041f\u043e\u0435\u0437\u0434\u043a\u0438 \u043f\u043e\u044f\u0432\u044f\u0442\u0441\u044f \u0437\u0434\u0435\u0441\u044c \u043f\u043e\u0441\u043b\u0435 \u043f\u0443\u0431\u043b\u0438\u043a\u0430\u0446\u0438\u0438.", "Le gite appariranno qui dopo la pubblicazione.", "\u0627\u0644\u0631\u062d\u0644\u0627\u062a \u0647\u062a\u0638\u0647\u0631 \u0647\u0646\u0627 \u0628\u0639\u062f \u0645\u0627 \u062a\u062a\u0646\u0634\u0631.");
            String act = narrowed
                    ? L4("Clear filters", "\u0421\u0431\u0440\u043e\u0441\u0438\u0442\u044c \u0444\u0438\u043b\u044c\u0442\u0440\u044b", "Azzera i filtri", "\u0634\u064a\u0644 \u0627\u0644\u0641\u0644\u0627\u062a\u0631")
                    : L4("Browse all trips", "\u0412\u0441\u0435 \u043f\u043e\u0435\u0437\u0434\u043a\u0438", "Tutte le gite", "\u0643\u0644 \u0627\u0644\u0631\u062d\u0644\u0627\u062a");
            Runnable act2 = narrowed
                    ? new Runnable() { public void run() { clearAllFilters(); homeQuery = ""; render(); } }
                    : new Runnable() { public void run() { tab = 1; render(); } };
            // A6-01: a lens with an x says "nothing matched"; the globe is the Explore tab itself.
            b.addView(emptyScreen(R.drawable.ic_search_off, 28, 24, title, sub, act, act2), lp(6));
            return;
        }
        if (!homeQuery.trim().isEmpty()) {
            for (Store.Trip t : vis) b.addView(tripCardH(t), lp(12));
            return;
        }
        final boolean rated = hasRatings();
        java.util.List<Store.Trip> top = new java.util.ArrayList<Store.Trip>(vis);
        if (sortMode == 1) java.util.Collections.sort(top, new java.util.Comparator<Store.Trip>() {
            public int compare(Store.Trip a, Store.Trip c) { return Long.compare(a.price, c.price); }
        });
        else if (sortMode == 2) java.util.Collections.sort(top, new java.util.Comparator<Store.Trip>() {
            public int compare(Store.Trip a, Store.Trip c) { return Integer.compare(a.durationMin(), c.durationMin()); }
        });
        else if (rated) java.util.Collections.sort(top, new java.util.Comparator<Store.Trip>() {
            public int compare(Store.Trip a, Store.Trip c) { return Double.compare(store.avgRating(c.id), store.avgRating(a.id)); }
        });
        b.addView(heroCard(top.get(0)), lp(2));
        java.util.List<Store.Trip> rest = new java.util.ArrayList<Store.Trip>(top.subList(1, top.size()));
        if (!rest.isEmpty()) {
            homeSectionHead(b, rated ? T("home_top_rated") : T("more_trips"), 24);
            // The mockup closes the row with one wide card under the two grid cards.
            int rowN = Math.min(2, rest.size());
            cardRow(b, rest.subList(0, rowN), 6);
            int from = rowN;
            if (rest.size() > rowN) {
                b.addView(tripCardH(rest.get(rowN)), lp(12));
                from = rowN + 1;
            }
            java.util.List<Store.Trip> soon = new java.util.ArrayList<Store.Trip>(rest.subList(Math.min(from, rest.size()), rest.size()));
            if (soon.isEmpty()) soon.addAll(rest);
            java.util.Collections.sort(soon, new java.util.Comparator<Store.Trip>() {
                public int compare(Store.Trip a, Store.Trip c) { return a.date.compareTo(c.date); }
            });
            homeSectionHead(b, L4("Nearby trips", "\u041f\u043e\u0435\u0437\u0434\u043a\u0438 \u0440\u044f\u0434\u043e\u043c", "Gite vicine", "\u0631\u062d\u0644\u0627\u062a \u0642\u0631\u064a\u0628\u0629"), 16);
            cardRow(b, soon.subList(0, Math.min(6, soon.size())), 12);
        }
        homeSectionHead(b, L4("All trips", "\u0412\u0441\u0435 \u043f\u043e\u0435\u0437\u0434\u043a\u0438", "Tutte le gite", "\u062c\u0645\u064a\u0639 \u0627\u0644\u0631\u062d\u0644\u0627\u062a"), 16);
        for (Store.Trip t : vis) b.addView(tripCardH(t), lp(12));
    }



    int catIcon(String cat) {
        if (cat.isEmpty()) return R.drawable.ic_grid;
        if (cat.equals("all-excursions")) return R.drawable.ic_globe;
        if (cat.equals("adventures-trips")) return R.drawable.ic_mount;
        if (cat.equals("safari-excursions")) return R.drawable.ic_sun;
        if (cat.equals("sea-excursions")) return R.drawable.ic_wave;
        if (cat.equals("spa-turkish-bath")) return R.drawable.ic_leaf;
        if (cat.equals("activities")) return R.drawable.ic_bolt;
        return R.drawable.ic_tag;
    }


    void styleCircle(String cat) {
        View[] v = homeCircles.get(cat);
        if (v == null) return;
        boolean sel = homeCat.equals(cat);
        ImageView ic = (ImageView) v[0];
        ic.setColorFilter(sel ? Color.WHITE : TEAL);
        ic.setBackground(glass(sel ? TEAL : Color.WHITE, dp(28), sel ? TEAL : 0x33C8A24A));
        ((GradientDrawable) ic.getBackground()).setShape(GradientDrawable.OVAL);
        ((TextView) v[1]).setTextColor(sel ? NAVY : MUTED);
        ((TextView) v[1]).setTypeface(null, sel ? Typeface.BOLD : Typeface.NORMAL);
    }



    boolean matchesQuery(Store.Trip t) {
        if (homeQuery.trim().isEmpty()) return true;
        String q = homeQuery.trim().toLowerCase(loc());
        return t.title(li).toLowerCase(loc()).contains(q) || t.title(0).toLowerCase(loc()).contains(q);
    }



    void sortDialog() {
        final String[] items = {T("sort_0"), T("sort_1"), T("sort_2"), T("sort_3")};
        new AlertDialog.Builder(this).setTitle(T("sort_t")).setSingleChoiceItems(items, homeSort, (dl, w) -> {
            homeSort = w; dl.dismiss();
            if (homeListBox != null) softSwap(homeListBox, new Runnable() { public void run() { fillHome(homeListBox); } });
        }).show();
    }



    /** Promo card: the best-rated visible trip (or the first one) with a Book now pill. */
    void homeBanner(LinearLayout b) {
        if (!homeCat.isEmpty() || !homeQuery.trim().isEmpty()) return;
        Store.User u = store.session();
        Store.Trip best = null; double bs = -1;
        for (Store.Trip t : store.trips()) {
            if (!tripVisible(t, u)) continue;
            double sc = store.reviewCount(t.id) > 0 ? store.avgRating(t.id) : 0;
            if (best == null || sc > bs) { best = t; bs = sc; }
        }
        if (best == null) return;
        final Store.Trip t = best;
        FrameLayout f = new FrameLayout(this);
        f.setClipToOutline(true);
        f.setBackground(round(NAVY, 28));
        f.addView(photoTop(t.photos().get(0), 214, 28, false), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(214)));
        View shade = new View(this);
        GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x000A1F33, 0x000A1F33, 0xCC0A1F33});
        shade.setBackground(sg);
        f.addView(shade, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(214)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(20), dp(20), dp(20), dp(22));
        tx.setGravity(Gravity.BOTTOM);
        TextView tt = tv(t.title(li), 20, Color.WHITE, true);
        tt.setMaxLines(2);
        tx.addView(tt, lp(0));
        TextView cta = tv(T("promo_cta") + "  \u00b7  " + tripMoney(t), 13, NAVY, true);
        cta.setBackground(round(CORAL, 20));
        cta.setPadding(dp(16), dp(8), dp(16), dp(8));
        LinearLayout.LayoutParams cl2 = new LinearLayout.LayoutParams(-2, -2); cl2.topMargin = dp(10);
        tx.addView(cta, cl2);
        if (rtl()) { tt.setGravity(Gravity.START); tt.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY); }
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(214));
        f.addView(tx, tl);
        tap(f, new Runnable() { public void run() { curTrip = t.id; screen = "trip"; render(); } });
        b.addView(f, lp(14));
    }



    void homeSegments(LinearLayout b) {
        LinearLayout seg = new LinearLayout(this);
        seg.setBackground(round(0xFFEFE8D8, 22));
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        final TextView[] tabs = new TextView[2];
        String[] keys = {"seg_trips", "seg_top"};
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            tabs[i] = tv(T(keys[i]), 13, homeSeg == i ? Color.WHITE : TEAL, true);
            tabs[i].setGravity(Gravity.CENTER);
            tabs[i].setPadding(0, dp(9), 0, dp(9));
            tabs[i].setBackground(round(homeSeg == i ? TEAL : 0x00000000, 18));
            tabs[i].setOnClickListener(v -> {
                if (homeSeg == idx) return;
                homeSeg = idx;
                for (int k = 0; k < 2; k++) {
                    tabs[k].setTextColor(homeSeg == k ? Color.WHITE : TEAL);
                    tabs[k].setBackground(round(homeSeg == k ? TEAL : 0x00000000, 18));
                }
                softSwap(homeListBox, new Runnable() { public void run() { fillHome(homeListBox); } });
            });
        }
        int[] order = rtl() ? new int[]{1, 0} : new int[]{0, 1};
        for (int o : order) seg.addView(tabs[o], new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        b.addView(seg, lp(16));
    }



    /** Top rated: up to five best-reviewed trips, highest average first. */
    void homeTopRated(LinearLayout b) {
        Store.User u = store.session();
        java.util.List<Store.Trip> rated = new java.util.ArrayList<Store.Trip>();
        for (Store.Trip t : store.trips())
            if (tripVisible(t, u) && store.reviewCount(t.id) > 0) rated.add(t);
        if (rated.isEmpty()) return;
        java.util.Collections.sort(rated, new java.util.Comparator<Store.Trip>() {
            public int compare(Store.Trip a, Store.Trip c) {
                int d = Double.compare(store.avgRating(c.id), store.avgRating(a.id));
                return d != 0 ? d : Integer.compare(store.reviewCount(c.id), store.reviewCount(a.id));
            }
        });
        b.addView(tv(T("home_top_rated"), 15, NAVY, true), lp(10));
        java.util.List<Store.Trip> top = new java.util.ArrayList<Store.Trip>(
                rated.subList(0, Math.min(5, rated.size())));
        if (rtl()) java.util.Collections.reverse(top);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (final Store.Trip t : top) {
            LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(dp(190),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            m.leftMargin = dp(4); m.rightMargin = dp(4);
            row.addView(topCard(t), m);
        }
        hs.addView(row);
        if (rtl()) hs.post(new Runnable() {
            public void run() { hs.fullScroll(View.FOCUS_RIGHT); }
        });
        b.addView(hs, lp(10));
    }
}
