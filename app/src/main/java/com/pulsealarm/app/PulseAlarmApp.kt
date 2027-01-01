package com.pulsealarm.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class PulseAlarmApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)

            val alarmChannel = NotificationChannel(
                CHANNEL_ALARM,
                "Active Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen alerts when an alarm is ringing"
                setSound(null, null) // Audio is managed directly by AlarmRingingService
                enableVibration(false)
                setBypassDnd(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }

            val summaryChannel = NotificationChannel(
                CHANNEL_SUMMARY,
                "Auto-Stopped Alarms",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifications when an alarm automatically turns off after its ring duration"
            }

            nm.createNotificationChannel(alarmChannel)
            nm.createNotificationChannel(summaryChannel)
        }
    }

    companion object {
        const val CHANNEL_ALARM = "pulse_alarm_ringing"
        const val CHANNEL_SUMMARY = "pulse_alarm_summary"
    }
}
