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

public class MainActivity extends Activity {

    static final int NAVY = 0xFF0A1F33, TEAL = 0xFF0A1F33, AQUA = 0xFFC8A24A;
    static final int SAND = 0xFFF7F2E8, CORAL = 0xFFC8A24A, INK = 0xFF0A1F33;
    /** The brand gold is 2.2:1 on sand, so gold text that carries meaning uses this darker tone (4.8:1). */
    static final int GOLDTX = 0xFF8A6414;
    static final int MUTED = 0xFF4A5560, RED = 0xFFC0392B, GREENOK = 0xFF1E8E5A;
    // Language order is EN, RU, IT, AR. English is the default.
    static final String[] LN = {"en", "ru", "it", "ar"};
    /** First launch speaks the phone's own language; nothing opens in English for an Arabic phone. */
    static String deviceLang() {
        String l = java.util.Locale.getDefault().getLanguage();
        if (l.startsWith("ar")) return "ar";
        if (l.startsWith("ru")) return "ru";
        if (l.startsWith("it")) return "it";
        return "en";
    }
    static final String[] LNAME = {"EN", "RU", "IT", "AR"};

    float d;
    SharedPreferences sp;
    TrialStore store;
    static boolean testMode = false;
    boolean busy = false;
    String progressText = "";
    boolean draftOpen = false;
    QRE qre = new QRE();
    int li;
    String screen = "home";
    String curArticle = "", exploreQuery = "", exploreFilter = "", cmpA = "", cmpB = "";
    /** Favourites live on this phone only, and the list filters are session state. */
    boolean onlyFavs = false, onlyTopRated = false;
    /** 0 = any price, 1 = under 25 EUR, 2 = 25 to 50, 3 = over 50. */
    int priceBand = 0;
    /** 0 = newest review first, 1 = highest rated first. */
    int reviewSort = 0;
    LinearLayout exploreResults;
    static boolean tripAlertDone = false;
    /** Booking id from a tapped notification: My Bookings opens on it, highlighted. */
    String focusBooking = "";
    String curTrip = "";
    int tab = 0;
    /** Off in unit tests so screenshots are drawn in their final state. */
    boolean motion = true;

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
        String forcedCur = getIntent() == null ? null : getIntent().getStringExtra("jst_cur");
        if (forcedCur != null && java.util.Arrays.asList(CURS).contains(forcedCur)) sp.edit().putString("cur", forcedCur).apply();
        li = Math.max(0, java.util.Arrays.asList(LN).indexOf(sp.getString("lang", deviceLang())));
        Strings.init();
        refreshRates();
        store = new TrialStore(this, testMode);
        if(store.cloud != null) {
            store.cloud.observe(new CloudStore.Observer(){ public void changed(){ scheduleRender(); Push.maybe(MainActivity.this, store.cloud); } public void error(Exception e){ showError(e); }});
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
        // Background update check. Never blocks the first screen and fails silently.
        if (!testMode) Update.check(this, BuildConfig.VERSION_CODE, new Update.Ready() {
            public void show(int v, String url, boolean force) { Update.dialog(MainActivity.this, url, force, sp.getString("lang", "en")); }
        });
        if (signedIn) {
            busy = true;
            store.resume(new CloudStore.Done<Store.User>() {
                public void ok(Store.User u) { busy = false; screen = u != null ? "home" : "login"; render(); }
                public void fail(Exception e) { busy = false; screen = "login"; showError(e); }
            });
        }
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
     * Local notifications from the bookings listener: the admin hears about new bookings and
     * cancellations by tourists, the tourist hears about cash the admin recorded and about an
     * admin cancellation of their own booking. A device never notifies about its own action.
     */
    /** One notification per event: the id comes from the booking, the kind and the paid total. */
    static int nid(BookingEvents.Ev ev) {
        String key = ev.kind == BookingEvents.NEW_REVIEW
                ? ev.kind + "|" + ev.review.id
                : ev.kind == BookingEvents.BROADCAST
                ? ev.kind + "|" + ev.bcastId
                : ev.kind + "|" + ev.booking.id + "|" + ev.booking.paidTotal() + "|" + ev.booking.status;
        int h = key.hashCode();
        return h == Notif.SUMMARY_ID ? 1001 : h;
    }
    private final android.os.Handler uiH = new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean renderQueued = false;
    long lastCloudRender = 0;
    /** Soft re-render: a Firestore snapshot refreshes the screen in place - no fade, scroll kept. */
    private ScrollView svRef = null;
    private int pendingScrollY = -1;
    private boolean soft = false;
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
    /** 1 seat, 2 seats, with the right form in each language. */
    /** The date and the head count in the order that reads naturally for this direction. */
    String whenLine(Store.Booking k) {
        String when = Dates.fmt(k.date, LN[li]);
        String seats = seatCount(k.seats);
        return rtl() ? seats + "  \u00B7  " + when : when + "  \u00B7  " + seats;
    }
    /** 1 booking, 2 bookings, with the right form in each language. */
    String bookingsWord(int n) {
        if (li == 1) return n == 1 ? "\u0431\u0440\u043e\u043d\u044c" : "\u0431\u0440\u043e\u043d\u0438";
        if (li == 2) return n == 1 ? "prenotazione" : "prenotazioni";
        if (li == 3) return n == 1 ? "\u062d\u062c\u0632" : "\u062d\u062c\u0648\u0632\u0627\u062a";
        return n == 1 ? "booking" : "bookings";
    }
    String seatCount(int seats) { return LocalizedLabels.seatCount(seats, seatsWord(seats), rtl()); }

    String seatsWord(int n) {
        if (li == 1) return n == 1 ? "\u043c\u0435\u0441\u0442\u043e" : "\u043c\u0435\u0441\u0442";
        if (li == 2) return n == 1 ? "posto" : "posti";
        if (li == 3) return n == 1 ? "\u0645\u0642\u0639\u062f" : "\u0645\u0642\u0627\u0639\u062f";
        return n == 1 ? "seat" : "seats";
    }

    /** 1 person, 2 people: the head count, in the form this language wants. */
    String peopleWord(int n) {
        if (li == 1) return "\u0447\u0435\u043b.";
        if (li == 2) return n == 1 ? "persona" : "persone";
        if (li == 3) return n == 1 ? "\u0634\u062e\u0635" : "\u0623\u0634\u062e\u0627\u0635";
        return n == 1 ? "person" : "people";
    }

    String bookedAt(Store.Booking k) {
        if (k.ts <= 0) return "";
        return T("booked_at") + ": " + new java.text.SimpleDateFormat("d MMM yyyy \u00B7 HH:mm", loc())
                .format(new java.util.Date(k.ts));
    }
    /**
     * A tapped notification opens My Bookings on the booking it names. The running activity keeps its
     * state: only the tab and the focus change. An id that is not in this account's list simply shows
     * the normal list, so an admin push about someone else's booking never breaks the screen.
     */
    void openFromNotification(android.content.Intent i) {
        if (i == null) return;
        String bk = i.getStringExtra("jst_bk");
        if (bk == null || bk.trim().isEmpty()) return;
        focusBooking = bk.trim();
        tab = 2;
        screen = "home";
        draftOpen = false;
        android.util.Log.e("JSLife", "notification target booking=" + focusBooking);
    }

    void bookingNotification(BookingEvents.Ev ev) {
        Store.User u = store.session();
        if (ev.kind == BookingEvents.BROADCAST) {
            Notif.post(this, ev.bcastTitle, ev.bcastBody, nid(ev), Notif.CH_NEWS);
            return;
        }
        if (ev.kind == BookingEvents.NEW_REVIEW) {
            if (!adminUi()) return;
            Store.Review r = ev.review;
            Store.Trip rt = store.trip(r.tripId);
            String rtTitle = rt == null ? "" : " \u00B7 " + rt.title(li);
            Notif.post(this, T("notif_review_t"),
                    r.name + "  " + stars(r.rating) + rtTitle, nid(ev), Notif.CH_REVIEW);
            return;
        }
        Store.Trip t = store.trip(ev.booking.tripId);
        String tripTitle = t == null ? ev.booking.title : t.title(li);
        if (ev.kind == BookingEvents.NEW_BOOKING && adminUi()) {
            Notif.post(this, T("notif_new_t"),
                    ev.booking.name + " \u00B7 " + ev.booking.seats + " \u00D7 " + tripTitle, nid(ev), Notif.CH_BOOKING , evExtra(ev));
        } else if (ev.kind == BookingEvents.CANCELLED && adminUi()
                && (u == null || !u.uid.equals(ev.booking.cancelledBy))) {
            Notif.post(this, T("notif_cancel_t"),
                    ev.booking.name + " \u00B7 " + tripTitle, nid(ev), Notif.CH_CANCEL , evExtra(ev));
        } else if (ev.kind == BookingEvents.CANCELLED && u != null && ev.booking.uid.equals(u.uid)
                && !u.uid.equals(ev.booking.cancelledBy)) {
            Notif.post(this, T("notif_cancel_you_t"),
                    tripTitle + " \u00B7 " + Dates.fmt(ev.booking.date, LN[li]), nid(ev), Notif.CH_CANCEL , evExtra(ev));
        } else if (ev.kind == BookingEvents.MOVED && u != null && ev.booking.uid.equals(u.uid)) {
            Notif.post(this, T("notif_move_t"),
                    tripTitle + "  \u00b7  " + Dates.fmt(ev.booking.date, LN[li]), nid(ev), Notif.CH_BOOKING, evExtra(ev));
        } else if (ev.kind == BookingEvents.PAYMENT && u != null && ev.booking.uid.equals(u.uid)) {
            Notif.post(this, T("notif_pay_t"),
                    amountWithCode(ev.booking.paidTotal(), "EUR") + " / " + amountWithCode(ev.booking.amount, "EUR") + " \u00B7 " + tripTitle, nid(ev), Notif.CH_BOOKING , evExtra(ev));
        }
    }
    /** The booking a notification is about, so a tap can land on it. */
    static android.os.Bundle evExtra(BookingEvents.Ev ev) {
        android.os.Bundle x = new android.os.Bundle();
        if (ev.booking != null && ev.booking.id != null) {
            x.putString("jst_bk", ev.booking.id);
            x.putString("jst_date", ev.booking.date == null ? "" : ev.booking.date);
        }
        return x;
    }

    /** Maps known store and sign-in failures to the user's language; unknown ones keep their own text. */
    String errorText(Exception e) {
        String msg = e.getMessage() == null ? "" : e.getMessage();
        String cls = e.getClass().getSimpleName();
        String[][] known = {
            {"Admin access required.", "err_admin"}, {"Sign in first.", "err_signin"},
            {"Trip no longer available.", "err_trip_gone"}, {"That departure is no longer available.", "err_departure_gone"},
            {"The selected seats or departure are no longer available.", "err_seats_gone"},
            {"Enter the amount you received.", "err_amount"}, {"Booking not found.", "err_booking_gone"},
            {"This booking was cancelled.", "err_cancelled"}, {"This booking is already paid in full.", "err_paid_full"},
            {"That is more than the remaining amount.", "err_over_due"}, {"This booking cannot be cancelled.", "err_cannot_cancel"}};
        for (String[] k : known) if (k[0].equals(msg)) return T(k[1]);
        if (msg.startsWith("A booking can carry at most")) return T("too_many_payments");
        if (cls.contains("InvalidCredentials") || cls.contains("InvalidUser")) return T("err_credentials");
        if (cls.contains("UserCollision")) return T("err_email_used");
        if (cls.contains("WeakPassword")) return T("err_weak");
        if (cls.contains("RecentLogin")) return T("err_reauth");
        if (cls.contains("Network") || msg.toLowerCase().contains("network error")) return T("err_network");
        if (cls.contains("Permission") || msg.contains("PERMISSION_DENIED")
                || msg.toLowerCase().contains("insufficient permissions")
                || msg.toLowerCase().contains("missing or insufficient")) return T("err_permission");
        if (cls.contains("NotFound") || msg.toLowerCase().contains("not found")) return T("err_booking_gone");
        // Anything else is a server or SDK message in English: the user gets a plain line instead.
        android.util.Log.e("JSErr", cls + ": " + msg);
        return T("err_generic");
    }
    /** Same card style as the rest of the app, never the system dialog look. */
    void showError(Exception e) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), 0);
        f.addView(tv(T("could_not_save"), 17, NAVY, true));
        f.addView(tv(errorText(e), 13, MUTED, false), lp(8));
        final Dialog dlg = sheet(f);
        Button ok = btn(T("close"), NAVY);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.setMargins(0, dp(12), 0, dp(18));
        f.addView(ok, bp);
        dlg.show();
    }
    CloudStore.Done<Void> saved(){return new CloudStore.Done<Void>(){public void ok(Void v){busy=false;draftOpen=false;toast(T("saved"));render();}public void fail(Exception e){busy=false;showError(e);}};}

    // ---------- small helpers ----------
    String T(String k) {
        String[] v = Strings.TR.get(k);
        if (v == null) return k;
        return v[li] == null || v[li].isEmpty() ? v[0] : v[li];
    }

    Typeface fR, fB;
    Typeface fontR() { if (fR == null) fR = loadFont(400); return fR; }
    Typeface fontB() { if (fB == null) fB = loadFont(700); return fB; }
    Typeface loadFont(int w) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                return new Typeface.Builder(getAssets(), "fonts/NotoSansArabic.ttf")
                        .setFontVariationSettings("'wght' " + w).build();
            }
            Typeface t = Typeface.createFromAsset(getAssets(), "fonts/NotoSansArabic.ttf");
            return w >= 600 ? Typeface.create(t, Typeface.BOLD) : t;
        } catch (Throwable e) {
            return w >= 600 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT;
        }
    }

    int dp(float v) { return (int) (v * d + 0.5f); }

    /** One type scale for the whole app: five sizes, snapped from whatever a screen asks for. */
    static int snapSize(int size) {
        if (size <= 12) return 12;
        if (size <= 14) return 14;
        if (size <= 17) return 16;
        if (size <= 22) return 20;
        return 24;
    }
    TextView tv(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(nd(s));
        t.setTextSize(snapSize(size));
        t.setTextColor(color);
        t.setTypeface(bold ? fontB() : fontR());
        t.setIncludeFontPadding(false);
        // Arabic needs room between lines: 0.85 used to cut the tails off.
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(top);
        return p;
    }

    /** A quiet button: white fill, coloured edge. Used where a second action must not shout. */
    Button btnOutline(String label, int color) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(snapSize(14));
        b.setTypeface(fontB());
        b.setTextColor(color);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(22));
        g.setStroke(dp(2), color);
        b.setBackground(g);
        b.setMinHeight(dp(44));
        return b;
    }

    Button btn(String label, int bg) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(bg == 0xFFC8A24A ? NAVY : Color.WHITE);
        b.setTextSize(15);
        b.setTypeface(fontB());
        b.setMinHeight(dp(54));
        b.setStateListAnimator(null);
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(18));
        b.setBackground(g);
        b.setElevation(dp(2));
        b.setPadding(dp(18), dp(12), dp(18), dp(12));
        return b;
    }

    View card(int pad) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        c.setBackground(glassBg(20));
        c.setElevation(dp(2));
        return c;
    }

    /** Frosted card: a faint white gradient, a bright hairline edge. Sits on the tinted app background. */
    GradientDrawable glassBg(float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFFFFFFF, 0xFFFFFFFF});
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(1), 0xFFEDE6D6);
        return g;
    }

    /** Tinted vector icon. */
    ImageView vicon(int res, int color, int sizeDp) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        v.setColorFilter(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return v;
    }

    /** Rounded price or status badge that sits on a photo. */
    TextView badge(String text, int bg, int fg) {
        TextView t = tv(text, 13, fg, true);
        t.setBackground(round(bg, 14));
        t.setPadding(dp(12), dp(7), dp(12), dp(7));
        t.setElevation(dp(2));
        return t;
    }

    /** Empty state: soft icon, a title, one line of help and an optional action. */
    View emptyState(int iconRes, String title, String sub, String action, final Runnable run) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(20), dp(44), dp(20), dp(20));
        LinearLayout circle = new LinearLayout(this);
        circle.setGravity(Gravity.CENTER);
        circle.setBackground(round(0x14C8A24A, 40));
        circle.addView(vicon(iconRes, TEAL, 30), new LinearLayout.LayoutParams(dp(30), dp(30)));
        c.addView(circle, new LinearLayout.LayoutParams(dp(80), dp(80)));
        TextView t = tv(title, 17, NAVY, true);
        t.setGravity(Gravity.CENTER);
        c.addView(t, lp(16));
        TextView d = tv(sub, 13, MUTED, false);
        d.setGravity(Gravity.CENTER);
        c.addView(d, lp(6));
        if (action != null && run != null) {
            Button b = btn(action, TEAL);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { run.run(); }
            });
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bp.topMargin = dp(18);
            c.addView(b, bp);
        }
        return c;
    }

    GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    TextView chip(String s, int bg, int fg, int size) {
        TextView t = tv(s, size, fg, true);
        t.setBackground(round(bg, 20));
        t.setPadding(dp(10), dp(5), dp(10), dp(5));
        return t;
    }

    /** Photo band drawn with rounded corners; no scrim, the chips carry their own background. */
    FrameLayout photo(int res, int hDp, float radiusDp, boolean topOnly) {
        FrameLayout f = new FrameLayout(this);
        RoundedImage iv = new RoundedImage(this);
        iv.setImage(res, dp(radiusDp), topOnly);
        f.addView(iv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(hDp)));
        return f;
    }

    FrameLayout photo(String source,int height,float radius,boolean topOnly){
        FrameLayout f=new FrameLayout(this);RoundedImage im=new RoundedImage(this);im.setSource(source,dp(radius),topOnly);f.addView(im,new FrameLayout.LayoutParams(-1,dp(height)));return f;
    }

    /** Arabic mirrors the whole layout; every other language is left to right. */
    /** Arabic mirrors the whole layout; every other language is left to right. */
    /** Dark gradient over one edge of a photo, so chips and buttons stay readable on any image. */
    void scrim(FrameLayout ph, int heightDp, boolean fromTop) {
        View v = new View(this);
        GradientDrawable g = fromTop
                ? new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xC60A1F33, 0x000A1F33})
                : new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xD90A1F33, 0x000A1F33});
        v.setBackground(g);
        v.setClickable(false);
        v.setFocusable(false);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp), fromTop ? Gravity.TOP : Gravity.BOTTOM);
        ph.addView(v, p);
    }

    boolean rtl() { return li == 3; }

    void applyDirection(View root) {
        root.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
    }

    /** Fade and lift a block into place. Skipped in tests. */
    void enter(View v, int delayMs) {
        if (!motion) return;
        v.setAlpha(0f);
        v.setTranslationY(dp(14));
        v.animate().alpha(1f).translationY(0f).setStartDelay(delayMs).setDuration(280)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    /** Press feedback plus the tap action. */
    void tap(View v, final Runnable action) {
        if (v.getLayoutParams() == null || v.getLayoutParams().height == ViewGroup.LayoutParams.WRAP_CONTENT) v.setMinimumHeight(dp(48));
        v.setOnClickListener(new View.OnClickListener() {
            public void onClick(View x) { action.run(); }
        });
        v.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View x, android.view.MotionEvent e) {
                int a = e.getActionMasked();
                if (a == android.view.MotionEvent.ACTION_DOWN) {
                    x.animate().scaleX(0.975f).scaleY(0.975f).setDuration(90).start();
                } else if (a == android.view.MotionEvent.ACTION_UP
                        || a == android.view.MotionEvent.ACTION_CANCEL) {
                    x.animate().scaleX(1f).scaleY(1f).setDuration(130).start();
                }
                return false;
            }
        });
    }

    /** In-app toast: navy pill above the tab bar, fades in and out; the system toast only as a fallback. */
    void toast(String m) {
        try {
            final android.view.ViewGroup root = (android.view.ViewGroup) getWindow().getDecorView();
            final TextView v = tv(m, 13, Color.WHITE, true);
            v.setBackground(round(NAVY, 18));
            v.setPadding(dp(18), dp(11), dp(18), dp(11));
            v.setGravity(Gravity.CENTER);
            v.setElevation(dp(6));
            android.widget.FrameLayout.LayoutParams p =
                    new android.widget.FrameLayout.LayoutParams(-2, -2);
            p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            p.bottomMargin = dp(104);
            root.addView(v, p);
            v.setAlpha(0f);
            v.setTranslationY(dp(14));
            v.animate().alpha(1f).translationY(0f).setDuration(180).start();
            v.postDelayed(new Runnable() {
                public void run() {
                    v.animate().alpha(0f).setDuration(200).withEndAction(new Runnable() {
                        public void run() { try { root.removeView(v); } catch (Throwable ignore) { } }
                    }).start();
                }
            }, 2200);
        } catch (Throwable e) {
            Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
        }
    }

    void go(String s) { draftOpen=false;screen = s; render(); }

    /** Role used to paint the shell. Falls back to the last server-confirmed role while the server
     *  answers, so the bar does not flash empty. It never authorizes anything: every write and every
     *  privileged read still goes through CloudStore.isAdmin(), which only trusts the live profile
     *  read, so a stale cached role cannot act as an admin. */
    String uiRole() {
        Store.User u = store.session();
        if (u != null) return u.role;
        String c = store.cachedRole();
        return c == null ? "" : c;
    }
    boolean adminUi() { return "admin".equals(uiRole()); }
    boolean staffUi() { return "admin".equals(uiRole()) || "company".equals(uiRole()); }
    boolean roleReady() { return store.roleKnown(); }
    /** First departure with a free seat, or "" when the trip has none. */
    String firstOpenStart(String tripId) {
        for (Store.Departure d : store.departures(tripId)) if (d.seatsLeft > 0) return d.start;
        return "";
    }


    // ---------- render ----------
    /** System back leaves an inner screen for Home instead of closing the app. */
    @Override
    public void onBackPressed() {
        if (!"home".equals(screen) && !"login".equals(screen)) { go("home"); return; }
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
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFF7F2E8, 0xFFF7F2E8, 0xFFF7F2E8}));
        if (!"support".equals(screen)) stopSupportWatch();
        String liveUid = store.session() == null ? "" : store.session().uid;
        if (supportHeadWatch != null && (!supportHeadUid.equals(liveUid) || adminUi())) {
            supportHeadWatch.remove();
            supportHeadWatch = null;
            supportHeadUid = "";
            supportHeadTs = 0;
        }
        if (!adminUi() && store.cloud != null && store.session() != null && supportHeadWatch == null) {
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
        boolean staffShell = staffUi() && "home".equals(screen);
        if (!"login".equals(screen) && !staffShell && !customerHome() && !customerTabs() && !customerTrip() && !customerBook() && !customerConfirm()) root.addView(header());
        final boolean firstLoad = store.cloud != null && store.session() != null
                && !store.cloud.ready && "home".equals(screen);

        ScrollView sv = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(14), dp(12), dp(14), dp(150));
        if (firstLoad && !"login".equals(screen)) loadingBlock(body);
        else if ("login".equals(screen)) loginScreen(body);
        else if ("home".equals(screen)) homeScreen(body);
        else if ("trip".equals(screen)) tripScreen(body);
        else if ("book".equals(screen)) bookScreen(body);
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
        else if ("support".equals(screen)) supportScreen(body);
        if (store.cloud != null && store.cloud.fromCache) body.addView(offlineBanner(), 0);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        // The price and the way to book stay on screen: the trip page is long, and the money
        // question is the one thing a tourist must never have to hunt for.
        if ("trip".equals(screen) && !staffUi()) {
            final Store.Trip barTrip = store.trip(curTrip);
            if (barTrip != null) {
                LinearLayout bar = new LinearLayout(this);
                bar.setGravity(Gravity.CENTER_VERTICAL);
                bar.setBackground(round(0xFFFFFFFF, 0));
                bar.setElevation(dp(10));
                bar.setPadding(dp(16), dp(10), dp(16), dp(10));
                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.addView(tv(money(barTrip.price), 18, NAVY, true));
                col.addView(tv(T("per_person"), 11, MUTED, false));
                bar.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                boolean barOpen = !firstOpenStart(barTrip.id).isEmpty();
                Button bb = btn(barOpen ? T("book") : T("no_seats"), barOpen ? CORAL : MUTED);
                bb.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        if (!firstOpenStart(barTrip.id).isEmpty()) openBooking(barTrip);
                    }
                });
                bar.addView(bb, new LinearLayout.LayoutParams(dp(150), ViewGroup.LayoutParams.WRAP_CONTENT));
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
        if (navUser != null && !"login".equals(screen) && !"loading".equals(screen)) {
            root.addView(bottomNav(navUser), new LinearLayout.LayoutParams(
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

    /** Dark status-bar icons on the light background. Needs the decor view, so call it after setContentView. */
    private void lightSystemBars() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController wic = getWindow().getInsetsController();
                if (wic != null) wic.setSystemBarsAppearance(WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            } else if (Build.VERSION.SDK_INT >= 26) {
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            } else if (Build.VERSION.SDK_INT >= 23) {
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            }
        } catch (RuntimeException ignored) { }
    }

    /** Pads the screen root so content clears the status bar and navigation bar on every screen. */
    private void applySafeArea(View root) {
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int top, bottom;
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets sb = insets.getInsets(WindowInsets.Type.systemBars());
                    top = sb.top;
                    bottom = sb.bottom;
                } else {
                    top = insets.getSystemWindowInsetTop();
                    bottom = insets.getSystemWindowInsetBottom();
                }
                v.setPadding(0, top, 0, bottom);
                return insets;
            }
        });
    }

    static final String[][] WD = {
            {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"},
            {"\u0412\u0441", "\u041f\u043d", "\u0412\u0442", "\u0421\u0440", "\u0427\u0442", "\u041f\u0442", "\u0421\u0431"},
            {"Dom", "Lun", "Mar", "Mer", "Gio", "Ven", "Sab"},
            {"\u0623\u062d\u062f", "\u0627\u062b\u0646", "\u062b\u0644\u0627", "\u0623\u0631\u0628", "\u062e\u0645\u064a", "\u062c\u0645\u0639", "\u0633\u0628\u062a"}};
    static final String[] LNATIVE = {"English", "\u0420\u0443\u0441\u0441\u043a\u0438\u0439", "Italiano", "\u0627\u0644\u0639\u0631\u0628\u064a\u0629"};

    /** 0 = light bar, 1 = refined gradient. Both are slim: logo, short title, globe menu. */
    static int headerStyle = 1;

    /** Test hook: 0 synced, 1 loading, 2 offline; -1 uses the real connection state. */
    int dotForTest = -1;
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

    void showLangMenu(View anchor) {
        android.widget.PopupMenu pm = new android.widget.PopupMenu(this, anchor);
        pm.getMenu().setGroupCheckable(0, true, true);
        for (int i = 0; i < LN.length; i++) {
            android.view.MenuItem it = pm.getMenu().add(0, i, i, LNATIVE[i]);
            it.setCheckable(true);
            it.setChecked(i == li);
        }
        pm.setOnMenuItemClickListener(new android.widget.PopupMenu.OnMenuItemClickListener() {
            public boolean onMenuItemClick(android.view.MenuItem item) {
                li = item.getItemId();
                sp.edit().putString("lang", LN[li]).apply();
                render();
                return true;
            }
        });
        pm.show();
    }

    // ---------- login ----------
    void loginScreenOld(LinearLayout b) {
        b.setPadding(dp(20), dp(40), dp(20), dp(20));
        ImageView lg = new ImageView(this);
        lg.setImageResource(R.drawable.js_logo);
        lg.setAdjustViewBounds(true);
        b.addView(lg, new LinearLayout.LayoutParams(dp(120), dp(85)));
        b.addView(tv("Joe Sharm Travel", 28, NAVY, true), lp(6));
        b.addView(tv(T("tagline"), 14, MUTED, false), lp(6));
        b.addView(new Fx.Sea(this, motion), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(110)));

        final EditText name = field(T("name"), false);
        final EditText email = field(T("email"), false);
        final EditText pass = field(T("password"), true);
        b.addView(label(T("name")), lp(22));
        b.addView(name, lp(4));
        b.addView(label(T("email")), lp(10));
        b.addView(email, lp(4));
        b.addView(label(T("password")), lp(10));
        b.addView(pass, lp(4));

        final Button login = btn(T("login"), TEAL);
        login.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if(busy)return;busy=true;login.setEnabled(false);
                store.login(email.getText().toString(),pass.getText().toString(),new CloudStore.Done<Store.User>(){
                    public void ok(Store.User u){busy=false;if(u==null){login.setEnabled(true);toast(T("err_fill"));return;}screen="home";tab=0;render();}
                    public void fail(Exception e){busy=false;login.setEnabled(true);showError(e);}
                });
            }
        });
        b.addView(login, lp(18));

        final Button reg = btn(T("register"), CORAL);
        reg.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if(busy)return;busy=true;reg.setEnabled(false);
                store.register(name.getText().toString(),email.getText().toString(),pass.getText().toString(),new CloudStore.Done<Store.User>(){
                    public void ok(Store.User u){busy=false;if(u==null){reg.setEnabled(true);toast(T("err_fill"));return;}screen="home";tab=0;render();}
                    public void fail(Exception e){busy=false;reg.setEnabled(true);showError(e);}
                });
            }
        });
        b.addView(reg, lp(10));
        Button reset=btn(T("reset_pass"),MUTED);reset.setOnClickListener(v->{if(store.cloud!=null)store.cloud.resetPassword(email.getText().toString(),new CloudStore.Done<Void>(){public void ok(Void n){toast(T("reset_sent"));}public void fail(Exception e){showError(e);}});});b.addView(reset,lp(8));
        b.addView(tv(T("password_note"),12,MUTED,false),lp(8));
        b.addView(tv(T("pay_cash"), 12, MUTED, false), lp(18));
    }


    /** "welcome", "signup" or "signin". */
    String authMode = "welcome";
    String authError = "";

    GradientDrawable glass(int fill, float radius, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius);
        g.setStroke(dp(1), stroke);
        return g;
    }

    /** One row of the sign-in card: a sand circle with a navy icon, then a borderless field. */
    LinearLayout fieldRow(int kind, EditText e) { return fieldRow(kind, e, null); }

    /** The same row with one extra control at the end, such as the show-password toggle. */
    LinearLayout fieldRow(int kind, EditText e, View trailing) {
        String hh = String.valueOf(e.getHint()).replaceAll("\\s*[\\(\\uFF08].*$", "");
        e.setHint(hh);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout c = new FrameLayout(this);
        c.setBackground(round(0xFFF3ECDC, 40));
        final int k = kind;
        View ic;
        if (k == 1) { ImageView m = vicon(R.drawable.ic_mail, NAVY, 20); ic = m; }
        else if (k == 0) { ImageView m = vicon(R.drawable.ic_person, NAVY, 20); ic = m; }
        else {
            ic = new View(this) {
                protected void onDraw(android.graphics.Canvas cv) {
                    android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    p.setColor(NAVY);
                    float w = getWidth(), h = getHeight();
                    cv.drawRoundRect(new android.graphics.RectF(w * 0.18f, h * 0.45f, w * 0.82f, h * 0.88f), w * 0.1f, w * 0.1f, p);
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(w * 0.11f);
                    cv.drawArc(new android.graphics.RectF(w * 0.30f, h * 0.12f, w * 0.70f, h * 0.76f), 180, 180, false, p);
                }
            };
        }
        c.addView(ic, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        e.setBackground(null);
        e.setPadding(dp(12), dp(10), dp(8), dp(10));
        r.addView(c, new LinearLayout.LayoutParams(dp(40), dp(40)));
        r.addView(e, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (trailing != null) r.addView(trailing, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (rtl()) mirrorRow(r);
        return r;
    }

    LinearLayout fieldCard(int kind, EditText e) { return fieldCard(kind, e, null); }

    LinearLayout fieldCard(int kind, EditText e, View trailing) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(glass(Color.WHITE, dp(20), 0xFFEDE6D6));
        c.setElevation(dp(2));
        c.setPadding(dp(12), dp(4), dp(12), dp(4));
        c.addView(fieldRow(kind, e, trailing));
        return c;
    }

    View fieldDivider() {
        View v = new View(this);
        v.setBackgroundColor(0xFFEDE6D6);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        return v;
    }

    EditText glassField(String hint, boolean password, int type) {
        EditText e = field(hint, password);
        if (type != 0) e.setInputType(type | (password ? InputType.TYPE_TEXT_VARIATION_PASSWORD : 0));
        e.setTypeface(fontR());
        e.setBackground(glass(0xCCFFFFFF, dp(16), 0x66FFFFFF));
        e.setPadding(dp(16), dp(14), dp(16), dp(14));
        return e;
    }

    TextView linkText(String s, int color) {
        TextView t = tv(s, 14, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(10), dp(8), dp(10));
        return t;
    }

    void loginScreen(LinearLayout b) {
        b.setPadding(0, 0, 0, 0);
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
        if (welcome) buildWelcome(sheet); else if ("forgot".equals(authMode)) buildForgot(sheet); else buildAuthSheet(sheet, "signup".equals(authMode));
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

    String L4(String en, String ru, String it, String ar) { return new String[]{en, ru, it, ar}[li]; }

    void buildForgot(LinearLayout s) {
        final EditText email = glassField(T("email"), false, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        TextView info = tv(L4("Enter your email and we will send you a link to choose a new password.",
                "\u0412\u0432\u0435\u0434\u0438\u0442\u0435 email, \u0438 \u043c\u044b \u043e\u0442\u043f\u0440\u0430\u0432\u0438\u043c \u0441\u0441\u044b\u043b\u043a\u0443 \u0434\u043b\u044f \u043d\u043e\u0432\u043e\u0433\u043e \u043f\u0430\u0440\u043e\u043b\u044f.",
                "Inserisci la tua email e ti invieremo un link per scegliere una nuova password.",
                "\u0627\u0643\u062a\u0628 \u0628\u0631\u064a\u062f\u0643 \u0627\u0644\u0625\u0644\u0643\u062a\u0631\u0648\u0646\u064a \u0648\u0633\u0646\u0631\u0633\u0644 \u0644\u0643 \u0631\u0627\u0628\u0637\u0627\u064b \u0644\u0627\u062e\u062a\u064a\u0627\u0631 \u0643\u0644\u0645\u0629 \u0645\u0631\u0648\u0631 \u062c\u062f\u064a\u062f\u0629."), 14, MUTED, false);
        info.setGravity(Gravity.CENTER);
        s.addView(info, lp(4));
        s.addView(fieldCard(1, email), lp(18));
        final Button go = btn(L4("Send reset link", "\u041e\u0442\u043f\u0440\u0430\u0432\u0438\u0442\u044c \u0441\u0441\u044b\u043b\u043a\u0443", "Invia il link", "\u0625\u0631\u0633\u0627\u0644 \u0627\u0644\u0631\u0627\u0628\u0637"), CORAL);
        go.setOnClickListener(v -> {
            if (store.cloud != null) store.cloud.resetPassword(email.getText().toString(), new CloudStore.Done<Void>() {
                public void ok(Void x) { toast(T("reset_sent")); authMode = "signin"; render(); }
                public void fail(Exception e) { showError(e); }
            });
        });
        s.addView(go, lp(18));
        TextView back = linkText((rtl() ? "\u2192  " : "\u2190  ") + T("auth_signin"), NAVY);
        back.setOnClickListener(v -> { authMode = "signin"; render(); });
        s.addView(back, lp(10));
    }

    void buildWelcome(LinearLayout s) {
        Button up = btn(T("auth_signup"), CORAL);
        up.setOnClickListener(v -> { authMode = "signup"; render(); });
        s.addView(up, lp(0));
        Button g = btn(T("auth_google"), 0xFFFFFFFF);
        g.setTextColor(NAVY);
        g.setBackground(glass(0xFFFFFFFF, dp(18), 0xFFD9CFB8));
        g.setOnClickListener(v -> startGoogle());
        s.addView(g, lp(12));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        TextView a = tv(T("auth_have") + " ", 14, MUTED, false);
        TextView c = tv(T("auth_signin"), 14, NAVY, true);
        c.setPaintFlags(c.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        row.addView(a); row.addView(c);
        if (rtl()) mirrorRow(row);
        row.setPadding(0, dp(4), 0, dp(0));
        c.setOnClickListener(v -> { authMode = "signin"; render(); });
        s.addView(row, lp(4));
        TextView guest = linkText(T("auth_guest"), NAVY);
        guest.setOnClickListener(v -> enterGuest());
        s.addView(guest, lp(0));
    }

    void buildAuthSheet(LinearLayout s, final boolean signup) {
        final EditText name = signup ? glassField(L4("Full name", "\u041f\u043e\u043b\u043d\u043e\u0435 \u0438\u043c\u044f", "Nome completo", "\u0627\u0644\u0627\u0633\u0645 \u0627\u0644\u0643\u0627\u0645\u0644"), false, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PERSON_NAME | InputType.TYPE_TEXT_FLAG_CAP_WORDS) : null;
        final TextView nameErr = tv(L4("Please enter your first and last name.", "\u0412\u0432\u0435\u0434\u0438\u0442\u0435 \u0438\u043c\u044f \u0438 \u0444\u0430\u043c\u0438\u043b\u0438\u044e.", "Inserisci nome e cognome.", "\u0627\u0643\u062a\u0628 \u0627\u0644\u0627\u0633\u0645 \u0627\u0644\u0623\u0648\u0644 \u0648\u0627\u0633\u0645 \u0627\u0644\u0639\u0627\u0626\u0644\u0629."), 12, RED, false);
        nameErr.setVisibility(View.GONE);
        final EditText email = glassField(T("email"), false, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setAutofillHints(android.view.View.AUTOFILL_HINT_EMAIL_ADDRESS);
        final EditText pass = glassField(T("password"), true, InputType.TYPE_CLASS_TEXT);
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
        if (signup) { s.addView(fieldCard(0, name), lp(0)); s.addView(nameErr, lp(4)); }
        s.addView(fieldCard(1, email), lp(signup ? 10 : 0));
        s.addView(fieldCard(2, pass, eye), lp(10));
        if (!signup) {
            TextView fg = tv(T("auth_forgot"), 13, TEAL, true);
            fg.setPadding(dp(4), dp(8), dp(4), dp(2));
            fg.setGravity(rtl() ? Gravity.START : Gravity.END);
            fg.setOnClickListener(v -> { authMode = "forgot"; render(); });
            s.addView(fg, lp(2));
        }
        final Button go = btn(T(signup ? "auth_signup" : "auth_signin"), CORAL);
        go.setOnClickListener(v -> {
            if (busy) return;
            if (signup) {
                String nm = name.getText().toString().trim();
                if (nm.isEmpty() || nm.split("\\s+").length < 2) { nameErr.setVisibility(View.VISIBLE); name.requestFocus(); return; }
                nameErr.setVisibility(View.GONE);
            }
            busy = true; go.setEnabled(false);
            CloudStore.Done<Store.User> d = new CloudStore.Done<Store.User>() {
                public void ok(Store.User u) { busy = false; if (u == null) { go.setEnabled(true); toast(T("err_fill")); return; } screen = "home"; tab = 0; render(); maybeTour(); }
                public void fail(Exception e) { busy = false; go.setEnabled(true); showError(e); }
            };
            if (signup) store.register(name.getText().toString(), email.getText().toString(), pass.getText().toString(), d);
            else store.login(email.getText().toString(), pass.getText().toString(), d);
        });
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

    static final String GOOGLE_WEB_CLIENT = "135256327080-m8ouk4gf4mkmvppvlakj3jb7rt8gsq2c.apps.googleusercontent.com";
    void startGoogle() {
        if (store.cloud == null) { toast("Google"); return; }
        if (busy) return;
        busy = true;
        final androidx.credentials.CredentialManager cm = androidx.credentials.CredentialManager.create(this);
        com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption opt =
                new com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption.Builder(GOOGLE_WEB_CLIENT).build();
        androidx.credentials.GetCredentialRequest req = new androidx.credentials.GetCredentialRequest.Builder().addCredentialOption(opt).build();
        cm.getCredentialAsync(this, req, new android.os.CancellationSignal(), getMainExecutor(),
                new androidx.credentials.CredentialManagerCallback<androidx.credentials.GetCredentialResponse, androidx.credentials.exceptions.GetCredentialException>() {
            public void onResult(androidx.credentials.GetCredentialResponse r) {
                try {
                    androidx.credentials.Credential c = r.getCredential();
                    com.google.android.libraries.identity.googleid.GoogleIdTokenCredential gc =
                            com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.createFrom(c.getData());
                    store.cloud.googleSignIn(gc.getIdToken(), new CloudStore.Done<Store.User>() {
                        public void ok(Store.User u) { busy = false; if (u == null) { toast(T("google_err") + "0"); return; } screen = "home"; tab = 0; render(); maybeTour(); }
                        public void fail(Exception e) { busy = false; showError(e); }
                    });
                } catch (Exception e) { busy = false; toast(T("google_err") + e.getClass().getSimpleName()); }
            }
            public void onError(androidx.credentials.exceptions.GetCredentialException e) {
                busy = false;
                if (e instanceof androidx.credentials.exceptions.GetCredentialCancellationException) return;
                toast(T("google_err") + e.getType());
            }
        });
    }
    boolean isGuest() { Store.User u = store.session(); return u != null && "guest".equals(u.role); }
    void enterGuest() { store.guest(); screen = "home"; tab = 0; render(); maybeTour(); }
    /** Sends a guest back to the sign-in sheet. */
    void promptSignIn() { store.logout(); authMode = "signin"; screen = "login"; render(); }
    View guestLine() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL | (rtl() ? Gravity.RIGHT : Gravity.LEFT));
        TextView a = tv(T("guest_card_t") + "  ", 12, MUTED, false);
        TextView l = tv(T("auth_signin"), 12, NAVY, true);
        l.setPaintFlags(l.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        l.setOnClickListener(v -> promptSignIn());
        r.addView(a); r.addView(l);
        if (rtl()) mirrorRow(r);
        return r;
    }
    View guestCard() {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("guest_card_t"), 15, NAVY, true));
        c.addView(tv(T("guest_card_s"), 12, MUTED, false), lp(4));
        Button b = btn(T("auth_signin"), CORAL);
        b.setOnClickListener(v -> promptSignIn());
        c.addView(b, lp(10));
        return c;
    }
    /**
     * The confirm-your-email card: the same frosted card the rest of the app uses, with the
     * address the link went to and one clear action. Built as a view so a preview can render it.
     */
    View verifyScreen(String email) {
        return verifyScreen(email, null, null);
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

    /** Booking needs a confirmed email (Google accounts are confirmed already). */
    void requireVerified(final Runnable proceed) {
        if (store.cloud == null || store.cloud.isVerified()) { proceed.run(); return; }
        showVerifyDialog(proceed);
    }

    /** The confirm-your-email card in a fullscreen dialog. */
    void showVerifyDialog(final Runnable proceed) {
        showVerifyDialog(proceed, store.cloud == null ? "" : store.cloud.currentEmail());
    }

    void showVerifyDialog(final Runnable proceed, final String em) {
        final android.app.Dialog dlg = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFF7F2E8, 0xFFF7F2E8, 0xFFF7F2E8}));
        View body = verifyScreen(em, new Runnable() {
            public void run() {
                dlg.dismiss();
                store.cloud.checkVerified(new CloudStore.Done<Boolean>() {
                    public void ok(Boolean v) {
                        if (v) proceed.run();
                        else { toast(T("verify_not_yet")); requireVerified(proceed); }
                    }
                    public void fail(Exception e) { showError(e); }
                });
            }
        }, new Runnable() {
            public void run() {
                store.cloud.sendVerification(new CloudStore.Done<Void>() {
                    public void ok(Void v) { toast(T("verify_sent")); }
                    public void fail(Exception e) { showError(e); }
                });
            }
        });
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER);
        flp.setMargins(dp(20), 0, dp(20), 0);
        root.addView(body, flp);
        dlg.setContentView(root);
        dlg.show();
    }
    void maybeTour() {
        String key = "tour_" + (staffUi() ? "staff" : "tourist");
        if (sp.getBoolean(key, false)) return;
        sp.edit().putBoolean(key, true).apply();
        showTour();
    }

    /** A short card tour for the current role: tourist and guest see the trip flow, staff the admin flow. */
    View tourCard() {
        LinearLayout c = (LinearLayout) card(16);
        TextView t = tv(T("tour_replay"), 14, TEAL, true);
        c.addView(t);
        c.setOnClickListener(v -> showTour());
        return c;
    }

    android.graphics.drawable.Drawable circlePhoto(int res, int size) {
        android.graphics.Bitmap src = android.graphics.BitmapFactory.decodeResource(getResources(), res);
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
        if (src != null) {
            float sc = Math.max(size / (float) src.getWidth(), size / (float) src.getHeight());
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.postScale(sc, sc);
            m.postTranslate((size - src.getWidth() * sc) / 2f, (size - src.getHeight() * sc) / 2f);
            android.graphics.BitmapShader sh = new android.graphics.BitmapShader(src, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
            sh.setLocalMatrix(m);
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            p.setShader(sh);
            new android.graphics.Canvas(out).drawCircle(size / 2f, size / 2f, size / 2f, p);
        }
        return new android.graphics.drawable.BitmapDrawable(getResources(), out);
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
                View v = new View(MainActivity.this);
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

    TextView label(String s) {
        TextView t = tv(s, 13, INK, true);
        t.setPadding(dp(4), 0, dp(4), 0);
        if (rtl()) { t.setGravity(Gravity.START); t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); }
        return t;
    }

    EditText field(String hint, boolean password) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(0xFF7C8D99);
        e.setTextColor(INK);
        e.setTextSize(15);
        e.setSingleLine(true);
        if (password) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(12));
        g.setStroke(dp(1), 0x33000000);
        e.setBackground(g);
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        return e;
    }

    // ---------- bottom navigation ----------
    java.util.Locale loc() {
        if (li == 1) return new java.util.Locale("ru");
        if (li == 2) return java.util.Locale.ITALIAN;
        if (li == 3) return java.util.Locale.forLanguageTag("ar-u-nu-latn");
        return java.util.Locale.ENGLISH;
    }

    String navLabel(String k) {
        if (k.equals("nav_explore")) return new String[]{"Explore", "Обзор", "Esplora", "استكشف"}[li];
        if (k.equals("nav_account")) return new String[]{"Account", "Аккаунт", "Account", "حسابي"}[li];
        return T(k);
    }

    String exploreCat = "";
    /** Explore tab: a 2 column grid of categories; a tap opens that category's trips as a list. */
    void exploreScreen(LinearLayout b) {
        Store.User u = store.session();
        tabWordmark(b);
        if (!exploreCat.isEmpty()) {
            TextView back = tv((rtl() ? "\u2192  " : "\u2190  ") + T(Store.catKey(exploreCat)), 24, NAVY, true);
            back.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
            back.setOnClickListener(v -> { exploreCat = ""; render(); });
            b.addView(back, lp(14));
            int n = 0;
            for (Store.Trip t : store.trips()) {
                if (!tripVisible(t, u) || !Store.catOf(t).equals(exploreCat)) continue;
                n++;
                b.addView(tripCardH(t), lp(12));
            }
            if (n == 0) b.addView(emptyState(R.drawable.ic_trips, T("no_trips"), L4("Trips will appear here once they are published.", "\u041f\u043e\u0435\u0437\u0434\u043a\u0438 \u043f\u043e\u044f\u0432\u044f\u0442\u0441\u044f \u0437\u0434\u0435\u0441\u044c \u043f\u043e\u0441\u043b\u0435 \u043f\u0443\u0431\u043b\u0438\u043a\u0430\u0446\u0438\u0438.", "Le gite appariranno qui dopo la pubblicazione.", "\u0627\u0644\u0631\u062d\u0644\u0627\u062a \u0647\u062a\u0638\u0647\u0631 \u0647\u0646\u0627 \u0628\u0639\u062f \u0645\u0627 \u062a\u062a\u0646\u0634\u0631."), null, null), lp(6));
            return;
        }
        tabTitle(b, navLabel("nav_explore"));
        addWhatsAppHelp(b);
        exploreTop(b);
        catGrid(b, false);
    }

    void catGrid(LinearLayout b, final boolean fromHome) {
        Store.User u = store.session();
        java.util.List<String> cats = new java.util.ArrayList<String>();
        for (String c : Store.CATS) if (!c.equals("offers")) cats.add(c);
        for (int k = 0; k < cats.size(); k += 2) {
            LinearLayout r2 = new LinearLayout(this);
            for (int m = 0; m < 2; m++) {
                LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (m == 1) { if (rtl()) l2.rightMargin = dp(12); else l2.leftMargin = dp(12); }
                if (k + m >= cats.size()) { r2.addView(new View(this), l2); continue; }
                final String cat = cats.get(k + m);
                int cnt = 0;
                for (Store.Trip t : store.trips()) if (tripVisible(t, u) && Store.catOf(t).equals(cat)) cnt++;
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(dp(8), dp(fromHome ? 9 : 18), dp(8), dp(fromHome ? 8 : 16));
                cell.setBackground(glassBg(20));
                cell.setElevation(dp(1));
                ImageView ic = vicon(catIcon(cat), NAVY, fromHome ? 20 : 26);
                ic.setPadding(dp(fromHome ? 10 : 14), dp(fromHome ? 10 : 14), dp(fromHome ? 10 : 14), dp(fromHome ? 10 : 14));
                ic.setBackground(round(0x33C8A24A, 40));
                cell.addView(ic, new LinearLayout.LayoutParams(dp(fromHome ? 40 : 60), dp(fromHome ? 40 : 60)));
                TextView nm = tv(T(Store.catKey(cat)), fromHome ? 13 : 14, INK, true);
                nm.setGravity(Gravity.CENTER);
                nm.setMaxLines(2);
                nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
                cell.addView(nm, lp(fromHome ? 6 : 10));
                TextView ct = tv(LocalizedLabels.tripCount(cnt, li), fromHome ? 10 : 11, MUTED, false);
                ct.setGravity(Gravity.CENTER);
                cell.addView(ct, lp(2));
                cell.setOnClickListener(v -> { exploreCat = cat; if (fromHome) tab = 1; render(); });
                r2.addView(cell, l2);
            }
            if (rtl()) mirrorRow(r2);
            b.addView(r2, lp(fromHome ? 8 : 12));
        }
    }

    String[] navKeys(Store.User u) {
        if ("admin".equals(u.role)) return new String[]{"nav_home", "nav_manage", "nav_bookings", "nav_reviews", "nav_profile"};
        if ("company".equals(u.role)) return new String[]{"nav_home", "nav_manage", "nav_bookings", "nav_profile"};
        return new String[]{"nav_home", "nav_explore", "nav_bookings", "nav_account"};
    }

    int[] navRes(Store.User u) {
        if ("admin".equals(u.role)) return new int[]{R.drawable.ic_home, R.drawable.ic_grid,
                R.drawable.ic_ticket, R.drawable.ic_star, R.drawable.ic_person};
        if ("company".equals(u.role)) return new int[]{R.drawable.ic_home, R.drawable.ic_grid,
                R.drawable.ic_ticket, R.drawable.ic_person};
        return new int[]{R.drawable.ic_home, R.drawable.ic_globe,
                R.drawable.ic_ticket, R.drawable.ic_person};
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
                addWhatsAppHelp(b);
                homeListSection(b);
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
            if (adminUi()) AdminExtra.todayPanel(this, b);
            homeListSection(b);
            if (adminUi()) AdminExtra.exportButton(this, b);
        } else if (tab == 1) {
            tabWordmark(b);
            tabTitle(b, T("manage_t"));
            manageList(b);
            addTripButton(b);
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

    /** Small filled pill button for the manage-row actions. */
    TextView actionPill(String s, int color) {
        TextView v = tv(s, 11, Color.WHITE, true);
        v.setGravity(Gravity.CENTER);
        v.setBackground(round(color, 14));
        v.setPadding(dp(12), dp(6), dp(12), dp(6));
        // 48dp is the smallest touch target the quality bar allows.
        v.setMinHeight(dp(48));
        v.setMinWidth(dp(64));
        return v;
    }

    /** Thin strip that says the screen is showing saved data, with a tap to retry the server read. */
    View offlineBanner() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(round(0x1FC8A24A, 14));
        r.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView t = tv(L4("No connection - showing saved data. Tap to retry.",
                "\u041d\u0435\u0442 \u0441\u0435\u0442\u0438 - \u043f\u043e\u043a\u0430\u0437\u0430\u043d\u044b \u0441\u043e\u0445\u0440\u0430\u043d\u0451\u043d\u043d\u044b\u0435 \u0434\u0430\u043d\u043d\u044b\u0435. \u041d\u0430\u0436\u043c\u0438\u0442\u0435, \u0447\u0442\u043e\u0431\u044b \u043f\u043e\u0432\u0442\u043e\u0440\u0438\u0442\u044c.",
                "Nessuna connessione - dati salvati. Tocca per riprovare.",
                "\u0645\u0641\u064a\u0634 \u0646\u062a - \u0628\u0646\u0639\u0631\u0636 \u0622\u062e\u0631 \u0628\u064a\u0627\u0646\u0627\u062a \u0645\u062d\u0641\u0648\u0638\u0629. \u0627\u0636\u063a\u0637 \u0644\u0644\u0645\u062d\u0627\u0648\u0644\u0629 \u062a\u0627\u0646\u064a."), 12, NAVY, false);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (store.cloud == null) return;
                store.cloud.resume(new CloudStore.Done<Store.User>() {
                    public void ok(Store.User u) { render(); }
                    public void fail(Exception e) { render(); }
                });
            }
        });
        return r;
    }

    /** Delete confirm sheet: only a tap on Delete removes the trip and its departures. */
    void confirmDeleteTrip(final Store.Trip t) {
        if (busy) return;
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), 0);
        f.addView(tv(T("delete"), 17, NAVY, true));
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
        TextView num = tv(number, 16, INK, true);
        num.setTextDirection(View.TEXT_DIRECTION_LTR);
        num.setGravity(Gravity.START);
        c.addView(num, lp(2));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button wa = btn(T("contact_wa"), GREENOK);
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

    /** Cancel confirm sheet: only a tap on Cancel booking cancels, and the seats go back. */
    /** Admin: the tourist typed the wrong hotel, so the desk fixes the pickup point on the booking. */
    void pickupDialog(final Store.Booking k) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), 0);
        f.addView(tv(T("edit_pickup"), 17, NAVY, true));
        f.addView(tv(T("edit_pickup_note"), 12, MUTED, false), lp(6));
        final EditText field = field(T("pickup_hint"), false);
        field.setText(k.pickup);
        f.addView(field, lp(10));
        final Dialog dlg = sheet(f);
        Button save = btn(T("save_changes"), TEAL);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String pv = field.getText().toString().trim();
                if (pv.isEmpty()) { toast(T("pickup_hint")); return; }
                save.setEnabled(false);
                store.cloud.updatePickup(k.id, pv, new CloudStore.Done<Void>() {
                    public void ok(Void x) { dlg.dismiss(); toast(T("saved")); render(); }
                    public void fail(Exception e) { save.setEnabled(true); showError(e); }
                });
            }
        });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(0, dp(10), 0, dp(18));
        f.addView(save, sp);
        dlg.show();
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
            mid.addView(tv(T("departures") + ": " + deps.size(), 11, TEAL, false), lp(2));
            mid.addView(tv(t.active ? T("visible") : T("hidden_tag"), 11,
                    t.active ? GREENOK : 0xFFB3412A, true), lp(3));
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
        if (shown == 0) b.addView(emptyState(R.drawable.ic_trips, T("no_trips"),
                T("tagline"), null, null), lp(10));
    }

    private void showTripActions(final Store.Trip t) {
        String[] items = {T("trip_status"), T(t.active ? "hide" : "unhide"), T("duplicate"), T("delete")};
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(T("trip_actions"))
                .setItems(items, (d, index) -> {
                    if (index == 0) departuresDialog(t);
                    else if (index == 1) setTripVisibility(t);
                    else if (index == 2) duplicateTrip(t);
                    else if (index == 3) confirmDeleteTrip(t);
                })
                .setNegativeButton(T("cancel"), null).create();
        dialog.show();
        if (rtl() && dialog.getWindow() != null) {
            dialog.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        }
    }

    private void setTripVisibility(Store.Trip t) {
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
                    new android.app.AlertDialog.Builder(MainActivity.this)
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
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (rtl()) p.leftMargin = dp(6); else p.rightMargin = dp(6);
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
        TextView c = tv(label, 12, NAVY, true);
        c.setBackground(round(sel ? CORAL : 0xFFEFE8D8, 18));
        c.setPadding(dp(14), dp(8), dp(14), dp(8));
        c.setSingleLine(true);
        c.setGravity(Gravity.CENTER);
        return c;
    }

    /** Profile and account: who is signed in, the language, the currency and the way out. */
    void settingsScreen(LinearLayout b) {
        Store.User u = store.session();
        final int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        if (customerSettings()) tabWordmark(b);
        TextView stt = tv(navLabel("nav_account"), 26, NAVY, true);
        stt.setGravity(ga);
        b.addView(stt, lp(customerSettings() ? 14 : 2));

        LinearLayout idc = whiteCard(16);
        if (isGuest()) {
            idc.addView(tv(T("guest_card_t"), 15, NAVY, true));
            TextView gs = tv(T("guest_card_s"), 12, MUTED, false);
            gs.setGravity(ga);
            idc.addView(gs, lp(4));
            Button si = btn(T("auth_signin"), CORAL);
            tap(si, new Runnable() { public void run() { promptSignIn(); } });
            idc.addView(si, lp(12));
        } else if (u != null) {
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            String initial = u.name == null || u.name.trim().isEmpty() ? "J"
                    : u.name.trim().substring(0, 1).toUpperCase(loc());
            TextView av = tv(initial, 20, NAVY, true);
            av.setGravity(Gravity.CENTER);
            av.setBackground(round(CORAL, 26));
            top.addView(av, new LinearLayout.LayoutParams(dp(52), dp(52)));
            LinearLayout tt = new LinearLayout(this);
            tt.setOrientation(LinearLayout.VERTICAL);
            String dnm = friendlyName(u.name);
            if (dnm.isEmpty()) dnm = friendlyName(u.email);
            TextView nmv = tv(dnm, 16, NAVY, true);
            nmv.setMaxLines(2);
            nmv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tt.addView(nmv);
            TextView emv = tv(u.email, 12, MUTED, false);
            emv.setMaxLines(1);
            emv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tt.addView(emv, lp(3));
            LinearLayout.LayoutParams ttlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (rtl()) ttlp.rightMargin = dp(12); else ttlp.leftMargin = dp(12);
            top.addView(tt, ttlp);
            top.addView(chip(T("r_" + u.role), 0x1AC8A24A, NAVY, 11));
            if (rtl()) mirrorRow(top);
            idc.addView(top);
            TextView out = tv(T("sign_out"), 13, RED, true);
            out.setPadding(dp(2), dp(12), dp(2), dp(2));
            out.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { store.logout(); authMode = "welcome"; screen = "login"; render(); }
            });
            idc.addView(out);
        }
        b.addView(idc, lp(12));

        LinearLayout lc = whiteCard(16);
        lc.addView(tv(L4("Language", "\u042f\u0437\u044b\u043a", "Lingua", "\u0627\u0644\u0644\u063a\u0629"), 13, TEAL, true));
        langRow(lc);
        b.addView(lc, lp(10));

        if (!staffUi()) currencyCard(b);

        LinearLayout rc = whiteCard(16);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(tv(T("set_reminders"), 14, INK, true));
        txt.addView(tv(T("set_reminder_sub"), 11, MUTED, false), lp(3));
        row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final boolean[] on = {sp.getBoolean("reminders", true)};
        final TextView tog = tv(on[0] ? T("on") : T("off"), 12, Color.WHITE, true);
        tog.setBackground(round(on[0] ? TEAL : 0xFFB8C4CA, 18));
        tog.setPadding(dp(14), dp(7), dp(14), dp(7));
        tog.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                on[0] = !on[0];
                sp.edit().putBoolean("reminders", on[0]).apply();
                tog.setText(on[0] ? T("on") : T("off"));
                tog.setBackground(round(on[0] ? TEAL : 0xFFB8C4CA, 18));
            }
        });
        row.addView(tog);
        if (rtl()) mirrorRow(row);
        rc.addView(row);
        b.addView(rc, lp(10));

        Extras.referralCard(this, b);
        LinearLayout sup = whiteCard(16);
        sup.addView(tv(T("support_chat"), 14, INK, true));
        if (supportHasNew()) sup.addView(tv(T("support_new"), 12, CORAL, true), lp(4));
        Button supB = btn(T("support_chat"), supportHasNew() ? CORAL : NAVY);
        supB.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { screen = "support"; render(); }
        });
        sup.addView(supB, lp(10));
        b.addView(sup, lp(10));
        b.addView(tourCard(), lp(10));
        LinearLayout ac = whiteCard(16);
        ac.addView(tv(T("set_app"), 14, INK, true));
        ac.addView(tv("Joe Sharm Travel \u00b7 v" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")", 12, MUTED, false), lp(4));
        legalLinks(ac);
        b.addView(ac, lp(10));
    }

    void profileScreen(LinearLayout b) {
        Store.User u = store.session();
        if (u == null) { screen = "login"; render(); return; }
        TextView pttl = tv(T("nav_profile"), 26, NAVY, true);
        pttl.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        b.addView(pttl, lp(14));
        LinearLayout c1 = (LinearLayout) card(16);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        String pn = friendlyName(u.name);
        if (pn.isEmpty()) pn = friendlyName(u.email);
        if (pn.isEmpty()) pn = u.email;
        String initial = pn.trim().isEmpty() ? "J" : pn.trim().substring(0, 1).toUpperCase(loc());
        TextView av = tv(initial, 20, Color.WHITE, true);
        av.setGravity(Gravity.CENTER);
        av.setBackground(round(TEAL, 28));
        top.addView(av, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout tt = new LinearLayout(this);
        tt.setOrientation(LinearLayout.VERTICAL);
        tt.setPadding(dp(14), 0, 0, 0);
        TextView pnv = tv(pn, 16, INK, true);
        pnv.setSingleLine(true);
        pnv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tt.addView(pnv);
        TextView pev = tv(u.email, 12, MUTED, false);
        pev.setSingleLine(true);
        pev.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tt.addView(pev, lp(2));
        tt.addView(chip(T("r_" + u.role), 0x1AC8A24A, NAVY, 11), lp(6));
        top.addView(tt);
        c1.addView(top);
        b.addView(c1, lp(12));

        if (u.blocked) {
            LinearLayout cb = (LinearLayout) card(16);
            cb.addView(tv(T("blocked_note"), 13, RED, true));
            b.addView(cb, lp(10));
        }
        LinearLayout c2 = (LinearLayout) card(16);
        c2.addView(tv(T("set_lang"), 14, INK, true));
        langRow(c2);
        b.addView(c2, lp(10));

        if (adminUi()) statsCard(b);
        if (adminUi()) AdminExtra.usersCard(this, b);
        if (adminUi()) AdminExtra.activityCard(this, b);
        if (adminUi()) AdminExtra.guidesCard(this, b);
        if (adminUi()) AdminExtra.broadcastCard(this, b);
        if (adminUi()) AdminExtra.moneyCard(this, b);
        if (adminUi()) AdminExtra.bestSellers(this, b);

        quickLinksCard(b);
        pushDiagCard(b);
        notifCard(b);

        if (!staffUi()) {
            LinearLayout cs = (LinearLayout) card(16);
            cs.addView(tv(T("support_title"), 14, INK, true));
            contactBlock(cs, "support", "");
            contactBlock(cs, "guide", "");
            b.addView(cs, lp(10));
        }
        if (adminUi()) AdminExtra.supportInbox(this, b);
        if (adminUi()) contactsEditor(b);
        securityCard(b);
        aboutCard(b);

        LinearLayout c3 = (LinearLayout) card(16);
        TextView out = tv(T("sign_out"), 14, RED, true);
        out.setPadding(0, dp(6), 0, dp(6));
        out.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { store.logout(); screen = "login"; render(); }
        });
        c3.addView(out);
        b.addView(tourCard(), lp(10));
        b.addView(c3, lp(10));
    }

    /** The admin can rename the business; every screen header shows the same name. */
    String business() {
        String n = store == null ? "" : store.contacts().get("business");
        return n == null || n.trim().isEmpty() ? Store.DEFAULT_BUSINESS : n.trim();
    }

    /** Shortcuts to the main staff tabs. */
    void quickLinksCard(LinearLayout b) {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("quick_links"), 14, INK, true));
        linkRow(c, T("manage_t"), 1);
        linkRow(c, T("nav_bookings"), 2);
        if (adminUi()) linkRow(c, T("nav_reviews"), 3);
        b.addView(c, lp(10));
    }

    void linkRow(LinearLayout c, String label, final int target) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView lb = tv(label, 14, INK, false);
        LinearLayout.LayoutParams lbp = new LinearLayout.LayoutParams(0, -2, 1f);
        lbp.rightMargin = dp(10); lbp.leftMargin = dp(10);
        row.addView(lb, lbp);
        TextView ch = tv(rtl() ? "\u2039" : "\u203A", 18, TEAL, true);
        row.addView(ch);
        if (rtl()) { lb.setGravity(Gravity.START); lb.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); mirrorRow(row); }
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { tab = target; screen = "home"; render(); }
        });
        c.addView(row, lp(8));
    }

    /** One card that tells the user, and support, whether pushes can reach this phone. */
    void pushDiagCard(LinearLayout b) {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(L4("Notification check", "\u041f\u0440\u043e\u0432\u0435\u0440\u043a\u0430 \u0443\u0432\u0435\u0434\u043e\u043c\u043b\u0435\u043d\u0438\u0439", "Controllo notifiche", "\u0641\u062d\u0635 \u0627\u0644\u0625\u0634\u0639\u0627\u0631\u0627\u062a"), 14, INK, true));
        boolean perm = Notif.canPost(this);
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
        c.addView(tv(L4("Last restart: ", "\u041f\u043e\u0441\u043b\u0435\u0434\u043d\u0438\u0439 \u043f\u0435\u0440\u0435\u0437\u0430\u043f\u0443\u0441\u043a: ", "Ultimo riavvio: ", "\u0622\u062e\u0631 \u0625\u0639\u0627\u062f\u0629 \u062a\u0634\u063a\u064a\u0644: ") + restart, 11, MUTED, false), lp(2));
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
        b.addView(c, lp(10));
    }

    /** Per-type switches plus a test button that posts a real sample notification. */
    void notifCard(LinearLayout b) {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("notif_settings"), 14, INK, true));
        notifRow(c, T("notif_new_t"), Notif.CH_BOOKING);
        notifRow(c, T("notif_review_t"), Notif.CH_REVIEW);
        notifRow(c, T("notif_cancel"), Notif.CH_CANCEL);
        b.addView(c, lp(10));
    }

    void notifRow(LinearLayout c, final String label, final String ch) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView lb = tv(label, 13, INK, false);
        LinearLayout.LayoutParams lbp = new LinearLayout.LayoutParams(0, -2, 1f);
        lbp.rightMargin = dp(10); lbp.leftMargin = dp(10);
        row.addView(lb, lbp);
        TextView test = tv(T("notif_test"), 12, TEAL, true);
        test.setPadding(dp(10), dp(4), dp(10), dp(4));
        test.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Notif.post(MainActivity.this, label, T("notif_test_body"),
                        7000 + (Math.abs(ch.hashCode()) % 500), ch);
            }
        });
        android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(Notif.enabled(this, ch));
        final String key = "notif_" + ch;
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                sp.edit().putBoolean(key, on).apply();
            }
        });
        row.addView(test);
        row.addView(sw);
        if (rtl()) { lb.setGravity(Gravity.START); lb.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); mirrorRow(row); }
        c.addView(row, lp(4));
    }

    /** Change-password entry point; the work itself is Firebase Auth, free on every plan. */
    void securityCard(LinearLayout b) {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("sec_title"), 14, INK, true));
        Button cp = btn(T("sec_change_pw"), NAVY);
        cp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { changePasswordDialog(); }
        });
        c.addView(cp, lp(8));
        b.addView(c, lp(10));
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

    /** Privacy and terms links, shown wherever the app shows its version. */
    void legalLinks(LinearLayout c) {
        TextView pv = tv(T("privacy_title"), 13, TEAL, true);
        pv.setPadding(0, dp(8), 0, dp(4));
        pv.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { screen = "privacy"; render(); } });
        c.addView(pv);
        TextView tm = tv(T("terms_title"), 13, TEAL, true);
        tm.setPadding(0, dp(4), 0, dp(2));
        tm.setOnClickListener(new View.OnClickListener() { public void onClick(View x) { screen = "terms"; render(); } });
        c.addView(tm);
    }

    /** Version line, so support questions can name the exact build. */
    void aboutCard(LinearLayout b) {
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("about_title"), 14, INK, true));
        String v;
        try { v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Exception e) { v = null; }
        if (v == null || v.isEmpty()) v = "1.0";
        int dash = v.indexOf('-');
        if (dash > 0) v = v.substring(0, dash);
        c.addView(tv(Store.DEFAULT_BUSINESS + " \u00B7 v" + v, 12, MUTED, false), lp(4));
        legalLinks(c);
        b.addView(c, lp(10));
    }

    /** Full statistics for the admin: bookings, cancellations, money and reviews from the live lists. */
    void statsCard(LinearLayout b) {
        List<Store.Booking> bs = staffBookings();
        int total = bs.size(), cancelled = 0;
        long revenue = 0, collected = 0;
        for (Store.Booking k : bs) {
            if ("cancelled".equals(k.status)) { cancelled++; continue; }
            revenue += k.amount;
            collected += k.paidTotal();
        }
        List<Store.Review> rv = store.reviewsAll();
        int rsum = 0;
        for (Store.Review r : rv) rsum += Math.max(1, Math.min(5, r.rating));
        double avg = rv.isEmpty() ? 0 : rsum / (double) rv.size();
        LinearLayout c = (LinearLayout) card(16);
        c.addView(tv(T("stat_title"), 14, INK, true));
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        statRow(g, T("stat_bookings"), "" + total);
        statRow(g, T("stat_active"), "" + (total - cancelled));
        statRow(g, T("stat_cancelled"), "" + cancelled);
        statRow(g, T("stat_revenue"), amountWithCode(revenue, "EUR"));
        statRow(g, T("stat_collected"), amountWithCode(collected, "EUR"));
        statRow(g, T("stat_trips"), "" + store.trips().size());
        statRow(g, T("stat_reviews"), rv.isEmpty() ? "0"
                : String.format(java.util.Locale.US, "%d \u00B7 \u2605 %.1f", rv.size(), avg));
        c.addView(g, lp(6));
        b.addView(c, lp(10));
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
            } catch (Exception e) {}
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(80), dp(80));
            pp.rightMargin = dp(6);
            ph.addView(iv, pp);
        }
        return ph;
    }

    void reviewsAdmin(LinearLayout b) {
        List<Store.Review> all = store.reviewsAll();
        int shown = 0;
        for (final Store.Review r : all) {
            Store.Trip t = store.trip(r.tripId);
            LinearLayout c = (LinearLayout) card(14);
            // Part 1: who and how many stars.
            c.addView(tv(r.name, 14, INK, true));
            c.addView(tv(stars(r.rating), 16, GOLDTX, true), lp(2));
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
            bot.addView(tv(r.hidden ? "[" + T("hidden_tag") + "]" : "", 11, MUTED, false),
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
            b.addView(c, lp(10));
            shown++;
        }
        if (shown == 0) b.addView(emptyState(R.drawable.ic_star, T("no_reviews"), L4("Reviews from tourists will show up here.", "\u041e\u0442\u0437\u044b\u0432\u044b \u0442\u0443\u0440\u0438\u0441\u0442\u043e\u0432 \u043f\u043e\u044f\u0432\u044f\u0442\u0441\u044f \u0437\u0434\u0435\u0441\u044c.", "Le recensioni dei turisti appariranno qui.", "\u062a\u0642\u064a\u064a\u0645\u0627\u062a \u0627\u0644\u0632\u0648\u0627\u0631 \u0647\u062a\u0638\u0647\u0631 \u0647\u0646\u0627."), null, null), lp(6));
    }

    /** The owner answer under a review, in the same cream box on both sides of the app. */
    View replyBox(Store.Review r) {
        LinearLayout rb = new LinearLayout(this);
        rb.setOrientation(LinearLayout.VERTICAL);
        rb.setBackground(round(0xFFF3EEE2, 14));
        rb.setPadding(dp(12), dp(10), dp(12), dp(10));
        rb.addView(tv(T("reply_lbl"), 11, TEAL, true));
        rb.addView(tv(r.reply, 13, INK, false), lp(3));
        return rb;
    }

    /** The owner writes or edits the public answer to one review. */
    void replyDialog(final Store.Review r) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), 0);
        f.addView(tv(T("reply_title"), 18, NAVY, true));
        f.addView(tv(r.name + "  " + stars(r.rating), 12, MUTED, false), lp(4));
        if (!r.comment.isEmpty()) f.addView(tv(r.comment, 13, INK, false), lp(8));
        final EditText body = field(T("reply_hint"), false);
        body.setSingleLine(false);
        body.setMinLines(3);
        if (r.reply != null) body.setText(r.reply);
        f.addView(body, lp(10));
        final Dialog dlg = sheet(f);
        f.addView(dialogActions(T("save"), NAVY, new Runnable() {
            public void run() {
                String text = body.getText().toString().trim();
                if (text.isEmpty()) { toast(T("reply_hint")); return; }
                if (text.length() > 600) { toast(T("reply_long")); return; }
                if (store.cloud == null) { dlg.dismiss(); return; }
                store.cloud.replyReview(r.id, text, new CloudStore.Done<Void>() {
                    public void ok(Void x) { dlg.dismiss(); toast(T("reply_ok")); render(); }
                    public void fail(Exception e) { showError(e); }
                });
            }
        }, dlg), lp(10));
        dlg.show();
    }

    /** Pick another departure of the same trip: the seats move with the booking. */
    void moveDialog(final Store.Booking k) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), 0);
        f.addView(tv(T("move_title"), 18, NAVY, true));
        f.addView(tv(k.title + "  \u00b7  " + Dates.fmt(k.date, LN[li]), 12, MUTED, false), lp(4));
        f.addView(tv(T("move_note"), 11, MUTED, false), lp(4));
        final Dialog dlg = sheet(f);
        List<Store.Departure> ds = store.departures(k.tripId);
        int shown = 0;
        for (final Store.Departure d : ds) {
            if (d.start.equals(k.date) || d.seatsLeft < k.seats) continue;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            row.setBackground(round(0xFFF7F2E8, 14));
            row.addView(tv(Dates.fmt(d.start, LN[li]), 14, INK, true),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tv(d.seatsLeft + " " + T("seats_left"), 12, TEAL, true));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (busy) return;
                    if (store.cloud == null) { dlg.dismiss(); return; }
                    busy = true;
                    store.cloud.moveBooking(k, d.start, new CloudStore.Done<Void>() {
                        public void ok(Void x) { busy = false; dlg.dismiss(); toast(T("move_ok")); render(); }
                        public void fail(Exception e) { busy = false; showError(e); }
                    });
                }
            });
            f.addView(row, lp(8));
            shown++;
        }
        if (shown == 0) f.addView(tv(T("move_none"), 13, MUTED, false), lp(10));
        f.addView(dialogActions(T("close"), MUTED, new Runnable() {
            public void run() { dlg.dismiss(); }
        }, dlg), lp(10));
        dlg.show();
    }

    /** Rounded white dialog that replaces the stock AlertDialog frame. */
    Dialog sheet(View content) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(26));
        root.setBackground(g);
        root.addView(content);
        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return d;
    }

    /** Filled confirm plus a quiet cancel, in one row. */
    View dialogActions(String confirmLabel, int confirmColor, final Runnable onConfirm, final Dialog dlg) {
        return dialogActions(confirmLabel, confirmColor, T("cancel"), onConfirm, dlg);
    }
    View dialogActions(String confirmLabel, int confirmColor, String dismissLabel, final Runnable onConfirm, final Dialog dlg) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(6), dp(18), dp(18));
        TextView cancel = tv(dismissLabel, 14, MUTED, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(16), dp(12), dp(16), dp(12));
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        Button ok = btn(confirmLabel, confirmColor);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { onConfirm.run(); }
        });
        row.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(ok, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
        return row;
    }

    // ---------- custom date and time picker ----------
    java.util.Calendar pMonth;
    String pDay = "", pTime = "", pMode = "book";
    Store.Trip pTrip;
    LinearLayout pGrid, pTimes;
    TextView pMonthLbl, pSummary;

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
        TextView head = tv(T("pick_date"), 18, NAVY, true);
        box.addView(head, lp(2));
        LinearLayout mh = new LinearLayout(this);
        mh.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = tv(rtl() ? "\u203A" : "\u2039", 22, TEAL, true);
        TextView next = tv(rtl() ? "\u2039" : "\u203A", 22, TEAL, true);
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
            TextView d = tv(wn, 10, MUTED, true);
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
        if (shown == 0) b.addView(emptyState(homeQuery.trim().isEmpty() ? R.drawable.ic_trips : R.drawable.ic_globe, T(homeQuery.trim().isEmpty() ? "no_trips" : "no_match"), L4("Try another category or search.", "\u041f\u043e\u043f\u0440\u043e\u0431\u0443\u0439\u0442\u0435 \u0434\u0440\u0443\u0433\u0443\u044e \u043a\u0430\u0442\u0435\u0433\u043e\u0440\u0438\u044e \u0438\u043b\u0438 \u043f\u043e\u0438\u0441\u043a.", "Prova un\u0027altra categoria o cerca.", "\u062c\u0631\u0651\u0628 \u062a\u0635\u0646\u064a\u0641 \u062a\u0627\u0646\u064a \u0623\u0648 \u0628\u062d\u062b \u062a\u0627\u0646\u064a."), null, null), lp(6));
        seedBlock(b);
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
        TextView pr = badge(cardMoney(t.price), CORAL, NAVY);
        pr.setTextSize(11);
        pr.setPadding(dp(9), dp(4), dp(9), dp(4));
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | (rtl() ? Gravity.LEFT : Gravity.RIGHT));
        pl.bottomMargin = dp(8); pl.leftMargin = dp(8); pl.rightMargin = dp(8);
        ph.addView(pr, pl);
        Extras.seatsBadge(this, ph, t);
        c.addView(ph);
        TextView nm = tv(t.title(li), 14, INK, true);
        nm.setMaxLines(2);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(nm, lp(8));
        String rt = store.reviewCount(t.id) > 0
                ? String.format(java.util.Locale.US, "\u2605 %.1f", store.avgRating(t.id)) + "  \u00b7  " : "";
        c.addView(tv(rt + T(t.durKey), 11, MUTED, false), lp(2));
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

    /** Horizontal list card: photo on one side, name, rating and price on the other. */
    View tripCardH(final Store.Trip t) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        LinearLayout summary = new LinearLayout(this);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(8), dp(8), dp(8), dp(8));
        c.setBackground(glassBg(22));
        c.setElevation(dp(1));
        FrameLayout ph = photo(t.photos().get(0), 84, 16, false);
        Extras.seatsBadge(this, ph, t);
        summary.addView(ph, new LinearLayout.LayoutParams(dp(84), dp(84)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(10), 0, dp(2), 0);
        int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        TextView nm = tv(t.title(li).trim(), 14, INK, true);
        nm.setMaxLines(3); nm.setGravity(ga);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(nm, new LinearLayout.LayoutParams(-1, -2));
        TextView ty = tv(T(Store.catKey(Store.catOf(t))), 11, MUTED, false);
        ty.setGravity(ga); ty.setMaxLines(2);
        col.addView(ty, lp(4));
        String rt = ratingText(t);
        summary.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!rt.isEmpty()) col.addView(tv("\u2605 " + rt, 12, GOLDTX, true), lp(3));
        if (rtl()) mirrorRow(summary);
        c.addView(summary, lp(0));
        TextView price = tv(cardMoney(t.price), 14, NAVY, true);
        price.setGravity(ga);
        c.addView(tripOpenHint(price, GOLDTX), lp(5));
        tap(c, () -> { curTrip = t.id; screen = "trip"; render(); });
        return c;
    }

    boolean customerTrip() { return "trip".equals(screen) && !staffUi() && store.session() != null; }
    boolean customerTabs() { return "home".equals(screen) && tab >= 1 && tab <= 3 && !staffUi() && store.session() != null; }
    void tabWordmark(LinearLayout b) {
        TextView wm = tv("Joe Sharm Travel", 11, NAVY, true);
        wm.setLetterSpacing(0.03f);
        wm.setGravity(Gravity.LEFT);
        b.addView(wm, new LinearLayout.LayoutParams(-1, -2));
    }
    TextView tabTitle(LinearLayout b, String text) {
        TextView t = tv(text, 26, NAVY, true);
        t.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        b.addView(t, lp(14));
        return t;
    }
    boolean customerSettings() { return "home".equals(screen) && tab == 3 && !staffUi() && store.session() != null; }
    boolean customerHome() { return "home".equals(screen) && tab == 0 && !staffUi() && store.session() != null; }

    // ---------- currency: admin enters EUR, the tourist sees one price in the currency chosen in Settings ----------
    static final String[] CURS = {"USD", "EUR", "GBP", "EGP"};
    /** What a tourist sees before choosing: Italian readers get EUR, Arabic gets EGP, the rest USD. */
    String defaultCur() {
        if (li == 2) return "EUR";
        if (li == 3) return "EGP";
        return "USD";
    }

    String curCode() { return staffUi() ? "EUR" : sp.getString("cur", defaultCur()); }
    /**
     * True when the currency the tourist picked has no rate yet, so every price falls back to euro.
     * USD keeps its own fallback rate, so it is never in this state.
     */
    boolean fxStale() {
        String c = curCode();
        if ("EUR".equals(c) || "USD".equals(c)) return false;
        return sp.getFloat("fx_" + c, 0f) <= 0f;
    }
    /** The line that says why the price is in euro, in the app's four languages. */
    String fxNote() {
        return L4("The daily exchange rate is unavailable, so prices are shown in euro.",
                "\u041a\u0443\u0440\u0441 \u0432\u0430\u043b\u044e\u0442 \u0441\u0435\u0439\u0447\u0430\u0441 \u043d\u0435\u0434\u043e\u0441\u0442\u0443\u043f\u0435\u043d, \u043f\u043e\u044d\u0442\u043e\u043c\u0443 \u0446\u0435\u043d\u044b \u0432 \u0435\u0432\u0440\u043e.",
                "Il cambio del giorno non \u00e8 disponibile, quindi i prezzi sono in euro.",
                "\u0633\u0639\u0631 \u0627\u0644\u0635\u0631\u0641 \u0645\u0634 \u0645\u062a\u0627\u062d \u062f\u0644\u0648\u0642\u062a\u064a\u060c \u0641\u0627\u0644\u0623\u0633\u0639\u0627\u0631 \u0645\u0639\u0631\u0648\u0636\u0629 \u0628\u0627\u0644\u064a\u0648\u0631\u0648.");
    }
    double rateOf(String c) {
        if ("EUR".equals(c)) return 1.0;
        float r = sp.getFloat("fx_" + c, 0f);
        if (r > 0f) return r;
        return "USD".equals(c) ? 1.10 : 0.0;
    }
    /** Numbers stay in Latin digits in every language. */
    String nd(String x) { return LocalizedLabels.latinDigits(x); }
    /** One amount format across trip cards, details and booking screens. */
    String money(long eur) { return moneyTimes(eur, 1); }
    String cardMoney(long eur) { return money(eur); }
    String cardMoneyTimes(long eur, int seats) { return moneyTimes(eur, seats); }
    String moneyTimes(long eur, int seats) {
        String code = curCode();
        double rate = rateOf(code);
        if (rate <= 0) { code = "EUR"; rate = 1.0; }
        return amountWithCode(Math.round(eur * rate) * Math.max(1, seats), code);
    }
    String amountWithCode(long amount, String code) {
        return LocalizedLabels.priceWithCode(amount, code, rtl());
    }
    String ratingText(Store.Trip t) {
        return store.reviewCount(t.id) > 0 ? nd(String.format(java.util.Locale.US, "%.1f", store.avgRating(t.id))) : "";
    }
    void refreshRates() {
        long last = sp.getLong("fx_at", 0);
        if (System.currentTimeMillis() - last < 6L * 3600 * 1000) return;
        new Thread(new Runnable() { public void run() {
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://open.er-api.com/v6/latest/EUR").openConnection();
                c.setConnectTimeout(6000); c.setReadTimeout(6000);
                java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder(); String ln;
                while ((ln = br.readLine()) != null) sb.append(ln);
                org.json.JSONObject r = new org.json.JSONObject(sb.toString()).getJSONObject("rates");
                SharedPreferences.Editor e = sp.edit();
                for (String k : CURS) if (r.has(k) && !"EUR".equals(k)) e.putFloat("fx_" + k, (float) r.getDouble(k));
                e.putLong("fx_at", System.currentTimeMillis()).apply();
            } catch (Exception ex) { }
        } }).start();
    }
    void currencyCard(LinearLayout b) {
        LinearLayout c = whiteCard(16);
        c.addView(tv(L4("Currency", "\u0412\u0430\u043b\u044e\u0442\u0430", "Valuta", "\u0627\u0644\u0639\u0645\u0644\u0629"), 13, TEAL, true));
        LinearLayout lr = new LinearLayout(this);
        lr.setPadding(0, dp(10), 0, 0);
        final String cur = curCode();
        for (final String k : CURS) {
            TextView ch = pickChip(k, k.equals(cur));
            ch.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { sp.edit().putString("cur", k).apply(); render(); } });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            if (rtl()) p.leftMargin = dp(6); else p.rightMargin = dp(6);
            lr.addView(ch, p);
        }
        if (rtl()) { lr.setGravity(Gravity.RIGHT); mirrorRow(lr); }
        c.addView(lr);
        TextView note = tv(L4("Prices are shown in the currency you pick.",
                "\u0426\u0435\u043d\u044b \u043f\u043e\u043a\u0430\u0437\u044b\u0432\u0430\u044e\u0442\u0441\u044f \u0432 \u0432\u044b\u0431\u0440\u0430\u043d\u043d\u043e\u0439 \u0432\u0430\u043b\u044e\u0442\u0435.",
                "I prezzi sono nella valuta scelta.",
                "\u0627\u0644\u0623\u0633\u0639\u0627\u0631 \u0628\u062a\u062a\u0639\u0631\u0636 \u0628\u0627\u0644\u0639\u0645\u0644\u0629 \u0627\u0644\u0644\u064a \u062a\u062e\u062a\u0627\u0631\u0647\u0627."), 11, MUTED, false);
        note.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        c.addView(note, lp(10));
        if (fxStale()) {
            TextView fx = tv(fxNote(), 11, CORAL, false);
            fx.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
            c.addView(fx, lp(4));
        }
        b.addView(c, lp(10));
    }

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

    String displayName(Store.User u) {
        if (u == null || isGuest() || u.name == null) return null;
        String nm = u.name.trim();
        if (nm.isEmpty()) return null;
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
        TextView wm = tv("Joe Sharm Travel", 11, NAVY, true);
        wm.setLetterSpacing(0.03f);
        wm.setGravity(Gravity.LEFT);
        b.addView(wm, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        TextView hi = tv(L4("Welcome", "\u0414\u043e\u0431\u0440\u043e \u043f\u043e\u0436\u0430\u043b\u043e\u0432\u0430\u0442\u044c", "Benvenuto", "\u0623\u0647\u0644\u0627 \u0628\u064a\u0643"), 13, MUTED, false);
        hi.setGravity(ga);
        TextView name = tv(nm, 26, NAVY, true);
        name.setGravity(ga);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(hi, new LinearLayout.LayoutParams(-1, -2));
        col.addView(name, lp(4));
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView av = tv(nm.substring(0, 1).toUpperCase(), 20, Color.WHITE, true);
        av.setGravity(Gravity.CENTER);
        av.setBackground(round(NAVY, 15));
        row.addView(av, new LinearLayout.LayoutParams(dp(46), dp(46)));
        if (rtl()) mirrorRow(row);
        b.addView(row, lp(14));
    }

    /** Section title with a gold "see all" link on the far side. */
    void homeSectionHead(LinearLayout b, String title, int top) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = tv(title, 18, NAVY, true);
        t.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView all = tv(L4("See all", "\u0412\u0441\u0435", "Tutti", "\u0627\u0644\u0643\u0644"), 13, GOLDTX, true);
        all.setOnClickListener(v -> { tab = 1; render(); });
        row.addView(all);
        if (rtl()) mirrorRow(row);
        b.addView(row, lp(top));
    }

    /** Big featured card: photo, dark fade at the bottom, small label, white title, translucent chip with duration and price. */
    View heroCard(final Store.Trip t) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setBackground(round(NAVY, 26));
        f.setClipToOutline(true);
        FrameLayout ph = photo(t.photos().get(0), 150, 0, false);
        scrim(ph, 86, false);
        TextView chip = tv(T(t.durKey) + "  \u00b7  " + cardMoney(t.price), 12, Color.WHITE, true);
        GradientDrawable cg = new GradientDrawable();
        cg.setColor(0x990A1F33); cg.setCornerRadius(dp(14)); cg.setStroke(dp(1), 0x4DFFFFFF);
        chip.setBackground(cg);
        chip.setPadding(dp(12), dp(5), dp(12), dp(5));
        FrameLayout.LayoutParams chl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | (rtl() ? Gravity.RIGHT : Gravity.LEFT));
        chl.leftMargin = dp(14); chl.rightMargin = dp(14); chl.bottomMargin = dp(12);
        ph.addView(chip, chl);
        f.addView(ph, new LinearLayout.LayoutParams(-1, dp(150)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(12), dp(16), dp(14));
        int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        TextView lab = tv(L4("Most popular", "\u0421\u0430\u043c\u043e\u0435 \u043f\u043e\u043f\u0443\u043b\u044f\u0440\u043d\u043e\u0435", "Pi\u00f9 richiesto", "\u0627\u0644\u0623\u0643\u062b\u0631 \u0637\u0644\u0628\u0627\u064b"), 11, 0xFFC8A24A, true);
        lab.setGravity(ga);
        col.addView(lab, new LinearLayout.LayoutParams(-1, -2));
        TextView nm = tv(t.title(li).trim(), 19, Color.WHITE, true);
        nm.setGravity(ga); nm.setMaxLines(3);
        col.addView(tripOpenHint(nm, 0xFFC8A24A), lp(3));
        f.addView(col, new LinearLayout.LayoutParams(-1, -2));
        tap(f, new Runnable() { public void run() { curTrip = t.id; screen = "trip"; render(); } });
        return f;
    }

    int rowCardW() {
        int sw = getResources().getDisplayMetrics().widthPixels;
        return (sw - dp(28) - dp(12)) / 2;
    }

    /** Card for the sideways rows: rounded photo with a white price chip, then title and meta on the sand. */
    View rowCard(final Store.Trip t) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        int w = rowCardW();
        FrameLayout ph = photo(t.photos().get(0), 112, 20, false);
        scrim(ph, 64, false);
        c.addView(ph, new LinearLayout.LayoutParams(w, dp(112)));
        int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        TextView nm = tv(t.title(li).trim(), 14, INK, true);
        nm.setGravity(ga);
        // Let a short title use one line; reserve the second line only if the title wraps.
        nm.setMaxLines(2);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(w, -2);
        nl.topMargin = dp(6);
        c.addView(nm, nl);
        TextView price = tv(cardMoney(t.price), 12, NAVY, true);
        price.setGravity(ga);
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(w, -2);
        pp.topMargin = dp(2);
        c.addView(tripOpenHint(price, GOLDTX), pp);
        String rt = ratingText(t);
        TextView meta = tv(T(t.durKey) + (rt.isEmpty() ? "" : "  \u00b7  \u2605 " + rt), 12, MUTED, false);
        meta.setMaxLines(1); meta.setGravity(ga);
        meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(meta, new LinearLayout.LayoutParams(w, -2));
        tap(c, new Runnable() { public void run() { curTrip = t.id; screen = "trip"; render(); } });
        return c;
    }

    void cardRow(LinearLayout b, java.util.List<Store.Trip> list, int top) {
        java.util.List<Store.Trip> l = new java.util.ArrayList<Store.Trip>(list);
        if (rtl()) java.util.Collections.reverse(l);
        final android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        for (int k = 0; k < l.size(); k++) {
            LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(-2, -2);
            if (k < l.size() - 1) { if (rtl()) m.leftMargin = dp(12); else m.rightMargin = dp(12); }
            row.addView(rowCard(l.get(k)), m);
        }
        hs.addView(row);
        if (rtl()) hs.post(new Runnable() { public void run() { hs.fullScroll(View.FOCUS_RIGHT); } });
        b.addView(hs, lp(top));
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
        if (onlyTopRated && store.avgRating(t.id) < 4.0) return false;
        if (priceBand == 1 && t.price >= 25) return false;
        if (priceBand == 2 && (t.price < 25 || t.price > 50)) return false;
        if (priceBand == 3 && t.price <= 50) return false;
        return true;
    }
    /** One row of filter chips above the list: favourites, 4 stars and up, and a price band. */
    View filterRow() {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView fv = chip("\u2665  " + T("favs"), onlyFavs ? NAVY : 0x14000000, onlyFavs ? Color.WHITE : INK, 12);
        fv.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onlyFavs = !onlyFavs; render(); } });
        TextView tr = chip("\u2605  " + T("top_rated_4"), onlyTopRated ? NAVY : 0x14000000, onlyTopRated ? Color.WHITE : INK, 12);
        tr.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { onlyTopRated = !onlyTopRated; render(); } });
        final String[] bands = {T("any_price"), T("price_lt25"), T("price_25_50"), T("price_gt50")};
        TextView pr = chip(bands[priceBand], priceBand > 0 ? NAVY : 0x14000000, priceBand > 0 ? Color.WHITE : INK, 12);
        pr.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { priceBand = (priceBand + 1) % 4; render(); } });
        row.addView(fv);
        LinearLayout.LayoutParams g1 = new LinearLayout.LayoutParams(-2, -2);
        g1.leftMargin = dp(6);
        row.addView(tr, g1);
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
        b.addView(filterRow(), lp(4));
        if (vis.isEmpty()) {
            b.addView(emptyState(homeQuery.trim().isEmpty() ? R.drawable.ic_trips : R.drawable.ic_globe, T(homeQuery.trim().isEmpty() ? "no_trips" : "no_match"), L4("Try another category or search.", "\u041f\u043e\u043f\u0440\u043e\u0431\u0443\u0439\u0442\u0435 \u0434\u0440\u0443\u0433\u0443\u044e \u043a\u0430\u0442\u0435\u0433\u043e\u0440\u0438\u044e \u0438\u043b\u0438 \u043f\u043e\u0438\u0441\u043a.", "Prova un\u0027altra categoria o cerca.", "\u062c\u0631\u0651\u0628 \u062a\u0635\u0646\u064a\u0641 \u062a\u0627\u0646\u064a \u0623\u0648 \u0628\u062d\u062b \u062a\u0627\u0646\u064a."), null, null), lp(6));
            return;
        }
        if (!homeQuery.trim().isEmpty()) {
            for (Store.Trip t : vis) b.addView(tripCardH(t), lp(12));
            return;
        }
        java.util.List<Store.Trip> top = new java.util.ArrayList<Store.Trip>(vis);
        java.util.Collections.sort(top, new java.util.Comparator<Store.Trip>() {
            public int compare(Store.Trip a, Store.Trip c) { return Double.compare(store.avgRating(c.id), store.avgRating(a.id)); }
        });
        b.addView(heroCard(top.get(0)), lp(2));
        java.util.List<Store.Trip> rest = new java.util.ArrayList<Store.Trip>(top.subList(1, top.size()));
        if (!rest.isEmpty()) {
            homeSectionHead(b, L4("Top rated", "\u041b\u0443\u0447\u0448\u0438\u0435 \u043f\u043e \u0440\u0435\u0439\u0442\u0438\u043d\u0433\u0443", "I pi\u00f9 votati", "\u0627\u0644\u0623\u0639\u0644\u0649 \u062a\u0642\u064a\u064a\u0645\u0627\u064b"), 16);
            cardRow(b, rest.subList(0, Math.min(6, rest.size())), 8);
            java.util.List<Store.Trip> soon = new java.util.ArrayList<Store.Trip>(rest.subList(Math.min(2, rest.size()), rest.size()));
            if (soon.isEmpty()) soon.addAll(rest);
            java.util.Collections.sort(soon, new java.util.Comparator<Store.Trip>() {
                public int compare(Store.Trip a, Store.Trip c) { return a.date.compareTo(c.date); }
            });
            homeSectionHead(b, L4("Nearby trips", "\u041f\u043e\u0435\u0437\u0434\u043a\u0438 \u0440\u044f\u0434\u043e\u043c", "Gite vicine", "\u0631\u062d\u0644\u0627\u062a \u0642\u0631\u064a\u0628\u0629"), 16);
            cardRow(b, soon.subList(0, Math.min(6, soon.size())), 8);
        }
        homeSectionHead(b, L4("All trips", "\u0412\u0441\u0435 \u043f\u043e\u0435\u0437\u0434\u043a\u0438", "Tutte le gite", "\u062c\u0645\u064a\u0639 \u0627\u0644\u0631\u062d\u0644\u0627\u062a"), 16);
        for (Store.Trip t : vis) b.addView(tripCardH(t), lp(10));
        seedBlock(b);
    }

    /** Full-width trip card: photo with price and seats chips, title, description, meta. */
    View tripCard(final Store.Trip t) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        FrameLayout ph = photo(t.photos().get(0), 230, 24, false);
        scrim(ph, 88, true);
        scrim(ph, 88, false);
        TextView priceChip = badge(cardMoney(t.price), CORAL, NAVY);
        FrameLayout.LayoutParams pc = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | (rtl() ? Gravity.LEFT : Gravity.RIGHT));
        pc.topMargin = dp(12); pc.rightMargin = dp(12); pc.leftMargin = dp(12);
        ph.addView(priceChip, pc);
        List<Store.Departure> cardDeps = store.departures(t.id);
        Store.Departure firstDep = cardDeps.isEmpty() ? null : cardDeps.get(0);
        int depLeft = firstDep == null ? 0 : firstDep.seatsLeft;
        TextView seatsChip = chip(depLeft > 0
                ? depLeft + " " + T("seats_left") : T("no_seats"),
                depLeft > 0 ? 0xE6C8A24A : 0xE6C0392B, depLeft > 0 ? NAVY : Color.WHITE, 12);
        FrameLayout.LayoutParams sc = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | (rtl() ? Gravity.RIGHT : Gravity.LEFT));
        sc.bottomMargin = dp(12); sc.leftMargin = dp(12); sc.rightMargin = dp(12);
        ph.addView(seatsChip, sc);
        c.addView(ph);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(4), dp(10), dp(4), dp(6));
        body.addView(tv(t.title(li), 21, INK, true));
        LinearLayout meta = new LinearLayout(this);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        String rt = store.reviewCount(t.id) > 0
                ? String.format(java.util.Locale.US, "\u2605 %.1f (%d)  \u00b7  ", store.avgRating(t.id), store.reviewCount(t.id)) : "";
        meta.addView(tv(rt + Dates.fmt(firstDep == null ? t.date : firstDep.start, LN[li]) + "  \u00b7  " + T(t.durKey), 12, MUTED, false));
        body.addView(meta, lp(4));
        c.addView(body);
        tap(c, new Runnable() {
            public void run() { curTrip = t.id; screen = "trip"; render(); }
        });
        return c;
    }

    /** Seed button shown to an admin while the store has no trips. */
    void seedBlock(LinearLayout b) {
        if (!com.joesharm.travel.BuildConfig.DEBUG) return; // demo data never ships in a release build
        if (store.isEmpty() && adminUi()) {
            Button seed = btn(T("seed_trips"), CORAL);
            seed.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Store.User me = store.session();
                    if(store.cloud==null){store.seedDemo(me==null?"":me.email);render();return;}
                    if(busy)return;busy=true;
                    final android.app.ProgressDialog pd=android.app.ProgressDialog.show(MainActivity.this,T("translating"),T("model_note"),true,false);
                    TripTranslator.translateAll(DemoData.trips(me.uid),lang->pd.setMessage(T("translating")+" "+lang))
                        .addOnSuccessListener(values->{store.cloud.seed(values,new CloudStore.Done<Void>(){public void ok(Void x){busy=false;pd.dismiss();render();}public void fail(Exception e){busy=false;pd.dismiss();showError(e);}});})
                        .addOnFailureListener(e->{busy=false;pd.dismiss();showError(e);});
                }
            });
            b.addView(seed, lp(16));
        }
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
        b.addView(tv(T("home_explore"), 16, NAVY, true), lp(10));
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
            TextView lb = tv(cat.isEmpty() ? T("all") : T(Store.catKey(cat)), 11, INK, false);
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

    java.util.Map<String, View[]> homeCircles = new java.util.LinkedHashMap<String, View[]>();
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

    String homeQuery = "";
    int homeSort = 0, homeSeg = 0;

    boolean matchesQuery(Store.Trip t) {
        if (homeQuery.trim().isEmpty()) return true;
        String q = homeQuery.trim().toLowerCase(loc());
        return t.title(li).toLowerCase(loc()).contains(q) || t.title(0).toLowerCase(loc()).contains(q);
    }

    boolean homeSearchOpen = false;
    void homeHeader(LinearLayout b) {
        Store.User u = store.session();
        boolean guest = isGuest();
        String nm = u == null ? "" : friendlyName(u.name);
        if (nm.isEmpty() && u != null) nm = friendlyName(u.email);
        String first = guest || nm.isEmpty() ? T("guest_name") : nm.split("\\s+")[0];
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView av = tv(guest || nm.isEmpty() ? "J" : nm.substring(0, 1).toUpperCase(loc()), 18, Color.WHITE, true);
        av.setGravity(Gravity.CENTER);
        GradientDrawable ag = new GradientDrawable();
        ag.setShape(GradientDrawable.OVAL);
        ag.setColors(new int[]{TEAL, NAVY});
        av.setBackground(ag);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(dp(12), 0, dp(12), 0);
        TextView hi = tv(String.format(T("home_hi"), first), 18, NAVY, true);
        hi.setSingleLine(true);
        hi.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView sub = tv(T("home_where"), 12, MUTED, false);
        txt.addView(hi);
        txt.addView(sub, lp(1));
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
        bell.setOnClickListener(v -> { if (isGuest()) promptSignIn(); else { tab = 2; render(); } });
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
        if (rtl()) mirrorRow(row);
        b.addView(row, lp(2));
    }

    void homeSearch(LinearLayout b) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        final boolean cust = customerHome();
        if (cust) { box.setBackground(round(0xFFEFE6D2, 23)); } else { box.setBackground(glass(Color.WHITE, dp(26), 0x22C8A24A)); box.setElevation(dp(2)); }
        box.setPadding(dp(14), 0, dp(14), 0);
        ImageView si = new ImageView(this);
        si.setImageResource(R.drawable.ic_search);
        si.setColorFilter(MUTED);
        final EditText q = new EditText(this);
        q.setHint(cust ? L4("Search trips or islands", "Поиск поездок или островов", "Cerca gite o isole", "دور على رحلة أو جزيرة") : T("home_search"));
        if (cust && rtl()) q.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        q.setHintTextColor(0xFF7C8D99);
        q.setTextColor(INK);
        q.setTextSize(14);
        q.setSingleLine(true);
        q.setTypeface(fontR());
        q.setBackground(null);
        q.setText(homeQuery);
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) { }
            public void onTextChanged(CharSequence s, int a, int c, int d) { }
            public void afterTextChanged(android.text.Editable s) {
                String n = s.toString();
                if (n.equals(homeQuery)) return;
                homeQuery = n;
                if (homeListBox != null) fillHome(homeListBox);
            }
        });
        LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(0, dp(44), 1f);
        ql.leftMargin = dp(8); ql.rightMargin = dp(8);
        if (cust && rtl()) { box.addView(q, ql); box.addView(si, new LinearLayout.LayoutParams(dp(20), dp(20))); }
        else { box.addView(si, new LinearLayout.LayoutParams(dp(20), dp(20))); box.addView(q, ql); }
        ImageView fb = new ImageView(this);
        fb.setImageResource(R.drawable.ic_filter);
        fb.setColorFilter(NAVY);
        fb.setPadding(dp(11), dp(11), dp(11), dp(11));
        fb.setBackground(round(CORAL, 16));
        fb.setContentDescription(T("sort_t"));
        fb.setOnClickListener(v -> sortDialog());
        row.addView(box, new LinearLayout.LayoutParams(0, dp(46), 1f));
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(dp(46), dp(46));
        fl.leftMargin = dp(10); fl.rightMargin = dp(10);
        if (staffUi()) row.addView(fb, fl);
        if (rtl()) mirrorRow(row);
        b.addView(row, lp(14));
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
        f.addView(photo(t.photos().get(0), 214, 28, false), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(214)));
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
        TextView cta = tv(T("promo_cta") + "  \u00b7  " + cardMoney(t.price), 13, NAVY, true);
        cta.setBackground(round(CORAL, 20));
        cta.setPadding(dp(16), dp(8), dp(16), dp(8));
        LinearLayout.LayoutParams cl2 = new LinearLayout.LayoutParams(-2, -2); cl2.topMargin = dp(10);
        tx.addView(cta, cl2);
        if (rtl()) { tt.setGravity(Gravity.START); tt.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); }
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
        b.addView(tv(T("home_top_rated"), 16, NAVY, true), lp(10));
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
            body.addView(tv(String.format(java.util.Locale.US, "\u2605 %.1f (%d)",
                    store.avgRating(t.id), rvc), 11, 0xFFF0A22E, true), lp(3));
        } else {
            // A new trip has no rating yet, so say that instead of a word the tourist has to guess.
            body.addView(tv(T("no_reviews"), 11, MUTED, false), lp(3));
        }
        body.addView(tv(cardMoney(t.price), 12, TEAL, true), lp(3));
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
        for (Store.Trip t : rated) { View c = tripCard(t); b.addView(c, lp(10)); enter(c, 60 * Math.min(++n, 4)); }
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
            b.addView(tv(T(Store.catKey(cat)), 16, NAVY, true), lp(10));
            for (Store.Trip t : group) {
                View card = tripCard(t);
                b.addView(card, lp(8));
                enter(card, 60 * Math.min(shown + 1, 4));
                shown++;
            }
        }
        if (shown == 0) b.addView(emptyState(homeQuery.trim().isEmpty() ? R.drawable.ic_trips : R.drawable.ic_globe, T(homeQuery.trim().isEmpty() ? "no_trips" : "no_match"), L4("Try another category or search.", "\u041f\u043e\u043f\u0440\u043e\u0431\u0443\u0439\u0442\u0435 \u0434\u0440\u0443\u0433\u0443\u044e \u043a\u0430\u0442\u0435\u0433\u043e\u0440\u0438\u044e \u0438\u043b\u0438 \u043f\u043e\u0438\u0441\u043a.", "Prova un\u0027altra categoria o cerca.", "\u062c\u0631\u0651\u0628 \u062a\u0635\u0646\u064a\u0641 \u062a\u0627\u0646\u064a \u0623\u0648 \u0628\u062d\u062b \u062a\u0627\u0646\u064a."), null, null), lp(6));
        seedBlock(b);
    }

    /** Wraps whole children onto new lines. Right to left when rtl is set. */
    static class Flow extends ViewGroup {
        boolean rtl; int gap;
        Flow(android.content.Context c, boolean rtl, int gap) { super(c); this.rtl = rtl; this.gap = gap; }
        @Override protected void onMeasure(int wms, int hms) {
            int w = MeasureSpec.getSize(wms), x = 0, y = 0, lh = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
                int cw = v.getMeasuredWidth(), ch = v.getMeasuredHeight();
                if (x > 0 && x + cw > w) { x = 0; y += lh + gap; lh = 0; }
                x += cw + gap; lh = Math.max(lh, ch);
            }
            setMeasuredDimension(w, y + lh);
        }
        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
            int w = r - l, x = 0, y = 0, lh = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                int cw = v.getMeasuredWidth(), chh = v.getMeasuredHeight();
                if (x > 0 && x + cw > w) { x = 0; y += lh + gap; lh = 0; }
                int left = rtl ? w - x - cw : x;
                v.layout(left, y, left + cw, y + chh);
                x += cw + gap; lh = Math.max(lh, chh);
            }
        }
    }

    // ---------- build 18: search, filters, the articles and the FAQ, and the WhatsApp button ----------

    /** WhatsApp stays reachable without covering a title, a price or a card tap target. */
    void addWhatsAppHelp(LinearLayout b) {
        final String number = store.contacts().get("support");
        if (number == null || number.isEmpty()) return;
        Button help = btnOutline(T("wa_help"), GREENOK);
        help.setOnClickListener(v -> Extras.openWhatsApp(MainActivity.this, number, ""));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.gravity = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        p.topMargin = dp(6);
        b.addView(help, p);
    }

    void openArticle(String id) { curArticle = id; screen = "article"; render(); }

    void articlesScreen(LinearLayout b) {
        tabWordmark(b);
        tabTitle(b, T("articles"));
        Extras.articles(this, b);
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
        Extras.article(this, b, curArticle);
    }

    void faqScreen(LinearLayout b) {
        tabWordmark(b);
        tabTitle(b, T("faq_title"));
        Extras.faq(this, b);
    }

    /** Search box, the three filter chips and the two content shortcuts at the top of Explore. */
    void exploreTop(LinearLayout b) {
        EditText e = new EditText(this);
        e.setHint(T("search_trips"));
        e.setText(exploreQuery);
        e.setTextSize(14);
        e.setSingleLine(true);
        e.setTextColor(INK);
        e.setHintTextColor(MUTED);
        e.setBackground(round(Color.WHITE, 18));
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        e.addTextChangedListener(new android.text.TextWatcher() {
            public void afterTextChanged(android.text.Editable s2) { exploreQuery = s2.toString().trim(); fillResults(); }
            public void beforeTextChanged(CharSequence s2, int a, int c, int d) { }
            public void onTextChanged(CharSequence s2, int a, int c, int d) { }
        });
        b.addView(e, lp(12));
        Flow chips = new Flow(this, rtl(), dp(6));
        String[] keys = {"filter_fav", "filter_cheap", "filter_soon", "near_me"};
        String[] vals = {"fav", "cheap", "soon", "near"};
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
                    return Double.compare(Extras.km(me[0], me[1], da[0], da[1]),
                            Extras.km(me[0], me[1], dc[0], dc[1]));
                }
            });
            for (Store.Trip t : hits) {
                exploreResults.addView(tripCardH(t), lp(10));
                String kml = Extras.kmLine(this, t, me);
                if (!kml.isEmpty()) exploreResults.addView(tv(kml, 11, MUTED, false), lp(2));
            }
        } else {
            for (Store.Trip t : hits) exploreResults.addView(tripCardH(t), lp(10));
        }
        if (hits.isEmpty()) exploreResults.addView(tv(T("no_results"), 13, MUTED, false), lp(10));
    }

    boolean matches(Store.Trip t) {
        if ("fav".equals(exploreFilter) && !Extras.isFav(this, t.id)) return false;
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
        Extras.compare(this, b, a, c);
        Button again = btn(T("compare_pick"), NAVY);
        again.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Extras.comparePicker(MainActivity.this, store.trip(cmpA)); }
        });
        b.addView(again, lp(14));
    }

    void supportScreen(LinearLayout b) {
        tabWordmark(b);
        tabTitle(b, T("support_chat"));
        Extras.support(this, b);
    }

    /** Which thread the support screen is showing: empty means the signed-in account's own. */
    String supportUid = "";
    List<java.util.Map<String, Object>> supportMsgs = null;
    boolean supportLoading = false;
    /** Live listeners for the open thread and for this account's reply stamp. Removed, never leaked. */
    com.google.firebase.firestore.ListenerRegistration supportWatch = null;
    com.google.firebase.firestore.ListenerRegistration supportHeadWatch = null;
    /** The account the reply stamp belongs to, so a sign-out never leaves the wrong dot behind. */
    String supportHeadUid = "";
    long supportHeadTs = 0;

    void openSupport(String uid) {
        supportUid = uid == null ? "" : uid;
        supportMsgs = null;
        stopSupportWatch();
        screen = "support";
        render();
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
                TextView line = tv(text, 14, mine ? 0xFFFFFFFF : INK, false);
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
                    TextView when = tv(msgClock(sentAt), 10, MUTED, false);
                    when.setGravity(mine ? (rtl() ? Gravity.LEFT : Gravity.RIGHT) : (rtl() ? Gravity.RIGHT : Gravity.LEFT));
                    card.addView(when);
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

    void tripScreen(LinearLayout b) {

        final Store.Trip t = store.trip(curTrip);
        if (t == null) { go("home"); return; }
        Store.User u = store.session();

        final boolean cu = customerTrip();
        final int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        if (cu) {
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            TextView bk = tv((rtl() ? "\u2192" : "\u2190") + "  " + T("back"), 13, NAVY, true);
            bk.setBackground(round(Color.WHITE, 20));
            bk.setPadding(dp(14), dp(8), dp(14), dp(8));
            bk.setElevation(dp(1));
            tap(bk, new Runnable() { public void run() { go("home"); } });
            top.addView(bk, new LinearLayout.LayoutParams(-2, -2));
            View sp1 = new View(this);
            top.addView(sp1, new LinearLayout.LayoutParams(0, 1, 1f));
            TextView wm = tv("Joe Sharm Travel", 11, NAVY, true);
            wm.setLetterSpacing(0.03f);
            top.addView(wm, new LinearLayout.LayoutParams(-2, -2));
            if (rtl()) mirrorRow(top);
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
        Extras.seatsBadge(this, hero, t);
        if (cu) {
            final TextView favChip = chip(Extras.isFav(this, t.id) ? "\u2665" : "\u2661",
                    0xCCFFFFFF, CORAL, 18);
            favChip.setContentDescription(T("fav"));
            FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | (rtl() ? Gravity.LEFT : Gravity.RIGHT));
            fp.topMargin = dp(10); fp.leftMargin = dp(10); fp.rightMargin = dp(10);
            hero.addView(favChip, fp);
            tap(favChip, new Runnable() { public void run() { Extras.toggleFav(MainActivity.this, t.id); } });
        }
        b.addView(hero, cu ? lp(12) : new LinearLayout.LayoutParams(-1, -2));
        enter(hero, 0);
        if (cu) {
            final boolean fav = isFav(t.id);
            TextView fv = chip((fav ? "\u2665  " : "\u2661  ") + T(fav ? "fav_on" : "fav_add"),
                    fav ? CORAL : 0x14000000, fav ? NAVY : INK, 12);
            fv.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { toggleFav(t.id); render(); } });
            LinearLayout frow = new LinearLayout(this);
            frow.setGravity(ga);
            frow.addView(fv);
            b.addView(frow, lp(8));
        }

        TextView title = tv(t.title(li), 22, NAVY, true);
        title.setLineSpacing(0, 1.15f);
        title.setGravity(ga);
        b.addView(title, lp(14));

        Flow chips = new Flow(this, rtl(), dp(6));
        String[] meta = {Dates.fmt(t.nextStart(), LN[li]), T(t.durKey), T(t.lvlKey)};
        for (int i = 0; i < meta.length; i++) {
            if (meta[i] == null || meta[i].trim().isEmpty()) continue;
            TextView c = chip(meta[i], i == 0 ? 0x1FC8A24A : 0x140A1F33,
                    i == 0 ? TEAL : NAVY, 12);
            c.setSingleLine(true);
            chips.addView(c);
        }
        b.addView(chips, lp(10));

        TextView about = tv(T("about"), 13, TEAL, true);
        about.setLetterSpacing(0.06f);
        about.setAllCaps(true);
        about.setGravity(ga);
        b.addView(about, lp(18));
        String longDesc = t.desc(li);
        if (longDesc == null || longDesc.trim().isEmpty()) longDesc = TripContent.desc(t.id, li);
        final TextView body = tv(longDesc, 15, INK, false);
        body.setGravity(ga);
        body.setLineSpacing(0, 1.15f);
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

        

        LinearLayout info = (LinearLayout) card(16);
        info.setBackground(round(Color.WHITE, 20));
        TextView amT = tv(T("amen"), 15, TEAL, true);
        amT.setGravity(ga);
        info.addView(amT);
        String[] am = t.am.isEmpty() ? new String[0] : t.am.split(",");
        for (String k : am) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView ck = tv("\u2713", 15, GREENOK, true);
            ck.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams ckp = new LinearLayout.LayoutParams(dp(24),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            ckp.rightMargin = dp(6);
            row.addView(ck, ckp);
            TextView amx = tv(T("am_" + k), 14, INK, false);
            amx.setGravity(ga);
            row.addView(amx, new LinearLayout.LayoutParams(0, -2, 1f));
            if (rtl()) { ckp.width = dp(26); mirrorRow(row); }
            info.addView(row, lp(8));
        }
        b.addView(info, lp(16));
        Extras.itinerary(this, b, t);
        Extras.gallery(this, b, t);
        Extras.packing(this, b, t);
        Extras.mapButton(this, b, t);
        Extras.guideCard(this, b, t);
        Extras.pickups(this, b, t);

        LinearLayout bookingCard = (LinearLayout) card(16);
        bookingCard.setElevation(dp(3));
        LinearLayout priceRow = new LinearLayout(this);
        priceRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout priceCol = new LinearLayout(this);
        priceCol.setOrientation(LinearLayout.VERTICAL);
        priceCol.addView(tv(money(t.price), 22, NAVY, true));
        if (fxStale()) priceCol.addView(tv(fxNote(), 11, MUTED, false), lp(2));
        String egpLine = Extras.egpLine(this, t.price);
        if (!egpLine.isEmpty()) priceCol.addView(tv(egpLine, 12, MUTED, true), lp(2));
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
            TextView pol = tv(T(freeCancel ? "cancel_policy" : "cancel_no_free"), 12, MUTED, false);
            pol.setLineSpacing(0, 1.15f);
            bookingCard.addView(pol, lp(12));
            boolean open = !firstOpenStart(t.id).isEmpty();
            Button book = btn(open ? T("book") : T("no_seats"), open ? CORAL : MUTED);
            book.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (!open) return;
                    openBooking(t);
                }
            });
            bookingCard.addView(book, lp(14));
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
                public void onClick(View v) {
                    if (busy) return;
                    busy = true;
                    t.active = !t.active;
                    store.updateTrip(t, saved());
                }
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
            b.addView(tv(T("admin_note2"), 11, MUTED, false), lp(8));
        }
        b.addView(Extras.shareButton(this, t), lp(10));
        Button cmp = btn(T("compare"), 0xFFC8A24A);
        cmp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { Extras.comparePicker(MainActivity.this, t); }
        });
        b.addView(cmp, lp(10));
        reviewsBlock(b, t, u);
        Button faqBtn = btn(T("faq"), NAVY);
        faqBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { screen = "faq"; render(); }
        });
        b.addView(faqBtn, lp(12));
    }


    // ---------- booking screen: date and departure, people, the price split, cash note ----------
    String bkDate = "", bkTime = "";
    int bkSeats = 1;
    EditText bkPickup;
    /** What the tourist typed in the pickup box, kept across a rotation. */
    String bkPickupText = "";
    LinearLayout bkDatesRow;
    android.widget.HorizontalScrollView bkDatesScroll;
    Flow bkTimesBox;
    TextView bkLeftTxt, bkSeatsTxt, bkTotalLbl, bkTotalTxt, bkRemainTxt;

    /** A half-filled booking form must survive Android killing the app in the background. */
    void saveBookDraft() {
        if (sp == null || curTrip == null || curTrip.isEmpty()) return;
        sp.edit().putString("bk_trip", curTrip)
                .putString("bk_date", bkDate).putString("bk_time", bkTime)
                .putInt("bk_seats", bkSeats).putString("bk_pickup", bkPickupText).apply();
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

    String lastCode = "", lastWhen = "", lastPickup = "";
    int lastCount = 1;

    /** Remembers the booking that just went through, then opens the confirmation screen. */
    void showConfirm(Store.Trip t, Store.Booking b, int n, String pk, String when) {
        curTrip = t.id;
        lastCode = b.code;
        lastCount = Math.max(1, n);
        lastPickup = pk == null ? "" : pk;
        lastWhen = when == null ? "" : when;
        clearBookDraft();
        screen = "confirm";
        render();
    }

    /** The confirmation: the check, the code, the date, the people, the money, then My Bookings. */
    void confirmScreen(LinearLayout b) {
        final Store.Trip t = store.trip(curTrip);
        final int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView wm = tv("Joe Sharm Travel", 11, NAVY, true);
        wm.setLetterSpacing(0.03f);
        top.addView(wm, new LinearLayout.LayoutParams(-2, -2));
        if (rtl()) mirrorRow(top);
        b.addView(top, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout hero = whiteCard(18);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.addView(new Fx.Done(this, motion), new LinearLayout.LayoutParams(-1, dp(70)));
        TextView h1 = tv(L4("Booking confirmed", "\u0411\u0440\u043e\u043d\u0438\u0440\u043e\u0432\u0430\u043d\u0438\u0435 \u043f\u043e\u0434\u0442\u0432\u0435\u0440\u0436\u0434\u0435\u043d\u043e", "Prenotazione confermata", "\u062a\u0645 \u062a\u0623\u0643\u064a\u062f \u0627\u0644\u062d\u062c\u0632"), 23, NAVY, true);
        h1.setGravity(Gravity.CENTER);
        hero.addView(h1, lp(6));
        TextView h2 = tv(t == null ? "" : t.title(li), 13, MUTED, false);
        h2.setGravity(Gravity.CENTER);
        hero.addView(h2, lp(2));
        TextView code = tv(lastCode, 26, INK, true);
        code.setLetterSpacing(0.12f);
        code.setGravity(Gravity.CENTER);
        code.setGravity(Gravity.CENTER);
        hero.addView(code, lp(8));
        TextView cl = tv(L4("Booking code", "\u041a\u043e\u0434 \u0431\u0440\u043e\u043d\u0438", "Codice prenotazione", "\u0643\u0648\u062f \u0627\u0644\u062d\u062c\u0632"), 11, MUTED, false);
        cl.setGravity(Gravity.CENTER);
        hero.addView(cl);
        b.addView(hero, lp(10));

        LinearLayout dc = whiteCard(14);
        TextView dl = tv(L4("Your booking", "\u0412\u0430\u0448\u0430 \u0431\u0440\u043e\u043d\u044c", "La tua prenotazione", "\u062d\u062c\u0632\u0643"), 13, TEAL, true);
        dl.setGravity(ga);
        dc.addView(dl);
        dc.addView(kvRow(L4("Date and departure", "\u0414\u0430\u0442\u0430 \u0438 \u0432\u0440\u0435\u043c\u044f", "Data e partenza", "\u0627\u0644\u062a\u0627\u0631\u064a\u062e \u0648\u0627\u0644\u0645\u0648\u0639\u062f"),
                tv(Dates.fmt(lastWhen, LN[li]), 14, NAVY, true)), lp(10));
        dc.addView(kvRow(T("seats"), tv(nd(String.valueOf(lastCount)), 14, NAVY, true)), lp(8));
        if (!lastPickup.isEmpty()) dc.addView(kvRow(T("pickup"), tv(lastPickup, 14, NAVY, true)), lp(8));
        b.addView(dc, lp(10));

        LinearLayout pc = whiteCard(14);
        TextView pl = tv(L4("Payment", "\u041e\u043f\u043b\u0430\u0442\u0430", "Pagamento", "\u0627\u0644\u062f\u0641\u0639"), 13, TEAL, true);
        pl.setGravity(ga);
        pc.addView(pl);
        long per = t == null ? 0 : t.price;
        pc.addView(kvRow(L4("Price per person", "\u0426\u0435\u043d\u0430 \u0437\u0430 \u0447\u0435\u043b\u043e\u0432\u0435\u043a\u0430", "Prezzo a persona", "\u0633\u0639\u0631 \u0627\u0644\u0641\u0631\u062f"),
                tv(cardMoney(per), 13, MUTED, true)), lp(10));
        pc.addView(kvRow(L4("Total", "\u0418\u0442\u043e\u0433\u043e", "Totale", "\u0627\u0644\u0625\u062c\u0645\u0627\u0644\u064a"),
                tv(cardMoneyTimes(per, lastCount), 15, NAVY, true)), lp(8));
        if (fxStale()) {
            TextView fx = tv(fxNote(), 11, CORAL, false);
            fx.setGravity(ga);
            pc.addView(fx, lp(6));
        }
        pc.addView(kvRow(L4("Paid now", "\u041e\u043f\u043b\u0430\u0447\u0435\u043d\u043e \u0441\u0435\u0439\u0447\u0430\u0441", "Pagato ora", "\u0627\u0644\u0645\u062f\u0641\u0648\u0639 \u0627\u0644\u0622\u0646"),
                tv(cardMoney(0), 14, MUTED, true)), lp(8));
        pc.addView(kvRow(L4("Remaining", "\u041e\u0441\u0442\u0430\u043b\u043e\u0441\u044c", "Da saldare", "\u0627\u0644\u0645\u062a\u0628\u0642\u064a"),
                tv(cardMoneyTimes(per, lastCount), 14, TEAL, true)), lp(6));
        TextView note = tv(L4("Cash is paid to the guide by QR. The full amount is due before the trip ends.",
                "\u041e\u043f\u043b\u0430\u0442\u0430 \u043d\u0430\u043b\u0438\u0447\u043d\u044b\u043c\u0438 \u0433\u0438\u0434\u0443 \u043f\u043e QR. \u0412\u0441\u044f \u0441\u0443\u043c\u043c\u0430 \u0434\u043e \u043a\u043e\u043d\u0446\u0430 \u043f\u043e\u0435\u0437\u0434\u043a\u0438.",
                "Si paga in contanti alla guida con QR. L'intero importo entro la fine del viaggio.",
                "\u0627\u0644\u062f\u0641\u0639 \u0643\u0627\u0634 \u0644\u0644\u0645\u0631\u0634\u062f \u0639\u0628\u0631 QR\u060c \u0648\u0627\u0644\u0645\u0628\u0644\u063a \u0643\u0627\u0645\u0644 \u0642\u0628\u0644 \u0646\u0647\u0627\u064a\u0629 \u0627\u0644\u0631\u062d\u0644\u0629."), 12, MUTED, false);
        note.setGravity(ga);
        pc.addView(note, lp(12));
        b.addView(pc, lp(10));

        Button mb = btnOutline(T("nav_bookings"), NAVY);
        tap(mb, new Runnable() { public void run() { tab = 1; screen = "home"; render(); } });
        b.addView(mb, lp(16));

        Button q = btn(T("show_qr"), NAVY);
        final String cc = lastCode, ti = t == null ? "" : t.title(li), wh = lastWhen, pk = lastPickup;
        final int nn = lastCount;
        tap(q, new Runnable() { public void run() { showQr(cc, ti, wh, nn); } });
        b.addView(q, lp(10));
        if (t != null) contactBlock(b, "guide", String.format(T("wa_msg"), ti, wh, "" + nn, pk, cc));
    }

    void openBooking(Store.Trip t) {
        if (isGuest()) { toast(T("auth_need")); promptSignIn(); return; }
        curTrip = t.id;
        String first = firstOpenStart(t.id);
        bkDate = first.length() >= 10 ? first.substring(0, 10) : "";
        bkTime = first.length() > 11 ? first.substring(11).trim() : "";
        bkSeats = 1;
        bkPickup = null;
        bkPickupText = "";
        // Android may have killed the app while this form was half filled: put it back.
        if (sp != null && t.id != null && t.id.equals(sp.getString("bk_trip", ""))) {
            String d = sp.getString("bk_date", ""), tm = sp.getString("bk_time", "");
            String slot = tm == null || tm.isEmpty() ? d : d + " " + tm;
            if (!d.isEmpty() && store.departure(t.id, slot) != null) { bkDate = d; bkTime = tm; }
            bkSeats = Math.max(1, sp.getInt("bk_seats", 1));
            bkPickupText = sp.getString("bk_pickup", "");
        }
        screen = "book";
        saveBookDraft();
        render();
    }

    String bkSlot() {
        if (bkDate.isEmpty()) return "";
        return bkTime.isEmpty() ? bkDate : bkDate + " " + bkTime;
    }

    /** The trip schedule grouped by day, today and later only, in the order the guide set it. */
    java.util.LinkedHashMap<String, List<String>> bkDays(Store.Trip t) {
        java.util.LinkedHashMap<String, List<String>> m = new java.util.LinkedHashMap<String, List<String>>();
        String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
        for (String s : slotList(t)) {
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

    /** The booking screen: the same cream header as Home and the trip page, then the four steps. */
    /** Discount code entry. Stays unused until the coupons rules are deployed and Extras.COUPON_ON is flipped. */
    String couponCode = "";
    void applyCoupon(String code) {
        if (code == null || code.isEmpty()) { toast(T("coupon_bad")); return; }
        couponCode = code;
        toast(T("coupon_bad"));
    }

    void bookScreen(LinearLayout b) {
        final Store.Trip t = store.trip(curTrip);
        if (t == null) { go("home"); return; }
        final int ga = rtl() ? Gravity.RIGHT : Gravity.LEFT;

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView bk = tv((rtl() ? "\u2192" : "\u2190") + "  " + T("back"), 13, NAVY, true);
        bk.setBackground(round(Color.WHITE, 20));
        bk.setPadding(dp(14), dp(8), dp(14), dp(8));
        bk.setElevation(dp(1));
        tap(bk, new Runnable() { public void run() { screen = "trip"; render(); } });
        top.addView(bk, new LinearLayout.LayoutParams(-2, -2));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView wm = tv("Joe Sharm Travel", 11, NAVY, true);
        wm.setLetterSpacing(0.03f);
        top.addView(wm, new LinearLayout.LayoutParams(-2, -2));
        if (rtl()) mirrorRow(top);
        b.addView(top, new LinearLayout.LayoutParams(-1, -2));

        TextView title = tv(L4("Book your trip", "\u0411\u0440\u043e\u043d\u0438\u0440\u043e\u0432\u0430\u043d\u0438\u0435", "Prenota il viaggio", "\u0627\u062d\u062c\u0632 \u0631\u062d\u0644\u062a\u0643"), 24, NAVY, true);
        title.setGravity(ga);
        b.addView(title, lp(14));
        TextView sub = tv(t.title(li), 13, MUTED, false);
        sub.setGravity(ga);
        b.addView(sub, lp(4));

        // 1. the day and the departure, straight from the trip schedule
        LinearLayout dc = (LinearLayout) card(14);
        dc.setBackground(round(Color.WHITE, 20));
        TextView dl = tv(L4("Date and departure", "\u0414\u0430\u0442\u0430 \u0438 \u0432\u0440\u0435\u043c\u044f", "Data e partenza", "\u0627\u0644\u062a\u0627\u0631\u064a\u062e \u0648\u0627\u0644\u0645\u0648\u0639\u062f"), 13, TEAL, true);
        dl.setGravity(ga);
        dc.addView(dl);
        bkDatesRow = new LinearLayout(this);
        bkDatesRow.setOrientation(LinearLayout.HORIZONTAL);
        bkDatesScroll = new android.widget.HorizontalScrollView(this);
        bkDatesScroll.setHorizontalScrollBarEnabled(false);
        bkDatesScroll.addView(bkDatesRow);
        dc.addView(bkDatesScroll, lp(10));
        bkTimesBox = new Flow(this, rtl(), dp(6));
        dc.addView(bkTimesBox, lp(10));
        bkLeftTxt = tv("", 12, GREENOK, true);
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
        minus.setBackground(round(0xFFEFE8D8, 18));
        minus.setGravity(Gravity.CENTER);
        tap(minus, new Runnable() { public void run() {
            if (bkSeats > 1) { bkSeats--; paintBooking(); }
        } });
        bkSeatsTxt = tv("1", 18, NAVY, true);
        bkSeatsTxt.setGravity(Gravity.CENTER);
        TextView plus = tv("+", 20, NAVY, true);
        plus.setBackground(round(0xFFEFE8D8, 18));
        plus.setGravity(Gravity.CENTER);
        tap(plus, new Runnable() { public void run() {
            Store.Departure d = store.departure(t.id, bkSlot());
            int left = d == null ? t.seatsTotal : d.seatsLeft;
            if (bkSeats < Math.max(1, left)) { bkSeats++; paintBooking(); }
        } });
        qrow.addView(minus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        qrow.addView(bkSeatsTxt, new LinearLayout.LayoutParams(dp(36), dp(48)));
        qrow.addView(plus, new LinearLayout.LayoutParams(dp(48), dp(48)));
        if (rtl()) mirrorRow(qrow);
        qc.addView(qrow);
        b.addView(qc, lp(10));

        // 3. the price in the chosen currency, with the paid and remaining split
        LinearLayout pc = (LinearLayout) card(14);
        pc.setBackground(round(Color.WHITE, 20));
        TextView pl = tv(L4("Price", "\u0426\u0435\u043d\u0430", "Prezzo", "\u0627\u0644\u0633\u0639\u0631"), 13, TEAL, true);
        pl.setGravity(ga);
        pc.addView(pl);
        pc.addView(kvRow(T("per_person"), tv(cardMoney(t.price), 14, NAVY, true)), lp(10));
        if (t.childPrice > 0) pc.addView(kvRow(T("child_price_lbl"), tv(cardMoney(t.childPrice), 14, NAVY, true)), lp(6));
        if (t.seasonPercent > 0) {
            String win = t.seasonFrom + "  -  " + t.seasonTo;
            pc.addView(tv(T("season_lbl") + ": " + t.seasonPercent + "%  " + win, 11, TEAL, false), lp(6));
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
        pc.addView(kvRow(L4("Paid now", "\u041e\u043f\u043b\u0430\u0447\u0435\u043d\u043e \u0441\u0435\u0439\u0447\u0430\u0441", "Pagato ora", "\u0627\u0644\u0645\u062f\u0641\u0648\u0639 \u0627\u0644\u0622\u0646"),
                tv(cardMoney(0), 14, MUTED, true)), lp(8));
        bkRemainTxt = tv("", 14, TEAL, true);
        pc.addView(kvRow(L4("Remaining", "\u041e\u0441\u0442\u0430\u043b\u043e\u0441\u044c", "Da saldare", "\u0627\u0644\u0645\u062a\u0628\u0642\u064a"), bkRemainTxt), lp(6));
        TextView note = tv(L4("Cash is paid to the guide by QR. The full amount is due before the trip ends.",
                "\u041e\u043f\u043b\u0430\u0442\u0430 \u043d\u0430\u043b\u0438\u0447\u043d\u044b\u043c\u0438 \u0433\u0438\u0434\u0443 \u043f\u043e QR. \u0412\u0441\u044f \u0441\u0443\u043c\u043c\u0430 \u0434\u043e \u043a\u043e\u043d\u0446\u0430 \u043f\u043e\u0435\u0437\u0434\u043a\u0438.",
                "Si paga in contanti alla guida con QR. L'intero importo entro la fine del viaggio.",
                "\u0627\u0644\u062f\u0641\u0639 \u0643\u0627\u0634 \u0644\u0644\u0645\u0631\u0634\u062f \u0639\u0628\u0631 QR\u060c \u0648\u0627\u0644\u0645\u0628\u0644\u063a \u0643\u0627\u0645\u0644 \u0642\u0628\u0644 \u0646\u0647\u0627\u064a\u0629 \u0627\u0644\u0631\u062d\u0644\u0629."), 12, MUTED, false);
        note.setGravity(ga);
        pc.addView(note, lp(12));
        b.addView(pc, lp(10));

        // 4. where the guide picks them up
        LinearLayout kc = (LinearLayout) card(14);
        kc.setBackground(round(Color.WHITE, 20));
        TextView kl = tv(T("pickup"), 13, TEAL, true);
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
                saveBookDraft();
            }
            public void beforeTextChanged(CharSequence s2, int a, int b, int c) { }
            public void onTextChanged(CharSequence s2, int a, int b, int c) { }
        });
        kc.addView(bkPickup, lp(8));
        b.addView(kc, lp(14));

        Button okb = btn(T("confirm"), CORAL);
        tap(okb, new Runnable() { public void run() { confirmBooking(t); } });
        b.addView(okb, lp(18));
        TextView cash = tv(T("pay_cash"), 12, MUTED, false);
        cash.setGravity(Gravity.CENTER);
        b.addView(cash, lp(8));

        paintBooking();
    }

    /** Repaints the day chips, the departure chips and the money, without rebuilding the screen. */
    void paintBooking() {
        saveBookDraft();
        Store.Trip t = store.trip(curTrip);
        if (t == null || bkDatesRow == null) return;
        final java.util.LinkedHashMap<String, List<String>> days = bkDays(t);
        if (bkDate.isEmpty() && !days.isEmpty()) bkDate = days.keySet().iterator().next();
        bkDatesRow.removeAllViews();
        for (final String day : days.keySet()) {
            boolean sel = day.equals(bkDate);
            java.util.Date dt = Dates.parse(day);
            String dm = dt == null ? day : new java.text.SimpleDateFormat("d MMMM", loc()).format(dt);
            String yr = dt == null ? "" : new java.text.SimpleDateFormat("yyyy", loc()).format(dt);
            // One line that is never clipped: the day and month always, the year only when it is not this year.
            String todayIso = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
            if (!yr.isEmpty() && day.length() >= 4 && !day.substring(0, 4).equals(todayIso.substring(0, 4))) dm = dm + " " + yr;
            TextView c = tv(dm, 12, sel ? NAVY : MUTED, true);
            c.setSingleLine(true);
            c.setGravity(Gravity.CENTER);
            c.setBackground(round(sel ? CORAL : 0xFFEFE8D8, 14));
            c.setPadding(dp(12), dp(9), dp(12), dp(9));
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    bkDate = day;
                    List<String> ts = bkDays(store.trip(curTrip)).get(day);
                    bkTime = ts == null || ts.isEmpty() ? "" : ts.get(0);
                    bkSeats = 1;
                    paintBooking();
                }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
            if (rtl()) cp.leftMargin = dp(6); else cp.rightMargin = dp(6);
            // Arabic reads the days from the right: the first date sits at the right edge.
            if (rtl()) bkDatesRow.addView(c, 0, cp); else bkDatesRow.addView(c, cp);
        }
        if (rtl()) {
            final android.widget.HorizontalScrollView h = bkDatesScroll;
            h.post(new Runnable() { public void run() { h.fullScroll(View.FOCUS_RIGHT); } });
        }
        bkTimesBox.removeAllViews();
        List<String> ts = days.get(bkDate);
        if (ts == null || ts.isEmpty()) {
            bkTimesBox.addView(tv(L4("Whole day", "\u0412\u0435\u0441\u044c \u0434\u0435\u043d\u044c", "Tutto il giorno", "\u0627\u0644\u064a\u0648\u0645 \u0643\u0644\u0647"), 12, MUTED, false));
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
        Store.Departure d = store.departure(t.id, bkSlot());
        int left = d == null ? t.seatsTotal : d.seatsLeft;
        if (bkSeats < 1) bkSeats = 1;
        if (left > 0 && bkSeats > left) bkSeats = left;
        bkLeftTxt.setText(bkSlot().isEmpty() ? T("no_departures")
                : String.format(java.util.Locale.US, T("dep_left"), left, Math.max(1, t.seatsTotal)));
        bkLeftTxt.setTextColor(left > 0 ? GREENOK : RED);
        bkSeatsTxt.setText(nd(String.valueOf(bkSeats)));
        bkTotalLbl.setText(nd(L4("Total", "\u0418\u0442\u043e\u0433\u043e", "Totale", "\u0627\u0644\u0625\u062c\u0645\u0627\u0644\u064a")
                + " \u00b7 " + bkSeats + " " + peopleWord(bkSeats)));
        bkTotalTxt.setText(cardMoneyTimes(t.price, bkSeats));
        bkRemainTxt.setText(cardMoneyTimes(t.price, bkSeats));
    }

    void confirmBooking(final Store.Trip t) {
        if (isGuest()) { toast(T("auth_need")); promptSignIn(); return; }
        if (bkSlot().isEmpty()) { toast(T("pick_dep")); return; }
        Store.Departure d = store.departure(t.id, bkSlot());
        if (d == null || d.soldOut()) { toast(T("no_seats")); return; }
        final int count = Math.max(1, Math.min(bkSeats, d.seatsLeft));
        final String place = bkPickup == null ? "" : bkPickup.getText().toString().trim();
        if (place.isEmpty()) { toast(T("pickup_need")); return; }
        final String selected = bkSlot();
        requireVerified(new Runnable() {
            public void run() {
                if (busy) return;
                busy = true;
                store.book(t.id, count, 0, li, place, selected, new CloudStore.Done<Store.Booking>() {
                    public void ok(Store.Booking b) {
                        busy = false;
                        showConfirm(t, b, count, place, selected);
                    }
                    public void fail(Exception e) { busy = false; showError(e); }
                });
            }
        });
    }

    List<String> slotList(Store.Trip t) {
        List<String> out = new ArrayList<String>();
        if (!t.slots.isEmpty()) for (String x : t.slots.split("\\|")) if (!x.trim().isEmpty()) out.add(x.trim());
        if (out.isEmpty() && !t.date.isEmpty()) out.add(t.date);
        return out;
    }

    String chosenSlot = "";
    String editTripId = "";
    /** Explore filter on Home: empty shows every group, a site category shows only that one. */
    String homeCat = "";
    int bookingLimit = 20;
    LinearLayout homeListBox;
    java.util.Map<String, TextView> homeChipViews = new java.util.LinkedHashMap<String, TextView>();
    LinearLayout bookingListBox;
    java.util.Map<String, TextView> payChipViews = new java.util.LinkedHashMap<String, TextView>();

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
    String bookingTripFilter = "";
    String bookingPayFilter = "";   // "", "unpaid", "deposit", "paid", "cancelled"
    String bookingSearch = "";

    void bookDialog(final Store.Trip t) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(10), dp(20), dp(0));
        final List<Store.Departure> deps = store.departures(t.id);
        chosenSlot = firstOpenStart(t.id);
        f.addView(tv(t.title(li), 18, NAVY, true));
        Extras.couponBlock(this, f);
        f.addView(tv(money(t.price) + "  \u00b7  " + T("per_person") + "  \u00b7  " + T("pay_cash"),
                12, MUTED, false), lp(4));
        f.addView(tv(T("pick_dep"), 13, INK, true), lp(14));
        final TextView chosenView = tv(chosenSlot.isEmpty() ? T("no_departures") : Dates.fmt(chosenSlot, LN[li]), 14, TEAL, true);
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
        f.addView(tv(T("pickup"), 14, INK, true), lp(14));
        f.addView(pickup, lp(6));
        f.addView(tv(T("seats"), 13, INK, true), lp(14));
        final EditText seats = field(T("seats"), false);
        seats.setInputType(InputType.TYPE_CLASS_NUMBER);
        seats.setText("1");
        f.addView(seats, lp(8));
        final EditText kids = field(T("children_hint"), false);
        kids.setInputType(InputType.TYPE_CLASS_NUMBER);
        kids.setText("0");
        if (t.childPrice > 0) {
            f.addView(tv(T("children") + "  ·  " + money(t.childPrice), 13, INK, true), lp(14));
            f.addView(kids, lp(8));
        }
        ScrollView sc = new ScrollView(this);
        sc.addView(f);
        final Dialog dlg = sheet(sc);
        f.addView(dialogActions(T("confirm"), CORAL, new Runnable() {
            public void run() {
                int n;
                try { n = Integer.parseInt(seats.getText().toString().trim()); }
                catch (Exception e) { n = 0; }
                if (n < 1) { toast(T("bad_data")); return; }
                Store.Departure picked = store.departure(t.id, chosenSlot);
                if (picked == null || n > picked.seatsLeft) { toast(T("no_seats")); return; }
                String pk = pickup.getText().toString().trim();
                if (pk.isEmpty()) { toast(T("pickup_need")); return; }
                if (busy) return;
                busy = true;
                final int count = n;
                int k;
                try { k = Integer.parseInt(kids.getText().toString().trim()); }
                catch (Exception e) { k = 0; }
                if (k < 0 || k > n) k = 0;
                final int kidsCount = k;
                final String selected = chosenSlot;
                store.book(t.id, count, kidsCount, li, pk, selected, new CloudStore.Done<Store.Booking>() {
                    public void ok(Store.Booking b) { busy = false; dlg.dismiss(); showConfirm(t, b, count, pk, selected); }
                    public void fail(Exception e) { busy = false; showError(e); }
                });
            }
        }, dlg));
        dlg.show();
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
        TextView ok = tv(T("book_done"), 22, NAVY, true);
        ok.setGravity(Gravity.CENTER);
        f.addView(ok, lp(0));
        TextView sub = tv(t.title(li) + "  \u00b7  " + when, 13, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        f.addView(sub, lp(4));
        TextView cd = tv(code, 24, TEAL, true);
        cd.setGravity(Gravity.CENTER);
        f.addView(cd, lp(8));
        Button q = btn(T("show_qr"), NAVY);
        q.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showQr(code, t.title(li), when, n); }
        });
        f.addView(q, lp(8));
        contactBlock(f, "guide", String.format(T("wa_msg"), t.title(li), when, "" + n, pk, code));
        new AlertDialog.Builder(this).setView(f).setPositiveButton(T("close"), null).show();
    }

    // ---------- reviews ----------
    static String stars(int n) {
        n = Math.max(0, Math.min(5, n));
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 5; i++) sb.append(i <= n ? '\u2605' : '\u2606');
        return sb.toString();
    }

    void reviewsBlock(LinearLayout b, final Store.Trip t, Store.User u) {
        boolean admin = adminUi();
        b.addView(tv(T("reviews"), 16, NAVY, true), lp(22));
        double avg = store.avgRating(t.id);
        if (avg > 0) {
            b.addView(tv(String.format(java.util.Locale.US, "\u2605 %.1f  \u00b7  %d", avg,
                    store.reviewCount(t.id)), 14, GOLDTX, true), lp(4));
        }
        List<Store.Review> rs = new ArrayList<Store.Review>(store.reviews(t.id, admin));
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
        if (rs.isEmpty()) b.addView(tv(T("no_reviews"), 13, MUTED, false), lp(6));
        for (final Store.Review r : rs) {
            LinearLayout c = (LinearLayout) card(12);
            c.addView(tv(r.name + "  " + stars(r.rating) + (r.hidden ? "  [" + T("hidden_tag") + "]" : ""),
                    13, INK, true));
            if (r.ts > 0) c.addView(tv(Dates.ts(r.ts, LN[li]), 11, MUTED, false), lp(2));
            if (!r.comment.isEmpty()) c.addView(tv(r.comment, 13, INK, false), lp(4));
            if (!r.photos.isEmpty()) {
                LinearLayout ph = new LinearLayout(this);
                for (String p : r.photos) {
                    ImageView iv = new ImageView(this);
                    try {
                        byte[] raw = android.util.Base64.decode(p.startsWith("b64:")?p.substring(4):p, android.util.Base64.DEFAULT);
                        iv.setImageBitmap(BitmapFactory.decodeByteArray(raw, 0, raw.length));
                    } catch (Exception e) {}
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
        Button wr = btn(T("write_review"), CORAL);
        wr.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { reviewDialog(t); }
        });
        b.addView(wr, lp(12));
    }

    List<String> pendingPhotos = new ArrayList<String>();
    List<String> pendingTripPhotos = new ArrayList<String>();
    TextView photoCount;

    void reviewDialog(final Store.Trip t) {
        draftOpen=true;
        pendingPhotos = new ArrayList<String>();
        final int[] rating = {5};
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(10), dp(20), 0);
        final TextView st = tv(stars(5), 30, GOLDTX, false);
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
            store.addReview(t.id,rating[0],comment,new ArrayList<>(pendingPhotos),new CloudStore.Done<Void>(){
                public void ok(Void n){busy=false;draftOpen=false;review.dismiss();toast(T("review_ok"));render();}
                public void fail(Exception e){busy=false;review.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);showError(e);}
            });
        }));review.show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if ((req != 41 && req != 42) || res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            String b64 = compress(data.getData());
            List<String> dest=req==42?pendingTripPhotos:pendingPhotos;
            if (b64 != null && dest.size() < 3) dest.add(b64);
            if (photoCount != null) photoCount.setText(dest.size() + "/3");
        } catch (Exception e) { toast(T("bad_data")); }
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

    void ticketsList(LinearLayout b) {
        Store.User u = store.session();
        List<Store.Booking> all = store.bookings();
        java.util.Collections.sort(all, new java.util.Comparator<Store.Booking>() { public int compare(Store.Booking x, Store.Booking y) { if (x.ts != y.ts) return x.ts > y.ts ? -1 : 1; return y.code.compareTo(x.code); } });
        int shown = 0;
        for (final Store.Booking k : all) {
            if (!k.uid.equals(store.cloud==null?u.email:u.uid)) continue;
            shown++;
            LinearLayout c = (LinearLayout) card(14);
            c.addView(tv(k.title, 16, INK, true));
            c.addView(tv(Dates.fmt(k.date, LN[li]) + "  \u00b7  " + seatCount(k.seats), 13, MUTED, false), lp(4));
            c.addView(tv(k.code, 20, TEAL, true), lp(6));
            c.addView(tv("confirmed".equals(k.status) ? T("st_booked") : T("cancelled_tag"), 12,
                    "confirmed".equals(k.status) ? GREENOK : RED, true), lp(4));
            c.addView(moneyBlock(k), lp(8));
            if (!k.payments.isEmpty()) {
                StringBuilder ph = new StringBuilder();
                for (Store.Payment p : k.payments) {
                    if (ph.length() > 0) ph.append("    ");
                    ph.append("+").append(money(p.amount));
                }
                c.addView(tv(T("pay_history") + ":  " + ph, 12, MUTED, false), lp(3));
            }
            LinearLayout row = new LinearLayout(this);
            Button q = btn(T("show_qr"), NAVY);
            q.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showQr(k.code, k.title, k.date, k.seats); }
            });
            row.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if ("confirmed".equals(k.status)) {
                Button cx = btnOutline(T("cancel_book"), RED);
                cx.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        confirmCancelBooking(k, false);
                    }
                });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                p.leftMargin = dp(8);
                row.addView(cx, p);
            }
            c.addView(row, lp(10));
            b.addView(c, lp(12));
        }
        if (shown == 0) b.addView(tv(T("no_bookings"), 15, MUTED, false), lp(20));
    }

    /** Admin bookings filter: a payment-state chip plus a name/code/title search. Pure, so tests cover it. */
    static boolean bookingMatches(Store.Booking k, String payFilter, String q) {
        if ("cancelled".equals(payFilter)) {
            if (!"cancelled".equals(k.status)) return false;
        } else if ("paid".equals(payFilter)) {
            if (!"confirmed".equals(k.status) || !k.fullyPaid()) return false;
        } else if ("deposit".equals(payFilter)) {
            if (!"confirmed".equals(k.status) || !k.depositOnly()) return false;
        } else if ("unpaid".equals(payFilter)) {
            if (!"confirmed".equals(k.status) || k.paidTotal() > 0) return false;
        }
        if (q == null) return true;
        q = q.trim().toLowerCase();
        if (q.isEmpty()) return true;
        return k.name.toLowerCase().contains(q) || k.code.toLowerCase().contains(q)
                || k.title.toLowerCase().contains(q);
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
            TextView c = tv(labels[i], 11, sel ? Color.WHITE : TEAL, true);
            c.setTag(12);
            c.setBackground(round(sel ? TEAL : 0x1FC8A24A, 12));
            c.setPadding(dp(8), dp(6), dp(8), dp(6));
            payChipViews.put(key, c);
            c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (bookingPayFilter.equals(key)) return;
                    bookingPayFilter = key; bookingLimit = 20;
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

    void bookingDetailSheet(final Store.Booking k) {
        Store.User u = store.session();
        final boolean live = "confirmed".equals(k.status);
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(18), dp(16), dp(18), dp(6));
        f.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        // Header: trip title, then code and status chips.
        f.addView(tv(k.title, 19, NAVY, true));
        LinearLayout chips = new LinearLayout(this);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        TextView code = tv(k.code, 12, Color.WHITE, true);
        code.setBackground(round(TEAL, 12));
        code.setPadding(dp(10), dp(4), dp(10), dp(4));
        chips.addView(code);
        TextView st = tv(live ? T("st_booked") : T("cancelled_tag"), 12, Color.WHITE, true);
        st.setBackground(round(live ? GREENOK : RED, 12));
        st.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.leftMargin = dp(6); sl.rightMargin = dp(6);
        chips.addView(st, sl);
        if (live) {
            TextView ps = tv(payLabel(k), 12, Color.WHITE, true);
            ps.setBackground(round(k.fullyPaid() ? GREENOK : payColor(k), 12));
            ps.setPadding(dp(10), dp(4), dp(10), dp(4));
            chips.addView(ps);
        }
        if (rtl()) {
            mirrorRow(chips);
            chips.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        }
        f.addView(chips, lp(8));

        LinearLayout trip = section(f, T("sec_trip"));
        if (!k.date.isEmpty()) kv(trip, T("date_lbl"), Dates.fmt(k.date, LN[li]), INK);
        kv(trip, seatsWord(k.seats), String.valueOf(k.seats), INK);
        if (!k.pickup.isEmpty()) kv(trip, T("pickup"), k.pickup, INK);
        if (!k.pickup.isEmpty()) {
            Button dm = btn(T("directions"), TEAL);
            dm.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { openMaps(k.pickup); } });
            trip.addView(dm, lp(6));
        }
        if (live && !k.date.isEmpty()) {
            Button ac = btn(T("add_calendar"), NAVY);
            ac.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { addToCalendar(k); } });
            trip.addView(ac, lp(6));
        }

        LinearLayout who = section(f, T("sec_tourist"));
        kv(who, T("name_lbl"), k.name, INK);
        if (k.ts > 0) kv(who, T("booked_at"),
                new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(new java.util.Date(k.ts)), INK);
        if (!live && !k.cancelledBy.isEmpty()) {
            String by = k.cancelledBy.equals(k.uid) ? k.name
                    : (u != null && u.uid.equals(k.cancelledBy)) ? T("you") : k.cancelledBy;
            kv(who, T("cancelled_by"), by, RED);
        }

        LinearLayout pay = section(f, T("sec_payment"));
        kv(pay, T("total_lbl"), money(k.amount), INK);
        kv(pay, T("paid_lbl"), money(k.paidTotal()), GREENOK);
        kv(pay, T("due_lbl"), money(k.due()), k.fullyPaid() ? GREENOK : RED);
        FrameLayout bar = new FrameLayout(this);
        bar.setBackground(round(0x22C8A24A, 4));
        final int pct = k.amount <= 0 ? 0 : (int) Math.min(100, k.paidTotal() * 100 / k.amount);
        View fill = new View(this);
        fill.setBackground(round(k.fullyPaid() ? GREENOK : TEAL, 4));
        bar.addView(fill, new FrameLayout.LayoutParams(0, -1));
        pay.addView(bar, lp(6));
        bar.getLayoutParams().height = dp(8);
        final View fillF = fill; final FrameLayout barF = bar;
        bar.post(new Runnable() { public void run() {
            fillF.getLayoutParams().width = barF.getWidth() * pct / 100; fillF.requestLayout(); } });
        if (!k.payments.isEmpty()) {
            LinearLayout log = section(f, T("pay_history"));
            for (Store.Payment p : k.payments)
                kv(log, Dates.ts(p.ts, LN[li]) + "  \u00b7  " + p.by, "+ " + money(p.amount), GREENOK);
        }

        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        sc.addView(f);
        final Dialog dlg = sheet(sc);
        if (staffUi() && live) {
            if (!k.fullyPaid()) {
                Button col = btn(T("collect_cash"), GREENOK);
                col.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { dlg.dismiss(); collectSheet(k); }
                });
                f.addView(col, lp(10));
            }
            Button ep = btn(T("edit_pickup"), TEAL);
            ep.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { dlg.dismiss(); pickupDialog(k); }
            });
            f.addView(ep, lp(8));
            Button cx = btnOutline(T("cancel_book"), RED);
            cx.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { dlg.dismiss(); confirmCancelBooking(k, true); }
            });
            f.addView(cx, lp(8));
        }
        Button close = btn(T("close"), NAVY);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        f.addView(close, lp(8));
        dlg.show();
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
        TextView kt = tv(key, 13, MUTED, false);
        row.addView(kt, new LinearLayout.LayoutParams(-2, -2));
        TextView v = tv(val, 14, valColor, true);
        v.setGravity(Gravity.END);
        v.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_END);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0, -2, 1f);
        vp.leftMargin = dp(10); vp.rightMargin = dp(10);
        row.addView(v, vp);
        if (rtl()) { v.setGravity(Gravity.START); v.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); mirrorRow(row); }
        box.addView(row, lp(5));
    }
    /** Reverses a horizontal row's children so Arabic reads right to left even without framework mirroring. */
    void mirrorRow(LinearLayout row) {
        java.util.ArrayList<View> kids = new java.util.ArrayList<View>();
        for (int i = 0; i < row.getChildCount(); i++) kids.add(row.getChildAt(i));
        row.removeAllViews();
        for (int i = kids.size() - 1; i >= 0; i--) row.addView(kids.get(i));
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
                    fillBookingCards(listBox, staffF);
                }
                public void afterTextChanged(android.text.Editable e) { }
            });
            b.addView(search, lp(8));
            b.addView(payFilterChips(), lp(6));
            Button scan = btn(T("scan_ticket"), NAVY);
            scan.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { scanTicketSheet(); }
            });
            b.addView(scan, lp(10));
        }
        b.addView(listBox);
        fillBookingCards(listBox, staff);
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

    /** Changing the head count is a cancel plus a fresh booking: the seat counter and the rules stay as they are. */
    void changePeople(final Store.Booking k) {
        final int[] n = {Math.max(1, k.seats)};
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), 0);
        f.addView(tv(T("change_people"), 17, NAVY, true));
        TextView note = tv(T("change_people_note"), 13, MUTED, false);
        note.setLineSpacing(0, 1.15f);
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
        f.addView(dialogActions(T("cancel_and_rebook"), RED, T("keep_booking"), new Runnable() {
            public void run() {
                dlg.dismiss();
                if (busy) return;
                busy = true;
                CloudStore.Done<Void> d = new CloudStore.Done<Void>() {
                    public void ok(Void x) {
                        busy = false;
                        toast(T("cancel_done"));
                        Store.Trip t = store.trip(k.tripId);
                        if (t != null) {
                            openBooking(t);
                            bkSeats = n[0];
                            render();
                        }
                    }
                    public void fail(Exception e) { busy = false; showError(e); }
                };
                store.cancel(k.id, d);
            }
        }, dlg));
        dlg.show();
    }

    boolean tripEnded(Store.Booking k) {
        String now = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                .format(new java.util.Date());
        String end = k.endsAt == null || k.endsAt.isEmpty() ? k.date : k.endsAt;
        return end != null && end.length() >= 10 && end.compareTo(now) < 0;
    }

    boolean reviewed(String tripId) {
        Store.User u = store.session();
        if (u == null || u.uid.isEmpty()) return true;
        for (Store.Review r : store.reviews(tripId, false)) if (u.uid.equals(r.uid)) return true;
        return false;
    }

    private void addArabicBookingDateLine(LinearLayout card, String value, int top, int direction) {
        TextView line = tv(value, 12, MUTED, false);
        line.setTextDirection(direction);
        line.setGravity(Gravity.RIGHT);
        card.addView(line, lp(top));
    }

    void fillBookingCards(LinearLayout b, final boolean staff) {
        b.removeAllViews();
        List<Store.Booking> scoped = store.bookings();
        if (!bookingTripFilter.isEmpty()) {
            List<Store.Booking> keep = new ArrayList<Store.Booking>();
            for (Store.Booking b2 : scoped) if (b2.tripId.equals(bookingTripFilter)) keep.add(b2);
            scoped = keep;
        }
        if (!staff) {
            // A tourist only sees live bookings: once a booking is cancelled it leaves the list
            // at once, which is what "cancel from the phone" has to look like.
            List<Store.Booking> live = new ArrayList<Store.Booking>();
            for (Store.Booking b2 : scoped) if ("confirmed".equals(b2.status)) live.add(b2);
            scoped = live;
        }
        if (!staff && sp.getBoolean("reminders", true)) Reminder.sync(this, scoped);
        if (scoped.isEmpty()) {
            b.addView(emptyState(R.drawable.ic_ticket, T("no_bookings"), T("no_bookings_sub"),
                    T("nav_trips"), new Runnable() { public void run() { tab = 1; render(); } }), lp(6));
            return;
        }
        List<Store.Booking> all = new ArrayList<Store.Booking>();
        for (Store.Booking b2 : scoped) {
            if (staff && isTestBooking(b2)) continue;
            if (bookingMatches(b2, staff ? bookingPayFilter : "", staff ? bookingSearch : "")) all.add(b2);
        }
        if (all.isEmpty()) {
            b.addView(tv(T("no_match"), 15, MUTED, false), lp(20));
            return;
        }
        java.util.Collections.sort(all, new java.util.Comparator<Store.Booking>() { public int compare(Store.Booking x, Store.Booking y) { if (x.ts != y.ts) return x.ts > y.ts ? -1 : 1; return y.code.compareTo(x.code); } });
        final int total = all.size();
        int fIdx = -1;
        for (int fi = 0; fi < total; fi++) if (all.get(fi).id.equals(focusBooking)) { fIdx = fi; break; }
        if (fIdx >= bookingLimit) bookingLimit = fIdx + 1;
        final int shown = Math.min(total, bookingLimit);
        final LinearLayout host = b;
        for (final Store.Booking k : all.subList(0, shown)) {
            LinearLayout c = (LinearLayout) card(12);
            String liveTitle = k.title;
            for (Store.Trip lt : store.trips()) {
                if (!lt.id.equals(k.tripId)) continue;
                String ltTitle = lt.title(li);
                if (ltTitle != null && !ltTitle.trim().isEmpty()) liveTitle = ltTitle.trim();
                break;
            }
            c.addView(tv(liveTitle + "  \u00b7  " + k.code, 15, INK, true));
            if (!staff && "confirmed".equals(k.status)) {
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
                            TextView dn = tv(T("trip_done"), 12, GREENOK, true);
                            dn.setPadding(0, dp(6), 0, dp(2));
                            c.addView(dn);
                            break;
                        }
                    }
                }
            }
            if (rtl()) {
                TextView party = tv("\u2068" + friendlyName(k.name) + "\u2069  \u00b7  " + seatCount(k.seats), 12, MUTED, false);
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
                c.addView(tv(friendlyName(k.name) + "  \u00b7  " + seatCount(k.seats) + "  \u00b7  " + Dates.fmt(k.date, LN[li]),
                        12, MUTED, false), lp(3));
            }
            if (!k.pickup.isEmpty()) c.addView(tv(T("pickup") + ": " + k.pickup, 12, INK, false), lp(3));
            if (k.ts > 0) c.addView(tv(bookedAt(k), 12, MUTED, false), lp(3));
            c.addView(tv("confirmed".equals(k.status) ? T("st_booked") : T("cancelled_tag"), 12,
                    "confirmed".equals(k.status) ? GREENOK : RED, true), lp(3));
            c.addView(moneyBlock(k), lp(8));
            if (staff) c.addView(tv(payLabel(k)
                    + (overdue(k) ? "  \u00b7  " + T("overdue_tag") : ""), 12, payColor(k), true), lp(2));
            if (!k.payments.isEmpty()) {
                StringBuilder ph = new StringBuilder();
                for (Store.Payment p : k.payments) {
                    if (ph.length() > 0) ph.append("    ");
                    ph.append("+").append(money(p.amount));
                }
                c.addView(tv(T("pay_history") + ":  " + ph, 12, MUTED, false), lp(2));
            }
            if (staff) c.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { bookingDetailSheet(k); }
            });
            if (!staff && "confirmed".equals(k.status)) {
                // The tourist cancels from here: QR and cancel side by side, the same action the
                // dead ticketsList() used to carry, so a booking can be given up from the phone.
                LinearLayout row = new LinearLayout(this);
                Button qr = btn(T("show_qr"), NAVY);
                qr.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { showQr(k.code, k.title, k.date, k.seats); }
                });
                row.addView(qr, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                Button cx = btnOutline(T("cancel_book"), RED);
                cx.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { confirmCancelBooking(k, false); }
                });
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                cp.leftMargin = dp(8);
                row.addView(cx, cp);
                c.addView(row, lp(8));
                Button again = btn(T("rebook"), GREENOK);
                again.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { rebook(k); }
                });
                c.addView(again, lp(8));
                Button chg = btn(T("change_people"), MUTED);
                chg.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { changePeople(k); }
                });
                c.addView(chg, lp(8));
                Store.Trip rt = store.trip(k.tripId);
                if (rt != null && tripEnded(k) && !reviewed(k.tripId)) {
                    Button rv = btn(T("review_prompt"), 0xFFC8A24A);
                    rv.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { reviewDialog(rt); }
                    });
                    c.addView(rv, lp(8));
                }
            }
            if (staff && "confirmed".equals(k.status)) {
                Button col = btn(k.fullyPaid() ? T("paid_tag") : T("collect_cash"),
                        k.fullyPaid() ? MUTED : GREENOK);
                if (!k.fullyPaid()) col.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { collectSheet(k); }
                });
                c.addView(col, lp(8));
                Button cx = btnOutline(T("cancel_book"), RED);
                cx.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { confirmCancelBooking(k, true); }
                });
                c.addView(cx, lp(8));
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
            b.addView(c, lp(10));
        }
        if (total > shown) {
            Button more = btn(T("show_more") + " (" + (total - shown) + ")", NAVY);
            more.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { bookingLimit += 20; fillBookingCards(host, staff); }
            });
            b.addView(more, lp(8));
        }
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
        f.addView(tv(T("scan_ticket"), 18, NAVY, true));
        f.addView(tv(T("scan_hint"), 12, MUTED, false), lp(4));
        final EditText code = field(T("code_hint"), false);
        code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        f.addView(code, lp(12));
        final Dialog dlg = sheet(f);
        Button cam = btn(T("scan_camera"), NAVY);
        cam.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { scanWithCamera(dlg); }
        });
        f.addView(cam, lp(8));
        f.addView(dialogActions(T("find_booking"), TEAL, new Runnable() {
            public void run() { openByCode(code.getText().toString(), dlg); }
        }, dlg));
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

    /** Finds the booking for a scanned or typed code and opens the collect sheet. */
    boolean openByCode(String raw, Dialog dlg) {
        String c = ticketCode(raw);
        Store.Booking found = null;
        for (Store.Booking k : store.bookings()) if (!c.isEmpty() && k.code.equalsIgnoreCase(c)) found = k;
        if (found == null) { toast(T("code_not_found")); return false; }
        if (dlg != null) dlg.dismiss();
        collectSheet(found);
        return true;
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

    /** Booking, party and money on one sheet. Confirming here is the only way a payment gets recorded. */
    void collectSheet(final Store.Booking k) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), 0);
        f.addView(tv(k.title, 18, NAVY, true));
        f.addView(tv(friendlyName(k.name) + "  \u00b7  " + seatCount(k.seats), 13, INK, false), lp(4));
        f.addView(tv(Dates.fmt(k.date, LN[li]) + "  \u00b7  " + k.code, 13, MUTED, false), lp(3));

        LinearLayout money = new LinearLayout(this);
        money.setOrientation(LinearLayout.VERTICAL);
        money.setBackground(round(0xFFF3EEE2, 18));
        money.setPadding(dp(16), dp(14), dp(16), dp(14));
        money.addView(moneyRow(T("total_lbl"), money(k.amount), NAVY));
        money.addView(moneyRow(T("paid_lbl"), money(k.paidTotal()), TEAL), lp(6));
        money.addView(moneyRow(T("due_lbl"), money(k.due()), k.due() > 0 ? GOLDTX : GREENOK), lp(6));
        f.addView(money, lp(14));

        if (adminUi() && "confirmed".equals(k.status)) {
            Button mv = btn(T("move_btn"), 0xFF2F6F8F);
            mv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { moveDialog(k); }
            });
            f.addView(mv, lp(10));
        }
        if (overdue(k)) f.addView(tv(T("overdue_tag"), 12, RED, true), lp(8));
        if (!k.payments.isEmpty()) {
            f.addView(tv(T("payments_lbl"), 13, TEAL, true), lp(12));
            java.text.SimpleDateFormat raw = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US);
            for (Store.Payment p : k.payments) {
                String when = p.ts > 0 ? Dates.fmt(raw.format(new java.util.Date(p.ts)), LN[li]) : "";
                f.addView(tv(money(p.amount) + "  \u00b7  " + when + "  \u00b7  " + p.by, 12, MUTED, false), lp(4));
            }
        }

        final Dialog dlg = sheet(f);
        final String opId = java.util.UUID.randomUUID().toString();
        if (k.fullyPaid()) {
            f.addView(tv(T("paid_in_full"), 13, GREENOK, true), lp(10));
            f.addView(dialogActions(T("close"), MUTED, new Runnable() {
                public void run() { dlg.dismiss(); }
            }, dlg), lp(10));
        } else {
            final EditText got = field(T("amount_received"), false);
            got.setInputType(InputType.TYPE_CLASS_NUMBER);
            got.setText("" + k.due());
            f.addView(got, lp(10));
            f.addView(tv(T("collect_confirm_q"), 12, MUTED, false), lp(4));
            f.addView(dialogActions(T("confirm_collect"), GREENOK, new Runnable() {
                public void run() {
                    if (busy) return;
                    long amt;
                    try { amt = Long.parseLong(got.getText().toString().trim()); }
                    catch (Exception e) { toast(T("over_remaining")); return; }
                    if (amt <= 0) { toast(T("amount_received")); return; }
                    if (amt > k.due()) { toast(T("over_remaining")); return; }
                    if (k.payments.size() >= Store.MAX_PAYMENTS) { toast(T("too_many_payments")); return; }
                    busy = true;
                    Store.User me = store.session();
                    String by = me == null ? "" : me.name;
                    if (store.cloud != null) {
                        store.cloud.collect(k.id, amt, by, opId, new CloudStore.Done<Void>() {
                            public void ok(Void x) { busy = false; dlg.dismiss(); toast(T("payment_added")); render(); }
                            public void fail(Exception e) { busy = false; showError(e); }
                        });
                    } else {
                        Store.Payment pay = new Store.Payment();
                        pay.amount = amt;
                        pay.ts = System.currentTimeMillis();
                        pay.by = by;
                        pay.opId = opId;
                        if (!k.hasOp(opId)) k.payments.add(pay);
                        store.saveBooking(k);
                        busy = false;
                        dlg.dismiss();
                        toast(T("payment_added"));
                        render();
                    }
                }
            }, dlg), lp(10));
        }
        dlg.show();
    }

    View moneyRow(String label, String value, int color) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = tv(label, 13, MUTED, false);
        TextView v = tv(value, 15, color, true);
        v.setGravity(Gravity.END);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(v);
        if (rtl()) { v.setGravity(Gravity.START); mirrorRow(r); }
        return r;
    }

    /** Total, paid and remaining each on their own line: label on one side, value on the other, like the collect sheet. */
    View moneyBlock(Store.Booking k) {
        LinearLayout m = new LinearLayout(this);
        m.setOrientation(LinearLayout.VERTICAL);
        m.setBackground(round(0xFFF3EEE2, 18));
        m.setPadding(dp(16), dp(14), dp(16), dp(14));
        m.addView(moneyRow(T("total_lbl"), money(k.amount), NAVY));
        m.addView(moneyRow(T("paid_lbl"), money(k.paidTotal()), TEAL), lp(6));
        m.addView(moneyRow(T("due_lbl"), money(k.due()), k.due() > 0 ? GOLDTX : GREENOK), lp(6));
        return m;
    }

    void usersList(LinearLayout b) {
        if(store.cloud!=null){
            Store.User u=store.session();b.addView(tv(T("admin_note"),14,INK,false),lp(12));
            b.addView(tv("UID: "+u.uid,12,MUTED,false),lp(8));return;
        }
        for (final Store.User u : store.users()) {
            LinearLayout c = (LinearLayout) card(12);
            c.addView(tv(u.name + "  \u00b7  " + u.email, 14, INK, true));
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
            b.addView(c, lp(10));
        }
    }

    // ---------- publish ----------
    void publishScreen(LinearLayout b) { tripForm(b); }

    static final String[] AMEN = {"cancel","pickup","fees","meal","drinks","guide","equip","ac","wifi","toilet","insur","photo","kids","private"};
    List<String> newSlots = new ArrayList<String>();

    /** One form for adding and for editing a trip. Editing keeps every booking and its seats. */
    void tripForm(LinearLayout b) {
        draftOpen = true;
        final Store.Trip editing = editTripId == null || editTripId.isEmpty() ? null : store.trip(editTripId);
        final boolean isNew = editing == null;
        pendingTripPhotos = editing == null ? new ArrayList<String>() : new ArrayList<String>(editing.customPhotos);
        final String oldTitle = editing == null ? "" : editing.tEn;
        final String oldDesc = editing == null ? "" : editing.dEn;

        final EditText tEn = field(T("f_title_en"), false);
        tEn.setText(oldTitle);
        final EditText dEn = field(T("f_desc"), false);
        dEn.setSingleLine(false);
        dEn.setMinLines(3);
        dEn.setText(oldDesc);
        final EditText price = field(T("f_price"), false);
        price.setInputType(InputType.TYPE_CLASS_NUMBER);
        price.setText(editing == null ? "" : String.valueOf(editing.price));
        final EditText seats = field(T("seats_per_dep"), false);
        seats.setInputType(InputType.TYPE_CLASS_NUMBER);
        seats.setText(editing == null ? "12" : String.valueOf(Math.max(1, editing.seatsTotal)));
        final EditText hours = field(T("trip_len"), false);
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

        final String[] cat = {editing == null ? "all-excursions" : Store.catOf(editing)};
        final String[] mode = {editing == null ? "dates" : Sched.mode(editing)};
        final String[] weekdays = {editing == null ? "" : editing.weekdays};
        final String[] time = {editing == null || editing.time.isEmpty() ? "09:00" : editing.time};
        final String[] until = {editing == null ? "" : editing.repeatUntil};
        newSlots = new ArrayList<String>();
        if (editing != null && "dates".equals(mode[0])) newSlots.addAll(Sched.explicit(editing));

        b.addView(tv(isNew ? T("new_trip") : T("edit_trip"), 18, NAVY, true));
        b.addView(tv(isNew ? T("f_en_only") : T("keep_bookings"), 12, MUTED, false), lp(4));
        b.addView(tv(T("times_tz"), 12, MUTED, false), lp(4));
        b.addView(tv(T("f_title_en"), 11, MUTED, false), lp(10));
        b.addView(tEn, lp(4));
        b.addView(tv(T("f_desc"), 11, MUTED, false), lp(8));
        b.addView(dEn, lp(4));
        final EditText childPrice = field("0", false);
        childPrice.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (editing != null && editing.childPrice > 0) childPrice.setText(String.valueOf(editing.childPrice));
        final EditText seasonPct = field("0", false);
        seasonPct.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (editing != null && editing.seasonPercent > 0) seasonPct.setText(String.valueOf(editing.seasonPercent));
        final EditText seasonFrom = field("2026-01-01", false);
        if (editing != null) seasonFrom.setText(editing.seasonFrom);
        final EditText seasonTo = field("2026-01-01", false);
        if (editing != null) seasonTo.setText(editing.seasonTo);
        LinearLayout priceRow = new LinearLayout(this);
        priceRow.setGravity(Gravity.TOP);
        LinearLayout col1 = new LinearLayout(this);
        col1.setOrientation(LinearLayout.VERTICAL);
        col1.addView(tv(T("f_price"), 11, MUTED, false));
        col1.addView(price, lp(4));
        LinearLayout col2 = new LinearLayout(this);
        col2.setOrientation(LinearLayout.VERTICAL);
        col2.addView(tv(T("seats_per_dep"), 11, MUTED, false));
        col2.addView(seats, lp(4));
        LinearLayout col3 = new LinearLayout(this);
        col3.setOrientation(LinearLayout.VERTICAL);
        col3.addView(tv(T("trip_len"), 11, MUTED, false));
        col3.addView(hours, lp(4));
        LinearLayout.LayoutParams cp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp1.rightMargin = dp(5);
        LinearLayout.LayoutParams cp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp2.rightMargin = dp(5);
        LinearLayout.LayoutParams cp3 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        priceRow.addView(col1, cp1);
        priceRow.addView(col2, cp2);
        priceRow.addView(col3, cp3);
        b.addView(priceRow, lp(8));
        String[] lbls = {T("child_price"), T("season_pct"), T("season_from"), T("season_to")};
        EditText[] inps = {childPrice, seasonPct, seasonFrom, seasonTo};
        for (int i = 0; i < lbls.length; i++) {
            b.addView(tv(lbls[i], 11, MUTED, false), lp(8));
            b.addView(inps[i], lp(4));
        }
        b.addView(tv(T("pickup"), 11, MUTED, false), lp(10));
        b.addView(meet, lp(4));
        b.addView(tv(T("f_guide"), 11, MUTED, false), lp(10));
        b.addView(guideName, lp(4));
        b.addView(tv(T("f_guide_phone"), 11, MUTED, false), lp(8));
        b.addView(guidePhone, lp(4));
        b.addView(tv(T("f_pickups"), 11, MUTED, false), lp(10));
        b.addView(pickups, lp(4));

        b.addView(tv(T("f_cat"), 11, MUTED, false), lp(10));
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
                        line = new LinearLayout(MainActivity.this);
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

        b.addView(tv(T("sched"), 14, INK, true), lp(16));
        b.addView(tv(T("edit_sched_hint"), 11, MUTED, false), lp(4));
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout schedBox = new LinearLayout(this);
        schedBox.setOrientation(LinearLayout.VERTICAL);
        b.addView(seg, lp(8));
        b.addView(schedBox, lp(4));
        paintSchedule(seg, schedBox, mode, weekdays, time, until, newSlots, seats);

        b.addView(tv(T("f_plan"), 11, MUTED, false), lp(12));
        b.addView(tv(T("f_plan_hint"), 10, MUTED, false), lp(2));
        b.addView(planField, lp(4));

        b.addView(tv(T("amen"), 14, INK, true), lp(16));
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
                if (tEn.getText().toString().trim().isEmpty() || price.getText().toString().trim().isEmpty()) {
                    toast(T("fill_trip")); return;
                }
                final Store.Trip t = isNew ? new Store.Trip() : editing;
                t.tEn = tEn.getText().toString().trim();
                t.dEn = dEn.getText().toString().trim();
                try { t.price = Long.parseLong(price.getText().toString().trim()); } catch (Exception e) { t.price = 0; }
                try { t.childPrice = Long.parseLong(childPrice.getText().toString().trim()); } catch (Exception e) { t.childPrice = 0; }
                try { t.seasonPercent = Integer.parseInt(seasonPct.getText().toString().trim()); } catch (Exception e) { t.seasonPercent = 0; }
                if (t.seasonPercent < 0) t.seasonPercent = 0;
                if (t.seasonPercent > 60) t.seasonPercent = 60;
                t.seasonFrom = seasonFrom.getText().toString().trim();
                t.seasonTo = seasonTo.getText().toString().trim();
                try { t.seatsTotal = Integer.parseInt(seats.getText().toString().trim()); } catch (Exception e) { t.seatsTotal = 10; }
                try { t.durMin = Math.max(1, Integer.parseInt(hours.getText().toString().trim())) * 60; }
                catch (Exception e) { t.durMin = 480; }
                t.mEn = meet.getText().toString().trim();
                t.guideName = guideName.getText().toString().trim();
                t.guidePhone = guidePhone.getText().toString().trim();
                t.pickups = pickups.getText().toString().trim();
                t.plan = planField.getText().toString().trim();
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
                final boolean textChanged = isNew || !t.tEn.equals(oldTitle) || !t.dEn.equals(oldDesc);
                if (busy) return;
                busy = true;
                save.setEnabled(false);
                final CloudStore.Done<Void> after = new CloudStore.Done<Void>() {
                    public void ok(Void n) {
                        busy = false; draftOpen = false; editTripId = ""; tab = 1; screen = "home";
                        toast(T("saved")); render();
                    }
                    public void fail(Exception e) { busy = false; save.setEnabled(true); showError(e); }
                };
                if (store.cloud == null || !textChanged) { store.saveTrip(t, isNew, after); return; }
                final android.app.ProgressDialog pd = android.app.ProgressDialog.show(
                        MainActivity.this, T("translating"), T("model_note"), true, false);
                TripTranslator.translate(t, lang -> pd.setMessage(T("translating") + " " + lang))
                        .addOnSuccessListener(result -> {
                            pd.dismiss();
                            store.saveTrip(result, isNew, after);
                        })
                        .addOnFailureListener(e -> { pd.dismiss(); busy = false; save.setEnabled(true); showError(e); });
            }
        });
        b.addView(save, lp(14));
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
            TextView chip = tv(T(keys[i]), 11, on ? Color.WHITE : MUTED, true);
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
                TextView chip = tv(WD[li][iso % 7], 10, on ? NAVY : MUTED, true);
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
                TextView rm = tv("\u00d7", 16, RED, true);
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
        try { total = Math.max(1, Integer.parseInt(seatsField.getText().toString().trim())); } catch (Exception e) { }
        List<String> starts = Sched.starts(draft, java.util.Calendar.getInstance(), Sched.HORIZON_DAYS);
        box.addView(tv(T("upcoming_dep"), 13, INK, true), lp(16));
        box.addView(tv(T("upcoming_note"), 11, MUTED, false), lp(2));
        int shown = 0;
        for (String s : starts) {
            if (shown++ >= 4) break;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(tv(Dates.fmt(s, LN[li]), 12, INK, false),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tv(total + " " + T("seats_left"), 11, GREENOK, true));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.topMargin = dp(6);
            box.addView(row, rp);
        }
        if (starts.isEmpty()) box.addView(tv(T("no_departures"), 12, MUTED, false), lp(6));
        else box.addView(tv(T("keep_dates"), 10, MUTED, false), lp(8));
    }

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
            try { days.add(Integer.parseInt(p.trim())); } catch (Exception e) { }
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

    /** Custom time sheet: hours, then quarter hours. No system dialog. */
    void openTimePicker(final CloudStore.Done<String> cb) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(6), dp(20), dp(0));
        f.addView(tv(T("set_time"), 17, NAVY, true));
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

    /** Departures with the seats each one still has. Seats never pool across dates. */
    View departuresCard(final Store.Trip t) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(Color.WHITE, 18));
        card.setPadding(dp(14), dp(13), dp(14), dp(13));
        final int dg = rtl() ? Gravity.RIGHT : Gravity.LEFT;
        TextView dT = tv(T("departures"), 14, NAVY, true); dT.setGravity(dg);
        card.addView(dT);
        TextView dN = tv(T("dep_note"), 11, MUTED, false); dN.setGravity(dg);
        card.addView(dN, lp(2));
        List<Store.Departure> deps = store.departures(t.id);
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
        else if (deps.size() > 4) card.addView(tv("+ " + (deps.size() - 4), 11, MUTED, false), lp(6));
        return card;
    }

    /** Designed launch state: the brand mark animating on the app's own cream, progress, and card skeletons. */
    android.graphics.drawable.Drawable loadingAnim;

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
        TextView msg = tv(T("loading_now"), 14, MUTED, false);
        msg.setGravity(Gravity.CENTER);
        brand.addView(msg, lp(14));
        b.addView(brand);
    }

    void loadingScreen(LinearLayout b) { loadingBlock(b); }

    // ---------- QR ticket ----------
    String qrText(String code, String title, String date, int seats) {
        String t = "JST-" + code;
        String extra = title + " | " + date + " | " + seats;
        if ((t.length() + extra.length()) < 90) t = t + " | " + extra;
        return t;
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
        TextView cd = tv(code, 26, TEAL, true);
        cd.setGravity(Gravity.CENTER);
        f.addView(cd, lp(10));
        TextView sub = tv(title + "  \u00b7  " + Dates.fmt(date, LN[li]), 13, MUTED, false);
        sub.setGravity(Gravity.CENTER);
        f.addView(sub, lp(4));
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(20), dp(20), 0);
        wrap.addView(tv(T("ticket"), 18, NAVY, true), lp(0));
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


