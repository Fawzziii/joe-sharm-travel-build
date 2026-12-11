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
        m.tabTitle(b, m.T(kind == 1 ? "privacy_title" : "terms_title"));
        int lang = (m.li >= 0 && m.li < 4) ? m.li : 0;
        String[] blocks = (kind == 1 ? PRIVACY : TERMS)[lang];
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
        "Price\nThe price is per person. It is kept in euro and shown in the currency you pick in Settings, converted at the daily rate.",
        "Payment\nCash or transfer as agreed with the company. The trip page shows what is still due.",
        "Cancelling\nEvery trip lists its own cancellation window. Cancel inside it from My Bookings and nothing is charged.",
        "On the day\nBring your booking code and an ID. The pickup point and time are on the booking."
    };

    private static final String[] PRIVACY_RU = {
        "Что мы храним\nВаше имя, номер телефона, email и поездки, которые вы бронируете. Больше ничего, и мы не отслеживаем ваше местоположение.",
        "Зачем мы это храним\nЧтобы подтвердить ваше место, позвонить вам насчёт посадки и показать ваши брони, когда вы откроете приложение.",
        "Кто это видит\nСотрудники туристической компании, которая проводит вашу поездку. Мы не продаём и не передаём ваши данные рекламодателям.",
        "Ваш выбор\nНапишите нам в WhatsApp, чтобы удалить аккаунт, и мы удалим ваш профиль и брони.",
        "Вход\nПри входе через Google приложение получает только ваше имя и email. Мы никогда не видим ваш пароль."
    };

    private static final String[] PRIVACY_IT = {
        "Cosa conserviamo\nIl tuo nome, il numero di telefono, l'email e le gite che prenoti. Nient'altro, e nessun tracciamento della posizione.",
        "Perché lo conserviamo\nPer confermare il tuo posto, chiamarti per il ritiro e mostrarti le prenotazioni quando apri l'app.",
        "Chi lo vede\nLo staff dell'agenzia che organizza la tua gita. Non vendiamo né condividiamo i tuoi dati con inserzionisti.",
        "La tua scelta\nScrivici su WhatsApp per eliminare l'account e rimuoviamo il tuo profilo e le prenotazioni.",
        "Accesso\nAccedendo con Google l'app riceve solo nome ed email. Non vediamo mai la tua password."
    };

    private static final String[] TERMS_RU = {
        "Бронирование\nБронь — это заявка, пока компания её не подтвердит. Мы позвоним на указанный вами номер.",
        "Цена\nЦена указана за человека. Она хранится в евро и показывается в той валюте, которую вы выбрали в настройках, по курсу дня.",
        "Оплата\nНаличными или переводом по договорённости с компанией. На странице поездки видно, сколько осталось доплатить.",
        "Отмена\nУ каждой поездки свой срок отмены. Отмените в «Моих бронях» в этот срок — плата не берётся.",
        "В день поездки\nВозьмите код брони и документ. Место и время посадки указаны в брони."
    };

    private static final String[] TERMS_IT = {
        "Prenotazione\nUna prenotazione è una richiesta finché l'agenzia non la conferma. Ti chiamiamo al numero che indichi.",
        "Prezzo\nIl prezzo è per persona. È tenuto in euro ed è mostrato nella valuta che scegli nelle impostazioni, convertito al cambio del giorno.",
        "Pagamento\nIn contanti o con bonifico come concordato con l'agenzia. La pagina della gita mostra quanto resta da pagare.",
        "Annullamento\nOgni gita indica il proprio termine di annullamento. Annulla entro quel termine da «Le mie prenotazioni» e non paghi nulla.",
        "Il giorno stesso\nPorta il codice di prenotazione e un documento. Il punto e l'ora del ritiro sono nella prenotazione."
    };

    private static final String[] TERMS_AR = {
        "الحجز\nالحجز طلب لحد ما الشركة تأكده. بنكلمك على الرقم اللي كتبته.",
        "السعر\nالسعر للفرد، محفوظ باليورو وبيتعرض بالعملة اللي تختارها من الإعدادات بسعر اليوم.",
        "الدفع\nكاش أو تحويل بالاتفاق مع الشركة. صفحة الحجز بتوضح المتبقي.",
        "الإلغاء\nكل رحلة ليها مدة إلغاء مكتوبة. ألغِ من «حجوزاتي» جوه المدة ومفيش أي رسوم.",
        "يوم الرحلة\nخد كود الحجز والبطاقة. مكان وميعاد التجميع موجودين في الحجز."
    };

    /** The four language sets, in the app's language order: en, ru, it, ar. */
    private static final String[][] PRIVACY = { PRIVACY_EN, PRIVACY_RU, PRIVACY_IT, PRIVACY_AR };
    private static final String[][] TERMS = { TERMS_EN, TERMS_RU, TERMS_IT, TERMS_AR };
}
