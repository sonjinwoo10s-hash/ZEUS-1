<div align="center">

[English](#english) • [العربية](#arabic)

<br/>

<img src="assets/logo.png" alt="ZEUS Logo" width="160" />

# ZEUS

**Sovereign Olympian-Themed Multi-Provider Debrid Manager for Native Android**

[![Android CI](https://img.shields.io/github/actions/workflow/status/USER/zeus/ci.yml?branch=main&label=CI&style=for-the-badge)](https://github.com/USER/zeus/actions/workflows/ci.yml)
[![Latest Release](https://img.shields.io/github/v/release/USER/zeus?style=for-the-badge&color=D4AF37)](https://github.com/USER/zeus/releases/latest)
[![CodeQL](https://img.shields.io/github/actions/workflow/status/USER/zeus/codeql.yml?label=CodeQL&style=for-the-badge)](https://github.com/USER/zeus/actions/workflows/codeql.yml)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![License](https://img.shields.io/badge/License-Apache_2.0-6FE3FF?style=for-the-badge)](LICENSE)

</div>

---

<a name="english"></a>

## 1. Overview & Vision

**ZEUS** unifies **TorBox**, **Real-Debrid**, **AllDebrid**, **Premiumize**, **Debrid-Link**, and **Offcloud** inside a single, hardware-accelerated native Android application built with Kotlin, Jetpack Compose, Material 3, Room, Proto DataStore, WorkManager, Paging 3, and Media3 ExoPlayer. Designed around a fixed Olympian dark palette (`Obsidian #0A0E1A`, `Gold #D4AF37`, `Lightning Cyan #6FE3FF`), ZEUS pairs a max-speed parallel chunked download engine with automated Series/TMDB tracking, safe watchlist-scoped RSS automation, and a gesture-controlled built-in cinema player.

## 2. Key Features

- **6-Provider Unified Debrid Vault**: Real HTTP/2 clients for TorBox, Real-Debrid, AllDebrid, Premiumize, Debrid-Link, and Offcloud plus a zero-network Olympian Sandbox mode.
- **Max-Speed Parallel Chunked Download Engine**: 1–8 concurrent HTTP `Range` chunks merged directly on the fly with adaptive concurrency tuning, startup HTTP/2 + DNS warmup, network auto-pause/resume, and SHA-256 verification.
- **Series Management & TMDB Hub (`:feature:series`)**: Automatic `EpisodeParser`, TMDB TV/Season/Episode metadata with 30-day offline Room cache, Continue Watching hero row, 7-day dismissal, airing calendar, and watchlist notifications.
- **Safe RSS Auto-Download Automation**: Watchlist-only guard prevents accidental downloads; supports per-series allowed days, blocked release groups, and preferred quality filters.
- **Built-in Media3 Gesture Cinema**: ExoPlayer + `MediaSession` with brightness/volume vertical swipes, double-tap seek, subtitle sync slider (`-500ms` to `+500ms`), subtitle typography customization, per-series speed/audio memory, sleep timer with 30s audio fade, and Next Episode 10s countdown.
- **Live Transfers Telemetry**: Per-file 1s speed + 10s moving average, global active speed footer, 60-second Canvas sparkline chart throttled to 10Hz, and local-only Diagnostics log (last 100 transfers).
- **Hardware-Backed Security**: Android Keystore AES-256-GCM encryption for API keys/tokens and `SecretLogRedactor` OkHttp log scrubbing.
- **Full English & Arabic RTL Support**: Paired `Cinzel` display typography and `Amiri` Arabic serif headings with full RTL layout mirroring.

## 3. Screenshots

<div align="center">

| Home & Continue Watching | Live Transfers & Sparkline |
| :---: | :---: |
| <img src="assets/screenshots/home.png" alt="ZEUS Home" width="260" /> | <img src="assets/screenshots/transfers.png" alt="ZEUS Transfers" width="260" /> |

| Library & Series Hub | Media3 Gesture Player |
| :---: | :---: |
| <img src="assets/screenshots/library.png" alt="ZEUS Library" width="260" /> | <img src="assets/screenshots/player.png" alt="ZEUS Player" width="260" /> |

</div>

## 4. Supported Debrid Providers

| Provider | Auth Method | Magnet / Link Unlock | Cache Check | Account Quota |
| --- | --- | --- | --- | --- |
| **TorBox** | Bearer API Key | Yes | Instant | Plan + Storage |
| **Real-Debrid** | Bearer Token | Yes | Instant | Premium Expiry + Points |
| **AllDebrid** | Agent + API Key | Yes | Instant | Premium Expiry |
| **Premiumize** | Customer ID / Key | Yes | Instant | Fair-Use Points + Cloud |
| **Debrid-Link** | OAuth2 / API Key | Yes | Instant | Premium + Seedbox |
| **Offcloud** | API Key | Yes | Instant | Cloud & Bandwidth |
| **ZEUS Sandbox** | Offline Mock | Simulated | Simulated | Local Test Vault |

## 5. Multi-Module Architecture

```text
zeus/
├── app/                 # Hilt root, App Startup, adaptive NavigationBar/Rail, SplashScreen, Share intent
├── core/domain/         # @Immutable domain models, DebridProvider & Series/RSS/Transfer contracts
├── core/network/        # OkHttp HTTP/2 pool, KeystoreSecretVault, SecretLogRedactor, TMDB & RSS parsers
├── core/data/           # Room v2 (14 tables + MIGRATION_1_2), Proto DataStore, ParallelChunkDownloader, Workers
├── core/ui/             # Olympus theme, bundled Cinzel/Inter/Manrope/Amiri fonts, Canvas sparkline & motifs
├── feature/home/        # Hero Continue Watching, New Episodes Today badge, magnet paste, provider quota
├── feature/accounts/    # Multi-account switcher & encrypted credential forms
├── feature/transfers/   # Paging 3 transfers, 10Hz speed footer, 60s sparkline, RSS Auto badge
├── feature/library/     # Search, filter, duplicate scanner, torrent browser, EpisodeParser auto-grouping
├── feature/series/      # Series Grid, Seasons/Episodes detail, TMDB Fix Match, RSS Rules, Calendar
├── feature/player/      # Media3 ExoPlayer, MediaSession, subtitle sync/styling, sleep timer, Next Ep
├── feature/settings/    # Speed tuning, TMDB key, RSS feeds, Export/Import JSON, Local Diagnostics
└── benchmark/           # Macrobenchmark startup/frame timing & BaselineProfileGenerator
```

## 6. Max-Speed Download Engine

- **Parallel Chunked Downloads (`ParallelChunkDownloader`)**: Probes `HEAD` / `Range: bytes=0-0`, splits files into `1–8` chunks (default `4`), writes directly to target byte offsets via `RandomAccessFile` (zero temporary duplicate files), and verifies `Content-Length` + SHA-256 checksum on completion.
- **Adaptive Concurrency Controller (`AdaptiveConcurrencyController`)**: Samples throughput every `2s` against a `10s` moving average—drops `-1` connection (min `2`) if throughput falls `>30%` for `10s`, or scales `+1` (max `8`) when stable at `>=80%` link capacity.
- **Connection Warmup & Socket Cap**: Prefetches DNS and opens keep-alive HTTP/2 connections to top Debrid hosts (`ZeusOkHttpConfig`) on startup and network switches. Enforces hard socket cap `maxFiles * connectionsPerFile <= 40`.
- **Network & Battery Awareness (`NetworkConnectionMonitor`)**: Uses `WorkManager` `Wi-Fi-only` + `BatteryNotLow` constraints, checks Android Data Saver (`RESTRICT_BACKGROUND_STATUS_ENABLED`), auto-pauses running jobs on network drop, and auto-resumes from Room-persisted byte offsets when connectivity returns.

## 7. Series Management & RSS Automation

- **`EpisodeParser`**: Parses `S01E05`, `1x05`, `Season 1 Episode 5`, multi-episode (`S01E05E06`, `S01E05-E07`), fansub anime (`[Group] Show - 12 [1080p].mkv`), compact numbers (`105.720p`), release groups, Arabic/MULTI language tags, and video quality (`2160p`/`4K`, `1080p`, `720p`, `WEB-DL`, `BluRay`).
- **TMDB Integration (`TmdbSeriesClient`)**: Rate-limited to `<40 req / 10s` with `250ms` spacing between seasons and a **30-day Room cache** (`tmdb_cache`), plus manual **Fix Match** dialog.
- **Watch Progress & Continue Watching**: Throttled `5s` saves, ignores `<5%` accidental opens, auto-marks watched at `>=90%`, suggests Next Episode at `>=85%` with a `10s` countdown, and supports `X` 7-day dismissal on Home.
- **Watchlist-Only RSS Guard (`RssAutomationRepositoryImpl`)**: Periodic `RssAutomationWorker` only enqueues torrents matching shows explicitly added to the user's **Watchlist**, applying per-series day-of-week filters, blocked release groups, and quality rules (`AUTO` badge in Transfers).

## 8. Getting Started & Prerequisites

- **JDK**: Java 17 (Temurin or Corretto recommended)
- **Android SDK**: `compileSdk = 36`, `targetSdk = 35`, `minSdk = 26`
- **IDE**: Android Studio Ladybug / Meerkat+ (AGP `9.1.1`, Gradle `9.3.1`, Kotlin `2.4.21`)
- **Python 3 + Pillow** *(optional)*: Only required if regenerating launcher icons via `tools/generate_icons.py`

## 9. Installation & Local Build

```bash
# 1. Clone the repository
git clone https://github.com/USER/zeus.git
cd zeus

# 2. (Optional) Regenerate adaptive icons and branding assets
python3 tools/generate_icons.py

# 3. Run unit tests, ktlint, detekt, and debug APK build
./gradlew testDebugUnitTest ktlintCheck assembleDebug

# 4. Build signed release APK & Play Store AAB
./gradlew assembleRelease bundleRelease
```

## 10. Configuration & API Keys

- **Debrid Accounts**: Add directly inside **Accounts → Add Account** (stored AES-256-GCM encrypted in Android Keystore—never plain-text).
- **TMDB API Key**: Enter your personal TMDB v3 API key in **Settings → Series & Metadata → TMDB API Key** (stored in binary Proto DataStore). No API keys are ever hardcoded in the repository.
- **RSS Feeds**: Add comma/newline-separated RSS/Torznab feed URLs in **Settings → Series & Metadata → RSS Feeds**.

## 11. Testing & Quality Assurance

```bash
# Run all unit, EpisodeParser (45+ cases), Download Engine, and Room Migration tests
./gradlew testDebugUnitTest

# Run code formatting & static analysis checks
./gradlew ktlintCheck detekt

# Full project verification script
./tools/verify_build.sh
```

## 12. Performance Guarantees

- Compose **Strong Skipping** enabled with Kotlin 2.4 K2 compiler and `@Immutable` models.
- **Zero main-thread I/O**: Structured coroutines + Flow (`NO GlobalScope`), `StrictMode` enabled in Debug.
- **App Startup (`ZeusStartupInitializer`)** + **Baseline Profiles** (`:benchmark` + `androidx.profileinstaller`).
- **Room v2** indexed foreign keys, **Paging 3** for Library/Transfers, **Coil 3** memory + 50MB disk cache.
- **R8 Full Mode** (`android.enableR8.fullMode=true`) + resource shrinking enabled for release builds.

## 13. Security & Privacy Architecture

- **Zero Telemetry Collection**: Speed diagnostics (`download_telemetry`) stay strictly on-device (capped at 100 entries) and are never transmitted externally.
- **Keystore AES-256-GCM**: All provider secrets are encrypted hardware-side via `KeystoreSecretVault`.
- **Log Redaction**: `SecretLogRedactor` strips bearer tokens, cookies, and API query parameters from HTTP logs.
- **FileProvider Media Sharing**: External player handoff uses scoped `FileProvider` URIs—never `file://` exposure.

## 14. Versioning & Release Workflow

`gradle/libs.versions.toml` is the **Single Source of Truth**:

```toml
[versions]
appVersionCode = "1"
appVersionName = "1.0.0"
```

1. Bump `appVersionCode` and `appVersionName` (or run `./tools/bump_version.sh`).
2. Update `CHANGELOG.md`.
3. Commit and push to `main`—GitHub Actions runs CI, signs the APK/AAB, creates git tag `v{versionName}`, and publishes a GitHub Release automatically.

## 15. GitHub CI/CD & Signing Secrets

Add these secrets in **GitHub Repository → Settings → Secrets and variables → Actions** to enable automated signed releases:

| Secret Name | Value |
| --- | --- |
| `KEYSTORE_BASE64` | Single-line base64 of your upload keystore (`base64 -w0 zeus-release.jks`) |
| `KEYSTORE_PASSWORD` | Keystore password (`storePassword`) |
| `KEY_ALIAS` | Alias inside keystore (e.g. `zeus`) |
| `KEY_PASSWORD` | Key alias password (`keyPassword`) |

Workflows included in `.github/workflows/`:
- `ci.yml` — Unit tests, ktlint, detekt, and debug APK assembly
- `pr-check.yml` — Pull-request version bump & test verification
- `release.yml` — Signed Release APK/AAB build + tag + GitHub Release publication
- `codeql.yml` — Automated static security analysis

## 16. Roadmap

- [x] 6-provider unified Debrid architecture + AES-256-GCM Keystore vault
- [x] Parallel chunked download engine + adaptive concurrency + 60s sparkline telemetry
- [x] Series Management (`:feature:series`), TMDB cache, Continue Watching, Calendar, and Watchlist RSS
- [ ] Trakt.tv two-way scrobble & watched-state sync
- [ ] Android TV Leanback & D-pad navigation refinements

## 17. Contributing

1. Fork [`USER/zeus`](https://github.com/USER/zeus) and create a feature branch (`git checkout -b feat/amazing-feature`).
2. Ensure `./gradlew testDebugUnitTest ktlintCheck` passes cleanly.
3. Bump `appVersionCode` / `appVersionName` when targeting a release PR and open a Pull Request.

## 18. License

Distributed under the **Apache License 2.0**. See [`LICENSE`](LICENSE) for complete terms.

---

<a name="arabic"></a>

<div dir="rtl">

## 1. نظرة عامة والرؤية

تطبيق **ZEUS (زيوس)** هو مدير **Debrid** أصلي متكامل لنظام أندرويد يجمع بين **TorBox** و**Real-Debrid** و**AllDebrid** و**Premiumize** و**Debrid-Link** و**Offcloud** في واجهة فاخرة مستوحاة من الأساطير الأولمبية (`Obsidian #0A0E1A` و`Gold #D4AF37` و`Lightning Cyan #6FE3FF`). بُني التطبيق بالكامل بلغة **Kotlin** و**Jetpack Compose** و**Material 3** و**Room** و**Proto DataStore** و**WorkManager** و**Paging 3** و**Media3 ExoPlayer** ليجمع بين أقصى سرعة تحميل متوازية، وإدارة ذكية للمسلسلات، وأتمتة آمنة عبر RSS، ومشغل سينمائي مدمج بالإيماءات.

## 2. المميزات الرئيسية

- **دعم موحد لـ 6 مزودي Debrid**: عملاء HTTP/2 حقيقيون لكل من TorBox وReal-Debrid وAllDebrid وPremiumize وDebrid-Link وOffcloud بالإضافة إلى وضع الاختبار المحلي (Sandbox).
- **محرك تحميل فائق السرعة متعدد الأجزاء**: تقسيم كل ملف إلى 1–8 أجزاء متزامنة باستخدام HTTP `Range` مع دمج فوري دون ملفات مؤقتة، وضبط تلقائي للاتصالات، وتهيئة HTTP/2 وDNS عند الإقلاع، والتحقق عبر SHA-256.
- **مركز إدارة المسلسلات وTMDB (`:feature:series`)**: محلل تلقائي لأسماء الحلقات (`EpisodeParser`)، وجلب بيانات المسلسلات والمواسم والحلقات من TMDB مع تخزين محلي لمدة 30 يوماً، وقسم **متابعة المشاهدة** وتقويم الحلقات القادمة.
- **أتمتة RSS الآمنة بقائمة المتابعة فقط**: لا يقوم التطبيق أبداً بتحميل أي مسلسل تلقائياً ما لم يكن مضافاً صراحةً إلى قائمة المتابعة (Watchlist)، مع فلاتر الأيام المسموحة وفرق الرفع المحظورة والجودة المفضلة.
- **مشغل سينمائي متكامل (Media3 ExoPlayer)**: تحكم بالإيماءات للسطوع والصوت والتقديم، ومزامنة الترجمة (`-500ms` إلى `+500ms`)، وتخصيص خط وحجم الترجمة، وحفظ سرعة التشغيل ولغة الصوت لكل مسلسل، ومؤقت نوم مع خفض تدريجي للصوت، وتشغيل تلقائي للحلقة التالية بعد 10 ثوانٍ.
- **مؤشرات سرعة حية ورسوم بيانية**: عرض السرعة اللحظية ومتوسط 10 ثوانٍ لكل ملف، وشريط إحصائيات عام بمخطط Sparkline لآخر 60 ثانية بتحديث حتى 10Hz، وسجل تشخيص محلي لآخر 100 عملية تحميل.
- **تشفير عتادي ومستوى أمان عالٍ**: حفظ جميع مفاتيح الحسابات بتشفير AES-256-GCM داخل Android Keystore مع تنقية تلقائية للسجلات عبر `SecretLogRedactor`.
- **دعم أصيل للغة العربية (RTL) والإنجليزية**: خط `Amiri` للعناوين العربية و`Cinzel` للإنجليزية مع عكس كامل للواجهات من اليمين إلى اليسار.

## 3. لقطات الشاشة

<div align="center">

| الرئيسية ومتابعة المشاهدة | التحميلات الحية والمخطط البياني |
| :---: | :---: |
| <img src="assets/screenshots/home.png" alt="واجهة ZEUS الرئيسية" width="260" /> | <img src="assets/screenshots/transfers.png" alt="التحميلات والسرعة الحية" width="260" /> |

| المكتبة وإدارة المسلسلات | المشغل السينمائي بالإيماءات |
| :---: | :---: |
| <img src="assets/screenshots/library.png" alt="المكتبة والمسلسلات" width="260" /> | <img src="assets/screenshots/player.png" alt="مشغل Media3" width="260" /> |

</div>

## 4. المزودون المدعومون

| المزود | طريقة المصادقة | فك الروابط والماغنت | فحص الكاش الفوري | تفاصيل الحساب |
| --- | --- | --- | --- | --- |
| **TorBox** | Bearer API Key | مدعوم | فوري | الخطة والمساحة |
| **Real-Debrid** | Bearer Token | مدعوم | فوري | انتهاء الاشتراك والنقاط |
| **AllDebrid** | Agent + API Key | مدعوم | فوري | حالة الاشتراك |
| **Premiumize** | Customer ID / Key | مدعوم | فوري | نقاط الاستخدام العادل |
| **Debrid-Link** | OAuth2 / API Key | مدعوم | فوري | البريميوم والـ Seedbox |
| **Offcloud** | API Key | مدعوم | فوري | الكاش والتخزين السحابي |
| **ZEUS Sandbox** | وضع محلي بدون إنترنت | محاكاة | محاكاة | بيئة تجربة محلية |

## 5. المعمارية البرمجية (Multi-Module Clean Architecture)

- `:app` — نقطة الدخول، تهيئة `Hilt` و`App Startup`، شريط التنقل التكيفي (`NavigationBar`/`NavigationRail`)، شاشة الإقلاع، واستقبال روابط المشاركة.
- `:core:domain` — نماذج البيانات غير القابلة للتغيير (`@Immutable`) وواجهات المزودين والمسلسلات وRSS.
- `:core:network` — مجموعة اتصالات `OkHttp HTTP/2`، وخزنة `KeystoreSecretVault`، وعميل TMDB، ومحلل خلاصات RSS.
- `:core:data` — قاعدة بيانات Room v2 (14 جدولاً مع `MIGRATION_1_2`)، وProto DataStore، ومحرك `ParallelChunkDownloader`، وعمال `WorkManager`.
- `:core:ui` — ثيم أوليمبوس الثابت، والخطوط المدمجة، ومخطط `SparklineChart`، وملفات الترجمة العربية والإنجليزية.
- `:feature:home` و`:feature:accounts` و`:feature:transfers` و`:feature:library` و`:feature:series` و`:feature:player` و`:feature:settings` و`:benchmark`.

## 6. محرك التحميل فائق السرعة

- **التحميل المتوازي بالأجزاء**: يقسم كل ملف إلى 1–8 أجزاء (الافتراضي 4) عبر طلبات HTTP `Range` ويكتب مباشرة إلى الموقع النهائي عبر `RandomAccessFile` دون نسخ مؤقتة، مع التحقق من الحجم وبصمة SHA-256.
- **التحكم التكيفي بالاتصالات (`AdaptiveConcurrencyController`)**: يراقب السرعة كل ثانيتين على متوسط متحرك لمدة 10 ثوانٍ؛ يقلل الاتصالات عند الهبوط الحاد (>30%) ويرفعها عند استقرار الخط (>=80% من السعة).
- **تهيئة الشبكة وسقف الاتصالات**: يفتح اتصالات HTTP/2 مسبقة لأبرز خوادم Debrid عند بدء التطبيق أو تغير الشبكة، ويفرض حداً أقصى صارماً لإجمالي المقابس (`maxFiles * connectionsPerFile <= 40`).
- **مراقبة الشبكة والبطارية**: يدعم العمل عبر Wi-Fi فقط ومؤشر موفر البيانات (Data Saver)، ويوقف التحميل تلقائياً عند انقطاع الشبكة ثم يستأنف من آخر بايت محفوظ في Room عند عودتها.

## 7. إدارة المسلسلات وأتمتة RSS

- **تحليل تلقائي للأسماء (`EpisodeParser`)**: يدعم الصيغ القياسية `S01E05` و`1x05` والأنمي `[SubGroup] Show - 12` والحلقات المزدوجة `S01E05E06` والوسوم العربية `ARABIC` والجودات (`2160p/4K`, `1080p`, `WEB-DL`, `BluRay`).
- **تكامل TMDB**: تخزين مؤقت في Room لمدة 30 يوماً، وتحديد سرعة الطلبات لأقل من 40 طلباً كل 10 ثوانٍ، ونافذة **تصحيح المطابقة (Fix Match)** اليدوية.
- **قواعد المشاهدة الذكية**: حفظ التقدم كل 5 ثوانٍ، تجاهل الفتح العرضي أقل من 5%، تعليم الحلقة كمشاهدة تلقائياً عند 90%، واقتراح الحلقة التالية عند 85%، مع إمكانية إخفاء البطاقة 7 أيام.
- **أمان RSS**: يقوم `RssAutomationWorker` بتنزيل الحلقات الجديدة للمسلسلات الموجودة في **قائمة المتابعة (Watchlist)** فقط، ويميّزها بوسم `AUTO` في شاشة التحميلات.

## 8. المتطلبات الأساسية

- **Java JDK 17**
- **Android SDK 36** (`targetSdk = 35`، `minSdk = 26`)
- **Android Studio Ladybug / Meerkat+** (AGP `9.1.1`, Gradle `9.3.1`, Kotlin `2.4.21`)

## 9. التثبيت والبناء المحلي

```bash
# استنساخ المستودع
git clone https://github.com/USER/zeus.git
cd zeus

# تشغيل الاختبارات وبناء نسخة Debug
./gradlew testDebugUnitTest ktlintCheck assembleDebug

# بناء نسخة Release APK و AAB
./gradlew assembleRelease bundleRelease
```

## 10. الإعدادات ومفاتيح API

- **حسابات Debrid**: تُضاف من داخل التطبيق عبر **الحسابات → إضافة حساب** وتُحفظ مشفرة بالكامل في Android Keystore.
- **مفتاح TMDB API**: أضف مفتاحك الخاص من **الإعدادات → المسلسلات والبيانات → TMDB API Key** لتفعيل البوسترات وتقويم الحلقات.
- **خلاصات RSS**: أضف روابط RSS في الإعدادات ليتم فحصها دورياً.

## 11. الاختبارات وضمان الجودة

```bash
# اختبارات محلل الحلقات (45+ حالة) ومحرك التحميل والهجرة Room MIGRATION_1_2
./gradlew testDebugUnitTest

# فحص تنسيق الكود والتحليل الثابت
./gradlew ktlintCheck detekt

# سكريبت التحقق الشامل
./tools/verify_build.sh
```

## 12. ضمانات الأداء

- تفعيل **Strong Skipping** في Compose مع مترجم Kotlin 2.4 K2 ونماذج `@Immutable`.
- عدم تنفيذ أي عمليات حظر على الخيط الرئيسي، وتفعيل `StrictMode` في وضع التطوير.
- استخدام **App Startup** و**Baseline Profiles** لتقليل زمن الإقلاع لأقل من 1.5 ثانية.
- تفعيل **R8 Full Mode** وتقليص الموارد في بناء الإصدار النهائي.

## 13. الأمان والخصوصية

- جميع إحصائيات السرعة والتشخيص محلية بالكامل (آخر 100 تحميل فقط) ولا تُرسل إلى أي خادم خارجي.
- تنقية تلقائية لرموز المصادقة والـ Tokens من سجلات الشبكة.
- مشاركة الملفات مع المشغلات الخارجية عبر `FileProvider` الآمن فقط.

## 14. استراتيجية الإصدارات (Versioning)

ملف `gradle/libs.versions.toml` هو المصدر الوحيد للإصدار:

```toml
[versions]
appVersionCode = "1"
appVersionName = "1.0.0"
```

قم برفع الرقمين ثم ادفع التعديل إلى `main` ليقوم GitHub Actions ببناء وتوقيع الـ APK/AAB ونشر الإصدار تلقائياً بوسم `v{versionName}`.

## 15. إعداد GitHub CI/CD ومفاتيح التوقيع

أضف الأسرار التالية في **Settings → Secrets and variables → Actions** داخل مستودع GitHub:

| اسم السر | الوصف |
| --- | --- |
| `KEYSTORE_BASE64` | ملف التوقيع محوّلاً إلى نص Base64 في سطر واحد (`base64 -w0 zeus-release.jks`) |
| `KEYSTORE_PASSWORD` | كلمة مرور ملف Keystore |
| `KEY_ALIAS` | الاسم المستعار للمفتاح (`zeus`) |
| `KEY_PASSWORD` | كلمة مرور المفتاح |

## 16. خارطة الطريق (Roadmap)

- [x] دعم موحد لـ 6 مزودين + تشفير Android Keystore
- [x] محرك تحميل متوازي بالأجزاء + تحكم تكيفي + مخطط سرعة 60 ثانية
- [x] إدارة المسلسلات (`:feature:series`) وTMDB وتقويم الحلقات وRSS الآمن
- [ ] مزامنة ثنائية الاتجاه مع Trakt.tv
- [ ] تحسينات إضافية لشاشات Android TV وأجهزة التحكم

## 17. المساهمة

1. انسخ المستودع [`USER/zeus`](https://github.com/USER/zeus) وأنشئ فرعاً جديداً للميزة.
2. تأكد من نجاح `./gradlew testDebugUnitTest ktlintCheck` قبل إرسال الطلب.
3. افتح Pull Request مع تحديث مناسب للإصدار عند الحاجة.

## 18. الرخصة

مرخص تحت رخصة **Apache License 2.0**. راجع ملف [`LICENSE`](LICENSE) للتفاصيل الكاملة.

</div>
