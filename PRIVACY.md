# Privacy Policy

**fitnotes** is built to work **100% offline** on your Android device.

## Data Collection

* **No Internet Access:** `fitnotes` does not request the `android.permission.INTERNET` permission. It cannot send or receive data over the internet.
* **No Accounts or Cloud Sync:** No sign-in, cloud backup, analytics, crash reporting, or advertising SDKs are included.
* **Local Storage Only:** Your notes, reminder schedules, theme preferences, and paired Fitbit device link are stored strictly in private on-device storage (`SQLite` and `SharedPreferences`) with Android cloud backup disabled (`android:allowBackup="false"`).
* **Privacy-Friendly UI:** Your Fitbit Air's Bluetooth MAC address is never displayed on screen.

## Permissions Used

| Permission | Purpose |
| :--- | :--- |
| `BLUETOOTH_CONNECT` (Android 12+) / `BLUETOOTH` (Android 11 and below) | Connect locally to your already-paired Fitbit Air to send wrist vibrations and read battery level. |
| `POST_NOTIFICATIONS` | Display scheduled note reminders and test notifications. |
| `SCHEDULE_EXACT_ALARM` | Fire scheduled note reminders on time. |
| `RECEIVE_BOOT_COMPLETED` | Automatically reschedule active note reminders after a phone restart. |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Briefly hold a foreground service while delivering a scheduled Bluetooth vibration to your band. |

No location, camera, microphone, contacts, or storage permissions are requested.

## Data Deletion

* Deleting a note removes it from the local SQLite database with `PRAGMA secure_delete = ON` (overwriting freed space).
* Using **About → Clear All Data** permanently deletes all notes, cancels all scheduled reminders, unlinks your band, resets preferences, and runs `VACUUM` on the database.
* Uninstalling the app removes all app data from your device.
