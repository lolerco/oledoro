# Privacy Policy for oledoro

**Last updated:** December 18, 2026  
**Developer:** lolerco  
**Package ID:** `com.lolerco.oledoro`  
**Source code:** <https://github.com/lolerco/oledoro>

## 1. Overview

oledoro is an offline, minimalist focus and Pomodoro timer designed for OLED displays. Your privacy is respected by design: **oledoro does not collect, store remotely, share, or sell any personal or usage data.**

## 2. Data Collection & Sharing

- **Personal data collected:** None.
- **Data shared with third parties:** None.
- **Analytics, crash reporting, or advertising SDKs:** None.
- **Network access:** oledoro does not request the `INTERNET` permission and makes no network connections.

## 3. Local On-Device Storage

All app state—including timer preferences, color choices, daily focus/break totals, and editable session logs—is stored exclusively on your device using Android's private `SharedPreferences`.

You can edit or delete individual session logs directly inside the app, clear all stored data via Android **Settings → Apps → oledoro → Storage → Clear data**, or remove everything by uninstalling the app.

## 4. Permissions Used

- **`POST_NOTIFICATIONS`**: Displays ongoing timer controls and phase-completion alerts.
- **`FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE`**: Keeps the active timer accurate and visible in your notification shade while the app is in the background.
- **`SCHEDULE_EXACT_ALARM`**: Fires phase-completion alerts on time when exact alarm permission is granted by the user (falls back cleanly when not granted).
- **`WAKE_LOCK` & `VIBRATE`**: Wakes/alerts on timer completion with optional vibration.

None of these permissions are used to collect or transmit data off your device.

## 5. Children's Privacy

oledoro does not collect personal information from anyone, including children under 13 (or the applicable age in your region).

## 6. Changes & Contact

If this policy changes in a future version, updates will be published in this file. For questions, open an issue at <https://github.com/lolerco/oledoro/issues>.
