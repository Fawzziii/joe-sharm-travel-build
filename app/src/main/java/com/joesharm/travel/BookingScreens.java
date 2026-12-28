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
 * Booking, confirmation, the booking sheets, reviews, the guide cash collection, publishing a trip and the QR ticket.
 */
abstract class BookingScreens extends ExtraScreens {

    void bookingDetailSheet(final Store.Booking k) {
        Store.User u = store.session();
        final boolean live = !k.cancelled();
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), dp(16));
        f.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        // Header: the trip, then the code and the two states as 24dp badges, never as coloured buttons.
        f.addView(tv(tripName(k), 20, NAVY, true));
        LinearLayout chips = new LinearLayout(this);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        chips.addView(pbadge(ltrBlock(k.code), NAVY, Color.WHITE));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.leftMargin = dp(8); sl.rightMargin = dp(8);
        chips.addView(pbadge(live ? (k.usedAt > 0 ? T("st_boarded") : T("st_booked")) : T("cancelled_tag"),
                live ? 0xFFE6F0E9 : 0xFFFBEAE9, live ? GREEN_TXT : RED), sl);
        if (rtl()) { mirrorRow(chips); chips.setGravity(Gravity.END | Gravity.CENTER_VERTICAL); }
        f.addView(chips, lp(10));

        f.addView(sectionHead(T("sec_trip")), lp(14));
        LinearLayout trip = cardPlain(0, 4);
        if (!k.date.isEmpty()) drow(trip, T("date_time_lbl"), Dates.fmt(k.date, LN[li]), INK);
        drow(trip, T("seats"), String.valueOf(k.seats), INK);
        if (!k.pickup.isEmpty()) {
            drow(trip, T("pickup"), k.pickup, INK);
            String pt = pickupTime(k);
            if (!pt.isEmpty()) drow(trip, T("time_lbl"), pt, INK);
            else if ("contact".equals(k.pickupTime)) drow(trip, T("time_lbl"), T("pickup_contact_short"), INK);
            else drow(trip, T("time_lbl"), T("pickup_tbc_short"), INK);
        }
        f.addView(trip, lp(0));
        // Directions and the calendar belong to the tourist, not to the desk: the admin screen keeps
        // one filled action (Collect cash) and nothing else that looks like one.
        if (!adminUi()) {
            if (!k.pickup.isEmpty()) {
                Button dm = btnQuiet(T("directions"));
                dm.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openMaps(k.pickup); } });
                f.addView(dm, btnLp(10, 48));
            }
            if (live && !k.date.isEmpty()) {
                Button ac = btnQuiet(T("add_calendar"));
                ac.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { addToCalendar(k); } });
                f.addView(ac, btnLp(8, 48));
            }
        }

        f.addView(sectionHead(T("sec_tourist")), lp(16));
        LinearLayout who = cardPlain(0, 4);
        drow(who, T("name_lbl"), k.name, INK);
        final String shownPhone = k.phone != null && !k.phone.isEmpty() ? k.phone : store.localPhone(k.id);
        if (adminUi() && !shownPhone.isEmpty()) {
            LinearLayout phRow = plainRow();
            phRow.addView(atStart(tv(T("phone"), 13, MUTED, false)));
            phRow.addView(atEnd(tv(ltrBlock(fmtPhone(shownPhone)), 15, INK, true)),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            android.widget.ImageView waIcon = new android.widget.ImageView(this);
            waIcon.setImageResource(R.drawable.ic_wa);
            waIcon.setContentDescription(T("call_customer"));
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(dp(24), dp(24));
            wlp.leftMargin = dp(12);
            phRow.addView(waIcon, wlp);
            if (rtl()) mirrorRow(phRow);
            phRow.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    String digits = shownPhone.replaceAll("[^0-9]", "");
                    if (digits.isEmpty()) return;
                    String msg = T("book") + ": " + tripName(k) + " \u00b7 " + k.date;
                    try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/" + digits + "?text=" + android.net.Uri.encode(msg)))); }
                    catch (Exception e) { toast(T("call_customer")); }
                }
            });
            who.addView(phRow);
        } else if (adminUi()) {
            drow(who, T("phone"), ltrBlock(fmtPhone(shownPhone)), INK);
        }
        if (k.ts > 0) drow(who, T("booked_at"), bookedOnValue(k), INK);
        if (!live && k.cancelledAt > 0) drow(who, T("cancelled_on"), Dates.ts(k.cancelledAt, LN[li]), INK);
        if (!live && !k.cancelledBy.isEmpty()) {
            // Every cancel stores a uid. Resolving it through the user table is right for both a
            // guest cancelling their own booking and an admin cancelling a walk-in, where the
            // booking's owner and the canceller are the same account. Older rows fall back to the
            // name the booking carries.
            String by = adminName(k.cancelledBy);
            if (T("admin_generic").equals(by) && k.name != null && !k.name.isEmpty()) by = k.name;
            drow(who, T("cancelled_by"), by, INK);
        }
        // 198: the reason is the desk's record. "Customer did not show up" is an internal sentence,
        // so the customer's own booking reads "cancelled" and nothing else.
        if (!live && staffUi() && k.cancelReason != null && !k.cancelReason.isEmpty()) {
            // The desk stores the reason as a key, so the row reads in the reader's language; a
            // value written some other way is shown as it is rather than swallowed.
            String why = k.cancelReason.startsWith("reason_") ? T(k.cancelReason) : k.cancelReason;
            drow(who, T("cancel_reason"), why, INK);
            if (k.cancelNote != null && !k.cancelNote.isEmpty()) drow(who, T("cancel_note_lbl"), k.cancelNote, INK);
        }
        f.addView(who, lp(0));


        // One badge, in the block's own title: Total, Collected and Remaining are numbers, not states.
        LinearLayout payHead = new LinearLayout(this);
        payHead.setGravity(Gravity.CENTER_VERTICAL);
        payHead.addView(atStart(tv(T("sec_payment"), 15, NAVY, true)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String stateText = k.fullyPaid() ? T("paid_tag")
                : k.depositOnly() ? T("deposit_chip")
                : k.cancelled() && k.refundAmount > 0 ? T("refund_owed")
                : T("unpaid_state");
        TextView stateBadge = atEnd(tv(stateText, 12, Color.WHITE, true));
        // Colour states the money position, and only a refund owed is red: unpaid is normal, not danger.
        stateBadge.setBackground(round(k.fullyPaid() ? GREEN_TXT
                : k.depositOnly() ? GOLDTX
                : k.cancelled() && k.refundAmount > 0 ? RED
                : 0xFF4A5560, 8));
        stateBadge.setPadding(dp(8), dp(3), dp(8), dp(3));
        payHead.addView(stateBadge);
        f.addView(payHead, lp(16));
        LinearLayout pay = cardPlain(0, 4);
        drow(pay, T("payment_method"), payLabel(k), INK);
        drow(pay, T("total_lbl"), bookingTotalMoney(k), INK);
        // Green is for money that arrived. Zero collected is a fact, not a success.
        drow(pay, T("paid_lbl"), bookingPayMoney(k, k.paidTotal(), k.paidUsd()),
                k.paidUsd() > 0 ? GREEN_TXT : 0xFF4A5560);
        // The third line is this booking's money position and it is never blank: a live booking owes
        // a number (zero included - zero means settled, blank means nobody knows), and a cancelled
        // one answers for the refund instead. A cancelled booking never shows "Remaining".
        if (live) {
            drow(pay, T("due_lbl"), bookingPayMoney(k, k.due(), k.dueUsd()), k.fullyPaid() ? GREEN_TXT : RED);
        } else {
            // BD06: a cancelled booking must say what happened to the money, in the block that owns money.
            if (!k.refundKnown) {
                drow(pay, T("refund_lbl"), T("refund_unknown"), GOLDTX);
            } else if (k.refundAmount > 0 && k.refunded) {
                drow(pay, T("refund_back_lbl"), bookingPayMoney(k, k.refundAmount, k.refundAmount), GREEN_TXT);
            } else if (k.refundAmount > 0) {
                drow(pay, T("refund_owed"), bookingPayMoney(k, k.refundAmount, k.refundAmount), RED);
            } else {
                drow(pay, T("no_refund_lbl"), bookingPayMoney(k, k.paidTotal(), k.paidUsd()), 0xFF4A5560);
            }
        }
        f.addView(pay, lp(0));
        // Muse, 2026-12-24: a no-show, a decision that nothing is refundable, and a booking the desk
        // made for a guest all reach the guest with no way to answer them. This is that way, and it
        // opens the support thread the office already answers in.
        boolean refundNone = !live && k.refundKnown && k.refundAmount <= 0;
        // A guest account (anonymous sign-in) has no verified address to write to, so its own
        // bookings always carry the way out: the support thread.
        boolean guestBooking = k.uid == null || k.uid.isEmpty() || isGuest();
        if ("noShow".equals(k.status) || refundNone || guestBooking) {
            Button help = btnOutline(T("need_help_booking"), TEAL);
            help.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { closeDetail(); screen = "support"; render(); }
            });
            f.addView(help, lp(10));
        }
        // The same 4dp progress bar as the manifest, so one bar shape means one thing app-wide.
        FrameLayout bar = new FrameLayout(this);
        bar.setBackground(round(0xFFEDE6D6, 2));
        final int pct = k.totalShown() <= 0 ? 0 : (int) Math.min(100, k.paidUsd() * 100 / k.totalShown());
        View fill = new View(this);
        fill.setBackground(round(k.fullyPaid() ? GREEN_TXT : TEAL, 2));
        bar.addView(fill, new FrameLayout.LayoutParams(0, -1));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
        bp.leftMargin = dp(16);
        bp.rightMargin = dp(16);
        bp.topMargin = dp(4);
        bp.bottomMargin = dp(12);
        pay.addView(bar, bp);
        final View fillF = fill; final FrameLayout barF = bar;
        bar.post(new Runnable() { public void run() {
            fillF.getLayoutParams().width = barF.getWidth() * pct / 100; fillF.requestLayout(); } });

        // Every instalment, newest first, and none of them is ever edited or removed: the history is
        // the record, and a wrong line is corrected by a new line, not by deleting the old one.
        f.addView(sectionHead(T("pay_history")), lp(16));
        LinearLayout log = cardPlain(0, 4);
        if (k.payments.isEmpty()) {
            log.addView(tv(T("no_payments"), 13, 0xFF4A5560, false), lp(6));
        } else {
            boolean estimated = false;
            for (int i = k.payments.size() - 1; i >= 0; i--) {
                Store.Payment p = k.payments.get(i);
                if (p.amountUsd <= 0) estimated = true;
                LinearLayout prow = plainRow();
                long shownUsd = p.amountUsd > 0 ? p.amountUsd : p.amount;
                prow.addView(atStart(tv("+ " + bookingPayMoney(k, p.amount, shownUsd), 15, GREEN_TXT, true)),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                prow.addView(atEnd(tv(p.by + "  \u00B7  " + Dates.ts(p.ts, LN[li]), 13, 0xFF4A5560, false)));
                log.addView(prow);
            }
            // Never show a derived dollar as if it were the number the guest handed over.
            if (estimated && k.usdLedger()) log.addView(tv(T("usd_estimate"), 12, MUTED, false), lp(6));
            // BD04: the history's own last line says what happened last, so no summary repeats it.
        }
        f.addView(log, lp(0));

        // What the desk does to a live booking: one filled action, then quiet presses, then the red link.
        if (staffUi() && live && !k.fullyPaid()) {
            Button col = btn(T("collect_cash"), CORAL);
            col.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { closeDetail(); collectSheet(k); }
            });
            f.addView(col, btnLp(18, 56));
        }
        if (adminUi() && live) {
            Button mv = btnQuiet(T("move_btn"));
            mv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { closeDetail(); moveDialog(k); }
            });
            f.addView(mv, btnLp(staffUi() && !k.fullyPaid() ? 10 : 18, 48));
            if (k.usedAt > 0) {
                Button rs = btnQuiet(T("reset_check_in"));
                rs.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { closeDetail(); resetCheckInDialog(k); }
                });
                f.addView(rs, btnLp(8, 48));
            }
        }
        if (staffUi() && live) {
            Button ep = btnQuiet(T("edit_pickup"));
            ep.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { closeDetail(); pickupDialog(k); }
            });
            f.addView(ep, btnLp(8, 48));
            // 1.100: the desk cancels only a confirmed booking - the same condition the published
            // rules put on the cancel write. A used or no-show booking has nothing to cancel, and a
            // button that can only end in a refusal is not a button.
            if ("confirmed".equals(k.status)) {
                // The desk cancels here, in the action block where an action belongs. It used to be
                // a bare red line under the payment history, and a desk that cannot find its own
                // cancel sends the guest back to a phone nobody answers.
                Button cx = btnOutline(T("cancel_book"), 0xFFC0392B);
                cx.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { closeDetail(); confirmCancelBooking(k, true); }
                });
                f.addView(cx, btnLp(10, 48));
            } else if (k.cancelled()) {
                // A cancelled booking offers nothing to cancel: say so instead of a dead-looking button.
                f.addView(tv(T("cancelled_tag"), 13, MUTED, true), lp(10));
            }
        }
        TextView close = tv(T("close"), 15, NAVY, true);
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, dp(16), 0, dp(4));
        close.setMinHeight(dp(44));
        f.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        sc.addView(f);
        final Dialog dlg = sheet(sc);
        detailDlg = dlg;
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { closeDetail(); }
        });
        dlg.show();
    }


    /** The detail sheet, so an action that opens its own sheet closes this one first. */
    Dialog detailDlg;


    void closeDetail() {
        if (detailDlg != null) { detailDlg.dismiss(); detailDlg = null; }
    }


    /** DS-12: a 24dp badge, 12sp bold, 6dp corners. */
    TextView pbadge(String text, int bg, int fg) {
        TextView t = tv(text, 12, fg, true);
        t.setBackground(round(bg, 6));
        t.setPadding(dp(8), dp(4), dp(8), dp(4));
        t.setMinHeight(dp(24));
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }


    /** DS-9: one 56dp row with a hairline above it, inside a borderless card. */
    void drow(LinearLayout box, String key, String val, int valColor) {
        if (box.getChildCount() > 0) {
            View dv = new View(this);
            dv.setBackgroundColor(0xFFEDE6D6);
            LinearLayout.LayoutParams dp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
            dp2.leftMargin = dp(16);
            dp2.rightMargin = dp(16);
            dv.setLayoutParams(dp2);
            box.addView(dv);
        }
        LinearLayout row = plainRow();
        TextView kt = atStart(tv(key, 13, MUTED, false));
        row.addView(kt, new LinearLayout.LayoutParams(-2, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView v = atEnd(tv(val, 15, valColor, true));
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        vp.leftMargin = dp(10);
        vp.rightMargin = dp(10);
        row.addView(v, vp);
        box.addView(row);
    }


    /** ADM-11: one row per trip, the price the tourist will pay, and the sheet that changes it. */
    void pricesScreen(LinearLayout b) {
        TextView note = tv(T("prices_note"), 13, 0xFF4A5560, false);
        note.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(16);
        nlp.bottomMargin = dp(16);
        b.addView(note, nlp);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cg = new GradientDrawable();
        cg.setColor(android.graphics.Color.WHITE);
        cg.setCornerRadius(dp(20));
        cg.setStroke(dp(1), 0xFFEDE6D6);
        card.setBackground(cg);
        List<Store.Trip> trips = new ArrayList<Store.Trip>(store.trips());
        if (trips.isEmpty()) {
            card.addView(emptyState(R.drawable.ic_trips, T("no_trips"), T("no_trips_sub"), null, null), lp(8));
        }
        for (int i = 0; i < trips.size(); i++) {
            final Store.Trip t = trips.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(72));
            row.setPadding(dp(16), dp(8), dp(16), dp(8));
            FrameLayout ph = photo(t.photos().get(0), 44, 12, false);
            row.addView(ph, new LinearLayout.LayoutParams(dp(44), dp(44)));
            TextView nm = tv(t.title(li), 17, INK, true);
            nm.setMaxLines(2);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nlp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nlp2.leftMargin = dp(12);
            nlp2.rightMargin = dp(12);
            row.addView(nm, nlp2);
            // The booking form charges usdPrice(), so this screen must show usdPrice(): a trip with
            // only a legacy price read "set price" here while the form charged 55.
            long shownPrice = t.usdPrice();
            boolean has = shownPrice > 0;
            TextView pr = tv(has ? ltrBlock(amountWithCode(shownPrice, "USD")) : T("set_price"), 16, has ? NAVY : 0xFF8A6A1F, true);
            row.addView(pr);
            TextView chev = tv(T("edit"), 13, 0xFF8A6A1F, false);
            chev.setGravity(Gravity.CENTER);
            chev.setMinWidth(dp(44));
            chev.setMinHeight(dp(44));
            LinearLayout.LayoutParams chp = new LinearLayout.LayoutParams(-2, dp(44));
            // Air on both sides: the gap has to survive the row being mirrored for Arabic.
            chp.leftMargin = dp(12);
            chp.rightMargin = dp(12);
            row.addView(chev, chp);
            if (rtl()) mirrorRow(row);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { priceSheet(t); }
            });
            card.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (i < trips.size() - 1) {
                View rule = new View(this);
                rule.setBackgroundColor(0xFFEDE6D6);
                card.addView(rule, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
            }
        }
        b.addView(card, lp(0));
    }


    /** ADM-12: the price field, the difference it makes, and the rule that old bookings keep theirs. */
    void priceSheet(final Store.Trip t) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(24), dp(24), dp(24), dp(20));
        f.addView(tv(t.title(li), 20, INK, true));
        TextView lbl = tv(T("price_per_person"), 13, 0xFF4A5560, false);
        f.addView(lbl, lp(4));

        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(android.graphics.Color.WHITE);
        bg.setCornerRadius(dp(12));
        bg.setStroke(dp(1), 0xFFEDE6D6);
        box.setBackground(bg);
        box.setMinimumHeight(dp(56));
        box.setPadding(dp(16), 0, dp(16), 0);
        final EditText num = new EditText(this);
        // 197-AR-13: a field built by hand gets the same gravity as every other field.
        num.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        num.setInputType(InputType.TYPE_CLASS_NUMBER);
        num.setTextColor(INK);
        num.setTextSize(20);
        num.setTypeface(fontB());
        num.setBackground(null);
        num.setHint("0");
        if (t.priceUsd > 0) num.setText(String.valueOf(t.priceUsd));
        box.addView(num, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(tv("USD", 15, 0xFF4A5560, false));
        if (rtl()) mirrorRow(box);
        f.addView(box, lp(12));

        final TextView diff = tv("", 15, 0xFF8A6A1F, true);
        diff.setVisibility(View.GONE);
        f.addView(diff, lp(12));
        TextView rule = tv(T("new_bookings_only"), 13, 0xFF4A5560, false);
        f.addView(rule, lp(8));
        boolean online = store.cloud != null && store.cloud.signedIn();
        if (!online) {
            TextView off = tv(T("price_offline"), 13, 0xFF8A6A1F, false);
            f.addView(off, lp(8));
        }

        final Dialog dlg = sheet(f);
        final Button save = btn(T("save_price"), CORAL);
        save.setEnabled(false);
        save.setAlpha(0.4f);
        final Runnable refresh = new Runnable() {
            public void run() {
                String digits = num.getText().toString().trim();
                while (digits.length() > 1 && digits.startsWith("0")) digits = digits.substring(1);
                long v = 0;
                try { v = digits.isEmpty() ? 0 : Long.parseLong(digits); } catch (Exception e) { v = 0; }
                boolean ok = v >= 1 && v <= 9999 && v != t.priceUsd;
                save.setEnabled(ok);
                save.setAlpha(ok ? 1f : 0.4f);
                // DS-23.1: the button says the amount it writes, and it follows the field.
                save.setText(v >= 1
                        ? String.format(java.util.Locale.US, T("save_price_btn"), amountWithCode(v, "USD"))
                        : T("save_price"));
                if (v >= 1 && v != t.priceUsd) {
                    long was = t.usdPrice();
                    diff.setText(amountWithCode(was, "USD") + "  \u2192  " + amountWithCode(v, "USD"));
                    diff.setVisibility(View.VISIBLE);
                } else {
                    diff.setVisibility(View.GONE);
                }
            }
        };
        num.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b2, int c2, int d2) { }
            public void onTextChanged(CharSequence a, int b2, int c2, int d2) { }
            public void afterTextChanged(android.text.Editable a) { refresh.run(); }
        });
        refresh.run();
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                final long typed;
                try { typed = Long.parseLong(num.getText().toString().trim()); } catch (Exception e) { toast(T("price_min_err")); return; }
                if (typed < 1) { toast(T("price_min_err")); return; }
                if (store.cloud == null || !store.cloud.signedIn()) { toast(T("price_offline")); return; }
                save.setEnabled(false);
                save.setAlpha(0.4f);
                store.cloud.savePrice(t.id, typed, new CloudStore.Done<Void>() {
                    public void ok(Void x) {
                        t.priceUsd = typed;
                        dlg.dismiss();
                        toast(T("price_saved"));
                        render();
                    }
                    public void fail(Exception e) {
                        save.setEnabled(true);
                        save.setAlpha(1f);
                        showError(e);
                    }
                });
            }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        sp.topMargin = dp(24);
        f.addView(save, sp);
        TextView cancel = textLink(T("close"));
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, dp(16), 0, 0);
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        f.addView(cancel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dlg.show();
    }


    /** Reset a boarding by mistake: a reason is required, offered as three ready-made ones. */
    void resetCheckInDialog(final Store.Booking k) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(24), dp(24), dp(24), dp(20));
        f.addView(tv(T("reset_check_in"), 20, NAVY, true));
        f.addView(tv(T("reset_reason_note"), 13, 0xFF4A5560, false), lp(8));

        final EditText why = field("", false);
        // Three reasons cover almost every undo; tapping one fills the field and stays editable.
        String[] chips = {T("reason_wrong_ticket"), T("reason_phone_reset"), T("reason_guest_left")};
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        for (final String label : chips) {
            TextView chip = pickChip(label, false);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { why.setText(label); why.setSelection(why.getText().length()); }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.rightMargin = dp(6);
            chipRow.addView(chip, cp);
        }
        hs.addView(chipRow);
        f.addView(hs, lp(10));
        f.addView(tv(T("reason_lbl"), 13, NAVY, true), lp(8));
        f.addView(why, lp(6));

        final Dialog dlg = cardDialog(f, 312);
        final Button go = btn(T("reset_check_in"), 0xFFEDE6D6);
        go.setTextColor(0xFF9AA0A6);
        go.setEnabled(false);
        why.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b2, int c2, int d2) { }
            public void onTextChanged(CharSequence a, int b2, int c2, int d2) { }
            public void afterTextChanged(android.text.Editable a) {
                boolean ok = a.toString().trim().length() >= 3;
                go.setEnabled(ok);
                // Off is a flat grey; on is the gold with navy words, so the state is unmistakable.
                go.setBackground(round(ok ? CORAL : 0xFFEDE6D6, 16));
                go.setTextColor(ok ? INK : 0xFF9AA0A6);
            }
        });
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (store.cloud == null) { toast(T("err_generic")); return; }
                go.setEnabled(false);
                go.setBackground(round(0xFFEDE6D6, 16));
                go.setTextColor(0xFF9AA0A6);
                store.cloud.resetCheckIn(k.id, why.getText().toString().trim(), new CloudStore.Done<Void>() {
                    public void ok(Void x) {
                        k.usedAt = 0;
                        k.scannedBy = "";
                        dlg.dismiss();
                        toast(T("reset_done"));
                        render();
                    }
                    public void fail(Exception e) {
                        go.setEnabled(true);
                        go.setBackground(round(CORAL, 16));
                        go.setTextColor(INK);
                        showError(e);
                    }
                });
            }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        sp.topMargin = dp(20);
        f.addView(go, sp);
        // Closing a sheet is Close; Cancel is for cancelling a booking.
        TextView cancel = tv(T("close"), 15, NAVY, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, dp(16), 0, 0);
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        f.addView(cancel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dlg.show();
    }


    /** A17 - Your booking: the code and QR the guide scans, what the booking covers, and its actions. */
    void bookingScreen(LinearLayout b) {
        final Store.Booking k = bookingById(curBookingId);
        if (k == null) { screen = "home"; tab = 1; render(); return; }
        Store.Trip t = store.trip(k.tripId);
        String title = tripName(k);
        if (t != null) title = t.title(li);
        final String place = k.pickup == null ? "" : k.pickup.trim();

        // 1. the trip name is a title, not a card: the details card below is the one place for facts.
        TextView tripName = tv(title, 20, INK, true);
        tripName.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        LinearLayout.LayoutParams tnlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tnlp.topMargin = dp(16);
        tnlp.bottomMargin = dp(24);
        b.addView(tripName, tnlp);

        // 2. the code - the thing the tourist holds up to the guide
        LinearLayout head = whiteCard(16);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView qr = new ImageView(this);
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Bitmap bm = qrBitmap(qrText(k.code, title, k.date, k.seats), (int) (200 * d));
        if (bm != null) qr.setImageBitmap(bm);
        head.addView(qr, new LinearLayout.LayoutParams(dp(200), dp(200)));
        LinearLayout codeRow = new LinearLayout(this);
        codeRow.setGravity(Gravity.CENTER);
        // 192-AR-19: the code is a reference, not a second title - 16sp muted, 6dp above it.
        TextView code = tv(k.code, 16, 0xFF4A5560, true);
        code.setLetterSpacing(0.12f);
        codeRow.addView(code);
        final TextView cp = textLink(L4("Copy", "\u041a\u043e\u043f\u0438\u044f", "Copia", "\u0646\u0633\u062e"));
        cp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                copyCode(k.code);
                final String was = L4("Copy", "\u041a\u043e\u043f\u0438\u044f", "Copia", "\u0646\u0633\u062e");
                cp.setText(L4("Copied", "\u0421\u043a\u043e\u043f\u0438\u0440\u043e\u0432\u0430\u043d\u043e", "Copiato", "\u0627\u062a\u0646\u0633\u062e"));
                cp.postDelayed(new Runnable() {
                    public void run() { cp.setText(was); }
                }, 1500);
            }
        });
        LinearLayout.LayoutParams cpl = new LinearLayout.LayoutParams(-2, -2);
        cpl.leftMargin = dp(8);
        codeRow.addView(cp, cpl);
        head.addView(codeRow, lp(10));
        TextView hint = tv(L4("Show this code to the guide", "\u041f\u043e\u043a\u0430\u0436\u0438\u0442\u0435 \u043a\u043e\u0434 \u0433\u0438\u0434\u0443", "Mostra questo codice alla guida", "\u0627\u0639\u0631\u0636 \u0627\u0644\u0643\u0648\u062f \u062f\u0647 \u0644\u0644\u0645\u0631\u0634\u062f"), 13, 0xFF4A5560, false);
        hint.setGravity(Gravity.CENTER);
        head.addView(hint, lp(6));
        b.addView(head, lp(10));

        // 3. what the booking covers
        LinearLayout dc = whiteCard(16);
        // 197-AR-43: one word - the value already carries the date and the hour, and the two-word
        // label wrapped onto a second line at font scale 1.3.
        dc.addView(kvRow(L4("Date", "\u0414\u0430\u0442\u0430", "Data", "\u0627\u0644\u062a\u0627\u0631\u064a\u062e"),
                tv(Dates.fmt(k.date, LN[li]), 15, NAVY, true)), lp(8));
        dc.addView(kvRow(L4("Number of people", "\u0421\u043a\u043e\u043b\u044c\u043a\u043e \u0447\u0435\u043b\u043e\u0432\u0435\u043a", "Numero di persone", "\u0639\u062f\u062f \u0627\u0644\u0623\u0634\u062e\u0627\u0635"),
                tv(peopleCount(k.seats), 15, NAVY, true)), lp(8));
        if (!place.isEmpty())
            // 197-AR-44: a long pickup place wraps to two lines inside 44dp instead of being cut at
            // the card edge. Not a one-line ellipsis - the tourist needs the whole place.
            dc.addView(kvRowTall(T("pickup"), tv(place, 15, NAVY, true)), lp(8));
        if (k.ts > 0)
            dc.addView(kvRow(L4("Booked on", "\u0417\u0430\u0431\u0440\u043e\u043d\u0438\u0440\u043e\u0432\u0430\u043d\u043e", "Prenotato il", "\u0627\u062a\u062d\u062c\u0632 \u0641\u064a"),
                    tv(bookedOnValue(k), 15, NAVY, true)), lp(8));
        dc.addView(kvRow(L4("Total", "\u0418\u0442\u043e\u0433\u043e", "Totale", "\u0627\u0644\u0625\u062c\u0645\u0627\u0644\u064a"),
                tv(bookingTotalMoney(k), 24, NAVY, true)), lp(10));
        // The payment line belongs to the card, not to the sand between the card and the buttons.
        // 192-AR-20: two sentences, so an em dash - the middle dot belongs between data fields.
        TextView cash = tv(L4("Cash only \u2014 pay the guide on the day of the trip.", "\u0422\u043e\u043b\u044c\u043a\u043e \u043d\u0430\u043b\u0438\u0447\u043d\u044b\u0435 \u2014 \u043e\u043f\u043b\u0430\u0442\u0430 \u0433\u0438\u0434\u0443 \u0432 \u0434\u0435\u043d\u044c \u043f\u043e\u0435\u0437\u0434\u043a\u0438.", "Solo contanti \u2014 paga la guida il giorno della gita.", "\u0643\u0627\u0634 \u0628\u0633 \u2014 \u0627\u062f\u0641\u0639 \u0644\u0644\u0645\u0631\u0634\u062f \u064a\u0648\u0645 \u0627\u0644\u0631\u062d\u0644\u0629."), 14, 0xFF4A5560, false);
        dc.addView(cash, lp(16));
        dc.setPadding(dp(16), dp(16), dp(16), dp(20));
        b.addView(dc, lp(10));

        // 5. actions
        if (!k.cancelled()) {
            Button cal = btnQuiet(L4("Add to calendar", "\u0412 \u043a\u0430\u043b\u0435\u043d\u0434\u0430\u0440\u044c", "Aggiungi al calendario", "\u0636\u064a\u0641 \u0644\u0644\u062a\u0642\u0648\u064a\u0645"));
            cal.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { addToCalendar(k, k.title, place); }
            });
            b.addView(cal, btnLp(14, 54));
            Button chg = btnQuiet(T("change_people"));
            chg.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { changePeople(k); }
            });
            b.addView(chg, btnLp(12, 54));
            // 1.100: after the cancellation window closes the link says so and opens the office,
            // instead of offering a cancel the app refuses. The words are Muse's, not this file's.
            boolean cancelOpen = Store.cancelAllowed(k, cancelHours());
            TextView cx = textLink(T(cancelOpen ? "cancel_book" : "cancel_link_closed"));
            if (cancelOpen) {
                cx.setTextColor(0xFFC0392B);
                cx.setGravity(Gravity.CENTER);
            } else {
                // 1.100 (Muse): once the window has closed the sentence stays a link at the app's one
                // link size (15sp, gold, underlined) on its own line, opening at the start of the line -
                // not a red button that promises a cancel the app will refuse. Cancel itself stays red
                // while it is still allowed.
                cx.setTextColor(0xFF8A6A1F);
                cx.setGravity(Gravity.START);
            }
            cx.setPadding(0, dp(24), 0, 0);
            cx.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { confirmCancelBooking(k, false); }
            });
            b.addView(cx, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // 6. need help
        LinearLayout help = new LinearLayout(this);
        help.setGravity(Gravity.CENTER_VERTICAL);
        help.setPadding(0, dp(18), 0, 0);
        TextView need = tv(L4("Need help?", "\u041d\u0443\u0436\u043d\u0430 \u043f\u043e\u043c\u043e\u0449\u044c?", "Serve aiuto?", "\u0645\u062d\u062a\u0627\u062c \u0645\u0633\u0627\u0639\u062f\u0629\u061f"), 13, 0xFF4A5560, false);
        need.setPadding(0, 0, dp(10), 0);
        help.addView(need);
        final String support = store.contacts().get("support");
        TextView wa = textLink("WhatsApp");
        wa.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openWhatsApp(support, ""); }
        });
        help.addView(wa);
        TextView call = textLink(L4("Call", "\u0417\u0432\u043e\u043d\u043e\u043a", "Chiama", "\u0627\u062a\u0635\u0644"));
        call.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dialNumber(support); }
        });
        help.addView(call);
        TextView numTxt = tv(fmtPhone(support), 13, 0xFF4A5560, false);
        numTxt.setTextDirection(View.TEXT_DIRECTION_LTR);
        numTxt.setPadding(dp(10), 0, 0, 0);
        help.addView(numTxt);
        if (rtl()) mirrorRow(help);
        b.addView(help, lp(0));
    }


    /** Copying the code is the point of A17, so it is one tap and it says so. */
    void copyCode(String code) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("code", code));
        toast(L4("Copied", "\u0421\u043a\u043e\u043f\u0438\u0440\u043e\u0432\u0430\u043d\u043e", "Copiato", "\u0627\u062a\u0646\u0633\u062e"));
    }


    /** The booking the details screen is showing, by id. */
    Store.Booking bookingById(String id) {
        if (id == null || id.isEmpty()) return null;
        for (Store.Booking k : store.bookings()) if (id.equals(k.id)) return k;
        return null;
    }


    void bookingsList(LinearLayout b) {
        Store.User bu = store.session();
        boolean staff = bu != null && "admin".equals(bu.role);
        if (!bookingTripFilter.isEmpty()) {
            Store.Trip only = store.trip(bookingTripFilter);
            LinearLayout chipRow = new LinearLayout(this);
            chipRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView chip = tv((only == null ? "" : only.title(li)) + "  \u00d7", 12, TEAL, true);
            chip.setBackground(round(0x1FC8A24A, 12));
            chip.setPadding(dp(10), dp(7), dp(10), dp(7));
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { bookingTripFilter = ""; render(); }
            });
            chipRow.addView(chip);
            b.addView(chipRow, lp(10));
        }
        final boolean staffF = staff;
        final LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        bookingListBox = listBox;
        if (staff) {
            final EditText search = field(T("search_bookings"), false);
            search.setText(bookingSearch);
            search.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            search.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
                public void onTextChanged(CharSequence s, int a, int b2, int c) {
                    bookingSearch = s.toString(); bookingLimit = 20;
                    updateGuestsVisibility();
                    fillBookingCards(listBox, staffF);
                }
                public void afterTextChanged(android.text.Editable e) { }
            });
            b.addView(search, lp(8));
            b.addView(payFilterChips(), lp(6));
            b.addView(dateFilterChips(), lp(6));
            Button scan = btn(T("scan_ticket"), NAVY);
            scan.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { scanTicketSheet(); }
            });
            b.addView(scan, lp(10));
            LinearLayout guests = guestsCard();
            if (guests != null) {
                guestsCardView = guests;
                b.addView(guests, lp(6));
                updateGuestsVisibility();
            }
        }
        b.addView(listBox);
        fillBookingCards(listBox, staff);
    }



    /** Today's and tomorrow's guests, grouped by trip, in the order they get picked up. */
    LinearLayout guestsCard() {
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        final String today = df.format(cal.getTime());
        cal.add(java.util.Calendar.DAY_OF_MONTH, 1);
        final String tomorrow = df.format(cal.getTime());

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(0xFFFFFFFF, 16));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        String[] days = {today, tomorrow};
        boolean any = false;
        for (int d = 0; d < days.length; d++) {
            final String day = days[d];
            java.util.List<Store.Booking> list = new java.util.ArrayList<Store.Booking>();
            for (Store.Booking k : store.bookings()) {
                if (k.cancelled()) continue;
                if (k.date == null || !k.date.startsWith(day)) continue;
                list.add(k);
            }
            if (list.isEmpty()) continue;
            any = true;
            java.util.Collections.sort(list, new java.util.Comparator<Store.Booking>() {
                public int compare(Store.Booking a, Store.Booking c) {
                    int x = pickupTime(a).compareTo(pickupTime(c));
                    return x != 0 ? x : a.date.compareTo(c.date);
                }
            });
            card.addView(tv(d == 0 ? T("today_bookings") : T("tomorrow_bookings"), 13, TEAL, true), lp(10));
            String lastTrip = "";
            for (Store.Booking k : list) {
                if (!k.tripId.equals(lastTrip)) {
                    lastTrip = k.tripId;
                    Store.Trip t = store.trip(k.tripId);
                    String head = (t == null ? k.tripId : t.title(li)) + "  \u00b7  " + k.date;
                    card.addView(tv(head, 12, NAVY, true), lp(8));
                }
                card.addView(guestRow(k), lp(6));
            }
        }
        // No guests today and none tomorrow: the card is not drawn at all, not left blank.
        return any ? card : null;
    }

    /** The time this guest is picked up, from the trip's pickup list; "" when the place is not listed. */
    String pickupTime(Store.Booking k) {
        if (k == null) return "";
        // The time the desk set for this booking wins: it was written for this guest, not derived
        // from a name that may have been typed by hand.
        if (k.pickupTime != null && k.pickupTime.matches("\\d{1,2}:\\d{2}")) return k.pickupTime;
        Store.Trip t = store.trip(k.tripId);
        if (t == null || k.pickup == null || k.pickup.isEmpty() || t.pickups == null) return "";
        for (String line : t.pickups.split("\n")) {
            String[] p = line.split("\\|");
            if (p.length >= 2 && p[0].trim().equalsIgnoreCase(k.pickup.trim())) return p[1].trim();
        }
        return "";
    }

    LinearLayout guestRow(final Store.Booking k) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setBackground(round(0xFFF6F1E4, 10));
        r.setPadding(dp(10), dp(8), dp(10), dp(8));
        String who = (k.name == null || k.name.isEmpty() ? k.code : k.name) + "  \u00b7  " + peopleCount(k.seats);
        r.addView(tv(who, 13, INK, true));
        String pt = pickupTime(k);
        String where = (k.pickup == null || k.pickup.isEmpty() ? "" : k.pickup) + (pt.isEmpty() ? "" : "  " + pt);
        if (!where.isEmpty()) r.addView(tv(where, 12, MUTED, false), lp(2));
        // The desk only. A pickup point that is not one of the trip's own points has no time
        // anywhere, and no amount of name matching will invent one: the desk sets it.
        boolean needsTime = adminUi() && k.pickup != null && !k.pickup.isEmpty() && pt.isEmpty()
                && !"contact".equals(k.pickupTime);
        if (needsTime) {
            TextView badge = tv(T("pickup_need_time"), 12, 0xFF9A6400, true);
            badge.setBackground(round(0xFFFBF0DA, 8));
            badge.setPadding(dp(8), dp(3), dp(8), dp(3));
            r.addView(badge, lp(6));
            Button setT = btn(T("pickup_set_time"), NAVY);
            setT.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pickupTimeDialog(k); } });
            r.addView(setT, lp(6));
        }
        r.addView(tv(T("due_lbl") + ": " + bookingPayMoney(k, k.due(), k.dueUsd()), 12, k.dueUsd() > 0 ? RED : GREENOK, false), lp(2));
        if (k.phone != null && !k.phone.isEmpty()) {
            Button wa = btn(T("call_customer"), GREENOK);
            wa.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    String digits = k.phone.replaceAll("[^0-9]", "");
                    if (digits.isEmpty()) return;
                    String msg = T("book") + ": " + k.title + " \u00b7 " + k.date;
                    try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/" + digits + "?text=" + android.net.Uri.encode(msg)))); }
                    catch (Exception e) { toast(T("call_customer")); }
                }
            });
            r.addView(wa, lp(6));
        }
        return r;
    }

    /**
     * The desk sets the pickup time for one booking, three ways and no guessing: a typed time, one
     * of the trip's own pickup points (which carries its time with it), or "we will contact the
     * guest". Nothing is matched by name automatically.
     */
    void pickupTimeDialog(final Store.Booking k) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), dp(6));
        f.addView(tv(T("pickup_set_time"), 20, NAVY, true));
        if (k.pickup != null && !k.pickup.isEmpty()) f.addView(tv(k.pickup, 13, MUTED, false), lp(6));
        final EditText time = field(T("pickup_time_manual"), false);
        f.addView(time, lp(12));
        final Dialog dlg = sheet(f);
        Button save = btn(T("save"), NAVY);
        save.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String v2 = time.getText().toString().trim();
            if (!v2.matches("\\d{1,2}:\\d{2}")) { toast(T("bad_data")); return; }
            savePickupTime(k, v2, dlg);
        } });
        f.addView(save, lp(6));
        Store.Trip t = store.trip(k.tripId);
        if (t != null && t.pickups != null && !t.pickups.trim().isEmpty()) {
            Button link = btnQuiet(T("pickup_time_link"));
            link.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                dlg.dismiss();
                pickupPointDialog(k);
            } });
            f.addView(link, lp(6));
        }
        Button contact = btnQuiet(T("pickup_time_contact"));
        contact.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            savePickupTime(k, "contact", dlg);
        } });
        f.addView(contact, lp(6));
        dlg.show();
    }


    void savePickupTime(final Store.Booking k, final String v, final Dialog dlg) {
        if (store.cloud == null) { toast(T("pickup_time_done")); dlg.dismiss(); return; }
        store.cloud.setPickupTime(k.id, v, new CloudStore.Done<Void>() {
            public void ok(Void x) { k.pickupTime = v; toast(T("pickup_time_done")); dlg.dismiss(); render(); }
            public void fail(Exception e) { showError(e); }
        });
    }


    /** The trip's own pickup points, by name, so the desk links instead of retyping. */
    void pickupPointDialog(final Store.Booking k) {
        Store.Trip t = store.trip(k.tripId);
        if (t == null || t.pickups == null) return;
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), dp(6));
        f.addView(tv(T("pickup_time_link"), 20, NAVY, true));
        final Dialog dlg = sheet(f);
        for (String line : t.pickups.split("\n")) {
            String[] p = line.split("\\|");
            final String place = p[0].trim();
            if (place.isEmpty()) continue;
            String label = place + (p.length >= 2 ? "  \u00b7  " + p[1].trim() : "");
            Button row = btnQuiet(label);
            row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                if (store.cloud == null) { dlg.dismiss(); return; }
                // 1.100: the sheet closes when the pickup is saved, not before it. A failure keeps
                // the choice on screen behind the error, so the desk taps the same row again.
                row.setEnabled(false);
                store.cloud.updatePickup(k.id, place, new CloudStore.Done<Void>() {
                    public void ok(Void x) { k.pickup = place; k.pickupTime = ""; dlg.dismiss(); toast(T("pickup_time_done")); render(); }
                    public void fail(Exception e) { row.setEnabled(true); showError(e); }
                });
            } });
            f.addView(row, lp(6));
        }
        dlg.show();
    }


    /** Changing the head count is a cancel plus a fresh booking: the seat counter and the rules stay as they are. */
    void changePeople(final Store.Booking k) {
        final int[] n = {Math.max(1, k.seats)};
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), 0);
        f.addView(tv(T("change_people"), 20, NAVY, true));
        TextView note = tv(T("change_people_note"), 13, MUTED, false);
        f.addView(note, lp(6));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final TextView val = tv("" + n[0], 20, INK, true);
        val.setGravity(Gravity.CENTER);
        Button minus = btn("\u2212", MUTED);
        minus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            n[0] = Math.max(1, n[0] - 1);
            val.setText("" + n[0]);
        } });
        Button plus = btn("+", NAVY);
        plus.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            n[0] = Math.min(12, n[0] + 1);
            val.setText("" + n[0]);
        } });
        row.addView(minus, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(val, new LinearLayout.LayoutParams(dp(60), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(plus, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        f.addView(row, lp(12));
        final Dialog dlg = sheet(f);
        // The dialog stays open while the cancel runs, so the button that was pressed can say so.
        final android.widget.Button[] go = new android.widget.Button[1];
        final Runnable[] press = new Runnable[1];
        press[0] = new Runnable() {
            public void run() {
                if (busy) return;
                busy = true;
                setBusy(go[0], true, T("busy_cancel"));
                CloudStore.Done<Void> d = new CloudStore.Done<Void>() {
                    public void ok(Void x) {
                        busy = false;
                        setBusy(go[0], false, null);
                        dlg.dismiss();
                        toast(T("cancel_done"));
                        Store.Trip t = store.trip(k.tripId);
                        if (t != null) {
                            openBooking(t);
                            bkSeats = n[0];
                            render();
                        }
                    }
                    public void fail(Exception e) {
                        busy = false;
                        setBusy(go[0], false, null);
                        showError(e, press[0]);
                    }
                };
                store.cancel(k.id, d);
            }
        };
        android.view.View actions = dialogActions(T("cancel_and_rebook"), RED, T("keep_booking"), press[0], dlg);
        if (actions instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) actions;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (g.getChildAt(i) instanceof android.widget.Button) go[0] = (android.widget.Button) g.getChildAt(i);
            }
        }
        f.addView(actions);
        dlg.show();
    }


    /** yyyy-MM-dd for today plus the given number of days, in the phone's own timezone. */
    static String dayString(int add) {
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.add(java.util.Calendar.DAY_OF_MONTH, add);
        return df.format(cal.getTime());
    }


    /** True when the booking falls on the day the date filter asks for. */
    boolean dateMatches(Store.Booking k, String f) {
        if (f == null || f.isEmpty()) return true;
        if (k.date == null || k.date.isEmpty()) return false;
        if ("today".equals(f)) return k.date.startsWith(dayString(0));
        if ("tomorrow".equals(f)) return k.date.startsWith(dayString(1));
        return true;
    }


    /** Date filter chips for the admin bookings list: all, today, tomorrow. */
    View dateFilterChips() {
        // QA: the third chip was a whole sentence ("Guests going tomorrow") inside a horizontal
        // scroll, so on a narrow screen it was clipped at the edge. A filter chip is a word, and
        // three of them share the width, so nothing can ever be cut off.
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final String[] keys = {"", "today", "tomorrow"};
        // The pay row already has an "All": this one says what it clears, the date.
        String[] labels = {T("any_date"), T("date_today"), T("date_tomorrow")};
        dateChipViews.clear();
        for (int i = 0; i < keys.length; i++) {
            final String key = keys[i];
            boolean sel = bookingDateFilter.equals(key);
            TextView c = tv(labels[i], 12, sel ? Color.WHITE : TEAL, true);
            c.setBackground(round(sel ? TEAL : 0x1FC8A24A, 12));
            c.setGravity(Gravity.CENTER);
            c.setSingleLine(true);
            c.setEllipsize(android.text.TextUtils.TruncateAt.END);
            c.setPadding(dp(8), dp(6), dp(8), dp(6));
            dateChipViews.put(key, c);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (bookingDateFilter.equals(key)) return;
                    bookingDateFilter = key; bookingLimit = 20;
                    updateGuestsVisibility();
                    for (java.util.Map.Entry<String, TextView> en : dateChipViews.entrySet())
                        styleChip(en.getValue(), bookingDateFilter.equals(en.getKey()), 0x1FC8A24A);
                    softSwap(bookingListBox, new Runnable() { public void run() { fillBookingCards(bookingListBox, true); } });
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            p.rightMargin = i < keys.length - 1 ? dp(6) : 0; p.leftMargin = 0;
            row.addView(c, p);
        }
        return row;
    }


    /** True when this booking's trip has already started, or the desk recorded a no-show. */
    static boolean pastTrip(Store.Booking k, long nowMs) {
        if (k == null) return false;
        if ("noShow".equals(k.status)) return true;
        long start = Reminder.startOf(k);
        return start > 0 && start < nowMs;
    }

    void fillBookingCards(LinearLayout b, final boolean staff) {
        b.removeAllViews();
        List<Store.Booking> scoped = store.bookings();
        if (!bookingTripFilter.isEmpty()) {
            List<Store.Booking> keep = new ArrayList<Store.Booking>();
            for (Store.Booking b2 : scoped) if (b2.tripId.equals(bookingTripFilter)) keep.add(b2);
            scoped = keep;
        }
        // A cancelled booking stays in the tourist's list while its trip is still ahead, carrying
        // its own badge: it used to vanish, which hid the refund state it may still owe an answer
        // for. A no-show always sits with the trips that are over.
        // The title and the pickup label are translated here, where the language is known: the
        // receiver that fires hours later must not have to guess which language to speak.
        if (!staff && sp.getBoolean("reminders", true))
            Reminder.sync(this, scoped, T("reminder_title"), T("pickup"));
        if (scoped.isEmpty()) {
            b.addView(emptyState(R.drawable.ic_ticket, T("no_bookings"), T("no_bookings_sub"),
                    T("explore_trips"), new Runnable() { public void run() { tab = 1; render(); } }), lp(6));
            return;
        }
        List<Store.Booking> all = new ArrayList<Store.Booking>();
        for (Store.Booking b2 : scoped) {
            if (staff && isTestBooking(b2)) continue;
            if (staff && !dateMatches(b2, bookingDateFilter)) continue;
            if (bookingMatches(b2, staff ? bookingPayFilter : "", staff ? bookingSearch : "",
                    store.localPhone(b2.id))) all.add(b2);
        }
        if (all.isEmpty()) {
            b.addView(tv(T("no_booking_match"), 15, MUTED, false), lp(20));
            return;
        }
        if (!staff) {
            // Upcoming first, soonest at the top; then the trips that are over, newest first. The
            // boundary is the trip's own start time, not today's date: a trip that began at 08:30
            // is past at 09:00 on the same day.
            final long nowMs = System.currentTimeMillis();
            java.util.Collections.sort(all, new java.util.Comparator<Store.Booking>() {
                public int compare(Store.Booking x, Store.Booking y) {
                    boolean xp = pastTrip(x, nowMs), yp = pastTrip(y, nowMs);
                    if (xp != yp) return xp ? 1 : -1;
                    long xs = Reminder.startOf(x), ys = Reminder.startOf(y);
                    if (xs != ys) return xp ? (xs > ys ? -1 : 1) : (xs < ys ? -1 : 1);
                    return y.code.compareTo(x.code);
                }
            });
        } else {
            java.util.Collections.sort(all, new java.util.Comparator<Store.Booking>() { public int compare(Store.Booking x, Store.Booking y) { if (x.ts != y.ts) return x.ts > y.ts ? -1 : 1; return y.code.compareTo(x.code); } });
        }
        final int total = all.size();
        int fIdx = -1;
        for (int fi = 0; fi < total; fi++) if (all.get(fi).id.equals(focusBooking)) { fIdx = fi; break; }
        if (fIdx >= bookingLimit) bookingLimit = fIdx + 1;
        final int shown = Math.min(total, bookingLimit);
        final LinearLayout host = b;
        final long nowForSections = System.currentTimeMillis();
        boolean upHeader = false, pastHeader = false;
        for (final Store.Booking k : all.subList(0, shown)) {
            if (!staff) {
                boolean isPast = pastTrip(k, nowForSections);
                if (!isPast && !upHeader) {
                    b.addView(sectionHead(T("sec_upcoming")), lp(10));
                    upHeader = true;
                    // 192-AR-34 / AR-35: the notifications-off banner sits under the section head,
                    // directly above the first booking, on the same 16dp edge as the cards.
                    if (!staffUi() && !Notif.canPost(this)) b.addView(notifOffLine(), lp(12));
                }
                if (isPast && !pastHeader) { b.addView(sectionHead(T("sec_past")), lp(10)); pastHeader = true; }
            }
            LinearLayout c = (LinearLayout) card(12);
            String liveTitle = k.title;
            for (Store.Trip lt : store.trips()) {
                if (!lt.id.equals(k.tripId)) continue;
                String ltTitle = lt.title(li);
                if (ltTitle != null && !ltTitle.trim().isEmpty()) liveTitle = ltTitle.trim();
                break;
            }
            // The status pill sits on the title row, so the state reads at a glance.
            LinearLayout trow = new LinearLayout(this);
            trow.setGravity(Gravity.CENTER_VERTICAL);
            TextView titleTv = tv(liveTitle, 15, INK, true);
            titleTv.setMaxLines(1);
            titleTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            trow.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            {
                // The pill states the booking's own state, in colour and in words.
                boolean live = !k.cancelled();
                // The list says what the detail says: a guest who boarded is not just "booked".
                // A scan is physical proof and a no-show is a desk entry, so Boarded wins when both
                // are recorded on the same booking (Muse, 2026-12-24).
                boolean boarded = live && k.usedAt > 0;
                boolean noShow = live && "noShow".equals(k.status);
                String pillKey = !live ? "cancelled_tag" : boarded ? "st_boarded" : noShow ? "no_show" : "st_booked";
                int pillFg = !live ? 0xFFC0392B : noShow ? 0xFF9A6400 : 0xFF157347;
                int pillBg = !live ? 0xFFFBEAE8 : noShow ? 0xFFFBF0DA : 0xFFE6F0E9;
                TextView pill = tv(T(pillKey), 12, pillFg, true);
                // 192-AR-07: the pill holds the whole word at every font scale. A fixed 24dp height cut
                // the Arabic word in half once the font grew, so the height is a floor, not a cap.
                pill.setBackground(round(pillBg, 10));
                pill.setGravity(Gravity.CENTER);
                // 192-AR-07 at 1.3: the pill takes its height from the text, never from a fixed box.
                pill.setIncludeFontPadding(true);
                pill.setSingleLine(true);
                pill.setEllipsize(null);
                pill.setMinWidth(dp(56));
                pill.setPadding(dp(10), dp(5), dp(10), dp(5));
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
                plp.leftMargin = dp(8);
                trow.addView(pill, plp);
            }
            if (rtl()) mirrorRow(trow);
            c.addView(trow);
            // The code is the second most important thing on the card, so it reads like it.
            // 193-ADM-01: the code is a reference, not a second title. Smaller, muted and spaced,
            // so the trip name keeps the weight on the card.
            TextView codeTv = tv(k.code, 16, 0xFF4A5560, true);
            codeTv.setLetterSpacing(0.05f);
            LinearLayout.LayoutParams ctlp = lp(6);
            c.addView(codeTv, ctlp);
            if (!staff && !k.cancelled()) {
                Store.Trip mt = store.trip(k.tripId);
                if (mt != null) {
                    List<Store.Departure> dps = store.departures(k.tripId);
                    boolean found = false;
                    for (Store.Departure d : dps) if (d.start != null && d.start.equals(k.date)) { found = true; break; }
                    if (!dps.isEmpty() && !found) {
                        TextView mv = tv(T("trip_moved"), 12, GOLDTX, true);
                        mv.setPadding(0, dp(6), 0, dp(2));
                        c.addView(mv);
                    } else {
                        for (Store.Departure d : dps) {
                            if (d.start == null || !d.start.equals(k.date) || !d.done) continue;
                            TextView dn = tv(T("trip_done"), 12, GREEN_TXT, true);
                            dn.setPadding(0, dp(6), 0, dp(2));
                            c.addView(dn);
                            break;
                        }
                    }
                }
            }
            if (rtl()) {
                TextView party = tv("\u2068" + friendlyName(k.name) + "\u2069  \u00b7  " + peopleCount(k.seats), 12, MUTED, false);
                party.setTextDirection(View.TEXT_DIRECTION_RTL);
                party.setGravity(Gravity.RIGHT);
                c.addView(party, lp(3));
                String when = Dates.fmt(k.date, LN[li]);
                int dot = when.lastIndexOf('\u00b7');
                String day = dot < 0 ? when : when.substring(0, dot).trim();
                String clock = dot < 0 ? "" : when.substring(dot + 1).trim();
                if (!day.isEmpty()) addArabicBookingDateLine(c, day, 3, View.TEXT_DIRECTION_RTL);
                if (!clock.isEmpty()) addArabicBookingDateLine(c, clock, 2, View.TEXT_DIRECTION_LTR);
            } else {
                c.addView(tv(friendlyName(k.name) + "  \u00b7  " + peopleCount(k.seats) + "  \u00b7  " + Dates.fmt(k.date, LN[li]),
                        12, MUTED, false), lp(3));
            }
            if (!k.pickup.isEmpty()) c.addView(tv(T("pickup") + ": " + k.pickup, 12, INK, false), lp(3));
            if (staff && (k.phone == null || k.phone.isEmpty())) {
                String local = store.localPhone(k.id);
                if (!local.isEmpty()) c.addView(tv(T("phone") + ": " + fmtPhone(local), 12, INK, false), lp(3));
            }
            if (k.ts > 0) c.addView(tv(bookedAt(k), 12, MUTED, false), lp(3));
            if (staff) c.addView(moneyBlock(k), lp(8));
            else c.addView(kvRow(L4("Booking total", "\u0418\u0442\u043e\u0433\u043e", "Totale", "\u0627\u0644\u0625\u062c\u0645\u0627\u0644\u064a"),
                    tv(bookingTotalMoney(k), 15, NAVY, true)), lp(8));
            if (staff && !k.payments.isEmpty()) {
                // ADM-19: who took the cash and when, in one line under the status.
                Store.Payment last = k.payments.get(k.payments.size() - 1);
                String when = last.ts > 0
                        ? clockTime(last.ts)
                        : "";
                c.addView(tv(String.format(java.util.Locale.US, T("collected_by"), last.by, when),
                        13, 0xFF4A5560, false), lp(2));
                // Cash taken in the marina with no signal: say so on the card until it reaches the server.
                if (store.hasPendingPay(k.id)) c.addView(tv(T("saved_will_sync"), 12, 0xFF8A6A1F, true), lp(2));
            }
            if (staff) c.addView(tv(payLabel(k)
                    + (overdue(k) ? "  \u00b7  " + T("overdue_tag") : ""), 12, payColor(k), true), lp(2));
            if (!k.payments.isEmpty()) {
                StringBuilder ph = new StringBuilder();
                for (Store.Payment p : k.payments) {
                    if (ph.length() > 0) ph.append("    ");
                    ph.append("+").append(bookingPayMoney(k, p.amount, p.amountUsd));
                }
                c.addView(tv(T("pay_history") + ":  " + ph, 12, MUTED, false), lp(2));
            }
            if (staff) c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { bookingDetailSheet(k); }
            });
            if (!staff) {
                // A16: one filled action (Show QR), then two text links. The card itself opens the
                // booking details - it used to open a new booking form, which is not what a tap on
                // your own booking means. A cancelled booking opens its details too: that is where
                // the refund state and the help row are.
                c.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { curBookingId = k.id; screen = "booking"; render(); }
                });
            }
            // 1.100: the guest cancels a confirmed booking only - the same confirmed -> cancelled
            // the rules allow. The QR is not tied to it: a used ticket still shows its code.
            if (!staff && !k.cancelled()) {
                Button qr = btn(T("show_qr"), CORAL);
                qr.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { showQr(k.code, k.title, k.date, k.seats); }
                });
                c.addView(qr, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));
                LinearLayout links = new LinearLayout(this);
                links.setGravity(Gravity.CENTER_VERTICAL);
                TextView again = textLink(T("rebook"));
                again.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { rebook(k); }
                });
                // 1.100: a booking the guest can still cancel keeps the two links side by side; once
                // the window has closed the longer sentence gets its own full-width line under the
                // row, so it is never cut and never shrunk to fit.
                boolean cancelOpen = Store.cancelAllowed(k, cancelHours());
                TextView cx = textLink(T(cancelOpen ? "cancel_book" : "cancel_link_closed"));
                cx.setTextColor(0xFFC0392B);
                cx.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { confirmCancelBooking(k, false); }
                });
                links.addView(again, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (cancelOpen) links.addView(cx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (rtl()) mirrorRow(links);
                c.addView(links, lp(6));
                if (!cancelOpen) {
                    // 1.100 (Muse): the long sentence gets its own line under the row in both font sizes
                    // - still a link at the app's one link size (15sp, gold, underlined), aligned to the
                    // start of the card - while Show QR above it keeps its place and width. The extra
                    // line is a state, not the shape of every card.
                    cx.setTextColor(0xFF8A6A1F);
                    cx.setGravity(Gravity.START);
                    c.addView(cx, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                }
                // The review belongs to this booking, not to the trip: one review per booking, and the
                // same door the bookings list opens, so there is no second way in.
                if (tripEnded(k) && !k.cancelled() && !"noShow".equals(k.status)) {
                    final Store.Review mine = store.cloud == null ? null : store.cloud.reviewFor(k.id);
                    Button rv = mine == null ? btn(T("rate_trip"), 0xFFC8A24A) : btnOutline(T("see_review"), TEAL);
                    rv.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            if (mine != null) { showMyReview(mine); return; }
                            reviewDialog(k.tripId, k.id);
                        }
                    });
                    c.addView(rv, lp(8));
                }
            }
            // Nothing left to collect means no collect button at all. A dead "Paid" bar the width of
            // the card reads as an action that does nothing; the state is already in the badge above.
            if (staff && !k.cancelled() && !k.fullyPaid()) {
                Button col = btn(T("collect_cash"), CORAL);
                col.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { collectSheet(k); }
                });
                c.addView(col, lp(8));
            }
            // B02: cancelling is a red link, centred - the same shape as Yes, cancel in A18.
            // It is not tied to the payment state: a paid booking is exactly the case the app tells
            // the guest to call the office about, so that is the one the desk needs it on most.
            // 1.100: same rule in the detail sheet - confirmed only, matching the rules.
            if (staff && "confirmed".equals(k.status)) {
                TextView cx = textLink(T("cancel_book"));
                cx.setTextColor(0xFFC0392B);
                cx.setGravity(Gravity.CENTER);
                cx.setPadding(0, dp(16), 0, 0);
                cx.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { closeDetail(); confirmCancelBooking(k, true); }
                });
                c.addView(cx, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            // Money the desk still owes: the booking is cancelled, an amount was decided, and it has
            // not been handed back. One tap records that it was, and the row stops asking.
            if (staff && k.cancelled() && k.refundAmount > 0 && !k.refunded) {
                Button back = btn(T("refund_paid_btn"), GREENOK);
                back.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (busy) return;
                        busy = true;
                        store.cloud.markRefunded(k.id, new CloudStore.Done<Void>() {
                            public void ok(Void x) { busy = false; toast(T("refund_paid_done")); render(); }
                            public void fail(Exception e) { busy = false; showError(e); }
                        });
                    }
                });
                c.addView(back, lp(8));
            }
            if (!focusBooking.isEmpty() && k.id.equals(focusBooking)) {
                GradientDrawable gd = round(0xFFFFFFFF, 14);
                gd.setStroke(dp(2), 0xFFC8A24A);
                c.setBackground(gd);
                final View fv = c;
                final LinearLayout host0 = b;
                c.post(new Runnable() { public void run() {
                    if (svRef != null) svRef.smoothScrollTo(0, fv.getTop() + host0.getTop());
                } });
            }
            b.addView(c, lp(12));
        }
        if (total > shown) {
            Button more = btn(T("show_more") + " (" + (total - shown) + ")", NAVY);
            more.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { bookingLimit += 20; fillBookingCards(host, staff); }
            });
            b.addView(more, lp(8));
        }
    }


    /** ADM-19: the cash sheet. One amount, one gold button, one way out. */
    /**
     * DS-23.2: what a new booking ends on. The code is the thing the desk has to hand over, so it
     * gets the sheet, and the payment is a separate decision the employee makes later.
     */
    void bookingDoneSheet(final Store.Booking k) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), dp(6));
        f.addView(tv(T("booking_added"), 20, NAVY, true));
        f.addView(tv(ltrBlock(k.code), 28, NAVY, true), lp(10));
        f.addView(tv(friendlyName(k.name) + "  \u00b7  " + peopleCount(k.seats), 13, 0xFF4A5560, false), lp(6));
        String when = k.date == null ? "" : Dates.fmt(k.date, LN[li]);
        f.addView(tv(tripName(k) + (when.isEmpty() ? "" : "  \u00b7  " + when), 13, 0xFF4A5560, false), lp(2));
        final Dialog dlg = sheet(f);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(6), dp(18), dp(18));
        Button view = btn(T("view_booking"), CORAL);
        view.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); bookingDetailSheet(k); }
        });
        Button done = btnQuiet(T("done_btn"));
        done.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); } });
        row.addView(done, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        f.addView(row, lp(10));
        dlg.show();
    }


    void collectSheet(final Store.Booking k) {
        // The sheet reads in the same unit as the card behind it: the USD the guest was quoted,
        // whatever the ledger stores. Converting is the ledger's job, never the screen's.
        final long remaining = usdRemaining(k);
        final String unit = "USD";
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), dp(6));
        f.addView(tv(T("collect_cash"), 20, NAVY, true));
        // DS-23.3: the sheet names the booking before it names a number. A sheet without an identity
        // is how cash lands on the wrong booking.
        f.addView(tv(friendlyName(k.name) + "  \u00b7  " + ltrBlock(k.code), 15, INK, true), lp(6));
        Store.Trip ct = store.trip(k.tripId);
        String ctWhen = k.date == null ? "" : Dates.fmt(k.date, LN[li]);
        f.addView(tv(tripName(k) + (ctWhen.isEmpty() ? "" : "  \u00b7  " + ctWhen), 13, 0xFF4A5560, false), lp(2));
        // A part-paid booking needs the paid figure too, or "Remaining" alone reads as the total.
        if (k.paidTotal() > 0) {
            f.addView(tv(T("paid_lbl") + "  " + bookingPayMoney(k, k.paidTotal(), k.paidUsd()),
                    13, 0xFF4A5560, false), lp(6));
        }
        f.addView(tv(String.format(java.util.Locale.US, T("remaining_line"), amountWithCode(remaining, unit)),
                15, NAVY, true), lp(2));

        // 56dp field, 20sp number, the unit inside the field, and Latin digits even in Arabic:
        // the desk types what the guest handed over, and the default is what is still owed.
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = round(android.graphics.Color.WHITE, 12);
        bg.setStroke(dp(1), 0xFFEDE6D6);
        box.setBackground(bg);
        box.setMinimumHeight(dp(56));
        box.setPadding(dp(16), 0, dp(16), 0);
        final EditText num = new EditText(this);
        // 197-AR-13: a field built by hand gets the same gravity as every other field.
        num.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        num.setInputType(InputType.TYPE_CLASS_NUMBER);
        num.setTextColor(INK);
        num.setTextSize(20);
        num.setTypeface(fontB());
        num.setBackground(null);
        num.setText(String.valueOf(remaining));
        num.setTextDirection(View.TEXT_DIRECTION_LTR);
        num.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        box.addView(num, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(tv(unit, 15, 0xFF4A5560, false));
        if (rtl()) mirrorRow(box);
        f.addView(box, lp(12));

        final Dialog dlg = sheet(f);
        final String opId = java.util.UUID.randomUUID().toString();
        // DS-23.1: a money button states the amount, never "Confirm". DS-23.4: it follows the field,
        // so the number on the button is always the number about to be recorded.
        final Button okBtn = btn(String.format(java.util.Locale.US, T("collect_amount_btn"), amountWithCode(remaining, unit)), CORAL);
        num.addTextChangedListener(new android.text.TextWatcher() {
            public void afterTextChanged(android.text.Editable e) {
                long v;
                try { v = Long.parseLong(e.toString().trim()); } catch (Exception x) { v = 0; }
                okBtn.setText(String.format(java.util.Locale.US, T("collect_amount_btn"), amountWithCode(Math.max(0, v), unit)));
            }
            public void beforeTextChanged(CharSequence s2, int a2, int b2, int c2) { }
            public void onTextChanged(CharSequence s2, int a2, int b2, int c2) { }
        });
        // 1.100 (Muse): the waiting line for a collect that is still on its way, under the actions.
        // 1.100 (Muse): 12sp, muted, regular, opening at the start of the sheet - the wait is not
        // money and not an action, and a centred line is the one thing this sheet never does.
        final TextView collectWait = tv("", 12, MUTED, false);
        collectWait.setVisibility(View.GONE);
        f.addView(dialogActionsOf(okBtn, new Runnable() {
            public void run() {
                if (busy) return;
                long typed;
                try { typed = Long.parseLong(num.getText().toString().trim()); }
                catch (Exception e) { toast(T("over_remaining")); return; }
                // Never more than what is still owed: a fat finger cannot record a payment that
                // was never handed over.
                if (typed <= 0 || typed > remaining) { toast(T("over_remaining")); return; }
                if (k.payments.size() >= Store.MAX_PAYMENTS) { toast(T("too_many_payments")); return; }
                // The dollars the guest handed over, kept exactly; the euro the ledger has always
                // carried is derived from them for the totals and for older app builds.
                final long typedUsd = typed;
                // The euro mirror the older builds still read, derived from the dollars the guest
                // handed over. A booking that never carried dollars keeps its own number as it is.
                final long amt = k.usdLedger() ? Math.round(typed / Store.EUR_TO_USD) : typed;
                Store.User me = store.session();
                final String by = me == null ? "" : me.name;
                busy = true;
                // 1.100: the sheet closes when the payment is recorded, not before it. A hard
                // failure leaves the amount typed and the button live, with the error on top.
                okBtn.setEnabled(false);
                if (store.cloud == null) {
                    busy = false;
                    recordCash(k, amt, typedUsd, by, opId);
                    toast(T("payment_added"));
                    dlg.dismiss();
                    render();
                    return;
                }
                collectWait.setVisibility(View.GONE);
                final Runnable collectWaiting = startWaiting(collectWait, null);
                final long takenAt = System.currentTimeMillis();
                store.cloud.collect(k.id, amt, typedUsd, by, opId, takenAt, new CloudStore.Done<Void>() {
                    public void ok(Void x) {
                        stopWaiting(collectWaiting);
                        busy = false;
                        dlg.dismiss();
                        toast(T("payment_added"));
                        render();
                    }
                    public void fail(Exception e) {
                        stopWaiting(collectWaiting);
                        collectWait.setVisibility(View.GONE);
                        busy = false;
                        okBtn.setEnabled(true);
                        // The cash is in the guide's hand whether or not the marina has signal, so a
                        // network failure keeps the payment on the phone and sends it later.
                        if (offlineError(e)) {
                            recordCash(k, amt, typedUsd, by, opId);
                            toastColor(T("saved_will_sync"), 0xFF8A6A1F);
                            dlg.dismiss();
                            render();
                            return;
                        }
                        showError(e);
                    }
                });
            }
        }, dlg), lp(10));
        f.addView(collectWait, lp(6));
        dlg.show();
    }


    /** What is still owed, in the USD every screen shows for this booking. */
    long usdRemaining(Store.Booking k) {
        return k == null ? 0 : k.dueUsd();
    }


    /** Records the cash on this phone only, with the id that will make the server write safe to replay. */
    void recordCash(Store.Booking k, long amt, long usd, String by, String opId) {
        Store.Payment pay = new Store.Payment();
        pay.amount = amt;
        pay.amountUsd = usd;
        pay.ts = System.currentTimeMillis();
        pay.by = by;
        pay.opId = opId;
        if (!k.hasOp(opId)) k.payments.add(pay);
        store.saveBooking(k);
        Store.PendingPay p = new Store.PendingPay();
        p.bookingId = k.id;
        p.amount = amt;
        p.amountUsd = usd;
        p.by = by;
        p.opId = opId;
        p.ts = pay.ts;
        store.addPendingPay(p);
    }


    /** A write that failed because there is no network, as opposed to one the server refused. */
    static boolean offlineError(Exception e) {
        if (e == null) return false;
        String n = e.getClass().getName().toLowerCase(java.util.Locale.US);
        String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase(java.util.Locale.US);
        if (n.contains("network") || n.contains("unavailable")) return true;
        return msg.contains("unavailable") || msg.contains("network") || msg.contains("offline")
                || msg.contains("timeout") || msg.contains("timed out") || msg.contains("failed to connect");
    }


    /** One form for adding and for editing a trip. Editing keeps every booking and its seats. */
    void tripForm(LinearLayout b) {
        draftOpen = true;
        final Store.Trip editing = editTripId == null || editTripId.isEmpty() ? null : store.trip(editTripId);
        final boolean isNew = editing == null;
        pendingTripPhotos = editing == null ? new ArrayList<String>() : new ArrayList<String>(editing.customPhotos);
        final String oldTitle = editing == null ? "" : editing.tEn;
        final String oldDesc = editing == null ? "" : editing.dEn;
        final String oldInc = editing == null ? "" : editing.incEn;
        final String oldEx = editing == null ? "" : editing.exEn;

        final EditText tEn = field(T("f_title_en"), false);
        tEn.setText(oldTitle);
        final EditText dEn = field(T("f_desc"), false);
        dEn.setSingleLine(false);
        dEn.setMinLines(3);
        dEn.setText(oldDesc);
        final EditText incEn = field(L4("Included in the price, one per line", "\u0412 \u0446\u0435\u043d\u0443, \u043f\u043e \u0441\u0442\u0440\u043e\u043a\u0435", "Incluso nel prezzo, una per riga", "\u062f\u0627\u062e\u0644 \u0627\u0644\u0633\u0639\u0631\u060c \u0633\u0637\u0631 \u0644\u0643\u0644 \u0628\u0646\u062f"), false);
        incEn.setSingleLine(false);
        incEn.setMinLines(3);
        if (editing != null) incEn.setText(editing.incEn);
        final EditText exEn = field(L4("Paid extra in cash, one per line", "\u0414\u043e\u043f\u043b\u0430\u0442\u0430 \u043d\u0430\u043b\u0438\u0447\u043d\u044b\u043c\u0438, \u043f\u043e \u0441\u0442\u0440\u043e\u043a\u0435", "Da pagare in contanti, una per riga", "\u0645\u062f\u0641\u0648\u0639 \u0632\u064a\u0627\u062f\u0629 \u0643\u0627\u0634\u060c \u0633\u0637\u0631 \u0644\u0643\u0644 \u0628\u0646\u062f"), false);
        exEn.setSingleLine(false);
        exEn.setMinLines(3);
        if (editing != null) exEn.setText(editing.exEn);
        final EditText price = field("40 USD", false);
        price.setInputType(InputType.TYPE_CLASS_NUMBER);
        price.setText(editing == null ? "" : String.valueOf(editing.price));
        final EditText seats = field("20", false);
        seats.setInputType(InputType.TYPE_CLASS_NUMBER);
        seats.setText(editing == null ? "12" : String.valueOf(Math.max(1, editing.seatsTotal)));
        final EditText hours = field("5 h", false);
        hours.setInputType(InputType.TYPE_CLASS_NUMBER);
        hours.setText(editing == null ? "8" : String.valueOf(Math.max(1, editing.durationMin() / 60)));
        final EditText meet = field(T("pickup_hint"), false);
        meet.setText(editing == null ? "" : editing.mEn);
        final EditText guideName = field(T("f_guide"), false);
        guideName.setText(editing == null ? "" : editing.guideName);
        final EditText guidePhone = field(T("f_guide_phone"), false);
        guidePhone.setInputType(InputType.TYPE_CLASS_PHONE);
        guidePhone.setText(editing == null ? "" : editing.guidePhone);
        final EditText planField = field(T("f_plan_hint"), false);
        planField.setSingleLine(false);
        planField.setMinLines(4);
        planField.setText(editing == null ? "" : editing.plan);
        final EditText pickups = field(T("f_pickups_hint"), false);
        pickups.setSingleLine(false);
        pickups.setMinLines(2);
        pickups.setText(editing == null ? "" : editing.pickups);
        // Where the trip actually is. Empty means unknown, and unknown shows no distance at all.
        final EditText latF = field(T("f_lat"), false);
        latF.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        latF.setText(editing == null || !editing.hasGeo() ? "" : String.valueOf(editing.lat));
        final EditText lonF = field(T("f_lon"), false);
        lonF.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        lonF.setText(editing == null || !editing.hasGeo() ? "" : String.valueOf(editing.lon));

        final String[] cat = {editing == null ? "all-excursions" : Store.catOf(editing)};
        final String[] mode = {editing == null ? "dates" : Sched.mode(editing)};
        final String[] weekdays = {editing == null ? "" : editing.weekdays};
        final String[] time = {editing == null || editing.time.isEmpty() ? "09:00" : editing.time};
        final String[] until = {editing == null ? "" : editing.repeatUntil};
        newSlots = new ArrayList<String>();
        if (editing != null && "dates".equals(mode[0])) newSlots.addAll(Sched.explicit(editing));

        b.addView(tv(isNew ? T("new_trip") : T("edit_trip"), 20, NAVY, true));
        b.addView(sectionHead(L4("Details", "\u0414\u0435\u0442\u0430\u043b\u0438", "Dettagli", "\u0627\u0644\u062a\u0641\u0627\u0635\u064a\u0644")), lp(24));
        b.addView(tv(isNew ? T("f_en_only") : T("keep_bookings"), 12, MUTED, false), lp(4));
        b.addView(tv(T("times_tz"), 12, MUTED, false), lp(4));
        b.addView(fieldLabel(T("f_title_en")), lp(10));
        b.addView(tEn, lp(4));
        b.addView(fieldLabel(T("f_desc")), lp(8));
        b.addView(dEn, lp(4));
        b.addView(fieldLabel("Included in the price, one per line"), lp(8));
        b.addView(incEn, lp(4));
        b.addView(fieldLabel("Paid extra in cash, one per line"), lp(8));
        b.addView(exEn, lp(4));
        final EditText childPrice = field("0", false);
        childPrice.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (editing != null && editing.childPrice > 0) childPrice.setText(String.valueOf(editing.childPrice));
        final EditText seasonPct = field("0", false);
        seasonPct.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (editing != null && editing.seasonPercent > 0) seasonPct.setText(String.valueOf(editing.seasonPercent));
        final EditText seasonFrom = field("yyyy-mm-dd", false);
        if (editing != null) seasonFrom.setText(editing.seasonFrom);
        final EditText seasonTo = field("yyyy-mm-dd", false);
        if (editing != null) seasonTo.setText(editing.seasonTo);
        for (EditText df : new EditText[]{seasonFrom, seasonTo}) {
            df.setFocusable(false);
            df.setClickable(true);
            df.setCompoundDrawablesWithIntrinsicBounds(0, 0, android.R.drawable.ic_menu_my_calendar, 0);
            df.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { pickDay((EditText) v); }
            });
        }
        LinearLayout priceRow = new LinearLayout(this);
        priceRow.setGravity(Gravity.TOP);
        // EDT-02: a label that wrapped to two lines pushed its input 21dp below the others.
        LinearLayout col1 = new LinearLayout(this);
        col1.setOrientation(LinearLayout.VERTICAL);
        col1.addView(singleLineLabel(T("f_price")));
        col1.addView(price, lp(4));
        LinearLayout col2 = new LinearLayout(this);
        col2.setOrientation(LinearLayout.VERTICAL);
        col2.addView(singleLineLabel(T("seats_per_dep")));
        col2.addView(seats, lp(4));
        LinearLayout col3 = new LinearLayout(this);
        col3.setOrientation(LinearLayout.VERTICAL);
        col3.addView(singleLineLabel(T("trip_len")));
        col3.addView(hours, lp(4));
        LinearLayout.LayoutParams cp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp1.rightMargin = dp(8);
        LinearLayout.LayoutParams cp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp2.rightMargin = dp(8);
        LinearLayout.LayoutParams cp3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        priceRow.addView(col1, cp1);
        priceRow.addView(col2, cp2);
        priceRow.addView(col3, cp3);
        b.addView(sectionHead(L4("Price and schedule", "\u0426\u0435\u043d\u0430 \u0438 \u0440\u0430\u0441\u043f\u0438\u0441\u0430\u043d\u0438\u0435", "Prezzo e orari", "\u0627\u0644\u0633\u0639\u0631 \u0648\u0627\u0644\u0645\u0648\u0627\u0639\u064a\u062f")), lp(24));
        b.addView(priceRow, lp(8));
        b.addView(fieldLabel(T("child_price")), lp(8));
        b.addView(childPrice, lp(4));
        b.addView(fieldLabel(T("season_pct")), lp(8));
        b.addView(seasonPct, lp(4));
        LinearLayout seasonRow = new LinearLayout(this);
        seasonRow.setGravity(Gravity.TOP);
        LinearLayout sc1 = new LinearLayout(this);
        sc1.setOrientation(LinearLayout.VERTICAL);
        sc1.addView(singleLineLabel(T("season_from")));
        sc1.addView(seasonFrom, lp(4));
        LinearLayout sc2 = new LinearLayout(this);
        sc2.setOrientation(LinearLayout.VERTICAL);
        sc2.addView(singleLineLabel(T("season_to")));
        sc2.addView(seasonTo, lp(4));
        LinearLayout.LayoutParams sl1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sl1.rightMargin = dp(8);
        LinearLayout.LayoutParams sl2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        seasonRow.addView(sc1, sl1);
        seasonRow.addView(sc2, sl2);
        b.addView(seasonRow, lp(8));
        TextView clearSeason = textLink(T("clear"));
        clearSeason.setPadding(0, dp(6), 0, 0);
        clearSeason.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { seasonFrom.setText(""); seasonTo.setText(""); }
        });
        b.addView(clearSeason, lp(2));
        b.addView(fieldLabel(T("pickup")), lp(10));
        b.addView(meet, lp(4));
        b.addView(fieldLabel(T("f_guide")), lp(10));
        b.addView(guideName, lp(4));
        b.addView(fieldLabel(T("f_guide_phone")), lp(8));
        b.addView(guidePhone, lp(4));
        b.addView(fieldLabel(T("f_pickups")), lp(10));
        b.addView(pickups, lp(4));

        b.addView(fieldLabel(T("f_cat")), lp(10));
        final LinearLayout catBox = new LinearLayout(this);
        catBox.setOrientation(LinearLayout.VERTICAL);
        b.addView(catBox, lp(4));
        final Runnable[] catPaint = new Runnable[1];
        catPaint[0] = new Runnable() {
            public void run() {
                catBox.removeAllViews();
                LinearLayout line = null;
                for (int i = 0; i < Store.CATS.length; i++) {
                    if (i % 2 == 0) {
                        line = new LinearLayout(BookingScreens.this);
                        line.setOrientation(LinearLayout.HORIZONTAL);
                        catBox.addView(line);
                    }
                    final String c = Store.CATS[i];
                    boolean sel = cat[0].equals(c);
                    TextView chip = tv(T(Store.catKey(c)), 12, sel ? Color.WHITE : TEAL, true);
                    chip.setBackground(round(sel ? TEAL : 0xFFEFE8D8, 18));
                    chip.setPadding(dp(14), dp(7), dp(14), dp(7));
                    chip.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { cat[0] = c; catPaint[0].run(); }
                    });
                    LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    m.leftMargin = dp(4); m.rightMargin = dp(4); m.topMargin = dp(4);
                    line.addView(chip, m);
                }
            }
        };
        catPaint[0].run();

        b.addView(tv(T("sched"), 15, INK, true), lp(16));
        b.addView(fieldLabel(T("edit_sched_hint")), lp(4));
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout schedBox = new LinearLayout(this);
        schedBox.setOrientation(LinearLayout.VERTICAL);
        b.addView(seg, lp(8));
        b.addView(schedBox, lp(4));
        paintSchedule(seg, schedBox, mode, weekdays, time, until, newSlots, seats);

        b.addView(fieldLabel(T("f_plan")), lp(12));
        b.addView(tv(T("f_plan_hint"), 12, MUTED, false), lp(2));
        b.addView(planField, lp(4));

        b.addView(tv(T("amen"), 15, INK, true), lp(16));
        final List<android.widget.CheckBox> boxes = new ArrayList<android.widget.CheckBox>();
        for (String k : AMEN) {
            android.widget.CheckBox cb = new android.widget.CheckBox(this);
            cb.setText(T("am_" + k));
            cb.setTextColor(INK);
            cb.setTag(k);
            cb.setChecked(editing != null && ("," + editing.am + ",").contains("," + k + ","));
            boxes.add(cb);
            b.addView(cb, lp(0));
        }

        final TextView tripPhotoCount = tv(pendingTripPhotos.size() + "/3", 12, MUTED, false);
        photoCount = tripPhotoCount;
        Button pickPhotos = btn(T("trip_photos"), NAVY);
        pickPhotos.setOnClickListener(v -> {
            if (pendingTripPhotos.size() >= 3) { toast(T("photo_max")); return; }
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            startActivityForResult(pick, 42);
        });
        b.addView(pickPhotos, lp(14));
        b.addView(tripPhotoCount, lp(4));

        final Button save = btn(isNew ? T("save") : T("save_changes"), TEAL);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                // The message names the field that is missing, not a list of four the code never checked.
                final String titleIn = tEn.getText().toString().trim();
                final String priceIn = price.getText().toString().trim();
                if (titleIn.isEmpty()) { toast(T("fill_name")); tEn.requestFocus(); return; }
                if (priceIn.isEmpty()) { toast(T("fill_price")); price.requestFocus(); return; }
                final long priceVal;
                try { priceVal = Long.parseLong(priceIn); }
                catch (Exception e) { toast(T("price_bad")); price.requestFocus(); return; }
                if (priceVal <= 0) { toast(T("price_bad")); price.requestFocus(); return; }
                final String childIn = childPrice.getText().toString().trim();
                long childVal = 0;
                if (!childIn.isEmpty()) {
                    try { childVal = Long.parseLong(childIn); }
                    catch (Exception e) { toast(T("child_price_bad")); childPrice.requestFocus(); return; }
                    if (childVal < 0) { toast(T("child_price_bad")); childPrice.requestFocus(); return; }
                }
                final String seasonIn = seasonPct.getText().toString().trim();
                int seasonVal = 0;
                if (!seasonIn.isEmpty()) {
                    try { seasonVal = Integer.parseInt(seasonIn); }
                    catch (Exception e) { toast(T("season_pct_bad")); seasonPct.requestFocus(); return; }
                    if (seasonVal < 0 || seasonVal > 60) { toast(T("season_pct_bad")); seasonPct.requestFocus(); return; }
                }
                final String seatsIn = seats.getText().toString().trim();
                final int seatsVal;
                try { seatsVal = Integer.parseInt(seatsIn); }
                catch (Exception e) { toast(T("seats_bad")); seats.requestFocus(); return; }
                if (seatsVal < 1) { toast(T("seats_bad")); seats.requestFocus(); return; }
                final String latIn = latF.getText().toString().trim();
                final String lonIn = lonF.getText().toString().trim();
                double latVal = Double.NaN, lonVal = Double.NaN;
                if (!latIn.isEmpty() || !lonIn.isEmpty()) {
                    try { latVal = Double.parseDouble(latIn); lonVal = Double.parseDouble(lonIn); }
                    catch (Exception e) { toast(T("coord_bad")); latF.requestFocus(); return; }
                    if (latVal < -90 || latVal > 90 || lonVal < -180 || lonVal > 180) {
                        toast(T("coord_bad")); latF.requestFocus(); return;
                    }
                }
                final String hoursIn = hours.getText().toString().trim();
                final int hoursVal;
                try { hoursVal = Integer.parseInt(hoursIn); }
                catch (Exception e) { toast(T("hours_bad")); hours.requestFocus(); return; }
                if (hoursVal < 1) { toast(T("hours_bad")); hours.requestFocus(); return; }
                final Store.Trip t = isNew ? new Store.Trip() : editing;
                t.tEn = tEn.getText().toString().trim();
                t.dEn = dEn.getText().toString().trim();
                t.incEn = incEn.getText().toString().trim();
                t.exEn = exEn.getText().toString().trim();
                t.price = priceVal;
                // The field is labelled in USD, so the number typed is the price in USD: writing it
                // to priceUSD too is what stops the legacy 10% conversion from touching a new trip.
                t.priceUsd = priceVal;
                t.childPrice = childVal;
                t.seasonPercent = seasonVal;
                t.seasonFrom = seasonFrom.getText().toString().trim();
                t.seasonTo = seasonTo.getText().toString().trim();
                if (!t.seasonFrom.isEmpty() && !t.seasonTo.isEmpty()
                        && t.seasonFrom.compareTo(t.seasonTo) > 0) {
                    toast(T("season_range_bad"));
                    return;
                }
                t.seatsTotal = seatsVal;
                t.durMin = hoursVal * 60;
                t.mEn = meet.getText().toString().trim();
                t.guideName = guideName.getText().toString().trim();
                t.guidePhone = guidePhone.getText().toString().trim();
                t.pickups = pickups.getText().toString().trim();
                t.plan = planField.getText().toString().trim();
                t.lat = latVal;
                t.lon = lonVal;
                t.cat = cat[0];
                t.mode = mode[0];
                t.weekdays = weekdays[0];
                t.time = time[0];
                t.repeatUntil = until[0];
                if ("dates".equals(mode[0])) {
                    StringBuilder sl = new StringBuilder();
                    for (String x : newSlots) { if (sl.length() > 0) sl.append("|"); sl.append(x); }
                    t.slots = sl.toString();
                } else {
                    t.slots = "";
                }
                t.date = "dates".equals(mode[0]) ? Sched.next(Sched.explicit(t)) : Sched.next(t.upcomingStarts());
                StringBuilder am = new StringBuilder();
                for (android.widget.CheckBox cb : boxes) if (cb.isChecked()) {
                    if (am.length() > 0) am.append(",");
                    am.append((String) cb.getTag());
                }
                t.am = am.toString();
                if (t.price <= 0 || t.seatsTotal < 1) { toast(T("fill_trip")); return; }
                if ("dates".equals(mode[0]) && newSlots.isEmpty()) { toast(T("trip_required")); return; }
                if (pendingTripPhotos.isEmpty()) { toast(T("trip_required")); return; }
                t.customPhotos = new ArrayList<String>(pendingTripPhotos);
                t.img = "";
                t.gallery = "";
                t.endsAt = "";
                if (isNew) t.companyId = store.session() == null ? "" : store.session().uid;
                final boolean textChanged = isNew || !t.tEn.equals(oldTitle) || !t.dEn.equals(oldDesc)
                        || !t.incEn.equals(oldInc) || !t.exEn.equals(oldEx);
                if (busy) return;
                busy = true;
                save.setEnabled(false);
                final CloudStore.Done<Void> after = new CloudStore.Done<Void>() {
                    public void ok(Void n) {
                        busy = false; draftOpen = false; editTripId = ""; tab = 1; screen = "home";
                        // The trip form says the trip was saved, not a bare "Saved".
                        toast(T("trip_saved")); render();
                    }
                    public void fail(Exception e) { busy = false; save.setEnabled(true); showError(e); }
                };
                // No translation on the phone any more: the trip is saved exactly as the admin wrote
                // it, in one language, until the server side translation lands.
                // TODO(trip-translation): save through the worker /translate once its Firestore field
                // `lang` is allowed by the deployed rules.
                store.saveTrip(t, isNew, after);
            }
        });
        // The save lives in the sticky bar under the form, not at the end of a long scroll.
        tripSaveAction = new Runnable() { public void run() { save.performClick(); } };
        // A trip is never deleted from the app: Hide covers it, and a real trip has bookings and a past.
    }


    /** EDT-04: the day is picked from a calendar and stored as the yyyy-MM-dd the app reads. */
    void pickDay(final EditText target) {
        java.util.Date cur = Dates.parse(target.getText().toString().trim().isEmpty()
                ? "2026-01-01" : target.getText().toString().trim());
        java.util.Calendar c = java.util.Calendar.getInstance();
        if (cur != null) c.setTime(cur);
        new android.app.DatePickerDialog(locCtx(), new android.app.DatePickerDialog.OnDateSetListener() {
            public void onDateSet(android.widget.DatePicker dp, int y, int m, int d) {
                target.setText(String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, d));
            }
        }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH),
                c.get(java.util.Calendar.DAY_OF_MONTH)).show();
    }


    /** Rebuilds the schedule controls for the selected mode: specific dates, daily or weekdays. */
    void paintSchedule(LinearLayout seg, LinearLayout box, final String[] mode, final String[] weekdays,
                       final String[] time, final String[] until, final List<String> slots,
                       final EditText seatsField) {
        seg.removeAllViews();
        String[] values = {"dates", "daily", "weekly"};
        String[] keys = {"mode_dates", "mode_daily", "mode_weekly"};
        for (int i = 0; i < 3; i++) {
            final String value = values[i];
            boolean on = mode[0].equals(value);
            TextView chip = tv(T(keys[i]), 12, on ? Color.WHITE : MUTED, true);
            chip.setGravity(Gravity.CENTER);
            chip.setBackground(round(on ? TEAL : 0xFFEFE8D8, 12));
            chip.setPadding(dp(4), dp(9), dp(4), dp(9));
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    mode[0] = value;
                    paintSchedule(seg, box, mode, weekdays, time, until, slots, seatsField);
                }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            cp.rightMargin = dp(3);
            cp.leftMargin = dp(3);
            seg.addView(chip, cp);
        }
        box.removeAllViews();
        if ("weekly".equals(mode[0])) {
            LinearLayout wd = new LinearLayout(this);
            for (int iso = 1; iso <= 7; iso++) {
                final int day = iso;
                boolean on = Sched.weekdaySelected(weekdays[0], iso);
                TextView chip = tv(WD[li][iso % 7], 12, on ? NAVY : MUTED, true);
                chip.setGravity(Gravity.CENTER);
                chip.setBackground(round(on ? 0x33C8A24A : 0xFFEFE8D8, 11));
                chip.setPadding(dp(2), dp(8), dp(2), dp(8));
                chip.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        weekdays[0] = toggleWeekday(weekdays[0], day);
                        paintSchedule(seg, box, mode, weekdays, time, until, slots, seatsField);
                    }
                });
                LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                wp.rightMargin = dp(2);
                wp.leftMargin = dp(2);
                wd.addView(chip, wp);
            }
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wlp.topMargin = dp(10);
            box.addView(wd, wlp);
        }
        box.addView(schedRow(T("dep_time"), Dates.time(time[0], LN[li]), new Runnable() {
            public void run() {
                openTimePicker(new CloudStore.Done<String>() {
                    public void ok(String v) {
                        time[0] = v;
                        paintSchedule(seg, box, mode, weekdays, time, until, slots, seatsField);
                    }
                    public void fail(Exception e) { }
                });
            }
        }), lp(8));
        if (!"dates".equals(mode[0])) {
            box.addView(schedRow(T("repeat_until"),
                    until[0] == null || until[0].isEmpty() ? T("no_end") : Dates.day(until[0], LN[li]),
                    new Runnable() {
                        public void run() {
                            openPicker("until", null, new CloudStore.Done<String>() {
                                public void ok(String v) {
                                    until[0] = v == null ? "" : (v.length() >= 10 ? v.substring(0, 10) : v);
                                    paintSchedule(seg, box, mode, weekdays, time, until, slots, seatsField);
                                }
                                public void fail(Exception e) { }
                            });
                        }
                    }), lp(4));
        }
        if ("dates".equals(mode[0])) {
            Button addSlot = btn(T("add_date"), NAVY);
            addSlot.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    openPicker("publish", null, new CloudStore.Done<String>() {
                        public void ok(String picked) {
                            if (!newSlots.contains(picked)) newSlots.add(picked);
                            java.util.Collections.sort(newSlots);
                            paintSchedule(seg, box, mode, weekdays, time, until, slots, seatsField);
                        }
                        public void fail(Exception e) { }
                    });
                }
            });
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = dp(10);
            box.addView(addSlot, alp);
            for (final String s : new ArrayList<String>(slots)) {
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.addView(tv(Dates.fmt(s, LN[li]), 12, INK, false),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView rm = tv("\u00d7", 15, RED, true);
                rm.setPadding(dp(10), 0, dp(10), 0);
                rm.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        newSlots.remove(s);
                        paintSchedule(seg, box, mode, weekdays, time, until, slots, seatsField);
                    }
                });
                row.addView(rm);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.topMargin = dp(6);
                box.addView(row, rp);
            }
        }
        Store.Trip draft = draft(mode[0], weekdays[0], time[0], until[0], slots);
        int total = 1;
        try { total = Math.max(1, Integer.parseInt(seatsField.getText().toString().trim())); } catch (Exception e) { android.util.Log.w("JSTripForm", "seat count is not a number, using 1", e); }
        List<String> starts = Sched.starts(draft, java.util.Calendar.getInstance(), Sched.HORIZON_DAYS);
        box.addView(tv(T("upcoming_dep"), 13, INK, true), lp(16));
        box.addView(tv(T("upcoming_note"), 12, MUTED, false), lp(2));
        int shown = 0;
        for (String s : starts) {
            if (shown++ >= 4) break;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(tv(Dates.fmt(s, LN[li]), 12, INK, false),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tv(total + " " + T("seats_left"), 12, GREEN_TXT, true));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.topMargin = dp(6);
            box.addView(row, rp);
        }
        if (starts.isEmpty()) box.addView(tv(T("no_departures"), 12, MUTED, false), lp(6));
        else box.addView(tv(T("keep_dates"), 12, MUTED, false), lp(8));
    }


    /** Custom time sheet: hours, then quarter hours. No system dialog. */
    void openTimePicker(final CloudStore.Done<String> cb) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(6), dp(20), dp(0));
        f.addView(tv(T("set_time"), 20, NAVY, true));
        final String[] sel = {"09:00"};
        final TextView chosen = tv(Dates.time("09:00", LN[li]), 15, TEAL, true);
        f.addView(chosen, lp(4));
        final TextView[] hourChips = new TextView[24];
        final TextView[] minChips = new TextView[4];
        final String[] mins = {"00", "15", "30", "45"};
        final Runnable[] paint = new Runnable[1];
        paint[0] = new Runnable() {
            public void run() {
                String hh = sel[0].substring(0, 2), mm = sel[0].substring(3);
                for (int i = 0; i < 24; i++) {
                    boolean on = hh.equals(String.format(java.util.Locale.US, "%02d", i));
                    hourChips[i].setTextColor(on ? Color.WHITE : NAVY);
                    hourChips[i].setBackground(round(on ? TEAL : 0xFFEFE8D8, 10));
                }
                for (int i = 0; i < 4; i++) {
                    boolean on = mm.equals(mins[i]);
                    minChips[i].setTextColor(on ? Color.WHITE : NAVY);
                    minChips[i].setBackground(round(on ? TEAL : 0xFFEFE8D8, 10));
                }
                chosen.setText(Dates.time(sel[0], LN[li]));
            }
        };
        for (int h = 0; h < 24; h += 6) {
            LinearLayout row = new LinearLayout(this);
            for (int k = 0; k < 6; k++) {
                final int hh = h + k;
                final TextView chip = tv(String.format(java.util.Locale.US, "%02d", hh), 13, NAVY, true);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(2), dp(10), dp(2), dp(10));
                hourChips[hh] = chip;
                chip.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        sel[0] = String.format(java.util.Locale.US, "%02d", hh) + ":" + sel[0].substring(3);
                        paint[0].run();
                    }
                });
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                cp.rightMargin = dp(3);
                cp.leftMargin = dp(3);
                row.addView(chip, cp);
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.topMargin = dp(6);
            f.addView(row, rp);
        }
        LinearLayout mrow = new LinearLayout(this);
        for (int i = 0; i < 4; i++) {
            final String mm = mins[i];
            final TextView chip = tv(mm, 13, NAVY, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(2), dp(10), dp(2), dp(10));
            minChips[i] = chip;
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    sel[0] = sel[0].substring(0, 3) + mm;
                    paint[0].run();
                }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            cp.rightMargin = dp(3);
            cp.leftMargin = dp(3);
            mrow.addView(chip, cp);
        }
        LinearLayout.LayoutParams mrp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mrp.topMargin = dp(10);
        f.addView(mrow, mrp);
        ScrollView sc = new ScrollView(this);
        sc.addView(f);
        final Dialog dlg = sheet(sc);
        f.addView(dialogActions(T("save"), TEAL, new Runnable() {
            public void run() { dlg.dismiss(); cb.ok(sel[0]); }
        }, dlg));
        paint[0].run();
        dlg.show();
    }
            }
