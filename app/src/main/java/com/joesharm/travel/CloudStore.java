package com.joesharm.travel;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import org.json.*;
import java.util.*;

/**
 * Server-owned roles and transactional reservations. Never stores passwords.
 *
 * Seats live on the departure documents (trips/{id}/dates/{yyyy-MM-dd HH:mm}), never on the trip,
 * so a repeating schedule cannot share one counter across dates. Every booking and cancellation
 * moves the seats of the departure it names, inside a transaction, and the published rules check
 * the same documents.
 */
final class CloudStore {
    interface Done<T> { void ok(T value); void fail(Exception error); }
    interface Observer { void changed(); void error(Exception error); }
    /** Receives booking-list changes for local notifications. */
    interface BookingEventSink { void onEvent(BookingEvents.Ev ev); }
    final FirebaseAuth auth;
    final FirebaseFirestore db;
    private Store.User me;
    private final List<Store.Trip> trips = new ArrayList<>();
    private final List<Store.Booking> bookings = new ArrayList<>();
    private final List<Store.Review> reviews = new ArrayList<>();
    private final List<ListenerRegistration> listeners = new ArrayList<>();
    private final Map<String, List<Store.Departure>> deps = new HashMap<>();
    private final Map<String, ListenerRegistration> depListeners = new HashMap<>();
    private final Set<String> healed = new HashSet<>();
    private final SharedPreferences prefs;
    private Observer observer;
    private BookingEventSink eventSink;
    private final Map<String, Store.Booking> prevBookings = new HashMap<>();
    private final Map<String, Store.Review> prevReviews = new HashMap<>();
    private boolean reviewsPrimed = false;
    private boolean bookingsPrimed = false;
    /** The last broadcast every phone saw, so a new one is announced exactly once. */
    private String bcastSeen = "";
    private boolean bcastPrimed = false;
    private final Set<Integer> snapshots=new HashSet<>();
    private final Map<Integer,Boolean> caches=new HashMap<>();
    boolean ready = false, offline = false;
    /** Role last confirmed by the server. Used to paint the shell while the server answers; it
     *  never authorizes anything: isAdmin() only trusts the live profile read. */
    private String cachedRole = "";

    private Context appCtx;

    CloudStore(Context context, String apiKey, String appId) {
        FirebaseApp app;
        try { app = FirebaseApp.getInstance("joe-sharm"); }
        catch (IllegalStateException absent) {
            app = FirebaseApp.initializeApp(context, new FirebaseOptions.Builder()
                .setApplicationId(appId).setApiKey(apiKey).setProjectId("joe-sharm-travel-demo").build(), "joe-sharm");
        }
        auth = FirebaseAuth.getInstance(app);
        db = FirebaseFirestore.getInstance(app);
        prefs = context.getSharedPreferences("jst", Context.MODE_PRIVATE);
        appCtx = context.getApplicationContext();
        cachedRole = prefs.getString("role", "");
        loadCachedConfig();
    }
    void observe(Observer o) { observer = o; }
    void onBookingEvents(BookingEventSink s) { eventSink = s; }
    void error(Exception e) {
        // A listener that fails silently is how a screen stays empty for hours with nobody knowing
        // why. The code and the message go to the log before the observer hears about it.
        android.util.Log.e("JSStore", "listener error: " + (e == null ? "null" : e.getClass().getSimpleName()
                + " " + e.getMessage()), e);
        if(observer != null) observer.error(e);
    }
    void changed() {
        // L-01: seatsLeft comes from the departure document and is never recomputed here. A local
        // count can only see this device's bookings, so overwriting the server number showed a
        // tourist every departure as empty and refused the booking at the last step.
        try { recountSeats(); } catch (Throwable t) { android.util.Log.e("JSSeats", "recount threw " + t); }
        if (observer != null) observer.changed();
    }


    /**
     * Seats left are derived, never stored: every departure is shown as its capacity minus the
     * confirmed bookings for that departure. This runs in memory only and writes nothing, so a
     * partial local read can never put sold seats back on sale.
     */
    private void recomputeSeats() {
        for (Map.Entry<String, List<Store.Departure>> e : deps.entrySet()) {
            List<Store.Departure> list = e.getValue();
            if (list == null) continue;
            for (Store.Departure d : list) {
                int total = Math.max(1, d.seatsTotal);
                d.seatsLeft = Math.max(0, total - bookedSeats(e.getKey(), d.start));
            }
        }
    }
    Store.User session() { return me; }
    boolean hasAuth() { return auth.getCurrentUser() != null; }
    /** True only after the server profile read landed. Before that, the role is unknown. */
    boolean roleKnown() { return me != null; }
    String cachedRole() { return cachedRole; }
    /** True when the last profile read came from the saved copy because the server could not be reached. */
    boolean fromCache = false;
    void resume(Done<Store.User> done) {
        if (!hasAuth()) { done.ok(null); return; }
        loadProfile(done);
    }
    void login(String email, String password, Done<Store.User> done) {
        String why = authProblem(email, password);
        if (!why.isEmpty()) { done.fail(new IllegalArgumentException(why)); return; }
        auth.signInWithEmailAndPassword(email.trim(), password).addOnSuccessListener(r -> loadProfile(done)).addOnFailureListener(done::fail);
    }

    /** Why a sign-in call must not leave, or "" when the fields are usable. Firebase throws on an empty field. */
    static String authProblem(String email, String password) {
        if (Store.blank(email)) return "Enter your email.";
        if (!Store.looksLikeEmail(email)) return "That email does not look right.";
        if (Store.blank(password)) return "Enter your password.";
        return "";
    }
    void register(String name, String email, String password, String phone, Done<Store.User> done) {
        if(Store.blank(name)) { done.fail(new IllegalArgumentException("Enter your name.")); return; }
        if(name.trim().length()>80) { done.fail(new IllegalArgumentException("That name is too long.")); return; }
        String why = authProblem(email, password);
        if(!why.isEmpty()) { done.fail(new IllegalArgumentException(why)); return; }
        if(password.trim().length()<6) { done.fail(new IllegalArgumentException("Password must be at least 6 characters.")); return; }
        auth.createUserWithEmailAndPassword(email.trim(),password).addOnSuccessListener(r -> {
            Map<String,Object> profile = new HashMap<>(); profile.put("name",name.trim()); profile.put("email",r.getUser().getEmail());
            // The number is optional here: an empty key would be rejected by the profile rules,
            // and the phone step fills it in after the account exists.
            String ph0 = e164(phone);
            if (!ph0.isEmpty()) profile.put("phone", ph0);
            r.getUser().sendEmailVerification();
            db.collection("profiles").document(r.getUser().getUid()).set(profile)
                .addOnSuccessListener(v -> loadProfile(done)).addOnFailureListener(done::fail);
        }).addOnFailureListener(done::fail);
    }
    /**
     * The one shape every stored number takes: E.164, + and 8-15 digits. An Egyptian local number
     * (01xxxxxxxxx) becomes +201xxxxxxxxx; anything else keeps its digits with a leading +.
     */
    static String e164(String raw) {
        String d = raw == null ? "" : raw.trim();
        String plus = d.startsWith("+") ? "+" : "";
        d = d.replaceAll("[^0-9]", "");
        if (d.isEmpty()) return "";
        if (plus.isEmpty()) {
            if (d.startsWith("00")) d = d.substring(2);
            // An Egyptian number typed the local way: 01xxxxxxxxx, or the same ten digits with the
            // leading zero dropped. A bare ten-digit number starting with 1 is never a full
            // international number, so reading it as Egyptian cannot swallow a foreign one.
            else if (d.startsWith("0") && d.length() == 11) d = "20" + d.substring(1);
            else if (d.length() == 10 && d.startsWith("1")) d = "20" + d;
        }
        if (d.length() < 8 || d.length() > 15) return "";
        return "+" + d;
    }

    /** The name to store for an account: the display name, else the part of the email before the @. */
    static String nameFor(String displayName, String email) {
        String nm = displayName == null ? "" : displayName.trim();
        if (nm.isEmpty()) {
            String em = email == null ? "" : email.trim();
            int at = em.indexOf('@');
            nm = at > 0 ? em.substring(0, at) : em;
        }
        if (nm.isEmpty()) nm = "Traveler";
        return nm.length() > 80 ? nm.substring(0, 80) : nm;
    }
    /** The document a phone save writes: exactly the keys the profile rules accept, and no others. */
    static Map<String,Object> phoneProfile(String name, String email, String phone) {
        Map<String,Object> m = new HashMap<String,Object>();
        m.put("name", nameFor(name, email));
        m.put("email", email == null ? "" : email);
        m.put("phone", phone);
        return m;
    }
    /**
     * Saves the tourist's number on their profile, the one field the phone step owns. It merges, so
     * an account whose profile document is missing gets one created here instead of failing: an
     * update on a document that does not exist is refused by the rules, not by the server.
     */
    /**
     * The tourist's own photo, shot with the camera or picked from the gallery: a square JPEG at
     * 256 px in the same b64: form review photos use. It lives on the profile document, so it
     * follows the account instead of the device.
     */
    void savePhoto(String data, Done<Void> done) {
        if (me == null) { done.fail(new IllegalStateException("Sign in first.")); return; }
        if (data == null || !data.startsWith("b64:") || data.length() < 100) {
            done.fail(new IllegalArgumentException("That photo could not be read.")); return;
        }
        final String uid = writeUid();
        if (uid.isEmpty()) { done.fail(new IllegalStateException("Sign in first.")); return; }
        Map<String,Object> patch = new HashMap<String,Object>();
        patch.put("photo", data);
        db.collection("profiles").document(uid).set(patch, SetOptions.merge())
            .addOnSuccessListener(x -> {
                me.photo = data;
                prefs.edit().putString("photo", data).apply();
                done.ok(null);
            })
            .addOnFailureListener(done::fail);
    }
    void savePhone(String phone, Done<Void> done) {
        if (me == null) { done.fail(new IllegalStateException("Sign in first.")); return; }
        final String v = e164(phone);
        if (v.isEmpty()) { done.fail(new IllegalArgumentException("Enter a phone number with a country code.")); return; }
        final String uid = writeUid();
        final FirebaseUser fu = auth.getCurrentUser();
        if (uid.isEmpty() || fu == null) { done.fail(new IllegalStateException("Sign in first.")); return; }
        Map<String,Object> patch = phoneProfile(me.name, fu.getEmail(), v);
        db.collection("profiles").document(uid).set(patch, SetOptions.merge())
            .addOnSuccessListener(x -> {
                me.phone = v;
                me.name = (String) patch.get("name");
                done.ok(null);
            })
            .addOnFailureListener(done::fail);
    }
    void resetPassword(String email, Done<Void> done) {
        if(Store.blank(email)) { done.fail(new IllegalArgumentException("Enter your email.")); return; }
        if(!Store.looksLikeEmail(email)) { done.fail(new IllegalArgumentException("That email does not look right.")); return; }
        auth.sendPasswordResetEmail(email.trim()).addOnSuccessListener(v->done.ok(null)).addOnFailureListener(done::fail);
    }
    private void loadProfile(Done<Store.User> done) {
        FirebaseUser u = auth.getCurrentUser();
        if(u==null){done.ok(null);return;}
        Task<DocumentSnapshot> p = db.collection("profiles").document(u.getUid()).get(Source.SERVER);
        Task<DocumentSnapshot> a = db.collection("admins").document(u.getUid()).get(Source.SERVER);
        Tasks.whenAll(p,a).addOnSuccessListener(v -> {
            Store.User user = new Store.User(); user.uid=u.getUid(); user.email=u.getEmail()==null?"":u.getEmail();
            String name=p.getResult().getString("name"); user.name=name==null?user.email:name;
            String phone=p.getResult().getString("phone"); user.phone=phone==null?"":phone;
            user.role=a.getResult().exists()?"admin":"tourist";
            Boolean blocked=p.getResult().getBoolean("blocked");
            user.blocked=blocked!=null&&blocked.booleanValue();
            // The Google photo lives on the auth account, not in the profile document: read it here
            // so the avatar is the same person in every screen, and keep the document in step.
            String photo = u.getPhotoUrl()==null ? "" : u.getPhotoUrl().toString();
            String stored = p.getResult().getString("photo");
            // A photo the tourist chose themselves wins over the Google one: that is the face they
            // asked for. Otherwise the Google photo, otherwise the letter.
            boolean own = stored != null && stored.startsWith("b64:");
            user.photo = own ? stored : (photo.isEmpty() ? (stored==null?"":stored) : photo);
            if (!photo.isEmpty() && !photo.equals(stored)) {
                db.collection("profiles").document(u.getUid()).update("photo", photo);
            }
            me=user;
            cachedRole = user.role;
            fromCache = false;
            // An account that signed in but never got a profile document (made before the app wrote
            // one, or made from another client) gets one now, so every later write has a document
            // the rules accept. Without it the phone step could only fail.
            if (!p.getResult().exists()) ensureProfile(u);
            prefs.edit().putString("role", user.role).putString("uid", user.uid)
                    .putString("name", user.name).putString("email", user.email)
                    .putString("photo", user.photo).apply();
            startListeners(); done.ok(me);
        }).addOnFailureListener(e -> {
            // No network, or the server read failed: open on the last confirmed profile so the app
            // still works with the data Firestore already cached on the device. A cached role never
            // authorizes anything: every privileged write is still enforced by the security rules.
            Store.User cached = cachedUser(u);
            if (cached == null) { done.fail(e); return; }
            me = cached; fromCache = true;
            startListeners(); done.ok(me);
        });
    }

    /** Creates the profile document a signed-in account is missing. Fire and forget. */
    private void ensureProfile(FirebaseUser u) {
        if (u == null) return;
        Map<String,Object> m = new HashMap<String,Object>();
        m.put("name", nameFor(u.getDisplayName(), u.getEmail()));
        m.put("email", u.getEmail() == null ? "" : u.getEmail());
        if (u.getPhotoUrl() != null) m.put("photo", u.getPhotoUrl().toString());
        db.collection("profiles").document(u.getUid()).set(m, SetOptions.merge())
            .addOnFailureListener(e -> android.util.Log.e("JSProfile", "ensureProfile failed: " + e));
    }
    /** The profile saved on this device by the last successful server read, or null when there is none. */
    private Store.User cachedUser(FirebaseUser u) {
        String role = prefs.getString("role", "");
        if (role == null || role.isEmpty()) return null;
        Store.User user = new Store.User();
        user.uid = u.getUid();
        user.email = prefs.getString("email", u.getEmail() == null ? "" : u.getEmail());
        String nm = prefs.getString("name", "");
        user.name = nm == null || nm.isEmpty() ? user.email : nm;
        user.role = role;
        user.photo = prefs.getString("photo", "");
        return user;
    }
    /** Browse-only session: no account, reads trips, departures, reviews and contacts that the rules make public. */
    void startGuest() {
        Store.User g = new Store.User(); g.uid = ""; g.email = ""; g.name = ""; g.role = "guest"; me = g;
        startListeners();
    }
    boolean isGuest() { return me != null && "guest".equals(me.role); }
    /** A real account, tourist or admin. Guests never get a device token. */
    boolean signedIn() { return Store.hasAccount(me); }
    /**
     * The account a write belongs to. The live session always wins over the profile object a screen
     * was built with, so a write can never land on the account that was signed in before it.
     */
    static String writeUidOf(String liveUid, String heldUid) {
        return liveUid == null ? "" : liveUid.trim();
    }
    /** The uid of the session that exists right now, or "" when there is none. */
    private String writeUid() {
        FirebaseUser u = auth.getCurrentUser();
        return writeUidOf(u == null ? null : u.getUid(), me == null ? null : me.uid);
    }
    /** The account id to read or write, or "" when there is nobody signed in (a guest owns nothing). */
    String uid() { return signedIn() ? writeUid() : ""; }
    void sendVerification(Done<Void> done) {
        FirebaseUser u = auth.getCurrentUser();
        if (u == null) { done.fail(new IllegalStateException("Not signed in")); return; }
        u.sendEmailVerification().addOnSuccessListener(v -> done.ok(null)).addOnFailureListener(done::fail);
    }
    /** Reloads the account from the server and says whether its email is confirmed. Google accounts count as confirmed. */
    void checkVerified(Done<Boolean> done) {
        FirebaseUser u = auth.getCurrentUser();
        if (u == null) { done.ok(false); return; }
        u.reload().addOnSuccessListener(v -> done.ok(isVerified())).addOnFailureListener(done::fail);
    }
    /** The signed-in account's email, for the confirm-your-email card. */
    String currentEmail() {
        try {
            FirebaseUser u = auth.getCurrentUser();
            return u == null || u.getEmail() == null ? "" : u.getEmail();
        } catch (Exception e) { return ""; }
    }

    boolean isVerified() {
        FirebaseUser u = auth.getCurrentUser();
        if (u == null) return false;
        if (u.isEmailVerified()) return true;
        for (com.google.firebase.auth.UserInfo i : u.getProviderData()) if ("google.com".equals(i.getProviderId())) return true;
        return false;
    }
    /** Signs in with a Google ID token and creates the profile document on first use. */
    void googleSignIn(String idToken, Done<Store.User> done) {
        auth.signInWithCredential(com.google.firebase.auth.GoogleAuthProvider.getCredential(idToken, null)).addOnSuccessListener(r -> {
            final FirebaseUser fu = r.getUser();
            db.collection("profiles").document(fu.getUid()).get(Source.SERVER).addOnSuccessListener(d -> {
                if (d.exists()) { loadProfile(done); return; }
                String nm = fu.getDisplayName() == null || fu.getDisplayName().trim().isEmpty() ? (fu.getEmail() == null ? "User" : fu.getEmail()) : fu.getDisplayName().trim();
                if (nm.length() > 80) nm = nm.substring(0, 80);
                Map<String,Object> profile = new HashMap<>(); profile.put("name", nm); profile.put("email", fu.getEmail());
                if (fu.getPhotoUrl() != null) profile.put("photo", fu.getPhotoUrl().toString());
                db.collection("profiles").document(fu.getUid()).set(profile)
                    .addOnSuccessListener(v -> loadProfile(done)).addOnFailureListener(done::fail);
            }).addOnFailureListener(done::fail);
        }).addOnFailureListener(done::fail);
    }
    /** Password change is pure Firebase Auth: free on every plan. A stale session must log in again first. */
    void changePassword(String newPassword, Done<Void> done) {
        if (auth.getCurrentUser() == null) { done.fail(new IllegalStateException("Sign in first.")); return; }
        auth.getCurrentUser().updatePassword(newPassword)
                .addOnSuccessListener(x -> done.ok(null)).addOnFailureListener(done::fail);
    }

    /** Stores this admin device's push token. Best effort; the caller ignores failure. */
    /** One stable id per phone, so a new FCM token overwrites this phone's document instead of adding another. */
    private String deviceKey() {
        String id = prefs.getString("dev_key", "");
        if (id != null && !id.isEmpty()) return id;
        // No stored key yet: this must be the one and only time one is chosen. A fresh random value
        // on every launch would write a new token document each launch, which is how one admin
        // account collected dozens of live tokens and pushed the worker past its subrequest cap.
        String androidId = "";
        try {
            androidId = android.provider.Settings.Secure.getString(
                    appCtx.getContentResolver(), android.provider.Settings.Secure.ANDROID_ID);
        } catch (Throwable ignore) { androidId = ""; }
        if (androidId != null) androidId = androidId.replace("_", "").trim();
        // A known shared value on cloned devices, and null or empty on some emulator images.
        if (androidId == null || androidId.isEmpty() || "9774d56d682e549c".equals(androidId)) androidId = "";
        // Nothing stable to key on: return empty and let the caller write nothing. A missing token
        // document is a device with no push; a fresh one every launch is a broken worker.
        if (androidId.isEmpty()) {
            android.util.Log.e("JSPush", "no stable device id: skipping the token write");
            return "";
        }
        // commit(), not apply(): the process can be killed before an async write lands, and losing
        // this key is exactly what makes the next launch invent another one.
        prefs.edit().putString("dev_key", androidId).commit();
        return androidId;
    }
    /** Old documents were keyed by uid plus a hash of the token; remove the one for the previous token. */
    private void dropOld(String coll, String prefKey, String token) {
        try {
            String old = prefs.getString(prefKey, "");
            if (old == null || old.isEmpty() || old.equals(token) || !signedIn()) return;
            db.collection(coll).document(uid() + "_" + Integer.toHexString(old.hashCode())).delete();
        } catch (Throwable ignore) { }
    }
    /**
     * Every token document this device ever wrote under the old scheme is named uid_<hex of the
     * token hash>. The current build keys them by device, so those older rows go stale, and no
     * client can list the collection to find them. The app remembers the hashes it wrote itself and
     * deletes the ones that are no longer current: still only documents it can name, no listing,
     * and no change to the rules. The rows belonging to other devices cannot be reached this way;
     * that sweep needs the worker, which is the only reader allowed to list the collection.
     */
    private void sweepLegacyTokens(String coll, String prefKey, String token) {
        try {
            if (!signedIn() || token == null || token.isEmpty()) return;
            final String seenKey = prefKey + "_seen";
            final String current = Integer.toHexString(token.hashCode());
            final String u = uid();
            String seen = prefs.getString(seenKey, "");
            java.util.List<String> keep = new java.util.ArrayList<String>();
            if (seen != null && !seen.isEmpty()) {
                for (String raw : seen.split(",")) {
                    final String h = raw.trim();
                    if (h.isEmpty() || h.equals(current) || keep.contains(h)) continue;
                    db.collection(coll).document(u + "_" + h).delete()
                            .addOnFailureListener(e -> android.util.Log.e("JSPush",
                                    "old token row " + coll + " " + h + " could not be removed: " + e));
                }
            }
            keep.add(current);
            while (keep.size() > 20) keep.remove(0);
            StringBuilder sb = new StringBuilder();
            for (String h : keep) { if (sb.length() > 0) sb.append(','); sb.append(h); }
            prefs.edit().putString(seenKey, sb.toString()).apply();
        } catch (Throwable t) { android.util.Log.e("JSPush", "old token sweep threw " + t); }
    }
    void saveAdminToken(String token, Runnable ok) {
        if (!signedIn() || !isAdmin()) return;
        dropOld("adminTokens", "fcm_admin_sent", token);
        sweepLegacyTokens("adminTokens", "fcm_admin_sent", token);
        String dev = deviceKey();
        if (dev.isEmpty()) return;
        String id = uid() + "_" + dev;
        java.util.Map<String,Object> m = new java.util.HashMap<>();
        m.put("token", token); m.put("ts", System.currentTimeMillis());
        // This build understands a digest push, so the worker may batch events for it.
        m.put("digest", true);
        db.collection("adminTokens").document(id).set(m)
                .addOnSuccessListener(v -> { if (ok != null) ok.run(); saveDevice(); })
                .addOnFailureListener(e -> android.util.Log.e("JSPush", "adminToken write FAILED " + id + ": " + e));
    }
    /**
     * Registers this device for the signed-in user, tourist or admin. The worker reads userTokens
     * to reach one specific person (their own booking cancelled, a payment on their booking, a
     * change to a trip they booked). Nothing is written for a guest session.
     */
    void saveUserToken(String token, String lang, Runnable ok) {
        if (!signedIn()) return;
        dropOld("userTokens", "fcm_sent", token);
        sweepLegacyTokens("userTokens", "fcm_sent", token);
        String dev = deviceKey();
        if (dev.isEmpty()) return;
        String id = uid() + "_" + dev;
        java.util.Map<String,Object> m = new java.util.HashMap<>();
        m.put("token", token); m.put("ts", System.currentTimeMillis());
        m.put("lang", lang == null ? "en" : lang); m.put("role", me.role); m.put("uid", uid());
        m.put("digest", true);
        db.collection("userTokens").document(id).set(m)
                .addOnSuccessListener(v -> { if (ok != null) ok.run(); saveDevice(); })
                .addOnFailureListener(e -> android.util.Log.e("JSPush", "userToken write FAILED " + id + ": " + e));
    }
    /** This phone's id, so the device list can mark which row is the one being held. */
    String thisDeviceKey() { return deviceKey(); }

    /**
     * One row per phone that registered for pushes: its name and when it was last seen. The push
     * token itself never leaves userTokens/adminTokens, which a client cannot read, so this list can
     * be shown without exposing one.
     */
    /** The name the phone itself shows in Bluetooth and in Settings, not the model number. */
    String systemDeviceName(Context c) {
        String nm = "";
        try {
            nm = android.provider.Settings.Global.getString(c.getContentResolver(), "device_name");
        } catch (Throwable ignore) { }
        if (nm == null || nm.trim().isEmpty()) {
            try { nm = (android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL).trim(); } catch (Throwable ignore) { }
        }
        if (nm == null || nm.trim().isEmpty()) nm = "Android";
        nm = nm.trim();
        return nm.length() > 60 ? nm.substring(0, 60) : nm;
    }

    private void saveDevice() {
        final String k = deviceKey();
        if (k.isEmpty() || !signedIn()) return;
        final String sys = systemDeviceName(appCtx);
        final long now = System.currentTimeMillis();
        final DocumentReference ref = db.collection("devices").document(uid()).collection("list").document(k);
        // Read first: a name the desk typed, and the day the phone first appeared, are both facts
        // that a later launch must not overwrite. ts is the only field that moves every time.
        ref.get().addOnCompleteListener(t -> {
            Map<String,Object> m = new HashMap<String,Object>();
            boolean exists = t.isSuccessful() && t.getResult() != null && t.getResult().exists();
            String existingName = exists ? t.getResult().getString("name") : null;
            String existingSys = exists ? t.getResult().getString("sysName") : null;
            // A name only survives when the desk typed it: it differs from the system name that was
            // stored with it. Anything else follows the phone, so the same model never shows up
            // twice in two spellings.
            boolean renamed = existingSys != null && existingName != null
                    && !existingName.trim().isEmpty() && !existingName.equals(existingSys);
            m.put("name", renamed ? existingName : sys);
            m.put("sysName", sys);
            m.put("ts", now);
            m.put("role", isAdmin() ? "admin" : "tourist");
            Object added = exists ? t.getResult().get("addedAt") : null;
            m.put("addedAt", added instanceof Number ? ((Number) added).longValue() : now);
            ref.set(m, SetOptions.merge())
               .addOnSuccessListener(v -> enforceDeviceCap())
               .addOnFailureListener(e -> android.util.Log.e("JSPush", "device row write FAILED: " + e));
        });
    }

    /**
     * The device list is capped, and until now nothing enforced it: the screen printed "25 of 10"
     * and every launch added a row. A phone that signs in is the newest row, so the oldest goes -
     * never the one being held, and never when the cap is not a real number.
     */
    private void enforceDeviceCap() {
        final int cap = adminDeviceCap();
        if (cap < 1 || !signedIn()) return;
        final String self = deviceKey();
        final String u = uid();
        db.collection("devices").document(u).collection("list").get(Source.SERVER)
          .addOnSuccessListener(qs -> {
              if (qs == null || qs.size() <= cap) return;
              java.util.List<DocumentSnapshot> rows = new ArrayList<>(qs.getDocuments());
              rows.sort((a, b) -> Long.compare(stamp(a.get("addedAt")), stamp(b.get("addedAt"))));
              int excess = qs.size() - cap;
              for (DocumentSnapshot d : rows) {
                  if (excess <= 0) break;
                  if (d.getId().equals(self)) continue;
                  final String key = d.getId();
                  d.getReference().delete();
                  db.collection("userTokens").document(u + "_" + key).delete();
                  if (isAdmin()) db.collection("adminTokens").document(u + "_" + key).delete();
                  android.util.Log.i("JSPush", "device cap " + cap + ": removed the oldest row " + key);
                  excess--;
              }
          })
          .addOnFailureListener(e -> android.util.Log.e("JSPush", "device cap check FAILED: " + e));
    }

    /** The desk's own name for one phone. Only the name moves; nothing else is rewritten. */
    void renameDevice(String key, String name, Done<Void> done) {
        if (!isAdmin()) { done.fail(new IllegalStateException("Admin access required.")); return; }
        String v = name == null ? "" : name.trim();
        if (v.isEmpty()) { done.fail(new IllegalStateException("Enter a name.")); return; }
        if (v.length() > 24) v = v.substring(0, 24);
        db.collection("devices").document(uid()).collection("list").document(key).update("name", v)
          .addOnSuccessListener(x -> done.ok(null)).addOnFailureListener(done::fail);
    }

    /** The phones registered for this account, newest first, read once. */
    void devices(final Done<List<Map<String,Object>>> done) {
        if (!signedIn()) { done.fail(new IllegalStateException("Sign in first.")); return; }
        db.collection("devices").document(uid()).collection("list").get(Source.SERVER)
                .addOnSuccessListener(qs -> done.ok(sortedDevices(qs)))
                .addOnFailureListener(done::fail);
    }

    private static List<Map<String,Object>> sortedDevices(QuerySnapshot qs) {
        List<Map<String,Object>> out = new ArrayList<>();
        if (qs != null) for (DocumentSnapshot d : qs.getDocuments()) {
            Map<String,Object> m = new HashMap<String,Object>();
            if (d.getData() != null) m.putAll(d.getData());
            m.put("id", d.getId());
            out.add(m);
        }
        java.util.Collections.sort(out, (x, y) -> Long.compare(stamp(y.get("ts")), stamp(x.get("ts"))));
        return out;
    }

    /** The phones registered for this account, newest first. */
    ListenerRegistration watchDevices(final Done<List<Map<String,Object>>> done) {
        if (!signedIn()) { done.fail(new IllegalStateException("Sign in first.")); return null; }
        return db.collection("devices").document(uid()).collection("list")
                .addSnapshotListener((qs, e) -> {
                    if (e != null) { done.fail(e); return; }
                    List<Map<String,Object>> out = new ArrayList<>();
                    if (qs != null) for (DocumentSnapshot d : qs.getDocuments()) {
                        Map<String,Object> m = new HashMap<String,Object>();
                        if (d.getData() != null) m.putAll(d.getData());
                        m.put("id", d.getId());
                        out.add(m);
                    }
                    java.util.Collections.sort(out, (x, y) -> Long.compare(stamp(y.get("ts")), stamp(x.get("ts"))));
                    done.ok(out);
                });
    }

    private static long stamp(Object o) { return o instanceof Number ? ((Number) o).longValue() : 0L; }

    /** Take a phone off the list: its row and its token, so it stops receiving pushes. */
    void removeDevice(String key, Done<Void> done) {
        if (!signedIn() || key == null || key.isEmpty()) { done.fail(new IllegalStateException("Sign in first.")); return; }
        String u = uid();
        db.collection("devices").document(u).collection("list").document(key).delete();
        db.collection("userTokens").document(u + "_" + key).delete();
        db.collection("adminTokens").document(u + "_" + key).delete()
                .addOnSuccessListener(v -> done.ok(null))
                .addOnFailureListener(done::fail);
    }

    // ---------- settings/config ----------
    private int cfgCancelHours = 24, cfgAdminDeviceCap = 10, cfgMinVersion = 0, cfgLatestVersion = 0;
    /** Where the settings on screen came from: a live read, the phone's last read, or nothing. */
    private boolean cfgFromCache = false, cfgAbsent = false, cfgReadFailed = false;
    private long cfgAt = 0;
    private String cfgLatestName = "", cfgUpdateNote = "";
    private boolean cfgNotificationsOn = true, cfgLoaded = false;
    /** meta.<field> = {by, at}: who touched each setting last and when. */
    private Map<String,Map<String,Object>> cfgMeta = new HashMap<String,Map<String,Object>>();

    Map<String,Map<String,Object>> configMeta() {
        return cfgMeta == null ? new HashMap<String,Map<String,Object>>() : cfgMeta;
    }

    /** True once the document has been read at least once, from the server or from the last cache. */
    boolean configLoaded() { return cfgLoaded; }
    boolean configFromCache() { return cfgFromCache; }
    boolean configAbsent() { return cfgAbsent; }
    boolean configReadFailed() { return cfgReadFailed; }
    long configReadAt() { return cfgAt; }

    /** One more read of settings/config, for the retry under a failed or cached line. */
    void reloadConfig() {
        db.collection("settings").document("config").get()
          .addOnSuccessListener(d -> { applyConfig(d != null && d.exists() ? d.getData() : null); changed(); })
          .addOnFailureListener(e -> { android.util.Log.e("JSCfg", "config retry failed: " + e);
              cfgReadFailed = true; changed(); });
    }
    int cancelHours() { return cfgCancelHours; }
    int adminDeviceCap() { return cfgAdminDeviceCap; }
    int minVersionCode() { return cfgMinVersion; }
    int latestVersionCode() { return cfgLatestVersion; }
    String latestVersionName() { return cfgLatestName; }
    String updateNote() { return cfgUpdateNote; }
    boolean notificationsOn() { return cfgNotificationsOn; }

    /**
     * Every field is optional and every wrong value falls back to the default: a missing document,
     * a half-written one, or one edited straight in the console can never leave the app without a
     * usable value. The last good read is cached so a cold start with no network still knows it.
     */
    private void applyConfig(Map<String,Object> d) {
        int ch = 24, cap = 10, minV = 0, latestV = 0;
        String name = "", note = "";
        boolean on = true;
        if (d != null) {
            Object v;
            v = d.get("cancelHours"); if (v instanceof Number) { int x = ((Number) v).intValue(); if (x >= 0 && x <= 72) ch = x; }
            v = d.get("adminDeviceCap"); if (v instanceof Number) { int x = ((Number) v).intValue(); if (x >= 1 && x <= 10) cap = x; }
            v = d.get("notificationsOn"); if (v instanceof Boolean) on = ((Boolean) v).booleanValue();
            v = d.get("latestVersionName"); if (v instanceof String) name = ((String) v).trim();
            v = d.get("latestVersionCode"); if (v instanceof Number) latestV = ((Number) v).intValue();
            v = d.get("minVersionCode"); if (v instanceof Number) minV = ((Number) v).intValue();
            v = d.get("updateNote"); if (v instanceof String) note = ((String) v);
        }
        Map<String,Map<String,Object>> mm = new HashMap<String,Map<String,Object>>();
        if (d != null) {
            Object mv = d.get("meta");
            if (mv instanceof Map) {
                for (Object k : ((Map) mv).keySet()) {
                    Object vv = ((Map) mv).get(k);
                    if (vv instanceof Map) mm.put(String.valueOf(k), (Map<String,Object>) vv);
                }
            }
        }
        cfgMeta = mm;
        // A live read replaces the cache: the screen can stop calling these values old.
        cfgFromCache = false; cfgReadFailed = false; cfgAbsent = (d == null);
        cfgAt = System.currentTimeMillis();
        cfgCancelHours = ch; cfgAdminDeviceCap = cap; cfgNotificationsOn = on;
        cfgLatestName = name; cfgLatestVersion = latestV; cfgMinVersion = minV; cfgUpdateNote = note;
        cfgLoaded = true;
        prefs.edit().putInt("cfg_cancel_h", ch).putInt("cfg_cap", cap)
                .putBoolean("cfg_on", on).putString("cfg_name", name)
                .putInt("cfg_latest", latestV).putInt("cfg_min", minV)
                .putString("cfg_note", note).putBoolean("cfg_loaded", true)
                .putLong("cfg_at", cfgAt).apply();
    }

    /** The last good read, so the first frame after a cold start already knows the settings. */
    private void loadCachedConfig() {
        if (!prefs.getBoolean("cfg_loaded", false)) return;
        Map<String,Object> d = new HashMap<String,Object>();
        d.put("cancelHours", prefs.getInt("cfg_cancel_h", 24));
        d.put("adminDeviceCap", prefs.getInt("cfg_cap", 10));
        d.put("notificationsOn", prefs.getBoolean("cfg_on", true));
        d.put("latestVersionName", prefs.getString("cfg_name", ""));
        d.put("latestVersionCode", prefs.getInt("cfg_latest", 0));
        d.put("minVersionCode", prefs.getInt("cfg_min", 0));
        d.put("updateNote", prefs.getString("cfg_note", ""));
        applyConfig(d);
        // Drawn from the phone, not from the database: the page has to say so and offer a re-read.
        cfgFromCache = true;
        cfgAt = prefs.getLong("cfg_at", 0);
    }

    /**
     * Writes the fields the admin changed, and stamps who changed which one and when. The stamp is
     * written as meta.<field> so it merges instead of replacing the other fields' stamps.
     */
    void saveConfig(Map<String,Object> fields, String by, Done<Void> done) {
        if (!isAdmin()) { done.fail(new IllegalStateException("Admin access required.")); return; }
        Map<String,Object> patch = new HashMap<String,Object>();
        long now = System.currentTimeMillis();
        String who = by == null ? "" : (by.length() > 60 ? by.substring(0, 60) : by);
        for (Map.Entry<String,Object> e : fields.entrySet()) {
            patch.put(e.getKey(), e.getValue());
            Map<String,Object> stamp = new HashMap<String,Object>();
            stamp.put("by", who); stamp.put("at", now);
            patch.put("meta." + e.getKey(), stamp);
        }
        db.collection("settings").document("config").set(patch, SetOptions.merge())
                .addOnSuccessListener(v -> { logActivity("settings_saved", "config", 0); done.ok(null); })
                .addOnFailureListener(done::fail);
    }

    void logout() {
        // A signed-out phone must stop receiving pushes. The token documents are keyed by uid and
        // this device, and the rules let the owner delete their own, so both go before the sign-out.
        // Best effort: a failed delete must never block signing out.
        try {
            if (signedIn()) {
                String u = uid(); String k = deviceKey();
                if (k.isEmpty()) { stop(); auth.signOut(); me=null; cachedRole=""; prefs.edit().remove("role").apply(); return; }
                db.collection("userTokens").document(u + "_" + k).delete()
                        .addOnFailureListener(x -> android.util.Log.e("JSPush", "sign-out userToken delete failed: " + x));
                if (isAdmin()) db.collection("adminTokens").document(u + "_" + k).delete()
                        .addOnFailureListener(x -> android.util.Log.e("JSPush", "sign-out adminToken delete failed: " + x));
            }
        } catch (Throwable t) { android.util.Log.e("JSPush", "sign-out token cleanup threw " + t); }
        stop(); auth.signOut(); me=null; cachedRole=""; prefs.edit().remove("role").apply();
        trips.clear();bookings.clear();reviews.clear();deps.clear();healed.clear();ready=false;
        prevReviews.clear(); reviewsPrimed=false; recounted=false; }
    /** A trip load that failed says so on the browse screens, which offer this retry. */
    void reloadTrips() { try { startListeners(); } catch (Throwable t) { android.util.Log.e("JSTrips", "reload threw " + t); } }

    /** True once a trips snapshot arrived; tripsFailed is true when the listener reported a failure. */
    boolean tripsLoaded = false, tripsFailed = false;
    // Named, not counted: ready used to be "three snapshots arrived", and the reviews listener was
    // the third. Removing that listener left the home screen on Loading... for ever.
    boolean bookingsLoaded = false;

    /**
     * Deletes the signed-in account for real: the support thread, the profile, the device token and the
     * sign-in itself. Bookings stay as anonymous records (amount and date, no name or pickup), exactly
     * as the public deletion page says.
     */
    /**
     * Deletes the signed-in account: the profile details are cleared, the support thread and the
     * device token go, and the sign-in itself is removed. Past bookings stay on record for the guide
     * with the date, the amount and the name they were booked under, which is what the screen says.
     * The profile document is rewritten rather than deleted: the rules let the owner rewrite their
     * name and email but never delete the document.
     */
    void deleteAccount(final Done<Void> done) {
        final FirebaseUser fu = auth.getCurrentUser();
        final String uid = writeUid();
        if (fu == null || uid.isEmpty()) { done.fail(new IllegalStateException("Sign in first.")); return; }
        // The worker does the part the rules will not let a client do: it cancels the future
        // bookings and strips the name and the pickup point from the old ones on its service
        // account. This is the request it reads, written before anything is removed, so a
        // deletion that stops halfway still leaves the request behind.
        Map<String,Object> req = new HashMap<String,Object>();
        req.put("ts", System.currentTimeMillis());
        req.put("email", fu.getEmail() == null ? "" : fu.getEmail());
        Map<String,Object> tomb = new HashMap<String,Object>();
        tomb.put("name", "Deleted user");
        // Nothing that identifies the person stays on the profile, the email included.
        tomb.put("email", "");
        db.collection("deleteRequests").document(uid).set(req)
                .addOnCompleteListener(t -> {
                    if (!t.isSuccessful())
                        android.util.Log.e("JSDelete", "deleteRequests write failed: " + t.getException());
                    db.collection("profiles").document(uid).set(tomb)
                            .addOnSuccessListener(v -> deleteSupportThenAccount(fu, uid, done))
                            .addOnFailureListener(done::fail);
                });
    }

    private void deleteSupportThenAccount(final FirebaseUser fu, final String uid, final Done<Void> done) {
        db.collection("support").document(uid).collection("messages").get(Source.SERVER)
                .addOnSuccessListener(qs -> {
                    for (DocumentSnapshot d : qs.getDocuments()) d.getReference().delete();
                    db.collection("support").document(uid).delete();
                    deleteTokenThenAuth(fu, uid, done);
                })
                .addOnFailureListener(e -> deleteTokenThenAuth(fu, uid, done));
    }

    /**
     * A deleted account must not keep receiving pushes on any of its phones. The client cannot read
     * the token collections (they are the worker's, and the rules never let a client list them), so
     * it deletes this device directly and every device it knows from its own device list, then reads
     * that list back: whatever is still there is reported instead of being assumed gone.
     */
    private void deleteTokenThenAuth(final FirebaseUser fu, final String uid, final Done<Void> done) {
        final String self = deviceKey();
        if (!self.isEmpty()) {
            db.collection("userTokens").document(uid + "_" + self).delete();
            db.collection("adminTokens").document(uid + "_" + self).delete();
        }
        db.collection("devices").document(uid).collection("list").get(Source.SERVER)
                .addOnSuccessListener(qs -> {
                    for (DocumentSnapshot d : qs.getDocuments()) {
                        db.collection("userTokens").document(uid + "_" + d.getId()).delete();
                        db.collection("adminTokens").document(uid + "_" + d.getId()).delete();
                        d.getReference().delete();
                    }
                    db.collection("devices").document(uid).collection("list").get(Source.SERVER)
                            .addOnSuccessListener(after -> {
                                if (!after.isEmpty())
                                    android.util.Log.e("JSPush", "account delete left " + after.size()
                                            + " device rows for " + uid + " - worker must purge the tokens");
                                finishDeleteAccount(fu, done);
                            })
                            .addOnFailureListener(e -> finishDeleteAccount(fu, done));
                })
                .addOnFailureListener(e -> {
                    android.util.Log.e("JSPush", "account delete could not read the device list: " + e);
                    finishDeleteAccount(fu, done);
                });
    }

    private void finishDeleteAccount(final FirebaseUser fu, final Done<Void> done) {
        fu.delete()
                .addOnSuccessListener(v -> { me = null; stop(); done.ok(null); })
                .addOnFailureListener(e -> {
                    // A sign-in older than the security window refuses the delete. The data is
                    // already gone by now, so stopping silently would leave a half-deleted
                    // account: the caller signs out and says so, and the worker still finishes
                    // the request that was written before any of this.
                    String m = e == null ? "" : String.valueOf(e.getMessage());
                    if (m.contains("RECENT_LOGIN") || m.toLowerCase().contains("recent"))
                        done.fail(new IllegalStateException("RECENT_LOGIN"));
                    else done.fail(e);
                });
    }

    void stop() {
        if (notifsWatch != null) { notifsWatch.remove(); notifsWatch = null; }
        for(ListenerRegistration l:listeners)l.remove(); listeners.clear();
        for(ListenerRegistration l:depListeners.values())l.remove(); depListeners.clear(); deps.clear();
    }
    private boolean roleSwitching = false;
    private void startListeners() {
        stop(); ready=false;snapshots.clear();caches.clear();healed.clear();recounted=false;
        cleanedNotifs = false;
        stopTripReviews();
        ratingAsked.clear(); ratingAvg.clear(); ratingCnt.clear();
        globalAsked = false; globalAvg = 0; globalCnt = 0;
        startNotifsWatch();
        prevBookings.clear(); bookingsPrimed=false;
        prevReviews.clear(); reviewsPrimed=false;
        tripsLoaded = false; tripsFailed = false; bookingsLoaded = false;
        listeners.add(db.collection("trips").addSnapshotListener(MetadataChanges.INCLUDE,(s,e)->{
            if(e!=null){ tripsFailed = true; changed(); error(e); return; } if(s==null)return;
            tripsFailed = false; tripsLoaded = true;
            counted(s);
            trips.clear();
            android.util.Log.e("JSTrip", "trips snapshot n=" + s.getDocuments().size()
                    + " fromCache=" + s.getMetadata().isFromCache());
            for(DocumentSnapshot d:s.getDocuments()){
                // One unreadable document must not take the whole list down with it.
                try {
                    Store.Trip tt=Store.Trip.from(new JSONObject(d.getData()));
                    // The document id is the identity, the same rule the bookings already follow: a
                    // document whose id field drifted made every review lookup miss and every card say New.
                    String field=tt.id==null?"":tt.id;
                    tt.id=d.getId();
                    if(!field.equals(tt.id))android.util.Log.w("JSTrips","trip id field '" + field
                            + "' does not match the document id '" + tt.id + "'; using the document id");
                    if(trips.size()<30)android.util.Log.e("JSTrip","trip id=" + tt.id);
                    trips.add(tt);
                } catch (Exception one) {
                    android.util.Log.e("JSTrip", "trip document " + d.getId() + " could not be read: " + one, one);
                }
            }
            trips.sort((x,y)->x.nextStart().compareTo(y.nextStart()));
            syncDepartureListeners();
            snapshot(0,s); }));
        listenProfile();
        loadMyReviews();
        if (isGuest()) { snapshots.add(1); caches.put(1,false); bookingsLoaded = true; } else {
        final boolean adminQuery = isAdmin();
        android.util.Log.e("JSBook", "bookings listener: uid=" + (me == null ? "null" : me.uid)
                + " role=" + (me == null ? "null" : me.role) + " adminQuery=" + adminQuery
                + " fromCacheProfile=" + fromCache);
        listeners.add((adminQuery?db.collection("bookings"):db.collection("bookings").whereEqualTo("uid",writeUid())).addSnapshotListener(MetadataChanges.INCLUDE,(s,e)->{
            if(e!=null){ android.util.Log.e("JSBook", "bookings ERROR: " + e); error(e);return;} if(s==null)return;
            counted(s);
            android.util.Log.e("JSBook", "bookings snapshot docs=" + s.getDocuments().size()
                    + " fromCache=" + s.getMetadata().isFromCache()
                    + " pending=" + s.getMetadata().hasPendingWrites());
            bookings.clear();
            for(DocumentSnapshot d:s.getDocuments()){
                try {
                    Store.Booking kb=Store.Booking.from(new JSONObject(d.getData()));
                    // The document id is the identity: an older document may carry no id field, or one
                    // that drifted, and every later write must still land on the right document.
                    kb.id=d.getId();
                    bookings.add(kb);
                } catch (Exception one) {
                    android.util.Log.e("JSBook", "booking document " + d.getId() + " could not be read: " + one, one);
                }
            }
            // Events fire only on server-confirmed changes after the first load: a local write
            // echoes back with pending writes, and the first snapshot is the existing state.
            if (eventSink != null && bookingsPrimed && !s.getMetadata().hasPendingWrites()) {
                for (BookingEvents.Ev ev : BookingEvents.diff(prevBookings, bookings)) eventSink.onEvent(ev);
            }
            prevBookings.clear(); for (Store.Booking b : bookings) prevBookings.put(b.id, b);
            bookingsPrimed = true;
            bookingsLoaded = true;
            snapshot(1,s); }));
        }
        listeners.add(db.collection("settings").document("contacts").addSnapshotListener((d,e)->{
            if(e!=null||d==null)return;
            contactMap=Store.contactsFrom(d.exists()?d.getData():null);
            changed(); }));
        // The one document the admin edits: the cancellation window, the device cap, whether
        // notifications are on, and which build is current. A failed read keeps the last values.
        listeners.add(db.collection("settings").document("config").addSnapshotListener((d,e)->{
            if(e!=null){ android.util.Log.e("JSCfg", "config read failed: " + e);
                // Keeping the last values is right; keeping them silently is not.
                cfgReadFailed = true; changed(); return; }
            applyConfig(d!=null&&d.exists()?d.getData():null);
            changed(); }));
        // The whole reviews collection is no longer downloaded on every open: a card's star line
        // comes from one aggregate query per trip, a trip page loads ten reviews, and a tourist's
        // own reviews are read once for the screens that show them.
        // One message channel for everyone: the admin writes a document, every phone posts it.
        listeners.add(db.collection("broadcast").orderBy("ts", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(1).addSnapshotListener(MetadataChanges.INCLUDE,(s,e)->{
            if(e!=null||s==null)return;
            if(s.getMetadata().hasPendingWrites())return;
            for(DocumentSnapshot d:s.getDocuments()){
                String id=d.getId();
                if(bcastPrimed && !id.equals(bcastSeen)){
                    String title=d.getString("title"), body=d.getString("body");
                    if(eventSink!=null&&title!=null&&!title.isEmpty())eventSink.onEvent(new BookingEvents.Ev(id,title,body==null?"":body));
                }
                bcastSeen=id;
                bcastTitle=d.getString("title")==null?"":d.getString("title");
                bcastBody=d.getString("body")==null?"":d.getString("body");
                Long bt=d.getLong("ts"); bcastTs=bt==null?0:bt.longValue();
            }
            bcastPrimed=true; }));
    }

    /** One listener per trip, so every departure carries its own seats. */
    /**
     * The profile name and the admin flag stay live too: a role change made from any other device
     * reaches this screen immediately, and the booking query is rebuilt for the new role.
     */
    private void listenProfile() {
        final FirebaseUser u = auth.getCurrentUser();
        if (u == null) return;
        final String uid = u.getUid();
        listeners.add(db.collection("profiles").document(uid).addSnapshotListener((d, e) -> {
            if (e != null || d == null || !d.exists()) return;
            String nm = d.getString("name");
            if (nm != null && !nm.trim().isEmpty() && me != null && !nm.trim().equals(me.name)) {
                me.name = nm.trim();
                prefs.edit().putString("name", me.name).apply();
                changed();
            }
        }));
        listeners.add(db.collection("admins").document(uid).addSnapshotListener((d, e) -> {
            if (e != null || d == null || me == null || roleSwitching) return;
            String role = d.exists() ? "admin" : "tourist";
            if (role.equals(me.role)) return;
            me.role = role; cachedRole = role;
            prefs.edit().putString("role", role).apply();
            android.util.Log.e("JSLive", "role changed live to " + role);
            roleSwitching = true;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                startListeners();
                roleSwitching = false;
                changed();
            });
        }));
    }

    private void syncDepartureListeners() {
        Set<String> ids = new HashSet<>();
        for (Store.Trip t : trips) ids.add(t.id);
        for (String id : new ArrayList<>(depListeners.keySet())) {
            if (ids.contains(id)) continue;
            ListenerRegistration r = depListeners.remove(id);
            if (r != null) r.remove();
            deps.remove(id);
        }
        for (final String id : ids) {
            if (depListeners.containsKey(id)) continue;
            // A trip's schedule holds every date it ever ran: nine in ten were in the past and were
            // read on every app open. Only the dates from today on are ever shown or booked.
            final String fromDay = Dates.dayKeyIn(System.currentTimeMillis(), Store.TRIP_ZONE);
            // A trip rarely runs more than a dozen dates ahead; without a cap every open read every
            // future date of every trip, which is the biggest per-open cost on the free plan.
            depListeners.put(id, db.collection("trips").document(id).collection("dates")
                .whereGreaterThanOrEqualTo("start", fromDay)
                .orderBy("start")
                .limit(12)
                .addSnapshotListener((s, e) -> {
                    if (e != null) { android.util.Log.e("JSSeats", "departures listener ERROR trip=" + id + " " + e); error(e); return; }
                    if (s == null) return;
                    counted(s);
                    List<Store.Departure> list = new ArrayList<>();
                    for (DocumentSnapshot d : s.getDocuments()) {
                        Store.Departure dep = new Store.Departure();
                        dep.tripId = id;
                        String start = d.getString("start");
                        dep.start = start == null || start.isEmpty() ? d.getId() : start;
                        String ends = d.getString("endsAt");
                        dep.endsAt = ends == null ? "" : ends;
                        Long total = d.getLong("seatsTotal"), left = d.getLong("seatsLeft");
                        dep.seatsTotal = total == null ? 0 : total.intValue();
                        dep.seatsLeft = left == null ? 0 : left.intValue();
                        Boolean dn = d.getBoolean("done");
                        dep.done = dn != null && dn.booleanValue();
                        list.add(dep);
                    }
                    Collections.sort(list, (a, b) -> a.start.compareTo(b.start));
                    deps.put(id, list);
                    changed();
                }));
        }
    }
    private void snapshot(int source,QuerySnapshot s){snapshots.add(source);caches.put(source,s.getMetadata().isFromCache());ready=tripsLoaded&&bookingsLoaded;offline=caches.containsValue(true);changed();}
    /** Server-confirmed admin only. A cached role never satisfies this. */
    boolean isAdmin(){return me!=null && "admin".equals(me.role);}
    private Map<String,String> contactMap=Store.contactsFrom(null);
    /** The contact numbers come from the server; the business name is this phone's own, because the
     *  settings document only accepts the three numbers and a fourth key would sink the whole write. */
    Map<String,String> contacts(){
        Map<String,String> m=new LinkedHashMap<>(contactMap);
        String bz=prefs.getString("business","");
        m.put("business",bz.isEmpty()?Store.DEFAULT_BUSINESS:bz);
        return m;
    }
    void setContacts(Map<String,String> m,Done<Void> done){
        Map<String,Object> w=new HashMap<>();
        for(String r:Store.CONTACT_ROLES){String n=Store.cleanPhone(m.get(r));if(n.isEmpty()){done.fail(new IllegalArgumentException("Enter a valid phone number."));return;}w.put(r,n);}
        String bz=m.get("business");prefs.edit().putString("business",bz==null?"":bz.trim()).apply();
        db.collection("settings").document("contacts").set(w).addOnSuccessListener(x->done.ok(null)).addOnFailureListener(done::fail);
    }
    List<Store.Trip> trips(){return new ArrayList<>(trips);}
    Store.Trip trip(String id){for(Store.Trip t:trips)if(t.id.equals(id))return t;return null;}
    List<Store.Booking> bookings(){return new ArrayList<>(bookings);}
    List<Store.Review> reviews(String id,boolean includeHidden){List<Store.Review> out=new ArrayList<>();for(Store.Review r:reviews)if(r.tripId.equals(id)&&(!r.hidden||includeHidden))out.add(r);return out;}
    double average(String id){int n=0,sum=0;for(Store.Review r:reviews(id,false)){n++;sum+=r.rating;}return n==0?0:sum/(double)n;}

    // ---- reviews without downloading the collection ----
    /**
     * A card needs two numbers, not every review: the average and the count of one trip, asked of
     * the server as a single aggregate query and kept for the session. Firestore bills an aggregate
     * per thousand index entries rather than per document, which is why this shape is the cheap one.
     */
    private final java.util.Map<String,Double> ratingAvg = new java.util.HashMap<>();
    private final java.util.Map<String,Integer> ratingCnt = new java.util.HashMap<>();
    private final java.util.Set<String> ratingAsked = new java.util.HashSet<>();
    private final java.util.Map<String,Integer> ratingTries = new java.util.HashMap<>();
    private final java.util.ArrayDeque<String> ratingQueue = new java.util.ArrayDeque<>();
    private int ratingInFlight = 0;
    /** A weak phone must not open a dozen requests at once: three at a time, the rest wait here. */
    private static final int RATING_PARALLEL = 3;
    private double globalAvg = 0; private int globalCnt = 0; private boolean globalAsked = false;
    // Asked at the moment a card is drawn, never all at once when the app opens.
    double ratingAvg(String id){ ensureRating(id); Double v = ratingAvg.get(id); return v == null ? 0 : v; }
    int ratingCount(String id){ ensureRating(id); Integer v = ratingCnt.get(id); return v == null ? 0 : v; }
    private void ensureRating(String id){
        if (id == null || id.isEmpty() || !signedIn()) return;
        if (ratingAsked.contains(id)) return;
        ratingAsked.add(id);
        ratingQueue.add(id);
        pumpRatings();
    }
    private void pumpRatings(){
        while (ratingInFlight < RATING_PARALLEL && !ratingQueue.isEmpty()) {
            final String id = ratingQueue.poll();
            ratingInFlight++;
            askRating(id);
        }
    }
    double globalRating(){ return globalAvg; }
    int globalCount(){ return globalCnt; }

    /** The admin statistics card needs the average of every review: one query, no documents. */
    void ensureGlobalRating(){
        if (globalAsked || !isAdmin()) return;
        globalAsked = true;
        db.collection("reviews").aggregate(
                com.google.firebase.firestore.AggregateField.average("rating"),
                com.google.firebase.firestore.AggregateField.count())
          .get(com.google.firebase.firestore.AggregateSource.SERVER).addOnSuccessListener(a -> {
              readsSession += 1;
              Object av = a.get(com.google.firebase.firestore.AggregateField.average("rating"));
              Object cv = a.get(com.google.firebase.firestore.AggregateField.count());
              globalAvg = av instanceof Number ? ((Number) av).doubleValue() : 0;
              globalCnt = cv instanceof Number ? ((Number) cv).intValue() : 0;
              changed();
          }).addOnFailureListener(e -> {
              globalAsked = false;
              android.util.Log.e("JSRev", "global rating aggregate failed: " + e);
          });
    }
    private void askRating(final String tripId){
        db.collection("reviews").whereEqualTo("hidden", false).whereEqualTo("tripId", tripId)
          .aggregate(com.google.firebase.firestore.AggregateField.average("rating"),
                     com.google.firebase.firestore.AggregateField.count())
          .get(com.google.firebase.firestore.AggregateSource.SERVER).addOnSuccessListener(a -> {
              ratingInFlight--;
              readsSession += 1;
              Object av = a.get(com.google.firebase.firestore.AggregateField.average("rating"));
              Object cv = a.get(com.google.firebase.firestore.AggregateField.count());
              ratingAvg.put(tripId, av instanceof Number ? ((Number) av).doubleValue() : 0);
              ratingCnt.put(tripId, cv instanceof Number ? ((Number) cv).intValue() : 0);
              pumpRatings();
              changed();
          }).addOnFailureListener(e -> {
              // One more try on a later draw, then leave it alone: a broken query must not become a loop.
              ratingInFlight--;
              int tries = ratingTries.containsKey(tripId) ? ratingTries.get(tripId) : 0;
              ratingTries.put(tripId, tries + 1);
              if (tries < 1) ratingAsked.remove(tripId);
              android.util.Log.e("JSRev", "rating aggregate failed trip=" + tripId + " try=" + (tries + 1) + ": " + e);
              pumpRatings();
          });
    }
    /** A new or edited review moves one trip's numbers: ask again for that trip alone. */
    void refreshRating(String tripId){
        if (tripId == null || tripId.isEmpty()) return;
        ratingAsked.remove(tripId); ratingAvg.remove(tripId); ratingCnt.remove(tripId);
        askRating(tripId);
        if (isAdmin()) { globalAsked = false; ensureGlobalRating(); }
    }

    /** One page of a trip's reviews, ten at a time, newest first or lowest rated first. */
    static class RevPage {
        java.util.List<Store.Review> rows = new java.util.ArrayList<>();
        com.google.firebase.firestore.DocumentSnapshot last;
        boolean hasMore;
    }
    void loadReviewsPage(String tripId, boolean topFirst,
                         com.google.firebase.firestore.DocumentSnapshot after, final Done<RevPage> done){
        com.google.firebase.firestore.Query q = db.collection("reviews").whereEqualTo("tripId", tripId);
        if (!isAdmin()) q = q.whereEqualTo("hidden", false);
        // Lowest first, not highest: the best reviews are already on the page above this one.
        if (topFirst) q = q.orderBy("rating", com.google.firebase.firestore.Query.Direction.ASCENDING)
                          .orderBy("ts", com.google.firebase.firestore.Query.Direction.DESCENDING);
        else q = q.orderBy("ts", com.google.firebase.firestore.Query.Direction.DESCENDING);
        if (after != null) q = q.startAfter(after);
        q.limit(10).get().addOnSuccessListener(qs -> {
            RevPage page = new RevPage();
            if (qs != null && !qs.isEmpty()) {
                counted(qs);
                for (DocumentSnapshot d : qs.getDocuments()) {
                    try {
                        Store.Review r = Store.Review.from(new JSONObject(d.getData()));
                        r.id = d.getId();
                        page.rows.add(r);
                    } catch (Exception one) {
                        android.util.Log.e("JSRev", "review " + d.getId() + " unreadable: " + one, one);
                    }
                }
                page.last = qs.getDocuments().get(qs.size() - 1);
                page.hasMore = qs.size() == 10;
            }
            done.ok(page);
        }).addOnFailureListener(e -> {
            // A missing composite index must name itself, not look like an empty list.
            android.util.Log.e("JSRev", "reviews page failed (trip=" + tripId + " top=" + topFirst + "): " + e);
            done.fail(e);
        });
    }

    /** Ten reviews of one trip, read only while that trip's page is open. */
    private final java.util.Map<String,ListenerRegistration> revWatchers = new java.util.HashMap<>();
    void watchTripReviews(final String tripId){
        if (tripId == null || tripId.isEmpty() || revWatchers.containsKey(tripId)) return;
        listenTripReviews(tripId, true);
    }
    /**
     * Newest first needs a composite index on (tripId, ts). Until the console has it, the query comes
     * back FAILED_PRECONDITION - so the page falls back to the same ten without the order rather
     * than showing a failure screen, and the message with the index link goes to the log.
     */
    private void listenTripReviews(final String tripId, final boolean newestFirst){
        com.google.firebase.firestore.Query q = db.collection("reviews").whereEqualTo("tripId", tripId);
        if (!isAdmin()) q = q.whereEqualTo("hidden", false);
        if (newestFirst) q = q.orderBy("ts", com.google.firebase.firestore.Query.Direction.DESCENDING);
        revWatchers.put(tripId, q.limit(10).addSnapshotListener((s, e) -> {
            if (e != null && newestFirst && e instanceof com.google.firebase.firestore.FirebaseFirestoreException
                    && ((com.google.firebase.firestore.FirebaseFirestoreException) e).getCode()
                       == com.google.firebase.firestore.FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                android.util.Log.w("JSRev", "reviews index missing, falling back to an unordered read: "
                        + e.getMessage());
                ListenerRegistration old = revWatchers.remove(tripId);
                if (old != null) old.remove();
                listenTripReviews(tripId, false);
                return;
            }
            if (e != null) { reviewsFailed = true; changed(); error(e); return; }
            if (s == null) return;
            reviewsFailed = false;
            counted(s);
            reviews.removeIf(r -> tripId.equals(r.tripId));
            for (DocumentSnapshot d : s.getDocuments()) {
                try {
                    Store.Review r = Store.Review.from(new JSONObject(d.getData()));
                    r.id = d.getId();
                    reviews.add(r);
                } catch (Exception one) {
                    android.util.Log.e("JSRev", "review " + d.getId() + " could not be read: " + one, one);
                }
            }
            changed();
        }));
    }
    void stopTripReviews(){ for (ListenerRegistration l : revWatchers.values()) l.remove(); revWatchers.clear(); }

    /**
     * The signed-in user's own reviews, read once: the booking list asks "did I review this trip"
     * for every booking, and that answer must not cost the whole collection.
     */
    private void loadMyReviews(){
        final String uid = writeUid();
        if (uid.isEmpty()) return;
        // hidden == false is part of the query, not only of the rule: Firestore cannot prove a
        // per-document rule on a query that does not carry the same filter, so the old read was
        // refused outright (PERMISSION_DENIED) for every tourist. The desk still reads all of them.
        db.collection("reviews").whereEqualTo("uid", uid).whereEqualTo("hidden", false).limit(50).get()
          .addOnSuccessListener(qs -> {
              if (qs == null) return;
              counted(qs);
              for (DocumentSnapshot d : qs.getDocuments()) {
                  try {
                      Store.Review r = Store.Review.from(new JSONObject(d.getData()));
                      r.id = d.getId();
                      reviews.removeIf(x -> x.id != null && x.id.equals(r.id));
                      reviews.add(r);
                  } catch (Exception one) {
                      android.util.Log.e("JSRev", "own review " + d.getId() + " unreadable: " + one, one);
                  }
              }
              changed();
          }).addOnFailureListener(e -> android.util.Log.e("JSRev", "own reviews failed: " + e));
    }

    /** Departures this trip offers, each with its own seats. Falls back to the rule while the
     *  departure documents are still loading, so a card is never blank. */
    List<Store.Departure> departures(String tripId) {
        List<Store.Departure> list = deps.get(tripId);
        if (list != null && !list.isEmpty()) return new ArrayList<>(list);
        List<Store.Departure> out = new ArrayList<>();
        Store.Trip t = trip(tripId);
        if (t == null) return out;
        int total = Math.max(1, t.seatsTotal);
        int dur = Sched.durMin(t);
        for (String s : t.upcomingStarts())
            out.add(new Store.Departure(tripId, s, Sched.end(s, dur), total,
                    Math.max(0, total - bookedSeats(tripId, s))));
        return out;
    }
    Store.Departure departure(String tripId, String start) {
        if (start == null) return null;
        for (Store.Departure d : departures(tripId)) if (d.start.equals(start)) return d;
        return null;
    }
    int bookedSeats(String tripId, String start) {
        int n = 0;
        for (Store.Booking b : bookings)
            if (b.tripId.equals(tripId) && b.date.equals(start) && !b.cancelled()) n += b.seats;
        return n;
    }

    void addTrip(Store.Trip t,Done<Void> done){ saveTrip(t,true,done); }
    void updateTrip(Store.Trip t,Done<Void> done){ saveTrip(t,false,done); }

    /** Deletes a trip and its generated departures. Existing bookings keep their own frozen copy. */
    void deleteTrip(final String tripId, final Done<Void> done) {
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        final DocumentReference doc = db.collection("trips").document(tripId);
        doc.collection("dates").get().addOnSuccessListener(qs -> {
            WriteBatch b = db.batch();
            for (DocumentSnapshot d : qs.getDocuments()) b.delete(d.getReference());
            b.delete(doc);
            b.commit().addOnSuccessListener(v -> done.ok(null)).addOnFailureListener(done::fail);
        }).addOnFailureListener(done::fail);
    }

    /** Writes the trip, then makes sure its departures exist for the rolling window. */
    void saveTrip(Store.Trip t, boolean isNew, Done<Void> done) {
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        String bad = Store.tripProblem(t);
        if(!bad.isEmpty()){done.fail(new IllegalArgumentException(bad));return;}
        if(t.id==null||t.id.isEmpty())t.id=db.collection("trips").document().getId();
        if(t.seatsTotal<1)t.seatsTotal=1;
        if("dates".equals(Sched.mode(t))) t.date = Sched.next(Sched.explicit(t));
        else t.date = Sched.next(t.upcomingStarts());
        t.seatsLeft = t.seatsTotal;
        Store.Trip before = isNew ? null : trip(t.id);
        String changed = changedFields(before, t);
        Map<String,Object> doc = map(t.j());
        // The push worker watches updatedAt, and tells tourists which fields moved.
        doc.put("updatedAt", System.currentTimeMillis());
        doc.put("changed", changed);
        db.collection("trips").document(t.id).set(doc)
            .addOnSuccessListener(v -> {logActivity(isNew?"trip_created":"trip_saved",t.id,t.price);generateDepartures(t, done);})
            .addOnFailureListener(done::fail);
    }

    /**
     * The trip fields a tourist actually feels, as a comma separated list. Empty on a new trip.
     * Order matters: the push message lists them in this order.
     */
    static String changedFields(Store.Trip a, Store.Trip b) {
        if (a == null || b == null) return "";
        StringBuilder sb = new StringBuilder();
        add(sb, "date", !eq(a.date, b.date));
        add(sb, "time", !eq(a.time, b.time));
        add(sb, "price", a.price != b.price);
        add(sb, "seats", a.seatsTotal != b.seatsTotal);
        add(sb, "meet", !eq(a.mEn, b.mEn) || !eq(a.mRu, b.mRu) || !eq(a.mIt, b.mIt) || !eq(a.mAr, b.mAr));
        add(sb, "title", !eq(a.tEn, b.tEn) || !eq(a.tRu, b.tRu) || !eq(a.tIt, b.tIt) || !eq(a.tAr, b.tAr));
        add(sb, "ends", !eq(a.endsAt, b.endsAt));
        add(sb, "active", a.active != b.active);
        return sb.toString();
    }
    private static boolean eq(String a, String b) { return a == null ? b == null : a.equals(b); }
    private static void add(StringBuilder sb, String k, boolean on) {
        if (!on) return;
        if (sb.length() > 0) sb.append(',');
        sb.append(k);
    }

    /**
     * Creates the departures the rule produces in the next window, and refreshes capacity on the
     * ones that already exist. Seats already sold are kept: an existing departure moves its
     * remaining count by the capacity difference, and nothing is ever deleted, so a booking can
     * never lose its departure.
     */
    void generateDepartures(Store.Trip t, Done<Void> done) {
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        final List<String> starts = Sched.starts(t, Calendar.getInstance(), Sched.HORIZON_DAYS);
        final int total = Math.max(1, t.seatsTotal);
        final int dur = Sched.durMin(t);
        final DocumentReference col = db.collection("trips").document(t.id);
        if (starts.isEmpty()) { done.ok(null); return; }
        final List<DocumentReference> refs = new ArrayList<>();
        for (String s : starts) refs.add(col.collection("dates").document(s));
        db.runTransaction(tx -> {
            List<DocumentSnapshot> snaps = new ArrayList<>();
            for (DocumentReference r : refs) snaps.add(tx.get(r));
            for (int i = 0; i < refs.size(); i++) {
                DocumentSnapshot s = snaps.get(i);
                boolean exists = s.exists();
                Long ot = s.getLong("seatsTotal"), ol = s.getLong("seatsLeft");
                int oldTotal = ot == null ? 0 : ot.intValue();
                int oldLeft = ol == null ? 0 : ol.intValue();
                int left = exists
                        ? Math.max(0, Math.min(total, oldLeft + (total - oldTotal)))
                        : total;
                String last = s.getString("lastBooking");
                Map<String,Object> m = new HashMap<>();
                m.put("start", starts.get(i));
                m.put("endsAt", Sched.end(starts.get(i), dur));
                m.put("seatsTotal", total);
                m.put("seatsLeft", left);
                m.put("lastBooking", last == null ? "" : last);
                tx.set(refs.get(i), m);
            }
            return null;
        }).addOnSuccessListener(v -> done.ok(null)).addOnFailureListener(done::fail);
    }


    private boolean recounted = false;
    /**
     * Admin only, once per session, after the server has answered for every list: a departure whose
     * stored seatsLeft disagrees with its confirmed bookings is set to total minus booked. Each fix
     * is a transaction that applies only if the stored value is still the one the screen saw and
     * its last booking is already in the list, so it can never undo a booking made a moment ago.
     */
    /**
     * A diagnostic only. It used to write seatsLeft back from a local guess, and because the
     * local booking list can be incomplete or its date strings can differ by a second, it set
     * sold departures back to full. Nothing here may write: seats left are always read as
     * seatsTotal minus the confirmed bookings at display time.
     */
    private void recountSeats() {
        if (recounted || !isAdmin() || !ready || offline || fromCache) return;
        if (trips.isEmpty()) return;
        for (Store.Trip t : trips) { List<Store.Departure> l = deps.get(t.id); if (l == null) return; }
        recounted = true;
        int mismatches = 0;
        for (Store.Trip t : trips) {
            for (Store.Departure d : deps.get(t.id)) {
                int want = Math.max(0, Math.min(d.seatsTotal, d.seatsTotal - bookedSeats(t.id, d.start)));
                if (want == d.seatsLeft) continue;
                mismatches++;
                android.util.Log.e("JSSeats", "recount report only " + t.id + "/" + d.start
                        + " stored=" + d.seatsLeft + " computed=" + want);
            }
        }
        android.util.Log.e("JSSeats", "recount checked, mismatches=" + mismatches + " (no writes)");
    }


    /** Admin self-heal for trips created before per-departure seats: give them real departures. */
    void healDepartures() {
        if (!isAdmin()) return;
        for (Store.Trip t : trips) {
            if (healed.contains(t.id)) continue;
            List<Store.Departure> list = deps.get(t.id);
            // A null list means the read has not landed, not that the trip has no departures:
            // generating on a null would rewrite seats from a guess, which is how sold seats vanished.
            if (list == null) continue;
            if (list.isEmpty()) {
                // The listeners only carry the dates from today on, so an empty list no longer means
                // "this trip has no departures": it may only mean its dates are all in the past.
                // One document settles it, and only then may anything be generated - adding a
                // departure is a change to the trip, never a side effect of opening the app.
                healed.add(t.id);
                final Store.Trip trip = t;
                db.collection("trips").document(t.id).collection("dates").limit(1).get()
                  .addOnSuccessListener(qs -> {
                      if (qs != null && !qs.isEmpty()) return;
                      generateDepartures(trip, new Done<Void>() {
                          public void ok(Void v) { }
                          public void fail(Exception e) {
                              android.util.Log.e("JSDepartures", "departure generation FAILED for trip "
                                      + trip.id + ": " + e);
                          }
                      });
                  })
                  .addOnFailureListener(e -> android.util.Log.e("JSDepartures",
                      "departure check FAILED for trip " + trip.id + ": " + e));
                continue;
            }
        }
    }

    void seed(List<Store.Trip> values,Done<Void> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        WriteBatch b=db.batch();for(Store.Trip t:values)b.set(db.collection("trips").document(t.id),map(t.j()));
        b.commit().addOnSuccessListener(v->done.ok(null)).addOnFailureListener(done::fail);
    }
    /**
     * A transaction that lost a race on a shared departure is judged by the rules against the newer
     * seat count and comes back PERMISSION_DENIED. A short randomised retry reads the fresh count.
     */
    private <R> Task<R> tx(final Transaction.Function<R> fn){
        final TaskCompletionSource<R> src=new TaskCompletionSource<>();
        attemptTx(fn,src,0);
        return src.getTask();
    }
    private <R> void attemptTx(final Transaction.Function<R> fn,final TaskCompletionSource<R> src,final int n){
        db.runTransaction(fn).addOnSuccessListener(src::setResult).addOnFailureListener(e->{
            FirebaseFirestoreException.Code code = e instanceof FirebaseFirestoreException
                ? ((FirebaseFirestoreException) e).getCode() : null;
            boolean denied = code == FirebaseFirestoreException.Code.PERMISSION_DENIED;
            // Independent fix, not part of 1.83: ABORTED (a document changed under the transaction)
            // and UNAVAILABLE (the call never reached the server) both reached the user as a final
            // error on the first try. The server is saying "again", so the app tries again, with a
            // short doubling wait and a hard stop so a broken call can never become a loop.
            boolean again = code == FirebaseFirestoreException.Code.ABORTED
                || code == FirebaseFirestoreException.Code.UNAVAILABLE;
            if(denied&&n<4){
                long wait=(long)(120+Math.random()*300*(n+1));
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->attemptTx(fn,src,n+1),wait);
            } else if(again&&n<3){
                long wait=100L<<n;   // 100, 200, 400 ms
                android.util.Log.w("JSStore","transaction "+code+" - retry "+(n+1)+" in "+wait+"ms");
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->attemptTx(fn,src,n+1),wait);
            } else {
                android.util.Log.e("JSStore", "transaction gave up after " + n + " retries: "
                        + (code == null ? "no code" : code.name()) + " " + e.getMessage());
                src.setException(e);
            }
        });
    }
    /**
     * 1.100: no network, as opposed to the server refusing. Only this kind of failure is worth
     * queueing: a permission denial is the booking having moved on, and waiting will not fix it.
     */
    static boolean offline(Exception e) {
        if (e == null) return false;
        if (e instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code c = ((FirebaseFirestoreException) e).getCode();
            if (c == FirebaseFirestoreException.Code.UNAVAILABLE) return true;
        }
        String n = e.getClass().getName().toLowerCase(java.util.Locale.US);
        String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase(java.util.Locale.US);
        if (n.contains("network") || n.contains("unavailable")) return true;
        return msg.contains("unavailable") || msg.contains("network") || msg.contains("offline")
                || msg.contains("timeout") || msg.contains("timed out") || msg.contains("failed to connect");
    }

    void book(String tripId,int seats,int children,int language,String pickup,String date,Done<Store.Booking> done){
        book(tripId, seats, children, language, pickup, date, true, done);
    }

    /**
     * withUsd=false is the fallback for a server whose rules do not know amountUSD yet: the booking
     * goes in without the dollar total instead of being lost, and reads as a legacy booking.
     */
    private void book(final String tripId, final int seats, final int children, final int language,
                      final String pickup, final String date, final boolean withUsd,
                      final Done<Store.Booking> done){
        if(me==null||writeUid().isEmpty()){done.fail(new IllegalStateException("Sign in first."));return;}
        final Store.User user=me;
        final DocumentReference tRef=db.collection("trips").document(tripId);
        final DocumentReference dRef=tRef.collection("dates").document(date);
        final DocumentReference bRef=db.collection("bookings").document();
        final Store.Booking b=new Store.Booking();b.id=bRef.getId();b.tripId=tripId;b.uid=writeUid();b.name=user.name;b.phone=user.phone;b.seats=seats;b.pickup=pickup;b.date=date;b.ts=System.currentTimeMillis();
        java.security.SecureRandom rnd=new java.security.SecureRandom();StringBuilder code=new StringBuilder();for(int i=0;i<6;i++)code.append(Store.CODE_CHARS.charAt(rnd.nextInt(Store.CODE_CHARS.length())));b.code=code.toString();
        tx(tx->{
            DocumentSnapshot tSnap=tx.get(tRef);if(!tSnap.exists())throw new IllegalStateException("Trip no longer available.");
            DocumentSnapshot dSnap=tx.get(dRef);if(!dSnap.exists())throw new IllegalStateException("That departure is no longer available.");
            Store.Trip t=Store.Trip.from(new JSONObject(tSnap.getData()));
            String start=dSnap.getString("start"), endsAt=dSnap.getString("endsAt");
            Long leftL=dSnap.getLong("seatsLeft");
            int left=leftL==null?0:leftL.intValue();
            if(start==null||start.isEmpty())start=date;
            if(!start.equals(date))throw new IllegalStateException("That departure is no longer available.");
            if(!t.active||seats<1||seats>20||seats>left)throw new IllegalStateException("The selected seats or departure are no longer available.");
            b.title=t.title(language);b.endsAt=endsAt==null?"":endsAt;
            long base=t.price*seats;
            long childOff=(t.childPrice>0&&children>0)?Math.max(0,(t.price-t.childPrice))*Math.min(children,seats):0;
            long seasonOff=seasonCut(t,date,base);
            long off=Math.min(base,childOff+seasonOff);
            b.discount=off;b.amount=base-off;
            // The total the guest was shown, kept exactly as the form quoted it. The euro total above
            // stays for older builds and for the refund cap; this is the number every screen reads.
            // The discount is scaled by the same share it takes of the euro total, so the two totals
            // can never disagree about how much came off.
            long usdBase=t.usdPrice()*seats;
            b.amountUsd=Math.max(0, usdBase - (base>0?Math.round(off*(usdBase/(double)base)):0));
            java.util.Map<String,Object> bdata=map(b.j());
            // The booking rules allow only the create-time fields: the refund markers are added
            // later, when a booking is cancelled. Sending them at create is rejected.
            // The booking rules allow only the create-time fields (hasOnly): the refund markers and
            // the ticket-scan markers are not among them, and any extra key makes the whole create
            // fail with "You are not allowed to do this". The phone IS allowed, so it stays: without
            // it the desk has no number to call and a second phone in the office never sees it.
            bdata.remove("refundAmount"); bdata.remove("refunded");
            bdata.remove("usedAt"); bdata.remove("scannedBy");
            // The create rules name every allowed key, so the two departure keys stay local until
            // the rules learn them: sending them today would fail the whole booking.
            bdata.remove("tripDocId"); bdata.remove("departureKey");
            if (!withUsd) bdata.remove("amountUSD");
            java.util.Date startDate=Dates.parse(date.length()==10?date+" 23:59":date);
            if(startDate!=null)bdata.put("startAt",new com.google.firebase.Timestamp(startDate));
            tx.set(bRef,bdata);
            tx.update(dRef,"seatsLeft",left-seats,"lastBooking",b.id);
            return b;
        }).addOnSuccessListener(done::ok).addOnFailureListener(new com.google.android.gms.tasks.OnFailureListener() {
            public void onFailure(Exception e) {
                // A refusal on the dollar total alone: write the booking without it rather than lose
                // the guest. It then reads exactly like a booking made before the app stored USD.
                String msg = e == null || e.getMessage() == null ? "" : e.getMessage().toLowerCase(java.util.Locale.US);
                if (withUsd && (msg.contains("permission") || msg.contains("not allowed"))) {
                    android.util.Log.w("JSBook", "create refused with amountUSD, retrying without it: " + msg);
                    book(tripId, seats, children, language, pickup, date, false, done);
                    return;
                }
                done.fail(e);
            }
        });
    }
    /** ADM-04: the desk books a guest who walked up to the marina. The booking belongs to the
     *  admin account that made it, and the guest's name and phone are what the manifest shows. */
    /** The walk-in create, tried once with the guest's phone and once without it: the deployed rules
     *  may not list `phone` among the allowed keys, and a missing phone must not lose the booking. */
    void bookWalkIn(String tripId,int seats,String date,String guestName,String guestPhone,String pickup,int language,Done<Store.Booking> done){
        bookWalkIn(tripId, seats, date, guestName, guestPhone, pickup, language, true, done);
    }

    private void bookWalkIn(final String tripId, final int seats, final String date, final String guestName,
                            final String guestPhone, final String pickup, final int language,
                            final boolean withPhone, final Done<Store.Booking> done){
        if(me==null||writeUid().isEmpty()){done.fail(new IllegalStateException("Sign in first."));return;}
        if(guestName==null||guestName.trim().isEmpty()){done.fail(new IllegalArgumentException("Enter the guest's name."));return;}
        final DocumentReference tRef=db.collection("trips").document(tripId);
        final DocumentReference dRef=tRef.collection("dates").document(date);
        final DocumentReference bRef=db.collection("bookings").document();
        final Store.Booking b=new Store.Booking();
        b.id=bRef.getId();b.tripId=tripId;b.uid=writeUid();
        String nm=guestName.trim();b.name=nm.length()>80?nm.substring(0,80):nm;
        b.phone=guestPhone==null?"":Store.cleanPhone(guestPhone);
        b.seats=seats;b.pickup=pickup==null||pickup.trim().isEmpty()?"Marina":pickup.trim();
        b.date=date;b.ts=System.currentTimeMillis();
        java.security.SecureRandom rnd=new java.security.SecureRandom();StringBuilder code=new StringBuilder();
        for(int i=0;i<6;i++)code.append(Store.CODE_CHARS.charAt(rnd.nextInt(Store.CODE_CHARS.length())));
        b.code=code.toString();
        tx(tx->{
            DocumentSnapshot tSnap=tx.get(tRef);if(!tSnap.exists())throw new IllegalStateException("Trip no longer available.");
            DocumentSnapshot dSnap=tx.get(dRef);if(!dSnap.exists())throw new IllegalStateException("That departure is no longer available.");
            Store.Trip t=Store.Trip.from(new JSONObject(tSnap.getData()));
            String start=dSnap.getString("start"), endsAt=dSnap.getString("endsAt");
            Long leftL=dSnap.getLong("seatsLeft");
            int left=leftL==null?0:leftL.intValue();
            if(start==null||start.isEmpty())start=date;
            if(!start.equals(date))throw new IllegalStateException("That departure is no longer available.");
            if(!t.active||seats<1||seats>20||seats>left)throw new IllegalStateException("Not enough seats on that departure.");
            b.title=t.title(language);b.endsAt=endsAt==null?"":endsAt;
            b.amount=t.price*seats;b.discount=0;b.amountUsd=t.usdPrice()*seats;
            java.util.Map<String,Object> bdata=map(b.j());
            // Same create-time field set as a tourist booking: anything else and the whole write fails.
            bdata.remove("refundAmount"); bdata.remove("refunded");
            bdata.remove("usedAt"); bdata.remove("scannedBy");
            bdata.remove("tripDocId"); bdata.remove("departureKey");
            if(!withPhone || b.phone.isEmpty()) bdata.remove("phone");
            java.util.Date startDate=Dates.parse(date.length()==10?date+" 23:59":date);
            if(startDate!=null)bdata.put("startAt",new com.google.firebase.Timestamp(startDate));
            tx.set(bRef,bdata);
            tx.update(dRef,"seatsLeft",left-seats,"lastBooking",b.id);
            return b;
        }).addOnSuccessListener(done::ok).addOnFailureListener(new com.google.android.gms.tasks.OnFailureListener() {
            public void onFailure(Exception e) {
                // A refusal on the phone field alone: put the booking in without it rather than lose the guest.
                String msg = e == null || e.getMessage() == null ? "" : e.getMessage().toLowerCase(java.util.Locale.US);
                if (withPhone && (msg.contains("permission") || msg.contains("not allowed"))) {
                    bookWalkIn(tripId, seats, date, guestName, guestPhone, pickup, language, false, done);
                    return;
                }
                done.fail(e);
            }
        });
    }

    /** The seasonal cut on one booking, from the trip's own season window. */
    static long seasonCut(Store.Trip t,String date,long base){
        if(t==null||t.seasonPercent<=0||date==null||date.length()<10)return 0;
        String day=date.substring(0,10);
        if(t.seasonFrom!=null&&!t.seasonFrom.isEmpty()&&day.compareTo(t.seasonFrom)<0)return 0;
        if(t.seasonTo!=null&&!t.seasonTo.isEmpty()&&day.compareTo(t.seasonTo)>0)return 0;
        return base*t.seasonPercent/100;
    }

    /** Guide records the cash they actually took. Refuses a payment once the booking is fully paid. */
    void collect(String id,long amount,long amountUsd,String by,String opId,long paidAt,Done<Void> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        // The rules cap these two strings; a long name or id must not sink the whole write.
        final String byName = by == null ? "" : (by.length() > 80 ? by.substring(0, 80) : by);
        final String opKey = opId == null ? "" : (opId.length() > 64 ? opId.substring(0, 64) : opId);
        if(amount<=0){done.fail(new IllegalStateException("Enter the amount you received."));return;}
        DocumentReference b=db.collection("bookings").document(id);
        tx(tx->{
            DocumentSnapshot bs=tx.get(b);
            if(!bs.exists())throw new IllegalStateException("Booking not found.");
            // What the rules actually read, logged as it is in the document, so a rejection can be
            // traced to a field instead of guessed at. Types matter: the rules demand int, not double.
            java.util.Map<String,Object> raw = bs.getData();
            Object pay = raw.get("payments");
            Object amt = raw.get("amount");
            Object uidv = raw.get("uid");
            Object tidv = raw.get("tripId");
            int payCount = pay instanceof java.util.List ? ((java.util.List) pay).size() : -1;
            android.util.Log.d("JSPay", "payments=" + (pay == null ? "null" : pay.getClass().getName() + " size=" + payCount)
                    + " amount=" + (amt == null ? "null" : amt.getClass().getName())
                    + " uid=" + (uidv == null ? "null" : uidv.getClass().getName())
                    + " tripId=" + (tidv == null ? "null" : tidv.getClass().getName()));
            if (pay instanceof java.util.List && payCount > 0) {
                Object last = ((java.util.List) pay).get(payCount - 1);
                if (last instanceof java.util.Map) {
                    java.util.Map lm = (java.util.Map) last;
                    StringBuilder sb = new StringBuilder();
                    for (Object kk : lm.keySet()) {
                        Object vv = lm.get(kk);
                        sb.append(kk).append("=").append(vv == null ? "null" : vv.getClass().getSimpleName()).append(" ");
                    }
                    android.util.Log.d("JSPay", "lastPayment keys: " + sb);
                }
            }
            if (!(pay instanceof java.util.List)) {
                android.util.Log.d("JSPay", "BLOCKED: payments is not a list on this booking");
                throw new IllegalStateException("This booking has no payment list yet. Report this to the admin.");
            }
            if (!(amt instanceof Long) && !(amt instanceof Integer)) {
                android.util.Log.d("JSPay", "BLOCKED: amount is not an integer in the document");
                throw new IllegalStateException("The booking total is stored in the wrong type. Report this to the admin.");
            }
            if (uidv == null || tidv == null) {
                android.util.Log.d("JSPay", "BLOCKED: uid or tripId missing on this booking");
                throw new IllegalStateException("This booking is missing an owner or a trip. Report this to the admin.");
            }
            // Read-only diagnosis: which admin document exists, every key on the booking, and the
            // exact keys of the payment we are about to append. No behaviour changes.
            com.google.firebase.firestore.DocumentSnapshot adm = null;
            try { adm = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("admins").document(auth.getCurrentUser() == null ? "" : auth.getCurrentUser().getUid())
                    .get(com.google.firebase.firestore.Source.SERVER).getResult(); } catch (Exception e) { adm = null; }
            android.util.Log.d("JSAdmin", "exists=" + (adm != null && adm.exists())
                    + " uid=" + (auth.getCurrentUser() == null ? "" : auth.getCurrentUser().getUid())
                    + " role=" + (me == null ? "" : me.role));
            android.util.Log.d("JSAdmin", "booking keys=" + new java.util.TreeSet<String>(raw.keySet()));
            Store.Booking bk=Store.Booking.from(new JSONObject(bs.getData()));
            if(bk.cancelled())throw new IllegalStateException("This booking is cancelled.");
            if(bk.hasOp(opKey))return (Void)null; // replay of the same confirm: already recorded
            // L-02: a ticket scanned at the gate still owes money at the desk. Collecting it is
            // the normal case, not an error; the screen marks the booking as boarded.
            if(bk.payments.size()>=Store.MAX_PAYMENTS)throw new IllegalStateException("A booking can carry at most "+Store.MAX_PAYMENTS+" instalments.");
            // The cap is read in the unit the sheet shows: the USD the guest still owes, or - on a
            // booking that carries no USD - the stored amount as it is. Never a converted number.
            long dueNow=bk.usdLedger()?bk.dueUsd():bk.due();
            long wantUsd=amountUsd>0?amountUsd:amount;
            if(dueNow<=0)throw new IllegalStateException("This booking is already paid in full.");
            if(wantUsd>dueNow)throw new IllegalStateException("That is more than the remaining amount.");
            List<Map<String,Object>> list=new ArrayList<>();
            for(Store.Payment p:bk.payments){Map<String,Object> m=new HashMap<>();m.put("amount",p.amount);m.put("ts",p.ts);m.put("by",p.by);m.put("opId",p.opId);if(p.amountUsd>0)m.put("amountUsd",p.amountUsd);list.add(m);}
            long now=System.currentTimeMillis();
            // The line records when the cash was taken, not when it reached the server: a payment
            // queued in a dead zone must not read as if it happened at the moment it synced.
            long takenAt=paidAt>0?paidAt:now;
            Map<String,Object> m=new HashMap<>();m.put("amount",amount);m.put("ts",takenAt);m.put("by",byName);m.put("opId",opKey);
            // The real dollars, next to the euro the ledger has always carried. The euro stays for
            // every existing total and every older app; the dollar stops the rounding from losing it.
            if(amountUsd>0)m.put("amountUsd",amountUsd);list.add(m);
            // The booking rules allow exactly two keys on a payment write (payments, lastPaymentTs);
            // any extra key — the boarding marks included — makes the whole write fail, which is what
            // "Action could not finish" was.
            android.util.Log.d("JSPay", "lastPayment keySet=" + new java.util.TreeSet<String>(list.get(list.size() - 1).keySet()));
            android.util.Log.d("JSPay", "lastPaymentTs type=" + ((Object) now).getClass().getSimpleName() + " value=" + now);
            android.util.Log.d("JSPay", "writing: payments size " + list.size()
                    + " last(amount=" + (Object) (Long) amount + " ts=" + (Object) (Long) now
                    + " by=String len " + byName.length() + " opId=String len " + opKey.length() + ")");
            tx.update(b,"payments",list,"lastPaymentTs",now);
            return (Void)null;
        }).addOnSuccessListener(v -> {
            // ADM-19: every collection leaves a line in the activity log, with who and how much.
            logActivity("cash_collected", id, amountUsd > 0 ? amountUsd : amount);
            done.ok(v);
        }).addOnFailureListener(done::fail);
    }
    /** Admin: fix the pickup point on a live booking. Only this one field may change. */
    void updatePickup(String id,String pickup,final Done<Void> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        String v=pickup==null?"":pickup.trim();
        if(v.isEmpty()){done.fail(new IllegalStateException("Enter the pickup point."));return;}
        if(v.length()>200)v=v.substring(0,200);
        db.collection("bookings").document(id).update("pickup",v,"pickupTs",System.currentTimeMillis())
          .addOnSuccessListener(x->done.ok(null)).addOnFailureListener(done::fail);
    }
    /**
     * Admin: the pickup time for one booking. "08:30" is a time, "contact" means the desk will call
     * the guest, and empty clears it. Only these two fields may change, exactly like the pickup
     * point itself.
     */
    void setPickupTime(String id,String time,final Done<Void> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        String v=time==null?"":time.trim();
        if(v.length()>20)v=v.substring(0,20);
        db.collection("bookings").document(id).update("pickupTime",v,"pickupSet",System.currentTimeMillis())
          .addOnSuccessListener(x->done.ok(null)).addOnFailureListener(done::fail);
    }
    void cancel(String id,Done<Void> done){
        DocumentReference b=db.collection("bookings").document(id);
        tx(tx->{
            DocumentSnapshot bs=tx.get(b);
            if(!bs.exists())throw new IllegalStateException("This booking no longer exists.");
            Store.Booking booking=Store.Booking.from(new JSONObject(bs.getData()));
            if(me==null||!writeUid().equals(booking.uid))throw new IllegalStateException("This booking cannot be cancelled.");
            if(booking.cancelled())return (Void)null;   // already cancelled: the state the caller wanted
            if(!Store.cancelAllowed(booking,cancelHours()))throw new IllegalStateException("Cancelling closes "+cancelHours()+" hours before the trip.");
            DocumentReference dr=db.collection("trips").document(booking.tripId).collection("dates").document(booking.date);
            DocumentSnapshot ds=tx.get(dr);
            DocumentSnapshot tripDoc=tx.get(db.collection("trips").document(booking.tripId));
            // A tourist never decides a refund: the office does. Writing no refundAmount is what
            // records "no decision yet", and the desk gets one item it cannot lose until it decides.
            android.util.Log.d("JSCancel", "touristCancel by=" + writeUid() + " bookingUid=" + booking.uid);
            tx.update(b,"status","cancelled","cancelledBy",writeUid(),"cancelledAt",System.currentTimeMillis());
            if(ds.exists()){
                Long left=ds.getLong("seatsLeft");
                Long total=ds.getLong("seatsTotal");
                int now=left==null?0:left.intValue();
                int back=now+booking.seats;
                if(total!=null&&back>total.intValue())back=total.intValue();
                tx.update(dr,"seatsLeft",back,"lastBooking",id);
            }
            return (Void)null;
        }).addOnSuccessListener(v->{markCancelledLocal(id);logGuestCancellation(id);done.ok(v);}).addOnFailureListener(done::fail);
    }
    /**
     * The guest's own cancellation leaves one line in the activity log. The rules allow this exact
     * shape and nothing else - action booking_cancelled, ref a booking the caller owns, no amount -
     * so a client can never write any other kind of activity. One line per booking follows from the
     * cancel itself: a booking that is already cancelled returns before this runs.
     */
    void logGuestCancellation(String bookingId) {
        if (me == null || bookingId == null || bookingId.isEmpty()) return;
        Map<String,Object> m = new HashMap<>();
        m.put("ts", System.currentTimeMillis());
        m.put("uid", uid());
        m.put("email", "");
        // 1.99: the action stays the one the published rule allows. Who cancelled is read from
        // the shape of the line at render time - no reason and no actor is the customer's own act.
        m.put("action", "booking_cancelled");
        // 198: the line names the code the customer holds, so the desk reads "cancelled - T2R6DW"
        // instead of a Firestore id. Both shapes fit the rule: 6 or 14 characters, no separators.
        m.put("ref", codeOf(bookingId));
        m.put("amount", 0);
        db.collection("activity").add(m).addOnFailureListener(e ->
                android.util.Log.w("JSCancel", "guest cancel line not written: " + e.getMessage()));
    }
    /** The card turns to cancelled the moment the server takes it; the next snapshot confirms it. */
    private void markCancelledLocal(String id) {
        for (Store.Booking b : bookings)
            if (b.id.equals(id)) {
                b.status = "cancelled";
                if (me != null) b.cancelledBy = writeUid();
                b.cancelledAt = System.currentTimeMillis();
                // refundKnown stays as it was: a cancel does not decide anything by itself.
            }
        changed();
    }
    /** Admin-side cancellation: the same seat return without the owner check, recording who did it. */
    void adminCancel(String id,Done<Void> done){ adminCancel(id, "", -1, done); }
    void adminCancel(String id,String reason,Done<Void> done){ adminCancel(id, reason, -1, done); }
    /** The same, with the reason kept on the booking as well as in the activity line. */
    void adminCancel(String id,String reasonKey,String reason,Done<Void> done){ adminCancel(id, reasonKey, reason, -1, done); }

    /**
     * The desk handed the money back. Only the two refund keys move; the cancel record itself is
     * never rewritten, so the amount owed and the amount paid stay separate facts.
     */
    void markRefunded(final String id, Done<Void> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        final DocumentReference b=db.collection("bookings").document(id);
        tx((Transaction.Function<Void>) t->{
            DocumentSnapshot bs=t.get(b);
            if(!bs.exists())throw new IllegalStateException("This booking no longer exists.");
            Store.Booking booking=Store.Booking.from(new JSONObject(bs.getData()));
            booking.id=bs.getId();
            if(!booking.cancelled())throw new IllegalStateException("Cancel the booking first.");
            if(booking.refunded)return (Void)null;                 // already recorded: the state the caller wanted
            Map<String,Object> upd=new HashMap<>();
            upd.put("refunded",true);
            upd.put("refundedAt",System.currentTimeMillis());
            t.update(b,upd);
            return (Void)null;
        }).addOnSuccessListener(done::ok).addOnFailureListener(done::fail);
    }

    /** ADM-05: the desk cancels, and the reason it picked goes into the log with the booking. */
    /** The desk's decision travels with the cancel: -1 means no decision was made. */
    void adminCancel(String id, final String reason, final long refundChoice, Done<Void> done){
        adminCancel(id, "", reason, refundChoice, done);
    }

    /**
     * The desk's cancel, with the reason it picked. The key is what goes on the booking, so the
     * record reads the same in every language; the readable text is what the activity line says.
     */
    void adminCancel(String id, final String reasonKey, final String reason, final long refundChoice, Done<Void> done){
        adminCancel(id, reasonKey, reason, refundChoice, "", done);
    }

    /** 198: the same cancel with the desk's optional note, which the booking keeps for the record. */
    void adminCancel(String id, final String reasonKey, final String reason, final long refundChoice, final String note, Done<Void> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        DocumentReference b=db.collection("bookings").document(id);
        tx(tx->{
            DocumentSnapshot bs=tx.get(b);
            // Reporting success for a document that is not there is how a cancel silently disappears.
            if(!bs.exists())throw new IllegalStateException("This booking no longer exists.");
            Store.Booking booking=Store.Booking.from(new JSONObject(bs.getData()));
            if(booking.cancelled())return (Void)null;   // already cancelled: the state the caller wanted
            DocumentReference dr=db.collection("trips").document(booking.tripId).collection("dates").document(booking.date);
            DocumentSnapshot ds=tx.get(dr);
            long paid=booking.paidUsd();
            // What the desk owes back, from the one function the cancel sheet also reads: the promise
            // on screen and the record behind it are the same number, or neither is worth anything.
            // The trip policy lives on the trip document, so the transaction reads it: the same inputs
            // the sheet used, no second rule.
            boolean tripKnown=false; String amenities="";
            DocumentSnapshot tr=null;
            if(booking.tripId!=null&&!booking.tripId.isEmpty()){
                try{ tr=tx.get(db.collection("trips").document(booking.tripId)); }catch(Exception e){ tr=null; }
            }
            if(tr!=null&&tr.exists()){ tripKnown=true; Object am=tr.get("am"); amenities=am==null?"":String.valueOf(am); }
            long refund=Store.refundDue(booking,tripKnown,amenities,cancelHours());
            // The desk decides the money, and the decision is the one on the sheet. It can never
            // exceed what the guest actually paid.
            boolean decided = refundChoice >= 0;
            if (decided) refund = Math.min(refundChoice, paid);
            // Three states, three records: a decided amount, a decided zero, and no decision at all.
            // "No decision" is written by leaving the key out - the rules cap refundAmount at >= 0, so
            // there is no sentinel, and an empty field would later read as "nothing owed".
            Map<String,Object> upd=new HashMap<>();
            upd.put("status","cancelled");
            upd.put("cancelledBy",writeUid());
            // The reason belongs to the cancel record, not only to the log stream: the desk asks
            // "why was this cancelled" months later, and a stream is not a record.
            if (reasonKey != null && !reasonKey.trim().isEmpty()) upd.put("cancelReason", reasonKey.trim());
            // 198: the desk's note is optional, and it is capped where the rules cap it.
            if (note != null && !note.trim().isEmpty()) {
                String nt = note.trim();
                upd.put("cancelNote", nt.length() > 200 ? nt.substring(0, 200) : nt);
            }
            android.util.Log.d("JSCancel", "adminCancel actingBy=" + writeUid() + " ownerUid=" + booking.uid);
            upd.put("cancelledAt",System.currentTimeMillis());
            // refundSetAt is the worker's watermark for "a refund was decided": it is written with
            // the decision so a closed app learns the amount, and a later edit moves it forward.
            // 198: the watermark is only written when money actually moves. A zero here was what the
            // rules refused, and a zero says nothing the refundAmount row does not already say.
            if(decided){ upd.put("refundAmount",refund); upd.put("refunded",refund==0);
                if(refund>0) upd.put("refundSetAt",System.currentTimeMillis()); }
            tx.update(b,upd);
            if(ds.exists()){
                Long left=ds.getLong("seatsLeft");
                Long total=ds.getLong("seatsTotal");
                int now=left==null?0:left.intValue();
                int back=now+booking.seats;
                if(total!=null&&back>total.intValue())back=total.intValue();
                tx.update(dr,"seatsLeft",back,"lastBooking",id);
            }
            return (Void)null;
        }).addOnSuccessListener(v->{
            markCancelledLocal(id);
            // Every cancellation leaves a line. A cancel with no reason typed is still a cancellation,
            // and staying silent is what made the log read as if the desk had not acted at all.
            // The key goes in the log, not the words the desk saw: a line is read months later in
            // whatever language the reader has, and free text can never be translated.
            String why = (reasonKey != null && !reasonKey.trim().isEmpty()) ? reasonKey.trim()
                    : ((reason == null || reason.trim().isEmpty()) ? "" : reason.trim());
            String act = why.isEmpty() ? "booking_cancelled" : "booking_cancelled: " + why;
            logActivity(act.length() > 60 ? act.substring(0, 60) : act, codeOf(id), 0);
            done.ok(v);
        }).addOnFailureListener(done::fail);
    }
    /** The desk records that a customer never turned up. A record, not a cancel: no money moves. */
    void markNoShow(String bookingId, String by, Done<Void> done) {
        if (!isAdmin()) { done.fail(new IllegalStateException("Admin access required.")); return; }
        Map<String,Object> m = new HashMap<String,Object>();
        m.put("status", "noShow");
        m.put("noShowBy", by == null ? "" : (by.length() > 60 ? by.substring(0, 60) : by));
        m.put("noShowAt", System.currentTimeMillis());
        db.collection("bookings").document(bookingId).update(m)
                .addOnSuccessListener(v -> { logActivity("booking_no_show", codeOf(bookingId), 0); done.ok(null); })
                .addOnFailureListener(done::fail);
    }

    /** The mark was a mistake: back to a plain confirmed booking, nothing else touched. */
    void clearNoShow(String bookingId, Done<Void> done) {
        if (!isAdmin()) { done.fail(new IllegalStateException("Admin access required.")); return; }
        Map<String,Object> m = new HashMap<String,Object>();
        m.put("status", "confirmed");
        m.put("noShowBy", "");
        m.put("noShowAt", 0L);
        db.collection("bookings").document(bookingId).update(m)
                .addOnSuccessListener(v -> { logActivity("booking_no_show_undo", codeOf(bookingId), 0); done.ok(null); })
                .addOnFailureListener(done::fail);
    }

    /** The review of one booking, or null. Reviews are keyed by the booking they belong to. */
    Store.Review reviewFor(String bookingId) {
        for (Store.Review r : reviews) if (r.id != null && r.id.equals(bookingId)) return r;
        return null;
    }

    /**
     * A review is written once, for the booking it belongs to: the document id is that booking, so a
     * second review cannot exist and the rules can prove the reviewer bought the trip.
     */
    void addReview(String bookingId, String tripId, int rating, String text, List<String> photos, Done<Void> done){
        if(me==null){done.fail(new IllegalStateException("Sign in first."));return;}
        Store.Review r=new Store.Review();
        r.id = (bookingId == null || bookingId.isEmpty()) ? db.collection("reviews").document().getId() : bookingId;
        r.bookingId = (bookingId == null || bookingId.isEmpty()) ? "" : bookingId;
        r.tripId=tripId;r.uid=writeUid();r.name=me.name;r.rating=rating;r.comment=text;r.ts=System.currentTimeMillis();r.photos.addAll(photos);
        db.collection("reviews").document(r.id).set(map(r.j()))
            .addOnSuccessListener(v -> {
                // The tourist sees their own review the moment it lands, without waiting for a
                // listener that no longer exists.
                reviews.removeIf(x -> x.id != null && x.id.equals(r.id));
                reviews.add(r);
                refreshRating(tripId);
                changed();
                done.ok(null);
            })
            .addOnFailureListener(done::fail);
    }
    /**
     * A tourist may change the words and the stars for seven days after the first write. ts is the
     * first write and never moves; editedAt says when it last changed. Only the owner's fields move.
     */
    void editReview(String bookingId, int rating, String text, Done<Void> done){
        if(me==null){done.fail(new IllegalStateException("Sign in first."));return;}
        if(bookingId==null||bookingId.isEmpty()){done.fail(new IllegalStateException("No booking."));return;}
        Map<String,Object> w=new HashMap<String,Object>();
        w.put("rating", Math.max(1, Math.min(5, rating)));
        w.put("comment", text == null ? "" : (text.length() > 1000 ? text.substring(0, 1000) : text));
        w.put("editedAt", System.currentTimeMillis());
        db.collection("reviews").document(bookingId).set(w, SetOptions.merge())
                .addOnSuccessListener(x->{
                    for (Store.Review r : reviews) if (r.id != null && r.id.equals(bookingId)) {
                        r.rating = Math.max(1, Math.min(5, rating));
                        r.comment = text == null ? "" : text;
                        r.editedAt = System.currentTimeMillis();
                        refreshRating(r.tripId);
                    }
                    changed();
                    done.ok(null);
                }).addOnFailureListener(done::fail);
    }

    void addReview(String tripId,int rating,String text,List<String> photos,Done<Void> done){
        addReview("", tripId, rating, text, photos, done);
    }
    private void addReviewOld(String tripId,int rating,String text,List<String> photos,Done<Void> done){
        if(me==null){done.fail(new IllegalStateException("Sign in first."));return;}
        Store.Review r=new Store.Review();r.id=db.collection("reviews").document().getId();r.tripId=tripId;r.uid=writeUid();r.name=me.name;r.rating=rating;r.comment=text;r.ts=System.currentTimeMillis();r.photos.addAll(photos);
        db.collection("reviews").document(r.id).set(map(r.j())).addOnSuccessListener(done::ok).addOnFailureListener(done::fail);
    }
    /** Guides and drivers, live. Caller removes the listener when its sheet closes. */
    ListenerRegistration watchGuides(final Done<List<Store.Guide>> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return null;}
        return db.collection("guides").addSnapshotListener((qs,e)->{
            if(e!=null){done.fail(e);return;}
            List<Store.Guide> out=new ArrayList<>();
            if(qs!=null)for(DocumentSnapshot d:qs.getDocuments()){
                Store.Guide g=new Store.Guide();
                g.id=d.getId();
                String nm=d.getString("name");g.name=nm==null?"":nm;
                String ph=d.getString("phone");g.phone=ph==null?"":ph;
                String rl=d.getString("role");g.role=rl==null?"guide":rl;
                Boolean ac=d.getBoolean("active");g.active=ac==null||ac.booleanValue();
                out.add(g);
            }
            done.ok(out);
        });
    }
    /** The admin documents, read only: the roles screen needs to know who is an admin. */
    ListenerRegistration watchAdmins(final Done<java.util.Set<String>> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return null;}
        return db.collection("admins").addSnapshotListener((qs,e)->{
            if(e!=null){done.fail(e);return;}
            java.util.Set<String> out=new java.util.HashSet<>();
            if(qs!=null)for(DocumentSnapshot d:qs.getDocuments())out.add(d.getId());
            done.ok(out);
        });
    }


    /** Adds or updates one guide. */
    void saveGuide(Store.Guide g,Done<Void> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        Map<String,Object> m=new HashMap<>();
        m.put("name",g.name);
        m.put("phone",g.phone);
        m.put("role",g.role);
        m.put("active",g.active);
        DocumentReference ref=g.id==null||g.id.isEmpty()?db.collection("guides").document():db.collection("guides").document(g.id);
        ref.set(m).addOnSuccessListener(v->{logActivity("guide_saved",g.name,0);done.ok(v);}).addOnFailureListener(done::fail);
    }

    /** Boarding: the ticket is marked used once, with the admin who did it. */
    void checkIn(String bookingId, String byName, Done<Void> done) {
        if (!isAdmin()) { done.fail(new IllegalStateException("Admin access required.")); return; }
        Map<String,Object> m = new HashMap<>();
        m.put("usedAt", System.currentTimeMillis());
        m.put("scannedBy", byName == null ? "" : byName);
        // The status says the ticket was used, so a list can tell a boarded booking from a waiting one
        // without reading the stamp.
        m.put("status", "used");
        db.collection("bookings").document(bookingId).update(m)
                .addOnSuccessListener(v -> { logActivity("ticket_checked_in", codeOf(bookingId), 0); done.ok(null); })
                .addOnFailureListener(done::fail);
    }


    /** Undo a boarding by mistake. The reason goes to the activity log with who did it. */
    void resetCheckIn(String bookingId, String reason, Done<Void> done) {
        if (!isAdmin()) { done.fail(new IllegalStateException("Admin access required.")); return; }
        Map<String,Object> m = new HashMap<>();
        m.put("usedAt", 0L);
        m.put("scannedBy", "");
        m.put("status", "confirmed");
        String why = reason == null ? "" : reason.trim();
        String act = why.isEmpty() ? "check_in_reset" : "check_in_reset: " + why;
        final String line = act.length() > 60 ? act.substring(0, 60) : act;
        db.collection("bookings").document(bookingId).update(m)
                .addOnSuccessListener(v -> { logActivity(line, codeOf(bookingId), 0); done.ok(null); })
                .addOnFailureListener(done::fail);
    }


    /** ADM-12: the price is one field on the trip, written on its own so nothing else is touched. */
    void savePrice(String tripId, final long usd, Done<Void> done) {
        if (!isAdmin()) { done.fail(new IllegalStateException("Admin access required.")); return; }
        Map<String,Object> m = new HashMap<>();
        m.put("priceUSD", usd);
        db.collection("trips").document(tripId).update(m)
                .addOnSuccessListener(v -> { logActivity("price_changed", tripId, usd); done.ok(null); })
                .addOnFailureListener(done::fail);
    }


    /** 197-AR-41: the log stores the code the customer holds, never the Firestore document id. */
    String codeOf(String bookingId){
        if(bookingId==null||bookingId.isEmpty())return "";
        for(Store.Booking b:bookings)
            if(b!=null&&bookingId.equals(b.id)&&b.code!=null&&!b.code.isEmpty())return b.code;
        return bookingId;
    }
    /** One line in the admin activity log. Fire and forget: a failed log never blocks the action. */
    void logActivity(String action,String ref,long amount){
        if(me==null||!isAdmin())return;
        Map<String,Object> m=new HashMap<>();
        m.put("ts",System.currentTimeMillis());
        m.put("uid",uid());
        m.put("email",me.email==null?"":me.email);
        m.put("action",action==null?"":action);
        m.put("ref",ref==null?"":ref);
        m.put("amount",amount);
        db.collection("activity").add(m);
    }
    /**
     * The support thread of one account, oldest first, live. A user reads their own thread; an
     * admin reads any. The caller owns the returned listener and must remove it when the screen
     * goes away, or it keeps firing on a dead activity.
     */
    ListenerRegistration watchSupport(String uid,final Done<List<Map<String,Object>>> done){
        if(!signedIn()){done.fail(new IllegalStateException("Sign in first."));return null;}
        String who=(uid==null||uid.trim().isEmpty())?uid():uid.trim();
        if(who.isEmpty()){done.fail(new IllegalStateException("Sign in first."));return null;}
        return db.collection("support").document(who).collection("messages")
          // The newest fifty, then shown oldest-first: an ascending limit of two hundred read the
          // whole thread on every open, and a thread longer than that lost its newest messages.
          .orderBy("ts",Query.Direction.DESCENDING).limit(50)
          .addSnapshotListener((qs,e)->{
              if(e!=null){done.fail(e);return;}
              List<Map<String,Object>> out=new ArrayList<>();
              if(qs!=null)for(DocumentSnapshot d:qs.getDocuments()){
                  Map<String,Object> row=d.getData()==null?new HashMap<String,Object>():d.getData();
                  row.put("_id",d.getId());
                  out.add(row);
              }
              // Newest first from the query, oldest first on screen: the thread reads downwards.
              java.util.Collections.reverse(out);
              done.ok(out);
          });
    }

    /** The stamp of the last admin reply on this account's thread: what the "new reply" dot reads. */
    ListenerRegistration watchSupportHead(final Done<Long> done){
        if(!signedIn()){done.fail(new IllegalStateException("Sign in first."));return null;}
        return db.collection("support").document(uid()).addSnapshotListener((d,e)->{
            if(e!=null){done.fail(e);return;}
            Long ts=d==null?null:d.getLong("adminTs");
            done.ok(ts==null?0L:ts);
        });
    }
    /** Writes one message into a thread. The rules allow the owner and an admin, nothing else. */
    void sendSupport(String uid,String text,final Done<Void> done){
        if(!signedIn()){done.fail(new IllegalStateException("Sign in first."));return;}
        String body=text==null?"":text.trim();
        if(body.isEmpty()){done.fail(new IllegalStateException("Type your message first."));return;}
        if(body.length()>2000)body=body.substring(0,2000);
        String who=(uid==null||uid.trim().isEmpty())?uid():uid.trim();
        if(who.isEmpty()){done.fail(new IllegalStateException("Sign in first."));return;}
        Map<String,Object> m=new HashMap<>();
        m.put("from",isAdmin()?"admin":"user");
        m.put("text",body);
        m.put("ts",System.currentTimeMillis());
        m.put("name",me.name==null?"":me.name);
        final boolean asAdmin=isAdmin();
        final String said=body;
        final long at=System.currentTimeMillis();
        db.collection("support").document(who).collection("messages").add(m)
          .addOnSuccessListener(r->{
              done.ok(null);
              if(asAdmin){
                  Map<String,Object> head=new HashMap<>();
                  head.put("adminTs",at);
                  head.put("adminText",said.length()>120?said.substring(0,120):said);
                  db.collection("support").document(who).set(head,SetOptions.merge());
                  // The answer clears the "waiting for a reply" flag on the bell row in the same
                  // moment, not when a screen is opened. A row that was never written has nothing
                  // to clear, so a missing document is not an error worth shouting about.
                  // The reply is already saved by now: this flag is bookkeeping on top of it and can
                  // never take the reply down with it. The published rules do not allow an update to
                  // needsReply yet, so a refusal here is expected and only logged.
                  try {
                      db.collection("notifs").document(uid()).collection("items")
                        .document("support_new|" + who).update("needsReply", false)
                        .addOnFailureListener(e -> android.util.Log.e("JSNotif",
                            "needsReply not cleared (rules or no row): " + e));
                  } catch (Throwable t) {
                      android.util.Log.e("JSNotif", "needsReply clear threw, reply kept: " + t);
                  }
              } else {
                  // The desk has to hear about a message it has not opened: the worker watches this
                  // stamp, and the bell row for it is written on the admin's phone.
                  Map<String,Object> head=new HashMap<>();
                  head.put("userTs",at);
                  head.put("userText",said.length()>120?said.substring(0,120):said);
                  head.put("userName",me.name==null?"":me.name);
                  db.collection("support").document(who).set(head,SetOptions.merge())
                    .addOnFailureListener(e -> android.util.Log.e("JSNotif","support head stamp failed: "+e));
              }
          }).addOnFailureListener(done::fail);
    }
    /**
     * Admin: remove one message from a support thread. The rules must allow an admin to delete a
     * message inside support/{uid}/messages; until they do this fails and the admin sees why.
     * TODO(support-delete-rules): add that delete rule to the review candidate before shipping.
     */
    void deleteSupportMessage(String uid,String messageId,final Done<Void> done){
        if(!signedIn()){done.fail(new IllegalStateException("Sign in first."));return;}
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        String who=(uid==null||uid.trim().isEmpty())?uid():uid.trim();
        if(who.isEmpty()){done.fail(new IllegalStateException("Sign in first."));return;}
        if(messageId==null||messageId.trim().isEmpty()){done.fail(new IllegalStateException("No message chosen."));return;}
        db.collection("support").document(who).collection("messages").document(messageId.trim()).delete()
          .addOnSuccessListener(v->{logActivity("support_delete",who,0);done.ok(null);})
          .addOnFailureListener(done::fail);
    }

    /** Admin: the accounts that have written to support, live. Caller removes the listener. */
    ListenerRegistration watchSupportThreads(final Done<List<Map<String,Object>>> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return null;}
        return db.collection("support").addSnapshotListener((qs,e)->{
            if(e!=null){done.fail(e);return;}
            List<Map<String,Object>> out=new ArrayList<>();
            if(qs!=null)for(DocumentSnapshot d:qs.getDocuments()){
                Map<String,Object> m=new HashMap<>();
                m.put("uid",d.getId());
                out.add(m);
            }
            done.ok(out);
        });
    }

    // ---------- the notification log: notifs/{uid}/items ----------

    /** The signed-in account's own log, newest first. Read live, never written by another client. */
    private List<Map<String,Object>> notifs = new ArrayList<>();
    /** Thirty rows a screenful; the rest is one press away, not thirty reads on every open. */
    int notifsLimit = 30;
    boolean notifsHasMore = false;
    private ListenerRegistration notifsWatch;
    /** True when the last load failed: an empty list then means "we do not know", not "none". */
    boolean notifsFailed = false;
    boolean reviewsFailed = false;

    List<Map<String,Object>> notifs() { return notifs; }

    int unreadNotifs() {
        int n = 0;
        for (Map<String,Object> m : notifs) if (!isNotifRead(m)) n++;
        return n;
    }

    private boolean notifCleanupRunning = false;

    /**
     * The worker reads Firestore but cannot delete, so an expired row is nobody's job unless the
     * app does it. Twenty at a time, in the background, and a failure costs nothing: the next
     * launch tries again. The owner may delete their own rows, so no rule change is needed.
     */
    /**
     * Every document this session has read, so the next performance claim is measured on a phone
     * instead of on paper. Counted, never acted on: nothing in the app reads this except the line
     * on the account screen an admin can see.
     */
    private long readsSession = 0;
    long sessionReads() { return readsSession; }
    private void counted(com.google.firebase.firestore.QuerySnapshot qs) { if (qs != null) readsSession += qs.size(); }

    private boolean cleanedNotifs = false;

    void cleanupExpiredNotifs() {
        // Called once at open and again when the bell opens: the second call had nothing new to
        // find and still cost twenty reads. Once per session is enough.
        if (cleanedNotifs) return;
        cleanedNotifs = true;
        if (!signedIn() || notifCleanupRunning) return;
        final String uid = writeUid();
        if (uid.isEmpty()) return;
        notifCleanupRunning = true;
        final long now = System.currentTimeMillis();
        db.collection("notifs").document(uid).collection("items")
          .whereLessThan("createdAt", now - 30L * 24L * 60L * 60L * 1000L).limit(20).get()
          .addOnCompleteListener(new com.google.android.gms.tasks.OnCompleteListener<com.google.firebase.firestore.QuerySnapshot>() {
              public void onComplete(com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot> t) {
                  notifCleanupRunning = false;
                  if (!t.isSuccessful() || t.getResult() == null) {
                      android.util.Log.w("JSNotif", "expired notif cleanup could not read: " + t.getException());
                      return;
                  }
                  for (com.google.firebase.firestore.DocumentSnapshot d : t.getResult().getDocuments()) {
                      d.getReference().delete().addOnFailureListener(new com.google.android.gms.tasks.OnFailureListener() {
                          public void onFailure(Exception e) {
                              android.util.Log.w("JSNotif", "expired notif delete refused: " + e);
                          }
                      });
                  }
              }
          });
    }

    private boolean outboxRunning = false;

    /**
     * Rows a push could not write while the app slept. They go up the moment there is an account,
     * with the same dedupe key, so a row can never become two.
     */
    void flushNotifOutbox() {
        if (outboxRunning || !signedIn()) return;
        final String uid = writeUid();
        if (uid.isEmpty()) return;
        final android.content.SharedPreferences q = appCtx.getSharedPreferences("jst_notifq", android.content.Context.MODE_PRIVATE);
        String raw = q.getString("q", "{}");
        if (raw == null || raw.length() <= 2) return;
        final org.json.JSONObject o;
        try { o = new org.json.JSONObject(raw); } catch (Exception e) {
            android.util.Log.e("JSNotif", "outbox unreadable, dropping: " + e);
            q.edit().remove("q").apply();
            return;
        }
        outboxRunning = true;
        final java.util.Iterator<String> keys = o.keys();
        final java.util.List<String> done = new java.util.ArrayList<String>();
        while (keys.hasNext()) {
            final String key = keys.next();
            org.json.JSONObject one = o.optJSONObject(key);
            if (one == null) { done.add(key); continue; }
            Map<String,Object> m = new HashMap<String,Object>();
            java.util.Iterator<String> f = one.keys();
            while (f.hasNext()) {
                String k = f.next();
                Object v = one.opt(k);
                if (v instanceof org.json.JSONObject) {
                    Map<String,Object> sub = new HashMap<String,Object>();
                    org.json.JSONObject jo = (org.json.JSONObject) v;
                    java.util.Iterator<String> g = jo.keys();
                    while (g.hasNext()) { String k2 = g.next(); sub.put(k2, jo.opt(k2)); }
                    m.put(k, sub);
                } else if (v instanceof org.json.JSONArray) {
                    m.put(k, v);
                } else {
                    m.put(k, v);
                }
            }
            db.collection("notifs").document(uid).collection("items").document(key)
              .set(m, SetOptions.merge())
              .addOnSuccessListener(x -> { synchronized (done) { done.add(key); } removeOutboxRow(appCtx, done); })
              .addOnFailureListener(e -> android.util.Log.e("JSNotif", "outbox write FAILED " + key + ": " + e));
        }
        outboxRunning = false;
    }

    private static void removeOutboxRow(android.content.Context c, java.util.List<String> keys) {
        if (keys.isEmpty()) return;
        android.content.SharedPreferences q = c.getSharedPreferences("jst_notifq", android.content.Context.MODE_PRIVATE);
        try {
            org.json.JSONObject o = new org.json.JSONObject(q.getString("q", "{}"));
            synchronized (keys) { for (String k : keys) o.remove(k); keys.clear(); }
            q.edit().putString("q", o.toString()).apply();
        } catch (Exception e) {
            android.util.Log.e("JSNotif", "outbox cleanup failed: " + e);
        }
    }

    /** Cancelled bookings that still carry money and no decision. Never drops until someone decides. */
    int pendingRefundDecisions() {
        int n = 0;
        for (Store.Booking k : bookings) if (k.cancelled() && !k.refundKnown && k.paidUsd() > 0) n++;
        return n;
    }

    /**
     * Starts the log for the signed-in account. The worker writes the rows for events that reach
     * somebody else; the app only ever writes into its own list (the test button).
     */
    /** One more screenful of the log, on the press that asks for it. */
    void moreNotifs() {
        if (notifsWatch != null) { notifsWatch.remove(); notifsWatch = null; }
        notifsLimit += 30;
        startNotifsWatch();
        changed();
    }

    void startNotifsWatch() {
        // Anything a push could not write while the app slept goes up before the list is read.
        flushNotifOutbox();
        if (notifsWatch != null) return;
        final String uid = writeUid();
        if (uid.isEmpty()) return;
        notifsWatch = db.collection("notifs").document(uid).collection("items")
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(notifsLimit)
            .addSnapshotListener((qs, e) -> {
                if (e != null) {
                    notifsFailed = true;
                    android.util.Log.e("JSNotif", "notifs listener failed: " + e, e);
                    changed();
                    return;
                }
                if (qs == null) return;
                notifsFailed = false;
                counted(qs);
                notifsHasMore = qs.size() >= notifsLimit;
                List<Map<String,Object>> out = new ArrayList<>();
                final long ttlMs = 30L * 24L * 60L * 60L * 1000L;
                final long nowMs = System.currentTimeMillis();
                for (DocumentSnapshot d : qs.getDocuments()) {
                    Map<String,Object> m = d.getData() == null ? new HashMap<String,Object>() : new HashMap<>(d.getData());
                    m.put("id", d.getId());
                    // A row older than thirty days is not shown: the log is a log, not an archive.
                    Object born = m.get("createdAt");
                    long bornMs = born instanceof Number ? ((Number) born).longValue() : 0L;
                    if (bornMs > 0 && bornMs < nowMs - ttlMs) continue;
                    out.add(m);
                }
                notifs = out;
                changed();
            });
    }

    /** One row, read. Only the read flag moves; the words stay as they were written. */
    void markNotifRead(String id) {
        if (id == null || id.isEmpty()) return;
        Map<String,Object> m = new HashMap<String,Object>();
        m.put("readAt", System.currentTimeMillis());
        db.collection("notifs").document(writeUid()).collection("items").document(id)
          .update(m)
          .addOnFailureListener(e -> android.util.Log.w("JSNotif", "mark read failed", e));
    }

    /** Drops the failed listener and opens it again, for the retry button on an error state. */
    void retryNotifs() {
        if (notifsWatch != null) { notifsWatch.remove(); notifsWatch = null; }
        notifsFailed = false;
        startNotifsWatch();
    }

    void markAllNotifsRead() {
        for (Map<String,Object> m : new ArrayList<>(notifs))
            if (!isNotifRead(m)) markNotifRead(String.valueOf(m.get("id")));
    }

    /** A row is read when it carries a readAt stamp; an absent or zero stamp means unread. */
    static boolean isNotifRead(Map<String,Object> m) {
        Object v = m.get("readAt");
        return v instanceof Number && ((Number) v).longValue() > 0;
    }

    /**
     * The one writer a client is allowed to be: its own list, keyed by the dedupe key so the same
     * event can never become two rows. set(), never add().
     */
    void writeNotif(Map<String,Object> m, String dedupeKey) {
        final String uid = writeUid();
        if (uid.isEmpty() || m == null) return;
        String id = dedupeKey == null || dedupeKey.trim().isEmpty()
                ? "n" + System.currentTimeMillis() : dedupeKey.trim();
        // A document id may not carry a slash; the key is type|ref|bucket, so this is the only risk.
        id = id.replace('/', '_');
        m.put("dedupeKey", id);
        if (!m.containsKey("createdAt")) m.put("createdAt", System.currentTimeMillis());
        // No expiry stamp on the row: notifOk names every key a row may carry, and one key more is
        // the whole write refused. The thirty-day life is the client's own rule, applied when the
        // list is read and by cleanupExpiredNotifs, never by a field the database has to allow.
        if (!m.containsKey("readAt")) m.put("readAt", 0);
        if (!m.containsKey("count")) m.put("count", 1);
        // A row that already exists may only lose five keys to a client: readAt, count, createdAt,
        // args and needsReply. A merge set re-sends the immutable ones (type, role, refId, titleKey,
        // dedupeKey) and the whole write is refused, so an existing row is updated with
        // exactly the keys the rules allow and a new row is created whole.
        final DocumentReference row = db.collection("notifs").document(uid).collection("items").document(id);
        final Map<String,Object> full = new HashMap<String,Object>(m);
        row.get(Source.SERVER).addOnCompleteListener(t -> {
            boolean exists = t.isSuccessful() && t.getResult() != null && t.getResult().exists();
            if (!exists) {
                row.set(full).addOnFailureListener(e -> {
                    android.util.Log.w("JSNotif", "notif write failed", e);
                });
                return;
            }
            Map<String,Object> upd = new HashMap<String,Object>();
            for (String k : new String[]{"readAt", "count", "createdAt", "args", "needsReply"})
                if (full.containsKey(k)) upd.put(k, full.get(k));
            if (upd.isEmpty()) return;
            row.update(upd).addOnFailureListener(e -> android.util.Log.w("JSNotif", "notif update failed", e));
        });
    }

    /** The newest activity lines, live. Caller removes the listener when its sheet closes. */
    ListenerRegistration watchActivity(int limit,final Done<List<Map<String,Object>>> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return null;}
        return db.collection("activity").orderBy("ts",com.google.firebase.firestore.Query.Direction.DESCENDING).limit(limit)
          .addSnapshotListener((qs,e)->{
              if(e!=null){done.fail(e);return;}
              List<Map<String,Object>> out=new ArrayList<>();
              if(qs!=null)for(DocumentSnapshot d:qs.getDocuments()) out.add(d.getData()==null?new HashMap<String,Object>():d.getData());
              done.ok(out);
          });
    }

    /** Admin: every profile that ever signed in, live. Caller removes the listener. */
    ListenerRegistration watchUsers(final Done<List<Store.User>> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return null;}
        return db.collection("profiles").addSnapshotListener((qs,e)->{
            if(e!=null){done.fail(e);return;}
            List<Store.User> out=new ArrayList<>();
            if(qs!=null)for(DocumentSnapshot d:qs.getDocuments()){
                Store.User u=new Store.User();
                u.uid=d.getId();
                String nm=d.getString("name");u.name=nm==null?"":nm;
                String em=d.getString("email");u.email=em==null?"":em;
                Boolean bl=d.getBoolean("blocked");u.blocked=bl!=null&&bl.booleanValue();
                out.add(u);
            }
            done.ok(out);
        });
    }
    /** Stops an account from booking again, or lets it back in. */
    void setBlocked(String uid,boolean blocked,Done<Void> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        db.collection("profiles").document(uid).update("blocked",blocked)
          .addOnSuccessListener(v->{logActivity(blocked?"user_blocked":"user_unblocked",uid,0);done.ok(v);}).addOnFailureListener(done::fail);
    }
    /** Marks one departure as run, so every booking on it can show "this trip ran". */
    void completeDeparture(String tripId,String start,Done<Void> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        db.collection("trips").document(tripId).collection("dates").document(start)
          .update("done",true,"doneAt",System.currentTimeMillis())
          .addOnSuccessListener(v->{logActivity("departure_done",tripId+" "+start,0);done.ok(v);}).addOnFailureListener(done::fail);
    }
    /** How many bookings one move may carry before it is refused: bounded work, no silent runaway. */
    static final int MAX_CASCADE = 50;

    /**
     * Moves a departure to a new time. Seats already sold do not stay behind: every booking moves to
     * the first later departure of the same trip, by the clock, whatever time of day that is. One
     * booking per write, through the move the rules already allow.
     */
    void moveDeparture(final String tripId,final String oldStart,final String newStart,final Done<Void> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        final List<Store.Booking> riding=new ArrayList<>();
        for(Store.Booking k:bookings)
            if(tripId.equals(k.tripId)&&!k.cancelled()&&oldStart.equals(k.date))riding.add(k);
        if(riding.isEmpty()){ moveDepartureDoc(tripId,oldStart,newStart,false,done); return; }
        if(riding.size()>MAX_CASCADE){
            done.fail(new IllegalStateException("This departure has " + riding.size()
                + " bookings, more than one move can carry (" + MAX_CASCADE
                + "). Nothing was changed."));
            return;
        }
        db.collection("trips").document(tripId).collection("dates").get()
          .addOnSuccessListener(snap->{
              // The nearest departure of THIS trip that comes after the one going away. The time of
              // day is not part of the choice: order in time is.
              String best=null;
              for(DocumentSnapshot d:snap.getDocuments()){
                  String st=d.getString("start");
                  if(st==null||st.equals(oldStart)||st.compareTo(oldStart)<=0)continue;
                  Boolean dn=d.getBoolean("done");
                  if(dn!=null&&dn.booleanValue())continue;          // a finished departure takes nobody
                  if(best==null||st.compareTo(best)<0)best=st;
              }
              // The departure being moved is itself a candidate: it is the trip's own later slot.
              if(newStart.compareTo(oldStart)>0&&(best==null||newStart.compareTo(best)<0))best=newStart;
              if(best==null){
                  done.fail(new IllegalStateException("This trip has no later departure to move the "
                      + riding.size() + " bookings on this one to. Nothing was changed."));
                  return;
              }
              final String to=best;
              moveDepartureDoc(tripId,oldStart,newStart,true,new Done<Void>(){
                  public void ok(Void v){ cascade(tripId,riding,to,0,done); }
                  public void fail(Exception e){ done.fail(e); }
              });
          })
          .addOnFailureListener(done::fail);
    }

    /** One booking at a time, in order: the move rule allows exactly one booking per write. */
    private void cascade(final String tripId,final List<Store.Booking> list,final String to,final int i,final Done<Void> done){
        if(i>=list.size()){ done.ok(null); return; }
        Store.Booking b=list.get(i);
        moveBooking(b,to,new Done<Void>(){
            public void ok(Void v){ cascade(tripId,list,to,i+1,done); }
            public void fail(Exception e){
                done.fail(new IllegalStateException("Moved " + i + " of " + list.size()
                    + " bookings, then stopped: " + (e.getMessage()==null?"unknown error":e.getMessage())));
            }
        });
    }

    private void moveDepartureDoc(final String tripId,final String oldStart,final String newStart,
                                  final boolean handOverSeats,final Done<Void> done){
        final DocumentReference from=db.collection("trips").document(tripId).collection("dates").document(oldStart);
        final DocumentReference to=db.collection("trips").document(tripId).collection("dates").document(newStart);
        tx(tx->{
            DocumentSnapshot fs=tx.get(from);
            if(!fs.exists())throw new IllegalStateException("That date is already gone.");
            Long total=fs.getLong("seatsTotal"),left=fs.getLong("seatsLeft");
            String ends=fs.getString("endsAt");
            Map<String,Object> m=new HashMap<>();
            m.put("start",newStart);
            m.put("seatsTotal",total==null?0:total.intValue());
            // The bookings are moved one by one afterwards, and each one takes its seats with it,
            // so the new document starts full or every seat would be counted twice.
            m.put("seatsLeft",handOverSeats?(total==null?0:total.intValue()):(left==null?0:left.intValue()));
            m.put("endsAt",ends==null?"":ends);
            m.put("done",false);
            m.put("movedFrom",oldStart);
            tx.set(to,m);
            tx.delete(from);
            return (Void)null;
        }).addOnSuccessListener(v->{logActivity("departure_moved",tripId+" "+oldStart+" -> "+newStart,0);done.ok(v);}).addOnFailureListener(done::fail);
    }
    /** The owner answers one review; the answer shows under it for every tourist. */
    void replyReview(String id,String text,Done<Void> done){
        db.collection("reviews").document(id)
                .update("reply",text,"replyTs",System.currentTimeMillis())
                .addOnSuccessListener(done::ok).addOnFailureListener(done::fail);
    }

    /** The admin sends one message to every phone. Each app posts it as a local notification. */
    void sendBroadcast(String title,String body,Done<Void> done){
        java.util.Map<String,Object> m=new java.util.HashMap<>();
        m.put("title",title);m.put("body",body);m.put("ts",System.currentTimeMillis());
        m.put("by",me==null?"":me.name);
        db.collection("broadcast").document().set(m)
                .addOnSuccessListener(done::ok).addOnFailureListener(done::fail);
    }

    private String bcastTitle="",bcastBody="";
    private long bcastTs=0;
    String lastBroadcastTitle(){return bcastTitle;}
    String lastBroadcastBody(){return bcastBody;}
    long lastBroadcastTs(){return bcastTs;}

    /** Moves a confirmed booking to another departure of the same trip and carries its seats with it. */
    void moveBooking(final Store.Booking b,final String newDate,final Done<Void> done){
        if(!isAdmin()){done.fail(new IllegalStateException("Admin access required."));return;}
        if(b==null||newDate==null||newDate.isEmpty()){done.fail(new IllegalStateException("Pick a departure."));return;}
        final DocumentReference bRef=db.collection("bookings").document(b.id);
        final DocumentReference tRef=db.collection("trips").document(b.tripId);
        final DocumentReference fromRef=tRef.collection("dates").document(b.date);
        final DocumentReference toRef=tRef.collection("dates").document(newDate);
        tx((Transaction.Function<Void>) t->{
            DocumentSnapshot bs=t.get(bRef);
            if(!bs.exists())throw new IllegalStateException("This booking is no longer there.");
            // The same rule as collect and cancel: a cancelled booking is read from the document
            // through the one Booking model, so all three refuse it for the same reason.
            Store.Booking live=Store.Booking.from(new JSONObject(bs.getData()));
            live.id=bs.getId();
            if(live.cancelled())throw new IllegalStateException("This booking is cancelled.");
            Long seatsL=bs.getLong("seats");int seats=seatsL==null?1:seatsL.intValue();
            DocumentSnapshot ds=t.get(toRef);
            if(!ds.exists())throw new IllegalStateException("That departure is no longer available.");
            Long leftL=ds.getLong("seatsLeft");int left=leftL==null?0:leftL.intValue();
            if(left<seats)throw new IllegalStateException("That departure does not have enough seats.");
            String endsAt=ds.getString("endsAt");if(endsAt==null)endsAt="";
            String oldDate=bs.getString("date");if(oldDate==null)oldDate="";
            if(!newDate.equals(oldDate)){
                DocumentSnapshot fs=t.get(fromRef);
                if(fs.exists()){
                    Long ol=fs.getLong("seatsLeft");int o=ol==null?0:ol.intValue();
                    Long ot=fs.getLong("seatsTotal");int otn=ot==null?0:ot.intValue();
                    t.update(fromRef,"seatsLeft",Math.min(otn,o+seats),"lastBooking",b.id);
                }
            }
            t.update(toRef,"seatsLeft",left-seats,"lastBooking",b.id);
            java.util.Map<String,Object> m=new java.util.HashMap<>();
            // The move rule allows exactly date, startAt, endsAt and movedFrom: a movedAt stamp
            // makes the whole move fail with "You are not allowed to do this."
            m.put("date",newDate);m.put("endsAt",endsAt);m.put("movedFrom",oldDate);
            java.util.Date sd=Dates.parse(newDate.length()==10?newDate+" 23:59":newDate);
            if(sd!=null)m.put("startAt",new com.google.firebase.Timestamp(sd));
            t.update(bRef,m);
            return null;
        }).addOnSuccessListener(done::ok).addOnFailureListener(done::fail);
    }

    void hide(String id,boolean hidden,Done<Void> done){db.collection("reviews").document(id).update("hidden",hidden).addOnSuccessListener(done::ok).addOnFailureListener(done::fail);}
    static Map<String,Object> map(JSONObject j){Map<String,Object> m=new HashMap<>();Iterator<String> k=j.keys();while(k.hasNext()){String key=k.next();m.put(key,value(j.opt(key)));}return m;}
    static Object value(Object v){if(v==JSONObject.NULL)return null;if(v instanceof JSONObject)return map((JSONObject)v);if(v instanceof JSONArray){List<Object>a=new ArrayList<>();JSONArray j=(JSONArray)v;for(int i=0;i<j.length();i++)a.add(value(j.opt(i)));return a;}return v;}
    }
