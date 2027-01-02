package com.pulsealarm.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.pulsealarm.app.data.AlarmItem
import com.pulsealarm.app.data.AlarmRepository
import com.pulsealarm.app.ui.MainActivity
import java.util.Calendar
import java.util.concurrent.TimeUnit

object AlarmScheduler {

    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_IS_TEST = "extra_is_test"
    const val EXTRA_LABEL = "extra_label"
    const val EXTRA_DURATION_SECONDS = "extra_duration_seconds"
    const val EXTRA_RINGTONE_URI = "extra_ringtone_uri"
    const val EXTRA_VIBRATE = "extra_vibrate"
    const val EXTRA_SOUND_ENABLED = "extra_sound_enabled"
    const val EXTRA_SNOOZE_ENABLED = "extra_snooze_enabled"
    const val EXTRA_SNOOZE_SECONDS = "extra_snooze_seconds"
    const val EXTRA_NOTE_TEXT = "extra_note_text"

    fun computeNextTriggerMillis(alarm: AlarmItem, nowMillis: Long = System.currentTimeMillis()): Long {
        val candidate = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (alarm.repeatDays.isEmpty()) {
            if (candidate.timeInMillis <= nowMillis) {
                candidate.add(Calendar.DAY_OF_YEAR, 1)
            }
            return candidate.timeInMillis
        }

        for (dayOffset in 0..7) {
            val check = (candidate.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            val dow = check.get(Calendar.DAY_OF_WEEK)
            if (alarm.repeatDays.contains(dow) && check.timeInMillis > nowMillis) {
                return check.timeInMillis
            }
        }

        candidate.add(Calendar.DAY_OF_YEAR, 1)
        return candidate.timeInMillis
    }

    fun schedule(context: Context, alarm: AlarmItem): Long {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = computeNextTriggerMillis(alarm)
        val pendingIntent = buildTriggerPendingIntent(context, alarm.id)

        val showIntent = PendingIntent.getActivity(
            context,
            alarm.id,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            val info = AlarmManager.AlarmClockInfo(triggerAt, showIntent)
            alarmManager.setAlarmClock(info, pendingIntent)
        } catch (_: SecurityException) {
            // Fallback if exact alarm permission was revoked by user
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }

        return triggerAt
    }

    fun scheduleSnooze(
        context: Context,
        alarmId: Int,
        snoozeSeconds: Int,
        label: String,
        durationSeconds: Int,
        ringtoneUri: String?,
        vibrate: Boolean,
        soundEnabled: Boolean = true,
        snoozeEnabled: Boolean = true
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val safeSnooze = snoozeSeconds.coerceAtLeast(3)
        val triggerAt = System.currentTimeMillis() + (safeSnooze * 1000L)

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_IS_TEST, true)
            putExtra(EXTRA_LABEL, if (label.isBlank()) "Snoozed Alarm" else "$label (Snooze)")
            putExtra(EXTRA_DURATION_SECONDS, durationSeconds)
            putExtra(EXTRA_RINGTONE_URI, ringtoneUri)
            putExtra(EXTRA_VIBRATE, vibrate)
            putExtra(EXTRA_SOUND_ENABLED, soundEnabled)
            putExtra(EXTRA_SNOOZE_ENABLED, snoozeEnabled)
            putExtra(EXTRA_SNOOZE_SECONDS, safeSnooze)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            SNOOZE_REQUEST_OFFSET + alarmId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = PendingIntent.getActivity(
            context,
            alarmId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), pendingIntent)
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel(context: Context, alarmId: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(buildTriggerPendingIntent(context, alarmId))

        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            SNOOZE_REQUEST_OFFSET + alarmId,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(snoozePending)
    }

    fun rescheduleAll(context: Context) {
        val repo = AlarmRepository(context)
        repo.getAll().forEach { alarm ->
            if (alarm.enabled) {
                schedule(context, alarm)
            } else {
                cancel(context, alarm.id)
            }
        }
    }

    fun formatRemainingTime(
        hour: Int,
        minute: Int,
        repeatDays: Set<Int>,
        prefix: String = "Alarm in",
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val dummy = AlarmItem(id = 0, hour = hour, minute = minute, repeatDays = repeatDays)
        val triggerAt = computeNextTriggerMillis(dummy, nowMillis)
        val diff = (triggerAt - nowMillis).coerceAtLeast(0L)
        val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(diff)
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val mins = totalMinutes % 60

        return when {
            days > 0 && mins > 0 -> "$prefix ${days} d ${hours} hr ${mins} min"
            days > 0 && hours > 0 -> "$prefix ${days} d ${hours} hr"
            days > 0 -> "$prefix ${days} d"
            hours > 0 && mins > 0 -> "$prefix ${hours} hr ${mins} min"
            hours > 0 -> "$prefix ${hours} hr"
            mins > 0 -> "$prefix ${mins} min"
            else -> "$prefix less than 1 min"
        }
    }

    fun getNextAlarmSummary(alarms: List<AlarmItem>): String? {
        val enabled = alarms.filter { it.enabled }
        if (enabled.isEmpty()) return null
        val now = System.currentTimeMillis()
        val nextItem = enabled.minBy { computeNextTriggerMillis(it, now) }
        return formatRemainingTime(
            hour = nextItem.hour,
            minute = nextItem.minute,
            repeatDays = nextItem.repeatDays,
            prefix = "Alarm will ring in",
            nowMillis = now
        )
    }

    fun getNextNoteSummary(notes: List<AlarmItem>): String? {
        val enabled = notes.filter { it.enabled }
        if (enabled.isEmpty()) return null
        val now = System.currentTimeMillis()
        val nextItem = enabled.minBy { computeNextTriggerMillis(it, now) }
        return formatRemainingTime(
            hour = nextItem.hour,
            minute = nextItem.minute,
            repeatDays = nextItem.repeatDays,
            prefix = "Next note in",
            nowMillis = now
        )
    }

    private fun buildTriggerPendingIntent(context: Context, alarmId: Int): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_TRIGGER_ALARM
            putExtra(EXTRA_ALARM_ID, alarmId)
        }
        return PendingIntent.getBroadcast(
            context,
            alarmId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private const val SNOOZE_REQUEST_OFFSET = 50_000
}
