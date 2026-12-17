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
 * Local notifications: these fire on the phone while the app is running. Closed-app push is
 * sent by the Cloudflare worker jsv-notifier and arrives through PushService, not here. These
 * device from the app's own Firestore listeners, so they arrive while the app is
 * installed and the listener is live, with no paid service.
 *
 * The channels are the v2 ids: a channel's importance and sound are frozen once it exists, so the
 * first channels (IMPORTANCE_DEFAULT) could never become a heads-up banner with sound. The v2
 * channels are IMPORTANCE_HIGH, each with its own soft sound, vibration and a public lock screen,
 * and the old low channels are deleted so nothing can fall back to them.
 */
final class Notif {

    static final String CH_BOOKING = "jst_booking_v2";
    static final String CH_REVIEW = "jst_review_v2";
    static final String CH_CANCEL = "jst_cancel_v2";
    /** A reminder to rate a trip: quiet on purpose, it is never urgent. */
    static final String CH_NUDGE = "jst_nudge_v1";
    /** One message the owner sends to every phone. */
    static final String CH_NEWS = "jst_news_v1";
    /** Silent low channel for the group summary, so the summary never plays a second sound. */
    static final String CH_MISC = "jst_misc";
    static final String GROUP = "jst_bookings";
    static final int SUMMARY_ID = 1000;
    /** The channels that shipped first; kept only so init can delete them. */
    private static final String[] OLD = {"jst_booking", "jst_review", "jst_cancel"};

    static void init(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        for (String old : OLD) {
            try { nm.deleteNotificationChannel(old); } catch (Throwable ignore) { }
        }
        channel(c, nm, CH_BOOKING, "Joe Sharm: bookings", R.raw.snd_new_booking);
        channel(c, nm, CH_REVIEW, "Joe Sharm: reviews", R.raw.snd_new_review);
        channel(c, nm, CH_CANCEL, "Joe Sharm: cancellations", R.raw.snd_cancel_booking);
        channel(c, nm, CH_NEWS, "Joe Sharm: news", R.raw.snd_new_booking);
        channel(c, nm, CH_NUDGE, "Joe Sharm: rate your trip", R.raw.snd_new_review);
        if (nm.getNotificationChannel(CH_MISC) == null) {
            nm.createNotificationChannel(new NotificationChannel(
                    CH_MISC, "Joe Sharm Travel", NotificationManager.IMPORTANCE_LOW));
        }
    }

    /** One high-importance channel per event type: heads-up banner, its own sound, vibration, public. */
    private static void channel(Context c, NotificationManager nm, String id, String label, int sound) {
        if (nm.getNotificationChannel(id) != null) return;
        NotificationChannel ch = new NotificationChannel(id, label, NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(label);
        ch.setSound(soundUri(c, sound), new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        ch.enableVibration(true);
        ch.setVibrationPattern(new long[]{0, 220, 160, 220});
        ch.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
        ch.setShowBadge(true);
        nm.createNotificationChannel(ch);
    }

    static Uri soundUri(Context c, int raw) {
        return Uri.parse("android.resource://" + c.getPackageName() + "/" + raw);
    }

    /** New booking, new review and a cancellation each keep their own sound. */
    static int soundFor(String channelId) {
        if (CH_REVIEW.equals(channelId)) return R.raw.snd_new_review;
        if (CH_CANCEL.equals(channelId)) return R.raw.snd_cancel_booking;
        if (CH_NUDGE.equals(channelId)) return R.raw.snd_new_review;
        return R.raw.snd_new_booking;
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
        post(c, title, body, id, channelId, null, true);
    }

    static void post(Context c, String title, String body, int id, String channelId, android.os.Bundle extras) {
        post(c, title, body, id, channelId, extras, true);
    }

    /**
     * grouped=false posts a notification that stands on its own: no group, no summary card over it.
     * A group summary collapses every member into ONE line in the shade, which is right for a day
     * of bookings and wrong for a row of samples somebody is counting.
     */
    static void post(Context c, String title, String body, int id, String channelId,
                     android.os.Bundle extras, boolean grouped) {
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
                .setStyle(new android.app.Notification.BigTextStyle().bigText(body))
                .setContentIntent(openApp(c, extras, id))
                .setCategory(android.app.Notification.CATEGORY_EVENT)
                .setColor(0xFF0A1F33)
                .setVisibility(android.app.Notification.VISIBILITY_PUBLIC)
                .setShowWhen(true)
                .setAutoCancel(true);
        if (grouped) b.setGroup(GROUP);
        if (Build.VERSION.SDK_INT < 26) {
            b.setPriority(android.app.Notification.PRIORITY_HIGH)
                    .setDefaults(android.app.Notification.DEFAULT_SOUND
                            | android.app.Notification.DEFAULT_VIBRATE
                            | android.app.Notification.DEFAULT_LIGHTS)
                    .setSound(soundUri(c, soundFor(channelId)));
        }
        nm.notify(id, b.build());
        android.util.Log.e("JSPush", "Notif.post notify() done id=" + id + " grouped=" + grouped);
        if (!grouped) return;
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
