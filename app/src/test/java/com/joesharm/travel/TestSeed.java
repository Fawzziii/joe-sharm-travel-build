package com.joesharm.travel;

/**
 * Test-only fixtures. The app itself ships no demo data any more, so the sample trips the tests
 * build on live here, in the test source set, and never reach the APK.
 */
final class TestSeed {
    private TestSeed() { }

    static void seed(Store s, String companyId) {
        if (!s.isEmpty()) return;
        for (Store.Trip t : DemoData.trips(companyId)) s.addTrip(t);
    }

    static void seed(TrialStore s, String companyId) {
        if (!s.isEmpty()) return;
        CloudStore.Done<Void> done = new CloudStore.Done<Void>() {
            public void ok(Void x) { }
            public void fail(Exception e) { throw new RuntimeException(e); }
        };
        for (Store.Trip t : DemoData.trips(companyId)) s.addTrip(t, done);
    }
}
