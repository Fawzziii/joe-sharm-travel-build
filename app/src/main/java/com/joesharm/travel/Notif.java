package com.joesharm.travel;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;

/**
 * Local notifications. There is no server push on the free plan: these fire on the
 * device from the app's own Firestore listeners, so they arrive while the app is
 * installed and the listener is live, with no paid service.
 * One channel per event type, because a channel's sound is fixed once the channel is
 * created: a new booking, a new review and a cancellation each get their own short sound.
 * The status-bar icon is the app logo silhouette, not the ship.
 */
final class Notif {

    static final String CH_BOOKING = "jst_booking";
    static final String CH_REVIEW = "jst_review";
    static final String CH_CANCEL = "jst_cancel";
    /** Silent low channel for the group summary, so the summary never plays a second sound. */
    static final String CH_MISC = "jst_misc";
    static final String GROUP = "jst_bookings";
    static final int SUMMARY_ID = 1000;

    static void init(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        channel(c, nm, CH_BOOKING, "Joe Sharm: bookings", R.raw.snd_booking);
        channel(c, nm, CH_REVIEW, "Joe Sharm: reviews", R.raw.snd_review);
        channel(c, nm, CH_CANCEL, "Joe Sharm: cancellations", R.raw.snd_cancel);
        if (nm.getNotificationChannel(CH_MISC) == null) {
            nm.createNotificationChannel(new NotificationChannel(
                    CH_MISC, "Joe Sharm Travel", NotificationManager.IMPORTANCE_LOW));
        }
    }

    private static void channel(Context c, NotificationManager nm, String id, String label, int sound) {
        if (nm.getNotificationChannel(id) != null) return;
        NotificationChannel ch = new NotificationChannel(id, label, NotificationManager.IMPORTANCE_DEFAULT);
        ch.setSound(soundUri(c, sound), new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
        nm.createNotificationChannel(ch);
    }

    static Uri soundUri(Context c, int raw) {
        return Uri.parse("android.resource://" + c.getPackageName() + "/" + raw);
    }

    static int soundFor(String channelId) {
        if (CH_REVIEW.equals(channelId)) return R.raw.snd_review;
        if (CH_CANCEL.equals(channelId)) return R.raw.snd_cancel;
        return R.raw.snd_booking;
    }

    /** Android 13+ needs the runtime notification permission; older versions always may post. */
    static boolean canPost(Context c) {
        return Build.VERSION.SDK_INT < 33
                || c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
    }

    static android.graphics.Bitmap large(Context c) {
        try { return android.graphics.BitmapFactory.decodeResource(c.getResources(), R.drawable.ic_launcher); }
        catch (Throwable e) { return null; }
    }

    /** A tap brings the running app forward instead of building a second copy of it. */
    static PendingIntent openApp(Context c) { return openApp(c, null, 0); }

    /**
     * One PendingIntent per notification, carrying the booking it is about. Two notifications must
     * never share a request code, or the newer extras would overwrite the older notification's target.
     */
    static PendingIntent openApp(Context c, android.os.Bundle extras, int req) {
        Intent i = new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (extras != null) i.putExtras(extras);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(c, req, i, flags);
    }

    /** Per-type master switch from the notification settings card; every type starts on. */
    static boolean enabled(Context c, String channelId) {
        return c.getSharedPreferences("jst", Context.MODE_PRIVATE).getBoolean("notif_" + channelId, true);
    }

    static void post(Context c, String title, String body, int id, String channelId) {
        post(c, title, body, id, channelId, null);
    }

    /** extras carries jst_bk / jst_date so a tap lands on that booking, not just the home tab. */
    static void post(Context c, String title, String body, int id, String channelId, android.os.Bundle extras) {
        boolean cp = canPost(c), en = enabled(c, channelId);
        android.util.Log.e("JSPush", "Notif.post channel=" + channelId + " canPost=" + cp + " enabled=" + en);
        if (!cp) return;
        if (!en) return;
        init(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) { android.util.Log.e("JSPush", "Notif.post SKIP: nm null"); return; }
        android.app.Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new android.app.Notification.Builder(c, channelId)
                : new android.app.Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat_logo).setLargeIcon(large(c))
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(openApp(c, extras, id))
                .setGroup(GROUP)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true);
        if (Build.VERSION.SDK_INT < 26) b.setSound(soundUri(c, soundFor(channelId)));
        nm.notify(id, b.build());
        android.util.Log.e("JSPush", "Notif.post notify() done id=" + id);
        // The group summary keeps many notifications collapsed under one heading. It sits on
        // the silent channel so the collapse never plays a second sound.
        android.app.Notification.Builder sum = Build.VERSION.SDK_INT >= 26
                ? new android.app.Notification.Builder(c, CH_MISC)
                : new android.app.Notification.Builder(c);
        sum.setSmallIcon(R.drawable.ic_stat_logo).setLargeIcon(large(c)).setContentTitle("Joe Sharm Travel")
                .setContentIntent(openApp(c)).setGroup(GROUP)
                .setGroupSummary(true).setAutoCancel(true);
        nm.notify(SUMMARY_ID, sum.build());
    }
}

