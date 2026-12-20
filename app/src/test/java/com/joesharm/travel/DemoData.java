package com.joesharm.travel;
import java.util.*;
import com.joesharm.travel.Store.Trip;
final class DemoData {
    /** A demo date a few days out, so the fixture never ages into the past. */
    static String at(int daysFromNow, String time) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.add(java.util.Calendar.DAY_OF_MONTH, daysFromNow);
        return String.format(java.util.Locale.US, "%04d-%02d-%02d ", c.get(java.util.Calendar.YEAR),
                c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH)) + time;
    }

    /** The next date that falls on one of a weekly trip's own sailing days, so the fixture's
     *  advertised date is a departure the store will actually accept. */
    static String atIsoWeekday(String weekdays, String time) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        // Three days out at the earliest: the free-cancellation window closes 24 hours before the
        // departure, and a fixture departure inside that window cannot be cancelled at all.
        for (int i = 3; i <= 21; i++) {
            c.add(java.util.Calendar.DAY_OF_MONTH, 1);
            int iso = (c.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7 + 1;  // same mapping as Sched.isoWeekday
            if (("," + weekdays + ",").indexOf("," + iso + ",") >= 0)
                return String.format(java.util.Locale.US, "%04d-%02d-%02d ", c.get(java.util.Calendar.YEAR),
                        c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH)) + time;
        }
        return at(2, time);
    }

    static List<Trip> trips(String companyId) { List<Trip> out = new ArrayList<>();
        String cid = companyId == null ? "" : companyId;
        Trip t;
        t = new Trip();
        t.id = "t_demo_316"; t.cat = "sea-excursions";
        t.tEn = "Boat trip to Ras Mohammed and White Island"; t.tRu = "Лодка к Рас-Мохаммеду и Белому острову"; t.tIt = "Barca a Ras Mohammed e White Island"; t.tAr = "رحلة مركب لراس محمد وجزيرة وايت آيلاند";
        t.dEn = "A boat day from Sharm to Ras Mohammed National Park and White Island. Snorkel or try an intro dive, with a buffet lunch on board.";
        t.dRu = "Морской день из Шарма в национальный парк Рас-Мохаммед и на Белый остров. Снорклинг или пробное погружение, обед-буфет на борту.";
        t.dIt = "Una giornata in barca da Sharm al parco nazionale di Ras Mohammed e a White Island. Snorkeling o immersione di prova, pranzo a buffet a bordo.";
        t.dAr = "يوم بحري من شرم الشيخ إلى محمية راس محمد وجزيرة وايت آيلاند. سنوركلينج أو غوص تجريبي، وبوفيه غداء على المركب.";
        t.mEn = ""; t.iEn = "";
        t.durKey = "day_trip"; t.lvlKey = "lvl_snorkel";
        t.img = "t316_0"; t.gallery = "t316_0,t316_1,t316_2";
        t.imgCredit = "";
        t.am = "cancel,pickup,meal,drinks,guide,equip,toilet,insur,photo,kids"; t.mode = "weekly"; t.weekdays = "1,3,6"; t.time = "09:00"; t.durMin = 480; t.slots = ""; t.date = atIsoWeekday("1,3,6", "09:00");
        t.price = 55; t.seatsTotal = 20; t.seatsLeft = 20; t.companyId = cid;
        out.add(t);
        t = new Trip();
        t.id = "t_demo_310"; t.cat = "sea-excursions";
        t.tEn = "Tiran Island boat trip"; t.tRu = "Лодка на остров Тиран"; t.tIt = "Gita in barca all'isola di Tiran"; t.tAr = "رحلة مركب لجزيرة تيران";
        t.dEn = "Sunbathe, snorkel or dive in the clear water around Tiran Island. Intro dive is optional.";
        t.dRu = "Загорайте, плавайте со сноркелем или ныряйте в прозрачной воде у острова Тиран. Пробное погружение по желанию.";
        t.dIt = "Prendi il sole, fai snorkeling o immergiti nell'acqua limpida intorno all'isola di Tiran. L'immersione di prova è facoltativa.";
        t.dAr = "تشمس وسنوركلينج أو غوص في مياه جزيرة تيران الصافية. الغوص التجريبي اختياري.";
        t.mEn = ""; t.iEn = "";
        t.durKey = "day_trip"; t.lvlKey = "lvl_snorkel";
        t.img = "t310_0"; t.gallery = "t310_0,t310_1,t310_2";
        t.imgCredit = "";
        t.am = "cancel,pickup,meal,drinks,guide,equip,toilet,insur,kids"; t.mode = "daily"; t.time = "08:30"; t.durMin = 480; t.slots = ""; t.date = at(3, "08:30");
        t.price = 50; t.seatsTotal = 20; t.seatsLeft = 20; t.companyId = cid;
        out.add(t);
        t = new Trip();
        t.id = "t_demo_251"; t.cat = "adventures-trips";
        t.tEn = "Speed boat adventure"; t.tRu = "Приключение на скоростном катере"; t.tIt = "Avventura in motoscafo"; t.tAr = "مغامرة اللنش السريع";
        t.dEn = "A fast boat trip with a skilled captain. Life jackets are provided and you can bring your own snorkel kit.";
        t.dRu = "Быстрая поездка на катере с опытным капитаном. Спасательные жилеты выдаются, свой набор для снорклинга можно взять с собой.";
        t.dIt = "Un giro veloce in motoscafo con un capitano esperto. I giubbotti salvagente sono inclusi e puoi portare la tua attrezzatura da snorkeling.";
        t.dAr = "رحلة سريعة باللنش مع قبطان ماهر. سترات النجاة متوفرة ويمكنك إحضار أدوات السنوركلينج الخاصة بك.";
        t.mEn = ""; t.iEn = "";
        t.durKey = "half_day"; t.lvlKey = "lvl_all";
        t.img = "t251_0"; t.gallery = "t251_0,t251_1,t251_2";
        t.imgCredit = "";
        t.am = "cancel,pickup,drinks,guide,equip,insur,photo"; t.slots = at(2, "11:00") + "|" + at(6, "11:00"); t.date = at(2, "11:00");
        t.price = 40; t.seatsTotal = 20; t.seatsLeft = 20; t.companyId = cid;
        out.add(t);
        t = new Trip();
        t.id = "t_demo_265"; t.cat = "sea-excursions";
        t.tEn = "Submarine"; t.tRu = "Субмарина"; t.tIt = "Sottomarino"; t.tAr = "الغواصة";
        t.dEn = "See the reef from an air-conditioned deck 3 metres under the sea, through big panoramic windows. You stay dry.";
        t.dRu = "Смотрите на риф с кондиционированной палубы на глубине 3 метра через большие панорамные окна. Вы остаётесь сухим.";
        t.dIt = "Guarda la barriera da un ponte climatizzato a 3 metri sott'acqua, attraverso grandi finestre panoramiche. Resti all'asciutto.";
        t.dAr = "شاهد الشعاب المرجانية من دور مكيّف على عمق 3 أمتار تحت سطح البحر عبر نوافذ بانورامية كبيرة. ستبقى جافًا.";
        t.mEn = ""; t.iEn = "";
        t.durKey = "half_day"; t.lvlKey = "lvl_all";
        t.img = "t265_0"; t.gallery = "t265_0,t265_1,t265_2";
        t.imgCredit = "";
        t.am = "cancel,pickup,fees,ac,guide,toilet,kids,photo"; t.slots = at(4, "10:00") + "|" + at(8, "10:00"); t.date = at(4, "10:00");
        t.price = 30; t.seatsTotal = 20; t.seatsLeft = 20; t.companyId = cid;
        out.add(t);
        t = new Trip();
        t.id = "t_demo_341"; t.cat = "sea-excursions";
        t.tEn = "Evening cruise"; t.tRu = "Вечерний круиз"; t.tIt = "Crociera serale"; t.tAr = "رحلة مسائية بالمركب";
        t.dEn = "An evening on the open Red Sea. Oriental music, a show and a romantic dinner, with the lights of Sharm on the coast.";
        t.dRu = "Вечер в открытом Красном море. Восточная музыка, шоу и романтический ужин, а на берегу огни Шарма.";
        t.dIt = "Una serata sul Mar Rosso aperto. Musica orientale, uno spettacolo e una cena romantica, con le luci di Sharm sulla costa.";
        t.dAr = "أمسية في البحر الأحمر المفتوح. موسيقى شرقية وعرض وعشاء رومانسي، وأضواء شرم على الساحل.";
        t.mEn = ""; t.iEn = "";
        t.durKey = "half_day"; t.lvlKey = "lvl_all";
        t.img = "t341_0"; t.gallery = "t341_0,t341_1,t341_2";
        t.imgCredit = "";
        t.am = "cancel,pickup,meal,drinks,guide,toilet,kids"; t.slots = at(3, "17:30") + "|" + at(10, "17:30"); t.date = at(3, "17:30");
        t.price = 45; t.seatsTotal = 20; t.seatsLeft = 20; t.companyId = cid;
        out.add(t);
        t = new Trip();
        t.id = "t_demo_324"; t.cat = "safari-excursions";
        t.tEn = "Super Safari"; t.tRu = "Супер-сафари"; t.tIt = "Super Safari"; t.tAr = "سوبر سفاري";
        t.dEn = "Quad bikes, camels, a Bedouin dinner and an oriental show in one desert package.";
        t.dRu = "Квадроциклы, верблюды, бедуинский ужин и восточное шоу в одном пакете по пустыне.";
        t.dIt = "Quad, cammelli, una cena beduina e uno spettacolo orientale in un unico pacchetto nel deserto.";
        t.dAr = "دراجات رباعية وجمال وعشاء بدوي وعرض شرقي في باقة صحراوية واحدة.";
        t.mEn = ""; t.iEn = "";
        t.durKey = "half_day"; t.lvlKey = "lvl_all";
        t.img = "t324_0"; t.gallery = "t324_0,t324_1,t324_2";
        t.imgCredit = "";
        t.am = "cancel,pickup,meal,drinks,guide,equip,insur,photo,toilet"; t.slots = at(2, "14:30") + "|" + at(6, "14:30"); t.date = at(2, "14:30");
        t.price = 60; t.seatsTotal = 20; t.seatsLeft = 20; t.companyId = cid;
        out.add(t);
        t = new Trip();
        t.id = "t_demo_339"; t.cat = "safari-excursions";
        t.tEn = "Bedouin dinner with camel ride"; t.tRu = "Ужин у бедуинов и верблюды"; t.tIt = "Cena beduina con giro in cammello"; t.tAr = "عشاء بدوي وركوب الجمال";
        t.dEn = "A camel ride, a traditional Bedouin dinner and an oriental show. Watch the sunset over the Sinai desert.";
        t.dRu = "Поездка на верблюдах, традиционный бедуинский ужин и восточное шоу. Закат над синайской пустыней.";
        t.dIt = "Un giro in cammello, una cena beduina tradizionale e uno spettacolo orientale. Il tramonto sul deserto del Sinai.";
        t.dAr = "ركوب الجمال وعشاء بدوي تقليدي وعرض شرقي. شاهد الغروب فوق صحراء سيناء.";
        t.mEn = ""; t.iEn = "";
        t.durKey = "half_day"; t.lvlKey = "lvl_all";
        t.img = "t339_0"; t.gallery = "t339_0,t339_1,t339_2";
        t.imgCredit = "";
        t.am = "cancel,pickup,meal,drinks,guide,kids,photo,private"; t.slots = at(4, "15:30") + "|" + at(9, "15:30"); t.date = at(4, "15:30");
        t.price = 35; t.seatsTotal = 20; t.seatsLeft = 20; t.companyId = cid;
        out.add(t);
        t = new Trip();
        t.id = "t_demo_328"; t.cat = "all-excursions";
        t.tEn = "Sharm El Sheikh city tour"; t.tRu = "Обзорная экскурсия по Шарм-эль-Шейху"; t.tIt = "Tour della città di Sharm El Sheikh"; t.tAr = "جولة في مدينة شرم الشيخ";
        t.dEn = "Historic sites, local markets and the lively centre of Sharm El Sheikh with a guide.";
        t.dRu = "Исторические места, местные рынки и оживлённый центр Шарм-эль-Шейха с гидом.";
        t.dIt = "Siti storici, mercati locali e il centro vivace di Sharm El Sheikh con una guida.";
        t.dAr = "مواقع تاريخية وأسواق محلية ووسط شرم الشيخ النابض بالحياة مع مرشد.";
        t.mEn = ""; t.iEn = "";
        t.durKey = "half_day"; t.lvlKey = "lvl_all";
        t.img = "t328_0"; t.gallery = "t328_0,t328_1,t328_2";
        t.imgCredit = "";
        t.am = "cancel,pickup,fees,ac,guide,wifi,toilet,kids"; t.slots = at(5, "09:30") + "|" + at(11, "09:30"); t.date = at(5, "09:30");
        t.price = 25; t.seatsTotal = 20; t.seatsLeft = 20; t.companyId = cid;
        out.add(t);
return out;
}}

