# Ocrel Focus

<p align="center">
  <strong>A minimalist, battery-conscious Android app (v1.2.31, formerly Short Blocker / Ocrel) that blocks Instagram Reels, YouTube Shorts, optional YouTube long-form videos, TikTok Feed, Snapchat Spotlight, and Facebook Reels while keeping messages and search intact, plus full-app blocking for any installed app, per-day limits, multi-app routines, Pomodoro locks, 7 refined themes (Editorial Paper by default), contextual customization, and 7-day local stats.</strong>
</p>

<p align="center">
  <a href="https://ocrel.pages.dev/focus/?lang=en"><strong>Website</strong></a>
  |
  <a href="https://ocrel.pages.dev/?lang=en"><strong>Ocrel Studio</strong></a>
  |
  <a href="https://ocrel.pages.dev/focus/privacy.html?lang=en"><strong>Privacy Policy</strong></a>
  |
  <a href="https://github.com/hleo1304/ocrel-focus/releases"><strong>Releases</strong></a>
</p>

<p align="center">
  <a href="https://github.com/hleo1304/ocrel-focus/releases"><img alt="APK Downloads" src="https://img.shields.io/github/downloads/hleo1304/ocrel-focus/latest/short-blocker.apk?label=APK%20Downloads&color=000000&style=flat-square" /></a>
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android%208.0%2B%20(API%2026--35)-000000?style=flat-square" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.2.10-000000?style=flat-square" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%2B%20Material%203-000000?style=flat-square" />
  <img alt="Languages" src="https://img.shields.io/badge/i18n-FR%20%2F%20EN-000000?style=flat-square" />
  <img alt="Privacy" src="https://img.shields.io/badge/Privacy-0%20Telemetry%20%7C%20100%25%20Local-000000?style=flat-square" />
  <img alt="License" src="https://img.shields.io/badge/License-All%20Rights%20Reserved-000000?style=flat-square" />
</p>

<p align="center">
  <img src="docs/Preview.jpg" alt="Ocrel Preview" width="720" />
</p>

---

## Download & Installation

<p align="center">
  <a href="https://github.com/hleo1304/ocrel-focus/releases/latest/download/short-blocker.apk">
    <img src="docs/qr-download.png" alt="Scan to download short-blocker.apk" width="210" />
  </a>
</p>

<p align="center">
  <a href="https://github.com/hleo1304/ocrel-focus/releases/latest/download/short-blocker.apk">
    <img alt="Download Latest APK" src="https://img.shields.io/badge/Download%20Latest%20APK-short--blocker.apk-000000?style=flat-square&logo=android&logoColor=white" />
  </a>
</p>

<p align="center">
  <sub>Scan the QR code with your phone camera or click the button above (<a href="https://github.com/hleo1304/ocrel-focus/releases">all releases</a>).</sub>
</p>

### Installation Steps

1. **Download the APK**: Scan the QR code above or tap [`short-blocker.apk`](https://github.com/hleo1304/ocrel-focus/releases/latest/download/short-blocker.apk).
2. **Install on Android**: Open the downloaded `.apk` file and allow installation from your browser or Files app if prompted. If Google Play Protect blocks sideloading during the first install, temporarily pause it, install the APK, and **re-enable Google Play Protect right after installation** (same for Samsung Auto Blocker on install and updates).
3. **Complete the 4-step onboarding**: On first launch, `OnboardingScreen` walks through blocked targets, Focus/Stats/live themes, the local-only `AccessibilityService` privacy disclosure, and direct shortcuts to enable the service. Once enabled, onboarding completes automatically on return.

> **Android 13+ / Samsung One UI: Restricted settings**  
> Because Ocrel Focus is currently sideloaded outside the Play Store, Android may initially grey out the Accessibility toggle with a *Restricted setting* notice.  
> To unlock it: tap **Ocrel Focus** once in Accessibility, open **Settings -> Apps -> Ocrel Focus -> top-right menu (3 dots) -> Allow restricted settings**, then return to Accessibility settings under *Installed apps* and enable **Ocrel Focus**.

4. **Update checks**: Ocrel checks `version.json` on GitHub Releases on launch and via a lightweight periodic `WorkManager` check every 6 hours when connected to a network (`UpdateChecker.kt`, `UpdateCheckWorker.kt`, 3 s timeout, no `REQUEST_INSTALL_PACKAGES`). If a newer build exists, a discreet local notification (once per version) and update link appear in the app to open the APK URL in your browser.

---

## Overview

**Ocrel** is a distraction-free Android utility (`com.shortblocker.app`) built without root access, ads, analytics, or accounts.  
It selectively blocks vertical short-video feeds inside **Instagram** (Reels), **YouTube** (Shorts and optional long-form videos), **TikTok** (Home and Friends feeds), **Snapchat** (Spotlight), and **Facebook** (Reels) while keeping DMs, Stories, subscriptions, camera, and search usable. You can also add **any installed Android app** in full-app blocking mode (including full-app **Instagram**, **TikTok**, **Snapchat**, and **Facebook**, which take deterministic priority when enabled).

### Supported Apps & Exact Package Targets

| Category | App / Feed | Package ID(s) | Behavior When Blocked |
| :--- | :--- | :--- | :--- |
| **Short Videos (Surgical)** | **Instagram Reels** | `com.instagram.android` | Context-aware redirect: switches to Home tab in-place, pops stacked Reels with `GLOBAL_ACTION_BACK`, or jumps to Home (`NO_ANIMATION`) for external links; keeps DMs, Stories, and feed usable |
| **Short Videos (Surgical)** | **YouTube Shorts** | `com.google.android.youtube` | Context-aware redirect: switches to Home tab in-place from the Shorts tab, or pops stacked Shorts with `GLOBAL_ACTION_BACK` |
| **Long Videos (Surgical)** | **YouTube Videos** *(optional)* | `com.google.android.youtube` | Optional toggle to also block expanded long-form video playback inside YouTube |
| **Short Videos (Surgical)** | **TikTok Feed** | `com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`, `com.zhiliaoapp.musically.go` | Blocks Home (For You) and Friends feeds and fullscreen video overlays while keeping Messages/Inbox, DMs, and Profile accessible |
| **Short Videos (Surgical)** | **Snapchat Spotlight** | `com.snapchat.android` | Blocks the Spotlight tab and fullscreen Spotlight overlays while keeping Camera, Chat, Stories, Map, and direct Snaps accessible |
| **Short Videos (Surgical)** | **Facebook Reels** | `com.facebook.katana`, `com.facebook.lite` | Blocks the Reels tab and fullscreen Reels player while keeping News Feed, Groups, Marketplace, Notifications, and Profile accessible |
| **Full-App Blocking** | **Any installed app** *(including full Instagram, TikTok, Snapchat, Facebook)* | Explicit package IDs from the App Picker | Instant return to device Home (`GLOBAL_ACTION_HOME`) on launch (takes priority over surgical feed blocking when active), with local session time tracking when allowed |

### Key Features

- **Minimalist Studio UI, 7 Refined Themes & Contextual Customization (`CustomizationScreen.kt`)**: Choose between **Editorial Paper** (default), **Light Studio**, **Dark Studio**, **Sage & Cream**, **Dusty Rose**, **Ink & Ivory**, and **Espresso & Sand** with miniature UI previews (active theme featured full-width at the top), switch between FR/EN, reorder main tabs, and access contextual settings matching the tab you opened Customization from (Blocker section/card ordering, Stats filters & optional tracking while paused, or Focus section ordering).
- **Direct Section `[+]` Pickers & Quick Bulk Toggle (`BlockerTab.kt`, `BulkToggle.kt`)**: Manage visible feeds directly from the `[+]` button on **Videos & Feeds** and add or remove installed apps from the `[+]` button on **Applications**, plus a one-tap **Enable all / Disable all** bar with customizable exclusions that respects active Focus, routine, and daily-limit locks.
- **Opt-In Hidden & Deferred Notifications (`ShortBlockerNotificationListenerService.kt`, `DeferredNotificationStore.kt`, `DeferredNotificationDelivery.kt`)**: Disabled by default. When enabled in **Settings -> Blocked app notifications** (after a clear disclosure dialog), automatically hides notifications from fully blocked apps and delivers a clean local recap notification as soon as each app unlocks. Calls, alarms, active timers, ongoing/foreground notifications, navigation, media controls, system alerts, and non-blocked apps are never touched. Everything stays 100% local.
- **Bilingual FR / EN Support**: Complete localization across English defaults (`app/src/main/res/values/`) and French resources (`app/src/main/res/values-fr/`), covering the main tabs, onboarding, schedules, limits, customization, notifications, and stats.
- **3-Step Guided Onboarding (`OnboardingScreen.kt`)**: Introduces blocked feeds and apps vs preserved features, presents a clear `AccessibilityService` privacy disclosure, and provides one-tap shortcuts to App Info (for Restricted Settings) and Android Accessibility Settings.
- **Per-Day Daily Limits (`DailyQuotaPreferences.kt`, `DailyLimitSchedule.kt`)**: Set limits uniformly, by weekday/weekend, or day-by-day using quick presets or custom values (`1` to `600 min`), with discreet remaining-time mini-notifications (`SessionAlertPlanner.kt`) before expiry and automatic midnight reset.
- **Multi-App Routines & Global Pomodoro Mode (`FocusTab.kt`, `FocusSchedulePreferences.kt`)**:
  - **Multi-app routines**: Create named schedules targeting any selection of built-in video feeds or user-selected apps, specific days of the week (with Weekdays, Weekend, and Every day shortcuts), and custom time windows including midnight-crossing slots (for example `22:30 - 07:00`).
  - **Pomodoro timer**: Lock all your apps and feeds globally for `25 min`, `60 min`, or `90 min` with zero system notifications.
  - **Deterministic lock priority**: `POMODORO` -> `ROUTINE` -> `QUOTA_EXHAUSTED` -> `MANUAL`.
- **7-Day Local Multi-Metric Statistics & Detailed Insights (`StatsTab.kt`, `NerdStatsScreen.kt`, `NerdStatsCalculator.kt`)**:
  - Tracks **Blocked**, **Time**, and **Scrolls** locally over a 7-day rolling window (automatic pruning of older daily keys), with **Today** preselected by default.
  - Interactive per-app filtering with distinct monochrome bar patterns across all 5 short-video feeds, tap-to-inspect daily details, peak hour, relative last activity timestamp, per-app breakdown, and local reset under **Settings -> Statistics -> Reset**.
  - Hidden **Detailed insights** screen (accessible via long-press or repeated taps on Stats) displaying rolling 7-day 24h distribution, hourly heatmap, scroll pace, impulsivity index, weekday vs weekend daily averages, rolling trend, protection streak (with 30-min pause buffer), quota streak, estimated protected time, time share, and usage transfers.
- **Scoped Local Accessibility Architecture (`ShortBlockerAccessibilityService.kt`, `BlockerSelectors.kt`)**:
  - Prominent disclosure dialog shown before every redirect to Android Accessibility Settings (`AccessibilityDisclosureDialog`).
  - Explicit package scoping limited to built-in video apps and user-selected package IDs, with strict idle standby when blockers are paused (unless optional tracking while paused is enabled in Customization).
  - Low-overhead event handling: `35 ms` `notificationTimeout`, `550 ms` anti-loop redirect cooldown, `700 ms` scroll debounce, filtering of `ProgressBar` / `SeekBar` / text-only ticks, bounded depth-limited tree traversal, and deterministic pre-API 33 `AccessibilityNodeInfo` recycling.
  - Foreground-only session tracking with immediate flush on `ACTION_SCREEN_OFF` and re-check on `ACTION_USER_PRESENT`.

---

## Tech Stack & Architecture

- **Application ID**: `com.shortblocker.app`
- **Android SDK**: `minSdk = 26` (Android 8.0+), `targetSdk = 35`, `compileSdk = 35`
- **Language & Toolchain**: Kotlin `2.2.10` (JVM 17), Gradle `9.3.1`, Android Gradle Plugin `9.1.0`
- **UI**: Jetpack Compose (BOM `2025.10.00`) + Material 3
- **Persistence**: Local-only `SharedPreferences` (zero database, zero cloud sync, `android:allowBackup="false"`)
- **Release Optimization**: R8 minification and resource shrinking enabled (`isMinifyEnabled = true`, `isShrinkResources = true`)

### Verified Source Tree

```text
app/src/main/java/com/shortblocker/app/
├── MainActivity.kt                          # Edge-to-edge host, onboarding gate, tab navigation, dialogs
├── data/
│   ├── BlockerPreferences.kt                # Manual switches, themes, ordering, visibility, language & opt-in flags
│   ├── BlockerStatsPreferences.kt           # 7-day rolling local stats (Blocks, Time, Scrolls) & pruning
│   ├── BlockTarget.kt                       # Built-in surgical feeds and generic installed app target model
│   ├── BulkToggle.kt                        # Quick Enable all / Disable all helper with exclusions
│   ├── DailyLimitSchedule.kt                # Uniform and per-day daily limit schedule model
│   ├── DailyQuotaPreferences.kt             # Per-app daily time limits & consumed seconds tracking
│   ├── DeferredNotificationStore.kt         # Opt-in policy & local-only ephemeral deferred notification metadata
│   ├── FocusSchedulePreferences.kt          # Pomodoro timer, multi-app routines & block evaluation engine
│   ├── NerdStatsCalculator.kt               # Local 24h & 7-day detailed insights calculator
│   ├── UpdateChecker.kt                     # GitHub Releases version.json check (3 s timeout)
│   ├── UpdateCheckWorker.kt                 # Periodic 6 h WorkManager update check (network-constrained)
│   └── UpdateNotificationManager.kt         # Discreet local bilingual update notifications & deduplication
├── service/
│   ├── AccessibilityServiceUtils.kt         # Service status check & system Settings intents
│   ├── BlockerSelectors.kt                  # Target packages, surgical UI selectors, event masks & cooldowns
│   ├── DeferredNotificationDelivery.kt      # Grouped local recap notification delivery when apps unlock
│   ├── SessionAlertPlanner.kt               # Discreet remaining-time mini-notifications before limit expiry
│   ├── ShortBlockerAccessibilityService.kt  # Scoped listener, smooth redirect, session/quota & scroll tracking
│   └── ShortBlockerNotificationListenerService.kt # Opt-in local listener hiding & deferring blocked app notifications
└── ui/
    ├── AppPickerComponents.kt               # Installed apps catalog & picker dialog
    ├── BlockerTab.kt                        # Toggle cards, section [+] pickers, bulk bar, lock subtitles & footer
    ├── CustomizationScreen.kt               # Contextual customization, 7 refined themes, ordering & FR/EN selector
    ├── FocusTab.kt                          # Accordion sections for Routines, Daily Limits & Pomodoro
    ├── NerdStatsScreen.kt                   # Detailed local 24h & 7-day insights screen
    ├── OnboardingScreen.kt                  # 3-step welcome, privacy disclosure & activation flow
    ├── StatsTab.kt                          # 7-day multi-metric charts (Today preselected), filters & breakdowns
    ├── UiCommon.kt                          # Shared monochrome switches, dividers & canvas icons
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
git clone https://github.com/hleo1304/Ocrel.git
cd Ocrel
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### Tagged Releases & Cumulative Download History

Signed release APKs (`short-blocker.apk`) and update metadata (`version.json`) are built and published automatically by [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml).

To publish a new version while preserving GitHub cumulative download counts across releases without any database, create and push an annotated or lightweight semantic version tag instead of relying solely on a mutable `latest` release:

```bash
git tag v1.2.2
git push origin v1.2.2
```

Each `vX.Y.Z` tag creates its own immutable GitHub Release marked as latest (`make_latest: true`), so `releases/latest/download/short-blocker.apk` always points to the newest APK while the cumulative download badge (`/downloads/hleo1304/ocrel-focus/total`) keeps summing historical downloads across all versions.

---

## Showcase Website (Cloudflare Pages)

The official showcase website and interactive simulator are hosted on Cloudflare Pages from [`hleo1304/ocrel-web`](https://github.com/hleo1304/ocrel-web):

- **Ocrel Focus**: [`https://ocrel.pages.dev/focus/?lang=en`](https://ocrel.pages.dev/focus/?lang=en)
- **Ocrel Studio (parent portal)**: [`https://ocrel.pages.dev/?lang=en`](https://ocrel.pages.dev/?lang=en)
- **Privacy Policy**: [`https://ocrel.pages.dev/focus/privacy.html?lang=en`](https://ocrel.pages.dev/focus/privacy.html?lang=en)
- **Feedback**: [`https://ocrel.pages.dev/focus/feedback.html?lang=en`](https://ocrel.pages.dev/focus/feedback.html?lang=en)

---

## Legal, Privacy & Trademarks

- **Copyright & License**: Copyright 2026-2027 **Léo Halepidis** (`hleo1304`). All Rights Reserved. See [`LICENSE`](LICENSE). Source code is visible for inspection and the APK is provided strictly for personal, non-commercial use. Redistribution or commercial use without prior written consent is prohibited.
- **Privacy**: Ocrel Focus operates 100% locally with zero data collection, zero telemetry, and zero analytics SDKs (`INTERNET` is declared solely for read-only `version.json` checks on launch and every 6 h via WorkManager when connected, with optional local `POST_NOTIFICATIONS` once per new release). See [`PRIVACY.md`](PRIVACY.md) or the online [Privacy Policy](https://ocrel.pages.dev/focus/privacy.html?lang=en) ([Website](https://ocrel.pages.dev/focus/?lang=en)).
- **Third-Party Notices**: Open-source libraries used in this project (Kotlin, Jetpack Compose, AndroidX, Material 3, WorkManager, JUnit) are listed with their versions and licenses in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
- **Trademarks & Non-Affiliation**: Ocrel is an independent project and is **not affiliated with, endorsed by, sponsored by, or connected to**:
  - **Meta Platforms, Inc.** (Instagram, Reels, Facebook),
  - **Google LLC** (YouTube, YouTube Shorts, Android),
  - **ByteDance Ltd.** (TikTok),
  - **Snap Inc.** (Snapchat, Spotlight), or
  - **Supercell Oy** (Brawl Stars, Clash of Clans, Clash Royale).  
  All product names, logos, and brands are the property of their respective owners and are referenced solely for identification and compatibility purposes.
- **Disclaimer ("AS IS")**: This software is provided **"AS IS"**, without warranty of any kind, express or implied. Use at your own discretion.
