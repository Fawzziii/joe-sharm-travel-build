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

    View header() {
        boolean light = false;
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(14), dp(11), dp(12), dp(11));
        if (light) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(0xFFFFFFFF);
            h.setBackground(g);
            h.setElevation(dp(1));
        } else {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{NAVY, NAVY, NAVY});
            g.setCornerRadii(new float[]{0, 0, 0, 0, dp(18), dp(18), dp(18), dp(18)});
            h.setBackground(g);
            h.setElevation(dp(3));
        }

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.js_logo);
        logo.setAdjustViewBounds(true);
        LinearLayout.LayoutParams logoLp;
        LinearLayout chipBox = null;
        if (light) {
            logoLp = new LinearLayout.LayoutParams(dp(30), dp(22));
        } else {
            chipBox = new LinearLayout(this);
            chipBox.setGravity(Gravity.CENTER);
            chipBox.setBackground(round(0xFFFFFFFF, 10));
            chipBox.setPadding(dp(5), dp(4), dp(5), dp(4));
            chipBox.addView(logo, new LinearLayout.LayoutParams(dp(26), dp(19)));
            logoLp = new LinearLayout.LayoutParams(dp(36), dp(27));
        }

        TextView title = tv(business(), light ? 15 : 16, light ? NAVY : Color.WHITE, true);
        title.setLetterSpacing(0.02f);
        title.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = dp(10);
        tp.rightMargin = dp(8);

        ImageView globe = new ImageView(this);
        globe.setImageResource(R.drawable.ic_globe);
        globe.setColorFilter(light ? NAVY : Color.WHITE);
        GradientDrawable gb = new GradientDrawable();
        if (light) {
            gb.setColor(0x0F0A1F33);
            gb.setStroke(dp(1), 0x1A0A1F33);
        } else {
            gb.setColor(0x26FFFFFF);
            gb.setStroke(dp(1), 0x33FFFFFF);
        }
        gb.setCornerRadius(dp(19));
        globe.setBackground(gb);
        globe.setPadding(dp(9), dp(9), dp(9), dp(9));
        globe.setContentDescription(T("set_lang"));
        globe.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showLangMenu(v); }
        });
        LinearLayout.LayoutParams globeLp = new LinearLayout.LayoutParams(dp(38), dp(38));

        View dot = null;
        if ((store.cloud != null && store.session() != null) || dotForTest >= 0) {
            final boolean off = dotForTest >= 0 ? dotForTest == 2 : store.cloud.offline;
            final boolean syncing = dotForTest >= 0 ? dotForTest == 1 : !store.cloud.ready;
            dot = new View(this);
            dot.setBackground(round(off ? 0xFFD64545 : syncing ? 0xFFE8B02E : 0xFF2FB36D, 6));
            final String note = off ? T("offline_note") : syncing ? T("syncing_note") : T("synced_note");
            dot.setContentDescription(note);
            dot.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { toast(note); }
            });
        }
        View logoView = chipBox != null ? chipBox : logo;
        // Arabic mirrors the bar: globe first, then the title, then the logo on the far side.
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(12), dp(12));
        dotLp.leftMargin = dp(6); dotLp.rightMargin = dp(10);
        if (rtl()) {
            if (dot != null) h.addView(dot, dotLp);
            h.addView(globe, globeLp);
            h.addView(title, tp);
            h.addView(logoView, logoLp);
        } else {
            h.addView(logoView, logoLp);
            h.addView(title, tp);
            if (dot != null) h.addView(dot, dotLp);
            h.addView(globe, globeLp);
        }
        h.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        return h;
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
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        top.setPadding(dp(24), dp(welcome ? 10 : 8), dp(24), dp(4));
        FrameLayout badge = new FrameLayout(this);
        badge.setBackground(glass(0xFFFFFFFF, dp(30), 0xFFEDE6D6));
        ImageView lg = new ImageView(this);
        lg.setImageResource(R.drawable.js_logo);
        lg.setAdjustViewBounds(true);
        badge.addView(lg, new FrameLayout.LayoutParams(dp(welcome ? 84 : 54), dp(welcome ? 59 : 38), Gravity.CENTER));
        badge.setPadding(dp(16), dp(10), dp(16), dp(10));
        top.addView(badge, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView ttl = tv("Joe Sharm Travel", welcome ? 30 : 22, NAVY, true);
        ttl.setGravity(Gravity.CENTER);
        top.addView(ttl, lp(welcome ? 10 : 10));
        TextView sub = tv("forgot".equals(authMode) ? L4("Reset your password", "\u0421\u0431\u0440\u043e\u0441 \u043f\u0430\u0440\u043e\u043b\u044f", "Reimposta la password", "\u0625\u0639\u0627\u062f\u0629 \u062a\u0639\u064a\u064a\u0646 \u0643\u0644\u0645\u0629 \u0627\u0644\u0645\u0631\u0648\u0631") : welcome ? L4("All kinds of trips, booked in a tap", "\u0412\u0441\u0435 \u0432\u0438\u0434\u044b \u043f\u043e\u0435\u0437\u0434\u043e\u043a \u0432 \u043e\u0434\u043d\u043e \u043a\u0430\u0441\u0430\u043d\u0438\u0435", "Ogni tipo di gita, prenotata con un tocco", "\u0643\u0644 \u0623\u0646\u0648\u0627\u0639 \u0627\u0644\u0631\u062d\u0644\u0627\u062a \u0628\u0644\u0645\u0633\u0629 \u0648\u0627\u062d\u062f\u0629") : T("signup".equals(authMode) ? "auth_create" : "auth_back"), 15, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        if (!"signup".equals(authMode)) top.addView(sub, lp(welcome ? 6 : 2));
        b.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (welcome) {
            b.addView(new Fx.Sea(this, motion), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
        }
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
        String digits = d.replace("+", "");
        if (digits.isEmpty()) return "err_phone_empty";
        if (digits.length() < 8 || digits.length() > 15) return "err_phone_short";
        return "";
    }

    /** After a Google sign-in with no number on file: one field, then straight into the app. */
    void buildPhoneSheet(LinearLayout s) {
        s.addView(tv(T("phone_title"), 18, NAVY, true), lp(6));
        s.addView(tv(T("phone_note"), 13, MUTED, false), lp(8));
        final EditText phone = glassField(T("phone"), false, InputType.TYPE_CLASS_PHONE);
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
                        if (bkReturnAfterAuth) {
                            bkReturnAfterAuth = false;
                            String back = sp == null ? "" : sp.getString("bk_trip", "");
                            Store.Trip bt = back.isEmpty() ? null : store.trip(back);
                            if (bt != null) { openBooking(bt); return; }
                        }
                        screen = "home"; tab = 0; render(); maybeTour();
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
                if (bkReturnAfterAuth) {
                    bkReturnAfterAuth = false;
                    String back = sp == null ? "" : sp.getString("bk_trip", "");
                    Store.Trip bt = back.isEmpty() ? null : store.trip(back);
                    if (bt != null) { openBooking(bt); return; }
                }
                screen = "home"; tab = 0; render(); maybeTour();
            }
            public void fail(Exception e) {
                busy = false;
                setBusy(go, false, null);
                authFailed(textOf(email), e);
            }
        };
        if (signup) store.register(nm, textOf(email), textOf(pass), ph, d);
        else store.login(textOf(email), textOf(pass), d);
    }


    void buildAuthSheet(LinearLayout s, final boolean signup) {
        final EditText name = signup ? glassField(L4("Full name", "\u041f\u043e\u043b\u043d\u043e\u0435 \u0438\u043c\u044f", "Nome completo", "\u0627\u0644\u0627\u0633\u0645 \u0627\u0644\u0643\u0627\u0645\u0644"), false, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME | InputType.TYPE_TEXT_FLAG_CAP_WORDS) : null;
        final TextView nameErr = tv(L4("Please enter your first and last name.", "\u0412\u0432\u0435\u0434\u0438\u0442\u0435 \u0438\u043c\u044f \u0438 \u0444\u0430\u043c\u0438\u043b\u0438\u044e.", "Inserisci nome e cognome.", "\u0627\u0643\u062a\u0628 \u0627\u0644\u0627\u0633\u0645 \u0627\u0644\u0623\u0648\u0644 \u0648\u0627\u0633\u0645 \u0627\u0644\u0639\u0627\u0626\u0644\u0629."), 12, RED, false);
        nameErr.setVisibility(View.GONE);
        final EditText email = glassField(T("email"), false, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setAutofillHints(android.view.View.AUTOFILL_HINT_EMAIL_ADDRESS);
        final EditText pass = glassField(T("password"), true, InputType.TYPE_CLASS_TEXT);
        final EditText phone = signup ? glassField(T("phone"), false, InputType.TYPE_CLASS_PHONE) : null;
        final TextView phoneErr = tv(T("err_phone_empty"), 12, RED, false);
        phoneErr.setVisibility(View.GONE);
        pass.setAutofillHints(android.view.View.AUTOFILL_HINT_PASSWORD);
        email.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        pass.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        // A typed password is invisible by default; the tourist can check what they typed.
        final boolean[] shown = {false};
        final TextView eye = tv(T("show_pw"), 12, TEAL, true);
        eye.setPadding(dp(8), dp(8), dp(8), dp(8));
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
        if (signup) { s.addView(fieldCard(0, name), lp(0)); s.addView(nameErr, lp(4)); }
        s.addView(fieldCard(1, email), lp(signup ? 10 : 0));
        s.addView(emailErr, lp(4));
        s.addView(fieldCard(2, pass, eye), lp(10));
        s.addView(passErr, lp(4));
        if (signup) { s.addView(fieldCard(3, phone), lp(10)); s.addView(phoneErr, lp(4)); }
        if (!signup) {
            TextView fg = tv(T("auth_forgot"), 13, TEAL, true);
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
        s.addView(go, lp(12));
        LinearLayout orRow = new LinearLayout(this);
        orRow.setGravity(Gravity.CENTER_VERTICAL);
        View l1 = new View(this); l1.setBackgroundColor(0x22000000);
        View l2 = new View(this); l2.setBackgroundColor(0x22000000);
        TextView ot = tv(T("auth_or"), 12, MUTED, false);
        ot.setPadding(dp(10), 0, dp(10), 0);
        orRow.addView(l1, new LinearLayout.LayoutParams(0, dp(1), 1f));
        orRow.addView(ot);
        orRow.addView(l2, new LinearLayout.LayoutParams(0, dp(1), 1f));
        Button g = btn("G   " + T("auth_google"), Color.WHITE);
        g.setTextColor(INK);
        g.setBackground(glass(Color.WHITE, dp(16), 0x33000000));
        g.setOnClickListener(v -> startGoogle());
        s.addView(g, lp(10));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        TextView a = tv(T(signup ? "auth_have" : "auth_new") + " ", 14, MUTED, false);
        TextView c = tv(T(signup ? "auth_signin" : "auth_signup"), 14, TEAL, true);
        row.addView(a); row.addView(c);
        if (rtl()) mirrorRow(row);
        row.setPadding(0, dp(10), 0, dp(2));
        c.setOnClickListener(v -> { authMode = signup ? "signin" : "signup"; render(); });
        s.addView(row, lp(4));
        TextView guest = linkText(T("auth_guest"), MUTED);
        guest.setOnClickListener(v -> enterGuest());
        s.addView(guest, lp(0));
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

        TextView title = tv(T("verify_title"), 21, NAVY, true);
        title.setGravity(Gravity.CENTER);
        card.addView(title);

        TextView body = tv(T("verify_msg"), 13, MUTED, false);
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams mlp = lp(8);
        mlp.leftMargin = dp(6); mlp.rightMargin = dp(6);
        card.addView(body, mlp);

        if (email != null && !email.isEmpty()) {
            LinearLayout pill = new LinearLayout(this);
            pill.setOrientation(LinearLayout.VERTICAL);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(dp(14), dp(10), dp(14), dp(10));
            pill.setBackground(glass(0x66FFFFFF, dp(16), 0x33FFFFFF));
            TextView lab = tv(T("verify_sent_to"), 10, MUTED, false);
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
        go.setTextSize(16);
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

        TextView hint = tv(T("verify_hint"), 11, MUTED, false);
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

        final TextView skip = tv(T("tour_skip"), 16, MUTED, true);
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
        final TextView ttl = tv("", 28, NAVY, true);
        final TextView body = tv("", 16, MUTED, false);
        ttl.setGravity(Gravity.CENTER); body.setGravity(Gravity.CENTER);
        body.setLineSpacing(0, 1.15f);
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
            final int i = rtl() ? keys.length - 1 - n : n;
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
            TextView lbl = tv(navLabel(keys[i]), 10, on ? NAVY : MUTED, on);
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
                    if (i == tab) return;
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
        sup.addView(tv(T("support_chat"), 14, INK, true));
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
    void homeScreen(LinearLayout b) {
        Store.User u = store.session();
        if (u == null) { screen = store.cloud != null && store.cloud.hasAuth() ? "loading" : "login"; render(); return; }
        boolean staff = staffUi();
        if (!staff) {
            if (tab == 0) {
                homeGreeting(b);
                homeSearch(b);
                if (isGuest()) b.addView(guestLine(), lp(6));
                homeListSection(b);
                addWhatsAppHelp(b);
            } else if (tab == 1) {
                exploreScreen(b);
            } else if (tab == 2) {
                if (customerTabs()) { tabWordmark(b); tabTitle(b, T("nav_bookings")); } else b.addView(tv(T("nav_bookings"), 20, NAVY, true), lp(2));
                if (isGuest()) b.addView(guestCard(), lp(10)); else
                bookingsList(b);
            } else {
                settingsScreen(b);
            }
            return;
        }
        if (tab == 0) {
            homeGreeting(b);
            homeSearch(b);
            if (adminUi()) AdminExtra.todayPanel((MainActivity) this, b);
            homeListSection(b);
            if (adminUi()) AdminExtra.exportButton((MainActivity) this, b);
        } else if (tab == 1) {
            tabWordmark(b);
            tabTitle(b, T("manage_t"));
            // The trips are the work; support sits under them, not in front of them.
            manageList(b);
            addTripButton(b);
            supportInboxCard(b);
        } else if (tab == 2) {
            tabWordmark(b);
            tabTitle(b, adminUi() ? T("all_bookings") : T("nav_bookings"));
            bookingsList(b);
        } else if (tab == 3 && adminUi()) {
            tabWordmark(b);
            tabTitle(b, T("nav_reviews"));
            reviewsAdmin(b);
        } else {
            tabWordmark(b);
            profileScreen(b);
        }
    }

    /** Admin card: change the guide, support and cancellation numbers without a new app version. */
    void contactsEditor(LinearLayout b) {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("contacts_title"), 14, INK, true));
        c.addView(tv(T("contacts_hint"), 12, MUTED, false), lp(4));
        final java.util.Map<String, EditText> fs = new java.util.LinkedHashMap<String, EditText>();
        java.util.Map<String, String> cur = store.contacts();
        c.addView(tv(T("biz_name"), 12, MUTED, true), lp(10));
        final EditText bn = field(Store.DEFAULT_BUSINESS, false);
        bn.setText(cur.get("business"));
        c.addView(bn, lp(4));
        for (String r : Store.CONTACT_ROLES) {
            c.addView(tv(T("contact_" + r), 12, MUTED, true), lp(10));
            EditText e = field("+20...", false);
            e.setText(cur.get(r));
            e.setInputType(InputType.TYPE_CLASS_PHONE);
            e.setTextDirection(View.TEXT_DIRECTION_LTR);
            fs.put(r, e);
            c.addView(e, lp(4));
        }
        Button save = btn(T("contacts_save"), TEAL);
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
        c.addView(save, lp(14));
        b.addView(c, lp(10));
    }


    void confirmCancelBooking(final Store.Booking k, final boolean byAdmin) {
        if (busy) return;
        Store.Trip bt = store.trip(k.tripId);
        boolean freeCancel = bt != null && ("," + bt.am + ",").contains(",cancel,");
        if (!byAdmin && (!freeCancel || !Store.cancelAllowed(k))) {
            LinearLayout g = new LinearLayout(this);
            g.setOrientation(LinearLayout.VERTICAL);
            g.setPadding(dp(20), dp(18), dp(20), 0);
            g.addView(tv(T("cancel_book"), 17, NAVY, true));
            g.addView(tv(T("cancel_paid_contact"), 13, MUTED, false), lp(6));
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
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), 0);
        f.addView(tv(T("cancel_book"), 17, NAVY, true));
        f.addView(tv(T("cancel_book_q"), 13, MUTED, false), lp(6));
        if (!byAdmin) contactBlock(f, "cancel", String.format(T("cancel_wa_msg"), k.code, k.title));
        final Dialog dlg = sheet(f);
        f.addView(dialogActions(T("cancel_book"), RED, T("keep_booking"), new Runnable() {
            public void run() {
                dlg.dismiss();
                if (busy) return;
                busy = true;
                CloudStore.Done<Void> d = new CloudStore.Done<Void>() {
                    public void ok(Void x) { busy = false; toast(T("cancel_done")); render(); }
                    public void fail(Exception e) { busy = false; showError(e); }
                };
                if (byAdmin) store.adminCancel(k.id, d); else store.cancel(k.id, d);
            }
        }, dlg));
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
            TextView name = tv(t.title(li), 14, INK, true);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            mid.addView(name, lp(0));
            List<Store.Departure> deps = store.departures(t.id);
            String when = Dates.fmt(deps.isEmpty() ? t.date : deps.get(0).start, LN[li]);
            // On narrow screens allow the date to wrap, but keep the hour and AM/PM together.
            int dot = when.lastIndexOf("\u00b7");
            if (dot >= 0) when = when.substring(0, dot + 1) + " " + when.substring(dot + 1).trim().replace(' ', '\u00a0');
            mid.addView(tv(when, 11, MUTED, false), lp(3));
            // The same number the trip page shows for the next departure: seats, never a count of
            // departures dressed up as capacity.
            Store.Departure nd = null;
            for (Store.Departure d : deps) { if (nd == null || d.start.compareTo(nd.start) < 0) nd = d; }
            mid.addView(tv(nd == null ? T("no_departures_btn")
                    : String.format(java.util.Locale.US, T("dep_left"), nd.seatsLeft, Math.max(1, nd.seatsTotal)),
                    11, nd == null || nd.seatsLeft <= 0 ? MUTED : TEAL, false), lp(2));
            mid.addView(tv(t.active ? T("visible") : T("hidden_tag"), 11,
                    t.active ? GREEN_TXT : 0xFFB3412A, true), lp(3));
            if (rtl()) for (int i = 0; i < mid.getChildCount(); i++) {
                ((TextView) mid.getChildAt(i)).setGravity(Gravity.RIGHT);
            }
            details.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));
            if (rtl()) mirrorRow(details);
            c.addView(details, lp(0));
            tap(details, () -> { draftOpen = false; curTrip = t.id; screen = "trip"; render(); });

            LinearLayout actions = new LinearLayout(this);
            Button edit = btnOutline(T("edit"), TEAL);
            edit.setOnClickListener(v -> { draftOpen = false; editTripId = t.id; screen = "publish"; render(); });
            Button more = btnOutline(T("trip_actions"), NAVY);
            more.setOnClickListener(v -> showTripActions(t));
            actions.addView(edit, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (rtl()) mp.rightMargin = dp(8); else mp.leftMargin = dp(8);
            actions.addView(more, mp);
            if (rtl()) mirrorRow(actions);
            c.addView(actions, lp(8));
            b.addView(c, lp(10));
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
        f.addView(tv(t.title(li), 17, NAVY, true));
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
