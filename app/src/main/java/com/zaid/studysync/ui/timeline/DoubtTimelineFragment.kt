package com.zaid.studysync.ui.timeline

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.zaid.studysync.R
import com.zaid.studysync.data.model.StudyRoom
import com.zaid.studysync.ui.ai.AiAssistantFragment
import com.zaid.studysync.ui.common.EmptyStateView
import com.zaid.studysync.ui.common.SkeletonListView
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.TimeFormatter
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.extractYouTubeVideoId
import kotlinx.coroutines.launch

class DoubtTimelineFragment : Fragment() {

    private val viewModel: TimelineViewModel by viewModels()

    private lateinit var btnTimelineBack: View
    private lateinit var tvTimelineLectureTitle: TextView
    private lateinit var layoutScrubTrack: View
    private lateinit var dividerTimelineMid: View
    private lateinit var rvDoubts: RecyclerView
    private lateinit var skeletonDoubts: SkeletonListView
    private lateinit var emptyDoubts: EmptyStateView
    private lateinit var btnTimelineAskAi: View
    private lateinit var adapter: DoubtAdapter

    private var currentRoomContext: StudyRoom? = null
    private var doubtLookup: Map<String, com.zaid.studysync.data.model.Doubt> = emptyMap()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_doubt_timeline, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnTimelineBack = view.findViewById(R.id.btnTimelineBack)
        tvTimelineLectureTitle = view.findViewById(R.id.tvTimelineLectureTitle)
        layoutScrubTrack = view.findViewById(R.id.layoutScrubTrack)
        dividerTimelineMid = view.findViewById(R.id.dividerTimelineMid)
        rvDoubts = view.findViewById(R.id.rvDoubts)
        skeletonDoubts = view.findViewById(R.id.skeletonDoubts)
        emptyDoubts = view.findViewById(R.id.emptyDoubts)
        btnTimelineAskAi = view.findViewById(R.id.btnTimelineAskAi)

        skeletonDoubts.configure(SkeletonListView.CardPreset.DOUBT, 4)
        AnimationUtils.applyColoredShadow(btnTimelineAskAi, R.color.accent_violet)

        layoutScrubTrack.visibility = View.GONE
        dividerTimelineMid.visibility = View.GONE
        tvTimelineLectureTitle.text = "Your Study Doubts"

        adapter = DoubtAdapter(emptyList()) { doubt ->
            val raw = doubtLookup[doubt.id]
            val args = Bundle().apply {
                putString(DoubtDetailFragment.ARG_DOUBT_ID, doubt.id)
                putString(DoubtDetailFragment.ARG_ROOM_ID, raw?.roomId.orEmpty())
                putInt(
                    DoubtDetailFragment.ARG_VIDEO_TIMESTAMP_SECONDS,
                    raw?.videoTimestampSeconds ?: 0
                )
                putString(DoubtDetailFragment.ARG_TIMESTAMP, doubt.timestamp)
                putString(DoubtDetailFragment.ARG_TITLE, doubt.roomName)
                putString(DoubtDetailFragment.ARG_QUESTION, doubt.question)
                putString(DoubtDetailFragment.ARG_AI_ANSWER, doubt.aiAnswer)
                putString(DoubtDetailFragment.ARG_ASKED_BY, doubt.askedByName)
                putString(DoubtDetailFragment.ARG_ASKED_BY_ID, raw?.askedById.orEmpty())
            }
            findNavController().navigate(R.id.action_timeline_to_doubtDetail, args)
        }

        rvDoubts.layoutManager = LinearLayoutManager(requireContext())
        rvDoubts.adapter = adapter

        btnTimelineBack.setOnClickListener {
            findNavController().navigateUp()
        }

        btnTimelineAskAi.setOnClickListener {
            val room = currentRoomContext
            val args = Bundle().apply {
                if (room != null) {
                    putString(AiAssistantFragment.ARG_ROOM_ID, room.id)
                    putString(AiAssistantFragment.ARG_ROOM_NAME, room.name)
                    putString(
                        AiAssistantFragment.ARG_VIDEO_ID,
                        room.videoId.ifBlank { room.videoUrl.extractYouTubeVideoId().orEmpty() }
                    )
                    putString(AiAssistantFragment.ARG_VIDEO_TITLE, room.videoTitle)
                    putString(AiAssistantFragment.ARG_VIDEO_URL, room.videoUrl)
                }
            }
            findNavController().navigate(R.id.action_timeline_to_aiAssistant, args)
        }

        viewModel.startObserving()
        observeDoubts()
    }

    private fun observeDoubts() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.latestRoomState.collect { room ->
                        currentRoomContext = room
                    }
                }

                launch {
                    viewModel.doubtsState.collect { state ->
                        when (state) {
                            is UiState.Loading, is UiState.Idle -> {
                                AnimationUtils.crossFadeVisibility(
                                    showView = skeletonDoubts,
                                    rvDoubts,
                                    emptyDoubts
                                )
                            }
                            is UiState.Error -> {
                                emptyDoubts.showError(
                                    message = state.message,
                                    onRetryClick = { viewModel.retry() }
                                )
                                AnimationUtils.crossFadeVisibility(
                                    showView = emptyDoubts,
                                    skeletonDoubts,
                                    rvDoubts
                                )
                            }
                            is UiState.Success -> {
                                val doubts = state.data
                                doubtLookup = doubts.associateBy { it.id }
                                val distinctRooms = doubts.map { it.roomName }.filter { it.isNotBlank() }.distinct()
                                tvTimelineLectureTitle.text = when {
                                    doubts.isEmpty() -> "Your Study Doubts"
                                    distinctRooms.size == 1 -> distinctRooms.first()
                                    else -> "Study Doubts (${doubts.size})"
                                }

                                if (doubts.isEmpty()) {
                                    emptyDoubts.showEmpty(
                                        iconResId = R.drawable.ic_doubt_hand,
                                        title = "No doubts logged yet",
                                        message = "Questions you raise during live sessions will appear here on your timeline.",
                                        tileBgResId = R.drawable.bg_resource_label
                                    )
                                    AnimationUtils.crossFadeVisibility(
                                        showView = emptyDoubts,
                                        skeletonDoubts,
                                        rvDoubts
                                    )
                                } else {
                                    adapter.updateItems(
                                        doubts.map { d ->
                                            val timeLabel = TimeFormatter.formatVideoSeconds(d.videoTimestampSeconds)
                                            val snippet = if (d.aiAnswer.isNotBlank()) {
                                                d.aiAnswer.replace("**", "").replace("`", "")
                                            } else {
                                                val asker = d.askedByName.ifBlank { "Student" }
                                                val room = d.roomName.ifBlank { "Study Room" }
                                                "Asked by $asker • $room • Tap for AI explanation"
                                            }
                                            DoubtUiItem(
                                                id = d.id,
                                                timestamp = timeLabel,
                                                title = d.question,
                                                aiSnippet = snippet,
                                                question = d.question,
                                                aiAnswer = d.aiAnswer,
                                                askedByName = d.askedByName,
                                                roomName = d.roomName
                                            )
                                        }
                                    )
                                    AnimationUtils.crossFadeVisibility(
                                        showView = rvDoubts,
                                        skeletonDoubts,
                                        emptyDoubts
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
