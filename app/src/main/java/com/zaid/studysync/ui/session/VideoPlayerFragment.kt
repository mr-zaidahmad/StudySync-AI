package com.zaid.studysync.ui.session

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.bumptech.glide.Glide
import com.google.android.material.imageview.ShapeableImageView
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import com.zaid.studysync.R
import com.zaid.studysync.data.model.RoomMember
import com.zaid.studysync.data.model.StudyRoom
import com.zaid.studysync.manager.PlaybackSyncState
import com.zaid.studysync.manager.VoiceConnectionState
import com.zaid.studysync.ui.ai.AiAssistantFragment
import com.zaid.studysync.ui.common.ConnectionBanner
import com.zaid.studysync.ui.common.HoldToConfirmDialog
import com.zaid.studysync.ui.common.PermissionExplainerDialog
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.Constants
import com.zaid.studysync.utils.PermissionHelper
import com.zaid.studysync.utils.TimeFormatter
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.extractYouTubeVideoId
import com.zaid.studysync.utils.loadProfileAvatar
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs

class VideoPlayerFragment : Fragment() {

    private val viewModel: SessionViewModel by activityViewModels()

    private lateinit var frameVideoPlayer: View
    private lateinit var youTubePlayerView: YouTubePlayerView
    private lateinit var ivLectureVideo: ImageView
    private lateinit var progressPlayerLoading: ProgressBar
    private lateinit var viewVideoTapSurface: View
    private lateinit var layoutPlayerError: View
    private lateinit var tvPlayerErrorMessage: TextView
    private lateinit var pillSyncStatus: View
    private lateinit var tvSyncBadgeText: TextView
    private lateinit var btnFullscreen: View
    private lateinit var btnPlayPause: ImageView
    private lateinit var seekBarVideo: SeekBar
    private lateinit var tvVideoTime: TextView
    private lateinit var scrollPlayerInfo: View
    private lateinit var connectionBanner: ConnectionBanner
    private lateinit var layoutSyncActorBanner: View
    private lateinit var tvSyncActorStatus: TextView
    private lateinit var layoutLiveVoiceBar: View
    private lateinit var ivLiveVoiceBarIcon: ImageView
    private lateinit var tvLiveVoiceBarStatus: TextView
    private lateinit var layoutWatchers: View
    private lateinit var ivWatcherOne: ShapeableImageView
    private lateinit var ivWatcherTwo: ShapeableImageView
    private lateinit var ivWatcherThree: ShapeableImageView
    private lateinit var tvWatchersSummary: TextView
    private lateinit var tvLectureBadge: TextView
    private lateinit var tvLectureTitle: TextView
    private lateinit var tvLectureDescription: TextView
    private lateinit var cardQuickResource: View
    private lateinit var layoutPlayerToolbar: View
    private lateinit var btnToolbarMic: View
    private lateinit var frameToolbarMicBg: FrameLayout
    private lateinit var ivToolbarMicIcon: ImageView
    private lateinit var tvToolbarMicLabel: TextView
    private lateinit var btnToolbarChat: View
    private lateinit var btnToolbarDoubt: View
    private lateinit var btnToolbarNote: View
    private lateinit var btnToolbarAi: View
    private lateinit var btnToolbarLeave: View

    private var youTubePlayer: YouTubePlayer? = null
    private var currentRoom: StudyRoom? = null
    private var currentMembers: List<RoomMember> = emptyList()
    private var pendingJumpSeconds: Int = -1
    private var roomVideoId: String = ""
    private var loadedVideoId: String = ""
    private var isLocalPlaying: Boolean = false
    private var isUserSeeking: Boolean = false
    private var isApplyingRemoteSync: Boolean = false
    private var hasStartedAnyPlayback: Boolean = false
    private var isFullscreen: Boolean = false
    private var isHostUser: Boolean = false
    private var bannerCycleIndex: Int = 0
    private var lastAppliedSyncTimestamp: Long = 0L

    private var remoteGuardJob: Job? = null
    private var statusBannerJob: Job? = null

    private val bannerStates = listOf(
        ConnectionBanner.State.SYNCING,
        ConnectionBanner.State.RECONNECTING,
        ConnectionBanner.State.LOST,
        ConnectionBanner.State.HIDDEN
    )

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!isAdded) return@registerForActivityResult
        if (granted) {
            joinVoiceAndOpenPanel()
        } else {
            val isPermanentlyDenied =
                !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
            PermissionExplainerDialog.showMicrophoneDeniedDialog(
                context = requireContext(),
                isPermanentlyDenied = isPermanentlyDenied,
                onRetryPermission = { launchMicrophonePermissionFlow() }
            )
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_video_player, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        frameVideoPlayer = view.findViewById(R.id.frameVideoPlayer)
        youTubePlayerView = view.findViewById(R.id.youtubePlayerView)
        ivLectureVideo = view.findViewById(R.id.ivLectureVideo)
        progressPlayerLoading = view.findViewById(R.id.progressPlayerLoading)
        viewVideoTapSurface = view.findViewById(R.id.viewVideoTapSurface)
        layoutPlayerError = view.findViewById(R.id.layoutPlayerError)
        tvPlayerErrorMessage = view.findViewById(R.id.tvPlayerErrorMessage)
        pillSyncStatus = view.findViewById(R.id.pillSyncStatus)
        tvSyncBadgeText = view.findViewById(R.id.tvSyncBadgeText)
        btnFullscreen = view.findViewById(R.id.btnFullscreen)
        btnPlayPause = view.findViewById(R.id.btnPlayPause)
        seekBarVideo = view.findViewById(R.id.seekBarVideo)
        tvVideoTime = view.findViewById(R.id.tvVideoTime)
        scrollPlayerInfo = view.findViewById(R.id.scrollPlayerInfo)
        connectionBanner = view.findViewById(R.id.connectionBanner)
        layoutSyncActorBanner = view.findViewById(R.id.layoutSyncActorBanner)
        tvSyncActorStatus = view.findViewById(R.id.tvSyncActorStatus)
        layoutLiveVoiceBar = view.findViewById(R.id.layoutLiveVoiceBar)
        ivLiveVoiceBarIcon = view.findViewById(R.id.ivLiveVoiceBarIcon)
        tvLiveVoiceBarStatus = view.findViewById(R.id.tvLiveVoiceBarStatus)
        layoutWatchers = view.findViewById(R.id.layoutWatchers)
        ivWatcherOne = view.findViewById(R.id.ivWatcherOne)
        ivWatcherTwo = view.findViewById(R.id.ivWatcherTwo)
        ivWatcherThree = view.findViewById(R.id.ivWatcherThree)
        tvWatchersSummary = view.findViewById(R.id.tvWatchersSummary)
        tvLectureBadge = view.findViewById(R.id.tvLectureBadge)
        tvLectureTitle = view.findViewById(R.id.tvLectureTitle)
        tvLectureDescription = view.findViewById(R.id.tvLectureDescription)
        cardQuickResource = view.findViewById(R.id.cardQuickResource)
        layoutPlayerToolbar = view.findViewById(R.id.layoutPlayerToolbar)
        btnToolbarMic = view.findViewById(R.id.btnToolbarMic)
        frameToolbarMicBg = view.findViewById(R.id.frameToolbarMicBg)
        ivToolbarMicIcon = view.findViewById(R.id.ivToolbarMicIcon)
        tvToolbarMicLabel = view.findViewById(R.id.tvToolbarMicLabel)
        btnToolbarChat = view.findViewById(R.id.btnToolbarChat)
        btnToolbarDoubt = view.findViewById(R.id.btnToolbarDoubt)
        btnToolbarNote = view.findViewById(R.id.btnToolbarNote)
        btnToolbarAi = view.findViewById(R.id.btnToolbarAi)
        btnToolbarLeave = view.findViewById(R.id.btnToolbarLeave)

        cardQuickResource.visibility = View.GONE
        tvLectureTitle.text = activity?.intent?.getStringExtra(RoomActivity.EXTRA_ROOM_TITLE).orEmpty()
        pendingJumpSeconds = activity?.intent?.getIntExtra(RoomActivity.EXTRA_SEEK_TO_SECONDS, -1) ?: -1

        val roomId = activity?.intent?.getStringExtra(RoomActivity.EXTRA_ROOM_ID).orEmpty()
        if (viewModel.getRoomId().isBlank() && roomId.isNotBlank()) {
            viewModel.loadRoom(roomId)
        }

        setupYouTubePlayer()
        setupControls()
        setupBackForFullscreen()
        observeStates()
    }

    private fun setupYouTubePlayer() {
        youTubePlayerView.enableAutomaticInitialization = false
        viewLifecycleOwner.lifecycle.addObserver(youTubePlayerView)

        val options = IFramePlayerOptions.Builder(requireContext())
            .controls(0)
            .rel(0)
            .ivLoadPolicy(3)
            .build()

        youTubePlayerView.initialize(object : AbstractYouTubePlayerListener() {
            override fun onReady(youTubePlayer: YouTubePlayer) {
                this@VideoPlayerFragment.youTubePlayer = youTubePlayer
                progressPlayerLoading.visibility = View.GONE
                maybeLoadRoomVideo()
            }

            override fun onStateChange(
                youTubePlayer: YouTubePlayer,
                state: PlayerConstants.PlayerState
            ) {
                when (state) {
                    PlayerConstants.PlayerState.PLAYING -> {
                        hasStartedAnyPlayback = true
                        ivLectureVideo.visibility = View.GONE
                        progressPlayerLoading.visibility = View.GONE
                        layoutPlayerError.visibility = View.GONE
                        updateLocalPlayPauseUi(playing = true)
                    }
                    PlayerConstants.PlayerState.PAUSED,
                    PlayerConstants.PlayerState.ENDED -> {
                        hasStartedAnyPlayback = true
                        progressPlayerLoading.visibility = View.GONE
                        updateLocalPlayPauseUi(playing = false)
                    }
                    PlayerConstants.PlayerState.VIDEO_CUED -> {
                        ivLectureVideo.visibility = View.GONE
                        progressPlayerLoading.visibility = View.GONE
                        updateLocalPlayPauseUi(playing = false)
                    }
                    PlayerConstants.PlayerState.BUFFERING -> {
                        progressPlayerLoading.visibility = View.VISIBLE
                    }
                    else -> Unit
                }
            }

            override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
                if (!isUserSeeking) {
                    viewModel.currentPositionSeconds = second
                    val currentInt = second.toInt().coerceAtLeast(0)
                    val totalInt = viewModel.videoDurationSeconds.toInt().coerceAtLeast(0)
                    if (seekBarVideo.max > 0) {
                        seekBarVideo.progress = currentInt.coerceAtMost(seekBarVideo.max)
                    }
                    updateVideoTimerText(currentInt, totalInt)
                }
            }

            override fun onVideoDuration(youTubePlayer: YouTubePlayer, duration: Float) {
                viewModel.videoDurationSeconds = duration
                val totalInt = duration.toInt().coerceAtLeast(1)
                seekBarVideo.max = totalInt
                updateVideoTimerText(viewModel.currentPositionSeconds.toInt().coerceAtLeast(0), duration.toInt())
            }

            override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) {
                progressPlayerLoading.visibility = View.GONE
                layoutPlayerError.visibility = View.VISIBLE
                tvPlayerErrorMessage.text = when (error) {
                    PlayerConstants.PlayerError.VIDEO_NOT_PLAYABLE_IN_EMBEDDED_PLAYER ->
                        "This YouTube video does not allow embedding. Please try another lecture link."
                    PlayerConstants.PlayerError.VIDEO_NOT_FOUND ->
                        "This YouTube video could not be found."
                    PlayerConstants.PlayerError.INVALID_PARAMETER_IN_REQUEST ->
                        "Invalid YouTube video ID for this room."
                    else ->
                        "Unable to play this video right now. Check your internet connection."
                }
            }
        }, options)
    }

    private fun setupControls() {
        pillSyncStatus.setOnClickListener {
            val state = bannerStates[bannerCycleIndex % bannerStates.size]
            bannerCycleIndex++
            connectionBanner.setState(state)
        }

        connectionBanner.setOnRetryClickListener {
            connectionBanner.setState(ConnectionBanner.State.SYNCING)
            viewModel.loadRoom(viewModel.getRoomId())
        }

        val togglePlaybackAction: (View) -> Unit = {
            togglePlayPauseAndSync()
        }
        btnPlayPause.setOnClickListener(togglePlaybackAction)
        viewVideoTapSurface.setOnClickListener(togglePlaybackAction)

        btnFullscreen.setOnClickListener {
            setFullscreenMode(!isFullscreen)
        }

        seekBarVideo.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    updateVideoTimerText(progress, viewModel.videoDurationSeconds.toInt().coerceAtLeast(0))
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isUserSeeking = true
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val targetSec = (seekBar?.progress ?: 0).toFloat()
                isUserSeeking = false
                viewModel.currentPositionSeconds = targetSec
                youTubePlayer?.seekTo(targetSec)
                viewModel.broadcastPlaybackState(isLocalPlaying, targetSec.toDouble())
            }
        })

        layoutWatchers.setOnClickListener {
            findNavController().navigate(R.id.action_videoPlayer_to_participants)
        }

        layoutLiveVoiceBar.setOnClickListener {
            openVoicePanel()
        }

        btnToolbarMic.setOnClickListener {
            if (viewModel.isVoiceActive()) {
                AnimationUtils.playToggleSquash(frameToolbarMicBg)
                viewModel.toggleVoiceMute()
            } else {
                requestMicPermissionAndJoinVoice()
            }
        }

        btnToolbarMic.setOnLongClickListener {
            if (viewModel.isVoiceActive()) {
                openVoicePanel()
            } else {
                requestMicPermissionAndJoinVoice()
            }
            true
        }

        btnToolbarChat.setOnClickListener {
            ChatBottomSheet().show(childFragmentManager, "ChatBottomSheet")
        }

        btnToolbarDoubt.setOnClickListener {
            val timestampSeconds = viewModel.currentPositionSeconds.toInt().coerceAtLeast(0)
            if (isLocalPlaying) {
                youTubePlayer?.pause()
                updateLocalPlayPauseUi(playing = false)
                viewModel.pauseRoomForDoubt()
            }
            RaiseDoubtDialog.newInstance(timestampSeconds)
                .show(childFragmentManager, "RaiseDoubtDialog")
        }

        btnToolbarNote.setOnClickListener {
            val timestampSeconds = viewModel.currentPositionSeconds.toInt().coerceAtLeast(0)
            AddNoteDialog.newInstance(timestampSeconds)
                .show(childFragmentManager, "AddNoteDialog")
        }

        btnToolbarAi.setOnClickListener {
            val room = currentRoom
            val timestampSeconds = viewModel.currentPositionSeconds.toInt().coerceAtLeast(0)
            val args = Bundle().apply {
                putString(AiAssistantFragment.ARG_ROOM_ID, room?.id ?: viewModel.getRoomId())
                putString(AiAssistantFragment.ARG_ROOM_NAME, room?.name.orEmpty())
                putString(
                    AiAssistantFragment.ARG_VIDEO_ID,
                    room?.videoId?.ifBlank { roomVideoId } ?: roomVideoId
                )
                putString(AiAssistantFragment.ARG_VIDEO_TITLE, room?.videoTitle.orEmpty())
                putString(AiAssistantFragment.ARG_VIDEO_URL, room?.videoUrl.orEmpty())
                putInt(AiAssistantFragment.ARG_TIMESTAMP_SECONDS, timestampSeconds)
            }
            findNavController().navigate(R.id.action_videoPlayer_to_aiAssistant, args)
        }

        btnToolbarLeave.setOnClickListener {
            if (isHostUser) {
                HoldToConfirmDialog.show(
                    context = requireContext(),
                    title = "End Live Session?",
                    message = "You are the host. Press and hold to end this study session for all participants.",
                    holdLabel = "Hold to End Session",
                    iconResId = R.drawable.ic_call_end,
                    onConfirmed = { viewModel.leaveOrEndRoom(true) }
                )
            } else {
                viewModel.leaveOrEndRoom(false)
            }
        }
    }

    private fun requestMicPermissionAndJoinVoice() {
        if (PermissionHelper.hasMicrophonePermission(requireContext())) {
            joinVoiceAndOpenPanel()
        } else {
            PermissionExplainerDialog.showMicrophoneExplainer(
                context = requireContext(),
                onConfirm = { launchMicrophonePermissionFlow() }
            )
        }
    }

    private fun launchMicrophonePermissionFlow() {
        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun joinVoiceAndOpenPanel() {
        viewModel.joinVoiceChannel()
        openVoicePanel()
    }

    private fun openVoicePanel() {
        val navController = findNavController()
        if (navController.currentDestination?.id == R.id.videoPlayerFragment) {
            navController.navigate(R.id.action_videoPlayer_to_voicePanel)
        }
    }

    private fun setupBackForFullscreen() {
        requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (isFullscreen) {
                        setFullscreenMode(false)
                    } else {
                        isEnabled = false
                        requireActivity().onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        )
    }

    private fun setFullscreenMode(enable: Boolean) {
        isFullscreen = enable
        val params = frameVideoPlayer.layoutParams as ConstraintLayout.LayoutParams
        if (enable) {
            scrollPlayerInfo.visibility = View.GONE
            layoutPlayerToolbar.visibility = View.GONE
            params.dimensionRatio = null
            params.height = 0
            params.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
            frameVideoPlayer.layoutParams = params
            requireActivity().requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            requireActivity().requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            scrollPlayerInfo.visibility = View.VISIBLE
            layoutPlayerToolbar.visibility = View.VISIBLE
            params.bottomToBottom = ConstraintLayout.LayoutParams.UNSET
            params.height = 0
            params.dimensionRatio = "16:9"
            frameVideoPlayer.layoutParams = params
        }
    }

    private fun togglePlayPauseAndSync() {
        val player = youTubePlayer
        if (player == null || loadedVideoId.isBlank()) {
            Toast.makeText(requireContext(), "Video is still loading...", Toast.LENGTH_SHORT).show()
            return
        }
        val nextPlaying = !isLocalPlaying
        updateLocalPlayPauseUi(playing = nextPlaying)
        if (nextPlaying) {
            player.play()
        } else {
            player.pause()
        }
        viewModel.broadcastPlaybackState(
            isPlaying = nextPlaying,
            positionSeconds = viewModel.currentPositionSeconds.toDouble().coerceAtLeast(0.0)
        )
    }

    private fun updateLocalPlayPauseUi(playing: Boolean) {
        isLocalPlaying = playing
        viewModel.isLocalPlaying = playing
        btnPlayPause.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
    }

    private fun updateVideoTimerText(currentSec: Int, totalSec: Int) {
        val cur = TimeFormatter.formatVideoSeconds(currentSec.coerceAtLeast(0))
        val tot = TimeFormatter.formatVideoSeconds(totalSec.coerceAtLeast(0))
        tvVideoTime.text = "$cur / $tot"
    }

    private fun maybeLoadRoomVideo() {
        val player = youTubePlayer ?: return
        if (roomVideoId.isBlank() || loadedVideoId == roomVideoId) return

        loadedVideoId = roomVideoId
        layoutPlayerError.visibility = View.GONE

        if (pendingJumpSeconds >= 0) {
            val jumpTarget = pendingJumpSeconds
            pendingJumpSeconds = -1
            activity?.intent?.removeExtra(RoomActivity.EXTRA_SEEK_TO_SECONDS)
            viewModel.currentPositionSeconds = jumpTarget.toFloat()
            markApplyingRemoteSyncTemporarily()
            player.loadVideo(roomVideoId, jumpTarget.toFloat())
            updateLocalPlayPauseUi(playing = true)
            updateVideoTimerText(jumpTarget, viewModel.videoDurationSeconds.toInt())
            viewModel.broadcastPlaybackState(isPlaying = true, positionSeconds = jumpTarget.toDouble())
            showSyncActorBanner("Jumped to ${TimeFormatter.formatVideoSeconds(jumpTarget)}")
            return
        }

        val latestSync = viewModel.syncState.value
        if (latestSync != null && latestSync.updatedAt > 0L) {
            val targetSec = computeTargetSecond(latestSync)
            viewModel.currentPositionSeconds = targetSec.toFloat()
            lastAppliedSyncTimestamp = latestSync.updatedAt
            markApplyingRemoteSyncTemporarily()
            if (latestSync.isPlaying) {
                player.loadVideo(roomVideoId, targetSec.toFloat())
                updateLocalPlayPauseUi(playing = true)
            } else {
                player.cueVideo(roomVideoId, targetSec.toFloat())
                updateLocalPlayPauseUi(playing = false)
            }
            updateVideoTimerText(targetSec.toInt(), viewModel.videoDurationSeconds.toInt())
        } else {
            player.cueVideo(roomVideoId, 0f)
            updateLocalPlayPauseUi(playing = false)
        }
    }

    private fun computeTargetSecond(sync: PlaybackSyncState): Double {
        val elapsedSec = if (sync.isPlaying && sync.updatedAt > 0L) {
            ((System.currentTimeMillis() - sync.updatedAt).coerceIn(0L, 30_000L)) / 1000.0
        } else {
            0.0
        }
        val duration = viewModel.videoDurationSeconds
        val maxSec = if (duration > 0f) duration.toDouble() else Double.MAX_VALUE
        return (sync.positionSeconds + elapsedSec).coerceIn(0.0, maxSec)
    }

    private fun applyRemoteSync(remote: PlaybackSyncState) {
        if (viewModel.isOwnRecentSync(remote)) return
        if (remote.updatedAt > 0L && remote.updatedAt == lastAppliedSyncTimestamp) return

        val player = youTubePlayer ?: return
        if (loadedVideoId.isBlank()) return

        lastAppliedSyncTimestamp = remote.updatedAt
        val targetSec = computeTargetSecond(remote)

        markApplyingRemoteSyncTemporarily()

        if (!hasStartedAnyPlayback) {
            viewModel.currentPositionSeconds = targetSec.toFloat()
            if (seekBarVideo.max > 0) {
                seekBarVideo.progress = targetSec.toInt().coerceIn(0, seekBarVideo.max)
            }
            updateVideoTimerText(targetSec.toInt(), viewModel.videoDurationSeconds.toInt())
            if (remote.isPlaying) {
                player.loadVideo(loadedVideoId, targetSec.toFloat())
            } else {
                player.cueVideo(loadedVideoId, targetSec.toFloat())
            }
        } else {
            if (!isUserSeeking && abs(viewModel.currentPositionSeconds.toDouble() - targetSec) > 2.0) {
                player.seekTo(targetSec.toFloat())
                viewModel.currentPositionSeconds = targetSec.toFloat()
                if (seekBarVideo.max > 0) {
                    seekBarVideo.progress = targetSec.toInt().coerceIn(0, seekBarVideo.max)
                }
                updateVideoTimerText(targetSec.toInt(), viewModel.videoDurationSeconds.toInt())
            }

            if (remote.isPlaying) {
                player.play()
            } else {
                player.pause()
            }
        }
        updateLocalPlayPauseUi(playing = remote.isPlaying)

        if (remote.updatedByName.isNotBlank()) {
            val actor = remote.updatedByName.substringBefore(" ")
            val msg = if (remote.isPlaying) {
                "$actor resumed playback"
            } else {
                "$actor paused at ${TimeFormatter.formatVideoSeconds(targetSec.toInt())}"
            }
            showSyncActorBanner(msg)
        }
    }

    private fun markApplyingRemoteSyncTemporarily() {
        isApplyingRemoteSync = true
        remoteGuardJob?.cancel()
        remoteGuardJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(400L)
            isApplyingRemoteSync = false
        }
    }

    private fun showSyncActorBanner(message: String) {
        tvSyncActorStatus.text = message
        layoutSyncActorBanner.visibility = View.VISIBLE
        statusBannerJob?.cancel()
        statusBannerJob = viewLifecycleOwner.lifecycleScope.launch {
            delay(4500L)
            layoutSyncActorBanner.visibility = View.GONE
        }
    }

    private fun renderVoiceUi(
        connState: VoiceConnectionState,
        isMuted: Boolean,
        connectedIds: Set<String>,
        speakingIds: Set<String>
    ) {
        val ctx = requireContext()
        val emerald = ContextCompat.getColor(ctx, R.color.secondary_emerald)
        val danger = ContextCompat.getColor(ctx, R.color.dark_toolbar_leave_icon)
        val secondary = ContextCompat.getColor(ctx, R.color.dark_text_secondary)
        val mutedText = ContextCompat.getColor(ctx, R.color.text_secondary)
        val white = ContextCompat.getColor(ctx, R.color.white)
        val indigoTint = ContextCompat.getColor(ctx, R.color.primary_indigo)

        when (connState) {
            is VoiceConnectionState.Disconnected -> {
                frameToolbarMicBg.setBackgroundResource(R.drawable.bg_dark_toolbar_item)
                ivToolbarMicIcon.setImageResource(R.drawable.ic_mic)
                ImageViewCompat.setImageTintList(ivToolbarMicIcon, ColorStateList.valueOf(secondary))
                tvToolbarMicLabel.text = "MIC"
                tvToolbarMicLabel.setTextColor(mutedText)
                layoutLiveVoiceBar.visibility = View.GONE
            }
            is VoiceConnectionState.Connecting,
            is VoiceConnectionState.Reconnecting -> {
                frameToolbarMicBg.setBackgroundResource(R.drawable.bg_dark_toolbar_active)
                ivToolbarMicIcon.setImageResource(if (isMuted) R.drawable.ic_mic_off else R.drawable.ic_mic)
                ImageViewCompat.setImageTintList(
                    ivToolbarMicIcon,
                    if (isMuted) null else ColorStateList.valueOf(white)
                )
                tvToolbarMicLabel.text = if (connState is VoiceConnectionState.Connecting) "JOINING" else "RECONN"
                tvToolbarMicLabel.setTextColor(ContextCompat.getColor(ctx, R.color.primary_indigo_soft))
                layoutLiveVoiceBar.visibility = View.VISIBLE
                ivLiveVoiceBarIcon.setImageResource(R.drawable.ic_signal)
                tvLiveVoiceBarStatus.text = when (connState) {
                    is VoiceConnectionState.Reconnecting -> connState.reason
                    else -> "Connecting to voice call..."
                }
            }
            is VoiceConnectionState.Connected -> {
                if (isMuted) {
                    frameToolbarMicBg.setBackgroundResource(R.drawable.bg_dark_toolbar_item)
                    ivToolbarMicIcon.setImageResource(R.drawable.ic_mic_off)
                    ImageViewCompat.setImageTintList(ivToolbarMicIcon, null)
                    tvToolbarMicLabel.text = "MUTED"
                    tvToolbarMicLabel.setTextColor(danger)
                } else {
                    frameToolbarMicBg.setBackgroundResource(R.drawable.bg_dark_toolbar_emerald)
                    ivToolbarMicIcon.setImageResource(R.drawable.ic_mic)
                    ImageViewCompat.setImageTintList(ivToolbarMicIcon, ColorStateList.valueOf(white))
                    tvToolbarMicLabel.text = "LIVE"
                    tvToolbarMicLabel.setTextColor(emerald)
                }

                layoutLiveVoiceBar.visibility = View.VISIBLE
                ivLiveVoiceBarIcon.setImageResource(if (isMuted) R.drawable.ic_mic_off else R.drawable.ic_mic_green)

                val firstSpeakerUid = speakingIds.firstOrNull()
                val firstSpeakerName = if (firstSpeakerUid != null) {
                    currentMembers.firstOrNull { it.uid == firstSpeakerUid }
                        ?.name?.substringBefore(" ")
                        ?.takeIf { it.isNotBlank() }
                        ?: if (firstSpeakerUid == viewModel.getCurrentUid()) {
                            viewModel.getCachedDisplayName().substringBefore(" ")
                        } else {
                            "Member"
                        }
                } else {
                    null
                }

                tvLiveVoiceBarStatus.text = if (firstSpeakerName != null) {
                    "Speaking: $firstSpeakerName • Tap Mic to ${if (isMuted) "unmute" else "mute"}"
                } else {
                    val count = connectedIds.size.coerceAtLeast(1)
                    "Voice Live ($count in call) • Tap Mic to ${if (isMuted) "unmute" else "mute"}"
                }
            }
            is VoiceConnectionState.Error -> {
                frameToolbarMicBg.setBackgroundResource(R.drawable.bg_dark_toolbar_leave)
                ivToolbarMicIcon.setImageResource(R.drawable.ic_mic_off)
                ImageViewCompat.setImageTintList(ivToolbarMicIcon, null)
                tvToolbarMicLabel.text = "MIC ERR"
                tvToolbarMicLabel.setTextColor(danger)
                layoutLiveVoiceBar.visibility = View.VISIBLE
                ivLiveVoiceBarIcon.setImageResource(R.drawable.ic_info)
                tvLiveVoiceBarStatus.text = connState.message
            }
        }

        // Update watcher avatar rings with subtle active-speaker emerald glow or connected indigo ring
        val avatarViews = listOf(ivWatcherOne, ivWatcherTwo, ivWatcherThree)
        val density = resources.displayMetrics.density
        val defaultRing = ContextCompat.getColor(ctx, R.color.dark_background)
        avatarViews.forEachIndexed { idx, avatarView ->
            val member = currentMembers.getOrNull(idx)
            if (member != null) {
                avatarView.visibility = View.VISIBLE
                avatarView.loadProfileAvatar(member.photoBase64, member.name)
                when {
                    speakingIds.contains(member.uid) -> {
                        avatarView.strokeColor = ColorStateList.valueOf(emerald)
                        avatarView.strokeWidth = 2.5f * density
                    }
                    connectedIds.contains(member.uid) -> {
                        avatarView.strokeColor = ColorStateList.valueOf(indigoTint)
                        avatarView.strokeWidth = 1.8f * density
                    }
                    else -> {
                        avatarView.strokeColor = ColorStateList.valueOf(defaultRing)
                        avatarView.strokeWidth = 1.5f * density
                    }
                }
            } else {
                avatarView.visibility = View.GONE
            }
        }
    }

    private fun observeStates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.roomState.collect { state ->
                        when (state) {
                            is UiState.Success -> {
                                val room = state.data
                                if (room == null) {
                                    Toast.makeText(requireContext(), "Room no longer exists", Toast.LENGTH_SHORT).show()
                                    requireActivity().finish()
                                    return@collect
                                }
                                if (room.status == Constants.ROOM_STATUS_ENDED) {
                                    Toast.makeText(requireContext(), "Session has ended", Toast.LENGTH_SHORT).show()
                                    requireActivity().finish()
                                    return@collect
                                }

                                isHostUser = room.hostId == viewModel.getCurrentUid()
                                currentRoom = room
                                tvLectureTitle.text = room.name
                                tvLectureBadge.text = if (room.code.isNotBlank()) {
                                    "CODE\n${room.code}"
                                } else {
                                    "LIVE"
                                }

                                if (room.videoTitle.isNotBlank()) {
                                    tvLectureDescription.visibility = View.VISIBLE
                                    tvLectureDescription.text = room.videoTitle
                                } else {
                                    tvLectureDescription.visibility = View.GONE
                                }

                                if (room.videoThumbnail.isNotBlank() && loadedVideoId.isBlank()) {
                                    Glide.with(this@VideoPlayerFragment)
                                        .load(room.videoThumbnail)
                                        .centerCrop()
                                        .into(ivLectureVideo)
                                }

                                val parsedId = room.videoId.ifBlank {
                                    room.videoUrl.extractYouTubeVideoId().orEmpty()
                                }
                                if (parsedId.isNotBlank() && roomVideoId != parsedId) {
                                    roomVideoId = parsedId
                                    maybeLoadRoomVideo()
                                } else if (parsedId.isBlank()) {
                                    progressPlayerLoading.visibility = View.GONE
                                    layoutPlayerError.visibility = View.VISIBLE
                                    tvPlayerErrorMessage.text = "No valid YouTube video URL was found for this room."
                                }
                            }
                            is UiState.Error -> {
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_SHORT).show()
                            }
                            else -> Unit
                        }
                    }
                }

                launch {
                    viewModel.syncState.collect { sync ->
                        if (sync != null) {
                            applyRemoteSync(sync)
                        }
                    }
                }

                launch {
                    combine(
                        viewModel.membersState,
                        viewModel.voiceConnectionState,
                        viewModel.isVoiceMuted,
                        viewModel.voiceConnectedMemberIds,
                        viewModel.voiceSpeakingMemberIds
                    ) { membersState, connState, isMuted, connectedIds, speakingIds ->
                        if (membersState is UiState.Success) {
                            currentMembers = membersState.data
                            tvSyncBadgeText.text = "SYNCED • ${currentMembers.size}"
                            val names = currentMembers.map { it.name.substringBefore(" ").ifBlank { "Member" } }
                            tvWatchersSummary.text = when {
                                currentMembers.isEmpty() -> "0 participants watching"
                                currentMembers.size == 1 -> "${names[0]} is watching"
                                currentMembers.size == 2 -> "${names[0]} and ${names[1]} are watching"
                                else -> "${names[0]}, ${names[1]}, and ${currentMembers.size - 2} other(s) are watching"
                            }
                        }
                        QuadVoiceRenderData(connState, isMuted, connectedIds, speakingIds)
                    }.collect { voiceData ->
                        renderVoiceUi(
                            connState = voiceData.connState,
                            isMuted = voiceData.isMuted,
                            connectedIds = voiceData.connectedIds,
                            speakingIds = voiceData.speakingIds
                        )
                    }
                }

                launch {
                    viewModel.actionState.collect { state ->
                        when (state) {
                            is UiState.Loading -> {
                                btnToolbarLeave.isEnabled = false
                            }
                            is UiState.Success -> {
                                btnToolbarLeave.isEnabled = true
                                if (state.data == "left") {
                                    viewModel.resetActionState()
                                    requireActivity().finish()
                                }
                            }
                            is UiState.Error -> {
                                btnToolbarLeave.isEnabled = true
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                                viewModel.resetActionState()
                            }
                            is UiState.Idle -> {
                                btnToolbarLeave.isEnabled = true
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        if (isFullscreen) {
            requireActivity().requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        remoteGuardJob?.cancel()
        statusBannerJob?.cancel()
        if (this::youTubePlayerView.isInitialized) {
            youTubePlayerView.release()
        }
        youTubePlayer = null
        loadedVideoId = ""
        hasStartedAnyPlayback = false
        super.onDestroyView()
    }

    private data class QuadVoiceRenderData(
        val connState: VoiceConnectionState,
        val isMuted: Boolean,
        val connectedIds: Set<String>,
        val speakingIds: Set<String>
    )
}
