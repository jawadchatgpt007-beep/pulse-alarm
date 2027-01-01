package com.pulsealarm.app.alarm

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri

data class RingtoneOption(
    val title: String,
    val uri: String,
    val category: String // "Alarm" or "Ringtone"
)

object RingtoneHelper {

    fun getDefaultAlarmUri(context: Context): Uri? {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }

    fun resolveTitle(context: Context, uriString: String?): String {
        if (uriString.isNullOrBlank()) return "System Default Alarm"
        return try {
            val uri = Uri.parse(uriString)
            val ringtone = RingtoneManager.getRingtone(context, uri)
            ringtone?.getTitle(context)?.takeIf { it.isNotBlank() } ?: "Selected Ringtone"
        } catch (_: Exception) {
            "Selected Ringtone"
        }
    }

    /**
     * Queries Android's RingtoneManager for both Alarm tones and Phone/Samsung Ringtones
     * so users can pick any Samsung default ringtone directly in-app or via the system picker.
     */
    fun getAllSystemRingtones(context: Context): List<RingtoneOption> {
        val seenUris = mutableSetOf<String>()
        val results = mutableListOf<RingtoneOption>()

        val categories = listOf(
            RingtoneManager.TYPE_ALARM to "Alarm",
            RingtoneManager.TYPE_RINGTONE to "Ringtone"
        )

        for ((type, label) in categories) {
            try {
                val manager = RingtoneManager(context).apply { setType(type) }
                val cursor = manager.cursor ?: continue
                cursor.use {
                    while (it.moveToNext()) {
                        val title = it.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                        val uri = manager.getRingtoneUri(it.position)?.toString() ?: continue
                        if (seenUris.add(uri)) {
                            results.add(RingtoneOption(title = title, uri = uri, category = label))
                        }
                    }
                }
            } catch (_: Exception) {
                // Skip unavailable tone category gracefully
            }
        }

        return results.sortedWith(compareBy({ if (it.category == "Alarm") 0 else 1 }, { it.title.lowercase() }))
    }
}
