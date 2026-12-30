package com.zaid.studysync.ui.rooms

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zaid.studysync.data.model.StudyRoom
import com.zaid.studysync.data.model.User
import com.zaid.studysync.data.repository.AuthRepository
import com.zaid.studysync.data.repository.RoomRepository
import com.zaid.studysync.data.repository.UserRepository
import com.zaid.studysync.data.repository.YouTubePreview
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.extractYouTubeVideoId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class RoomsViewModel : ViewModel() {

    private val authRepository = AuthRepository()
    private val roomRepository = RoomRepository()
    private val userRepository = UserRepository()

    private val _activeRoomsState = MutableStateFlow<UiState<List<StudyRoom>>>(UiState.Loading)
    val activeRoomsState: StateFlow<UiState<List<StudyRoom>>> = _activeRoomsState

    private val _pastRoomsState = MutableStateFlow<UiState<List<StudyRoom>>>(UiState.Loading)
    val pastRoomsState: StateFlow<UiState<List<StudyRoom>>> = _pastRoomsState

    private val _previewState = MutableStateFlow<UiState<YouTubePreview>>(UiState.Idle)
    val previewState: StateFlow<UiState<YouTubePreview>> = _previewState

    private val _friendSearchState = MutableStateFlow<UiState<List<User>>>(UiState.Idle)
    val friendSearchState: StateFlow<UiState<List<User>>> = _friendSearchState

    private val _createRoomState = MutableStateFlow<UiState<StudyRoom>>(UiState.Idle)
    val createRoomState: StateFlow<UiState<StudyRoom>> = _createRoomState

    private val _joinRoomState = MutableStateFlow<UiState<StudyRoom>>(UiState.Idle)
    val joinRoomState: StateFlow<UiState<StudyRoom>> = _joinRoomState

    private var activeJob: Job? = null
    private var pastJob: Job? = null
    private var searchJob: Job? = null

    fun startObservingRooms() {
        val uid = authRepository.currentUser?.uid
        if (uid.isNullOrBlank()) {
            _activeRoomsState.value = UiState.Error("You are not signed in.")
            _pastRoomsState.value = UiState.Error("You are not signed in.")
            return
        }
        if (activeJob?.isActive != true) {
            _activeRoomsState.value = UiState.Loading
            activeJob = viewModelScope.launch {
                roomRepository.observeActiveRoomsForUser(uid).collect { res ->
                    _activeRoomsState.value = res.fold(
                        onSuccess = { UiState.Success(it) },
                        onFailure = { UiState.Error(it.message ?: "Failed to load active rooms.") }
                    )
                }
            }
        }
        if (pastJob?.isActive != true) {
            _pastRoomsState.value = UiState.Loading
            pastJob = viewModelScope.launch {
                roomRepository.observePastRoomsForUser(uid).collect { res ->
                    _pastRoomsState.value = res.fold(
                        onSuccess = { UiState.Success(it) },
                        onFailure = { UiState.Error(it.message ?: "Failed to load past sessions.") }
                    )
                }
            }
        }
    }

    fun retryRooms() {
        activeJob?.cancel()
        pastJob?.cancel()
        startObservingRooms()
    }

    fun fetchYouTubePreview(context: Context, rawUrl: String) {
        val videoId = rawUrl.extractYouTubeVideoId()
        if (videoId == null) {
            _previewState.value = UiState.Error("Enter a valid YouTube video URL.")
            return
        }
        viewModelScope.launch {
            _previewState.value = UiState.Loading
            val res = roomRepository.fetchYouTubeMetadata(context.applicationContext, videoId)
            _previewState.value = res.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Could not load video preview.") }
            )
        }
    }

    fun clearPreview() {
        _previewState.value = UiState.Idle
    }

    fun searchFriends(query: String) {
        val uid = authRepository.currentUser?.uid ?: return
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _friendSearchState.value = UiState.Idle
            return
        }
        searchJob = viewModelScope.launch {
            _friendSearchState.value = UiState.Loading
            val res = userRepository.searchUsersByName(query, uid)
            _friendSearchState.value = res.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Could not search users.") }
            )
        }
    }

    fun createStudyRoom(
        context: Context,
        roomName: String,
        rawVideoUrl: String,
        cachedPreview: YouTubePreview?,
        invitedUsers: List<User>
    ) {
        val user = authRepository.currentUser
        if (user == null) {
            _createRoomState.value = UiState.Error("You must be signed in to create a room.")
            return
        }
        val cleanName = roomName.trim()
        val cleanUrl = rawVideoUrl.trim()
        val videoId = cleanUrl.extractYouTubeVideoId()
        if (cleanName.length < 3) {
            _createRoomState.value = UiState.Error("Room name must be at least 3 characters.")
            return
        }
        if (videoId == null) {
            _createRoomState.value = UiState.Error("Please enter a valid YouTube video link.")
            return
        }

        viewModelScope.launch {
            _createRoomState.value = UiState.Loading
            val normalizedUrl = if (cleanUrl.startsWith("http://", true) ||
                cleanUrl.startsWith("https://", true)
            ) {
                cleanUrl
            } else {
                "https://www.youtube.com/watch?v=$videoId"
            }

            val preview = if (cachedPreview != null && cachedPreview.videoId == videoId) {
                cachedPreview
            } else {
                val metaRes = roomRepository.fetchYouTubeMetadata(context.applicationContext, videoId)
                metaRes.getOrElse {
                    YouTubePreview(
                        videoId = videoId,
                        title = "YouTube Video",
                        thumbnailUrl = "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
                    )
                }
            }

            val res = roomRepository.createRoom(
                roomName = cleanName,
                videoUrl = normalizedUrl,
                videoId = preview.videoId,
                videoTitle = preview.title,
                videoThumbnail = preview.thumbnailUrl,
                hostUid = user.uid,
                fallbackHostName = user.displayName ?: user.email?.substringBefore("@").orEmpty(),
                invitedUsers = invitedUsers
            )
            _createRoomState.value = res.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { err ->
                    UiState.Error(err.message ?: "Could not create room. Please try again.")
                }
            )
        }
    }

    fun joinRoomByCode(code: String) {
        val user = authRepository.currentUser
        if (user == null) {
            _joinRoomState.value = UiState.Error("You must be signed in to join a room.")
            return
        }
        viewModelScope.launch {
            _joinRoomState.value = UiState.Loading
            val res = roomRepository.joinRoomByCode(
                code = code.trim(),
                myUid = user.uid,
                fallbackName = user.displayName ?: user.email?.substringBefore("@").orEmpty()
            )
            _joinRoomState.value = res.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { err ->
                    UiState.Error(err.message ?: "Could not join room. Please check your connection.")
                }
            )
        }
    }

    fun resetCreateRoomState() {
        _createRoomState.value = UiState.Idle
    }

    fun resetJoinRoomState() {
        _joinRoomState.value = UiState.Idle
    }
}
