package com.zaid.studysync.ui.notes

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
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
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.TimeFormatter
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.attachInputPolish
import com.zaid.studysync.utils.setLoadingState
import kotlinx.coroutines.launch

class NoteEditorFragment : Fragment() {

    private val viewModel: NotesViewModel by viewModels()

    private lateinit var btnCloseNoteEditor: View
    private lateinit var btnSaveNote: MaterialButton
    private lateinit var etNoteEditorTitle: EditText
    private lateinit var tvEditorTimestamp: TextView
    private lateinit var etNoteEditorBody: EditText

    private var noteId: String = ""
    private var roomId: String = ""
    private var lectureTitle: String = ""
    private var timestampSeconds: Int = 0

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_note_editor, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnCloseNoteEditor = view.findViewById(R.id.btnCloseNoteEditor)
        btnSaveNote = view.findViewById(R.id.btnSaveNote)
        etNoteEditorTitle = view.findViewById(R.id.etNoteEditorTitle)
        tvEditorTimestamp = view.findViewById(R.id.tvEditorTimestamp)
        etNoteEditorBody = view.findViewById(R.id.etNoteEditorBody)

        etNoteEditorTitle.attachInputPolish(null)
        etNoteEditorBody.attachInputPolish(null)
        AnimationUtils.applyColoredShadow(btnSaveNote, R.color.primary_indigo)

        noteId = arguments?.getString(NoteDetailFragment.ARG_NOTE_ID).orEmpty()
        roomId = arguments?.getString(NoteDetailFragment.ARG_ROOM_ID).orEmpty()
        lectureTitle = arguments?.getString(NoteDetailFragment.ARG_LECTURE_TITLE).orEmpty()
        timestampSeconds = arguments?.getInt(NoteDetailFragment.ARG_TIMESTAMP_SEC, 0) ?: 0
        val title = arguments?.getString(NoteDetailFragment.ARG_TITLE).orEmpty()
        val timestamp = arguments?.getString(NoteDetailFragment.ARG_TIMESTAMP).orEmpty().ifEmpty {
            TimeFormatter.formatVideoSeconds(timestampSeconds)
        }
        val content = arguments?.getString(NoteDetailFragment.ARG_CONTENT).orEmpty()

        etNoteEditorTitle.setText(title)
        tvEditorTimestamp.text = timestamp
        etNoteEditorBody.setText(content)

        btnCloseNoteEditor.setOnClickListener {
            findNavController().navigateUp()
        }

        btnSaveNote.setOnClickListener {
            val enteredTitle = etNoteEditorTitle.text.toString().trim()
            val enteredBody = etNoteEditorBody.text.toString().trim()
            if (enteredTitle.isEmpty()) {
                etNoteEditorTitle.error = "Title is required"
                etNoteEditorTitle.requestFocus()
                return@setOnClickListener
            }
            etNoteEditorTitle.error = null
            viewModel.saveNote(
                existingNoteId = noteId.ifBlank { null },
                roomId = roomId,
                lectureTitle = lectureTitle,
                title = enteredTitle,
                content = enteredBody,
                videoTimestampSeconds = timestampSeconds
            )
        }

        view.findViewById<View>(R.id.btnFormatBold).setOnClickListener {
            etNoteEditorBody.append(" **bold**")
        }
        view.findViewById<View>(R.id.btnFormatItalic).setOnClickListener {
            etNoteEditorBody.append(" *italic*")
        }
        view.findViewById<View>(R.id.btnFormatList).setOnClickListener {
            etNoteEditorBody.append("\n- ")
        }
        view.findViewById<View>(R.id.btnFormatLink).setOnClickListener {
            etNoteEditorBody.append(" [link](https://)")
        }
        view.findViewById<View>(R.id.btnFormatImage).setOnClickListener {
            Toast.makeText(
                requireContext(),
                "Image attachments will be supported once storage is connected",
                Toast.LENGTH_SHORT
            ).show()
        }

        observeSaveState()
    }

    private fun observeSaveState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.saveNoteState.collect { state ->
                    when (state) {
                        is UiState.Idle -> {
                            btnSaveNote.setLoadingState(false, "Save")
                        }
                        is UiState.Loading -> {
                            btnSaveNote.setLoadingState(true, "Save")
                        }
                        is UiState.Success -> {
                            btnSaveNote.setLoadingState(false, "Save")
                            Toast.makeText(requireContext(), "Note saved", Toast.LENGTH_SHORT).show()
                            viewModel.resetMutationStates()
                            findNavController().navigateUp()
                        }
                        is UiState.Error -> {
                            btnSaveNote.setLoadingState(false, "Save")
                            Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                            viewModel.resetMutationStates()
                        }
                    }
                }
            }
        }
    }
}
