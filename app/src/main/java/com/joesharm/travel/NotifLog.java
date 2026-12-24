package com.joesharm.travel;

import java.util.HashMap;
import java.util.Map;

/**
 * Writes the in-app notification log from the events the app already sees while it is open.
 *
 * TEMPORARY - the final writer is the worker, in 1.72. Every row is written here and nowhere
 * else, so retiring this is one deleted call in bookingNotification() and this file. The row it
 * writes carries the same titleKey and args the worker will write, so the shape does not change
 * when the writer does.
 *
 * One event is one row: the document id IS the dedupe key (type|refId|bucket), and the write is a
 * merge set, so a second writer on the same event replaces the row instead of adding another.
 */
final class NotifLog {

    private NotifLog() { }

    static void fromEvent(MainActivity m, BookingEvents.Ev ev) {
        if (m == null || ev == null || m.store == null || m.store.cloud == null) return;
        Store.User me = m.store.session();
        if (me == null) return;
        boolean admin = m.adminUi();
        String bucket = bucket();

        if (ev.kind == BookingEvents.BROADCAST) {
            Map<String,Object> args = new HashMap<String,Object>();
            args.put("trip", ev.bcastTitle == null ? "" : ev.bcastTitle);
            row(m, "bcast", ev.bcastId, "notif_bcast_t", args, "bcast|" + ev.bcastId + "|" + bucket);
            return;
        }
        if (ev.kind == BookingEvents.NEW_REVIEW) {
            if (!admin) return;
            Store.Review r = ev.review;
            Store.Trip rt = m.store.trip(r.tripId);
            Map<String,Object> args = new HashMap<String,Object>();
            args.put("name", r.name);
            args.put("trip", rt == null ? "" : rt.title(m.li));
            row(m, "review", r.id, "notif_review_t", args, "review|" + r.id + "|" + bucket);
            return;
        }
        Store.Booking b = ev.booking;
        if (b == null) return;
        Store.Trip t = m.store.trip(b.tripId);
        String tripTitle = t == null ? b.title : t.title(m.li);
        String date = Dates.fmt(b.date, MainActivity.LN[m.li]);

        if (ev.kind == BookingEvents.NEW_BOOKING && admin) {
            Map<String,Object> args = new HashMap<String,Object>();
            args.put("name", b.name);
            args.put("trip", tripTitle);
            args.put("seats", String.valueOf(b.seats));
            row(m, "booking", b.id, "notif_new_t", args, "booking|" + b.id + "|" + bucket);
        } else if (ev.kind == BookingEvents.CANCELLED && admin
                && (me.uid == null || !me.uid.equals(b.cancelledBy))) {
            Map<String,Object> args = new HashMap<String,Object>();
            args.put("name", b.name);
            args.put("trip", tripTitle);
            row(m, "cancel", b.id, "notif_cancel_t", args, "cancel|" + b.id + "|" + bucket);
        } else if (ev.kind == BookingEvents.CANCELLED && b.uid != null && b.uid.equals(me.uid)
                && !me.uid.equals(b.cancelledBy)) {
            Map<String,Object> args = new HashMap<String,Object>();
            args.put("trip", tripTitle);
            args.put("date", date);
            row(m, "cancel_you", b.id, "notif_cancel_you_t", args, "cancel_you|" + b.id + "|" + bucket);
        } else if (ev.kind == BookingEvents.MOVED && b.uid != null && b.uid.equals(me.uid)) {
            Map<String,Object> args = new HashMap<String,Object>();
            args.put("trip", tripTitle);
            args.put("date", date);
            row(m, "trip_moved", b.id, "notif_move_t", args, "trip_moved|" + b.id + "|" + bucket);
        } else if (ev.kind == BookingEvents.REFUND_SET && b.uid != null && b.uid.equals(me.uid)) {
            // A refund decision reaches the guest even when the app is closed; this is the row the
            // bell keeps. Zero is its own wording: "nothing is owed" is not "a refund is coming".
            boolean none = b.refundAmount <= 0;
            Map<String,Object> args = new HashMap<String,Object>();
            args.put("code", b.code == null ? "" : b.code);
            args.put("trip", tripTitle);
            args.put("amount", money2(b.refundAmount));
            args.put("cur", PushService.CUR_CODE);
            row(m, none ? "refund_none" : "refund_set", b.id,
                    none ? "notif_refund_none_k" : "notif_refund_set_k", args,
                    (none ? "refund_none|" : "refund_set|") + b.id + "|" + b.refundAmount + "|" + bucket);
        } else if (ev.kind == BookingEvents.REFUND_DONE && b.uid != null && b.uid.equals(me.uid)) {
            Map<String,Object> args = new HashMap<String,Object>();
            args.put("code", b.code == null ? "" : b.code);
            args.put("trip", tripTitle);
            args.put("amount", money2(b.refundAmount));
            args.put("cur", PushService.CUR_CODE);
            args.put("date", date);
            row(m, "refund_done", b.id, "notif_refund_done_k", args,
                    "refund_done|" + b.id + "|" + bucket);
        } else if (ev.kind == BookingEvents.NO_SHOW && b.uid != null && b.uid.equals(me.uid)) {
            // Informational, never accusing: the row says what was recorded and where to answer it.
            Map<String,Object> args = new HashMap<String,Object>();
            args.put("code", b.code == null ? "" : b.code);
            args.put("trip", tripTitle);
            args.put("date", date);
            row(m, "no_show", b.id, "notif_noshow_k", args, "no_show|" + b.id + "|" + bucket);
        } else if (ev.kind == BookingEvents.PAYMENT && b.uid != null && b.uid.equals(me.uid)) {
            // The same line the closed-app push builds: code, who paid, the instalment, the trip.
            Store.Payment lp = b.payments.isEmpty() ? null : b.payments.get(b.payments.size() - 1);
            long usd = lp == null ? 0 : (lp.amountUsd > 0 ? lp.amountUsd : lp.amount);
            Map<String,Object> args = new HashMap<String,Object>();
            args.put("code", b.code == null ? "" : b.code);
            args.put("name", b.name);
            args.put("amount", String.valueOf(usd));
            args.put("cur", PushService.CUR_CODE);
            args.put("trip", tripTitle);
            row(m, "pay", b.id, "notif_pay_t", args, "pay|" + b.id + "|" + bucket);
        }
    }

    /**
     * The day the dedupe bucket uses, in the trip's zone. It must be the same value here and in
     * PushService whatever thread each runs on, or one event becomes two rows.
     */
    static String bucket() {
        return Dates.dayKeyIn(System.currentTimeMillis(), Store.TRIP_ZONE);
    }

    /** Two decimals always, as the approved wording asks: 40 reads as 40.00. */
    static String money2(long v) { return String.format(java.util.Locale.US, "%.2f", (double) v); }

    private static void row(MainActivity m, String type, String refId, String titleKey,
                            Map<String,Object> args, String dedupeKey) {
        Map<String,Object> n = new HashMap<String,Object>();
        n.put("type", type);
        n.put("role", m.adminUi() ? "admin" : "tourist");
        n.put("refId", refId == null ? "" : refId);
        n.put("titleKey", titleKey);
        n.put("args", args);
        n.put("needsReply", false);
        m.store.cloud.writeNotif(n, dedupeKey);
    }
}
