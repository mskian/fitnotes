# Changelog

All notable changes to **fitnotes** are documented in this file.

## [1.4.2] - 2026-12-15

- Fixed battery information retrieval on New Fitbit Air firmware.
- Migrated the battery CoAP endpoint from `/md/606` to `/device/info`.
- Retained the existing vibration and reminder protocol.

## [1.4.1] - 2026-12-14

- Fixed Fitbit Air connection and reminder failures caused by premature CoAP request timeouts.
- Increased the request timeout from 3 to 10 seconds to improve battery retrieval and vibration reliability.

## [1.4.0] - 2026-12-14

- Added support for Android 13 through Android 16.
- Synchronized BLE protocol improvements from AirBuzz v0.9.25.
- Updated Fitbit Air connection, handshake, recovery and hand-off logic.
- Updated battery, haptics and link-status handling.
- Updated Golden Gate integration and TLS key-resolver patches.
- Improved BLE command timeout handling.
- Retained 16 KB native memory page alignment configuration.
- Suppressed upstream native C/C++ compiler warnings.
- Updated third-party attribution and licensing information.
- General stability and compatibility improvements.

## [1.3.2] - 2026-11-28

### Fixed
- Fixed an issue where scheduled note reminders only posted a phone notification and did not vibrate the Fitbit Air when the **Alarms & reminders** (`SCHEDULE_EXACT_ALARM`) permission was turned off.
- Fixed active reminders silently dropping after **Alarms & reminders** is toggled in Android Settings by automatically rescheduling enabled notes on app launch and when returning to the About screen.

### Added
- Added `FitbitAlertJobService` (expedited `JobService` with immediate deadline fallback) to deliver Fitbit Air BLE vibrations reliably even when Android 12–16 blocks background foreground-service starts on inexact alarms.
- Added `FitbitAlertDelivery` with a shared `Mutex` and `NonCancellable` disconnect cleanup to serialize simultaneous reminders and prevent Golden Gate BLE collisions.
- Added a `goAsync()` safety fallback in `NoteReminderReceiver` with an 8-second BLE timeout if both Foreground Service and JobScheduler fail.

### Changed
- Bumped `versionCode` to `10` and `versionName` to `1.3.2`.
- Registered `FitbitAlertJobService` in `AndroidManifest.xml` (`BIND_JOB_SERVICE`) and added an R8 keep rule in `proguard-rules.pro`.

## [1.3.1] - 2026-11-28

### Added
- Direct Fitbit Air physical wrist vibrations (1, 2, or 3 buzzes by priority) via Fitbit Golden Gate BLE (`libgg.so` + `libxp.so`) with clean Google Health hand-off.
- Live Fitbit Air battery percentage and charging indicator on the Home screen.
- Flexible note scheduling (**Daily**, **Specific Days**, and **Custom Date**), paginated note cards, **Buzz Fitbit Air**, and **Test Notification** tools.
- Material 3 Expressive UI with System, Light, Dark, AMOLED Black, and softened Material You wallpaper themes.
- 100% offline architecture with zero `INTERNET` permission, parameterized SQLite storage, and hidden MAC addresses.

