# تطبيق تفاؤل — Tafaul App

الكود المصدري الكامل والنظيف لتطبيق **تفاؤل** (Android + iOS + تطبيق لوحة التحكم + الباك إند ولوحة التحكم الويب).

Complete, clean source code for **Tafaul (تفاؤل)** — an Islamic daily companion app (Quran, Adhkar, Prayer Times, Tasbeeh, Asma Allah Al-Husna, Daily Wird, Hifz, Kids, and more) across Android, iOS, Admin App, and Cloudflare Worker Backend.

---

## هيكل المستودع | Repository Structure

| المجلد / Folder | الوصف / Description | الإصدار / Version |
|---|---|---|
| `android/` | تطبيق أندرويد (Kotlin + Jetpack Compose + Glance Widgets + WorkManager) | **v5.1.2 (versionCode 67)** |
| `android/patches/` | باتش `vc67_icons_default.diff` لدعم الأيقونات الافتراضية الاختيارية للتحديث القادم | Pending patch for vc67+ |
| `ios/` | تطبيق آيفون (SwiftUI + WidgetKit + أدوات البناء والتغليف) | **v5.1.2 (build 53)** |
| `admin-app/` | تطبيق لوحة التحكم لـ iOS (WKWebView غلاف للوحة تفاؤل 5.1، نسخة Objective-C ونسخة Swift UIScene) | **v1.0 (build 2)** |
| `backend/` | خادم Cloudflare Worker + قاعدة D1 + لوحة التحكم الويب PWA (`admin/`) + الأصول الثابتة (المسبحة، أسماء الله، الحديث، المواقيت) | **tafaul-api v31** |

---

## الأمان والأسرار | Security & Secrets

تم فحص وتنظيف جميع الملفات قبل الرفع — **لا توجد أي مفاتيح توقيع أو كلمات مرور أو توكنات داخل المستودع**:
- **Android signing (`android/app/build.gradle.kts`):** يقرأ مسار وكلمة مرور الـ Keystore من متغيرات البيئة `TAFAUL_KS_FILE` و `TAFAUL_KS_PASS`.
- **Backend admin login (`backend/_worker.js`):** تم استبدال `PW_SALT` و `PW_HASH` بقيم افتراضية (`CHANGE_ME_*`) مع دعم القراءة من متغيرات بيئة Cloudflare Worker (`env.ADMIN_PW_SALT` و `env.ADMIN_PW_HASH`).
- **Google OAuth (`backend/_worker.js`):** تم استبدال معرفات `GOOGLE_AUDS` بقيم افتراضية (وتسجيل الدخول مغلق افتراضيًا عبر `NO_USER_DATA = true`).
- **الملفات المستبعدة:** جميع مخرجات البناء (`build/`, `.gradle/`, `stage*/`, `*.apk`, `*.ipa`, `*.keystore`, `*.log`, `local.properties`). لم يتم استبعاد أي ملف وسائط بحجم أكبر من 5 MB لأن جميع الملفات ضمن الحد المسموح.

---

## تعليمات البناء | Build Instructions

### 1. Android (`android/`)
يتطلب JDK 17 و Android SDK 35:
```bash
cd android
export TAFAUL_KS_FILE=/path/to/tafaul-android.keystore
export TAFAUL_KS_PASS="your_keystore_password"
./gradlew assembleRelease
```
لتشغيل اختبارات الوحدة (Debug):
```bash
./gradlew testDebugUnitTest
```

### 2. iOS (`ios/`)
يحتوي المجلد على كود SwiftUI الكامل (`App/`, `Shared/`, `Widget/`, `Decor/`, `Resources/`, `Fonts/`) وملف `project.yml` (لإنشاء مشروع Xcode عبر [XcodeGen](https://github.com/yonaskolb/XcodeGen)) بالإضافة إلى `BUILD.md` و `build.sh` و `package512b53.py`:
```bash
cd ios
xcodegen generate   # On macOS with Xcode & XcodeGen
```
> ملاحظة: ملفات الصوت للقرآن/الأذان الكبيرة في حزمة iOS تُدمج عند التغليف كما هو موضح في `ios/BUILD.md` و `ios/package512b53.py`.

### 3. Admin App (`admin-app/`)
تطبيق iOS خفيف (WKWebView) يفتح لوحة تحكم تفاؤل (`/admin/`) مع دعم `UIScene` في `swift/Panel.swift` ونسخة Objective-C في `src/main.m`. راجع `admin-app/BUILD.md`.

### 4. Backend (`backend/`)
يعمل على **Cloudflare Workers + D1** (`tab-site.json` يحدد نقطة الدخول `_worker.js` وربط قاعدة البيانات `DB` وربط الأصول الثابتة `ASSETS`).
قبل النشر، اضبط أسرار لوحة التحكم في بيئة العامل:
- `ADMIN_PW_SALT`: قيمة Base64 للـ salt
- `ADMIN_PW_HASH`: ناتج PBKDF2-SHA256 (100,000 iteration) بصيغة Base64

---

*Built & maintained for السالمي — Private Repository.*
