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
 * The tourist side: home, explore and filters, trip cards, the trip page and the custom date and time pickers.
 */
abstract class TouristScreens extends AuthScreens {
    abstract void render();


    /** Profile and account: who is signed in, the language, the currency and the way out. */
    /** First of the two confirmations before an account is deleted. */
    void confirmDeleteAccount() {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), dp(4));
        f.addView(tv(T("delete_q1"), 20, NAVY, true));
        TextView body = tv(T("delete_account_long"), 15, INK, false);
        f.addView(body, lp(12));
        final Dialog dlg = cardDialog(f);
        Button del = btn(T("delete_yes"), RED);
        del.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            dlg.dismiss(); confirmDeleteAccountAgain();
        } });
        f.addView(del, new LinearLayout.LayoutParams(-1, dp(56)));
        Button keep = btnOutline(T("keep_my_account"), NAVY);
        keep.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); } });
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(-1, dp(48));
        klp.topMargin = dp(10); klp.bottomMargin = dp(8);
        f.addView(keep, klp);
        dlg.show();
    }


    /** The second confirmation: this is the press that deletes the account. */
    void confirmDeleteAccountAgain() {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), dp(4));
        f.addView(tv(T("delete_q2"), 20, RED, true));
        final Dialog dlg = cardDialog(f);
        f.addView(dialogActions(T("delete_yes"), RED, T("cancel"), new Runnable() {
            public void run() { dlg.dismiss(); runDeleteAccount(); }
        }, dlg));
        dlg.show();
    }


    /** Runs the deletion, then leaves the app signed out with a plain confirmation. */
    void runDeleteAccount() {
        if (busy) return;
        busy = true;
        toast(T("deleting"));
        store.deleteAccount(new CloudStore.Done<Void>() {
            public void ok(Void v) {
                busy = false;
                store.logout();
                authMode = "welcome";
                screen = "login";
                render();
                toast(T("delete_done"));
            }
            public void fail(Exception e) {
                busy = false;
                if (e != null && "RECENT_LOGIN".equals(e.getMessage())) {
                    // Auth refused the delete because the sign-in was too old. The worker request
                    // is already written, so the account is not half-deleted: sign out and say so.
                    store.logout();
                    authMode = "welcome";
                    screen = "login";
                    render();
                    toast(T("delete_recent_login"));
                    return;
                }
                showError(e, new Runnable() { public void run() { runDeleteAccount(); } });
            }
        });
    }


    void settingsScreen(LinearLayout b) {
        Store.User u = store.session();
        final int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        if (customerSettings()) {
            // A19-01: the Account tab gets the same 24sp page title the other tabs have.
            TextView pageTitle = tv(L4("Account", "\u0410\u043a\u043a\u0430\u0443\u043d\u0442", "Account", "\u0627\u0644\u062d\u0633\u0627\u0628"), 24, NAVY, true);
            pageTitle.setPaddingRelative(dp(20), 0, dp(20), 0);
            pageTitle.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
            b.addView(pageTitle, lp(24));
        }

        LinearLayout idc = whiteCard(20);
        if (isGuest()) {
            // A19-08: a profile block, not a card: avatar, name, one line and an outline press.
            LinearLayout prof = new LinearLayout(this);
            prof.setOrientation(LinearLayout.VERTICAL);
            prof.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout av = new LinearLayout(this);
            av.setGravity(Gravity.CENTER);
            av.setBackground(round(0xFFF3EEE1, 32));
            av.addView(vicon(R.drawable.ic_person, NAVY, 28), new LinearLayout.LayoutParams(dp(28), dp(28)));
            prof.addView(av, new LinearLayout.LayoutParams(dp(64), dp(64)));
            TextView nm = tv(L4("Guest", "\u0413\u043e\u0441\u0442\u044c", "Ospite", "\u0636\u064a\u0641"), 20, NAVY, true);
            nm.setGravity(Gravity.CENTER);
            prof.addView(nm, lp(12));
            TextView st = tv(L4("Browsing without an account", "\u0411\u0435\u0437 \u0430\u043a\u043a\u0430\u0443\u043d\u0442\u0430", "Senza account", "\u0628\u062a\u062a\u0635\u0641\u0651\u062d \u0645\u0646 \u063a\u064a\u0631 \u062d\u0633\u0627\u0628"), 13, 0xFF4A5560, false);
            st.setGravity(Gravity.CENTER);
            prof.addView(st, lp(2));
            TextView si = tv(T("auth_signin"), 15, NAVY, true);
            si.setGravity(Gravity.CENTER);
            GradientDrawable og = new GradientDrawable();
            og.setColor(Color.WHITE);
            og.setCornerRadius(dp(16));
            og.setStroke(dp(1), 0xFFEDE6D6);
            si.setBackground(og);
            tap(si, new Runnable() { public void run() { promptSignIn(); } });
            LinearLayout.LayoutParams silp = new LinearLayout.LayoutParams(dp(160), dp(48));
            silp.topMargin = dp(16);
            prof.addView(si, silp);
            idc.addView(prof);
        } else if (u != null) {
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            String showNm = friendlyName(u.name);
            if (showNm.isEmpty()) showNm = friendlyName(u.email);
            android.view.View av = avatar(u.photo, showNm, 44);
            top.addView(av, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout tt = new LinearLayout(this);
            tt.setOrientation(LinearLayout.VERTICAL);
            String dnm = friendlyName(u.name);
            // A name that is really an address, or carries digits, is not a name to greet.
            if (dnm.contains("@") || dnm.matches(".*\\d.*")) dnm = "";
            if (dnm.isEmpty()) dnm = T("home_hello");
            TextView nmv = tv(dnm, 20, NAVY, true);
            nmv.setMaxLines(2);
            nmv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tt.addView(nmv);
            // The address is the account: show all of it, on two lines if it needs them.
            TextView emv = tv(u.email, 12, MUTED, false);
            emv.setMaxLines(2);
            emv.setEllipsize(null);
            tt.addView(emv, lp(3));
            LinearLayout.LayoutParams ttlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (rtl()) ttlp.rightMargin = dp(12); else ttlp.leftMargin = dp(12);
            top.addView(tt, ttlp);
            top.addView(chip(T("r_" + u.role), 0x1AC8A24A, NAVY, 11));
            if (rtl()) mirrorRow(top);
            idc.addView(top);
        }
        b.addView(idc, lp(12));

        LinearLayout lc = whiteCard(20);
        lc.addView(tv(L4("Language", "\u042f\u0437\u044b\u043a", "Lingua", "\u0627\u0644\u0644\u063a\u0629"), 15, NAVY, true));
        langRow(lc);
        b.addView(lc, lp(10));


        LinearLayout rc = whiteCard(20);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(tv(T("set_reminders"), 15, INK, true));
        txt.addView(tv(T("set_reminder_sub"), 12, MUTED, false), lp(3));
        row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // A19-06: a 48x28 switch drawn in the app's own palette, not the platform switch.
        final boolean[] onState = {sp.getBoolean("reminders", true)};
        final android.widget.FrameLayout sw = new android.widget.FrameLayout(this);
        final View thumb = new View(this);
        GradientDrawable tg = new GradientDrawable();
        tg.setShape(GradientDrawable.OVAL);
        tg.setColor(Color.WHITE);
        thumb.setBackground(tg);
        final Runnable paintSw = new Runnable() { public void run() {
            GradientDrawable tr = new GradientDrawable();
            tr.setCornerRadius(dp(14));
            tr.setColor(onState[0] ? NAVY : 0xFFEDE6D6);
            sw.setBackground(tr);
            android.widget.FrameLayout.LayoutParams tp = new android.widget.FrameLayout.LayoutParams(
                    dp(24), dp(24), Gravity.CENTER_VERTICAL | (onState[0] ? Gravity.RIGHT : Gravity.LEFT));
            tp.leftMargin = dp(2); tp.rightMargin = dp(2);
            thumb.setLayoutParams(tp);
        } };
        sw.addView(thumb, new android.widget.FrameLayout.LayoutParams(dp(24), dp(24)));
        paintSw.run();
        final android.content.Context remCtx = this;
        sw.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            onState[0] = !onState[0];
            sp.edit().putBoolean("reminders", onState[0]).apply();
            // Off means off: the alarms already set are cancelled, not only the ones not set yet.
            if (onState[0]) Reminder.sync(remCtx, store.bookings(), T("reminder_title"), T("pickup"));
            else Reminder.cancelAll(remCtx);
            paintSw.run();
        } });
        row.addView(sw, new LinearLayout.LayoutParams(dp(48), dp(28)));
        if (rtl()) mirrorRow(row);
        rc.addView(row);
        b.addView(rc, lp(10));

        Extras.referralCard((MainActivity) this, b);
        b.addView(tourCard(), lp(10));

        // Help is its own card: the support thread and the questions, both one row away.
        if (!staffUi()) {
            LinearLayout help = whiteCard(20);
            help.addView(tv(T("help"), 15, INK, true));
            help.addView(hairline(), lp(8));
            help.addView(navRow(R.drawable.ic_mail, T("chat_with_us"), "", supportHasNew(), new Runnable() {
                public void run() { screen = "support"; render(); }
            }));
            help.addView(hairline());
            help.addView(navRow(0, T("faq_title"), new Runnable() {
                public void run() { screen = "faq"; render(); }
            }));
            b.addView(help, lp(12));
        }

        LinearLayout ac = whiteCard(20);
        ac.addView(tv(T("set_app"), 15, INK, true));
        // A19-09: the version is its own centred line, not "App - Version ...".
        TextView ver = tv("Version " + BuildConfig.VERSION_NAME, 13, 0xFF4A5560, false);
        ver.setGravity(Gravity.CENTER);
        ac.addView(ver, lp(24));
        legalLinks(ac);
        b.addView(ac, lp(10));

        // Sign out and delete live at the very bottom, away from anything a thumb reaches by habit.
        if (u != null && !isGuest()) {
            LinearLayout end = whiteCard(16);
            TextView out = tv(T("sign_out"), 15, 0xFFC0392B, false);
            out.setCompoundDrawablePadding(dp(12));
            end.addView(out, lp(4));
            out.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { store.logout(); authMode = "welcome"; screen = "login"; render(); }
            });
            end.addView(hairline(), lp(8));
            TextView del = tv(T("delete_my_account"), 15, 0xFFC0392B, true);
            end.addView(del, lp(12));
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { confirmDeleteAccount(); }
            });
            end.addView(tv(T("delete_account_note"), 13, MUTED, false), lp(4));
            b.addView(end, lp(12));
        }
    }


    void profileScreen(LinearLayout b) {
        Store.User u = store.session();
        if (u == null) { screen = "login"; render(); return; }
        TextView pttl = tv(T("nav_profile"), 24, NAVY, true);
        // A tab screen has no back arrow to hold the margin open, so the title carries it itself,
        // on the side the language starts from. Without this the first letter sits on the glass.
        pttl.setPaddingRelative(dp(20), 0, dp(20), 0);
        pttl.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        b.addView(pttl, lp(14));
        LinearLayout c1 = (LinearLayout) card(16);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        String pn = friendlyName(u.name);
        if (pn.isEmpty()) pn = friendlyName(u.email);
        if (pn.isEmpty()) pn = u.email;
        // The account screen drew a letter even when the Google photo was already loaded on the
        // home screen. Same avatar function as the home greeting, so the photo shows here too.
        android.view.View av = avatar(u.photo, pn, 56);
        // The photo is the tourist's own choice: tapping the circle offers the camera and the
        // gallery, and neither is required - without them the Google photo and the letter stay.
        av.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { avatarSheet(); }
        });
        top.addView(av, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout tt = new LinearLayout(this);
        tt.setOrientation(LinearLayout.VERTICAL);
        tt.setPadding(dp(14), 0, 0, 0);
        TextView pnv = tv(pn, 15, INK, true);
        // Two lines before anything is cut: "Fawzi..." told the admin nothing about whose account this is.
        pnv.setSingleLine(false);
        pnv.setMaxLines(2);
        pnv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tt.addView(pnv);
        // The address wraps at the @ instead of being cut: a half-shown email is not an address.
        TextView pev = tv(u.email == null ? "" : u.email.replace("@", "@\u200B"), 12, MUTED, false);
        pev.setSingleLine(false);
        pev.setMaxLines(2);
        pev.setEllipsize(android.text.TextUtils.TruncateAt.END);
        pev.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        tt.addView(pev, lp(2));
        // A role is a small badge, not a bar: 24dp tall, 12sp, hugging its own words.
        TextView roleBadge = tv(T("r_" + u.role), 12, NAVY, true);
        roleBadge.setBackground(round(0x1AC8A24A, 8));
        roleBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
        LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(-2, dp(24));
        rblp.topMargin = dp(6);
        tt.addView(roleBadge, rblp);
        // The column takes the rest of the card: without the weight it measured at wrap-content
        // inside a fixed-width row and both lines were clipped by the avatar's box.
        top.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c1.addView(top);
        b.addView(c1, lp(12));

        if (u.blocked) {
            LinearLayout cb = (LinearLayout) card(16);
            cb.addView(tv(T("blocked_note"), 13, RED, true));
            b.addView(cb, lp(10));
        }
        LinearLayout c2 = (LinearLayout) card(16);
        c2.addView(tv(T("set_lang"), 15, INK, true));
        langRow(c2);
        b.addView(c2, lp(10));

        if (adminUi()) statsCard(b);
        // Notifications and the contact numbers now live in the app settings, where the rest of the
        // configuration already is. The tab keeps users, guides, broadcast and about.
        if (adminUi()) AdminExtra.appSettingsRow((MainActivity) this, b);
        if (adminUi()) AdminExtra.usersCard((MainActivity) this, b);
        if (adminUi()) AdminExtra.guidesCard((MainActivity) this, b);
        if (adminUi()) AdminExtra.broadcastCard((MainActivity) this, b);
        if (adminUi()) AdminExtra.bestSellers((MainActivity) this, b);

        quickLinksCard(b);
        pushDiagCard(b);
        if (adminUi()) devicesCard(b);
        notifCard(b);

        if (!staffUi()) {
            LinearLayout cs = (LinearLayout) card(16);
            cs.addView(tv(T("support_title"), 15, INK, true));
            contactBlock(cs, "support", "");
            contactBlock(cs, "guide", "");
            b.addView(cs, lp(10));
        }
        if (adminUi()) AdminExtra.supportInbox((MainActivity) this, b);
        securityCard(b);
        aboutCard(b);

        LinearLayout c3 = (LinearLayout) card(16);
        TextView out = tv(T("sign_out"), 15, RED, true);
        out.setPadding(0, dp(6), 0, dp(6));
        out.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                store.logout();
                // Signing out always lands on the welcome step: never a field that needs a session.
                authMode = "welcome";
                bkReturnAfterAuth = false;
                screen = "login";
                render();
            }
        });
        c3.addView(out);
        b.addView(tourCard(), lp(10));
        b.addView(c3, lp(10));
    }


    /**
     * The phones signed in to this account. The cap is ten, and the device being held is never the
     * one offered for removal: dropping your own phone by mistake leaves you with no notifications
     * and no obvious way to find out why.
     */
    void devicesCard(LinearLayout b) {
        final LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("notif_devices"), 15, INK, true));
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        c.addView(list, lp(4));
        // Removing a row is not access control, and saying so here is the difference between a desk
        // that understands the limit and one that believes it revoked a phone.
        TextView note = tv(T("device_remove_note"), 11, 0xFF4A5560, false);
        note.setVisibility(View.GONE);
        c.addView(note, lp(10));
        b.addView(c, lp(10));
        if (store.cloud == null) return;
        final String mine = store.cloud.thisDeviceKey();
        store.cloud.devices(new CloudStore.Done<java.util.List<java.util.Map<String,Object>>>() {
            public void ok(java.util.List<java.util.Map<String,Object>> devs) {
                list.removeAllViews();
                int n = devs.size();
                int cap = store.cloud.adminDeviceCap();
                list.addView(tv(n + " " + T("notif_devices_of") + " " + cap, 12, MUTED, false), lp(4));
                if (n >= cap) list.addView(tv(T("notif_devices_full"), 12, 0xFF4A5560, true), lp(6));
                // This phone first, then the most recently used: the oldest row is the one the desk
                // is looking for, and it belongs at the bottom.
                java.util.Collections.sort(devs, new java.util.Comparator<java.util.Map<String,Object>>() {
                    public int compare(java.util.Map<String,Object> x, java.util.Map<String,Object> y) {
                        boolean mx = String.valueOf(x.get("id")).equals(mine);
                        boolean my = String.valueOf(y.get("id")).equals(mine);
                        if (mx != my) return mx ? -1 : 1;
                        return Long.compare(num(y.get("ts")), num(x.get("ts")));
                    }
                });
                for (java.util.Map<String,Object> d : devs) {
                    final String id = String.valueOf(d.get("id"));
                    final boolean me = id.equals(mine);
                    final String nm = String.valueOf(d.get("name"));
                    LinearLayout row = new LinearLayout(TouristScreens.this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    LinearLayout col = new LinearLayout(TouristScreens.this);
                    col.setOrientation(LinearLayout.VERTICAL);
                    col.addView(tv(nm, 14, INK, me));
                    long at = num(d.get("ts"));
                    long added = num(d.get("addedAt"));
                    String sys = d.get("sysName") == null ? "" : String.valueOf(d.get("sysName"));
                    LinearLayout facts = new LinearLayout(TouristScreens.this);
                    facts.setOrientation(LinearLayout.HORIZONTAL);
                    if (added > 0) {
                        facts.addView(tv(String.format(java.util.Locale.US, T("device_added"),
                                Dates.ts(added, LN[li])), 11, 0xFF4A5560, false));
                    }
                    String used = me ? T("notif_devices_this")
                            : (at <= 0 ? "" : String.format(java.util.Locale.US, T("device_used"),
                                android.text.format.DateUtils.getRelativeTimeSpanString(
                                        at, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS).toString()));
                    if (!used.isEmpty()) {
                        if (facts.getChildCount() > 0) facts.addView(tv("  \u00b7  ", 11, 0xFF4A5560, false));
                        facts.addView(tv(used, 11, 0xFF4A5560, false));
                    }
                    if (facts.getChildCount() > 0) col.addView(facts, lp(2));
                    // The system name stays visible under a name the desk typed, so two phones with
                    // the same nickname can still be told apart.
                    if (!sys.isEmpty() && !sys.equals(nm)) col.addView(tv(sys, 11, MUTED, false), lp(2));
                    row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    TextView more = tv("\u22ef", 18, MUTED, true);
                    more.setPadding(dp(10), dp(4), dp(10), dp(4));
                    more.setMinWidth(dp(44));
                    more.setGravity(Gravity.CENTER);
                    more.setContentDescription(T("device_rename"));
                    more.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { renameDeviceSheet(id, nm); }
                    });
                    row.addView(more);
                    if (!me) {
                        TextView rm = tv(T("notif_device_remove"), 13, RED, true);
                        rm.setPadding(dp(10), dp(6), 0, dp(6));
                        rm.setOnClickListener(new View.OnClickListener() {
                            public void onClick(View v) { confirmRemoveDevice(id); }
                        });
                        row.addView(rm);
                        note.setVisibility(View.VISIBLE);
                    }
                    list.addView(row, lp(8));
                }
            }
            public void fail(Exception e) {
                list.removeAllViews();
                list.addView(tv(T("load_failed"), 12, RED, true), lp(4));
            }
        });
    }

    static long num(Object o) { return o instanceof Number ? ((Number) o).longValue() : 0L; }

    /** Removing says what it does and what it cannot do, in the same sentence. */
    void confirmRemoveDevice(final String id) {
        final Dialog dlg = new Dialog(this);
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), dp(12));
        f.addView(tv(T("notif_device_remove"), 20, NAVY, true));
        f.addView(tv(T("device_remove_q"), 14, INK, false), lp(8));
        Button yes = btn(T("device_yes"), RED);
        yes.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dlg.dismiss();
                if (store.cloud == null) return;
                store.cloud.removeDevice(id, new CloudStore.Done<Void>() {
                    public void ok(Void v2) { render(); }
                    public void fail(Exception e) { toast(T("load_failed")); }
                });
            }
        });
        f.addView(yes, lp(18));
        Button back = btn(T("back"), MUTED);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); } });
        f.addView(back, lp(8));
        dlg.setContentView(f);
        dlg.show();
    }

    /** The last resort: only when the system name repeats. The system name stays under it. */
    void renameDeviceSheet(final String id, String current) {
        final Dialog dlg = new Dialog(this);
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), dp(12));
        f.addView(tv(T("device_rename"), 20, NAVY, true));
        final EditText e = field(T("device_name_hint"), false);
        e.setText(current);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
        f.addView(e, lp(10));
        Button save = btn(T("cfg_save"), CORAL);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String v2 = e.getText().toString().trim();
                if (v2.isEmpty() || store.cloud == null) return;
                dlg.dismiss();
                store.cloud.renameDevice(id, v2, new CloudStore.Done<Void>() {
                    public void ok(Void x) { render(); }
                    public void fail(Exception e2) { toast(T("load_failed")); }
                });
            }
        });
        f.addView(save, lp(16));
        Button back = btn(T("back"), MUTED);
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { dlg.dismiss(); } });
        f.addView(back, lp(8));
        dlg.setContentView(f);
        dlg.show();
    }

    /** One card that tells the user, and support, whether pushes can reach this phone. */
    void pushDiagCard(LinearLayout b) {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(L4("Notification check", "\u041f\u0440\u043e\u0432\u0435\u0440\u043a\u0430 \u0443\u0432\u0435\u0434\u043e\u043c\u043b\u0435\u043d\u0438\u0439", "Controllo notifiche", "\u0641\u062d\u0635 \u0627\u0644\u0625\u0634\u0639\u0627\u0631\u0627\u062a"), 15, INK, true));
        boolean perm = Notif.canPost((MainActivity) this);
        boolean sysOn = perm;
        boolean chanOn = true;
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                sysOn = nm.areNotificationsEnabled();
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    android.app.NotificationChannel ch = nm.getNotificationChannel(Notif.CH_BOOKING);
                    if (ch != null && ch.getImportance() == android.app.NotificationManager.IMPORTANCE_NONE) chanOn = false;
                }
            }
        } catch (Throwable ignore) { }
        boolean on = perm && sysOn && chanOn;
        boolean tok = !sp.getString("fcm_sent", "").isEmpty();
        String role = sp.getString("role", "");
        String roleTxt = "admin".equals(role) ? "admin" : "tourist".equals(role) ? "tourist" : "-";
        c.addView(tv(L4("Notifications: ", "\u0423\u0432\u0435\u0434\u043e\u043c\u043b\u0435\u043d\u0438\u044f: ", "Notifiche: ", "\u0627\u0644\u0625\u0634\u0639\u0627\u0631\u0627\u062a: ")
                + (on ? L4("on", "\u0432\u043a\u043b\u044e\u0447\u0435\u043d\u044b", "attive", "\u0645\u0641\u0639\u0651\u0644\u0629")
                      : L4("off", "\u0432\u044b\u043a\u043b\u044e\u0447\u0435\u043d\u044b", "disattivate", "\u0645\u0642\u0641\u0648\u0644\u0629")), 13, on ? INK : RED, false), lp(6));
        c.addView(tv(L4("Token: ", "\u0422\u043e\u043a\u0435\u043d: ", "Token: ", "\u0627\u0644\u062a\u0648\u0643\u0646: ")
                + (tok ? L4("registered", "\u0437\u0430\u0440\u0435\u0433\u0438\u0441\u0442\u0440\u0438\u0440\u043e\u0432\u0430\u043d", "registrato", "\u0645\u0633\u062c\u0651\u0644")
                       : L4("not registered", "\u043d\u0435 \u0437\u0430\u0440\u0435\u0433\u0438\u0441\u0442\u0440\u0438\u0440\u043e\u0432\u0430\u043d", "non registrato", "\u0644\u0627")), 13, tok ? INK : RED, false), lp(2));
        c.addView(tv(L4("Account type: ", "\u0422\u0438\u043f: ", "Tipo account: ", "\u0646\u0648\u0639 \u0627\u0644\u062d\u0633\u0627\u0628: ") + roleTxt, 13, MUTED, false), lp(2));
        String crash = sp.getString("last_crash", "");
        String restart = crash.isEmpty() ? sp.getString("last_launch", "") : crash;
        if (restart.length() > 170) restart = restart.substring(0, 170);
        if (restart.isEmpty()) restart = L4("none", "\u043d\u0435\u0442", "nessuna", "\u0644\u0627 \u064a\u0648\u062c\u062f");
        c.addView(tv(L4("Last restart: ", "\u041f\u043e\u0441\u043b\u0435\u0434\u043d\u0438\u0439 \u043f\u0435\u0440\u0435\u0437\u0430\u043f\u0443\u0441\u043a: ", "Ultimo riavvio: ", "\u0622\u062e\u0631 \u0625\u0639\u0627\u062f\u0629 \u062a\u0634\u063a\u064a\u0644: ") + restart, 12, MUTED, false), lp(2));
        if (!perm) c.addView(tv(L4("Permission is off.", "\u0420\u0430\u0437\u0440\u0435\u0448\u0435\u043d\u0438\u0435 \u043e\u0442\u043a\u043b\u044e\u0447\u0435\u043d\u043e.", "Permesso disattivato.", "\u0627\u0644\u0625\u0630\u0646 \u0645\u0642\u0641\u0648\u0644."), 12, MUTED, false), lp(2));
        else if (!sysOn) c.addView(tv(L4("Blocked in phone settings.", "\u0417\u0430\u0431\u043b\u043e\u043a\u0438\u0440\u043e\u0432\u0430\u043d\u043e \u0432 \u043d\u0430\u0441\u0442\u0440\u043e\u0439\u043a\u0430\u0445.", "Bloccate nelle impostazioni.", "\u0645\u062d\u0638\u0648\u0631\u0629 \u0645\u0646 \u0625\u0639\u062f\u0627\u062f\u0627\u062a \u0627\u0644\u0647\u0627\u062a\u0641."), 12, MUTED, false), lp(2));
        else if (!chanOn) c.addView(tv(L4("Booking channel is off.", "\u041a\u0430\u043d\u0430\u043b \u0431\u0440\u043e\u043d\u0438\u0440\u043e\u0432\u0430\u043d\u0438\u0439 \u043e\u0442\u043a\u043b\u044e\u0447\u0435\u043d.", "Canale prenotazioni disattivato.", "\u0642\u0646\u0627\u0629 \u0627\u0644\u062d\u062c\u0648\u0632\u0627\u062a \u0645\u0642\u0641\u0648\u0644\u0629."), 12, MUTED, false), lp(2));
        Button open = btn(L4("Open notification settings", "\u041e\u0442\u043a\u0440\u044b\u0442\u044c \u043d\u0430\u0441\u0442\u0440\u043e\u0439\u043a\u0438 \u0443\u0432\u0435\u0434\u043e\u043c\u043b\u0435\u043d\u0438\u0439", "Apri impostazioni notifiche", "\u0641\u062a\u062d \u0625\u0639\u062f\u0627\u062f\u0627\u062a \u0627\u0644\u0625\u0634\u0639\u0627\u0631\u0627\u062a"), NAVY);
        open.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    android.content.Intent i = new android.content.Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                            .putExtra("android.provider.extra.APP_PACKAGE", getPackageName());
                    startActivity(i);
                } catch (Throwable e) {
                    try {
                        startActivity(new android.content.Intent("android.settings.APPLICATION_DETAILS_SETTINGS",
                                android.net.Uri.parse("package:" + getPackageName())));
                    } catch (Throwable ignore) { }
                }
            }
        });
        c.addView(open, lp(8));
        b.addView(c, lp(12));
    }


    void reviewsAdmin(LinearLayout b) {
        List<Store.Review> all = store.reviewsAll();
        // One screen with an optional trip filter: no chip means every review, a chip means one trip.
        if (!reviewsTripId.isEmpty()) {
            Store.Trip only = store.trip(reviewsTripId);
            LinearLayout chipRow = new LinearLayout(this);
            chipRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView chip = tv((only == null ? "" : only.title(li)) + "  \u00d7", 12, TEAL, true);
            chip.setBackground(round(0x1FC8A24A, 12));
            chip.setPadding(dp(10), dp(7), dp(10), dp(7));
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { reviewsTripId = ""; render(); }
            });
            chipRow.addView(chip);
            b.addView(chipRow, lp(10));
        } else {
            java.util.LinkedHashMap<String, String> withReviews = new java.util.LinkedHashMap<String, String>();
            for (Store.Review r : all) {
                if (withReviews.containsKey(r.tripId)) continue;
                Store.Trip t = store.trip(r.tripId);
                if (t != null) withReviews.put(r.tripId, t.title(li));
            }
            if (!withReviews.isEmpty()) {
                android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout chipRow = new LinearLayout(this);
                chipRow.setGravity(Gravity.CENTER_VERTICAL);
                for (java.util.Map.Entry<String, String> e : withReviews.entrySet()) {
                    final String tripId = e.getKey();
                    TextView chip = tv(e.getValue(), 12, TEAL, true);
                    chip.setBackground(round(0x1FC8A24A, 12));
                    chip.setPadding(dp(10), dp(7), dp(10), dp(7));
                    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
                    cp.rightMargin = dp(6);
                    chip.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { reviewsTripId = tripId; render(); }
                    });
                    chipRow.addView(chip, cp);
                }
                hs.addView(chipRow);
                b.addView(hs, lp(10));
            }
        }
        int shown = 0;
        for (final Store.Review r : all) {
            if (!reviewsTripId.isEmpty() && !reviewsTripId.equals(r.tripId)) continue;
            Store.Trip t = store.trip(r.tripId);
            LinearLayout c = (LinearLayout) card(14);
            // Part 1: who and how many stars.
            c.addView(tv(r.name, 15, INK, true));
            c.addView(tv(stars(r.rating), 15, GOLDTX, true), lp(2));
            hairline(c);
            // Part 2: which trip.
            c.addView(tv(t == null ? "" : t.title(li), 12, TEAL, true), lp(6));
            // Part 3: the comment itself, dark enough to read comfortably.
            if (!r.comment.isEmpty()) c.addView(tv(r.comment, 13, INK, false), lp(4));
            if (!r.photos.isEmpty()) c.addView(reviewPhotos(r), lp(6));
            if (r.reply != null && !r.reply.isEmpty()) c.addView(replyBox(r), lp(6));
            hairline(c);
            // Part 4: state and the hide/show action.
            LinearLayout bot = new LinearLayout(this);
            bot.setGravity(Gravity.CENTER_VERTICAL);
            bot.addView(tv(r.hidden ? "[" + T("hidden_tag") + "]" : "", 12, MUTED, false),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView rp = tv(r.reply == null || r.reply.isEmpty() ? T("reply_btn") : T("reply_edit"), 12, TEAL, true);
            rp.setPadding(dp(8), dp(4), dp(8), dp(4));
            rp.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { replyDialog(r); }
            });
            bot.addView(rp);
            TextView hb = tv(r.hidden ? T("unhide") : T("hide"), 12, r.hidden ? GREENOK : RED, true);
            hb.setPadding(dp(8), dp(4), dp(8), dp(4));
            hb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { store.setReviewHidden(r.id, !r.hidden, saved()); }
            });
            bot.addView(hb);
            c.addView(bot, lp(6));
            b.addView(c, lp(12));
            shown++;
        }
        if (shown == 0) b.addView(emptyState(R.drawable.ic_star, T("no_reviews"), L4("Reviews from tourists will show up here.", "\u041e\u0442\u0437\u044b\u0432\u044b \u0442\u0443\u0440\u0438\u0441\u0442\u043e\u0432 \u043f\u043e\u044f\u0432\u044f\u0442\u0441\u044f \u0437\u0434\u0435\u0441\u044c.", "Le recensioni dei turisti appariranno qui.", "\u062a\u0642\u064a\u064a\u0645\u0627\u062a \u0627\u0644\u0632\u0648\u0627\u0631 \u0647\u062a\u0638\u0647\u0631 \u0647\u0646\u0627."), null, null), lp(6));
    }


    /** Pick another departure of the same trip: the seats move with the booking. */
    void moveDialog(final Store.Booking k) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(8), dp(20), dp(16));
        // MV02: a grabber and an X, so the sheet always has a visible way out.
        View grab = new View(this);
        grab.setBackground(round(0xFFEDE6D6, 2));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(dp(40), dp(4));
        gp.topMargin = dp(6);
        LinearLayout grabRow = new LinearLayout(this);
        grabRow.setGravity(Gravity.CENTER_HORIZONTAL);
        grabRow.addView(grab, gp);
        f.addView(grabRow);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(tv(T("move_title"), 20, NAVY, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView x = tv("\u00d7", 24, NAVY, true);
        x.setGravity(Gravity.CENTER);
        x.setMinWidth(dp(44));
        x.setMinHeight(dp(44));
        head.addView(x);
        if (rtl()) mirrorRow(head);
        f.addView(head, lp(6));
        f.addView(tv(tripName(k) + "  \u00b7  " + Dates.fmt(k.date, LN[li]), 13, MUTED, false), lp(2));
        final Dialog dlg = sheet(f);
        x.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        List<Store.Departure> ds = store.departures(k.tripId);
        int shown = 0;
        long now = System.currentTimeMillis();
        LinearLayout card = cardPlain(0, 4);
        final java.util.List<Store.Departure> picks = new java.util.ArrayList<Store.Departure>();
        final TextView[] rings = new TextView[64];
        final String[] chosen = {""};
        final Button go = btn(T("move_confirm"), CORAL);
        final Runnable paint = new Runnable() {
            public void run() {
                for (int i = 0; i < picks.size(); i++) {
                    boolean on = picks.get(i).start.equals(chosen[0]);
                    GradientDrawable g = new GradientDrawable();
                    g.setShape(GradientDrawable.OVAL);
                    g.setColor(on ? NAVY : Color.TRANSPARENT);
                    g.setStroke(dp(2), on ? NAVY : 0xFFEDE6D6);
                    rings[i].setBackground(g);
                    rings[i].setText(on ? "\u2713" : "");
                    rings[i].setTextColor(Color.WHITE);
                }
                // MV01: nothing moves until a date is chosen and the button is pressed.
                boolean ready = !chosen[0].isEmpty();
                go.setEnabled(ready);
                go.setAlpha(1f);
                if (ready) {
                    go.setBackgroundColor(CORAL);
                    go.setTextColor(NAVY);
                } else {
                    GradientDrawable off = new GradientDrawable();
                    off.setColor(0xFFEDE6D6);
                    off.setCornerRadius(dp(18));
                    go.setBackground(off);
                    go.setTextColor(0xFF9AA0A6);
                }
            }
        };
        for (final Store.Departure d : ds) {
            if (d.start.equals(k.date) || d.seatsLeft < k.seats) continue;
            // A departure that already left is not a place to move a booking to.
            java.util.Date when = Dates.parse(d.start);
            if (when == null || when.getTime() <= now) continue;
            if (shown >= 60) break;
            if (shown > 0) card.addView(moveDivider());
            final int idx = picks.size();
            picks.add(d);
            LinearLayout row = plainRow();
            String[] dp = Dates.parts(d.start, LN[li]);
            LinearLayout dateBox = new LinearLayout(TouristScreens.this);
            dateBox.setOrientation(LinearLayout.VERTICAL);
            TextView mvDay = tv(dp[0], 12, MUTED, false);
            mvDay.setSingleLine(true);
            TextView mvDate = tv(dp[1], 15, INK, true);
            mvDate.setSingleLine(true);
            TextView mvClock = tv(dp[2], 13, MUTED, false);
            mvClock.setSingleLine(true);
            dateBox.addView(mvDay);
            dateBox.addView(mvDate);
            dateBox.addView(mvClock);
            row.addView(dateBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams msp = new LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT);
            msp.leftMargin = dp(12);
            msp.rightMargin = dp(12);
            TextView mvLeft = atEnd(tv(seatsLeftPhrase(d.seatsLeft), 13, MUTED, false));
            row.addView(mvLeft, msp);
            TextView ring = tv("", 13, Color.WHITE, true);
            ring.setGravity(Gravity.CENTER);
            ring.setLayoutParams(new LinearLayout.LayoutParams(dp(24), dp(24)));
            rings[idx] = ring;
            row.addView(ring);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { chosen[0] = d.start; paint.run(); }
            });
            card.addView(row);
            shown++;
        }
        if (shown == 0) {
            f.addView(tv(T("move_none"), 13, MUTED, false), lp(14));
        } else {
            f.addView(card, lp(14));
            // MV04: the sheet used to promise a notification. No push is queued by a move, so the
            // line says only what the app does: the seats move with the booking.
            f.addView(tv(T("move_note_short"), 13, MUTED, false), lp(10));
            go.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (busy || chosen[0].isEmpty()) return;
                    if (store.cloud == null) { dlg.dismiss(); return; }
                    busy = true;
                    store.cloud.moveBooking(k, chosen[0], new CloudStore.Done<Void>() {
                        public void ok(Void x) { busy = false; dlg.dismiss(); toast(T("move_ok")); render(); }
                        public void fail(Exception e) { busy = false; showError(e); }
                    });
                }
            });
            f.addView(go, btnLp(12, 54));
        }
        TextView close = tv(T("close"), 15, NAVY, true);
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, dp(14), 0, dp(6));
        close.setMinHeight(dp(44));
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        f.addView(close, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        paint.run();
        dlg.show();
    }


    View moveDivider() {
        View v = new View(this);
        v.setBackgroundColor(0xFFEDE6D6);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        p.leftMargin = dp(16);
        p.rightMargin = dp(16);
        v.setLayoutParams(p);
        return v;
    }


    /** Month calendar plus time chips, in place of the system date and time dialogs. */
    void openPicker(String mode, Store.Trip trip, final CloudStore.Done<String> cb) {
        pMode = mode;
        pTrip = trip;
        pDay = "";
        pTime = "";
        pMonth = java.util.Calendar.getInstance();
        pMonth.set(java.util.Calendar.DAY_OF_MONTH, 1);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(18), dp(18), dp(4));
        TextView head = tv(T("pick_date"), 20, NAVY, true);
        box.addView(head, lp(2));
        LinearLayout mh = new LinearLayout(this);
        mh.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = tv(rtl() ? "\u203A" : "\u2039", 24, TEAL, true);
        TextView next = tv(rtl() ? "\u2039" : "\u203A", 24, TEAL, true);
        pMonthLbl = tv("", 15, NAVY, true);
        pMonthLbl.setGravity(Gravity.CENTER);
        mh.addView(prev, new LinearLayout.LayoutParams(dp(48), dp(48)));
        mh.addView(pMonthLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mh.addView(next, new LinearLayout.LayoutParams(dp(48), dp(48)));
        box.addView(mh);
        pGrid = new LinearLayout(this);
        pGrid.setOrientation(LinearLayout.VERTICAL);
        box.addView(pGrid, lp(4));
        box.addView(tv(T("pick_time"), 13, INK, true), lp(12));
        pTimes = new LinearLayout(this);
        pTimes.setOrientation(LinearLayout.VERTICAL);
        box.addView(pTimes, lp(4));
        pSummary = tv("", 13, TEAL, true);
        box.addView(pSummary, lp(12));
        prev.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pMonth.add(java.util.Calendar.MONTH, -1); paintPicker(); }
        });
        next.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pMonth.add(java.util.Calendar.MONTH, 1); paintPicker(); }
        });
        paintPicker();
        ScrollView sc = new ScrollView(this);
        sc.addView(box);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(sc);
        final Dialog dlg = sheet(content);
        content.addView(dialogActions(T("confirm"), CORAL, new Runnable() {
            public void run() {
                if (pDay.isEmpty()) { toast(T("pick_day")); return; }
                String tm = pTime.isEmpty() ? "09:00" : pTime;
                dlg.dismiss();
                cb.ok(pDay + " " + tm);
            }
        }, dlg));
        dlg.show();
    }


    void paintPicker() {
        if (pGrid == null) return;
        java.util.Locale lo = loc();
        pGrid.removeAllViews();
        pMonthLbl.setText(new java.text.SimpleDateFormat("LLLL yyyy", lo).format(pMonth.getTime()));
        java.util.Calendar first = (java.util.Calendar) pMonth.clone();
        first.set(java.util.Calendar.DAY_OF_MONTH, 1);
        int fw = first.getFirstDayOfWeek();
        java.util.Calendar w = (java.util.Calendar) first.clone();
        while (w.get(java.util.Calendar.DAY_OF_WEEK) != fw) w.add(java.util.Calendar.DAY_OF_MONTH, -1);
        String[] wdn = WD[li];
        LinearLayout head = newRow();
        for (int i = 0; i < 7; i++) {
            String wn = wdn[w.get(java.util.Calendar.DAY_OF_WEEK) - 1];
            TextView d = tv(wn, 12, MUTED, true);
            d.setGravity(Gravity.CENTER);
            head.addView(d, cellLp());
            w.add(java.util.Calendar.DAY_OF_MONTH, 1);
        }
        pGrid.addView(head, lp(4));

        int lead = 0;
        java.util.Calendar c = (java.util.Calendar) first.clone();
        while (c.get(java.util.Calendar.DAY_OF_WEEK) != fw) { c.add(java.util.Calendar.DAY_OF_MONTH, -1); lead++; }
        int days = first.getActualMaximum(java.util.Calendar.DAY_OF_MONTH);
        long today = todayStart();
        LinearLayout row = newRow();
        for (int i = 0; i < lead; i++) row.addView(new View(this), cellLp());
        int col = lead;
        for (int d = 1; d <= days; d++) {
            java.util.Calendar day = (java.util.Calendar) first.clone();
            day.set(java.util.Calendar.DAY_OF_MONTH, d);
            final String iso = String.format(java.util.Locale.US, "%04d-%02d-%02d",
                    day.get(java.util.Calendar.YEAR), day.get(java.util.Calendar.MONTH) + 1, d);
            boolean past = day.getTimeInMillis() < today;
            boolean avail = !past && ("book".equals(pMode) ? dayHasSlots(pTrip, iso) : true);
            boolean sel = iso.equals(pDay);
            TextView cell = tv(String.valueOf(d), 13, sel ? NAVY : (avail ? NAVY : 0xFFB0BEC5), true);
            GradientDrawable g = new GradientDrawable();
            g.setColor(sel ? CORAL : (avail ? 0x1AC8A24A : 0x00000000));
            g.setCornerRadius(dp(10));
            cell.setBackground(g);
            cell.setGravity(Gravity.CENTER);
            if (avail) cell.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    pDay = iso;
                    pTime = "";
                    if ("book".equals(pMode)) {
                        for (String sl : slotList(pTrip)) {
                            if (sl.startsWith(iso) && sl.length() > 11) { pTime = sl.substring(11).trim(); break; }
                        }
                    }
                    paintPicker();
                }
            });
            row.addView(cell, cellLp());
            col++;
            if (col == 7 && d < days) { pGrid.addView(row); row = newRow(); col = 0; }
        }
        if (col > 0) {
            while (col < 7) { row.addView(new View(this), cellLp()); col++; }
            pGrid.addView(row);
        }
        paintTimes();
        pSummary.setText(pDay.isEmpty() ? ""
                : T("pick_summary") + ": " + Dates.fmt(pDay + " " + (pTime.isEmpty() ? "09:00" : pTime), LN[li]));
    }


    void paintTimes() {
        if (pTimes == null) return;
        pTimes.removeAllViews();
        if (pDay.isEmpty()) {
            pTimes.addView(tv(T("pick_day"), 12, MUTED, false));
            return;
        }
        List<String> ts = new ArrayList<String>();
        if ("book".equals(pMode)) {
            for (String sl : slotList(pTrip)) {
                if (sl.startsWith(pDay) && sl.length() > 11) ts.add(sl.substring(11).trim());
            }
        } else {
            for (int h = 8; h <= 18; h++) ts.add(String.format(java.util.Locale.US, "%02d:00", h));
        }
        if (ts.isEmpty()) {
            pTimes.addView(tv(T("no_seats"), 12, MUTED, false));
            return;
        }
        LinearLayout row = newRow();
        int n = 0;
        for (final String tm : ts) {
            boolean sel = tm.equals(pTime);
            TextView ch = tv(Dates.time(tm, LN[li]), 13, sel ? NAVY : NAVY, true);
            ch.setBackground(round(sel ? CORAL : 0xFFEFE8D8, 16));
            ch.setPadding(dp(14), dp(8), dp(14), dp(8));
            ch.setGravity(Gravity.CENTER);
            ch.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { pTime = tm; paintPicker(); }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.rightMargin = dp(6);
            cp.bottomMargin = dp(6);
            row.addView(ch, cp);
            n++;
            if (n % 3 == 0) { pTimes.addView(row); row = newRow(); }
        }
        if (n % 3 != 0) pTimes.addView(row);
    }


    /** Full-width trip card: photo with price and seats chips, title, description, meta. */
    View tripCard(final Store.Trip t) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        // A19-01: one card shape in the app - white, 20dp corners, a 1dp edge and a 2dp lift.
        GradientDrawable tbg = new GradientDrawable();
        tbg.setColor(Color.WHITE);
        tbg.setCornerRadius(dp(20));
        tbg.setStroke(dp(1), 0xFFEDE6D6);
        c.setBackground(tbg);
        c.setElevation(dp(2));
        c.setClipToOutline(true);
        FrameLayout ph = photo(t.photos().get(0), 200, 20, true);
        scrim(ph, 88, true);
        // A19-02: the price is a white chip with navy text; the seats chip speaks only when few are left.
        TextView priceChip = tv(tripMoney(t), 13, NAVY, true);
        priceChip.setGravity(Gravity.CENTER);
        priceChip.setPadding(dp(10), dp(5), dp(10), dp(5));
        GradientDrawable pbg = new GradientDrawable();
        pbg.setColor(Color.WHITE);
        pbg.setCornerRadius(dp(10));
        priceChip.setBackground(pbg);
        FrameLayout.LayoutParams pc = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | (rtl() ? Gravity.LEFT : Gravity.RIGHT));
        pc.topMargin = dp(12); pc.rightMargin = dp(12); pc.leftMargin = dp(12);
        ph.addView(priceChip, pc);
        List<Store.Departure> cardDeps = store.departures(t.id);
        // A19-03: the admin sees the next departure that has not gone yet, never a stale date.
        String nowIso = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(new java.util.Date());
        Store.Departure firstDep = null;
        for (Store.Departure d : cardDeps) {
            if (d.start != null && d.start.compareTo(nowIso) >= 0 && (firstDep == null || d.start.compareTo(firstDep.start) < 0)) firstDep = d;
        }
        int depLeft = firstDep == null ? 0 : firstDep.seatsLeft;
        TextView seatsChip = tv(depLeft > 0 && depLeft <= 5 ? seatsLeftPhrase(depLeft) : "",
                12, 0xFF157347, true);
        seatsChip.setGravity(Gravity.CENTER);
        seatsChip.setPadding(dp(8), dp(4), dp(8), dp(4));
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(0xFFE6F0E9);
        sbg.setCornerRadius(dp(8));
        seatsChip.setBackground(sbg);
        seatsChip.setVisibility(depLeft > 0 && depLeft <= 5 ? View.VISIBLE : View.GONE);
        FrameLayout.LayoutParams sc = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | (rtl() ? Gravity.RIGHT : Gravity.LEFT));
        sc.bottomMargin = dp(12); sc.leftMargin = dp(12); sc.rightMargin = dp(12);
        ph.addView(seatsChip, sc);
        c.addView(ph);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(12), dp(16), dp(14));
        TextView cname = tv(t.title(li), 15, INK, true);
        cname.setMaxLines(2);
        cname.setEllipsize(android.text.TextUtils.TruncateAt.END);
        body.addView(cname);
        LinearLayout meta = new LinearLayout(this);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        // 197-AR-06: no review count on a card - it lives on the trip screen only.
        String rt = store.reviewCount(t.id) > 0
                ? String.format(java.util.Locale.US, "\u2605 %.1f  \u00b7  ", store.avgRating(t.id)) : "";
        String when = firstDep == null
                ? L4("No upcoming departures", "\u041d\u0435\u0442 \u0431\u043b\u0438\u0436\u0430\u0439\u0448\u0438\u0445 \u0434\u0430\u0442", "Nessuna data in arrivo", "\u0645\u0641\u064a\u0634 \u0645\u0648\u0627\u0639\u064a\u062f \u062c\u0627\u064a\u0629")
                : Dates.fmt(firstDep.start, LN[li]) + "  \u00b7  " + T(t.durKey);
        meta.addView(tv(rt + when, 13, firstDep == null ? 0xFF4A5560 : MUTED, false));
        body.addView(meta, lp(4));
        c.addView(body);
        tap(c, new Runnable() {
            public void run() { curTrip = t.id; screen = "trip"; render(); }
        });
        return c;
    }


    /** Explore row: one chip per trip type from the Joe Sharm site. A tap filters the groups below. */
    void homeExplore(LinearLayout b) {
        Store.User u = store.session();
        final java.util.List<String> present = new java.util.ArrayList<String>();
        for (String cat : Store.CATS)
            for (Store.Trip t : store.trips())
                if (tripVisible(t, u) && Store.catOf(t).equals(cat) && !present.contains(cat)) {
                    present.add(cat);
                    break;
                }
        if (present.isEmpty()) return;
        b.addView(tv(T("home_explore"), 15, NAVY, true), lp(10));
        java.util.List<String> chips = new java.util.ArrayList<String>();
        chips.add("");
        chips.addAll(present);
        if (rtl()) java.util.Collections.reverse(chips);
        final android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        homeCircles.clear();
        for (final String cat : chips) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView ic = new ImageView(this);
            ic.setImageResource(catIcon(cat));
            ic.setPadding(dp(15), dp(15), dp(15), dp(15));
            col.addView(ic, new LinearLayout.LayoutParams(dp(56), dp(56)));
            TextView lb = tv(cat.isEmpty() ? T("all") : T(Store.catKey(cat)), 12, INK, false);
            lb.setGravity(Gravity.CENTER);
            lb.setMaxLines(2);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(dp(74), ViewGroup.LayoutParams.WRAP_CONTENT);
            ll.topMargin = dp(6);
            col.addView(lb, ll);
            homeCircles.put(cat, new View[]{ic, lb});
            styleCircle(cat);
            col.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (homeCat.equals(cat)) return;
                    homeCat = cat;
                    for (String k : homeCircles.keySet()) styleCircle(k);
                    softSwap(homeListBox, new Runnable() { public void run() { fillHome(homeListBox); } });
                }
            });
            row.addView(col, new LinearLayout.LayoutParams(dp(78), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        hs.addView(row);
        if (rtl()) hs.post(new Runnable() {
            public void run() { hs.fullScroll(View.FOCUS_RIGHT); }
        });
        b.addView(hs, lp(6));
    }

    void homeHeader(LinearLayout b) {
        Store.User u = store.session();
        boolean guest = isGuest();
        String nm = u == null ? "" : friendlyName(u.name);
        if (nm.isEmpty() && u != null) nm = friendlyName(u.email);
        String first = guest || nm.isEmpty() ? T("guest_name") : nm.split("\\s+")[0];
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // The avatar is a person, not an initial: a letter says nothing about who is signed in.
        ImageView av = new ImageView(this);
        av.setImageResource(R.drawable.ic_person);
        av.setColorFilter(Color.WHITE);
        av.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable ag = new GradientDrawable();
        ag.setShape(GradientDrawable.OVAL);
        ag.setColor(NAVY);
        av.setBackground(ag);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(dp(16), 0, dp(16), 0);
        TextView hi = tv(T("home_welcome"), 15, MUTED, false);
        TextView nmBig = tv(first, 24, NAVY, true);
        nmBig.setSingleLine(true);
        nmBig.setEllipsize(android.text.TextUtils.TruncateAt.END);
        txt.addView(hi);
        txt.addView(nmBig, lp(2));
        ImageView bell = new ImageView(this);
        bell.setImageResource(R.drawable.ic_bell);
        bell.setColorFilter(NAVY);
        bell.setPadding(dp(11), dp(11), dp(11), dp(11));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.WHITE);
        bell.setBackground(bg);
        bell.setElevation(dp(2));
        bell.setContentDescription(T("a11y_notifications"));
        // The bell used to open the bookings tab: it promised notifications and delivered a list of
        // trips. It opens the log now.
        bell.setOnClickListener(v -> openNotifs());
        txt.setPadding(0, 0, dp(12), 0);
        ImageView srch = new ImageView(this);
        srch.setImageResource(R.drawable.ic_search);
        srch.setColorFilter(NAVY);
        srch.setPadding(dp(11), dp(11), dp(11), dp(11));
        srch.setContentDescription(T("a11y_search"));
        srch.setOnClickListener(v -> { homeSearchOpen = !homeSearchOpen; render(); });
        bell.setBackground(null);
        bell.setElevation(0);
        row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(srch, new LinearLayout.LayoutParams(dp(44), dp(44)));
        row.addView(bell, new LinearLayout.LayoutParams(dp(44), dp(44)));
        row.setMinimumHeight(dp(56));
        if (rtl()) mirrorRow(row);
        b.addView(row, lp(2));
    }


    /** The search row on its own, shared by Home and Explore. */
    void homeSearchRow(LinearLayout b) { homeSearch(b); }

    void homeSearch(LinearLayout b) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), 0xFFEDE6D6);
        box.setBackground(bg);
        box.setPadding(dp(16), 0, dp(16), 0);
        ImageView si = new ImageView(this);
        si.setImageResource(R.drawable.ic_search);
        si.setColorFilter(0xFF4A5560);
        final EditText q = new EditText(this);
        // H03: the desk searches bookings, not trips, so the same box says what it does.
        final String qHint = staffUi()
                ? L4("Search booking, name or code", "\u041f\u043e\u0438\u0441\u043a \u0431\u0440\u043e\u043d\u0438, \u0438\u043c\u0435\u043d\u0438 \u0438\u043b\u0438 \u043a\u043e\u0434\u0430", "Cerca prenotazione, nome o codice", "\u062f\u0648\u0631 \u0639\u0644\u0649 \u062d\u062c\u0632 \u0623\u0648 \u0627\u0633\u0645 \u0623\u0648 \u0643\u0648\u062f")
                : L4("Search trips or islands", "\u041f\u043e\u0438\u0441\u043a \u043f\u043e\u0435\u0437\u0434\u043e\u043a \u0438\u043b\u0438 \u043e\u0441\u0442\u0440\u043e\u0432\u043e\u0432", "Cerca gite o isole", "\u062f\u0648\u0631 \u0639\u0644\u0649 \u0631\u062d\u0644\u0629 \u0623\u0648 \u062c\u0632\u064a\u0631\u0629");
        q.setHint(qHint);
        // 197-AR-13: the same gravity rule as every other field, both directions.
        q.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        q.setHintTextColor(0xFF4A5560);
        q.setTextColor(INK);
        q.setTextSize(15);
        q.setSingleLine(true);
        q.setTypeface(fontR());
        q.setBackground(null);
        q.setText(staffUi() ? bookingSearch : homeQuery);
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            public void onTextChanged(CharSequence s, int a, int c, int d) { }
            public void afterTextChanged(android.text.Editable s) {
                String n = s.toString();
                if (staffUi()) {
                    if (n.equals(bookingSearch)) return;
                    bookingSearch = n;
                    tab = 2;
                    if (bookingListBox != null) fillBookingCards(bookingListBox, true);
                    return;
                }
                if (n.equals(homeQuery)) return;
                homeQuery = n;
                // Explore has its own list under the same box: typing there has to rebuild that one,
                // not the home list the box was born with.
                if (tab == 1 && exploreListBox != null) { fillExploreList(exploreListBox); return; }
                if (homeListBox != null) fillHome(homeListBox);
            }
        });
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(0, dp(48), 1f);
        ql.leftMargin = dp(10); ql.rightMargin = dp(10);
        View qf = searchField(q, qHint, 0, 0);
        // 192-AR-14: the magnifier sits at the reading edge. The box follows the app's layout
        // direction, so the first child is the start in both languages - the icon, then the text.
        box.addView(si, new LinearLayout.LayoutParams(dp(20), dp(20)));
        box.addView(qf, ql);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        b.setClipChildren(false);
        row.addView(box, new LinearLayout.LayoutParams(0, dp(48), 1f));
        row.addView(filterButton(), new LinearLayout.LayoutParams(dp(48), dp(48)));
        if (rtl()) mirrorRow(row);
        b.addView(row, lp(0));
        // The gap belongs under the search row, not above it.
        b.addView(new View(this), new LinearLayout.LayoutParams(-1, dp(12)));
        activeFilterChips(b);
    }


    /** The filter button with its gold count, the one way into the filter sheet. */
    View filterButton() {
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        ImageView fb = new ImageView(this);
        fb.setImageResource(R.drawable.ic_filter);
        fb.setColorFilter(NAVY);
        fb.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(14));
        g.setStroke(dp(1), 0xFFEDE6D6);
        fb.setBackground(g);
        wrap.addView(fb, new android.widget.FrameLayout.LayoutParams(dp(48), dp(48)));
        int n = activeFilterCount();
        if (n > 0) {
            // A6-07/A5-04: a full 20dp circle in the button's own corner. The 18dp badge with a
            // negative margin was drawn outside the button and the row clipped it to a half circle,
            // so the circle now lives entirely inside the button's box, where nothing can cut it.
            TextView badge = tv(String.valueOf(n), 11, NAVY, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(round(0xFFC8A24A, 10));
            wrap.setClipChildren(false);
            wrap.setClipToPadding(false);
            wrap.addView(badge, new android.widget.FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP | Gravity.END));
        }
        wrap.setOnClickListener(v -> filtersSheet());
        wrap.setContentDescription(T("filters"));
        return wrap;
    }


    /** Search box, the three filter chips and the two content shortcuts at the top of Explore. */
    void exploreTop(LinearLayout b) {
        EditText e = new EditText(this);
        // 197-AR-13: the Explore search box was the last field with no gravity of its own.
        e.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        e.setHint(T("search_trips"));
        e.setText(exploreQuery);
        e.setTextSize(15);
        e.setSingleLine(true);
        e.setTextColor(INK);
        e.setHintTextColor(0xFF8A94A0);
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        e.addTextChangedListener(new android.text.TextWatcher() {
            public void afterTextChanged(android.text.Editable s2) { exploreQuery = s2.toString().trim(); fillResults(); }
            public void beforeTextChanged(CharSequence s2, int a, int c, int d) { }
            public void onTextChanged(CharSequence s2, int a, int c, int d) { }
        });
        b.addView(searchField(e, T("search_trips"), 18, Color.WHITE), lp(12));
        Flow chips = new Flow(this, rtl(), dp(6));
        // "Near me" only appears when a trip actually carries coordinates. A filter that cannot
        // measure anything is a promise the app cannot keep.
        boolean anyGeo = false;
        for (Store.Trip t : store.trips()) if (t.hasGeo()) { anyGeo = true; break; }
        String[] keys = anyGeo
                ? new String[]{"filter_fav", "filter_cheap", "filter_soon", "near_me"}
                : new String[]{"filter_fav", "filter_cheap", "filter_soon"};
        String[] vals = anyGeo
                ? new String[]{"fav", "cheap", "soon", "near"}
                : new String[]{"fav", "cheap", "soon"};
        for (int i = 0; i < keys.length; i++) {
            final String v = vals[i];
            boolean on = v.equals(exploreFilter);
            TextView c = chip(T(keys[i]), on ? 0xFFC8A24A : 0x140A1F33, NAVY, 12);
            tap(c, new Runnable() { public void run() {
                if ("near".equals(v)) { toggleNearMe(); return; }
                exploreFilter = exploreFilter.equals(v) ? "" : v;
                render();
            } });
            chips.addView(c);
        }
        b.addView(chips, lp(10));
        LinearLayout row = new LinearLayout(this);
        Button art = btn(T("articles"), NAVY);
        art.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { screen = "articles"; render(); }
        });
        Button fq = btn(T("faq"), 0xFFC8A24A);
        fq.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { screen = "faq"; render(); }
        });
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        a2.leftMargin = dp(8); a2.rightMargin = dp(8);
        row.addView(art, a1);
        row.addView(fq, a2);
        b.addView(row, lp(12));
        exploreResults = new LinearLayout(this);
        exploreResults.setOrientation(LinearLayout.VERTICAL);
        b.addView(exploreResults);
        fillResults();
    }


    // TODO(support-unread-count): the dot is a flag, not a number; a count needs its own read.
    void supportChat(LinearLayout b) {
        if (store.session() == null) { b.addView(tv(T("auth_need"), 13, MUTED, false), lp(10)); return; }
        if (supportMsgs == null) {
            b.addView(tv(T("loading_now"), 13, MUTED, false), lp(10));
            loadSupportNow();
            return;
        }
        LinearLayout card = whiteCard(12);
        if (supportMsgs.isEmpty()) {
            card.addView(tv(T("support_empty"), 13, MUTED, false));
        } else {
            for (java.util.Map<String, Object> m : supportMsgs) {
                String from = String.valueOf(m.get("from"));
                String text = String.valueOf(m.get("text"));
                boolean mine = "admin".equals(from) == adminUi();
                TextView line = tv(text, 15, mine ? 0xFFFFFFFF : INK, false);
                line.setPadding(dp(12), dp(9), dp(12), dp(9));
                line.setBackground(round(mine ? TEAL : 0xFFF3ECDC, 14));
                LinearLayout row = new LinearLayout(this);
                row.setGravity(mine ? (rtl() ? Gravity.LEFT : Gravity.RIGHT) : (rtl() ? Gravity.RIGHT : Gravity.LEFT));
                row.addView(line, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                card.addView(row, lp(6));
                Object tsRaw = m.get("ts");
                long sentAt = tsRaw instanceof Number ? ((Number) tsRaw).longValue() : 0L;
                if (sentAt > 0) {
                    TextView when = tv(msgClock(sentAt), 12, MUTED, false);
                    when.setGravity(mine ? (rtl() ? Gravity.LEFT : Gravity.RIGHT) : (rtl() ? Gravity.RIGHT : Gravity.LEFT));
                    card.addView(when);
                }
                // The admin can take a message out of a thread; the tourist only ever writes.
                if (adminUi() && m.get("_id") != null) {
                    final String mid = String.valueOf(m.get("_id"));
                    TextView del = tv(T("delete"), 12, GOLDTX, true);
                    del.setGravity(mine ? (rtl() ? Gravity.LEFT : Gravity.RIGHT) : (rtl() ? Gravity.RIGHT : Gravity.LEFT));
                    del.setPadding(0, dp(2), 0, dp(6));
                    del.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            new android.app.AlertDialog.Builder(TouristScreens.this)
                                    .setMessage(T("support_delete_ask"))
                                    .setNegativeButton(T("cancel"), null)
                                    .setPositiveButton(T("delete"), (d2, w) ->
                                            store.cloud.deleteSupportMessage(supportUid, mid, new CloudStore.Done<Void>() {
                                                public void ok(Void x) { }
                                                public void fail(Exception e) { showError(e); }
                                            }))
                                    .show();
                        }
                    });
                    card.addView(del);
                }
            }
        }
        b.addView(card, lp(10));

        final EditText input = field(T("support_hint"), false);
        input.setSingleLine(false);
        input.setMinLines(2);
        b.addView(input, lp(8));
        Button send = btn(T("support_send"), TEAL);
        send.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String text = input.getText().toString().trim();
                if (text.isEmpty()) { toast(T("support_hint")); return; }
                send.setEnabled(false);
                store.cloud.sendSupport(supportUid, text, new CloudStore.Done<Void>() {
                    public void ok(Void x) { input.setText(""); supportMsgs = null; render(); }
                    public void fail(Exception e) { send.setEnabled(true); showError(e); }
                });
            }
        });
        b.addView(send, lp(10));

        if (!adminUi()) {
            TextView or = tv(T("support_or"), 12, MUTED, false);
            or.setGravity(Gravity.CENTER);
            b.addView(or, lp(8));
            contactBlock(b, "support", "");
        }
    }

    /** Camera, gallery, or nothing: three ways out, and the last one changes nothing. */
    void avatarSheet() {
        new AlertDialog.Builder(this)
            .setItems(new String[]{ T("take_photo"), T("choose_photo"), T("cancel") },
                new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        if (w == 0) {
                            try {
                                startActivityForResult(
                                    new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE), 43);
                            } catch (Exception e) { toast(T("no_camera")); }
                        } else if (w == 1) {
                            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                            i.setType("image/*");
                            startActivityForResult(i, 44);
                        }
                    }
                }).show();
    }
}
