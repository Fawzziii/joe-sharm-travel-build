package com.joesharm.travel;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Turns stored trip date-time strings ("yyyy-MM-dd HH:mm") into a readable form per language.
 * Each run of the line carries its own isolate, so a year never joins the hour digits and the
 * clock keeps one order in every language.
 */
public class Dates {
    public static String fmt(String iso, String lang) {
        if (iso == null) return "";
        String s = iso.trim();
        if (s.isEmpty()) return "";
        Date d = parse(s);
        if (d == null) return s;
        String pat;
        Locale loc;
        boolean clock24;
        if ("ru".equals(lang)) { pat = "EEE, d MMM yyyy"; loc = new Locale("ru"); clock24 = true; }
        else if ("it".equals(lang)) { pat = "EEE, d MMM yyyy"; loc = Locale.ITALIAN; clock24 = true; }
        else if ("ar".equals(lang)) { pat = "EEE\u060c d MMMM yyyy"; loc = Locale.forLanguageTag("ar-u-nu-latn"); clock24 = false; }
        else { pat = "EEE, d MMM yyyy"; loc = Locale.ENGLISH; clock24 = false; }
        // 192-AR-15: the year is part of the pattern in every language, never appended afterwards.
        // Replacing "MMM" with "MMM yyyy" inside the Arabic "d MMMM" left the last M standing and
        // printed the month number after the year ("7 \u064a\u0646\u0627\u064a\u0631 20271"); hiding the year
        // when it matched the current one is what dropped it from the confirmation screen.
        String day = new SimpleDateFormat(pat, loc).format(d);
        // The clock is built the same way as Dates.time(): the digits in one isolate, then the
        // marker, so the Arabic am/pm never jumps to the other side of the number.
        String clockNum = new SimpleDateFormat(clock24 ? "H:mm" : "h:mm", loc).format(d);
        if (clock24) return day + " \u00b7 " + "\u2066" + clockNum + "\u2069";
        String marker = new SimpleDateFormat("a", loc).format(d);
        // 192-AR-16 (Muse, 1.95): the marker stays OUTSIDE the isolate. A right-to-left line then
        // puts it to the left of the digits - "\u0645 5:30", which is the Arabic order. Wrapping the marker
        // inside the isolate forced "5:30 \u0645", the shape she marked as broken.
        return day + " \u00b7 " + "\u2066" + clockNum + "\u2069" + "\u00A0" + marker;
    }


    /**
     * The date in three separate strings: weekday, day+month+year, and the clock. One string let the
     * year merge into the clock digits ("20271"), so the caller puts each part in its own view and
     * the layout direction does the ordering.
     */
    public static String[] parts(String iso, String lang) {
        Date d = parse(iso);
        if (d == null) return new String[]{"", iso == null ? "" : iso, ""};
        Locale loc;
        String dayPat, datePat;
        if ("ru".equals(lang)) { loc = new Locale("ru"); dayPat = "EEE"; datePat = "d MMM"; }
        else if ("it".equals(lang)) { loc = Locale.ITALIAN; dayPat = "EEE"; datePat = "d MMM"; }
        else if ("ar".equals(lang)) { loc = Locale.forLanguageTag("ar-u-nu-latn"); dayPat = "EEE"; datePat = "d MMMM"; }
        else { loc = Locale.ENGLISH; dayPat = "EEE"; datePat = "d MMM"; }
        datePat = datePat + " yyyy";
        String weekday = new SimpleDateFormat(dayPat, loc).format(d);
        String day = new SimpleDateFormat(datePat, loc).format(d);
        String clock = time(new SimpleDateFormat("HH:mm", Locale.US).format(d), lang);
        return new String[]{weekday, day, clock};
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

    /** A day heading: the weekday and the date with its year, never a time. "Wed, 16 Dec 2026". */
    public static String dayHead(String iso, String lang) {
        if (iso == null) return "";
        String s = iso.trim();
        if (s.isEmpty()) return "";
        Date d = parse(s);
        if (d == null) return s;
        String pat; Locale loc;
        if ("ru".equals(lang)) { pat = "EEE, d MMM yyyy"; loc = new Locale("ru"); }
        else if ("it".equals(lang)) { pat = "EEE, d MMM yyyy"; loc = Locale.ITALIAN; }
        else if ("ar".equals(lang)) { pat = "EEEE d MMMM yyyy"; loc = Locale.forLanguageTag("ar-u-nu-latn"); }
        else { pat = "EEE, d MMM yyyy"; loc = Locale.ENGLISH; }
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


    /** Formats an epoch-millis timestamp ("d MMM yyyy · h:mm a") per language, for payment history. */
    public static String ts(long millis, String lang) {
        String pat; Locale loc;
        if ("ru".equals(lang)) { pat = "d MMM yyyy \u00b7 H:mm"; loc = new Locale("ru"); }
        else if ("it".equals(lang)) { pat = "d MMM yyyy \u00b7 H:mm"; loc = Locale.ITALIAN; }
        else if ("ar".equals(lang)) { pat = "d MMMM yyyy \u00b7 h:mm a"; loc = Locale.forLanguageTag("ar-u-nu-latn"); }
        else { pat = "d MMM yyyy \u00b7 h:mm a"; loc = Locale.ENGLISH; }
        SimpleDateFormat f = new SimpleDateFormat(pat, loc);
        java.util.TimeZone z = DISPLAY.get();
        if (z != null) f.setTimeZone(z);
        return f.format(new Date(millis));
    }

    static Date parse(String s) {
        return parseIn(s, null);
    }

    /**
     * Reads a stored wall clock in a named zone. A departure time is Sharm time, not the reader's:
     * parsing it in the device zone and showing the result in Sharm time is what put the free
     * cancellation deadline two hours late on a phone set to UTC.
     */
    static Date parseIn(String s, String zoneId) {
        String[] pats = {"yyyy-MM-dd HH:mm", "yyyy-MM-dd"};
        for (String p : pats) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(p, Locale.US);
                f.setLenient(false);
                if (zoneId != null) f.setTimeZone(java.util.TimeZone.getTimeZone(zoneId));
                return f.parse(s);
            } catch (Exception ignored) { }
        }
        return null;
    }

    /** Formats an epoch-millis instant in a named zone, whatever zone the screen is pinned to. */
    public static String tsIn(long millis, String lang, String zoneId) {
        java.util.TimeZone keep = DISPLAY.get();
        DISPLAY.set(java.util.TimeZone.getTimeZone(zoneId));
        try { return ts(millis, lang); }
        finally { DISPLAY.set(keep); }
    }

    /** "2026-12-17" in the zone the screen reads, for grouping and for "is this today". */
    static String dayKey(long millis) {
        java.util.TimeZone z = DISPLAY.get();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        if (z != null) f.setTimeZone(z);
        return f.format(new Date(millis));
    }

    /** The day key in a named zone. Used for dedupe buckets, which must not move with the reader. */
    static String dayKeyIn(long millis, String zoneId) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone(zoneId));
        return f.format(new Date(millis));
    }

    /** "12 Dec 2026" in the reader's language, for a row older than yesterday. */
    static String dayMonth(long millis, int lang) {
        String code = (lang >= 0 && lang < UiBase.LN.length) ? UiBase.LN[lang] : "en";
        Locale loc = "ru".equals(code) ? new Locale("ru")
                : "it".equals(code) ? Locale.ITALIAN
                : "ar".equals(code) ? Locale.forLanguageTag("ar-u-nu-latn") : Locale.ENGLISH;
        SimpleDateFormat f = new SimpleDateFormat("d MMM yyyy", loc);
        java.util.TimeZone z = DISPLAY.get();
        if (z != null) f.setTimeZone(z);
        return f.format(new Date(millis));
    }

    /** Formats a stored "HH:mm" time of day for the given language. */
    public static String time(String hm, String lang) {
        if (hm == null || hm.trim().isEmpty()) return "";
        Date d = parse("2000-01-01 " + hm.trim());
        if (d == null) return hm;
        Locale loc;
        if ("ru".equals(lang)) loc = new Locale("ru");
        else if ("it".equals(lang)) loc = Locale.ITALIAN;
        else if ("ar".equals(lang)) loc = Locale.forLanguageTag("ar-u-nu-latn");
        else loc = Locale.ENGLISH;
        // The number is one isolate, then a no-break space, then the marker: without this the
        // Arabic marker jumped to the other side of the digits from screen to screen. Russian and
        // Italian read the clock on 24 hours, so they carry no marker at all (192-AR-16).
        boolean clock24 = "ru".equals(lang) || "it".equals(lang);
        String num = new SimpleDateFormat(clock24 ? "H:mm" : "h:mm", loc).format(d);
        if (clock24) return "\u2066" + num + "\u2069";
        String marker = new SimpleDateFormat("a", loc).format(d);
        // The marker stays outside the isolate, so an RTL line reads "\u0645 5:30" (192-AR-16).
        return "\u2066" + num + "\u2069" + "\u00A0" + marker;
    }
}
