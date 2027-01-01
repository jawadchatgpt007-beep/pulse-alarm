package com.pulsealarm.app.ui

import android.app.Activity
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.pulsealarm.app.R
import com.pulsealarm.app.alarm.RingtoneHelper
import com.pulsealarm.app.alarm.RingtoneOption
import com.pulsealarm.app.databinding.ActivityRingtonePickerBinding
import com.pulsealarm.app.databinding.ItemRingtoneBinding

class RingtonePickerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRingtonePickerBinding
    private var options: List<RingtoneOption> = emptyList()
    private var selectedUri: String? = null
    private var selectedTitle: String? = null
    private var playingUri: String? = null
    private var previewRingtone: Ringtone? = null
    private lateinit var adapter: ToneAdapter

    private val nativePickerLauncher = registerForActivityResult(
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
                returnResult(uriStr, title)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRingtonePickerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applySystemBarPadding(binding.root)

        selectedUri = intent.getStringExtra(EXTRA_CURRENT_URI)
        options = RingtoneHelper.getAllSystemRingtones(this)
        selectedTitle = options.firstOrNull { it.uri == selectedUri }?.title

        adapter = ToneAdapter()
        binding.rvRingtones.layoutManager = LinearLayoutManager(this)
        binding.rvRingtones.adapter = adapter

        binding.btnBack.setOnClickListener {
            stopPreview()
            finish()
        }

        binding.btnDone.setOnClickListener {
            stopPreview()
            if (selectedUri != null) {
                returnResult(
                    selectedUri!!,
                    selectedTitle ?: RingtoneHelper.resolveTitle(this, selectedUri)
                )
            } else {
                finish()
            }
        }

        binding.btnOpenNativePicker.setOnClickListener {
            stopPreview()
            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                putExtra(
                    RingtoneManager.EXTRA_RINGTONE_TYPE,
                    RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_RINGTONE
                )
                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Samsung / System Ringtone")
                putExtra(
                    RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                    selectedUri?.let { Uri.parse(it) } ?: RingtoneHelper.getDefaultAlarmUri(this@RingtonePickerActivity)
                )
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            }
            try {
                nativePickerLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(this, "Native ringtone picker unavailable", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun returnResult(uri: String, title: String) {
        stopPreview()
        val data = Intent().apply {
            putExtra(RESULT_URI, uri)
            putExtra(RESULT_TITLE, title)
        }
        setResult(Activity.RESULT_OK, data)
        finish()
    }

    private fun togglePreview(option: RingtoneOption) {
        if (playingUri == option.uri) {
            stopPreview()
            adapter.notifyDataSetChanged()
            return
        }
        stopPreview()
        try {
            previewRingtone = RingtoneManager.getRingtone(this, Uri.parse(option.uri))?.apply {
                play()
            }
            playingUri = option.uri
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to preview this tone", Toast.LENGTH_SHORT).show()
        }
        adapter.notifyDataSetChanged()
    }

    private fun stopPreview() {
        try {
            previewRingtone?.stop()
        } catch (_: Exception) {
        }
        previewRingtone = null
        playingUri = null
    }

    override fun onDestroy() {
        stopPreview()
        super.onDestroy()
    }

    private inner class ToneAdapter : RecyclerView.Adapter<ToneAdapter.ToneViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ToneViewHolder {
            val itemBinding = ItemRingtoneBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return ToneViewHolder(itemBinding)
        }

        override fun onBindViewHolder(holder: ToneViewHolder, position: Int) {
            holder.bind(options[position])
        }

        override fun getItemCount(): Int = options.size

        inner class ToneViewHolder(private val itemBinding: ItemRingtoneBinding) :
            RecyclerView.ViewHolder(itemBinding.root) {

            fun bind(option: RingtoneOption) {
                val isSelected = option.uri == selectedUri
                val isPlaying = option.uri == playingUri

                itemBinding.tvToneTitle.text = option.title
                itemBinding.tvToneCategory.text = option.category

                itemBinding.ivStatus.setImageResource(
                    if (isSelected) R.drawable.ic_check else R.drawable.ic_music_note
                )
                itemBinding.ivStatus.setColorFilter(
                    ContextCompat.getColor(
                        this@RingtonePickerActivity,
                        if (isSelected) R.color.accent_secondary else R.color.text_tertiary
                    )
                )
                itemBinding.cardTone.strokeColor = ContextCompat.getColor(
                    this@RingtonePickerActivity,
                    if (isSelected) R.color.accent_primary else R.color.bg_surface_stroke
                )

                itemBinding.btnPreview.setImageResource(
                    if (isPlaying) R.drawable.ic_stop else R.drawable.ic_play
                )
                itemBinding.btnPreview.setOnClickListener {
                    togglePreview(option)
                }

                itemBinding.cardTone.setOnClickListener {
                    selectedUri = option.uri
                    selectedTitle = option.title
                    togglePreview(option)
                }
            }
        }
    }

    companion object {
        const val EXTRA_CURRENT_URI = "extra_current_uri"
        const val RESULT_URI = "result_uri"
        const val RESULT_TITLE = "result_title"
    }
}
