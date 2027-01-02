package com.pulsealarm.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.pulsealarm.app.alarm.AlarmScheduler
import com.pulsealarm.app.data.AlarmRepository
import com.pulsealarm.app.data.AppPreferences
import com.pulsealarm.app.databinding.ActivityNotesBinding

class NotesActivity : AppCompatActivity() {

    private lateinit var binding: ActivityNotesBinding
    private lateinit var repo: AlarmRepository
    private lateinit var prefs: AppPreferences
    private lateinit var adapter: NoteAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityNotesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.applyTopInsetPadding(binding.headerTextContainer)
        EdgeToEdgeHelper.applyBottomInsetPadding(binding.bottomControlsContainer)

        repo = AlarmRepository(this)
        prefs = AppPreferences(this)

        adapter = NoteAdapter(
            onToggle = { note, enabled ->
                val updated = repo.setEnabled(note.id, enabled)
                if (updated != null) {
                    if (enabled) {
                        AlarmScheduler.schedule(this, updated)
                        val remaining = AlarmScheduler.formatRemainingTime(
                            hour = updated.hour,
                            minute = updated.minute,
                            repeatDays = updated.repeatDays,
                            prefix = "Note set in"
                        )
                        Toast.makeText(this, remaining, Toast.LENGTH_SHORT).show()
                    } else {
                        AlarmScheduler.cancel(this, updated.id)
                    }
                    refreshNotes()
                }
            },
            onClick = { note ->
                val intent = Intent(this, NoteEditActivity::class.java).apply {
                    putExtra(NoteEditActivity.EXTRA_NOTE_ID, note.id)
                }
                startActivity(intent)
            }
        )

        binding.rvNotes.layoutManager = LinearLayoutManager(this)
        binding.rvNotes.adapter = adapter

        binding.tabAlarm.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            startActivity(intent)
            overridePendingTransition(0, 0)
            finish()
        }

        binding.tabNotes.setOnClickListener {
            binding.rvNotes.smoothScrollToPosition(0)
        }

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.fabAddNote.setOnClickListener {
            startActivity(Intent(this, NoteEditActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        refreshNotes()
    }

    private fun refreshNotes() {
        val notes = repo.getAll().filter { it.isNote }
        adapter.submitList(notes)
        binding.emptyState.visibility = if (notes.isEmpty()) View.VISIBLE else View.GONE
        binding.rvNotes.visibility = if (notes.isEmpty()) View.GONE else View.VISIBLE
        binding.tvNextNote.text = AlarmScheduler.getNextNoteSummary(notes)
            ?: "No upcoming notes"
    }
}
