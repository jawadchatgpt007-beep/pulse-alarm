package com.pulsealarm.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.pulsealarm.app.data.AlarmRepository
import com.pulsealarm.app.data.AppPreferences

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TRIGGER_ALARM -> handleTrigger(context, intent)
            ACTION_STOP_ALARM -> {
                val stopIntent = Intent(context, AlarmRingingService::class.java).apply {
                    action = AlarmRingingService.ACTION_STOP
                }
                context.startService(stopIntent)
            }
        }
    }

    private fun handleTrigger(context: Context, intent: Intent) {
        val alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
        val isTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false)
        val prefs = AppPreferences(context)
        val repo = AlarmRepository(context)

        val label: String
        val durationSeconds: Int
        val ringtoneUri: String?
        val vibrate: Boolean
        val soundEnabled: Boolean
        val snoozeEnabled: Boolean
        val snoozeSeconds: Int
        val noteText: String

        if (isTest) {
            label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: "Test Alarm"
            durationSeconds = intent.getIntExtra(
                AlarmScheduler.EXTRA_DURATION_SECONDS,
                prefs.defaultRingDurationSeconds
            )
            ringtoneUri = intent.getStringExtra(AlarmScheduler.EXTRA_RINGTONE_URI)
                ?: prefs.defaultRingtoneUri
            vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, prefs.defaultVibrate)
            soundEnabled = intent.getBooleanExtra(AlarmScheduler.EXTRA_SOUND_ENABLED, true)
            snoozeEnabled = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE_ENABLED, true)
            snoozeSeconds = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_SECONDS, prefs.defaultSnoozeSeconds)
            noteText = intent.getStringExtra(AlarmScheduler.EXTRA_NOTE_TEXT) ?: ""
        } else {
            val alarm = repo.getById(alarmId) ?: return
            label = alarm.label.ifBlank { if (alarm.isNote) "Note" else "Alarm" }
            durationSeconds = alarm.ringDurationSeconds ?: prefs.defaultRingDurationSeconds
            ringtoneUri = alarm.ringtoneUri ?: prefs.defaultRingtoneUri
            vibrate = alarm.vibrate
            soundEnabled = alarm.soundEnabled
            snoozeEnabled = alarm.snoozeEnabled
            snoozeSeconds = alarm.snoozeSeconds
            noteText = if (alarm.isNote) alarm.noteText.trim() else ""

            if (alarm.repeatDays.isEmpty()) {
                // One-time alarm/note: turn off after firing
                repo.setEnabled(alarm.id, false)
            } else {
                // Repeating alarm/note: schedule the next occurrence
                AlarmScheduler.schedule(context, alarm)
            }
        }

        val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
            action = AlarmRingingService.ACTION_START
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_LABEL, label)
            putExtra(AlarmScheduler.EXTRA_DURATION_SECONDS, durationSeconds.coerceIn(AppPreferences.MIN_RING_SECONDS, AppPreferences.MAX_RING_SECONDS))
            putExtra(AlarmScheduler.EXTRA_RINGTONE_URI, ringtoneUri)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
            putExtra(AlarmScheduler.EXTRA_SOUND_ENABLED, soundEnabled)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_ENABLED, snoozeEnabled)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_SECONDS, snoozeSeconds.coerceIn(AppPreferences.MIN_SNOOZE_SECONDS, AppPreferences.MAX_SNOOZE_SECONDS))
            putExtra(AlarmScheduler.EXTRA_NOTE_TEXT, noteText)
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        val handoffLock = pm.newWakeLock(
            android.os.PowerManager.PARTIAL_WAKE_LOCK,
            "PulseAlarm::ReceiverHandoff"
        ).apply {
            setReferenceCounted(false)
            acquire(15_000L)
        }
        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (_: Exception) {
            if (handoffLock.isHeld) handoffLock.release()
        }
    }

    companion object {
        const val ACTION_TRIGGER_ALARM = "com.pulsealarm.app.ACTION_TRIGGER_ALARM"
        const val ACTION_STOP_ALARM = "com.pulsealarm.app.ACTION_STOP_ALARM"
    }
}
