package com.joesharm.travel;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;

/**
 * Registers this device for closed-app push, for a tourist or an admin. Everything here is lazy
 * and off the main path: it starts several seconds after the first screen, once per process, only
 * for a signed-in user, and any failure is ignored. It adds no listener and never blocks a render.
 */
final class Push {
    private static boolean started;
    private static boolean adminSent;

    static void maybe(final Context ctx, final CloudStore cloud) {
        if (cloud == null || !cloud.signedIn()) return;
        // The role arrives with the user document, so an admin can be recognised after the first
        // render: keep offering until this role's tokens are up, then stop for this process.
        if (started && (!cloud.isAdmin() || adminSent)) return;
        started = true;
        final Context c = ctx.getApplicationContext();
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { public void run() {
            Thread t = new Thread(new Runnable() { public void run() { register(c, cloud); } }, "push-register");
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
        } }, 6000);
    }

    private static void register(final Context c, final CloudStore cloud) {
        try {
            FirebaseApp def;
            try { def = FirebaseApp.getInstance(); }
            catch (IllegalStateException absent) {
                def = FirebaseApp.initializeApp(c, new FirebaseOptions.Builder()
                        .setApplicationId(ClientConfig.APP_ID).setApiKey(ClientConfig.API_KEY)
                        .setProjectId("joe-sharm-travel-demo").setGcmSenderId("135256327080").build());
            }
            final android.content.SharedPreferences sp = c.getSharedPreferences("jst", Context.MODE_PRIVATE);
            // Diagnostics: log exactly what the running app sees, so a registration failure names its cause.
            try {
                android.util.Log.e("JSPush", "opts appId=" + def.getOptions().getApplicationId()
                        + " sender=" + def.getOptions().getGcmSenderId()
                        + " project=" + def.getOptions().getProjectId()
                        + " name=" + def.getName());
            } catch (Throwable t) { android.util.Log.e("JSPush", "opts failed: " + t); }
            try {
                com.google.firebase.installations.FirebaseInstallations.getInstance().getId()
                        .addOnCompleteListener(fis -> {
                            if (fis.isSuccessful()) {
                                android.util.Log.e("JSPush", "fis id ok len=" + (fis.getResult() == null ? -1 : fis.getResult().length()));
                            } else {
                                android.util.Log.e("JSPush", "fis id FAILED: " + fis.getException());
                                Throwable k = fis.getException();
                                for (int i = 0; k != null && i < 6; i++) {
                                    android.util.Log.e("JSPush", "  fis cause[" + i + "] " + k.getClass().getName() + ": " + k.getMessage());
                                    k = k.getCause();
                                }
                            }
                        });
            } catch (Throwable t) { android.util.Log.e("JSPush", "fis call failed: " + t); }
            FirebaseMessaging.getInstance().getToken().addOnCompleteListener(task -> {
                try {
                    if (!task.isSuccessful() || task.getResult() == null) {
                        android.util.Log.e("JSPush", "getToken FAILED: " + task.getException());
                        Throwable k = task.getException();
                        for (int i = 0; k != null && i < 6; i++) {
                            android.util.Log.e("JSPush", "  token cause[" + i + "] " + k.getClass().getName() + ": " + k.getMessage());
                            k = k.getCause();
                        }
                        return;
                    }
                    android.util.Log.e("JSPush", "token ok len=" + task.getResult().length());
                    String tok = task.getResult();
                    android.util.Log.e("JSPush", "TOKEN=" + tok);
                    final String lang = sp.getString("lang", "en");
                    Runnable saved = () -> sp.edit().putString("fcm_sent", tok).apply();
                    // Upload on every launch. Skipping when the token looked unchanged left a device
                    // with no token on the server for good whenever the collection was cleared, or
                    // whenever the user write landed and the admin write did not. The document id is
                    // derived from uid + token, so this is one idempotent write per launch.
                    // Tourists are reached by userTokens; admins keep adminTokens for the shared events.
                    cloud.saveUserToken(tok, lang, saved);
                    if (cloud.isAdmin()) {
                        cloud.saveAdminToken(tok, () -> {
                            adminSent = true;
                            sp.edit().putString("fcm_admin_sent", tok).apply();
                        });
                    }
                } catch (Throwable ignore) { }
            });
        } catch (Throwable ignore) { }
    }
}

