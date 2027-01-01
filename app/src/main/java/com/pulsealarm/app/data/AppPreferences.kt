package com.pulsealarm.app.data

import android.content.Context
import android.content.SharedPreferences

class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var defaultRingDurationSeconds: Int
        get() = prefs.getInt(KEY_DEFAULT_RING_SECONDS, 15).coerceIn(MIN_RING_SECONDS, MAX_RING_SECONDS)
        set(value) {
            prefs.edit().putInt(KEY_DEFAULT_RING_SECONDS, value.coerceIn(MIN_RING_SECONDS, MAX_RING_SECONDS)).apply()
        }

    var defaultRingtoneUri: String?
        get() = prefs.getString(KEY_DEFAULT_RINGTONE_URI, null)
        set(value) {
            prefs.edit().putString(KEY_DEFAULT_RINGTONE_URI, value).apply()
        }

    var defaultRingtoneTitle: String
        get() = prefs.getString(KEY_DEFAULT_RINGTONE_TITLE, "System Default Alarm") ?: "System Default Alarm"
        set(value) {
            prefs.edit().putString(KEY_DEFAULT_RINGTONE_TITLE, value).apply()
        }

    var defaultVibrate: Boolean
        get() = prefs.getBoolean(KEY_DEFAULT_VIBRATE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_DEFAULT_VIBRATE, value).apply()
        }

    var defaultSnoozeSeconds: Int
        get() = prefs.getInt(KEY_DEFAULT_SNOOZE_SEC, 300).coerceIn(MIN_SNOOZE_SECONDS, MAX_SNOOZE_SECONDS)
        set(value) {
            prefs.edit().putInt(KEY_DEFAULT_SNOOZE_SEC, value.coerceIn(MIN_SNOOZE_SECONDS, MAX_SNOOZE_SECONDS)).apply()
        }

    var lastCheckedVersion: String?
        get() = prefs.getString(KEY_LAST_CHECKED_VERSION, null)
        set(value) {
            prefs.edit().putString(KEY_LAST_CHECKED_VERSION, value).apply()
        }

    fun nextAlarmId(): Int {
        val next = prefs.getInt(KEY_NEXT_ID, 100)
        prefs.edit().putInt(KEY_NEXT_ID, next + 1).apply()
        return next
    }

    companion object {
        private const val PREFS_NAME = "pulse_alarm_prefs"
        private const val KEY_DEFAULT_RING_SECONDS = "default_ring_seconds"
        private const val KEY_DEFAULT_RINGTONE_URI = "default_ringtone_uri"
        private const val KEY_DEFAULT_RINGTONE_TITLE = "default_ringtone_title"
        private const val KEY_DEFAULT_VIBRATE = "default_vibrate"
        private const val KEY_DEFAULT_SNOOZE_SEC = "default_snooze_sec"
        private const val KEY_LAST_CHECKED_VERSION = "last_checked_version"
        private const val KEY_NEXT_ID = "next_alarm_id"

        const val MIN_RING_SECONDS = 3
        const val MAX_RING_SECONDS = 600
        const val MIN_SNOOZE_SECONDS = 3
        const val MAX_SNOOZE_SECONDS = 3600
    }
}
