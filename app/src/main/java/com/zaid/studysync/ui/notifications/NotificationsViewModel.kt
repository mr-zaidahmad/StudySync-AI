package com.zaid.studysync.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zaid.studysync.data.model.AppNotification
import com.zaid.studysync.data.model.StudyRoom
import com.zaid.studysync.data.repository.AuthRepository
import com.zaid.studysync.data.repository.NotificationRepository
import com.zaid.studysync.data.repository.RoomRepository
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class NotificationsViewModel : ViewModel() {

    private val authRepository = AuthRepository()
    private val notificationRepository = NotificationRepository()
    private val roomRepository = RoomRepository()

    private val _notificationsState = MutableStateFlow<UiState<List<AppNotification>>>(UiState.Loading)
    val notificationsState: StateFlow<UiState<List<AppNotification>>> = _notificationsState

    private val _joinInviteState = MutableStateFlow<UiState<StudyRoom>>(UiState.Idle)
    val joinInviteState: StateFlow<UiState<StudyRoom>> = _joinInviteState

    private var observeJob: Job? = null

    fun startObserving() {
        val uid = authRepository.currentUser?.uid
        if (uid.isNullOrBlank()) {
            _notificationsState.value = UiState.Error("You are not signed in.")
            return
        }
        if (observeJob?.isActive == true) return

        _notificationsState.value = UiState.Loading
        observeJob = viewModelScope.launch {
            notificationRepository.observeNotifications(uid).collect { res ->
                _notificationsState.value = res.fold(
                    onSuccess = { UiState.Success(it) },
                    onFailure = { UiState.Error(it.message ?: "Could not load notifications.") }
                )
            }
        }
    }

    fun retry() {
        observeJob?.cancel()
        startObserving()
    }

    fun markAsRead(notificationId: String) {
        if (notificationId.isBlank()) return
        viewModelScope.launch {
            notificationRepository.markAsRead(notificationId)
        }
    }

    fun markAllAsRead(unreadIds: List<String>) {
        if (unreadIds.isEmpty()) return
        viewModelScope.launch {
            notificationRepository.markAllAsRead(unreadIds)
        }
    }

    fun joinRoomFromInvite(notificationId: String, roomId: String) {
        val user = authRepository.currentUser
        if (user == null || roomId.isBlank()) {
            _joinInviteState.value = UiState.Error("Invalid room invitation.")
            return
        }
        viewModelScope.launch {
            _joinInviteState.value = UiState.Loading
            if (notificationId.isNotBlank()) {
                notificationRepository.markAsRead(notificationId)
            }
            val res = roomRepository.joinRoomById(
                roomId = roomId,
                myUid = user.uid,
                fallbackName = user.displayName ?: user.email?.substringBefore("@").orEmpty()
            )
            _joinInviteState.value = res.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Could not join invited room.") }
            )
        }
    }

    fun resetJoinInviteState() {
        _joinInviteState.value = UiState.Idle
    }
}
