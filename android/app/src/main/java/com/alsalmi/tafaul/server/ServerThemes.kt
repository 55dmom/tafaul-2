package com.alsalmi.tafaul

// W6 — built-in occasion themes (port of App/Themes39.swift) + their decorations (App/Decor310Model.swift DecorSets,
// ThemeIconSets, App/Decor310.swift InScreenIcons) + ThemeResolver. Data only; core draws the decorations.

import java.util.Calendar

enum class ThemeMode { forced, optional, hidden; companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } } }

class OccasionTheme(
    val id: String, val palette: Palette, val accent: SafeColor, val icon: String, val color: SafeColor,
    val name: Map<String, String>, val cardTitle: Map<String, String>, val cardBody: Map<String, String>,
) {
    val option: ThemeOption get() = ThemeOption(id, LText(name)?.text ?: id, palette, accent, true, DecorSets.builtin[id])
    /** The greeting card. Its id carries the Hijri (Umm al-Qura) year, so a card closed last year shows again next year. */
    val card: ServerCard? get() {
        val y = HijriYear.current()
        return ServerCard.parse(org.json.JSONObject().apply {
            put("id", "$id-$y"); put("title", org.json.JSONObject(cardTitle)); put("body", org.json.JSONObject(cardBody))
            put("icon", icon); put("color", color.name); put("position", "top"); put("dismissible", true)
        })
    }

    companion object {
        fun get(id: String) = all.firstOrNull { it.id == id }
        val all: List<OccasionTheme> = listOf(
        OccasionTheme("ramadan", Palette.midnight, SafeColor.gold, "moon.stars.fill", SafeColor.gold,
            mapOf("ar" to "رمضان", "en" to "Ramadan", "zh-Hans" to "斋月", "hi" to "रमज़ान", "es" to "Ramadán", "fr" to "Ramadan", "bn" to "রমজান", "pt" to "Ramadã", "ru" to "Рамадан", "id" to "Ramadan", "ur" to "رمضان"),
            mapOf("ar" to "رمضان مبارك 🌙", "en" to "Ramadan Mubarak 🌙", "zh-Hans" to "斋月吉庆 🌙", "hi" to "रमज़ान मुबारक 🌙", "es" to "Ramadán Mubarak 🌙", "fr" to "Ramadan Moubarak 🌙", "bn" to "রমজান মোবারক 🌙", "pt" to "Ramadã Mubarak 🌙", "ru" to "Благословенного Рамадана 🌙", "id" to "Ramadan Mubarak 🌙", "ur" to "رمضان مبارک 🌙"),
            mapOf("ar" to "تقبّل الله منا ومنكم صالح الأعمال.", "en" to "May Allah accept our good deeds and yours.", "zh-Hans" to "愿真主接受我们和你们的善功。", "hi" to "अल्लाह हमारे और आपके नेक कामों को क़बूल करे।", "es" to "Que Allah acepte nuestras buenas obras y las vuestras.", "fr" to "Qu’Allah accepte nos bonnes œuvres et les vôtres.", "bn" to "আল্লাহ আমাদের ও আপনাদের সৎকর্ম কবুল করুন।", "pt" to "Que Allah aceite as nossas boas obras e as vossas.", "ru" to "Пусть Аллах примет наши и ваши благие дела.", "id" to "Semoga Allah menerima amal saleh kami dan kalian.", "ur" to "اللہ ہمارے اور آپ کے نیک اعمال قبول فرمائے۔")),
        OccasionTheme("eid-fitr", Palette.emerald, SafeColor.gold, "gift.fill", SafeColor.emerald,
            mapOf("ar" to "عيد الفطر", "en" to "Eid al-Fitr", "zh-Hans" to "开斋节", "hi" to "ईद-उल-फ़ित्र", "es" to "Eid al-Fitr", "fr" to "Aïd el-Fitr", "bn" to "ঈদুল ফিতর", "pt" to "Eid al-Fitr", "ru" to "Ураза-байрам", "id" to "Idulfitri", "ur" to "عید الفطر"),
            mapOf("ar" to "عيدكم مبارك 🎉", "en" to "Eid Mubarak 🎉", "zh-Hans" to "开斋节快乐 🎉", "hi" to "ईद मुबारक 🎉", "es" to "Eid Mubarak 🎉", "fr" to "Aïd Moubarak 🎉", "bn" to "ঈদ মোবারক 🎉", "pt" to "Eid Mubarak 🎉", "ru" to "С праздником Ид! 🎉", "id" to "Selamat Idulfitri 🎉", "ur" to "عید مبارک 🎉"),
            mapOf("ar" to "تقبّل الله منا ومنكم، وكل عام وأنتم بخير.", "en" to "May Allah accept from us and from you. Happy Eid to you all.", "zh-Hans" to "愿真主接受我们和你们的功修，祝大家节日快乐。", "hi" to "अल्लाह हमसे और आपसे क़बूल करे, आप सबको ईद मुबारक।", "es" to "Que Allah acepte de nosotros y de vosotros. ¡Feliz Eid a todos!", "fr" to "Qu’Allah accepte de nous et de vous. Bonne fête à tous !", "bn" to "আল্লাহ আমাদের ও আপনাদের থেকে কবুল করুন। সবাইকে ঈদের শুভেচ্ছা।", "pt" to "Que Allah aceite de nós e de vós. Feliz Eid a todos!", "ru" to "Пусть Аллах примет от нас и от вас. С праздником всех вас!", "id" to "Semoga Allah menerima dari kami dan dari kalian. Selamat hari raya.", "ur" to "اللہ ہم سے اور آپ سے قبول فرمائے، آپ سب کو عید مبارک۔")),
        OccasionTheme("dhul-hijjah", Palette.desert, SafeColor.gold, "sun.max.fill", SafeColor.orange,
            mapOf("ar" to "العشر من ذي الحجة", "en" to "First ten days of Dhul-Hijjah", "zh-Hans" to "都尔黑哲月前十天", "hi" to "ज़ुल-हिज्जा के पहले दस दिन", "es" to "Los diez días de Dhul-Hiyyah", "fr" to "Les dix jours de Dhou al-Hijja", "bn" to "জিলহজের প্রথম দশ দিন", "pt" to "Os dez dias de Dhul-Hijjah", "ru" to "Десять дней зуль-хиджжа", "id" to "Sepuluh hari Zulhijah", "ur" to "ذوالحجہ کے دس دن"),
            mapOf("ar" to "العشر من ذي الحجة", "en" to "The first ten days of Dhul-Hijjah", "zh-Hans" to "都尔黑哲月前十天", "hi" to "ज़ुल-हिज्जा के पहले दस दिन", "es" to "Los diez días de Dhul-Hiyyah", "fr" to "Les dix jours de Dhou al-Hijja", "bn" to "জিলহজের প্রথম দশ দিন", "pt" to "Os dez dias de Dhul-Hijjah", "ru" to "Десять дней зуль-хиджжа", "id" to "Sepuluh hari pertama Zulhijah", "ur" to "ذوالحجہ کے دس دن"),
            mapOf("ar" to "أيام فاضلة، أكثِروا فيها من الذكر والعمل الصالح.", "en" to "Blessed days: increase your remembrance of Allah and your good deeds.", "zh-Hans" to "这是尊贵的日子，请多记念真主、多行善功。", "hi" to "ये फ़ज़ीलत वाले दिन हैं, इनमें ज़िक्र और नेक काम ज़्यादा करें।", "es" to "Días excelentes: aumentad el recuerdo de Allah y las buenas obras.", "fr" to "Des jours de grand mérite : multipliez le rappel d’Allah et les bonnes œuvres.", "bn" to "ফজিলতপূর্ণ দিন; এ দিনগুলোতে বেশি বেশি জিকির ও নেক আমল করুন।", "pt" to "Dias de grande mérito: aumentai a lembrança de Allah e as boas obras.", "ru" to "Достойные дни: больше поминайте Аллаха и совершайте благие дела.", "id" to "Hari-hari yang utama, perbanyaklah zikir dan amal saleh.", "ur" to "فضیلت والے دن ہیں، ان میں ذکر اور نیک اعمال زیادہ کریں۔")),
        OccasionTheme("arafah", Palette.desert, SafeColor.orange, "sunrise.fill", SafeColor.orange,
            mapOf("ar" to "يوم عرفة", "en" to "Day of Arafah", "zh-Hans" to "阿拉法特日", "hi" to "अरफ़ा का दिन", "es" to "Día de Arafah", "fr" to "Jour d’Arafat", "bn" to "আরাফার দিন", "pt" to "Dia de Arafah", "ru" to "День Арафа", "id" to "Hari Arafah", "ur" to "یومِ عرفہ"),
            mapOf("ar" to "يوم عرفة", "en" to "Day of Arafah", "zh-Hans" to "阿拉法特日", "hi" to "अरफ़ा का दिन", "es" to "Día de Arafah", "fr" to "Jour d’Arafat", "bn" to "আরাফার দিন", "pt" to "Dia de Arafah", "ru" to "День Арафа", "id" to "Hari Arafah", "ur" to "یومِ عرفہ"),
            mapOf("ar" to "تذكير بصيام يوم عرفة لغير الحاج، والإكثار من الدعاء.", "en" to "A reminder to fast the Day of Arafah if you are not on Hajj, and to make plenty of du’a.", "zh-Hans" to "提醒：未朝觐者请在阿拉法特日封斋，并多做祈祷。", "hi" to "याद दिलाना: जो हज पर नहीं हैं वे अरफ़ा का रोज़ा रखें और ज़्यादा दुआ करें।", "es" to "Recordatorio: ayunar el Día de Arafah si no estás en el Hajj, y hacer mucha súplica.", "fr" to "Rappel : jeûner le jour d’Arafat pour qui n’est pas au Hajj, et multiplier les invocations.", "bn" to "স্মরণ: যারা হজে নেই তারা আরাফার দিনে রোজা রাখুন এবং বেশি বেশি দোয়া করুন।", "pt" to "Lembrete: jejuar no Dia de Arafah para quem não está no Hajj, e fazer muitas súplicas.", "ru" to "Напоминание: поститься в день Арафа тем, кто не совершает хадж, и больше обращаться с мольбами.", "id" to "Pengingat puasa Arafah bagi yang tidak berhaji, dan memperbanyak doa.", "ur" to "یاد دہانی: جو حج پر نہیں وہ یومِ عرفہ کا روزہ رکھیں اور دعا زیادہ کریں۔")),
        OccasionTheme("eid-adha", Palette.steel, SafeColor.gold, "gift.fill", SafeColor.teal,
            mapOf("ar" to "عيد الأضحى", "en" to "Eid al-Adha", "zh-Hans" to "宰牲节", "hi" to "ईद-उल-अज़हा", "es" to "Eid al-Adha", "fr" to "Aïd al-Adha", "bn" to "ঈদুল আযহা", "pt" to "Eid al-Adha", "ru" to "Курбан-байрам", "id" to "Iduladha", "ur" to "عید الاضحیٰ"),
            mapOf("ar" to "عيد أضحى مبارك 🐑", "en" to "Eid al-Adha Mubarak 🐑", "zh-Hans" to "宰牲节快乐 🐑", "hi" to "ईद-उल-अज़हा मुबारक 🐑", "es" to "Eid al-Adha Mubarak 🐑", "fr" to "Aïd al-Adha Moubarak 🐑", "bn" to "ঈদুল আযহা মোবারক 🐑", "pt" to "Eid al-Adha Mubarak 🐑", "ru" to "С Курбан-байрамом! 🐑", "id" to "Selamat Iduladha 🐑", "ur" to "عید الاضحیٰ مبارک 🐑"),
            mapOf("ar" to "تقبّل الله منا ومنكم، وكل عام وأنتم بخير.", "en" to "May Allah accept from us and from you. Happy Eid to you all.", "zh-Hans" to "愿真主接受我们和你们的功修，祝大家节日快乐。", "hi" to "अल्लाह हमसे और आपसे क़बूल करे, आप सबको ईद मुबारक।", "es" to "Que Allah acepte de nosotros y de vosotros. ¡Feliz Eid a todos!", "fr" to "Qu’Allah accepte de nous et de vous. Bonne fête à tous !", "bn" to "আল্লাহ আমাদের ও আপনাদের থেকে কবুল করুন। সবাইকে ঈদের শুভেচ্ছা।", "pt" to "Que Allah aceite de nós e de vós. Feliz Eid a todos!", "ru" to "Пусть Аллах примет от нас и от вас. С праздником всех вас!", "id" to "Semoga Allah menerima dari kami dan dari kalian. Selamat hari raya.", "ur" to "اللہ ہم سے اور آپ سے قبول فرمائے، آپ سب کو عید مبارک۔")),
        OccasionTheme("hijri-new-year", Palette.ocean, SafeColor.sky, "calendar", SafeColor.sky,
            mapOf("ar" to "بداية العام الهجري", "en" to "Hijri New Year", "zh-Hans" to "伊斯兰历新年", "hi" to "हिजरी नव वर्ष", "es" to "Año Nuevo de la Hégira", "fr" to "Nouvel An de l’Hégire", "bn" to "হিজরি নববর্ষ", "pt" to "Ano Novo da Hégira", "ru" to "Новый год по хиджре", "id" to "Tahun Baru Hijriah", "ur" to "ہجری نیا سال"),
            mapOf("ar" to "عام هجري جديد", "en" to "A new Hijri year", "zh-Hans" to "伊斯兰历新的一年", "hi" to "नया हिजरी साल", "es" to "Un nuevo año de la Hégira", "fr" to "Une nouvelle année de l’Hégire", "bn" to "নতুন হিজরি বছর", "pt" to "Um novo ano da Hégira", "ru" to "Новый год по хиджре", "id" to "Tahun Hijriah baru", "ur" to "نیا ہجری سال"),
            mapOf("ar" to "بداية عام هجري جديد، جعله الله عام خير وبركة.", "en" to "The start of a new Hijri year. May Allah make it a year of goodness and blessing.", "zh-Hans" to "伊斯兰历新的一年开始了，愿真主使它成为美好与吉庆的一年。", "hi" to "नए हिजरी साल की शुरुआत, अल्लाह इसे भलाई और बरकत का साल बनाए।", "es" to "Comienza un nuevo año de la Hégira. Que Allah lo haga un año de bien y bendición.", "fr" to "Le début d’une nouvelle année de l’Hégire : qu’Allah en fasse une année de bien et de bénédiction.", "bn" to "নতুন হিজরি বছরের শুরু; আল্লাহ একে কল্যাণ ও বরকতের বছর করুন।", "pt" to "O início de um novo ano da Hégira. Que Allah o torne um ano de bem e bênção.", "ru" to "Начало нового года по хиджре. Пусть Аллах сделает его годом блага и баракята.", "id" to "Awal tahun Hijriah baru, semoga Allah menjadikannya tahun penuh kebaikan dan keberkahan.", "ur" to "نئے ہجری سال کا آغاز، اللہ اسے خیر و برکت کا سال بنائے۔")),
        OccasionTheme("ashura", Palette.violet, SafeColor.indigo, "moon.fill", SafeColor.indigo,
            mapOf("ar" to "عاشوراء", "en" to "Ashura", "zh-Hans" to "阿舒拉日", "hi" to "आशूरा", "es" to "Ashura", "fr" to "Achoura", "bn" to "আশুরা", "pt" to "Ashura", "ru" to "Ашура", "id" to "Asyura", "ur" to "عاشورہ"),
            mapOf("ar" to "يوم عاشوراء", "en" to "Day of Ashura", "zh-Hans" to "阿舒拉日", "hi" to "आशूरा का दिन", "es" to "Día de Ashura", "fr" to "Jour d’Achoura", "bn" to "আশুরার দিন", "pt" to "Dia de Ashura", "ru" to "День Ашура", "id" to "Hari Asyura", "ur" to "یومِ عاشورہ"),
            mapOf("ar" to "تذكير بصيام يوم عاشوراء، ويُستحب صيام يوم قبله.", "en" to "A reminder to fast the Day of Ashura; fasting the day before it is also recommended.", "zh-Hans" to "提醒：请在阿舒拉日封斋，也可在前一天封斋。", "hi" to "याद दिलाना: आशूरा का रोज़ा रखें, और उससे एक दिन पहले का रोज़ा भी मुस्तहब है।", "es" to "Recordatorio: ayunar el Día de Ashura; también se recomienda ayunar el día anterior.", "fr" to "Rappel : jeûner le jour d’Achoura ; il est aussi recommandé de jeûner la veille.", "bn" to "স্মরণ: আশুরার দিনে রোজা রাখুন; এর আগের দিনও রোজা রাখা মুস্তাহাব।", "pt" to "Lembrete: jejuar no Dia de Ashura; também se recomenda jejuar o dia anterior.", "ru" to "Напоминание: поститься в день Ашура; желательно поститься и днём раньше.", "id" to "Pengingat puasa Asyura, dan dianjurkan puasa sehari sebelumnya.", "ur" to "یاد دہانی: یومِ عاشورہ کا روزہ رکھیں، اور اس سے ایک دن پہلے کا روزہ بھی مستحب ہے۔")),
        OccasionTheme("white-days", Palette.graphite, SafeColor.sand, "moon.circle", SafeColor.sand,
            mapOf("ar" to "الأيام البيض", "en" to "The White Days", "zh-Hans" to "白日（每月13至15日）", "hi" to "अय्याम-ए-बीज़", "es" to "Los días blancos", "fr" to "Les jours blancs", "bn" to "আইয়ামে বীয", "pt" to "Os dias brancos", "ru" to "Белые дни", "id" to "Ayyamul Bidh", "ur" to "ایامِ بیض"),
            mapOf("ar" to "الأيام البيض", "en" to "The White Days", "zh-Hans" to "白日", "hi" to "अय्याम-ए-बीज़", "es" to "Los días blancos", "fr" to "Les jours blancs", "bn" to "আইয়ামে বীয", "pt" to "Os dias brancos", "ru" to "Белые дни", "id" to "Ayyamul Bidh", "ur" to "ایامِ بیض"),
            mapOf("ar" to "تذكير بصيام الأيام البيض: ١٣ و١٤ و١٥ من الشهر الهجري.", "en" to "A reminder to fast the White Days: the 13th, 14th and 15th of the Hijri month.", "zh-Hans" to "提醒：请在白日封斋，即伊斯兰历每月13、14、15日。", "hi" to "याद दिलाना: अय्याम-ए-बीज़ के रोज़े — हिजरी महीने की 13, 14 और 15 तारीख़।", "es" to "Recordatorio: ayunar los días blancos, el 13, 14 y 15 del mes de la Hégira.", "fr" to "Rappel : jeûner les jours blancs, les 13, 14 et 15 du mois hégirien.", "bn" to "স্মরণ: আইয়ামে বীযের রোজা — হিজরি মাসের ১৩, ১৪ ও ১৫ তারিখ।", "pt" to "Lembrete: jejuar os dias brancos, 13, 14 e 15 do mês da Hégira.", "ru" to "Напоминание: поститься в белые дни — 13, 14 и 15 числа месяца по хиджре.", "id" to "Pengingat puasa Ayyamul Bidh: tanggal 13, 14, dan 15 bulan Hijriah.", "ur" to "یاد دہانی: ایامِ بیض کے روزے — ہجری مہینے کی 13، 14 اور 15 تاریخ۔")),
        OccasionTheme("yemen-unity", Palette.yemen, SafeColor.gold, "flag.fill", SafeColor.rose,
            mapOf("ar" to "عيد الوحدة اليمنية", "en" to "Yemeni Unity Day", "zh-Hans" to "也门统一日", "hi" to "यमन एकता दिवस", "es" to "Día de la Unidad de Yemen", "fr" to "Fête de l’unité yéménite", "bn" to "ইয়েমেন ঐক্য দিবস", "pt" to "Dia da Unidade do Iêmen", "ru" to "День единства Йемена", "id" to "Hari Persatuan Yaman", "ur" to "یمن کا یومِ اتحاد"),
            mapOf("ar" to "عيد الوحدة اليمنية المجيد 🇾🇪", "en" to "Happy Yemeni Unity Day 🇾🇪", "zh-Hans" to "也门统一日快乐 🇾🇪", "hi" to "यमन एकता दिवस की शुभकामनाएँ 🇾🇪", "es" to "¡Feliz Día de la Unidad de Yemen! 🇾🇪", "fr" to "Bonne fête de l’unité yéménite 🇾🇪", "bn" to "ইয়েমেন ঐক্য দিবসের শুভেচ্ছা 🇾🇪", "pt" to "Feliz Dia da Unidade do Iêmen 🇾🇪", "ru" to "С Днём единства Йемена 🇾🇪", "id" to "Selamat Hari Persatuan Yaman 🇾🇪", "ur" to "یمن کا یومِ اتحاد مبارک 🇾🇪"),
            mapOf("ar" to "٢٢ مايو، كل عام واليمن بخير وأمن ووحدة.", "en" to "May 22: wishing Yemen peace, safety and unity every year.", "zh-Hans" to "5月22日：祝愿也门年年平安、团结。", "hi" to "22 मई: यमन को हर साल शांति, सुरक्षा और एकता की शुभकामनाएँ।", "es" to "22 de mayo: que Yemen tenga paz, seguridad y unidad cada año.", "fr" to "22 mai : paix, sécurité et unité au Yémen, chaque année.", "bn" to "২২ মে: প্রতি বছর ইয়েমেনের জন্য শান্তি, নিরাপত্তা ও ঐক্যের শুভকামনা।", "pt" to "22 de maio: paz, segurança e união para o Iêmen, todos os anos.", "ru" to "22 мая: мира, безопасности и единства Йемену каждый год.", "id" to "22 Mei: semoga Yaman selalu damai, aman, dan bersatu.", "ur" to "22 مئی: یمن کے لیے ہر سال امن، سلامتی اور اتحاد کی نیک تمنائیں۔")),
        OccasionTheme("yemen-sep26", Palette.yemen, SafeColor.gold, "flag.fill", SafeColor.rose,
            mapOf("ar" to "ثورة ٢٦ سبتمبر", "en" to "26 September Revolution Day", "zh-Hans" to "9月26日革命纪念日", "hi" to "26 सितंबर क्रांति दिवस", "es" to "Día de la Revolución del 26 de Septiembre", "fr" to "Fête de la révolution du 26 septembre", "bn" to "২৬ সেপ্টেম্বর বিপ্লব দিবস", "pt" to "Dia da Revolução de 26 de Setembro", "ru" to "День революции 26 сентября", "id" to "Hari Revolusi 26 September", "ur" to "26 ستمبر یومِ انقلاب"),
            mapOf("ar" to "ذكرى ثورة ٢٦ سبتمبر المجيدة 🇾🇪", "en" to "Happy 26 September Revolution Day 🇾🇪", "zh-Hans" to "9月26日革命纪念日快乐 🇾🇪", "hi" to "26 सितंबर क्रांति दिवस की शुभकामनाएँ 🇾🇪", "es" to "¡Feliz aniversario de la Revolución del 26 de Septiembre! 🇾🇪", "fr" to "Bonne fête de la révolution du 26 septembre 🇾🇪", "bn" to "২৬ সেপ্টেম্বর বিপ্লব দিবসের শুভেচ্ছা 🇾🇪", "pt" to "Feliz aniversário da Revolução de 26 de Setembro 🇾🇪", "ru" to "С годовщиной революции 26 сентября 🇾🇪", "id" to "Selamat Hari Revolusi 26 September 🇾🇪", "ur" to "26 ستمبر یومِ انقلاب مبارک 🇾🇪"),
            mapOf("ar" to "كل عام واليمن بخير، وأهله في أمن وسلام.", "en" to "Wishing Yemen and its people safety and peace every year.", "zh-Hans" to "祝愿也门和也门人民年年平安。", "hi" to "यमन और उसके लोगों को हर साल सुरक्षा और शांति की शुभकामनाएँ।", "es" to "Paz y seguridad para Yemen y su gente, cada año.", "fr" to "Paix et sécurité au Yémen et à son peuple, chaque année.", "bn" to "প্রতি বছর ইয়েমেন ও তার মানুষের জন্য নিরাপত্তা ও শান্তির শুভকামনা।", "pt" to "Paz e segurança para o Iêmen e o seu povo, todos os anos.", "ru" to "Мира и безопасности Йемену и его народу каждый год.", "id" to "Semoga Yaman dan rakyatnya selalu aman dan damai.", "ur" to "یمن اور اس کے لوگوں کے لیے ہر سال امن و سلامتی کی نیک تمنائیں۔")),
        OccasionTheme("saudi-national", Palette.saudi, SafeColor.emerald, "star.fill", SafeColor.emerald,
            mapOf("ar" to "اليوم الوطني السعودي", "en" to "Saudi National Day", "zh-Hans" to "沙特国庆日", "hi" to "सऊदी राष्ट्रीय दिवस", "es" to "Día Nacional de Arabia Saudí", "fr" to "Fête nationale saoudienne", "bn" to "সৌদি জাতীয় দিবস", "pt" to "Dia Nacional da Arábia Saudita", "ru" to "Национальный день Саудовской Аравии", "id" to "Hari Nasional Arab Saudi", "ur" to "سعودی قومی دن"),
            mapOf("ar" to "اليوم الوطني السعودي 💚", "en" to "Saudi National Day 💚", "zh-Hans" to "沙特国庆日 💚", "hi" to "सऊदी राष्ट्रीय दिवस 💚", "es" to "Día Nacional de Arabia Saudí 💚", "fr" to "Fête nationale saoudienne 💚", "bn" to "সৌদি জাতীয় দিবস 💚", "pt" to "Dia Nacional da Arábia Saudita 💚", "ru" to "Национальный день Саудовской Аравии 💚", "id" to "Hari Nasional Arab Saudi 💚", "ur" to "سعودی قومی دن 💚"),
            mapOf("ar" to "دام عزّك يا وطن", "en" to "May your glory endure, O homeland.", "zh-Hans" to "祖国，愿你的荣光永存。", "hi" to "ऐ वतन, तेरी शान हमेशा बनी रहे।", "es" to "¡Que tu gloria perdure, oh patria!", "fr" to "Que ta gloire perdure, ô patrie !", "bn" to "হে মাতৃভূমি, তোমার গৌরব চিরকাল অটুট থাকুক।", "pt" to "Que a tua glória perdure, ó pátria!", "ru" to "Пусть твоя слава будет вечной, о Родина!", "id" to "Semoga kejayaanmu abadi, wahai tanah air.", "ur" to "اے وطن، تیری عزت سدا قائم رہے۔")),
        )
    }
}

/** Umm al-Qura Hijri year (android.icu IslamicCalendar, API 24+). */
object HijriYear {
    fun current(): Int = runCatching {
        val c = android.icu.util.IslamicCalendar(android.icu.util.ULocale("ar_SA@calendar=islamic-umalqura"))
        c.calculationType = android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        c.timeInMillis = System.currentTimeMillis()
        c.get(android.icu.util.Calendar.YEAR)
    }.getOrElse { // rough fallback
        val y = Calendar.getInstance().get(Calendar.YEAR); ((y - 622) * 33 / 32.0).toInt() + 1
    }
}

object ThemeResolver {
    /** modes: config.themes (+ string flags theme_<id>); packThemes: every installed pack's theme in pack-id order, with the pack's title. */
    fun resolve(modes: Map<String, String>, legacyRamadan: Boolean, packThemes: List<Pair<ServerTheme, LText?>>): ThemeState {
        var forced: ThemeOption? = null
        val options = ArrayList<ThemeOption>()
        val seen = HashSet<String>()
        for (o in OccasionTheme.all) {
            when (ThemeMode.of(modes[o.id]) ?: ThemeMode.hidden) {
                ThemeMode.forced -> { if (forced == null) forced = o.option; seen.add(o.id) }
                ThemeMode.optional -> { options.add(o.option); seen.add(o.id) }
                ThemeMode.hidden -> {}
            }
        }
        var packForced: ThemeOption? = null
        for ((t, title) in packThemes) {
            val mode = modes[t.id]?.let { ThemeMode.of(it) } ?: (if (t.force) ThemeMode.forced else ThemeMode.optional)
            if (mode == ThemeMode.hidden) continue
            val name = title?.text ?: OccasionTheme.get(t.id)?.let { LText(it.name)?.text } ?: t.palette?.title ?: L("ثيم إضافي")
            val opt = ThemeOption(t.id, name, t.palette, t.accent, false, t.decor ?: DecorSets.builtin[t.id])
            if (mode == ThemeMode.forced) packForced = opt
            else if (t.id !in seen && options.none { it.id == t.id }) options.add(opt)
        }
        if (forced == null) forced = packForced
        var soft: ThemeOption? = null
        if (legacyRamadan && modes["ramadan"] == null) OccasionTheme.get("ramadan")?.let { r ->
            soft = ThemeOption("flag.ramadan_theme", LText(r.name)?.text ?: "", r.palette, r.accent, true, DecorSets.builtin["ramadan"])
        }
        return ThemeState(forced, options, soft)
    }
}

/** Built-in decoration sets (bundled flat 2D art in assets/decor, no faces/people; Saudi: palms + emblem, never the flag's Shahada). */
object DecorSets {
    /** iOS DecorItem(position, x, width, sway) → core DecorItem. */
    fun item(img: String, position: String, x: Double? = null, width: Double? = null, sway: Boolean? = null): DecorItem {
        val strip = position == "top"
        val bottom = position.startsWith("bottom")
        val defX = when { position.endsWith("leading") -> 0.08; position.endsWith("center") -> 0.5; position.endsWith("trailing") -> 0.92; else -> 0.5 }
        val sw = sway ?: (position.startsWith("top") && position != "top")
        return DecorItem(img, (x ?: defX).toFloat(), 0f, (width ?: 40.0).toFloat(), sw, false, strip, bottom)
    }
    private fun set(id: String, band: List<DecorItem>, pattern: String, opacity: Double, icons: Map<String, String>, height: Double) =
        DecorSet(id, band, pattern, opacity.toFloat(), icons, height.toFloat(), patternTint = true)

    val builtin: Map<String, DecorSet> by lazy {
        val m = HashMap<String, DecorSet>()
        m["ramadan"] = set("ramadan", listOf(
            item("lantern", "top-leading", 0.07, 34.0), item("crescent", "top-leading", 0.26, 34.0),
            item("lantern", "top-trailing", 0.74, 26.0), item("lantern", "top-trailing", 0.93, 34.0),
        ), "pattern_star", 0.07, mapOf("adhkar" to "img:icon_lantern", "fasting" to "moon.stars.fill", "tasbeeh" to "sparkles", "duas" to "moon.stars"), 86.0)
        m["eid-fitr"] = set("eid-fitr", listOf(
            item("bunting_fitr", "top"), item("balloons", "bottom-trailing", 0.9, 34.0, true), item("sparkles", "bottom-leading", 0.1, 44.0),
        ), "pattern_dots", 0.07, mapOf("favorites" to "gift.fill", "habits" to "party.popper.fill", "poems" to "sparkles"), 82.0)
        m["eid-adha"] = set("eid-adha", listOf(
            item("bunting_adha", "top"), item("sheep", "bottom-leading", 0.12, 50.0), item("sheep", "bottom-trailing", 0.88, 42.0),
        ), "pattern_star", 0.06, mapOf("habits" to "img:icon_sheep", "favorites" to "gift.fill", "prayer" to "sun.max.fill"), 84.0)
        val sunBand = listOf(item("sun_ornament", "top-leading", 0.08, 30.0), item("sparkles", "top-center", 0.5, 40.0, false), item("sun_ornament", "top-trailing", 0.92, 30.0))
        m["dhul-hijjah"] = set("dhul-hijjah", sunBand, "pattern_lattice", 0.06, mapOf("adhkar" to "sun.max.fill", "prayer" to "sunrise.fill"), 72.0)
        m["arafah"] = set("arafah", sunBand, "pattern_lattice", 0.06, mapOf("duas" to "sunrise.fill", "prayer" to "sun.max.fill"), 72.0)
        m["hijri-new-year"] = set("hijri-new-year", listOf(
            item("crescent", "top-leading", 0.09, 32.0), item("sparkles", "top-center", 0.5, 40.0, false), item("star_ornament", "top-trailing", 0.91, 28.0),
        ), "pattern_star", 0.06, mapOf("report" to "calendar.badge.plus", "fasting" to "moon.fill"), 72.0)
        m["ashura"] = set("ashura", listOf(item("star_ornament", "top-leading", 0.09, 28.0), item("star_ornament", "top-trailing", 0.9, 24.0)),
            "pattern_dots", 0.06, mapOf("fasting" to "moon.fill"), 70.0)
        m["white-days"] = set("white-days", listOf(item("sparkles", "top-leading", 0.14, 40.0, false), item("moon_full", "top-trailing", 0.88, 46.0, false)),
            "pattern_dots", 0.06, mapOf("fasting" to "moon.circle.fill"), 66.0)
        val yeBand = listOf(item("bunting_ye", "top"), item("flag_ye", "bottom-leading", 0.08, 32.0), item("flag_ye", "bottom-trailing", 0.92, 32.0))
        val yeIcons = mapOf("favorites" to "img:icon_flag_ye", "habits" to "flag.fill", "progress" to "star.fill")
        m["yemen-unity"] = set("yemen-unity", yeBand, "pattern_lattice", 0.06, yeIcons, 84.0)
        m["yemen-sep26"] = set("yemen-sep26", yeBand, "pattern_lattice", 0.06, yeIcons, 84.0)
        // v3.10 b18: Saudi National Day — green/white bunting, palms, the palm-and-crossed-swords emblem (no flag, no writing)
        m["saudi-national"] = set("saudi-national", listOf(
            item("bunting_sa", "top"), item("palm_sa", "bottom-leading", 0.08, 36.0), item("pennant_sa", "bottom-leading", 0.22, 26.0),
            item("emblem_sa", "bottom-center", 0.5, 42.0, false), item("pennant_sa", "bottom-trailing", 0.78, 26.0), item("palm_sa", "bottom-trailing", 0.92, 36.0),
        ), "pattern_lattice", 0.06, mapOf("favorites" to "img:icon_emblem_sa", "habits" to "img:icon_palm", "progress" to "star.fill"), 90.0)
        // v3.10 b20/b21: full icon sets + in-screen icons (the hand-picked ones above win)
        for ((id, s) in ThemeIconSets.sets) m[id]?.let { d -> m[id] = d.copy(icons = s + d.icons) }
        for ((id, s) in InScreenIcons.sets) m[id]?.let { d -> m[id] = d.copy(icons = s + d.icons) }
        // aliases the dashboard editor can name
        m["saudi"] = m.getValue("saudi-national").copy(id = "saudi"); m["national-day"] = m.getValue("saudi-national").copy(id = "national-day")
        m["yemen"] = m.getValue("yemen-unity").copy(id = "yemen"); m["eid"] = m.getValue("eid-fitr").copy(id = "eid")
        m
    }
}

/** v3.10 b20: every button changes with the occasion theme. Keys: Home tile ids · "tab:<x>" · "row:<symbol>". */
object ThemeIconSets {
    val tileKeys = listOf("occasions", "challenge", "report", "prayer", "adhkar", "mushaf", "tasbeeh", "qibla", "quit", "duas", "habits", "fasting",
        "progress", "poems", "favorites", "widget_design", "settings", "notes")
    val tabKeys = listOf("tab:quit", "tab:adhkar", "tab:home", "tab:duas", "tab:settings")
    /** A settings-row symbol → the tile whose themed icon it borrows. */
    val rowToTile: Map<String, String> = mapOf(
        "calendar" to "fasting", "checklist" to "habits", "building.columns.fill" to "prayer", "sunrise.fill" to "adhkar",
        "moon.stars.fill" to "duas", "square.on.square.squareshape.controlhandles" to "widget_design", "square.grid.2x2.fill" to "progress",
        "checkmark.circle.fill" to "habits", "bed.double.fill" to "notes",
    )
    fun rowKey(symbol: String) = rowToTile[symbol] ?: "row:$symbol"

    val sets: Map<String, Map<String, String>> by lazy {

        val r = HashMap<String, Map<String, String>>()
        val common = mapOf("widget_design" to "square.grid.3x3.fill", "settings" to "gearshape.2.fill", "tab:settings" to "gearshape.2.fill",
                      "poems" to "quote.bubble.fill", "mushaf" to "book.closed.circle.fill", "qibla" to "location.north.circle.fill",
                      "row:paintpalette.fill" to "paintbrush.pointed.fill", "row:textformat" to "character.book.closed.fill",
                      "row:globe" to "globe.asia.australia.fill", "row:person.crop.circle.fill" to "person.circle.fill",
                      "occasions" to "calendar.circle.fill", "challenge" to "flag.2.crossed.fill")
        fun make(m: Map<String, String>, extra: Map<String, String> = emptyMap()): Map<String, String> = common + m + extra
        val lantern = "img:icon_lantern"
        val sheep = "img:icon_sheep"
        val palm = "img:icon_palm"
        r["ramadan"] = make(mapOf(
            "report" to "moon.circle.fill", "prayer" to "moon.haze.fill", "tasbeeh" to "sparkles", "quit" to "moon.zzz.fill",
            "duas" to "moon.stars", "habits" to "star.square.fill", "fasting" to "moon.stars.fill", "progress" to "star.leadinghalf.filled",
            "favorites" to "star.circle.fill", "notes" to "scroll.fill", "tab:quit" to "moon.zzz.fill", "tab:home" to "moon.stars.fill",
            "tab:duas" to "moon.stars", "row:paintpalette.fill" to "moon.stars.circle.fill", "occasions" to "moon.stars.circle.fill"),
            mapOf("adhkar" to lantern, "tab:adhkar" to lantern))
        r["eid-fitr"] = make(mapOf(
            "report" to "chart.bar.doc.horizontal.fill", "prayer" to "sun.max.fill", "adhkar" to "sparkles", "mushaf" to "books.vertical.fill",
            "tasbeeh" to "circle.grid.cross.fill", "quit" to "balloon.fill", "duas" to "hands.sparkles.fill", "habits" to "party.popper.fill",
            "fasting" to "birthday.cake.fill", "progress" to "chart.line.uptrend.xyaxis", "favorites" to "gift.fill", "notes" to "envelope.fill",
            "tab:quit" to "balloon.fill", "tab:adhkar" to "sparkles", "tab:home" to "gift.fill", "tab:duas" to "hands.sparkles.fill",
            "row:paintpalette.fill" to "balloon.2.fill", "occasions" to "balloon.2.fill", "challenge" to "trophy.fill"))
        r["eid-adha"] = make(mapOf(
            "report" to "chart.bar.doc.horizontal.fill", "prayer" to "sun.max.fill", "adhkar" to "sparkles", "mushaf" to "books.vertical.fill",
            "tasbeeh" to "circle.grid.cross.fill", "qibla" to "safari.fill", "quit" to "leaf.circle.fill", "duas" to "hands.sparkles.fill",
            "fasting" to "calendar.circle.fill", "progress" to "mountain.2.fill", "favorites" to "gift.fill", "notes" to "envelope.fill",
            "tab:adhkar" to "sun.max.fill", "tab:home" to "tent.fill", "tab:duas" to "hands.sparkles.fill", "row:paintpalette.fill" to "gift.fill", "occasions" to "tent.fill"),
            mapOf("habits" to sheep, "tab:quit" to sheep))
        val sunny = mapOf(
            "report" to "chart.bar.doc.horizontal.fill", "prayer" to "sunrise.fill", "adhkar" to "sun.max.fill", "tasbeeh" to "sun.dust.fill",
            "qibla" to "safari.fill", "quit" to "leaf.circle.fill", "duas" to "hands.sparkles.fill", "habits" to "checkmark.seal.fill",
            "fasting" to "calendar.circle.fill", "progress" to "mountain.2.fill", "favorites" to "star.circle.fill", "notes" to "scroll.fill",
            "tab:quit" to "leaf.circle.fill", "tab:adhkar" to "sun.max.fill", "tab:home" to "tent.fill", "tab:duas" to "hands.sparkles.fill",
            "row:paintpalette.fill" to "sun.max.circle.fill")
        r["dhul-hijjah"] = make(sunny)
        r["arafah"] = make(sunny + (mapOf(
            "prayer" to "sun.max.fill", "adhkar" to "sun.horizon.fill", "duas" to "sunrise.fill", "fasting" to "sunset.fill",
            "progress" to "sun.and.horizon.fill", "tab:home" to "mountain.2.fill", "tab:duas" to "sunrise.fill", "tab:adhkar" to "sun.horizon.fill")))
        r["hijri-new-year"] = make(mapOf(
            "report" to "calendar.badge.plus", "prayer" to "moon.haze.fill", "adhkar" to "moon.stars.fill", "tasbeeh" to "star.circle.fill",
            "quit" to "sparkle", "duas" to "hands.sparkles.fill", "habits" to "checkmark.seal.fill", "fasting" to "moon.fill",
            "progress" to "chart.line.uptrend.xyaxis", "favorites" to "star.circle.fill", "notes" to "scroll.fill",
            "tab:quit" to "sparkle", "tab:adhkar" to "moon.stars.fill", "tab:home" to "moon.fill", "tab:duas" to "hands.sparkles.fill",
            "row:paintpalette.fill" to "calendar.circle.fill"))
        r["ashura"] = make(mapOf(
            "report" to "chart.bar.doc.horizontal.fill", "prayer" to "clock.badge.checkmark.fill", "adhkar" to "star.square.fill",
            "tasbeeh" to "sparkle", "quit" to "leaf.circle.fill", "duas" to "hands.sparkles.fill", "habits" to "checkmark.seal.fill",
            "fasting" to "moon.fill", "progress" to "star.leadinghalf.filled", "favorites" to "star.circle.fill", "notes" to "scroll.fill",
            "tab:quit" to "leaf.circle.fill", "tab:adhkar" to "star.square.fill", "tab:home" to "star.circle.fill", "tab:duas" to "hands.sparkles.fill",
            "row:paintpalette.fill" to "star.circle.fill"))
        r["white-days"] = make(mapOf(
            "report" to "circle.lefthalf.filled", "prayer" to "moon.haze.fill", "adhkar" to "moon.stars.fill", "tasbeeh" to "circle.circle.fill",
            "quit" to "moon.zzz.fill", "duas" to "hands.sparkles.fill", "habits" to "checkmark.seal.fill", "fasting" to "moon.circle.fill",
            "progress" to "circle.lefthalf.filled", "favorites" to "star.circle.fill", "notes" to "scroll.fill",
            "tab:quit" to "moon.zzz.fill", "tab:adhkar" to "moon.stars.fill", "tab:home" to "moon.circle.fill", "tab:duas" to "hands.sparkles.fill",
            "row:paintpalette.fill" to "moon.circle.fill"))
        val ye = mapOf(
            "report" to "chart.bar.doc.horizontal.fill", "prayer" to "sun.max.fill", "adhkar" to "star.square.fill", "tasbeeh" to "star.circle.fill",
            "qibla" to "safari.fill", "quit" to "shield.lefthalf.filled", "duas" to "hands.sparkles.fill", "habits" to "flag.fill",
            "fasting" to "calendar.circle.fill", "progress" to "star.fill", "notes" to "scroll.fill",
            "tab:quit" to "shield.lefthalf.filled", "tab:adhkar" to "star.square.fill", "tab:home" to "flag.fill", "tab:duas" to "hands.sparkles.fill",
            "row:paintpalette.fill" to "flag.circle.fill")
        val yeFlag = "img:icon_flag_ye"
        r["yemen-unity"] = make(ye, mapOf("favorites" to yeFlag))
        r["yemen-sep26"] = make(ye + (mapOf("tab:home" to "flame.fill", "progress" to "flame.fill", "tab:quit" to "shield.fill", "quit" to "shield.fill")),
                                mapOf("favorites" to yeFlag))
        r["saudi-national"] = make(mapOf(
            "report" to "chart.bar.doc.horizontal.fill", "prayer" to "sun.max.fill", "adhkar" to "star.square.fill", "tasbeeh" to "sparkle",
            "qibla" to "safari.fill", "quit" to "shield.fill", "duas" to "hands.sparkles.fill", "fasting" to "calendar.circle.fill",
            "progress" to "star.fill", "notes" to "scroll.fill", "tab:quit" to "shield.fill", "tab:adhkar" to "star.square.fill",
            "tab:duas" to "hands.sparkles.fill", "row:paintpalette.fill" to "star.circle.fill"),
            mapOf("habits" to palm, "tab:home" to palm, "favorites" to "img:icon_emblem_sa"))
        r
    }
}

/** v3.10 b21: in-screen icons ("in:<symbol>") per occasion set. */
object InScreenIcons {
    val toTile: Map<String, String> = mapOf(
        "leaf.fill" to "quit", "shield.lefthalf.filled" to "quit", "note.text" to "notes", "flag.checkered" to "challenge",
        "calendar.badge.clock" to "occasions", "hands.and.sparkles.fill" to "duas", "hands.sparkles.fill" to "duas",
        "circle.hexagongrid.fill" to "tasbeeh", "location.north.fill" to "qibla", "checklist" to "habits", "chart.bar.fill" to "report",
        "building.columns.fill" to "prayer", "book.closed.fill" to "mushaf", "heart.text.square.fill" to "favorites",
        "calendar" to "fasting", "location.north.line.fill" to "qibla", "gauge.with.dots.needle.67percent" to "progress",
        "gearshape.fill" to "settings",
    )
    private fun sfs(m: Map<String, String>): Map<String, String> = m.mapKeys { "in:" + it.key }

    val sets: Map<String, Map<String, String>> by lazy {

        val r = HashMap<String, Map<String, String>>()
        val ram = HashMap(sfs(mapOf("checkmark.seal.fill" to "moon.stars.circle.fill", "rosette" to "star.circle.fill", "sunrise.fill" to "sun.horizon.fill",
                       "moon.stars.fill" to "moon.haze.fill", "bed.double.fill" to "moon.zzz.fill", "moon.circle" to "moon.stars.circle.fill",
                       "wand.and.stars" to "sparkles", "sun.max.fill" to "moon.stars.fill", "medal.fill" to "star.circle.fill", "bell.fill" to "moon.stars.fill")))
        ram["in:sparkles"] = "img:icon_lantern"
        r["ramadan"] = ram
        r["eid-fitr"] = sfs(mapOf("sparkles" to "party.popper.fill", "checkmark.seal.fill" to "gift.fill", "rosette" to "trophy.fill",
                             "sunrise.fill" to "sun.max.fill", "bed.double.fill" to "moon.zzz.fill", "moon.circle" to "balloon.fill",
                             "wand.and.stars" to "balloon.2.fill", "sun.max.fill" to "gift.fill", "medal.fill" to "trophy.fill", "bell.fill" to "bell.badge.fill"))
        val adha = HashMap(sfs(mapOf("checkmark.seal.fill" to "gift.fill", "rosette" to "trophy.fill", "sunrise.fill" to "sun.max.fill",
                        "moon.stars.fill" to "moon.haze.fill", "bed.double.fill" to "tent.fill", "moon.circle" to "tent.fill",
                        "wand.and.stars" to "sparkles", "sun.max.fill" to "tent.fill", "medal.fill" to "trophy.fill")))
        adha["in:sparkles"] = "img:icon_sheep"
        r["eid-adha"] = adha
        val sunny = sfs(mapOf("sparkles" to "sun.dust.fill", "checkmark.seal.fill" to "sun.max.circle.fill", "rosette" to "mountain.2.fill",
                         "sunrise.fill" to "sun.horizon.fill", "moon.stars.fill" to "sunset.fill", "bed.double.fill" to "moon.zzz.fill",
                         "moon.circle" to "sun.haze.fill", "wand.and.stars" to "sun.dust.fill", "sun.max.fill" to "sun.horizon.fill", "medal.fill" to "mountain.2.fill"))
        r["dhul-hijjah"] = sunny
        r["arafah"] = sunny + (sfs(mapOf("sun.max.fill" to "mountain.2.fill", "rosette" to "sun.max.circle.fill")))
        r["hijri-new-year"] = sfs(mapOf("sparkles" to "sparkle", "checkmark.seal.fill" to "calendar.badge.checkmark", "rosette" to "star.circle.fill",
                                   "sunrise.fill" to "sun.horizon.fill", "moon.stars.fill" to "moon.fill", "bed.double.fill" to "moon.zzz.fill",
                                   "moon.circle" to "moon.fill", "wand.and.stars" to "sparkle", "sun.max.fill" to "calendar.circle.fill", "medal.fill" to "star.circle.fill"))
        r["ashura"] = sfs(mapOf("sparkles" to "sparkle", "checkmark.seal.fill" to "star.circle.fill", "rosette" to "star.square.fill",
                           "sunrise.fill" to "sun.horizon.fill", "moon.stars.fill" to "moon.fill", "bed.double.fill" to "moon.zzz.fill",
                           "moon.circle" to "moon.fill", "wand.and.stars" to "sparkle", "sun.max.fill" to "star.circle.fill", "medal.fill" to "star.square.fill"))
        r["white-days"] = sfs(mapOf("sparkles" to "moon.stars.fill", "checkmark.seal.fill" to "moon.circle.fill", "rosette" to "circle.circle.fill",
                               "sunrise.fill" to "sun.horizon.fill", "moon.stars.fill" to "moon.circle.fill", "bed.double.fill" to "moon.zzz.fill",
                               "moon.circle" to "moon.circle.fill", "wand.and.stars" to "moon.stars.fill", "sun.max.fill" to "moon.circle.fill", "medal.fill" to "moon.circle.fill"))
        val ye = HashMap(sfs(mapOf("sparkles" to "star.fill", "checkmark.seal.fill" to "checkmark.shield.fill", "sunrise.fill" to "sun.max.fill",
                      "bed.double.fill" to "moon.zzz.fill", "moon.circle" to "star.circle.fill", "wand.and.stars" to "star.fill",
                      "sun.max.fill" to "flag.fill", "medal.fill" to "star.circle.fill")))
        ye["in:rosette"] = "img:icon_flag_ye"
        r["yemen-unity"] = ye
        r["yemen-sep26"] = ye + (sfs(mapOf("sparkles" to "flame.fill", "sun.max.fill" to "flame.fill")))
        val sa = HashMap(sfs(mapOf("checkmark.seal.fill" to "checkmark.shield.fill", "sunrise.fill" to "sun.max.fill", "bed.double.fill" to "moon.zzz.fill",
                      "moon.circle" to "star.circle.fill", "wand.and.stars" to "sparkle", "sun.max.fill" to "star.fill", "medal.fill" to "star.circle.fill")))
        sa["in:sparkles"] = "img:icon_palm"
        sa["in:rosette"] = "img:icon_emblem_sa"
        r["saudi-national"] = sa
        r
    }
}
