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
 * The activity itself: lifecycle, the render pass and the notification entry point. Every screen
 * lives in one of the classes this one extends: AuthScreens, TouristScreens, ExtraScreens and
 * BookingScreens, all the way down to UiBase.
 */
public class MainActivity extends BookingScreens {

    /**
     * The phone's own font scale is capped at 1.3 before any screen is built. Android lets the user
     * go to 2.0, and past 1.3 the fixed-height rows and the pinned bars start to collide. A cap
     * below the phone's setting is a deliberate limit, not an oversight: full support for larger
     * text is a separate piece of work.
     */
    @Override
    protected void attachBaseContext(android.content.Context base) {
        android.content.res.Configuration cfg =
                new android.content.res.Configuration(base.getResources().getConfiguration());
        if (cfg.fontScale > 1.3f) cfg.fontScale = 1.3f;
        super.attachBaseContext(base.createConfigurationContext(cfg));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Crash.install(this);
        android.util.Log.e("JSLife", "onCreate pid=" + android.os.Process.myPid() + " saved=" + (b != null) + " task=" + getTaskId());
        getSharedPreferences("jst", MODE_PRIVATE).edit()
                .putString("last_launch", "pid " + android.os.Process.myPid() + (b != null ? " restored" : " fresh")).apply();
        d = getResources().getDisplayMetrics().density;
        sp = getSharedPreferences("jst", MODE_PRIVATE);
        String forced = getIntent() == null ? null : getIntent().getStringExtra("jst_lang");
        if (forced != null && java.util.Arrays.asList(LN).contains(forced)) sp.edit().putString("lang", forced).apply();
        li = Math.max(0, java.util.Arrays.asList(LN).indexOf(sp.getString("lang", deviceLang())));
        Strings.init();
        store = new TrialStore(this, testMode);
        if(store.cloud != null) {
            store.cloud.observe(new CloudStore.Observer(){ public void changed(){ scheduleRender(); checkUpdateGate(); Push.maybe(MainActivity.this, store.cloud); } public void error(Exception e){ showError(e); }});
            store.cloud.onBookingEvents(new CloudStore.BookingEventSink() {
                public void onEvent(BookingEvents.Ev ev) { bookingNotification(ev); }
            });
        }
        Notif.init(this);
        // The notification permission is asked AFTER the first frame. Asking inside onCreate made the
        // system dialog cover the first screen before it was even drawn (the launch showed up as
        // "START ... result code=3" with no Displayed line at all), which looked like a slow start.
        getWindow().getDecorView().postDelayed(new Runnable() { public void run() { askNotificationPermission(); } }, 1200);
        boolean signedIn = store.cloud != null && store.cloud.hasAuth();
        if (store.session() == null) screen = signedIn ? "loading" : "login";
        // Test hook: pin the launch logo so a device screenshot can catch it.
        if (getIntent() != null && "loading".equals(getIntent().getStringExtra("jst_screen"))) screen = "loading";
        openFromNotification(getIntent());
        render();
        // The update gate reads settings/config, not a second source, and does nothing until that
        // document has actually been read. A read that fails leaves the app open, never locked.
        checkUpdateGate();
        // Once per launch: expired rows belong to this account and nobody else can delete them.
        if (store != null && store.cloud != null) store.cloud.cleanupExpiredNotifs();
        if (signedIn) {
            busy = true;
            store.resume(new CloudStore.Done<Store.User>() {
                public void ok(Store.User u) { busy = false; screen = u != null ? "home" : "login"; render(); }
                public void fail(Exception e) { busy = false; screen = "login"; showError(e); }
            });
        }
    }

    private boolean gateShown = false;
    /** The settings page hands its one save action here so the footer can own the button. */
    Runnable cfgSaveAction = null;
    boolean cfgSaveEnabled = false;
    Button cfgSaveBtn = null;

    /** Once per launch: the gate is not something to stack up on every render. */
    void checkUpdateGate() {
        if (gateShown || testMode || store == null || store.cloud == null) return;
        if (!store.cloud.configLoaded()) return;
        if (store.cloud.minVersionCode() <= 0 || BuildConfig.VERSION_CODE >= store.cloud.minVersionCode()) return;
        gateShown = true;
        String support = store.cloud.contacts().get("support");
        Update.gate(this, store.cloud, sp.getString("lang", "en"), support);
    }

    @Override protected void onDestroy(){
        android.util.Log.e("JSLife", "onDestroy pid=" + android.os.Process.myPid()
                + " finishing=" + isFinishing() + " configChange=" + isChangingConfigurations());
        super.onDestroy();
        stopSupportWatch();
        if (supportHeadWatch != null) { supportHeadWatch.remove(); supportHeadWatch = null; }
        if(store!=null && store.cloud!=null)store.cloud.stop();
    }

    /** A notification tap or any later intent lands on the running screen; the activity is never rebuilt. */
    @Override protected void onNewIntent(android.content.Intent i){
        super.onNewIntent(i); setIntent(i);
        android.util.Log.e("JSLife", "onNewIntent pid=" + android.os.Process.myPid() + " kept the screen");
        openFromNotification(i);
        render();
    }


    /** Android 13+ asks once for the notification permission; the answer is remembered by the OS. */
    void askNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT < 33 || Notif.canPost(this)) return;
        if (sp.getBoolean("notif_asked", false)) return;
        sp.edit().putBoolean("notif_asked", true).apply();
        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 77);
    }

    /**
     * A tapped notification opens My Bookings on the booking it names. The running activity keeps its
     * state: only the tab and the focus change. An id that is not in this account's list simply shows
     * the normal list, so an admin push about someone else's booking never breaks the screen.
     */
    /**
     * A shared trip link (https://<host>/trip/<id>) opens the app on that trip. Nothing else in the
     * intent is trusted: only a link to our own host with a trip id we actually have.
     */
    void openTripLink(android.content.Intent i) {
        if (i == null || i.getData() == null) return;
        android.net.Uri u = i.getData();
        if (!"https".equals(u.getScheme()) || !Extras.WEB_HOST.equals(u.getHost())) return;
        java.util.List<String> seg = u.getPathSegments();
        if (seg.size() < 2 || !"trip".equals(seg.get(0))) return;
        String id = seg.get(1);
        if (store == null || store.trip(id) == null) { toast(T("err_trip_gone")); return; }
        curTrip = id;
        screen = "trip";
        draftOpen = false;
        android.util.Log.e("JSLife", "trip link opened id=" + id);
    }


    void openFromNotification(android.content.Intent i) {
        if (i == null) return;
        // A new review opens the reviews screen on that review's trip, not the bookings list.
        String rv = i.getStringExtra("jst_rev");
        if (rv != null && !rv.trim().isEmpty()) {
            String tripOf = "";
            for (Store.Review r : store.reviewsAll()) if (rv.trim().equals(r.id)) tripOf = r.tripId;
            reviewsTripId = tripOf == null ? "" : tripOf;
            tab = 0;
            screen = "reviews";
            draftOpen = false;
            android.util.Log.e("JSLife", "notification target review=" + rv + " trip=" + reviewsTripId);
            return;
        }
        openTripLink(i);
        String bk = i.getStringExtra("jst_bk");
        if (bk == null || bk.trim().isEmpty()) return;
        focusBooking = bk.trim();
        tab = 2;
        screen = "home";
        draftOpen = false;
        android.util.Log.e("JSLife", "notification target booking=" + focusBooking);
    }



    // ---------- render ----------
    /** System back leaves an inner screen for Home instead of closing the app. */
    @Override
    public void onBackPressed() {
        // The login screen carries the sign-up, forgot-password and phone steps. Back moves one step
        // inside that flow instead of closing the app, and a booking started before sign-in comes
        // back with its saved choices.
        if ("login".equals(screen)) {
            // A14-01: system back from the booking gate returns to the booking form, the same as the
            // arrow, instead of closing the app on a half-made booking.
            if (bkReturnAfterAuth && ("signin".equals(authMode) || "welcome".equals(authMode))) { backToBooking(); return; }
            if ("phone".equals(authMode) || "signup".equals(authMode) || "forgot".equals(authMode)) {
                if ("phone".equals(authMode) && bkReturnAfterAuth) {
                    bkReturnAfterAuth = false;
                    String back = sp == null ? "" : sp.getString("bk_trip", "");
                    Store.Trip bt = back.isEmpty() ? null : store.trip(back);
                    if (bt != null) { openBooking(bt); return; }
                }
                authMode = "welcome";
                render();
                return;
            }
            super.onBackPressed();
            return;
        }
        if (!"home".equals(screen)) { go("home"); return; }
        super.onBackPressed();
    }


    /**
     * A rotation or a window resize changes the configuration without recreating the activity, so
     * the views on screen are still the ones laid out for the old size. Rebuild them for the new
     * one, keeping the screen and the half-filled form the user was on.
     */
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (bkPickup != null) bkPickupText = bkPickup.getText().toString();
        render();
    }


    void render() {
        // The desk reads every timestamp in Sharm time, whatever its phone is set to; a guest reads
        // its own. Set once here, before any screen formats a time.
        Dates.setDisplayZone(staffUi() ? "Africa/Cairo" : null);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFF7F2E8, 0xFFF7F2E8, 0xFFF7F2E8}));
        if (!"support".equals(screen)) stopSupportWatch();
        String liveUid = store.session() == null ? "" : store.session().uid;
        boolean liveIn = store.cloud != null && store.cloud.signedIn();
        if (supportHeadWatch != null && (!supportHeadUid.equals(liveUid) || adminUi() || !liveIn)) {
            supportHeadWatch.remove();
            supportHeadWatch = null;
            supportHeadUid = "";
            supportHeadTs = 0;
        }
        if (!adminUi() && liveIn && supportHeadWatch == null) {
            supportHeadUid = liveUid;
            supportHeadWatch = store.cloud.watchSupportHead(new CloudStore.Done<Long>() {
                public void ok(Long ts) {
                    long v = ts == null ? 0L : ts;
                    if (v == supportHeadTs) return;
                    supportHeadTs = v;
                    if ("support".equals(screen)) markSupportSeen();
                    if ("home".equals(screen) || "account".equals(screen) || "support".equals(screen)) render();
                }
                public void fail(Exception e) { }
            });
        }
        // ADM-19: cash taken while the marina had no signal goes up as soon as there is one.
        flushPendingPays();
        flushPendingCancels();
        if (!"roles".equals(screen)) AdminExtra.stopRolesWatch();
        boolean staffShell = staffUi() && "home".equals(screen);
        // The scan result is a closed flow with its own way out, so it carries no app bar of its own.
        if (!"login".equals(screen) && !"scanresult".equals(screen) && !staffShell && !customerHome()
                && !customerTabs() && !customerTrip() && !customerBook() && !customerConfirm()) root.addView(header());
        final boolean firstLoad = store.cloud != null && store.session() != null
                && !store.cloud.ready && "home".equals(screen);

        ScrollView sv = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        // The trip page pins a price bar above the tabs, so its last card needs that much more room.
        // The nav bar is 64dp tall: content stops 24dp above it instead of running under it.
        // DS-8: 88dp clears the 64dp nav bar with a 24dp gap.
        int padBottom = 88;
        if ("trip".equals(screen) && !staffUi()) padBottom += 72;
        // A13-01: the pinned booking bar is 88dp, so the last line of the form clears it.
        else if ("book".equals(screen) && !staffUi()) padBottom += 88;
        // 195-AR-38: the confirm bar is 80dp plus the system nav inset, and the scroll ends 16dp
        // above it. Taken from the bar itself, so a bigger font or a taller inset cannot cut the
        // last card's rounded corner behind it.
        else if ("confirm".equals(screen) && !staffUi())
            padBottom = 80 + 16 + Math.round(navInset / getResources().getDisplayMetrics().density);
        else if ("publish".equals(screen)) padBottom += 72;
        else if ("walkin".equals(screen)) padBottom += 72;
        // The settings page keeps its one save button pinned: it must be reachable from anywhere on
        // a page this long, and a button inside the scroll is a button somebody never finds.
        else if ("appcfg".equals(screen)) padBottom += 88;
        body.setPadding(dp(16), dp(12), dp(16), dp(padBottom));
        android.util.Log.d("JSPad", "screen=" + screen + " padBottom=" + padBottom
                + " bodyBottomPx=" + body.getPaddingBottom());
        if (firstLoad && !"login".equals(screen)) loadingBlock(body);
        else if ("login".equals(screen)) loginScreen(body);
        else if ("home".equals(screen)) homeScreen(body);
        else if ("trip".equals(screen)) tripScreen(body);
        else if ("book".equals(screen)) bookScreen(body);
        else if ("booking".equals(screen)) bookingScreen(body);
        else if ("prices".equals(screen)) pricesScreen(body);
        else if ("scanresult".equals(screen)) scanResultScreen(body);
        else if ("confirm".equals(screen)) confirmScreen(body);
        else if ("loading".equals(screen)) loadingScreen(body);
        else if ("publish".equals(screen)) publishScreen(body);
        else if ("users".equals(screen)) usersList(body);
        else if ("articles".equals(screen)) articlesScreen(body);
        else if ("article".equals(screen)) articleScreen(body);
        else if ("faq".equals(screen)) faqScreen(body);
        else if ("privacy".equals(screen)) Info.screen(this, body, 1);
        else if ("terms".equals(screen)) Info.screen(this, body, 2);
        else if ("compare".equals(screen)) compareScreen(body);
        else if ("allrev".equals(screen)) allReviewsScreen(body);
        else if ("support".equals(screen)) supportScreen(body);
        else if ("manifest".equals(screen)) AdminExtra.manifestScreen(this, body);
        else if ("scanlog".equals(screen)) AdminExtra.scanLogScreen(this, body);
        else if ("roles".equals(screen)) AdminExtra.rolesScreen(this, body);
        else if ("reviews".equals(screen)) reviewsAdmin(body);
        else if ("settings".equals(screen)) AdminExtra.settingsScreen(this, body);
        else if ("appcfg".equals(screen)) AdminExtra.appConfigScreen(this, body);
        else if ("notifs".equals(screen)) notifsScreen(body);
        else if ("walkin".equals(screen)) AdminExtra.walkInScreen(this, body);
        if (store.cloud != null && store.cloud.fromCache) body.addView(offlineBanner(), 0);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        // The trip form keeps its save on screen: 72dp bar, 56dp button, 8dp above and below.
        if ("appcfg".equals(screen) && cfgSaveAction != null) {
            LinearLayout bar = new LinearLayout(this);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackgroundColor(0xFFFFFFFF);
            bar.setElevation(dp(10));
            bar.setPadding(dp(16), dp(8), dp(16), dp(8) + navInset);
            Button go = btn(T("cfg_save"), CORAL);
            go.setMinHeight(dp(54));
            go.setEnabled(cfgSaveEnabled);
            go.setAlpha(cfgSaveEnabled ? 1f : 0.5f);
            cfgSaveBtn = go;
            go.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { if (cfgSaveAction != null) cfgSaveAction.run(); }
            });
            bar.addView(go, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));
            root.addView(bar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if ("publish".equals(screen) && tripSaveAction != null) {
            LinearLayout saveBar = new LinearLayout(this);
            saveBar.setGravity(Gravity.CENTER_VERTICAL);
            saveBar.setBackgroundColor(0xFFFFFFFF);
            saveBar.setElevation(dp(10));
            saveBar.setPadding(dp(16), dp(8), dp(16), dp(8) + navInset);
            Button saveBtn = btn(editTripId == null || editTripId.isEmpty() ? T("save") : T("save_changes"), TEAL);
            final Runnable act = tripSaveAction;
            saveBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { act.run(); }
            });
            saveBar.addView(saveBtn, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
            root.addView(saveBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        // The walk-in form keeps its commit press pinned too: the form is long and the button is
        // the one thing the desk must never have to scroll to find.
        if ("walkin".equals(screen) && walkInAction != null) {
            View whair = new View(this);
            whair.setBackgroundColor(0xFFEDE6D6);
            root.addView(whair, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
            LinearLayout wbar = new LinearLayout(this);
            wbar.setPadding(dp(16), dp(10), dp(16), dp(10));
            wbar.setBackgroundColor(android.graphics.Color.WHITE);
            walkInBar = btn(walkInLabel == null || walkInLabel.isEmpty() ? T("add_booking") : walkInLabel, CORAL);
            walkInBar.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { Runnable a = walkInAction; if (a != null) a.run(); }
            });
            wbar.addView(walkInBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
            root.addView(wbar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        // A12-01: the booking form keeps its total and its confirm press pinned at the bottom.
        if ("book".equals(screen) && !staffUi() && bkConfirmAction != null) {
            View bhair = new View(this);
            bhair.setBackgroundColor(0xFFEDE6D6);
            root.addView(bhair, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
            LinearLayout bbar = new LinearLayout(this);
            bbar.setGravity(Gravity.CENTER_VERTICAL);
            bbar.setBackgroundColor(0xFFFFFFFF);
            bbar.setElevation(dp(10));
            // A13-01: 88dp bar, a 54dp press, 17dp above and below it.
            // 143-A13-02: the bar's background runs under the navigation bar; its content clears it.
            bbar.setMinimumHeight(dp(88) + navInset);
            bbar.setPadding(dp(16), dp(17), dp(16), dp(17) + navInset);
            // One row: the label at the reading start, the amount at the end (DS-19 price line).
            LinearLayout bcol = new LinearLayout(this);
            bcol.setOrientation(LinearLayout.HORIZONTAL);
            bcol.setGravity(Gravity.CENTER_VERTICAL);
            TextView blabel = tv(T("total_lbl"), 13, MUTED, false);
            blabel.setSingleLine(true);
            blabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
            bcol.addView(blabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            // The amount is written when the bar is built, not left to a later paint: paintBooking()
            // runs inside bookScreen(), before this bar exists, so the bar used to open empty - and in
            // Arabic that was the only thing on it, so the tourist saw a total with no number at all.
            Store.Trip barTripNow = store.trip(curTrip);
            TextView btot = tv(barTripNow == null ? "" : tripMoneyTimes(barTripNow, bkSeats), 24, NAVY, true);
            btot.setSingleLine(true);
            btot.setHorizontallyScrolling(true);
            btot.setGravity(rtl() ? Gravity.LEFT : Gravity.RIGHT);
            bkBarTotal = btot;
            // The amount takes its own height: a 24sp number in a 24dp box had its ink cut in half.
            LinearLayout.LayoutParams btlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            btlp.leftMargin = dp(12);
            bcol.addView(btot, btlp);
            if (rtl()) mirrorRow(bcol);
            bbar.addView(bcol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            // Sign-in is required before a booking exists: a guest is told so on the press itself.
            Button bconfirm = btn(isGuest() ? T("signin_to_confirm") : T("confirm_booking"), CORAL);
            bkBarBtn = bconfirm;
            final Runnable bAct = bkConfirmAction;
            bconfirm.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { bAct.run(); }
            });
            bbar.addView(bconfirm, new LinearLayout.LayoutParams(dp(180), dp(54)));
            // The press says what is still missing before it is pressed, not after.
            paintBookBar();
            if (rtl()) mirrorRow(bbar);
            root.addView(bbar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        // The price and the way to book stay on screen: the trip page is long, and the money
        // question is the one thing a tourist must never have to hunt for.
        if ("trip".equals(screen) && !staffUi()) {
            final Store.Trip barTrip = store.trip(curTrip);
            if (barTrip != null) {
                View hairline = new View(this);
                hairline.setBackgroundColor(0xFFEDE6D6);
                root.addView(hairline, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
                LinearLayout bar = new LinearLayout(this);
                bar.setGravity(Gravity.CENTER_VERTICAL);
                bar.setBackground(round(0xFFFFFFFF, 0));
                bar.setElevation(dp(10));
                bar.setMinimumHeight(dp(72));
                bar.setPadding(dp(16), dp(8), dp(16), dp(8));
                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.addView(tv(tripMoney(barTrip), 20, NAVY, true));
                col.addView(tv(T("per_person"), 15, MUTED, false));
                bar.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                final boolean barOpen = hasBookableDeparture(barTrip.id);
                Button bb = btn(barOpen ? T("book") : T("no_departures_btn"), barOpen ? CORAL : MUTED);
                bb.setEnabled(barOpen);
                bb.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (hasBookableDeparture(barTrip.id)) openBooking(barTrip);
                    }
                });
                // AR-04: the button and the price keep their 16dp gutter in both directions.
                LinearLayout.LayoutParams bblp = new LinearLayout.LayoutParams(dp(150), dp(56));
                bblp.leftMargin = dp(16);
                bar.addView(bb, bblp);
                if (rtl()) mirrorRow(bar);
                if (rtl()) mirrorRow(bar);
                root.addView(bar, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }

        Store.User navUser = store.session();
        if (navUser == null && !"login".equals(screen) && !"loading".equals(screen) && !uiRole().isEmpty()) {
            navUser = new Store.User();
            navUser.role = uiRole();
        }
        // A9-04: the trip page has one primary action; the pinned bar takes the nav bar's place.
        // A12-01: booking is a focused step, so the bottom nav is off the trip and booking screens.
        // A finished boarding has one exit, not three: no tab bar over the confirmation.
        boolean scanDone = "scanresult".equals(screen) && "done".equals(scanState);
        if (navUser != null && !scanDone && !"login".equals(screen) && !"loading".equals(screen) && !customerTrip() && !customerBook() && !customerConfirm()) {
            root.addView(bottomNav(navUser), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        // A14f is the end of the booking flow: no tab bar, and one bar with the two ways out.
        if ("confirm".equals(screen) && !staffUi()) {
            View chair = new View(this);
            chair.setBackgroundColor(0xFFEDE6D6);
            root.addView(chair, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
            LinearLayout cbar = new LinearLayout(this);
            cbar.setGravity(Gravity.CENTER_VERTICAL);
            cbar.setBackgroundColor(0xFFFFFFFF);
            cbar.setElevation(dp(10));
            cbar.setMinimumHeight(dp(80) + navInset);
            cbar.setPadding(dp(16), dp(13), dp(16), dp(13) + navInset);
            Button view = btn(T("view_booking"), CORAL);
            // Same press as Confirm booking: navy bold words on the gold, full strength.
            view.setTextColor(INK);
            view.setTypeface(fontB());
            view.setTextSize(15);
            view.setAlpha(1f);
            view.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    curBookingId = lastBookingId;
                    tab = 1;
                    screen = "booking";
                    render();
                }
            });
            Button home = btnQuiet(T("back_home"));
            // 192-AR-27: the label is longer than half the bar at font scale 1.3 and was cut on both
            // sides. It shrinks its own text down to 12sp before it ever ellipsises.
            home.setTextSize(17);
            home.setSingleLine(true);
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                home.setAutoSizeTextTypeUniformWithConfiguration(12, 17, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            }
            home.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { screen = "home"; tab = 0; render(); }
            });
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(0, dp(54), 1f);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(0, dp(54), 1f);
            hlp.leftMargin = dp(10);
            cbar.addView(view, vlp);
            cbar.addView(home, hlp);
            if (rtl()) mirrorRow(cbar);
            root.addView(cbar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        applyDirection(root);
        applySafeArea(root);
        setContentView(root);
        lightSystemBars();
        if (!tripAlertDone && store.session() != null) {
            tripAlertDone = true;
            Extras.newTripAlert(this);
        }
        svRef = sv;
        if (soft) {
            final int y = Math.max(0, pendingScrollY);
            sv.post(new Runnable() { public void run() { sv.scrollTo(0, y); } });
            soft = false;
            pendingScrollY = -1;
        } else {
            enter(sv, 0);
        }
        if (!busy && !draftOpen && store.cloud != null && store.cloud.isAdmin()) store.healDepartures();
    }


    /** The build the desk is holding, for the settings screen. */
    String appVersion() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Exception e) { return "1.0"; }
    }

    private boolean flushingPays = false;
    private long lastFlushTry = 0;

    /** Sends one queued offline payment, then the next one on the render that follows. */
    void flushPendingPays() {
        if (flushingPays || store == null || store.cloud == null || store.cloud.offline) return;
        final java.util.List<Store.PendingPay> q = store.pendingPays();
        if (q.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (now - lastFlushTry < 60000L) return;
        lastFlushTry = now;
        flushingPays = true;
        final Store.PendingPay p = q.get(0);
        store.cloud.collect(p.bookingId, p.amount, p.amountUsd, p.by, p.opId, p.ts, new CloudStore.Done<Void>() {
            public void ok(Void x) {
                flushingPays = false;
                store.removePendingPay(p.opId);
                toast(T("saved_synced"));
                render();
            }
            public void fail(Exception e) { flushingPays = false; }
        });
    }


    private boolean flushingCancels = false, cancelRetryPending = false;

    /** 1.100: one pending retry at a time, and only while there is something to send. */
    void scheduleCancelRetry() {
        if (cancelRetryPending || store == null || store.pendingCancels().isEmpty()) return;
        cancelRetryPending = true;
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            public void run() { cancelRetryPending = false; flushPendingCancels(); }
        }, 5000L);
    }
    private long lastCancelFlush = 0;

    /**
     * 1.100: sends one queued cancellation, then the next one on the render that follows. The queue
     * is what makes "it will finish on its own when you are back online" true: it lives in the
     * phone, not in the sheet that asked for the cancel.
     */
    void flushPendingCancels() {
        if (flushingCancels || store == null || store.cloud == null) return;
        final java.util.List<Store.PendingCancel> q = store.pendingCancels();
        if (q.isEmpty()) return;
        // 1.100: the phone can sit offline on a screen that never redraws, so the retry is
        // posted from here instead of waiting for the next render to come along.
        if (store.cloud.offline) { scheduleCancelRetry(); return; }
        long now = System.currentTimeMillis();
        if (now - lastCancelFlush < 5000L) { scheduleCancelRetry(); return; }
        lastCancelFlush = now;
        final Store.PendingCancel c = q.get(0);
        // The sheet writes its intent at the press and is still trying to send it. The queue
        // only takes over once that attempt has had time to finish, so one press never
        // becomes two writes.
        if (now - c.ts < 45000L) { scheduleCancelRetry(); return; }
        // A queued cancel may be hours old: it is only still true if the booking is still confirmed.
        // Anything else (cancelled elsewhere, checked in, marked no-show) must not be overwritten -
        // the entry is dropped and the phone says so, so nobody thinks it went through.
        Store.Booking live = null;
        for (Store.Booking b : store.bookings())
            if (b.id != null && b.id.equals(c.bookingId)) { live = b; break; }
        if (live != null && !"confirmed".equals(live.status)) {
            store.removePendingCancel(c.bookingId);
            android.util.Log.w("JSCancel", "queued cancel dropped: booking " + c.bookingId
                    + " is " + live.status + ", not confirmed");
            toast(T("booking_changed_reopen"));
            render();
            return;
        }
        flushingCancels = true;
        CloudStore.Done<Void> d = new CloudStore.Done<Void>() {
            public void ok(Void x) {
                flushingCancels = false;
                store.removePendingCancel(c.bookingId);
                render();
            }
            public void fail(Exception e) {
                flushingCancels = false;
                // Waiting will not turn a refusal into a success: drop it and say what happened.
                if (!CloudStore.offline(e)) {
                    store.removePendingCancel(c.bookingId);
                    android.util.Log.w("JSCancel", "queued cancel refused: " + e.getMessage());
                    toast(T("booking_changed_reopen"));
                    render();
                } else {
                    // Still no network: the entry stays queued and the retry is posted again.
                    scheduleCancelRetry();
                }
            }
        };
        if (c.desk) store.cloud.adminCancel(c.bookingId, c.reasonKey, c.reason, c.refundChoice, c.note, d);
        else store.cloud.cancel(c.bookingId, d);
    }


    /** Live thread. Attached once per visit; render() drops it when the support screen closes. */
    void loadSupportNow() {
        if (supportWatch != null || store.cloud == null) return;
        supportLoading = true;
        supportWatch = store.cloud.watchSupport(supportUid, new CloudStore.Done<List<java.util.Map<String, Object>>>() {
            public void ok(List<java.util.Map<String, Object>> v) {
                supportLoading = false;
                supportMsgs = v;
                if ("support".equals(screen)) render();
            }
            public void fail(Exception e) {
                supportLoading = false;
                if (supportMsgs == null) supportMsgs = new ArrayList<java.util.Map<String, Object>>();
                if ("support".equals(screen)) render();
            }
        });
        markSupportSeen();
    }
}
