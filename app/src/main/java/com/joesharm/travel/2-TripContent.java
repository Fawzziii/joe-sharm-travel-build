package com.joesharm.travel;

/**
 * Hand-written content that ships inside the app: a longer description for every demo trip, the
 * stop-by-stop itinerary shown as a timeline on the trip page, and the Egypt travel articles.
 *
 * <p>Everything here is static and local on purpose. The trips collection in Firestore carries a
 * short description and no itinerary field, and its rules only accept a fixed set of keys, so a new
 * server field would need a rules change. Arabic and English are written out; Russian and Italian
 * fall back to English until they are translated.
 */
public class TripContent {

    static boolean ar(int li) { return li == 3; }

    /** The longer "about this trip" text, or null when the trip has no hand-written one. */
    public static String desc(String id, int li) {
        if (id == null) return null;
        if ("t_demo_251".equals(id)) return ar(li)
                ? "لانش سريع بيطلع من مارينا شرم لمحطتين سنوركلينج على الشعاب، والدلافين كتير بتتبع اللانش في الطريق. المجموعة صغيرة، والكابتن عارف الشعاب واحدة واحدة، ومعدات السنوركلينج والمياه والمنشفة على اللانش. بين المحطتين فيه وقت للعوم في المياه الضحلة، وفي الآخر فاكهة ومشروب بارد وانت راجع. مناسب للكبار والأطفال فوق ٦ سنين، ومش محتاج خبرة عوم."
                : "A fast speedboat run from Sharm's marina to two snorkelling stops on the reef, with dolphins often following the wake on the way out. Groups stay small, the skipper knows the reef stop by stop, and snorkel gear, water and towels are already on board. There is time to swim in the shallows between stops, then fruit and a cold drink on the way back. Good for adults and children over six, and no swimming experience is needed.";
        if ("t_demo_265".equals(id)) return ar(li)
                ? "غواصة سياحية بتغوص تحت سطح البحر الأحمر من غير ما تتبل. بتنزل حوالي ٢٠ متر وانت قاعد ورا زجاج بانورامي، والمرشد بيشرح اللي بتشوفه: شعاب ملونة، أسراب سمك، ولو الحظ حلو ممكن تشوف سلاحف. الرحلة مناسبة لكل الأعمار، بما فيهم اللي مش بيعرف يعوم، وفيها مشروب ترحيبي وتصوير من جوه."
                : "A tourist submarine that goes under the Red Sea without getting you wet. It drops around 20 metres while you sit behind panoramic glass, and the guide talks you through what passes by: coloured reef walls, schools of fish and, with luck, a turtle. The trip suits every age, including non-swimmers, and comes with a welcome drink and photos taken inside.";
        if ("t_demo_310".equals(id)) return ar(li)
                ? "يوم كامل على يخت في خليج العقبة في اتجاه جزيرة تيران. وقفتين سنوركلينج على شعاب مش مسموح فيها بالصيد، غدا ساخن على ظهر اليخت، ومشروبات طول اليوم. الجزيرة نفسها محمية، فالقارب بيقف قريب منها والغطس حوالين الشعاب. الرحلة بتبدأ بدري وترجع قبل المغرب."
                : "A full day on a yacht across the Gulf of Aqaba towards Tiran Island. Two snorkelling stops on protected reef where fishing is banned, a hot lunch served on deck, and drinks through the day. The island itself is a reserve, so the boat anchors nearby and you swim the reef around it. It starts early and is back before sunset.";
        if ("t_demo_316".equals(id)) return ar(li)
                ? "أشهر رحلة بحرية في شرم: راس محمد وجزيرة البيضاء في يوم واحد. الشعاب هنا من أكتر الشعاب حياة في البحر الأحمر، والمياه في جزيرة البيضاء ضحلة ورملها أبيض فبتنزل منها واقف. وقفتين سنوركلينج، غدا على القارب، ومرشد مياه معاكم طول اليوم. خد معاك كريم شمس وحاجة دافية للرجوع."
                : "The best known boat day in Sharm: Ras Mohammed and White Island in one go. The reef here is some of the most alive in the Red Sea, and White Island's water is shallow over white sand so you can stand in it. Two snorkelling stops, lunch on the boat and a water guide with you all day. Bring sun cream and something warm for the ride back.";
        if ("t_demo_324".equals(id)) return ar(li)
                ? "سفاري بالعربيات الرباعية في صحراء سيناء: عصرية على الكثبان، وقفة عند قبيلة بدوية لشاي ونبذة عن حياتهم، وبعدها الغروب على الجبل. الرحلة بتخلص بعشاء بسيط وموسيقى. محتاجة لبس مقفول ونظارة شمس، والغبار جزء من الحكاية. مش مناسبة للحوامل ولا لأصحاب مشاكل الظهر."
                : "A quad-bike safari into the Sinai desert: a run over the dunes, a stop with a Bedouin family for tea and a word about how they live out here, then sunset from the ridge. It finishes with a simple dinner and music. Closed shoes and sunglasses are needed, and the dust is part of the story. Not suitable for pregnancy or back problems.";
        if ("t_demo_328".equals(id)) return ar(li)
                ? "نص يوم في شرم نفسها: الجامع الكبير، والسوق القديم، وكنيسة السماء المفتوحة، ووقفة عند المارينا. المرشد بيتكلم عن المدينة اللي كانت قرية صيادين وبقت واحدة من أشهر وجهات الغوص في العالم. فيه وقت حر في السوق، والرجوع بميعاد واحد للجميع."
                : "Half a day inside Sharm itself: the great mosque, the old market, the open-air church and a stop at the marina. The guide tells the story of a fishing village that became one of the diving capitals of the world. There is free time in the market, and one fixed time for the ride back.";
        if ("t_demo_339".equals(id)) return ar(li)
                ? "عشاء بدوي في الصحرا مع ركوب جمال وقت الغروب. الرحلة بتبدأ بعربية دفع رباعي لمخيم في الوادي، رحلة جمل قصيرة، وبعدها عشاء على النار: خبز طازج، لحمة مشوية، وشاي بدوي. النجوم في سيناء حاجة تانية خالص، والمرشد بيحكي عن السما. الرجوع متأخر، فخد جاكيت."
                : "A Bedouin dinner in the desert with a camel ride at sunset. It starts with a 4x4 ride to a camp in the valley, a short camel ride, then dinner over the fire: fresh bread, grilled meat and Bedouin tea. The stars over Sinai are something else, and the guide talks you through the sky. The return is late, so bring a jacket.";
        if ("t_demo_341".equals(id)) return ar(li)
                ? "كروز مسائي على المارينا: عشاء على ظهر مركب مكشوف، موسيقى هادية، وأنوار شرم من البحر. المركب بيمشي على طول الساحل، وفيه وقفة قصيرة لتصوير الغروب قبل ما الدنيا تضلم. مناسب للعائلات وللأزواج، ومفيش فيه عوم."
                : "An evening cruise out of the marina: dinner on an open deck, quiet music, and Sharm's lights seen from the water. The boat follows the coast with a short stop to photograph the sunset before it gets dark. Good for families and couples, and there is no swimming involved.";
        return null;
    }

    /** Itinerary rows: {time, title, one-line note}. Empty when the trip has none. */
    public static String[][] plan(String id, int li) {
        if (id == null) return new String[0][];
        boolean a = ar(li);
        if ("t_demo_251".equals(id)) return a ? new String[][]{
                {"٠٩:٠٠", "المارينا والسلامة", "تسجيل، سترة نجاة، وشرح سريع من الكابتن"},
                {"٠٩:٣٠", "أول وقفة سنوركلينج", "شعاب ضحلة، مناسبة للمبتدئين"},
                {"١٠:٤٥", "الدلافين", "اللانش بيمشي هادي في المنطقة اللي بتظهر فيها"},
                {"١١:٣٠", "تاني وقفة", "شعاب أعمق شوية ومياه أهدى"},
                {"١٢:٣٠", "فاكهة ومشروب", "على ظهر اللانش قبل الرجوع"},
                {"١٣:٠٠", "الرجوع للمارينا", "نفس نقطة الانطلاق"}} : new String[][]{
                {"09:00", "Marina and safety", "Check in, life jackets, a short brief from the skipper"},
                {"09:30", "First snorkel stop", "Shallow reef, easy for beginners"},
                {"10:45", "Dolphins", "The boat runs quiet through the area they show up in"},
                {"11:30", "Second stop", "Slightly deeper reef and calmer water"},
                {"12:30", "Fruit and a drink", "On deck before the ride back"},
                {"13:00", "Back at the marina", "Same point you left from"}};
        if ("t_demo_265".equals(id)) return a ? new String[][]{
                {"١٠:٠٠", "المارينا", "تسجيل وتوزيع كروت الدخول"},
                {"١٠:٢٠", "النزول للغواصة", "قارب صغير بيوصلك للغواصة"},
                {"١٠:٤٥", "تحت الماء", "نزول لحوالي ٢٠ متر مع شرح المرشد"},
                {"١١:٤٥", "الطلوع", "مشروب ترحيبي وصور من جوه"},
                {"١٢:١٥", "الرجوع للمارينا", "وقت حر بعدها"}} : new String[][]{
                {"10:00", "Marina", "Check in and collect your boarding card"},
                {"10:20", "Transfer to the submarine", "A small boat takes you out to it"},
                {"10:45", "Under the water", "Down to about 20 metres with the guide talking"},
                {"11:45", "Surface", "Welcome drink and the photos taken inside"},
                {"12:15", "Back at the marina", "Free time after"}};
        if ("t_demo_310".equals(id)) return a ? new String[][]{
                {"٠٨:٠٠", "تحميل اليخت", "فطار خفيف وسلامة"},
                {"٠٩:٣٠", "أول وقفة عند تيران", "سنوركلينج على شعاب محمية"},
                {"١٢:٠٠", "غدا على الظهر", "ساخن، ومعاه سلطة ومشروب"},
                {"١٤:٠٠", "تاني وقفة", "شعاب الجزيرة من الناحية الهادية"},
                {"١٦:٣٠", "الرجوع", "قبل المغرب بساعة"}} : new String[][]{
                {"08:00", "Boarding", "Light breakfast and the safety brief"},
                {"09:30", "First stop at Tiran", "Snorkelling the protected reef"},
                {"12:00", "Lunch on deck", "Hot, with salad and a drink"},
                {"14:00", "Second stop", "The sheltered side of the island reef"},
                {"16:30", "Heading back", "An hour before sunset"}};
        if ("t_demo_316".equals(id)) return a ? new String[][]{
                {"٠٨:٣٠", "الانطلاق من المارينا", "شرح السلامة وتوزيع المعدات"},
                {"١٠:٠٠", "راس محمد", "أول وقفة سنوركلينج على الحافة"},
                {"١٢:٣٠", "غدا على القارب", "وبعدين وقت للراحة"},
                {"١٤:٠٠", "جزيرة البيضاء", "مياه ضحلة ورمل أبيض"},
                {"١٦:٠٠", "الرجوع", "وصول المارينا قبل المغرب"}} : new String[][]{
                {"08:30", "Leaving the marina", "Safety brief and gear handed out"},
                {"10:00", "Ras Mohammed", "First snorkel stop on the wall"},
                {"12:30", "Lunch on the boat", "Then time to rest"},
                {"14:00", "White Island", "Shallow water over white sand"},
                {"16:00", "Back", "At the marina before sunset"}};
        if ("t_demo_324".equals(id)) return a ? new String[][]{
                {"١٥:٠٠", "الانطلاق", "تدريب قصير على العربية الرباعية"},
                {"١٥:٤٥", "الكثبان", "جولة في الرمل المفتوح"},
                {"١٦:٤٥", "استراحة بدوية", "شاي ونبذة عن حياة القبيلة"},
                {"١٧:٤٥", "الغروب", "وقفة تصوير على الجبل"},
                {"١٨:٣٠", "العشاء", "على النار مع موسيقى"}} : new String[][]{
                {"15:00", "Set off", "A short lesson on the quad first"},
                {"15:45", "The dunes", "Open sand, one behind the other"},
                {"16:45", "Bedouin stop", "Tea and a word about life out here"},
                {"17:45", "Sunset", "A photo stop on the ridge"},
                {"18:30", "Dinner", "Over the fire, with music"}};
        if ("t_demo_328".equals(id)) return a ? new String[][]{
                {"٠٩:٣٠", "الجامع الكبير", "زيارة قصيرة واحترام قواعد المكان"},
                {"١٠:٣٠", "السوق القديم", "وقت حر للتسوق"},
                {"١٢:٠٠", "الكنيسة", "وقفة تعريفية"},
                {"١٢:٤٥", "المارينا", "مشروب وصور"},
                {"١٣:٣٠", "الرجوع للفندق", "ميعاد واحد للجميع"}} : new String[][]{
                {"09:30", "The great mosque", "A short visit, dress code applies"},
                {"10:30", "Old market", "Free time to shop"},
                {"12:00", "The church", "A short stop with the guide"},
                {"12:45", "The marina", "A drink and photos"},
                {"13:30", "Back to the hotel", "One fixed time for everyone"}};
        if ("t_demo_339".equals(id)) return a ? new String[][]{
                {"١٦:٠٠", "الانطلاق بالعربية", "لمخيم في الوادي"},
                {"١٦:٤٥", "ركوب الجمال", "جولة قصيرة وقت الغروب"},
                {"١٨:٠٠", "العشاء البدوي", "خبز طازج ولحمة مشوية"},
                {"١٩:٣٠", "النجوم والحكايات", "شرح من المرشد عن السما"},
                {"٢١:٠٠", "الرجوع", "متأخر، خد جاكيت"}} : new String[][]{
                {"16:00", "Off by 4x4", "To a camp in the valley"},
                {"16:45", "Camel ride", "A short loop at sunset"},
                {"18:00", "Bedouin dinner", "Fresh bread and grilled meat"},
                {"19:30", "Stars and stories", "The guide on the sky over Sinai"},
                {"21:00", "Back", "Late, so bring a jacket"}};
        if ("t_demo_341".equals(id)) return a ? new String[][]{
                {"١٧:٣٠", "التحميل", "على مركب مكشوف من المارينا"},
                {"١٨:٠٠", "الانطلاق", "على طول الساحل"},
                {"١٨:٤٥", "وقفة الغروب", "تصوير قبل ما الدنيا تضلم"},
                {"١٩:٣٠", "العشاء", "على الظهر مع موسيقى هادية"},
                {"٢١:٠٠", "الرجوع", "لنفس المارينا"}} : new String[][]{
                {"17:30", "Boarding", "An open boat out of the marina"},
                {"18:00", "Set off", "Along the coast"},
                {"18:45", "Sunset stop", "Photos before it gets dark"},
                {"19:30", "Dinner", "On deck with quiet music"},
                {"21:00", "Back", "Same marina"}};
        return new String[0][];
    }

    /** Article ids in the order they appear on the list screen. */
    public static final String[] ARTICLE_IDS = {"sharm", "rasmo", "tiran", "catherine", "cairo", "luxor"};

    /** Article titles. */
    public static String articleTitle(String id, int li) {
        boolean a = ar(li);
        if ("sharm".equals(id)) return a ? "شرم الشيخ: المدينة بين الصحرا والبحر" : "Sharm El Sheikh: the town between desert and sea";
        if ("rasmo".equals(id)) return a ? "راس محمد: أول محمية طبيعية في مصر" : "Ras Mohammed: Egypt's first marine park";
        if ("tiran".equals(id)) return a ? "جزيرة تيران وخليج العقبة" : "Tiran Island and the Gulf of Aqaba";
        if ("catherine".equals(id)) return a ? "سانت كاترين وجبل موسى" : "Saint Catherine and Mount Sinai";
        if ("cairo".equals(id)) return a ? "القاهرة: الأهرامات والمتحف المصري" : "Cairo: the pyramids and the Egyptian Museum";
        if ("luxor".equals(id)) return a ? "الأقصر وأسوان: متحف مفتوح" : "Luxor and Aswan: an open-air museum";
        return "";
    }

    /** A short line under the title on the list screen. */
    public static String articleKicker(String id, int li) {
        boolean a = ar(li);
        if ("sharm".equals(id)) return a ? "٥ دقايق قراية · سيناء" : "5 min read · Sinai";
        if ("rasmo".equals(id)) return a ? "٤ دقايق قراية · البحر الأحمر" : "4 min read · Red Sea";
        if ("tiran".equals(id)) return a ? "٤ دقايق قراية · خليج العقبة" : "4 min read · Gulf of Aqaba";
        if ("catherine".equals(id)) return a ? "٦ دقايق قراية · جبال سيناء" : "6 min read · Sinai mountains";
        if ("cairo".equals(id)) return a ? "٦ دقايق قراية · القاهرة" : "6 min read · Cairo";
        if ("luxor".equals(id)) return a ? "٥ دقايق قراية · الصعيد" : "5 min read · Upper Egypt";
        return "";
    }

    /** Article body, paragraphs separated by a blank line. */
    public static String articleBody(String id, int li) {
        boolean a = ar(li);
        if ("sharm".equals(id)) return a
                ? "شرم الشيخ كانت قرية صيادين صغيرة على راس خليج العقبة، ولحد الستينات مكانش فيها غير شوية بيوت وشعاب. بعد ما اتفتحت الكنيسة والجامع وبدأ الغوص، المدينة اتغيرت بالكامل وبقت واحدة من أشهر وجهات الغوص في العالم.\n\nاللي بيميز شرم إنك بتقدر في نفس اليوم تشوف الصحرا والبحر. من ناحية فيها جبل وسهول مفتوحة، ومن ناحية تانية شعاب على بعد مترين من الشط. والغطس مش لازم يكون غطس عميق: فيه مواقع ضحلة جدا بتشوف فيها سمك أكتر من اللي هتشوفه في مكان تاني.\n\nأحسن وقت للزيارة من مارس لأكتوبر، لكن الشتا هادي ورخيص ومياه البحر بتفضل دافية نسبيا. المارينا هي قلب المدينة في الليل، والسوق القديم هو المكان اللي تلاقي فيه الهدايا والمشغولات البدوية.\n\nخد معاك كريم شمس وقميص قطني، واشرب مياه أكتر من اللي انت متعود عليه. الحرارة هنا بتحسسك إنك مش عرقان، وده اللي بيعمل مشاكل للناس."
                : "Sharm El Sheikh was a small fishing village at the head of the Gulf of Aqaba, and until the 1960s it was little more than a few houses and a reef. Once the church and the mosque were built and divers started arriving, the town changed completely and became one of the diving capitals of the world.\n\nWhat makes Sharm unusual is that you can see desert and sea on the same day. One side is mountain and open plain, the other is reef a couple of metres off the beach. And diving does not have to mean deep diving: the shallow sites here hold more fish than most places hold at any depth.\n\nThe best months are March to October, though winter is quiet, cheap and the water stays relatively warm. The marina is the centre of the town at night, and the old market is where you find gifts and Bedouin work.\n\nBring sun cream and a cotton shirt, and drink more water than you are used to. The heat here does not make you feel sweaty, which is exactly what catches people out.";
        if ("rasmo".equals(id)) return a
                ? "راس محمد هي أول محمية بحرية في مصر، اتعملت سنة ١٩٨٣ عند النقطة اللي البحر فيها بيتقسم لخليج السويس وخليج العقبة. المساحة حوالي ٤٨٠ كيلومتر مربع، أغلبها مياه، وده اللي بيخليها مختلفة عن أي محمية تانية في البلد.\n\nالشعاب هنا مش بس جميلة، هي كمان من أكتر الشعاب حياة في البحر الأحمر. الحافة بتقع لمسافة كبيرة تحت الماء، فبتلاقي السمك الكبير قريب من السطح. في مواقع زي شارك ريف ويولاندا ريف الغطس بيمشي على طول الحافة والمنظر بيتغير كل دقيقة.\n\nالمحمية كمان فيها جزء بري: بحيرة مسيرة للطيور المهاجرة، وشجر المانجروف، وسهول فيها غزلان. فيه مسار بتمشي فيه بالعربية وبتشوف حفريات وقواقع متحجرة عمرها ملايين السنين.\n\nالقواعد بسيطة ومهمة: ممنوع تلمس الشعاب، ممنوع الصيد، وممنوع تاخد أي حاجة من البحر. المرشدين بيراقبوا ده بجدية، والغرامة على المخالفة مش بسيطة."
                : "Ras Mohammed is Egypt's first marine park, created in 1983 at the point where the sea splits into the Gulf of Suez and the Gulf of Aqaba. It covers around 480 square kilometres, most of it water, which is what makes it different from any other reserve in the country.\n\nThe reef here is not only beautiful, it is some of the most alive in the Red Sea. The wall drops far below, so big fish come close to the surface. At sites like Shark Reef and Yolanda Reef you drift along the edge and the scene changes every minute.\n\nThe park also has a land side: a lake that migrating birds use, mangrove trees, and plains with gazelle. A marked track takes you past fossils and shells that are millions of years old.\n\nThe rules are short and they matter: do not touch the reef, do not fish, and do not take anything out of the water. Rangers take this seriously, and the fine is not small.";
        if ("tiran".equals(id)) return a
                ? "جزيرة تيران بتقع عند مدخل خليج العقبة، وبينها وبين راس محمد ممر مائي عمقه بيوصل لـ ٢٥٠ متر. الممر ده هو اللي بيدخل منه الماء للمياه الضحلة في الخليج، وده السبب إن الشعاب هناك في حالة ممتازة.\n\nالجزيرة نفسها مش مسموح فيها بالنزول، وهي محمية عسكرية وطبيعية في نفس الوقت. القوارب بتقف قريب من الشعاب حوالين الجزيرة، والغطس بيبقى في مواقع زي جوردون ريف ووودهاوس ريف. في الصيف الميه بتبقى صافية لدرجة إنك تشوف القاع من على سطح القارب.\n\nالرحلة ليها طابع مختلف عن راس محمد: أطول، أهدى، وفيها وقت أكتر على القارب. الغدا بيتقدم على الظهر، والناس عادة بتقعد على السطح بعد الأكل وتشوف الجبل من ناحية السعودية في الأفق.\n\nلو بتحب السنوركلينج بس ومش غطس، تيران من أحسن الاختيارات لأن الشعاب بتبدأ من عمق صغير جدا."
                : "Tiran Island sits at the mouth of the Gulf of Aqaba, with a channel between it and Ras Mohammed that drops to 250 metres. That channel is what feeds clean water into the shallow gulf, and it is why the reef out there is in such good condition.\n\nYou cannot land on the island: it is a military and nature reserve at the same time. Boats anchor near the reef around it, and the diving is at sites like Gordon Reef and Woodhouse Reef. In summer the water is clear enough to see the bottom from the deck.\n\nThe trip feels different from Ras Mohammed: longer, calmer, with more time on the boat. Lunch is served on deck, and most people sit up top afterwards watching the Saudi mountains on the horizon.\n\nIf you snorkel rather than dive, Tiran is one of the best choices there is, because the reef starts in very shallow water.";
        if ("catherine".equals(id)) return a
                ? "سانت كاترين هي أعلى نقطة مأهولة في سيناء، حوالي ١٥٠٠ متر فوق سطح البحر، وفيها دير يعود للقرن السادس ومبني حول الشجرة اللي بيتقال إنها شجرة العليقة. الدير نفسه موقع تراث عالمي، وجواه أيقونات ومخطوطات من أقدم اللي موجودة.\n\nالرحلة بتبدأ عادة بالليل عشان توصل القمة قبل الشروق. الطلوع بياخد من ساعتين لتلاتة حسب سرعتك، وفيه مسارين: واحد طويل سهل نسبيا وواحد قصير وفيه ٣٧٥٠ درجة حجرية. الاتنين بيمشوا مع مرشد بدوي.\n\nفوق فيه كنيسة صغيرة وجامع، والمنظر مع الشروق على جبال سيناء حاجة مش بتتنسى. الجو فوق بارد حتى في الصيف، فخد جاكيت وغطا للراس.\n\nنصيحة عملية: اطلع مع مجموعة، خد مصباح، واشرب قبل ما تطلع. والنزلة بتبقى أسهل بكتير من الطلعة، بس الركبة هي اللي بتتكلم في الآخر."
                : "Saint Catherine sits at the highest inhabited point in Sinai, around 1,500 metres above the sea, and holds a sixth-century monastery built around the tree said to be the burning bush. The monastery is a World Heritage site, and inside are icons and manuscripts among the oldest anywhere.\n\nThe trip usually starts at night so you reach the summit before sunrise. The climb takes two to three hours depending on your pace, and there are two routes: a longer, gentler path and a short one with 3,750 stone steps. Both go with a Bedouin guide.\n\nAt the top there is a small chapel and a mosque, and the view at sunrise over the Sinai mountains is hard to forget. It is cold up there even in summer, so bring a jacket and something for your head.\n\nPractical advice: go up with a group, carry a torch, and drink before you start. The way down is much easier than the way up, but your knees will have an opinion by the end.";
        if ("cairo".equals(id)) return a
                ? "القاهرة مدينة كبيرة وصاخبة، وأول مرة تزورها ممكن تحس إنها كتير. الحل إنك تختار حاجتين أو تلاتة في اليوم وتمشي عليهم بهدوء. الأهرامات في الجيزة على بعد نص ساعة من وسط البلد، وأحسن وقت لزيارتها الصبح بدري قبل الحرارة والزحمة.\n\nالمتحف المصري في التحرير فيه القطع الأصلية اللي الناس بتيجي مخصوص عشانها، والمتحف المصري الكبير في الجيزة أكبر وأحدث. الاتنين مختلفين، والاختيار بينهم بيعتمد على وقتك.\n\nخان الخليلي هو السوق القديم، وأحسن وقت ليه بعد المغرب لما الدنيا بتنور. القاهرة القبطية والإسلامية فيهم شوارع كاملة تستاهل المشي: جامع ابن طولون، شارع المعز، والكنيسة المعلقة.\n\nالمواصلات أسهل بكتير مع تطبيق، والمترو نضيف وسريع لو مشيت في خطوطه. أهم حاجة: اشرب مياه معلبة، ومتخططش لأكتر من حاجتين في اليوم."
                : "Cairo is big and loud, and the first visit can feel like too much. The trick is to pick two or three things a day and take them slowly. The pyramids at Giza are half an hour from the centre, and the time to see them is early morning, before the heat and the crowds.\n\nThe Egyptian Museum in Tahrir holds the original pieces people come for, and the Grand Egyptian Museum at Giza is larger and newer. They are different experiences, and which one you choose depends on your time.\n\nKhan el-Khalili is the old market, and the time for it is after sunset when the lanes light up. Coptic and Islamic Cairo are whole streets worth walking: the Ibn Tulun mosque, Al-Muizz street, and the Hanging Church.\n\nGetting around is much easier with a ride app, and the metro is clean and fast if you stay on its lines. Above all: drink bottled water, and do not plan more than two things a day.";
        if ("luxor".equals(id)) return a
                ? "الأقصر هي المدينة اللي بيسموها المتحف المفتوح، والسبب إن معابدها ومقابرها مش جوه متحف، هي في المكان اللي اتبنت فيه. الكرنك والأقصر على الضفة الشرقية، ووادي الملوك والمعبد البحري في البر الغربي.\n\nأحسن طريقة للتنقل هي المركب الشراعي وقت الغروب، والباقي بالعربيات. لازم تصحى بدري لو عايز وادي الملوك قبل الزحمة، والجو جوه المقابر سخن ورطب.\n\nأسوان أبعد جنوبا وهادية أكتر: جزيرة النباتات، معبد فيلة، والسد العالي. من أسوان تقدر تروح أبو سمبل في يوم طويل، أو تركب فلوكة وتقعد على النيل من غير خطة.\n\nفي الشتا الجو مثالي، وفي الصيف الحرارة شديدة فخليك في الصبح والآخر بعد العصر. وأهم نصيحة: خد مرشد في الأقصر، الفرق في الفهم كبير جدا."
                : "Luxor is the city people call an open-air museum, and the reason is simple: its temples and tombs are not inside a museum, they stand where they were built. Karnak and Luxor are on the east bank, the Valley of the Kings and the mortuary temples on the west.\n\nThe best way to move is a felucca at sunset, and cars for the rest. You have to start early for the Valley of the Kings, and it is hot and humid inside the tombs.\n\nAswan is further south and much quieter: the botanical island, Philae temple and the High Dam. From Aswan you can do Abu Simbel in a long day, or take a felucca and sit on the Nile with no plan at all.\n\nIn winter the weather is perfect; in summer it is fierce, so keep to the morning and the late afternoon. And the single best piece of advice: take a guide in Luxor. The difference in what you understand is enormous.";
        return "";
    }

    // ---------- FAQ: the questions guests actually ask before they book ----------
    public static final int FAQ_COUNT = 7;

    public static String faqQ(int i, int li) {
        boolean a = li == 3;
        if (i == 0) return a ? "إزاي بدفع؟" : "How do I pay?";
        if (i == 1) return a ? "ألغي الحجز إزاي؟" : "How do I cancel?";
        if (i == 2) return a ? "نقطة الالتقاء فين؟" : "Where is the meeting point?";
        if (i == 3) return a ? "السعر شامل إيه؟" : "What does the price include?";
        if (i == 4) return a ? "لو الجو وحش؟" : "What happens if the weather is bad?";
        if (i == 5) return a ? "ينفع أدفع فيزا أو تحويل؟" : "Can I pay by card or transfer?";
        if (i == 6) return a ? "أجيب معايا إيه؟" : "What should I bring?";
        return "";
    }

    public static String faqA(int i, int li) {
        boolean a = li == 3;
        if (i == 0) return a
                ? "الدفع كاش للمرشد يوم الرحلة، بالجنيه أو بالدولار. مفيش دفع أونلاين، ومفيش أي رسوم زيادة على السعر اللي شايفه في التطبيق. لو محتاج طريقة تانية كلّمنا على واتساب قبل الرحلة."
                : "Payment is cash to your guide on the day, in Egyptian pounds or US dollars. There is no online payment and no extra fee on top of the price you see in the app. If you need another arrangement, message us on WhatsApp before the trip.";
        if (i == 1) return a
                ? "تقدر تلغي من «حجوزاتي» في أي وقت. الإلغاء مجاني لحد ١٢ ساعة قبل ميعاد الرحلة، وبعد كده بنحتاج نكلّم المرشد لأن المقعد بقى محجوز باسمك. المبلغ المدفوع بيرجع كاش من المرشد في نفس اليوم."
                : "You can cancel from My Bookings at any time. Cancellation is free up to 12 hours before the start; after that we need to speak to the guide, because the seat is held for you. Any cash already paid is returned by the guide the same day.";
        if (i == 2) return a
                ? "المرشد بيستقبلك من فندقك أو من العنوان اللي كتبته وقت الحجز، والتوقيت بيتبعتلك في رسالة تأكيد. لو مكانك بعيد عن المنطقة، كلّمنا وبنظبط نقطة قريبة منك. بيفضل تبقى جاهز قبل الميعاد بـ ١٠ دقايق."
                : "Your guide picks you up from your hotel or the address you wrote when booking, and the time is in your confirmation. If you are staying outside the area, message us and we will arrange a nearby point. Please be ready 10 minutes before the time.";
        if (i == 3) return a
                ? "السعر بيشمل المواصلات من والى مكان الالتقاء، المرشد، تذاكر الدخول للمحميات والمواقع اللي في البرنامج، والمياه. مش شامل: المشروبات الإضافية، التصوير المدفوع، الإكرامية، وأي حاجة مكتوب عليها «اختياري» في البرنامج."
                : "The price covers transport to and from the meeting point, the guide, entry tickets to the reserves and sites on the itinerary, and water. Not included: extra drinks, paid photography, tips, and anything marked optional in the itinerary.";
        if (i == 4) return a
                ? "البحر أحيانًا بيقفل المحمية أو ميناء القوارب، وساعتها بنعرض عليك تاريخ تاني أو نرجّع المبلغ كامل. القرار بيوصلك على واتساب قبل الميعاد بوقت كافي، ومش بنسيبك تستنى في المكان."
                : "The sea sometimes closes a reserve or the boat harbour. If that happens we offer another date or a full refund. You hear from us on WhatsApp with enough notice, and we never leave you waiting at the pickup point.";
        if (i == 5) return a
                ? "حاليًا كاش بس. الدفع بالفيزا أو التحويل مش متاح في التطبيق لحد الآن، ولو ده اتغير هيبقى مكتوب هنا وهتلاقي الخيار في شاشة الحجز."
                : "Cash only for now. Card and bank transfer are not available in the app yet; if that changes it will be written here and you will see the option on the booking screen.";
        if (i == 6) return a
                ? "شوف قائمة «جهّز شنطتك» في صفحة الرحلة، فيها اللي بتاخده معاك حسب نوع الرحلة. الأساسيات دايمًا: مياه، واقي شمس، وقبعة، وكاش صغير للإكرامية."
                : "Open the packing list on the trip page: it lists what to bring for that kind of trip. The basics are always water, sun cream, a hat and a little cash for tips.";
        return "";
    }

    // ---------- packing: what to take, by kind of trip ----------
    public static String[] packing(String cat, int li) {
        boolean a = li == 3;
        if ("sea-excursions".equals(cat)) return a
                ? new String[]{"مايوه أو شورت سباحة", "فوطة بحر", "واقي شمس (مرطب ومقاوم للمياه)", "قبعة ونضافة شمس", "شنطة مقاومة للمياه للموبايل", "شبشب", "مياه (٢ لتر على الأقل)", "كاش صغير للإكرامية"}
                : new String[]{"Swimsuit or swim shorts", "Beach towel", "Sun cream (water resistant)", "Hat and sunglasses", "Waterproof bag for your phone", "Flip flops", "Water (at least 2 litres)", "Small cash for tips"};
        if ("safari-excursions".equals(cat)) return a
                ? new String[]{"جزمة مقفولة", "بنطلون طويل", "جاكيت خفيف (الصحرا بتبرد بالليل)", "قبعة", "مياه (٣ لتر)", "كريم حشرات", "كاميرا أو موبايل بشاحن", "كاش صغير"}
                : new String[]{"Closed shoes", "Long trousers", "Light jacket (the desert gets cold at night)", "Hat", "Water (3 litres)", "Insect repellent", "Camera or phone with a power bank", "Small cash"};
        if ("adventures-trips".equals(cat)) return a
                ? new String[]{"جزمة رياضية أو تريكينج", "هدوم مريحة", "شنطة ظهر صغيرة", "مياه", "واقي شمس", "قبعة", "بدل هدوم في العربية"}
                : new String[]{"Trainers or walking shoes", "Comfortable clothes", "Small backpack", "Water", "Sun cream", "Hat", "A change of clothes in the car"};
        if ("spa-turkish-bath".equals(cat)) return a
                ? new String[]{"فوطة (أو اطلبها في المكان)", "شبشب", "هدوم تغيير", "شنطة صغيرة للحاجات الشخصية"}
                : new String[]{"Towel (or ask for one on site)", "Slippers", "A change of clothes", "A small bag for your things"};
        if ("activities".equals(cat)) return a
                ? new String[]{"هدوم مريحة", "مياه", "واقي شمس", "كاش صغير"}
                : new String[]{"Comfortable clothes", "Water", "Sun cream", "Small cash"};
        return a
                ? new String[]{"بطاقة هوية أو جواز سفر", "مياه", "واقي شمس", "قبعة", "كاش صغير للإكرامية", "شاحن أو بطارية متنقلة"}
                : new String[]{"ID or passport", "Water", "Sun cream", "Hat", "Small cash for tips", "Charger or power bank"};
    }
}
