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
abstract class UiBase extends Activity {

    static String stars(int n) {
        n = Math.max(0, Math.min(5, n));
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 5; i++) sb.append(i <= n ? '\u2605' : '\u2606');
        return sb.toString();
    }

    static class Flow extends ViewGroup {
        boolean rtl; int gap;
        /** 0 wraps each child; n>0 gives every child the same cell and packs n per row. */
        int cols = 0;
        Flow(android.content.Context c, boolean rtl, int gap) { super(c); this.rtl = rtl; this.gap = gap; }
        int cellWidth(int w) {
            if (cols <= 0) return 0;
            int cw = (w - gap * (cols - 1)) / cols;
            return cw < 0 ? 0 : cw;
        }
        @Override protected void onMeasure(int wms, int hms) {
            int w = MeasureSpec.getSize(wms), x = 0, y = 0, lh = 0;
            int cell = cellWidth(w);
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (cell > 0) v.measure(MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED);
                else v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
                int cw = cell > 0 ? cell : v.getMeasuredWidth(), ch = v.getMeasuredHeight();
                if (x > 0 && x + cw > w) { x = 0; y += lh + gap; lh = 0; }
                x += cw + gap; lh = Math.max(lh, ch);
            }
            setMeasuredDimension(w, y + lh);
        }
        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
            int w = r - l, x = 0, y = 0, lh = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                int cell = cellWidth(w);
                int cw = cell > 0 ? cell : v.getMeasuredWidth(), chh = v.getMeasuredHeight();
                if (x > 0 && x + cw > w) { x = 0; y += lh + gap; lh = 0; }
                int left = rtl ? w - x - cw : x;
                v.layout(left, y, left + cw, y + chh);
                x += cw + gap; lh = Math.max(lh, chh);
            }
        }
    }
    abstract View dialogActions(String confirmLabel, int confirmColor, final Runnable onConfirm, final Dialog dlg);


    /** The owner writes or edits the public answer to one review. */
    void replyDialog(final Store.Review r) {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(20), dp(20), 0);
        f.addView(tv(T("reply_title"), 20, NAVY, true));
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
    abstract int catIcon(String cat);

    abstract void addWhatsAppHelp(LinearLayout b);

    abstract TextView tabTitle(LinearLayout b, String text);

    abstract View tripCardH( Store.Trip t);

    abstract boolean tripVisible(Store.Trip t, Store.User u);

    abstract void tabWordmark(LinearLayout b);

    abstract void mirrorRow(LinearLayout row);

    abstract String nd(String x);

    abstract Dialog sheet(View content);

    abstract Dialog cardDialog(View content);

    abstract String amountWithCode(long amount, String code);











    abstract void exploreTop(LinearLayout b);

    abstract void homeSearchRow(LinearLayout b);

    abstract void guideCard(LinearLayout b);


    abstract void showTour();


    abstract void render();

    abstract View verifyScreen(String email, final Runnable onDone, final Runnable onResend);




    static final int NAVY = 0xFF0A1F33, TEAL = 0xFF0A1F33, AQUA = 0xFFC8A24A;


    /** WhatsApp own green: the contact buttons wear the brand, not the app green. */
    static final int WA = 0xFF25D366;
    static final int SAND = 0xFFF7F2E8, CORAL = 0xFFC8A24A, INK = 0xFF0A1F33;




    static final int MUTED = 0xFF4A5560, RED = 0xFFC0392B, GREENOK = 0xFF1E8E5A;
    /** The green for small text on white or cream: 4.7:1. Buttons keep GREENOK. */
    static final int GREEN_TXT = 0xFF157347;


    // Language order is EN, RU, IT, AR. English is the default.
    static final String[] LN = {"en", "ru", "it", "ar"};

    /**
     * A context that carries the language picked inside the app, not the phone's language. Android's own
     * dialogs read their month and weekday names from the context they are built with, so the date picker
     * is built with this one instead of the activity. The theme still comes from the app's own AppTheme.
     */
    android.content.Context locCtx() {
        java.util.Locale loc = new java.util.Locale(LN[Math.max(0, Math.min(li, LN.length - 1))]);
        android.content.res.Configuration cfg = new android.content.res.Configuration(getResources().getConfiguration());
        cfg.setLocale(loc);
        return createConfigurationContext(cfg);
    }


    /** Each language in its own script: "AR" on a chip told an Arabic reader nothing. */
    static final String[] LNAME = {"English", "Русский", "Italiano", "العربية"};



    float d;


    SharedPreferences sp;


    TrialStore store;


    static boolean testMode = false;


    boolean busy = false;


    String progressText = "";


    boolean draftOpen = false;
    /** A guest started a booking: after signing in, reopen that booking with their choices. */
    boolean bkReturnAfterAuth = false;
    /** A14-08: the inline sign-in error line and the field it marks, so a failed press is a state. */
    TextView authErrLine = null;
    LinearLayout passCardBox = null;
    /** A14-01: the field the tourist was typing in when the gate opened, so it comes back focused. */
    boolean bkFocusPickup = false;
    /** Set when the gate was opened by Confirm, so the form continues to the booking once signed in. */
    boolean bkAutoConfirm = false;
    /** The navigation bar height, so a pinned bar can carry its own background under it. */
    int navInset = 0;
    /** The booking the details screen shows. */
    String curBookingId = "";
    /** The trip the gate was opened for, read before logout empties the trip cache. */
    String bkCtxTitle = "";
    long bkCtxUsd = 0;


    /** Where a finished sign-in lands. UiHelpers overrides this to resume an interrupted booking. */
    void afterAuth() { screen = "home"; tab = 0; render(); maybeTour(); }




    int li;


    String screen = "home";


    String curArticle = "", exploreQuery = "", exploreFilter = "", cmpA = "", cmpB = "";


    /** Favourites live on this phone only, and the list filters are session state. */
    boolean onlyFavs = false, onlyTopRated = false;


    /** 0 = any price, 1 = under 25 EUR, 2 = 25 to 50, 3 = over 50. */
    int priceBand = 0;
    /** 0 recommended, 1 cheapest, 2 shortest. */
    int sortMode = 0;
    /** Trip type filters, empty means every type. */
    boolean fFullDay = false, fHalfDay = false, fSunset = false, fMultiDay = false;
    /** Only trips that still have seats on a departure. */
    boolean fSeatsOnly = false;

    int activeFilterCount() {
        int n = (onlyFavs ? 1 : 0) + (onlyTopRated ? 1 : 0) + (priceBand > 0 ? 1 : 0) + (fSeatsOnly ? 1 : 0);
        if (fFullDay) n++;
        if (fHalfDay) n++;
        if (fSunset) n++;
        if (fMultiDay) n++;
        return n;
    }

    void clearAllFilters() {
        onlyFavs = false; onlyTopRated = false; priceBand = 0; sortMode = 0;
        fFullDay = fHalfDay = fSunset = fMultiDay = false; fSeatsOnly = false;
    }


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




    boolean renderQueued = false;


    long lastCloudRender = 0;


    /** Soft re-render: a Firestore snapshot refreshes the screen in place - no fade, scroll kept. */
    ScrollView svRef = null;


    int pendingScrollY = -1;


    boolean soft = false;



    Typeface fR, fB;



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




    /** "welcome", "signup" or "signin". */
    String authMode = "welcome";


    String authError = "";



    static final String GOOGLE_WEB_CLIENT = "135256327080-m8ouk4gf4mkmvppvlakj3jb7rt8gsq2c.apps.googleusercontent.com";



    String exploreCat = "";



    // ---------- custom date and time picker ----------
    java.util.Calendar pMonth;


    String pDay = "", pTime = "", pMode = "book";


    Store.Trip pTrip;


    LinearLayout pGrid, pTimes;


    TextView pMonthLbl, pSummary;



    // ---------- currency: admin enters EUR, the tourist sees one price in the currency chosen in Settings ----------



    java.util.Map<String, View[]> homeCircles = new java.util.LinkedHashMap<String, View[]>();



    String homeQuery = "";


    int homeSort = 0, homeSeg = 0;



    boolean homeSearchOpen = false;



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




    // ---------- booking screen: date and departure, people, the price split, cash note ----------
    String bkDate = "", bkTime = "";


    int bkSeats = 1;
    int bkChildren = 0;


    EditText bkPickup;
    /** L-08: the number a guest gives on the booking form when the profile has none. */
    EditText bkPhone;
    /** The walk-in form's pinned commit bar: set by the form, built by the activity. */
    Runnable walkInAction;
    Button walkInBar;
    String walkInLabel = "";


    /** What the tourist typed in the pickup box, kept across a rotation. */
    String bkPickupText = "";


    LinearLayout bkDatesRow;
    LinearLayout bkMoreBox;
    Runnable bkConfirmAction;
    TextView bkMonthLbl;
    TextView bkBarTotal;
    /** The pinned bar's press, so its label and its enabled state follow the form. */
    Button bkBarBtn;
    /** The error under a required field: a refusal the tourist can see, next to the box. */
    TextView bkPickupErr, bkPhoneErr;
    /** The date chips show fourteen days; this flips when the month picker is used. */
    boolean datesExpanded = false;


    android.widget.HorizontalScrollView bkDatesScroll;


    Flow bkTimesBox;


    TextView bkLeftTxt, bkSeatsTxt, bkTotalLbl, bkTotalTxt, bkRemainTxt, bkPlusBtn, bkKidsTxt, bkKidsPlus;



    String lastCode = "", lastWhen = "", lastPickup = "", lastBookingId = "";
    /** The price the booking form was opened with: a change must be said before charging. */
    long bkPriceSeen = 0;
    /** The scanned ticket result: which code, which booking, and which of the five states. */
    String scanCode = "";
    String scanBookingId = "";
    /** ready · used · cancelled · notfound · done */
    String scanState = "ready";


    int lastCount = 1;



    /** The booking screen: the same cream header as Home and the trip page, then the four steps. */
    /** Discount code entry. Stays unused until the coupons rules are deployed and Extras.COUPON_ON is flipped. */
    String couponCode = "";



    String chosenSlot = "";


    String editTripId = "";
    /** The trip form puts its save here so the bar under the form can fire it. */
    Runnable tripSaveAction = null;
    /** The today/tomorrow summary above the booking list, hidden while a filter is on. */
    View guestsCardView = null;


    /** Explore filter on Home: empty shows every group, a site category shows only that one. */
    String homeCat = "";


    int bookingLimit = 20;


    LinearLayout homeListBox;
    /** The Explore screen's own list, so the search box there rebuilds the list it sits above. */
    LinearLayout exploreListBox;


    java.util.Map<String, TextView> homeChipViews = new java.util.LinkedHashMap<String, TextView>();


    LinearLayout bookingListBox;


    java.util.Map<String, TextView> payChipViews = new java.util.LinkedHashMap<String, TextView>();


    String bookingTripFilter = "";
    /** The reviews screen's optional trip filter: empty means every trip. */
    String reviewsTripId = "";


    String bookingPayFilter = "";   // "", "unpaid", "deposit", "paid", "cancelled"
    /** Date filter on the admin bookings list: "", "today" or "tomorrow". */
    String bookingDateFilter = "";


    java.util.Map<String, TextView> dateChipViews = new java.util.LinkedHashMap<String, TextView>();
    String bookingSearch = "";



    List<String> pendingPhotos = new ArrayList<String>();


    List<String> pendingTripPhotos = new ArrayList<String>();


    TextView photoCount;



    static final String[] AMEN = {"cancel","pickup","fees","meal","drinks","guide","equip","ac","wifi","toilet","insur","photo","kids","private"};


    List<String> newSlots = new ArrayList<String>();



    /** Designed launch state: the brand mark animating on the app's own cream, progress, and card skeletons. */
    android.graphics.drawable.Drawable loadingAnim;


    /** First launch speaks the phone's own language; nothing opens in English for an Arabic phone. */
    static String deviceLang() {
        String l = java.util.Locale.getDefault().getLanguage();
        if (l.startsWith("ru")) return "ru";
        if (l.startsWith("it")) return "it";
        if (l.startsWith("en")) return "en";
        // Arabic unless the phone is set to one of the three other languages: an Egyptian app must not
        // open on an English sign-in screen just because the device language is unknown to us.
        return "ar";
    }



    /**
     * Local notifications from the bookings listener: the admin hears about new bookings and
     * cancellations by tourists, the tourist hears about cash the admin recorded and about an
     * admin cancellation of their own booking. A device never notifies about its own action.
     */
    /**
     * The identity of a payment: its own operation id, never a running total. Both the in-app
     * listener and the closed-app push build this, so one instalment is one notification.
     */
    static String payKey(Store.Booking b) {
        if (b == null || b.payments.isEmpty()) return "ts:0";
        Store.Payment p = b.payments.get(b.payments.size() - 1);
        return p.opId != null && !p.opId.isEmpty() ? "op:" + p.opId : "ts:" + p.ts;
    }


    /** One notification per event: a payment by its own id, everything else by the booking. */
    static int nid(BookingEvents.Ev ev) {
        String key = ev.kind == BookingEvents.NEW_REVIEW
                ? ev.kind + "|" + ev.review.id
                : ev.kind == BookingEvents.BROADCAST
                ? ev.kind + "|" + ev.bcastId
                : ev.kind == BookingEvents.PAYMENT
                ? ev.kind + "|" + ev.booking.id + "|" + payKey(ev.booking)
                : ev.kind + "|" + ev.booking.id + "|" + ev.booking.paidTotal() + "|" + ev.booking.status;
        int h = key.hashCode();
        return h == Notif.SUMMARY_ID ? 1001 : h;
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


    /** The head count for a booking: 1 person, 2 people - never the word seat. */
    String peopleCount(int n) {
        if (li == 3) {
            if (n == 1) return "\u0634\u062e\u0635 \u0648\u0627\u062d\u062f";
            if (n == 2) return "\u0634\u062e\u0635\u0627\u0646";
            if (n <= 10) return n + " \u0623\u0634\u062e\u0627\u0635";
            return n + " \u0634\u062e\u0635\u064b\u0627";
        }
        return LocalizedLabels.seatCount(n, peopleWord(n), false);
    }



    /** X-06: the Arabic noun follows its own rule - 1 seat, 2 seats, 3-10 seats, 11+ seat. */
    String seatsWord(int n) {
        if (li == 1) return n == 1 ? "\u043c\u0435\u0441\u0442\u043e" : "\u043c\u0435\u0441\u0442";
        if (li == 2) return n == 1 ? "posto" : "posti";
        if (li == 3) {
            if (n == 1) return "\u0645\u0642\u0639\u062f";
            if (n == 2) return "\u0645\u0642\u0639\u062f\u0627\u0646";
            if (n <= 10) return "\u0645\u0642\u0627\u0639\u062f";
            return "\u0645\u0642\u0639\u062f\u064b\u0627";
        }
        return n == 1 ? "seat" : "seats";
    }


    /** "7 seats left" in the reader's language, with the Arabic plural the count actually needs. */
    String seatsLeftPhrase(int n) {
        if (li == 3) {
            if (n <= 0) return "\u0645\u0641\u064a\u0634 \u0645\u0642\u0627\u0639\u062f \u0641\u0627\u0636\u0644\u0629";
            if (n == 1) return "\u0641\u0627\u0636\u0644 \u0645\u0642\u0639\u062f \u0648\u0627\u062d\u062f";
            if (n == 2) return "\u0641\u0627\u0636\u0644 \u0645\u0642\u0639\u062f\u0627\u0646";
            if (n <= 10) return "\u0641\u0627\u0636\u0644 " + n + " \u0645\u0642\u0627\u0639\u062f";
            return "\u0641\u0627\u0636\u0644 " + n + " \u0645\u0642\u0639\u062f\u064b\u0627";
        }
        if (li == 1 && n % 10 == 1 && n % 100 != 11) return "\u041e\u0441\u0442\u0430\u043b\u043e\u0441\u044c " + n + " \u043c\u0435\u0441\u0442\u043e";
        if (li == 2 && n == 1) return "1 posto rimasto";
        // One wording everywhere: the narrow card and the wide row both say "20 left".
        return String.format(java.util.Locale.US, T("left_n"), n);
    }



    /** 1 person, 2 people: the head count, in the form this language wants. */
    String peopleWord(int n) {
        if (li == 1) return "\u0447\u0435\u043b.";
        if (li == 2) return n == 1 ? "persona" : "persone";
        if (li == 3) {
            if (n == 1) return "\u0634\u062e\u0635";
            if (n == 2) return "\u0634\u062e\u0635\u0627\u0646";
            if (n <= 10) return "\u0623\u0634\u062e\u0627\u0635";
            return "\u0634\u062e\u0635\u064b\u0627";
        }
        return n == 1 ? "person" : "people";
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
        return T(errorKey(e));
    }

    /** The string key behind a failure, so the dialog heading and body agree. */
    String errorKey(Exception e) {
        String msg = e.getMessage() == null ? "" : e.getMessage();
        String cls = e.getClass().getSimpleName();
        String[][] known = {
            {"Admin access required.", "err_admin"}, {"Sign in first.", "err_signin"},
            {"Trip no longer available.", "err_trip_gone"}, {"That departure is no longer available.", "err_departure_gone"},
            {"The selected seats or departure are no longer available.", "err_seats_gone"},
            {"Enter the amount you received.", "err_amount"}, {"Booking not found.", "err_booking_gone"},
            {"This booking was cancelled.", "err_cancelled"}, {"This booking is already paid in full.", "err_paid_full"},
            {"That is more than the remaining amount.", "err_over_due"}, {"This booking cannot be cancelled.", "err_cannot_cancel"},
            {"Enter your email.", "err_email_empty"}, {"That email does not look right.", "err_email_bad"},
            {"Enter your password.", "err_pass_empty"}, {"Enter your name.", "err_name_empty"},
            {"That name is too long.", "err_name_long"}, {"Password must be at least 6 characters.", "err_pass_short"},
            {"Give the trip a name.", "err_trip_name"}, {"The price cannot be negative.", "err_price_neg"},
            {"Enter the trip details.", "err_trip_name"}};
        for (String[] k : known) if (k[0].equals(msg)) return k[1];
        // Firebase sign-in codes, wherever they sit in the cause chain or the message.
        String code = authCode(e);
        if (!code.isEmpty()) {
            if (code.equals("ERROR_WRONG_PASSWORD") || code.equals("ERROR_INVALID_PASSWORD")
                    || code.equals("ERROR_INVALID_LOGIN_CREDENTIALS") || code.equals("ERROR_INVALID_CREDENTIAL"))
                return "err_wrong_pass";
            if (code.equals("ERROR_USER_NOT_FOUND")) return "err_no_account";
            if (code.equals("ERROR_EMAIL_ALREADY_IN_USE")) return "err_email_used";
            if (code.equals("ERROR_TOO_MANY_REQUESTS")) return "err_too_many";
            if (code.equals("ERROR_NETWORK_REQUEST_FAILED") || code.equals("ERROR_NETWORK_ERROR")) return "err_network";
            if (code.equals("ERROR_WEAK_PASSWORD")) return "err_weak";
            if (code.equals("ERROR_REQUIRES_RECENT_LOGIN")) return "err_reauth";
            if (code.equals("ERROR_USER_DISABLED")) return "err_disabled";
            if (code.equals("ERROR_INVALID_EMAIL")) return "err_credentials";
            // An unmapped code still reaches the log with its name, and the user gets a plain line.
            android.util.Log.e("JSErr", "unmapped auth code " + code + ": " + msg);
            return "err_generic";
        }
        if (msg.startsWith("A booking can carry at most")) return "too_many_payments";
        if (cls.contains("InvalidCredentials") || cls.contains("InvalidUser")) return "err_credentials";
        if (cls.contains("UserCollision")) return "err_email_used";
        if (cls.contains("WeakPassword")) return "err_weak";
        if (cls.contains("RecentLogin")) return "err_reauth";
        if (cls.contains("Network") || msg.toLowerCase().contains("network error")) return "err_network";
        if (cls.contains("Permission") || msg.contains("PERMISSION_DENIED")
                || msg.toLowerCase().contains("insufficient permissions")
                || msg.toLowerCase().contains("missing or insufficient")) return "err_permission";
        if (cls.contains("NotFound") || msg.toLowerCase().contains("not found")) return "err_booking_gone";
        // Anything else is a server or SDK message in English: the user gets a plain line instead.
        android.util.Log.e("JSErr", cls + ": " + msg);
        return "err_generic";
    }


    /** The Firebase code behind a failure: the exception's own code, else the ERROR_ name inside the message. */
    String authCode(Exception e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof com.google.firebase.auth.FirebaseAuthException) {
                String c = ((com.google.firebase.auth.FirebaseAuthException) t).getErrorCode();
                if (c != null && !c.isEmpty()) return c;
            }
        }
        String msg = e.getMessage() == null ? "" : e.getMessage();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("ERROR_[A-Z_]+").matcher(msg);
        return m.find() ? m.group() : "";
    }


    /** A sign-in failure is logged with its code and the email that was tried, never the password. */
    void authFailed(String email, Exception e) {
        String code = authCode(e);
        android.util.Log.e("JSErr", "auth " + (code.isEmpty() ? errorKey(e) : code)
                + " for " + (email == null ? "" : email.trim()) + ": " + e.getMessage());
        showError(e);
    }


    /** The text in a field, or "" when the field is not there. A handler must never throw over a missing widget. */
    static String textOf(android.widget.EditText e) {
        return e == null || e.getText() == null ? "" : e.getText().toString();
    }

    /** "" when the field is usable, else the string key to show. Nothing empty ever reaches Firebase. */
    String emailProblem(String email) {
        if (Store.blank(email)) return "err_email_empty";
        if (!Store.looksLikeEmail(email)) return "err_email_bad";
        return "";
    }

    /** "" when there is a password to send. Spaces alone are not a password. */
    String passProblem(String pass) { return Store.blank(pass) ? "err_pass_empty" : ""; }

    /** "" when the account has a name. */
    String nameProblem(String name) { return Store.blank(name) ? "err_name_empty" : ""; }

    /** Shows the first thing wrong with a sign-in form; true when it is safe to call the store. */
    boolean authFieldsOk(String name, String email, String pass, boolean signup) {
        if (signup) { String np = nameProblem(name); if (!np.isEmpty()) { toast(T(np)); return false; } }
        String ep = emailProblem(email); if (!ep.isEmpty()) { toast(T(ep)); return false; }
        String pp = passProblem(pass); if (!pp.isEmpty()) { toast(T(pp)); return false; }
        if (signup && pass.trim().length() < 6) { toast(T("err_pass_short")); return false; }
        return true;
    }

    /** The dialog title: a sign-in failure says so instead of the old generic line. */
    String headingFor(Exception e) {
        String k = errorKey(e);
        if (k.equals("err_wrong_pass") || k.equals("err_no_account") || k.equals("err_email_used")
                || k.equals("err_too_many") || k.equals("err_weak") || k.equals("err_credentials")
                || k.equals("err_reauth") || k.equals("err_disabled")) return T("could_not_sign_in");
        if (k.equals("err_network")) return T("no_connection");
        return T("could_not_save");
    }


    /** Same card style as the rest of the app, never the system dialog look. */
    void showError(Exception e) { showError(e, null); }

    /** True when the failure was the connection, which is the case worth offering a retry for. */
    boolean isNetwork(Exception e) {
        String k = errorKey(e);
        return "err_network".equals(k) || "no_connection".equals(k);
    }

    /**
     * The error sheet. A network failure offers the retry that runs the same call again, and Close
     * steps back; any other failure keeps the single Close it always had.
     */
    void showError(Exception e, final Runnable retry) {
        // A call that needs a session and has none sends the user to sign in; it never shows a
        // dialog they cannot act on.
        if ("err_signin".equals(errorKey(e))) { promptSignIn(); return; }
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(20), dp(18), dp(20), 0);
        String k = errorKey(e);
        f.addView(tv(headingFor(e), 20, NAVY, true));
        f.addView(tv(T(k), 13, MUTED, false), lp(8));
        final Dialog dlg = sheet(f);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.setMargins(0, dp(12), 0, dp(18));
        if (retry != null && isNetwork(e)) {
            Button again = btn(T("retry"), CORAL);
            again.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { dlg.dismiss(); retry.run(); }
            });
            f.addView(again, bp);
            TextView close = linkText(T("close"), NAVY);
            close.setGravity(Gravity.CENTER);
            close.setPadding(0, dp(10), 0, dp(16));
            close.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { dlg.dismiss(); }
            });
            f.addView(close, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            Button ok = btn(T("close"), NAVY);
            ok.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { dlg.dismiss(); }
            });
            f.addView(ok, bp);
        }
        dlg.show();
    }


    CloudStore.Done<Void> saved(){return new CloudStore.Done<Void>(){public void ok(Void v){busy=false;draftOpen=false;toast(T("saved"));render();}public void fail(Exception e){busy=false;showError(e);}};}



    // ---------- small helpers ----------
    String T(String k) {
        String[] v = Strings.TR.get(k);
        if (v == null) return k;
        return v[li] == null || v[li].isEmpty() ? v[0] : v[li];
    }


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
    /**
     * The type size exactly as the design system names it. This used to snap every request onto a
     * five-step scale, which quietly turned the 15sp body into 16sp and the 13sp note into 14sp: the
     * device then measured a 22.5dp line where the spec says 21dp, because the box was 1.4x of a size
     * nobody asked for. The sizes the screens pass are the scale, so nothing is snapped any more.
     */
    static int snapSize(int size) { return size; }


    TextView tv(String s, int size, int color, boolean bold) {
        TextView t = new LBox(this);
        t.setText(nd(s));
        t.setTextSize(snapSize(size));
        t.setTextColor(color);
        t.setTypeface(bold ? fontB() : fontR());
        t.setIncludeFontPadding(false);
        // DS-14.3: a bare TextView falls back to the left, which put every row's text at the middle
        // of its box once the containers mirrored. Start is the row's opening edge in both directions.
        // Alignment stays on GRAVITY, never VIEW_START: textAlignment wins over gravity, so pinning it
        // here silently ignored every later setGravity(CENTER) - the avatar letter and the two home
        // buttons were drawn against the edge of their own boxes because of exactly that.
        // A view whose own layout direction resolves to LTR put START on the left while the row
        // around it mirrored, so the name sat on the wrong side. The app language decides the edge.
        t.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        return t;
    }


    /**
     * A TextView whose line box is exactly 1.4x its type size, which is the design system's rule:
     * 15sp reads on a 21dp line, 13sp on 18dp. It cannot be done in tv(): this font's own line box
     * is ~1.98x, and Paint.getFontSpacing() returns 0 while the view is still being built, so a
     * multiplier set at construction was computed from nothing and silently dropped. The spacing is
     * therefore applied on the first measure, when the paint reports the real font spacing, as an
     * exact pixel add instead of a multiplier.
     */
    static class LBox extends TextView {
        private boolean boxed = false;
        LBox(Context c) { super(c); setIncludeFontPadding(false); }
        @Override protected void onMeasure(int w, int h) {
            if (!boxed) {
                float fs = getPaint().getFontSpacing();
                if (fs > 0f) { setLineSpacing(1.4f * getTextSize() - fs, 1f); boxed = true; }
            }
            super.onMeasure(w, h);
        }
    }



    /**
     * The height one line of this TextView takes. getFontSpacing() is 0 until the paint has been
     * resolved, which is why the 1.4 multiplier used to fall back and every paragraph stayed at
     * 1.4x the font's own box (38.9dp for 15sp). The metrics are a reliable second source.
     */
    static float lineBox(TextView t) {
        float sp = t.getPaint().getFontSpacing();
        if (sp > 0f) return sp;
        android.graphics.Paint.FontMetricsInt fm = new android.graphics.Paint.FontMetricsInt();
        t.getPaint().getFontMetricsInt(fm);
        float h = fm.descent - fm.ascent + fm.leading;
        return h > 0f ? h : t.getTextSize() * 1.2f;
    }


    /** A size outside the five-level scale (the card price is 17sp), with the same 1.4x line box. */
    TextView tvExact(String s, float sizeSp, int color, boolean bold) {
        TextView t = tv(s, Math.round(sizeSp), color, bold);
        t.setTextSize(sizeSp);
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
        b.setTextSize(snapSize(15));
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



    /** DS-16: the quiet press - white, 1dp #EDE6D6 edge, navy bold words. No navy frame, ever. */
    Button btnQuiet(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(fontB());
        b.setTextColor(NAVY);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(18));
        g.setStroke(dp(1), 0xFFEDE6D6);
        b.setBackground(g);
        b.setElevation(0);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(54));
        b.setPadding(dp(18), dp(12), dp(18), dp(12));
        return b;
    }


    Button btn(String label, int bg) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        // R-02: no filled green button anywhere. A green request becomes an outline press with navy
        // text, which is the only green the palette allows.
        boolean greenish = bg == 0xFF25D366 || bg == 0xFF157347 || bg == 0xFF128C7E || bg == 0xFF0F9D58;
        if (greenish) {
            b.setTextColor(NAVY);
            GradientDrawable og = new GradientDrawable();
            og.setColor(Color.WHITE);
            og.setCornerRadius(dp(16));
            og.setStroke(dp(1), 0xFFEDE6D6);
            b.setBackground(og);
            b.setElevation(0);
            b.setMinHeight(dp(48));
            b.setPadding(dp(18), dp(12), dp(18), dp(12));
            fitOne(b, 15);
            return b;
        }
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
        fitOne(b, 15);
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


    /** DS-22.1: a card is white + 20dp corners + elevation, and carries no border at all. */
    LinearLayout cardPlain(int padH, int padV) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(padH), dp(padV), dp(padH), dp(padV));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(20));
        c.setBackground(g);
        c.setElevation(dp(2));
        return c;
    }


    /** DS-9: a plain row is 56dp tall whatever the text inside it says. */
    LinearLayout plainRow() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(56));
        r.setPadding(dp(16), 0, dp(16), 0);
        return r;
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
    /**
     * The browse empty state. A failed trip load says it could not load and offers the retry; a load
     * still running says it is loading; only a finished, empty list says there are no trips.
     */
    View tripsEmptyState() {
        if (store.cloud != null && store.cloud.tripsFailed) {
            return emptyState(R.drawable.ic_globe, T("could_not_load"), T("could_not_load_sub"), T("retry"),
                    new Runnable() { public void run() { if (store.cloud != null) store.cloud.reloadTrips(); } });
        }
        if (store.cloud != null && !store.cloud.tripsLoaded) {
            return emptyState(R.drawable.ic_trips, T("loading_trips"),
                    L4("Just a moment.", "\u041e\u0434\u043d\u0443 \u0441\u0435\u043a\u0443\u043d\u0434\u0443.", "Un momento.", "\u0644\u062d\u0637\u0629."), null, null);
        }
        return emptyState(homeQuery.trim().isEmpty() ? R.drawable.ic_trips : R.drawable.ic_search_off,
                T(homeQuery.trim().isEmpty() ? "no_trips" : "no_match"),
                L4("Try another category or search.", "\u041f\u043e\u043f\u0440\u043e\u0431\u0443\u0439\u0442\u0435 \u0434\u0440\u0443\u0433\u0443\u044e \u043a\u0430\u0442\u0435\u0433\u043e\u0440\u0438\u044e \u0438\u043b\u0438 \u043f\u043e\u0438\u0441\u043a.", "Prova un\u0027altra categoria o cerca.", "\u062c\u0631\u0651\u0628 \u062a\u0635\u0646\u064a\u0641 \u062a\u0627\u0646\u064a \u0623\u0648 \u0628\u062d\u062b \u062a\u0627\u0646\u064a."), null, null);
    }


    /** The one empty state: a 96dp disc, a 40dp gold icon, a 20sp title, one line and an action. */
    View emptyState(int iconRes, String title, String sub, String action, final Runnable run) {
        return emptyState(iconRes, 40, 24, title, sub, action, run);
    }


    /**
     * The same block with the icon size and the gap above the action chosen by the caller.
     * A6-01/A6-04: the empty state's icon is 28dp inside the 96dp disc, and the action sits 24dp
     * under the help line.
     */
    View emptyState(int iconRes, int iconDp, int gapDp, String title, String sub, String action, final Runnable run) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(24), dp(24), dp(24), dp(24));
        LinearLayout circle = new LinearLayout(this);
        circle.setGravity(Gravity.CENTER);
        circle.setBackground(round(0xFFF3EEE1, 48));
        circle.addView(vicon(iconRes, 0xFF8A6A1F, iconDp), new LinearLayout.LayoutParams(dp(iconDp), dp(iconDp)));
        c.addView(circle, new LinearLayout.LayoutParams(dp(96), dp(96)));
        TextView t = tv(title, 20, NAVY, true);
        t.setGravity(Gravity.CENTER);
        c.addView(t, lp(24));
        TextView d = tv(sub, 15, 0xFF4A5560, false);
        d.setGravity(Gravity.CENTER);
        // A6-03: a 300dp measure keeps the two lines balanced instead of leaving one word alone.
        d.setMaxWidth(dp(300));
        c.addView(d, lp(8));
        if (action != null && run != null) {
            TextView b = tv(action, 15, NAVY, true);
            b.setGravity(Gravity.CENTER);
            GradientDrawable og = new GradientDrawable();
            og.setColor(Color.WHITE);
            og.setCornerRadius(dp(16));
            og.setStroke(dp(1), 0xFFEDE6D6);
            b.setBackground(og);
            b.setPadding(dp(24), 0, dp(24), 0);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { run.run(); }
            });
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, dp(48));
            bl.topMargin = dp(gapDp);
            c.addView(b, bl);
        }
        return c;
    }


    /** The same block, centred in the space it is given: used where the screen has nothing else. */
    View emptyScreen(int iconRes, String title, String sub, String action, final Runnable run) {
        return emptyScreen(iconRes, 40, 24, title, sub, action, run);
    }


    /**
     * A6-06: the block is centred in the space between the filter row and the tab bar, not 39dp
     * below it, so the free height is measured from the bar and the nav bar rather than guessed.
     */
    View emptyScreen(int iconRes, int iconDp, int gapDp, String title, String sub, String action, final Runnable run) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER);
        wrap.setMinimumHeight(Math.max(dp(240), getResources().getDisplayMetrics().heightPixels - dp(250)));
        wrap.addView(emptyState(iconRes, iconDp, gapDp, title, sub, action, run), new LinearLayout.LayoutParams(-1, -2));
        return wrap;
    }



    GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }



    TextView chip(String s, int bg, int fg, int size) {
        TextView t = tv(s, size, fg, true);
        t.setBackground(round(bg, 12));
        // G5: a 44dp tap target on every chip, 16dp of side padding.
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(44));
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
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



    /** A5-01: the same photo cropped from the top instead of the middle. */
    FrameLayout photoTop(String source, int height, float radius, boolean topOnly) {
        FrameLayout f = new FrameLayout(this);
        RoundedImage im = new RoundedImage(this);
        im.setSource(source, dp(radius), topOnly);
        im.setTopAlign(true);
        f.addView(im, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(height)));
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



    /** A small rotating arc: the busy spinner, drawn instead of shipping another picture. */
    static class Ring extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int size;
        Ring(int sizePx, int color) {
            size = sizePx;
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            p.setColor(color);
        }
        public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds();
            p.setStrokeWidth(Math.max(2f, b.width() / 7f));
            float h = p.getStrokeWidth() / 2f;
            android.graphics.RectF r = new android.graphics.RectF(b.left + h, b.top + h, b.right - h, b.bottom - h);
            c.drawArc(r, -90f, 250f, false, p);
        }
        public void setAlpha(int a) { p.setAlpha(a); }
        public void setColorFilter(android.graphics.ColorFilter cf) { p.setColorFilter(cf); }
        public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        public int getIntrinsicWidth() { return size; }
        public int getIntrinsicHeight() { return size; }
    }


    /**
     * A pressed button says it is working: a small spinner, the busy label, dimmed and disabled.
     * setBusy(b, false, null) puts the button back exactly as it was, so a failed call leaves no trace.
     */
    void setBusy(android.widget.Button b, boolean on, String busyLabel) {
        if (b == null) return;
        if (on) {
            if (b.getTag() == null || !(b.getTag() instanceof Object[])) b.setTag(new Object[]{b.getText(), null});
            b.setText(busyLabel);
            b.setEnabled(false);
            b.setAlpha(0.5f);
            android.graphics.drawable.RotateDrawable rd = new android.graphics.drawable.RotateDrawable();
            rd.setDrawable(new Ring(dp(16), 0xFFFFFFFF));
            rd.setLevel(0);
            b.setCompoundDrawablesRelativeWithIntrinsicBounds(rd, null, null, null);
            b.setCompoundDrawablePadding(dp(8));
            android.animation.ObjectAnimator an = android.animation.ObjectAnimator.ofInt(rd, "level", 0, 10000);
            an.setDuration(900);
            an.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            an.start();
            b.setTag(new Object[]{b.getTag() instanceof Object[] ? ((Object[]) b.getTag())[0] : b.getText(), an});
        } else {
            Object idle = null;
            if (b.getTag() instanceof Object[]) {
                Object[] t = (Object[]) b.getTag();
                idle = t[0];
                if (t[1] instanceof android.animation.Animator) ((android.animation.Animator) t[1]).cancel();
            }
            b.setTag(null);
            if (idle instanceof CharSequence) b.setText((CharSequence) idle);
            b.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null);
            b.setEnabled(true);
            b.setAlpha(1f);
        }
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
    void toast(String m) { toastColor(m, NAVY); }

    /** 0 ready, 1 guest, 2 pickup missing, 3 phone missing. The bar says which. */
    int bkBarState() {
        if (isGuest()) return 1;
        if (bkPickup != null && bkPickup.getText().toString().trim().isEmpty()) return 2;
        String prof = store == null || store.session() == null || store.session().phone == null
                ? "" : store.session().phone.trim();
        if (prof.isEmpty() && (bkPhone == null || bkPhone.getText().toString().trim().isEmpty())) return 3;
        return 0;
    }

    /** The bar follows the form instead of waiting to refuse the press. */
    void paintBookBar() {
        if (bkBarBtn == null || !"book".equals(screen) || staffUi()) return;
        int st = bkBarState();
        bkBarBtn.setText(st == 1 ? T("signin_to_confirm")
                : st == 2 ? T("bar_need_pickup")
                : st == 3 ? T("bar_need_phone") : T("confirm_booking"));
        // 192-AR-30: this is the only action on the screen, so it is the gold primary in every
        // state. The sand "waiting" fill read as a disabled button; a press now says what is
        // missing (the field error and the scroll to it) instead of refusing silently.
        bkBarBtn.setEnabled(true);
        GradientDrawable barBg = new GradientDrawable();
        barBg.setCornerRadius(dp(18));
        barBg.setColor(CORAL);
        bkBarBtn.setBackground(barBg);
        bkBarBtn.setTextColor(NAVY);
        bkBarBtn.setTextSize(16);
        bkBarBtn.setAllCaps(false);
        bkBarBtn.setTypeface(bkBarBtn.getTypeface(), android.graphics.Typeface.BOLD);
        bkBarBtn.setMinHeight(dp(54));
    }

    /** Shows the refusal under the field and brings that field into view. */
    void showFieldError(TextView err, View field) {
        if (err != null) {
            err.setVisibility(View.VISIBLE);
            err.setAlpha(0f);
            err.animate().alpha(1f).setDuration(150).start();
        }
        scrollFieldIntoView(field);
    }

    void scrollFieldIntoView(View v) {
        if (v == null || svRef == null) return;
        try {
            final int[] a = new int[2], b = new int[2];
            v.getLocationInWindow(a);
            svRef.getLocationInWindow(b);
            int y = svRef.getScrollY() + (a[1] - b[1]) - dp(28);
            svRef.smoothScrollTo(0, Math.max(0, y));
        } catch (Throwable ignore) { }
    }


    /** The same toast in another colour, for a state that is neither success nor failure. */
    void toastColor(String m, int bg) {
        try {
            final android.view.ViewGroup root = (android.view.ViewGroup) getWindow().getDecorView();
            final TextView v = tv(m, 13, Color.WHITE, true);
            v.setBackground(round(bg, 18));
            v.setPadding(dp(18), dp(11), dp(18), dp(11));
            v.setGravity(Gravity.CENTER);
            v.setElevation(dp(6));
            android.widget.FrameLayout.LayoutParams p =
                    new android.widget.FrameLayout.LayoutParams(-2, -2);
            p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            // The booking form's confirm bar is 88dp tall and pinned over the bottom of the
            // window: a toast at 104dp lands on top of it. Lift it clear of the bar.
            int lift = ("book".equals(screen) && !staffUi() && bkBarBtn != null) ? dp(88) + navInset + dp(16) : dp(104);
            p.bottomMargin = lift;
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



    /** True while the admin has narrowed the booking list in any way. */
    boolean bookingFilterActive() {
        return !bookingPayFilter.isEmpty() || !bookingDateFilter.isEmpty()
                || (bookingSearch != null && !bookingSearch.trim().isEmpty());
    }

    /** A filtered list must start with its results, not with an unfiltered summary above them. */
    void updateGuestsVisibility() {
        if (guestsCardView != null) guestsCardView.setVisibility(bookingFilterActive() ? View.GONE : View.VISIBLE);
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


    /**
     * The free-cancellation window, in hours, from the one place the office sets it
     * (settings/config cancelHours). The same number the server rule enforces, so the promise on
     * screen and the write it allows can never disagree. 24 is only the fallback.
     */
    int cancelHours() {
        return store != null && store.cloud != null ? store.cloud.cancelHours() : Store.CANCEL_WINDOW_HOURS;
    }


    /**
     * The hours phrase the cancellation line prints. Arabic needs its own form of the noun for 1,
     * 2, 3-10 and 11 and up, so the phrase is built here and every sentence keeps one placeholder.
     */
    /**
     * How many seats are left for children, in the plural each language needs: English and Italian
     * split one from the rest, Russian one / two-to-four / five and up, Arabic one / two /
     * three-to-ten / eleven and up. Zero is its own sentence: a sold-out trip is a fact, not a limit.
     */
    String kidsMaxText(int n) {
        if (n <= 0) return T("kids_none");
        if (li == 1) {
            int t = n % 10, h = n % 100;
            if (t == 1 && h != 11) return T("kids_max_1");
            if (t >= 2 && t <= 4 && !(h >= 12 && h <= 14))
                return String.format(java.util.Locale.US, T("kids_max_2"), n);
            return String.format(java.util.Locale.US, T("kids_max_5"), n);
        }
        if (li == 3) {
            if (n == 1) return T("kids_max_1");
            if (n == 2) return T("kids_max_2");
            if (n <= 10) return String.format(java.util.Locale.US, T("kids_max_3"), n);
            return String.format(java.util.Locale.US, T("kids_max_11"), n);
        }
        if (n == 1) return T("kids_max_1");
        return String.format(java.util.Locale.US, T("kids_max_2"), n);
    }


    String cancelHoursText(int hours) {
        if (li != 3) return String.valueOf(hours);
        if (hours == 1) return "\u0633\u0627\u0639\u0629 \u0648\u0627\u062d\u062f\u0629";
        if (hours == 2) return "\u0633\u0627\u0639\u062a\u064a\u0646";
        if (hours >= 3 && hours <= 10) return hours + " \u0633\u0627\u0639\u0627\u062a";
        return hours + " \u0633\u0627\u0639\u0629";
    }


    boolean staffUi() { return "admin".equals(uiRole()) || "company".equals(uiRole()); }


    boolean roleReady() { return store.roleKnown(); }


    /**
     * 144-A17-03: a departure whose time has already passed is not bookable, however today's date is.
     * A trip on the 16th at 08:30 was still offered at 16:07 on the 16th, and a booking was allowed.
     */
    boolean pastSlot(String start) {
        if (start == null) return false;
        String s = start.trim();
        if (s.length() < 16) return false;   // a day with no time is bookable until it ends
        try {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US);
            f.setLenient(false);
            java.util.Date d = f.parse(s.substring(0, 16));
            return d != null && d.getTime() <= System.currentTimeMillis();
        } catch (Exception e) { return false; }
    }


    /** First departure that has not gone yet and has a free seat, or "" when the trip has none. */
    String firstOpenStart(String tripId) {
        for (Store.Departure d : store.departures(tripId))
            if (d.seatsLeft > 0 && !pastSlot(d.start)) return d.start;
        return "";
    }

    /** True when a trip actually carries a review. No star, average or "top rated" appears before it. */
    boolean hasRatings() {
        for (Store.Trip t : store.trips()) if (store.avgRating(t.id) > 0) return true;
        return false;
    }

    /**
     * True when the trip still has a departure a tourist can book: today or later, with a free seat.
     * Every screen that offers booking asks this, so no screen can offer a trip that cannot be booked.
     */
    boolean hasBookableDeparture(String tripId) {
        String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
        for (Store.Departure d : store.departures(tripId)) {
            if (d.seatsLeft <= 0 || d.start == null || d.start.length() < 10) continue;
            if (d.start.substring(0, 10).compareTo(today) >= 0) return true;
        }
        return false;
    }



    /** Dark status-bar icons on the light background. Needs the decor view, so call it after setContentView. */
    void lightSystemBars() {
        try {
            // 193-SU-05: the navigation bar is the same sand as the page on every screen. The
            // onboarding screen was leaving it white, so the app looked like two surfaces.
            getWindow().setNavigationBarColor(SAND);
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
    void applySafeArea(View root) {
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
                // A screen with a pinned bottom bar keeps the bar's own background running to the
                // very edge of the screen: the bar takes the navigation inset as its own padding, so
                // the cream strip under it disappears. Every other screen pads the root as before.
                boolean pinned = ("book".equals(screen) && !staffUi()) || "publish".equals(screen);
                v.setPadding(0, top, 0, pinned ? 0 : bottom);
                if (navInset != bottom) {
                    navInset = bottom;
                    v.post(new Runnable() { public void run() { render(); } });
                }
                return insets;
            }
        });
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
        else if (k == 3) {
            // A phone field with a padlock on it reads as "secret", which it is not.
            ic = new View(this) {
                protected void onDraw(android.graphics.Canvas cv) {
                    android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    p.setColor(NAVY);
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(getWidth() * 0.11f);
                    p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                    float w = getWidth(), h = getHeight();
                    cv.drawArc(new android.graphics.RectF(w * 0.16f, h * 0.16f, w * 0.84f, h * 0.84f), 200, 140, false, p);
                    p.setStyle(android.graphics.Paint.Style.FILL);
                    cv.drawCircle(w * 0.26f, h * 0.72f, w * 0.09f, p);
                    cv.drawCircle(w * 0.74f, h * 0.72f, w * 0.09f, p);
                }
            };
        }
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
        // 192-AR-13: the text starts right after the icon at the reading edge, instead of being
        // pushed to the far side of the field while the icon sits on the other one.
        // 198: an explicit gravity, never START. With FIRST_STRONG set, START resolved against the
        // value's own direction, so a Latin password sat at the left edge and left 182dp of dead
        // space before the padlock. Every field now reads from the icon side, email and password alike.
        e.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        e.setTextDirection(android.view.View.TEXT_DIRECTION_FIRST_STRONG);
        r.addView(c, new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        // 198: 8dp keeps the value off the trailing control when the line is long.
        if (trailing != null) elp.setMarginEnd(dp(8));
        r.addView(e, elp);
        if (trailing != null) r.addView(trailing, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (rtl()) mirrorRow(r);
        return r;
    }



    LinearLayout fieldCard(int kind, EditText e) { return fieldCard(kind, e, null); }



    LinearLayout fieldCard(int kind, EditText e, View trailing) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        // A14-04: one radius for every field, here and on the booking form.
        c.setBackground(glass(Color.WHITE, dp(16), 0xFFEDE6D6));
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



    /** A14-06: every text link in the app is one thing: 15sp, bold, gold, underlined. */
    TextView textLink(String s) {
        TextView t = tv(s, 15, 0xFF8A6A1F, true);
        t.setPaintFlags(t.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        t.setPadding(dp(8), dp(10), dp(8), dp(10));
        return t;
    }


    TextView linkText(String s, int color) {
        TextView t = tv(s, 15, color, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(10), dp(8), dp(10));
        return t;
    }



    String L4(String en, String ru, String it, String ar) { return new String[]{en, ru, it, ar}[li]; }



    void buildForgot(LinearLayout s) {
        final EditText email = glassField(T("email"), false, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        TextView info = tv(L4("Enter your email and we will send you a link to choose a new password.",
                "\u0412\u0432\u0435\u0434\u0438\u0442\u0435 email, \u0438 \u043c\u044b \u043e\u0442\u043f\u0440\u0430\u0432\u0438\u043c \u0441\u0441\u044b\u043b\u043a\u0443 \u0434\u043b\u044f \u043d\u043e\u0432\u043e\u0433\u043e \u043f\u0430\u0440\u043e\u043b\u044f.",
                "Inserisci la tua email e ti invieremo un link per scegliere una nuova password.",
                "\u0627\u0643\u062a\u0628 \u0628\u0631\u064a\u062f\u0643 \u0627\u0644\u0625\u0644\u0643\u062a\u0631\u0648\u0646\u064a \u0648\u0633\u0646\u0631\u0633\u0644 \u0644\u0643 \u0631\u0627\u0628\u0637\u0627\u064b \u0644\u0627\u062e\u062a\u064a\u0627\u0631 \u0643\u0644\u0645\u0629 \u0645\u0631\u0648\u0631 \u062c\u062f\u064a\u062f\u0629."), 15, MUTED, false);
        info.setGravity(Gravity.CENTER);
        s.addView(info, lp(4));
        s.addView(fieldCard(1, email), lp(18));
        final TextView emailErr = tv(L4("Enter your email.", "\u0412\u0432\u0435\u0434\u0438\u0442\u0435 email.", "Inserisci la tua email.", "\u0627\u0643\u062a\u0628 \u0627\u0644\u0625\u064a\u0645\u064a\u0644"), 12, RED, false);
        emailErr.setVisibility(View.GONE);
        s.addView(emailErr, lp(4));
        final Button go = btn(L4("Send reset link", "\u041e\u0442\u043f\u0440\u0430\u0432\u0438\u0442\u044c \u0441\u0441\u044b\u043b\u043a\u0443", "Invia il link", "\u0625\u0631\u0633\u0627\u0644 \u0627\u0644\u0631\u0627\u0628\u0637"), CORAL);
        go.setOnClickListener(v -> {
            String ep = emailProblem(textOf(email));
            if (!ep.isEmpty()) {
                emailErr.setText(T(ep));
                emailErr.setVisibility(View.VISIBLE);
                email.requestFocus();
                return;
            }
            emailErr.setVisibility(View.GONE);
            if (store.cloud != null) store.cloud.resetPassword(textOf(email), new CloudStore.Done<Void>() {
                public void ok(Void x) { toast(T("reset_sent")); authMode = "signin"; render(); }
                public void fail(Exception e) { authFailed(textOf(email), e); }
            });
        });
        s.addView(go, lp(18));
        TextView back = linkText((rtl() ? "\u2192  " : "\u2190  ") + T("auth_signin"), NAVY);
        back.setOnClickListener(v -> { authMode = "signin"; render(); });
        s.addView(back, lp(10));
    }



    void buildWelcome(LinearLayout s) {
        // A1-01: a tourist who reads Russian or Italian can pick the language before signing up.
        s.addView(tv(L4("Language", "\u042f\u0437\u044b\u043a", "Lingua", "\u0627\u0644\u0644\u063a\u0629"), 13, MUTED, true), lp(0));
        LinearLayout lr = new LinearLayout(this);
        for (int i = 0; i < LN.length; i++) {
            final int idx = i;
            TextView c = tv(LNAME[i], 13, idx == li ? NAVY : 0xFF4A5560, idx == li);
            c.setGravity(Gravity.CENTER);
            GradientDrawable cg = new GradientDrawable();
            cg.setColor(idx == li ? 0xFFC8A24A : Color.WHITE);
            cg.setCornerRadius(dp(18));
            // A1-02: the chosen language is marked by its edge, not only by its colour.
            cg.setStroke(dp(idx == li ? 2 : 1), idx == li ? 0xFF8A6A1F : 0xFFEDE6D6);
            c.setBackground(cg);
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                li = idx;
                sp.edit().putString("lang", LN[idx]).apply();
                render();
            } });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, dp(44), 1f);
            if (i > 0) { if (rtl()) cp.rightMargin = dp(8); else cp.leftMargin = dp(8); }
            lr.addView(c, cp);
        }
        s.addView(lr, lp(8));
        s.addView(new View(this), new LinearLayout.LayoutParams(-1, dp(12)));
        // A1-04: one primary press at 56dp, one secondary press at 56dp behind a 1dp edge.
        Button up = btn(T("auth_signup"), CORAL);
        up.setOnClickListener(v -> { authMode = "signup"; render(); });
        s.addView(up, new LinearLayout.LayoutParams(-1, dp(56)));
        Button g = btn(T("auth_google"), 0xFFFFFFFF);
        g.setTextColor(NAVY);
        // A1-04: the Google press is secondary: white, 1dp #EDE6D6 edge, 56dp. The official 18dp
        // G mark is a follow-up item; the button ships with its text until the vector arrives.
        g.setBackground(glass(0xFFFFFFFF, dp(16), 0xFFEDE6D6));
        g.setOnClickListener(v -> startGoogle());
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, dp(56));
        glp.topMargin = dp(12);
        s.addView(g, glp);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        TextView a = tv(T("auth_have") + " ", 13, 0xFF4A5560, false);
        TextView c = tv(T("auth_signin"), 13, 0xFF8A6A1F, true);
        c.setPaintFlags(c.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        row.addView(a); row.addView(c);
        if (rtl()) mirrorRow(row);
        row.setPadding(0, dp(4), 0, dp(0));
        c.setOnClickListener(v -> { authMode = "signin"; render(); });
        s.addView(row, lp(6));
        // A1-01: Continue as guest is a real outline press, not a floating line of text.
        TextView guest = tv(T("auth_guest"), 15, NAVY, true);
        guest.setGravity(Gravity.CENTER);
        GradientDrawable gg = new GradientDrawable();
        gg.setColor(Color.WHITE);
        gg.setCornerRadius(dp(16));
        gg.setStroke(dp(1), 0xFFEDE6D6);
        guest.setBackground(gg);
        guest.setPadding(dp(24), 0, dp(24), 0);
        guest.setOnClickListener(v -> enterGuest());
        LinearLayout.LayoutParams guestLp = new LinearLayout.LayoutParams(-1, dp(48));
        guestLp.topMargin = dp(12);
        s.addView(guest, guestLp);
    }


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
                        public void ok(Store.User u) { busy = false; if (u == null) { toast(T("google_err") + "0"); return; } if (u.phone == null || u.phone.trim().isEmpty()) { authMode = "phone"; screen = "login"; render(); return; } afterAuth(); }
                        public void fail(Exception e) { busy = false; authFailed(null, e); }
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
    void promptSignIn() {
        // logout() empties the trip cache, so the gate's context line is read first: it used to
        // render with a null trip and lose the trip name and the price.
        Store.Trip ctx = store.trip(curTrip);
        bkCtxTitle = ctx == null ? "" : ctx.title(li).trim();
        bkCtxUsd = ctx == null ? 0 : ctx.usdPrice();
        store.logout(); authMode = "signin"; screen = "login"; render();
    }



    View guestLine() {
        // X-09/X-10: one inline guest block, and the whole 44dp row is the target, not the two words.
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL | (rtl() ? Gravity.RIGHT : Gravity.LEFT));
        r.setMinimumHeight(dp(44));
        TextView a = tv(T("guest_browsing") + "  \u00b7  ", 13, 0xFF4A5560, false);
        TextView l = tv(T("auth_signin"), 15, 0xFF8A6A1F, true);
        l.setPaintFlags(l.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        r.addView(a); r.addView(l);
        if (rtl()) mirrorRow(r);
        r.setOnClickListener(v -> promptSignIn());
        r.setClickable(true);
        r.setFocusable(true);
        return r;
    }


    View guestCard() {
        // A15-01: no card - a centred block with the ticket disc, a title, one line and two actions.
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setMinimumHeight(Math.max(dp(240), getResources().getDisplayMetrics().heightPixels - dp(300)));
        LinearLayout circle = new LinearLayout(this);
        circle.setGravity(Gravity.CENTER);
        circle.setBackground(round(0xFFF3EEE1, 48));
        circle.addView(vicon(R.drawable.ic_ticket, 0xFF8A6A1F, 40), new LinearLayout.LayoutParams(dp(40), dp(40)));
        c.addView(circle, new LinearLayout.LayoutParams(dp(96), dp(96)));
        TextView ttl = tv(L4("No bookings yet", "\u0411\u0440\u043e\u043d\u0435\u0439 \u043f\u043e\u043a\u0430 \u043d\u0435\u0442", "Nessuna prenotazione", "\u0645\u0641\u064a\u0634 \u062d\u062c\u0648\u0632\u0627\u062a \u0644\u0633\u0647"), 20, NAVY, true);
        ttl.setGravity(Gravity.CENTER);
        c.addView(ttl, lp(24));
        TextView sub = tv(L4("Sign in to see your bookings.", "\u0412\u043e\u0439\u0434\u0438\u0442\u0435, \u0447\u0442\u043e\u0431\u044b \u0443\u0432\u0438\u0434\u0435\u0442\u044c \u0431\u0440\u043e\u043d\u0438.", "Accedi per vedere le prenotazioni.", "\u0633\u062c\u0651\u0644 \u062f\u062e\u0648\u0644\u0643 \u0639\u0634\u0627\u0646 \u062a\u0634\u0648\u0641 \u062d\u062c\u0648\u0632\u0627\u062a\u0643."), 15, 0xFF4A5560, false);
        sub.setGravity(Gravity.CENTER);
        c.addView(sub, lp(8));
        TextView b = tv(T("auth_signin"), 15, NAVY, true);
        b.setGravity(Gravity.CENTER);
        GradientDrawable og = new GradientDrawable();
        og.setColor(Color.WHITE);
        og.setCornerRadius(dp(16));
        og.setStroke(dp(1), 0xFFEDE6D6);
        b.setBackground(og);
        b.setOnClickListener(v -> promptSignIn());
        c.addView(b, new LinearLayout.LayoutParams(dp(200), dp(48)));
        TextView keep = tv(L4("Keep browsing", "\u041f\u0440\u043e\u0434\u043e\u043b\u0436\u0438\u0442\u044c \u043f\u043e\u0438\u0441\u043a", "Continua a cercare", "\u0643\u0645\u0651\u0644 \u062a\u0635\u0641\u0651\u062d"), 15, NAVY, true);
        keep.setGravity(Gravity.CENTER);
        keep.setOnClickListener(v -> { tab = 0; render(); });
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-2, dp(44));
        kl.topMargin = dp(12);
        c.addView(keep, kl);
        return c;
    }


    /**
     * The confirm-your-email card: the same frosted card the rest of the app uses, with the
     * address the link went to and one clear action. Built as a view so a preview can render it.
     */
    View verifyScreen(String email) {
        return verifyScreen(email, null, null);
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
        TextView t = tv(T("tour_replay"), 15, TEAL, true);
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



    TextView label(String s) {
        TextView t = tv(s, 13, INK, true);
        t.setPadding(dp(4), 0, dp(4), 0);
        if (rtl()) { t.setGravity(Gravity.START); t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY); }
        return t;
    }


    /**
     * One line, never two: the box keeps the height it was given whatever the language or the
     * phone's font scale says, and the text shrinks inside it down to 85% before it is cut. A
     * button that wrapped to a second line used to push down everything under it.
     */
    void fitOne(TextView t, int size) {
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (android.os.Build.VERSION.SDK_INT >= 26)
            t.setAutoSizeTextTypeUniformWithConfiguration(Math.max(1, Math.round(size * 0.85f)), size, 1,
                    android.util.TypedValue.COMPLEX_UNIT_SP);
    }

    /**
     * Two lines reserved from the start: a label or a card title that grows to two lines in another
     * language must already own those two lines in this one, or every row under it moves.
     */
    void twoLines(TextView t) {
        t.setMaxLines(2);
        t.setMinLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }

    /** DS-14.3: the text that opens the row. Explicit, because a bare TextView falls back to the left. */
    TextView atStart(TextView t) {
        t.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        return t;
    }


    /** DS-14.3: the value that closes the row. */
    TextView atEnd(TextView t) {
        t.setGravity((rtl() ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL);
        t.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
        return t;
    }



    /** A form section heading: 14sp navy bold, with room above it from the caller. */
    TextView sectionHead(String text) {
        TextView t = tv(text, 15, NAVY, true);
        t.setPadding(0, 0, 0, dp(10));
        return t;
    }

    /** The label above a field: 14sp, semibold, navy, 8dp off the box. */
    TextView fieldLabel(String text) {
        TextView t = tv(text, 15, NAVY, true);
        t.setPadding(0, 0, 0, dp(8));
        return t;
    }

    /** A label that must never wrap: three side-by-side fields align only if their labels do. */
    TextView singleLineLabel(String text) {
        TextView t = tv(text, 13, NAVY, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(0, 0, 0, dp(6));
        return t;
    }

    EditText field(String hint, boolean password) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(0xFF8A94A0);
        e.setTextColor(INK);
        e.setTextSize(14);
        e.setSingleLine(true);
        // 192-AR-12: one field height everywhere - login, pickup and search used to be 46, 77 and 54.
        e.setMinHeight(dp(54));
        if (password) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(18));
        g.setStroke(dp(1), 0xFFEDE6D6);
        e.setBackground(g);
        e.setPadding(dp(16), dp(14), dp(16), dp(14));
        // 197-AR-13: the paragraph direction was never the bug - the gravity was. The box is laid out
        // right to left while its value is Latin, so a LEFT gravity pinned the value to the far edge
        // and left 70dp of dead space before the icon. Every field in the app is built here.
        e.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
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


    /** Explore tab: a 2 column grid of categories; a tap opens that category's trips as a list. */
    void exploreScreen(LinearLayout b) {
        Store.User u = store.session();
        tabWordmark(b);
        if (!exploreCat.isEmpty()) {
            // A8-02: the header lines up with the content below it: 16dp in, 20sp title.
            TextView back = tv((rtl() ? "\u2192  " : "\u2190  ") + T(Store.catKey(exploreCat)), 20, NAVY, true);
            back.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
            back.setMinHeight(dp(44));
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
        // A7-03: the screen says what it is before the search row.
        TextView exTitle = tv(L4("Explore", "\u041e\u0431\u0437\u043e\u0440", "Esplora", "\u0627\u0633\u062a\u0643\u0634\u0641"), 24, NAVY, true);
        exTitle.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        b.addView(exTitle, lp(16));
        homeSearchRow(b);
        // A7-03: the grid needs a name and a count above it.
        Store.User eu = store.session();
        int visible = 0;
        for (Store.Trip t : store.trips()) if (tripVisible(t, eu)) visible++;
        LinearLayout catHead = new LinearLayout(this);
        catHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView chT = tv(L4("Categories", "\u041a\u0430\u0442\u0435\u0433\u043e\u0440\u0438\u0438", "Categorie", "\u0627\u0644\u0623\u0642\u0633\u0627\u0645"), 20, NAVY, true);
        chT.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
        catHead.addView(chT, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView chC = tv(LocalizedLabels.tripCount(visible, li), 13, 0xFF4A5560, false);
        catHead.addView(chC);
        if (rtl()) mirrorRow(catHead);
        final boolean searching = !homeQuery.trim().isEmpty();
        if (!searching) {
            b.addView(catHead, lp(16));
            catGrid(b, false);
            guideCard(b);
        }
        // A7-01: the screen used to end in ~600dp of empty cream after the guide card.
        b.addView(tv(L4("All trips", "\u0412\u0441\u0435 \u043f\u043e\u0435\u0437\u0434\u043a\u0438", "Tutte le gite", "\u0643\u0644 \u0627\u0644\u0631\u062d\u0644\u0627\u062a"), 20, NAVY, true),
                lp(searching ? 16 : 24));
        exploreListBox = new LinearLayout(this);
        exploreListBox.setOrientation(LinearLayout.VERTICAL);
        b.addView(exploreListBox);
        fillExploreList(exploreListBox);
    }

    /** The Explore list: every visible trip, narrowed by the search box that sits above it. */
    void fillExploreList(LinearLayout box) {
        box.removeAllViews();
        Store.User u = store.session();
        int shown = 0;
        final String q = homeQuery.trim().toLowerCase(java.util.Locale.US);
        for (Store.Trip t : store.trips()) {
            if (!tripVisible(t, u)) continue;
            // The same match the home list uses: the title in this language, or in English.
            if (!q.isEmpty() && !t.title(li).toLowerCase(java.util.Locale.US).contains(q)
                    && !t.title(0).toLowerCase(java.util.Locale.US).contains(q)) continue;
            box.addView(tripCardH(t), lp(12));
            shown++;
        }
        if (shown == 0) box.addView(emptyState(R.drawable.ic_search_off, T("no_match"),
                L4("No trip matches that search.", "\u041d\u0438 \u043e\u0434\u043d\u0430 \u043f\u043e\u0435\u0437\u0434\u043a\u0430 \u043d\u0435 \u043f\u043e\u0434\u0445\u043e\u0434\u0438\u0442.",
                        "Nessuna gita corrisponde.", "\u0645\u0641\u064a\u0634 \u0631\u062d\u0644\u0629 \u0628\u0627\u0644\u0628\u062d\u062b \u062f\u0647."), null, null), lp(6));
    }



    void catGrid(LinearLayout b, final boolean fromHome) {
        Store.User u = store.session();
        java.util.List<String> cats = new java.util.ArrayList<String>();
        // A category with nothing in it is not a destination: it is left out until it has a trip.
        for (String c : Store.CATS) {
            if (c.equals("offers")) continue;
            for (Store.Trip t : store.trips()) if (tripVisible(t, u) && Store.catOf(t).equals(c)) { cats.add(c); break; }
        }
        for (int k = 0; k < cats.size(); k += 2) {
            LinearLayout r2 = new LinearLayout(this);
            for (int m = 0; m < 2; m++) {
                // 192-AR-23: the card is a fixed 162dp tall on Explore: 14 padding + a 44dp icon +
                // 10 + a 60dp title box (two 17sp lines) + a 22dp counter + 12 padding. A fixed 132dp
                // cut the title to a 2.3dp strip at font scale 1.3.
                LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, fromHome ? ViewGroup.LayoutParams.WRAP_CONTENT : dp(162), 1f);
                if (m == 1) { if (rtl()) l2.rightMargin = dp(12); else l2.leftMargin = dp(12); }
                if (k + m >= cats.size()) { r2.addView(new View(this), l2); continue; }
                final String cat = cats.get(k + m);
                int cnt = 0;
                for (Store.Trip t : store.trips()) if (tripVisible(t, u) && Store.catOf(t).equals(cat)) cnt++;
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                // A7-01: one axis - the icon, the name and the count all start on the same edge.
                cell.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
                // One fixed card size on Explore: 158x124, so two of them plus the 12dp gap fill 328.
                cell.setPadding(dp(16), dp(14), dp(16), dp(12));
                cell.setBackground(glassBg(20));
                cell.setElevation(dp(1));

                ImageView ic = vicon(catIcon(cat), NAVY, 20);
                ic.setPadding(dp(10), dp(10), dp(10), dp(10));
                GradientDrawable ibg = new GradientDrawable();
                ibg.setColor(0xFFF3EEE1);
                ibg.setCornerRadius(dp(12));
                ibg.setStroke(dp(1), 0xFFEDE6D6);
                ic.setBackground(ibg);
                cell.addView(ic, new LinearLayout.LayoutParams(dp(44), dp(44)));
                TextView nm = tv(T(Store.catKey(cat)), 17, INK, true);
                nm.setGravity((rtl() ? Gravity.RIGHT : Gravity.LEFT) | Gravity.TOP);
                nm.setMaxLines(2);
                nm.setIncludeFontPadding(true);
                nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
                cell.addView(nm, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)));
                TextView ct = tv(LocalizedLabels.tripCount(cnt, li), 13, MUTED, false);
                ct.setGravity(rtl() ? Gravity.RIGHT : Gravity.LEFT);
                ct.setSingleLine(true);
                cell.addView(ct, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(22)));
                cell.setOnClickListener(v -> { exploreCat = cat; if (fromHome) tab = 1; render(); });
                r2.addView(cell, l2);
            }
            if (rtl()) mirrorRow(r2);
            b.addView(r2, lp(fromHome ? 8 : 12));
        }
    }



    /**
     * A trip's name in the language being read. A booking keeps the name it was made with, which is
     * whatever language that guest's phone was in, so the admin screens used to show English inside
     * an Arabic screen. The trip itself carries all four names; the snapshot is only the last resort.
     */
    String tripName(Store.Booking k) {
        if (k == null) return "";
        Store.Trip t = store == null ? null : store.trip(k.tripId);
        String n = t == null ? "" : t.title(li);
        return n == null || n.isEmpty() ? k.title : n;
    }



    String[] navKeys(Store.User u) {
        if ("admin".equals(u.role)) return new String[]{"nav_home", "nav_manage", "nav_bookings_admin", "nav_profile"};
        if ("company".equals(u.role)) return new String[]{"nav_home", "nav_manage", "nav_bookings_admin", "nav_profile"};
        return new String[]{"nav_home", "nav_explore", "nav_bookings", "nav_account"};
    }



    int[] navRes(Store.User u) {
        if ("admin".equals(u.role)) return new int[]{R.drawable.ic_home, R.drawable.ic_grid,
                R.drawable.ic_ticket, R.drawable.ic_person};
        if ("company".equals(u.role)) return new int[]{R.drawable.ic_home, R.drawable.ic_grid,
                R.drawable.ic_ticket, R.drawable.ic_person};
        return new int[]{R.drawable.ic_home, R.drawable.ic_globe,
                R.drawable.ic_ticket, R.drawable.ic_person};
    }



    /** Small filled pill button for the manage-row actions. */
    TextView actionPill(String s, int color) {
        TextView v = tv(s, 12, Color.WHITE, true);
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
}
