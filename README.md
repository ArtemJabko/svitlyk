# Svitlyk (Світлик)

**English** · [Українська](README.uk.md) · [Русский](README.ru.md)

[![Release](https://img.shields.io/github/v/release/ArtemJabko/svitlyk?color=ac765d)](https://github.com/ArtemJabko/svitlyk/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-b77a60.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-9ca77e.svg)](https://kotlinlang.org)
[![Min SDK](https://img.shields.io/badge/Min%20SDK-26%20(Android%208.0)-74655c.svg)](https://developer.android.com)

Svitlyk is an open-source Android app for tracking planned power outages in Ukraine. It covers 19 electricity distribution operators across 17 oblasts and the city of Kyiv, and includes an offline demo.

## Screenshots

| Schedule (Light) | Schedule (Night) | Queue & Address Lookup |
| :---: | :---: | :---: |
| ![Schedule Light](docs/screenshots/01_schedule_light.png) | ![Schedule Night](docs/screenshots/02_schedule_night.png) | ![Onboarding Queue Picker](docs/screenshots/03_onboarding_groups.png) |

| Outage Statistics | Saved Places | Settings |
| :---: | :---: | :---: |
| ![Statistics](docs/screenshots/04_stats.png) | ![Places](docs/screenshots/05_places.png) | ![Settings](docs/screenshots/06_settings.png) |

## Features

- **Schedules and countdown:** See the current planned power status, the next change, and operator notices. Explore today's and tomorrow's interactive timelines, merged intervals, and 30-minute slots.
- **Region and queue search:** Filter regions and queues during setup. Look up your queue by address through YASNO in Kyiv and for the supported operators in Dnipropetrovsk Oblast.
- **Saved places and widgets:** Save and reorder places such as home or work. Pin a small status widget or a medium widget with today's timeline.
- **Notifications:** Get a reminder 15, 30, or 60 minutes before an outage, with optional alerts for possible outages and power restoration. A silent ongoing notification can show a live countdown.
- **Backup power calculator:** Estimate how long a power station or power bank can run your devices. Use a preset or enter capacity, charge level, efficiency, and loads, then compare the runtime with the planned outage.
- **Statistics and sharing:** Compare weekly and monthly planned outage totals, see the longest outage, or share a schedule as a light or dark PNG card.
- **Themes and languages:** Light and dark themes, optional Material You colors on Android 12+, and Ukrainian, English, and Russian in the app.
- **Offline demo and updates:** Explore sample schedules and 35 days of history without network access. The app can check GitHub Releases for updates.

## Supported regions and data sources

Svitlyk reads public operator endpoints and data mirrors without authentication or bypassing access controls. It identifies itself with a `User-Agent` and supports conditional HTTP requests. Queue ranges below are the default lists; some providers discover queues from their feeds.

| Region | Operator | Default queues | Primary source | Fallback |
| :--- | :--- | :--- | :--- | :--- |
| Kyiv | DTEK Kyiv Electric Networks | `1.1`–`60.1` | [YASNO API](https://app.yasno.ua) | [outage-data-ua][ua] |
| Kyiv Oblast | DTEK Kyiv Regional Electric Networks | `1.1`–`6.2` | [outage-data-ua][ua] | — |
| Dnipropetrovsk Oblast | DTEK Dnipro Electric Networks | `1.1`–`18.1` | [YASNO API](https://app.yasno.ua) | [outage-data-ua][ua] |
| Dnipropetrovsk Oblast | PEEM CEK | `1.1`–`6.2` | [YASNO API](https://app.yasno.ua) | — |
| Odesa Oblast | DTEK Odesa Electric Networks | `1.1`–`6.2` | [outage-data-ua][ua] | — |
| Lviv Oblast | Lvivoblenergo | `1.1`–`6.2` | [Lvivoblenergo API](https://poweron.loe.lviv.ua/) | [OE_OUTAGE_DATA][oe] |
| Cherkasy Oblast | Cherkasyoblenergo | `1.1`–`6.2` | [OE_OUTAGE_DATA][oe] | — |
| Kharkiv Oblast | Kharkivoblenergo | `1.1`–`6.2` | [OE_OUTAGE_DATA][oe] | — |
| Poltava Oblast | Poltavaoblenergo | `1.1`–`6.2` | [OE_OUTAGE_DATA][oe] | — |
| Ivano-Frankivsk Oblast | Prykarpattyaoblenergo | `1.1`–`6.2` | [Prykarpattyaoblenergo API](https://svitlo.oe.if.ua/) | [outage-data-if][if] |
| Mykolaiv Oblast | Mykolaivoblenergo | `1.1`–`6.2` | [Mykolaivoblenergo API](https://off.energy.mk.ua/) | — |
| Zaporizhzhia Oblast | Zaporizhzhiaoblenergo | `1.1`–`6.2` | [gpv-zoe-zaporizhzhia][zoe] | [OE_OUTAGE_DATA][oe] |
| Chernivtsi Oblast | Chernivtsioblenergo | `1`–`12` | [Operator schedule](https://oblenergo.cv.ua/shutdowns/) | — |
| Ternopil Oblast | Ternopiloblenergo | `1.1`–`6.2` | [OE_OUTAGE_DATA][oe] | — |
| Khmelnytskyi Oblast | Khmelnytskoblenergo | `1.1`–`6.2` | [OE_OUTAGE_DATA][oe] | — |
| Rivne Oblast | Rivneoblenergo | `1.1`–`6.2` | [OE_OUTAGE_DATA][oe] | — |
| Chernihiv Oblast | Chernihivoblenergo | `1.1`–`6.2` | [OE_OUTAGE_DATA][oe] | — |
| Zakarpattia Oblast | Zakarpattiaoblenergo | `1.1`–`6.2` | [OE_OUTAGE_DATA][oe] | — |
| Zhytomyr Oblast | Zhytomyroblenergo | `1.1`–`6.2` | [OE_OUTAGE_DATA][oe] | — |
| Offline demo | — | `1.1`–`6.2` | Locally generated data | — |

## Architecture

The Kotlin app uses Jetpack Compose for the UI, Glance for widgets, Room for saved places and schedule history, DataStore for settings, and WorkManager for background refresh. `AppContainer` wires dependencies manually. The `domain` package handles Kyiv-time schedule calculations, statistics, backup power estimates, and notification planning independently of Android.

## Download

Download the signed APK from [GitHub Releases](https://github.com/ArtemJabko/svitlyk/releases). Android 8.0 (API 26) or later is required.

## Build and test

Install JDK 17 and Android SDK Platform 35 (compile SDK and target SDK 35; minimum SDK 26).

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
./gradlew assembleRelease
```

APKs are written to `app/build/outputs/apk/`. To sign the release build, copy `keystore.properties.example` to `keystore.properties` and fill in the signing settings.

## Credits and license

- Data mirrors: [outage-data-ua][ua], [outage-data-if][if], [gpv-zoe-zaporizhzhia][zoe], and [OE_OUTAGE_DATA][oe].
- Design by [rienquunreve](https://rienquunreve.com).
- Svitlyk is released under the [MIT License](LICENSE).

[ua]: https://github.com/uapowerguardkit/outage-data-ua
[if]: https://github.com/samokisha/outage-data-if
[zoe]: https://github.com/milkmann/gpv-zoe-zaporizhzhia
[oe]: https://github.com/yaroslav2901/OE_OUTAGE_DATA
