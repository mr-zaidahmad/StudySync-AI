package com.zaid.studysync.ui.session

import android.Manifest
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.imageview.ShapeableImageView
import com.zaid.studysync.R
import com.zaid.studysync.data.model.RoomMember
import com.zaid.studysync.manager.VoiceConnectionState
import com.zaid.studysync.ui.common.EmptyStateView
import com.zaid.studysync.ui.common.PermissionExplainerDialog
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.Constants
import com.zaid.studysync.utils.PermissionHelper
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.loadProfileAvatar
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class VoicePanelFragment : Fragment() {

    private val viewModel: SessionViewModel by activityViewModels()

    private lateinit var frameVoicePreview: View
    private lateinit var ivVoiceVideoPreview: ImageView
    private lateinit var viewVoiceStatusDot: View
    private lateinit var tvVoiceStatusBadge: TextView
    private lateinit var btnVoiceMinimize: View
    private lateinit var emptyVoiceState: EmptyStateView
    private lateinit var rvVoiceParticipants: RecyclerView
    private lateinit var btnVoiceMicToggle: View
    private lateinit var ivVoiceMicIcon: ImageView
    private lateinit var tvVoiceMicLabel: TextView
    private lateinit var btnVoiceSpeakerToggle: View
    private lateinit var ivVoiceSpeakerIcon: ImageView
    private lateinit var tvVoiceSpeakerLabel: TextView
    private lateinit var btnVoiceEndCall: View
    private lateinit var ivVoiceBannerIcon: ImageView
    private lateinit var tvVoiceBannerText: TextView

    private lateinit var adapter: VoiceParticipantsAdapter

    private var roomCode: String = ""
    private var loadedThumbUrl: String = ""
    private var latestMembers: List<RoomMember> = emptyList()
    private var hasAutoJoinedOnOpen: Boolean = false
    private var userEndedVoiceCall: Boolean = false

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!isAdded) return@registerForActivityResult
        if (granted) {
            userEndedVoiceCall = false
            viewModel.joinVoiceChannel()
        } else {
            val permanentlyDenied =
                !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
            PermissionExplainerDialog.showMicrophoneDeniedDialog(
                context = requireContext(),
                isPermanentlyDenied = permanentlyDenied,
                onRetryPermission = { launchMicPermissionFlow() }
            )
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_voice_panel, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        frameVoicePreview = view.findViewById(R.id.frameVoicePreview)
        ivVoiceVideoPreview = view.findViewById(R.id.ivVoiceVideoPreview)
        viewVoiceStatusDot = view.findViewById(R.id.viewVoiceStatusDot)
        tvVoiceStatusBadge = view.findViewById(R.id.tvVoiceStatusBadge)
        btnVoiceMinimize = view.findViewById(R.id.btnVoiceMinimize)
        emptyVoiceState = view.findViewById(R.id.emptyVoiceState)
        rvVoiceParticipants = view.findViewById(R.id.rvVoiceParticipants)
        btnVoiceMicToggle = view.findViewById(R.id.btnVoiceMicToggle)
        ivVoiceMicIcon = view.findViewById(R.id.ivVoiceMicIcon)
        tvVoiceMicLabel = view.findViewById(R.id.tvVoiceMicLabel)
        btnVoiceSpeakerToggle = view.findViewById(R.id.btnVoiceSpeakerToggle)
        ivVoiceSpeakerIcon = view.findViewById(R.id.ivVoiceSpeakerIcon)
        tvVoiceSpeakerLabel = view.findViewById(R.id.tvVoiceSpeakerLabel)
        btnVoiceEndCall = view.findViewById(R.id.btnVoiceEndCall)
        ivVoiceBannerIcon = view.findViewById(R.id.ivVoiceBannerIcon)
        tvVoiceBannerText = view.findViewById(R.id.tvVoiceBannerText)

        emptyVoiceState.setDarkSurfaceStyle()
        roomCode = activity?.intent?.getStringExtra(RoomActivity.EXTRA_ROOM_CODE).orEmpty()

        adapter = VoiceParticipantsAdapter {
            shareVoiceInvite()
        }
        rvVoiceParticipants.layoutManager = GridLayoutManager(requireContext(), 2)
        rvVoiceParticipants.adapter = adapter

        val minimizeAction: (View) -> Unit = {
            if (isAdded && findNavController().currentDestination?.id == R.id.voicePanelFragment) {
                findNavController().navigateUp()
            }
        }
        btnVoiceMinimize.setOnClickListener(minimizeAction)
        frameVoicePreview.setOnClickListener(minimizeAction)

        btnVoiceMicToggle.setOnClickListener {
            if (viewModel.isVoiceActive()) {
                AnimationUtils.playToggleSquash(btnVoiceMicToggle)
                viewModel.toggleVoiceMute()
            } else {
                ensureMicPermissionAndJoinVoice()
            }
        }

        btnVoiceSpeakerToggle.setOnClickListener {
            if (!viewModel.isVoiceActive()) {
                Toast.makeText(
                    requireContext(),
                    "Connect to the voice call first to switch audio output",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            AnimationUtils.playToggleSquash(btnVoiceSpeakerToggle)
            viewModel.toggleVoiceSpeaker()
        }

        btnVoiceEndCall.setOnClickListener {
            userEndedVoiceCall = true
            viewModel.leaveVoiceChannel()
            if (isAdded && findNavController().currentDestination?.id == R.id.voicePanelFragment) {
                findNavController().navigateUp()
            }
        }

        if (!hasAutoJoinedOnOpen && !userEndedVoiceCall &&
            viewModel.voiceConnectionState.value is VoiceConnectionState.Disconnected
        ) {
            hasAutoJoinedOnOpen = true
            ensureMicPermissionAndJoinVoice()
        }

        observeStates()
    }

    private fun ensureMicPermissionAndJoinVoice() {
        if (PermissionHelper.hasMicrophonePermission(requireContext())) {
            userEndedVoiceCall = false
            viewModel.joinVoiceChannel()
        } else {
            PermissionExplainerDialog.showMicrophoneExplainer(
                context = requireContext(),
                onConfirm = { launchMicPermissionFlow() }
            )
        }
    }

    private fun launchMicPermissionFlow() {
        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun shareVoiceInvite() {
        val code = roomCode.ifBlank {
            (viewModel.roomState.value as? UiState.Success)?.data?.code.orEmpty()
        }
        val message = if (code.isNotEmpty()) {
            "Join our StudySync live voice session! Code: $code"
        } else {
            "Join our StudySync live voice session!"
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        startActivity(Intent.createChooser(shareIntent, "Invite to Voice Call"))
    }

    private fun observeStates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.roomState.collect { state ->
                        if (state is UiState.Success) {
                            val room = state.data ?: return@collect
                            roomCode = room.code
                            if (room.videoThumbnail.isNotBlank() && loadedThumbUrl != room.videoThumbnail) {
                                loadedThumbUrl = room.videoThumbnail
                                Glide.with(this@VoicePanelFragment)
                                    .load(room.videoThumbnail)
                                    .centerCrop()
                                    .into(ivVoiceVideoPreview)
                            }
                        }
                    }
                }

                launch {
                    combine(
                        viewModel.membersState,
                        viewModel.voiceConnectionState,
                        viewModel.voiceConnectedMemberIds,
                        viewModel.voiceSpeakingMemberIds,
                        viewModel.voiceMutedMemberIds
                    ) { membersState, connState, connectedIds, speakingIds, mutedIds ->
                        if (membersState is UiState.Success) {
                            latestMembers = membersState.data
                        }
                        VoiceGridSnapshot(
                            connState = connState,
                            connectedIds = connectedIds,
                            speakingIds = speakingIds,
                            mutedIds = mutedIds
                        )
                    }.collect { snap ->
                        renderVoiceState(snap)
                    }
                }

                launch {
                    viewModel.isVoiceMuted.collect { isMuted ->
                        if (isMuted) {
                            btnVoiceMicToggle.setBackgroundResource(R.drawable.bg_circle_dark)
                            ivVoiceMicIcon.setImageResource(R.drawable.ic_mic_off)
                            tvVoiceMicLabel.text = "Unmute"
                            tvVoiceMicLabel.setTextColor(
                                ContextCompat.getColor(requireContext(), R.color.dark_toolbar_leave_icon)
                            )
                        } else {
                            btnVoiceMicToggle.setBackgroundResource(R.drawable.bg_circle_white)
                            ivVoiceMicIcon.setImageResource(R.drawable.ic_mic_dark)
                            tvVoiceMicLabel.text = "Mute"
                            tvVoiceMicLabel.setTextColor(
                                ContextCompat.getColor(requireContext(), R.color.dark_text_secondary)
                            )
                        }
                    }
                }

                launch {
                    viewModel.isVoiceSpeakerOn.collect { isSpeakerOn ->
                        val ctx = requireContext()
                        if (isSpeakerOn) {
                            btnVoiceSpeakerToggle.setBackgroundResource(R.drawable.bg_dark_toolbar_active)
                            btnVoiceSpeakerToggle.alpha = 1.0f
                            ImageViewCompat.setImageTintList(
                                ivVoiceSpeakerIcon,
                                ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.white))
                            )
                            tvVoiceSpeakerLabel.text = "Speaker"
                            tvVoiceSpeakerLabel.setTextColor(
                                ContextCompat.getColor(ctx, R.color.dark_text_primary)
                            )
                        } else {
                            btnVoiceSpeakerToggle.setBackgroundResource(R.drawable.bg_circle_dark)
                            btnVoiceSpeakerToggle.alpha = 0.7f
                            ImageViewCompat.setImageTintList(
                                ivVoiceSpeakerIcon,
                                ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.dark_text_secondary))
                            )
                            tvVoiceSpeakerLabel.text = "Earpiece"
                            tvVoiceSpeakerLabel.setTextColor(
                                ContextCompat.getColor(ctx, R.color.dark_text_secondary)
                            )
                        }
                    }
                }
            }
        }
    }

    private fun renderVoiceState(snap: VoiceGridSnapshot) {
        val participants = buildParticipantItems(
            connectedIds = snap.connectedIds,
            speakingIds = snap.speakingIds,
            mutedIds = snap.mutedIds
        )
        adapter.submitList(participants)

        when (val state = snap.connState) {
            is VoiceConnectionState.Connecting -> {
                viewVoiceStatusDot.setBackgroundResource(R.drawable.bg_dot_indigo)
                tvVoiceStatusBadge.text = "CONNECTING"
                rvVoiceParticipants.visibility = View.GONE
                emptyVoiceState.showLoading("Connecting to voice channel...")
                ivVoiceBannerIcon.setImageResource(R.drawable.ic_sync)
                tvVoiceBannerText.text = "Live Audio: Joining study room channel..."
            }
            is VoiceConnectionState.Connected -> {
                viewVoiceStatusDot.setBackgroundResource(R.drawable.bg_dot_emerald)
                tvVoiceStatusBadge.text = "VOICE LIVE"
                emptyVoiceState.hide()
                rvVoiceParticipants.visibility = View.VISIBLE
                ivVoiceBannerIcon.setImageResource(R.drawable.ic_wifi_green)

                val firstSpeaker = participants.firstOrNull { it.isSpeaking }
                tvVoiceBannerText.text = if (firstSpeaker != null) {
                    "Live Audio: ${firstSpeaker.name} is speaking"
                } else {
                    "Live Audio: Optimized for clear group study (${participants.size} connected)"
                }
            }
            is VoiceConnectionState.Reconnecting -> {
                viewVoiceStatusDot.setBackgroundResource(R.drawable.bg_dot_indigo)
                tvVoiceStatusBadge.text = "RECONNECTING"
                if (participants.isNotEmpty()) {
                    emptyVoiceState.hide()
                    rvVoiceParticipants.visibility = View.VISIBLE
                } else {
                    rvVoiceParticipants.visibility = View.GONE
                    emptyVoiceState.showLoading(state.reason)
                }
                ivVoiceBannerIcon.setImageResource(R.drawable.ic_signal)
                tvVoiceBannerText.text = state.reason
            }
            is VoiceConnectionState.Error -> {
                viewVoiceStatusDot.setBackgroundResource(R.drawable.bg_status_dot_offline)
                tvVoiceStatusBadge.text = "VOICE ERROR"
                rvVoiceParticipants.visibility = View.GONE
                emptyVoiceState.showError(
                    title = "Voice Call Unavailable",
                    message = state.message,
                    retryText = "Retry",
                    onRetryClick = { ensureMicPermissionAndJoinVoice() }
                )
                ivVoiceBannerIcon.setImageResource(R.drawable.ic_plug_off)
                tvVoiceBannerText.text = state.message
            }
            is VoiceConnectionState.Disconnected -> {
                viewVoiceStatusDot.setBackgroundResource(R.drawable.bg_status_dot_offline)
                tvVoiceStatusBadge.text = "VOICE OFF"
                rvVoiceParticipants.visibility = View.GONE
                emptyVoiceState.showEmpty(
                    iconResId = R.drawable.ic_mic,
                    title = "Voice call not active",
                    message = "Tap Join Voice to speak live with everyone in this room",
                    actionText = "Join Voice",
                    onActionClick = { ensureMicPermissionAndJoinVoice() }
                )
                ivVoiceBannerIcon.setImageResource(R.drawable.ic_wifi_green)
                tvVoiceBannerText.text = "Tap Join Voice to start speaking with your group"
            }
        }
    }

    private fun buildParticipantItems(
        connectedIds: Set<String>,
        speakingIds: Set<String>,
        mutedIds: Set<String>
    ): List<VoiceParticipantItem> {
        if (connectedIds.isEmpty()) return emptyList()

        val myUid = viewModel.getCurrentUid()
        val membersByUid = latestMembers.associateBy { it.uid }
        val result = mutableListOf<VoiceParticipantItem>()

        // Preserve stable Firestore order first (host/join order) so tiles don't jump around
        for (member in latestMembers) {
            if (connectedIds.contains(member.uid)) {
                result.add(
                    VoiceParticipantItem(
                        uid = member.uid,
                        name = member.name.ifBlank { "Student" },
                        photoBase64 = member.photoBase64,
                        isHost = member.role == Constants.ROLE_HOST,
                        isSpeaking = speakingIds.contains(member.uid),
                        isMuted = mutedIds.contains(member.uid),
                        isLocal = member.uid == myUid
                    )
                )
            }
        }

        // Include any Agora participant whose member doc hasn't synced yet
        for (uid in connectedIds) {
            if (!membersByUid.containsKey(uid)) {
                val fallbackName = if (uid == myUid) {
                    viewModel.getCachedDisplayName()
                } else {
                    "Participant"
                }
                result.add(
                    VoiceParticipantItem(
                        uid = uid,
                        name = fallbackName,
                        photoBase64 = "",
                        isHost = false,
                        isSpeaking = speakingIds.contains(uid),
                        isMuted = mutedIds.contains(uid),
                        isLocal = uid == myUid
                    )
                )
            }
        }

        return result
    }

    private data class VoiceGridSnapshot(
        val connState: VoiceConnectionState,
        val connectedIds: Set<String>,
        val speakingIds: Set<String>,
        val mutedIds: Set<String>
    )

    private data class VoiceParticipantItem(
        val uid: String,
        val name: String,
        val photoBase64: String,
        val isHost: Boolean,
        val isSpeaking: Boolean,
        val isMuted: Boolean,
        val isLocal: Boolean
    )

    private class VoiceParticipantsAdapter(
        private val onInviteClick: () -> Unit
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        companion object {
            private const val VIEW_TYPE_PARTICIPANT = 0
            private const val VIEW_TYPE_INVITE = 1
        }

        private val participants = mutableListOf<VoiceParticipantItem>()

        fun submitList(newItems: List<VoiceParticipantItem>) {
            participants.clear()
            participants.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int {
            return if (position < participants.size) VIEW_TYPE_PARTICIPANT else VIEW_TYPE_INVITE
        }

        override fun getItemCount(): Int = participants.size + 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == VIEW_TYPE_PARTICIPANT) {
                val view = inflater.inflate(R.layout.item_voice_participant, parent, false)
                ParticipantViewHolder(view)
            } else {
                val view = inflater.inflate(R.layout.item_voice_invite, parent, false)
                InviteViewHolder(view)
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            if (holder is ParticipantViewHolder) {
                val item = participants[position]
                val context = holder.itemView.context

                holder.ivAvatar.loadProfileAvatar(item.photoBase64, item.name)
                holder.tvName.text = if (item.isLocal) "${item.name} (You)" else item.name

                if (item.isSpeaking && !item.isMuted) {
                    holder.viewRing.setBackgroundResource(R.drawable.bg_voice_active_ring)
                    holder.tvActivePill.visibility = View.VISIBLE
                    holder.ivAvatar.alpha = 1.0f
                    holder.tvName.setTextColor(
                        ContextCompat.getColor(context, R.color.dark_text_primary)
                    )
                } else {
                    holder.viewRing.setBackgroundResource(R.drawable.bg_voice_inactive_ring)
                    holder.tvActivePill.visibility = View.GONE
                    holder.ivAvatar.alpha = if (item.isMuted) 0.6f else 1.0f
                    holder.tvName.setTextColor(
                        ContextCompat.getColor(
                            context,
                            if (item.isMuted) R.color.dark_text_secondary else R.color.dark_text_primary
                        )
                    )
                }

                holder.frameMutedBadge.visibility = if (item.isMuted) View.VISIBLE else View.GONE
            } else if (holder is InviteViewHolder) {
                holder.itemView.setOnClickListener { onInviteClick() }
            }
        }

        class ParticipantViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val viewRing: View = itemView.findViewById(R.id.viewVoiceRing)
            val ivAvatar: ShapeableImageView = itemView.findViewById(R.id.ivVoiceParticipantAvatar)
            val frameMutedBadge: View = itemView.findViewById(R.id.frameVoiceMutedBadge)
            val tvActivePill: TextView = itemView.findViewById(R.id.tvActiveSpeakerPill)
            val tvName: TextView = itemView.findViewById(R.id.tvVoiceParticipantName)
        }

        class InviteViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView)
    }
}
