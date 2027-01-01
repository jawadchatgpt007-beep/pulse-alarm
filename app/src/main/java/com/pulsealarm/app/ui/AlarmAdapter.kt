package com.pulsealarm.app.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.pulsealarm.app.R
import com.pulsealarm.app.data.AlarmItem
import com.pulsealarm.app.databinding.ItemAlarmBinding

class AlarmAdapter(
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

            binding.tvLabel.text = alarm.label.ifBlank { "Alarm" }
            binding.tvTime.text = timeStr
            binding.tvAmPm.text = amPm
            binding.tvDays.text = alarm.formattedDaysCompact()

            val activeMain = ContextCompat.getColor(ctx, R.color.text_primary)
            val muted = ContextCompat.getColor(ctx, R.color.text_tertiary)
            val accent = ContextCompat.getColor(ctx, R.color.accent_primary)

            if (alarm.enabled) {
                binding.tvLabel.setTextColor(activeMain)
                binding.tvTime.setTextColor(activeMain)
                binding.tvAmPm.setTextColor(activeMain)
                binding.tvDays.setTextColor(accent)
            } else {
                binding.tvLabel.setTextColor(muted)
                binding.tvTime.setTextColor(muted)
                binding.tvAmPm.setTextColor(muted)
                binding.tvDays.setTextColor(muted)
            }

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
