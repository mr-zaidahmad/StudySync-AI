package com.zaid.studysync.ui.ai

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.zaid.studysync.R
import com.zaid.studysync.ui.common.EmptyStateView
import com.zaid.studysync.utils.AnchoredMenuItem
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.attachInputPolish
import kotlinx.coroutines.launch

class AiAssistantFragment : Fragment() {

    companion object {
        const val ARG_ROOM_ID = "arg_room_id"
        const val ARG_ROOM_NAME = "arg_room_name"
        const val ARG_VIDEO_ID = "arg_video_id"
        const val ARG_VIDEO_TITLE = "arg_video_title"
        const val ARG_VIDEO_URL = "arg_video_url"
        const val ARG_TIMESTAMP_SECONDS = "arg_timestamp_seconds"
    }

    private val viewModel: AiViewModel by activityViewModels()

    private lateinit var btnAiBack: View
    private lateinit var btnAiMenu: View
    private lateinit var tvAiContextChip: TextView
    private lateinit var rvAiChat: RecyclerView
    private lateinit var emptyAiChat: EmptyStateView
    private lateinit var etAiMessage: EditText
    private lateinit var btnAiMic: View
    private lateinit var btnAiSend: View
    private lateinit var adapter: AiChatAdapter

    private val speechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                etAiMessage.setText(spoken)
                etAiMessage.setSelection(spoken.length)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_ai_assistant, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnAiBack = view.findViewById(R.id.btnAiBack)
        btnAiMenu = view.findViewById(R.id.btnAiMenu)
        tvAiContextChip = view.findViewById(R.id.tvAiContextChip)
        rvAiChat = view.findViewById(R.id.rvAiChat)
        emptyAiChat = view.findViewById(R.id.emptyAiChat)
        etAiMessage = view.findViewById(R.id.etAiMessage)
        btnAiMic = view.findViewById(R.id.btnAiMic)
        btnAiSend = view.findViewById(R.id.btnAiSend)

        etAiMessage.attachInputPolish()
        AnimationUtils.applyColoredShadow(btnAiSend, R.color.accent_violet)

        viewModel.setLectureContext(
            roomId = arguments?.getString(ARG_ROOM_ID).orEmpty(),
            roomName = arguments?.getString(ARG_ROOM_NAME).orEmpty(),
            videoId = arguments?.getString(ARG_VIDEO_ID).orEmpty(),
            videoTitle = arguments?.getString(ARG_VIDEO_TITLE).orEmpty(),
            videoUrl = arguments?.getString(ARG_VIDEO_URL).orEmpty(),
            timestampSeconds = arguments?.getInt(ARG_TIMESTAMP_SECONDS, -1) ?: -1
        )

        adapter = AiChatAdapter(mutableListOf()) { aiItem ->
            viewModel.saveToDoubtTimeline(aiItem)
        }

        rvAiChat.layoutManager = LinearLayoutManager(requireContext()).apply {
            stackFromEnd = true
        }
        rvAiChat.adapter = adapter

        btnAiBack.setOnClickListener {
            findNavController().navigateUp()
        }

        btnAiMenu.setOnClickListener { anchor ->
            AnimationUtils.showAnchoredMenu(
                context = requireContext(),
                anchor = anchor,
                items = listOf(
                    AnchoredMenuItem(1, "Recommended Resources", R.drawable.ic_book),
                    AnchoredMenuItem(2, "Clear Chat", R.drawable.ic_trash, isDestructive = true)
                ),
                alignEnd = true,
                matchAnchorWidth = false
            ) { menuItem ->
                when (menuItem.id) {
                    1 -> findNavController().navigate(R.id.resourcesFragment)
                    2 -> viewModel.clearChat()
                }
            }
        }

        btnAiMic.setOnClickListener {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask StudySync AI...")
            }
            try {
                speechLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(
                    requireContext(),
                    "Voice input is not supported on this device",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        btnAiSend.setOnClickListener {
            sendPrompt()
        }

        etAiMessage.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendPrompt()
                true
            } else {
                false
            }
        }

        observeStates()
    }

    private fun sendPrompt() {
        val query = etAiMessage.text.toString().trim()
        if (query.isEmpty()) return
        etAiMessage.text.clear()
        viewModel.sendMessage(query)
    }

    private fun observeStates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.contextRoomTitle.collect { title ->
                        if (title.isNotBlank()) {
                            tvAiContextChip.visibility = View.VISIBLE
                            tvAiContextChip.text = "Lecture: $title"
                        } else {
                            tvAiContextChip.visibility = View.GONE
                        }
                    }
                }

                launch {
                    viewModel.chatItems.collect { items ->
                        adapter.submitItems(items)
                        if (items.isEmpty()) {
                            rvAiChat.visibility = View.GONE
                            emptyAiChat.showEmpty(
                                iconResId = R.drawable.ic_ai_spark,
                                title = "Ask StudySync AI",
                                message = "Ask any question about your lecture, get clear examples, or save insights to your Doubt Timeline.",
                                tileBgResId = R.drawable.bg_resource_label
                            )
                        } else {
                            emptyAiChat.hide()
                            rvAiChat.visibility = View.VISIBLE
                            rvAiChat.scrollToPosition(items.size - 1)
                        }
                    }
                }

                launch {
                    viewModel.isSending.collect { sending ->
                        btnAiSend.isEnabled = !sending
                        btnAiSend.alpha = if (sending) 0.6f else 1.0f
                    }
                }

                launch {
                    viewModel.chatError.collect { err ->
                        if (!err.isNullOrBlank()) {
                            Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show()
                            viewModel.clearChatError()
                        }
                    }
                }

                launch {
                    viewModel.saveTimelineState.collect { state ->
                        when (state) {
                            is UiState.Success -> {
                                Toast.makeText(requireContext(), state.data, Toast.LENGTH_SHORT).show()
                                viewModel.resetSaveTimelineState()
                            }
                            is UiState.Error -> {
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                                viewModel.resetSaveTimelineState()
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}
