# تفاؤل (Tafaul) — build notes

Built on Linux, no Mac:
- Swift 6.4.1 RELEASE toolchain (debian12) from swift.org
- iPhoneOS 27.0 SDK (github.com/xybp888/iOS-SDKs release iOS27.0-SDKs); arm64 swiftinterfaces copied from arm64e; `arm64e.x1-ios` targets in .tbd rewritten to `arm64-ios`
- resource dir = toolchain's lib/swift/{shims,clang,apinotes} only (avoid Linux CoreFoundation), plus `-I shims`
- link with Debian lld-16 `ld64.lld` (the toolchain's lld refuses iOS), `-adhoc_codesign`
- `avail.c` provides `__isPlatformVersionAtLeast` (normally from clang_rt.ios)
- iOS 27 SDK makes SwiftUI `@State` a macro (plugin only in Xcode) → app avoids @State
- Widgets use StaticConfiguration (AppIntent configs need Xcode's metadata processor) → three widget kinds instead
See build.sh. Package: Payload/Tafaul.app + PlugIns/TafaulWidget.appex, zipped as .ipa.

## v2 (Oct 21, 2026)
- Widget link: `-e _NSExtensionMain` (Foundation's extension main, what Xcode passes for every app extension). The Swift @main
  WidgetBundle is still found by ExtensionFoundation via the `__swift5_entry` section. Entering at Swift `_main` (v1) makes
  WidgetBundle.main() trap in `_EXRunningExtension._shared` (iOS 27 + Swift 6.4, xtool issue #313) or return (macOS 26, CodexBar #1095),
  so chronod never gets descriptors and nothing shows in the widget gallery. Check: `llvm-nm -m TafaulWidget | grep NSExtensionMain` → `U`,
  LC_MAIN entryoff = start of __stubs, first lazy-bind = _NSExtensionMain.
- Both binaries linked with `-x` (strip local symbols) to keep the ipa small.
- Fonts: OFL Arabic fonts subset with fontTools (ASCII + U+0600–06FF + ﷺ) in FontsSub/, shipped ONCE inside TafaulWidget.appex
  (appex UIAppFonts = filenames; app UIAppFonts = PlugIns/TafaulWidget.appex/<file> + runtime CTFontManager registration).
- Packaging (no script file; done from python): stage2/Payload/Tafaul.app, XML Info.plists (2.0 / 2), PkgInfo, icons, Licenses/.
  Sign: `ldid -S ent_ext.plist <appex dir>` (application-identifier com.alsalmi.tafaul.widget), then `ldid -w -S ent_app.plist <app dir>` (shallow, so the appex keeps its own entitlements).
- Publishing: site publish of a folder > 1.3 MB goes through staging, which failed 5/5 on Oct 21 (ENOENT …/uploads/<id>/files/index.html on control); keep the site folder under 1.3 MB and the ipa under 900 KB so it goes in one request.

## v3 (Oct 22, 2026)
- New files: Shared/PrayerCalc.swift (adhan-swift port; verified identical to adhanpy for Riyadh/Cairo/London/NY on 3 dates; Umm al-Qura Isha +120 in Ramadan),
  App/Glass.swift (Liquid Glass helpers: .glassEffect / GlassEffectContainer / .buttonStyle(.glass) behind #available(iOS 26), material fallback),
  App/PrayerStore.swift (location, tracker bitmask per day, sunnah, fasting, ALL notifications planned together — nearest 60),
  App/PrayerView.swift, App/AdhkarView.swift (reads adhkar_sabah_masa.json from the bundle, shipped verbatim), App/Celebration.swift
  (Canvas confetti + synthesized WAV pop), App/QuitView.swift, App/ReportView.swift, Widget/PrayerWidgets.swift.
- No @State anywhere (macro). View-local state = `@StateObject private var x = Box(false)` (Box in Glass.swift).
- build.sh: app now -Osize; each target only deletes its own binary (v2 deleted both).
- Fonts: FontsSub now holds TIGHTER subsets (chars used in Phrases + JSON + app sources + basic Arabic; HarfBuzz shaping
  verified identical to the v2 subsets for all 167 texts). AmiriQuran-Regular.ttf (OFL) subset to the Qur'an entries' chars, in the app bundle root.
- Appex Info.plist: only additions vs v2 = version 3.0/3 and NSWidgetWantsLocation=true. App plist: removed UIUserInterfaceStyle=Dark,
  added NSLocationWhenInUseUsageDescription, NSFaceIDUsageDescription, AmiriQuran in UIAppFonts.
- Packaging: package() in the worker transcript = copy stage2 icons/Licenses/PkgInfo, plists via plistlib, ldid appex then `ldid -w` app, zip -9.
  Publish limit: 989 KB ipa FAILED (ENOENT staging), 895 KB went in one request. Keep the ipa < ~900 KB.

## v3.1 (Oct 22, 2026)
- New: Shared/Occasions.swift (Umm al-Qura occasions, used by app + widget), Widget/OccasionWidget.swift (kind TafaulOccasion: rect/inline/circular/systemSmall),
  App/OccasionsView.swift, App/Habits.swift (عاداتي), App/Challenge.swift (تحدي الأسبوع + أوسمة + BadgeShareCard), App/Duas.swift (دعائي + اقتراح).
  AdhkarView → «أذكاري» with sessions sabah/masa/salah/nawm; salah/nawm/duas come from Resources/adhkar_salah_nawm.json (a copy of
  /home/user/tab/files/adhkar_salah_nawm.json keeping only the fields the app reads; texts byte-identical, checked in python). Resources/adhkar_sabah_masa.json likewise trimmed.
- Size work (v3.1 ipa 907,049 B): app compiled with `-Xfrontend -disable-concrete-type-metadata-mangled-name-accessors` (−65 KB compressed; the widget gets
  bigger with it, so the widget is unchanged); Glass helpers are ViewModifiers now (−35 KB); interpolated Text(...) → Text(verbatim:);
  zip -9 then `advzip -z -4 -i 15` (−32 KB); icons pngquant+zopflipng in ResourcesOpt/ (−15 KB); Licenses/OFL.txt = the six OFL files concatenated.
  Tried and rejected: widget -Osize (−1 KB compressed only), machine outliner (no change), generic-specializer off (bigger), name-table pruning (−1.6 KB).
- Fonts: FontsSub re-subset (/tmp/fontsub.py logic: chars of Phrases + both JSONs' texts + Swift strings ∪ the v3 cmap; fontTools DEFAULT layout features, no hinting,
  no glyph names). HarfBuzz shaping identical to the full fonts on all texts. AmiriQuran needs 'آأإؤئ' added to its text or ccmp ligatures for madda are lost.
  v3 subsets kept in FontsSub_v3.
- Publish: any file > 900,000 B goes through site.stage slices; control answers `ENOENT …/uploads/<id>/files/index.html` but the deploy DOES go through —
  always verify by downloading and hashing instead of trusting the error.
- v3.1 b5 (Oct 22): removed 1015; packaged by copying stage4 → stage5, swapping binaries, CFBundleVersion 5, ldid appex then -w app, zip -9 + advzip. 907,020 B.

## v3.2 build 6 (Oct 22, 2026)
- New App/SourceInfo.swift (SourceDetail, SourceDB ← Resources/phrase_sources.json, SourceChip, InfoButton, SourceSheet); Phrase.disputedIDs / typeTitle / sourceLine
  in Shared/Model.swift; pool(includeDisputed:) — only the in-app Store passes true. Phrases.swift `source` = short ref (Arabic-Indic digits).
- Adhkar JSON: new fields ref / type (ayah|hadith|dhikr|dua) / status ("disputed") / partial. Texts byte-identical to v3.1.
- Prayer settings: «تفاصيل الحساب» + open-Settings button on denied location. Widgets show the city name and a source line.
- PrivacyInfo.xcprivacy in app + appex; Licenses/adhan-swift-MIT.txt in the app. Quit counter in its own «أدوات شخصية» section.
- Packaging: copy stage5 → stage6, swap binaries/resources, plists 3.2/6, ldid appex then -w app, zip -9 + advzip. ipa 938,042 B, sha256 f5a72d23cbe2e84cbea1729a44e738afb1b3dddfb741e508f2443fa67e094ecf.
- Untested on a device. Report: Tafaul_v3.2_Report.pdf.


## v3.3 build 7 (Oct 22, 2026)
- Content: the 108 motivational lines (ids 1–108) and the disputed 1016/1020/1028/1029/1034 + JSON as-11/du-05 REMOVED. Poetry: Shared/Poetry.swift is GENERATED
  from Docs/poetry_v33_selected.json (108 verses, ids 2001–2108, kind .verse, categories hikma/sabr/amal/akhlaq; source = poet; VerseMeta = era/source/url;
  attributedOnly = «يُنسب»). Selection = files/tafaul_poetry.json (117, aldiwan.net, verified by worker 261468c1) minus بشار/المعري/أبو نواس/صالح بن عبد القدوس (8)
  and sh-078 («فإن اليأس كفر»); text = the *_plain fields (source tashkeel stripped, letters unchanged — the site's tashkeel has mistakes).
  Regenerate with the gen_poetry() snippet: escape "\n" in Swift literals.
- New files: App/Profile.swift (ProfileStore gender/age/periods, OnboardingView, ProfileSettingsView, ExcuseLogList, AddExcuseSheet), App/WidgetDesignView.swift,
  Shared/WidgetDesign.swift, Shared/Poetry.swift, Widget/CustomWidget.swift (kind TafaulCustom «تصميمي»). SplashView in TafaulApp.swift (1.8 s, black, icon + «تطوير السالمي»).
- Excused days: PrayerStore.countedDays skips ProfileStore.excused(day); streaks skip them without breaking; «هل صليت؟» not scheduled on them / during an ongoing period.
- Navigation: 5 native tabs (tags 10 الإقلاع, 11 القبلة, 0 الرئيسية [centre], 2 أذكاري, 12 دعائي); everything else is a Route pushed on the home NavigationStack(path:)
  via Store.go(_:). PrayerView/MoreView no longer wrap their own NavigationStack. DuasView(asTab:) hides «إغلاق».
- Widget data channel (SharedSettings in Shared/Fonts.swift): (1) App Group = ours or the first group in the embedded.mobileprovision (zsign-style signers
  put the profile's entitlements on the binary), (2) a named UIPasteboard copy of the keys (font, palette, pr.*, wd.design) written by the app on every
  launch/foreground/change and read only in the appex, (3) defaults. The widget echoes the design stamp back (group or 2nd pasteboard) so the designer screen
  can show «✓ الأداة استلمت تصميمك». No entitlement added (ent_app/ent_ext unchanged) — UNTESTED on device which channel his signer allows.
- Notifications: adhkar/Friday/habits are REPEATING UNCalendarNotificationTrigger (never run out); «هل صليت؟» one-shot N min after adhan (pr.checkDelay, default 30,
  capped 5 min before the time ends), as many as fit in 63 − repeating − fasting, + a «renew» notice; BGAppRefreshTask com.alsalmi.tafaul.refresh
  (Info.plist BGTaskSchedulerPermittedIdentifiers + UIBackgroundModes fetch). Actions: «صليت ✅» (background, marks done), «ذكّرني بعد ١٥ دقيقة».
- Fonts: 7 new OFL fonts in Fonts/ as Taf*.ttf (Cairo 700, Noto Naskh 600, El Messiri 600, Changa 600, Markazi 600 instanced with varLib.instancer; Rakkas; Almarai Bold),
  names rewritten to TafCairo… (nameID 1/4/6). All widget fonts re-subset into FontsSub33/ (corpus chars ∪ basic Arabic letters/tashkeel/digits ∪ ASCII), HarfBuzz
  shaping identical to the full fonts on 899 texts. Licenses/OFL.txt = v3.2 OFL.txt + the 7 new OFL texts.
- Packaging: package() = copy stage6 → stage7, swap binaries/JSON/fonts/OFL, plists 3.3/7 (+UIAppFonts, BG keys), ldid appex then -w app, zip -9 + advzip. ipa 1,249,223 B.


## v3.4 build 8 (Oct 22, 2026)
- Notifications (App/PrayerStore.swift `enum Notifications`): build() now reads the permission first (asks once per launch if notDetermined and any reminder is on),
  then removes ONLY our planned ids (keeps «ذكّرني بعد ١٥ دقيقة» `.later` snoozes and `test.*`), budget = 63 − repeating − fasting − kept. Triggers use explicit
  Gregorian calendar + TimeZone.current in DateComponents (comps()), every add() has an error handler → UserDefaults notif.lastError (shown on the test screen).
  «هل صليت؟» content: interruptionLevel .timeSensitive, threadIdentifier "pray". Stores notif.next / notif.nextTitle (first planned check) for settings.
- MoreView: «أول سؤال قادم: …» line under the delay picker; NotificationTestSection («اختبار الإشعارات»: 5 s test, permission status, pending count + next 4,
  last error, denied hint + «فتح إعدادات الآيفون», «تحديث الجدولة الآن»); LicensesView «المصادر والتراخيص» (Tanzil notice verbatim, adhan MIT, OFL).
- Qur'an: 20 passages (58 ayat) in the two adhkar JSONs compared programmatically with Tanzil Uthmani 1.1 (tanzil.net txt-2 download, /home/user/iosbuild/tanzil/uthmani.txt):
  all identical (partial ones are exact substrings; Tanzil prefixes the basmala to v1 of 112–114, the app shows the ayah without it). Every in-app quran.com credit → Tanzil;
  Friday tip links https://tanzil.net/#18:1. Licenses/Tanzil.txt (Tanzil copyright block verbatim) in the app bundle.
- Widget sources unchanged; swiftc leaves widget.o's mtime alone when the bytes are identical (rebuilt from scratch: identical) — not a skipped compile.
- Packaging: cp -a stage7 stage8, swap both binaries, + Licenses/Tanzil.txt, plists 3.4/8, /home/user/iosbuild/keep/ldid -S ent_ext appex, then -w -S ent_app app, zip -9 + advzip.
  ipa 1,268,652 B, sha256 715db625f9cc9f05278739b6c49c7f51593dc590a59cbc7ce57bf4b17caa93a1. Backup of v3.3 source: /home/user/iosbuild/proj_v33b7_backup.


## v3.5 build 9 (Oct 22, 2026) — multi-language
- Languages: ar (default) + en, zh-Hans, hi, es, fr, bn, pt, ru, id, ur. RTL for ar/ur (Lang.direction), LTR for the rest. Non-Arabic scripts use the system font (no CJK fonts bundled).
- Shared/Lang.swift: AppLang (native name, rtl, locale), Lang.current (app: UserDefaults "lang"; widget: SharedSettings "lang"), Lang.set (SharedSettings + AppleLanguages),
  Lang.table = <code>.lproj/Localizable.strings via NSDictionary (widget reads the HOST app bundle), L(key) / L(key, args) with {0}/{1}, LX(ar, id) for Arabic words that
  have two meanings (ذكر male → GENDER_MALE; القاهرة/الجزائر/تونس/المغرب city/country → CITY_*/COUNTRY_*), Lang.appName ("Tafaul" for LTR), Lang.pct (٪ vs %).
- Every Arabic UI literal wrapped in L() (keys = the Arabic text, literal so the extractor sees them). Static lets → computed vars so they re-read the language.
  Locale(identifier:"ar") → Lang.locale; .rightToLeft → Lang.direction; arrows/chevrons use forward/backward.
- RootView: @AppStorage("lang") + .id(lang) rebuild, environment direction/locale; onChange reschedules notifications + reloads widgets. Splash keeps
  «تطوير السالمي / اللهم اكتب له الأجر والثواب» in Arabic, plus one L("SPLASH_DEV") line under it for non-Arabic.
- Language picker: onboarding welcome step (2-column grid) + Settings «اللغة» → LanguagePickerView (+ «إظهار الترجمة» toggle, AppStorage "showTr").
- Religious text: Arabic always shown. Qur'an = QuranEnc.com translations verbatim (Resources/quran_meanings.json; terms in Licenses/QuranEnc.txt; Tanzil translations
  rejected — non-commercial). Adhkar/duas/hadith/poetry = approximate meaning translations (<code>.lproj/Content.strings keyed by item id, p<id>, t<n>, <id>#m, <id>#r)
  under the Arabic with a red ApproxNote. App/QuranMeaning.swift holds QuranMeaningView, Tr, ApproxNote, TranslationBlock, .arabicText().
- Notifications: plan capped at 61 (64-slot iOS limit incl. test/snoozes), checks planned before fasting reminders; sendTest trims the farthest pray.* at ≥62 pending.
- Translation pipeline in /home/user/iosbuild/i18n: ui_keys.json (697) + religious_items.json (232) → <code>.ui.json / <code>.content.json (worker per language, check.py),
  then an independent reviewer per language (<code>.review.json). delta_ui.json = keys added after the snapshot (translated by hand). infoplist.json = permission texts.
- Packaging: package() copies stage8 → stage9, swaps binaries + quran_meanings.json + Licenses/QuranEnc.txt, writes <code>.lproj/{InfoPlist,Localizable,Content}.strings
  as binary plists (ar: InfoPlist only), plists 3.5/9 + CFBundleLocalizations, ldid appex then -w app, zip -9 + advzip.
- Integration pass after review: «أبجد» font preview is Text(verbatim:); singular forms via key+"|one" (en/fr/es/pt; L(key,arg) picks it when the only arg is 1);
  widget description now says «الرئيسية ← تصميم الويدجت» (was «المزيد»); p2108 unified on al-Zawzani's reading in all languages. 250 reviewer changes logged in
  /home/user/tab/files/tafaul_translations_review.md.
- NOTE (kernel revival): functions revived after a compaction keep a STALE globals dict — rebind with types.FunctionType(f.__code__, globals(), …) before package().
- ipa 1,697,266 B, sha256 ff85f41ff59908af37b13102e5361a48f39fd65e66e9a062616efea72f47b484. Published https://tafaul.sites.tab.bot/tafaul.ipa (site.publish answered ENOENT as usual; download hash matches).
  Source: /home/user/tab/files/tafaul-ios-source-v3.5.zip (proj without build/stage* + i18n). Backup of v3.4 source: /home/user/iosbuild/proj_v34b8_backup.
- Untested on a device/simulator.


## v3.6 build 10 (Oct 22, 2026) — المصحف الكامل + two Arabic text fixes
- Arabic fixes (approved by السالمي «نعم», 10:38 PM): p2086 «يا سلم ابن عمر» → «يا سلم بن عمرو» (Ibn al-Muʿtazz, Ṭabaqāt al-shuʿarāʾ, shamela 7867/89).
  p2068 «كملت فلما استكملت» → «ضاقت فلما استحكمت». The second hemistich stays «فرجت وكان يظنها لا تفرج», as in وفيات الأعيان 1/46 (shamela 1000/40),
  التنوخي الفرج بعد الشدة, التذكرة الحمدونية 8/44 and the islamweb edition of البداية والنهاية. Only one Shamela edition of البداية (23708/3528) has «وكنت أظنها».
  VerseMeta source/url updated for both; files/tafaul_poetry.json (sh-073, sh-093) and i18n/religious_items.json updated; all 10 translations fixed (check.py OK).
- Mushaf: App/Mushaf.swift (data + SHA-256 check via CryptoKit, search, bookmarks, QuranEnc on-demand store, MushafHome, MushafReader) and
  App/MushafMeta.swift (generated from Tanzil quran-data.xml: 114 surahs and 30 juz starts). Route.mushaf / .mushafRead(MushafRange).
  Home tile «المصحف» after «الأذكار»; the bottom bar is unchanged (5 tabs).
- Text: Resources/quran-uthmani.txt is the Tanzil download byte for byte (uthmani, txt-2, marks+sajdah+rub+tatweel; those flags reproduce the
  v3.4 file). sha256 7f30c647331a61100ebf24a80507dc0fcdd9f2df97f1312b5b2dfcb982a7f326, re-downloaded today and identical. 6236 ayat, per-surah counts
  match the metadata, 327,514 letters (Unicode Lo), 714,711 characters. The app refuses to show the mushaf if the hash or the ayah order does not match.
  Basmala: Tanzil prefixes it to ayah 1 of 112 surahs (95 and 97 use «بِّسْمِ»). The reader shows those 4 words as the heading and the rest as ayah 1, characters unchanged.
- Font: the bundled AmiriQuran was an 82 KB subset missing 14 Quranic marks, so it was replaced by the full Google Fonts AmiriQuran-Regular.ttf
  (136,920 B, sha256 e2a47644…, covers every code point in the text). Licenses/OFL-AmiriQuran.txt was added.
- NOTE: this SDK's @State is a macro with no plugin in the cross toolchain, so use @StateObject + an ObservableObject (or Box) for view state.
- Search: three normalisations (dagger alef→ا; dagger dropped; loose = no ا/و/ي, no spaces, used only for queries of 3+ letters). Exact matches are ranked first.
- Translations: QuranEnc /api/v1/translation/sura/<key>/<s>, cached at Application Support/quranenc/<key>/<s>.json with the version from
  /api/v1/translations/list/<iso> (re-fetched when QuranEnc lists a newer version). Shown only when !Arabic && showTr, with the red ApproxNote and title·v·QuranEnc.com.
- Packaging: stage9 → stage10, swap binaries, + quran-uthmani.txt + full AmiriQuran + OFL, merge the 32 new keys into each <code>.lproj/Localizable.strings,
  regenerate Content.strings, plists 3.6/10, ldid appex then -w app, zip -9 + advzip.
- Final ipa 2,078,196 B, sha256 669b1a8941e8795e3c3b99dfca374ea6986441a55eaa8ca9e6560a8e81d8373a (download hash-verified). Untested on a device.


## v3.7 build 11 (Oct 22, 2026 ~00:10 Riyadh, worker 2daa490c): backend + server-driven UI + home customization + lock widgets
- New files: App/Remote.swift (Backend helpers, InstallID in Keychain + UserDefaults copy, RemoteConfig lenient parser, Remote store:
  ping ≤1/10 min unless version/lang changed, /v1/config at launch/foreground (≥60 s apart) cached at Application Support/remote/config.json,
  message/update/pack logic, pack download + SHA-256 + Application Support/remote/packs/<id>.json + index.json, rebuildUI),
  App/ServerUI.swift (schema v1: LText, ServerIcon allow-list, BuiltinScreen ids → Route, ServerAction, ServerItem/Section/Tile/Card/Theme,
  ServerPack(data:packID:), ServerUI.merge, text-override allow rules), App/RemoteViews.swift (PrivacyText, CounterPill, MessageBanner,
  ServerCardView, RemoteSheetView → UpdateSheet / AlertSheet / PackConsentSheet, PacksView, SectionScreen), App/HomeLayout.swift
  (BuiltinTile table, HomeCards, HomeLayout store, HomeCustomizeView), Widget/LockWidgets.swift (TafaulLockPrayer + TafaulLockDhikr,
  accessoryRectangular + accessoryInline; two gallery kinds because AppIntent configs can't be built here).
- Edited: Lang.swift (Lang.overrides checked first in L()), Theme.swift (SafeColor, Palette.accentOverride), Glass.swift (ThemeStore.pick /
  applyServer / restore: palette.manual, palette.serverApplied, palette.saved, palette.declinedTheme), HomeView.swift (counter pill above the
  title row, message banner, cards from HomeLayout.visibleCards, FeatureGrid from HomeLayout.visibleTiles with context menu, long-press header →
  customization, routes section/homeCustomize/packs), TafaulApp.swift (Route cases, Remote + HomeLayout env objects, appBecameActive/
  appWentBackground, RootView sheet(item: remote.sheet), remoteReady gating on splash + onboarding, languageChanged), MoreView.swift
  («تخصيص الشاشة الرئيسية» row, «المحتوى والتحديثات» section, about text = PrivacyText.about, LicensesView «الخصوصية» section),
  TafaulWidget.swift (bundle + 2 lock widgets), Resources/PrivacyInfo.xcprivacy (ProductInteraction + DeviceID + CoarseLocation, not linked,
  no tracking).
- Strings: 49 new keys (+ "{0} مستخدم|one" en/es/fr/pt) in i18n/delta_ui_v37.json, appended to ui_keys.json and every <code>.ui.json,
  check.py OK ×10. Pre-3.7 copies in i18n/bak_v36/.
- Packaging: python3 proj/package37.py = stage10 → stage11, swap binaries + PrivacyInfo, merge delta into each Localizable.strings
  (binary plist), plists 3.7/11, ldid -Sent_ext appex then -w -Sent_app app, zip -9 + advzip. Site folder: /home/user/iosbuild/site37
  (index + tafaul.ipa + tafaul-admin.ipa copied byte-identical).
- Linux parse test: /home/user/iosbuild/t37 (stubs.swift + ServerUI.swift + RemoteConfig + main.swift, built with the Linux toolchain).
- Schema doc: /home/user/tab/files/tafaul_server_ui_schema.md (+ tafaul_schema_examples/).

## v3.8 build 13 (Oct 23, 2026)
- App/Account.swift: optional Google sign-in (ASWebAuthenticationSession, OAuth code + PKCE, iOS client, no secret, no SDK) → POST /v1/auth/google
  → backend session token in Keychain; settings sync of an allow-list of UserDefaults keys (SyncKeys) via GET/PUT /v1/me/settings, debounced 4 s
  on UserDefaults.didChangeNotification; merge = server wins, favourites/bookmarks unioned, tasbeeh totals max. Stores got reload methods.
  Welcome screen once (acct.welcomeDone), Settings → «الحساب والمزامنة». Never runs sync in SafeMode.
- Info.plist: second CFBundleURLTypes entry com.googleusercontent.apps.CHANGE_ME_IOS_CLIENT_ID (package38.py adds it).
- Strings: /home/user/iosbuild/i18n/delta_ui_v38.json (22 strings ×10). Packaging: package38.py (stage12 → stage13). Widget binary unchanged.


## v4.2 build 26 (Oct 23, 2026) — Home tile order from the dashboard
- App/Remote.swift: RemoteConfig.homeOrder ← config.home_order (strings matching ^[a-z0-9][a-z0-9_:.-]{0,69}$, deduped, ≤200; null/absent = []).
  Cached with the raw config JSON (offline uses the last good config).
- App/HomeLayout.swift: ordered(r) = user order (home.order, set by dragging in «تخصيص الشاشة الرئيسية») over serverOrdered(all, homeOrder) —
  the server list (only tiles this build has and flags show) first, the rest in default order at the end. Empty home.order (never dragged,
  or «استعادة الافتراضي») → the dashboard's order applies. Safe mode → default order. Flags still hide tiles.
- No new strings. App-only build (build26b.log); widget binary from stage25, re-signed. Packaging: python3 package42.py (stage25 → stage26), 4.2/26 both plists.
- Admin «لوحة تفاؤل» 1.4 (5): App/HomeOrder.swift (List + .onMove, editMode .active → drag handles; save → POST /admin/api/home_order {"order":[…]};
  reset → {"reset":true}); entry rows at the top of «الميزات والثيمات» and in Settings. Packaging admin/package14.py.
- Backend: setting home_order; CATALOG.tiles now carry icon/emoji/color and khatma/daily_goals/gratitude (min_app 4.1) in the app's default order;
  HOME_TILE_IDS + normHomeOrder; config.home_order (normalized, or null when never set); state.home_order + home_order_default.
  Web panel: «ترتيب الشاشة الرئيسية» card at the top of «الميزات» (pointer-event drag on ☰, save, reset), sw cache v6.


## v4.3 build 27 (Oct 24, 2026) — reviewer fixes: min iOS 17, privacy manifest, singular strings, app font copy
- build.sh: -target arm64-apple-ios17.0 (app + widget + avail.c), ld -platform_version ios 17.0 27.0, and the LINK uses an SDK overlay
  /home/user/iosbuild/s27o (symlinks to s27, except SwiftUICore.framework/SwiftUICore.tbd, patched): 961 symbols that iOS 17.0's SwiftUI
  exported (checked against the iPhoneOS17.0 SwiftUI.tbd) lacked $ld$previous entries, so a few (ZIndexTraitKey, Never:View WP,
  _FixedSizeLayout WP) bound strongly to SwiftUICore (absent on iOS 17 → launch crash). With the overlay SwiftUICore is LC_LOAD_WEAK and every
  strong import of both binaries was checked present in the iOS 17.0 SDK tbds. Recreate s27o if the SDK moves (script in the v4.3 worker notes).
- iOS 18-only APIs guarded: MushafStop41 (StopMarkAttr/StopMarkRenderer @available(iOS 18); on 17 the ayah-end ornament gets a light
  accent background instead of the ribbon), MushafFit322 (onScrollGeometryChange → MoreBelowProbe; on 17 the «تكملة الصفحة» hint stays shown).
  The main app does NOT use Apple Translation (that is the admin app).
- Fonts: app registers from its own Fonts/ (UIAppFonts → Fonts/*.ttf + AmiriQuran), widget folder only as fallback; widget keeps its copy.
- PrivacyInfo: UserDefaults reasons CA92.1 + 1C8F.1 (app group) in app and widget; collected types unchanged (CoarseLocation = server-side
  country from IP for the dashboard's countries card; GPS never leaves the device).
- Strings: i18n/delta_ui_v43.json (7 |one keys × zh-Hans/hi/bn/ru/id/ur). Packaging: python3 package43.py (stage26 → stage27), 4.3/27, MinimumOSVersion 17.0 both.


## v4.4 build 28 (Oct 24, 2026) — min iOS 16
- build.sh: -target arm64-apple-ios16.0 (app + widget + avail.c), ld -platform_version ios 16.0 27.0; same s27o SDK overlay (SwiftUICore weak).
- iOS 17 APIs shimmed (iOS 17+ calls the original API unchanged, iOS 16 gets the fallback):
  Shared/Compat16.swift  onChange16(of:) {old,new} (iOS 16: onChange(of:perform:) with [value] capture = old value)
  App/Compat16App.swift  sensoryFeedback16 (16: UIKit feedback generators), symbolReplace16 (16: no symbol replace anim),
                         numericText16 (16: .numericText()), scrollBottomMargin16 (16: none; classic tab bar), bounceBasedOnSize16 (16.4+),
                         Unavailable16 (16: icon + title instead of ContentUnavailableView)
  Widget/Compat16W.swift widgetBackground16 (17: containerBackground(for:.widget); 16: .padding() + .background for home widgets, plain for accessory)
  App/Mushaf.swift       verse reader: iOS 17 branch is the old scrollTargetLayout/scrollPosition code verbatim; iOS 16 branch reader16()
                         = ScrollViewReader + per-row offset PreferenceKey (MushafTop16Key) → m.pos; m.jump16 scrolls to the focus/last mark.
  App/TafaulApp.swift    the two scene-level onChange use the iOS 14 one-value form (old value was unused).
- Typecheck at ios16.0: 0 errors (app + widget). Symbol check: every non-weak bind of both binaries is exported by the iOS 16.1 SDK tbds
  (xybp888/iOS-SDKs; no public 16.0 set exists) incl. re-exports; Symbols.framework, SwiftUICore, libswiftXPC are weak.
  The 35 (app) / 7 (widget) weak binds absent on 16.1 are all iOS 17/18/26 APIs behind #available (TextRenderer, Glass, scrollPosition, …).
  tbd cache + resolver: /home/user/iosbuild/keep/ios16.1/ (resolver code in the v4.4 worker notes; parse tbd v3/v4 exports + re-exports).
- Packaging: python3 package44.py (stage27 → stage28): only the two binaries + Info.plists (4.4/28, MinimumOSVersion 16.0) change.
  stage27/Payload removed after (stage27/tafaul.ipa = b27 kept).


## v4.5 build 29 (Oct 24, 2026) — iqama countdown, hidden YouTube row, hidden «الدول» tile
- Shared/Iqama45.swift (pure, unit-tested on Linux in /home/user/iosbuild/t45: 20/20): IqamaOffsets (defaults F25 D20 A20 M10 I20, 0–120, parse
  {"fajr":25} and {"iqama_fajr":25}), PrayerPhase (.iqama / .next with previous), PrayerCounter.previous/next/phase/timeline/hoursMinutes.
  Sunrise is never an iqama nor "the previous prayer"; the iqama never runs past the next adhan; 0 minutes = no iqama phase.
- Shared/Iqama45Store.swift: IqamaOffsets.stored (SharedSettings key "iqama", mirrored to the widget; "iqama" added to SharedSettings.keys),
  IqamaOffsets.save, PrayerSchedule.phase/phases.
- App/Remote.swift: RemoteConfig.iqama ← config.iqama (+ flat iqama_<prayer>); Remote.config didSet → IqamaOffsets.save → WidgetReload.
  Flag form youtube_<handle>=true → youtube_url https://www.youtube.com/@<handle> ("_dot_" → ".").
- App/PrayerView.swift PrayerCard: iqama phase → «إقامة {0} بعد» + countdown (accent) + «الإقامة» time on the right, highlighted row = that prayer;
  next phase → old card + «مضى على {0} h:mm» line. PrayerStore.phase(at:).
- Widget/PrayerWidgets.swift: PrayerSnapshot.phase/iqama/since/end; timeline entries at every adhan AND iqama (20 entries);
  small: iqama title/time + timer, or next + count-up «مضى على» (Text(date, style: .timer) on a past date counts up); rectangular: same, line 3
  = «مضى على» instead of the Hijri line when known; inline/circular show «إقامة X»/«الإقامة» during the iqama phase.
- App/About322.swift AppInfo.youtubeURL/youtubeHandle (hosts youtube.com/youtu.be, https only); rows in Settings («قناة تفاؤل على يوتيوب»),
  «حول التطبيق» (يوتيوب) and «تواصل مع المطور» — hidden until set.
- App/Countries45.swift: CountriesModel (GET /v1/countries, cached in UserDefaults "countries.cache", 5 min) + CountriesView (flag + Locale region
  name + percent bar, «أخرى», footnote). Route .countries; tile "countries" (globe.europe.africa.fill, blue) after khatma; offByDefault (show_countries).
  HomeLayout.merge: tiles missing from the user's own order are inserted right after their default predecessor (not at the end).
- Isha symbol moon.stars.fill → moon.fill (no star motifs).
- Strings: /home/user/iosbuild/i18n/delta_ui_v45.json (13 keys × 10 languages) incl. a FIX for «المغرب» (the prayer showed as "Morocco" in 8 languages;
  the country uses COUNTRY_MOROCCO). Packaging: python3 package45.py (stage28 → stage29), 4.5/29, MinimumOSVersion 16.0 (unchanged).
- New strong imports checked against keep/ios16.1 tbds (refreshable, Locale.localizedString(forRegionCode:), etc.): all present.
- Backend (tafaul-api): setting "iqama" → config.iqama + iqama_<prayer> (absent when unset); POST /admin/api/iqama {"iqama":{…}} | {"reset":true};
  GET /v1/countries (percentages only, top 10 + other_pct, cached 5 min); CATALOG tile countries (default false, min_app 4.5);
  normHomeOrder inserts a missing id after its default predecessor. Web panel: «وقت الإقامة» card + «الدول» switch; sw cache v7.

## v4.6 build 30 (Oct 24, 2026 ~8:17–8:39 PM Riyadh, worker f73aaceb) — his 8:17–8:28 PM asks
- «مضى على …» on the home card = live h:mm:ss: PrayerCounter.hoursMinutesSeconds (Shared/Iqama45.swift; «١:٠٧:٢٣», hour unpadded, locale digits).
  Widgets unchanged: Text(date, style: .timer) already counts up with seconds (shows M:SS under an hour, H:MM:SS after).
- City label + gear on the PrayerCard is a Button → .sheet LocationSheet (App/Location46.swift: current city, «استخدم موقعي الحالي»
  (LocationService.requestOnce), denied note + open Settings, NavigationLink «اختر مدينة» → CityPickerView, picking closes; detents medium/large).
  GOTCHA: adding a closure property after onOpen made HomeView's trailing-closure `PrayerCard { store.go(.prayer) }` bind to the NEW closure
  (warning "backward matching of the unlabeled trailing closure") — HomeView now passes onOpen: explicitly. Keep labels on PrayerCard calls.
- Share images (App/Share46.swift): ShareFooter («☀ لتحميل تطبيق تفاؤل من قناة تيليجرام: @tafaulapp», handle LRI-isolated, ≤2 lines) +
  .shareDeveloperMark() («تطوير السالمي», 60% white, physical top-left) on ShareCard (HomeView), DhikrShareCard (Adhkar321), BadgeShareCard
  (Challenge). Pill icons: dhikr pill sparkles → leaf.fill; phrase pill moon.stars.fill → moon.fill (share card only).
- About: section «تواصل» → «قنوات خاصة بالتطبيق», order channel, Instagram, YouTube; email only with flag show_dev_email, personal Telegram
  (@a16da) only with show_dev_telegram (AppInfo.showDevEmail/showDevTelegram, default false). «تواصل مع المطور» (MoreView DeveloperView) =
  Instagram @55d_mom (AppInfo.developerInstagram, always) + the two flag-gated rows; channel and YouTube rows removed there.
- Strings: /home/user/iosbuild/i18n/delta_ui_v46.json (3 keys × 10). package46.py: stage29 → stage30, 4.6/30, applies v45+v46 deltas.
- ipa 4,075,514 B sha256 286419b7f5c2dd800fdbbdd6b5e747ad3623e44f9778a64da40c9784e6c29563. Source backup of edited files: /home/user/iosbuild/proj_v45b29_src_backup.

## v4.6 build 31 (Oct 24, 2026 ~8:40–8:47 PM Riyadh, worker e349b2fb) — contact layout correction only
- About «قنوات خاصة بالتطبيق» = ONLY the app channels (channel / Instagram / YouTube, each flag-gated as in 4.6); the section is omitted when none is set.
- «تواصل مع المطور» (MoreView DeveloperView) = Telegram @a16da + email + Instagram @55d_mom, ALWAYS (no flags). AppInfo.showDevTelegram/showDevEmail removed.
- bash build.sh app (log build31a.log), python3 package46b31.py (stage30 → stage31, 4.6/31). stage30 deleted after; b30 site backup: /home/user/iosbuild/site371_b30_backup.
- ipa 4,074,770 B sha256 b29c63bd52540b18f36e86326b2fe491082292c3164c0e4cdfbda03810a66339. Edited-file backup: /home/user/iosbuild/proj_v46b30_src_backup.


## v4.7 build 32 (Oct 24, 2026 ~9:34–10:05 PM Riyadh, worker 83f72530) — widget family «القادم والماضي» (his reference + 9:42 PM «دلّعه»)
- Widget/NextPrev47.swift: NPTheme (sunset/dawn/desert/night/mint/app), NextPrevSnap (next/prev via PrayerCounter.next/previous, after-next, iqama
  phase when opts.iqama), NextPrevProvider (entries at adhan, iqama, adhan−10 min; with seconds OFF an entry every minute for 6 h, h:mm text),
  NextPrevView: small = reference (city+icon | name, time, Text(.timer) countdown | prev + Text(.timer) count-up; iqama row replaces the city row;
  prev off → ProgressView(timerInterval:)), medium = «الماضي» | «القادم» columns + live bar, large = Hijri+Gregorian, next, «مضى على», bar, 6 times,
  accessoryRectangular/Inline. Countdown → theme alert colour in the last 10 min. Colours = 6 StaticConfiguration kinds: TafaulNextPrev (غروب, + lock
  screen), TafaulNextPrevDawn/Desert/Night/Mint/App (no AppIntent configs on this toolchain). Registered in TafaulWidget.swift bundle.
- Shared/NextPrev47Opts.swift NPOptions (SharedSettings key "np.opts" {seconds, prev, iqama}, default all true; "np.opts" added to SharedSettings.keys).
  App/WidgetDesignView.swift: NPBox + Section «القادم والماضي» (3 toggles → save + reloadAllTimelines) with footer on picking colours.
- Strings i18n/delta_ui_v47.json (17 keys × 10). package47.py: stage31 → stage32, 4.7/32, applies v45+v46+v47 deltas. stage30/stage31 deleted (b31 site
  backup: /home/user/iosbuild/site371_b31_backup). Edited-file backup: /home/user/iosbuild/proj_v46b31_src_backup.
- New widget imports (40) all exported by keep/ios16.1 tbds and bound to SwiftUI/WidgetKit/Foundation/libswiftCore (none to SwiftUICore). App: 0 new imports.
- ipa 4,139,542 B sha256 4236ec8f2953b3e71fa2c6704d033f8042548bb43ac5ba2f363e069f249de1cd. Swift small strings: kind names ≤15 bytes don't grep in the binary.


## v4.8 TEST build 33 (Oct 27, 2026 ~1:33–2:00 PM Riyadh, worker 5f6aff8c) — NOT the live release; beta site only
- His asks (1:32–1:40 PM): «تواصل معنا» saved chat + panel «محادثة المستخدمين»; «صفحات» Instagram-like owner posts with blue verified badge;
  «نشاط التطبيق» (real opens/users + usage time) in panel AND (toggle, OFF by default) in the app.
- App/Beta48.swift (new): VerifiedBadge (blue circle + white check Path — no star shapes), OfficialAvatar, ChatStore (anonymous device id
  UserDefaults "beta48.chat.device", cache AppSupport/chat48.json, GET /v1/chat [?peek=1], POST /v1/chat/send), ContactView (segmented type,
  bubbles, 20 s poll, pull-to-refresh), PagesStore/PagesView/PostCard (GET /v1/pages, cache pages48.json, AsyncImage, page TabView for >1 image,
  share = SocialShare.systemSheet(images + text «— من صفحة تفاؤل الرسمية»), copy), PublicActivity + ActivityCard (config key public_activity, present
  only while panel switch ON), SessionClock (foreground→background seconds, ≥3 s ≤4 h, POST /v1/session with InstallID, background task).
- Wiring: HomeLayout tiles "pages","contact" first in BuiltinTile.all + ordered() puts them in front unless the user/dashboard placed them;
  flags show_pages/show_contact (default ON) can hide them. Route .pages/.contact (TafaulApp.swift enum, HomeView destination + tileView with
  «🔴 رد جديد» / «🔴 منشور جديد» subtitles). RemoteConfig.publicActivity. TafaulApp: SessionClock.began() in onAppear + .active, ended() on
  .background; ChatStore.peek + PagesStore.fetch(markSeen:false) on active.
- iOS 27 SDK: @State is a MACRO (plugin missing in this toolchain) → use @StateObject Box(...) (as the rest of the code does).
- New strings are Arabic L() keys only (no i18n delta yet → other languages show Arabic for these screens). Add a delta before a real release.
- package48beta.py: stage32 → stage33, only app binary + plists (4.8/33) change; widget binary kept from stage32 (U _NSExtensionMain ✓).
  Every other file in Payload byte-identical to b32 (incl. quran-uthmani.txt 7f30c647…). 54 new imports checked against keep/ios16.1 tbds: all present.
- ipa 4,191,417 B sha256 d1c1e6db77f9cafa7e3d5dfc98cf51dc3c13b3292ad9878a0eba84f8ea782b72 → https://tafaul-beta.sites.tab.bot/tafaul-beta.ipa
  (site dir /home/user/iosbuild/site_beta; publish CLI answered ENOENT but bytes landed — download hash-verified). Live 'tafaul' site untouched.
- Src backup before edits: /home/user/iosbuild/proj_v47b32_src_backup. Old stage2–stage29 deleted (disk).
- Admin 1.6 TEST b7: admin/App/Beta48Admin.swift (Net48 with query support, ChatsListView/ChatThreadView, PagesAdminView with PHPicker
  (PhotosUI SwiftUI PhotosPicker not resolvable here) + client resize ≤1280 px/≤450 KB JPEG, ActivityAdminView, Beta48Tiles on Home);
  package16beta.py works in admin/stage16 (stage = live 1.5 untouched). ipa 548,947 B sha256 07147eb5ee391bab1090ba8f9214c814c7a48baa64d0a5f47c5758b93fb7a13c
  → https://tafaul-beta.sites.tab.bot/tafaul-admin-beta.ipa. Admin src backup /home/user/iosbuild/admin_v15b6_src_backup.
- Backend (tafaul-api, backup iosbuild/backend_backups/site_pre48beta_*): tables chat_threads, chat_msgs, page_posts, page_images (base64 in D1,
  ≤700 KB), act_day (day Riyadh × install: opens, pings, is_new, secs, sessions; pruned >90 d), act_hour. Public: GET /v1/chat, POST /v1/chat/send,
  GET /v1/pages, GET /v1/pages/img/<id>, POST /v1/session; /v1/ping logs every hit (throttled ones too) via logOpen (try/catch, answer unchanged);
  /v1/config adds public_activity ONLY when setting show_activity=true. Admin: /chats, /chats/get?device_id, /chats/reply, /chats/delete(_message),
  /pages, /pages/profile, /pages/upload, /pages/save, /pages/delete, /pages/cleanup_images, /activity, /activity/visibility, /activity/delete_install.
  Web panel: admin/beta48.js + 3 sections (النشاط / المحادثات / صفحات), sw cache v8. Old endpoints diffed before/after: identical (only countries.updated_at = now).


## v4.8 TEST build 34 (Oct 27, 2026 ~2:13–2:45 PM Riyadh, worker a00a3197) — beta site only, NOT live
- His asks (2:13–2:17 PM): likes; share the WHOLE post as one picture with likes + download line; users can post in «صفحات» (Google sign-in +
  name/photo profile); owner reviews/deletes/blocks/verifies/messages users; comments; «صفحات» instead of «الإقلاع».
- Backend (tafaul-api; backups iosbuild/backend_backups/site_pre48likes_*): tables page_likes, page_users (sub, uid public id, name, photo,
  verified, blocked, device_id = chat device for owner DMs), page_post_author (post_id→sub; absent = official post), page_user_uploads,
  page_reports (post_id, comment_id 0=post), page_comments (sub NULL = official). Full API: /home/user/iosbuild/API_v48beta.md.
  GET /v1/pages WITHOUT v=2 returns only official posts (old b33 never shows user posts as official). Old endpoints diffed: identical.
  Admin /ugc/test_session + /ugc/test_cleanup mint/remove a session ONLY for subs "test-…" (curl testing; no real account).
- App: Beta48.swift «صفحات» section rewritten (PageAuthor, PagePost with custom Decodable for the b33 cache, Net49 JSON helper + JPEG
  compressor, PagesStore likes/report/hide/me/upload/saveProfile/createPost/deleteMine/share, PostShareCard (360pt ×3 = 1080 px, white card +
  blue «حمّل تطبيق تفاؤل — مجاني» strip with app icon; text item = iPhone t.me/tafaulapp/25 + Android t.me/tafaulapp/24), AuthorAvatar,
  PagesView with «+ نشر» + profile button, PostCard with heart/comments/share/copy + «…» menu). New Beta48c.swift: PhotoPicker49 (PHPicker →
  PhotosUI now linked), SignInPromptView (Account.signIn), ProfileEditView (photo ≤512px ≤150 KB), ComposeView (≤4 photos ≤1280px ≤450 KB),
  CommentsModel/CommentsView. Account.swift: `bearer` accessor. TafaulApp.swift: tab tag 10 = PagesView «صفحات» (was QuitListView;
  الإقلاع remains a Home tile). Profile save sets beta48.chat.has so owner DMs show in «تواصل معنا».
- Build: build.sh app compiled first try; package48b34.py (stage33 → stage34, 4.8/34). Payload vs b33: only app binary, plists, signatures.
  Quran 7f30c647… ✓, widget U _NSExtensionMain ✓. New import PHPickerViewController (PhotosUI, iOS 14+).
- ipa 4,269,927 B sha256 12035348b03968efd6aa519b24ae63b0097cfaad80d7dd2146dae6af96164df0 → https://tafaul-beta.sites.tab.bot/tafaul-beta.ipa
  (publish answered ENOENT as usual; new bytes served ~15 s later, hash-verified). Src backup: iosbuild/proj_v48b33_src_backup_{App,Shared}.
- Untested on a device: share-card rendering (ImageRenderer), Google sign-in inside the sheet, PHPicker, comments sheet layout.

## admin 1.6 TEST b8 (helper) — Oct 27, 2026 ~2:22–2:40 PM Riyadh (helper task 436eb962 of worker a00a3197)
- Web panel (tafaul-api/admin): NEW admin/review48.js (loaded after beta48.js) + section s-review «مراجعة» (nav button 🛡️ with open-reports badge #revBadge)
  with 4 tabs: منشورات المستخدمين (author avatar/name/blue badge, ✕ per image → /ugc/remove_image, likes/comments/reports, حذف المنشور / تعليقات / مراسلة الكاتب),
  الحسابات (/ugc/users; توثيق/إلغاء، تغيير/مسح الاسم، حذف الصورة، حظر/إلغاء، مراسلة خاصة (/ugc/message, prompt), فتح المحادثة (thread_device_id → chats), حذف الحساب),
  البلاغات (/ugc/reports; حذف post/comment then resolve، تجاهل، حظر الكاتب، عرض التعليقات), كل التعليقات (/ugc/comments, delete).
  «صفحات» official post cards: «💬 N تعليق» opens an inline comments box (list, delete, comment as «تفاؤل» via /ugc/comment). The box is generic (.cbox, data-pcom).
  beta48.js: only the likes line changed (adds the comments button). app.css: appended «مراجعة» block. sw.js cache tafaul-admin-v10 (+review48.js in SHELL).
  Web backup before edits: /home/user/iosbuild/backend_backups/admin_web_pre_review48/. Tested headless with Playwright (local files routed over the live API):
  every button exercised against a test user (test_session sub test-h436a), all test data deleted after (delete_user, chats/delete, test_cleanup).
  Published twice (11:28Z, 11:35Z — the second carries the parent's one-post-per-24h _worker.js); old endpoints diffed before/after: identical except server_time/now.
- Admin app 1.6 (8): NEW App/Review48Admin.swift — models (Author48/UPost48/User48/Cmt48/Rep48), Avatar48, AuthorName48 (VBadge), CommentsSheet48
  (list/delete/comment as تفاؤل), ComposeSheet48 (private message, rename), ReviewView48 (segmented: المنشورات/الحسابات/البلاغات/التعليقات, generic Confirm48 dialog),
  ReviewTile48 (home row with open-reports badge), ActivityHomeCard48 (home card «نشاط التطبيق» under the blue hero, same layout, green gradient;
  big number = usage hours today, falls back to opens + «الساعات من نسخة ٤.٨»; sparkline last 14 days minutes/opens; chips فتحات/جدد/متوسط; التفاصيل → ActivityAdminView).
  Beta48Admin.swift: Post48 gets likes/comments, PagesAdminView shows ❤️/💬 per post (+total likes in header) and opens CommentsSheet48; Beta48Model.openReports;
  Beta48Tiles adds ReviewTile48; Net48.err adds no_device/image_not_in_post. App.swift: ActivityHomeCard48() after heroCard(s).
  Backup: admin/App_v16b7_backup. Build: admin/build.sh (log build16b8.log; first-try note: @Published can't wrap a multi-var declaration).
  package16b8.py (= package16beta.py with CFBundleVersion 8, 1.6 short). 25 new imports vs b7: all in keep/ios16.1 tbds except ToolbarItemPlacement.topBarLeading
  (iOS 17+, fine: admin MinimumOSVersion is 18.0); one new SwiftUICore bind (VerticalAlignment.firstTextBaseline) — OK on iOS 18+.
  ipa admin/stage16/tafaul-admin-beta.ipa 635,469 B sha256 d6be3144f6c6a41ba9568040f2f26e92e9abc3d7233d8576c614bec23b74e880 → copied to site_beta (parent publishes).
- Backend notes (not changed): delete_user does not delete open reports on that user's comments under OTHER users' posts (orphan reports would show with
  empty text / target {official:true}); a report on an OFFICIAL comment under a user post shows the post's author as target (COALESCE(c.sub, a.sub)).

## v4.8 TEST build 35 (Oct 27 ~2:45 PM) — replaces b34, which السالمي could not install
- b34's binary was the only one to gain new load commands: PhotosUI + /usr/lib/swift/libswiftPhotosUI.dylib (legacy Swift overlay pulled in by
  PHPickerViewController at deployment target 16; the SDK tbd maps it via $ld$previous for 12.2–17.0). Admin 1.6 (target 18) links PhotosUI only.
  b35: PhotoPicker49 = UIImagePickerController (UIKit), one photo per pick → dylib list identical to b33. Cause not proven on device.
- Also in b35: one post per user per rolling 24 h (server table page_post_log, deleted posts still count; 429 too_many_posts + retry_after +
  next_post_at + Arabic message; GET /v1/pages/me → next_post_at; app shows the wait text, Net49 prefers server `message`).
- package48b35.py (stage34 → stage35; stage34 deleted after). ipa 4,268,600 B sha256 d73444b606ecf01dcf2297e101132f0fe191bc00f62fc96a63cb217b9bab1aae.
- Backend fixes (helper findings): delete_user also removes reports on the user's comments; report target for official comments; read-only
  GET /admin/api/activity/diag?since=ms (installs seen vs activity log). Activity verified: since 13:41 Riyadh only 1 install (android 4.2) pinged —
  the log matches the installs table (synthetic ping test, cleaned).
- Published together with admin 1.6 b8 (helper 436eb962, sha d6be3144…).
- RULE for future iOS builds: before shipping, diff `llvm-objdump --macho --private-headers | grep "name /"` against the last build that installed;
  any new dylib (esp. /usr/lib/swift/libswift*.dylib overlays) needs a reason.

## admin 1.6 TEST b9 (helper) — Oct 27, 2026 ~3:10–3:40 PM Riyadh (helper task df79538f of worker 58e71cbd)
- Backend as LIVE deviates from API_v48b36_contract.md (see API_V48b36.md): admin uses /ugc/terms {terms,terms_en|reset} + /ugc/tiers {tiers:[{tier,days,posts,likes,comments,no_reports}]|reset}
  (no /ugc/settings; names/colours fixed server-side: 1 #22A559 · 2 #8B5CF6 · 3 #F97316 · 4 #D4AF37), verify_requests rows carry meets{} + suggested_tier and
  stats {account_age_days,posts,likes,comments,reports,removed}; /v1/pages/tiers does not exist (tiers ride GET /v1/pages/terms). Panel + app read BOTH shapes.
- Web panel: NEW admin/verify36.js (after review48.js) + section s-verify (nav ✅ «التوثيق» with pending badge #verBadge), two segs:
  «طلبات التوثيق» (filter المعلّقة/الكل; avatar+name+current tier chip, note, date, stats, criteria table with met cells green and the suggested tier row shaded,
  optional message, buttons منح ١–٤ in tier colours + رفض → /ugc/verify_decide) and «إعدادات النشر والتوثيق» (terms textarea + EN textarea, save / restore default;
  tier table days/posts/likes/comments/no_reports, save / reset). whoHTML overridden → tier-coloured circle+check SVG everywhere (official = blue);
  userHTML wrapped → «الحسابات» tier select (none/1–4) via /ugc/user {uid,tier} + tier chip + «طلب توثيق معلّق». sw.js tafaul-admin-v11 (+verify36.js).
  Published once (12:22Z) after backend helper 9f589f7c finished; served files sha-identical to disk; old endpoints identical except now/real counters.
  Tested headless (local chrome-headless-shell + node CDP + a tiny local proxy to the live API): grant ٢ with message (message_sent), history view,
  tiers save/reset, terms save/reset (left at default), tier picker → ٣. Test user test-panel36-h1 fully deleted afterwards.
- Admin app 1.6 (9): NEW App/Verify36Admin.swift — Tier9 store (tiers + pending), TierBadge9 (same drawing as VBadge, tier colour), TierChip9, TierMenu9,
  VerifyRequestsView9, VerifySettingsView9, VerifyTiles9 (green «طلبات التوثيق» tile with badge + «إعدادات النشر والتوثيق» row; added in Beta48Tiles after ReviewTile48).
  Review48Admin.swift: Author48 gains tier/badgeHex; AuthorName48 draws VBadge only for official, TierBadge9 for tier>0; userCard توثيق toggle → TierMenu9.
  Backup admin/App_v16b8_backup. package16b9.py (CFBundleVersion 9, short 1.6) → stage16 (b8 stage replaced in place).
  Load commands: same 33 dylibs, same weak/strong kinds as b8 (only order differs). 16 new imports (Menu, _ValueActionModifier/onChange, String helpers, memcmp):
  all present in keep/ios16.1 tbds; 4 bind to SwiftUICore (fine, admin MinimumOSVersion 18.0). Entitlements + file list identical to b8.
  ipa 702,678 B sha256 58d8a4534e93ab41569b77a574f6427b7024de1022b77ac7dc5dbeb6479baf6b → copied to site_beta/tafaul-admin-beta.ipa (parent publishes). iOS screens not run on a device/simulator.


## v4.8 TEST build 36 + admin 1.6 TEST b9 (Oct 27, 2026 ~3:00–4:00 PM Riyadh, worker 58e71cbd; helpers 9f589f7c backend, df79538f panel/admin b9)
- His asks (3:00 PM): «شروط نشر المحتوى» under the official header card; «ترجمة» beside comments when the post's language ≠ app language;
  «طلب التوثيق» beside «نشر»; 4 coloured verification tiers decided by him. Steer 3:01 PM: remove the «صفحات» Home tile, keep it only in the tab bar.
- Backend (live, additive; contract actually implemented = /home/user/iosbuild/API_V48b36.md, NOT the earlier draft API_v48b36_contract.md):
  tiers + terms ride GET /v1/pages/terms; GET /v1/pages/translate?post_id|comment_id&lang (gtx, cached in D1); GET /v1/pages/me/verify (stats);
  POST /v1/pages/me/accept_terms; POST /v1/pages/me/verify_request; /me/post → 403 terms_required until accepted. Tier colours: 1 #22A559, 2 #8B5CF6,
  3 #F97316, 4 #D4AF37; official blue only. Old verified users migrated to tier 1.
- App: new App/Beta48d.swift (Tiers36, CircleCheckBadge/AuthorBadge, TermsRow/TermsView (accept once), VerifyView (status, my numbers, tier list,
  note, send), TranslationBox/TranslateButton/TranslationText, PagesStore extension). Beta48.swift: PageAuthor.tier, PagePost.lang, PagesSheet
  .terms/.acceptTerms/.verify, toolbar group «نشر» + «طلب التوثيق», flow sign-in → profile → terms (once) → composer; PostCard tier badge + «ترجمة»;
  share card badge colour. Beta48c.swift: tier badges in composer/comments, «ترجمة» under foreign-language comments. HomeLayout: 'pages' filtered out
  of Home. TafaulApp: «صفحات» tab `.badge(newCount)` (new-post count moved from the removed tile).
- English strings for the b36 screens only: i18n/delta_en_b36.json (merged into en.lproj by package48b36.py). Other beta strings still Arabic keys.
- Install safety: `llvm-objdump --macho --dylibs-used` b36 vs b35 = IDENTICAL (42 entries, same weak flags). New imports (5): View.badge(Int) (+ opaque
  descriptor), Color.==, String.removeSubrange, KeyedEncodingContainer.encodeIfPresent(Int?) — all exported by keep/ios16.1 tbds, bound to SwiftUI /
  libswiftCore (none to SwiftUICore).
- ipa (stage36): 4,313,429 B sha256 2566adaaba6588ebd41b91000cbaf90e6020695e8f128bc213264f58622f9f35. Quran 7f30c647… unchanged; resource diff vs b35 =
  Info.plists + binaries + en.lproj strings only. Source backup of b35: /home/user/iosbuild/proj_v48b35_src_backup_App.
- Landing page site_beta/index.html: all non-ASCII written as HTML numeric entities (served Content-Type has no charset → mojibake in some viewers).


## admin 1.6 official candidate b10 (Oct 27, 2026 ~5:35–5:55 PM Riyadh, worker f32dd5b5 of ebf178d7) — beta site file only, NOT published by this worker
- YouTube video on OFFICIAL posts (owner's rule 5:26 PM: only the official account posts video). Beta48Admin.swift: composer field «رابط فيديو يوتيوب (اختياري)»
  (youtu.be / watch?v= / shorts / embed / live / bare 11-char id; m./www./music. hosts) with live thumbnail preview (i.ytimg.com hqdefault) + ✕ clear;
  invalid link → inline red hint and save blocked («رابط يوتيوب غير صحيح»). Save body: "video" = 11-char id; on edit with empty field "video": "" (removes);
  new post without video omits the key. Post list: VideoCard10 thumbnail + red ▶ + «YouTube» chip, tap → UIApplication.shared.open(watch URL). Edit prefills
  https://youtu.be/<id>. Decodes video {youtube_id,url,...} | string | missing/null (older backend OK). Text-only/images-only posts unchanged; video-only posts allowed.
- Backend contract = backend worker ca9d0575's _worker.js (page_posts.video; parseYouTube; postOut video {provider,youtube_id,url,embed_url,player_url,thumbnail}).
- Backup: admin/App_v16b9_backup (src), admin/b9_backup/tafaul-admin-beta-1.6b9.ipa (sha 58d8a453…). Build log build16b10.log; package16b10.py (CFBundleVersion 10, short 1.6).
- Checks vs b9: same 32 dylibs, same entitlements (application-identifier only), same file list, MinimumOSVersion 18.0 / LC_BUILD_VERSION minos 18.0,
  21 new imports (Foundation URLComponents/URLQueryItem/bridging, libswiftCore bridging protocols) — all in keep/ios16.1 tbds; no new SwiftUI/SwiftUICore binds.
  YT10.id parser compiled + run on Linux against 10 cases (all as expected). unzip -t clean; ldid CDHash 9767402a…
- ipa admin/stage16/tafaul-admin-beta.ipa 710,988 B sha256 37fd2ee514008d90fd86fabfca1b32654a3434d0622e5a635a0017634b50def4 → copied to site_beta/tafaul-admin-beta.ipa.
  Not run on a device/simulator; video save/display depends on the backend video change being live.


## v4.8 OFFICIAL candidate build 37 (Oct 27, 2026 ~5:30–6:15 PM Riyadh, worker ebf178d7; helpers ca9d0575 backend video, 166c8af4 strings, f32dd5b5 admin b10, 448025a6 Android) — beta site only until he confirms
- His asks (5:26 PM): make 4.8 official; ONLY the official «تفاؤل» account may post video.
- Video approach (free): one YouTube link/ID per OFFICIAL post (backend page_posts.video, API_V48video.md). Nothing hosted; users never get a video control;
  POST /v1/pages/me/post with any video key → 403 video_official_only. Web panel «🎬 فيديو يوتيوب» field; admin 1.6 b10 field + thumbnail.
- App: Beta48.swift PagePost.Video (decoded only when author == nil; parse accepts video.youtube_id, builds watch/thumbnail URLs itself), OfficialVideo48
  (16:9 thumbnail + ▶ + «شاهد على يوتيوب»; tap = UIApplication.shared.open → YouTube app/Safari; no new framework), share text adds «فيديو من تفاؤل: <url>».
  Video-only official posts are kept (text+images empty allowed when video present).
- Strings: i18n/delta_<code>_v48.json (129 keys ×10, +6 |one in en/es/fr/pt) merged by package48b37.py into <code>.lproj/Localizable.strings.
  Swift wraps added: TierInfo.label → L(name) for non-Arabic; L(tiers.note); Net49.message: Arabic keeps the server's own message, other languages use the
  translated key (or L(server message)).
- Update notes are SERVER-side (latest_version.notes per language) → i18n/notes48_<code>.txt (11 languages), set by /home/user/iosbuild/flip48.py at flip time.
- Build: build37c.log; llvm-nm -u vs b36: NO new imports; dylib list identical to b36 (43). package48b37.py (stage36 → stage37). Payload diff vs b36:
  only the 2 binaries (widget = re-sign only), 2 Info.plists, signatures, 10 Localizable.strings. 4.8/37, MinimumOSVersion 16.0, Quran 7f30c647… ✓.
- ipa 4,360,363 B sha256 c24b76201f98d26917d5fd6586034d69da9ddd45356db8a012ab1819d2996e7f → https://tafaul-beta.sites.tab.bot/tafaul-beta.ipa (download-verified).
- FLIP (not run): python3 /home/user/iosbuild/flip48.py [--dry] — checks beta bytes == flip48_expected.json, backs up site371 / site42, copies to live,
  edits both index pages, publishes, verifies by download, then POST /admin/api/version 4.8 with notes48_*.txt. Telegram drafts: /home/user/iosbuild/telegram48_drafts.txt.


## v4.8.1 build 38 (Oct 27, 2026 ~11:24–11:45 PM Riyadh, worker 782f4545 of 2a2bb1fc) — beta site only, NOT live
- Why: 4.8 b37 live; on السالمي's iPhone ♥ on other users' «صفحات» posts "does nothing"; comments never reached the server.
- Evidence (GET /admin/api/ugc/attempts, read 20:27Z and 20:43Z): his iPhone (UA Tafaul/37 CFNetwork Darwin/27) sent 3× POST /v1/pages/like
  for post 17 (Mansour, IMAGE-ONLY user post) at 20:23:25–27Z, all 200; NO like request for posts 15/16 (other users' TEXT posts);
  GET /v1/pages/comments post 16 with a Bearer (signed in), no comment POST. Cause NOT proven. Suspects: selectable post Text
  (.textSelection) + header Menu in user text cards swallowing taps; for post 17 the requests succeeded yet he said «ما رضي».
  Suggested to backend: log the `like` boolean in page_attempts to tell like/unlike apart.
- Like (Beta48.swift): toggleLike(id, current:, onFail:) always sends (falls back to the card's own state if the post is not in
  `posts`), reverts only on non-200 and shows Net49.message via onAlert; heart/comments buttons .buttonStyle(.borderless),
  ≥48×44 pt, contentShape(Rectangle()), whole action row borderless; heart label .id(liked/likes) forces a redraw;
  .textSelection removed from post text and TranslationText («نسخ» button copies); header Menu .fixedSize + contentShape.
- Comments (Beta48c.swift): replies — PageComment.parentID; CommentsModel.tops/replies, «رد» under every comment (reply to a
  reply → parent_id = its top-level comment), «الرد على {0}» strip with cancel, placeholder «اكتب ردك…», replies indented 40 pt,
  delete removes the comment + its replies locally (server does too); «نسخ» in each comment's menu (text selection removed).
  Input states: canPost → input; blocked → note; loading → spinner; 401 → «انتهت الجلسة…» → sign-in; load failed → retry text;
  profile with name but no photo → «أضف صورة لملفك عشان تعلّق»; else «أنشئ ملفك (اسم وصورة) عشان تعلّق» → ProfileEditView
  (reloads /v1/pages/me after). PagesStore.meState 0/1/2/3/4.
- Nav config (new App/Nav481.swift; Remote.swift RemoteConfig.nav, cached on disk with /v1/config): nav.tabs (1–6 known ids,
  unknown dropped, empty → default), nav.hide_pages, nav.contact_title / contact_titles (lang → text, base-lang fallback).
  No nav → exactly the 4.8 bar (pages, adhkar, home, duas, settings; same labels/icons/tags 10/2/0/12/13). Extra tabs
  (mushaf 20, prayer 21, khatma 22, tasbeeh 23, qibla 24, contact 25, habits 26, favorites 27, notes 28) = ExtraTab481:
  the Home-tile screen in its own NavigationStack. Store: per-tab paths (`path` = current tab's), pathBinding(tag),
  go() nav-aware (tab if in bar, else push on الرئيسية or first stack tab; دعائي → sheet when not in bar; .pages blocked when
  hidden); RootView ForEach(barTabs) + fixTab (start tab = home if present else first). HomeView destinations →
  RouteDest481 (adds .adhkar push). «تواصل معنا» title (Home tile, customize list, ContactView) = Nav481.contactTitle.
  Tab labels reuse existing keys (المصحف, الصلاة, ختمتي, المسبحة, القبلة, عاداتي, المفضلة, ملاحظاتي).
- Strings: i18n/delta_<code>_v481.json (5 keys × 10 languages) merged by package481b38.py (stage37 → stage38).
- Build: build38a.log (first), build38b.log (final, with the .id redraw line). llvm-nm -u vs b37: 9 new symbols, all
  `from SwiftUI` (FocusState/.focused, Edge.Set.trailing) + 1 libswiftCore witness; SwiftUICore bindings 19 = 19; dylib list
  identical (42). Payload diff vs b37: 2 binaries (widget = re-sign only), 2 Info.plists, signatures, 10 Localizable.strings.
  Entitlements identical (ldid -e). 4.8.1/38, MinimumOSVersion 16.0, Quran quran-uthmani.txt 7f30c647… ✓, widget U _NSExtensionMain ✓.
- ipa 4,384,011 B sha256 b7bf63b3c6f0f39cfaacaf604ca25ed98298bb3d46cc27f5c2fd490cfae3c472 →
  https://tafaul-beta.sites.tab.bot/tafaul-beta.ipa (publish answered ENOENT as usual; download hash-verified). site_beta/index.html
  iOS card now says 4.8.1 (بناء 38). Live tafaul.ipa still b37 c24b7620…, latest_version 4.8 untouched.
- (21:10Z, parent 2a2bb1fc) CAUSE FOUND (server log + data, not device-verified): post 14's image 592×1280 (h/w 2.16 > 1.6 clamp) — scaledToFill overflow (~0.28·w) above its frame; .clipped() does not clip hit-testing and the images container carries .onTapGesture(count:2), later in z-order → it covered post 15's ♥/comment row. Server-side: post-14 image re-framed to 826×1280 (new id nYDAy7mXUqQJWtDX; original backed up backend_backups/img_oydOz-PRBRgeqZuL_post14_orig.jpg); panel auto re-frames tall images (reframe481.js). App: images container + remote image get .clipped().contentShape(Rectangle()) (build38c.log). REPUBLISHED ipa 4,384,504 B sha256 0537a8aef86189dff70f4abfdb6b55e62f74619bdb81e00b9a3f1913d0900a30 (download-verified); nm -u vs b37 same 9 SwiftUI symbols; Quran 7f30c647 ✓.
- Src backup before edits: /home/user/iosbuild/proj_v48b37_src_backup_App. Untested on a device.


## v4.9 build 39 BETA (Oct 30, 2026 ~11:20 PM Riyadh, worker 5b2d2cca) — tasbeeh redesign, beta site only
- New App/Tasbih50.swift; TasbeehView.swift view rewritten (Tasbeeh class untouched). Server media: tafaul-api /tasbih/manifest.json (static assets).
- AVFoundation player classes via dlopen + NSClassFromString + KVC/perform (AVQueuePlayer, playerItemWithURL:, playerLooperWithPlayer:templateItem:, layer key "player"/"videoGravity"/"readyForDisplay"):
  importing AVFoundation types directly added LC_LOAD_DYLIB AVFoundation.framework; `CALayer.self` added QuartzCore. Use `super.layerClass` as fallback. AVAudioPlayer comes from AVFAudio (already linked).
- No CryptoKit (FNV-1a for cache names). Resources tsb_fallback.mp4/_poster.jpg, tsb_amb.m4a, tsb_tap.wav, tsb_complete.wav copied by package49b39.py.
- Checks: dylibs-used identical to b38 (43 lines), SwiftUICore binds 19, ldid -e identical, Quran 7f30c647 ✓, widget U _NSExtensionMain ✓. ipa 5,226,984 B sha 9b429ee0….


## v4.9.3 build 42 BETA 4 (Oct 31, 2026, worker da2564bd)
- Sources: App/Tasbih53.swift (scenes offline/picker/data saver/goal/streak/share), Shared/Cities53.swift (server city list + merge + search + nearest), edits in Tasbih50/51, TasbeehView, PrayerStore (GPS nearest city), PrayerView/Location46 (search, «تحديد موقعي تلقائياً»), TafaulApp (foreground hooks), Shared/Fonts.swift (City.builtIn + ar/en fields + Yemen).
- Build: `bash build.sh app` then `python3 package493b42.py` (stage41→stage42; copies tsb_moon* from android t42 res/raw; merges ../i18n/delta_v53_all.json into <lp>/Localizable.strings).
- Checks: llvm-objdump is /home/user/iosbuild/swift64/usr/bin/llvm-objdump. dylibs-used identical to b41; SwiftUICore binds 16 same; CGContext.addArc (Swift overlay) pulled in libswiftCoreGraphics.dylib — replaced by UIBezierPath, avoid CG Swift-overlay methods.
- ipa 7,089,790 B sha256 439062939f1a846a356b4bbc292ec4fcbdfc4abab1bd07d4f835e1cd377e3763.

## v5.4 (Dec 3, 2026) — زخرفة تفاؤل + قائمة الآية
- New App/TafaulOrnament.swift: `TafaulSurahBanner` (surah-name banner: pointed cartouche, two «شمس تفاؤل» medallions = khatam star holding the app-icon sun, lattice band),
  `TafaulBadge` (ayah-number badge image, cached per number/size/colour), `AyahMenuSheet` (bottom sheet when an ayah is tapped: two tafsir options,
  colour marks, personal note, story/copy/«وقفت هنا»/hifz, reciter bar), `AyahColorMarks` ("mushaf.colormarks") and `AyahNotes` ("mushaf.ayahnotes") — both on-device only, not in SyncKeys.
- Mushaf.swift: the ayah-end sign is now the inline badge (`Text(Image)`) instead of the font's U+06DD ornament; the ayah text is untouched. Each ayah run carries a
  `tafaul-ayah://<global index>` link caught by `OpenURLAction` → opens the menu. Tapping an ayah no longer toggles the bars (0.45 s guard).
- MushafStop41.swift: the «وقفت هنا» ribbon is sized from the font size (`em`) because its anchor is now the badge image run.
- Tafsir53.swift: `AyahTafsirSheet(startAyah:kind:)` can open on a chosen tafsir.
- NOT compiled here (no Swift toolchain in the editing session). Check on a device: tap on an ayah, long-press on an ayah (iOS may show its link menu
  over the old context menu — every action is also in the new sheet), page fitting on pages with 3 surah headers (page 604), badge baseline at large/small sizes.

## v5.4 — الستوري القرآني المتحرك 🎬 (StoryVideo54.swift) — NOT compiled in the authoring environment
- 5th story option (`StoryTheme.video`): reuses the Tasbih scene engine untouched (TsbMedia/TsbScenes/TsbVideo). Scenes come from the server manifest and download only when tapped.
- Recitation: one ayah file via `Recite.url` (never the whole surah), cached in the Mushaf folder; «حذف التلاوات المحمّلة للستوري» removes them.
- Sounds: scene sound or generated wind/waves/rain textures (WAV in Caches), ducked under the recitation.
- Export: AVMutableComposition + AVVideoCompositionCoreAnimationTool + AVAssetExportSession (mp4). Uses AVFoundation (already linked by Celebration.swift).
- Footer of all story cards = Telegram download line. «حمّل تطبيق تفاؤل» promo sheet uses AppInfo.channelURL / Remote latest downloadURL / AppInfo.shareURL only.
- TafaulBadge now draws digits with UIKit only (no CGContext/CoreText calls).
- BEFORE SHIPPING: compile; diff `llvm-objdump` dylib list (no new Swift-overlay dylibs); on device test: scene download, recitation download, preview sound, export/save/share (WhatsApp, Telegram), tafsir tail, and that the exported audio is in sync.
- Needs scenes in the manifest for sea/sky/storm/rain/sunrise/trees/birds/mountains categories — check the server list.

## v6.3 — parity with Android
- `ios/recite/` (794 offline AAC ayahs of Alafasy, converted from the Android Opus files; declared as a folder resource so `Bundle.url(subdirectory: "recite")` works).
- `Resources/asma_names.json`, `Resources/hadith_daily.json` (same files as Android's `assets/asma/names.json`, `assets/hadith/daily.json`).
- `App/Adhan63.swift`: six free-licence adhan recordings, voice/Fajr-voice/per-prayer settings (Prayer settings → «الأذان»); notification sound = first 29 s (iOS 30 s limit), full recording in-app.

- b88 rerun: iOS queue retry (no app change).

<!-- b94 rerun after macOS runner queue -->
