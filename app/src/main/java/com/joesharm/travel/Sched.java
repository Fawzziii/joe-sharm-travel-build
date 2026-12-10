package com.joesharm.travel;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Departure schedule maths. Every time is the phone's local wall clock (the app runs on Sharm El
 * Sheikh time, Africa/Cairo) and is stored as "yyyy-MM-dd HH:mm", the same string a booking keeps.
 * A trip carries a rule (specific dates, daily, or repeating weekdays). The rule is expanded into
 * real departures for a rolling window, and each departure owns its own seats.
 */
final class Sched {
    /** How far ahead departures are generated and offered. */
    static final int HORIZON_DAYS = 90;
    static final int MAX_DEPARTURES = 400;

    private Sched() {}

    static String stamp(Calendar c) {
        return String.format(Locale.US, "%04d-%02d-%02d %02d:%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    static String day(Calendar c) {
        return String.format(Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    /**
     * A calendar in UTC carrying the same wall-clock digits. Schedule maths is done on this so a
     * daylight-saving jump never moves a departure or an end time by an hour.
     */
    static Calendar wall(Calendar src) {
        if (src == null) return null;
        Calendar u = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        u.clear();
        u.set(src.get(Calendar.YEAR), src.get(Calendar.MONTH), src.get(Calendar.DAY_OF_MONTH),
                src.get(Calendar.HOUR_OF_DAY), src.get(Calendar.MINUTE), 0);
        return u;
    }

    /** Parses a stamp straight into wall-clock space. */
    static Calendar parseWall(String s) {
        return wall(parse(s));
    }

    static Calendar parse(String s) {
        if (s == null) return null;
        String v = s.trim();
        if (v.isEmpty()) return null;
        try {
            String[] parts = v.split(" ");
            String[] d = parts[0].split("-");
            String[] hm = parts.length > 1 ? parts[1].split(":") : new String[]{"0", "0"};
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(Integer.parseInt(d[0]), Integer.parseInt(d[1]) - 1, Integer.parseInt(d[2]),
                    Integer.parseInt(hm[0]), Integer.parseInt(hm[1]), 0);
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    /** Minutes one departure lasts. Falls back to the trip length label when no exact value is set. */
    static int durMin(Store.Trip t) {
        if (t != null && t.durMin > 0) return t.durMin;
        String k = t == null ? "" : t.durKey;
        if ("half_day".equals(k)) return 300;
        if ("evening".equals(k)) return 240;
        if ("multi_day".equals(k)) return 2880;
        return 480;
    }

    /** End of a departure that starts at {@code start}. Never before its start. */
    static String end(String start, int durMin) {
        Calendar c = parseWall(start);
        if (c == null) return "";
        c.add(Calendar.MINUTE, Math.max(30, durMin));
        return stamp(c);
    }

    static String startOfDay(Calendar c) {
        Calendar d = (Calendar) c.clone();
        d.set(Calendar.HOUR_OF_DAY, 0);
        d.set(Calendar.MINUTE, 0);
        d.set(Calendar.SECOND, 0);
        d.set(Calendar.MILLISECOND, 0);
        return day(d);
    }

    /** ISO weekday: Monday 1 ... Sunday 7. */
    static int isoWeekday(Calendar c) {
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1;
    }

    static boolean weekdaySelected(String csv, int iso) {
        if (csv == null || csv.trim().isEmpty()) return false;
        for (String p : csv.split(",")) {
            try {
                if (Integer.parseInt(p.trim()) == iso) return true;
            } catch (Exception e) {
            }
        }
        return false;
    }

    /** Mode in use. Trips written before schedule modes existed are explicit-date trips. */
    static String mode(Store.Trip t) {
        if (t == null || t.mode == null || t.mode.trim().isEmpty()) return "dates";
        return t.mode;
    }

    /** The departure start times this rule produces between {@code from} and the horizon. */
    static List<String> starts(Store.Trip t, Calendar from, int days) {
        List<String> out = new ArrayList<String>();
        if (t == null) return out;
        Calendar now = wall(from == null ? Calendar.getInstance() : from);
        String mode = mode(t);
        if ("dates".equals(mode)) {
            for (String x : explicit(t)) {
                Calendar c = parseWall(x);
                if (c == null) continue;
                if (c.before(now)) continue;
                add(out, stamp(c));
            }
        } else {
            String hm = t.time == null || t.time.trim().isEmpty() ? "09:00" : t.time.trim();
            int hh = 9, mm = 0;
            try {
                String[] p = hm.split(":");
                hh = Integer.parseInt(p[0]);
                mm = Integer.parseInt(p[1]);
            } catch (Exception e) {
            }
            Calendar until = parseWall(t.repeatUntil == null ? "" : t.repeatUntil.trim() + " 23:59");
            Calendar d = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
            d.clear();
            d.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH),
                    hh, mm, 0);
            for (int i = 0; i < Math.max(1, days); i++) {
                if (until != null && d.after(until)) break;
                boolean keep = "daily".equals(mode) || weekdaySelected(t.weekdays, isoWeekday(d));
                if (keep && !d.before(now)) add(out, stamp(d));
                d.add(Calendar.DAY_OF_MONTH, 1);
            }
        }
        java.util.Collections.sort(out);
        if (out.size() > MAX_DEPARTURES) return new ArrayList<String>(out.subList(0, MAX_DEPARTURES));
        return out;
    }

    /** Every explicit departure stored on the trip, including the legacy single date field. */
    static List<String> explicit(Store.Trip t) {
        List<String> out = new ArrayList<String>();
        if (t == null) return out;
        if (t.slots != null && !t.slots.isEmpty()) {
            for (String x : t.slots.split("\\|")) if (!x.trim().isEmpty()) out.add(x.trim());
        }
        if (out.isEmpty() && t.date != null && !t.date.isEmpty()) out.add(t.date.trim());
        return out;
    }

    private static void add(List<String> out, String v) {
        if (v == null || v.isEmpty()) return;
        if (!out.contains(v)) out.add(v);
    }

    /** The departure a card should advertise: the first one still in the future. */
    static String next(List<String> starts) {
        if (starts == null || starts.isEmpty()) return "";
        Calendar now = Calendar.getInstance();
        for (String s : starts) {
            Calendar c = parse(s);
            if (c != null && !c.before(now)) return s;
        }
        return starts.get(0);
    }

    /** True when the rule has no end date, so the app keeps extending it. */
    static boolean indefinite(Store.Trip t) {
        return !"dates".equals(mode(t)) && (t.repeatUntil == null || t.repeatUntil.trim().isEmpty());
    }
}

