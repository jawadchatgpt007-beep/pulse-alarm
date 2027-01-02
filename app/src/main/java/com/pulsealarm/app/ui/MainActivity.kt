package com.pulsealarm.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.pulsealarm.app.alarm.AlarmScheduler
import com.pulsealarm.app.data.AlarmRepository
import com.pulsealarm.app.data.AppPreferences
import com.pulsealarm.app.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repo: AlarmRepository
    private lateinit var prefs: AppPreferences
    private lateinit var adapter: AlarmAdapter

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled passively */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applyTopInsetPadding(binding.headerTextContainer)
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.bottomControlsContainer)

        repo = AlarmRepository(this)
        prefs = AppPreferences(this)

        adapter = AlarmAdapter(
            onToggle = { alarm, enabled ->
                val updated = repo.setEnabled(alarm.id, enabled)
                if (updated != null) {
                    if (enabled) {
                        AlarmScheduler.schedule(this, updated)
                        val secs = updated.ringDurationSeconds ?: prefs.defaultRingDurationSeconds
                        Toast.makeText(this, "Alarm set (auto-stops in ${secs}s)", Toast.LENGTH_SHORT).show()
                    } else {
                        AlarmScheduler.cancel(this, updated.id)
                    }
                    refreshAlarms()
                }
            },
            onClick = { alarm ->
                val intent = Intent(this, AlarmEditActivity::class.java).apply {
                    putExtra(AlarmEditActivity.EXTRA_ALARM_ID, alarm.id)
                }
                startActivity(intent)
            }
        )

        binding.rvAlarms.layoutManager = LinearLayoutManager(this)
        binding.rvAlarms.adapter = adapter

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.tabNotes.setOnClickListener {
            val intent = Intent(this, NotesActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            startActivity(intent)
            overridePendingTransition(0, 0)
        }

        binding.tabAlarm.setOnClickListener {
            binding.rvAlarms.smoothScrollToPosition(0)
        }

        binding.fabAdd.setOnClickListener {
            startActivity(Intent(this, AlarmEditActivity::class.java))
        }

        requestNotificationPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        refreshAlarms()
    }

    private fun refreshAlarms() {
        val alarms = repo.getAll().filterNot { it.isNote }
        adapter.submitList(alarms)
        binding.emptyState.visibility = if (alarms.isEmpty()) View.VISIBLE else View.GONE
        binding.rvAlarms.visibility = if (alarms.isEmpty()) View.GONE else View.VISIBLE
        binding.tvNextAlarm.text = AlarmScheduler.getNextAlarmSummary(alarms)
            ?: "No upcoming alarms"
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
