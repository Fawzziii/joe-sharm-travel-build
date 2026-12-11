package com.joesharm.travel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What changed between two snapshots of the bookings list. The app has no server, so
 * notifications come from the Firestore listeners every signed-in device already runs:
 * the admin's phone sees new and cancelled bookings, the tourist's phone sees payments
 * the admin recorded.
 */
final class BookingEvents {

    static final int NEW_BOOKING = 1;
    static final int CANCELLED = 2;
    static final int PAYMENT = 3;
    static final int NEW_REVIEW = 4;
    /** One message the admin sent to every phone. */
    static final int BROADCAST = 5;
    /** The admin moved a booking to another departure of the same trip. */
    static final int MOVED = 6;

    static final class Ev {
        final int kind;
        final Store.Booking booking; // null on review events
        final Store.Review review;   // null on booking events
        final String bcastId, bcastTitle, bcastBody;
        Ev(int kind, Store.Booking b) { this.kind = kind; this.booking = b; this.review = null;
            this.bcastId = ""; this.bcastTitle = ""; this.bcastBody = ""; }
        Ev(int kind, Store.Review r) { this.kind = kind; this.booking = null; this.review = r;
            this.bcastId = ""; this.bcastTitle = ""; this.bcastBody = ""; }
        Ev(String id, String title, String body) { this.kind = BROADCAST; this.booking = null;
            this.review = null; this.bcastId = id; this.bcastTitle = title; this.bcastBody = body; }
    }

    /**
     * Events that take the previously seen bookings to the current list. Both maps are
     * keyed by booking id. Pure: no Android, no clock, so unit tests cover it fully.
     */
    static List<Ev> diff(Map<String, Store.Booking> before, List<Store.Booking> cur) {
        List<Ev> out = new ArrayList<Ev>();
        for (Store.Booking b : cur) {
            Store.Booking old = before.get(b.id);
            if (old == null) {
                out.add(new Ev(NEW_BOOKING, b));
                continue;
            }
            if (!"cancelled".equals(old.status) && "cancelled".equals(b.status))
                out.add(new Ev(CANCELLED, b));
            if (b.paidTotal() > old.paidTotal())
                out.add(new Ev(PAYMENT, b));
            if ("confirmed".equals(old.status) && "confirmed".equals(b.status)
                    && old.date != null && !old.date.equals(b.date))
                out.add(new Ev(MOVED, b));
        }
        return out;
    }

    /** New reviews are events too: an id that was not in the previous snapshot just arrived. */
    static List<Ev> diffReviews(Map<String, Store.Review> before, List<Store.Review> cur) {
        List<Ev> out = new ArrayList<Ev>();
        for (Store.Review r : cur) if (!before.containsKey(r.id)) out.add(new Ev(NEW_REVIEW, r));
        return out;
    }
}

