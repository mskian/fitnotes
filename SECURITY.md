# Security Policy

## Security Architecture

`fitnotes` follows strict data-minimization and defensive Android practices:

* **Offline by Design:** Zero `INTERNET` permission and `android:usesCleartextTraffic="false"`.
* **Minimal Permissions:** Only `BLUETOOTH_CONNECT` (no `BLUETOOTH_SCAN`, no location, no `VIBRATE`) plus local notification/alarm permissions required for reminders.
* **Hardened Local Storage:**
  * Parameterized SQLite queries via `ContentValues` and bound selection arguments (no raw string-concatenated SQL).
  * `PRAGMA secure_delete = ON` and `VACUUM` on full data clear.
  * `android:allowBackup="false"` with restrictive `backup_rules.xml` and `data_extraction_rules.xml`.
* **Input Sanitization:** Note titles, details, and device names are sanitized against control characters, zero-width/bidi overrides, and unsafe markup (`InputValidator.kt`).
* **Local Encrypted BLE Transport:** Communicates with the Fitbit Air over Fitbit's native Golden Gate stack using mbedTLS DTLS 1.2 directly over Bluetooth LE.
* **Release Hardening:** Release builds enable R8 minification, resource shrinking, and obfuscation while keeping required JNI bindings intact.

## Reporting a Vulnerability

If you discover a security issue in `fitnotes`, please avoid posting sensitive exploit details in public comments. Open a private security advisory on GitHub (under the repository's **Security → Advisories** tab) or open an issue describing the impact and reproduction steps.

Please include:
* Device model and Android version
* App version
* Clear steps to reproduce the issue and any relevant logs
