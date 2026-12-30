package com.zaid.studysync.ui.session

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.data.model.RoomMember
import com.zaid.studysync.manager.VoiceConnectionState
import com.zaid.studysync.ui.common.EmptyStateView
import com.zaid.studysync.utils.Constants
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ParticipantsFragment : Fragment() {

    private val viewModel: SessionViewModel by activityViewModels()

    private lateinit var btnBack: View
    private lateinit var tvTotalParticipants: TextView
    private lateinit var rvParticipants: RecyclerView
    private lateinit var emptyParticipants: EmptyStateView
    private lateinit var btnMuteAll: MaterialButton
    private lateinit var btnInviteMore: MaterialButton
    private lateinit var adapter: ParticipantsAdapter

    private var roomCode: String = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_participants, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnBack = view.findViewById(R.id.btnBackParticipants)
        tvTotalParticipants = view.findViewById(R.id.tvTotalParticipants)
        rvParticipants = view.findViewById(R.id.rvParticipants)
        emptyParticipants = view.findViewById(R.id.emptyParticipants)
        btnMuteAll = view.findViewById(R.id.btnMuteAll)
        btnInviteMore = view.findViewById(R.id.btnInviteMore)

        roomCode = activity?.intent?.getStringExtra(RoomActivity.EXTRA_ROOM_CODE).orEmpty()

        adapter = ParticipantsAdapter(mutableListOf()) { participant ->
            viewModel.removeMember(participant.uid)
        }
        rvParticipants.layoutManager = LinearLayoutManager(requireContext())
        rvParticipants.adapter = adapter

        btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        btnMuteAll.setOnClickListener {
            if (!viewModel.isVoiceActive()) {
                Toast.makeText(
                    requireContext(),
                    "Join voice call from the player toolbar first",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            val nowMuted = viewModel.toggleRemoteAudioMute()
            Toast.makeText(
                requireContext(),
                if (nowMuted) "Muted all remote voice audio" else "Unmuted all remote voice audio",
                Toast.LENGTH_SHORT
            ).show()
        }

        btnInviteMore.setOnClickListener {
            val message = if (roomCode.isNotEmpty()) {
                "Join our StudySync live room! Code: $roomCode"
            } else {
                "Join our StudySync study room!"
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            startActivity(Intent.createChooser(shareIntent, "Invite Friends"))
        }

        observeStates()
    }

    private fun observeStates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.roomState.collect { state ->
                        if (state is UiState.Success) {
                            val room = state.data
                            if (room != null) {
                                roomCode = room.code
                                adapter.isCurrentUserHost = room.hostId == viewModel.getCurrentUid()
                            }
                        }
                    }
                }

                launch {
                    combine(
                        viewModel.membersState,
                        viewModel.voiceConnectedMemberIds,
                        viewModel.voiceMutedMemberIds
                    ) { membersState, voiceConnectedIds, voiceMutedIds ->
                        Triple(membersState, voiceConnectedIds, voiceMutedIds)
                    }.collect { (state, voiceConnectedIds, voiceMutedIds) ->
                        when (state) {
                            is UiState.Loading, is UiState.Idle -> {
                                rvParticipants.visibility = View.GONE
                                emptyParticipants.showLoading("Loading participants...")
                            }
                            is UiState.Error -> {
                                rvParticipants.visibility = View.GONE
                                emptyParticipants.showError(
                                    message = state.message,
                                    onRetryClick = { viewModel.loadRoom(viewModel.getRoomId()) }
                                )
                            }
                            is UiState.Success -> {
                                val members: List<RoomMember> = state.data
                                tvTotalParticipants.text = "${members.size} Total"
                                if (members.isEmpty()) {
                                    rvParticipants.visibility = View.GONE
                                    emptyParticipants.showEmpty(
                                        iconResId = R.drawable.ic_nav_rooms,
                                        title = "No participants yet",
                                        message = "Participants in this study room will appear here"
                                    )
                                } else {
                                    emptyParticipants.hide()
                                    rvParticipants.visibility = View.VISIBLE
                                    adapter.updateItems(
                                        members.map { member ->
                                            val isMicLive = voiceConnectedIds.contains(member.uid) &&
                                                !voiceMutedIds.contains(member.uid)
                                            ParticipantUiItem(
                                                uid = member.uid,
                                                name = member.name,
                                                photoBase64 = member.photoBase64,
                                                isHost = member.role == Constants.ROLE_HOST,
                                                isOnline = true,
                                                isMicOn = isMicLive
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                launch {
                    combine(
                        viewModel.voiceConnectionState,
                        viewModel.isRemoteAudioMuted
                    ) { connState, remoteMuted ->
                        Pair(connState, remoteMuted)
                    }.collect { (connState, remoteMuted) ->
                        if (connState is VoiceConnectionState.Connected && remoteMuted) {
                            btnMuteAll.text = "Unmute Audio"
                        } else {
                            btnMuteAll.text = "Mute All"
                        }
                    }
                }

                launch {
                    viewModel.actionState.collect { state ->
                        when (state) {
                            is UiState.Success -> {
                                if (state.data == "removed") {
                                    Toast.makeText(
                                        requireContext(),
                                        "Participant removed from room",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    viewModel.resetActionState()
                                }
                            }
                            is UiState.Error -> {
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                                viewModel.resetActionState()
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}
