# oledoro — Google Play Store Listing & Compliance Copy

## 1. Store Listing Text

### App Name (max 30 chars)
`oledoro — Focus Timer` *(21 chars — avoids "Pomodoro" trademark flags in title; safe fallback if needed: `oledoro`)*

### Short Description (max 80 chars)
`Minimalist OLED Pomodoro timer with Gruvbox themes, dimming & local study stats.` *(79 chars)*

### Full Description (max 4000 chars)
```
oledoro is a minimalist, battery-saving Pomodoro and focus timer crafted for OLED displays.

Designed with a true #000000 black background, anti-burn-in pixel shifting, and warm Gruvbox accent colors, oledoro keeps your screen easy on the eyes and easy on battery during long study or work sessions.

KEY FEATURES
• True OLED Black (#000000): Turns off black subpixels completely for minimal power draw.
• Anti-Burn-In Shift: Subtle periodic pixel displacement protects OLED panels during long sessions.
• Auto Lightbulb Dimming: Automatically dims the display when a session starts and restores brightness when it finishes, with an adjustable dim level (1–50%).
• Live Lock Screen & Notification Controls: Track remaining time with Android's native chronometer and pause, resume, skip, or reset directly from the notification shade.
• Customizable Gruvbox Palette: Choose independent Gruvbox accent colors for Focus, Break, and Overtime timers.
• Flexible Intervals: Configure focus length, short break, long break, and rounds per long break.
• Local Study Stats & Charts: Slide up [ your stats ] to view daily focus and break trends.
• Editable Session Logs: Open the left session drawer to review, adjust durations, or delete logged sessions.
• 100% Private & Offline: No accounts, no ads, no analytics, and no internet permission. All stats and preferences stay on your device.
```

### Tags / Category
- **App category:** Productivity
- **Tags:** Pomodoro, Focus timer, Study timer, Minimalist, Productivity

---

## 2. Permissions & Play Console Declarations

### Foreground Service (`FOREGROUND_SERVICE_SPECIAL_USE`, subtype: `pomodoro_timer`)
Use this text in **App content → Foreground service permissions**, and attach a short screen recording showing the timer starting and displaying the live notification card:

> **Why the app needs `FOREGROUND_SERVICE_SPECIAL_USE`:**
> oledoro is a user-initiated Pomodoro focus and break timer. When the user taps Start, `TimerForegroundService` runs with `specialUse` (`pomodoro_timer`) to maintain an ongoing, non-intrusive countdown notification with live Play/Pause, Next Phase, and Reset controls so the user can monitor and control their active focus or break session from the lock screen and notification shade even when the screen is off or the app is in the background. The service stops automatically when the user resets or closes the task.

### Exact Alarms (`SCHEDULE_EXACT_ALARM`)
- `USE_EXACT_ALARM` has been removed from `AndroidManifest.xml` to avoid restricted-permission rejection.
- `SCHEDULE_EXACT_ALARM` is used optionally on Android 12+ when granted by the user, with automatic fallback to `AlarmManager.setAndAllowWhileIdle(...)` when not granted.

---

## 3. App Content Forms

- **Privacy Policy URL:** `https://github.com/lolerco/oledoro/blob/main/PRIVACY_POLICY.md` *(or GitHub Pages URL if enabled)*
- **Data Safety:**
  - Does your app collect or share any of the required user data types? **No**
  - *(All preferences, stats, and session logs stay in local `SharedPreferences`; `INTERNET` permission is not declared.)*
- **Ads:** **No, my app does not contain ads**
- **Target Audience:** **18 and over** *(or 13+ / general productivity — avoid selecting under-13 children to skip Families policy review)*
- **Content Rating (IARC):** Complete questionnaire selecting **Utility / Productivity**, no violence, no UGC, no location/data sharing → **Everyone / PEGI 3**
- **Government Apps / Financial Features / News:** **No**

---

## 4. Generated Graphic Assets (`play-store/assets/`)

- `icon-512.png` — 512×512 PNG app icon
- `feature-graphic-1024x500.png` — 1024×500 PNG feature graphic
- `screenshot-1-timer.png` — 1080×2400 phone screenshot (Focus timer)
- `screenshot-2-stats.png` — 1080×2400 phone screenshot (Study stats sheet)
- `screenshot-3-logs.png` — 1080×2400 phone screenshot (Session logs drawer)
- `screenshot-4-settings.png` — 1080×2400 phone screenshot (Settings & Gruvbox colors)
