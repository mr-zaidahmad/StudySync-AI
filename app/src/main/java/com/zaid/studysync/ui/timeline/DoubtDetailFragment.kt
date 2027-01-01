package com.zaid.studysync.ui.timeline

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.data.model.Doubt
import com.zaid.studysync.ui.ai.AiAssistantFragment
import com.zaid.studysync.ui.common.HoldToConfirmDialog
import com.zaid.studysync.ui.session.RoomActivity
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.TimeFormatter
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.launch

class DoubtDetailFragment : Fragment() {

    companion object {
        const val ARG_DOUBT_ID = "arg_doubt_id"
        const val ARG_ROOM_ID = "arg_room_id"
        const val ARG_VIDEO_TIMESTAMP_SECONDS = "arg_video_timestamp_seconds"
        const val ARG_TIMESTAMP = "arg_timestamp"
        const val ARG_TITLE = "arg_title"
        const val ARG_QUESTION = "arg_question"
        const val ARG_AI_ANSWER = "arg_ai_answer"
        const val ARG_ASKED_BY = "arg_asked_by"
        const val ARG_ASKED_BY_ID = "arg_asked_by_id"
    }

    private val viewModel: TimelineViewModel by viewModels()

    private lateinit var btnCloseDoubtDetail: View
    private lateinit var btnDeleteDoubt: View
    private lateinit var btnShareDoubt: View
    private lateinit var tvDoubtDetailTime: TextView
    private lateinit var tvDoubtDetailTitle: TextView
    private lateinit var tvOriginalQuestion: TextView
    private lateinit var layoutAiExplainLoading: View
    private lateinit var tvAiExplainPara1: TextView
    private lateinit var tvAiExplainPara2: TextView
    private lateinit var btnGenerateAiAnswer: MaterialButton
    private lateinit var btnJumpToPointVideo: MaterialButton

    private var currentDoubt: Doubt? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_doubt_detail, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnCloseDoubtDetail = view.findViewById(R.id.btnCloseDoubtDetail)
        btnDeleteDoubt = view.findViewById(R.id.btnDeleteDoubt)
        btnShareDoubt = view.findViewById(R.id.btnShareDoubt)
        tvDoubtDetailTime = view.findViewById(R.id.tvDoubtDetailTime)
        tvDoubtDetailTitle = view.findViewById(R.id.tvDoubtDetailTitle)
        tvOriginalQuestion = view.findViewById(R.id.tvOriginalQuestion)
        layoutAiExplainLoading = view.findViewById(R.id.layoutAiExplainLoading)
        tvAiExplainPara1 = view.findViewById(R.id.tvAiExplainPara1)
        tvAiExplainPara2 = view.findViewById(R.id.tvAiExplainPara2)
        btnGenerateAiAnswer = view.findViewById(R.id.btnGenerateAiAnswer)
        btnJumpToPointVideo = view.findViewById(R.id.btnJumpToPointVideo)

        AnimationUtils.applyColoredShadow(btnJumpToPointVideo, R.color.primary_indigo)
        AnimationUtils.applyColoredShadow(btnGenerateAiAnswer, R.color.accent_violet)

        val doubtId = arguments?.getString(ARG_DOUBT_ID).orEmpty()
        val roomId = arguments?.getString(ARG_ROOM_ID).orEmpty()
        val timestampSeconds = arguments?.getInt(ARG_VIDEO_TIMESTAMP_SECONDS, 0) ?: 0
        val roomTitle = arguments?.getString(ARG_TITLE).orEmpty()
        val askedBy = arguments?.getString(ARG_ASKED_BY).orEmpty()
        val askedById = arguments?.getString(ARG_ASKED_BY_ID).orEmpty()
        val question = arguments?.getString(ARG_QUESTION).orEmpty()
        val initialAnswer = arguments?.getString(ARG_AI_ANSWER).orEmpty()

        val initialDoubt = Doubt(
            id = doubtId,
            roomId = roomId,
            roomName = roomTitle,
            askedById = askedById,
            askedByName = askedBy,
            question = question,
            aiAnswer = initialAnswer,
            videoTimestampSeconds = timestampSeconds
        )
        currentDoubt = initialDoubt
        bindDoubtUi(initialDoubt, isGenerating = false, genError = null)

        btnCloseDoubtDetail.setOnClickListener {
            findNavController().navigateUp()
        }

        btnDeleteDoubt.setOnClickListener {
            val d = currentDoubt ?: initialDoubt
            if (d.id.isBlank()) return@setOnClickListener
            HoldToConfirmDialog.show(
                context = requireContext(),
                title = "Delete Doubt?",
                message = "Press and hold to permanently remove this doubt from the timeline.",
                holdLabel = "Hold to Delete Doubt",
                iconResId = R.drawable.ic_trash,
                onConfirmed = { viewModel.deleteDoubt(d.id) }
            )
        }

        view.findViewById<View>(R.id.pillAiExplained)?.setOnClickListener {
            val d = currentDoubt ?: initialDoubt
            val args = Bundle().apply {
                putString(AiAssistantFragment.ARG_ROOM_ID, d.roomId)
                putString(AiAssistantFragment.ARG_ROOM_NAME, d.roomName)
                putInt(AiAssistantFragment.ARG_TIMESTAMP_SECONDS, d.videoTimestampSeconds)
            }
            findNavController().navigate(R.id.aiAssistantFragment, args)
        }

        btnGenerateAiAnswer.setOnClickListener {
            val d = currentDoubt ?: initialDoubt
            viewModel.retryGenerateExplanation(d)
        }

        btnShareDoubt.setOnClickListener {
            val d = currentDoubt ?: initialDoubt
            if (d.question.isBlank()) {
                Toast.makeText(requireContext(), "Nothing to share yet", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val timeLabel = TimeFormatter.formatVideoSeconds(d.videoTimestampSeconds)
            val shareText = buildString {
                append("${d.roomName} ($timeLabel): ${d.question}")
                if (d.aiAnswer.isNotBlank()) {
                    append("\n\nAI Explanation:\n")
                    append(stripMarkdownSymbols(d.aiAnswer))
                }
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            startActivity(Intent.createChooser(shareIntent, "Share Doubt"))
        }

        btnJumpToPointVideo.setOnClickListener {
            val d = currentDoubt ?: initialDoubt
            if (d.roomId.isBlank()) {
                Toast.makeText(requireContext(), "Room link is unavailable for this doubt.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val intent = Intent(requireContext(), RoomActivity::class.java).apply {
                putExtra(RoomActivity.EXTRA_ROOM_ID, d.roomId)
                putExtra(RoomActivity.EXTRA_ROOM_TITLE, d.roomName)
                putExtra(RoomActivity.EXTRA_START_IN_PLAYER, true)
                putExtra(RoomActivity.EXTRA_SEEK_TO_SECONDS, d.videoTimestampSeconds)
            }
            startActivity(intent)
        }

        viewModel.observeDoubtDetail(doubtId, initialDoubt)
        observeState()
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.selectedDoubtState.collect { state ->
                        if (state is UiState.Success && state.data != null) {
                            currentDoubt = state.data
                            val genState = viewModel.aiGenState.value
                            bindDoubtUi(
                                doubt = state.data,
                                isGenerating = genState is UiState.Loading,
                                genError = (genState as? UiState.Error)?.message
                            )
                        }
                    }
                }

                launch {
                    viewModel.aiGenState.collect { genState ->
                        val doubt = currentDoubt ?: return@collect
                        bindDoubtUi(
                            doubt = doubt,
                            isGenerating = genState is UiState.Loading,
                            genError = (genState as? UiState.Error)?.message
                        )
                    }
                }

                launch {
                    viewModel.deleteDoubtState.collect { delState ->
                        when (delState) {
                            is UiState.Loading -> btnDeleteDoubt.isEnabled = false
                            is UiState.Success -> {
                                btnDeleteDoubt.isEnabled = true
                                Toast.makeText(requireContext(), "Doubt deleted", Toast.LENGTH_SHORT).show()
                                viewModel.resetDeleteDoubtState()
                                findNavController().navigateUp()
                            }
                            is UiState.Error -> {
                                btnDeleteDoubt.isEnabled = true
                                Toast.makeText(requireContext(), delState.message, Toast.LENGTH_LONG).show()
                                viewModel.resetDeleteDoubtState()
                            }
                            is UiState.Idle -> btnDeleteDoubt.isEnabled = true
                        }
                    }
                }
            }
        }
    }

    private fun bindDoubtUi(doubt: Doubt, isGenerating: Boolean, genError: String?) {
        val timeLabel = TimeFormatter.formatVideoSeconds(doubt.videoTimestampSeconds)
        tvDoubtDetailTime.text = timeLabel
        tvDoubtDetailTitle.text = when {
            doubt.roomName.isNotBlank() && doubt.askedByName.isNotBlank() ->
                "${doubt.roomName} • Asked by ${doubt.askedByName}"
            doubt.askedByName.isNotBlank() -> "Asked by ${doubt.askedByName}"
            doubt.roomName.isNotBlank() -> doubt.roomName
            else -> "Study Doubt"
        }
        val canDelete = doubt.id.isNotBlank() && doubt.askedById == viewModel.getCurrentUid()
        btnDeleteDoubt.visibility = if (canDelete) View.VISIBLE else View.GONE
        tvOriginalQuestion.text = AnimationUtils.formatHangingQuote(tvOriginalQuestion, doubt.question)

        if (doubt.aiAnswer.isNotBlank()) {
            layoutAiExplainLoading.visibility = View.GONE
            btnGenerateAiAnswer.visibility = View.GONE
            renderExplanationParagraphs(doubt.aiAnswer)
        } else if (isGenerating) {
            layoutAiExplainLoading.visibility = View.VISIBLE
            btnGenerateAiAnswer.visibility = View.GONE
            tvAiExplainPara1.visibility = View.GONE
            tvAiExplainPara2.visibility = View.GONE
        } else if (!genError.isNullOrBlank()) {
            layoutAiExplainLoading.visibility = View.GONE
            btnGenerateAiAnswer.visibility = View.VISIBLE
            tvAiExplainPara1.visibility = View.VISIBLE
            tvAiExplainPara1.text = genError
            tvAiExplainPara2.visibility = View.GONE
        } else {
            layoutAiExplainLoading.visibility = View.VISIBLE
            btnGenerateAiAnswer.visibility = View.GONE
            tvAiExplainPara1.visibility = View.GONE
            tvAiExplainPara2.visibility = View.GONE
        }
    }

    private fun renderExplanationParagraphs(raw: String) {
        val paragraphs = raw.trim()
            .split(Regex("\\n\\s*\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        tvAiExplainPara1.visibility = View.VISIBLE
        if (paragraphs.size <= 1) {
            tvAiExplainPara1.text = formatMarkdownText(paragraphs.firstOrNull().orEmpty())
            tvAiExplainPara2.visibility = View.GONE
        } else {
            tvAiExplainPara1.text = formatMarkdownText(paragraphs.first())
            val rest = paragraphs.drop(1).joinToString("\n\n")
            tvAiExplainPara2.text = formatMarkdownText(rest)
            tvAiExplainPara2.visibility = View.VISIBLE
        }
    }

    private fun formatMarkdownText(input: String): CharSequence {
        val cleanedBullets = input.replace(Regex("(?m)^\\s*[*-]\\s+"), "• ")
        val violet = ContextCompat.getColor(requireContext(), R.color.accent_violet)
        val builder = SpannableStringBuilder()
        var idx = 0
        while (idx < cleanedBullets.length) {
            val open = cleanedBullets.indexOf("**", idx)
            if (open < 0) {
                builder.append(cleanedBullets.substring(idx).replace("`", ""))
                break
            }
            if (open > idx) {
                builder.append(cleanedBullets.substring(idx, open).replace("`", ""))
            }
            val close = cleanedBullets.indexOf("**", open + 2)
            if (close < 0) {
                builder.append(cleanedBullets.substring(open + 2).replace("`", ""))
                break
            }
            val term = cleanedBullets.substring(open + 2, close).replace("`", "")
            val spanStart = builder.length
            builder.append(term)
            val spanEnd = builder.length
            builder.setSpan(StyleSpan(Typeface.BOLD), spanStart, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(ForegroundColorSpan(violet), spanStart, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            idx = close + 2
        }
        return builder
    }

    private fun stripMarkdownSymbols(input: String): String {
        return input.replace("**", "").replace("`", "")
    }
}
