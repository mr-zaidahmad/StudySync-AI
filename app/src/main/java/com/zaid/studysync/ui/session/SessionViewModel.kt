package com.zaid.studysync.ui.session

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zaid.studysync.data.model.ChatMessage
import com.zaid.studysync.data.model.Doubt
import com.zaid.studysync.data.model.Note
import com.zaid.studysync.data.model.RoomMember
import com.zaid.studysync.data.model.StudyRoom
import com.zaid.studysync.data.repository.AiRepository
import com.zaid.studysync.data.repository.AuthRepository
import com.zaid.studysync.data.repository.ChatRepository
import com.zaid.studysync.data.repository.DoubtRepository
import com.zaid.studysync.data.repository.NoteRepository
import com.zaid.studysync.data.repository.RoomRepository
import com.zaid.studysync.data.repository.UserRepository
import com.zaid.studysync.manager.AgoraVoiceManager
import com.zaid.studysync.manager.PlaybackSyncState
import com.zaid.studysync.manager.VideoSyncManager
import com.zaid.studysync.manager.VoiceConnectionState
import com.zaid.studysync.utils.Constants
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.extractYouTubeVideoId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SessionViewModel(application: Application) : AndroidViewModel(application) {

    private val authRepository = AuthRepository()
    private val userRepository = UserRepository()
    private val roomRepository = RoomRepository()
    private val chatRepository = ChatRepository()
    private val doubtRepository = DoubtRepository()
    private val noteRepository = NoteRepository()
    private val aiRepository = AiRepository()
    private val videoSyncManager = VideoSyncManager()
    private val agoraVoiceManager = AgoraVoiceManager(application.applicationContext)

    private val _roomState = MutableStateFlow<UiState<StudyRoom?>>(UiState.Loading)
    val roomState: StateFlow<UiState<StudyRoom?>> = _roomState

    private val _membersState = MutableStateFlow<UiState<List<RoomMember>>>(UiState.Loading)
    val membersState: StateFlow<UiState<List<RoomMember>>> = _membersState

    private val _messagesState = MutableStateFlow<UiState<List<ChatMessage>>>(UiState.Loading)
    val messagesState: StateFlow<UiState<List<ChatMessage>>> = _messagesState

    private val _syncState = MutableStateFlow<PlaybackSyncState?>(null)
    val syncState: StateFlow<PlaybackSyncState?> = _syncState

    val voiceConnectionState: StateFlow<VoiceConnectionState> = agoraVoiceManager.connectionState
    val isVoiceMuted: StateFlow<Boolean> = agoraVoiceManager.isMuted
    val isVoiceSpeakerOn: StateFlow<Boolean> = agoraVoiceManager.isSpeakerOn
    val isRemoteAudioMuted: StateFlow<Boolean> = agoraVoiceManager.isRemoteAudioMuted
    val voiceConnectedMemberIds: StateFlow<Set<String>> = agoraVoiceManager.connectedMemberIds
    val voiceSpeakingMemberIds: StateFlow<Set<String>> = agoraVoiceManager.speakingMemberIds
    val voiceMutedMemberIds: StateFlow<Set<String>> = agoraVoiceManager.mutedMemberIds

    private val _actionState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val actionState: StateFlow<UiState<String>> = _actionState

    private val _sendChatState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val sendChatState: StateFlow<UiState<Unit>> = _sendChatState

    private val _raiseDoubtState = MutableStateFlow<UiState<Doubt>>(UiState.Idle)
    val raiseDoubtState: StateFlow<UiState<Doubt>> = _raiseDoubtState

    private val _addNoteState = MutableStateFlow<UiState<Note>>(UiState.Idle)
    val addNoteState: StateFlow<UiState<Note>> = _addNoteState

    var currentPositionSeconds: Float = 0f
    var videoDurationSeconds: Float = 0f
    var isLocalPlaying: Boolean = false

    private var currentRoomId: String = ""
    private var cachedUserName: String = ""
    private var lastSentSyncTimestamp: Long = 0L

    private var roomJob: Job? = null
    private var membersJob: Job? = null
    private var messagesJob: Job? = null
    private var syncJob: Job? = null

    fun getCurrentUid(): String = authRepository.currentUser?.uid.orEmpty()

    fun getRoomId(): String = currentRoomId

    fun isVoiceActive(): Boolean = agoraVoiceManager.isVoiceActive()

    fun joinVoiceChannel() {
        val roomId = currentRoomId
        val uid = getCurrentUid()
        if (roomId.isBlank() || uid.isBlank()) return
        agoraVoiceManager.joinChannel(roomId, uid)
    }

    fun toggleVoiceMute(): Boolean = agoraVoiceManager.toggleMute()

    fun setVoiceMuted(muted: Boolean) = agoraVoiceManager.setMuted(muted)

    fun toggleVoiceSpeaker(): Boolean = agoraVoiceManager.toggleSpeaker()

    fun toggleRemoteAudioMute(): Boolean = agoraVoiceManager.toggleRemoteAudioMute()

    fun leaveVoiceChannel() {
        agoraVoiceManager.leaveChannel()
    }

    fun isOwnRecentSync(state: PlaybackSyncState): Boolean {
        val myUid = getCurrentUid()
        return myUid.isNotBlank() &&
            state.updatedById == myUid &&
            state.updatedAt == lastSentSyncTimestamp
    }

    fun loadRoom(roomId: String) {
        if (roomId.isBlank()) {
            _roomState.value = UiState.Error("Invalid room reference.")
            return
        }
        if (currentRoomId == roomId && roomJob?.isActive == true) return
        currentRoomId = roomId

        roomJob?.cancel()
        membersJob?.cancel()
        messagesJob?.cancel()
        syncJob?.cancel()

        _roomState.value = UiState.Loading
        _membersState.value = UiState.Loading
        _messagesState.value = UiState.Loading

        viewModelScope.launch {
            resolveMyDisplayName()
        }

        roomJob = viewModelScope.launch {
            roomRepository.observeRoom(roomId).collect { res ->
                res.onSuccess { room ->
                    if (room == null || room.status == Constants.ROOM_STATUS_ENDED) {
                        agoraVoiceManager.leaveChannel()
                    }
                    _roomState.value = UiState.Success(room)
                }.onFailure { err ->
                    _roomState.value = UiState.Error(err.message ?: "Could not load room details.")
                }
            }
        }

        membersJob = viewModelScope.launch {
            roomRepository.observeMembers(roomId).collect { res ->
                _membersState.value = res.fold(
                    onSuccess = { UiState.Success(it) },
                    onFailure = { UiState.Error(it.message ?: "Could not load room members.") }
                )
            }
        }

        messagesJob = viewModelScope.launch {
            chatRepository.observeMessages(roomId).collect { res ->
                _messagesState.value = res.fold(
                    onSuccess = { UiState.Success(it) },
                    onFailure = { UiState.Error(it.message ?: "Could not load chat messages.") }
                )
            }
        }

        syncJob = viewModelScope.launch {
            videoSyncManager.observePlaybackState(roomId).collect { state ->
                _syncState.value = state
            }
        }
    }

    private suspend fun resolveMyDisplayName(): String {
        if (cachedUserName.isNotBlank()) return cachedUserName
        val user = authRepository.currentUser ?: return "Student"
        val profile = userRepository.getUser(user.uid).getOrNull()
        cachedUserName = profile?.fullName?.takeIf { it.isNotBlank() }
            ?: user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")
            ?: "Student"
        return cachedUserName
    }

    fun getCachedDisplayName(): String {
        if (cachedUserName.isNotBlank()) return cachedUserName
        val user = authRepository.currentUser
        return user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")
            ?: "Student"
    }

    fun broadcastPlaybackState(isPlaying: Boolean, positionSeconds: Double) {
        val roomId = currentRoomId
        val uid = getCurrentUid()
        if (roomId.isBlank() || uid.isBlank()) return

        val ts = System.currentTimeMillis()
        lastSentSyncTimestamp = ts
        isLocalPlaying = isPlaying
        currentPositionSeconds = positionSeconds.toFloat().coerceAtLeast(0f)

        viewModelScope.launch {
            val name = resolveMyDisplayName()
            videoSyncManager.updatePlaybackState(
                roomId = roomId,
                isPlaying = isPlaying,
                positionSeconds = positionSeconds.coerceAtLeast(0.0),
                userId = uid,
                userName = name,
                updatedAt = ts
            )
        }
    }

    fun pauseRoomForDoubt() {
        val currentlyPlaying = _syncState.value?.isPlaying == true || isLocalPlaying
        if (currentlyPlaying) {
            broadcastPlaybackState(
                isPlaying = false,
                positionSeconds = currentPositionSeconds.toDouble().coerceAtLeast(0.0)
            )
        }
    }

    fun startSession() {
        val roomId = currentRoomId
        if (roomId.isBlank()) return
        viewModelScope.launch {
            _actionState.value = UiState.Loading
            val res = roomRepository.startSession(roomId)
            _actionState.value = res.fold(
                onSuccess = { UiState.Success("started") },
                onFailure = { UiState.Error(it.message ?: "Could not start session.") }
            )
        }
    }

    fun leaveOrEndRoom(isHost: Boolean) {
        val roomId = currentRoomId
        val uid = getCurrentUid()
        agoraVoiceManager.leaveChannel()
        if (roomId.isBlank() || uid.isBlank()) {
            _actionState.value = UiState.Success("left")
            return
        }
        viewModelScope.launch {
            _actionState.value = UiState.Loading
            val res = roomRepository.leaveOrEndRoom(roomId, uid, isHost)
            _actionState.value = res.fold(
                onSuccess = {
                    agoraVoiceManager.destroy()
                    UiState.Success("left")
                },
                onFailure = { UiState.Error(it.message ?: "Could not leave room.") }
            )
        }
    }

    fun removeMember(memberUid: String) {
        val roomId = currentRoomId
        if (roomId.isBlank()) return
        viewModelScope.launch {
            _actionState.value = UiState.Loading
            val res = roomRepository.removeMember(roomId, memberUid)
            _actionState.value = res.fold(
                onSuccess = { UiState.Success("removed") },
                onFailure = { UiState.Error(it.message ?: "Could not remove member.") }
            )
        }
    }

    fun sendChatMessage(text: String) {
        val roomId = currentRoomId
        val user = authRepository.currentUser
        if (roomId.isBlank() || user == null) {
            _sendChatState.value = UiState.Error("You must be inside a room to send messages.")
            return
        }
        viewModelScope.launch {
            _sendChatState.value = UiState.Loading
            val senderName = resolveMyDisplayName()
            val res = chatRepository.sendMessage(roomId, user.uid, senderName, text)
            _sendChatState.value = res.fold(
                onSuccess = { UiState.Success(Unit) },
                onFailure = { UiState.Error(it.message ?: "Could not send message.") }
            )
        }
    }

    fun raiseDoubt(question: String, videoTimestampSeconds: Int) {
        val roomId = currentRoomId
        val user = authRepository.currentUser
        val currentRoom = (roomState.value as? UiState.Success)?.data
        if (roomId.isBlank() || user == null) {
            _raiseDoubtState.value = UiState.Error("Room session is not active.")
            return
        }
        viewModelScope.launch {
            _raiseDoubtState.value = UiState.Loading
            val askerName = resolveMyDisplayName()
            val roomName = currentRoom?.name.orEmpty().ifBlank { "Study Room" }
            val res = doubtRepository.raiseDoubt(
                roomId = roomId,
                roomName = roomName,
                askedById = user.uid,
                askedByName = askerName,
                question = question,
                videoTimestampSeconds = videoTimestampSeconds
            )
            res.onSuccess { savedDoubt ->
                _raiseDoubtState.value = UiState.Success(savedDoubt)
                // Generate AI explanation in the background and save aiAnswer on doubts/{doubtId}
                viewModelScope.launch {
                    val videoUrl = currentRoom?.videoUrl.orEmpty()
                    val videoId = currentRoom?.videoId.orEmpty().ifBlank {
                        videoUrl.extractYouTubeVideoId().orEmpty()
                    }
                    val videoTitle = currentRoom?.videoTitle.orEmpty().ifBlank { roomName }
                    val aiRes = aiRepository.generateDoubtExplanation(
                        question = question,
                        roomName = roomName,
                        videoTitle = videoTitle,
                        videoUrl = videoUrl,
                        videoId = videoId,
                        timestampSeconds = videoTimestampSeconds
                    )
                    aiRes.onSuccess { explanation ->
                        doubtRepository.updateAiAnswer(savedDoubt.id, explanation)
                    }
                }
            }.onFailure { err ->
                _raiseDoubtState.value = UiState.Error(err.message ?: "Could not save doubt.")
            }
        }
    }

    fun addNote(title: String, content: String, videoTimestampSeconds: Int) {
        val roomId = currentRoomId
        val uid = getCurrentUid()
        val currentRoom = (roomState.value as? UiState.Success)?.data
        if (uid.isBlank()) {
            _addNoteState.value = UiState.Error("You must be signed in to add a note.")
            return
        }
        val lectureTitle = currentRoom?.videoTitle?.takeIf { it.isNotBlank() }
            ?: currentRoom?.name.orEmpty().ifBlank { "Study Session" }
        viewModelScope.launch {
            _addNoteState.value = UiState.Loading
            val res = noteRepository.saveNote(
                existingNoteId = null,
                ownerId = uid,
                roomId = roomId,
                lectureTitle = lectureTitle,
                title = title,
                content = content,
                videoTimestampSeconds = videoTimestampSeconds
            )
            _addNoteState.value = res.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Could not save note.") }
            )
        }
    }

    fun resetActionState() {
        _actionState.value = UiState.Idle
    }

    fun resetSendChatState() {
        _sendChatState.value = UiState.Idle
    }

    fun resetRaiseDoubtState() {
        _raiseDoubtState.value = UiState.Idle
    }

    fun resetAddNoteState() {
        _addNoteState.value = UiState.Idle
    }

    override fun onCleared() {
        agoraVoiceManager.leaveChannel()
        agoraVoiceManager.destroy()
        super.onCleared()
    }
}
