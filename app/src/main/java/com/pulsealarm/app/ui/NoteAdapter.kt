package com.pulsealarm.app.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.pulsealarm.app.R
import com.pulsealarm.app.data.AlarmItem
import com.pulsealarm.app.databinding.ItemNoteBinding

class NoteAdapter(
    private val onToggle: (AlarmItem, Boolean) -> Unit,
    private val onClick: (AlarmItem) -> Unit
) : RecyclerView.Adapter<NoteAdapter.NoteViewHolder>() {

    private var items: List<AlarmItem> = emptyList()

    fun submitList(newItems: List<AlarmItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NoteViewHolder {
        val binding = ItemNoteBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return NoteViewHolder(binding)
    }

    override fun onBindViewHolder(holder: NoteViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class NoteViewHolder(private val binding: ItemNoteBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(note: AlarmItem) {
            val ctx = binding.root.context
            val (timeStr, amPm) = note.formattedTime()

            binding.tvNotePreview.text = note.noteText.ifBlank { note.label.ifBlank { "Note" } }
            binding.tvTime.text = timeStr
            binding.tvAmPm.text = amPm
            binding.tvDays.text = note.formattedDaysCompact()

            val activeMain = ContextCompat.getColor(ctx, R.color.text_primary)
            val muted = ContextCompat.getColor(ctx, R.color.text_tertiary)
            val accent = ContextCompat.getColor(ctx, R.color.accent_primary)

            if (note.enabled) {
                binding.tvNotePreview.setTextColor(activeMain)
                binding.tvTime.setTextColor(activeMain)
                binding.tvAmPm.setTextColor(activeMain)
                binding.tvDays.setTextColor(accent)
            } else {
                binding.tvNotePreview.setTextColor(muted)
                binding.tvTime.setTextColor(muted)
                binding.tvAmPm.setTextColor(muted)
                binding.tvDays.setTextColor(muted)
            }

            binding.switchEnabled.setOnCheckedChangeListener(null)
            binding.switchEnabled.isChecked = note.enabled
            binding.switchEnabled.setOnCheckedChangeListener { _, isChecked ->
                onToggle(note, isChecked)
            }

            binding.cardNote.setOnClickListener {
                onClick(note)
            }
        }
    }
}
