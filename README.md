# fitnotes

[![Build & Test](https://github.com/mskian/fitnotes/actions/workflows/build-test.yml/badge.svg)](https://github.com/mskian/fitnotes/actions/workflows/build-test.yml)  

An offline, privacy-first Android notes and reminder companion built for the **Google Fitbit Air**. Write quick notes, schedule reminders (**Daily**, **Specific Days**, or **Custom Date**), and trigger real physical wrist vibrations (1, 2, or 3 buzzes by priority) over Bluetooth Low Energy—with zero internet permission, no cloud accounts, and no ads.

**Android 13–16 (API 33–36).**

**ARM64-only build (arm64-v8a) Support only it won't install on old 32-bit (armeabi-v7a) phones or x86 emulators and it Covers almost all modern Android phones**  

> **Important Note:** With the help of **Gemini AI**, I personally built this app for my personal usage and tested it on a **Motorola Edge 50 Neo**. If you want to use it, download the Signed APK from the **Releases** page. If you run into any bugs or vibration issues on your device, please open an issue with the error message and activity logs.

---

## Screenshots

| Home | Notes | Manage Notes | Permissions and Themes |
| :--: | :--: | :--: | :--: |
| <img src="screenshots/1.jpg" width="200" alt="Home"> | <img src="screenshots/2.jpg" width="200" alt="Notes"> | <img src="screenshots/3.jpg" width="200" alt="Manage Notes"> | <img src="screenshots/4.jpg" width="200" alt="Permissions and Themes"> |

---

## Tested Hardware

* **Phone:** Motorola Edge 50 Neo (Android)
* **Wearable:** Google Fitbit Air (paired via Google Health)

---

## Inspiration & Credits

This project was inspired by [**AirBuzz**](https://github.com/davort/airbuzz) by Davor Tomic (Misek AB), updated from AirBuzz 0.9.25, and builds upon open-source protocol research and libraries from:

* [**davort/airbuzz**](https://github.com/davort/airbuzz) — Inspiration and Android Golden Gate connection/hand-off architecture (`AirBand`, `AirHaptics`, `AirBattery`, `AirLinkStatus`, and `Stack.kt` key-resolver patch)
* [**Google-Health-API/golden-gate**](https://github.com/Google-Health-API/golden-gate) — Fitbit's open-source C/JNI Bluetooth LE networking stack (`libgg.so` + `libxp.so`, with `lwIP` and `mbedTLS`)
* [**ThoreKoritzius/fitbit-air**](https://github.com/ThoreKoritzius/fitbit-air) — MIT-licensed reverse-engineering of Fitbit Air's CoAP `/settings` haptic endpoint and `/md/606` battery endpoint

See [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) and the [`licenses/`](licenses/) directory for full attribution and license texts.

---

## Features

* **Direct Fitbit Air Wrist Vibrations:** Sends 1 (Low), 2 (Medium), or 3 (High) physical buzzes directly to your Fitbit Air—no phone vibration fallback.
* **Live Battery Status:** Displays your Fitbit Air's battery percentage and charging status on the Home screen when connected, with manual refresh.
* **Flexible Note Reminders:** Schedule alerts **Daily**, on selected **Days of the Week**, or on a one-time **Custom Date** with a Material 3 date & time picker.
* **Clean Paginated Notes:** 1-note-per-page card layout with smooth transitions, inline edit/delete, and instant **Buzz Now** testing.
* **Test Tools:** Built-in **Buzz Fitbit Air** and **Test Notification** buttons with permission checks and an in-app **Recent Activity** log.
* **Material 3 Expressive UI:** Supports System, Light, Dark, AMOLED Black, and softened Material You wallpaper colors.
* **100% Offline:** Zero `INTERNET` permission, no cloud sync, no trackers, and no analytics.

---

## How Fitbit Air Physical Vibration Works

The Fitbit Air does not expose a standard Bluetooth Immediate Alert Service (`0x1802`). Instead, it communicates over Fitbit's open-source **Golden Gate** protocol stack layered on top of Bluetooth Low Energy (BLE).

`fitnotes` compiles [`Google-Health-API/golden-gate`](https://github.com/Google-Health-API/golden-gate) directly into two ARM64 native libraries (`libgg.so` and `libxp.so`, 16 KB page-aligned for Android 15/16) in the `:goldengate` module and runs the following sequence:

1. **Connect to Tracker GATT Service:** Connects over BLE to the already-paired Fitbit Air (`abbaff00-e56a-484c-b832-8b17cf6cbfe8`, TX `abbaff01`, RX `abbaff02`) without re-pairing or breaking Google Health.
2. **Wait for Quiet Channel:** Listens briefly on `RX` until any active Google Health sync burst settles so it does not interrupt syncing.
3. **Golden Gate Transport & DTLS 1.2 Handshake:** Brings up `DtlsSocketNetifGattlink` (Gattlink → lwIP IPv4/UDP → mbedTLS DTLS 1.2). When the band initially offers its private key (`-10601`), the stack stays open so the band falls back to its public `BOOTSTRAP` PSK and establishes a local CoAP session.
4. **Trigger Physical Haptics via CoAP `/settings`:** Reads the band's current haptic strength (`PUT /settings`, payload `0x0A 0x01 0x01`), then writes the opposite strength (`2` = Low, `3` = High) followed immediately by the original strength (`POST /settings`). Applying the setting physically fires the wrist motor while keeping your saved alarm strength unchanged.
5. **Read Battery (on Connect / Refresh):** Queries CoAP `GET /md/606` and decodes protobuf fields 13 (battery %), 10 (charging state), and 12 (millivolts).
6. **Clean Google Health Hand-Off:** Restarts the stack with `RefusingKeyResolver` (which rejects all PSKs) so the band resets its Gattlink session and Google Health resumes background syncing cleanly.

---

## Usage

1. Pair your **Fitbit Air** with the **Google Health** app on your Android phone first.
2. Install the APK from the **Releases** page (or build from source below).
3. Open **fitnotes**, grant **Nearby Devices** and **Notifications** permissions when prompted.
4. Tap **Connect Fitbit** on the Home screen to verify the connection and view your band's battery level.
5. Use **Buzz Fitbit Air** or **Test Notification** to confirm alerts work on your device.
6. Switch to **Notes**, tap **New Note**, set your reminder schedule (**Daily**, **Days**, or **Custom Date**), pick a vibration priority (`1x`, `2x`, or `3x`), and save.

---

## Building from Source & Submodule Setup

### Prerequisites

* **JDK 21** (Temurin / OpenJDK)
* **Android SDK Platform 36** & **Build-Tools 36.0.0**
* **Android NDK `27.2.12479018`**
* **CMake `3.22.1`**
* **Gradle `9.6.0`** (or Android Studio)
* **Git**

### 1. Clone with Submodules

`fitnotes` uses [`Google-Health-API/golden-gate`](https://github.com/Google-Health-API/golden-gate) as a Git submodule at `third_party/golden-gate`, which itself depends on `external/lwip` and `external/mbedtls`:

```bash
git clone --recurse-submodules https://github.com/<your-username>/fitnotes.git
cd fitnotes
git -C third_party/golden-gate submodule update --init --depth 1 external/lwip external/mbedtls
```

If you already cloned the repository without `--recurse-submodules`, run:

```bash
git submodule update --init --depth 1 third_party/golden-gate
git -C third_party/golden-gate submodule update --init --depth 1 external/lwip external/mbedtls
```

### 2. First-Time Repository Maintainer Setup (Adding the Submodule)

If you are initializing this repository from the source archive for the first time on GitHub, register the submodule before your first push:

```bash
git init
git submodule add https://github.com/Google-Health-API/golden-gate third_party/golden-gate
git -C third_party/golden-gate submodule update --init --depth 1 external/lwip external/mbedtls
```

### 3. Build & Test Locally

```bash
gradle :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk` (bundled with `lib/arm64-v8a/libgg.so` and `lib/arm64-v8a/libxp.so`).

---

## Privacy & Security

* **Privacy Policy:** See [`PRIVACY.md`](PRIVACY.md). `fitnotes` has no `INTERNET` permission, collects zero data, and stores everything locally on your device.
* **Security Policy:** See [`SECURITY.md`](SECURITY.md). Includes parameterized SQLite queries with `PRAGMA secure_delete = ON`, `allowBackup="false"`, `usesCleartextTraffic="false"`, hidden MAC addresses in the UI, and R8 minification for release builds.

---

## About AI Assistance

This app was designed, iterated, and debugged collaboratively with **Gemini AI** for personal daily use. All features, BLE Golden Gate vibration flows, UI layouts, and reminder schedules were tested on real hardware (**Motorola Edge 50 Neo** + **Google Fitbit Air**).

---

## Disclaimer

`fitnotes` is an independent open-source companion app and is not affiliated with, endorsed by, or sponsored by Google or Fitbit.

## LICENSE

GNU GENERAL PUBLIC LICENSE [`GNU General Public License v3.0`](https://github.com/mskian/fitnotes/blob/main/LICENSE)  

