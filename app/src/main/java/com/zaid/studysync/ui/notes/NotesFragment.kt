package com.zaid.studysync.ui.notes

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.zaid.studysync.R
import com.zaid.studysync.ui.common.EmptyStateView
import com.zaid.studysync.utils.TimeFormatter
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.launch

class NotesFragment : Fragment() {

    private val viewModel: NotesViewModel by viewModels()

    private lateinit var btnAddNote: View
    private lateinit var etSearchNotes: EditText
    private lateinit var rvNotes: RecyclerView
    private lateinit var emptyNotes: EmptyStateView
    private lateinit var adapter: NotesAdapter

    private var notesList: List<NoteUiItem> = emptyList()
    private var currentState: UiState<*> = UiState.Loading

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_notes, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnAddNote = view.findViewById(R.id.btnAddNote)
        etSearchNotes = view.findViewById(R.id.etSearchNotes)
        rvNotes = view.findViewById(R.id.rvNotes)
        emptyNotes = view.findViewById(R.id.emptyNotes)

        adapter = NotesAdapter(emptyList()) { note ->
            val args = Bundle().apply {
                putString(NoteDetailFragment.ARG_NOTE_ID, note.id)
                putString(NoteDetailFragment.ARG_ROOM_ID, note.roomId)
                putString(NoteDetailFragment.ARG_LECTURE_TITLE, note.lectureTitle)
                putInt(NoteDetailFragment.ARG_TIMESTAMP_SEC, note.timestampSeconds)
                putString(NoteDetailFragment.ARG_TIMESTAMP, note.timestamp)
                putString(NoteDetailFragment.ARG_DATE, note.dateLabel)
                putString(NoteDetailFragment.ARG_TITLE, note.title)
                putString(NoteDetailFragment.ARG_CONTENT, note.content)
            }
            findNavController().navigate(R.id.action_notes_to_noteDetail, args)
        }
        rvNotes.layoutManager = LinearLayoutManager(requireContext())
        rvNotes.adapter = adapter

        btnAddNote.setOnClickListener {
            findNavController().navigate(R.id.action_notes_to_noteEditor)
        }

        etSearchNotes.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderNotes()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        viewModel.startObserving()
        observeNotes()
    }

    private fun observeNotes() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.notesState.collect { state ->
                    currentState = state
                    if (state is UiState.Success) {
                        notesList = state.data.map { note ->
                            NoteUiItem(
                                id = note.id,
                                roomId = note.roomId,
                                lectureTitle = note.lectureTitle,
                                timestampSeconds = note.videoTimestampSeconds,
                                timestamp = TimeFormatter.formatVideoSeconds(note.videoTimestampSeconds),
                                dateLabel = TimeFormatter.formatDateHeader(note.createdAt),
                                title = note.title,
                                content = note.content
                            )
                        }
                    }
                    renderNotes()
                }
            }
        }
    }

    private fun renderNotes() {
        when (val state = currentState) {
            is UiState.Loading, is UiState.Idle -> {
                rvNotes.visibility = View.GONE
                emptyNotes.showLoading("Loading your notes...")
                return
            }
            is UiState.Error -> {
                rvNotes.visibility = View.GONE
                emptyNotes.showError(
                    message = state.message,
                    onRetryClick = { viewModel.retry() }
                )
                return
            }
            is UiState.Success -> Unit
        }

        val query = etSearchNotes.text.toString().trim().lowercase()
        val filtered = if (query.isEmpty()) {
            notesList
        } else {
            notesList.filter {
                it.title.lowercase().contains(query) || it.content.lowercase().contains(query)
            }
        }
        adapter.updateItems(filtered)

        if (filtered.isEmpty()) {
            rvNotes.visibility = View.GONE
            emptyNotes.showEmpty(
                iconResId = R.drawable.ic_edit,
                title = if (query.isEmpty()) "No notes yet" else "No matching notes",
                message = if (query.isEmpty()) {
                    "Create notes while studying or tap + to add one."
                } else {
                    "No notes match \"$query\""
                },
                actionText = if (query.isEmpty()) "New Note" else null,
                onActionClick = if (query.isEmpty()) {
                    { findNavController().navigate(R.id.action_notes_to_noteEditor) }
                } else null
            )
        } else {
            emptyNotes.hide()
            rvNotes.visibility = View.VISIBLE
        }
    }
}
