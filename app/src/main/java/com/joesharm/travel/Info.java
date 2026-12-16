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
            TextView h = m.tv(parts[0], 15, MainActivity.INK, true);
            c.addView(h);
            if (parts.length > 1) {
                TextView t = m.tv(parts[1], 13, MainActivity.MUTED, false);
                t.setLineSpacing(0, 1.45f);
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
        "What we keep\nYour name, phone number and email, the trips you book, the messages you send to support, and a token so your phone can receive notifications about your booking.",
        "Why we keep it\nTo confirm your seat, to call you about pickup, and to show your bookings when you open the app.",
        "Location\nThe app reads your phone's last known position only when you tap Near me, to sort trips by distance. It stays on your phone and is never sent to us.",
        "Who sees it\nThe staff of the travel company that runs your trip. We do not sell or share your details with advertisers.",
        "Your choice\nDelete your account inside the app: it clears your profile details and removes your sign-in. Trips you already booked stay on record for the guide, with the date, the amount and the name they were booked under.",
        "Sign in\nSigning in with Google gives the app your name and email only. We never see your password."
    };

    private static final String[] PRIVACY_AR = {
        "\u0625\u064a\u0647 \u0627\u0644\u0644\u064a \u0628\u0646\u062d\u0641\u0638\u0647\n\u0627\u0633\u0645\u0643 \u0648\u0631\u0642\u0645 \u062a\u0644\u064a\u0641\u0648\u0646\u0643 \u0648\u0625\u064a\u0645\u064a\u0644\u0643\u060c \u0648\u0627\u0644\u0631\u062d\u0644\u0627\u062a \u0627\u0644\u0644\u064a \u0628\u062a\u062d\u062c\u0632\u0647\u0627\u060c \u0648\u0627\u0644\u0631\u0633\u0627\u0626\u0644 \u0627\u0644\u0644\u064a \u0628\u062a\u0628\u0639\u062a\u0647\u0627 \u0644\u0644\u062f\u0639\u0645\u060c \u0648\u0645\u0639\u0631\u0651\u0641 \u0628\u0633\u064a\u0637 \u0628\u064a\u062e\u0644\u064a \u062a\u0644\u064a\u0641\u0648\u0646\u0643 \u064a\u0633\u062a\u0642\u0628\u0644 \u0625\u0634\u0639\u0627\u0631\u0627\u062a \u0627\u0644\u062d\u062c\u0632.",
        "\u0628\u0646\u062d\u0641\u0638\u0647 \u0644\u064a\u0647\n\u0639\u0634\u0627\u0646 \u0646\u0623\u0643\u062f \u0627\u0644\u0645\u0642\u0639\u062f\u060c \u0648\u0646\u0643\u0644\u0645\u0643 \u0628\u062e\u0635\u0648\u0635 \u0627\u0644\u062a\u062c\u0645\u064a\u0639\u060c \u0648\u062a\u0644\u0627\u0642\u064a \u062d\u062c\u0648\u0632\u0627\u062a\u0643 \u062c\u0648\u0647 \u0627\u0644\u062a\u0637\u0628\u064a\u0642.",
        "\u0627\u0644\u0645\u0648\u0642\u0639\n\u0627\u0644\u062a\u0637\u0628\u064a\u0642 \u0628\u064a\u0642\u0631\u0623 \u0622\u062e\u0631 \u0645\u0648\u0642\u0639 \u0645\u0639\u0631\u0648\u0641 \u0644\u062a\u0644\u064a\u0641\u0648\u0646\u0643 \u0628\u0633 \u0644\u0645\u0627 \u062a\u062f\u0648\u0633 \u00ab\u0642\u0631\u064a\u0628 \u0645\u0646\u064a\u00bb\u060c \u0639\u0634\u0627\u0646 \u064a\u0631\u062a\u0628 \u0627\u0644\u0631\u062d\u0644\u0627\u062a \u062d\u0633\u0628 \u0627\u0644\u0645\u0633\u0627\u0641\u0629. \u0628\u064a\u0641\u0636\u0644 \u0639\u0644\u0649 \u062a\u0644\u064a\u0641\u0648\u0646\u0643 \u0648\u0645\u0634 \u0628\u064a\u062a\u0628\u0639\u062a \u0644\u0646\u0627 \u0623\u0628\u062f\u064b\u0627.",
        "\u0645\u064a\u0646 \u0628\u064a\u0634\u0648\u0641\u0647\n\u0641\u0631\u064a\u0642 \u0627\u0644\u0634\u0631\u0643\u0629 \u0627\u0644\u0644\u064a \u0628\u062a\u0646\u0638\u0645 \u0631\u062d\u0644\u062a\u0643. \u0645\u0634 \u0628\u0646\u0628\u064a\u0639 \u0628\u064a\u0627\u0646\u0627\u062a\u0643 \u0648\u0644\u0627 \u0628\u0646\u0634\u0627\u0631\u0643\u0647\u0627 \u0645\u0639 \u0625\u0639\u0644\u0627\u0646\u0627\u062a.",
        "\u062d\u0642\u0643\n\u0627\u062d\u0630\u0641 \u062d\u0633\u0627\u0628\u0643 \u0645\u0646 \u062c\u0648\u0647 \u0627\u0644\u062a\u0637\u0628\u064a\u0642: \u0628\u064a\u0645\u0633\u062d \u0628\u064a\u0627\u0646\u0627\u062a \u0627\u0644\u0628\u0631\u0648\u0641\u0627\u064a\u0644 \u0648\u0628\u064a\u0634\u064a\u0644 \u062a\u0633\u062c\u064a\u0644 \u0627\u0644\u062f\u062e\u0648\u0644. \u0627\u0644\u0631\u062d\u0644\u0627\u062a \u0627\u0644\u0644\u064a \u062d\u062c\u0632\u062a\u0647\u0627 \u0628\u062a\u0641\u0636\u0644 \u0641\u064a \u0633\u062c\u0644 \u0627\u0644\u0645\u0631\u0634\u062f: \u0627\u0644\u062a\u0627\u0631\u064a\u062e \u0648\u0627\u0644\u0645\u0628\u0644\u063a \u0648\u0627\u0644\u0627\u0633\u0645 \u0627\u0644\u0644\u064a \u0627\u062a\u062d\u062c\u0632 \u0628\u064a\u0647.",
        "\u062a\u0633\u062c\u064a\u0644 \u0627\u0644\u062f\u062e\u0648\u0644\n\u0644\u0648 \u062f\u062e\u0644\u062a \u0628\u062c\u0648\u062c\u0644\u060c \u0627\u0644\u062a\u0637\u0628\u064a\u0642 \u0628\u064a\u0627\u062e\u062f \u0627\u0633\u0645\u0643 \u0648\u0625\u064a\u0645\u064a\u0644\u0643 \u0628\u0633. \u0627\u0644\u0628\u0627\u0633\u0648\u0631\u062f \u0645\u0634 \u0628\u0646\u0634\u0648\u0641\u0647."
    };

    private static final String[] TERMS_EN = {
        "Booking\nA booking is a request until the company confirms it. We call you on the number you give.",
        "Price\nThe price is per person. It is kept in euro and shown in the currency you pick in Settings, converted at the daily rate.",
        "Payment\nCash or transfer as agreed with the company. The trip page shows what is still due.",
        "Cancelling\nEvery trip lists its own cancellation window. Cancel inside it from My Bookings and nothing is charged.",
        "On the day\nBring your booking code and an ID. The pickup point and time are on the booking."
    };

    private static final String[] PRIVACY_RU = {
        "Что мы храним\nВаше имя, номер телефона и email, поездки, которые вы бронируете, сообщения в поддержку и токен, по которому телефон получает уведомления о брони.",
        "Зачем мы это храним\nЧтобы подтвердить ваше место, позвонить вам насчёт посадки и показать ваши брони, когда вы откроете приложение.",
        "Местоположение\nПриложение читает последнюю известную позицию телефона только когда вы нажимаете «Рядом со мной», чтобы отсортировать поездки по расстоянию. Она остаётся на телефоне и никогда нам не отправляется.",
        "Кто это видит\nСотрудники туристической компании, которая проводит вашу поездку. Мы не продаём и не передаём ваши данные рекламодателям.",
        "Ваш выбор\nУдалите аккаунт в приложении: данные профиля очищаются, вход удаляется. Уже забронированные поездки остаются в записях гида: дата, сумма и имя, на которое была бронь.",
        "Вход\nПри входе через Google приложение получает только ваше имя и email. Мы никогда не видим ваш пароль."
    };

    private static final String[] PRIVACY_IT = {
        "Cosa conserviamo\nIl tuo nome, il numero di telefono e l'email, le gite che prenoti, i messaggi che invii all'assistenza e un token con cui il telefono riceve le notifiche sulla prenotazione.",
        "Perché lo conserviamo\nPer confermare il tuo posto, chiamarti per il ritiro e mostrarti le prenotazioni quando apri l'app.",
        "Posizione\nL'app legge l'ultima posizione nota del telefono solo quando tocchi \u00abVicino a me\u00bb, per ordinare le gite per distanza. Resta sul telefono e non ci viene mai inviata.",
        "Chi lo vede\nLo staff dell'agenzia che organizza la tua gita. Non vendiamo né condividiamo i tuoi dati con inserzionisti.",
        "La tua scelta\nElimina l'account nell'app: i dati del profilo vengono cancellati e l'accesso rimosso. Le gite già prenotate restano registrate per la guida, con data, importo e il nome della prenotazione.",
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
