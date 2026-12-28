package com.joesharm.travel;

import java.util.Locale;

/**
 * The strings that depend on the currency rather than on the language: the Arabic name of the
 * currency in words, and the isolate that keeps the digits beside it in order. The Arabic money
 * shape is pinned by AppTest.arabicMoneyLabel.
 */
final class LocalizedLabels {
    private LocalizedLabels() {}

    static String latinDigits(String text) {
        if (text == null) return null;
        StringBuilder result = null;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int digit = c >= '\u0660' && c <= '\u0669' ? c - '\u0660'
                    : c >= '\u06f0' && c <= '\u06f9' ? c - '\u06f0' : -1;
            if (digit >= 0) {
                if (result == null) result = new StringBuilder(text);
                result.setCharAt(i, (char) ('0' + digit));
            }
        }
        return result == null ? text : result.toString();
    }

    /**
     * Arabic names the currency in words and keeps only the number in an LTR isolate, so the word
     * keeps its joined letters and the digits keep their order. Money carries no thousands
     * separator: that is a product decision guarded by arabicMoneyLabel.
     */
    static String priceWithCode(long amount, String code, boolean rtl) {
        String label = currencyWord(code, rtl);
        String n = String.format(Locale.US, "%d", amount);
        // Only the number sits inside the LTR isolate. The Arabic currency word stays outside it: inside,
        // the bidi algorithm reorders it and Arabic shaping splits the word into loose letters. The whole
        // amount is then one RTL isolate, so a line that starts with a Latin number or ends with a Latin
        // code cannot pull the word apart (192-AR-02: seven places still read it broken).
        return rtl ? "\u2067" + label + "\u00a0" + "\u2066" + n + "\u2069" + "\u2069"
                : n + "\u00a0" + label;
    }

    /**
     * The currency as each language says it: Arabic names it as a word, everything else keeps the code.
     * One mapping, so a log line and a card can never disagree about the word.
     */
    static String currencyWord(String code, boolean rtl) {
        if (!rtl) return code;
        if ("USD".equals(code)) return "\u062f\u0648\u0644\u0627\u0631";
        if ("EUR".equals(code)) return "\u064a\u0648\u0631\u0648";
        if ("EGP".equals(code)) return "\u062c.\u0645";
        return code;
    }


    /**
     * 1.99: the same amount as plain text, for a line that already carries Arabic and Latin beside it.
     * The shape above is built for an amount alone on a card: inside the activity log the isolates and
     * the NBSP lost the gap, and the desk read "50دولار" instead of "50 دولار". A normal space, and no
     * bidi controls at all, so the line reads the same in every row.
     */
    static String priceWithCodePlain(long amount, String code, boolean rtl) {
        return String.format(Locale.US, "%d", amount) + " " + currencyWord(code, rtl);
    }


    /** Keep a seat count together when neighbors have their own text directions. */
    static String seatCount(int n, String word, boolean rtl) {
        if (!rtl) return n + " " + word;
        return "\u2067\u2066" + n + "\u2069\u00a0" + word + "\u2069";
    }

    /**
     * 192-AR-31: a booking counter, not a possessive. "12 \u062d\u062c\u0648\u0632\u0627\u062a\u064a" read as "my bookings", which
     * is a title, not a number. Arabic counts 0 \u062d\u062c\u0632, 1 \u062d\u062c\u0632, 2 \u062d\u062c\u0632\u064a\u0646, then the plural.
     */
    static String bookingCount(int n, int language) {
        if (language == 3) {
            if (n == 0) return "0 \u062d\u062c\u0632";
            if (n == 1) return "1 \u062d\u062c\u0632";
            // The dual carries the number itself: "\u062d\u062c\u0632\u064a\u0646", never "2 \u062d\u062c\u0632\u064a\u0646".
            if (n == 2) return "\u062d\u062c\u0632\u064a\u0646";
            return n + (n <= 10 ? " \u062d\u062c\u0648\u0632\u0627\u062a" : " \u062d\u062c\u0632");
        }
        if (language == 2) return n + (n == 1 ? " prenotazione" : " prenotazioni");
        if (language == 1) {
            int last = n % 10, lastTwo = n % 100;
            if (last == 1 && lastTwo != 11) return n + " \u0431\u0440\u043e\u043d\u044c";
            if (last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14)) return n + " \u0431\u0440\u043e\u043d\u0438";
            return n + " \u0431\u0440\u043e\u043d\u0435\u0439";
        }
        return n + (n == 1 ? " booking" : " bookings");
    }

    static String tripCount(int n, int language) {
        if (language == 3) {
            if (n == 0) return "لا توجد رحلات";
            if (n == 1) return "رحلة واحدة";
            if (n == 2) return "رحلتان";
            return n + (n <= 10 ? " رحلات" : " رحلة");
        }
        if (language == 2) return n + (n == 1 ? " viaggio" : " viaggi");
        if (language == 1) {
            int last = n % 10, lastTwo = n % 100;
            if (last == 1 && lastTwo != 11) return n + " поездка";
            if (last >= 2 && last <= 4 && (lastTwo < 12 || lastTwo > 14)) return n + " поездки";
            return n + " поездок";
        }
        return n + (n == 1 ? " trip" : " trips");
    }
}
