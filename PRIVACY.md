# Privacy Policy - Short Blocker

- **Last updated:** 2026 (v1.2.1)
- **Application ID:** `com.shortblocker.app`
- **Developer:** `hleo1304`

Short Blocker is built with a strict **privacy-by-design** and **local-first** architecture. Your personal data never leaves your device.

## 1. Zero Data Collection

Short Blocker does **not** collect, store remotely, transmit, share, or sell any personal or usage data:

- **0 data collection** - No user accounts, no advertising IDs, no device identifiers, and no browsing or viewing history exported.
- **0 telemetry or analytics** - No crash reporters, no tracking SDKs, no measurement tools, and no ads.
- **0 external servers** - Short Blocker operates no backend, cloud sync, or analytics server.

## 2. Strictly Local Use of Android `AccessibilityService`

Short Blocker uses Android's [`AccessibilityService`](app/src/main/java/com/shortblocker/app/service/ShortBlockerAccessibilityService.kt) API exclusively on-device to:

1. Detect when you open a blocked short-form video feed (**Instagram Reels**, **YouTube Shorts**, **TikTok Feed**, **Snapchat Spotlight**, or **Facebook Reels**), optional **YouTube long-form videos**, or launch **any installed Android application** that you explicitly added and enabled in full-app blocking mode (including full-app **Instagram**, **TikTok**, **Snapchat**, or **Facebook**, whether manually, by daily limit expiry, by a Focus routine, or by a Pomodoro lock).
2. Immediately redirect you away (switch to the Home or Inbox tab in-place, perform `GLOBAL_ACTION_BACK`, or return to the device Home screen via `GLOBAL_ACTION_HOME`).

Specifically:

- **Strict package and event scoping** - The service explicitly limits `serviceInfo.packageNames` to the built-in video apps (`com.instagram.android`, `com.google.android.youtube`, `com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`, `com.zhiliaoapp.musically.go`, `com.snapchat.android`, `com.facebook.katana`, `com.facebook.lite`) and the exact package IDs of applications you selected in the app picker, never a wildcard. Apps and feeds with no active manual block, routine, daily limit, or Pomodoro are unsubscribed for strict battery standby unless you explicitly enable optional tracking while paused in Customization.
- **100% local in-RAM inspection** - UI node checks are transient, performed purely in RAM, and recycled immediately (`AccessibilityNodeInfo`). **Nothing is logged, screen-recorded, persisted, or read from personal messages, passwords, banking apps, or unrelated apps.**
- **Local-only state** - Your toggle states, per-day daily limits, Focus Pomodoro/routine schedules, themes/customization settings, and 7-day local statistics are stored solely in local `SharedPreferences` on your device (`android:allowBackup="false"`).
- **Zero network inside the service** - The `AccessibilityService` itself performs **zero** network activity and transmits no data.
- **Full user control** - You can pause any app or feed inside the app or disable the `AccessibilityService` at any time in Android Settings.

## 3. Strictly Local, Opt-In Use of Android `NotificationListenerService`

Short Blocker offers an **optional feature, disabled by default**, under **Settings -> Blocked app notifications** ([`ShortBlockerNotificationListenerService.kt`](app/src/main/java/com/shortblocker/app/service/ShortBlockerNotificationListenerService.kt), [`DeferredNotificationStore.kt`](app/src/main/java/com/shortblocker/app/data/DeferredNotificationStore.kt), [`DeferredNotificationDelivery.kt`](app/src/main/java/com/shortblocker/app/service/DeferredNotificationDelivery.kt)).

- **100% opt-in with prominent disclosure** - Android's `BIND_NOTIFICATION_LISTENER_SERVICE` permission is never required to use Short Blocker. Before opening Android Notification Access settings, the app displays an explicit disclosure dialog explaining what is hidden, what is exempt, and that everything stays local. You can turn it off at any time.
- **Strict scope & safety exemptions** - Only notifications from applications currently in **full-app block mode** (manual, daily limit exhausted, active routine, or active Pomodoro) are hidden. Calls, missed calls, alarms, active timers, ongoing/foreground notifications, navigation, media transport, system/service alerts, surgical-only feeds, and non-blocked apps are **never** touched.
- **Minimal, ephemeral local metadata only** - While an app is blocked, Short Blocker stores only lightweight recap metadata in local `SharedPreferences` (`short_blocker_deferred_notifs`): package name, app label, notification count, first/last timestamp, and optionally the latest sanitized title (truncated to 60 characters). **Message bodies are never stored.** Each entry is deleted immediately as soon as the local recap notification is delivered on unlock.
- **Zero network activity** - The notification listener performs **zero** network requests and never transmits any notification data off your device.

## 4. Transparent Use of the `INTERNET` Permission (Current GitHub APK Build & Google Play Transition)

In the current standalone GitHub APK release, [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) declares `android.permission.INTERNET` for **one single purpose**:

- **Version check on launch and periodic background check (every 6 hours)** - On app launch (`LaunchedEffect(Unit)`) and via a lightweight Android `WorkManager` task ([`UpdateCheckWorker.kt`](app/src/main/java/com/shortblocker/app/data/UpdateCheckWorker.kt) / [`UpdateNotificationManager.kt`](app/src/main/java/com/shortblocker/app/data/UpdateNotificationManager.kt), every 6 hours only when the device is connected to a network), [`UpdateChecker.kt`](app/src/main/java/com/shortblocker/app/data/UpdateChecker.kt) performs a read-only `GET` request (3-second timeout) to GitHub Releases (`https://github.com/hleo1304/short-blocker/releases/latest/download/version.json`) to compare the latest `versionCode` with the installed version.
- **Zero personal data sent** - No device ID, no user data, no usage stats, and no query parameters are transmitted.
- **Discreet local notifications (`POST_NOTIFICATIONS`)** - If notification permission is granted on Android 13+, `POST_NOTIFICATIONS` is used strictly locally for: (a) a single discreet update notice per new version (tracked locally via `SharedPreferences`), and (b) local deferred notification recaps when you enable the opt-in feature described in Section 3. No push server or Firebase Cloud Messaging is used.
- **No `REQUEST_INSTALL_PACKAGES` permission** - If an update is available, tapping the update link simply opens the official GitHub Releases APK URL in your system browser via Android's standard `Intent.ACTION_VIEW`.

> **Important note for the Google Play Store build (`.aab`):**
> Before submitting Short Blocker to the Google Play Store, `UpdateChecker.kt`, `UpdateCheckWorker.kt`, `UpdateNotificationManager.kt`, WorkManager, and `<uses-permission android:name="android.permission.INTERNET" />` will be completely removed. The Play Store release will be **100% offline** with zero network permissions, and this section (along with `website/privacy.html`) must be updated accordingly before submission.

## 5. Local Data Deletion & User Control

Because no data is ever sent off your device, you retain full control at all times:

- You can reset your 7-day local statistics at any time from **Settings -> Statistics -> Reset** inside the app.
- You can disable blocked app notifications or revoke Notification Access / Accessibility permissions at any time in Android Settings.
- You can erase all local preferences, schedules, and counters by clearing app data in Android Settings or uninstalling Short Blocker.

## 6. Contact

If you have questions about this Privacy Policy or how Short Blocker handles privacy:

- **GitHub Issues:** [github.com/hleo1304/short-blocker/issues](https://github.com/hleo1304/short-blocker/issues)
- **Web feedback form:** [hleo1304.github.io/short-blocker/feedback.html](https://hleo1304.github.io/short-blocker/feedback.html)

## 7. Trademarks & Non-Affiliation

Short Blocker is an independent project and is **not affiliated with, endorsed by, sponsored by, or connected to**:

- **Meta Platforms, Inc.** (Instagram, Reels, Facebook),
- **Google LLC** (YouTube, YouTube Shorts, Android),
- **ByteDance Ltd.** (TikTok),
- **Snap Inc.** (Snapchat, Spotlight), or
- **Supercell Oy** (Brawl Stars, Clash of Clans, Clash Royale).

All product names, logos, and brands are the property of their respective owners and are referenced solely for identification and compatibility purposes.
