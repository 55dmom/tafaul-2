
import Foundation
import SwiftUI

// MARK: - v3.9 occasion themes built into the app (same ids, palettes and greeting cards as files/tafaul_occasion_themes.json).
// Each one is switched from the dashboard per theme: config.themes = {"<id>": "forced" | "optional"}; a missing id = hidden.
// forced   → applies to every user (even one who picked a theme by hand) and shows its greeting card on Home.
// optional → listed in «الثيم والألوان» for the user to pick; never applied by itself.
// hidden   → nothing (the default).

enum ThemeMode: String { case forced, optional, hidden }

struct OccasionTheme {
    let id: String
    let palette: Palette
    let accent: SafeColor
    let icon: String
    let color: SafeColor
    let name: [String: String]
    let cardTitle: [String: String]
    let cardBody: [String: String]

    var option: ThemeOption {
        ThemeOption(id: id, name: LText(name) ?? LText(id)!, palette: palette, accent: accent, builtin: true, decor: DecorSets.builtin[id])
    }
    /// The greeting card. Its id carries the Hijri year, so a card closed last year shows again next year;
    /// rebuildUI skips it when a published occasion pack already brings a card with the theme's id.
    var card: ServerCard? {
        let y = Calendar(identifier: .islamicUmmAlQura).component(.year, from: Date())
        return ServerCard(["id": "\(id)-\(y)", "title": cardTitle, "body": cardBody, "icon": icon, "color": color.rawValue, "position": "top", "dismissible": true])
    }

    static let all: [OccasionTheme] = [
        OccasionTheme(id: "ramadan", palette: .midnight, accent: .gold, icon: "moon.stars.fill", color: .gold,
                      name: ["ar": "رمضان", "en": "Ramadan", "zh-Hans": "斋月", "hi": "रमज़ान", "es": "Ramadán", "fr": "Ramadan", "bn": "রমজান", "pt": "Ramadã", "ru": "Рамадан", "id": "Ramadan", "ur": "رمضان"],
                      cardTitle: ["ar": "رمضان مبارك 🌙", "en": "Ramadan Mubarak 🌙", "zh-Hans": "斋月吉庆 🌙", "hi": "रमज़ान मुबारक 🌙", "es": "Ramadán Mubarak 🌙", "fr": "Ramadan Moubarak 🌙", "bn": "রমজান মোবারক 🌙", "pt": "Ramadã Mubarak 🌙", "ru": "Благословенного Рамадана 🌙", "id": "Ramadan Mubarak 🌙", "ur": "رمضان مبارک 🌙"],
                      cardBody: ["ar": "تقبّل الله منا ومنكم صالح الأعمال.", "en": "May Allah accept our good deeds and yours.", "zh-Hans": "愿真主接受我们和你们的善功。", "hi": "अल्लाह हमारे और आपके नेक कामों को क़बूल करे।", "es": "Que Allah acepte nuestras buenas obras y las vuestras.", "fr": "Qu’Allah accepte nos bonnes œuvres et les vôtres.", "bn": "আল্লাহ আমাদের ও আপনাদের সৎকর্ম কবুল করুন।", "pt": "Que Allah aceite as nossas boas obras e as vossas.", "ru": "Пусть Аллах примет наши и ваши благие дела.", "id": "Semoga Allah menerima amal saleh kami dan kalian.", "ur": "اللہ ہمارے اور آپ کے نیک اعمال قبول فرمائے۔"]),
        OccasionTheme(id: "eid-fitr", palette: .emerald, accent: .gold, icon: "gift.fill", color: .emerald,
                      name: ["ar": "عيد الفطر", "en": "Eid al-Fitr", "zh-Hans": "开斋节", "hi": "ईद-उल-फ़ित्र", "es": "Eid al-Fitr", "fr": "Aïd el-Fitr", "bn": "ঈদুল ফিতর", "pt": "Eid al-Fitr", "ru": "Ураза-байрам", "id": "Idulfitri", "ur": "عید الفطر"],
                      cardTitle: ["ar": "عيدكم مبارك 🎉", "en": "Eid Mubarak 🎉", "zh-Hans": "开斋节快乐 🎉", "hi": "ईद मुबारक 🎉", "es": "Eid Mubarak 🎉", "fr": "Aïd Moubarak 🎉", "bn": "ঈদ মোবারক 🎉", "pt": "Eid Mubarak 🎉", "ru": "С праздником Ид! 🎉", "id": "Selamat Idulfitri 🎉", "ur": "عید مبارک 🎉"],
                      cardBody: ["ar": "تقبّل الله منا ومنكم، وكل عام وأنتم بخير.", "en": "May Allah accept from us and from you. Happy Eid to you all.", "zh-Hans": "愿真主接受我们和你们的功修，祝大家节日快乐。", "hi": "अल्लाह हमसे और आपसे क़बूल करे, आप सबको ईद मुबारक।", "es": "Que Allah acepte de nosotros y de vosotros. ¡Feliz Eid a todos!", "fr": "Qu’Allah accepte de nous et de vous. Bonne fête à tous !", "bn": "আল্লাহ আমাদের ও আপনাদের থেকে কবুল করুন। সবাইকে ঈদের শুভেচ্ছা।", "pt": "Que Allah aceite de nós e de vós. Feliz Eid a todos!", "ru": "Пусть Аллах примет от нас и от вас. С праздником всех вас!", "id": "Semoga Allah menerima dari kami dan dari kalian. Selamat hari raya.", "ur": "اللہ ہم سے اور آپ سے قبول فرمائے، آپ سب کو عید مبارک۔"]),
        OccasionTheme(id: "dhul-hijjah", palette: .desert, accent: .gold, icon: "sun.max.fill", color: .orange,
                      name: ["ar": "العشر من ذي الحجة", "en": "First ten days of Dhul-Hijjah", "zh-Hans": "都尔黑哲月前十天", "hi": "ज़ुल-हिज्जा के पहले दस दिन", "es": "Los diez días de Dhul-Hiyyah", "fr": "Les dix jours de Dhou al-Hijja", "bn": "জিলহজের প্রথম দশ দিন", "pt": "Os dez dias de Dhul-Hijjah", "ru": "Десять дней зуль-хиджжа", "id": "Sepuluh hari Zulhijah", "ur": "ذوالحجہ کے دس دن"],
                      cardTitle: ["ar": "العشر من ذي الحجة", "en": "The first ten days of Dhul-Hijjah", "zh-Hans": "都尔黑哲月前十天", "hi": "ज़ुल-हिज्जा के पहले दस दिन", "es": "Los diez días de Dhul-Hiyyah", "fr": "Les dix jours de Dhou al-Hijja", "bn": "জিলহজের প্রথম দশ দিন", "pt": "Os dez dias de Dhul-Hijjah", "ru": "Десять дней зуль-хиджжа", "id": "Sepuluh hari pertama Zulhijah", "ur": "ذوالحجہ کے دس دن"],
                      cardBody: ["ar": "أيام فاضلة، أكثِروا فيها من الذكر والعمل الصالح.", "en": "Blessed days: increase your remembrance of Allah and your good deeds.", "zh-Hans": "这是尊贵的日子，请多记念真主、多行善功。", "hi": "ये फ़ज़ीलत वाले दिन हैं, इनमें ज़िक्र और नेक काम ज़्यादा करें।", "es": "Días excelentes: aumentad el recuerdo de Allah y las buenas obras.", "fr": "Des jours de grand mérite : multipliez le rappel d’Allah et les bonnes œuvres.", "bn": "ফজিলতপূর্ণ দিন; এ দিনগুলোতে বেশি বেশি জিকির ও নেক আমল করুন।", "pt": "Dias de grande mérito: aumentai a lembrança de Allah e as boas obras.", "ru": "Достойные дни: больше поминайте Аллаха и совершайте благие дела.", "id": "Hari-hari yang utama, perbanyaklah zikir dan amal saleh.", "ur": "فضیلت والے دن ہیں، ان میں ذکر اور نیک اعمال زیادہ کریں۔"]),
        OccasionTheme(id: "arafah", palette: .desert, accent: .orange, icon: "sunrise.fill", color: .orange,
                      name: ["ar": "يوم عرفة", "en": "Day of Arafah", "zh-Hans": "阿拉法特日", "hi": "अरफ़ा का दिन", "es": "Día de Arafah", "fr": "Jour d’Arafat", "bn": "আরাফার দিন", "pt": "Dia de Arafah", "ru": "День Арафа", "id": "Hari Arafah", "ur": "یومِ عرفہ"],
                      cardTitle: ["ar": "يوم عرفة", "en": "Day of Arafah", "zh-Hans": "阿拉法特日", "hi": "अरफ़ा का दिन", "es": "Día de Arafah", "fr": "Jour d’Arafat", "bn": "আরাফার দিন", "pt": "Dia de Arafah", "ru": "День Арафа", "id": "Hari Arafah", "ur": "یومِ عرفہ"],
                      cardBody: ["ar": "تذكير بصيام يوم عرفة لغير الحاج، والإكثار من الدعاء.", "en": "A reminder to fast the Day of Arafah if you are not on Hajj, and to make plenty of du’a.", "zh-Hans": "提醒：未朝觐者请在阿拉法特日封斋，并多做祈祷。", "hi": "याद दिलाना: जो हज पर नहीं हैं वे अरफ़ा का रोज़ा रखें और ज़्यादा दुआ करें।", "es": "Recordatorio: ayunar el Día de Arafah si no estás en el Hajj, y hacer mucha súplica.", "fr": "Rappel : jeûner le jour d’Arafat pour qui n’est pas au Hajj, et multiplier les invocations.", "bn": "স্মরণ: যারা হজে নেই তারা আরাফার দিনে রোজা রাখুন এবং বেশি বেশি দোয়া করুন।", "pt": "Lembrete: jejuar no Dia de Arafah para quem não está no Hajj, e fazer muitas súplicas.", "ru": "Напоминание: поститься в день Арафа тем, кто не совершает хадж, и больше обращаться с мольбами.", "id": "Pengingat puasa Arafah bagi yang tidak berhaji, dan memperbanyak doa.", "ur": "یاد دہانی: جو حج پر نہیں وہ یومِ عرفہ کا روزہ رکھیں اور دعا زیادہ کریں۔"]),
        OccasionTheme(id: "eid-adha", palette: .steel, accent: .gold, icon: "gift.fill", color: .teal,
                      name: ["ar": "عيد الأضحى", "en": "Eid al-Adha", "zh-Hans": "宰牲节", "hi": "ईद-उल-अज़हा", "es": "Eid al-Adha", "fr": "Aïd al-Adha", "bn": "ঈদুল আযহা", "pt": "Eid al-Adha", "ru": "Курбан-байрам", "id": "Iduladha", "ur": "عید الاضحیٰ"],
                      cardTitle: ["ar": "عيد أضحى مبارك 🐑", "en": "Eid al-Adha Mubarak 🐑", "zh-Hans": "宰牲节快乐 🐑", "hi": "ईद-उल-अज़हा मुबारक 🐑", "es": "Eid al-Adha Mubarak 🐑", "fr": "Aïd al-Adha Moubarak 🐑", "bn": "ঈদুল আযহা মোবারক 🐑", "pt": "Eid al-Adha Mubarak 🐑", "ru": "С Курбан-байрамом! 🐑", "id": "Selamat Iduladha 🐑", "ur": "عید الاضحیٰ مبارک 🐑"],
                      cardBody: ["ar": "تقبّل الله منا ومنكم، وكل عام وأنتم بخير.", "en": "May Allah accept from us and from you. Happy Eid to you all.", "zh-Hans": "愿真主接受我们和你们的功修，祝大家节日快乐。", "hi": "अल्लाह हमसे और आपसे क़बूल करे, आप सबको ईद मुबारक।", "es": "Que Allah acepte de nosotros y de vosotros. ¡Feliz Eid a todos!", "fr": "Qu’Allah accepte de nous et de vous. Bonne fête à tous !", "bn": "আল্লাহ আমাদের ও আপনাদের থেকে কবুল করুন। সবাইকে ঈদের শুভেচ্ছা।", "pt": "Que Allah aceite de nós e de vós. Feliz Eid a todos!", "ru": "Пусть Аллах примет от нас и от вас. С праздником всех вас!", "id": "Semoga Allah menerima dari kami dan dari kalian. Selamat hari raya.", "ur": "اللہ ہم سے اور آپ سے قبول فرمائے، آپ سب کو عید مبارک۔"]),
        OccasionTheme(id: "hijri-new-year", palette: .ocean, accent: .sky, icon: "calendar", color: .sky,
                      name: ["ar": "بداية العام الهجري", "en": "Hijri New Year", "zh-Hans": "伊斯兰历新年", "hi": "हिजरी नव वर्ष", "es": "Año Nuevo de la Hégira", "fr": "Nouvel An de l’Hégire", "bn": "হিজরি নববর্ষ", "pt": "Ano Novo da Hégira", "ru": "Новый год по хиджре", "id": "Tahun Baru Hijriah", "ur": "ہجری نیا سال"],
                      cardTitle: ["ar": "عام هجري جديد", "en": "A new Hijri year", "zh-Hans": "伊斯兰历新的一年", "hi": "नया हिजरी साल", "es": "Un nuevo año de la Hégira", "fr": "Une nouvelle année de l’Hégire", "bn": "নতুন হিজরি বছর", "pt": "Um novo ano da Hégira", "ru": "Новый год по хиджре", "id": "Tahun Hijriah baru", "ur": "نیا ہجری سال"],
                      cardBody: ["ar": "بداية عام هجري جديد، جعله الله عام خير وبركة.", "en": "The start of a new Hijri year. May Allah make it a year of goodness and blessing.", "zh-Hans": "伊斯兰历新的一年开始了，愿真主使它成为美好与吉庆的一年。", "hi": "नए हिजरी साल की शुरुआत, अल्लाह इसे भलाई और बरकत का साल बनाए।", "es": "Comienza un nuevo año de la Hégira. Que Allah lo haga un año de bien y bendición.", "fr": "Le début d’une nouvelle année de l’Hégire : qu’Allah en fasse une année de bien et de bénédiction.", "bn": "নতুন হিজরি বছরের শুরু; আল্লাহ একে কল্যাণ ও বরকতের বছর করুন।", "pt": "O início de um novo ano da Hégira. Que Allah o torne um ano de bem e bênção.", "ru": "Начало нового года по хиджре. Пусть Аллах сделает его годом блага и баракята.", "id": "Awal tahun Hijriah baru, semoga Allah menjadikannya tahun penuh kebaikan dan keberkahan.", "ur": "نئے ہجری سال کا آغاز، اللہ اسے خیر و برکت کا سال بنائے۔"]),
        OccasionTheme(id: "ashura", palette: .violet, accent: .indigo, icon: "moon.fill", color: .indigo,
                      name: ["ar": "عاشوراء", "en": "Ashura", "zh-Hans": "阿舒拉日", "hi": "आशूरा", "es": "Ashura", "fr": "Achoura", "bn": "আশুরা", "pt": "Ashura", "ru": "Ашура", "id": "Asyura", "ur": "عاشورہ"],
                      cardTitle: ["ar": "يوم عاشوراء", "en": "Day of Ashura", "zh-Hans": "阿舒拉日", "hi": "आशूरा का दिन", "es": "Día de Ashura", "fr": "Jour d’Achoura", "bn": "আশুরার দিন", "pt": "Dia de Ashura", "ru": "День Ашура", "id": "Hari Asyura", "ur": "یومِ عاشورہ"],
                      cardBody: ["ar": "تذكير بصيام يوم عاشوراء، ويُستحب صيام يوم قبله.", "en": "A reminder to fast the Day of Ashura; fasting the day before it is also recommended.", "zh-Hans": "提醒：请在阿舒拉日封斋，也可在前一天封斋。", "hi": "याद दिलाना: आशूरा का रोज़ा रखें, और उससे एक दिन पहले का रोज़ा भी मुस्तहब है।", "es": "Recordatorio: ayunar el Día de Ashura; también se recomienda ayunar el día anterior.", "fr": "Rappel : jeûner le jour d’Achoura ; il est aussi recommandé de jeûner la veille.", "bn": "স্মরণ: আশুরার দিনে রোজা রাখুন; এর আগের দিনও রোজা রাখা মুস্তাহাব।", "pt": "Lembrete: jejuar no Dia de Ashura; também se recomenda jejuar o dia anterior.", "ru": "Напоминание: поститься в день Ашура; желательно поститься и днём раньше.", "id": "Pengingat puasa Asyura, dan dianjurkan puasa sehari sebelumnya.", "ur": "یاد دہانی: یومِ عاشورہ کا روزہ رکھیں، اور اس سے ایک دن پہلے کا روزہ بھی مستحب ہے۔"]),
        OccasionTheme(id: "white-days", palette: .graphite, accent: .sand, icon: "moon.circle", color: .sand,
                      name: ["ar": "الأيام البيض", "en": "The White Days", "zh-Hans": "白日（每月13至15日）", "hi": "अय्याम-ए-बीज़", "es": "Los días blancos", "fr": "Les jours blancs", "bn": "আইয়ামে বীয", "pt": "Os dias brancos", "ru": "Белые дни", "id": "Ayyamul Bidh", "ur": "ایامِ بیض"],
                      cardTitle: ["ar": "الأيام البيض", "en": "The White Days", "zh-Hans": "白日", "hi": "अय्याम-ए-बीज़", "es": "Los días blancos", "fr": "Les jours blancs", "bn": "আইয়ামে বীয", "pt": "Os dias brancos", "ru": "Белые дни", "id": "Ayyamul Bidh", "ur": "ایامِ بیض"],
                      cardBody: ["ar": "تذكير بصيام الأيام البيض: ١٣ و١٤ و١٥ من الشهر الهجري.", "en": "A reminder to fast the White Days: the 13th, 14th and 15th of the Hijri month.", "zh-Hans": "提醒：请在白日封斋，即伊斯兰历每月13、14、15日。", "hi": "याद दिलाना: अय्याम-ए-बीज़ के रोज़े — हिजरी महीने की 13, 14 और 15 तारीख़।", "es": "Recordatorio: ayunar los días blancos, el 13, 14 y 15 del mes de la Hégira.", "fr": "Rappel : jeûner les jours blancs, les 13, 14 et 15 du mois hégirien.", "bn": "স্মরণ: আইয়ামে বীযের রোজা — হিজরি মাসের ১৩, ১৪ ও ১৫ তারিখ।", "pt": "Lembrete: jejuar os dias brancos, 13, 14 e 15 do mês da Hégira.", "ru": "Напоминание: поститься в белые дни — 13, 14 и 15 числа месяца по хиджре.", "id": "Pengingat puasa Ayyamul Bidh: tanggal 13, 14, dan 15 bulan Hijriah.", "ur": "یاد دہانی: ایامِ بیض کے روزے — ہجری مہینے کی 13، 14 اور 15 تاریخ۔"]),
        // v3.10: Yemeni national days (plain greetings, no religious text)
        OccasionTheme(id: "yemen-unity", palette: .yemen, accent: .gold, icon: "flag.fill", color: .rose,
                      name: ["ar": "عيد الوحدة اليمنية", "en": "Yemeni Unity Day", "zh-Hans": "也门统一日", "hi": "यमन एकता दिवस", "es": "Día de la Unidad de Yemen", "fr": "Fête de l’unité yéménite", "bn": "ইয়েমেন ঐক্য দিবস", "pt": "Dia da Unidade do Iêmen", "ru": "День единства Йемена", "id": "Hari Persatuan Yaman", "ur": "یمن کا یومِ اتحاد"],
                      cardTitle: ["ar": "عيد الوحدة اليمنية المجيد 🇾🇪", "en": "Happy Yemeni Unity Day 🇾🇪", "zh-Hans": "也门统一日快乐 🇾🇪", "hi": "यमन एकता दिवस की शुभकामनाएँ 🇾🇪", "es": "¡Feliz Día de la Unidad de Yemen! 🇾🇪", "fr": "Bonne fête de l’unité yéménite 🇾🇪", "bn": "ইয়েমেন ঐক্য দিবসের শুভেচ্ছা 🇾🇪", "pt": "Feliz Dia da Unidade do Iêmen 🇾🇪", "ru": "С Днём единства Йемена 🇾🇪", "id": "Selamat Hari Persatuan Yaman 🇾🇪", "ur": "یمن کا یومِ اتحاد مبارک 🇾🇪"],
                      cardBody: ["ar": "٢٢ مايو، كل عام واليمن بخير وأمن ووحدة.", "en": "May 22: wishing Yemen peace, safety and unity every year.", "zh-Hans": "5月22日：祝愿也门年年平安、团结。", "hi": "22 मई: यमन को हर साल शांति, सुरक्षा और एकता की शुभकामनाएँ।", "es": "22 de mayo: que Yemen tenga paz, seguridad y unidad cada año.", "fr": "22 mai : paix, sécurité et unité au Yémen, chaque année.", "bn": "২২ মে: প্রতি বছর ইয়েমেনের জন্য শান্তি, নিরাপত্তা ও ঐক্যের শুভকামনা।", "pt": "22 de maio: paz, segurança e união para o Iêmen, todos os anos.", "ru": "22 мая: мира, безопасности и единства Йемену каждый год.", "id": "22 Mei: semoga Yaman selalu damai, aman, dan bersatu.", "ur": "22 مئی: یمن کے لیے ہر سال امن، سلامتی اور اتحاد کی نیک تمنائیں۔"]),
        OccasionTheme(id: "yemen-sep26", palette: .yemen, accent: .gold, icon: "flag.fill", color: .rose,
                      name: ["ar": "ثورة ٢٦ سبتمبر", "en": "26 September Revolution Day", "zh-Hans": "9月26日革命纪念日", "hi": "26 सितंबर क्रांति दिवस", "es": "Día de la Revolución del 26 de Septiembre", "fr": "Fête de la révolution du 26 septembre", "bn": "২৬ সেপ্টেম্বর বিপ্লব দিবস", "pt": "Dia da Revolução de 26 de Setembro", "ru": "День революции 26 сентября", "id": "Hari Revolusi 26 September", "ur": "26 ستمبر یومِ انقلاب"],
                      cardTitle: ["ar": "ذكرى ثورة ٢٦ سبتمبر المجيدة 🇾🇪", "en": "Happy 26 September Revolution Day 🇾🇪", "zh-Hans": "9月26日革命纪念日快乐 🇾🇪", "hi": "26 सितंबर क्रांति दिवस की शुभकामनाएँ 🇾🇪", "es": "¡Feliz aniversario de la Revolución del 26 de Septiembre! 🇾🇪", "fr": "Bonne fête de la révolution du 26 septembre 🇾🇪", "bn": "২৬ সেপ্টেম্বর বিপ্লব দিবসের শুভেচ্ছা 🇾🇪", "pt": "Feliz aniversário da Revolução de 26 de Setembro 🇾🇪", "ru": "С годовщиной революции 26 сентября 🇾🇪", "id": "Selamat Hari Revolusi 26 September 🇾🇪", "ur": "26 ستمبر یومِ انقلاب مبارک 🇾🇪"],
                      cardBody: ["ar": "كل عام واليمن بخير، وأهله في أمن وسلام.", "en": "Wishing Yemen and its people safety and peace every year.", "zh-Hans": "祝愿也门和也门人民年年平安。", "hi": "यमन और उसके लोगों को हर साल सुरक्षा और शांति की शुभकामनाएँ।", "es": "Paz y seguridad para Yemen y su gente, cada año.", "fr": "Paix et sécurité au Yémen et à son peuple, chaque année.", "bn": "প্রতি বছর ইয়েমেন ও তার মানুষের জন্য নিরাপত্তা ও শান্তির শুভকামনা।", "pt": "Paz e segurança para o Iêmen e o seu povo, todos os anos.", "ru": "Мира и безопасности Йемену и его народу каждый год.", "id": "Semoga Yaman dan rakyatnya selalu aman dan damai.", "ur": "یمن اور اس کے لوگوں کے لیے ہر سال امن و سلامتی کی نیک تمنائیں۔"]),
        // v3.10 b18: Saudi National Day (23 September) — plain greeting, no flag text
        OccasionTheme(id: "saudi-national", palette: .saudi, accent: .emerald, icon: "star.fill", color: .emerald,
                      name: ["ar": "اليوم الوطني السعودي", "en": "Saudi National Day", "zh-Hans": "沙特国庆日", "hi": "सऊदी राष्ट्रीय दिवस", "es": "Día Nacional de Arabia Saudí", "fr": "Fête nationale saoudienne", "bn": "সৌদি জাতীয় দিবস", "pt": "Dia Nacional da Arábia Saudita", "ru": "Национальный день Саудовской Аравии", "id": "Hari Nasional Arab Saudi", "ur": "سعودی قومی دن"],
                      cardTitle: ["ar": "اليوم الوطني السعودي 💚", "en": "Saudi National Day 💚", "zh-Hans": "沙特国庆日 💚", "hi": "सऊदी राष्ट्रीय दिवस 💚", "es": "Día Nacional de Arabia Saudí 💚", "fr": "Fête nationale saoudienne 💚", "bn": "সৌদি জাতীয় দিবস 💚", "pt": "Dia Nacional da Arábia Saudita 💚", "ru": "Национальный день Саудовской Аравии 💚", "id": "Hari Nasional Arab Saudi 💚", "ur": "سعودی قومی دن 💚"],
                      cardBody: ["ar": "دام عزّك يا وطن", "en": "May your glory endure, O homeland.", "zh-Hans": "祖国，愿你的荣光永存。", "hi": "ऐ वतन, तेरी शान हमेशा बनी रहे।", "es": "¡Que tu gloria perdure, oh patria!", "fr": "Que ta gloire perdure, ô patrie !", "bn": "হে মাতৃভূমি, তোমার গৌরব চিরকাল অটুট থাকুক।", "pt": "Que a tua glória perdure, ó pátria!", "ru": "Пусть твоя слава будет вечной, о Родина!", "id": "Semoga kejayaanmu abadi, wahai tanah air.", "ur": "اے وطن، تیری عزت سدا قائم رہے۔"]),
    ]
    static func get(_ id: String) -> OccasionTheme? { all.first { $0.id == id } }
}

/// A theme the picker can show, or the one forced by the dashboard.
struct ThemeOption: Identifiable, Equatable {
    let id: String
    let name: LText
    let palette: Palette?
    let accent: SafeColor?
    let builtin: Bool
    /// v3.10: decorations (overlay band, background pattern, tile icons)
    var decor: ThemeDecor? = nil
}

/// What rebuildUI hands the theme store.
struct ThemeState: Equatable {
    var forced: ThemeOption? = nil
    var options: [ThemeOption] = []
    /// legacy ramadan_theme flag: applies only to users who never picked a palette by hand (3.7 behaviour)
    var soft: ThemeOption? = nil
}

enum ThemeResolver {
    /// modes: config.themes (+ string flags theme_<id>); packThemes: every installed pack's theme, in pack-id order, with the pack's title.
    static func resolve(modes: [String: String], legacyRamadan: Bool, packThemes: [(theme: ServerTheme, title: LText?)]) -> ThemeState {
        var s = ThemeState()
        var seen = Set<String>()
        for o in OccasionTheme.all {
            switch ThemeMode(rawValue: modes[o.id] ?? "hidden") ?? .hidden {
            case .forced: if s.forced == nil { s.forced = o.option }; seen.insert(o.id)
            case .optional: s.options.append(o.option); seen.insert(o.id)
            case .hidden: break
            }
        }
        // pack themes: the dashboard mode for the theme id wins, else the pack's own force flag (true → forced, false → optional)
        var packForced: ThemeOption? = nil
        for (t, title) in packThemes {
            let mode = modes[t.id].flatMap(ThemeMode.init(rawValue:)) ?? (t.force ? .forced : .optional)
            if mode == .hidden { continue }
            let name = title ?? OccasionTheme.get(t.id).flatMap { LText($0.name) } ?? LText(t.palette?.title ?? L("ثيم إضافي"))!
            let opt = ThemeOption(id: t.id, name: name, palette: t.palette, accent: t.accent, builtin: false, decor: t.decor ?? DecorSets.builtin[t.id])
            if mode == .forced { packForced = opt }                 // last forced pack wins (as in 3.7)
            else if !seen.contains(t.id) && !s.options.contains(where: { $0.id == t.id }) { s.options.append(opt) }
        }
        if s.forced == nil { s.forced = packForced }
        if legacyRamadan, modes["ramadan"] == nil, let r = OccasionTheme.get("ramadan") {
            s.soft = ThemeOption(id: "flag.ramadan_theme", name: LText(r.name)!, palette: r.palette, accent: r.accent, builtin: true, decor: DecorSets.builtin["ramadan"])
        }
        return s
    }
}
