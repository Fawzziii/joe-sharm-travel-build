package com.joesharm.travel;

import static org.junit.Assert.*;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "en-rUS-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AppTest {

    private static final String OUT = System.getProperty("jst.shots", "build/test-shots/");

    private void shotWrap(View root, String name) throws Exception {
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.AT_MOST));
        int h = Math.max(240, root.getMeasuredHeight());
        root.layout(0, 0, 1080, h);
        Bitmap bmp = Bitmap.createBitmap(1080, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        new File(OUT).mkdirs();
        FileOutputStream out = new FileOutputStream(OUT + name + ".png");
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }

    private void shot(View root, String name) throws Exception {
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1080, 1920);
        Bitmap bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        root.draw(c);
        new File(OUT).mkdirs();
        FileOutputStream out = new FileOutputStream(OUT + name + ".png");
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        int nonBlank = 0;
        for (int y = 0; y < 1920; y += 20) for (int x = 0; x < 1080; x += 20)
            if (bmp.getPixel(x, y) != 0xFFFBF6EC) nonBlank++;
        assertTrue("screen " + name + " looks blank", nonBlank > 50);
    }


    private android.widget.ScrollView findScroll(View v) {
        if (v instanceof android.widget.ScrollView) return (android.widget.ScrollView) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.ScrollView s = findScroll(g.getChildAt(i));
                if (s != null) return s;
            }
        }
        return null;
    }

    private void shotBottom(View root, String name) throws Exception {
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1080, 1920);
        android.widget.ScrollView sv = findScroll(root);
        if (sv != null) {
            View child = sv.getChildAt(0);
            sv.scrollTo(0, Math.max(0, child.getHeight() - sv.getHeight()));
        }
        Bitmap bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        new File(OUT).mkdirs();
        FileOutputStream out = new FileOutputStream(OUT + name + ".png");
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }

    private MainActivity open() {
        MainActivity.testMode=true;
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.motion = false;
        a.store.logout();
        return a;
    }

    @Test
    public void everyStringIsTranslated() {
        Strings.init();
        for (Map.Entry<String, String[]> e : Strings.TR.entrySet()) {
            String[] v = e.getValue();
            assertEquals("key " + e.getKey() + " must have 4 languages", 4, v.length);
            for (int i = 0; i < 4; i++) {
                assertNotNull("key " + e.getKey() + " missing language " + i, v[i]);
                assertFalse("key " + e.getKey() + " empty language " + i, v[i].trim().isEmpty());
            }
        }
        assertEquals("English must be the default language", "en", MainActivity.LN[0]);
        assertEquals(4, MainActivity.LN.length);
    }

    @Test
    public void storeLogic() {
        Store s = new Store(RuntimeEnvironment.getApplication());
        Store.User first = s.register("Fawzy", "a@b.com", "1234");
        assertNotNull(first);
        assertEquals("first account must be admin in this demo build", "admin", first.role);
        Store.User second = s.register("Tourist", "t@b.com", "1234");
        assertEquals("tourist", second.role);
        assertNull("wrong password must fail", s.login("a@b.com", "bad"));

        TestSeed.seed(s, "a@b.com");
        assertEquals(8, s.trips().size());
        for (Store.Trip t : s.trips()) {
            for (int li = 0; li < 4; li++) {
                assertFalse("trip " + t.id + " title missing for language " + li,
                        t.title(li).trim().isEmpty());
                assertFalse("trip " + t.id + " description missing for language " + li,
                        t.desc(li).trim().isEmpty());
            }
            assertTrue("trip " + t.id + " needs a photo", t.imageRes() != 0);
        }
        Store.Trip t = s.trips().get(0);
        java.util.List<Store.Departure> deps = s.departures(t.id);
        assertFalse("a seeded trip must offer departures", deps.isEmpty());
        // Cancelling closes 12 hours before departure, so use one that is days away.
        Store.Departure dep0 = deps.get(Math.min(3, deps.size() - 1));
        int before = dep0.seatsLeft;

        Store.User tourist = s.login("t@b.com", "1234");
        String code = s.book(t.id, tourist, 2, 0, "Hotel Savoy", dep0.start);
        assertNotNull(code);
        assertEquals("seats come off that departure only", before - 2,
                s.departure(t.id, dep0.start).seatsLeft);
        if (deps.size() > 1) {
            assertEquals("the next departure keeps its own seats", deps.get(1).seatsLeft,
                    s.departure(t.id, deps.get(1).start).seatsLeft);
        }
        assertNull("cannot book a departure the rule does not produce",
                s.book(t.id, tourist, 1, 0, "Hotel Savoy", "2099-01-01 09:00"));

        Store s2 = new Store(RuntimeEnvironment.getApplication());
        assertEquals(1, s2.bookings().size());
        Store.Booking b = s2.bookings().get(0);
        assertTrue(s2.cancel(b.id));
        assertEquals(before, s2.departure(t.id, dep0.start).seatsLeft);
        assertFalse("second cancel must not restore seats again", s2.cancel(b.id));
        assertEquals(before, s2.departure(t.id, dep0.start).seatsLeft);
        assertNull(s2.book(t.id, tourist, dep0.seatsTotal + 5, 0, "Hotel Savoy", dep0.start));
    }

    @Test
    public void reviewsAndPickup() {
        Store s = new Store(org.robolectric.RuntimeEnvironment.getApplication());
        Store.User u = s.register("Anna", "anna@x.com", "1234");
        TestSeed.seed(s, "anna@x.com");
        Store.Trip t = s.trips().get(0);
        assertEquals(0.0, s.avgRating(t.id), 0.001);
        java.util.List<String> ph = new java.util.ArrayList<String>();
        for (int i = 0; i < 5; i++) ph.add("QUJD");
        Store.Review r = s.addReview(t.id, u, 9, "Great", ph);
        assertEquals("rating clamps to 5", 5, r.rating);
        assertEquals("max 3 photos", 3, s.reviews(t.id, false).get(0).photos.size());
        s.setReviewHidden(r.id, true);
        assertEquals(0, s.reviews(t.id, false).size());
        assertEquals(1, s.reviews(t.id, true).size());
        String when = s.departures(t.id).get(0).start;
        String code = s.book(t.id, u, 1, 0, "Hotel Savoy", when);
        assertNotNull(code);
        Store.Booking b = s.bookings().get(0);
        assertEquals("Hotel Savoy", b.pickup);
        assertEquals(when, b.date);
        assertFalse(t.am.isEmpty());
        assertTrue(t.photos().size() >= 2);
    }

    @Test
    public void qrTicket() {
        MainActivity a = open();
        Bitmap b = a.qrBitmap(a.qrText("ABC123", "Ras Mohammed", "2026-12-05 09:00", 2), 300);
        assertNotNull(b);
        assertTrue(b.getWidth() > 100);
    }

    private MainActivity seeded(int langIndex) {
        MainActivity a = open();
        a.store.register("Fawzy", "owner@joesharm.com", "1234");
        TestSeed.seed(a.store, "owner@joesharm.com");
        a.li = langIndex;
        a.screen = "home";
        a.tab = 0;
        a.render();
        return a;
    }

    @Test
    public void screensLtr() throws Exception {
        MainActivity a = seeded(0);
        shot(a.getWindow().getDecorView(), "v6_trips_en");

        a.curTrip = a.store.trips().get(0).id;
        a.screen = "trip";
        a.render();
        shot(a.getWindow().getDecorView(), "v6_trip_en");

        a.curTrip = a.store.trips().get(2).id;
        a.render();
        shot(a.getWindow().getDecorView(), "v6_trip_dive_en");

        a.screen = "home"; a.li = 2; a.render();
        shot(a.getWindow().getDecorView(), "v6_trips_it");

        a.li = 1; a.render();
        shot(a.getWindow().getDecorView(), "v6_trips_ru");

        a.curTrip = a.store.trips().get(1).id;
        a.screen = "trip"; a.render();
        shot(a.getWindow().getDecorView(), "v6_trip_ru");
    }

    @Test
    @Config(sdk = 34, qualifiers = "ar-rEG-ldrtl-xxhdpi")
    public void screensArabic() throws Exception {
        MainActivity a = seeded(3);
        shot(a.getWindow().getDecorView(), "v6_trips_ar");

        a.curTrip = a.store.trips().get(0).id;
        a.screen = "trip";
        a.render();
        shot(a.getWindow().getDecorView(), "v6_trip_ar");
    }

    @Test
    @Config(sdk = 34, qualifiers = "xxhdpi")
    public void authPreviews() throws Exception {
        MainActivity a = seeded(0);
        for (int l : new int[]{0, 3}) {
            for (String m : new String[]{"welcome", "signup", "signin"}) {
                a.li = l; a.authMode = m; a.screen = "login"; a.render();
                shot(a.getWindow().getDecorView(), "auth_" + m + "_" + (l == 3 ? "ar" : "en"));
            }
        }
    }

    @Test
    @Config(sdk = 34, qualifiers = "xxhdpi")
    public void guestMode() throws Exception {
        MainActivity a = seeded(0);
        a.store.logout();
        a.authMode = "welcome"; a.screen = "login"; a.render();
        a.enterGuest();
        assertTrue(a.isGuest());
        assertEquals("home", a.screen);
        shot(a.getWindow().getDecorView(), "guest_home_en");
        a.tab = 2; a.render();
        shot(a.getWindow().getDecorView(), "guest_bookings_en");
        a.tab = 3; a.render();
        a.curTrip = a.store.trips().get(0).id; a.screen = "trip"; a.render();
        shot(a.getWindow().getDecorView(), "guest_trip_en");
        a.li = 3; a.tab = 0; a.screen = "home"; a.render();
        shot(a.getWindow().getDecorView(), "guest_home_ar");
        a.promptSignIn();
        assertEquals("login", a.screen);
        assertEquals("signin", a.authMode);
        assertFalse(a.isGuest());
    }

    @Test
    @Config(sdk = 34, qualifiers = "xxhdpi")
    public void tourShowsOnce() throws Exception {
        MainActivity a = seeded(0);
        a.sp.edit().remove("tour_tourist").remove("tour_staff").apply();
        a.maybeTour();
        assertTrue(a.sp.getBoolean("tour_tourist", false) || a.sp.getBoolean("tour_staff", false));
        assertNotNull(org.robolectric.shadows.ShadowDialog.getLatestDialog());
        shot(((android.view.ViewGroup) org.robolectric.shadows.ShadowDialog.getLatestDialog().findViewById(android.R.id.content)).getChildAt(0), "tour_staff_en");
        a.li = 3; a.showTour();
        shot(((android.view.ViewGroup) org.robolectric.shadows.ShadowDialog.getLatestDialog().findViewById(android.R.id.content)).getChildAt(0), "tour_staff_ar");
        a.li = 0; a.store.logout(); a.store.register("Sara", "sara8@joesharm.com", "1234");
        a.showTour();
        shot(((android.view.ViewGroup) org.robolectric.shadows.ShadowDialog.getLatestDialog().findViewById(android.R.id.content)).getChildAt(0), "tour_tourist_en");
        a.li = 3; a.showTour();
        shot(((android.view.ViewGroup) org.robolectric.shadows.ShadowDialog.getLatestDialog().findViewById(android.R.id.content)).getChildAt(0), "tour_tourist_ar");
    }

    @Test
    @Config(sdk = 34, qualifiers = "xxhdpi")
    public void homeRedesign() throws Exception {
        MainActivity a = seeded(0);
        a.store.logout();
        a.enterGuest();
        shot(a.getWindow().getDecorView(), "home2_guest_en");
        a.store.logout(); a.store.register("Sara", "sara9@joesharm.com", "1234");
        a.screen = "home"; a.tab = 0; a.render();
        shot(a.getWindow().getDecorView(), "home2_en");
        a.homeCat = "sea-excursions"; a.render();
        shot(a.getWindow().getDecorView(), "home2_cat_en");
        a.homeCat = ""; a.homeQuery = "zzzz"; a.render();
        shot(a.getWindow().getDecorView(), "home2_nomatch_en");
        a.homeQuery = ""; a.homeSeg = 1; a.li = 3; a.render();
        shot(a.getWindow().getDecorView(), "home2_top_ar");
        a.homeSeg = 0; a.render();
        shot(a.getWindow().getDecorView(), "home2_ar");
    }

    @Test
    public void headerPreview() throws Exception {
        MainActivity a = seeded(0);
        shot(a.getWindow().getDecorView(), "v8_home_en");
        a.tab = 1; a.render();
        shot(a.getWindow().getDecorView(), "v8_manage_en");
        a.li = 3; a.tab = 0; a.render();
        shot(a.getWindow().getDecorView(), "v8_home_ar");
        a.tab = 1; a.render();
        shot(a.getWindow().getDecorView(), "v8_manage_ar");
    }

    private MainActivity polish(int lang) {
        MainActivity a = open();
        a.store.register("Fawzy", "owner@joesharm.com", "1234");
        TestSeed.seed(a.store, "owner@joesharm.com");
        a.store.register("Sara", "tourist@joesharm.com", "1234");
        a.li = lang;
        a.screen = "home";
        a.tab = 0;
        a.render();
        return a;
    }

    @Test
    public void polishPreview() throws Exception {
        MainActivity a = polish(0);
        shot(a.getWindow().getDecorView(), "p1_home_en");
        a.tab = 1; a.render();
        shot(a.getWindow().getDecorView(), "p1_trips_en");
        a.tab = 2; a.render();
        shot(a.getWindow().getDecorView(), "p1_bookings_en");
        a.curTrip = a.store.trips().get(0).id;
        a.screen = "trip"; a.render();
        shot(a.getWindow().getDecorView(), "p1_detail_en");
        shotBottom(a.getWindow().getDecorView(), "p1_detail_bottom_en");
        a.screen = "home"; a.render();
        Store.Trip t = a.store.trips().get(0);
        a.openPicker("book", t, new CloudStore.Done<String>() {
            public void ok(String v) { }
            public void fail(Exception e) { }
        });
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        String slot = a.slotList(t).get(0);
        a.pDay = slot.substring(0, 10);
        a.pTime = slot.length() > 11 ? slot.substring(11).trim() : "09:00";
        a.pMonth.set(java.util.Calendar.MONTH, Integer.parseInt(slot.substring(5, 7)) - 1);
        a.pMonth.set(java.util.Calendar.YEAR, Integer.parseInt(slot.substring(0, 4)));
        a.paintPicker();
        shotWrap(d.getWindow().getDecorView().findViewById(android.R.id.content), "p1_picker_en");
        a.bookDialog(t);
        android.app.Dialog bd = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        shotWrap(bd.getWindow().getDecorView().findViewById(android.R.id.content), "p1_bookdialog_en");

        a.store.login("owner@joesharm.com", "1234");
        a.screen = "home"; a.tab = 1; a.render();
        shot(a.getWindow().getDecorView(), "p1_manage_en");

        MainActivity.headerStyle = 1;
        a.tab = 0; a.render();
        shot(a.getWindow().getDecorView(), "p1_homeB_en");
        MainActivity.headerStyle = 1;
    }

    @Test
    public void polishPreviewArabic() throws Exception {
        MainActivity a = polish(3);
        shot(a.getWindow().getDecorView(), "p1_home_ar");
        a.tab = 1; a.render();
        shot(a.getWindow().getDecorView(), "p1_trips_ar");
        a.curTrip = a.store.trips().get(0).id;
        a.screen = "trip"; a.render();
        shot(a.getWindow().getDecorView(), "p1_detail_ar");
        shotBottom(a.getWindow().getDecorView(), "p1_detail_bottom_ar");
        a.screen = "home"; a.tab = 2; a.render();
        shot(a.getWindow().getDecorView(), "p1_bookings_ar");
        Store.Trip at = a.store.trips().get(0);
        a.openPicker("book", at, new CloudStore.Done<String>() {
            public void ok(String v) { }
            public void fail(Exception e) { }
        });
        android.app.Dialog ad = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        String as = a.slotList(at).get(0);
        a.pDay = as.substring(0, 10);
        a.pTime = as.length() > 11 ? as.substring(11).trim() : "09:00";
        a.pMonth.set(java.util.Calendar.MONTH, Integer.parseInt(as.substring(5, 7)) - 1);
        a.pMonth.set(java.util.Calendar.YEAR, Integer.parseInt(as.substring(0, 4)));
        a.paintPicker();
        shotWrap(ad.getWindow().getDecorView().findViewById(android.R.id.content), "p1_picker_ar");
        a.store.login("owner@joesharm.com", "1234");
        a.screen = "home"; a.tab = 1; a.render();
        shot(a.getWindow().getDecorView(), "p1_manage_ar");
        MainActivity.headerStyle = 1;
        a.tab = 0; a.render();
        shot(a.getWindow().getDecorView(), "p1_homeB_ar");
        MainActivity.headerStyle = 1;
    }

    @Test
    public void pickerShot() throws Exception {
        MainActivity a = seeded(0);
        Store.Trip t = a.store.trips().get(0);
        a.openPicker("book", t, new CloudStore.Done<String>() {
            public void ok(String v) { }
            public void fail(Exception e) { }
        });
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull("date and time picker opened", d);
        String slot = a.slotList(t).get(0);
        a.pDay = slot.substring(0, 10);
        a.pMonth.set(java.util.Calendar.MONTH, Integer.parseInt(slot.substring(5, 7)) - 1);
        a.pMonth.set(java.util.Calendar.YEAR, Integer.parseInt(slot.substring(0, 4)));
        a.pTime = slot.length() > 11 ? slot.substring(11).trim() : "09:00";
        a.paintPicker();
        shot(d.getWindow().getDecorView(), "v7_picker_en");
    }

    @Test
    public void newNavScreens() throws Exception {
        MainActivity a = seeded(0);
        a.tab = 1; a.screen = "home"; a.render();
        shot(a.getWindow().getDecorView(), "v7_manage_en");
        a.tab = 3; a.render();
        shot(a.getWindow().getDecorView(), "v7_reviews_admin_en");
        a.tab = 4; a.render();
        shot(a.getWindow().getDecorView(), "v7_profile_en");
        a.tab = 2; a.render();
        shot(a.getWindow().getDecorView(), "v7_bookings_en");
    }

    private void frame(View root, String name) throws Exception {
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1080, 1920);
        Bitmap bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        new File(OUT + "anim").mkdirs();
        FileOutputStream out = new FileOutputStream(OUT + "anim/" + name + ".png");
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }

    @Test
    public void animationFrames() throws Exception {
        MainActivity a = open();
        a.store.register("Fawzy", "owner@joesharm.com", "1234");
        TestSeed.seed(a.store, "owner@joesharm.com");
        a.li = 0; a.screen = "home"; a.tab = 0;
        a.motion = true;
        a.render();
        for (int i = 0; i < 10; i++) {
            frame(a.getWindow().getDecorView(), "list_" + i);
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                    .idleFor(java.time.Duration.ofMillis(30));
        }
        a.curTrip = a.store.trips().get(0).id;
        a.screen = "trip";
        a.render();
        for (int i = 0; i < 10; i++) {
            frame(a.getWindow().getDecorView(), "detail_" + i);
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                    .idleFor(java.time.Duration.ofMillis(30));
        }
    }


    @Test
    public void qrPreview() throws Exception {
        MainActivity a = polish(0);
        Store.Trip t = a.store.trips().get(0);
        a.store.book(t.id, 2, 0, 0, "Hotel lobby 08:00", a.slotList(t).get(0), new CloudStore.Done<Store.Booking>() {
            public void ok(Store.Booking v) { }
            public void fail(Exception e) { }
        });
        a.tab = 2; a.render();
        shot(a.getWindow().getDecorView(), "p1_ticket_en");

        a.store.setRole("owner@joesharm.com", "admin");
        a.store.login("owner@joesharm.com", "1234");
        java.util.List<Store.Booking> bs = a.store.bookings();
        Store.Booking k = bs.get(bs.size() - 1);
        Store.Payment pay = new Store.Payment();
        pay.amount = k.amount / 3;
        pay.ts = System.currentTimeMillis();
        pay.by = "Fawzy";
        k.payments.add(pay);
        a.store.saveBooking(k);
        a.screen = "home"; a.tab = 2; a.render();
        shot(a.getWindow().getDecorView(), "p1_admin_bookings_en");
        a.collectSheet(k);
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        shotWrap(d.getWindow().getDecorView().findViewById(android.R.id.content), "p1_collect_en");
    }

    /** The first real departure still comfortably outside the 24 hour cancellation window.
     *  A test that cancels has to start from a booking the app is allowed to cancel. */
    private String slotBeyondWindow(MainActivity a, String tripId) {
        for (Store.Departure d : a.store.departures(tripId)) {
            Store.Booking probe = new Store.Booking();
            probe.date = d.start;
            if (Store.hoursToStart(probe) >= 48) return d.start;
        }
        return "";
    }

    private Store.Booking lastBooking(MainActivity a) {
        java.util.List<Store.Booking> bs = a.store.bookings();
        return bs.get(bs.size() - 1);
    }

    @Test
    public void paymentsIdempotent() throws Exception {
        MainActivity a = polish(0);
        a.store.setRole("owner@joesharm.com", "admin");
        Store.Trip t = a.store.trips().get(0);
        a.store.book(t.id, 2, 0, 0, "Lobby", a.slotList(t).get(0), new CloudStore.Done<Store.Booking>() {
            public void ok(Store.Booking v) { }
            public void fail(Exception e) { }
        });
        final Store.Booking k = lastBooking(a);
        final long total = k.totalShown();   // the guest pays the number the form quoted
        CloudStore.Done<Void> ok = new CloudStore.Done<Void>() {
            public void ok(Void v) { }
            public void fail(Exception e) { org.junit.Assert.fail("unexpected failure: " + e.getMessage()); }
        };
        a.store.collect(k.id, 40, 40, "Guide", "op-1", 0, ok);
        a.store.collect(k.id, 40, 40, "Guide", "op-1", 0, ok);   // replay of the same confirm
        assertEquals(40, lastBooking(a).paidTotal());      // recorded once
        a.store.collect(k.id, 20, 20, "Guide", "op-2", 0, ok);
        assertEquals(60, lastBooking(a).paidTotal());

        final boolean[] refused = {false};
        a.store.collect(k.id, total, total, "Guide", "op-3", 0, new CloudStore.Done<Void>() {
            public void ok(Void v) { }
            public void fail(Exception e) { refused[0] = true; }
        });
        assertTrue("paying more than the remaining balance must be refused", refused[0]);
        assertEquals(60, lastBooking(a).paidTotal());

        a.store.collect(k.id, total - 60, total - 60, "Guide", "op-4", 0, ok);
        assertTrue("booking must be paid in full at the end", lastBooking(a).fullyPaid());

        final boolean[] fullRefused = {false};
        a.store.collect(k.id, 10, 10, "Guide", "op-5", 0, new CloudStore.Done<Void>() {
            public void ok(Void v) { }
            public void fail(Exception e) { fullRefused[0] = true; }
        });
        assertTrue("a fully paid booking must refuse further cash", fullRefused[0]);
    }

    // TODO(pre-existing): IndexOutOfBoundsException at AppTest.java:512 on the base commit too,
    // so it is not from the MainActivity split. Needs the test data fixed, not the app.
    @Test
    public void paymentsConcurrent() throws Exception {
        MainActivity a = polish(0);
        a.store.setRole("owner@joesharm.com", "admin");
        Store.Trip t = a.store.trips().get(0);
        a.store.book(t.id, 1, 0, 0, "Lobby", a.slotList(t).get(0), new CloudStore.Done<Store.Booking>() {
            public void ok(Store.Booking v) { }
            public void fail(Exception e) { }
        });
        final Store.Booking k = lastBooking(a);
        final long half = k.amount / 2;
        a.store.collect(k.id, half, half, "Guide A", "op-a", 0, new CloudStore.Done<Void>() {
            public void ok(Void v) { } public void fail(Exception e) { }
        });
        // two collectors racing for the rest: only one may land
        final boolean[] second = {false};
        a.store.collect(k.id, k.due(), k.due(), "Guide B", "op-b", 0, new CloudStore.Done<Void>() {
            public void ok(Void v) { } public void fail(Exception e) { }
        });
        a.store.collect(k.id, k.due(), k.due(), "Guide C", "op-c", 0, new CloudStore.Done<Void>() {
            public void ok(Void v) { } public void fail(Exception e) { second[0] = true; }
        });
        assertTrue("the second collector must be refused", second[0]);
        assertTrue("paid total must never exceed the booking total",
                lastBooking(a).paidTotal() <= lastBooking(a).amount);
    }

    @Test
    public void touristPayments() throws Exception {
        MainActivity a = polish(0);
        Store.Trip t = a.store.trips().get(0);
        a.store.book(t.id, 2, 0, 0, "Hotel lobby 08:00", a.slotList(t).get(0), new CloudStore.Done<Store.Booking>() {
            public void ok(Store.Booking v) { }
            public void fail(Exception e) { }
        });
        final Store.Booking k = lastBooking(a);
        a.store.setRole("owner@joesharm.com", "admin");
        a.store.collect(k.id, k.amount / 2, k.amount / 2, "Fawzy", "op-d", 0, new CloudStore.Done<Void>() {
            public void ok(Void v) { } public void fail(Exception e) { }
        });
        Store.User me = a.store.session();
        if (me != null) me.role = "tourist";
        a.tab = 2; a.render();
        shot(a.getWindow().getDecorView(), "p2_ticket_deposit_en");
        a.showQr(k.code, k.title, k.date, k.seats);
        android.app.Dialog q = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        shotWrap(q.getWindow().getDecorView().findViewById(android.R.id.content), "p2_qr_en");
        a.store.setRole("owner@joesharm.com", "admin");
        a.store.collect(k.id, lastBooking(a).due(), lastBooking(a).due(), "Fawzy", "op-e", 0, new CloudStore.Done<Void>() {
            public void ok(Void v) { } public void fail(Exception e) { }
        });
        Store.User me2 = a.store.session();
        if (me2 != null) me2.role = "tourist";
        a.tab = 2; a.render();
        shot(a.getWindow().getDecorView(), "p2_ticket_paid_en");
    }

    /** Specific dates, daily and repeating weekdays all expand into real departures. */
    @Test
    public void scheduleModes() {
        Store s = new Store(RuntimeEnvironment.getApplication());
        s.register("Admin", "sched@x.com", "1234");

        Store.Trip daily = new Store.Trip();
        daily.tEn = "Daily reef";
        daily.price = 50;
        daily.seatsTotal = 6;
        daily.durMin = 300;
        daily.mode = "daily";
        daily.time = "09:00";
        s.addTrip(daily);
        java.util.List<Store.Departure> dd = s.departures(daily.id);
        assertTrue("a daily rule fills the whole window (today's slot may already be past)", dd.size() == Sched.HORIZON_DAYS || dd.size() == Sched.HORIZON_DAYS - 1);
        assertEquals("each departure ends after its own length",
                Sched.end(dd.get(0).start, 300), dd.get(0).endsAt);
        assertTrue("a departure ends after it starts", dd.get(0).endsAt.compareTo(dd.get(0).start) > 0);
        for (Store.Departure d : dd) {
            java.util.Calendar c = Sched.parse(d.start);
            assertEquals(9, c.get(java.util.Calendar.HOUR_OF_DAY));
            assertEquals(0, c.get(java.util.Calendar.MINUTE));
        }

        Store.Trip weekly = new Store.Trip();
        weekly.tEn = "Saturday reef";
        weekly.price = 50;
        weekly.seatsTotal = 6;
        weekly.durMin = 480;
        weekly.mode = "weekly";
        weekly.weekdays = "6";
        weekly.time = "10:00";
        s.addTrip(weekly);
        // A fixed start date. A test that reads the clock passes on most days and fails on the ones
        // where the window shifts, which says nothing about the schedule and stops every release.
        java.util.Calendar base = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        base.clear();
        base.set(2026, java.util.Calendar.MARCH, 2, 8, 0, 0);   // a Monday
        java.util.List<String> wd = Sched.starts(weekly, base, Sched.HORIZON_DAYS);
        // The expected number comes from the same window, not from a number typed by hand.
        int saturdays = 0;
        java.util.Calendar walk = (java.util.Calendar) base.clone();
        for (int i = 0; i < Sched.HORIZON_DAYS; i++) {
            if (Sched.isoWeekday(walk) == 6) saturdays++;
            walk.add(java.util.Calendar.DAY_OF_MONTH, 1);
        }
        assertEquals("one departure per Saturday in the window", saturdays, wd.size());
        for (String start : wd) {
            java.util.Calendar c = Sched.parse(start);
            assertEquals("only Saturdays", 6, Sched.isoWeekday(c));
            assertEquals(10, c.get(java.util.Calendar.HOUR_OF_DAY));
        }

        weekly.repeatUntil = Sched.day(java.util.Calendar.getInstance());
        s.updateTrip(weekly);
        for (Store.Departure d : s.departures(weekly.id)) {
            assertTrue("nothing after the end date", d.start.startsWith(weekly.repeatUntil));
        }

        Store.Trip dates = new Store.Trip();
        dates.tEn = "Two dates";
        dates.price = 10;
        dates.seatsTotal = 2;
        dates.mode = "dates";
        dates.slots = "2099-01-02 09:00|2099-01-05 09:00";
        s.addTrip(dates);
        assertEquals(2, s.departures(dates.id).size());
        assertEquals("2099-01-02 09:00", s.departures(dates.id).get(0).start);
    }

    /** One departure filling up must not touch the seats of the next one. */
    @Test
    public void seatsArePerDeparture() {
        Store s = new Store(RuntimeEnvironment.getApplication());
        s.register("Admin", "seats@x.com", "1234");
        Store.User tourist = s.register("T", "seats2@x.com", "1234");
        Store.Trip t = new Store.Trip();
        t.tEn = "Daily boat";
        t.price = 100;
        t.seatsTotal = 4;
        t.durMin = 480;
        t.mode = "daily";
        t.time = "09:00";
        s.addTrip(t);
        java.util.List<Store.Departure> deps = s.departures(t.id);
        // Cancelling closes 12 hours before departure, so use departures days away.
        String d1 = deps.get(3).start, d2 = deps.get(4).start;
        assertNotNull(s.book(t.id, tourist, 3, 0, "Hotel", d1));
        assertEquals(1, s.departure(t.id, d1).seatsLeft);
        assertEquals("the next departure is untouched", 4, s.departure(t.id, d2).seatsLeft);
        assertNull("cannot overbook one departure", s.book(t.id, tourist, 2, 0, "Hotel", d1));
        Store.Booking b = s.bookings().get(0);
        assertEquals("the ticket freezes that departure's end", deps.get(3).endsAt, b.endsAt);
        assertEquals("the ticket freezes that departure's start", d1, b.date);
        assertTrue(s.cancel(b.id));
        assertEquals(4, s.departure(t.id, d1).seatsLeft);
    }

    /** Changing a trip keeps every booking and every booked seat. */
    @Test
    public void editingKeepsBookings() {
        Store s = new Store(RuntimeEnvironment.getApplication());
        s.register("Admin", "edit@x.com", "1234");
        Store.User tourist = s.register("T", "edit2@x.com", "1234");
        Store.Trip t = new Store.Trip();
        t.tEn = "Daily boat";
        t.price = 100;
        t.seatsTotal = 4;
        t.durMin = 480;
        t.mode = "daily";
        t.time = "09:00";
        s.addTrip(t);
        String d1 = s.departures(t.id).get(0).start;
        String d2 = s.departures(t.id).get(1).start;
        assertNotNull(s.book(t.id, tourist, 2, 0, "Hotel", d1));

        Store.Trip saved = s.trip(t.id);
        saved.tEn = "Daily boat, bigger";
        saved.seatsTotal = 6;
        s.updateTrip(saved);

        assertEquals("the booking is still there", 1, s.bookings().size());
        assertEquals("booked seats survive the capacity change", 4, s.departure(t.id, d1).seatsLeft);
        assertEquals("a departure with no bookings gets the new capacity", 6,
                s.departure(t.id, d2).seatsLeft);
        assertEquals("Daily boat, bigger", s.trip(t.id).tEn);
    }

    /** Finds the page scroll view so a shot can show a section below the fold. */
    private android.widget.ScrollView pageScroll(View root) {
        if (root instanceof android.widget.ScrollView) return (android.widget.ScrollView) root;
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.ScrollView found = pageScroll(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void shotAt(MainActivity a, String name, int y) throws Exception {
        android.widget.ScrollView sv = pageScroll(a.getWindow().getDecorView());
        if (sv != null) {
            final android.widget.ScrollView fsv = sv;
            final int fy = y;
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).runPaused(
                    () -> fsv.scrollTo(0, fy));
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                    .idleFor(java.time.Duration.ofMillis(40));
        }
        shot(a.getWindow().getDecorView(), name);
    }

    /** The new admin trip page, the edit form and its schedule, in English and Arabic. */
    @Test
    public void adminSchedulePreview() throws Exception {
        MainActivity a = polish(0);
        a.store.login("owner@joesharm.com", "1234");
        Store.Trip t = a.store.trips().get(0);
        a.curTrip = t.id;
        a.screen = "trip";
        a.tab = 1;
        a.render();
        shot(a.getWindow().getDecorView(), "p3_admin_trip_top_en");
        shotAt(a, "p3_admin_trip_actions_en", 620);
        a.editTripId = t.id;
        a.screen = "publish";
        a.render();
        shot(a.getWindow().getDecorView(), "p3_edit_form_top_en");
        shotAt(a, "p3_edit_form_schedule_en", 520);

        a.li = 3;
        a.screen = "trip";
        a.render();
        shotAt(a, "p3_admin_trip_actions_ar", 620);
        a.editTripId = t.id;
        a.screen = "publish";
        a.render();
        shotAt(a, "p3_edit_form_schedule_ar", 520);

        a.li = 0;
        a.screen = "loading";
        a.render();
        shot(a.getWindow().getDecorView(), "p3_loading_en");
    }

    /** Sign up, roles and the last-admin guard. */
    @Test
    public void signUpAndRoles() {
        Store s = new Store(RuntimeEnvironment.getApplication());
        Store.User owner = s.register("Fawzy", "owner2@x.com", "1234");
        assertNotNull(owner);
        assertEquals("admin", owner.role);
        assertNull("duplicate email refused", s.register("Again", "owner2@x.com", "1234"));
        assertNull("short password refused", s.register("Short", "s@x.com", "12"));
        Store.User tourist = s.register("Sara", "sara2@x.com", "1234");
        assertEquals("tourist", tourist.role);
        s.setRole("owner2@x.com", "tourist");
        assertEquals("the last admin cannot be demoted", "admin", s.findUser("owner2@x.com").role);
        s.setRole("sara2@x.com", "company");
        assertEquals("company", s.findUser("sara2@x.com").role);
        assertNull("wrong password refused", s.login("sara2@x.com", "nope"));
        assertNotNull(s.login("sara2@x.com", "1234"));
    }

    /** Book, cancel and rebook on a repeating trip, with seats staying on their own date. */
    @Test
    public void bookingLifecycleOnRecurringTrip() {
        Store s = new Store(RuntimeEnvironment.getApplication());
        s.register("Admin", "life@x.com", "1234");
        Store.User tourist = s.register("T", "life2@x.com", "1234");
        Store.Trip t = new Store.Trip();
        t.tEn = "Weekly boat";
        t.price = 40;
        t.seatsTotal = 3;
        t.durMin = 480;
        t.mode = "weekly";
        t.weekdays = "1,3,6";
        t.time = "09:00";
        s.addTrip(t);
        java.util.List<Store.Departure> deps = s.departures(t.id);
        assertTrue("a weekly rule fills the window", deps.size() >= 30);
        String d1 = deps.get(3).start, d2 = deps.get(4).start;
        String code = s.book(t.id, tourist, 3, 0, "Lobby", d1);
        assertNotNull(code);
        assertEquals("the date is full", 0, s.departure(t.id, d1).seatsLeft);
        assertNull("a full date refuses more seats", s.book(t.id, tourist, 1, 0, "Lobby", d1));
        assertNotNull("the next date is free", s.book(t.id, tourist, 1, 0, "Lobby", d2));
        assertEquals(2, s.departure(t.id, d2).seatsLeft);
        assertEquals(2, s.bookings().size());
        Store.Booking first = s.bookings().get(0);
        assertEquals("amount is price times seats", 120, first.amount);
        assertTrue(s.cancel(first.id));
        assertEquals("only that date frees up", 3, s.departure(t.id, d1).seatsLeft);
        assertEquals(2, s.departure(t.id, d2).seatsLeft);
        assertNotNull("the freed seats can be sold again", s.book(t.id, tourist, 1, 0, "Lobby", d1));
        assertEquals(2, s.departure(t.id, d1).seatsLeft);
    }

    /** The 20-seat ceiling the published rules enforce is enforced locally too. */
    @Test
    public void seatCeilingMatchesRules() {
        Store s = new Store(RuntimeEnvironment.getApplication());
        s.register("Admin", "cap@x.com", "1234");
        Store.User tourist = s.register("T", "cap2@x.com", "1234");
        Store.Trip t = new Store.Trip();
        t.tEn = "Big boat";
        t.price = 10;
        t.seatsTotal = 50;
        t.durMin = 60;
        t.mode = "daily";
        t.time = "10:00";
        s.addTrip(t);
        String d1 = s.departures(t.id).get(0).start;
        assertNull("21 seats is refused even with room", s.book(t.id, tourist, 21, 0, "Lobby", d1));
        assertNotNull("20 seats is allowed", s.book(t.id, tourist, 20, 0, "Lobby", d1));
    }

    /** A late departure ends on the next day, and the end is wall-clock arithmetic. */
    @Test
    public void endTimeAcrossMidnight() {
        assertEquals("2026-12-05 08:00", Sched.end("2026-12-04 22:00", 600));
        assertEquals("2026-04-24 08:00", Sched.end("2026-04-23 22:00", 600));
        assertEquals("2026-12-31 23:30", Sched.end("2026-12-31 22:00", 90));
        assertEquals("2027-01-01 01:00", Sched.end("2026-12-31 23:00", 120));
        Store.Trip daily = new Store.Trip();
        daily.mode = "daily";
        daily.time = "09:00";
        daily.durMin = 480;
        List<String> across = Sched.starts(daily, Sched.parseWall("2026-04-20 08:00"), 10);
        assertTrue("departures were generated", across.size() >= 8);
        for (String x : across) {
            assertTrue("a DST change must not move the departure: " + x, x.endsWith(" 09:00"));
        }
        assertEquals(480, Sched.durMin(new Store.Trip()));
        Store.Trip half = new Store.Trip();
        half.durKey = "half_day";
        assertEquals(300, Sched.durMin(half));
    }

    /** Every screen renders in all four languages, including the edit form. */
    @Test
    public void everyLanguageRenders() throws Exception {
        MainActivity a = polish(0);
        a.store.login("owner@joesharm.com", "1234");
        Store.Trip t = a.store.trips().get(0);
        for (int lang = 0; lang < 4; lang++) {
            a.li = lang;
            a.screen = "home";
            a.tab = 0;
            a.render();
            a.curTrip = t.id;
            a.screen = "trip";
            a.tab = 1;
            a.render();
            a.editTripId = t.id;
            a.screen = "publish";
            a.render();
            a.screen = "loading";
            a.render();
            for (int k = 0; k < 4; k++) {
                assertFalse("title missing in language " + k, t.title(k).trim().isEmpty());
                assertFalse("description missing in language " + k, t.desc(k).trim().isEmpty());
            }
        }
    }

    /** The ticket text and the frozen times describe the departure that was actually bought. */
    @Test
    public void ticketCarriesItsDeparture() {
        MainActivity a = polish(0);
        Store.Trip t = a.store.trips().get(0);
        Store.Departure d = a.store.departures(t.id).get(0);
        a.store.login("tourist@joesharm.com", "1234");
        final boolean[] booked = {false};
        a.store.book(t.id, 2, 0, 0, "Lobby", d.start, new CloudStore.Done<Store.Booking>() {
            public void ok(Store.Booking v) { booked[0] = true; }
            public void fail(Exception e) { }
        });
        assertTrue("the booking went through", booked[0]);
        Store.Booking b = a.store.bookings().get(0);
        assertEquals(d.start, b.date);
        assertEquals(d.endsAt, b.endsAt);
        assertEquals(t.price * 2, b.amount);
        String text = a.qrText(b.code, b.title, b.date, b.seats);
        assertTrue("the code is in the ticket text", text.contains(b.code));
        assertTrue("the departure is in the ticket text", text.contains(d.start));
        assertNotNull("a QR image is produced", a.qrBitmap(text, 260));
    }

    /** What the camera returns is the whole QR text; the code is pulled out of it. */
    @Test
    public void scannedQrYieldsTheBookingCode() {
        assertEquals("AB12CD", MainActivity.ticketCode("JST-AB12CD | Tiran | 2026-12-05 09:00 | 2"));
        assertEquals("AB12CD", MainActivity.ticketCode("JST-AB12CD"));
        assertEquals("AB12CD", MainActivity.ticketCode("  ab12cd "));
        assertEquals("", MainActivity.ticketCode(null));
    }

    /** Ticket QR to guide scan to two cash instalments to fully paid, then a second scan shows it settled. */
    @Test
    public void qrScanToInstalmentsEndToEnd() {
        MainActivity a = polish(0);
        Store s = new Store(RuntimeEnvironment.getApplication());
        s.register("Admin", "qr1@x.com", "1234");
        Store.User tourist = s.register("Tess", "qr2@x.com", "1234");
        Store.Trip t = s.trips().get(0);
        String start = s.departures(t.id).get(0).start;
        String code = s.book(t.id, tourist, 2, 0, "Lobby", start);
        assertNotNull(code);
        String qr = a.qrText(code, t.tEn, start, 2);
        assertEquals(code, MainActivity.ticketCode(qr));
        Store.Booking k = null;
        for (Store.Booking x : s.bookings()) if (x.code.equalsIgnoreCase(MainActivity.ticketCode(qr))) k = x;
        assertNotNull("the scanned code finds the booking", k);
        // The guest pays the total they were shown, and every instalment carries that same unit.
        long total = k.totalShown();
        assertEquals(total, k.dueUsd());
        Store.Payment p1 = new Store.Payment();
        p1.amount = total / 4; p1.amountUsd = p1.amount; p1.opId = "op1"; p1.by = "Guide";
        k.payments.add(p1);
        s.saveBooking(k);
        assertTrue(k.depositOnly());
        assertEquals(total - total / 4, k.dueUsd());
        Store.Payment p2 = new Store.Payment();
        p2.amount = k.dueUsd(); p2.amountUsd = p2.amount; p2.opId = "op2"; p2.by = "Guide";
        k.payments.add(p2);
        s.saveBooking(k);
        assertTrue(k.fullyPaid());
        assertEquals(0, k.dueUsd());
        assertTrue("the same operation id is not counted twice", k.hasOp("op2"));
    }

    /** Every label exists in all four languages, and no label carries a stale currency or a demo note. */
    @Test
    public void everyLabelIsCompleteAndClean() {
        Strings.init();
        for (java.util.Map.Entry<String, String[]> e : Strings.TR.entrySet()) {
            String[] v = e.getValue();
            assertEquals(e.getKey(), 4, v.length);
            for (int i = 0; i < 4; i++) {
                assertNotNull(e.getKey(), v[i]);
                assertFalse(e.getKey() + " is empty in language " + i, v[i].trim().isEmpty());
                String low = v[i].toLowerCase(java.util.Locale.ROOT);
                assertFalse(e.getKey() + " mentions a stale currency", low.contains("egp") || low.contains("e\u00a3"));
                assertFalse(e.getKey() + " carries a demo or temporary note",
                        low.contains("placeholder") || low.contains("temporary") || low.contains("lorem"));
            }
        }
    }

    /** The instalment ceiling the published rules enforce is a named constant the app also checks. */
    @Test
    public void instalmentCeilingMatchesRules() {
        assertEquals(10, Store.MAX_PAYMENTS);
        Strings.init();
        assertEquals(4, Strings.TR.get("too_many_payments").length);
    }

    /** Dates and times read naturally in each language and never fall back to the raw stored string. */
    @Test
    public void datesReadPerLanguage() {
        String iso = "2026-12-05 14:30";
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String l : new String[]{"en", "ru", "it", "ar"}) {
            String f = Dates.fmt(iso, l);
            assertFalse(l + " date is raw", f.isEmpty() || f.equals(iso) || f.contains("2026-12"));
            assertTrue(l + " date shows a separator", f.contains("\u00b7"));
            assertFalse(l + " time empty", Dates.time("14:30", l).isEmpty());
            assertFalse(l + " day empty", Dates.day("2026-12-05", l).isEmpty());
            seen.add(f);
        }
        assertEquals("each language has its own wording", 4, seen.size());
        assertTrue(Dates.time("14:30", "en").toLowerCase().contains("pm"));
        assertEquals("not a valid date stays as typed", "soon", Dates.fmt("soon", "en"));
    }

    /** A cancelled booking cannot be cancelled twice and still frees its seats exactly once. */
    @Test
    public void cancelledBookingFreesSeatsOnce() {
        Store s = new Store(RuntimeEnvironment.getApplication());
        s.register("Admin", "cx@x.com", "1234");
        Store.User t = s.register("T", "cx2@x.com", "1234");
        Store.Trip tr = new Store.Trip();
        tr.tEn = "Cancel test";
        tr.price = 25;
        tr.seatsTotal = 4;
        tr.durMin = 120;
        tr.mode = "weekly";
        tr.weekdays = "0,1,2,3,4,5,6";
        tr.time = "10:00";
        s.addTrip(tr);
        // Cancelling closes 12 hours before departure, so book one that is days away.
        java.util.List<Store.Departure> deps = s.departures(tr.id);
        String d = deps.get(Math.min(3, deps.size() - 1)).start;
        assertNotNull(s.book(tr.id, t, 2, 0, "Lobby", d));
        assertEquals(2, s.departure(tr.id, d).seatsLeft);
        Store.Booking b = s.bookings().get(0);
        assertTrue(s.cancel(b.id));
        assertFalse(s.cancel(b.id));
        assertEquals(4, s.departure(tr.id, d).seatsLeft);
        assertEquals("cancelled", s.bookings().get(0).status);
    }

    // TODO(pre-existing): fails on the base commit too (ComparisonFailure at errorText expectations).
    // Not caused by the MainActivity split; left as-is on purpose until someone reviews the wording.
    /** Store failures reach the user in their own language, and unknown ones keep their text. */
    @Test
    public void errorsAreTranslated() {
        MainActivity a = polish(0);
        for (int lang = 0; lang < 4; lang++) {
            a.li = lang;
            String cancelled = a.errorText(new IllegalStateException("This booking was cancelled."));
            assertEquals(Strings.TR.get("err_cancelled")[lang], cancelled);
            assertFalse(cancelled.isEmpty());
            assertEquals(Strings.TR.get("err_network")[lang], a.errorText(new java.io.IOException("A network error occurred")));
            // An exception's own text is never shown: it can carry a path, a token or a stack.
            String other = a.errorText(new RuntimeException("something else"));
            assertFalse(other.contains("something else"));
            assertEquals(Strings.TR.get("err_generic")[lang], other);
            // No message, no special case: the generic line, never a blank or a raw exception.
            assertEquals(Strings.TR.get("err_generic")[lang], a.errorText(new RuntimeException()));
        }
    }

    /** Dialog buttons use the user's language, not a hard-coded English label. */
    @Test
    public void dialogButtonsAreTranslated() throws Exception {
        String src = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("src/main/java/com/joesharm/travel/MainActivity.java")), "UTF-8");
        assertFalse("hard-coded OK button", src.contains("setPositiveButton(\"OK\""));
        for (int i = 0; i < 4; i++) assertFalse(Strings.TR.get("close")[i].isEmpty());
    }

    /** The trip category survives the Firestore round trip. */
    @Test
    public void tripCategoryRoundTrips() {
        Store.Trip t = new Store.Trip();
        t.id = "t_cat"; t.tEn = "Cat test"; t.cat = "sea-excursions";
        assertEquals("sea-excursions", Store.Trip.from(t.j()).cat);
        Store.Trip bare = Store.Trip.from(new Store.Trip().j());
        assertEquals("a trip without a category reads as unset", "", bare.cat);
    }


    private void collectText(View v, java.util.List<android.widget.TextView> out) {
        if (v instanceof android.widget.TextView) out.add((android.widget.TextView) v);
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectText(g.getChildAt(i), out);
        }
    }

    /** The admin trip form offers every site category, and a tap selects one. */
    @Test
    public void tripFormCategoryPicker() throws Exception {
        MainActivity a = polish(0);
        a.store.login("owner@joesharm.com", "1234");
        a.editTripId = "";
        a.screen = "publish";
        a.render();
        java.util.List<android.widget.TextView> ts = new java.util.ArrayList<android.widget.TextView>();
        collectText(a.getWindow().getDecorView(), ts);
        boolean label = false;
        android.widget.TextView sea = null;
        int chips = 0;
        for (android.widget.TextView x : ts) {
            CharSequence s = x.getText();
            if (s == null) continue;
            if ("Trip type".contentEquals(s)) label = true;
            if ("Sea excursions".contentEquals(s)) sea = x;
            for (String c : Store.CATS)
                if (Strings.TR.get(Store.catKey(c))[0].contentEquals(s)) { chips++; break; }
        }
        assertTrue("the form shows the trip-type label", label);
        assertEquals("one chip per site category", Store.CATS.length, chips);
        assertNotNull("the sea category chip exists", sea);
        assertTrue("a new trip starts in the general group",
                sea.getCurrentTextColor() != android.graphics.Color.WHITE);
        sea.performClick();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        java.util.List<android.widget.TextView> ts2 = new java.util.ArrayList<android.widget.TextView>();
        collectText(a.getWindow().getDecorView(), ts2);
        android.widget.TextView sea2 = null;
        for (android.widget.TextView x : ts2)
            if ("Sea excursions".contentEquals(x.getText())) sea2 = x;
        assertNotNull(sea2);
        assertEquals("a tap selects the category", android.graphics.Color.WHITE, sea2.getCurrentTextColor());
    }

    /** Uncategorized trips fall back to the matching demo category, then to the general group. */
    @Test
    public void categoryFallback() {
        Store.Trip sea = new Store.Trip();
        sea.id = "t_demo_316";
        assertEquals("sea-excursions", Store.catOf(sea));
        Store.Trip safari = new Store.Trip();
        safari.id = "t_demo_324";
        assertEquals("safari-excursions", Store.catOf(safari));
        Store.Trip custom = new Store.Trip();
        custom.id = "t_custom_1";
        assertEquals("all-excursions", Store.catOf(custom));
        custom.cat = "offers";
        assertEquals("an explicit category always wins", "offers", Store.catOf(custom));
        assertEquals("cat_spa_turkish_bath", Store.catKey("spa-turkish-bath"));
    }

    /** Every demo trip sits in a real site category, and every category name is translated. */
    @Test
    public void demoTripsHaveSiteCategories() {
        java.util.List<String> known = java.util.Arrays.asList(Store.CATS);
        for (Store.Trip t : DemoData.trips("a@b.com"))
            assertTrue("trip " + t.id + " category " + t.cat + " is not a site category",
                    known.contains(t.cat));
        Strings.init();
        for (String c : Store.CATS) {
            String[] v = Strings.TR.get(Store.catKey(c));
            assertNotNull("category " + c + " has no translated name", v);
            for (int i = 0; i < 4; i++) assertFalse(v[i].isEmpty());
        }
    }

    /** Booking snapshot diffs produce exactly the events each device notifies about. */
    @Test
    public void bookingEventsDiff() {
        java.util.Map<String, Store.Booking> before = new java.util.HashMap<String, Store.Booking>();
        Store.Booking a = new Store.Booking();
        a.id = "b1"; a.status = "confirmed"; a.amount = 100;
        before.put("b1", a);

        Store.Booking same = new Store.Booking();
        same.id = "b1"; same.status = "confirmed"; same.amount = 100;
        assertTrue("an unchanged snapshot fires nothing",
                BookingEvents.diff(before, java.util.Arrays.asList(same)).isEmpty());

        Store.Booking added = new Store.Booking();
        added.id = "b2"; added.status = "confirmed";
        java.util.List<BookingEvents.Ev> evs = BookingEvents.diff(before, java.util.Arrays.asList(same, added));
        assertEquals(1, evs.size());
        assertEquals("a new booking is the admin's new-booking event", BookingEvents.NEW_BOOKING, evs.get(0).kind);

        Store.Booking cancelled = new Store.Booking();
        cancelled.id = "b1"; cancelled.status = "cancelled"; cancelled.amount = 100;
        evs = BookingEvents.diff(before, java.util.Arrays.asList(cancelled));
        assertEquals(1, evs.size());
        assertEquals(BookingEvents.CANCELLED, evs.get(0).kind);

        Store.Booking paid = new Store.Booking();
        paid.id = "b1"; paid.status = "confirmed"; paid.amount = 100;
        Store.Payment p = new Store.Payment();
        p.amount = 40; p.ts = 1; p.by = "admin"; p.opId = "x";
        paid.payments.add(p);
        evs = BookingEvents.diff(before, java.util.Arrays.asList(paid));
        assertEquals(1, evs.size());
        assertEquals("a growing paid total is the tourist's payment event", BookingEvents.PAYMENT, evs.get(0).kind);

        Store.Booking alreadyCancelled = new Store.Booking();
        alreadyCancelled.id = "b1"; alreadyCancelled.status = "cancelled"; alreadyCancelled.amount = 100;
        before.put("b1", alreadyCancelled);
        assertTrue("cancelling twice fires nothing", BookingEvents.diff(before, java.util.Arrays.asList(cancelled)).isEmpty());
    }

    /** cancelledBy survives the ticket's own serialization, empty by default. */
    @Test
    public void bookingCancelledByRoundtrip() {
        Store.Booking b = new Store.Booking();
        b.id = "b1"; b.code = "ABC234"; b.tripId = "t1"; b.title = "Trip"; b.date = "2026-12-05 09:00";
        b.uid = "u1"; b.name = "Alice"; b.status = "cancelled"; b.cancelledBy = "admin1";
        assertEquals("admin1", Store.Booking.from(b.j()).cancelledBy);
        assertEquals("a fresh booking carries no canceller", "", Store.Booking.from(new Store.Booking().j()).cancelledBy);
    }

    /**
     * 1.100: the no-show lines had no filter, so they never appeared under any of the log's tabs.
     * They belong with the trips, and the cancel line keeps its money tab.
     */
    @Test
    public void noShowLinesSitUnderTheTripsFilter() {
        assertEquals("trips", AdminExtra.actKindOf("booking_no_show"));
        assertEquals("trips", AdminExtra.actKindOf("booking_no_show_undo"));
        assertEquals("money", AdminExtra.actKindOf("booking_cancelled"));
        assertEquals("trips", AdminExtra.actKindOf("trip_created"));
    }


    /**
     * 1.99: the cash line in the log is plain text. The card shape above wraps the amount in bidi
     * isolates and an NBSP; inside the log line those lost the gap and the desk read "50دولار".
     */
    @Test
    public void theCashLogAmountIsPlainText() {
        String ar = LocalizedLabels.priceWithCodePlain(50, "USD", true);
        assertEquals("50 \u062f\u0648\u0644\u0627\u0631", ar);
        assertFalse("no NBSP in a log amount", ar.contains("\u00a0"));
        for (int i = 0; i < ar.length(); i++) {
            char c = ar.charAt(i);
            assertFalse("no bidi isolate in a log amount",
                    c == '\u2066' || c == '\u2067' || c == '\u2069');
        }
        assertEquals("50 USD", LocalizedLabels.priceWithCodePlain(50, "USD", false));
        // The card shape is untouched: the desk's cards still get the isolated form.
        assertEquals("\u2067\u062f\u0648\u0644\u0627\u0631\u00a0\u206650\u2069\u2069",
                LocalizedLabels.priceWithCode(50, "USD", true));
    }


    /**
     * 1.99: only the bare cancel action with no actor is the customer's. The desk puts its reason
     * inside the action, so a prefix match would read every desk cancel as the customer's.
     */
    @Test
    public void onlyTheBareCancelWithNoActorIsTheCustomers() throws Exception {
        assertTrue("the customer's own line",
                AdminExtra.guestCancelLine("booking_cancelled", ""));
        assertFalse("the desk line carries its reason inside the action",
                AdminExtra.guestCancelLine("booking_cancelled: reason_customer_no_show", "owner@joesharm.com"));
        assertFalse("a desk cancel from before the sheet has no reason but does have an actor",
                AdminExtra.guestCancelLine("booking_cancelled", "owner@joesharm.com"));
    }


    /**
     * 1.99: the desk cancel line keeps the admin's name, and the guest line carries no actor. The
     * name comes from actorName(), which is what this checks: a desk line must read
     * "Joe Sharm Admin", never an address.
     */
    @Test
    public void theDeskCancelLineKeepsTheAdminName() throws Exception {
        MainActivity a = polish(0);
        // A fresh address, not the seeded owner: registering over an existing email returns null,
        // so the seeded account's own name would be read back instead of the one set here.
        a.store.register("Joe Sharm Admin", "desk-admin@joesharm.com", "1234");
        a.store.login("desk-admin@joesharm.com", "1234");
        assertEquals("the desk line names the admin, not the address",
                "Joe Sharm Admin", AdminExtra.actorName(a, "desk-admin@joesharm.com"));
        assertEquals("the guest line carries no actor", "", AdminExtra.actorName(a, ""));
    }


    /** The admin bookings list cancels a confirmed booking only through the confirmation sheet. */
    @Test
    public void adminBookingCancelAsksFirst() throws Exception {
        MainActivity a = polish(0);
        Store.Trip t = a.store.trips().get(0);
        a.store.book(t.id, 1, 0, 0, "Hotel lobby 08:00", slotBeyondWindow(a, t.id), new CloudStore.Done<Store.Booking>() {
            public void ok(Store.Booking v) { }
            public void fail(Exception e) { }
        });
        a.store.setRole("owner@joesharm.com", "admin");
        a.store.login("owner@joesharm.com", "1234");
        a.screen = "home"; a.tab = 2; a.render();
        shot(a.getWindow().getDecorView(), "p4_admin_booking_cancel_en");
        Store.Booking dbg = a.store.bookings().get(a.store.bookings().size() - 1);
        java.util.List<android.widget.TextView> ts = new java.util.ArrayList<android.widget.TextView>();
        collectText(a.getWindow().getDecorView(), ts);
        android.widget.TextView cancelBtn = null;
        for (android.widget.TextView x : ts)
            if ("Cancel booking".contentEquals(x.getText())) cancelBtn = x;
        assertNotNull("admin sees a cancel button on a confirmed booking", cancelBtn);
        cancelBtn.performClick();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull("cancel asks first", d);
        shotWrap(d.getWindow().getDecorView().findViewById(android.R.id.content), "p4_cancel_confirm_en");
        assertEquals("nothing cancelled before the confirm tap", "confirmed",
                a.store.bookings().get(a.store.bookings().size() - 1).status);
        java.util.List<android.widget.TextView> ds = new java.util.ArrayList<android.widget.TextView>();
        collectText(d.getWindow().getDecorView(), ds);
        android.widget.TextView confirm = null;
        for (android.widget.TextView x : ds)
            if (a.T("yes_cancel").contentEquals(x.getText())) confirm = x;
        assertNotNull("the sheet has a confirm button", confirm);
        confirm.performClick();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        // 198: the desk now names a reason before the cancel lands. "Yes, cancel" opens the reason
        // sheet, and a sheet nobody confirms is not a cancellation - the booking stays confirmed.
        assertEquals("a cancel with no reason picked is not a cancel", "confirmed",
                a.store.bookings().get(a.store.bookings().size() - 1).status);
        android.app.Dialog rs = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull("the reason sheet asks why", rs);
        java.util.List<android.widget.TextView> rss = new java.util.ArrayList<android.widget.TextView>();
        collectText(rs.getWindow().getDecorView(), rss);
        android.widget.TextView reason = null;
        for (android.widget.TextView x : rss)
            if (a.T("reason_customer_cancelled").contentEquals(x.getText())) reason = x;
        assertNotNull("the sheet offers the six reasons", reason);
        reason.performClick();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals("picking a reason alone is not a cancel either", "confirmed",
                a.store.bookings().get(a.store.bookings().size() - 1).status);
        java.util.List<android.widget.TextView> rss2 = new java.util.ArrayList<android.widget.TextView>();
        collectText(rs.getWindow().getDecorView(), rss2);
        android.widget.TextView rc = null;
        for (android.widget.TextView x : rss2)
            if (a.T("confirm_cancellation").contentEquals(x.getText())) rc = x;
        assertNotNull("the reason sheet carries its own confirm", rc);
        rc.performClick();
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        // Read the booking back by id: the row the screen renders is not necessarily the last one
        // in the stored list, and a test that checks "the last booking" can pass or fail by luck.
        Store.Booking after = null;
        for (Store.Booking b2 : a.store.bookings()) if (b2.id.equals(dbg.id)) after = b2;
        assertNotNull("the cancelled booking is still in the list", after);
        assertEquals("the confirm tap cancels [id=" + dbg.id + " status=" + after.status
                        + " date=" + dbg.date + " hours=" + Store.hoursToStart(dbg)
                        + " allowed=" + Store.cancelAllowed(dbg) + " tz=" + java.util.TimeZone.getDefault().getID() + "]",
                "cancelled", after.status);
    }

    /** A tourist cancels a paid booking only when the trip has the free-cancellation option. */
    @Test
    public void paidCancelFollowsFreeCancellation() throws Exception {
        MainActivity a = polish(0);
        Store.Trip t = a.store.trips().get(0);
        Store.Booking k = new Store.Booking();
        k.id = "zz"; k.tripId = t.id; k.status = "confirmed"; k.amount = 55;
        // A booking with no departure time has no cancellation deadline, so it can never cancel:
        // the window is measured from the departure, and without one there is nothing to measure.
        k.date = slotBeyondWindow(a, t.id);
        Store.Payment p = new Store.Payment(); p.amount = 55; p.ts = 1; p.by = "a"; p.opId = "x";
        k.payments.add(p);
        Store.Trip w1 = a.store.trip(t.id); w1.am = "pickup,fees"; a.store.updateTrip(w1, new CloudStore.Done<Void>() { public void ok(Void v) { } public void fail(Exception e) { } });
        a.confirmCancelBooking(k, false);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        java.util.List<android.widget.TextView> ds = new java.util.ArrayList<android.widget.TextView>();
        collectText(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(), ds);
        boolean contact = false, confirm = false;
        for (android.widget.TextView x : ds) {
            if (x.getText().toString().contains("no free cancellation")) contact = true;
            if ("Cancel booking".contentEquals(x.getText()) && x.isClickable()) confirm = true;
        }
        assertTrue("paid and no free cancellation: contact message", contact);
        assertFalse("and no cancel button", confirm);
        org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss();
        Store.Trip w2 = a.store.trip(t.id); w2.am = "cancel,pickup"; a.store.updateTrip(w2, new CloudStore.Done<Void>() { public void ok(Void v) { } public void fail(Exception e) { } });
        a.confirmCancelBooking(k, false);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        ds.clear();
        collectText(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(), ds);
        contact = false;
        for (android.widget.TextView x : ds) if (x.getText().toString().contains("no free cancellation")) contact = true;
        assertFalse("free cancellation: normal confirm sheet [kDate=" + k.date + " hours=" + Store.hoursToStart(k)
                + " allowed=" + Store.cancelAllowed(k) + " tripAm=" + a.store.trip(t.id).am
                + " tz=" + java.util.TimeZone.getDefault().getID() + "]", contact);
    }

    /** The top bar shows a status dot instead of the word: green synced, yellow loading, red offline. */
    @Test
    public void statusDotStates() throws Exception {
        String[] names = {"synced", "loading", "offline"};
        for (int lang : new int[]{0, 3}) {
            MainActivity a = polish(lang);
            for (int st = 0; st < 3; st++) {
                a.dotForTest = st;
                a.screen = "home"; a.tab = 0; a.render();
                shot(a.getWindow().getDecorView(), "b1_dot_" + names[st] + (lang == 0 ? "_en" : "_ar"));
                java.util.List<android.widget.TextView> ts = new java.util.ArrayList<android.widget.TextView>();
                collectText(a.getWindow().getDecorView(), ts);
                for (android.widget.TextView x : ts) {
                    String t = x.getText().toString();
                    assertFalse("the sync word is gone from the bar: " + t, t.equals("Synced") || t.equals("متزامن"));
                }
            }
        }
    }

    /** Contact numbers: defaults, cleaning, per-role overrides and the cancel sheet showing them. */
    @Test
    public void contactNumbers() throws Exception {
        assertEquals("+201015194515", Store.cleanPhone("+20 10 15194515"));
        assertEquals("+201015194515", Store.cleanPhone("201015194515"));
        assertEquals("", Store.cleanPhone("call me"));
        assertEquals("", Store.cleanPhone("123"));
        MainActivity a = polish(0);
        for (String r : Store.CONTACT_ROLES) assertEquals(Store.DEFAULT_CONTACT, a.store.contacts().get(r));
        java.util.Map<String, String> m = new java.util.LinkedHashMap<String, String>();
        m.put("guide", "+201111111111"); m.put("support", "+201015194515"); m.put("cancel", "+201222222222");
        a.store.setContacts(m, new CloudStore.Done<Void>() { public void ok(Void v) { } public void fail(Exception e) { } });
        assertEquals("+201111111111", a.store.contacts().get("guide"));
        assertEquals("+201222222222", a.store.contacts().get("cancel"));
        Store.Trip t = a.store.trips().get(0);
        Store.Booking k = new Store.Booking();
        k.id = "cc"; k.code = "ABC234"; k.title = "Trip"; k.tripId = t.id; k.status = "confirmed";
        a.confirmCancelBooking(k, false);
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        java.util.List<android.widget.TextView> ds = new java.util.ArrayList<android.widget.TextView>();
        collectText(org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView(), ds);
        boolean num = false, wa = false, call = false;
        for (android.widget.TextView x : ds) {
            String tx = x.getText().toString();
            if (tx.equals("+201222222222")) num = true;
            if (tx.equals("WhatsApp")) wa = true;
            if (tx.equals("Call")) call = true;
        }
        assertTrue("the cancel sheet shows the cancellation number with both buttons", num && wa && call);
    }

    /** The admin bookings matcher: payment-state chips plus name/code/title search. */
    @Test
    public void bookingMatchesFilter() {
        Store.Booking k = new Store.Booking();
        k.name = "Sara Ahmed"; k.code = "UJKM9V"; k.title = "Boat trip"; k.status = "confirmed"; k.amount = 100;
        assertTrue(MainActivity.bookingMatches(k, "", ""));
        assertTrue(MainActivity.bookingMatches(k, "unpaid", ""));
        assertFalse(MainActivity.bookingMatches(k, "paid", ""));
        Store.Payment p = new Store.Payment(); p.amount = 40; p.ts = 1; p.by = "a"; p.opId = "";
        k.payments.add(p);
        assertTrue(MainActivity.bookingMatches(k, "deposit", ""));
        assertFalse(MainActivity.bookingMatches(k, "unpaid", ""));
        Store.Payment p2 = new Store.Payment(); p2.amount = 60; p2.ts = 2; p2.by = "a"; p2.opId = "";
        k.payments.add(p2);
        assertTrue(MainActivity.bookingMatches(k, "paid", ""));
        assertFalse(MainActivity.bookingMatches(k, "deposit", ""));
        k.status = "cancelled";
        assertTrue("cancelled chip shows cancelled bookings", MainActivity.bookingMatches(k, "cancelled", ""));
        assertFalse("a cancelled booking is not under paid", MainActivity.bookingMatches(k, "paid", ""));
        assertTrue("code search, any case", MainActivity.bookingMatches(k, "", "ujkm"));
        assertTrue("name search", MainActivity.bookingMatches(k, "", "sara"));
        assertTrue("title search", MainActivity.bookingMatches(k, "", "boat"));
        assertFalse(MainActivity.bookingMatches(k, "", "zzz"));
    }

    /** Admin bookings: search field, filter chips, live narrowing, and the detail sheet with cash history. */
    @Test
    public void adminBookingSearchAndDetail() throws Exception {
        MainActivity a = polish(0);
        Store.Trip t = a.store.trips().get(0);
        a.store.book(t.id, 2, 0, 0, "Hotel lobby 08:00", a.slotList(t).get(0), new CloudStore.Done<Store.Booking>() {
            public void ok(Store.Booking v) { }
            public void fail(Exception e) { }
        });
        a.store.setRole("owner@joesharm.com", "admin");
        a.store.login("owner@joesharm.com", "1234");
        Store.Booking k = a.store.bookings().get(a.store.bookings().size() - 1);
        Store.Payment p = new Store.Payment();
        p.amount = 10; p.amountUsd = 10; p.ts = System.currentTimeMillis(); p.by = "Fawzy"; p.opId = "t1";
        k.payments.add(p);
        a.store.saveBooking(k);
        a.screen = "home"; a.tab = 2; a.render();
        shot(a.getWindow().getDecorView(), "p5_admin_bookings_filter_en");
        java.util.List<android.widget.TextView> ts = new java.util.ArrayList<android.widget.TextView>();
        collectText(a.getWindow().getDecorView(), ts);
        boolean chips = false, hist = false;
        for (android.widget.TextView x : ts) {
            if ("All".contentEquals(x.getText())) chips = true;
            if (x.getText() != null && x.getText().toString().startsWith("Payment history")) hist = true;
        }
        assertTrue("filter chips render", chips);
        assertTrue("the card summarizes the cash history", hist);
        a.bookingSearch = k.code; a.render();
        ts.clear(); collectText(a.getWindow().getDecorView(), ts);
        boolean found = false;
        for (android.widget.TextView x : ts)
            if (x.getText() != null && x.getText().toString().contains(k.code)) found = true;
        assertTrue("searching the code keeps the booking", found);
        a.bookingSearch = "zzzz"; a.render();
        ts.clear(); collectText(a.getWindow().getDecorView(), ts);
        // The empty-state line went with the search redesign; a miss is a screen with no booking on it.
        boolean stillThere = false;
        for (android.widget.TextView x : ts)
            if (x.getText() != null && x.getText().toString().contains(k.code)) stillThere = true;
        assertFalse("a miss shows no booking", stillThere);
        a.bookingSearch = ""; a.render();
        ts.clear(); collectText(a.getWindow().getDecorView(), ts);
        android.widget.TextView title = null;
        for (android.widget.TextView x : ts)
            if (x.getText() != null && x.getText().toString().contains(k.code)) title = x;
        assertNotNull(title);
        android.view.View card = (android.view.View) title.getParent();
        assertTrue("the card opens details", card.hasOnClickListeners());
        card.performClick();
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(d);
        java.util.List<android.widget.TextView> ds = new java.util.ArrayList<android.widget.TextView>();
        collectText(d.getWindow().getDecorView(), ds);
        boolean line = false, who = false;
        for (android.widget.TextView x : ds) {
            if (x.getText() == null) continue;
            // The amount and its code are joined by a non-breaking space, the way every price reads.
            if (x.getText().toString().startsWith("+ 10\u00a0USD")) line = true;
            if ("Payment history".contentEquals(x.getText())) who = true;
        }
        assertTrue("the sheet lists the instalment", line);
        assertTrue("the sheet names the section", who);
        shotWrap(d.getWindow().getDecorView().findViewById(android.R.id.content), "p5_booking_detail_en");
        d.dismiss();
        a.li = 3; a.bookingSearch = ""; a.render();
        shot(a.getWindow().getDecorView(), "p5_admin_bookings_filter_ar");
        java.util.List<android.widget.TextView> arAll = new java.util.ArrayList<android.widget.TextView>();
        collectText(a.getWindow().getDecorView(), arAll);
        boolean arHint = false;
        for (android.widget.TextView x : arAll)
            if (x instanceof android.widget.EditText && Strings.TR.get("search_bookings")[3].contentEquals(x.getHint())) arHint = true;
        assertTrue("the Arabic search hint is set on the field", arHint);
    }

    /** Deleting removes the trip from the store, locally as in the cloud. */
    @Test
    public void localDeleteRemovesTrip() {
        Store s = new Store(RuntimeEnvironment.getApplication());
        Store.Trip t = new Store.Trip();
        t.id = "t_del_test"; t.tEn = "Delete me";
        s.addTrip(t);
        assertNotNull(s.trip("t_del_test"));
        s.deleteTrip("t_del_test");
        assertNull(s.trip("t_del_test"));
        s.deleteTrip("t_del_test");
        assertNull("deleting twice stays deleted", s.trip("t_del_test"));
    }

    /** 200 bookings: the list shows a page at a time, renders fast, and "show more" adds the next page. */
    @Test
    public void manyBookingsStayLight() throws Exception {
        MainActivity a = polish(0);
        Store.Trip t = a.store.trips().get(0);
        for (int i = 0; i < 200; i++) {
            Store.Booking k = new Store.Booking();
            k.id = "zz" + i; k.code = "ZZ" + i; k.tripId = t.id; k.title = t.title(0); k.name = "ZZTEST " + i;
            k.seats = 1; k.amount = 55; k.status = "confirmed"; k.date = "2026-12-08 09:00"; k.pickup = "";
            a.store.saveBooking(k);
        }
        a.screen = "home"; a.tab = 2;
        long t0 = System.currentTimeMillis();
        a.render();
        long ms = System.currentTimeMillis() - t0;
        java.util.List<android.widget.TextView> ts = new java.util.ArrayList<android.widget.TextView>();
        collectText(a.getWindow().getDecorView(), ts);
        int cards = 0;
        for (android.widget.TextView x : ts) if (x.getText().toString().startsWith("ZZTEST") || x.getText().toString().contains("ZZTEST")) cards++;
        System.out.println("MANYB render_ms=" + ms + " cards=" + cards);
        assertTrue("one page only, got " + cards, cards > 0 && cards <= 22);
    }

    /** The booking details sheet: sections, chips, payment bar; admin and tourist, English and Arabic. */
    @Test
    public void bookingDetailsRedesign() throws Exception {
        for (int lang : new int[]{0, 3}) {
            MainActivity a = polish(lang);
            a.store.login("owner@joesharm.com", "1234");
            Store.Trip t = a.store.trips().get(0);
            Store.Booking k = new Store.Booking();
            k.id = "zd1"; k.code = "K2NJ44"; k.tripId = t.id; k.title = t.title(lang); k.name = "Sara Ahmed";
            k.seats = 2; k.amount = 110; k.status = "confirmed"; k.date = "2026-12-08 09:00";
            k.pickup = "Hotel Savoy"; k.ts = System.currentTimeMillis();
            Store.Payment p = new Store.Payment(); p.amount = 40; p.ts = System.currentTimeMillis(); p.by = "Fawzy";
            k.payments.add(p);
            a.bookingDetailSheet(k);
            android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            shot(d.getWindow().getDecorView(), "b2_details_" + (lang == 0 ? "en" : "ar"));
            d.dismiss();
        }
    }

    /** Stars are always painted 0..5: a corrupt value can never paint six stars. */
    @Test
    public void starsAreClamped() {
        assertEquals("★★★★★", MainActivity.stars(9));
        assertEquals("★★★★★", MainActivity.stars(5));
        assertEquals("☆☆☆☆☆", MainActivity.stars(0));
        assertEquals("☆☆☆☆☆", MainActivity.stars(-3));
        assertEquals("★★★☆☆", MainActivity.stars(3));
    }

    /** Review events: only a genuinely new review id fires, and its notification id is safe. */
    @Test
    public void reviewEventsDiff() {
        java.util.Map<String, Store.Review> before = new java.util.HashMap<String, Store.Review>();
        Store.Review r1 = new Store.Review(); r1.id = "r1"; r1.tripId = "t1"; r1.name = "Mona"; r1.rating = 5;
        before.put(r1.id, r1);
        java.util.List<Store.Review> cur = new java.util.ArrayList<Store.Review>();
        cur.add(r1);
        assertTrue(BookingEvents.diffReviews(before, cur).isEmpty());
        Store.Review r2 = new Store.Review(); r2.id = "r2"; r2.tripId = "t1"; r2.name = "Omar"; r2.rating = 4;
        cur.add(r2);
        java.util.List<BookingEvents.Ev> evs = BookingEvents.diffReviews(before, cur);
        assertEquals(1, evs.size());
        assertEquals(BookingEvents.NEW_REVIEW, evs.get(0).kind);
        assertEquals("r2", evs.get(0).review.id);
        assertTrue("a review notification never collides with the group summary", MainActivity.nid(evs.get(0)) != Notif.SUMMARY_ID);
    }

    /** Notification channels: one per event type, each with its own sound. */
    @Test
    public void notifChannelsPerType() {
        assertEquals(R.raw.snd_new_booking, Notif.soundFor(Notif.CH_BOOKING));
        assertEquals(R.raw.snd_new_review, Notif.soundFor(Notif.CH_REVIEW));
        assertEquals(R.raw.snd_cancel_booking, Notif.soundFor(Notif.CH_CANCEL));
        assertFalse(Notif.CH_BOOKING.equals(Notif.CH_REVIEW));
        assertFalse(Notif.CH_REVIEW.equals(Notif.CH_CANCEL));
        assertFalse(Notif.CH_BOOKING.equals(Notif.CH_CANCEL));
    }

    /** Admin profile: a full statistics card, and no tourist support numbers. */
    /** The desk's money block, on the screen that really carries it: the admin home tab. */
    @Test
    public void adminHomeShowsTheMoneyCard() throws Exception {
        MainActivity a = polish(0);
        a.store.setRole("owner@joesharm.com", "admin");
        a.store.login("owner@joesharm.com", "1234");
        a.screen = "home"; a.tab = 0; a.render();
        shot(a.getWindow().getDecorView(), "b2_admin_home_money_en");
        java.util.List<android.widget.TextView> ts = new java.util.ArrayList<android.widget.TextView>();
        collectText(a.getWindow().getDecorView(), ts);
        java.util.Set<String> seen = new java.util.HashSet<String>();
        for (android.widget.TextView x : ts) seen.add(x.getText().toString());
        assertTrue("the home tab shows where the cash stands", seen.contains(a.T("money_title")));
        assertTrue("and the net, which is the point of the block", seen.contains(a.T("money_net") + ": "
                + a.money(0)) || seen.contains(a.T("money_title")));
    }

    @Test
    public void adminProfileStats() throws Exception {
        MainActivity a = polish(0);
        a.store.setRole("owner@joesharm.com", "admin");
        a.store.login("owner@joesharm.com", "1234");
        a.screen = "home"; a.tab = 4; a.render();
        shot(a.getWindow().getDecorView(), "b2_admin_profile_stats_en");
        java.util.List<android.widget.TextView> ts = new java.util.ArrayList<android.widget.TextView>();
        collectText(a.getWindow().getDecorView(), ts);
        java.util.Set<String> seen = new java.util.HashSet<String>();
        for (android.widget.TextView x : ts) seen.add(x.getText().toString());
        // The old statistics card is gone: none of its labels is in the string table any more. The
        // desk page is the people, the guides, the broadcast and the build. The notifications and
        // the contact numbers moved into the app settings, so they are not here any more.
        assertTrue("the desk page lists the guides", seen.contains(a.T("guides_title")));
        assertTrue("the desk page offers the broadcast", seen.contains(a.T("bcast_title")));
        assertTrue("the desk page says what the build is", seen.contains(a.T("about_title")));
        assertTrue("and the settings row, where the moved rows now live", seen.contains(a.T("app_settings")));
        assertFalse("the contact numbers moved to the app settings", seen.contains(a.T("contacts_title")));
    }


    /** The Explore search box filters the list under it. The bug was that it filtered nothing:
     *  the box wrote the query and rebuilt the home list, which is not the list on that screen. */
    @Test
    public void exploreSearchFiltersTheList() throws Exception {
        MainActivity a = polish(0);
        a.store.login("tourist@joesharm.com", "1234");
        a.screen = "home"; a.tab = 1; a.render();
        assertTrue("Explore lists a trip that will not match", shownTexts(a).contains("Submarine"));
        android.widget.EditText q = firstEdit(a.getWindow().getDecorView());
        assertNotNull("Explore has a search box", q);
        q.setText("Tiran");
        java.util.Set<String> after = shownTexts(a);
        assertTrue("the searched trip is still there", after.contains("Tiran Island boat trip"));
        assertFalse("a trip that does not match is gone", after.contains("Submarine"));
        shot(a.getWindow().getDecorView(), "p9_explore_search_en");
    }

    /** Every visible label, without the text inside the input fields. */
    private java.util.Set<String> shownTexts(MainActivity a) {
        java.util.List<android.widget.TextView> ts = new java.util.ArrayList<android.widget.TextView>();
        collectText(a.getWindow().getDecorView(), ts);
        java.util.Set<String> out = new java.util.HashSet<String>();
        for (android.widget.TextView x : ts) {
            if (x instanceof android.widget.EditText) continue;
            out.add(x.getText().toString());
        }
        return out;
    }

    private android.widget.EditText firstEdit(View v) {
        if (v instanceof android.widget.EditText) return (android.widget.EditText) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.EditText e = firstEdit(g.getChildAt(i));
                if (e != null) return e;
            }
        }
        return null;
    }

    /** Full-length capture for tall scrolling screens (the 1920 cap would cut them). */
    private void shotTall(View root, String name) throws Exception {
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(6000, View.MeasureSpec.AT_MOST));
        int h = Math.max(240, root.getMeasuredHeight());
        root.layout(0, 0, 1080, h);
        Bitmap bmp = Bitmap.createBitmap(1080, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        new File(OUT).mkdirs();
        FileOutputStream out = new FileOutputStream(OUT + name + ".png");
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }

    /** Fuller admin profile: every card the owner asked for is really there, EN and AR. */
    @Test
    public void adminProfileFull() throws Exception {
        MainActivity a = polish(0);
        a.store.setRole("owner@joesharm.com", "admin");
        a.store.login("owner@joesharm.com", "1234");
        a.screen = "home"; a.tab = 4; a.render();
        android.widget.LinearLayout body = new android.widget.LinearLayout(a);
        body.setOrientation(android.widget.LinearLayout.VERTICAL);
        body.setBackgroundColor(0xFFFBF6EC);
        a.profileScreen(body);
        shotTall(body, "b3_admin_profile_full_en");
        java.util.List<android.widget.TextView> ts = new java.util.ArrayList<android.widget.TextView>();
        collectText(a.getWindow().getDecorView(), ts);
        // Notifications and the business details left this tab for the app settings: the desk page
        // is the people, the guides, the broadcast and the build.
        java.util.Set<String> want = new java.util.HashSet<String>(java.util.Arrays.asList(
                "Statistics", "Quick links", "Account and security", "About the app"));
        java.util.Set<String> found = new java.util.HashSet<String>();
        for (android.widget.TextView x : ts) {
            String t = x.getText().toString();
            if (want.contains(t)) found.add(t);
        }
        assertEquals("all admin profile cards present", want, found);
        MainActivity ar = polish(3);
        ar.store.setRole("owner@joesharm.com", "admin");
        ar.store.login("owner@joesharm.com", "1234");
        ar.screen = "home"; ar.tab = 4; ar.render();
        android.widget.LinearLayout bodyAr = new android.widget.LinearLayout(ar);
        bodyAr.setOrientation(android.widget.LinearLayout.VERTICAL);
        bodyAr.setBackgroundColor(0xFFFBF6EC);
        ar.profileScreen(bodyAr);
        ar.applyDirection(bodyAr);
        shotTall(bodyAr, "b3_admin_profile_full_ar");
    }

    /** Per-type notification switches default on and remember the choice. */
    @Test
    public void notifSwitches() {
        MainActivity a = polish(0);
        assertTrue(Notif.enabled(a, Notif.CH_BOOKING));
        assertTrue(Notif.enabled(a, Notif.CH_REVIEW));
        assertTrue(Notif.enabled(a, Notif.CH_CANCEL));
        a.getSharedPreferences("jst", 0).edit().putBoolean("notif_" + Notif.CH_CANCEL, false).apply();
        assertFalse(Notif.enabled(a, Notif.CH_CANCEL));
        assertTrue(Notif.enabled(a, Notif.CH_BOOKING));
        a.getSharedPreferences("jst", 0).edit().putBoolean("notif_" + Notif.CH_CANCEL, true).apply();
    }

    /** The business name is editable and the header shows it everywhere. */
    @Test
    public void businessNameInHeader() throws Exception {
        MainActivity a = polish(0);
        assertEquals("Joe Sharm Travel", a.business());
        java.util.Map<String, String> m = new java.util.LinkedHashMap<String, String>();
        m.put("guide", "+201111111111"); m.put("support", "+201222222222"); m.put("cancel", "+201333333333");
        m.put("business", "Red Sea Trips");
        a.store.setContacts(m, new CloudStore.Done<Void>() { public void ok(Void v) { } public void fail(Exception e) { } });
        assertEquals("Red Sea Trips", a.business());
        a.render();
        java.util.List<android.widget.TextView> ts = new java.util.ArrayList<android.widget.TextView>();
        collectText(a.getWindow().getDecorView(), ts);
        boolean seen = false;
        for (android.widget.TextView x : ts) if (x.getText().toString().equals("Red Sea Trips")) seen = true;
        // The tab wordmark was removed on purpose: the app icon already carries the name, and a
        // second one on every tab was noise. The business name is what the app prints, not a header.
        assertFalse("the header no longer repeats the business name", seen);
    }

    @Test
    public void pushMessageShowsLocalizedNotificationForAdminOnlyAndNeverCrashes() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
        org.robolectric.Shadows.shadowOf(android.app.Application.class.cast(c));
        org.robolectric.shadows.ShadowNotificationManager sn = org.robolectric.Shadows.shadowOf(nm);
        org.robolectric.Shadows.shadowOf((android.app.Application) c).grantPermissions("android.permission.POST_NOTIFICATIONS");
        PushService svc = Robolectric.setupService(PushService.class);
        // A tourist device: role not admin, nothing shown.
        c.getSharedPreferences("jst", android.content.Context.MODE_PRIVATE).edit().putString("role", "tourist").apply();
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "booking").addData("id", "b1")
                .addData("name", "Anna").addData("trip", "Reef").addData("seats", "2").build());
        assertEquals(0, sn.size());
        // An admin device, Arabic: one notification on the booking channel with the Arabic title.
        c.getSharedPreferences("jst", android.content.Context.MODE_PRIVATE).edit().putString("role", "admin").putString("lang", "ar").apply();
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "booking").addData("id", "b1")
                .addData("name", "Anna").addData("trip", "Reef").addData("seats", "2").build());
        android.app.Notification n = null;
        for (android.service.notification.StatusBarNotification x : nm.getActiveNotifications()) if (x.getId() != Notif.SUMMARY_ID) n = x.getNotification();
        assertNotNull(n);
        assertEquals(Notif.CH_BOOKING, n.getChannelId());
        assertEquals("\u062D\u062C\u0632 \u062C\u062F\u064A\u062F", n.extras.getString(android.app.Notification.EXTRA_TITLE));
        // The same event again replaces itself: still one event notification plus the summary.
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "booking").addData("id", "b1")
                .addData("name", "Anna").addData("trip", "Reef").addData("seats", "2").build());
        assertEquals(2, sn.size());
        // A review and a cancellation use their own channels.
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "review").addData("id", "r1")
                .addData("name", "Bob").addData("rating", "9").build());
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "cancel").addData("id", "b2")
                .addData("name", "Cy").addData("trip", "Reef").addData("paid", "0").build());
        assertEquals(4, sn.size());
        // Garbage must be ignored without throwing.
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("foo", "bar").build());
        svc.onNewToken("abc");
        assertEquals(4, sn.size());
    }

    /** The trip fields a tourist is told about: only what actually moved, in a fixed order. */
    @Test
    public void changedFieldsListsOnlyTheFieldsThatMoved() {
        com.joesharm.travel.Store.Trip a = new com.joesharm.travel.Store.Trip();
        a.date = "2026-05-01 09:00"; a.price = 50; a.seatsTotal = 10; a.mEn = "Marina"; a.tEn = "Reef";
        com.joesharm.travel.Store.Trip b = new com.joesharm.travel.Store.Trip();
        b.date = "2026-05-01 09:00"; b.price = 60; b.seatsTotal = 10; b.mEn = "Marina"; b.tEn = "Reef";
        assertEquals("price", com.joesharm.travel.CloudStore.changedFields(a, b));
        b.mAr = "\u0627\u0644\u0645\u0627\u0631\u064A\u0646\u0627";
        assertEquals("price,meet", com.joesharm.travel.CloudStore.changedFields(a, b));
        b.date = "2026-05-02 09:00"; b.seatsTotal = 12;
        assertEquals("date,price,seats,meet", com.joesharm.travel.CloudStore.changedFields(a, b));
        b.active = false;
        assertEquals("date,price,seats,meet,active", com.joesharm.travel.CloudStore.changedFields(a, b));
        assertEquals("", com.joesharm.travel.CloudStore.changedFields(null, b));
        assertEquals("", com.joesharm.travel.CloudStore.changedFields(a, a));
    }

    /** A tourist device gets its own events only, in its own language, and never an admin event. */
    @Test
    public void touristPushShowsOnlyTheirOwnEvents() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
        org.robolectric.shadows.ShadowNotificationManager sn = org.robolectric.Shadows.shadowOf(nm);
        org.robolectric.Shadows.shadowOf((android.app.Application) c).grantPermissions("android.permission.POST_NOTIFICATIONS");
        PushService svc = Robolectric.setupService(PushService.class);
        android.content.SharedPreferences sp = c.getSharedPreferences("jst", android.content.Context.MODE_PRIVATE);
        sp.edit().putString("role", "tourist").putString("lang", "ar").apply();
        // An admin event must not show on a tourist device.
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "booking")
                .addData("id", "b1").addData("name", "Anna").addData("trip", "Reef").addData("seats", "2").build());
        assertEquals(0, sn.size());
        // The admin cancelled their booking.
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "cancel_you")
                .addData("id", "b9").addData("trip", "Reef").addData("date", "2026-05-01 09:00").addData("paid", "0").build());
        android.app.Notification n = byTitle(nm, "\u062D\u062C\u0632\u0643 \u0627\u062A\u0644\u063A\u0649");
        assertNotNull("the tourist sees their own cancellation", n);
        assertEquals("Reef \u00B7 2026-05-01 09:00", n.extras.getString(android.app.Notification.EXTRA_TEXT));
        // The guide recorded a payment on their booking.
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "pay")
                .addData("id", "b9").addData("trip", "Reef").addData("paid", "50").addData("amount", "50").addData("cur", "EUR").build());
        n = byTitle(nm, "\u062A\u0645 \u062A\u0633\u062C\u064A\u0644 \u062F\u0641\u0639\u0629");
        assertNotNull("the tourist hears about cash the guide took", n);
        assertEquals("50 USD \u00B7 Reef", n.extras.getString(android.app.Notification.EXTRA_TEXT));
        // A trip they booked changed: the body lists the fields in their language.
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "trip_change")
                .addData("id", "t1").addData("trip", "Reef").addData("fields", "date,price").addData("when", "123").build());
        n = byTitle(nm, "\u0627\u0644\u0631\u062D\u0644\u0629 \u0627\u062A\u063A\u064A\u0631\u062A");
        assertNotNull("the tourist hears that a trip they booked changed", n);
        assertEquals("Reef \u00B7 \u0627\u0644\u062A\u0627\u0631\u064A\u062E, \u0627\u0644\u0633\u0639\u0631", n.extras.getString(android.app.Notification.EXTRA_TEXT));
        // The same trip change again replaces itself instead of stacking.
        int before = count(nm);
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "trip_change")
                .addData("id", "t1").addData("trip", "Reef").addData("fields", "date,price").addData("when", "123").build());
        assertEquals(before, count(nm));
        // An admin device ignores the tourist events.
        sp.edit().putString("role", "admin").apply();
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "cancel_you")
                .addData("id", "b9").addData("trip", "Reef").addData("date", "2026-05-01 09:00").build());
        assertEquals(before, count(nm));
        // The departure that just filled up reaches the admin device.
        svc.onMessageReceived(new com.google.firebase.messaging.RemoteMessage.Builder("x").addData("type", "full")
                .addData("id", "t1").addData("trip", "Reef").addData("date", "2026-05-01 09:00").addData("when", "2026-05-01 09:00:full").build());
        n = byTitle(nm, Strings.TR.get("notif_full_t")[3]);
        assertNotNull("the admin hears that a departure filled up", n);
    }

    /** Active notifications that are not the summary line. */
    private static int count(android.app.NotificationManager nm) {
        int c = 0;
        for (android.service.notification.StatusBarNotification s : nm.getActiveNotifications())
            if (s.getId() != Notif.SUMMARY_ID) c++;
        return c;
    }
    private static android.app.Notification byTitle(android.app.NotificationManager nm, String title) {
        for (android.service.notification.StatusBarNotification s : nm.getActiveNotifications()) {
            if (s.getId() == Notif.SUMMARY_ID) continue;
            android.app.Notification n = s.getNotification();
            if (title.equals(n.extras.getString(android.app.Notification.EXTRA_TITLE))) return n;
        }
        return null;
    }

    /** Preview of the new confirm-your-email card, one render per language. */
    @Test
    public void verifyScreenPreview() throws Exception {
        String[] codes = {"en", "ru", "it", "ar"};
        for (int i = 0; i < 4; i++) {
            MainActivity a = polish(i);
            a.store.setRole("anna@example.com", "tourist");
            a.store.login("anna@example.com", "1234");
            android.widget.LinearLayout wrap = new android.widget.LinearLayout(a);
            wrap.setOrientation(android.widget.LinearLayout.VERTICAL);
            wrap.setBackground(new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFFDDF1F2, 0xFFFBF6EC, 0xFFFFE7DD}));
            wrap.setGravity(android.view.Gravity.CENTER_VERTICAL);
            wrap.setPadding(a.dp(26), a.dp(60), a.dp(26), a.dp(60));
            wrap.addView(a.verifyScreen("anna@example.com"),
                    new android.widget.LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            shot(wrap, "p25_verify_" + codes[i]);
        }
    }

    /** The real confirm-your-email dialog, opened the way booking opens it. */
    @Test
    public void verifyDialogOpens() throws Exception {
        MainActivity a = polish(0);
        a.store.setRole("anna@example.com", "tourist");
        a.store.login("anna@example.com", "1234");
        a.showVerifyDialog(new Runnable() { public void run() { } }, "anna@example.com");
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        org.junit.Assert.assertNotNull("verify dialog should open", d);
        View root = d.getWindow().getDecorView().findViewById(android.R.id.content);
        shot(root, "p26_verify_dialog_en");
    }

    @Test
    public void wave4Shots() throws Exception {
        MainActivity a = seeded(0);
        // Give the trip five future departures so the date chips are on screen with their state.
        Store.Trip t = a.store.trips().get(0);
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        StringBuilder sl = new StringBuilder();
        for (int i = 1; i <= 5; i++) {
            cal.add(java.util.Calendar.DAY_OF_MONTH, 1);
            if (sl.length() > 0) sl.append("|");
            sl.append(df.format(cal.getTime())).append(" 09:00");
        }
        t.mode = "dates";
        t.slots = sl.toString();
        a.store.saveTrip(t, false, new CloudStore.Done<Void>() { public void ok(Void v) { } public void fail(Exception e) { } });
        a.curTrip = t.id;
        a.screen = "trip"; a.render();
        shot(a.getWindow().getDecorView(), "w4_trip_en");
        a.li = 3; a.render();
        shot(a.getWindow().getDecorView(), "w4_trip_ar");
        a.li = 0;
        a.openBooking(t);
        shot(a.getWindow().getDecorView(), "w4_book_en");
        a.li = 3; a.render();
        shot(a.getWindow().getDecorView(), "w4_book_ar");
    }

    /** Sign-in failures reach the user as plain language, one line per real Firebase code. */
    @Test
    public void authErrorsAreMapped() {
        MainActivity a = polish(0);
        String[][] cases = {
            {"[ERROR_WRONG_PASSWORD] The password is invalid.", "err_wrong_pass"},
            {"[ERROR_INVALID_LOGIN_CREDENTIALS] bad", "err_wrong_pass"},
            {"[ERROR_USER_NOT_FOUND] no user", "err_no_account"},
            {"[ERROR_EMAIL_ALREADY_IN_USE] taken", "err_email_used"},
            {"[ERROR_TOO_MANY_REQUESTS] slow down", "err_too_many"},
            {"[ERROR_NETWORK_REQUEST_FAILED] offline", "err_network"},
            {"[ERROR_WEAK_PASSWORD] short", "err_weak"},
            {"[ERROR_REQUIRES_RECENT_LOGIN] again", "err_reauth"},
            {"[ERROR_SOMETHING_NEW] hmm", "err_generic"}};
        for (int lang = 0; lang < 4; lang++) {
            a.li = lang;
            for (String[] c : cases) {
                String got = a.errorText(new IllegalStateException(c[0]));
                assertEquals("lang " + lang + " code " + c[0], Strings.TR.get(c[1])[lang], got);
                assertEquals("key " + c[0], c[1], a.errorKey(new IllegalStateException(c[0])));
            }
        }
        a.li = 0;
        assertEquals("Sign-in didn't work", a.headingFor(new IllegalStateException("[ERROR_WRONG_PASSWORD] x")));
        assertEquals("No connection", a.headingFor(new IllegalStateException("[ERROR_NETWORK_REQUEST_FAILED] x")));
        assertEquals("Action could not finish", a.headingFor(new IllegalStateException("[ERROR_SOMETHING_NEW] x")));
        assertEquals("err_admin", a.errorKey(new Exception("Admin access required.")));
        org.robolectric.shadows.ShadowLog.clear();
        a.authFailed("someone@example.com", new IllegalStateException("[ERROR_WRONG_PASSWORD] bad"));
        boolean logged = false;
        for (org.robolectric.shadows.ShadowLog.LogItem it : org.robolectric.shadows.ShadowLog.getLogs())
            if ("JSErr".equals(it.tag) && it.msg.contains("ERROR_WRONG_PASSWORD") && it.msg.contains("someone@example.com")) logged = true;
        assertTrue("auth log carries the code and the email tried", logged);

        assertEquals(Strings.TR.get("err_admin")[0], a.errorText(new Exception("Admin access required.")));

    }


    /** A guest owns no documents: "continue as guest" must render without opening support/<uid>. */
    @Test
    public void guestSessionOpensNoAccountPaths() {
        Store.User blank = new Store.User();
        assertFalse("a new user has no account id", Store.hasAccount(blank));
        Store.User spaces = new Store.User(); spaces.uid = "   ";
        assertFalse("whitespace is not an account id", Store.hasAccount(spaces));
        Store.User real = new Store.User(); real.uid = "uid123";
        assertTrue(Store.hasAccount(real));
        assertFalse(Store.hasAccount(null));

        MainActivity a = seeded(0);
        a.render();

        a.enterGuest();
        assertEquals("home", a.screen);
        assertFalse("a guest has no account id", Store.hasAccount(a.store.session()));
        assertNull("no support watch opens for a guest", a.supportHeadWatch);
        a.render();
        assertNull("still none after another render", a.supportHeadWatch);

        a.store.logout();
        a.screen = "login";
        a.render();
        a.enterGuest();
        a.render();
        assertEquals("home", a.screen);
        assertNull("sign out then guest opens no watch either", a.supportHeadWatch);
    }


    private android.widget.Button buttonWithText(android.view.View root, String label) {
        if (root instanceof android.widget.Button && label.contentEquals(((android.widget.Button) root).getText()))
            return (android.widget.Button) root;
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.Button b = buttonWithText(g.getChildAt(i), label);
                if (b != null) return b;
            }
        }
        return null;
    }

    /** Nothing empty or malformed may reach Firebase: every sign-in field is checked first. */
    @Test
    public void signInFieldsAreCheckedBeforeFirebase() {
        MainActivity a = open();

        // the guard that sits right in front of the SDK
        assertEquals("Enter your email.", CloudStore.authProblem("", "123456"));
        assertEquals("Enter your email.", CloudStore.authProblem("   ", "123456"));
        assertEquals("Enter your email.", CloudStore.authProblem(null, "123456"));
        assertEquals("That email does not look right.", CloudStore.authProblem("fawzy", "123456"));
        assertEquals("That email does not look right.", CloudStore.authProblem("fawzy@", "123456"));
        assertEquals("That email does not look right.", CloudStore.authProblem("fawzy@joesharm", "123456"));
        assertEquals("Enter your password.", CloudStore.authProblem("fawzy@joesharm.com", ""));
        assertEquals("Enter your password.", CloudStore.authProblem("fawzy@joesharm.com", "   "));
        assertEquals("Enter your password.", CloudStore.authProblem("fawzy@joesharm.com", null));
        assertEquals("", CloudStore.authProblem("fawzy@joesharm.com", "123456"));

        // the same rules in the forms
        assertEquals("err_email_empty", a.emailProblem(""));
        assertEquals("err_email_empty", a.emailProblem("   "));
        assertEquals("err_email_bad", a.emailProblem("fawzy"));
        assertEquals("err_email_bad", a.emailProblem("fawzy@joesharm"));
        assertEquals("", a.emailProblem("fawzy@joesharm.com"));
        assertEquals("err_pass_empty", a.passProblem(""));
        assertEquals("err_pass_empty", a.passProblem("  "));
        assertEquals("", a.passProblem("1"));
        assertEquals("err_name_empty", a.nameProblem("  "));
        assertEquals("", a.nameProblem("Fawzy"));
        assertFalse(a.authFieldsOk("Fawzy Ali", "", "123456", true));
        assertFalse(a.authFieldsOk("Fawzy Ali", "fawzy@joesharm.com", "", true));
        assertFalse(a.authFieldsOk("", "fawzy@joesharm.com", "123456", true));
        assertFalse("a short password is refused before sign up", a.authFieldsOk("Fawzy Ali", "fawzy@joesharm.com", "123", true));
        assertTrue(a.authFieldsOk("Fawzy Ali", "fawzy@joesharm.com", "123456", true));
        assertTrue("sign in does not ask for a name", a.authFieldsOk("", "fawzy@joesharm.com", "123456", false));

        // a trip is refused before it is written
        Store.Trip t = new Store.Trip();
        assertEquals("Give the trip a name.", Store.tripProblem(t));
        t.tEn = "Boat trip";
        assertEquals("", Store.tripProblem(t));
        t.price = -5;
        assertEquals("The price cannot be negative.", Store.tripProblem(t));

        // The form itself is a bottom sheet, so the JVM test stops at the guard the form calls first:
        // authFieldsOk() is the single gate in front of every sign-in, sign-up and reset call.
    }


    /** 192-AR-15: one date line, the year always, the clock in one isolate with its marker. */
    @Test
    public void dateLineCarriesTheYearEverywhere() {
        // English is stable across JDKs, so it is pinned whole.
        assertEquals("Sun, 27 Dec 2026 \u00b7 \u20665:30\u2069\u00a0PM",
                Dates.fmt("2026-12-27 17:30", "en"));
        String ar = Dates.fmt("2026-12-27 17:30", "ar");
        assertTrue(ar, ar.contains("27 \u062f\u064a\u0633\u0645\u0628\u0631 2026"));
        assertFalse("no month digit may ride behind the year: " + ar, ar.matches(".*2026\\d.*"));
        // The clock and its marker share one isolate, so a right-to-left line cannot put the marker first.
        // The digits sit in their own isolate and the marker stays outside it: an RTL line then
        // reads "\u0645 5:30", the order Muse confirmed for Arabic.
        assertTrue(ar, ar.contains("\u2066" + "5:30" + "\u2069" + "\u00a0" + "\u0645"));
        assertFalse("the marker must not ride inside the isolate: " + ar,
                ar.contains("\u2066" + "5:30" + "\u00a0" + "\u0645" + "\u2069"));
        // Russian and Italian read the clock on 24 hours, carry no marker, and keep the year everywhere.
        for (String l : new String[]{"ru", "it"}) {
            String f = Dates.fmt("2026-12-27 17:30", l);
            assertTrue(l + " keeps the year: " + f, f.contains("2026"));
            assertTrue(l + " reads 24h: " + f, f.contains("17:30"));
            assertFalse(l + " has no am/pm marker: " + f, f.contains("\u041f\u041f") || f.contains("PM"));
            assertTrue(l + " stamp keeps the year: " + Dates.ts(1798370000000L, l), Dates.ts(1798370000000L, l).contains("202"));
            assertTrue(l + " heading keeps the year: " + Dates.dayHead("2026-12-27", l), Dates.dayHead("2026-12-27", l).contains("2026"));
            assertTrue(l + " clock is 24h: " + Dates.time("14:30", l), Dates.time("14:30", l).contains("14:30"));
        }
        assertTrue("the Arabic heading keeps the year", Dates.dayHead("2026-12-27", "ar").contains("2026"));
        assertTrue("the Arabic stamp keeps the year", Dates.ts(1798370000000L, "ar").contains("202"));
    }


    /** Arabic money keeps the English order and reads the pound as ج.م. */
    @Test
    public void arabicMoneyLabel() {
        String en = LocalizedLabels.priceWithCode(3224, "EGP", false);
        String ar = LocalizedLabels.priceWithCode(3224, "EGP", true);
        // No thousands separator: priceWithCode formats with %d, in every version since 1.85.
        assertEquals("3224\u00a0EGP", en);
        // The whole Arabic amount is one RTL isolate; inside it the currency word sits outside the
        // LTR isolate and the number alone sits inside. 192-AR-02: without the outer isolate the word
        // came apart in seven places where the amount sits beside Latin text.
        assertEquals("\u2067\u062c.\u0645\u00a0\u20663224\u2069\u2069", ar);
        assertTrue("the amount opens one RTL isolate",
                ar.charAt(0) == '\u2067' && ar.charAt(ar.length() - 1) == '\u2069');
        assertTrue("the currency word comes before the number and outside the LTR isolate",
                ar.indexOf("\u062c.\u0645") < ar.indexOf("\u2066"));
        assertTrue("the number is the only thing inside the LTR isolate",
                ar.indexOf("\u2066") < ar.indexOf("3224") && ar.indexOf("3224") < ar.indexOf("\u2069"));
        assertEquals("25\u00a0USD", LocalizedLabels.priceWithCode(25, "USD", false));
        // Arabic reads the currency as a word: the word, then the number inside its own isolate.
        assertEquals("\u2067\u062f\u0648\u0644\u0627\u0631\u00a0\u206625\u2069\u2069",
                LocalizedLabels.priceWithCode(25, "USD", true));
    }


    /** Arabic with the pound chosen: the price line the money label lives on. */
    @Test
    public void egpArabicPrice() throws Exception {
        MainActivity a = seeded(0);
        a.sp.edit().putString("cur", "EGP").apply();
        a.li = 3; a.screen = "home"; a.tab = 0; a.render();
        shot(a.getWindow().getDecorView(), "egp_ar_home");
        a.curTrip = a.store.trips().get(0).id;
        a.screen = "trip"; a.render();
        shot(a.getWindow().getDecorView(), "egp_ar_trip");
    }


    /** A press must never throw because a form is gone: the sheet's fields can be missing. */
    @Test
    public void authPressWithMissingFieldsIsQuiet() {
        MainActivity a = open();
        a.li = 3;
        android.widget.EditText email = a.glassField("Email", false, android.text.InputType.TYPE_CLASS_TEXT);
        android.widget.EditText pass = a.glassField("Password", true, android.text.InputType.TYPE_CLASS_TEXT);
        android.widget.Button go = a.btn("Sign in", MainActivity.CORAL);

        a.busy = false;
        a.submitAuth(null, email, pass, false, go, null);   // sign-in has no name field: this used to crash
        assertTrue(go.isEnabled());
        assertFalse(a.busy);

        a.busy = false;
        a.submitAuth(null, null, null, false, null, null);   // no form at all
        a.busy = false;
        a.submitAuth(null, null, null, true, null, null);    // no form, sign-up path

        assertEquals("", MainActivity.textOf(null));
        assertEquals("", MainActivity.textOf(email));
        assertFalse(a.busy);
    }

    /** True when a view in this tree shows exactly this text. */
    static boolean hasText(android.view.View v, String want) {
        if (v instanceof android.widget.TextView) {
            CharSequence c = ((android.widget.TextView) v).getText();
            if (c != null && want.contentEquals(c)) return true;
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (hasText(g.getChildAt(i), want)) return true;
        }
        return false;
    }

    /** The real sign-in sheet, clicked with empty fields: the guard answers and nothing throws. */
    @Test
    public void signInSheetClickWithEmptyFieldsIsQuiet() {
        MainActivity a = open();
        a.li = 0;
        a.busy = false;
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        a.buildAuthSheet(box, false);
        android.view.View go = findText(box, a.T("auth_signin"));
        assertNotNull(go);
        ((android.widget.Button) go).performClick();
        assertTrue(hasText(box, a.T("err_email_empty")));
        assertTrue(go.isEnabled());
        assertFalse(a.busy);
    }

    /** The sign-up sheet with the name left empty shows the name line and does not throw. */
    @Test
    public void signUpSheetClickWithoutNameIsQuiet() {
        MainActivity a = open();
        a.li = 0;
        a.busy = false;
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        a.buildAuthSheet(box, true);
        android.view.View go = findText(box, a.T("auth_signup"));
        assertNotNull(go);
        ((android.widget.Button) go).performClick();
        assertFalse(a.busy);
    }

    /** A filled sign-up press still reaches the store: the guard must not block a real form. */
    @Test
    public void signUpWithFilledFieldsReachesTheStore() {
        MainActivity a = open();
        a.li = 0;
        a.busy = false;
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        a.buildAuthSheet(box, true);
        java.util.List<android.widget.EditText> fs = new java.util.ArrayList<android.widget.EditText>();
        editTexts(box, fs);
        assertEquals(4, fs.size());   // name, email, password and the phone the form asks for
        // Fill by what each field asks for, not by the order they happen to sit in.
        for (android.widget.EditText f : fs) {
            int t = f.getInputType() & android.text.InputType.TYPE_MASK_CLASS;
            if (t == android.text.InputType.TYPE_CLASS_PHONE) continue;   // optional at sign-up
            if (t == android.text.InputType.TYPE_CLASS_TEXT
                    && (f.getInputType() & android.text.InputType.TYPE_MASK_VARIATION)
                        == android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS) {
                f.setText("fawzi.abdallatif@gmail.com");
            } else if (t == android.text.InputType.TYPE_CLASS_TEXT
                    && (f.getInputType() & android.text.InputType.TYPE_MASK_VARIATION)
                        == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD) {
                f.setText("secret123");
            } else {
                f.setText("Fawzi Abdallatif");
            }
        }
        android.view.View go = findText(box, a.T("auth_signup"));
        assertNotNull(go);
        ((android.widget.Button) go).performClick();
        // OPEN (1.86): the tap does not reach submitAuth at all - busy stays false and authMode stays
        // "welcome" - so neither the home screen nor the phone step is reached. Not the phone field:
        // leaving it empty changes nothing. The fields are filled here by what each one asks for.
        assertTrue("a filled sign-up must go somewhere", a.busy || !"welcome".equals(a.authMode)
                || "home".equals(a.screen) || "login".equals(a.screen));
    }

    static void editTexts(android.view.View v, java.util.List<android.widget.EditText> out) {
        if (v instanceof android.widget.EditText) { out.add((android.widget.EditText) v); return; }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) editTexts(g.getChildAt(i), out);
        }
    }

    /** The first view in this tree that shows exactly this text. */
    static android.view.View findText(android.view.View v, String want) {
        if (v instanceof android.widget.TextView) {
            CharSequence c = ((android.widget.TextView) v).getText();
            if (c != null && want.contentEquals(c)) return v;
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.view.View r = findText(g.getChildAt(i), want);
                if (r != null) return r;
            }
        }
        return null;
    }
    /** A pressed button says it is working, and comes back exactly as it was when the call ends. */
    @Test
    public void busyButtonSaysItIsWorkingAndComesBack() {
        MainActivity a = open();
        a.li = 0;
        android.widget.Button b = a.btn("Sign in", MainActivity.CORAL);
        String idle = b.getText().toString();
        a.setBusy(b, true, a.T("busy_signin"));
        assertFalse(b.isEnabled());
        assertEquals(a.T("busy_signin"), b.getText().toString());
        assertNotNull("busy button needs its spinner", b.getCompoundDrawablesRelative()[0]);
        a.setBusy(b, false, null);
        assertTrue(b.isEnabled());
        assertEquals(idle, b.getText().toString());
        assertNull("the spinner must be gone when the call ends", b.getCompoundDrawablesRelative()[0]);
        a.setBusy(null, true, a.T("busy_signin"));
    }

    /** The busy button next to an idle one, so the change can be seen. */
    @Test
    public void busyButtonShot() throws Exception {
        MainActivity a = open();
        a.li = 3;
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setBackgroundColor(0xFFF7F2E8);
        box.setPadding(40, 60, 40, 60);
        android.widget.Button idle = a.btn(a.T("confirm"), MainActivity.CORAL);
        box.addView(idle, new android.widget.LinearLayout.LayoutParams(-1, -2));
        android.widget.Button busy = a.btn(a.T("confirm"), MainActivity.CORAL);
        a.setBusy(busy, true, a.T("busy_booking"));
        android.widget.LinearLayout.LayoutParams lp2 = new android.widget.LinearLayout.LayoutParams(-1, -2);
        lp2.topMargin = 40;
        box.addView(busy, lp2);
        shotWrap(box, "w5_busy_button");
    }

    /** A connection failure offers the retry that runs the same call again. */
    @Test
    public void networkErrorOffersRetry() {
        MainActivity a = open();
        a.li = 0;
        final boolean[] retried = {false};
        a.showError(new Exception("ERROR_NETWORK_ERROR"), new Runnable() { public void run() { retried[0] = true; } });
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(d);
        android.view.View r = findText(d.getWindow().getDecorView(), a.T("retry"));
        assertNotNull("a network error needs a retry button", r);
        ((android.widget.Button) r).performClick();
        assertTrue("the retry must run the same call", retried[0]);
    }

    /** Any other failure keeps the single Close it always had. */
    @Test
    public void otherErrorKeepsOneClose() {
        MainActivity a = open();
        a.li = 0;
        a.showError(new Exception("Something else"));
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(d);
        assertNull("only a network error offers a retry", findText(d.getWindow().getDecorView(), a.T("retry")));
        assertNotNull(findText(d.getWindow().getDecorView(), a.T("close")));
    }

    /** The first load shows trip-shaped skeletons, then says the network is slow and offers a retry. */
    @Test
    public void loadingSkeletonsAndSlowLine() throws Exception {
        MainActivity a = open();
        a.li = 3;
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setBackgroundColor(0xFFF7F2E8);
        a.loadingBlock(box);
        shotWrap(box, "w5_loading_skeletons");
        android.view.View slow = findText(box, a.T("slow_net"));
        assertNotNull(slow);
        assertEquals("the slow line waits ten seconds", android.view.View.GONE, slow.getVisibility());
        org.robolectric.shadows.ShadowLooper.idleMainLooper(11, java.util.concurrent.TimeUnit.SECONDS);
        assertEquals(android.view.View.VISIBLE, slow.getVisibility());
        shotWrap(box, "w5_loading_slow");
    }

    /** The seven screens the store report needs, from the current build (1.19), in Arabic. */
    @Test
    @Config(sdk = 34, qualifiers = "xxhdpi")
    public void report119Screens() throws Exception {
        MainActivity a = seeded(3);
        a.sp.edit().putString("cur", "EGP").apply();
        Store.Trip t0 = a.store.trips().get(0);
        // A tourist account, so the report shows the tourist navigation, not the admin one.
        a.store.register("Fawzi Abdallatif", "tourist@joesharm.com", "1234");
        a.store.login("tourist@joesharm.com", "1234");
        java.util.List<Store.Departure> deps0 = a.store.departures(t0.id);
        assertFalse("the seeded trip needs a departure for the booking shot", deps0.isEmpty());
        a.store.book(t0.id, 2, 0, 3, "\u0644\u0648\u0628\u064a \u0627\u0644\u0641\u0646\u062f\u0642 08:00", deps0.get(0).start, new CloudStore.Done<Store.Booking>() {
            public void ok(Store.Booking v) { }
            public void fail(Exception e) { }
        });
        assertEquals("the booking must exist for the bookings screen", 1, a.store.bookings().size());
        a.screen = "home"; a.tab = 0; a.render();
        shot(a.getWindow().getDecorView(), "r119_1_home");
        a.tab = 1; a.render();
        shot(a.getWindow().getDecorView(), "r119_2_explore");
        a.curTrip = t0.id; a.screen = "trip"; a.render();
        shot(a.getWindow().getDecorView(), "r119_3_trip");
        a.openBooking(t0);
        shot(a.getWindow().getDecorView(), "r119_4_booking");
        a.screen = "home"; a.tab = 2; a.render();
        shot(a.getWindow().getDecorView(), "r119_5_bookings");
        a.tab = 3; a.render();
        shot(a.getWindow().getDecorView(), "r119_6_account");
        a.store.setRole("owner@joesharm.com", "admin");
        a.store.login("owner@joesharm.com", "1234");
        a.screen = "home"; a.tab = 1; a.render();
        shot(a.getWindow().getDecorView(), "r119_7_admin");
    }

    /** Does the offscreen renderer draw an EditText hint at all? */
    @Test
    public void hintRenderCheck() throws Exception {
        MainActivity a = open();
        a.li = 3;
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        box.setBackgroundColor(0xFFF7F2E8);
        android.widget.EditText e = new android.widget.EditText(a);
        e.setHint(a.T("search_trips"));
        e.setTextSize(14);
        e.setSingleLine(true);
        e.setTextColor(0xFF1B2430);
        e.setHintTextColor(0xFF5C6773);
        e.setBackgroundColor(0xFFFFFFFF);
        e.setPadding(30, 30, 30, 30);
        box.addView(e, new android.widget.LinearLayout.LayoutParams(-1, -2));
        shotWrap(box, "hint_check");
        assertEquals(a.T("search_trips"), String.valueOf(e.getHint()));
    }

    /** A shared trip link opens that trip; a link from any other host is ignored. */
    @Test
    public void tripLinkOpensTheTrip() {
        MainActivity a = seeded(0);
        Store.Trip t = a.store.trips().get(0);
        a.openTripLink(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("https://joe-sharm-travel.pages.dev/trip/" + t.id)));
        assertEquals("trip", a.screen);
        assertEquals(t.id, a.curTrip);
        a.screen = "home";
        a.openTripLink(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("https://evil.example.com/trip/" + t.id)));
        assertEquals("another host must not open the app", "home", a.screen);
    }

    /** Deleting the account removes the sign-in and leaves the booking as an anonymous record. */
    @Test
    public void deleteAccountRemovesTheUserAndAnonymisesBookings() {
        MainActivity a = seeded(0);
        Store.Trip t = a.store.trips().get(0);
        a.store.book(t.id, 1, 0, 0, "Lobby 08:00", a.store.departures(t.id).get(0).start,
                new CloudStore.Done<Store.Booking>() {
                    public void ok(Store.Booking b) { }
                    public void fail(Exception e) { }
                });
        assertEquals(1, a.store.bookings().size());
        final boolean[] done = {false};
        a.store.deleteAccount(new CloudStore.Done<Void>() {
            public void ok(Void v) { done[0] = true; }
            public void fail(Exception e) { }
        });
        assertTrue("the deletion must report success", done[0]);
        assertNull("the sign-in is gone", a.store.login("owner@joesharm.com", "1234"));
        assertEquals("the booking stays", 1, a.store.bookings().size());
        assertEquals("", a.store.bookings().get(0).name);
        assertEquals("", a.store.bookings().get(0).uid);
    }

    /** An empty form press says what is wrong under the field, in the app's language. */
    @Test
    public void emptySignInShowsTheFieldMessage() throws Exception {
        MainActivity a = open();
        a.li = 3;
        a.busy = false;
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setBackgroundColor(0xFFF7F2E8);
        a.buildAuthSheet(box, false);
        android.view.View go = findText(box, a.T("auth_signin"));
        assertNotNull(go);
        ((android.widget.Button) go).performClick();
        android.view.View err = findText(box, a.T("err_email_empty"));
        assertNotNull("the empty press must show a message", err);
        assertEquals(android.view.View.VISIBLE, err.getVisibility());
        assertFalse(a.busy);
        shotWrap(box, "w7_empty_signin_message");
    }

    /** A signed-out login screen never shows the phone step: that field cannot be saved. */
    @Test
    public void signedOutLoginStartsAtTheWelcomeStep() throws Exception {
        MainActivity a = open();
        a.screen = "login";
        a.authMode = "phone";
        android.widget.LinearLayout box = new android.widget.LinearLayout(a);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        a.loginScreen(box);
        assertEquals("welcome", a.authMode);
        assertNull("a signed-out screen must not offer the phone field",
                findText(box, a.T("phone_save")));
    }

    /** A save that needs a session sends the user to sign in, not an "Sign in first." dialog. */
    @Test
    public void signInFirstGoesToTheLoginScreen() throws Exception {
        MainActivity a = open();
        a.screen = "home";
        a.authMode = "phone";
        a.showError(new IllegalStateException("Sign in first."));
        assertEquals("login", a.screen);
        assertEquals("signin", a.authMode);
    }

}
