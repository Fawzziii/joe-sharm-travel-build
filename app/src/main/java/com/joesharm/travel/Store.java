package com.joesharm.travel;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Local data store for the demo build. Same shape as the remote backend will use. */
public class Store {

    public static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final SharedPreferences sp;
    private final Random rnd = new Random();

    public Store(Context c) { sp = c.getSharedPreferences("jst_data", Context.MODE_PRIVATE); }

    // ---------- models ----------
    /** Blank after trimming: what Firebase refuses, and what every form must refuse first. */
    public static boolean blank(String s) { return s == null || s.trim().isEmpty(); }

    /** Good enough to send: one @, text either side, a dot in the domain, no spaces. */
    public static boolean looksLikeEmail(String s) {
        String e = s == null ? "" : s.trim();
        return e.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    }

    /** The reason a trip cannot be saved, or "" when it can. Firebase stores anything, so the app decides. */
    public static String tripProblem(Trip t) {
        if (t == null) return "Enter the trip details.";
        if (blank(t.tEn) && blank(t.tRu) && blank(t.tIt) && blank(t.tAr)) return "Give the trip a name.";
        if (t.price < 0) return "The price cannot be negative.";
        return "";
    }

    /** A real account has an id; a guest session has none, so it owns no documents. */
    public static boolean hasAccount(User u) { return u != null && u.uid != null && !u.uid.trim().isEmpty(); }

    public static class User {
        public String uid = "", email = "", name = "", role = "tourist", pass = "";
        /** Random per-user salt for the local password hash. Empty on accounts made before PBKDF2. */
        public String salt = "";
        /** The number the guide calls about a booking. Empty until the tourist gives it. */
        public String phone = "";
        /** The admin stopped this account: it can read but not book. */
        public boolean blocked = false;
        /** The Google account photo, straight from FirebaseUser.getPhotoUrl(). Empty is normal. */
        public String photo = "";
        JSONObject j() {
            JSONObject o = new JSONObject();
            try { o.put("uid", uid); o.put("email", email); o.put("name", name); o.put("role", role); o.put("pass", pass); o.put("salt", salt); o.put("blocked", blocked); o.put("phone", phone); o.put("photo", photo); } catch (Exception e) { android.util.Log.w("JSStore", "user profile could not be written", e); }
            return o;
        }
        static User from(JSONObject o) {
            User u = new User();
            u.uid = o.optString("uid"); u.email = o.optString("email"); u.name = o.optString("name");
            u.role = o.optString("role", "tourist"); u.pass = o.optString("pass"); u.salt = o.optString("salt"); // offline demo only: a hash, never the password
            u.phone = o.optString("phone");
            u.photo = o.optString("photo");
            return u;
        }
    }

    public static class Trip {
        // Language order everywhere is EN, RU, IT, AR. English is the default.
        public String id = "", tEn = "", tRu = "", tIt = "", tAr = "";
        public String dEn = "", dRu = "", dIt = "", dAr = "";
        public String mEn = "", mRu = "", mIt = "", mAr = "";
        public String iEn = "", iRu = "", iIt = "", iAr = "";
        /** What the price already covers, one item per line. Translated like the description. */
        public String incEn = "", incRu = "", incIt = "", incAr = "";
        /** What is paid extra in cash on the day, one item per line. Translated like the description. */
        public String exEn = "", exRu = "", exIt = "", exAr = "";
        public String date = "", companyId = "";
        /** Trip type, one of the joesharmtravel.com category slugs (see CATS). Empty means not set. */
        public String cat = "";
        public String durKey = "day_trip", lvlKey = "lvl_all";
        public String img = "", imgCredit = "";
        public long price = 0;
        /** The same price in USD, when the data carries one. 0 means the app uses the fixed rate. */
        public long priceUsd = 0;
        public long childUsd = 0;

        /** The adult price in the one currency the app shows: the data's own USD price, else the fixed rate. */
        public long usdPrice() { return priceUsd > 0 ? priceUsd : Math.round(price * EUR_TO_USD); }
        /** What a child seat costs. 0 means children pay the adult price. */
        public long childPrice = 0;
        /** Seasonal cut on the adult price, in percent, between seasonFrom and seasonTo. */
        public int seasonPercent = 0;
        public String seasonFrom = "", seasonTo = "";
        /** Seats on one departure. Each departure keeps its own count; there is no trip-wide pool. */
        public int seatsTotal = 0;
        /** Legacy trip-wide counter from before per-departure seats. No longer written or read. */
        public int seatsLeft = 0;
        public boolean active = true;
        /** "dates" (explicit list), "daily" (every day at time) or "weekly" (weekdays at time). */
        public String mode = "dates";
        /** ISO weekdays for weekly trips: Monday 1 ... Sunday 7, comma separated. */
        public String weekdays = "";
        /** Departure time for daily and weekly trips, "HH:mm". */
        public String time = "";
        /** Last day a repeating rule may produce, "yyyy-MM-dd". Empty means it repeats indefinitely. */
        public String repeatUntil = "";
        /** Length of one departure in minutes. 0 falls back to the trip length label. */
        public int durMin = 0;
        /** Amenity keys, comma separated (see Amenities). Admin ticks them per trip. */
        public String am = "";
        /** Bookable start times, "yyyy-MM-dd HH:mm" separated by "|". Empty means the single date field. */
        public String slots = "";
        public String gallery = "";
        /** Admin-set end of the departure, "yyyy-MM-dd HH:mm". Empty means not specified. */
        public String endsAt = "";
        /** The guide who runs this trip: a name to show and a number to call. Empty means not set. */
        public String guideName = "", guidePhone = "";
        /** The day's programme, one stop per line as "time|title|detail". Empty falls back to the built-in text. */
        public String plan = "";
        // TODO(translate-plan): plan and pickups are structured (times, pipes, phone numbers) and are
        // deliberately not machine translated; they need their own field-by-field shape first.
        /** Pickup points, one per line as "place|time". Empty means the single meeting note is used. */
        public String pickups = "";
        /** Where the trip actually is, when the data says so. NaN means unknown, and unknown is
         *  shown as nothing: a made-up distance is worse than no distance. */
        public double lat = Double.NaN, lon = Double.NaN;
        public List<String> customPhotos = new ArrayList<String>();

        public boolean hasGeo() { return !Double.isNaN(lat) && !Double.isNaN(lon); }

        public String title(int li) { return pick(tEn, tRu, tIt, tAr, li); }        public String desc(int li) { return pick(dEn, dRu, dIt, dAr, li); }
        public String inc(int li) { return pick(incEn, incRu, incIt, incAr, li); }
        public String ex(int li) { return pick(exEn, exRu, exIt, exAr, li); }
        public String meet(int li) { return pick(mEn, mRu, mIt, mAr, li); }
        public String incl(int li) { return pick(iEn, iRu, iIt, iAr, li); }

        static String pick(String en, String ru, String it, String ar, int li) {
            String[] v = {en, ru, it, ar};
            String s = (li >= 0 && li < v.length) ? v[li] : en;
            if (s == null || s.isEmpty()) s = en;
            if (s == null || s.isEmpty()) s = ar;
            return s == null ? "" : s;
        }

        /** Drawable for the card and hero photo. Falls back to the sea photo so no card is blank. */
        public int imageRes() { return res(img); }

        public static int res(String name) {
            try { return R.drawable.class.getField(name).getInt(null); }
            catch (Exception e) { return R.drawable.p_coast; }
        }

        /** Drawable names for the swipe gallery. The cover photo comes first. */
        public java.util.List<String> photos() {
            java.util.List<String> out = new java.util.ArrayList<String>();
            if (!customPhotos.isEmpty()) { out.addAll(customPhotos); return out; }
            if (gallery != null && !gallery.isEmpty()) {
                for (String g : gallery.split(",")) if (!g.trim().isEmpty()) out.add(g.trim());
            }
            if (out.isEmpty()) out.add(img);
            return out;
        }

        /** Departure starts this trip offers from now on, expanded from its schedule rule. */
        public java.util.List<String> upcomingStarts() {
            return Sched.starts(this, java.util.Calendar.getInstance(), Sched.HORIZON_DAYS);
        }

        /** The departure a card advertises: the first one still ahead. */
        public String nextStart() { return Sched.next(upcomingStarts()); }

        /** Length of one departure in minutes. */
        public int durationMin() { return Sched.durMin(this); }

        JSONObject j() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("tEn", tEn); o.put("tRu", tRu); o.put("tIt", tIt); o.put("tAr", tAr);
                o.put("incEn", incEn); o.put("incRu", incRu); o.put("incIt", incIt); o.put("incAr", incAr);
                o.put("exEn", exEn); o.put("exRu", exRu); o.put("exIt", exIt); o.put("exAr", exAr);
                o.put("dEn", dEn); o.put("dRu", dRu); o.put("dIt", dIt); o.put("dAr", dAr);
                o.put("mEn", mEn); o.put("mRu", mRu); o.put("mIt", mIt); o.put("mAr", mAr);
                o.put("iEn", iEn); o.put("iRu", iRu); o.put("iIt", iIt); o.put("iAr", iAr);
                o.put("date", date); o.put("companyId", companyId); o.put("cat", cat);
                o.put("durKey", durKey); o.put("lvlKey", lvlKey); o.put("img", img); o.put("imgCredit", imgCredit);
                o.put("price", price); o.put("seatsTotal", seatsTotal); o.put("seatsLeft", seatsTotal);
                // Written only when the desk filled it, so an untouched trip keeps its euro price alone.
                if (priceUsd > 0) o.put("priceUSD", priceUsd);
                if (childUsd > 0) o.put("childUSD", childUsd);
                o.put("active", active);
                o.put("mode", mode); o.put("weekdays", weekdays); o.put("time", time);
                o.put("repeatUntil", repeatUntil); o.put("durMin", durMin);
                JSONArray ph = new JSONArray(); for (String x : customPhotos) ph.put(x); o.put("photos", ph);
                o.put("am", am); o.put("slots", slots); o.put("gallery", gallery); o.put("endsAt", endsAt);
                o.put("guideName", guideName); o.put("guidePhone", guidePhone); o.put("pickups", pickups); o.put("plan", plan);
                o.put("childPrice", childPrice); o.put("seasonPercent", seasonPercent);
                // Only when the desk typed them: a trip without coordinates keeps the key absent.
                if (hasGeo()) { o.put("lat", lat); o.put("lon", lon); }
                o.put("seasonFrom", seasonFrom); o.put("seasonTo", seasonTo);
            } catch (Exception e) { android.util.Log.w("JSStore", "trip could not be written", e); }
            return o;
        }
        static Trip from(JSONObject o) {
            Trip t = new Trip();
            t.id = o.optString("id");
            t.lat = o.has("lat") ? o.optDouble("lat", Double.NaN) : Double.NaN;
            t.lon = o.has("lon") ? o.optDouble("lon", Double.NaN) : Double.NaN;
            t.tEn = o.optString("tEn"); t.tRu = o.optString("tRu"); t.tIt = o.optString("tIt"); t.tAr = o.optString("tAr");
            t.dEn = o.optString("dEn"); t.dRu = o.optString("dRu"); t.dIt = o.optString("dIt"); t.dAr = o.optString("dAr");
            t.mEn = o.optString("mEn"); t.mRu = o.optString("mRu"); t.mIt = o.optString("mIt"); t.mAr = o.optString("mAr");
            t.iEn = o.optString("iEn"); t.iRu = o.optString("iRu"); t.iIt = o.optString("iIt"); t.iAr = o.optString("iAr");
            t.incEn = o.optString("incEn"); t.incRu = o.optString("incRu"); t.incIt = o.optString("incIt"); t.incAr = o.optString("incAr");
            t.exEn = o.optString("exEn"); t.exRu = o.optString("exRu"); t.exIt = o.optString("exIt"); t.exAr = o.optString("exAr");
            t.date = o.optString("date"); t.companyId = o.optString("companyId");
            t.cat = o.optString("cat");
            t.durKey = o.optString("durKey", "day_trip"); t.lvlKey = o.optString("lvlKey", "lvl_all");
            t.img = o.optString("img"); t.imgCredit = o.optString("imgCredit");
            t.price = o.optLong("price"); t.seatsTotal = o.optInt("seatsTotal"); t.seatsLeft = o.optInt("seatsLeft");
            t.priceUsd = o.optLong("priceUSD", o.optLong("price_usd", 0));
            t.childUsd = o.optLong("childUSD", o.optLong("child_usd", 0));
            t.active = o.optBoolean("active", true);
            t.mode = o.optString("mode", "dates"); t.weekdays = o.optString("weekdays");
            t.time = o.optString("time"); t.repeatUntil = o.optString("repeatUntil");
            t.durMin = o.optInt("durMin");
            if (t.mode == null || t.mode.isEmpty()) t.mode = "dates";
            JSONArray ph = o.optJSONArray("photos"); if (ph != null) for(int i=0;i<ph.length() && i<3;i++) t.customPhotos.add(ph.optString(i));
            t.am = o.optString("am"); t.slots = o.optString("slots"); t.gallery = o.optString("gallery");
            t.endsAt = o.optString("endsAt");
            t.guideName = o.optString("guideName"); t.guidePhone = o.optString("guidePhone");
            t.pickups = o.optString("pickups");
            t.plan = o.optString("plan");
            t.childPrice = o.optLong("childPrice", 0); t.seasonPercent = o.optInt("seasonPercent", 0);
            t.seasonFrom = o.optString("seasonFrom"); t.seasonTo = o.optString("seasonTo");
            return t;
        }
    }

    /** One real departure: a start time, its end, and the seats it still has. */
    public static class Departure {
        public String tripId = "", start = "", endsAt = "";
        public int seatsTotal = 0, seatsLeft = 0;
        /** The admin marked this departure as run. Bookings on it show a "this trip ran" line. */
        public boolean done = false;
        public Departure() {}
        public Departure(String tripId, String start, String endsAt, int total, int left) {
            this.tripId = tripId; this.start = start; this.endsAt = endsAt;
            this.seatsTotal = total; this.seatsLeft = left;
        }
        public boolean soldOut() { return seatsLeft <= 0; }
    }

    /** Most cash instalments one booking can hold. The published rules enforce the same ceiling. */
    public static final int MAX_PAYMENTS = 10;

    /** A guide or a driver the office books trips with. Stored in the guides collection. */
    public static class Guide {
        public String id = "", name = "", phone = "", role = "guide";
        public boolean active = true;
    }

    public static class Booking {
        public String id = "", code = "", tripId = "", title = "", date = "", uid = "", name = "", status = "confirmed";
        public String pickup = "";
        /** The pickup time the desk set for this booking: "08:30", "contact" (they will call the
         *  guest) or empty when nothing was decided. Older bookings carry it only in the trip list. */
        public String pickupTime = "";
        /** When the desk last set that time. 0 means the desk never touched it. */
        public long pickupSet = 0;
        /** Copied from the tourist's profile at booking time so the guide can reach them. */
        public String phone = "";
        /** When the ticket was taken at boarding, and by which admin. 0 means not used yet. */
        public long usedAt = 0;
        public String scannedBy = "";
        /** Who cancelled the booking: the tourist themselves or the admin. Empty while confirmed. */
        public String cancelledBy = "";
        /** When the desk wrote the customer off as a no-show, and by whom. 0 means not marked. */
        public long noShowAt = 0;
        public String noShowBy = "";
        public long cancelledAt = 0;
        /** The desk's reason key when it cancelled: reason_customer, reason_weather, ... Empty if none. */
        public String cancelReason = "";
        /** 198: the desk's own words about the cancel, optional, never shown to the customer. */
        public String cancelNote = "";
        /** End of the departure, copied from the trip at booking time. Empty means not specified. */
        public String endsAt = "";
        /** When the boat leaves. Written by the web form; older bookings only carry endsAt or date. */
        public String startAt = "";
        /** The trip document this booking belongs to, written at booking time. */
        public String tripDocId = "";
        /** The departure key exactly as the trip stores it, written at booking time. */
        public String departureKey = "";
        public int seats = 1;
        public long ts = 0;
        /** Total price in EUR at booking time, so a later price change cannot rewrite an old ticket. */
        public long amount = 0;
        /** The same total in the USD the guest was shown and pays in cash. 0 on bookings made before 1.44. */
        public long amountUsd = 0;
        /** Every cash instalment the guide recorded, oldest first. A booking is paid when they add up to the total. */
        public List<Payment> payments = new ArrayList<Payment>();
        /** Cash the guide still has to hand back after a cancellation. 0 when nothing is owed. */
        /** Money taken off the list price: child seats plus a seasonal cut. Never more than the total. */
        public long discount = 0;
        public long refundAmount = 0;
        /** False when no refund decision was ever recorded, which is not the same as "nothing owed". */
        public boolean refundKnown = true;
        /** Set by the admin once the cash actually went back to the tourist. */
        public boolean refunded = false;

        public long paidTotal() {
            long sum = 0;
            for (Payment p : payments) sum += p.amount;
            return sum;
        }
        /**
         * What the guest has actually handed over, in the USD the desk reads. Every instalment the
         * app records after 1.44 carries its own USD amount; anything older is the euro total at the
         * one fixed rate, which is the same number by construction.
         */
        public long paidUsd() {
            long sum = 0;
            for (Payment p : payments) sum += p.amountUsd > 0 ? p.amountUsd : p.amount;
            return sum;
        }
        /**
         * The total in the one unit the app shows and the desk collects: the USD the guest was
         * quoted, or - on a booking made before the app stored it - the amount exactly as written.
         */
        public long totalShown() { return amountUsd > 0 ? amountUsd : amount; }
        public long dueUsd() { return Math.max(0, totalShown() - paidUsd()); }
        /**
         * True when the whole booking reads in the USD the guest paid: it was made after 1.44, so it
         * carries the USD total. Older bookings stay entirely in euro and a row never mixes units.
         */
        public boolean usdLedger() { return amountUsd > 0; }
        public long due() { return Math.max(0, amount - paidTotal()); }
        // Paid and total are read in the same unit, so a badge and the money block cannot disagree.
        public boolean fullyPaid() { return totalShown() > 0 && paidUsd() >= totalShown(); }
        public boolean depositOnly() { return paidUsd() > 0 && !fullyPaid(); }
        /** True when this exact operation already landed, so a retry must not add it again. */
        /** One answer to "is this cancelled", so no screen can disagree with another. */
        public boolean cancelled() {
            return "cancelled".equals(status) || (cancelledBy != null && !cancelledBy.isEmpty());
        }

        public boolean hasOp(String opId) {
            if (opId == null || opId.isEmpty()) return false;
            for (Payment p : payments) if (opId.equals(p.opId)) return true;
            return false;
        }

        JSONObject j() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id); o.put("code", code); o.put("tripId", tripId); o.put("title", title);
                o.put("date", date); o.put("uid", uid); o.put("name", name); o.put("status", status);
                o.put("seats", seats); o.put("ts", ts); o.put("pickup", pickup); o.put("pickupTime", pickupTime); o.put("pickupSet", pickupSet); o.put("phone", phone); o.put("usedAt", usedAt); o.put("scannedBy", scannedBy); o.put("cancelledBy", cancelledBy);
                o.put("amount", amount); o.put("endsAt", endsAt); o.put("discount", discount);
                if (!tripDocId.isEmpty()) o.put("tripDocId", tripDocId);
                if (!departureKey.isEmpty()) o.put("departureKey", departureKey);
                // New bookings carry the guest-facing USD total; older ones simply have none.
                if (amountUsd > 0) o.put("amountUSD", amountUsd);
                if (refundKnown) o.put("refundAmount", refundAmount);
                o.put("refunded", refunded);
                JSONArray pa = new JSONArray();
                for (Payment p : payments) pa.put(p.j());
                o.put("payments", pa);
            } catch (Exception e) { android.util.Log.w("JSStore", "booking could not be written", e); }
            return o;
        }
        static Booking from(JSONObject o) {
            Booking b = new Booking();
            b.id = o.optString("id"); b.code = o.optString("code"); b.tripId = o.optString("tripId");
            b.tripDocId = o.optString("tripDocId"); b.departureKey = o.optString("departureKey");
            b.title = o.optString("title"); b.date = o.optString("date"); b.uid = o.optString("uid");
            b.name = o.optString("name"); b.status = o.optString("status", "confirmed");
            b.noShowAt = o.optLong("noShowAt", 0); b.noShowBy = o.optString("noShowBy", "");
            b.startAt = o.optString("startAt", "");
            b.seats = o.optInt("seats", 1); b.ts = o.optLong("ts"); b.pickup = o.optString("pickup");
            b.pickupTime = o.optString("pickupTime", ""); b.pickupSet = o.optLong("pickupSet", 0); b.phone = o.optString("phone"); b.usedAt = o.optLong("usedAt"); b.scannedBy = o.optString("scannedBy");
            b.amount = o.optLong("amount");
            // A booking carries its dollars as amountUSD; amountUsd is read as a fallback so a
            // document written by another path still shows its dollars instead of zero.
            b.amountUsd = o.optLong("amountUSD", 0);
            if (b.amountUsd == 0) b.amountUsd = o.optLong("amountUsd", 0);
            b.endsAt = o.optString("endsAt"); b.cancelledBy = o.optString("cancelledBy");
            b.cancelledAt = o.optLong("cancelledAt");
            b.cancelReason = o.optString("cancelReason", "");
            b.cancelNote = o.optString("cancelNote", "");
            b.refundKnown = o.has("refundAmount");
            b.refundAmount = o.optLong("refundAmount");
            b.refunded = o.optBoolean("refunded");
            b.discount = o.optLong("discount", 0);
            JSONArray pa = o.optJSONArray("payments");
            if (pa != null) for (int i = 0; i < pa.length(); i++) {
                JSONObject po = pa.optJSONObject(i);
                if (po != null) b.payments.add(Payment.from(po));
            }
            return b;
        }
    }


    /** One cash instalment: how much the guide actually took, when, and who took it. */
    public static class Payment {
        public long amount = 0;
        /** The same instalment in the USD the guest handed over. 0 on instalments recorded before 1.44. */
        public long amountUsd = 0;
        public long ts = 0;
        public String by = "";
        /** Client operation id, so a retried confirm cannot record the same cash twice. */
        public String opId = "";
        JSONObject j() {
            JSONObject o = new JSONObject();
            try {
                o.put("amount", amount); o.put("amountUsd", amountUsd); o.put("ts", ts); o.put("by", by); o.put("opId", opId);
                // The dollars the guest actually handed over. 0 on a payment recorded before the app
                // stored it, which is the only case that still needs the fixed rate to read.
                o.put("amountUsd", amountUsd);
                if (amountUsd > 0) o.put("amountUSD", amountUsd);
            } catch (Exception e) { android.util.Log.w("JSStore", "payment could not be written", e); }
            return o;
        }
        static Payment from(JSONObject o) {
            Payment p = new Payment();
            p.amount = o.optLong("amount");
            p.ts = o.optLong("ts"); p.by = o.optString("by");
            p.opId = o.optString("opId");
            // A payment map stores its dollars as amountUsd, the only spelling the rules accept;
            // amountUSD is read as a fallback for anything written before that. The old code read
            // only amountUSD here, so every instalment in the live data showed 0 dollars.
            p.amountUsd = o.optLong("amountUsd", 0);
            if (p.amountUsd == 0) p.amountUsd = o.optLong("amountUSD", 0);
            return p;
        }
    }

    public static class Review {
        public String id = "", tripId = "", uid = "", name = "", comment = "";
        /** The booking this review belongs to. Empty on reviews written before the link existed. */
        public String bookingId = "";
        public int rating = 5;
        public boolean hidden = false;
        public long ts = 0;
        /** When the tourist last changed the words or the stars. ts stays the first write. */
        public long editedAt = 0;
        /** The owner's public answer to this review, empty until they write one. */
        public String reply = "";
        public long replyTs = 0;
        /** Up to 3 photos, each a small base64 JPEG (about 100 KB). */
        public List<String> photos = new ArrayList<String>();
        JSONObject j() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id); o.put("tripId", tripId); o.put("uid", uid); o.put("name", name);
                o.put("comment", comment); o.put("rating", rating); o.put("hidden", hidden); o.put("ts", ts);
                o.put("reply", reply); o.put("replyTs", replyTs);
                if (editedAt > 0) o.put("editedAt", editedAt);
                // Only when it is known: the create rule ties the document id to this field.
                if (bookingId != null && !bookingId.isEmpty()) o.put("bookingId", bookingId);
                JSONArray a = new JSONArray(); for (String p : photos) a.put(p); o.put("photos", a);
            } catch (Exception e) { android.util.Log.w("JSStore", "review could not be written", e); }
            return o;
        }
        static Review from(JSONObject o) {
            Review r = new Review();
            r.id = o.optString("id"); r.tripId = o.optString("tripId"); r.bookingId = o.optString("bookingId"); r.uid = o.optString("uid");
            r.name = o.optString("name"); r.comment = o.optString("comment");
            r.rating = o.optInt("rating", 5); r.hidden = o.optBoolean("hidden", false); r.ts = o.optLong("ts");
            r.reply = o.optString("reply"); r.replyTs = o.optLong("replyTs");
            JSONArray a = o.optJSONArray("photos");
            if (a != null) for (int i = 0; i < a.length() && r.photos.size() < 3; i++) {
                // An empty entry is not a photo: keeping it drew a broken box in the review list.
                String ph = a.optString(i, "").trim();
                if (!ph.isEmpty()) r.photos.add(ph);
            }
            return r;
        }
    }

    // ---------- users ----------
    public List<User> users() {
        List<User> out = new ArrayList<User>();
        try {
            JSONArray a = new JSONArray(sp.getString("users", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(User.from(a.getJSONObject(i)));
        } catch (Exception e) { android.util.Log.w("JSStore", "saved users could not be read", e); }
        return out;
    }

    private void saveUsers(List<User> list) {
        JSONArray a = new JSONArray();
        for (User u : list) a.put(u.j());
        sp.edit().putString("users", a.toString()).apply();
    }

    public User findUser(String email) {
        for (User u : users()) if (u.email.equalsIgnoreCase(email)) return u;
        return null;
    }

    public User register(String name, String email, String pass) {
        if (email.trim().isEmpty() || pass.length() < 4 || name.trim().isEmpty()) return null;
        if (findUser(email) != null) return null;
        User u = new User();
        u.name = name.trim(); u.email = email.trim().toLowerCase(); u.salt = newSalt(); u.pass = hash(pass, u.salt);
        u.role = users().isEmpty() ? "admin" : "tourist";   // first account owns the app
        List<User> all = users(); all.add(u); saveUsers(all);
        sp.edit().putString("session", u.email).apply();
        return u;
    }

    public User login(String email, String pass) {
        User u = findUser(email);
        if (u == null) return null;
        boolean ok;
        if (u.salt == null || u.salt.isEmpty()) {
            // An account from before PBKDF2: check the old hash, then rewrite it properly.
            ok = u.pass.equals(legacyHash(u.email + ":" + pass));
            if (ok) {
                u.salt = newSalt();
                u.pass = hash(pass, u.salt);
                java.util.List<User> all = users();
                for (int i = 0; i < all.size(); i++) if (all.get(i).email.equalsIgnoreCase(u.email)) all.set(i, u);
                saveUsers(all);
            }
        } else {
            ok = u.pass.equals(hash(pass, u.salt));
        }
        if (!ok) return null;
        sp.edit().putString("session", u.email).apply();
        return u;
    }

    /**
     * Deletes one account locally the way the cloud does: the user and their sign-in go, and their
     * bookings stay as anonymous records with the money and the date kept.
     */
    public void deleteAccount(String email) {
        if (email == null) return;
        java.util.List<User> all = users();
        for (int i = all.size() - 1; i >= 0; i--) {
            User x = all.get(i);
            if (x.email != null && x.email.equalsIgnoreCase(email)) all.remove(i);
        }
        saveUsers(all);
        java.util.List<Booking> bs = bookings();
        for (Booking b : bs) {
            if (b.uid != null && b.uid.equalsIgnoreCase(email)) {
                b.uid = "";
                b.name = "";
                b.pickup = "";
            }
        }
        saveBookings(bs);
        logout();
    }

    public void logout() { sp.edit().remove("session").apply(); }

    /** Contact numbers for the guide, support and cancellations; each defaults until the admin changes it. */
    public static final String DEFAULT_CONTACT = "+201015194515";
    public static final String DEFAULT_BUSINESS = "Joe Sharm Travel";
    public static final String[] CONTACT_ROLES = {"guide", "support", "cancel"};
    /** A phone number as "+digits", or "" when it is not a usable number. */
    public static String cleanPhone(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        String t = raw.trim();
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            if (ch >= '0' && ch <= '9') sb.append(ch);
            else if (ch == '+' && i == 0) sb.append(ch);
            else if (ch == ' ' || ch == '-' || ch == '(' || ch == ')') continue;
            else return "";
        }
        String out = sb.toString();
        if (!out.startsWith("+")) {
            // No country code typed: this is an Egyptian number. 01012345678 -> +201012345678,
            // 1012345678 -> +201012345678. Anything that starts with + is left exactly as it is.
            String local = out;
            while (local.startsWith("0")) local = local.substring(1);
            // A number typed with its country code but without the plus: 201015194515 is already
            // Egyptian, and prefixing it again turns it into a number nobody owns.
            if (local.length() == 12 && local.startsWith("20")) local = local.substring(2);
            out = "+20" + local;
        }
        String digits = out.substring(1);
        if (digits.length() < 8 || digits.length() > 15) return "";
        return out;
    }
    public static Map<String, String> contactsFrom(Map<String, ?> raw) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        for (String r : CONTACT_ROLES) {
            Object v = raw == null ? null : raw.get(r);
            String n = v == null ? "" : cleanPhone(v.toString());
            out.put(r, n.isEmpty() ? DEFAULT_CONTACT : n);
        }
        Object bz = raw == null ? null : raw.get("business");
        String bs = bz == null ? "" : bz.toString().trim();
        out.put("business", bs.isEmpty() ? DEFAULT_BUSINESS : bs);
        return out;
    }
    public Map<String, String> contacts() {
        Map<String, String> raw = new HashMap<String, String>();
        try {
            JSONObject o = new JSONObject(sp.getString("contacts", "{}"));
            for (String r : CONTACT_ROLES) raw.put(r, o.optString(r, ""));
            raw.put("business", o.optString("business", ""));
        } catch (Exception e) { android.util.Log.w("JSStore", "saved contacts could not be read", e); }
        return contactsFrom(raw);
    }
    public void setContacts(Map<String, String> m) {
        JSONObject o = new JSONObject();
        try { for (String r : CONTACT_ROLES) o.put(r, m.get(r));
            String bz = m.get("business"); o.put("business", bz == null ? "" : bz); } catch (Exception e) { android.util.Log.w("JSStore", "contacts could not be written", e); }
        sp.edit().putString("contacts", o.toString()).apply();
    }

    public User session() {
        ensureAdmin();
        String e = sp.getString("session", "");
        return e.isEmpty() ? null : findUser(e);
    }

    /** Safety net: the app must always have an admin. If none is left (for example the only admin
     *  changed their own role), the earliest registered account becomes admin again. Data is kept. */
    private void ensureAdmin() {
        List<User> all = users();
        if (all.isEmpty()) return;
        for (User u : all) if ("admin".equals(u.role)) return;
        all.get(0).role = "admin";
        saveUsers(all);
    }

    public void setRole(String email, String role) {
        List<User> all = users();
        int admins = 0;
        for (User u : all) if ("admin".equals(u.role)) admins++;
        for (User u : all) {
            if (!u.email.equalsIgnoreCase(email)) continue;
            // The last admin cannot be demoted, so nobody can lock themselves out.
            if ("admin".equals(u.role) && !"admin".equals(role) && admins <= 1) return;
            u.role = role;
        }
        saveUsers(all);
    }

    // ---------- trips ----------
    public List<Trip> trips() {
        List<Trip> out = new ArrayList<Trip>();
        try {
            JSONArray a = new JSONArray(sp.getString("trips", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(Trip.from(a.getJSONObject(i)));
        } catch (Exception e) { android.util.Log.w("JSStore", "saved trips could not be read", e); }
        return out;
    }

    private void saveTrips(List<Trip> list) {
        JSONArray a = new JSONArray();
        for (Trip t : list) a.put(t.j());
        sp.edit().putString("trips", a.toString()).apply();
    }

    public Trip trip(String id) {
        for (Trip t : trips()) if (t.id.equals(id)) return t;
        return null;
    }

    public void addTrip(Trip t) {
        if (t.id == null || t.id.isEmpty()) t.id = "t" + System.currentTimeMillis();
        List<Trip> all = trips(); all.add(t); saveTrips(all);
    }

    public void updateTrip(Trip t) {
        List<Trip> all = trips();
        for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(t.id)) all.set(i, t);
        saveTrips(all);
    }

    public void deleteTrip(String id) {
        List<Trip> all = trips();
        for (int i = all.size() - 1; i >= 0; i--) if (all.get(i).id.equals(id)) all.remove(i);
        saveTrips(all);
    }

    /** Trip types, in the order joesharmtravel.com lists its categories. */
    public static final String[] CATS = {"all-excursions", "adventures-trips", "safari-excursions",
            "sea-excursions", "spa-turkish-bath", "activities", "offers"};

    /** String key of a category's translated name. */
    public static String catKey(String cat) { return "cat_" + cat.replace('-', '_'); }

    /**
     * A trip's category. Trips saved before categories existed fall back to the category of the
     * matching demo trip, or to the general excursions group when nothing matches.
     */
    public static String catOf(Trip t) {
        if (t.cat != null && !t.cat.isEmpty()) return t.cat;
        if ("t_demo_251".equals(t.id)) return "adventures-trips";
        if ("t_demo_324".equals(t.id) || "t_demo_339".equals(t.id)) return "safari-excursions";
        if ("t_demo_316".equals(t.id) || "t_demo_310".equals(t.id)
                || "t_demo_265".equals(t.id) || "t_demo_341".equals(t.id)) return "sea-excursions";
        return "all-excursions";
    }

    /** Seats already taken on one departure, counted from confirmed bookings. */
    public int bookedSeats(String tripId, String start) {
        int n = 0;
        String want = minute(start);
        for (Booking b : bookings()) {
            if (b.cancelled()) continue;
            String bTrip = b.tripDocId == null || b.tripDocId.isEmpty() ? b.tripId : b.tripDocId;
            String bKey = b.departureKey == null || b.departureKey.isEmpty() ? b.date : b.departureKey;
            if (bTrip.equals(tripId) && minute(bKey).equals(want)) n += b.seats;
        }
        return n;
    }


    /** "2026-12-17 08:30" and "2026-12-17 08:30:00" are the same departure: compare to the minute. */
    static String minute(String s) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() > 16 ? t.substring(0, 16) : t;
    }

    /** Every departure this trip offers from now on, each with its own seats left. */
    public List<Departure> departures(String tripId) {
        List<Departure> out = new ArrayList<Departure>();
        Trip t = trip(tripId);
        if (t == null) return out;
        int total = Math.max(1, t.seatsTotal);
        int dur = Sched.durMin(t);
        for (String s : t.upcomingStarts()) {
            out.add(new Departure(tripId, s, Sched.end(s, dur), total,
                    Math.max(0, total - bookedSeats(tripId, s))));
        }
        return out;
    }

    public Departure departure(String tripId, String start) {
        if (start == null) return null;
        for (Departure d : departures(tripId)) if (d.start.equals(start)) return d;
        return null;
    }

    // ---------- bookings ----------
    public List<Booking> bookings() {
        List<Booking> out = new ArrayList<Booking>();
        try {
            JSONArray a = new JSONArray(sp.getString("bookings", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(Booking.from(a.getJSONObject(i)));
        } catch (Exception e) { android.util.Log.w("JSStore", "saved bookings could not be read", e); }
        return out;
    }

    private void saveBookings(List<Booking> list) {
        JSONArray a = new JSONArray();
        for (Booking b : list) a.put(b.j());
        sp.edit().putString("bookings", a.toString()).apply();
    }

    public Booking booking(String id) {
        for (Booking b : bookings()) if (b.id.equals(id)) return b;
        return null;
    }

    /** Saves one booking back into local storage (used after the guide marks the cash as collected). */
    public void saveBooking(Booking b) {
        List<Booking> all = bookings();
        for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(b.id)) { all.set(i, b); saveBookings(all); return; }
        all.add(b); saveBookings(all);
    }

    // ---------- cash taken with no signal (ADM-19) ----------
    /** A payment the desk took while the marina had no network: written to the phone now, sent later. */
    public static class PendingPay {
        public String bookingId = "", by = "", opId = "";
        public long amount = 0, amountUsd = 0, ts = 0;

        public JSONObject j() {
            JSONObject o = new JSONObject();
            try {
                o.put("bookingId", bookingId); o.put("by", by); o.put("opId", opId);
                o.put("amount", amount); o.put("ts", ts);
            } catch (Exception e) { android.util.Log.w("JSStore", "pending payment could not be written", e); }
            return o;
        }

        public static PendingPay from(JSONObject o) {
            PendingPay p = new PendingPay();
            p.bookingId = o.optString("bookingId", "");
            p.by = o.optString("by", "");
            p.opId = o.optString("opId", "");
            p.amountUsd = o.optLong("amountUsd", 0);
            p.amount = o.optLong("amount", 0);
            p.ts = o.optLong("ts", 0);
            return p;
        }
    }

    /**
     * 1.100: a cancellation the phone owes the server. A Firestore transaction needs a live
     * connection and is never queued offline, so a cancel pressed with no network used to die with
     * the sheet that asked for it. This is the same queue the desk's cash already uses, for the
     * one write that must survive the sheet, the screen and the app being closed.
     */
    public static class PendingCancel {
        public String bookingId = "", reasonKey = "", reason = "", note = "";
        public long refundChoice = -1, ts = 0;
        public boolean desk = false;   // the desk's cancel carries a reason; the guest's carries none

        public JSONObject j() {
            JSONObject o = new JSONObject();
            try {
                o.put("bookingId", bookingId); o.put("desk", desk);
                o.put("reasonKey", reasonKey); o.put("reason", reason);
                o.put("note", note); o.put("refundChoice", refundChoice); o.put("ts", ts);
            } catch (Exception e) { android.util.Log.w("JSStore", "pending cancel could not be written", e); }
            return o;
        }

        public static PendingCancel from(JSONObject o) {
            PendingCancel c = new PendingCancel();
            c.bookingId = o.optString("bookingId", "");
            c.desk = o.optBoolean("desk", false);
            c.reasonKey = o.optString("reasonKey", "");
            c.reason = o.optString("reason", "");
            c.note = o.optString("note", "");
            c.refundChoice = o.optLong("refundChoice", -1);
            c.ts = o.optLong("ts", 0);
            return c;
        }
    }

    public List<PendingCancel> pendingCancels() { return pendingCancels(sp); }

    public void addPendingCancel(PendingCancel c) { addPendingCancel(sp, c); }

    public void removePendingCancel(String bookingId) { removePendingCancel(sp, bookingId); }

    public boolean hasPendingCancel(String bookingId) { return hasPendingCancel(sp, bookingId); }

    public static List<PendingCancel> pendingCancels(SharedPreferences sp) {
        List<PendingCancel> out = new ArrayList<PendingCancel>();
        try {
            JSONArray a = new JSONArray(sp.getString("pendingCancels", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(PendingCancel.from(a.getJSONObject(i)));
        } catch (Exception e) { android.util.Log.w("JSStore", "pending cancels could not be read", e); }
        return out;
    }

    private static void savePendingCancels(SharedPreferences sp, List<PendingCancel> list) {
        JSONArray a = new JSONArray();
        for (PendingCancel c : list) a.put(c.j());
        // 1.100: a queue that has to survive the process being killed cannot be handed to
        // a background thread. commit() writes the bytes now.
        sp.edit().putString("pendingCancels", a.toString()).commit();
    }

    /** One cancel per booking: a second press while the first is still owed adds nothing. */
    public static void addPendingCancel(SharedPreferences sp, PendingCancel c) {
        List<PendingCancel> all = pendingCancels(sp);
        for (PendingCancel q : all) if (q.bookingId.equals(c.bookingId)) return;
        all.add(c);
        savePendingCancels(sp, all);
    }

    public static void removePendingCancel(SharedPreferences sp, String bookingId) {
        List<PendingCancel> all = pendingCancels(sp);
        for (int i = 0; i < all.size(); i++)
            if (all.get(i).bookingId.equals(bookingId)) { all.remove(i); savePendingCancels(sp, all); return; }
    }

    public static boolean hasPendingCancel(SharedPreferences sp, String bookingId) {
        for (PendingCancel c : pendingCancels(sp)) if (c.bookingId.equals(bookingId)) return true;
        return false;
    }

    public List<PendingPay> pendingPays() { return pendingPays(sp); }

    public void addPendingPay(PendingPay p) { addPendingPay(sp, p); }

    public void removePendingPay(String opId) { removePendingPay(sp, opId); }

    public boolean hasPendingPay(String bookingId) { return hasPendingPay(sp, bookingId); }

    /** The same queue over any prefs file, so the screen adapter can hold it without a Store. */
    public static List<PendingPay> pendingPays(SharedPreferences sp) {
        List<PendingPay> out = new ArrayList<PendingPay>();
        try {
            JSONArray a = new JSONArray(sp.getString("pendingPays", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(PendingPay.from(a.getJSONObject(i)));
        } catch (Exception e) { android.util.Log.w("JSStore", "pending payments could not be read", e); }
        return out;
    }

    private static void savePendingPays(SharedPreferences sp, List<PendingPay> list) {
        JSONArray a = new JSONArray();
        for (PendingPay p : list) a.put(p.j());
        sp.edit().putString("pendingPays", a.toString()).apply();
    }

    public static void addPendingPay(SharedPreferences sp, PendingPay p) {
        List<PendingPay> all = pendingPays(sp);
        for (PendingPay q : all) if (q.opId.equals(p.opId)) return;
        all.add(p);
        savePendingPays(sp, all);
    }

    public static void removePendingPay(SharedPreferences sp, String opId) {
        List<PendingPay> all = pendingPays(sp);
        for (int i = 0; i < all.size(); i++) if (all.get(i).opId.equals(opId)) { all.remove(i); savePendingPays(sp, all); return; }
    }

    public static boolean hasPendingPay(SharedPreferences sp, String bookingId) {
        for (PendingPay p : pendingPays(sp)) if (p.bookingId.equals(bookingId)) return true;
        return false;
    }

    /** The guest's number as it was typed at the desk. The booking document may not carry it, so the
     *  phone keeps its own copy and every screen falls back to it. */
    public static void saveLocalPhone(SharedPreferences sp, String bookingId, String phone) {
        if (bookingId == null || bookingId.isEmpty()) return;
        try {
            JSONObject o = new JSONObject(sp.getString("bookingPhones", "{}"));
            o.put(bookingId, phone == null ? "" : phone);
            sp.edit().putString("bookingPhones", o.toString()).apply();
        } catch (Exception e) { android.util.Log.w("JSStore", "local phone could not be written", e); }
    }

    public static String localPhone(SharedPreferences sp, String bookingId) {
        try {
            JSONObject o = new JSONObject(sp.getString("bookingPhones", "{}"));
            return o.optString(bookingId, "");
        } catch (Exception e) { return ""; }
    }

    public String newCode() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) sb.append(CODE_CHARS.charAt(rnd.nextInt(CODE_CHARS.length())));
        return sb.toString();
    }

    /** Books seats. Returns the ticket code, or null when there is not enough room. */
    public String book(String tripId, User u, int seats, int li) { return book(tripId, u, seats, li, "", ""); }

    public String book(String tripId, User u, int seats, int li, String pickup, String when) {
        Trip t = trip(tripId);
        if (t == null || !t.active || seats < 1 || seats > 20) return null;
        Departure d = departure(tripId, when);
        if (d == null || d.seatsLeft < seats) return null;
        Booking b = new Booking();
        b.id = "b" + System.currentTimeMillis();
        b.code = newCode();
        b.tripId = t.id;
        b.tripDocId = t.id;
        b.title = t.title(li);
        b.date = d.start;
        b.departureKey = d.start;
        b.pickup = pickup == null ? "" : pickup.trim();
        b.uid = u.email;
        b.name = u.name;
        b.seats = seats;
        b.ts = System.currentTimeMillis();
        b.amount = t.price * seats;
        b.amountUsd = t.usdPrice() * seats;
        b.endsAt = d.endsAt;
        List<Booking> all = bookings(); all.add(b); saveBookings(all);
        return b.code;
    }

    /** Hours left before the departure starts. NaN when the booking carries no usable start time. */
    public static double hoursToStart(Booking b) {
        if (b == null) return Double.NaN;
        // A booking that carries only a day is treated as leaving at the end of that day.
        String when = b.date == null ? "" : b.date.trim();
        if (when.length() == 10) when = when + " 23:59";
        // Sharm time: the stored wall clock is the trip's own clock, never the phone's.
        java.util.Date t = Dates.parseIn(when, TRIP_ZONE);
        if (t == null) return Double.NaN;
        return (t.getTime() - System.currentTimeMillis()) / 3600000.0;
    }

    /** The cancellation window, in hours before departure. One number, one place. */
    /** The free-cancellation window, in hours before departure. One number, one place. */
    public static final int CANCEL_WINDOW_HOURS = 24;

    /** Every departure time in the data is Sharm wall clock. One name for it, used by every sum. */
    public static final String TRIP_ZONE = "Africa/Cairo";

    /**
     * The fixed rate a trip price falls back to when the trip carries no dollar price of its own.
     * It is never applied to money that was already recorded: a booking keeps the number it was
     * given, and no screen multiplies a stored amount on its way to the desk.
     */
    public static final double EUR_TO_USD = 1.10;

    /**
     * Cancelling closes CANCEL_WINDOW_HOURS before departure. A departure whose time cannot be read
     * is not a licence to cancel: without a real deadline there is no way to say a refund is due.
     */
    public static boolean cancelAllowed(Booking b) {
        return cancelAllowed(b, CANCEL_WINDOW_HOURS);
    }


    /**
     * The same test against the window the office actually set (settings/config cancelHours), which
     * is the number the server rule enforces. The constant is only the fallback for a device with
     * no settings yet.
     */
    public static boolean cancelAllowed(Booking b, int hours) {
        double h = hoursToStart(b);
        return !Double.isNaN(h) && h >= hours;
    }


    /**
     * True while a trip's next departure is still inside the free-cancellation window. A line that
     * promises free cancellation has to be computed at the moment it is drawn: after the deadline
     * the same sentence is a promise the app cannot keep.
     */
    public static boolean cancelWindowOpen(Trip t) {
        return cancelWindowOpen(t, CANCEL_WINDOW_HOURS);
    }


    public static boolean cancelWindowOpen(Trip t, int hours) {
        if (t == null) return false;
        String start = t.nextStart();
        if (start == null || start.trim().isEmpty()) return false;
        java.util.Date d = Dates.parseIn(start, TRIP_ZONE);
        if (d == null) return false;
        return System.currentTimeMillis() < d.getTime() - hours * 3600000L;
    }

    /** The instant the free-cancellation window closes, or 0 when the departure time is unreadable. */
    public static long cancelDeadlineMillis(Booking b) {
        return cancelDeadlineMillis(b, CANCEL_WINDOW_HOURS);
    }


    public static long cancelDeadlineMillis(Booking b, int hours) {
        if (b == null) return 0;
        String when = b.date == null ? "" : b.date.trim();
        if (when.length() == 10) when = when + " 23:59";
        java.util.Date t = Dates.parseIn(when, TRIP_ZONE);
        return t == null ? 0 : t.getTime() - hours * 3600000L;
    }


    /**
     * What the desk owes back if this booking is cancelled right now, in the ledger's euro.
     * The single source of truth: the cancel sheet shows this number and the cancel write stores it,
     * so a promise on screen and the record behind it can never disagree.
     * 0 means nothing is due - no trip policy, a trip that does not promise the money back, or a
     * booking already past the window.
     */
    public long refundDue(Booking b) {
        return refundDue(b, CANCEL_WINDOW_HOURS);
    }


    public long refundDue(Booking b, int hours) {
        Trip t = b == null ? null : trip(b.tripId);
        return refundDue(b, t != null, t == null ? "" : t.am, hours);
    }


    /**
     * The same decision from data the caller already holds, so the cancel write (which runs inside a
     * transaction and has no Store) reaches the same answer as the sheet.
     */
    public static long refundDue(Booking b, boolean tripKnown, String amenities) {
        return refundDue(b, tripKnown, amenities, CANCEL_WINDOW_HOURS);
    }


    /** The same decision against the window the office set, so the sheet and the rule agree. */
    public static long refundDue(Booking b, boolean tripKnown, String amenities, int hours) {
        if (b == null || b.cancelled() || !tripKnown) return 0;
        if (amenities == null || !("," + amenities + ",").contains(",cancel,")) return 0;
        if (!cancelAllowed(b, hours)) return 0;
        return b.paidUsd();
    }

    /** True when this trip promises the money back. The admin ticks the "cancel" amenity on the trip. */
    public boolean freeCancel(Trip t) {
        return t != null && ("," + t.am + ",").contains(",cancel,");
    }

    /** Cancels a booking. Its seats go back to that departure, which is derived from bookings. */
    public boolean cancel(String bookingId) {
        Booking b = booking(bookingId);
        if (b == null || b.cancelled()) return false;
        if (!cancelAllowed(b)) return false;
        b.status = "cancelled";
        // Whoever is signed in is the one who cancelled: an admin reading a booking must not be
        // recorded as the tourist. "tourist" stays only for a device with no account at all.
        User who = session();
        b.cancelledBy = who != null && who.uid != null && !who.uid.isEmpty() ? who.uid : "tourist";
        b.cancelledAt = System.currentTimeMillis();
        b.refundAmount = refundDue(b);
        b.refunded = b.refundAmount == 0;
        List<Booking> all = bookings();
        for (int i = 0; i < all.size(); i++) if (all.get(i).id.equals(b.id)) all.set(i, b);
        saveBookings(all);
        return true;
    }


    // ---------- reviews ----------
    public List<Review> reviews(String tripId, boolean includeHidden) {
        List<Review> out = new ArrayList<Review>();
        try {
            JSONArray a = new JSONArray(sp.getString("reviews", "[]"));
            for (int i = 0; i < a.length(); i++) {
                Review r = Review.from(a.getJSONObject(i));
                if (!r.tripId.equals(tripId)) continue;
                if (r.hidden && !includeHidden) continue;
                out.add(r);
            }
        } catch (Exception e) { android.util.Log.w("JSStore", "saved list could not be read", e); }
        return out;
    }

    public List<Review> reviewsAll() { return allReviews(); }

    private List<Review> allReviews() {
        List<Review> out = new ArrayList<Review>();
        try {
            JSONArray a = new JSONArray(sp.getString("reviews", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(Review.from(a.getJSONObject(i)));
        } catch (Exception e) { android.util.Log.w("JSStore", "saved reviews could not be read", e); }
        return out;
    }

    private void saveReviews(List<Review> list) {
        JSONArray a = new JSONArray();
        for (Review r : list) a.put(r.j());
        sp.edit().putString("reviews", a.toString()).apply();
    }

    /** Adds a review. Rating is clamped to 1..5, comment to 1000 chars, photos to 3. */
    public Review addReview(String tripId, User u, int rating, String comment, List<String> photos) {
        Review r = new Review();
        r.id = "r" + System.currentTimeMillis();
        r.tripId = tripId; r.uid = u.email; r.name = u.name;
        r.rating = Math.max(1, Math.min(5, rating));
        r.comment = comment == null ? "" : (comment.length() > 1000 ? comment.substring(0, 1000) : comment);
        if (photos != null) for (int i = 0; i < photos.size() && i < 3; i++) r.photos.add(photos.get(i));
        r.ts = System.currentTimeMillis();
        List<Review> all = allReviews(); all.add(r); saveReviews(all);
        return r;
    }

    public void setReviewHidden(String id, boolean hidden) {
        List<Review> all = allReviews();
        for (Review r : all) if (r.id.equals(id)) r.hidden = hidden;
        saveReviews(all);
    }

    /** Average of visible ratings, or 0 when there are none (the UI then shows no rating). */
    public double avgRating(String tripId) {
        List<Review> rs = reviews(tripId, false);
        if (rs.isEmpty()) return 0;
        int sum = 0;
        for (Review r : rs) sum += r.rating;
        return sum / (double) rs.size();
    }

    public int reviewCount(String tripId) { return reviews(tripId, false).size(); }

    // ---------- demo data ----------
    public boolean isEmpty() { return trips().isEmpty(); }

    /** PBKDF2-HMAC-SHA256, 120k rounds, random salt per account. Never the password itself. */
    static String hash(String password, String saltHex) {
        try {
            javax.crypto.SecretKeyFactory f = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(
                    password == null ? new char[0] : password.toCharArray(), fromHex(saltHex), 120000, 256);
            return toHex(f.generateSecret(spec).getEncoded());
        } catch (Exception e) { return ""; }
    }

    /** The old single-round SHA-256 hash, kept only to migrate an existing local account once. */
    static String legacyHash(String value) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(("joesharm-offline:" + value).getBytes("UTF-8"));
            return toHex(d);
        } catch (Exception e) { return ""; }
    }

    /** 16 random bytes as hex, one per account. */
    static String newSalt() {
        byte[] b = new byte[16];
        new java.security.SecureRandom().nextBytes(b);
        return toHex(b);
    }

    static String toHex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }

    static byte[] fromHex(String hex) {
        if (hex == null) return new byte[0];
        int n = hex.length() / 2;
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return out;
    }

}
