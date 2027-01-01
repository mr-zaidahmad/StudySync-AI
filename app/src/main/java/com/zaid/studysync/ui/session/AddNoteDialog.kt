package com.zaid.studysync.ui.session

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.TimeFormatter
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.attachInputPolish
import com.zaid.studysync.utils.setLoadingState
import kotlinx.coroutines.launch

class AddNoteDialog : DialogFragment() {

    companion object {
        private const val ARG_TIMESTAMP_SECONDS = "arg_timestamp_seconds"

        fun newInstance(timestampSeconds: Int): AddNoteDialog {
            return AddNoteDialog().apply {
                arguments = Bundle().apply {
                    putInt(ARG_TIMESTAMP_SECONDS, timestampSeconds.coerceAtLeast(0))
                }
            }
        }
    }

    private val viewModel: SessionViewModel by activityViewModels()

    private lateinit var tvNoteTimestamp: TextView
    private lateinit var etAddNoteTitle: EditText
    private lateinit var etAddNoteContent: EditText
    private lateinit var btnCancelAddNote: MaterialButton
    private lateinit var btnSaveAddNote: MaterialButton

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.dialog_add_note, container, false)
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val width = (resources.displayMetrics.widthPixels * 0.90).toInt()
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvNoteTimestamp = view.findViewById(R.id.tvNoteTimestamp)
        etAddNoteTitle = view.findViewById(R.id.etAddNoteTitle)
        etAddNoteContent = view.findViewById(R.id.etAddNoteContent)
        btnCancelAddNote = view.findViewById(R.id.btnCancelAddNote)
        btnSaveAddNote = view.findViewById(R.id.btnSaveAddNote)

        etAddNoteTitle.attachInputPolish(etAddNoteTitle)
        etAddNoteContent.attachInputPolish(etAddNoteContent)
        AnimationUtils.applyColoredShadow(btnSaveAddNote, R.color.primary_indigo)

        val currentSeconds = arguments?.getInt(
            ARG_TIMESTAMP_SECONDS,
            viewModel.currentPositionSeconds.toInt().coerceAtLeast(0)
        ) ?: viewModel.currentPositionSeconds.toInt().coerceAtLeast(0)

        tvNoteTimestamp.text = "TIMESTAMP: ${TimeFormatter.formatVideoSeconds(currentSeconds)}"

        btnCancelAddNote.setOnClickListener {
            dismiss()
        }

        btnSaveAddNote.setOnClickListener {
            val title = etAddNoteTitle.text.toString().trim()
            val content = etAddNoteContent.text.toString().trim()
            if (title.isEmpty()) {
                etAddNoteTitle.error = "Note title is required"
                etAddNoteTitle.requestFocus()
                return@setOnClickListener
            }
            etAddNoteTitle.error = null
            viewModel.addNote(title, content, currentSeconds)
        }

        observeSaveState()
    }

    private fun observeSaveState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.addNoteState.collect { state ->
                    when (state) {
                        is UiState.Idle -> {
                            btnSaveAddNote.setLoadingState(false, "Save Note")
                        }
                        is UiState.Loading -> {
                            btnSaveAddNote.setLoadingState(true, "Save Note")
                        }
                        is UiState.Success -> {
                            btnSaveAddNote.setLoadingState(false, "Save Note")
                            Toast.makeText(
                                requireContext(),
                                "Private note saved at ${TimeFormatter.formatVideoSeconds(state.data.videoTimestampSeconds)}",
                                Toast.LENGTH_SHORT
                            ).show()
                            viewModel.resetAddNoteState()
                            dismiss()
                        }
                        is UiState.Error -> {
                            btnSaveAddNote.setLoadingState(false, "Save Note")
                            Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                            viewModel.resetAddNoteState()
                        }
                    }
                }
            }
        }
    }
}
