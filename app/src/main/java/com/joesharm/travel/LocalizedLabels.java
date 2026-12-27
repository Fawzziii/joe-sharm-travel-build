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
        // Arabic reads the currency as a word, not as a Latin code: the amount and the Arabic word for
        // the currency, never the Latin code.
        String label = code;
        if (rtl) {
            if ("USD".equals(code)) label = "\u062f\u0648\u0644\u0627\u0631";
            else if ("EUR".equals(code)) label = "\u064a\u0648\u0631\u0648";
            else if ("EGP".equals(code)) label = "\u062c.\u0645";
        }
        String n = String.format(Locale.US, "%d", amount);
        // Only the number sits inside the LTR isolate. The Arabic currency word stays outside it: inside,
        // the bidi algorithm reorders it and Arabic shaping splits the word into loose letters.
        return rtl ? label + "\u00a0" + "\u2066" + n + "\u2069" : n + "\u00a0" + label;
    }

    /** Keep a seat count together when neighbors have their own text directions. */
    static String seatCount(int n, String word, boolean rtl) {
        if (!rtl) return n + " " + word;
        return "\u2067\u2066" + n + "\u2069\u00a0" + word + "\u2069";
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
