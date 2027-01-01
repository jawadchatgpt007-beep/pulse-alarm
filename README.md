# PulseAlarm

A clean, dark-themed Android alarm clock app designed with exact **auto-stop ring duration in seconds**, native **Samsung / system ringtone selection**, and a built-in **GitHub Releases in-app updater**.

## Features

- **Auto-Stop Ring Duration (in seconds)**
  - Set a global default in **Settings** (quick presets: `5s`, `10s`, `15s`, `30s`, `60s`, or any custom value from `3` to `600` seconds).
  - Override ring duration per alarm when adding or editing an alarm.
  - Even if you do not turn off the alarm, it **automatically stops ringing** and releases vibration/wake locks as soon as the configured seconds finish.
  - Shows a live countdown badge (`Auto-stops in 14s`) and progress bar on the lock-screen alarm view.

- **Notification with Stop & Snooze Buttons**
  - When ringing, a high-priority notification displays the live countdown (`Ringing — auto-stops in 14s`) with both **Stop Alarm** and **Snooze** buttons directly in the notification shade.
  - **Custom Snooze Duration (Seconds or Minutes)**: choose **Seconds** (`3–3600s`) or **Minutes** (`1–60 min`) globally in Settings or individually per alarm, with quick chips (`10s`, `30s`, `1m`, `5m`, `10m`).

- **Samsung & System Default Ringtone Picker**
  - Browse all device Alarm and Ringtone sounds (including Samsung default ringtones on Galaxy devices) right inside the app with instant Play/Stop preview.
  - Also includes a one-tap button to open the native Android / Samsung system ringtone picker (`ACTION_RINGTONE_PICKER`).

- **In-App Update Button (Settings)**
  - Go to **Settings → App Updates → Check for Updates**.
  - Checks the latest GitHub Release for `jawadchatgpt007-beep/pulse-alarm`.
  - Downloads the new `.apk` directly inside the app with a progress bar and launches the Android package installer.

- **Reliable Exact Alarms**
  - Uses `AlarmManager.setAlarmClock(...)` for accurate lock-screen wake-ups even under Doze mode.
  - Reschedules alarms automatically after reboot, time/timezone changes, and app updates.
  - Includes a **Test Alarm Right Now** button in Settings to verify your ringtone and auto-stop timer immediately.

## Download & Install

1. Open the [Releases](https://github.com/jawadchatgpt007-beep/pulse-alarm/releases) page.
2. Download the latest `PulseAlarm-v*.apk`.
3. Install it on your Android phone (allow installing from your browser/file manager if prompted).
4. For future updates, simply tap **Settings → Check for Updates** inside the app!

## Build Locally

```bash
gradle assembleRelease
```

The signed APK is generated at `app/build/outputs/apk/release/app-release.apk`.
