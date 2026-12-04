# Svitlyk (Світлик)

[![Release](https://img.shields.io/github/v/release/ArtemJabko/svitlyk?color=ac765d)](https://github.com/ArtemJabko/svitlyk/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-b77a60.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-9ca77e.svg)](https://kotlinlang.org)
[![Min SDK](https://img.shields.io/badge/Min%20SDK-26%20(Android%208.0)-74655c.svg)](https://developer.android.com)

A calm, cozy, open-source Android app for tracking planned power-outage schedules (*графіки відключень*) across Ukraine — designed in the warm pastel paper palette of [rienquunreve.com](https://rienquunreve.com).

> **Українською:** **Світлик** — спокійний та відкритий Android-застосунок для перегляду планових графіків відключень світла в Україні. Підтримує 9 регіонів (10 операторів розподілу) через офіційні публічні API та відкриті MIT-дзеркала, вбудований пошук черги за адресою (YASNO), віджети на головний екран, завчасні сповіщення, живе сповіщення зі зворотним відліком, калькулятор автономності зарядної станції / павербанка, кілька збережених місць та статистику годин без світла.

---

## Screenshots

| Schedule (Light) | Schedule (Night) | Queue & Address Lookup |
| :---: | :---: | :---: |
| ![Schedule Light](docs/screenshots/01_schedule_light.png) | ![Schedule Night](docs/screenshots/02_schedule_night.png) | ![Onboarding Queue Picker](docs/screenshots/03_onboarding_groups.png) |

| Outage Statistics | Saved Places | Settings |
| :---: | :---: | :---: |
| ![Statistics](docs/screenshots/04_stats.png) | ![Places](docs/screenshots/05_places.png) | ![Settings](docs/screenshots/06_settings.png) |

---

## Features

- **Power Station & Powerbank Autonomy Calculator *(new in v1.1.0)*** — Built-in backup power estimator with quick presets (EcoFlow RIVER 2, EcoFlow DELTA 2, 20 000 mAh powerbank, router DC UPS) or custom capacity (Wh), current charge %, and inverter efficiency (70–95%). Toggle common loads (Wi-Fi/GPON router, laptop, phone charging, LED lamp, monitor) or add custom devices to compare estimated runtime against today's planned outage — with a compact tappable autonomy banner right on the Schedule screen.
- **Live Countdown Notification *(new in v1.1.0)*** — Optional silent, persistent status-bar notification using Android's native chronometer countdown (zero background polling CPU) displaying current power state, place & queue, and time remaining until the next transition, updating automatically across state changes and reboots.
- **Live Power Status & Countdown** — At-a-glance status card (`Світло є · до 13:00 · ще 1 год 11 хв`) with a draining radial progress ring, next outage time, operator notices, and freshness attribution.
- **Interactive 24-Hour Visual Timeline** — Color-coded sage (`ON`), terracotta (`OFF`), and hatched amber (`POSSIBLE`) bars for today and tomorrow with a live current-time marker, tap/scrub interval inspection directly on the bar, plus expandable merged intervals and 30-minute slot grids.
- **Share Schedule as a Pastel PNG Card** — Render a clean 1080px-wide Light or Night schedule card (place, queue, 24h bar, intervals & total outage hours) and share it straight to Telegram or family chats via Android Share Sheet.
- **Built-in Address-to-Queue Finder (YASNO)** — Search your city/street/house directly inside the onboarding wizard for Kyiv (60 queues `1.1`–`60.1`) and Dnipropetrovsk Oblast (`1.1`–`18.1` / `1.1`–`6.2`), or pick a queue directly with instant filtering.
- **Multiple Saved Places** — Track *Home*, *Work*, *Parents*, *Country house*, or custom places with reordering and widget pinning.
- **Home-Screen Widgets (Jetpack Glance)** — Small (`2×2` status & countdown) and Medium (`4×2` status + today's 24h Canvas-rendered mini timeline) widgets in pastel paper Light & Night themes.
- **Outage Statistics** — Weekly and monthly totals, average hours/day, longest continuous outage, like-for-like comparison against the previous period, and an interactive pure-Compose Canvas bar chart archived locally in Room.
- **Polite Reminders & Update Check** — Pre-outage warnings (15 / 30 / 60 min lead time), optional power-restored & possible-outage alerts, battery-friendly inexact `AlarmManager` wake-ups, and an in-app GitHub Releases update checker.
- **Theme & Localization** — Signature warm paper Light & Espresso Night palette by default, Android 12+ Material You dynamic color toggle, and in-app language switching (**Українська**, **English**, **Русский**).
- **Offline Demo Mode** — Includes an offline demo region at the bottom of the region picker so anyone can explore the full UI and 35-day stats without network access.

---

## Supported Regions & Data Sources

Svitlyk uses **only public official endpoints and MIT-licensed open-data mirrors** — zero authentication, zero Cloudflare/WAF bypasses, transparent `User-Agent`, `ETag`/`304` conditional caching, and ≤ 1 request per 15 minutes per source.

| Region | Operator (DSO) | Queues | Primary Source | Fallback |
| :--- | :--- | :--- | :--- | :--- |
| **Kyiv** (*м. Київ*) | DTEK Kyiv Electric Networks | `1.1`–`60.1` (60) | [YASNO Public API](https://app.yasno.ua) (+ in-app address lookup) | [`outage-data-ua`](https://github.com/uapowerguardkit/outage-data-ua) (MIT) |
| **Kyiv Oblast** (*Київська обл.*) | DTEK Kyiv Regional Electric Networks | `1.1`–`6.2` (12) | [`outage-data-ua`](https://github.com/uapowerguardkit/outage-data-ua) (MIT) | — |
| **Dnipropetrovsk Oblast (DTEK DnEM)** | DTEK Dnipro Electric Networks | `1.1`–`18.1` (18) | [YASNO Public API](https://app.yasno.ua) (+ in-app address lookup) | [`outage-data-ua`](https://github.com/uapowerguardkit/outage-data-ua) (MIT) |
| **Dnipropetrovsk Oblast (CEK)** | PEEM CEK | `1.1`–`6.2` (12) | [YASNO Public API](https://app.yasno.ua) (+ in-app address lookup) | — |
| **Odesa Oblast** (*Одеська обл.*) | DTEK Odesa Electric Networks | `1.1`–`6.2` (12) | [`outage-data-ua`](https://github.com/uapowerguardkit/outage-data-ua) (MIT) | — |
| **Lviv Oblast** (*Львівська обл.*) | Lvivoblenergo | `1.1`–`6.2` (12) | [Lvivoblenergo Official API](https://poweron.loe.lviv.ua/) | — |
| **Ivano-Frankivsk Oblast** (*Івано-Франківська обл.*) | Prykarpattyaoblenergo | `1.1`–`6.2` (12) | [Prykarpattya Official API](https://svitlo.oe.if.ua/) | [`outage-data-if`](https://github.com/samokisha/outage-data-if) (MIT) |
| **Mykolaiv Oblast** (*Миколаївська обл.*) | Mykolaivoblenergo | `1.1`–`6.2` (12) | [Mykolaivoblenergo REST API](https://off.energy.mk.ua/) | — |
| **Zaporizhzhia Oblast** (*Запорізька обл.*) | Zaporizhzhiaoblenergo | `1.1`–`6.2` (12) | [`gpv-zoe-zaporizhzhia`](https://github.com/milkmann/gpv-zoe-zaporizhzhia) (MIT) | — |
| **Chernivtsi Oblast** (*Чернівецька обл.*) | Chernivtsioblenergo | `1`–`12` (12) | [Chernivtsioblenergo Schedule](https://oblenergo.cv.ua/shutdowns/) | — |
| **Demo region (offline)** | Offline demo data | `1.1`–`6.2` (12) | Deterministic local generator (35 days history) | — |

---

## Architecture

Svitlyk is intentionally compact, cleanly layered, and uses manual dependency injection (`AppContainer`) rather than heavy DI frameworks:

```text
app/src/main/java/ua/rienquunreve/svitlyk/
├── domain/
│   ├── model/      # Normalized 48-slot DaySchedule, Region, Place, natural GroupSort
│   ├── time/       # DST-safe Europe/Kyiv wall-clock & interval math (23h/24h/25h days)
│   ├── stats/      # Weekly/monthly planned-outage aggregation & like-for-like deltas
│   ├── backup/     # Power station / powerbank autonomy calculator & localized presets
│   └── notify/     # Pure transition-based EventPlanner with late-alarm grace window
├── data/
│   ├── provider/   # ScheduleProvider interface, OkHttpFetcher (ETag/304), 6 parsers + Composite failover
│   ├── db/         # Room database (places, schedule_days history, fetch_state metadata)
│   ├── prefs/      # Preferences DataStore (theme, notifications, live countdown, backup profile/loads)
│   └── repo/       # PlacesRepository & polite rate-limited ScheduleRepository
├── sync/           # WorkManager periodic refresh + ScheduleSync glue
├── notify/         # Notification channels, LiveCountdownNotifier, AlarmScheduler, boot/time receivers
├── widget/         # Jetpack Glance Small & Medium home-screen widgets + Canvas timeline renderer
└── ui/
    ├── theme/      # rienquunreve pastel paper Light/Night palette + Material You toggle
    ├── components/ # 24h DayTimelineBar, StatusProgressRing, BackupAutonomyBanner, OutageBarChart
    └── screens/    # PlaceWizardScreen (+ YASNO lookup), Schedule, BackupCalculator, Stats, Places, Settings
```

---

## Download

Grab the latest signed release APK (~3.2 MB, R8-minified) from **[GitHub Releases](https://github.com/ArtemJabko/svitlyk/releases)** (Android 8.0+ / API 26+).

## Build & Test

### Requirements
- **JDK 17**
- **Android SDK** (compileSdk / targetSdk 35, minSdk 26)

### Commands
```bash
# Run all unit tests (domain math, DST, stats, notifications, update checker, and live-captured provider fixtures)
./gradlew testDebugUnitTest

# Run Android Lint
./gradlew lintDebug

# Build debug APK
./gradlew assembleDebug

# Build R8-minified release APK (copy keystore.properties.example -> keystore.properties to sign)
./gradlew assembleRelease
```

The built APKs are output to `app/build/outputs/apk/debug/app-debug.apk` and `app/build/outputs/apk/release/app-release.apk`.

---

## Attribution & License

- Regional open-data JSON mirrors (MIT-licensed): [`uapowerguardkit/outage-data-ua`](https://github.com/uapowerguardkit/outage-data-ua), [`samokisha/outage-data-if`](https://github.com/samokisha/outage-data-if), and [`milkmann/gpv-zoe-zaporizhzhia`](https://github.com/milkmann/gpv-zoe-zaporizhzhia).
- Crafted with warmth by **[rienquunreve](https://rienquunreve.com)**.
- Released under the [MIT License](LICENSE).
