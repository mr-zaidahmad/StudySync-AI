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

class RaiseDoubtDialog : DialogFragment() {

    companion object {
        private const val ARG_TIMESTAMP_SECONDS = "arg_timestamp_seconds"

        fun newInstance(timestampSeconds: Int): RaiseDoubtDialog {
            return RaiseDoubtDialog().apply {
                arguments = Bundle().apply {
                    putInt(ARG_TIMESTAMP_SECONDS, timestampSeconds.coerceAtLeast(0))
                }
            }
        }
    }

    private val viewModel: SessionViewModel by activityViewModels()

    private lateinit var tvDoubtTimestamp: TextView
    private lateinit var etDoubtQuestion: EditText
    private lateinit var btnCancelDoubt: MaterialButton
    private lateinit var btnSubmitDoubt: MaterialButton

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.dialog_raise_doubt, container, false)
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

        tvDoubtTimestamp = view.findViewById(R.id.tvDoubtTimestamp)
        etDoubtQuestion = view.findViewById(R.id.etDoubtQuestion)
        btnCancelDoubt = view.findViewById(R.id.btnCancelDoubt)
        btnSubmitDoubt = view.findViewById(R.id.btnSubmitDoubt)

        etDoubtQuestion.attachInputPolish(etDoubtQuestion)
        AnimationUtils.applyColoredShadow(btnSubmitDoubt, R.color.primary_indigo)

        val currentSeconds = arguments?.getInt(
            ARG_TIMESTAMP_SECONDS,
            viewModel.currentPositionSeconds.toInt().coerceAtLeast(0)
        ) ?: viewModel.currentPositionSeconds.toInt().coerceAtLeast(0)

        tvDoubtTimestamp.text = "TIMESTAMP: ${TimeFormatter.formatVideoSeconds(currentSeconds)}"

        btnCancelDoubt.setOnClickListener {
            dismiss()
        }

        btnSubmitDoubt.setOnClickListener {
            val question = etDoubtQuestion.text.toString().trim()
            if (question.isEmpty()) {
                etDoubtQuestion.error = "Please enter your question"
                etDoubtQuestion.requestFocus()
                return@setOnClickListener
            }
            etDoubtQuestion.error = null
            viewModel.raiseDoubt(question, currentSeconds)
        }

        observeSubmitState()
    }

    private fun observeSubmitState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.raiseDoubtState.collect { state ->
                    when (state) {
                        is UiState.Idle -> {
                            btnSubmitDoubt.setLoadingState(false, "Submit Doubt")
                        }
                        is UiState.Loading -> {
                            btnSubmitDoubt.setLoadingState(true, "Submit Doubt")
                        }
                        is UiState.Success -> {
                            btnSubmitDoubt.setLoadingState(false, "Submit Doubt")
                            Toast.makeText(
                                requireContext(),
                                "Doubt saved! AI explanation is generating...",
                                Toast.LENGTH_SHORT
                            ).show()
                            viewModel.resetRaiseDoubtState()
                            dismiss()
                        }
                        is UiState.Error -> {
                            btnSubmitDoubt.setLoadingState(false, "Submit Doubt")
                            Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                            viewModel.resetRaiseDoubtState()
                        }
                    }
                }
            }
        }
    }
}
