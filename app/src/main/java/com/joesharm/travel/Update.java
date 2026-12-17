package com.joesharm.travel;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;

/**
 * The update gate. One source: the admin sets the numbers in settings/config, and this compares the
 * build it is running against them. Nothing here reads the network on its own, nothing is cached in
 * a second place, and a gate that has not been read is no gate at all: a missing document, a failed
 * read or a dropped connection leaves the app open. Locking everybody out because a read failed is
 * worse than one more day on an old build.
 *
 * The download link is built here from the version name the admin typed. There is no link field
 * anywhere in the app, so nobody can repoint it at their own APK.
 */
final class Update {
    private static final String BASE =
            "https://github.com/Fawzziii/joe-sharm-travel-build/releases/download/v";
    private static final String FILE = "JoeSharm-Travel-";

    private Update() { }

    /** The release page for a version name like "1.75". */
    static String url(String name) {
        if (name == null || name.trim().isEmpty()) return "";
        String v = name.trim();
        return BASE + v + "/" + FILE + v + ".apk";
    }

    /**
     * Shows the gate when this build is older than the oldest one still allowed. Nothing happens
     * until the settings have been read at least once.
     */
    static void gate(final Activity a, final CloudStore cloud, final String lang, final String support) {
        if (a == null || a.isFinishing() || cloud == null) return;
        if (!cloud.configLoaded()) return;
        int min = cloud.minVersionCode();
        if (min <= 0) return;
        if (BuildConfig.VERSION_CODE >= min) return;
        show(a, url(cloud.latestVersionName()), cloud.updateNote(), lang, support);
    }

    /** The dialog: title, the note the admin wrote, the download, and always a way to reach a human. */
    static void show(final Activity a, final String url, final String note, final String lang, final String support) {
        if (a == null || a.isFinishing()) return;
        String title, body, go, call;
        if ("ru".equals(lang)) {
            title = "\u041d\u0443\u0436\u043d\u043e \u043e\u0431\u043d\u043e\u0432\u0438\u0442\u044c \u043f\u0440\u0438\u043b\u043e\u0436\u0435\u043d\u0438\u0435";
            body = "\u0423\u0441\u0442\u0430\u043d\u043e\u0432\u0438\u0442\u0435 \u043d\u043e\u0432\u0443\u044e \u0432\u0435\u0440\u0441\u0438\u044e, \u0447\u0442\u043e\u0431\u044b \u043f\u0440\u043e\u0434\u043e\u043b\u0436\u0438\u0442\u044c.";
            go = "\u041e\u0431\u043d\u043e\u0432\u0438\u0442\u044c"; call = "\u041f\u043e\u0437\u0432\u043e\u043d\u0438\u0442\u044c \u0432 \u043f\u043e\u0434\u0434\u0435\u0440\u0436\u043a\u0443";
        } else if ("it".equals(lang)) {
            title = "Aggiorna l'app"; body = "Installa la nuova versione per continuare.";
            go = "Aggiorna"; call = "Chiama l'assistenza";
        } else if ("ar".equals(lang)) {
            title = "\u0644\u0627\u0632\u0645 \u062a\u062d\u062f\u064a\u062b \u0627\u0644\u062a\u0637\u0628\u064a\u0642";
            body = "\u0646\u0632\u0651\u0644 \u0627\u0644\u0646\u0633\u062e\u0629 \u0627\u0644\u062c\u062f\u064a\u062f\u0629 \u0639\u0634\u0627\u0646 \u062a\u0643\u0645\u0644.";
            go = "\u062a\u062d\u062f\u064a\u062b"; call = "\u0643\u0644\u0651\u0645 \u0627\u0644\u062f\u0639\u0645";
        } else {
            title = "Update required"; body = "Install the new version to continue.";
            go = "Update"; call = "Call support";
        }
        String msg = body + ((note == null || note.trim().isEmpty()) ? "" : "\n\n" + note.trim());
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(title).setMessage(msg)
                .setCancelable(false)
                .setPositiveButton(go, (d, w) -> {
                    try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Throwable ignored) { }
                    a.finish();
                });
        // There is always a way to reach a person: if the link 404s, this is the only door left.
        if (support != null && !support.trim().isEmpty()) {
            final String phone = support.trim();
            b.setNeutralButton(call, (d, w) -> {
                try { a.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone))); } catch (Throwable ignored) { }
            });
        }
        b.show();
    }
}
