# Privacy Policy - Ocrel Focus

- **Last updated:** 2027 (v1.2.3 - Google Play edition)
- **Application ID:** `com.shortblocker.app`
- **Creator:** Leo Halepidis ([ocrel.pages.dev](https://ocrel.pages.dev/))

Ocrel Focus is built with a strict **privacy-by-design**, **local-first**, and **100% offline** architecture. Your personal data never leaves your device.

## 1. Zero Data Collection and 100% Offline Operation

Ocrel Focus does **not** declare `android.permission.INTERNET` and cannot send or receive data over the network:

- **0 network permissions** - No `INTERNET` permission, no remote update check, no backend, and no cloud sync.
- **0 data collection** - No user accounts, no advertising IDs, no device identifiers, and no browsing or viewing history exported.
- **0 telemetry or analytics** - No crash reporters, no tracking SDKs, no measurement tools, and no ads.

## 2. Strictly Local Use of Android `AccessibilityService`

Ocrel Focus uses Android's [`AccessibilityService`](app/src/main/java/com/shortblocker/app/service/ShortBlockerAccessibilityService.kt) API exclusively on-device to:

1. Detect when you open a blocked short-form video feed (**Instagram Reels**, **YouTube Shorts**, **TikTok Feed**, **Snapchat Spotlight**, or **Facebook Reels**), optional **YouTube long-form videos**, or launch **any installed Android application** that you explicitly added and enabled in full-app blocking mode (including full-app **Instagram**, **TikTok**, **Snapchat**, or **Facebook**, whether manually, by daily limit expiry, by a Focus routine, or by a Pomodoro lock).
2. Immediately redirect you away (switch to the Home or Inbox tab in-place, perform `GLOBAL_ACTION_BACK`, or return to the device Home screen via `GLOBAL_ACTION_HOME`).

Specifically:

- **Strict package and event scoping** - The service explicitly limits `serviceInfo.packageNames` to the built-in video apps (`com.instagram.android`, `com.google.android.youtube`, `com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`, `com.zhiliaoapp.musically.go`, `com.snapchat.android`, `com.facebook.katana`, `com.facebook.lite`) and the exact package IDs of applications you selected in the app picker, never a wildcard. Apps and feeds with no active manual block, routine, daily limit, or Pomodoro are unsubscribed for strict battery standby unless you explicitly enable optional tracking while paused in Settings > Local data.
- **100% local in-RAM inspection** - UI node checks are transient, performed purely in RAM, and recycled immediately (`AccessibilityNodeInfo`). **Nothing is logged, screen-recorded, persisted, or read from personal messages, passwords, banking apps, or unrelated apps.**
- **Local-only state** - Your toggle states, per-day daily limits, Focus Pomodoro/routine schedules, themes/display settings, and 7-day local statistics are stored solely in local `SharedPreferences` on your device (`android:allowBackup="false"`).
- **Full user control** - You can pause any app or feed inside the app or disable the `AccessibilityService` at any time in Android Settings.

## 3. Strictly Local, Opt-In Use of Android `NotificationListenerService`

Ocrel Focus offers an **optional feature, disabled by default**, under **Settings > General > Blocked app notifications** ([`ShortBlockerNotificationListenerService.kt`](app/src/main/java/com/shortblocker/app/service/ShortBlockerNotificationListenerService.kt), [`DeferredNotificationStore.kt`](app/src/main/java/com/shortblocker/app/data/DeferredNotificationStore.kt), [`DeferredNotificationDelivery.kt`](app/src/main/java/com/shortblocker/app/service/DeferredNotificationDelivery.kt)).

- **100% opt-in with prominent disclosure** - Android's `BIND_NOTIFICATION_LISTENER_SERVICE` permission is never required to use Ocrel Focus. Before opening Android Notification Access settings, the app displays an explicit disclosure dialog explaining what is hidden, what is exempt, and that everything stays local. You can turn it off at any time.
- **Strict scope and safety exemptions** - Only notifications from applications currently in **full-app block mode** (manual, daily limit exhausted, active routine, or active Pomodoro) are hidden. Calls, missed calls, alarms, active timers, ongoing/foreground notifications, navigation, media transport, system/service alerts, targeted feed blockers, and non-blocked apps are **never** touched.
- **Minimal, ephemeral local metadata only** - While an app is blocked, Ocrel Focus stores only lightweight recap metadata in local `SharedPreferences` (`short_blocker_deferred_notifs`): package name, app label, notification count, first/last timestamp, and optionally the latest sanitized title (truncated to 60 characters). **Message bodies are never stored.** Each entry is deleted immediately as soon as the local recap notification is delivered on unlock.
- **Local notifications (`POST_NOTIFICATIONS`)** - On Android 13+, `POST_NOTIFICATIONS` is requested only if you enable this opt-in feature and is used strictly locally to post the deferred notification recap when a blocked app unlocks. No push server or Firebase Cloud Messaging is used.

## 4. Local Data Deletion and User Control

Because no data is ever sent off your device, you retain full control at all times:

- You can reset your 7-day local statistics at any time from **Settings > Local data > Reset statistics** inside the app.
- You can disable blocked app notifications or revoke Notification Access / Accessibility permissions at any time in Android Settings.
- You can erase all local preferences, schedules, and counters by clearing app data in Android Settings or uninstalling Ocrel Focus.

## 5. Contact

If you have questions about this Privacy Policy or how Ocrel Focus handles privacy:

- **GitHub Issues:** [github.com/hleo1304/ocrel-focus/issues](https://github.com/hleo1304/ocrel-focus/issues)
- **Web feedback form:** [ocrel.pages.dev/focus/feedback.html](https://ocrel.pages.dev/focus/feedback.html)
- **Online Privacy Policy:** [ocrel.pages.dev/focus/privacy.html](https://ocrel.pages.dev/focus/privacy.html)

## 6. Trademarks and Non-Affiliation

Ocrel Focus is an independent project by Leo Halepidis and is **not affiliated with, endorsed by, sponsored by, or connected to**:

- **Meta Platforms, Inc.** (Instagram, Reels, Facebook),
- **Google LLC** (YouTube, YouTube Shorts, Android),
- **ByteDance Ltd.** (TikTok),
- **Snap Inc.** (Snapchat, Spotlight), or
- **Supercell Oy** (Brawl Stars, Clash of Clans, Clash Royale).

All product names, logos, and brands are the property of their respective owners and are referenced solely for identification and compatibility purposes.
