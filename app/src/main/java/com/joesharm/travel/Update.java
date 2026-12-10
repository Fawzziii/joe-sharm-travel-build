package com.joesharm.travel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.remoteconfig.FirebaseRemoteConfig;
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings;

/**
 * Update check driven by Remote Config, not Play In-App Update: the demo APK is
 * sideloaded, and the Play API only answers for apps installed from Play.
 *
 * Remote Config keys:
 *   latest_version  (number) build number of the newest published APK
 *   update_url      (string) direct link to that APK
 *   force_update    (bool)   true blocks the app until it is updated
 *
 * Everything here runs off the main thread, swallows every failure, and never
 * delays the first screen. A dead network must look exactly like "no update".
 */
final class Update {
    interface Ready { void show(int latest, String url, boolean force); }

    private Update() {}

    static FirebaseApp app(Context c) {
        try { return FirebaseApp.getInstance("joe-sharm"); }
        catch (IllegalStateException absent) {
            return FirebaseApp.initializeApp(c, new FirebaseOptions.Builder()
                .setApplicationId(ClientConfig.APP_ID).setApiKey(ClientConfig.API_KEY)
                .setProjectId("joe-sharm-travel-demo").build(), "joe-sharm");
        }
    }

    static void check(Context c, int current, Ready ready) {
        try {
            FirebaseRemoteConfig rc = FirebaseRemoteConfig.getInstance(app(c));
            rc.setConfigSettingsAsync(new FirebaseRemoteConfigSettings.Builder()
                .setMinimumFetchIntervalInSeconds(3600).build());
            rc.fetchAndActivate().addOnCompleteListener(t -> {
                if (!t.isSuccessful()) return;
                int latest = (int) rc.getLong("latest_version");
                String url = rc.getString("update_url");
                boolean force = rc.getBoolean("force_update");
                if (latest > current && url != null && !url.trim().isEmpty()) ready.show(latest, url.trim(), force);
            });
        } catch (Throwable ignored) {}
    }

    /** Title and body in the four app languages. lang is "en", "ru", "it" or "ar". */
    static void dialog(final Activity a, final String url, final boolean force, String lang) {
        if (a == null || a.isFinishing()) return;
        String title, body, go, later;
        if ("ru".equals(lang)) {
            title = "Доступно обновление"; body = force ? "Установите новую версию, чтобы продолжить." : "Доступна новая версия приложения.";
            go = "Обновить"; later = "Позже";
        } else if ("it".equals(lang)) {
            title = "Aggiornamento disponibile"; body = force ? "Installa la nuova versione per continuare." : "È disponibile una nuova versione dell'app.";
            go = "Aggiorna"; later = "Dopo";
        } else if ("ar".equals(lang)) {
            title = "في تحديث جديد"; body = force ? "نزّل النسخة الجديدة عشان تكمل." : "فيه نسخة جديدة من التطبيق.";
            go = "تحديث"; later = "بعدين";
        } else {
            title = "Update available"; body = force ? "Install the new version to continue." : "A new version of the app is available.";
            go = "Update"; later = "Later";
        }
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(title).setMessage(body)
            .setCancelable(!force)
            .setPositiveButton(go, (d, w) -> {
                try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Throwable ignored) {}
                if (force) a.finish();
            });
        if (!force) b.setNegativeButton(later, null);
        b.show();
    }
}

