package com.pulsealarm.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class AlarmItem(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val enabled: Boolean = true,
    /** Calendar.SUNDAY (1) through Calendar.SATURDAY (7). Empty means one-time alarm. */
    val repeatDays: Set<Int> = emptySet(),
    /** Null means use the global default ring duration from Settings. */
    val ringDurationSeconds: Int? = null,
    /** Null means use the global default ringtone from Settings. */
    val ringtoneUri: String? = null,
    val ringtoneTitle: String? = null,
    val vibrate: Boolean = true,
    /** Snooze duration in seconds (supports both seconds and minutes). */
    val snoozeSeconds: Int = 300
) {
    fun formattedTime(): Pair<String, String> {
        val amPm = if (hour < 12) "AM" else "PM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        val time = String.format(Locale.getDefault(), "%d:%02d", displayHour, minute)
        return time to amPm
    }

    fun formattedDays(): String {
        if (repeatDays.isEmpty()) return "Once"
        if (repeatDays.size == 7) return "Every day"
        val weekdays = setOf(2, 3, 4, 5, 6)
        val weekends = setOf(1, 7)
        if (repeatDays == weekdays) return "Weekdays"
        if (repeatDays == weekends) return "Weekends"

        val ordered = listOf(2 to "Mon", 3 to "Tue", 4 to "Wed", 5 to "Thu", 6 to "Fri", 7 to "Sat", 1 to "Sun")
        return ordered.filter { repeatDays.contains(it.first) }.joinToString(", ") { it.second }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("hour", hour)
        put("minute", minute)
        put("label", label)
        put("enabled", enabled)
        put("repeatDays", JSONArray(repeatDays.toList()))
        if (ringDurationSeconds != null) put("ringDurationSeconds", ringDurationSeconds)
        if (ringtoneUri != null) put("ringtoneUri", ringtoneUri)
        if (ringtoneTitle != null) put("ringtoneTitle", ringtoneTitle)
        put("vibrate", vibrate)
        put("snoozeSeconds", snoozeSeconds)
    }

    companion object {
        fun formatDurationShort(totalSeconds: Int): String {
            val safe = totalSeconds.coerceAtLeast(1)
            val mins = safe / 60
            val secs = safe % 60
            return when {
                mins > 0 && secs == 0 -> "${mins}m"
                mins > 0 -> "${mins}m ${secs}s"
                else -> "${secs}s"
            }
        }

        fun formatDurationLabel(totalSeconds: Int): String {
            val safe = totalSeconds.coerceAtLeast(1)
            val mins = safe / 60
            val secs = safe % 60
            return when {
                mins > 0 && secs == 0 -> if (mins == 1) "1 min" else "$mins min"
                mins > 0 -> "${mins}m ${secs}s"
                else -> "${secs}s"
            }
        }

        fun fromJson(obj: JSONObject): AlarmItem {
            val daysArray = obj.optJSONArray("repeatDays") ?: JSONArray()
            val days = mutableSetOf<Int>()
            for (i in 0 until daysArray.length()) {
                days.add(daysArray.getInt(i))
            }
            val snoozeSec = when {
                obj.has("snoozeSeconds") -> obj.optInt("snoozeSeconds", 300)
                obj.has("snoozeMinutes") -> obj.optInt("snoozeMinutes", 5) * 60
                else -> 300
            }
            return AlarmItem(
                id = obj.getInt("id"),
                hour = obj.getInt("hour"),
                minute = obj.getInt("minute"),
                label = obj.optString("label", ""),
                enabled = obj.optBoolean("enabled", true),
                repeatDays = days,
                ringDurationSeconds = if (obj.has("ringDurationSeconds") && !obj.isNull("ringDurationSeconds")) {
                    obj.getInt("ringDurationSeconds")
                } else null,
                ringtoneUri = if (obj.has("ringtoneUri") && !obj.isNull("ringtoneUri")) {
                    obj.getString("ringtoneUri")
                } else null,
                ringtoneTitle = if (obj.has("ringtoneTitle") && !obj.isNull("ringtoneTitle")) {
                    obj.getString("ringtoneTitle")
                } else null,
                vibrate = obj.optBoolean("vibrate", true),
                snoozeSeconds = snoozeSec.coerceIn(3, 3600)
            )
        }
    }
}
