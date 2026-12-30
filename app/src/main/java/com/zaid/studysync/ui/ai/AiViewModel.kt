package com.zaid.studysync.ui.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zaid.studysync.data.model.LearningResource
import com.zaid.studysync.data.model.StudyRoom
import com.zaid.studysync.data.remote.GeminiTurn
import com.zaid.studysync.data.repository.AiRepository
import com.zaid.studysync.data.repository.AuthRepository
import com.zaid.studysync.data.repository.DoubtRepository
import com.zaid.studysync.data.repository.ResourceRepository
import com.zaid.studysync.data.repository.RoomRepository
import com.zaid.studysync.data.repository.UserRepository
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.extractYouTubeVideoId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class AiViewModel : ViewModel() {

    private val authRepository = AuthRepository()
    private val userRepository = UserRepository()
    private val roomRepository = RoomRepository()
    private val doubtRepository = DoubtRepository()
    private val aiRepository = AiRepository()
    private val resourceRepository = ResourceRepository()

    private val _chatItems = MutableStateFlow<List<AiChatItem>>(emptyList())
    val chatItems: StateFlow<List<AiChatItem>> = _chatItems

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError

    private val _saveTimelineState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val saveTimelineState: StateFlow<UiState<String>> = _saveTimelineState

    private val _resourcesState = MutableStateFlow<UiState<List<LearningResource>>>(UiState.Loading)
    val resourcesState: StateFlow<UiState<List<LearningResource>>> = _resourcesState

    private val _contextRoomTitle = MutableStateFlow("")
    val contextRoomTitle: StateFlow<String> = _contextRoomTitle

    private val geminiHistory = mutableListOf<GeminiTurn>()

    private var activeRoomId: String = ""
    private var activeRoomName: String = ""
    private var activeVideoId: String = ""
    private var activeVideoTitle: String = ""
    private var activeTimestampSeconds: Int = 0
    private var resourcesLoadedOnce: Boolean = false

    fun setLectureContext(
        roomId: String,
        roomName: String,
        videoId: String,
        videoTitle: String,
        videoUrl: String,
        timestampSeconds: Int
    ) {
        val resolvedVideoId = videoId.ifBlank { videoUrl.extractYouTubeVideoId().orEmpty() }
        if (roomId.isNotBlank()) activeRoomId = roomId
        if (roomName.isNotBlank()) activeRoomName = roomName
        if (resolvedVideoId.isNotBlank()) activeVideoId = resolvedVideoId
        if (videoTitle.isNotBlank()) activeVideoTitle = videoTitle
        if (timestampSeconds >= 0) activeTimestampSeconds = timestampSeconds

        val label = activeVideoTitle.ifBlank { activeRoomName }
        _contextRoomTitle.value = label
    }

    fun sendMessage(userText: String) {
        val clean = userText.trim()
        if (clean.isEmpty() || _isSending.value) return

        val timeText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
        val userBubble = AiChatItem.User(
            id = "u_${UUID.randomUUID()}",
            text = clean,
            time = timeText
        )

        val currentList = _chatItems.value.filterNot { it is AiChatItem.Thinking }
        _chatItems.value = currentList + userBubble + AiChatItem.Thinking
        _isSending.value = true

        val userTurn = GeminiTurn(role = "user", text = clean)
        geminiHistory.add(userTurn)

        viewModelScope.launch {
            val res = aiRepository.sendChatMessage(
                history = geminiHistory.toList(),
                roomName = activeRoomName,
                videoTitle = activeVideoTitle,
                videoId = activeVideoId,
                currentTimestampSeconds = activeTimestampSeconds
            )

            res.onSuccess { reply ->
                geminiHistory.add(GeminiTurn(role = "model", text = reply))
                val aiBubble = AiChatItem.Ai(
                    id = "a_${UUID.randomUUID()}",
                    question = clean,
                    text = reply,
                    isSaved = false
                )
                _chatItems.value = _chatItems.value.filterNot { it is AiChatItem.Thinking } + aiBubble
            }.onFailure { err ->
                geminiHistory.removeAt(geminiHistory.lastIndex)
                _chatItems.value = _chatItems.value.filterNot { it is AiChatItem.Thinking }
                _chatError.value = err.message ?: "Could not reach Gemini AI. Please try again."
            }
            _isSending.value = false
        }
    }

    fun clearChat() {
        geminiHistory.clear()
        _chatItems.value = emptyList()
    }

    fun saveToDoubtTimeline(aiItem: AiChatItem.Ai) {
        if (aiItem.isSaved) return
        val user = authRepository.currentUser
        if (user == null) {
            _saveTimelineState.value = UiState.Error("You must be signed in to save to a Doubt Timeline.")
            return
        }

        viewModelScope.launch {
            _saveTimelineState.value = UiState.Loading

            val targetRoom: Pair<String, String>? = resolveTargetRoom(user.uid)
            if (targetRoom == null) {
                _saveTimelineState.value = UiState.Error(
                    "Join or create a room first to save to a Doubt Timeline"
                )
                return@launch
            }

            val profile = userRepository.getUser(user.uid).getOrNull()
            val askerName = profile?.fullName?.takeIf { it.isNotBlank() }
                ?: user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Student"

            val res = doubtRepository.raiseDoubt(
                roomId = targetRoom.first,
                roomName = targetRoom.second,
                askedById = user.uid,
                askedByName = askerName,
                question = aiItem.question,
                videoTimestampSeconds = activeTimestampSeconds.coerceAtLeast(0),
                aiAnswer = aiItem.text
            )

            res.onSuccess {
                _chatItems.value = _chatItems.value.map { item ->
                    if (item is AiChatItem.Ai && item.id == aiItem.id) {
                        item.copy(isSaved = true)
                    } else {
                        item
                    }
                }
                _saveTimelineState.value = UiState.Success("Saved to Doubt Timeline")
            }.onFailure { err ->
                _saveTimelineState.value = UiState.Error(
                    err.message ?: "Could not save to Doubt Timeline."
                )
            }
        }
    }

    private suspend fun resolveTargetRoom(uid: String): Pair<String, String>? {
        if (activeRoomId.isNotBlank()) {
            return activeRoomId to activeRoomName.ifBlank { activeVideoTitle.ifBlank { "Study Room" } }
        }
        val activeRooms = roomRepository.observeActiveRoomsForUser(uid).first().getOrNull().orEmpty()
        val chosen: StudyRoom? = activeRooms.firstOrNull()
            ?: roomRepository.observePastRoomsForUser(uid).first().getOrNull()?.firstOrNull()
        return chosen?.let { it.id to it.name.ifBlank { "Study Room" } }
    }

    fun loadResources(forceRefresh: Boolean = false) {
        if (resourcesLoadedOnce && !forceRefresh && _resourcesState.value is UiState.Success) {
            return
        }
        val uid = authRepository.currentUser?.uid
        if (uid.isNullOrBlank()) {
            _resourcesState.value = UiState.Error("You must be signed in to view recommended resources.")
            return
        }

        viewModelScope.launch {
            _resourcesState.value = UiState.Loading
            val res = resourceRepository.getRecommendedResources(
                uid = uid,
                preferredTopic = activeVideoTitle.ifBlank { activeRoomName }
            )
            res.onSuccess { list ->
                resourcesLoadedOnce = true
                _resourcesState.value = UiState.Success(list)
            }.onFailure { err ->
                _resourcesState.value = UiState.Error(
                    err.message ?: "Could not load recommended resources."
                )
            }
        }
    }

    fun clearChatError() {
        _chatError.value = null
    }

    fun resetSaveTimelineState() {
        _saveTimelineState.value = UiState.Idle
    }
}
