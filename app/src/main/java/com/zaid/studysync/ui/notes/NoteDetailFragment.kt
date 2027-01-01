package com.zaid.studysync.ui.notes

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.ui.common.HoldToConfirmDialog
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.TimeFormatter
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.launch

class NoteDetailFragment : Fragment() {

    companion object {
        const val ARG_NOTE_ID = "arg_note_id"
        const val ARG_ROOM_ID = "arg_room_id"
        const val ARG_LECTURE_TITLE = "arg_lecture_title"
        const val ARG_TIMESTAMP_SEC = "arg_timestamp_sec"
        const val ARG_TIMESTAMP = "arg_timestamp"
        const val ARG_DATE = "arg_date"
        const val ARG_TITLE = "arg_title"
        const val ARG_CONTENT = "arg_content"
    }

    private val viewModel: NotesViewModel by viewModels()

    private lateinit var btnBackNoteDetail: View
    private lateinit var btnEditNote: View
    private lateinit var btnDeleteNote: View
    private lateinit var tvNoteDetailTitle: TextView
    private lateinit var tvNoteDetailDate: TextView
    private lateinit var tvNoteDetailTimestampLabel: TextView
    private lateinit var tvNoteDetailBody: TextView
    private lateinit var btnJumpToVideoNote: MaterialButton

    private var noteId: String = ""
    private var roomId: String = ""
    private var lectureTitle: String = ""
    private var timestampSeconds: Int = 0
    private var currentTimestamp: String = "00:00"
    private var currentDate: String = ""
    private var currentTitle: String = ""
    private var currentContent: String = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_note_detail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnBackNoteDetail = view.findViewById(R.id.btnBackNoteDetail)
        btnEditNote = view.findViewById(R.id.btnEditNote)
        btnDeleteNote = view.findViewById(R.id.btnDeleteNote)
        tvNoteDetailTitle = view.findViewById(R.id.tvNoteDetailTitle)
        tvNoteDetailDate = view.findViewById(R.id.tvNoteDetailDate)
        tvNoteDetailTimestampLabel = view.findViewById(R.id.tvNoteDetailTimestampLabel)
        tvNoteDetailBody = view.findViewById(R.id.tvNoteDetailBody)
        btnJumpToVideoNote = view.findViewById(R.id.btnJumpToVideoNote)
        AnimationUtils.applyColoredShadow(btnJumpToVideoNote, R.color.secondary_emerald)

        noteId = arguments?.getString(ARG_NOTE_ID).orEmpty()
        roomId = arguments?.getString(ARG_ROOM_ID).orEmpty()
        lectureTitle = arguments?.getString(ARG_LECTURE_TITLE).orEmpty()
        timestampSeconds = arguments?.getInt(ARG_TIMESTAMP_SEC, 0) ?: 0
        currentTimestamp = arguments?.getString(ARG_TIMESTAMP).orEmpty().ifEmpty {
            TimeFormatter.formatVideoSeconds(timestampSeconds)
        }
        currentDate = arguments?.getString(ARG_DATE).orEmpty()
        currentTitle = arguments?.getString(ARG_TITLE).orEmpty()
        currentContent = arguments?.getString(ARG_CONTENT).orEmpty()

        bindUi()

        btnBackNoteDetail.setOnClickListener {
            findNavController().navigateUp()
        }

        btnEditNote.setOnClickListener {
            val args = Bundle().apply {
                putString(ARG_NOTE_ID, noteId)
                putString(ARG_ROOM_ID, roomId)
                putString(ARG_LECTURE_TITLE, lectureTitle)
                putInt(ARG_TIMESTAMP_SEC, timestampSeconds)
                putString(ARG_TITLE, currentTitle)
                putString(ARG_TIMESTAMP, currentTimestamp)
                putString(ARG_CONTENT, currentContent)
            }
            findNavController().navigate(R.id.action_noteDetail_to_noteEditor, args)
        }

        btnDeleteNote.setOnClickListener {
            if (noteId.isBlank()) {
                findNavController().navigateUp()
                return@setOnClickListener
            }
            HoldToConfirmDialog.show(
                context = requireContext(),
                title = "Delete Note?",
                message = "Press and hold to permanently remove this private study note.",
                holdLabel = "Hold to Delete Note",
                iconResId = R.drawable.ic_trash,
                onConfirmed = { viewModel.deleteNote(noteId) }
            )
        }

        btnJumpToVideoNote.setOnClickListener {
            Toast.makeText(requireContext(), "Video player sync will open in a later step", Toast.LENGTH_SHORT).show()
        }

        viewModel.startObserving()
        observeStates()
    }

    private fun bindUi() {
        tvNoteDetailTitle.text = currentTitle
        tvNoteDetailDate.text = if (lectureTitle.isNotBlank() && currentDate.isNotBlank()) {
            "$currentDate  •  $lectureTitle"
        } else {
            currentDate
        }
        tvNoteDetailTimestampLabel.text = "TIMESTAMP $currentTimestamp"
        tvNoteDetailBody.text = currentContent
        btnJumpToVideoNote.text = "Jump to Video Timestamp ($currentTimestamp)"
    }

    private fun observeStates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.notesState.collect { state ->
                        if (state is UiState.Success && noteId.isNotBlank()) {
                            val updated = state.data.firstOrNull { it.id == noteId } ?: return@collect
                            roomId = updated.roomId
                            lectureTitle = updated.lectureTitle
                            timestampSeconds = updated.videoTimestampSeconds
                            currentTimestamp = TimeFormatter.formatVideoSeconds(updated.videoTimestampSeconds)
                            currentDate = TimeFormatter.formatDateHeader(updated.createdAt)
                            currentTitle = updated.title
                            currentContent = updated.content
                            bindUi()
                        }
                    }
                }

                launch {
                    viewModel.deleteNoteState.collect { state ->
                        when (state) {
                            is UiState.Loading -> {
                                btnDeleteNote.isEnabled = false
                            }
                            is UiState.Success -> {
                                btnDeleteNote.isEnabled = true
                                Toast.makeText(requireContext(), "Note deleted", Toast.LENGTH_SHORT).show()
                                viewModel.resetMutationStates()
                                findNavController().navigateUp()
                            }
                            is UiState.Error -> {
                                btnDeleteNote.isEnabled = true
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                                viewModel.resetMutationStates()
                            }
                            is UiState.Idle -> {
                                btnDeleteNote.isEnabled = true
                            }
                        }
                    }
                }
            }
        }
    }
}
