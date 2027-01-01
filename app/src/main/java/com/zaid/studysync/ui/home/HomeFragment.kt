package com.zaid.studysync.ui.home

import android.content.Intent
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
import com.zaid.studysync.ui.main.MainActivity
import com.zaid.studysync.ui.session.RoomActivity
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.Constants
import com.zaid.studysync.utils.PreferenceManager
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.extractYouTubeVideoId
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    private val viewModel: HomeViewModel by viewModels()

    private lateinit var tvGreeting: TextView
    private lateinit var btnNotifications: View
    private lateinit var cardCreateRoom: View
    private lateinit var cardJoinRoom: View
    private lateinit var cardAskAi: View
    private lateinit var tvSeeAllRooms: TextView
    private lateinit var rvActiveRooms: RecyclerView
    private lateinit var skeletonHomeRooms: SkeletonListView
    private lateinit var emptyHomeRooms: EmptyStateView
    private lateinit var adapter: ActiveRoomAdapter

    private var latestRoom: StudyRoom? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvGreeting = view.findViewById(R.id.tvGreeting)
        btnNotifications = view.findViewById(R.id.btnNotifications)
        cardCreateRoom = view.findViewById(R.id.cardCreateRoom)
        cardJoinRoom = view.findViewById(R.id.cardJoinRoom)
        cardAskAi = view.findViewById(R.id.cardAskAi)
        tvSeeAllRooms = view.findViewById(R.id.tvSeeAllRooms)
        rvActiveRooms = view.findViewById(R.id.rvActiveRooms)
        skeletonHomeRooms = view.findViewById(R.id.skeletonHomeRooms)
        emptyHomeRooms = view.findViewById(R.id.emptyHomeRooms)

        skeletonHomeRooms.configure(SkeletonListView.CardPreset.ACTIVE_ROOM, 3)
        AnimationUtils.applyColoredShadow(cardCreateRoom, R.color.primary_indigo)
        AnimationUtils.applyColoredShadow(cardJoinRoom, R.color.secondary_emerald)
        AnimationUtils.applyColoredShadow(cardAskAi, R.color.accent_violet)

        updateGreetingFromName(PreferenceManager(requireContext()).getUserName())

        adapter = ActiveRoomAdapter(emptyList()) { room ->
            val intent = Intent(requireContext(), RoomActivity::class.java).apply {
                putExtra(RoomActivity.EXTRA_ROOM_ID, room.id)
                putExtra(RoomActivity.EXTRA_ROOM_TITLE, room.title)
                putExtra(RoomActivity.EXTRA_ROOM_CODE, room.code)
                putExtra(RoomActivity.EXTRA_START_IN_PLAYER, room.isLive)
            }
            startActivity(intent)
        }
        rvActiveRooms.layoutManager = LinearLayoutManager(requireContext())
        rvActiveRooms.adapter = adapter

        btnNotifications.setOnClickListener {
            findNavController().navigate(R.id.action_home_to_notifications)
        }

        cardCreateRoom.setOnClickListener {
            findNavController().navigate(R.id.action_home_to_createRoom)
        }

        cardJoinRoom.setOnClickListener {
            findNavController().navigate(R.id.action_home_to_joinRoom)
        }

        cardAskAi.setOnClickListener {
            val room = latestRoom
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
            findNavController().navigate(R.id.action_home_to_aiAssistant, args)
        }

        tvSeeAllRooms.setOnClickListener {
            (activity as? MainActivity)?.selectTab(R.id.roomsFragment)
        }

        viewModel.startObserving()
        observeStates()
    }

    private fun updateGreetingFromName(fullName: String) {
        val firstName = fullName.trim().substringBefore(" ").trim()
        tvGreeting.text = if (firstName.isNotEmpty()) "Hello, $firstName! 👋" else "Hello! 👋"
    }

    private fun observeStates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.userState.collect { state ->
                        if (state is UiState.Success) {
                            val user = state.data
                            if (user != null) {
                                PreferenceManager(requireContext()).apply {
                                    saveUserName(user.fullName)
                                    savePhotoBase64(user.photoBase64)
                                }
                                updateGreetingFromName(user.fullName)
                            }
                        }
                    }
                }

                launch {
                    viewModel.activeRoomsState.collect { state ->
                        when (state) {
                            is UiState.Loading, is UiState.Idle -> {
                                AnimationUtils.crossFadeVisibility(
                                    showView = skeletonHomeRooms,
                                    rvActiveRooms,
                                    emptyHomeRooms
                                )
                            }
                            is UiState.Error -> {
                                emptyHomeRooms.showError(
                                    message = state.message,
                                    onRetryClick = { viewModel.retry() }
                                )
                                AnimationUtils.crossFadeVisibility(
                                    showView = emptyHomeRooms,
                                    skeletonHomeRooms,
                                    rvActiveRooms
                                )
                            }
                            is UiState.Success -> {
                                latestRoom = state.data.firstOrNull()
                                val uiItems = state.data.map { room ->
                                    ActiveRoomUiItem(
                                        id = room.id,
                                        title = room.name,
                                        hostName = room.hostName,
                                        memberCount = room.memberIds.size,
                                        isLive = room.status == Constants.ROOM_STATUS_LIVE,
                                        thumbnailUrl = room.videoThumbnail,
                                        code = room.code
                                    )
                                }
                                if (uiItems.isEmpty()) {
                                    showEmptyState()
                                } else {
                                    adapter.updateItems(uiItems)
                                    AnimationUtils.crossFadeVisibility(
                                        showView = rvActiveRooms,
                                        skeletonHomeRooms,
                                        emptyHomeRooms
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun showEmptyState() {
        emptyHomeRooms.showEmpty(
            iconResId = R.drawable.ic_layers,
            title = "No active rooms",
            message = "You haven't joined any rooms yet. Create or join one to get started",
            actionText = "Create Room",
            onActionClick = {
                findNavController().navigate(R.id.action_home_to_createRoom)
            }
        )
        AnimationUtils.crossFadeVisibility(
            showView = emptyHomeRooms,
            skeletonHomeRooms,
            rvActiveRooms
        )
    }
}
