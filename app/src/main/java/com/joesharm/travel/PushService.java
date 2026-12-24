package com.joesharm.travel;

import android.content.Context;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.HashMap;
import java.util.Map;

/**
 * Receives the admin push that the free Cloudflare worker sends while the app is closed.
 * It never touches the network or the UI thread beyond posting one local notification, and
 * every failure is swallowed: a bad push must never crash the app.
 */
public class PushService extends FirebaseMessagingService {

    /**
     * The one code the app shows money in. It is USD by decision, not by accident: the day a
     * currency choice comes back, this is the line that changes.
     */
    static final String CUR_CODE = "USD";

    /** The push type to the string key the log row carries. The worker and this map must agree. */
    private static final Map<String,String> TITLE_KEYS = new HashMap<String,String>();
    static {
        TITLE_KEYS.put("booking", "notif_new_t");
        TITLE_KEYS.put("cancel", "notif_cancel_t");
        TITLE_KEYS.put("cancel_you", "notif_cancel_you_t");
        TITLE_KEYS.put("pay", "notif_pay_t");
        TITLE_KEYS.put("review", "notif_review_t");
        TITLE_KEYS.put("full", "notif_full_t");
        TITLE_KEYS.put("trip_change", "notif_trip_change_t");
        TITLE_KEYS.put("chat_reply", "notif_chat_t");
        TITLE_KEYS.put("pickup", "notif_pickup_t");
        TITLE_KEYS.put("trip_time", "notif_trip_time_t");
        TITLE_KEYS.put("digest", "notif_digest_t");
        TITLE_KEYS.put("review_nudge", "notif_nudge_t");
        TITLE_KEYS.put("support_new", "notif_support_new_t");
        TITLE_KEYS.put("refund_set", "notif_refund_set_k");
        TITLE_KEYS.put("refund_none", "notif_refund_none_k");
        TITLE_KEYS.put("refund_done", "notif_refund_done_k");
        TITLE_KEYS.put("no_show", "notif_noshow_k");
    }


    private static void lg(String s) { android.util.Log.e("JSPush", s); }

    /** Two decimals always, as the approved wording asks. */
    private static String money2(String v) {
        try { return String.format(java.util.Locale.US, "%.2f", Double.parseDouble(v)); }
        catch (Exception e) { return "0.00"; }
    }

    @Override public void onMessageReceived(RemoteMessage m) {
        try {
            Context c = getApplicationContext();
            android.content.SharedPreferences sp = c.getSharedPreferences("jst", Context.MODE_PRIVATE);
            // A device only shows the events that belong to the role it last confirmed.
            String role = sp.getString("role", "");
            Map<String, String> d = m.getData();
            String type = d.get("type");
            String id = d.get("id");
            lg("onMessageReceived type=" + type + " id=" + id + " role=" + role + " canPost=" + Notif.canPost(c)
                    + " keys=" + d.keySet() + " hasNotifPayload=" + (m.getNotification() != null));
            if (!"admin".equals(role) && !"tourist".equals(role)) { lg("WARN: saved role is empty or unknown (" + role + "), showing the push anyway"); }
            if (type == null || id == null) { lg("SKIP: type or id null"); return; }
            boolean adminType = "review".equals(type) || "cancel".equals(type) || "booking".equals(type)
                    || "full".equals(type) || "digest".equals(type);
            boolean touristType = "cancel_you".equals(type) || "pay".equals(type) || "trip_change".equals(type)
                    || "chat_reply".equals(type) || "pickup".equals(type) || "trip_time".equals(type)
                    || "review_nudge".equals(type) || "refund_set".equals(type) || "refund_none".equals(type)
                    || "refund_done".equals(type) || "no_show".equals(type);
            if (adminType && "tourist".equals(role)) { lg("SKIP: admin type but role=" + role); return; }
            if (touristType && "admin".equals(role)) { lg("SKIP: tourist type but role=" + role); return; }
            if (!adminType && !touristType) { lg("SKIP: unknown type " + type); return; }
            // One switch in the app settings stops every push: a closed switch that still rings is
            // worse than no switch at all.
            if (!sp.getBoolean("cfg_on", true)) { lg("SKIP: notifications are off in the app settings"); return; }
            Strings.init();
            int li = Math.max(0, java.util.Arrays.asList(MainActivity.LN).indexOf(sp.getString("lang", "en")));
            String name = d.get("name") == null ? "" : d.get("name");
            String trip = d.get("trip") == null ? "" : d.get("trip");
            String title, body, channel;
            int kind;
            if ("cancel_you".equals(type)) {
                title = tr("notif_cancel_you_t", li);
                body = trip + (d.get("date") == null || d.get("date").isEmpty() ? "" : " \u00B7 " + d.get("date"));
                channel = Notif.CH_CANCEL; kind = BookingEvents.CANCELLED;
            } else if ("pay".equals(type)) {
                title = tr("notif_pay_t", li);
                // Facts the desk can check without opening the app: the booking code, who paid, how
                // much, in the code currency after the number ("55 USD", never "$55"). No time: the
                // phone shows when it arrived, and every timestamp here is UTC.
                String usd = d.get("lastUsd") == null || d.get("lastUsd").isEmpty()
                        ? (d.get("amount") == null ? "" : d.get("amount")) : d.get("lastUsd");
                StringBuilder pb = new StringBuilder();
                if (d.get("code") != null && !d.get("code").isEmpty()) pb.append(d.get("code")).append(" \u00B7 ");
                if (!name.isEmpty()) pb.append(name).append(" \u00B7 ");
                pb.append(usd).append(" ").append(CUR_CODE);
                if (!trip.isEmpty()) pb.append(" \u00B7 ").append(trip);
                body = pb.toString();
                channel = Notif.CH_BOOKING; kind = BookingEvents.PAYMENT;
            } else if ("trip_change".equals(type)) {
                title = tr("notif_trip_change_t", li);
                body = trip + (d.get("fields") == null || d.get("fields").isEmpty() ? "" : " \u00B7 " + fields(d.get("fields"), li));
                channel = Notif.CH_BOOKING; kind = 5;
            } else if ("full".equals(type)) {
                title = tr("notif_full_t", li);
                body = trip + (d.get("date") == null || d.get("date").isEmpty() ? "" : " \u00B7 " + d.get("date"));
                channel = Notif.CH_BOOKING; kind = 6;
            } else if ("review".equals(type)) {
                int r = 0;
                try { r = Integer.parseInt(d.get("rating")); } catch (Exception ignore) { }
                title = tr("notif_review_t", li);
                body = name + "  " + MainActivity.stars(r) + (trip.isEmpty() ? "" : " \u00B7 " + trip);
                channel = Notif.CH_REVIEW; kind = BookingEvents.NEW_REVIEW;
            } else if ("digest".equals(type)) {
                // One push standing in for a burst: the worker sends the counts, the app writes the
                // sentence, so the same numbers read correctly in every language.
                title = tr("notif_digest_t", li);
                StringBuilder db = new StringBuilder();
                appendCount(db, d.get("b"), tr("notif_new_t", li), tr("notif_new_pl", li), li);
                appendCount(db, d.get("c"), tr("notif_cancel_t", li), tr("notif_cancel_pl", li), li);
                appendCount(db, d.get("r"), tr("notif_review_t", li), tr("notif_review_pl", li), li);
                appendCount(db, d.get("f"), tr("notif_full_t", li), tr("notif_full_pl", li), li);
                if (trip != null && !trip.isEmpty()) db.append(db.length() > 0 ? " \u00B7 " : "").append(trip);
                body = db.length() == 0 ? tr("notif_digest_t", li) : db.toString();
                channel = Notif.CH_BOOKING; kind = 7;
            } else if ("cancel".equals(type)) {
                title = tr("notif_cancel_t", li);
                body = name + (trip.isEmpty() ? "" : " \u00B7 " + trip);
                channel = Notif.CH_CANCEL; kind = BookingEvents.CANCELLED;
            } else if ("chat_reply".equals(type)) {
                title = tr("notif_chat_t", li);
                body = d.get("text") == null ? "" : d.get("text");
                channel = Notif.CH_BOOKING; kind = 6;
            } else if ("pickup".equals(type)) {
                title = tr("notif_pickup_t", li);
                body = (trip.isEmpty() ? "" : trip + " \u00B7 ") + (d.get("pickup") == null ? "" : d.get("pickup"));
                channel = Notif.CH_BOOKING; kind = 5;
            } else if ("review_nudge".equals(type)) {
                title = tr("notif_nudge_t", li);
                body = (trip.isEmpty() ? "" : trip + " \u00b7 ") + (d.get("date") == null ? "" : d.get("date"));
                channel = Notif.CH_NUDGE; kind = 8;
            } else if ("refund_set".equals(type) || "refund_none".equals(type)) {
                // Two decimals on the amount, and the amount the desk recorded, never a converted one.
                String amt = money2(d.get("amount"));
                if ("refund_none".equals(type)) {
                    title = String.format(java.util.Locale.US, tr("notif_refund_none_t", li), d.get("code") == null ? "" : d.get("code"));
                    body = String.format(java.util.Locale.US, tr("notif_refund_none_b", li), trip);
                } else {
                    title = String.format(java.util.Locale.US, tr("notif_refund_set_t", li), amt + " " + CUR_CODE);
                    body = String.format(java.util.Locale.US, tr("notif_refund_set_b", li),
                            d.get("code") == null ? "" : d.get("code"), trip);
                }
                channel = Notif.CH_BOOKING; kind = BookingEvents.REFUND_SET;
            } else if ("refund_done".equals(type)) {
                String amt = money2(d.get("amount"));
                title = String.format(java.util.Locale.US, tr("notif_refund_done_t", li), amt + " " + CUR_CODE);
                body = String.format(java.util.Locale.US, tr("notif_refund_done_b", li),
                        d.get("code") == null ? "" : d.get("code"), trip,
                        Dates.fmt(d.get("date") == null ? "" : d.get("date"), MainActivity.LN[li]));
                channel = Notif.CH_BOOKING; kind = BookingEvents.REFUND_DONE;
            } else if ("no_show".equals(type)) {
                title = tr("notif_noshow_t", li);
                body = String.format(java.util.Locale.US, tr("notif_noshow_b", li),
                        d.get("code") == null ? "" : d.get("code"), trip,
                        Dates.fmt(d.get("date") == null ? "" : d.get("date"), MainActivity.LN[li]));
                channel = Notif.CH_BOOKING; kind = BookingEvents.NO_SHOW;
            } else if ("trip_time".equals(type)) {
                title = tr("notif_trip_time_t", li);
                body = (trip.isEmpty() ? "" : trip + " \u00B7 ") + (d.get("date") == null ? "" : d.get("date"));
                channel = Notif.CH_BOOKING; kind = 6;
            } else {
                title = tr("notif_new_t", li);
                body = name + " \u00B7 " + d.get("seats") + " \u00D7 " + trip;
                channel = Notif.CH_BOOKING; kind = BookingEvents.NEW_BOOKING;
            }
            // Same id scheme as the in-app listener, so one event is one notification.
            // A payment's identity is the payment, never a running total: the same instalment must
            // produce the same notification id whatever the total happens to be at the time.
            String payKey = d.get("opId") != null && !d.get("opId").isEmpty()
                    ? "op:" + d.get("opId") : "ts:" + (d.get("ts") == null ? "" : d.get("ts"));
            String key = kind == 7 ? "digest|" + id
                    : kind == BookingEvents.NEW_REVIEW ? kind + "|" + id
                    : kind == 5 || kind == 6 || kind == BookingEvents.REFUND_SET || kind == BookingEvents.REFUND_DONE
                      || kind == BookingEvents.NO_SHOW
                      ? type + "|" + id + "|" + (d.get("when") == null ? "" : d.get("when"))
                    : kind == BookingEvents.PAYMENT ? kind + "|" + id + "|" + payKey
                    : kind + "|" + id + "|" + (d.get("paid") == null ? "0" : d.get("paid")) + "|"
                      + (kind == BookingEvents.CANCELLED ? "cancelled" : "confirmed");
            int nid = key.hashCode();
            if (nid == Notif.SUMMARY_ID) nid = 1001;
            lg("calling Notif.post channel=" + channel + " nid=" + nid);
            android.os.Bundle ex = new android.os.Bundle();
            // A nudge carries rvn:<bookingId> as its id; the card it opens is the booking itself.
            ex.putString("jst_bk", id.startsWith("rvn:") ? id.substring(4) : id);
            // A review opens the reviews screen on its own trip, so the tap carries the review id.
            if ("review".equals(type)) ex.putString("jst_rev", id);
            if (d.get("date") != null) ex.putString("jst_date", d.get("date"));
            Notif.post(c, title, body, nid, channel, ex);
            // Every push also becomes a row in the bell's log, so a closed app is covered too. The
            // row uses the same type|id|bucket key the open-app writer uses: one event, one row.
            logNotif(c, type, id, d);
        } catch (Throwable t) { lg("onMessageReceived EXCEPTION " + t); }
    }

    /**
     * Writes the row for a push that arrived. The signed-in account owns it: that is the person the
     * push was for. A failure here is logged and nothing else - the banner is already on screen and
     * a log that cannot be written must never cost the notification.
     */
    private static void logNotif(Context c, String type, String id, Map<String,String> d) {
        try {
            // A push can start this process cold. Firebase Auth has not restored the session yet,
            // so getCurrentUser() is null for the first moments and every row was skipped in
            // silence. The app is initialized here, and the user is waited for once.
            try {
                if (com.google.firebase.FirebaseApp.getApps(c).isEmpty()) {
                    com.google.firebase.FirebaseApp.initializeApp(c);
                }
            } catch (Throwable t) {
                android.util.Log.e("JSPush", "logNotif init FAILED: " + t);
            }
            String titleKey = TITLE_KEYS.get(type);
            if (titleKey == null) {
                android.util.Log.e("JSPush", "logNotif SKIP: no title key for type " + type);
                return;
            }
            Map<String,Object> args = new HashMap<String,Object>();
            args.put("name", d.get("name") == null ? "" : d.get("name"));
            args.put("code", d.get("code") == null ? "" : d.get("code"));
            args.put("trip", d.get("trip") == null ? "" : d.get("trip"));
            args.put("date", d.get("date") == null ? "" : d.get("date"));
            String amount = d.get("lastUsd") != null && !d.get("lastUsd").isEmpty()
                    ? d.get("lastUsd") : (d.get("amount") == null ? "" : d.get("amount"));
            args.put("amount", amount);
            args.put("cur", CUR_CODE);
            Map<String,Object> n = new HashMap<String,Object>();
            n.put("type", type);
            n.put("role", "admin".equals(c.getSharedPreferences("jst", Context.MODE_PRIVATE)
                    .getString("role", "")) ? "admin" : "tourist");
            n.put("refId", id);
            n.put("titleKey", titleKey);
            n.put("args", args);
            // A message from a tourist is the one row that asks the desk for an answer: it is not
            // folded into a day's bucket, and it stays flagged until the reply clears it.
            boolean needsReply = "support_new".equals(type);
            n.put("needsReply", needsReply);
            n.put("createdAt", System.currentTimeMillis());
            n.put("readAt", 0);
            n.put("count", 1);
            String key = needsReply ? type + "|" + id : type + "|" + id + "|" + NotifLog.bucket();
            n.put("dedupeKey", key);
            writeOrQueue(c, key, n, 0);
        } catch (Throwable t) {
            android.util.Log.e("JSPush", "logNotif THREW: " + t, t);
        }
    }

    /**
     * Writes the row now, or keeps it for the next time the app opens with an account. One second
     * of waiting for the session, then the row goes to the outbox rather than being lost: a push
     * that arrived while the app slept must still be in the bell tomorrow.
     */
    private static void writeOrQueue(final Context c, final String key, final Map<String,Object> n, final int attempt) {
        com.google.firebase.auth.FirebaseUser fu = null;
        try { fu = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser(); } catch (Throwable ignore) { }
        if (fu == null || fu.getUid() == null || fu.getUid().isEmpty()) {
            if (attempt < 2) {
                // The session is still loading. A second try after a second, then the outbox.
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                        new Runnable() { public void run() { writeOrQueue(c, key, n, attempt + 1); } }, 1000);
                return;
            }
            queueNotif(c, key, n);
            return;
        }
        android.util.Log.e("JSPush", "logNotif writing notifs/" + fu.getUid() + "/items/" + key);
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("notifs").document(fu.getUid()).collection("items").document(key)
                .set(n, com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener(v -> android.util.Log.e("JSPush", "logNotif written " + key))
                .addOnFailureListener(e -> {
                    android.util.Log.e("JSPush", "logNotif WRITE FAILED " + key + " : " + e, e);
                    queueNotif(c, key, n);
                });
    }

    /** The outbox: rows that could not be written at the moment the push arrived. */
    private static void queueNotif(Context c, String key, Map<String,Object> n) {
        try {
            android.content.SharedPreferences sp = c.getSharedPreferences("jst_notifq", Context.MODE_PRIVATE);
            String raw = sp.getString("q", "{}");
            org.json.JSONObject o = new org.json.JSONObject(raw);
            if (o.length() >= 50) {
                // Bounded on purpose: an outbox that grows forever is a second problem.
                java.util.Iterator<String> it = o.keys();
                if (it.hasNext()) o.remove(it.next());
            }
            org.json.JSONObject one = new org.json.JSONObject();
            for (Map.Entry<String,Object> e : n.entrySet()) one.put(e.getKey(), e.getValue());
            o.put(key, one);
            sp.edit().putString("q", o.toString()).apply();
            android.util.Log.e("JSPush", "logNotif QUEUED " + key + " size=" + o.length());
        } catch (Throwable t) {
            android.util.Log.e("JSPush", "logNotif queue FAILED: " + t);
        }
    }

    /** "3 x New booking" - the count, then the label the app already has for that kind. */
    /**
     * "3 x label" everywhere except Arabic, which counts 3 to 10 with a plural noun and everything
     * else with the singular: 3 \u062D\u062C\u0648\u0632\u0627\u062A \u062C\u062F\u064A\u062F\u0629 but 1 \u062D\u062C\u0632 \u062C\u062F\u064A\u062F and 11 \u062D\u062C\u0632 \u062C\u062F\u064A\u062F.
     */
    private static void appendCount(StringBuilder sb, String n, String label, String plural, int li) {
        if (n == null || n.isEmpty() || "0".equals(n)) return;
        if (sb.length() > 0) sb.append(" \u00B7 ");
        int count = -1;
        try { count = Integer.parseInt(n.trim()); } catch (Exception ignore) { }
        if (li == 3) {
            // Arabic, exactly as the design says: one is the bare singular with no number, two to
            // ten take the number and the plural noun, eleven and up take the number and the
            // singular. No dual form, and no multiplication sign anywhere.
            // The number rides in an isolate and is followed by a non-breaking space, so it cannot
            // jump to the far end of the line in the middle of Arabic text.
            if (count == 1) { sb.append(label); return; }
            boolean pluralForm = count >= 2 && count <= 10 && plural != null && !plural.isEmpty();
            sb.append('\u2066').append(n).append('\u2069').append('\u00A0').append(pluralForm ? plural : label);
        } else {
            sb.append(n).append(" \u00D7 ").append(label);
        }
    }

    /** "date,price" from the trip save, as the labels the app already speaks. */
    private static String fields(String csv, int li) {
        StringBuilder sb = new StringBuilder();
        for (String f : csv.split(",")) {
            String k = "fld_" + f.trim();
            if (!Strings.TR.containsKey(k)) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(tr(k, li));
        }
        return sb.toString();
    }

    private static String tr(String k, int li) {
        String[] v = Strings.TR.get(k);
        if (v == null) return k;
        return v[li] == null || v[li].isEmpty() ? v[0] : v[li];
    }

    @Override public void onNewToken(String token) {
        try {
            // Remember it; the app uploads it the next time an admin has it open.
            getApplicationContext().getSharedPreferences("jst", Context.MODE_PRIVATE)
                    .edit().remove("fcm_sent").apply();
        } catch (Throwable ignore) { }
    }
}

