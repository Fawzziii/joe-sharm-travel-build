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
 * Sign in, sign up, password reset, the Google button, the verification screens and the first-run tour.
 */
abstract class AuthScreens extends UiHelpers {
    abstract void profileScreen(LinearLayout b);

    abstract void reviewsAdmin(LinearLayout b);

    abstract void settingsScreen(LinearLayout b);

    abstract void bookingsList(LinearLayout b);

    abstract void homeSearch(LinearLayout b);

    abstract void render();

    /** The one bar every inner screen wears: 56dp, back arrow and a 20sp title. No navy, no logo. */
    View header() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setBackgroundColor(SAND);
        h.setPadding(dp(10), dp(6), dp(12), dp(6));
        h.setMinimumHeight(dp(56));
        TextView back = tv(rtl() ? "\u2192" : "\u2190", 24, NAVY, false);
        back.setGravity(Gravity.CENTER);
        // The arrow sits 16dp from the reading edge in both directions.
        if (rtl()) h.setPadding(dp(12), dp(6), dp(6), dp(6));
        else h.setPadding(dp(6), dp(6), dp(12), dp(6));
        back.setContentDescription(T("back"));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { barBack(); }
        });
        TextView title = tv(barTitle(), "booking".equals(screen) ? 24 : 20, NAVY, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(12);
        // DS-14: the arrow sits on the side reading starts from and points that way, so in Arabic it
        // is on the right and points right. The order is fixed here rather than left to the layout
        // direction, which had put it on the far left pointing right - it read as "next".
        if (rtl()) {
            title.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            // Badge at the far left, the title, then the arrow on the right edge.
            if ("booking".equals(screen)) {
                View bp = bookingStatusPill();
                if (bp != null) h.addView(bp);
            }
            h.addView(title, tp);
            h.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        } else {
            h.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
            h.addView(title, tp);
        }
        if ("manage".equals(screen)) {
            TextView add = tv("+", 24, NAVY, true);
            add.setGravity(Gravity.CENTER);
            add.setContentDescription(T("new_trip"));
            add.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { draftOpen = true; editTripId = ""; screen = "publish"; render(); }
            });
            h.addView(add, new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
        if (!rtl() && "booking".equals(screen)) {
            View bp = bookingStatusPill();
            if (bp != null) h.addView(bp);
        }
        h.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        return h;
    }

    /** The status pill the booking details screen carries in its app bar. */
    View bookingStatusPill() {
        Store.Booking bk = null;
        for (Store.Booking b2 : store.bookings()) if (curBookingId.equals(b2.id)) { bk = b2; break; }
        if (bk == null) return null;
        boolean live = !bk.cancelled();
        TextView pill = tv(live ? T("st_booked") : T("cancelled_tag"), 12,
                live ? 0xFF157347 : 0xFFC0392B, true);
        pill.setBackground(round(live ? 0xFFE6F0E9 : 0xFFFBEAE8, 10));
        pill.setGravity(Gravity.CENTER);
        // 192-AR-07: the whole word, never clipped, at every font scale.
        pill.setIncludeFontPadding(true);
        pill.setSingleLine(true);
        pill.setEllipsize(null);
        pill.setMinWidth(dp(56));
        pill.setPadding(dp(10), dp(5), dp(10), dp(5));
        return pill;
    }


    /** What the bar says: the screen's own name, in the reader's language. */
    String barTitle() {
        if ("prices".equals(screen)) return L4("Prices", "\u0426\u0435\u043d\u044b", "Prezzi", "\u0627\u0644\u0623\u0633\u0639\u0627\u0631");
        if ("booking".equals(screen)) return L4("Your booking", "\u0412\u0430\u0448\u0430 \u0431\u0440\u043e\u043d\u044c", "La tua prenotazione", "\u062d\u062c\u0632\u0643");
        // EDT-05: the bar, the form and the button used to say three different things.
        if ("publish".equals(screen)) return editTripId == null || editTripId.isEmpty() ? T("new_trip") : T("edit_trip");
        if ("users".equals(screen)) return L4("Users", "\u041f\u043e\u043b\u044c\u0437\u043e\u0432\u0430\u0442\u0435\u043b\u0438", "Utenti", "\u0627\u0644\u0645\u0633\u062a\u062e\u062f\u0645\u0648\u0646");
        if ("articles".equals(screen)) return L4("Articles", "\u0421\u0442\u0430\u0442\u044c\u0438", "Articoli", "\u0627\u0644\u0645\u0642\u0627\u0644\u0627\u062a");
        if ("article".equals(screen)) return L4("Article", "\u0421\u0442\u0430\u0442\u044c\u044f", "Articolo", "\u0627\u0644\u0645\u0642\u0627\u0644");
        if ("faq".equals(screen)) return L4("FAQ", "\u0412\u043e\u043f\u0440\u043e\u0441\u044b", "Domande frequenti", "\u0627\u0644\u0623\u0633\u0626\u0644\u0629 \u0627\u0644\u0634\u0627\u0626\u0639\u0629");
        if ("privacy".equals(screen)) return L4("Privacy", "\u041a\u043e\u043d\u0444\u0438\u0434\u0435\u043d\u0446\u0438\u0430\u043b\u044c\u043d\u043e\u0441\u0442\u044c", "Privacy", "\u0627\u0644\u062e\u0635\u0648\u0635\u064a\u0629");
        if ("terms".equals(screen)) return L4("Terms", "\u0423\u0441\u043b\u043e\u0432\u0438\u044f", "Termini", "\u0627\u0644\u0634\u0631\u0648\u0637");
        if ("compare".equals(screen)) return L4("Compare", "\u0421\u0440\u0430\u0432\u043d\u0435\u043d\u0438\u0435", "Confronta", "\u0627\u0644\u0645\u0642\u0627\u0631\u0646\u0629");
        if ("allrev".equals(screen)) return L4("All reviews", "\u0412\u0441\u0435 \u043e\u0442\u0437\u044b\u0432\u044b", "Tutte le recensioni", "\u0643\u0644 \u0627\u0644\u062a\u0642\u064a\u064a\u0645\u0627\u062a");
        if ("support".equals(screen)) return L4("Support", "\u041f\u043e\u0434\u0434\u0435\u0440\u0436\u043a\u0430", "Supporto", "\u0627\u0644\u062f\u0639\u0645");
        if ("reviews".equals(screen)) return T("reviews");
        if ("manifest".equals(screen)) return T("manifest");
        if ("scanlog".equals(screen)) return T("scan_log");
        if ("roles".equals(screen)) return T("roles");
        if ("settings".equals(screen)) return T("settings");
        if ("notifs".equals(screen)) return T("notifs");
        if ("walkin".equals(screen)) return T("add_booking");
        return "";
    }

    /** Back from the bar goes to the screen that opened it, not always to Home. */
    void barBack() {
        if ("article".equals(screen)) { go("articles"); return; }
        // From the sign-up form the terms came out of auth, so back returns there, not to Account.
        if ("privacy".equals(screen) || "terms".equals(screen)) { go(store.session() == null ? "login" : "account"); return; }
        if ("booking".equals(screen)) { tab = 1; go("home"); return; }
        if ("allrev".equals(screen)) { go("trip"); return; }
        if ("reviews".equals(screen)) { go("home"); return; }
        if ("prices".equals(screen)) { go("home"); return; }
        go("home");
    }


    // ---------- login ----------

    void loginScreen(LinearLayout b) {
        b.setPadding(0, 0, 0, 0);
        // The phone step only exists for a signed-in account that has no number on file. Signed out
        // it can never be saved, so the login screen always starts at the welcome step instead.
        if ("phone".equals(authMode) && (store.cloud == null || !store.cloud.signedIn())) authMode = "welcome";
        GradientDrawable bgd = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFF7F2E8, 0xFFF7F2E8, 0xFFF7F2E8});
        b.setBackground(bgd);
        boolean welcome = "welcome".equals(authMode);
        b.setGravity(welcome ? Gravity.BOTTOM : Gravity.TOP);
        b.setMinimumHeight(getResources().getDisplayMetrics().heightPixels - dp(64));
        // A14-01: the gate the booking form opens always has a visible way back to that form.
        final boolean gate = bkReturnAfterAuth && !welcome;
        if (gate) {
            LinearLayout nav = new LinearLayout(this);
            nav.setGravity(Gravity.CENTER_VERTICAL);
            nav.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
            nav.setPadding(rtl() ? 0 : dp(16), 0, rtl() ? dp(16) : 0, 0);
            TextView back = tv(rtl() ? "\u2192" : "\u2190", 24, NAVY, false);
            back.setGravity(Gravity.CENTER);
            back.setContentDescription(T("back"));
            back.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { backToBooking(); }
            });
            nav.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = dp(8);
            b.addView(nav, nlp);
        }
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        top.setPadding(dp(24), dp(welcome ? 10 : 8), dp(24), dp(4));
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(glass(0xFFFFFFFF, dp(20), 0xFFEDE6D6));
        badge.setElevation(dp(2));
        ImageView lg = new ImageView(this);
        lg.setImageResource(R.drawable.js_logo);
        lg.setAdjustViewBounds(true);
        badge.addView(lg, new FrameLayout.LayoutParams(dp(welcome ? 56 : 44), dp(welcome ? 56 : 31), Gravity.CENTER));
        badge.setPadding(dp(20), dp(8), dp(20), dp(8));
        top.addView(badge, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView ttl = tv("Joe Sharm Travel", welcome ? 30 : 22, NAVY, true);
        ttl.setGravity(Gravity.CENTER);
        top.addView(ttl, lp(welcome ? 10 : 10));
        TextView sub = tv("forgot".equals(authMode) ? L4("Reset your password", "\u0421\u0431\u0440\u043e\u0441 \u043f\u0430\u0440\u043e\u043b\u044f", "Reimposta la password", "\u0625\u0639\u0627\u062f\u0629 \u062a\u0639\u064a\u064a\u0646 \u0643\u0644\u0645\u0629 \u0627\u0644\u0645\u0631\u0648\u0631") : welcome ? L4("All kinds of trips, booked in a tap", "\u0412\u0441\u0435 \u0432\u0438\u0434\u044b \u043f\u043e\u0435\u0437\u0434\u043e\u043a \u0432 \u043e\u0434\u043d\u043e \u043a\u0430\u0441\u0430\u043d\u0438\u0435", "Ogni tipo di gita, prenotata con un tocco", "\u0643\u0644 \u0623\u0646\u0648\u0627\u0639 \u0627\u0644\u0631\u062d\u0644\u0627\u062a \u0628\u0644\u0645\u0633\u0629 \u0648\u0627\u062d\u062f\u0629") : T("signup".equals(authMode) ? "auth_create" : "auth_back"), 15, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        if (!"signup".equals(authMode)) top.addView(sub, lp(welcome ? 6 : 2));
        // A14-03: a tourist who came from a booking is told what the sign-in is for.
        if (gate) {
            TextView ctx = tv(bookingContextLine(), 13, 0xFF4A5560, false);
            ctx.setGravity(Gravity.CENTER);
            ctx.setMaxLines(2);
            top.addView(ctx, lp(8));
        }
        // A14-09: the block is centred in the height it is given, not pinned under the title.
        final View topGap = new View(this);
        if (!welcome) b.addView(topGap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
        b.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // A1-03: the boat illustration was cut by the gold band and read as a glitch, so the
        // welcome screen carries the logo and the sheet only.

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(22), dp(welcome ? 8 : 12), dp(22), dp(6));
        GradientDrawable sg = glass(0x00000000, dp(30), 0x00000000);
        sg.setCornerRadii(new float[]{dp(30), dp(30), dp(30), dp(30), 0, 0, 0, 0});
        sheet.setBackground(sg);
        if (welcome) buildWelcome(sheet); else if ("forgot".equals(authMode)) buildForgot(sheet); else if ("phone".equals(authMode)) buildPhoneSheet(sheet); else buildAuthSheet(sheet, "signup".equals(authMode));
        if ("forgot".equals(authMode)) {
            final View gap = new View(this);
            b.addView(gap, 1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            b.addView(sheet, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            b.post(() -> {
                int free = b.getMinimumHeight() - top.getHeight() - sheet.getHeight() - dp(40);
                ViewGroup.LayoutParams gp = gap.getLayoutParams();
                gp.height = Math.max(0, free);
                gap.setLayoutParams(gp);
            });
            return;
        }
        b.addView(sheet, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!welcome) b.post(new Runnable() {
            public void run() {
                int free = b.getMinimumHeight() - top.getHeight() - sheet.getHeight() - dp(gate ? 56 : 20);
                ViewGroup.LayoutParams gp = topGap.getLayoutParams();
                gp.height = Math.max(0, free / 2);
                topGap.setLayoutParams(gp);
            }
        });
    }


    /**
     * One place for the sign-in and sign-up press. Every field is read through textOf, so a missing or
     * rebuilt form stops the press instead of throwing; a second press while busy does nothing.
     */
    /** Shows one line of red text under a field; an empty message hides it again. */
    void fieldError(android.widget.TextView v, String msg) {
        if (v == null) return;
        if (msg == null || msg.isEmpty()) { v.setVisibility(View.GONE); return; }
        v.setText(msg);
        v.setVisibility(View.VISIBLE);
    }

    /** "" when the number is usable, else the string key to show. A number is required to book. */
    String phoneProblem(String phone) {
        String d = phone == null ? "" : phone.replaceAll("[^0-9+]", "");
        if (d.replace("+", "").isEmpty()) return "err_phone_empty";
        // The same reader the save uses, so the screen and the record agree on what a number is.
        if (CloudStore.e164(d).isEmpty()) return "err_phone_short";
        return "";
    }

    /** After a Google sign-in with no number on file: one field, then straight into the app. */
    void buildPhoneSheet(LinearLayout s) {
        s.addView(tv(T("phone_title"), 20, NAVY, true), lp(6));
        s.addView(tv(T("phone_note"), 13, MUTED, false), lp(8));
        final EditText phone = glassField(T("phone"), false, InputType.TYPE_CLASS_PHONE);
        phoneField(phone);
        final TextView phoneErr = tv(T("err_phone_empty"), 12, RED, false);
        phoneErr.setVisibility(View.GONE);
        s.addView(fieldCard(0, phone), lp(10));
        s.addView(phoneErr, lp(4));
        final Button go = btn(T("phone_save"), CORAL);
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (busy) return;
                String ph = textOf(phone).trim();
                String php = phoneProblem(ph);
                if (!php.isEmpty()) { fieldError(phoneErr, T(php)); phone.requestFocus(); return; }
                if (store.cloud == null) { screen = "home"; tab = 0; render(); maybeTour(); return; }
                // No session: this field cannot be saved, so send the user to sign in instead of a
                // dialog that only says "Sign in first."
                if (!store.cloud.signedIn()) { authMode = "welcome"; render(); return; }
                busy = true;
                setBusy(go, true, T("busy_save"));
                store.cloud.savePhone(ph, new CloudStore.Done<Void>() {
                    public void ok(Void v) {
                        busy = false; setBusy(go, false, null);
                        // The step is done: leave it, so a later sign-out cannot reopen this field.
                        authMode = "welcome";
                        // A booking started before sign-in comes back with its choices, not on Home.
                        afterAuth();
                    }
                    public void fail(Exception e) {
                        busy = false; setBusy(go, false, null);
                        // Never blame the field for a server failure: the number passed the local
                        // check, so show what actually went wrong and keep the typed value.
                        android.util.Log.e("JSErr", "savePhone failed: " + e);
                        showError(e);
                    }
                });
            }
        });
        s.addView(go, lp(12));
    }


    void submitAuth(final android.widget.EditText name, final android.widget.EditText email,
                    final android.widget.EditText pass, final boolean signup,
                    final android.widget.Button go, final android.widget.TextView nameErr) {
        submitAuth(name, email, pass, signup, go, nameErr, null, null, null, null);
    }


    void submitAuth(final android.widget.EditText name, final android.widget.EditText email,
                    final android.widget.EditText pass, final boolean signup,
                    final android.widget.Button go, final android.widget.TextView nameErr,
                    final android.widget.TextView emailErr, final android.widget.TextView passErr,
                    final android.widget.EditText phone, final android.widget.TextView phoneErr) {
        if (busy) return;
        if (email == null || pass == null) return;
        if (signup && name == null) return;
        String nm = textOf(name).trim();
        if (signup && (nm.isEmpty() || nm.split("\\s+").length < 2)) {
            if (nameErr != null) { nameErr.setVisibility(View.VISIBLE); name.requestFocus(); }
            return;
        }
        if (nameErr != null) nameErr.setVisibility(View.GONE);
        fieldError(emailErr, "");
        fieldError(passErr, "");
        // The message sits under the field that is wrong, so an empty form is never a silent no-op.
        String ep = emailProblem(textOf(email));
        if (!ep.isEmpty()) { fieldError(emailErr, T(ep)); email.requestFocus(); return; }
        String pp = passProblem(textOf(pass));
        if (!pp.isEmpty()) { fieldError(passErr, T(pp)); pass.requestFocus(); return; }
        if (signup && textOf(pass).trim().length() < 6) { fieldError(passErr, T("err_pass_short")); pass.requestFocus(); return; }
        String ph = textOf(phone).trim();
        // Optional on purpose: an empty field is not an error, the phone step asks once the
        // account exists. A number that was typed still has to be a real one.
        if (signup && !ph.isEmpty()) {
            String php = phoneProblem(ph);
            if (!php.isEmpty()) { fieldError(phoneErr, T(php)); if (phone != null) phone.requestFocus(); return; }
        }
        busy = true;
        setBusy(go, true, T(signup ? "busy_signup" : "busy_signin"));
        CloudStore.Done<Store.User> d = new CloudStore.Done<Store.User>() {
            public void ok(Store.User u) {
                busy = false;
                if (u == null) { setBusy(go, false, null); toast(T("err_fill")); return; }
                // A Google account has no number on file yet: ask for it once before the app opens.
                if (u.phone == null || u.phone.trim().isEmpty()) { setBusy(go, false, null); authMode = "phone"; screen = "login"; render(); return; }
                afterAuth();
            }
            public void fail(Exception e) {
                busy = false;
                setBusy(go, false, null);
                // A connection failure keeps the retry sheet; anything else is a field state.
                if (isNetwork(e)) { authFailed(textOf(email), e); return; }
                android.util.Log.e("JSErr", "auth " + errorKey(e));
                fieldError(passErr, "");
                if (authErrLine != null) { authErrLine.setText(T(errorKey(e))); authErrLine.setVisibility(View.VISIBLE); }
                if (passCardBox != null) passCardBox.setBackground(glass(Color.WHITE, dp(16), 0xFFC0392B));
                if (pass != null) pass.requestFocus();
            }
        };
        if (signup) store.register(nm, textOf(email), textOf(pass), ph, d);
        else store.login(textOf(email), textOf(pass), d);
    }


    /** A static label above an auth field: the placeholder alone left the box unlabelled once typed. */
    void authLabel(LinearLayout s, String text, int topMargin) {
        TextView l = tv(text, 12, 0xFF4A5560, true);
        l.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        l.setPadding(0, dp(topMargin), 0, dp(4));
        s.addView(l, new LinearLayout.LayoutParams(-1, -2));
    }

    void buildAuthSheet(LinearLayout s, final boolean signup) {
        final EditText name = signup ? glassField(L4("Full name", "\u041f\u043e\u043b\u043d\u043e\u0435 \u0438\u043c\u044f", "Nome completo", "\u0627\u0644\u0627\u0633\u0645 \u0627\u0644\u0643\u0627\u0645\u0644"), false, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME | InputType.TYPE_TEXT_FLAG_CAP_WORDS) : null;
        final TextView nameErr = tv(L4("Please enter your first and last name.", "\u0412\u0432\u0435\u0434\u0438\u0442\u0435 \u0438\u043c\u044f \u0438 \u0444\u0430\u043c\u0438\u043b\u0438\u044e.", "Inserisci nome e cognome.", "\u0627\u0643\u062a\u0628 \u0627\u0644\u0627\u0633\u0645 \u0627\u0644\u0623\u0648\u0644 \u0648\u0627\u0633\u0645 \u0627\u0644\u0639\u0627\u0626\u0644\u0629."), 12, RED, false);
        nameErr.setVisibility(View.GONE);
        final EditText email = glassField(T("email"), false, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setAutofillHints(android.view.View.AUTOFILL_HINT_EMAIL_ADDRESS);
        final EditText pass = glassField(T("password"), true, InputType.TYPE_CLASS_TEXT);
        final EditText phone = signup ? glassField(T("phone"), false, InputType.TYPE_CLASS_PHONE) : null;
        // 197-AR-13: the field's gravity is set once in field() - right in Arabic, left otherwise -
        // so the value starts beside the icon on every screen. Setting the direction alone left the
        // value at the far edge: Muse measured a 70dp gap between the text and the icon.
        if (phone != null) phoneField(phone);
        final TextView phoneErr = tv(T("err_phone_empty"), 12, RED, false);
        phoneErr.setVisibility(View.GONE);
        pass.setAutofillHints(android.view.View.AUTOFILL_HINT_PASSWORD);
        email.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        pass.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        // A typed password is invisible by default; the tourist can check what they typed.
        final boolean[] shown = {false};
        final TextView eye = tv(T("show_pw"), 12, TEAL, true);
        // 198: the card already pads 12dp, so the toggle's own side padding would put it at 20dp.
        eye.setPadding(0, dp(8), 0, dp(8));
        eye.setOnClickListener(v -> {
            shown[0] = !shown[0];
            pass.setInputType(InputType.TYPE_CLASS_TEXT
                    | (shown[0] ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                                : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            pass.setTypeface(fontR());
            pass.setSelection(pass.getText().length());
            eye.setText(T(shown[0] ? "hide_pw" : "show_pw"));
        });
        final TextView emailErr = tv(L4("Enter your email.", "\u0412\u0432\u0435\u0434\u0438\u0442\u0435 email.", "Inserisci la tua email.", "\u0627\u0643\u062a\u0628 \u0627\u0644\u0625\u064a\u0645\u064a\u0644"), 12, RED, false);
        emailErr.setVisibility(View.GONE);
        final TextView passErr = tv(L4("Enter your password.", "\u0412\u0432\u0435\u0434\u0438\u0442\u0435 \u043f\u0430\u0440\u043e\u043b\u044c.", "Inserisci la password.", "\u0627\u0643\u062a\u0628 \u0627\u0644\u0628\u0627\u0633\u0648\u0631\u062f"), 12, RED, false);
        passErr.setVisibility(View.GONE);
        // 193-SU-04: every field keeps a label above it. Once the tourist types, the placeholder is
        // gone and the icon alone said nothing about what the box was for.
        if (signup) { authLabel(s, L4("Full name", "\u041f\u043e\u043b\u043d\u043e\u0435 \u0438\u043c\u044f", "Nome completo", "\u0627\u0644\u0627\u0633\u0645 \u0627\u0644\u0643\u0627\u0645\u0644"), 0); s.addView(fieldCard(0, name), lp(0)); s.addView(nameErr, lp(4)); }
        authLabel(s, T("email"), signup ? 10 : 0);
        s.addView(fieldCard(1, email), lp(signup ? 0 : 0));
        s.addView(emailErr, lp(4));
        authLabel(s, T("password"), 10);
        passCardBox = fieldCard(2, pass, eye);
        s.addView(passCardBox, lp(0));
        s.addView(passErr, lp(4));
        // A14-08: a wrong password is a state on the field, not a dialog over the form.
        authErrLine = tv("", 13, RED, false);
        authErrLine.setVisibility(View.GONE);
        s.addView(authErrLine, lp(6));
        pass.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b2, int c2, int d2) { }
            public void onTextChanged(CharSequence a, int b2, int c2, int d2) { }
            public void afterTextChanged(android.text.Editable a) {
                if (authErrLine != null && authErrLine.getVisibility() == View.VISIBLE) {
                    authErrLine.setVisibility(View.GONE);
                    if (passCardBox != null) passCardBox.setBackground(glass(Color.WHITE, dp(16), 0xFFEDE6D6));
                }
            }
        });
        if (signup) {
            // 194-AR-35: the rule lives under the field, not in the label. It is also the error:
            // under six characters it turns red, so the condition and the failure are one line.
            final TextView rule = tv(T("pass_min"), 12, MUTED, false);
            pass.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence a, int b2, int c2, int d2) { }
                public void onTextChanged(CharSequence a, int b2, int c2, int d2) { }
                public void afterTextChanged(android.text.Editable a) {
                    rule.setTextColor(a == null || a.length() < 6 ? RED : MUTED);
                }
            });
            s.addView(rule, lp(4));
            authLabel(s, T("phone"), 10);
            s.addView(fieldCard(3, phone), lp(0));
            s.addView(phoneErr, lp(4));
        }
        if (!signup) {
            TextView fg = textLink(T("auth_forgot"));
            fg.setPadding(dp(4), dp(8), dp(4), dp(2));
            fg.setGravity(rtl() ? Gravity.START : Gravity.END);
            fg.setOnClickListener(v -> { authMode = "forgot"; render(); });
            s.addView(fg, lp(2));
        }
        final Button go = btn(T(signup ? "auth_signup" : "auth_signin"), CORAL);
        go.setOnClickListener(v -> submitAuth(name, email, pass, signup, go, nameErr, emailErr, passErr, phone, phoneErr));
        pass.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { go.performClick(); return true; }
            return false;
        });
        // A14-05: the sign-in press is the same 54dp as every other primary press.
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        goLp.topMargin = dp(12);
        s.addView(go, goLp);
        LinearLayout orRow = new LinearLayout(this);
        orRow.setGravity(Gravity.CENTER_VERTICAL);
        View l1 = new View(this); l1.setBackgroundColor(0x22000000);
        View l2 = new View(this); l2.setBackgroundColor(0x22000000);
        TextView ot = tv(T("auth_or"), 12, MUTED, false);
        ot.setPadding(dp(10), 0, dp(10), 0);
        orRow.addView(l1, new LinearLayout.LayoutParams(0, dp(1), 1f));
        orRow.addView(ot);
        orRow.addView(l2, new LinearLayout.LayoutParams(0, dp(1), 1f));
        // A14-07: a typed letter G reads as a fake mark, so the press carries its words only.
        Button g = btn(T("auth_google"), Color.WHITE);
        g.setTextColor(INK);
        g.setBackground(glass(Color.WHITE, dp(16), 0x33000000));
        g.setOnClickListener(v -> startGoogle());
        s.addView(g, lp(10));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        TextView a = tv(T(signup ? "auth_have" : "auth_new") + " ", 15, MUTED, false);
        TextView c = textLink(T(signup ? "auth_signin" : "auth_signup"));
        row.addView(a); row.addView(c);
        if (rtl()) mirrorRow(row);
        row.setPadding(0, dp(10), 0, dp(2));
        c.setOnClickListener(v -> { authMode = signup ? "signin" : "signup"; render(); });
        s.addView(row, lp(4));
        if (signup) {
            // The terms sit under the press, as one line with the words that open them.
            LinearLayout tl = new LinearLayout(this);
            tl.setGravity(Gravity.CENTER);
            TextView pre = tv(T("terms_prefix") + " ", 12, MUTED, false);
            TextView tlink = textLink(T("terms_title"));
            tl.addView(pre); tl.addView(tlink);
            if (rtl()) mirrorRow(tl);
            tlink.setOnClickListener(v -> { screen = "terms"; render(); });
            s.addView(tl, lp(6));
        }
        // A14-02: no guest escape from the booking gate. Browsing as a guest starts on the welcome
        // sheet, never here, so a half-made booking is never dropped by one press.
    }


    View verifyScreen(String email, final Runnable onDone, final Runnable onResend) {
        LinearLayout card = (LinearLayout) card(22);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        boolean rtl = li == 3;

        LinearLayout badge = new LinearLayout(this);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{TEAL, AQUA});
        bg.setShape(GradientDrawable.OVAL);
        badge.setBackground(bg);
        ImageView ic = new ImageView(this);
        ic.setImageResource(R.drawable.ic_mail);
        ic.setColorFilter(Color.WHITE);
        badge.addView(ic, new LinearLayout.LayoutParams(dp(32), dp(32)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(72), dp(72));
        blp.bottomMargin = dp(16);
        card.addView(badge, blp);

        TextView title = tv(T("verify_title"), 20, NAVY, true);
        title.setGravity(Gravity.CENTER);
        card.addView(title);

        TextView body = tv(T("verify_msg"), 13, MUTED, false);
        body.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mlp = lp(8);
        mlp.leftMargin = dp(6); mlp.rightMargin = dp(6);
        card.addView(body, mlp);

        if (email != null && !email.isEmpty()) {
            LinearLayout pill = new LinearLayout(this);
            pill.setOrientation(LinearLayout.VERTICAL);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(dp(14), dp(10), dp(14), dp(10));
            pill.setBackground(glass(0x66FFFFFF, dp(16), 0x33FFFFFF));
            TextView lab = tv(T("verify_sent_to"), 12, MUTED, false);
            lab.setGravity(Gravity.CENTER);
            pill.addView(lab);
            TextView addr = tv(email, 13, NAVY, true);
            addr.setGravity(Gravity.CENTER);
            if (rtl) addr.setTextDirection(View.TEXT_DIRECTION_RTL);
            pill.addView(addr, lp(2));
            LinearLayout.LayoutParams plp = lp(16);
            plp.leftMargin = dp(6); plp.rightMargin = dp(6);
            card.addView(pill, plp);
        }

        Button go = new Button(this);
        go.setText(T("verify_done"));
        go.setAllCaps(false);
        go.setTextColor(Color.WHITE);
        go.setTextSize(15);
        go.setTypeface(fontB());
        go.setMinHeight(dp(54));
        go.setStateListAnimator(null);
        GradientDrawable gg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{TEAL, AQUA});
        gg.setCornerRadius(dp(18));
        go.setBackground(gg);
        go.setElevation(dp(3));
        if (onDone != null) go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onDone.run(); }
        });
        LinearLayout.LayoutParams glp = lp(20);
        glp.height = dp(54);
        card.addView(go, glp);

        TextView again = tv(T("verify_send"), 13, TEAL, true);
        again.setGravity(Gravity.CENTER);
        again.setPadding(dp(8), dp(14), dp(8), dp(6));
        if (onResend != null) again.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onResend.run(); }
        });
        card.addView(again);

        TextView hint = tv(T("verify_hint"), 12, MUTED, false);
        hint.setGravity(Gravity.CENTER);
        card.addView(hint, lp(2));

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(card, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }


    void showTour() {
        final boolean staff = staffUi();
        final String p = staff ? "tour_a" : "tour_";
        final int[] icons = staff ? new int[]{R.drawable.ic_grid, R.drawable.ic_ticket, R.drawable.ic_star}
                : new int[]{R.drawable.ic_trips, R.drawable.ic_home, R.drawable.ic_ticket};
        final int[] sat1 = staff ? new int[]{R.drawable.ic_tag, R.drawable.ic_bolt} : new int[]{R.drawable.ic_wave, R.drawable.ic_sun};
        final int[] sat2 = staff ? new int[]{R.drawable.ic_bell, R.drawable.ic_settings} : new int[]{R.drawable.ic_mount, R.drawable.ic_leaf};
        final int[] photos = staff ? new int[]{R.drawable.p_white, R.drawable.p_dive, R.drawable.p_reef}
                : new int[]{R.drawable.p_coast, R.drawable.p_reef, R.drawable.p_dive};
        final int[] step = {0};
        final android.app.Dialog dlg = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        final FrameLayout root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFFF7F2E8, 0xFFF7F2E8, 0xFFF7F2E8});
        root.setBackground(bg);
        // soft glass blobs for depth
        View b1 = new View(this); b1.setBackground(round(0x26C8A24A, 400));
        root.addView(b1, new FrameLayout.LayoutParams(dp(320), dp(320), Gravity.TOP | Gravity.END));
        ((FrameLayout.LayoutParams) b1.getLayoutParams()).setMargins(0, dp(-90), dp(-110), 0);
        View b2 = new View(this); b2.setBackground(round(0x1FC8A24A, 400));
        root.addView(b2, new FrameLayout.LayoutParams(dp(260), dp(260), Gravity.BOTTOM | Gravity.START));
        ((FrameLayout.LayoutParams) b2.getLayoutParams()).setMargins(dp(-90), 0, 0, dp(-60));

        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(28), dp(48), dp(28), dp(36));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        final TextView skip = tv(T("tour_skip"), 15, MUTED, true);
        skip.setPadding(dp(8), dp(8), dp(8), dp(8));
        LinearLayout.LayoutParams sk = new LinearLayout.LayoutParams(-2, -2);
        sk.gravity = rtl() ? Gravity.START : Gravity.END;
        col.addView(skip, sk);

        // artwork area: concentric glass circles, big icon in the middle, two small satellites
        final FrameLayout art = new FrameLayout(this);
        col.addView(art, new LinearLayout.LayoutParams(-1, 0, 1f));
        final View ring2 = new View(this); ring2.setBackground(round(0x14C8A24A, 400));
        art.addView(ring2, new FrameLayout.LayoutParams(dp(260), dp(260), Gravity.CENTER));
        final View ring1 = new View(this); ring1.setBackground(round(0x26C8A24A, 400));
        art.addView(ring1, new FrameLayout.LayoutParams(dp(196), dp(196), Gravity.CENTER));
        final ImageView ic = new ImageView(this);
        ic.setScaleType(ImageView.ScaleType.CENTER_CROP);
        ic.setBackground(round(Color.WHITE, 90));
        ic.setPadding(dp(4), dp(4), dp(4), dp(4));
        art.addView(ic, new FrameLayout.LayoutParams(dp(176), dp(176), Gravity.CENTER));
        final ImageView badge = new ImageView(this); badge.setColorFilter(NAVY);
        badge.setPadding(dp(14), dp(14), dp(14), dp(14));
        badge.setBackground(round(CORAL, 40));
        art.addView(badge, new FrameLayout.LayoutParams(dp(60), dp(60), Gravity.CENTER));
        badge.setTranslationX(dp(66)); badge.setTranslationY(dp(66));
        final ImageView s1 = new ImageView(this); s1.setColorFilter(Color.WHITE); s1.setPadding(dp(12), dp(12), dp(12), dp(12));
        s1.setBackground(round(TEAL, 40));
        art.addView(s1, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
        s1.setTranslationX(dp(96)); s1.setTranslationY(-dp(92));
        final ImageView s2 = new ImageView(this); s2.setColorFilter(Color.WHITE); s2.setPadding(dp(12), dp(12), dp(12), dp(12));
        s2.setBackground(round(NAVY, 40));
        art.addView(s2, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
        s2.setTranslationX(-dp(96)); s2.setTranslationY(dp(92));

        final LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        final TextView ttl = tv("", 24, NAVY, true);
        final TextView body = tv("", 15, MUTED, false);
        ttl.setGravity(Gravity.CENTER); body.setGravity(Gravity.CENTER);
        txt.addView(ttl, lp(0));
        txt.addView(body, lp(14));
        col.addView(txt, new LinearLayout.LayoutParams(-1, -2));

        final LinearLayout dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        col.addView(dots, lp(26));
        final Button next = btn("", CORAL);
        col.addView(next, lp(20));

        final Runnable[] draw = new Runnable[1];
        draw[0] = new Runnable() { public void run() {
            int i = step[0];
            ic.setImageDrawable(circlePhoto(photos[i], dp(168)));
            badge.setImageResource(icons[i]);
            s1.setImageResource(sat1[i % 2]);
            s2.setImageResource(sat2[i % 2]);
            ttl.setText(T(p + (staff ? "" : "t") + (i + 1)));
            body.setText(T(p + (staff ? "b" : "b") + (i + 1)));
            dots.removeAllViews();
            for (int d = 0; d < 3; d++) {
                View v = new View(AuthScreens.this);
                v.setBackground(round(d == i ? NAVY : 0x330A1F33, 6));
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(d == i ? 30 : 9), dp(9));
                l.leftMargin = dp(4); l.rightMargin = dp(4);
                dots.addView(v, l);
            }
            next.setText(T(i == 2 ? "tour_start" : "tour_next"));
        }};
        next.setOnClickListener(v -> {
            if (step[0] >= 2) { dlg.dismiss(); return; }
            final float dir = rtl() ? -1f : 1f;
            final View[] outs = {art, txt};
            for (View o : outs) o.animate().alpha(0f).translationX(-dir * dp(60)).setDuration(160).start();
            art.postDelayed(() -> {
                step[0]++; draw[0].run();
                for (View o : outs) {
                    o.setTranslationX(dir * dp(60));
                    o.animate().alpha(1f).translationX(0f).setDuration(220).start();
                }
            }, 170);
        });
        skip.setOnClickListener(v -> dlg.dismiss());
        draw[0].run();
        applyDirection(root);
        dlg.setContentView(root);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        dlg.show();
    }


    /** Bottom pill bar. The active item lifts, its icon pill pops and a bar stretches under the label. */
    View bottomNav(final Store.User u) {
        String[] keys = navKeys(u);
        int[] icons = navRes(u);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(6), dp(6), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFFFFFFF);
        bar.setBackground(bg);
        bar.setElevation(dp(8));
        for (int n = 0; n < keys.length; n++) {
            // The framework lays the row out right to left in Arabic, so the items stay in their
            // logical order: reversing them here as well put Home on the wrong edge.
            final int i = n;
            final boolean on = i == tab;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView pill = new ImageView(this);
            pill.setImageResource(icons[i]);
            boolean newReply = !on && "nav_account".equals(keys[i]) && supportHasNew();
            pill.setColorFilter(on ? NAVY : (newReply ? CORAL : MUTED));
            GradientDrawable pg = new GradientDrawable();
            pg.setColor(0x00000000);
            pg.setCornerRadius(dp(14));
            pill.setBackground(pg);
            pill.setPadding(dp(11), dp(6), dp(11), dp(6));
            item.addView(pill, new LinearLayout.LayoutParams(dp(46), dp(28)));
            TextView lbl = tv(navLabel(keys[i]), 12, on ? NAVY : MUTED, on);
            lbl.setGravity(Gravity.CENTER);
            lbl.setMaxLines(1);
            lbl.setEllipsize(android.text.TextUtils.TruncateAt.END);
            item.addView(lbl, lp(3));
            View line = new View(this);
            GradientDrawable ug = new GradientDrawable();
            ug.setColor(CORAL);
            ug.setCornerRadius(dp(2));
            line.setBackground(ug);
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(dp(16), dp(3));
            ulp.topMargin = dp(3);
            item.addView(line, ulp);
            line.setAlpha(0f);
            if (on && motion) {
                pill.setScaleX(0.55f);
                pill.setScaleY(0.55f);
                pill.animate().scaleX(1f).scaleY(1f).setDuration(240)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
                line.setScaleX(0f);
                line.animate().scaleX(1f).setDuration(240).setStartDelay(70).start();
                item.setTranslationY(dp(4));
                item.animate().translationY(0f).setDuration(200).start();
            }
            item.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    // Already on this tab's home: nothing to do. From an inner screen the same tab
                    // is the way back to it, so the guard has to look at the screen, not only the tab.
                    if (i == tab && "home".equals(screen)) return;
                    tab = i;
                    focusBooking = "";
                    draftOpen = false;
                    screen = "home";
                    render();
                }
            });
            bar.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return bar;
    }


    /** The support inbox card. It belongs to Manage: an admin answers messages there, not in Profile. */
    void supportInboxCard(LinearLayout b) {
        LinearLayout sup = whiteCard(16);
        sup.addView(tv(T("support_chat"), 15, INK, true));
        if (supportHasNew()) sup.addView(tv(T("support_new"), 12, GOLDTX, true), lp(4));
        Button supB = btn(T("support_chat"), supportHasNew() ? CORAL : NAVY);
        supB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                // Staff land on the inbox they actually answer; a tourist on their own thread.
                if (staffUi()) AdminExtra.openSupportInbox((MainActivity) AuthScreens.this);
                else { screen = "support"; render(); }
            }
        });
        sup.addView(supB, lp(10));
        b.addView(sup, lp(10));
    }


    // ---------- home ----------
    /**
     * The guest's own line above the bookings: pushes cannot reach this phone, and the press goes
     * straight to the phone's notification settings. Nothing is sent to anybody from here.
     */
    android.view.View notifOffLine() {
        // 192-AR-08: a banner, not a loose red sentence. It carries the app's card edge and a bell,
        // and it uses the em dash the rest of the app uses.
        LinearLayout banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bgbg = new GradientDrawable();
        bgbg.setColor(0xFFFFFFFF);
        bgbg.setCornerRadius(dp(16));
        bgbg.setStroke(dp(1), 0xFFEDE6D6);
        banner.setBackground(bgbg);
        banner.setPadding(dp(12), dp(12), dp(12), dp(12));
        banner.setMinimumHeight(dp(56));
        ImageView bell = vicon(R.drawable.ic_bell, RED, 18);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(18), dp(18));
        if (rtl()) blp.leftMargin = dp(10); else blp.rightMargin = dp(10);
        banner.addView(bell, blp);
        TextView t = tv(T("notif_off_line"), 13, RED, false);
        t.setPadding(0, 0, 0, 0);
        banner.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (rtl()) mirrorRow(banner);
        t.setOnClickListener(new android.view.View.OnClickListener() {
            public void onClick(android.view.View v) {
                try {
                    startActivity(new android.content.Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                            .putExtra("android.provider.extra.APP_PACKAGE", getPackageName()));
                } catch (Throwable ignore) { }
            }
        });
        banner.setOnClickListener(new android.view.View.OnClickListener() {
            public void onClick(android.view.View v) {
                try {
                    startActivity(new android.content.Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                            .putExtra("android.provider.extra.APP_PACKAGE", getPackageName()));
                } catch (Throwable ignore) { }
            }
        });
        return banner;
    }

    void homeScreen(LinearLayout b) {
        Store.User u = store.session();
        if (u == null) { screen = store.cloud != null && store.cloud.hasAuth() ? "loading" : "login"; render(); return; }
        boolean staff = staffUi();
        if (!staff) {
            if (tab == 0) {
                homeGreeting(b);
                // X-08: above the search row, so it never cuts the filter chips from the results.
                if (isGuest()) b.addView(guestLine(), lp(6));
                homeSearch(b);
                homeListSection(b);
            } else if (tab == 1) {
                exploreScreen(b);
            } else if (tab == 2) {
                if (customerTabs()) { tabWordmark(b); tabTitle(b, T("nav_bookings")); } else b.addView(tv(T("nav_bookings"), 20, NAVY, true), lp(2));
                // 192-AR-34: the banner is added under the \u00ab\u0631\u062d\u0644\u0627\u062a \u062c\u0627\u064a\u0629\u00bb head (see fillBookingCards),
                // not between the page title and its subtitle.
                if (isGuest()) b.addView(guestCard(), lp(10)); else
                bookingsList(b);
            } else {
                settingsScreen(b);
            }
            return;
        }
        if (tab == 0) {
            homeGreeting(b);
            if (adminUi()) AdminExtra.notifsOffBanner((MainActivity) this, b);
            homeSearch(b);
            // The money card is the second card on the home screen: under the nearest-trip panel
            // and above the fold. The tools go below it, never the other way round.
            if (adminUi()) AdminExtra.todayPanel((MainActivity) this, b);
            if (adminUi()) AdminExtra.moneyCard((MainActivity) this, b);
            if (adminUi()) AdminExtra.opsAlerts((MainActivity) this, b);
            if (adminUi()) AdminExtra.toolsCard((MainActivity) this, b);
            if (!adminUi()) homeListSection(b);
            else b.addView(new View(this), new LinearLayout.LayoutParams(1, dp(24)));
        } else if (tab == 1) {
            tabWordmark(b);
            LinearLayout mh = new LinearLayout(this);
            mh.setGravity(Gravity.CENTER_VERTICAL);
            mh.addView(atStart(tv(T("manage_t"), 24, NAVY, true)),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView plus = tv("+", 26, NAVY, true);
            plus.setGravity(Gravity.CENTER);
            plus.setContentDescription(T("add_trip"));
            plus.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { draftOpen = false; editTripId = ""; screen = "publish"; render(); }
            });
            mh.addView(plus, new LinearLayout.LayoutParams(dp(44), dp(44)));
            if (rtl()) mirrorRow(mh);
            b.addView(mh, lp(14));
            // The trips are the work; support sits under them, not in front of them.
            manageList(b);
            addTripButton(b);
            supportInboxCard(b);
        } else if (tab == 2) {
            tabWordmark(b);
            tabTitle(b, adminUi() ? T("all_bookings") : T("nav_bookings"));
            bookingsList(b);
        } else {
            tabWordmark(b);
            profileScreen(b);
        }
    }

    /** Admin card: change the guide, support and cancellation numbers without a new app version. */
    void contactsEditor(LinearLayout b) {
        LinearLayout c = cardPlain(20, 20);
        c.addView(tv(T("contacts_title"), 15, NAVY, true));
        c.addView(tv(T("contacts_hint"), 13, MUTED, false), lp(4));
        final java.util.Map<String, EditText> fs = new java.util.LinkedHashMap<String, EditText>();
        java.util.Map<String, String> cur = store.contacts();
        // DS-5: a 13sp/600 navy label sits 6dp above its field, and the placeholder is an example.
        c.addView(contactLabel(T("biz_name")), lp(14));
        final EditText bn = field(Store.DEFAULT_BUSINESS, false);
        bn.setText(cur.get("business"));
        c.addView(bn, lp(6));
        for (String r : Store.CONTACT_ROLES) {
            c.addView(contactLabel(T("contact_" + r)), lp(14));
            final EditText e = field("+20 100 000 0000", false);
            e.setText(cur.get(r));
            e.setInputType(InputType.TYPE_CLASS_PHONE);
            e.setTextDirection(View.TEXT_DIRECTION_LTR);
            fs.put(r, e);
            c.addView(e, lp(6));
            // ST01: the number reads the way the app shows numbers everywhere, and a number the
            // app cannot store says so under the field instead of failing at Save.
            final TextView err = tv(T("bad_phone_short"), 13, 0xFFC0392B, false);
            err.setVisibility(View.GONE);
            c.addView(err, lp(4));
            e.addTextChangedListener(new android.text.TextWatcher() {
                boolean rewriting = false;
                public void beforeTextChanged(CharSequence a, int b2, int c2, int d2) { }
                public void onTextChanged(CharSequence a, int b2, int c2, int d2) { }
                public void afterTextChanged(android.text.Editable a) {
                    if (rewriting) return;
                    String raw = a.toString();
                    String clean = Store.cleanPhone(raw);
                    err.setVisibility(!raw.trim().isEmpty() && clean.isEmpty() ? View.VISIBLE : View.GONE);
                    String pretty = clean.isEmpty() ? raw : fmtPhone(clean);
                    if (!pretty.equals(raw)) {
                        rewriting = true;
                        e.setText(pretty);
                        e.setSelection(pretty.length());
                        rewriting = false;
                    }
                }
            });
        }
        Button save = btn(T("contacts_save"), CORAL);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (busy) return;
                java.util.Map<String, String> m = new java.util.LinkedHashMap<String, String>();
                for (String r : Store.CONTACT_ROLES) {
                    String n = Store.cleanPhone(fs.get(r).getText().toString());
                    if (n.isEmpty()) { toast(T("contacts_bad")); return; }
                    m.put(r, n);
                }
                String bname = bn.getText().toString().trim();
                if (bname.isEmpty()) { toast(T("contacts_bad")); return; }
                m.put("business", bname);
                busy = true;
                store.setContacts(m, new CloudStore.Done<Void>() {
                    public void ok(Void x) { busy = false; toast(T("contacts_saved")); render(); }
                    public void fail(Exception e) { busy = false; showError(e); }
                });
            }
        });
        c.addView(save, btnLp(18, 56));
        b.addView(c, lp(12));
    }


    /** DS-5: the label above a field. 13sp, semibold, navy, 6dp off the box. */
    TextView contactLabel(String s) {
        TextView t = tv(s, 13, NAVY, true);
        return t;
    }


    void confirmCancelBooking(final Store.Booking k, final boolean byAdmin) {
        if (busy) return;
        Store.Trip bt = store.trip(k.tripId);
        boolean freeCancel = bt != null && ("," + bt.am + ",").contains(",cancel,");
        if (!byAdmin && (!freeCancel || !Store.cancelAllowed(k, cancelHours()))) {
            LinearLayout g = new LinearLayout(this);
            g.setOrientation(LinearLayout.VERTICAL);
            g.setPadding(dp(20), dp(18), dp(20), 0);
            g.addView(tv(T("cancel_book"), 20, NAVY, true));
            // 1.100: two different refusals, two different sentences. "Paid" is not "past the
            // deadline": a guest told the wrong one rings the office about the wrong thing.
            boolean windowClosed = freeCancel && !Store.cancelAllowed(k, cancelHours());
            g.addView(tv(T(windowClosed ? "cancel_window_closed_msg" : "cancel_paid_contact"), 13, MUTED, false), lp(6));
            contactBlock(g, "cancel", String.format(T("cancel_wa_msg"), k.code, k.title));
            final Dialog gd = sheet(g);
            Button gb = btn(T("close"), NAVY);
            gb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { gd.dismiss(); }
            });
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gp.setMargins(0, dp(10), 0, dp(18));
            g.addView(gb, gp);
            gd.show();
            return;
        }
        final long paidShown = k.paidUsd() > 0 ? k.paidUsd() : k.paidTotal();
        final boolean paidBooking = paidShown > 0;
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(24), dp(24), dp(24), dp(20));
        TextView ct = tv(T("cancel_title"), 20, NAVY, true);
        ct.setGravity(Gravity.CENTER_HORIZONTAL);
        f.addView(ct);
        // ADM-05: the facts of the booking sit inside the sheet, so the desk cancels the right one.
        LinearLayout mini = new LinearLayout(this);
        mini.setOrientation(LinearLayout.VERTICAL);
        mini.setBackground(round(0xFFF3EEE2, 12));
        mini.setPadding(dp(12), dp(10), dp(12), dp(10));
        mini.addView(tv(friendlyName(k.name) + "  \u00b7  " + k.code, 13, INK, true));
        mini.addView(tv(k.title, 13, INK, false), lp(2));
        mini.addView(tv(Dates.fmt(k.date, LN[li]) + "  \u00b7  " + peopleCount(k.seats), 13, MUTED, false), lp(2));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mp.topMargin = dp(10);
        mp.bottomMargin = dp(8);
        f.addView(mini, mp);
        // The line states what the policy says, not what the desk hopes: money back inside the
        // free-cancellation window, nothing back outside it.
        Store.Trip pol = store.trip(k.tripId);
        // One number, from the function the cancel write also uses. A missing trip is not "no refund":
        // it is an unknown policy, and the sheet says so instead of promising or denying money.
        long refundDue = Store.refundDue(k, pol != null, pol == null ? "" : pol.am, cancelHours());
        String moneyLine;
        boolean unknown = paidBooking && pol == null;
        if (!paidBooking) moneyLine = T("no_payment_recorded");
        else if (unknown) moneyLine = T("refund_unknown");
        else moneyLine = String.format(java.util.Locale.US,
                T(refundDue > 0 ? "cancel_money_paid" : "cancel_money_no_refund"),
                amountWithCode(paidShown, "USD"));
        // The result, in the amber the desk reads as "money", bold: the answer to "what do we owe".
        TextView moneyTv = tv(moneyLine, 13, 0xFF8A6A1F, true);
        f.addView(moneyTv, lp(4));
        // The reason under it, quiet: the deadline itself while it is still open. A closed window is
        // already said by the result line, so it is not repeated here.
        long deadline = Store.cancelDeadlineMillis(k, cancelHours());
        if (paidBooking && !unknown && refundDue > 0 && deadline > System.currentTimeMillis()) {
            // The deadline is an instant; it is shown in the trip's own zone, so 24 hours before an
            // 8:30 departure reads 8:30 the day before on every phone.
            f.addView(tv(String.format(java.util.Locale.US, T("cancel_window_until"),
                    Dates.tsIn(deadline, LN[li], Store.TRIP_ZONE)),
                    13, 0xFF4A5560, false), lp(2));
        }
        final Dialog dlg = cardDialog(f, 312);
        // A18: the safe choice is the filled button; cancelling is a red text link under it.
        Button keep = btn(T("keep_booking"), CORAL);
        keep.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        kp.setMargins(0, dp(18), 0, 0);
        f.addView(keep, kp);
        TextView yes = textLink(T("yes_cancel"));
        yes.setTextColor(0xFFC0392B);
        yes.setGravity(Gravity.CENTER);
        yes.setPadding(0, dp(16), 0, 0);
        // 1.100: the line a failed guest cancel writes into. Same rule as the desk sheet: nothing
        // closes until the write lands.
        final TextView guestErr = tv("", 13, 0xFFC0392B, true);
        guestErr.setGravity(Gravity.CENTER);
        guestErr.setVisibility(View.GONE);
        // 1.100 (Muse): the waiting state, same words and same shape as the desk sheet.
        // 1.100 (Muse): 12sp, muted, regular, opening at the start of the sheet - the wait is not
        // money and not an action, and a centred line is the one thing this sheet never does.
        final TextView guestWait = tv("", 12, MUTED, false);
        guestWait.setVisibility(View.GONE);
        yes.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (busy) return;
                // 198: every desk cancel names a reason, paid or not - the reason is the record, and
                // the sheet states the money itself. Opening the reason sheet is a step, not a
                // write, so that one still closes this sheet first.
                if (byAdmin) { dlg.dismiss(); cancelReasonSheet(k); return; }
                // 1.100: the guest's own cancel stays open until the write lands, and the link says
                // what it is doing so a second tap cannot fire a second cancel.
                busy = true;
                yes.setEnabled(false);
                yes.setText(T("cancelling"));
                guestErr.setVisibility(View.GONE);
                guestWait.setVisibility(View.GONE);
                final Runnable guestWaiting = startWaiting(guestWait, keep);
                CloudStore.Done<Void> d = new CloudStore.Done<Void>() {
                    public void ok(Void x) {
                        stopWaiting(guestWaiting);
                        busy = false;
                        dlg.dismiss();
                        toast(T("cancel_done"));
                        render();
                    }
                    public void fail(Exception e) {
                        stopWaiting(guestWaiting);
                        guestWait.setVisibility(View.GONE);
                        busy = false;
                        yes.setEnabled(true);
                        yes.setText(T("yes_cancel"));
                        // 1.100: no network is not a refusal. A transaction cannot be queued offline,
                        // so the intent is written to the phone's own queue and sent when there is a
                        // connection - sheet open or closed, app running or restarted. Nothing about
                        // the booking changes on this phone until the write actually lands.
                        if (CloudStore.offline(e)) {
                            Store.PendingCancel pc = new Store.PendingCancel();
                            pc.bookingId = k.id;
                            pc.ts = System.currentTimeMillis();
                            store.addPendingCancel(pc);
                            dlg.dismiss();
                            toast(T("saved_will_sync"));
                            render();
                            return;
                        }
                        guestErr.setText(T("err_permission".equals(errorKey(e))
                                ? "booking_changed_reopen" : "cancel_failed_retry"));
                        guestErr.setVisibility(View.VISIBLE);
                    }
                };
                // 1.100: when the phone already knows there is no connection the intent is
                // written at the press, not after the transaction spends twenty seconds giving
                // up. Killing the app inside that window used to lose the cancel entirely.
                if (!onlineNow()) {
                    store.addPendingCancel(queuedCancel(k, byAdmin, "", "", "", 0));
                    stopWaiting(guestWaiting);
                    dlg.dismiss();
                    toast(T("saved_will_sync"));
                    render();
                    return;
                }
                // Nothing was paid, so the decision is already made: zero back.
                if (byAdmin) store.adminCancel(k.id, "", 0, d); else store.cancel(k.id, d);
            }
        });
        f.addView(yes, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        f.addView(guestErr, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        f.addView(guestWait, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dlg.show();
    }


    /** Three choices, each with its amount on it, and the amount can never exceed what was paid. */
    void refundDecisionSheet(final Store.Booking k, final String reasonKey, final String reason, final CloudStore.Done<Void> after) {
        final long paid = k.paidUsd();
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), dp(12));
        f.addView(tv(T("refund_decision_q"), 20, NAVY, true));
        f.addView(tv(friendlyName(k.name) + "  \u00b7  " + k.code + "  \u00b7  " + money(paid), 13, MUTED, false), lp(4));
        final Dialog dlg = sheet(f);
        final String[] labels = {
                String.format(java.util.Locale.US, T("refund_all"), money(paid)),
                T("refund_part"), T("refund_none")};
        final int[] chosen = {-1};
        final TextView[] rings = new TextView[labels.length];
        final EditText part = field("0", false);
        part.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        part.setText(String.valueOf(paid));
        part.setVisibility(View.GONE);
        final TextView err = tv(T("refund_over"), 13, RED, false);
        err.setVisibility(View.GONE);
        // The confirm is grey until a decision is picked. Without a word here that press looks
        // broken and says nothing; the reason sheet already answers the same silence the same way.
        final TextView hint = tv(T("pick_refund"), 13, MUTED, false);
        hint.setVisibility(chosen[0] < 0 ? View.VISIBLE : View.GONE);
        final TextView confirm = tv(T("confirm_cancellation"), 15, 0xFF9AA0A6, true);
        confirm.setGravity(Gravity.CENTER);
        confirm.setPadding(dp(8), dp(14), dp(8), dp(8));
        confirm.setMinHeight(dp(44));
        final Runnable paint = new Runnable() {
            public void run() {
                for (int i = 0; i < labels.length; i++) {
                    boolean on = chosen[0] == i;
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.OVAL);
                    g.setColor(on ? NAVY : Color.TRANSPARENT);
                    g.setStroke(dp(2), on ? NAVY : 0xFFEDE6D6);
                    rings[i].setBackground(g);
                    rings[i].setText(on ? "\u2713" : "");
                    rings[i].setTextColor(Color.WHITE);
                }
                part.setVisibility(chosen[0] == 1 ? View.VISIBLE : View.GONE);
                boolean ready = chosen[0] >= 0;
                if (chosen[0] == 1) {
                    long v = num(part.getText().toString());
                    boolean over = v > paid;
                    err.setVisibility(over ? View.VISIBLE : View.GONE);
                    ready = ready && !over && v >= 0;
                }
                confirm.setTextColor(ready ? 0xFFC0392B : 0xFF9AA0A6);
                hint.setVisibility(ready ? View.GONE : View.VISIBLE);
            }
        };
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(52));
            row.addView(tv(labels[i], 15, INK, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView ring = tv("", 13, Color.WHITE, true);
            ring.setGravity(Gravity.CENTER);
            ring.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
            rings[i] = ring;
            row.addView(ring);
            if (rtl()) mirrorRow(row);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { chosen[0] = idx; paint.run(); }
            });
            f.addView(row);
            if (i == 1) { f.addView(part, lp(6)); f.addView(err, lp(4)); }
        }
        part.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a2, int b2, int c2, int d2) { }
            public void onTextChanged(CharSequence a2, int b2, int c2, int d2) { }
            public void afterTextChanged(android.text.Editable a2) { paint.run(); }
        });
        confirm.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (chosen[0] < 0 || busy) return;
                long amount = chosen[0] == 0 ? paid : (chosen[0] == 2 ? 0 : Math.min(num(part.getText().toString()), paid));
                dlg.dismiss();
                busy = true;
                store.adminCancel(k.id, reasonKey, reason, amount, after);
            }
        });
        f.addView(hint, lp(8));
        f.addView(confirm, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView back = tv(T("back"), 15, NAVY, true);
        back.setGravity(Gravity.CENTER);
        back.setPadding(0, dp(12), 0, dp(6));
        back.setMinHeight(dp(44));
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); } });
        f.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        paint.run();
        dlg.show();
    }

    static long num(String s) {
        try { return Long.parseLong(s.trim()); } catch (Exception e) { return -1; }
    }

    /**
     * 198: the desk cancels for one of six reasons. Nothing is preselected - a wrong reason picked
     * for the desk is worse than none - the note is optional, and the money is stated, never chosen.
     * Choice then confirm are the only two taps: the confirm sends one write carrying the reason, the
     * note and the refund the sheet showed, so a cancel can never land without its reason.
     */
    void cancelReasonSheet(final Store.Booking k) {
        final long paid = k.paidUsd();
        Store.Trip trip = store.trip(k.tripId);
        final long refund = Math.max(0, Math.min(paid,
                Store.refundDue(k, trip != null, trip == null || trip.am == null ? "" : trip.am, cancelHours())));
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), dp(12));
        f.addView(tv(T("cancel_reason_q"), 20, NAVY, true));
        f.addView(tv(friendlyName(k.name) + "  \u00b7  " + k.code, 13, MUTED, false), lp(4));
        // The money row: paid says what goes back; unpaid has no row at all, never "0 dollars".
        if (paid > 0) {
            TextView moneyRow = tv(String.format(java.util.Locale.US, T("will_refund"), money(refund)), 14, 0xFF8A6A1F, true);
            moneyRow.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
            f.addView(moneyRow, lp(8));
        }
        final Dialog dlg = sheet(f);
        final String[] keys = {"reason_customer_cancelled", "reason_customer_no_show", "reason_weather",
                "reason_guide_unavailable", "reason_duplicate", "reason_wrong_booking"};
        final int[] chosen = {-1};
        final TextView[] rings = new TextView[keys.length];
        final TextView hint = tv(T("pick_reason"), 13, MUTED, false);
        final TextView confirm = tv(T("confirm_cancellation"), 15, 0xFF9AA0A6, true);
        confirm.setGravity(Gravity.CENTER);
        confirm.setPadding(dp(8), dp(14), dp(8), dp(8));
        confirm.setMinHeight(dp(44));
        final Runnable paint = new Runnable() {
            public void run() {
                for (int i = 0; i < keys.length; i++) {
                    boolean on = chosen[0] == i;
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.OVAL);
                    g.setColor(on ? NAVY : Color.TRANSPARENT);
                    // 1.99: #EDE6D6 on white is 1.24:1 - an unselected control nobody can see.
                    // #A2937A carries the 3:1 a control needs.
                    g.setStroke(dp(2), on ? NAVY : 0xFFA2937A);
                    rings[i].setBackground(g);
                    rings[i].setText(on ? "\u2713" : "");
                    rings[i].setTextColor(Color.WHITE);
                }
                boolean ready = chosen[0] >= 0;
                hint.setVisibility(ready ? View.GONE : View.VISIBLE);
                confirm.setTextColor(ready ? 0xFFC0392B : 0xFF9AA0A6);
                confirm.setPaintFlags(ready
                        ? (confirm.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG)
                        : (confirm.getPaintFlags() & ~android.graphics.Paint.UNDERLINE_TEXT_FLAG));
            }
        };
        for (int i = 0; i < keys.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            // 1.99: the row states its own direction, so the control sits on the reading edge and
            // the words sit beside it. The order below is what puts the circle on the right in
            // Arabic: first child of an RTL row is its right edge.
            row.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(48));
            // A row that carries its own tap must take the touch itself: without this the words
            // inside keep focus and eat the first tap, which is the defect the sheet shipped with.
            row.setClickable(true);
            row.setFocusable(true);
            row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            // The label carries the pick too: the reason text is the thing the desk aims at, and a
            // tap that lands on the words must select the reason the same way the row does.
            TextView ring = tv("", 13, Color.WHITE, true);
            ring.setGravity(Gravity.CENTER);
            // The control sits on the sheet's own margin, level with the title above it; the 12dp
            // gap belongs between the control and the words, not between the control and the edge.
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(24), dp(24));
            rings[i] = ring;
            row.addView(ring, rlp);
            TextView label = tv(T(keys[i]), 15, INK, false);
            // Start, not the edge: the words open next to the control, 12dp away, instead of
            // hugging the far edge of a full-width box and leaving the row unreadable.
            label.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            llp.setMarginStart(dp(12));
            row.addView(label, llp);
            if (rtl()) mirrorRow(row);
            View.OnClickListener pick = new View.OnClickListener() {
                public void onClick(View v) { chosen[0] = idx; paint.run(); }
            };
            row.setOnClickListener(pick);
            label.setOnClickListener(pick);
            f.addView(row);
        }
        // Optional, two lines, 44dp: the desk writes a sentence when there is one worth writing.
        final EditText note = field(T("cancel_note_hint"), false);
        note.setSingleLine(false);
        note.setMinLines(2);
        note.setMaxLines(2);
        note.setMinHeight(dp(44));
        f.addView(note, lp(10));
        // 1.100: the line a failed write writes into, under the note. Hidden until there is one, so
        // the sheet never grows an empty row.
        final TextView errLine = tv("", 13, 0xFFC0392B, true);
        errLine.setVisibility(View.GONE);
        f.addView(errLine, lp(6));
        // 1.100 (Muse): the line the waiting state writes into, under the button. It is a state of
        // its own: nothing failed, the write is still on its way.
        // 1.100 (Muse): 12sp, muted, regular, opening at the start of the sheet - the wait is not
        // money and not an action, and a centred line is the one thing this sheet never does.
        final TextView waitLine = tv("", 12, MUTED, false);
        waitLine.setVisibility(View.GONE);
        f.addView(hint, lp(8));
        confirm.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (chosen[0] < 0 || busy) return;
                // 1.100: the sheet used to close before the write, so a failure left the desk with
                // no reason, no note and no idea: the cancel just did not happen. It stays open
                // until the write lands, and the button says what it is doing so a second tap
                // cannot fire a second cancel.
                busy = true;
                confirm.setEnabled(false);
                confirm.setText(T("cancelling"));
                confirm.setTextColor(0xFF9AA0A6);
                errLine.setVisibility(View.GONE);
                waitLine.setVisibility(View.GONE);
                final Runnable waiting = startWaiting(waitLine, null);
                final CloudStore.Done<Void> after = new CloudStore.Done<Void>() {
                    public void ok(Void x) {
                        stopWaiting(waiting);
                        busy = false;
                        dlg.dismiss();
                        toast(T("cancel_done"));
                        render();
                    }
                    public void fail(Exception e) {
                        stopWaiting(waiting);
                        waitLine.setVisibility(View.GONE);
                        busy = false;
                        confirm.setEnabled(true);
                        confirm.setText(T("confirm_cancellation"));
                        paint.run();
                        // 1.100: the same queue the guest uses. The reason, the note and the refund
                        // decision travel with it, so the cancel the desk asked for is the cancel
                        // that lands later - not a cancel with the reason missing.
                        if (CloudStore.offline(e)) {
                            Store.PendingCancel pc = new Store.PendingCancel();
                            pc.bookingId = k.id;
                            pc.desk = true;
                            pc.reasonKey = keys[chosen[0]];
                            pc.reason = T(keys[chosen[0]]);
                            pc.note = note.getText().toString().trim();
                            pc.refundChoice = refund;
                            pc.ts = System.currentTimeMillis();
                            store.addPendingCancel(pc);
                            dlg.dismiss();
                            toast(T("saved_will_sync"));
                            render();
                            return;
                        }
                        // A permission failure here is the booking having moved on while the sheet was
                        // open (used, no-show, cancelled elsewhere): telling the desk to try again
                        // would only loop, so it says what to do instead.
                        errLine.setText(T("err_permission".equals(errorKey(e))
                                ? "booking_changed_reopen" : "cancel_failed_retry"));
                        errLine.setVisibility(View.VISIBLE);
                    }
                };
                // 1.100: no connection at the press is a queued cancel, not a twenty-second wait.
                if (!onlineNow()) {
                    store.addPendingCancel(queuedCancel(k, true, keys[chosen[0]], T(keys[chosen[0]]),
                            note.getText().toString().trim(), refund));
                    stopWaiting(waiting);
                    dlg.dismiss();
                    toast(T("saved_will_sync"));
                    render();
                    return;
                }
                // One write, and the booking is still confirmed until it lands: the reason, the note
                // and the refund go together, so no cancel exists without its reason.
                store.adminCancel(k.id, keys[chosen[0]], T(keys[chosen[0]]),
                        refund, note.getText().toString().trim(), after);
            }
        });
        f.addView(confirm, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // Under the button, where the wait belongs: the button is the thing that is still working.
        f.addView(waitLine, lp(6));
        TextView back = tv(T("back"), 15, NAVY, true);
        back.setGravity(Gravity.CENTER);
        back.setPadding(0, dp(12), 0, dp(6));
        back.setMinHeight(dp(44));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        f.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        paint.run();
        dlg.show();
    }


    /** Give the trip details their own row so actions never squeeze the date or time. */
    void manageList(LinearLayout b) {
        Store.User u = store.session();
        int shown = 0;
        for (final Store.Trip t : store.trips()) {
            if (u != null && !adminUi() && !t.companyId.equals(u.email)) continue;
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setBackground(round(Color.WHITE, 16));
            c.setPadding(dp(12), dp(12), dp(12), dp(10));

            LinearLayout details = new LinearLayout(this);
            details.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout th = photo(t.photos().get(0), 64, 12, false);
            details.addView(th, new LinearLayout.LayoutParams(dp(74), dp(64)));
            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.setPadding(dp(10), 0, dp(10), 0);
            TextView name = tv(t.title(li), 15, INK, true);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            mid.addView(name, lp(0));
            mid.addView(tv(tripMoney(t) + "  \u00b7  " + T("per_person"), 13, NAVY, false), lp(2));
            List<Store.Departure> deps = store.departures(t.id);
            // The line answers "when does this trip next leave", not "when did the list start".
            long nowMs = System.currentTimeMillis();
            Store.Departure nextDep = null;
            long nextMs = Long.MAX_VALUE;
            for (Store.Departure d : deps) {
                java.util.Date dd = Dates.parse(d.start);
                if (dd == null) continue;
                if (dd.getTime() < nowMs) continue;
                if (dd.getTime() < nextMs) { nextMs = dd.getTime(); nextDep = d; }
            }
            String when = Dates.fmt(nextDep != null ? nextDep.start : (deps.isEmpty() ? t.date : deps.get(0).start), LN[li]);
            // On narrow screens allow the date to wrap, but keep the hour and AM/PM together.
            int dot = when.lastIndexOf("\u00b7");
            if (dot >= 0) when = when.substring(0, dot + 1) + " " + when.substring(dot + 1).trim().replace(' ', '\u00a0');
            mid.addView(tv(when, 12, MUTED, false), lp(3));
            // The same number the trip page shows for the next departure: seats, never a count of
            // departures dressed up as capacity.
            Store.Departure nd = null;
            for (Store.Departure d : deps) { if (nd == null || d.start.compareTo(nd.start) < 0) nd = d; }
            mid.addView(tv(nd == null ? T("no_departures_btn")
                    : String.format(java.util.Locale.US, T("dep_left"), nd.seatsLeft, Math.max(1, nd.seatsTotal)),
                    11, nd == null || nd.seatsLeft <= 0 ? MUTED : TEAL, false), lp(2));
            TextView state = tv(t.active ? T("visible") : T("hidden_tag"), 12,
                    t.active ? 0xFF157347 : 0xFF4A5560, true);
            state.setBackground(round(t.active ? 0xFFE6F0E9 : 0xFFF0EDE6, 8));
            state.setPadding(dp(8), dp(4), dp(8), dp(4));
            LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(-2, -2);
            stlp.topMargin = dp(4);
            mid.addView(state, stlp);
            if (rtl()) for (int i = 0; i < mid.getChildCount(); i++) {
                ((TextView) mid.getChildAt(i)).setGravity(Gravity.RIGHT);
            }
            details.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
            if (rtl()) mirrorRow(details);
            // M01: the glyph sits on the title row and the whole card opens the editor.
            TextView more = tv("\u22ef", 24, NAVY, true);
            more.setGravity(Gravity.CENTER);
            more.setContentDescription(T("trip_actions"));
            more.setOnClickListener(v -> showTripActions(t));
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dp(48), dp(48));
            if (rtl()) mp.rightMargin = dp(8); else mp.leftMargin = dp(8);
            details.addView(more, mp);
            c.addView(details, lp(0));
            tap(c, () -> { draftOpen = false; editTripId = t.id; screen = "publish"; render(); });
            b.addView(c, lp(12));
            shown++;
        }
        if (shown == 0) {
            // An empty list and a failed read look the same on screen; never blame the catalogue
            // for a read that never arrived.
            boolean failed = store.cloud != null && store.cloud.tripsFailed;
            b.addView(emptyState(R.drawable.ic_trips, T(failed ? "err_network" : "no_trips"),
                    T(failed ? "no_connection" : "tagline"), null, null), lp(10));
        }
    }


    /** Admin: mark one departure as run, or move it to a new time. Seats sold travel with a move. */
    void departuresDialog(final Store.Trip t) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(10), dp(20), dp(10));
        f.addView(tv(t.title(li), 20, NAVY, true));
        f.addView(tv(T("trip_status_note"), 12, MUTED, false), lp(4));
        final List<Store.Departure> deps = store.departures(t.id);
        if (deps.isEmpty()) f.addView(tv(T("dep_gone"), 13, MUTED, false), lp(10));
        for (final Store.Departure d : deps) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(9), 0, dp(9));
            TextView nm = tv(Dates.fmt(d.start, LN[li]) + (d.done ? "  \u00B7  " + T("dep_complete") : ""),
                    13, d.done ? MUTED : INK, true);
            row.addView(nm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView ok = actionPill(T("dep_complete"), GREENOK);
            ok.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (busy || d.done) return;
                    new android.app.AlertDialog.Builder(AuthScreens.this)
                            .setMessage(T("dep_complete") + " \u00B7 " + Dates.fmt(d.start, LN[li]))
                            .setPositiveButton(T("dep_complete"), new android.content.DialogInterface.OnClickListener() {
                                public void onClick(android.content.DialogInterface di, int w) {
                                    busy = true;
                                    store.cloud.completeDeparture(t.id, d.start, new CloudStore.Done<Void>() {
                                        public void ok(Void x) { busy = false; toast(T("dep_done_ok")); render(); }
                                        public void fail(Exception e) { busy = false; showError(e); }
                                    });
                                }
                            })
                            .setNegativeButton(T("cancel"), null).show();
                }
            });
            TextView mv = actionPill(T("dep_postpone"), 0xFFB7791F);
            mv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { postponeDialog(t, d); }
            });
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ap.leftMargin = dp(6);
            row.addView(ok);
            row.addView(mv, ap);
            if (rtl()) mirrorRow(row);
            f.addView(row);
        }
        ScrollView sc = new ScrollView(this);
        sc.addView(f);
        sheet(sc).show();
    }
}
