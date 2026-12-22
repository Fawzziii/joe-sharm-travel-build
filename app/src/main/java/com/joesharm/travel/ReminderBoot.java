package com.joesharm.travel;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * The phone restarted, and the system dropped every alarm with it. This puts the booking reminders
 * back from the records Reminder kept, so a reminder still arrives after a restart.
 */
public class ReminderBoot extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        try {
            if (c.getSharedPreferences("jst", Context.MODE_PRIVATE).getBoolean("reminders", true)) {
                Reminder.rearm(c);
            }
        } catch (Exception e) { android.util.Log.w("JSReminder", "reminders were not re-armed after boot", e); }
    }
}
