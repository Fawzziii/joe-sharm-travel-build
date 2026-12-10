package com.joesharm.travel;

import android.content.Context;

/** Keeps the last uncaught crash, so a restart on the owner's phone can name its own cause. */
final class Crash {
    private static boolean installed;

    static void install(final Context c) {
        if (installed) return;
        installed = true;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringBuilder sb = new StringBuilder();
                    sb.append(e.getClass().getSimpleName()).append(": ").append(e.getMessage())
                            .append(" @").append(t.getName());
                    StackTraceElement[] st = e.getStackTrace();
                    for (int i = 0; i < st.length && i < 3; i++) sb.append(" | ").append(st[i]);
                    String s = sb.toString();
                    if (s.length() > 400) s = s.substring(0, 400);
                    android.util.Log.e("JSCrash", s);
                    c.getSharedPreferences("jst", Context.MODE_PRIVATE).edit()
                            .putString("last_crash", s).apply();
                } catch (Throwable ignore) { }
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
    }
}
