package com.pulsealarm.app.ui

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
import com.pulsealarm.app.databinding.ActivityAlarmRingingBinding

class AlarmRingingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAlarmRingingBinding

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val isRinging = intent.getBooleanExtra(AlarmRingingService.EXTRA_IS_RINGING, false)
            if (!isRinging) {
                finish()
                return
            }
            applyNoteText(intent.getStringExtra(AlarmRingingService.EXTRA_NOTE_TEXT))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenDisplay()

        binding = ActivityAlarmRingingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarPadding(binding.root)

        applyNoteText(intent.getStringExtra(AlarmRingingService.EXTRA_NOTE_TEXT))

        binding.btnDismiss.setOnClickListener {
            val stopIntent = Intent(this, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_STOP
            }
            startService(stopIntent)
            finish()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        enableLockScreenDisplay()
        applyNoteText(intent.getStringExtra(AlarmRingingService.EXTRA_NOTE_TEXT))
    }

    private fun applyNoteText(raw: String?) {
        val text = raw?.trim() ?: ""
        if (text.isNotEmpty()) {
            binding.tvPopupNoteText.text = text
            binding.noteScrollContainer.visibility = View.VISIBLE
        } else {
            binding.noteScrollContainer.visibility = View.GONE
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
