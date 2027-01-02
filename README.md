# Ocrel Focus

<p align="center">
  <strong>A minimalist, 100% offline, battery-conscious Android app (v1.2.3) that blocks Instagram Reels, YouTube Shorts, optional YouTube long-form videos, TikTok Feed, Snapchat Spotlight, and Facebook Reels while keeping messages and search intact, plus full-app blocking for any installed app, opt-in deferred notifications, per-day limits, multi-app routines, Pomodoro locks, 7 refined themes (Editorial Paper by default), and 7-day local stats.</strong>
</p>

<p align="center">
  <a href="https://ocrel.pages.dev/focus/"><strong>Website</strong></a>
  |
  <a href="https://ocrel.pages.dev/focus/privacy.html"><strong>Privacy Policy</strong></a>
  |
  <a href="https://ocrel.pages.dev/focus/feedback.html"><strong>Feedback</strong></a>
  |
  <a href="https://ocrel.pages.dev/"><strong>Ocrel Studio</strong></a>
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026--35)-000000?style=flat-square" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.2.10-000000?style=flat-square" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20Material%203-000000?style=flat-square" />
  <img alt="Languages" src="https://img.shields.io/badge/i18n-FR%20%2F%20EN-000000?style=flat-square" />
  <img alt="Privacy" src="https://img.shields.io/badge/Privacy-100%25%20Offline%20%7C%200%20Telemetry-000000?style=flat-square" />
  <img alt="License" src="https://img.shields.io/badge/License-All%20Rights%20Reserved-000000?style=flat-square" />
</p>

<p align="center">
  <img src="docs/Preview.jpg" alt="Ocrel Focus Preview" width="720" />
</p>

---

## Overview

**Ocrel Focus** (`com.shortblocker.app`) is a distraction-free Android utility built by **Leo Halepidis** with zero network permissions (`INTERNET` removed), zero ads, zero analytics, and zero accounts.  
It selectively blocks vertical short-video feeds inside **Instagram** (Reels), **YouTube** (Shorts and optional long-form videos), **TikTok** (Home and Friends feeds), **Snapchat** (Spotlight), and **Facebook** (Reels) while keeping DMs, Stories, subscriptions, camera, and search usable. You can also add **any installed Android app** in full-app blocking mode (including full-app **Instagram**, **TikTok**, **Snapchat**, and **Facebook**, which take deterministic priority when enabled).

### Supported Apps & Exact Package Targets

| Category | App / Feed | Package ID(s) | Behavior When Blocked |
| :--- | :--- | :--- | :--- |
| **Short Videos (Targeted)** | **Instagram Reels** | `com.instagram.android` | Context-aware redirect: switches to Home tab in-place, pops stacked Reels with `GLOBAL_ACTION_BACK`, or jumps to Home (`NO_ANIMATION`) for external links; keeps DMs, Stories, and feed usable |
| **Short Videos (Targeted)** | **YouTube Shorts** | `com.google.android.youtube` | Context-aware redirect: switches to Home tab in-place from the Shorts tab, or pops stacked Shorts with `GLOBAL_ACTION_BACK` |
| **Long Videos (Targeted)** | **YouTube Videos** *(optional)* | `com.google.android.youtube` | Optional toggle to also block expanded long-form video playback inside YouTube |
| **Short Videos (Targeted)** | **TikTok Feed** | `com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`, `com.zhiliaoapp.musically.go` | Blocks Home (For You) and Friends feeds and fullscreen video overlays while keeping Messages/Inbox, DMs, and Profile accessible |
| **Short Videos (Targeted)** | **Snapchat Spotlight** | `com.snapchat.android` | Blocks the Spotlight tab and fullscreen Spotlight overlays while keeping Camera, Chat, Stories, Map, and direct Snaps accessible |
| **Short Videos (Targeted)** | **Facebook Reels** | `com.facebook.katana`, `com.facebook.lite` | Blocks the Reels tab and fullscreen Reels player while keeping News Feed, Groups, Marketplace, Notifications, and Profile accessible |
| **Full-App Blocking** | **Any installed app** *(including full Instagram, TikTok, Snapchat, Facebook)* | Explicit package IDs from the App Picker | Instant return to device Home (`GLOBAL_ACTION_HOME`) on launch (takes priority over targeted feed blocking when active), with local session time tracking when allowed |

### Key Features

- **Minimalist Editorial UI, 7 Refined Themes & Full-Screen Settings (`SettingsScreen.kt`, `CustomizationScreen.kt`)**: Choose between **Editorial Paper** (default), **Light Studio**, **Dark Studio**, **Sage & Cream**, **Dusty Rose**, **Ink & Ivory**, and **Espresso & Sand** with live miniature UI previews, switch between FR/EN, and manage Appearance, General, Local data, and About in dedicated screens.
- **Direct Section `[+]` Pickers & Quick Bulk Toggle (`BlockerTab.kt`, `BulkToggle.kt`)**: Manage visible feeds directly from the `[+]` button on **Videos & Feeds** and add or remove installed apps from the `[+]` button on **Applications**, plus a one-tap **Enable all / Disable all** bar with customizable exclusions that respects active Focus, routine, and daily-limit locks.
- **Opt-In Hidden & Deferred Notifications (`ShortBlockerNotificationListenerService.kt`, `DeferredNotificationStore.kt`, `DeferredNotificationDelivery.kt`)**: Disabled by default. When enabled in **Settings > General > Blocked app notifications** (after a clear disclosure dialog), automatically hides notifications from fully blocked apps and delivers a clean local recap notification as soon as each app unlocks. Calls, alarms, active timers, ongoing/foreground notifications, navigation, media controls, system alerts, and non-blocked apps are never touched. Everything stays 100% local.
- **Bilingual FR / EN Support**: Complete localization across English defaults (`app/src/main/res/values/`) and French resources (`app/src/main/res/values-fr/`), covering the main tabs, onboarding, schedules, limits, settings, notifications, and stats.
- **4-Step Guided Onboarding (`OnboardingScreen.kt`)**: Introduces targeted feed blocking, Focus & Stats with live theme previews, presents a clear local-only `AccessibilityService` privacy disclosure, and guides one-tap activation in Android Accessibility Settings.
- **Per-Day Daily Limits (`DailyQuotaPreferences.kt`, `DailyLimitSchedule.kt`)**: Set limits uniformly, by weekday/weekend, or day-by-day using quick presets or custom values (`1` to `600 min`), with discreet remaining-time alerts (`SessionAlertPlanner.kt`) before expiry and automatic midnight reset.
- **Multi-App Routines & Global Pomodoro Mode (`FocusTab.kt`, `FocusSchedulePreferences.kt`)**:
  - **Multi-app routines**: Create named schedules targeting any selection of built-in video feeds or user-selected apps, specific days of the week (with Weekdays, Weekend, and Every day shortcuts), and custom time windows including midnight-crossing slots (for example `22:30 - 07:00`).
  - **Pomodoro timer**: Lock all your apps and feeds globally for `25 min`, `60 min`, or `90 min`.
  - **Deterministic lock priority**: `POMODORO` -> `ROUTINE` -> `QUOTA_EXHAUSTED` -> `MANUAL`.
- **7-Day Local Multi-Metric Statistics & Detailed Insights (`StatsTab.kt`, `NerdStatsScreen.kt`, `NerdStatsCalculator.kt`)**:
  - Tracks **Time** (default), **Scrolls**, and **Blocked** locally over a 7-day rolling window (automatic pruning of older daily keys), with **Today** preselected by default.
  - Interactive per-app filtering with distinct monochrome bar patterns across short-video feeds, tap-to-inspect daily details, peak hour, relative last activity timestamp, per-app breakdown, and local reset under **Settings > Local data > Reset statistics**.
  - Hidden **Detailed insights** screen (accessible via long-press or repeated taps on Stats) displaying rolling 7-day 24h distribution, hourly heatmap, scroll pace, impulsivity index, weekday vs weekend daily averages, rolling trend, protection streak (with 30-min pause buffer), quota streak, estimated protected time, time share, and usage transfers.
- **Scoped Local Accessibility Architecture (`ShortBlockerAccessibilityService.kt`, `BlockerSelectors.kt`)**:
  - Prominent disclosure dialog shown before every redirect to Android Accessibility Settings (`AccessibilityDisclosureDialog`).
  - Explicit package scoping limited to built-in video apps and user-selected package IDs, with strict idle standby when blockers are paused (unless optional tracking while paused is enabled in Settings > Local data).
  - Low-overhead event handling: `35 ms` `notificationTimeout`, `550 ms` anti-loop redirect cooldown, `700 ms` scroll debounce, filtering of `ProgressBar` / `SeekBar` / text-only ticks, bounded depth-limited tree traversal, and deterministic pre-API 33 `AccessibilityNodeInfo` recycling.
  - Foreground-only session tracking with immediate flush on `ACTION_SCREEN_OFF` and re-check on `ACTION_USER_PRESENT`.

---

## Tech Stack & Architecture

- **Application ID**: `com.shortblocker.app`
- **Android SDK**: `minSdk = 26` (Android 8.0+), `targetSdk = 35`, `compileSdk = 35`
- **Language & Toolchain**: Kotlin `2.2.10` (JVM 17), Gradle `9.3.1`, Android Gradle Plugin `9.1.0`
- **UI**: Jetpack Compose (BOM `2025.10.00`) + Material 3
- **Persistence**: Local-only `SharedPreferences` (zero database, zero network permissions, zero cloud sync, `android:allowBackup="false"`)
- **Release Optimization**: R8 minification and resource shrinking enabled (`isMinifyEnabled = true`, `isShrinkResources = true`)

### Verified Source Tree

```text
app/src/main/java/com/shortblocker/app/
├── MainActivity.kt                          # Edge-to-edge host, onboarding gate, tab navigation, dialogs
├── data/
│   ├── BlockerPreferences.kt                # Manual switches, themes, ordering, visibility, language & opt-in flags
│   ├── BlockerStatsPreferences.kt           # 7-day rolling local stats (Blocks, Time, Scrolls) & pruning
│   ├── BlockTarget.kt                       # Built-in targeted feeds and generic installed app target model
│   ├── BulkToggle.kt                        # Quick Enable all / Disable all helper with exclusions
│   ├── DailyLimitSchedule.kt                # Uniform and per-day daily limit schedule model
│   ├── DailyQuotaPreferences.kt             # Per-app daily time limits & consumed seconds tracking
│   ├── DeferredNotificationStore.kt         # Opt-in policy & local-only ephemeral deferred notification metadata
│   ├── FocusSchedulePreferences.kt          # Pomodoro timer, multi-app routines & block evaluation engine
│   └── NerdStatsCalculator.kt               # Local 24h & 7-day detailed insights calculator
├── service/
│   ├── AccessibilityServiceUtils.kt         # Service status check & system Settings intents
│   ├── BlockerSelectors.kt                  # Target packages, targeted UI selectors, event masks & cooldowns
│   ├── DeferredNotificationDelivery.kt      # Grouped local recap notification delivery when apps unlock
│   ├── SessionAlertPlanner.kt               # Discreet remaining-time alerts before limit expiry
│   ├── ShortBlockerAccessibilityService.kt  # Scoped listener, smooth redirect, session/quota & scroll tracking
│   └── ShortBlockerNotificationListenerService.kt # Opt-in local listener hiding & deferring blocked app notifications
└── ui/
    ├── AppPickerComponents.kt               # Installed apps catalog & picker dialog
    ├── BlockerTab.kt                        # Toggle cards, section [+] pickers, bulk bar & lock subtitles
    ├── CustomizationScreen.kt               # Themes & Display settings screens
    ├── FocusTab.kt                          # Accordion sections for Routines, Daily Limits & Pomodoro
    ├── NerdStatsScreen.kt                   # Detailed local 24h & 7-day insights screen
    ├── OnboardingScreen.kt                  # 4-step welcome, live theme preview, privacy disclosure & activation flow
    ├── SettingsScreen.kt                    # Full-screen Settings & Local data screens
    ├── StatsTab.kt                          # 7-day multi-metric charts (Time & Today preselected), filters & breakdowns
    ├── UiCommon.kt                          # Shared monochrome switches, disclosure dialogs & canvas icons
    └── theme/
        └── Theme.kt                         # 7 refined Material 3 color schemes and theme tokens
```

Localization and accessibility resources live under:
- `app/src/main/res/values/` (`strings.xml`, `strings_focus_blocker.xml`, `strings_onboarding.xml`, `strings_stats.xml`, `themes.xml`)
- `app/src/main/res/values-fr/` (`strings.xml`, `strings_focus_blocker.xml`, `strings_onboarding.xml`, `strings_stats.xml`)
- `app/src/main/res/xml/accessibility_service_config.xml`

---

## Build & Release

### Build from Source

```bash
git clone https://github.com/hleo1304/ocrel-focus.git
cd ocrel-focus
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### Google Play Bundle (`.aab`) & R8 Mapping

Release bundles (`app-release.aab`) and R8 deobfuscation mappings (`mapping.txt`) are built and signed by [`.github/workflows/build-play-aab.yml`](.github/workflows/build-play-aab.yml):

```bash
./gradlew bundleRelease
```

---

## Website & Documentation

- **Ocrel Focus**: [`https://ocrel.pages.dev/focus/`](https://ocrel.pages.dev/focus/)
- **Privacy Policy**: [`https://ocrel.pages.dev/focus/privacy.html`](https://ocrel.pages.dev/focus/privacy.html)
- **Feedback**: [`https://ocrel.pages.dev/focus/feedback.html`](https://ocrel.pages.dev/focus/feedback.html)
- **Ocrel Studio**: [`https://ocrel.pages.dev/`](https://ocrel.pages.dev/)

---

## Legal, Privacy, Security & Trademarks

- **Copyright & License**: Copyright 2027 **Leo Halepidis**. All Rights Reserved. See [`LICENSE`](LICENSE). Source code is visible for inspection and the app is provided strictly for personal, non-commercial use. Redistribution or commercial use without prior written consent is prohibited.
- **Privacy**: Ocrel Focus operates 100% offline with zero network permissions, zero data collection, zero telemetry, and zero analytics SDKs. See [`PRIVACY.md`](PRIVACY.md) or the online [Privacy Policy](https://ocrel.pages.dev/focus/privacy.html).
- **Security**: See [`SECURITY.md`](SECURITY.md) for responsible disclosure guidelines.
- **Third-Party Notices**: Open-source libraries used in this project (Kotlin, Jetpack Compose, AndroidX, Material 3, JUnit) are listed with their versions and licenses in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
- **Trademarks & Non-Affiliation**: Ocrel Focus is an independent project by Leo Halepidis and is **not affiliated with, endorsed by, sponsored by, or connected to**:
  - **Meta Platforms, Inc.** (Instagram, Reels, Facebook),
  - **Google LLC** (YouTube, YouTube Shorts, Android),
  - **ByteDance Ltd.** (TikTok),
  - **Snap Inc.** (Snapchat, Spotlight), or
  - **Supercell Oy** (Brawl Stars, Clash of Clans, Clash Royale).  
  All product names, logos, and brands are the property of their respective owners and are referenced solely for identification and compatibility purposes.
- **Disclaimer ("AS IS")**: This software is provided **"AS IS"**, without warranty of any kind, express or implied. Use at your own discretion.
