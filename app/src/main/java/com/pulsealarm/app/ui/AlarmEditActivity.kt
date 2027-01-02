package com.pulsealarm.app.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pulsealarm.app.R
import com.pulsealarm.app.alarm.AlarmScheduler
import com.pulsealarm.app.data.AlarmItem
import com.pulsealarm.app.data.AlarmRepository
import com.pulsealarm.app.data.AppPreferences
import com.pulsealarm.app.databinding.ActivityAlarmEditBinding
import com.pulsealarm.app.databinding.DialogDurationPickerBinding
import java.util.Calendar

class AlarmEditActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAlarmEditBinding
    private lateinit var repo: AlarmRepository
    private lateinit var prefs: AppPreferences

    private var editingAlarmId: Int = -1
    private var selectedRingtoneUri: String? = null
    private var selectedRingtoneTitle: String? = null
    private var selectedRingDurationSeconds: Int = 15
    private var selectedSnoozeSeconds: Int = 300
    private val repeatDays: MutableSet<Int> = mutableSetOf()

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
        EdgeToEdgeHelper.applySystemBarPadding(binding.root, includeIme = true)

        repo = AlarmRepository(this)
        prefs = AppPreferences(this)

        setupWheels()

        editingAlarmId = intent.getIntExtra(EXTRA_ALARM_ID, -1)
        val existing = if (editingAlarmId != -1) repo.getById(editingAlarmId) else null

        if (existing != null) {
            binding.btnDelete.visibility = View.VISIBLE
            setWheelTime24(existing.hour, existing.minute)
            binding.etLabel.setText(existing.label)
            binding.switchSound.isChecked = existing.soundEnabled
            binding.switchSnooze.isChecked = existing.snoozeEnabled
            selectedRingtoneUri = existing.ringtoneUri
            selectedRingtoneTitle = existing.ringtoneTitle
            selectedRingDurationSeconds = existing.ringDurationSeconds ?: prefs.defaultRingDurationSeconds
            selectedSnoozeSeconds = existing.snoozeSeconds
            repeatDays.addAll(existing.repeatDays)
        } else {
            val cal = Calendar.getInstance().apply { add(Calendar.MINUTE, 2) }
            setWheelTime24(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
            binding.switchSound.isChecked = true
            binding.switchSnooze.isChecked = true
            selectedRingDurationSeconds = prefs.defaultRingDurationSeconds
            selectedSnoozeSeconds = prefs.defaultSnoozeSeconds
        }

        setupDayButtons()
        updateRepeatUi()
        updateRingtoneLabel()
        updateSnoozeLabel()
        updateRingDurationLabel()

        binding.switchSound.setOnCheckedChangeListener { _, _ -> updateRingtoneLabel() }
        binding.switchSnooze.setOnCheckedChangeListener { _, _ -> updateSnoozeLabel() }

        binding.cardPickRingtone.setOnClickListener {
            val intent = Intent(this, RingtonePickerActivity::class.java).apply {
                putExtra(
                    RingtonePickerActivity.EXTRA_CURRENT_URI,
                    selectedRingtoneUri ?: prefs.defaultRingtoneUri
                )
            }
            ringtoneLauncher.launch(intent)
        }

        binding.cardSnooze.setOnClickListener { showSnoozeDialog() }
        binding.cardRingDuration.setOnClickListener { showRingDurationDialog() }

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

    private val countdownHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val countdownTicker = object : Runnable {
        override fun run() {
            updateTimeRemaining()
            countdownHandler.postDelayed(this, 15_000L)
        }
    }

    override fun onResume() {
        super.onResume()
        countdownHandler.post(countdownTicker)
    }

    override fun onPause() {
        countdownHandler.removeCallbacks(countdownTicker)
        super.onPause()
    }

    private fun updateTimeRemaining() {
        val (hour24, minute) = getWheelTime24()
        binding.tvTimeRemaining.text = AlarmScheduler.formatRemainingTime(
            hour = hour24,
            minute = minute,
            repeatDays = repeatDays,
            prefix = "Alarm in"
        )
    }

    private fun setupWheels() {
        binding.wheelHour.items = (1..12).map { String.format("%02d", it) }
        binding.wheelHour.wrapAround = true
        binding.wheelHour.onValueChanged = { _, _ -> updateTimeRemaining() }

        binding.wheelMinute.items = (0..59).map { String.format("%02d", it) }
        binding.wheelMinute.wrapAround = true
        binding.wheelMinute.onValueChanged = { _, _ -> updateTimeRemaining() }

        binding.wheelAmPm.items = listOf("AM", "PM")
        binding.wheelAmPm.wrapAround = false
        binding.wheelAmPm.onValueChanged = { _, _ -> updateTimeRemaining() }
    }

    private fun setWheelTime24(hour24: Int, minute: Int) {
        val isPm = hour24 >= 12
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        binding.wheelHour.setSelectedIndexSilent(hour12 - 1)
        binding.wheelMinute.setSelectedIndexSilent(minute.coerceIn(0, 59))
        binding.wheelAmPm.setSelectedIndexSilent(if (isPm) 1 else 0)
    }

    private fun getWheelTime24(): Pair<Int, Int> {
        val hour12 = binding.wheelHour.selectedIndex + 1 // 1..12
        val minute = binding.wheelMinute.selectedIndex // 0..59
        val isPm = binding.wheelAmPm.selectedIndex == 1
        val hour24 = when {
            !isPm && hour12 == 12 -> 0
            isPm && hour12 == 12 -> 12
            isPm -> hour12 + 12
            else -> hour12
        }
        return hour24 to minute
    }

    private fun dayMapping(): List<Pair<TextView, Int>> = listOf(
        binding.dayMon to Calendar.MONDAY,
        binding.dayTue to Calendar.TUESDAY,
        binding.dayWed to Calendar.WEDNESDAY,
        binding.dayThu to Calendar.THURSDAY,
        binding.dayFri to Calendar.FRIDAY,
        binding.daySat to Calendar.SATURDAY,
        binding.daySun to Calendar.SUNDAY
    )

    private fun setupDayButtons() {
        dayMapping().forEach { (view, calDay) ->
            view.setOnClickListener {
                if (repeatDays.contains(calDay)) {
                    repeatDays.remove(calDay)
                } else {
                    repeatDays.add(calDay)
                }
                updateRepeatUi()
            }
        }
    }

    private fun updateRepeatUi() {
        val selectedColor = ContextCompat.getColor(this, R.color.accent_primary)
        val unselectedColor = ContextCompat.getColor(this, R.color.text_secondary)
        dayMapping().forEach { (view, calDay) ->
            val selected = repeatDays.contains(calDay)
            view.isSelected = selected
            view.setTextColor(if (selected) selectedColor else unselectedColor)
        }

        val summary = when {
            repeatDays.isEmpty() -> "Once"
            repeatDays.size == 7 -> "Everyday"
            repeatDays.size == 1 -> when (repeatDays.first()) {
                Calendar.SUNDAY -> "Every Sunday"
                Calendar.MONDAY -> "Every Monday"
                Calendar.TUESDAY -> "Every Tuesday"
                Calendar.WEDNESDAY -> "Every Wednesday"
                Calendar.THURSDAY -> "Every Thursday"
                Calendar.FRIDAY -> "Every Friday"
                Calendar.SATURDAY -> "Every Saturday"
                else -> "Once"
            }
            repeatDays == setOf(2, 3, 4, 5, 6) -> "Weekdays (M–F)"
            repeatDays == setOf(1, 7) -> "Weekends"
            else -> {
                val ordered = listOf(2 to "M", 3 to "T", 4 to "W", 5 to "T", 6 to "F", 7 to "S", 1 to "S")
                "Every " + ordered.filter { repeatDays.contains(it.first) }.joinToString(",") { it.second }
            }
        }
        binding.tvRepeatSummary.text = summary
        updateTimeRemaining()
    }

    private fun updateRingtoneLabel() {
        if (!binding.switchSound.isChecked) {
            binding.tvAlarmRingtone.text = "Muted (vibrate only)"
            binding.tvAlarmRingtone.setTextColor(ContextCompat.getColor(this, R.color.text_tertiary))
            return
        }
        binding.tvAlarmRingtone.text = selectedRingtoneTitle
            ?.takeIf { it.isNotBlank() }
            ?: prefs.defaultRingtoneTitle
        binding.tvAlarmRingtone.setTextColor(ContextCompat.getColor(this, R.color.accent_primary))
    }

    private fun updateSnoozeLabel() {
        if (!binding.switchSnooze.isChecked) {
            binding.tvSnoozeValue.text = "Off"
            binding.tvSnoozeValue.setTextColor(ContextCompat.getColor(this, R.color.text_tertiary))
            return
        }
        binding.tvSnoozeValue.text = AlarmItem.formatDurationLabel(selectedSnoozeSeconds)
        binding.tvSnoozeValue.setTextColor(ContextCompat.getColor(this, R.color.accent_primary))
    }

    private fun updateRingDurationLabel() {
        binding.tvRingDurationValue.text = "${selectedRingDurationSeconds} seconds"
    }

    private fun showRingDurationDialog() {
        val dialogBinding = DialogDurationPickerBinding.inflate(layoutInflater)
        dialogBinding.toggleUnit.visibility = View.GONE
        dialogBinding.tilValue.hint = "Seconds to ring (3–600)"
        dialogBinding.etValue.setText(selectedRingDurationSeconds.toString())

        val presets = listOf(5, 10, 15, 30, 60, 120)
        presets.forEach { sec ->
            val chip = Chip(this).apply {
                text = if (sec >= 60) "${sec / 60}m" else "${sec}s"
                isCheckable = true
                isChecked = sec == selectedRingDurationSeconds
                setOnClickListener {
                    dialogBinding.etValue.setText(sec.toString())
                }
            }
            dialogBinding.chipGroupPresets.addView(chip)
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Auto-stop ring duration")
            .setMessage("The alarm turns off automatically after this many seconds.")
            .setView(dialogBinding.root)
            .setPositiveButton("Set") { _, _ ->
                val raw = dialogBinding.etValue.text?.toString()?.trim()?.toIntOrNull()
                if (raw == null || raw < AppPreferences.MIN_RING_SECONDS || raw > AppPreferences.MAX_RING_SECONDS) {
                    Toast.makeText(this, "Enter 3–600 seconds", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                selectedRingDurationSeconds = raw
                updateRingDurationLabel()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showSnoozeDialog() {
        val dialogBinding = DialogDurationPickerBinding.inflate(layoutInflater)
        dialogBinding.toggleUnit.visibility = View.VISIBLE

        var isSeconds = !(selectedSnoozeSeconds >= 60 && selectedSnoozeSeconds % 60 == 0)
        if (isSeconds) {
            dialogBinding.toggleUnit.check(dialogBinding.btnUnitSec.id)
            dialogBinding.tilValue.hint = "Snooze value (seconds, 3–3600)"
            dialogBinding.etValue.setText(selectedSnoozeSeconds.toString())
        } else {
            dialogBinding.toggleUnit.check(dialogBinding.btnUnitMin.id)
            dialogBinding.tilValue.hint = "Snooze value (minutes, 1–60)"
            dialogBinding.etValue.setText((selectedSnoozeSeconds / 60).toString())
        }

        dialogBinding.toggleUnit.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            isSeconds = checkedId == dialogBinding.btnUnitSec.id
            dialogBinding.tilValue.hint = if (isSeconds) {
                "Snooze value (seconds, 3–3600)"
            } else {
                "Snooze value (minutes, 1–60)"
            }
        }

        val presets = listOf(10 to "10s", 30 to "30s", 60 to "1m", 300 to "5m", 600 to "10m")
        presets.forEach { (sec, label) ->
            val chip = Chip(this).apply {
                text = label
                isCheckable = true
                isChecked = sec == selectedSnoozeSeconds
                setOnClickListener {
                    val useMin = sec >= 60 && sec % 60 == 0
                    isSeconds = !useMin
                    dialogBinding.toggleUnit.check(
                        if (useMin) dialogBinding.btnUnitMin.id else dialogBinding.btnUnitSec.id
                    )
                    dialogBinding.etValue.setText((if (useMin) sec / 60 else sec).toString())
                }
            }
            dialogBinding.chipGroupPresets.addView(chip)
        }

        MaterialAlertDialogBuilder(this)
            .setTitle("Snooze duration")
            .setMessage("Choose seconds or minutes for the Snooze button.")
            .setView(dialogBinding.root)
            .setPositiveButton("Set") { _, _ ->
                val raw = dialogBinding.etValue.text?.toString()?.trim()?.toIntOrNull()
                if (raw == null || raw <= 0) {
                    Toast.makeText(this, "Enter a valid number", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val totalSec = if (isSeconds) raw else raw * 60
                if (totalSec < AppPreferences.MIN_SNOOZE_SECONDS || totalSec > AppPreferences.MAX_SNOOZE_SECONDS) {
                    Toast.makeText(
                        this,
                        if (isSeconds) "Enter 3–3600 seconds" else "Enter 1–60 minutes",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setPositiveButton
                }
                selectedSnoozeSeconds = totalSec
                binding.switchSnooze.isChecked = true
                updateSnoozeLabel()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun saveAlarm() {
        val (hour24, minute) = getWheelTime24()
        val id = if (editingAlarmId != -1) editingAlarmId else prefs.nextAlarmId()
        val alarm = AlarmItem(
            id = id,
            hour = hour24,
            minute = minute,
            label = binding.etLabel.text?.toString()?.trim() ?: "",
            enabled = true,
            repeatDays = repeatDays.toSet(),
            ringDurationSeconds = selectedRingDurationSeconds,
            ringtoneUri = selectedRingtoneUri,
            ringtoneTitle = selectedRingtoneTitle,
            vibrate = prefs.defaultVibrate,
            soundEnabled = binding.switchSound.isChecked,
            snoozeEnabled = binding.switchSnooze.isChecked,
            snoozeSeconds = selectedSnoozeSeconds
        )

        repo.save(alarm)
        AlarmScheduler.schedule(this, alarm)
        Toast.makeText(
            this,
            "Alarm saved · ${selectedRingDurationSeconds}s ring",
            Toast.LENGTH_SHORT
        ).show()
        finish()
    }

    companion object {
        const val EXTRA_ALARM_ID = "extra_alarm_id"
    }
}
