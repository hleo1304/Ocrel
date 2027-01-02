# Security Policy

## Supported Versions

Security fixes are provided for the latest release of **Ocrel Focus** (`com.shortblocker.app`).

| Version | Supported |
| :--- | :--- |
| `1.2.x` | Yes |
| `< 1.2.0` | No |

## Reporting a Vulnerability

If you discover a security or privacy issue in Ocrel Focus, please report it responsibly and do not disclose it publicly until it has been reviewed and addressed.

- **Preferred channel:** Open a private vulnerability report via [GitHub Security Advisories](https://github.com/hleo1304/ocrel-focus/security/advisories/new).
- **Non-sensitive questions or bugs:** Use [GitHub Issues](https://github.com/hleo1304/ocrel-focus/issues) or the [web feedback form](https://ocrel.pages.dev/focus/feedback.html).

When reporting an issue, please include:
- A clear description of the vulnerability and potential impact.
- Step-by-step reproduction instructions (Android version, device model, and app version).
- Any relevant proof-of-concept details or suggested mitigations.

Reports are acknowledged as promptly as possible (typically within 5 business days), and confirmed issues are prioritized for the next release.

## Security and Privacy Design

Ocrel Focus is engineered to minimize attack surface:
- **100% offline:** The Google Play release declares zero network permissions (`INTERNET` is absent) and embeds zero third-party analytics, advertising, or networking SDKs.
- **Scoped `AccessibilityService`:** Explicitly restricted to built-in video apps and user-selected package IDs; all UI tree inspection happens transiently in memory without logging or persistence.
- **Opt-in `NotificationListenerService`:** Disabled by default, gated by explicit user disclosure, strictly limited to currently blocked full applications, and exempts calls, alarms, ongoing notifications, and system alerts. Message bodies are never stored.
- **Local storage hardening:** `android:allowBackup="false"` is enforced in `AndroidManifest.xml`, and release builds enable R8 code minification and resource shrinking.
