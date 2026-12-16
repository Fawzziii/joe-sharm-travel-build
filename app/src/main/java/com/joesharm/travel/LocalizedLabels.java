package com.joesharm.travel;

import java.util.Locale;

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

    /** Arabic reads the pound as "\u062c.\u0645", and keeps the amount before it exactly like English. */
    static String priceWithCode(long amount, String code, boolean rtl) {
        // Arabic reads the currency as a word, not as a Latin code: 55 دولار, never 55 USD. The number
        // comes first in both languages and carries no thousands separator.
        String label = code;
        if (rtl) {
            if ("USD".equals(code)) label = "\u062f\u0648\u0644\u0627\u0631";
            else if ("EUR".equals(code)) label = "\u064a\u0648\u0631\u0648";
            else if ("EGP".equals(code)) label = "\u062c.\u0645";
        }
        String price = String.format(Locale.US, "%d", amount) + "\u00a0" + label;
        // Left-to-right isolate, so the number comes first and the currency after it, as Arabic prices read.
        return rtl ? "\u2066" + price + "\u2069" : price;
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
