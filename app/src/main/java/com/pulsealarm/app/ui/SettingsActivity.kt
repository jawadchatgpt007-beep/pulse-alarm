package com.pulsealarm.app.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.pulsealarm.app.BuildConfig
import com.pulsealarm.app.alarm.AlarmRingingService
import com.pulsealarm.app.alarm.AlarmScheduler
import com.pulsealarm.app.alarm.RingtoneHelper
import com.pulsealarm.app.data.AppPreferences
import com.pulsealarm.app.databinding.ActivitySettingsBinding
import com.pulsealarm.app.update.GitHubUpdater
import com.pulsealarm.app.update.ReleaseInfo
import com.pulsealarm.app.update.UpdateCheckResult
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: AppPreferences
    private var pendingRelease: ReleaseInfo? = null
    private var waitingForInstallPermission = false

    private val installPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (waitingForInstallPermission) {
            waitingForInstallPermission = false
            if (GitHubUpdater.canInstallPackages(this)) {
                downloadAndInstallPendingRelease()
            } else {
                Toast.makeText(
                    this,
                    "Permission needed to install updates inside the app.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private val inAppRingtoneLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data ?: return@registerForActivityResult
            val uri = data.getStringExtra(RingtonePickerActivity.RESULT_URI)
            val title = data.getStringExtra(RingtonePickerActivity.RESULT_TITLE)
                ?: RingtoneHelper.resolveTitle(this, uri)
            prefs.defaultRingtoneUri = uri
            prefs.defaultRingtoneTitle = title
            binding.tvSelectedRingtone.text = title
            Toast.makeText(this, "Ringtone set to $title", Toast.LENGTH_SHORT).show()
        }
    }

    private val systemRingtoneLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (pickedUri != null) {
                val uriStr = pickedUri.toString()
                val title = RingtoneHelper.resolveTitle(this, uriStr)
                prefs.defaultRingtoneUri = uriStr
                prefs.defaultRingtoneTitle = title
                binding.tvSelectedRingtone.text = title
                Toast.makeText(this, "Selected: $title", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarPadding(binding.root)

        prefs = AppPreferences(this)

        binding.btnBack.setOnClickListener { finish() }
        binding.tvCurrentVersion.text = "PulseAlarm v${BuildConfig.VERSION_NAME}"

        // Auto-stop duration
        val currentSecs = prefs.defaultRingDurationSeconds
        binding.etDefaultSeconds.setText(currentSecs.toString())
        selectDurationChip(currentSecs)

        binding.chip5s.setOnClickListener { saveDefaultSeconds(5) }
        binding.chip10s.setOnClickListener { saveDefaultSeconds(10) }
        binding.chip15s.setOnClickListener { saveDefaultSeconds(15) }
        binding.chip30s.setOnClickListener { saveDefaultSeconds(30) }
        binding.chip60s.setOnClickListener { saveDefaultSeconds(60) }

        binding.btnSaveSeconds.setOnClickListener {
            val entered = binding.etDefaultSeconds.text?.toString()?.trim()?.toIntOrNull()
            if (entered == null || entered < AppPreferences.MIN_RING_SECONDS || entered > AppPreferences.MAX_RING_SECONDS) {
                Toast.makeText(
                    this,
                    "Enter seconds between ${AppPreferences.MIN_RING_SECONDS} and ${AppPreferences.MAX_RING_SECONDS}",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            saveDefaultSeconds(entered)
        }

        // Snooze duration (seconds or minutes)
        setupDefaultSnoozeControls()

        // Ringtone section
        binding.tvSelectedRingtone.text = prefs.defaultRingtoneTitle
        binding.btnBrowseTones.setOnClickListener {
            val intent = Intent(this, RingtonePickerActivity::class.java).apply {
                putExtra(RingtonePickerActivity.EXTRA_CURRENT_URI, prefs.defaultRingtoneUri)
            }
            inAppRingtoneLauncher.launch(intent)
        }

        binding.btnSystemRingtonePicker.setOnClickListener {
            launchNativeSystemRingtonePicker()
        }

        binding.switchDefaultVibrate.isChecked = prefs.defaultVibrate
        binding.switchDefaultVibrate.setOnCheckedChangeListener { _, isChecked ->
            prefs.defaultVibrate = isChecked
        }

        // GitHub Updater section
        binding.btnCheckUpdate.setOnClickListener { checkForUpdates() }
        binding.btnInstallUpdate.setOnClickListener { downloadAndInstallPendingRelease() }
        binding.btnOpenGithub.setOnClickListener {
            val browser = Intent(Intent.ACTION_VIEW, Uri.parse(GitHubUpdater.releasesPageUrl))
            startActivity(browser)
        }

        // Test alarm button (immediate)
        binding.btnTestAlarm.setOnClickListener {
            val secs = prefs.defaultRingDurationSeconds
            val intent = Intent(this, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_START
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, -999)
                putExtra(AlarmScheduler.EXTRA_LABEL, "Test Alarm (${secs}s)")
                putExtra(AlarmScheduler.EXTRA_DURATION_SECONDS, secs)
                putExtra(AlarmScheduler.EXTRA_RINGTONE_URI, prefs.defaultRingtoneUri)
                putExtra(AlarmScheduler.EXTRA_VIBRATE, prefs.defaultVibrate)
                putExtra(AlarmScheduler.EXTRA_SNOOZE_SECONDS, prefs.defaultSnoozeSeconds)
            }
            ContextCompat.startForegroundService(this, intent)
        }

        // Delayed 5s test via AlarmManager so user can lock their phone and confirm lock-screen ringing
        binding.btnTestLockedAlarm.setOnClickListener {
            val secs = prefs.defaultRingDurationSeconds
            AlarmScheduler.scheduleSnooze(
                context = this,
                alarmId = -998,
                snoozeSeconds = 5,
                label = "Lock-Screen Test (${secs}s)",
                durationSeconds = secs,
                ringtoneUri = prefs.defaultRingtoneUri,
                vibrate = prefs.defaultVibrate,
                soundEnabled = true,
                snoozeEnabled = true
            )
            Toast.makeText(
                this,
                "Lock your phone now — alarm will ring in 5 seconds!",
                Toast.LENGTH_LONG
            ).show()
        }

        // Persistent "Appear on top" permission (stays ON after closing app on Samsung One UI)
        binding.btnOverlayPerm.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.fromParts("package", packageName, null)
                )
                try {
                    startActivity(intent)
                } catch (_: Exception) {
                    openAppDetails()
                }
            } else {
                openAppDetails()
            }
        }

        // Full-screen intent permission (Android 14+)
        binding.btnFullScreenPerm.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.fromParts("package", packageName, null)
                )
                try {
                    startActivity(intent)
                } catch (_: Exception) {
                    openAppDetails()
                }
            } else {
                openAppDetails()
            }
        }

        // Battery optimization settings (crucial for Samsung One UI)
        binding.btnBatterySettings.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {
                openAppDetails()
            }
        }

        // Permissions helper
        binding.btnFixPermissions.setOnClickListener {
            openAppDetails()
        }

        refreshReliabilityStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshReliabilityStatus()
    }

    private fun openAppDetails() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
        startActivity(intent)
    }

    private fun refreshReliabilityStatus() {
        val nm = getSystemService(android.app.NotificationManager::class.java)
        val pm = getSystemService(android.os.PowerManager::class.java)
        val am = getSystemService(android.app.AlarmManager::class.java)

        val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            nm.areNotificationsEnabled()
        } else true

        val overlayOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else true

        val fullScreenOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm.canUseFullScreenIntent()
        } else true

        val exactOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else true

        val batteryUnrestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pm.isIgnoringBatteryOptimizations(packageName)
        } else true

        val lockScreenReady = overlayOk || fullScreenOk

        fun mark(ok: Boolean, text: String) = if (ok) "✓ $text" else "⚠ $text"

        val lockPopupLine = when {
            overlayOk && fullScreenOk -> "Lock-screen popup: Ready (Appear on top + Full-screen)"
            overlayOk -> "Lock-screen popup: Ready (Appear on top stays ON)"
            fullScreenOk -> "Lock-screen popup: Allowed (tap Appear on top if Samsung resets it)"
            else -> "Lock-screen popup: Off (tap Appear on top below)"
        }

        binding.tvPermissionStatus.text = listOf(
            mark(notifOk, "Notifications: ${if (notifOk) "Allowed" else "Blocked"}"),
            mark(lockScreenReady, lockPopupLine),
            mark(exactOk, "Exact alarms: ${if (exactOk) "Allowed" else "Off"}"),
            mark(batteryUnrestricted, "Battery: ${if (batteryUnrestricted) "Unrestricted" else "Optimized (may delay on Samsung)"}")
        ).joinToString("\n")

        binding.btnOverlayPerm.visibility = if (overlayOk) View.GONE else View.VISIBLE
        binding.btnFullScreenPerm.visibility = if (fullScreenOk || overlayOk) View.GONE else View.VISIBLE
        binding.btnBatterySettings.visibility = if (batteryUnrestricted) View.GONE else View.VISIBLE
    }

    private fun setupDefaultSnoozeControls() {
        fun updateHintAndLabel(isSeconds: Boolean) {
            binding.tilDefaultSnooze.hint = if (isSeconds) {
                "Snooze value (seconds, 3–3600)"
            } else {
                "Snooze value (minutes, 1–60)"
            }
        }

        fun reflectSnooze(totalSeconds: Int) {
            val useMinutes = totalSeconds >= 60 && totalSeconds % 60 == 0
            if (useMinutes) {
                binding.toggleSnoozeUnit.check(binding.btnSnoozeUnitMin.id)
                binding.etDefaultSnooze.setText((totalSeconds / 60).toString())
            } else {
                binding.toggleSnoozeUnit.check(binding.btnSnoozeUnitSec.id)
                binding.etDefaultSnooze.setText(totalSeconds.toString())
            }
            updateHintAndLabel(!useMinutes)
            binding.tvSnoozeSummary.text =
                "Current: ${com.pulsealarm.app.data.AlarmItem.formatDurationLabel(totalSeconds)} · shown on Stop/Snooze notification"
            when (totalSeconds) {
                10 -> binding.chipSnooze10s.isChecked = true
                30 -> binding.chipSnooze30s.isChecked = true
                60 -> binding.chipSnooze1m.isChecked = true
                300 -> binding.chipSnooze5m.isChecked = true
                600 -> binding.chipSnooze10m.isChecked = true
                else -> binding.chipGroupSnooze.clearCheck()
            }
        }

        fun saveSnooze(totalSeconds: Int) {
            prefs.defaultSnoozeSeconds = totalSeconds
            reflectSnooze(totalSeconds)
            Toast.makeText(
                this,
                "Default snooze set to ${com.pulsealarm.app.data.AlarmItem.formatDurationLabel(totalSeconds)}",
                Toast.LENGTH_SHORT
            ).show()
        }

        reflectSnooze(prefs.defaultSnoozeSeconds)

        binding.toggleSnoozeUnit.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                updateHintAndLabel(checkedId == binding.btnSnoozeUnitSec.id)
            }
        }

        binding.chipSnooze10s.setOnClickListener { saveSnooze(10) }
        binding.chipSnooze30s.setOnClickListener { saveSnooze(30) }
        binding.chipSnooze1m.setOnClickListener { saveSnooze(60) }
        binding.chipSnooze5m.setOnClickListener { saveSnooze(300) }
        binding.chipSnooze10m.setOnClickListener { saveSnooze(600) }

        binding.btnSaveSnooze.setOnClickListener {
            val raw = binding.etDefaultSnooze.text?.toString()?.trim()?.toIntOrNull()
            val isSeconds = binding.toggleSnoozeUnit.checkedButtonId == binding.btnSnoozeUnitSec.id
            if (raw == null || raw <= 0) {
                Toast.makeText(this, "Enter a valid snooze duration", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val totalSeconds = if (isSeconds) raw else raw * 60
            if (totalSeconds < AppPreferences.MIN_SNOOZE_SECONDS || totalSeconds > AppPreferences.MAX_SNOOZE_SECONDS) {
                Toast.makeText(
                    this,
                    if (isSeconds) "Enter 3–3600 seconds" else "Enter 1–60 minutes",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            saveSnooze(totalSeconds)
        }
    }

    private fun saveDefaultSeconds(seconds: Int) {
        prefs.defaultRingDurationSeconds = seconds
        binding.etDefaultSeconds.setText(seconds.toString())
        selectDurationChip(seconds)
        Toast.makeText(this, "Default auto-stop set to ${seconds}s", Toast.LENGTH_SHORT).show()
    }

    private fun selectDurationChip(seconds: Int) {
        when (seconds) {
            5 -> binding.chip5s.isChecked = true
            10 -> binding.chip10s.isChecked = true
            15 -> binding.chip15s.isChecked = true
            30 -> binding.chip30s.isChecked = true
            60 -> binding.chip60s.isChecked = true
            else -> binding.chipGroupDuration.clearCheck()
        }
    }

    private fun launchNativeSystemRingtonePicker() {
        val currentUri = prefs.defaultRingtoneUri?.let { Uri.parse(it) }
            ?: RingtoneHelper.getDefaultAlarmUri(this)
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(
                RingtoneManager.EXTRA_RINGTONE_TYPE,
                RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_RINGTONE
            )
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Samsung / System Ringtone")
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        }
        try {
            systemRingtoneLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "System ringtone picker not available", Toast.LENGTH_SHORT).show()
        }
    }

    private fun checkForUpdates() {
        binding.btnCheckUpdate.isEnabled = false
        binding.tvUpdateStatus.text = "Checking GitHub Releases..."
        binding.tvReleaseNotes.visibility = View.GONE
        binding.btnInstallUpdate.visibility = View.GONE
        binding.progressUpdate.visibility = View.GONE

        lifecycleScope.launch {
            when (val result = GitHubUpdater.checkLatestRelease()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val rel = result.release
                    pendingRelease = rel
                    prefs.lastCheckedVersion = rel.versionName
                    val sizeText = GitHubUpdater.formatBytes(rel.apkSizeBytes)
                    binding.tvUpdateStatus.text = if (sizeText.isNotBlank()) {
                        "Update available: v${rel.versionName} ($sizeText)"
                    } else {
                        "Update available: v${rel.versionName}"
                    }
                    binding.tvReleaseNotes.text = rel.releaseNotes
                    binding.tvReleaseNotes.visibility = View.VISIBLE
                    binding.btnInstallUpdate.visibility = if (rel.apkDownloadUrl != null) View.VISIBLE else View.GONE
                    binding.btnCheckUpdate.text = "Re-check"
                }

                is UpdateCheckResult.UpToDate -> {
                    pendingRelease = null
                    binding.tvUpdateStatus.text = "You're up to date (v${result.currentVersion})"
                }

                is UpdateCheckResult.NoReleasesYet -> {
                    pendingRelease = null
                    binding.tvUpdateStatus.text = "No releases published on GitHub yet."
                }

                is UpdateCheckResult.Error -> {
                    pendingRelease = null
                    binding.tvUpdateStatus.text = "Could not check updates: ${result.message}"
                }
            }
            binding.btnCheckUpdate.isEnabled = true
        }
    }

    private fun downloadAndInstallPendingRelease() {
        val release = pendingRelease ?: return
        val downloadUrl = release.apkDownloadUrl ?: return

        if (!GitHubUpdater.canInstallPackages(this)) {
            waitingForInstallPermission = true
            Toast.makeText(
                this,
                "Turn on 'Allow from this source' — the update will continue automatically.",
                Toast.LENGTH_LONG
            ).show()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName")
                )
                installPermissionLauncher.launch(intent)
            } else {
                GitHubUpdater.openInstallUnknownAppsSettings(this)
            }
            return
        }

        binding.btnInstallUpdate.isEnabled = false
        binding.btnCheckUpdate.isEnabled = false
        binding.progressUpdate.visibility = View.VISIBLE
        binding.progressUpdate.progress = 0
        binding.tvUpdateStatus.text = "Downloading v${release.versionName}... 0%"

        lifecycleScope.launch {
            try {
                val apkFile = GitHubUpdater.downloadApk(
                    context = this@SettingsActivity,
                    downloadUrl = downloadUrl
                ) { percent, _, _ ->
                    binding.progressUpdate.progress = percent
                    binding.tvUpdateStatus.text = "Downloading v${release.versionName}... $percent%"
                }
                binding.tvUpdateStatus.text = "Download complete! Opening installer..."
                GitHubUpdater.launchApkInstaller(this@SettingsActivity, apkFile)
            } catch (e: Exception) {
                binding.tvUpdateStatus.text = "Download failed: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                binding.btnInstallUpdate.isEnabled = true
                binding.btnCheckUpdate.isEnabled = true
            }
        }
    }
}
