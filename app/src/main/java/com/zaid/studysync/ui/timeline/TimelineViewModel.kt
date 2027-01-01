package com.zaid.studysync.ui.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zaid.studysync.data.model.Doubt
import com.zaid.studysync.data.model.StudyRoom
import com.zaid.studysync.data.repository.AiRepository
import com.zaid.studysync.data.repository.AuthRepository
import com.zaid.studysync.data.repository.DoubtRepository
import com.zaid.studysync.data.repository.RoomRepository
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.extractYouTubeVideoId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class TimelineViewModel : ViewModel() {

    private val authRepository = AuthRepository()
    private val roomRepository = RoomRepository()
    private val doubtRepository = DoubtRepository()
    private val aiRepository = AiRepository()

    private val _doubtsState = MutableStateFlow<UiState<List<Doubt>>>(UiState.Loading)
    val doubtsState: StateFlow<UiState<List<Doubt>>> = _doubtsState

    private val _latestRoomState = MutableStateFlow<StudyRoom?>(null)
    val latestRoomState: StateFlow<StudyRoom?> = _latestRoomState

    private val _selectedDoubtState = MutableStateFlow<UiState<Doubt?>>(UiState.Loading)
    val selectedDoubtState: StateFlow<UiState<Doubt?>> = _selectedDoubtState

    private val _aiGenState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val aiGenState: StateFlow<UiState<Unit>> = _aiGenState

    private val _deleteDoubtState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val deleteDoubtState: StateFlow<UiState<Unit>> = _deleteDoubtState

    fun getCurrentUid(): String = authRepository.currentUser?.uid.orEmpty()

    private var roomsJob: Job? = null
    private var doubtsJob: Job? = null
    private var detailJob: Job? = null
    private var aiGenJob: Job? = null
    private var lastObservedRoomIds: List<String>? = null
    private val autoTriggeredDoubtIds = mutableSetOf<String>()

    fun startObserving() {
        val uid = authRepository.currentUser?.uid
        if (uid.isNullOrBlank()) {
            _doubtsState.value = UiState.Error("You are not signed in.")
            return
        }
        if (roomsJob?.isActive == true) return

        _doubtsState.value = UiState.Loading
        roomsJob = viewModelScope.launch {
            combine(
                roomRepository.observeActiveRoomsForUser(uid),
                roomRepository.observePastRoomsForUser(uid)
            ) { activeRes, pastRes ->
                val allRooms = mutableListOf<StudyRoom>()
                activeRes.getOrNull()?.let { allRooms.addAll(it) }
                pastRes.getOrNull()?.let { allRooms.addAll(it) }
                val firstError = activeRes.exceptionOrNull() ?: pastRes.exceptionOrNull()
                if (allRooms.isEmpty() && firstError != null) {
                    Result.failure(firstError)
                } else {
                    Result.success(allRooms.distinctBy { it.id }.sortedByDescending { it.createdAt })
                }
            }.collect { roomsResult ->
                roomsResult.onSuccess { rooms ->
                    _latestRoomState.value = rooms.firstOrNull()
                    val roomIds = rooms.map { it.id }
                    if (roomIds != lastObservedRoomIds) {
                        lastObservedRoomIds = roomIds
                        observeDoubtsForIds(roomIds)
                    }
                }.onFailure { err ->
                    _doubtsState.value = UiState.Error(err.message ?: "Failed to load doubt timeline.")
                }
            }
        }
    }

    fun retry() {
        roomsJob?.cancel()
        doubtsJob?.cancel()
        lastObservedRoomIds = null
        startObserving()
    }

    private fun observeDoubtsForIds(roomIds: List<String>) {
        doubtsJob?.cancel()
        if (roomIds.isEmpty()) {
            _doubtsState.value = UiState.Success(emptyList())
            return
        }
        _doubtsState.value = UiState.Loading
        doubtsJob = viewModelScope.launch {
            doubtRepository.observeDoubtsForRooms(roomIds).collect { res ->
                _doubtsState.value = res.fold(
                    onSuccess = { UiState.Success(it) },
                    onFailure = { UiState.Error(it.message ?: "Failed to load doubts.") }
                )
            }
        }
    }

    fun observeDoubtDetail(doubtId: String, fallbackDoubt: Doubt?) {
        if (doubtId.isBlank()) {
            _selectedDoubtState.value = UiState.Success(fallbackDoubt)
            if (fallbackDoubt != null && fallbackDoubt.aiAnswer.isBlank()) {
                generateExplanationInternal(fallbackDoubt, persistToFirestore = false)
            }
            return
        }

        if (detailJob?.isActive == true) return
        _selectedDoubtState.value = if (fallbackDoubt != null) {
            UiState.Success(fallbackDoubt)
        } else {
            UiState.Loading
        }

        detailJob = viewModelScope.launch {
            doubtRepository.observeDoubt(doubtId).collect { res ->
                res.onSuccess { remoteDoubt ->
                    val resolved = remoteDoubt ?: fallbackDoubt
                    _selectedDoubtState.value = UiState.Success(resolved)
                    if (resolved != null && resolved.aiAnswer.isBlank() && autoTriggeredDoubtIds.add(resolved.id)) {
                        generateExplanationInternal(resolved, persistToFirestore = true)
                    }
                }.onFailure { err ->
                    if (fallbackDoubt != null) {
                        _selectedDoubtState.value = UiState.Success(fallbackDoubt)
                    } else {
                        _selectedDoubtState.value = UiState.Error(err.message ?: "Could not load doubt details.")
                    }
                }
            }
        }
    }

    fun retryGenerateExplanation(doubt: Doubt) {
        if (_aiGenState.value is UiState.Loading) return
        generateExplanationInternal(doubt, persistToFirestore = doubt.id.isNotBlank())
    }

    fun deleteDoubt(doubtId: String) {
        if (doubtId.isBlank()) {
            _deleteDoubtState.value = UiState.Error("Invalid doubt reference.")
            return
        }
        viewModelScope.launch {
            _deleteDoubtState.value = UiState.Loading
            val res = doubtRepository.deleteDoubt(doubtId)
            _deleteDoubtState.value = res.fold(
                onSuccess = { UiState.Success(Unit) },
                onFailure = { UiState.Error(it.message ?: "Could not delete doubt.") }
            )
        }
    }

    fun resetDeleteDoubtState() {
        _deleteDoubtState.value = UiState.Idle
    }

    private fun generateExplanationInternal(doubt: Doubt, persistToFirestore: Boolean) {
        if (aiGenJob?.isActive == true) return
        aiGenJob = viewModelScope.launch {
            _aiGenState.value = UiState.Loading
            val room = if (doubt.roomId.isNotBlank()) {
                roomRepository.observeRoom(doubt.roomId).first().getOrNull()
            } else {
                null
            }
            val videoUrl = room?.videoUrl.orEmpty()
            val videoId = room?.videoId.orEmpty().ifBlank { videoUrl.extractYouTubeVideoId().orEmpty() }
            val videoTitle = room?.videoTitle.orEmpty().ifBlank { doubt.roomName }

            val aiRes = aiRepository.generateDoubtExplanation(
                question = doubt.question,
                roomName = doubt.roomName,
                videoTitle = videoTitle,
                videoUrl = videoUrl,
                videoId = videoId,
                timestampSeconds = doubt.videoTimestampSeconds
            )

            aiRes.onSuccess { answer ->
                val updatedDoubt = doubt.copy(aiAnswer = answer)
                _selectedDoubtState.value = UiState.Success(updatedDoubt)

                val myUid = authRepository.currentUser?.uid.orEmpty()
                if (persistToFirestore && doubt.id.isNotBlank() && doubt.askedById == myUid) {
                    doubtRepository.updateAiAnswer(doubt.id, answer)
                }
                _aiGenState.value = UiState.Success(Unit)
            }.onFailure { err ->
                _aiGenState.value = UiState.Error(
                    err.message ?: "Could not generate AI explanation. Please try again."
                )
            }
        }
    }
}
