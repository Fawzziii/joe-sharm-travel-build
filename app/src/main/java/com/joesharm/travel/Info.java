package com.joesharm.travel;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Build 19: the two pages a travel app is expected to carry, in the app's own words.
 * Privacy says what the app keeps and who sees it; terms say how a booking works.
 * Both are plain text inside the app, so they open with no network and no account.
 */
final class Info {
    private Info() {}

    static void screen(MainActivity m, LinearLayout b, int kind) {
        boolean ar = m.li == 3;
        m.tabTitle(b, m.T(kind == 1 ? "privacy_title" : "terms_title"));
        String[] blocks = ar ? (kind == 1 ? PRIVACY_AR : TERMS_AR) : (kind == 1 ? PRIVACY_EN : TERMS_EN);
        for (int i = 0; i < blocks.length; i++) {
            LinearLayout c = new LinearLayout(m);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setPadding(m.dp(16), m.dp(14), m.dp(16), m.dp(14));
            c.setBackground(m.round(0xFFFFFFFF, 20));
            c.setElevation(m.dp(2));
            String[] parts = blocks[i].split("\n", 2);
            TextView h = m.tv(parts[0], 14, MainActivity.INK, true);
            c.addView(h);
            if (parts.length > 1) {
                TextView t = m.tv(parts[1], 13, MainActivity.MUTED, false);
                t.setLineSpacing(0, 1.15f);
                c.addView(t, m.lp(8));
            }
            if (m.rtl()) {
                h.setGravity(android.view.Gravity.START);
                h.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            }
            b.addView(c, m.lp(10));
        }
    }

    private static final String[] PRIVACY_EN = {
        "What we keep\nYour name, phone number, email and the trips you book. Nothing else, and no location tracking.",
        "Why we keep it\nTo confirm your seat, to call you about pickup, and to show your bookings when you open the app.",
        "Who sees it\nThe staff of the travel company that runs your trip. We do not sell or share your details with advertisers.",
        "Your choice\nAsk us on WhatsApp to delete your account and we remove your profile and bookings.",
        "Sign in\nSigning in with Google gives the app your name and email only. We never see your password."
    };

    private static final String[] PRIVACY_AR = {
        "إيه اللي بنحفظه\nاسمك ورقم تليفونك وإيميلك والرحلات اللي بتحجزها. مش أكتر، ومفيش تتبع لموقعك.",
        "بنحفظه ليه\nعشان نأكد المقعد، ونكلمك بخصوص التجميع، وتلاقي حجوزاتك جوه التطبيق.",
        "مين بيشوفه\nفريق الشركة اللي بتنظم رحلتك. مش بنبيع بياناتك ولا بنشاركها مع إعلانات.",
        "حقك\nاطلب مننا على واتساب نحذف حسابك، ونشيل بياناتك وحجوزاتك.",
        "تسجيل الدخول\nلو دخلت بجوجل، التطبيق بياخد اسمك وإيميلك بس. الباسورد مش بنشوفه."
    };

    private static final String[] TERMS_EN = {
        "Booking\nA booking is a request until the company confirms it. We call you on the number you give.",
        "Price\nThe price shown is per person, in US dollars, and the Egyptian pound figure is for guidance only.",
        "Payment\nCash or transfer as agreed with the company. The trip page shows what is still due.",
        "Cancelling\nEvery trip lists its own cancellation window. Cancel inside it from My Bookings and nothing is charged.",
        "On the day\nBring your booking code and an ID. The pickup point and time are on the booking."
    };

    private static final String[] TERMS_AR = {
        "الحجز\nالحجز طلب لحد ما الشركة تأكده. بنكلمك على الرقم اللي كتبته.",
        "السعر\nالسعر للفرد بالدولار، ورقم الجنيه للاسترشاد فقط.",
        "الدفع\nكاش أو تحويل بالاتفاق مع الشركة. صفحة الحجز بتوضح المتبقي.",
        "الإلغاء\nكل رحلة ليها مدة إلغاء مكتوبة. ألغِ من «حجوزاتي» جوه المدة ومفيش أي رسوم.",
        "يوم الرحلة\nخد كود الحجز والبطاقة. مكان وميعاد التجميع موجودين في الحجز."
    };
}
