package com.pulsealarm.app.data

import android.content.Context
import org.json.JSONArray

class AlarmRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAll(): List<AlarmItem> {
        val raw = prefs.getString(KEY_ALARMS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<AlarmItem>()
            for (i in 0 until arr.length()) {
                list.add(AlarmItem.fromJson(arr.getJSONObject(i)))
            }
            list.sortedWith(compareBy({ it.hour }, { it.minute }, { it.id }))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getById(id: Int): AlarmItem? = getAll().firstOrNull { it.id == id }

    fun save(alarm: AlarmItem) {
        val list = getAll().toMutableList()
        val index = list.indexOfFirst { it.id == alarm.id }
        if (index >= 0) {
            list[index] = alarm
        } else {
            list.add(alarm)
        }
        persist(list)
    }

    fun delete(id: Int) {
        val list = getAll().filterNot { it.id == id }
        persist(list)
    }

    fun setEnabled(id: Int, enabled: Boolean): AlarmItem? {
        val list = getAll().toMutableList()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return null
        val updated = list[index].copy(enabled = enabled)
        list[index] = updated
        persist(list)
        return updated
    }

    private fun persist(list: List<AlarmItem>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_ALARMS, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "pulse_alarm_store"
        private const val KEY_ALARMS = "alarms_json"
    }
}
