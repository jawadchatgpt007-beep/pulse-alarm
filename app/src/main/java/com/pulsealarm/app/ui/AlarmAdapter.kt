package com.pulsealarm.app.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.pulsealarm.app.R
import com.pulsealarm.app.data.AlarmItem
import com.pulsealarm.app.databinding.ItemAlarmBinding

class AlarmAdapter(
    private val defaultDurationSeconds: () -> Int,
    private val defaultRingtoneTitle: () -> String,
    private val onToggle: (AlarmItem, Boolean) -> Unit,
    private val onClick: (AlarmItem) -> Unit
) : RecyclerView.Adapter<AlarmAdapter.AlarmViewHolder>() {

    private var items: List<AlarmItem> = emptyList()

    fun submitList(newItems: List<AlarmItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AlarmViewHolder {
        val binding = ItemAlarmBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AlarmViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AlarmViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class AlarmViewHolder(private val binding: ItemAlarmBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(alarm: AlarmItem) {
            val ctx = binding.root.context
            val (timeStr, amPm) = alarm.formattedTime()
            binding.tvTime.text = timeStr
            binding.tvAmPm.text = amPm

            val metaParts = mutableListOf<String>()
            if (alarm.label.isNotBlank()) metaParts.add(alarm.label)
            metaParts.add(alarm.formattedDays())
            binding.tvMeta.text = metaParts.joinToString(" · ")

            val seconds = alarm.ringDurationSeconds ?: defaultDurationSeconds()
            val snoozeShort = AlarmItem.formatDurationShort(alarm.snoozeSeconds)
            binding.tvDurationBadge.text = "${seconds}s ring · Snooze $snoozeShort"

            val tone = alarm.ringtoneTitle?.takeIf { it.isNotBlank() } ?: defaultRingtoneTitle()
            binding.tvToneBadge.text = tone

            val primaryColor = ContextCompat.getColor(
                ctx,
                if (alarm.enabled) R.color.text_primary else R.color.text_tertiary
            )
            binding.tvTime.setTextColor(primaryColor)
            binding.root.alpha = if (alarm.enabled) 1f else 0.72f

            binding.switchEnabled.setOnCheckedChangeListener(null)
            binding.switchEnabled.isChecked = alarm.enabled
            binding.switchEnabled.setOnCheckedChangeListener { _, isChecked ->
                onToggle(alarm, isChecked)
            }

            binding.cardAlarm.setOnClickListener {
                onClick(alarm)
            }
        }
    }
}
