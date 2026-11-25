// Adhkar texts copied letter-exact from Hisn al-Muslim (hisnmuslim.com API; number = item ID there), then reviewed against
// /home/user/tab/files/tafaul_verification.md on Oct 21 2026: FIX 1007, 1020 applied; REMOVED 1008, 1014, 1027, 1032, 1041.
// Oct 22 2026 (v3, strict sahih-only): REMOVED 1010. Oct 22 2026 (v3.1 b5): REMOVED 1015.
// v3.2 (Oct 22 2026): `source` is now the short reference (collection + number) re-checked on dorar.net / sunnah.com;
// the full reference, grading and graders live in Resources/phrase_sources.json (app) — see Tafaul_v3.2_Report.pdf.
// v3.3 (Oct 22 2026): REMOVED the 108 motivational lines (ids 1–108) and the five disputed items 1016, 1020, 1028, 1029, 1034 (sahih only).
// Texts unchanged in v3.2. Items with differing gradings: Phrase.disputedIDs (labelled in the app, kept off widgets/notifications).
import Foundation

extension Phrase {
    /// Verified adhkar / duas / hadith. `Phrase.all` (Poetry.swift) = these + the verified poetry verses.
    static let base: [Phrase] = [
        Phrase(id: 1001, text: "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", category: .adhkar, kind: .dhikr, source: "مسلم ٢٦٩٢"), // hisnmuslim #91
        Phrase(id: 1002, text: "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحانَ اللَّهِ الْعَظِيمِ", category: .adhkar, kind: .dhikr, source: "البخاري ٦٦٨٢"), // hisnmuslim #256
        Phrase(id: 1003, text: "سُبْحَانَ اللَّهِ، وَالْحَمْدُ لِلَّهِ، وَلاَ إِلَهَ إِلاَّ اللَّهُ، وَاللَّهُ أَكْبَرُ", category: .adhkar, kind: .dhikr, source: "مسلم ٢١٣٧"), // hisnmuslim #261
        Phrase(id: 1004, text: "أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ", category: .adhkar, kind: .dhikr, source: "البخاري ٦٣٠٧"), // hisnmuslim #96
        Phrase(id: 1005, text: "لاَ إِلَهَ إِلاَّ اللَّهُ وَحْدَهُ لاَ شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ، وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ", category: .adhkar, kind: .dhikr, source: "البخاري ٦٤٠٣"), // hisnmuslim #92
        Phrase(id: 1006, text: "لاَ حَوْلَ وَلاَ قُوَّةَ إِلاَّ بِاللَّهِ", category: .adhkar, kind: .dhikr, source: "البخاري ٦٣٨٤"), // hisnmuslim #260
        Phrase(id: 1007, text: "رَضِيتُ بِاللَّهِ رَبّاً، وَبِالْإِسْلاَمِ دِيناً، وَبِمُحَمَّدٍ رَسُولاً", category: .adhkar, kind: .dhikr, source: "أبو داود ١٥٢٩"), // FIXED per tafaul_verification.md (was hisnmuslim wording)
        Phrase(id: 1009, text: "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ: عَدَدَ خَلْقِهِ، وَرِضَا نَفْسِهِ، وَزِنَةَ عَرْشِهِ، وَمِدَادَ كَلِمَاتِهِ", category: .adhkar, kind: .dhikr, source: "مسلم ٢٧٢٦"), // hisnmuslim #94
        Phrase(id: 1011, text: "أَعُوذُ بِكَلِمَاتِ اللَّهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ", category: .adhkar, kind: .dhikr, source: "مسلم ٢٧٠٨"), // hisnmuslim #97
        Phrase(id: 1012, text: "بِسْمِ اللَّهِ الَّذِي لاَ يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلاَ فِي السّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ", category: .adhkar, kind: .dhikr, source: "أبو داود ٥٠٨٨"), // hisnmuslim #86
        Phrase(id: 1013, text: "اللَّهُمَّ إِنِّي أَسْأَلُكَ الْعَفْوَ وَالْعَافِيَةَ فِي الدُّنْيَا وَالآخِرَةِ", category: .adhkar, kind: .dua, source: "أبو داود ٥٠٧٤"), // hisnmuslim #84
        Phrase(id: 1017, text: "سُبْحَانَ ذِي الْجَبَرُوتِ، وَالْمَلَكُوتِ، وَالْكِبْرِيَاءِ، وَالْعَظَمَةِ", category: .adhkar, kind: .dhikr, source: "أبو داود ٨٧٣"), // hisnmuslim #37
        Phrase(id: 1018, text: "رَبَّنَا وَلَكَ الْحَمْدُ، حَمْداً كَثيراً طَيِّباً مُبارَكاً فِيهِ", category: .adhkar, kind: .dhikr, source: "البخاري ٧٩٩"), // hisnmuslim #39
        Phrase(id: 1019, text: "رَبِّ اغْفِرْ لِي، رَبِّ اغْفِرْ لِي", category: .adhkar, kind: .dua, source: "أبو داود ٨٧٤"), // hisnmuslim #48
        Phrase(id: 1021, text: "اللَّهُمَّ أَعِنِّي عَلَى ذِكْرِكَ، وَشُكْرِكَ، وَحُسْنِ عِبادَتِكَ", category: .adhkar, kind: .dua, source: "أبو داود ١٥٢٢"), // hisnmuslim #59
        Phrase(id: 1022, text: "اللَّهُمَّ إِنِّي أَسْأَلُكَ الْجَنَّةَ وَأَعُوذُ بِكَ مِنَ النَّارِ", category: .adhkar, kind: .dua, source: "أبو داود ٧٩٢"), // hisnmuslim #61
        Phrase(id: 1023, text: "اللَّهُمَّ أَنْتَ السَّلاَمُ، وَمِنْكَ السَّلاَمُ، تَبَارَكْتَ يَا ذَا الْجَلاَلِ وَالْإِكْرَامِ", category: .adhkar, kind: .dhikr, source: "مسلم ٥٩١"), // hisnmuslim #66
        Phrase(id: 1024, text: "اللَّهُمَّ لاَ مَانِعَ لِمَا أَعْطَيْتَ، وَلاَ مُعْطِيَ لِمَا مَنَعْتَ، وَلاَ يَنْفَعُ ذَا الْجَدِّ مِنْكَ الجَدُّ", category: .adhkar, kind: .dhikr, source: "البخاري ٨٤٤"), // hisnmuslim #67
        Phrase(id: 1025, text: "سُبْحَانَ المَلِكِ القُدُّوسِ", category: .adhkar, kind: .dhikr, source: "أبو داود ١٤٣٠"), // hisnmuslim #119
        Phrase(id: 1026, text: "اللَّهُمَّ إِنِّي أَعُوذُ بِكَ مِنَ الْهَمِّ وَالْحَزَنِ، وَالْعَجْزِ وَالْكَسَلِ، وَالْبُخْلِ وَالْجُبْنِ، وَضَلَعِ الدَّيْنِ وَغَلَبَةِ الرِّجَالِ", category: .adhkar, kind: .dua, source: "البخاري ٦٣٦٩"), // hisnmuslim #121
        Phrase(id: 1030, text: "اللَّهُمَّ لاَ طَيْرَ إِلاَّ طَيْرُكَ، وَلاَ خَيْرَ إِلاَّ خَيْرُكَ، وَلاَ إِلَهَ غَيْرُكَ", category: .adhkar, kind: .dua, source: "أحمد ٧٠٤٥"), // hisnmuslim #205
        Phrase(id: 1031, text: "اللَّهُمَّ قِنِي عَذَابَكَ يَوْمَ تَبْعَثُ عِبَادَكَ", category: .adhkar, kind: .dua, source: "أبو داود ٥٠٤٥"), // hisnmuslim #104
        Phrase(id: 1033, text: "اللَّهُ اللَّهُ رَبِّي لاَ أُشْرِكُ بِهِ شَيْئاً", category: .adhkar, kind: .dhikr, source: "أبو داود ١٥٢٥"), // hisnmuslim #125
        Phrase(id: 1035, text: "سُبْحَانَ اللَّهِ", category: .adhkar, kind: .dhikr, source: "مسلم ٢١٣٧"), // hisnmuslim #240
        Phrase(id: 1036, text: "اللَّهُ أَكْبَرُ", category: .adhkar, kind: .dhikr, source: "مسلم ٢١٣٧"), // hisnmuslim #241
        Phrase(id: 1037, text: "لاَ إِلَهَ إِلاَّ اللَّهُ", category: .adhkar, kind: .dhikr, source: "مسلم ٢١٣٧"), // hisnmuslim #245
        Phrase(id: 1038, text: "مَنْ قَالَ: سُبْحَانَ اللَّهِ الْعَظِيمِ وَبِحَمْدِهِ غُرِسَتْ لَهُ نَخْلَةٌ فِي الْجَنَّةِ", category: .adhkar, kind: .hadith, source: "الترمذي ٣٤٦٤"), // hisnmuslim #259
        Phrase(id: 1039, text: "مَنْ صَلَّى عَلَيَّ صَلاَةً صَلَّى اللَّهُ عَلَيْهِ بِهَا عَشْراً", category: .adhkar, kind: .hadith, source: "مسلم ٤٠٨"), // hisnmuslim #219
        Phrase(id: 1040, text: "أَقْرَبُ مَا يَكُونُ الْعَبْدُ مِنْ رَبِّهِ وَهُوَ سَاجِدٌ فَأَكثِرُوا الدُّعَاءَ", category: .adhkar, kind: .hadith, source: "مسلم ٤٨٢"), // hisnmuslim #252
        Phrase(id: 1042, text: "لَأَنْ أَقُولَ سُبْحَانَ اللَّهِ، وَالْحَمْدُ لِلَّهِ، وَلاَ إِلَهَ إِلاَّ اللَّهُ، وَاللَّهُ أَكْبَرُ، أَحَبُّ إِلَيَّ مِمَّا طَلَعَتْ عَلَيْهِ الشَّمسُ", category: .adhkar, kind: .hadith, source: "مسلم ٢٦٩٥"), // hisnmuslim #257
        Phrase(id: 1043, text: "كَلِمَتَانِ خَفِيفَتَانِ عَلَى اللِّسَانِ، ثَقِيلَتَانِ فِي الْمِيزَانِ، حَبِيبَتَانِ إِلَى الرَّحْمَنِ: سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحانَ اللَّهِ الْعَظِيمِ", category: .adhkar, kind: .hadith, source: "البخاري ٦٦٨٢"), // hisnmuslim #256
    ]
}
