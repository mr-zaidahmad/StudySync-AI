package com.zaid.studysync.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zaid.studysync.data.model.StudyRoom
import com.zaid.studysync.data.model.User
import com.zaid.studysync.data.repository.AuthRepository
import com.zaid.studysync.data.repository.RoomRepository
import com.zaid.studysync.data.repository.UserRepository
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class HomeViewModel : ViewModel() {

    private val authRepository = AuthRepository()
    private val userRepository = UserRepository()
    private val roomRepository = RoomRepository()

    private val _userState = MutableStateFlow<UiState<User?>>(UiState.Idle)
    val userState: StateFlow<UiState<User?>> = _userState

    private val _activeRoomsState = MutableStateFlow<UiState<List<StudyRoom>>>(UiState.Loading)
    val activeRoomsState: StateFlow<UiState<List<StudyRoom>>> = _activeRoomsState

    private var userJob: Job? = null
    private var roomsJob: Job? = null

    fun startObserving() {
        val uid = authRepository.currentUser?.uid
        if (uid.isNullOrBlank()) {
            _activeRoomsState.value = UiState.Error("You are not signed in.")
            return
        }

        if (userJob == null || userJob?.isActive != true) {
            userJob = viewModelScope.launch {
                userRepository.observeUser(uid).collect { result ->
                    result.onSuccess { user ->
                        _userState.value = UiState.Success(user)
                    }.onFailure { err ->
                        _userState.value = UiState.Error(err.message ?: "Failed to load profile.")
                    }
                }
            }
        }

        loadActiveRooms(uid)
    }

    fun retry() {
        val uid = authRepository.currentUser?.uid ?: return
        roomsJob?.cancel()
        loadActiveRooms(uid)
    }

    private fun loadActiveRooms(uid: String) {
        if (roomsJob?.isActive == true) return
        _activeRoomsState.value = UiState.Loading
        roomsJob = viewModelScope.launch {
            roomRepository.observeActiveRoomsForUser(uid).collect { result ->
                result.onSuccess { rooms ->
                    _activeRoomsState.value = UiState.Success(rooms)
                }.onFailure { err ->
                    _activeRoomsState.value = UiState.Error(
                        err.message ?: "Could not load your active study rooms."
                    )
                }
            }
        }
    }
}
