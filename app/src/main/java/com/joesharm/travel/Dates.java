package com.joesharm.travel;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Turns stored trip date-time strings ("yyyy-MM-dd HH:mm") into a readable form per language. */
public class Dates {
    public static String fmt(String iso, String lang) {
        if (iso == null) return "";
        String s = iso.trim();
        if (s.isEmpty()) return "";
        Date d = parse(s);
        if (d == null) return s;
        String pat;
        Locale loc;
        if ("ru".equals(lang)) { pat = "EEE, d MMM \u00b7 H:mm"; loc = new Locale("ru"); }
        else if ("it".equals(lang)) { pat = "EEE, d MMM \u00b7 H:mm"; loc = Locale.ITALIAN; }
        else if ("ar".equals(lang)) { pat = "EEE\u060c d MMMM \u00b7 h:mm a"; loc = Locale.forLanguageTag("ar-u-nu-latn"); }
        else { pat = "EEE, d MMM \u00b7 h:mm a"; loc = Locale.ENGLISH; }
        return withYear(new SimpleDateFormat(pat, loc).format(d), d);
    }

    /** A date in another year says so: "Mon, 14 Dec 2027" is never mistaken for this year's date. */
    static String withYear(String out, Date d) {
        java.util.Calendar now = java.util.Calendar.getInstance();
        java.util.Calendar then = java.util.Calendar.getInstance();
        then.setTime(d);
        if (then.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR)) return out;
        return out + " " + new java.text.SimpleDateFormat("yyyy", java.util.Locale.US).format(d);
    }

    /** Formats a stored date-only string ("yyyy-MM-dd") without a time. */
    public static String day(String iso, String lang) {
        if (iso == null) return "";
        String s = iso.trim();
        if (s.isEmpty()) return "";
        Date d = parse(s);
        if (d == null) return s;
        String pat;
        Locale loc;
        if ("ru".equals(lang)) { pat = "d MMM yyyy"; loc = new Locale("ru"); }
        else if ("it".equals(lang)) { pat = "d MMM yyyy"; loc = Locale.ITALIAN; }
        else if ("ar".equals(lang)) { pat = "d MMMM yyyy"; loc = Locale.forLanguageTag("ar-u-nu-latn"); }
        else { pat = "d MMM yyyy"; loc = Locale.ENGLISH; }
        return new SimpleDateFormat(pat, loc).format(d);
    }

    /** A day heading: the weekday and the date, never a time. "Wed, 16 Dec" / "الأربعاء 16 ديسمبر". */
    public static String dayHead(String iso, String lang) {
        if (iso == null) return "";
        String s = iso.trim();
        if (s.isEmpty()) return "";
        Date d = parse(s);
        if (d == null) return s;
        String pat; Locale loc;
        if ("ru".equals(lang)) { pat = "EEE, d MMM"; loc = new Locale("ru"); }
        else if ("it".equals(lang)) { pat = "EEE, d MMM"; loc = Locale.ITALIAN; }
        else if ("ar".equals(lang)) { pat = "EEEE d MMMM"; loc = Locale.forLanguageTag("ar-u-nu-latn"); }
        else { pat = "EEE, d MMM"; loc = Locale.ENGLISH; }
        return new SimpleDateFormat(pat, loc).format(d);
    }

    public static String fmt(String iso) { return fmt(iso, "en"); }

    /**
     * The zone epoch timestamps are read in. The desk works to Sharm time whatever its phone is set
     * to, and a departure time is stored as Sharm wall-clock, so a payment at 9:58 PM must not read
     * 7:58 PM because the phone is on UTC. Guests keep their own device zone.
     * Held per thread: the push service formats on its own thread and must not inherit the desk's.
     */
    private static final ThreadLocal<java.util.TimeZone> DISPLAY = new ThreadLocal<java.util.TimeZone>();

    /** Pin the zone epoch timestamps are shown in, or null for the device's own. */
    public static void setDisplayZone(String id) {
        DISPLAY.set(id == null ? null : java.util.TimeZone.getTimeZone(id));
    }


    /** The zone a new formatter must use, or null for the device default. */
    static java.util.TimeZone displayZone() { return DISPLAY.get(); }


    /** Formats an epoch-millis timestamp ("d MMM · h:mm a") per language, for payment history. */
    public static String ts(long millis, String lang) {
        String pat; Locale loc;
        if ("ru".equals(lang)) { pat = "d MMM \u00b7 H:mm"; loc = new Locale("ru"); }
        else if ("it".equals(lang)) { pat = "d MMM \u00b7 H:mm"; loc = Locale.ITALIAN; }
        else if ("ar".equals(lang)) { pat = "d MMMM \u00b7 h:mm a"; loc = Locale.forLanguageTag("ar-u-nu-latn"); }
        else { pat = "d MMM \u00b7 h:mm a"; loc = Locale.ENGLISH; }
        SimpleDateFormat f = new SimpleDateFormat(pat, loc);
        java.util.TimeZone z = DISPLAY.get();
        if (z != null) f.setTimeZone(z);
        return f.format(new Date(millis));
    }

    static Date parse(String s) {
        String[] pats = {"yyyy-MM-dd HH:mm", "yyyy-MM-dd"};
        for (String p : pats) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(p, Locale.US);
                f.setLenient(false);
                return f.parse(s);
            } catch (Exception ignored) { }
        }
        return null;
    }

    /** Formats a stored "HH:mm" time of day for the given language. */
    public static String time(String hm, String lang) {
        if (hm == null || hm.trim().isEmpty()) return "";
        Date d = parse("2000-01-01 " + hm.trim());
        if (d == null) return hm;
        String pat; Locale loc;
        if ("ru".equals(lang)) { pat = "H:mm"; loc = new Locale("ru"); }
        else if ("it".equals(lang)) { pat = "H:mm"; loc = Locale.ITALIAN; }
        else if ("ar".equals(lang)) { pat = "h:mm a"; loc = Locale.forLanguageTag("ar-u-nu-latn"); }
        else { pat = "h:mm a"; loc = Locale.ENGLISH; }
        return new SimpleDateFormat(pat, loc).format(d);
    }
}

