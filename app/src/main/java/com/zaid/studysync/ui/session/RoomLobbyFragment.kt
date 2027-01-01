package com.zaid.studysync.ui.session

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.ui.common.EmptyStateView
import com.zaid.studysync.ui.common.HoldToConfirmDialog
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.Constants
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.launch

class RoomLobbyFragment : Fragment() {

    private val viewModel: SessionViewModel by activityViewModels()

    private lateinit var frameLobbyVideo: View
    private lateinit var ivLobbyVideoThumb: ImageView
    private lateinit var tvLobbyVideoSubtitle: TextView
    private lateinit var tvLobbyTitle: TextView
    private lateinit var btnShareRoom: View
    private lateinit var tvRoomCode: TextView
    private lateinit var tvJoinedMembersLabel: TextView
    private lateinit var rvLobbyMembers: RecyclerView
    private lateinit var emptyLobbyMembers: EmptyStateView
    private lateinit var tvLobbyStatusTitle: TextView
    private lateinit var tvLobbyStatusSubtitle: TextView
    private lateinit var btnStartSession: MaterialButton
    private lateinit var btnLeaveLobby: MaterialButton
    private lateinit var adapter: MemberAvatarAdapter

    private var currentRoomCode: String = ""
    private var isHostUser: Boolean = false
    private var isRoomEnded: Boolean = false
    private var navigatedToPlayer: Boolean = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_room_lobby, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        frameLobbyVideo = view.findViewById(R.id.frameLobbyVideo)
        ivLobbyVideoThumb = view.findViewById(R.id.ivLobbyVideoThumb)
        tvLobbyVideoSubtitle = view.findViewById(R.id.tvLobbyVideoSubtitle)
        tvLobbyTitle = view.findViewById(R.id.tvLobbyTitle)
        btnShareRoom = view.findViewById(R.id.btnShareRoom)
        tvRoomCode = view.findViewById(R.id.tvRoomCode)
        tvJoinedMembersLabel = view.findViewById(R.id.tvJoinedMembersLabel)
        rvLobbyMembers = view.findViewById(R.id.rvLobbyMembers)
        emptyLobbyMembers = view.findViewById(R.id.emptyLobbyMembers)
        tvLobbyStatusTitle = view.findViewById(R.id.tvLobbyStatusTitle)
        tvLobbyStatusSubtitle = view.findViewById(R.id.tvLobbyStatusSubtitle)
        btnStartSession = view.findViewById(R.id.btnStartSession)
        btnLeaveLobby = view.findViewById(R.id.btnLeaveLobby)
        AnimationUtils.applyColoredShadow(btnStartSession, R.color.primary_indigo)

        val initialTitle = activity?.intent?.getStringExtra(RoomActivity.EXTRA_ROOM_TITLE).orEmpty()
        currentRoomCode = activity?.intent?.getStringExtra(RoomActivity.EXTRA_ROOM_CODE).orEmpty()
        val roomId = activity?.intent?.getStringExtra(RoomActivity.EXTRA_ROOM_ID).orEmpty()

        tvLobbyTitle.text = initialTitle.ifBlank { "Loading room..." }
        setRoomCodeText(currentRoomCode.ifEmpty { "—" })

        if (roomId.isBlank()) {
            Toast.makeText(requireContext(), "Room not found.", Toast.LENGTH_SHORT).show()
            requireActivity().finish()
            return
        }
        if (viewModel.getRoomId().isBlank()) {
            viewModel.loadRoom(roomId)
        }

        adapter = MemberAvatarAdapter(emptyList()) {
            findNavController().navigate(R.id.action_lobby_to_participants)
        }
        rvLobbyMembers.layoutManager =
            LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        rvLobbyMembers.adapter = adapter

        tvJoinedMembersLabel.setOnClickListener {
            findNavController().navigate(R.id.action_lobby_to_participants)
        }

        btnShareRoom.setOnClickListener {
            if (currentRoomCode.isEmpty()) {
                Toast.makeText(requireContext(), "No room code available yet", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "Join my StudySync room! Code: $currentRoomCode")
            }
            startActivity(Intent.createChooser(shareIntent, "Share Room Code"))
        }

        frameLobbyVideo.setOnClickListener {
            if (isHostUser && !isRoomEnded) {
                viewModel.startSession()
            } else {
                Toast.makeText(
                    requireContext(),
                    if (isRoomEnded) "This session has ended" else "Waiting for the host to start",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        btnStartSession.setOnClickListener {
            viewModel.startSession()
        }

        btnLeaveLobby.setOnClickListener {
            if (isRoomEnded) {
                requireActivity().finish()
            } else if (isHostUser) {
                HoldToConfirmDialog.show(
                    context = requireContext(),
                    title = "End Study Room?",
                    message = "You are the host. Press and hold to end this waiting room for everyone.",
                    holdLabel = "Hold to End Room",
                    iconResId = R.drawable.ic_call_end,
                    onConfirmed = { viewModel.leaveOrEndRoom(true) }
                )
            } else {
                viewModel.leaveOrEndRoom(false)
            }
        }

        observeStates()
    }

    private fun observeStates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.roomState.collect { state ->
                        when (state) {
                            is UiState.Loading, is UiState.Idle -> {
                                btnStartSession.visibility = View.GONE
                            }
                            is UiState.Error -> {
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                                requireActivity().finish()
                            }
                            is UiState.Success -> {
                                val room = state.data
                                if (room == null) {
                                    Toast.makeText(
                                        requireContext(),
                                        "This room no longer exists.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    requireActivity().finish()
                                    return@collect
                                }

                                currentRoomCode = room.code
                                isHostUser = room.hostId == viewModel.getCurrentUid()
                                isRoomEnded = room.status == Constants.ROOM_STATUS_ENDED

                                tvLobbyTitle.text = room.name
                                tvLobbyVideoSubtitle.text = room.videoTitle.uppercase()
                                setRoomCodeText(room.code)

                                if (room.videoThumbnail.isNotBlank()) {
                                    Glide.with(this@RoomLobbyFragment)
                                        .load(room.videoThumbnail)
                                        .centerCrop()
                                        .into(ivLobbyVideoThumb)
                                }

                                when (room.status) {
                                    Constants.ROOM_STATUS_LIVE -> {
                                        if (!navigatedToPlayer &&
                                            findNavController().currentDestination?.id == R.id.roomLobbyFragment
                                        ) {
                                            navigatedToPlayer = true
                                            findNavController().navigate(R.id.action_lobby_to_videoPlayer)
                                        }
                                    }
                                    Constants.ROOM_STATUS_ENDED -> {
                                        btnStartSession.visibility = View.GONE
                                        tvLobbyStatusTitle.text = "Session Ended"
                                        tvLobbyStatusSubtitle.text = "This study session has ended."
                                        btnLeaveLobby.text = "Close"
                                    }
                                    else -> {
                                        tvLobbyStatusTitle.text = "Waiting Room"
                                        if (isHostUser) {
                                            btnStartSession.visibility = View.VISIBLE
                                            btnStartSession.isEnabled = true
                                            btnStartSession.text = "Start Session"
                                            tvLobbyStatusSubtitle.text =
                                                "You are the host. Start when everyone is ready."
                                            btnLeaveLobby.text = "End Room"
                                        } else {
                                            btnStartSession.visibility = View.GONE
                                            tvLobbyStatusSubtitle.text = "Waiting for host to start..."
                                            btnLeaveLobby.text = "Leave Room"
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                launch {
                    viewModel.membersState.collect { state ->
                        when (state) {
                            is UiState.Loading, is UiState.Idle -> {
                                rvLobbyMembers.visibility = View.GONE
                                emptyLobbyMembers.showLoading("Loading participants...")
                            }
                            is UiState.Error -> {
                                rvLobbyMembers.visibility = View.GONE
                                emptyLobbyMembers.showError(state.message)
                            }
                            is UiState.Success -> {
                                val members = state.data
                                tvJoinedMembersLabel.text = "JOINED MEMBERS (${members.size})"
                                if (members.isEmpty()) {
                                    rvLobbyMembers.visibility = View.GONE
                                    emptyLobbyMembers.showEmpty(
                                        iconResId = R.drawable.ic_nav_rooms,
                                        title = "No members yet",
                                        message = "Room members will appear here"
                                    )
                                } else {
                                    emptyLobbyMembers.hide()
                                    rvLobbyMembers.visibility = View.VISIBLE
                                    adapter.updateMembers(
                                        members.map { m ->
                                            LobbyMemberUiItem(
                                                uid = m.uid,
                                                name = m.name,
                                                photoBase64 = m.photoBase64,
                                                isHost = m.role == Constants.ROLE_HOST
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                launch {
                    viewModel.actionState.collect { state ->
                        when (state) {
                            is UiState.Loading -> {
                                btnStartSession.isEnabled = false
                                btnLeaveLobby.isEnabled = false
                            }
                            is UiState.Success -> {
                                val action = state.data
                                viewModel.resetActionState()
                                btnStartSession.isEnabled = true
                                btnLeaveLobby.isEnabled = true
                                if (action == "left") {
                                    requireActivity().finish()
                                }
                            }
                            is UiState.Error -> {
                                btnStartSession.isEnabled = true
                                btnLeaveLobby.isEnabled = true
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                                viewModel.resetActionState()
                            }
                            is UiState.Idle -> {
                                btnStartSession.isEnabled = true
                                btnLeaveLobby.isEnabled = true
                            }
                        }
                    }
                }
            }
        }
    }

    private fun setRoomCodeText(code: String) {
        val prefix = "Room Code: "
        val spannable = SpannableString("$prefix$code")
        val indigo = ContextCompat.getColor(requireContext(), R.color.primary_indigo_text_accent)
        spannable.setSpan(ForegroundColorSpan(indigo), prefix.length, spannable.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        spannable.setSpan(StyleSpan(Typeface.BOLD), prefix.length, spannable.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        tvRoomCode.text = spannable
    }
}
