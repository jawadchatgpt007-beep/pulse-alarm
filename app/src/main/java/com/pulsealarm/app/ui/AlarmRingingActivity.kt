package com.pulsealarm.app.ui

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.pulsealarm.app.alarm.AlarmRingingService
import com.pulsealarm.app.data.AlarmItem
import com.pulsealarm.app.databinding.ActivityAlarmRingingBinding
import kotlin.math.ceil

class AlarmRingingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAlarmRingingBinding
    private var totalSeconds: Int = 15
    private var pulseX: ObjectAnimator? = null
    private var pulseY: ObjectAnimator? = null

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val isRinging = intent.getBooleanExtra(AlarmRingingService.EXTRA_IS_RINGING, false)
            if (!isRinging) {
                finish()
                return
            }
            val label = intent.getStringExtra(AlarmRingingService.EXTRA_LABEL) ?: "Alarm"
            val total = intent.getIntExtra(AlarmRingingService.EXTRA_TOTAL_SECONDS, totalSeconds)
            val remaining = intent.getLongExtra(AlarmRingingService.EXTRA_REMAINING_MILLIS, 0L)
            val snoozeEnabled = intent.getBooleanExtra(AlarmRingingService.EXTRA_SNOOZE_ENABLED, true)
            val snoozeSec = intent.getIntExtra(AlarmRingingService.EXTRA_SNOOZE_SECONDS, 300)
            updateUi(label, total, remaining, snoozeEnabled, snoozeSec)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenDisplay()

        binding = ActivityAlarmRingingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarPadding(binding.root)

        applyIntent(intent)

        binding.btnDismiss.setOnClickListener {
            val stopIntent = Intent(this, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_STOP
            }
            startService(stopIntent)
            finish()
        }

        binding.btnSnooze.setOnClickListener {
            val snoozeIntent = Intent(this, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_SNOOZE
            }
            startService(snoozeIntent)
            finish()
        }

        startPulseAnimation()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        enableLockScreenDisplay()
        applyIntent(intent)
    }

    private fun applyIntent(sourceIntent: Intent) {
        val label = sourceIntent.getStringExtra(AlarmRingingService.EXTRA_LABEL) ?: "Alarm"
        totalSeconds = sourceIntent.getIntExtra(AlarmRingingService.EXTRA_TOTAL_SECONDS, 15).coerceAtLeast(1)
        val remaining = sourceIntent.getLongExtra(
            AlarmRingingService.EXTRA_REMAINING_MILLIS,
            totalSeconds * 1000L
        )
        val snoozeEnabled = sourceIntent.getBooleanExtra(AlarmRingingService.EXTRA_SNOOZE_ENABLED, true)
        val snoozeSec = sourceIntent.getIntExtra(AlarmRingingService.EXTRA_SNOOZE_SECONDS, 300)
        updateUi(label, totalSeconds, remaining, snoozeEnabled, snoozeSec)
    }

    private fun startPulseAnimation() {
        pulseX = ObjectAnimator.ofFloat(binding.ringCircleContainer, View.SCALE_X, 1f, 1.09f, 1f).apply {
            duration = 1200L
            repeatCount = ValueAnimator.INFINITE
            start()
        }
        pulseY = ObjectAnimator.ofFloat(binding.ringCircleContainer, View.SCALE_Y, 1f, 1.09f, 1f).apply {
            duration = 1200L
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(AlarmRingingService.BROADCAST_RING_STATE)
        ContextCompat.registerReceiver(this, stateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        if (!AlarmRingingService.isCurrentlyRinging) {
            finish()
        }
    }

    override fun onStop() {
        try {
            unregisterReceiver(stateReceiver)
        } catch (_: Exception) {
        }
        super.onStop()
    }

    override fun onDestroy() {
        pulseX?.cancel()
        pulseY?.cancel()
        super.onDestroy()
    }

    private fun updateUi(
        label: String,
        totalSec: Int,
        remainingMs: Long,
        snoozeEnabled: Boolean,
        snoozeSec: Int
    ) {
        totalSeconds = totalSec.coerceAtLeast(1)
        binding.tvRingingLabel.text = label
        binding.btnSnooze.visibility = if (snoozeEnabled) View.VISIBLE else View.GONE
        binding.btnSnooze.text = "Snooze ${AlarmItem.formatDurationLabel(snoozeSec)}"

        val secsLeft = ceil(remainingMs / 1000.0).toInt().coerceAtLeast(0)
        binding.tvCountdownBadge.text = "Auto-stops in ${secsLeft}s"

        val totalMs = totalSeconds * 1000L
        val progress = ((remainingMs * 1000L) / totalMs).toInt().coerceIn(0, 1000)
        binding.progressCountdown.progress = progress
    }

    private fun enableLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
    }
}
