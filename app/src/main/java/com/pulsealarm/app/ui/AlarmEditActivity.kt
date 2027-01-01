package com.pulsealarm.app.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pulsealarm.app.R
import com.pulsealarm.app.alarm.AlarmScheduler
import com.pulsealarm.app.data.AlarmItem
import com.pulsealarm.app.data.AlarmRepository
import com.pulsealarm.app.data.AppPreferences
import com.pulsealarm.app.databinding.ActivityAlarmEditBinding
import java.util.Calendar

class AlarmEditActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAlarmEditBinding
    private lateinit var repo: AlarmRepository
    private lateinit var prefs: AppPreferences

    private var editingAlarmId: Int = -1
    private var selectedRingtoneUri: String? = null
    private var selectedRingtoneTitle: String? = null

    private val ringtoneLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data ?: return@registerForActivityResult
            selectedRingtoneUri = data.getStringExtra(RingtonePickerActivity.RESULT_URI)
            selectedRingtoneTitle = data.getStringExtra(RingtonePickerActivity.RESULT_TITLE)
            updateRingtoneLabel()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAlarmEditBinding.inflate(layoutInflater)
        setContentView(binding.root)

        repo = AlarmRepository(this)
        prefs = AppPreferences(this)

        editingAlarmId = intent.getIntExtra(EXTRA_ALARM_ID, -1)
        val existing = if (editingAlarmId != -1) repo.getById(editingAlarmId) else null

        if (existing != null) {
            binding.tvHeaderTitle.text = getString(R.string.edit_alarm)
            binding.btnDelete.visibility = View.VISIBLE
            binding.timePicker.hour = existing.hour
            binding.timePicker.minute = existing.minute
            binding.etLabel.setText(existing.label)
            binding.switchVibrate.isChecked = existing.vibrate
            selectedRingtoneUri = existing.ringtoneUri
            selectedRingtoneTitle = existing.ringtoneTitle

            val duration = existing.ringDurationSeconds ?: prefs.defaultRingDurationSeconds
            binding.etAlarmSeconds.setText(duration.toString())
            checkDurationChip(duration)
            applyDays(existing.repeatDays)
            setupSnoozeControls(existing.snoozeSeconds)
        } else {
            val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, 2) }
            binding.timePicker.hour = cal.get(Calendar.HOUR_OF_DAY)
            binding.timePicker.minute = cal.get(Calendar.MINUTE)
            binding.switchVibrate.isChecked = prefs.defaultVibrate
            val duration = prefs.defaultRingDurationSeconds
            binding.etAlarmSeconds.setText(duration.toString())
            checkDurationChip(duration)
            setupSnoozeControls(prefs.defaultSnoozeSeconds)
        }

        updateRingtoneLabel()

        binding.chipAlarm5s.setOnClickListener { binding.etAlarmSeconds.setText("5") }
        binding.chipAlarm10s.setOnClickListener { binding.etAlarmSeconds.setText("10") }
        binding.chipAlarm15s.setOnClickListener { binding.etAlarmSeconds.setText("15") }
        binding.chipAlarm30s.setOnClickListener { binding.etAlarmSeconds.setText("30") }
        binding.chipAlarm60s.setOnClickListener { binding.etAlarmSeconds.setText("60") }

        binding.cardPickRingtone.setOnClickListener {
            val intent = Intent(this, RingtonePickerActivity::class.java).apply {
                putExtra(
                    RingtonePickerActivity.EXTRA_CURRENT_URI,
                    selectedRingtoneUri ?: prefs.defaultRingtoneUri
                )
            }
            ringtoneLauncher.launch(intent)
        }

        binding.btnBack.setOnClickListener { finish() }
        binding.btnCancel.setOnClickListener { finish() }
        binding.btnSave.setOnClickListener { saveAlarm() }

        binding.btnDelete.setOnClickListener {
            if (existing != null) {
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.delete_alarm)
                    .setMessage("Remove this alarm?")
                    .setPositiveButton("Delete") { _, _ ->
                        AlarmScheduler.cancel(this, existing.id)
                        repo.delete(existing.id)
                        finish()
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun setupSnoozeControls(initialSeconds: Int) {
        fun updateHint(isSeconds: Boolean) {
            binding.tilAlarmSnooze.hint = if (isSeconds) {
                "Snooze value (seconds, 3–3600)"
            } else {
                "Snooze value (minutes, 1–60)"
            }
        }

        fun setSnooze(totalSeconds: Int) {
            val useMinutes = totalSeconds >= 60 && totalSeconds % 60 == 0
            if (useMinutes) {
                binding.toggleAlarmSnoozeUnit.check(binding.btnAlarmSnoozeMin.id)
                binding.etAlarmSnooze.setText((totalSeconds / 60).toString())
            } else {
                binding.toggleAlarmSnoozeUnit.check(binding.btnAlarmSnoozeSec.id)
                binding.etAlarmSnooze.setText(totalSeconds.toString())
            }
            updateHint(!useMinutes)
            when (totalSeconds) {
                10 -> binding.chipAlarmSnooze10s.isChecked = true
                30 -> binding.chipAlarmSnooze30s.isChecked = true
                60 -> binding.chipAlarmSnooze1m.isChecked = true
                300 -> binding.chipAlarmSnooze5m.isChecked = true
                600 -> binding.chipAlarmSnooze10m.isChecked = true
                else -> binding.chipGroupAlarmSnooze.clearCheck()
            }
        }

        setSnooze(initialSeconds)

        binding.toggleAlarmSnoozeUnit.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                updateHint(checkedId == binding.btnAlarmSnoozeSec.id)
            }
        }

        binding.chipAlarmSnooze10s.setOnClickListener { setSnooze(10) }
        binding.chipAlarmSnooze30s.setOnClickListener { setSnooze(30) }
        binding.chipAlarmSnooze1m.setOnClickListener { setSnooze(60) }
        binding.chipAlarmSnooze5m.setOnClickListener { setSnooze(300) }
        binding.chipAlarmSnooze10m.setOnClickListener { setSnooze(600) }
    }

    private fun updateRingtoneLabel() {
        binding.tvAlarmRingtone.text = selectedRingtoneTitle
            ?.takeIf { it.isNotBlank() }
            ?: "Default: ${prefs.defaultRingtoneTitle}"
    }

    private fun checkDurationChip(seconds: Int) {
        when (seconds) {
            5 -> binding.chipAlarm5s.isChecked = true
            10 -> binding.chipAlarm10s.isChecked = true
            15 -> binding.chipAlarm15s.isChecked = true
            30 -> binding.chipAlarm30s.isChecked = true
            60 -> binding.chipAlarm60s.isChecked = true
            else -> binding.chipGroupAlarmDuration.clearCheck()
        }
    }

    private fun applyDays(days: Set<Int>) {
        binding.chipSun.isChecked = days.contains(Calendar.SUNDAY)
        binding.chipMon.isChecked = days.contains(Calendar.MONDAY)
        binding.chipTue.isChecked = days.contains(Calendar.TUESDAY)
        binding.chipWed.isChecked = days.contains(Calendar.WEDNESDAY)
        binding.chipThu.isChecked = days.contains(Calendar.THURSDAY)
        binding.chipFri.isChecked = days.contains(Calendar.FRIDAY)
        binding.chipSat.isChecked = days.contains(Calendar.SATURDAY)
    }

    private fun selectedDays(): Set<Int> {
        val set = mutableSetOf<Int>()
        if (binding.chipSun.isChecked) set.add(Calendar.SUNDAY)
        if (binding.chipMon.isChecked) set.add(Calendar.MONDAY)
        if (binding.chipTue.isChecked) set.add(Calendar.TUESDAY)
        if (binding.chipWed.isChecked) set.add(Calendar.WEDNESDAY)
        if (binding.chipThu.isChecked) set.add(Calendar.THURSDAY)
        if (binding.chipFri.isChecked) set.add(Calendar.FRIDAY)
        if (binding.chipSat.isChecked) set.add(Calendar.SATURDAY)
        return set
    }

    private fun saveAlarm() {
        val secondsRaw = binding.etAlarmSeconds.text?.toString()?.trim()?.toIntOrNull()
        val seconds = secondsRaw ?: prefs.defaultRingDurationSeconds
        if (seconds < AppPreferences.MIN_RING_SECONDS || seconds > AppPreferences.MAX_RING_SECONDS) {
            Toast.makeText(
                this,
                "Ring duration must be between ${AppPreferences.MIN_RING_SECONDS} and ${AppPreferences.MAX_RING_SECONDS} seconds",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val snoozeRaw = binding.etAlarmSnooze.text?.toString()?.trim()?.toIntOrNull()
        val isSnoozeSeconds = binding.toggleAlarmSnoozeUnit.checkedButtonId == binding.btnAlarmSnoozeSec.id
        val snoozeSeconds = if (snoozeRaw != null && snoozeRaw > 0) {
            if (isSnoozeSeconds) snoozeRaw else snoozeRaw * 60
        } else {
            prefs.defaultSnoozeSeconds
        }
        if (snoozeSeconds < AppPreferences.MIN_SNOOZE_SECONDS || snoozeSeconds > AppPreferences.MAX_SNOOZE_SECONDS) {
            Toast.makeText(
                this,
                if (isSnoozeSeconds) "Snooze must be 3–3600 seconds" else "Snooze must be 1–60 minutes",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val id = if (editingAlarmId != -1) editingAlarmId else prefs.nextAlarmId()
        val alarm = AlarmItem(
            id = id,
            hour = binding.timePicker.hour,
            minute = binding.timePicker.minute,
            label = binding.etLabel.text?.toString()?.trim() ?: "",
            enabled = true,
            repeatDays = selectedDays(),
            ringDurationSeconds = seconds,
            ringtoneUri = selectedRingtoneUri,
            ringtoneTitle = selectedRingtoneTitle,
            vibrate = binding.switchVibrate.isChecked,
            snoozeSeconds = snoozeSeconds
        )

        repo.save(alarm)
        AlarmScheduler.schedule(this, alarm)
        Toast.makeText(
            this,
            "Saved: ${seconds}s ring · Snooze ${AlarmItem.formatDurationShort(snoozeSeconds)}",
            Toast.LENGTH_SHORT
        ).show()
        finish()
    }

    companion object {
        const val EXTRA_ALARM_ID = "extra_alarm_id"
    }
}
