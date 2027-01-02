package com.pulsealarm.app.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.pulsealarm.app.PulseAlarmApp
import com.pulsealarm.app.R
import com.pulsealarm.app.data.AppPreferences
import com.pulsealarm.app.ui.AlarmRingingActivity

class AlarmRingingService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null

    private var currentAlarmId: Int = -1
    private var currentLabel: String = "Alarm"
    private var totalDurationSeconds: Int = 15
    private var remainingMillis: Long = 15_000L
    private var endTimestampMillis: Long = 0L
    private var currentRingtoneUri: String? = null
    private var currentVibrate: Boolean = true
    private var currentSoundEnabled: Boolean = true
    private var currentSnoozeEnabled: Boolean = true
    private var currentSnoozeSeconds: Int = 300
    private var currentNoteText: String = ""
    private var lastNotifiedSecond: Int = -1

    private val tickRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            remainingMillis = (endTimestampMillis - now).coerceAtLeast(0L)

            if (remainingMillis <= 0L) {
                // Auto-stop strictly when the configured seconds have elapsed!
                stopAndReportAutoStop()
                return
            }

            val secsLeft = kotlin.math.ceil(remainingMillis / 1000.0).toInt().coerceAtLeast(0)
            if (secsLeft != lastNotifiedSecond) {
                lastNotifiedSecond = secsLeft
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIFICATION_ID, buildForegroundNotification(secsLeft))
            }

            broadcastState(isRinging = true)
            handler.postDelayed(this, 200L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val prefs = AppPreferences(this)
                currentAlarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
                currentLabel = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: "Alarm"
                totalDurationSeconds = intent.getIntExtra(
                    AlarmScheduler.EXTRA_DURATION_SECONDS,
                    prefs.defaultRingDurationSeconds
                ).coerceIn(AppPreferences.MIN_RING_SECONDS, AppPreferences.MAX_RING_SECONDS)
                currentRingtoneUri = intent.getStringExtra(AlarmScheduler.EXTRA_RINGTONE_URI)
                    ?: prefs.defaultRingtoneUri
                currentVibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, prefs.defaultVibrate)
                currentSoundEnabled = intent.getBooleanExtra(AlarmScheduler.EXTRA_SOUND_ENABLED, true)
                currentSnoozeEnabled = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE_ENABLED, true)
                currentSnoozeSeconds = intent.getIntExtra(
                    AlarmScheduler.EXTRA_SNOOZE_SECONDS,
                    prefs.defaultSnoozeSeconds
                ).coerceIn(AppPreferences.MIN_SNOOZE_SECONDS, AppPreferences.MAX_SNOOZE_SECONDS)
                currentNoteText = intent.getStringExtra(AlarmScheduler.EXTRA_NOTE_TEXT)?.trim() ?: ""
                startRinging()
            }

            ACTION_STOP -> {
                stopPlaybackAndRelease()
                broadcastState(isRinging = false)
                stopSelf()
            }

            ACTION_SNOOZE -> {
                AlarmScheduler.scheduleSnooze(
                    context = this,
                    alarmId = currentAlarmId,
                    snoozeSeconds = currentSnoozeSeconds,
                    label = currentLabel,
                    durationSeconds = totalDurationSeconds,
                    ringtoneUri = currentRingtoneUri,
                    vibrate = currentVibrate,
                    soundEnabled = currentSoundEnabled,
                    snoozeEnabled = currentSnoozeEnabled
                )
                stopPlaybackAndRelease()
                broadcastState(isRinging = false)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startRinging() {
        stopPlaybackAndRelease()

        isCurrentlyRinging = true
        lastNotifiedSecond = -1
        remainingMillis = totalDurationSeconds * 1000L
        endTimestampMillis = System.currentTimeMillis() + remainingMillis

        acquireWakeLock(remainingMillis + 10_000L)

        val notification = buildForegroundNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        if (currentSoundEnabled) {
            startAudio()
        }
        if (currentVibrate) {
            startVibration()
        }

        // Launch full-screen ringing screen directly (exempt via setAlarmClock / Appear on top)
        val fullScreenIntent = Intent(this, AlarmRingingActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
            )
            putExtra(EXTRA_LABEL, currentLabel)
            putExtra(EXTRA_TOTAL_SECONDS, totalDurationSeconds)
            putExtra(EXTRA_REMAINING_MILLIS, remainingMillis)
            putExtra(EXTRA_SNOOZE_ENABLED, currentSnoozeEnabled)
            putExtra(EXTRA_SNOOZE_SECONDS, currentSnoozeSeconds)
            putExtra(EXTRA_NOTE_TEXT, currentNoteText)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val options = android.app.ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                    .toBundle()
                startActivity(fullScreenIntent, options)
            } else {
                startActivity(fullScreenIntent)
            }
        } catch (_: Exception) {
            // Notification fullScreenIntent handles fallback launch
        }

        broadcastState(isRinging = true)
        handler.postDelayed(tickRunnable, 200L)
    }

    private fun startAudio() {
        val primaryUri = currentRingtoneUri?.let { Uri.parse(it) }
            ?: RingtoneHelper.getDefaultAlarmUri(this)
        val fallbackUri = RingtoneHelper.getDefaultAlarmUri(this)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // Request alarm audio focus so music/calls duck cleanly while ringing
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(audioAttrs)
                .setAcceptsDelayedFocusGain(false)
                .build()
            audioFocusRequest = req
            try {
                audioManager?.requestAudioFocus(req)
            } catch (_: Exception) {
            }
        }

        fun tryPlayMediaPlayer(uri: Uri?): Boolean {
            if (uri == null) return false
            return try {
                mediaPlayer = MediaPlayer().apply {
                    setWakeMode(this@AlarmRingingService, PowerManager.PARTIAL_WAKE_LOCK)
                    setAudioAttributes(audioAttrs)
                    setDataSource(this@AlarmRingingService, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                true
            } catch (_: Exception) {
                mediaPlayer?.release()
                mediaPlayer = null
                false
            }
        }

        if (tryPlayMediaPlayer(primaryUri)) return
        if (primaryUri != fallbackUri && tryPlayMediaPlayer(fallbackUri)) return

        // Final fallback via RingtoneManager in case MediaPlayer cannot open a protected URI while locked
        try {
            val rtUri = primaryUri ?: fallbackUri ?: return
            fallbackRingtone = RingtoneManager.getRingtone(this, rtUri)?.apply {
                audioAttributes = audioAttrs
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }
        } catch (_: Exception) {
            fallbackRingtone = null
        }
    }

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        val pattern = longArrayOf(0, 600, 400, 600, 600)
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            VibrationEffect.createWaveform(pattern, 0)
        } else {
            null
        }

        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && effect != null -> {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
                vibrator?.vibrate(effect, attrs)
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && effect != null -> {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator?.vibrate(effect, attrs)
            }
            else -> {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        }
    }

    private fun stopAndReportAutoStop() {
        val labelCopy = currentLabel
        val durationCopy = totalDurationSeconds

        stopPlaybackAndRelease()
        broadcastState(isRinging = false)
        postAutoStoppedNotification(labelCopy, durationCopy)
        stopSelf()
    }

    private fun stopPlaybackAndRelease() {
        isCurrentlyRinging = false
        handler.removeCallbacks(tickRunnable)

        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null

        try {
            fallbackRingtone?.stop()
        } catch (_: Exception) {
        }
        fallbackRingtone = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { req ->
                try {
                    audioManager?.abandonAudioFocusRequest(req)
                } catch (_: Exception) {
                }
            }
        }
        audioFocusRequest = null

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null

        try {
            if (screenWakeLock?.isHeld == true) {
                screenWakeLock?.release()
            }
        } catch (_: Exception) {
        }
        screenWakeLock = null

        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
        wakeLock = null

        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun acquireWakeLock(timeoutMs: Long) {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "PulseAlarm::RingingWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(timeoutMs)
        }

        // Briefly wake the locked screen so the alarm UI is immediately visible on Samsung/Android devices
        @Suppress("DEPRECATION")
        screenWakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "PulseAlarm::ScreenWake"
        ).apply {
            setReferenceCounted(false)
            acquire(5_000L)
        }
    }

    private fun buildForegroundNotification(secondsLeft: Int = totalDurationSeconds): Notification {
        val fullScreenIntent = Intent(this, AlarmRingingActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_LABEL, currentLabel)
            putExtra(EXTRA_TOTAL_SECONDS, totalDurationSeconds)
            putExtra(EXTRA_REMAINING_MILLIS, remainingMillis)
            putExtra(EXTRA_SNOOZE_ENABLED, currentSnoozeEnabled)
            putExtra(EXTRA_SNOOZE_SECONDS, currentSnoozeSeconds)
            putExtra(EXTRA_NOTE_TEXT, currentNoteText)
        }

        val fullScreenPending = PendingIntent.getActivity(
            this,
            9001,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AlarmRingingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            9002,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val istTime = formatCurrentIst12Hour()
        val notifTitle = "$istTime IST · $currentLabel"
        val notifText = if (currentNoteText.isNotBlank()) {
            currentNoteText
        } else {
            "Ringing — auto-stops in ${secondsLeft}s"
        }

        val builder = NotificationCompat.Builder(this, PulseAlarmApp.CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_bell_ring)
            .setContentTitle(notifTitle)
            .setContentText(notifText)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setFullScreenIntent(fullScreenPending, true)
            .setContentIntent(fullScreenPending)
            .addAction(R.drawable.ic_stop, "Stop", stopPending)

        if (currentNoteText.isNotBlank()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(currentNoteText))
        }

        if (currentSnoozeEnabled) {
            val snoozeIntent = Intent(this, AlarmRingingService::class.java).apply {
                action = ACTION_SNOOZE
            }
            val snoozePending = PendingIntent.getService(
                this,
                9003,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val snoozeLabel = "Snooze (${com.pulsealarm.app.data.AlarmItem.formatDurationShort(currentSnoozeSeconds)})"
            builder.addAction(R.drawable.ic_alarm, snoozeLabel, snoozePending)
        }

        return builder.build()
    }

    private fun formatCurrentIst12Hour(): String {
        val sdf = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.ENGLISH)
        sdf.timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
        return sdf.format(java.util.Date())
    }

    private fun postAutoStoppedNotification(label: String, seconds: Int) {
        val nm = getSystemService(NotificationManager::class.java)
        val notification = NotificationCompat.Builder(this, PulseAlarmApp.CHANNEL_SUMMARY)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle("Alarm auto-stopped")
            .setContentText("$label turned off automatically after ${seconds}s.")
            .setAutoCancel(true)
            .build()
        nm.notify(SUMMARY_NOTIFICATION_ID, notification)
    }

    private fun broadcastState(isRinging: Boolean) {
        val intent = Intent(BROADCAST_RING_STATE).apply {
            setPackage(packageName)
            putExtra(EXTRA_IS_RINGING, isRinging)
            putExtra(EXTRA_LABEL, currentLabel)
            putExtra(EXTRA_TOTAL_SECONDS, totalDurationSeconds)
            putExtra(EXTRA_REMAINING_MILLIS, remainingMillis)
            putExtra(EXTRA_SNOOZE_ENABLED, currentSnoozeEnabled)
            putExtra(EXTRA_SNOOZE_SECONDS, currentSnoozeSeconds)
            putExtra(EXTRA_NOTE_TEXT, currentNoteText)
        }
        sendBroadcast(intent)
    }

    override fun onDestroy() {
        stopPlaybackAndRelease()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.pulsealarm.app.service.START"
        const val ACTION_STOP = "com.pulsealarm.app.service.STOP"
        const val ACTION_SNOOZE = "com.pulsealarm.app.service.SNOOZE"

        const val BROADCAST_RING_STATE = "com.pulsealarm.app.RING_STATE"
        const val EXTRA_IS_RINGING = "extra_is_ringing"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_TOTAL_SECONDS = "extra_total_seconds"
        const val EXTRA_REMAINING_MILLIS = "extra_remaining_millis"
        const val EXTRA_SNOOZE_ENABLED = "extra_snooze_enabled"
        const val EXTRA_SNOOZE_SECONDS = "extra_snooze_seconds"
        const val EXTRA_NOTE_TEXT = "extra_note_text"

        private const val NOTIFICATION_ID = 4100
        private const val SUMMARY_NOTIFICATION_ID = 4101

        @Volatile
        var isCurrentlyRinging: Boolean = false
            private set
    }
}
