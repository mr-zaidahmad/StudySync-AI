package com.zaid.studysync.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zaid.studysync.data.model.User
import com.zaid.studysync.data.repository.AuthRepository
import com.zaid.studysync.data.repository.DoubtRepository
import com.zaid.studysync.data.repository.NoteRepository
import com.zaid.studysync.data.repository.RoomRepository
import com.zaid.studysync.data.repository.UserRepository
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class ProfileStats(
    val roomsCount: Long = 0L,
    val notesCount: Long = 0L,
    val doubtsCount: Long = 0L
)

class ProfileViewModel : ViewModel() {

    private val authRepository = AuthRepository()
    private val userRepository = UserRepository()
    private val roomRepository = RoomRepository()
    private val noteRepository = NoteRepository()
    private val doubtRepository = DoubtRepository()

    private val _userState = MutableStateFlow<UiState<User?>>(UiState.Loading)
    val userState: StateFlow<UiState<User?>> = _userState

    private val _statsState = MutableStateFlow<UiState<ProfileStats>>(UiState.Loading)
    val statsState: StateFlow<UiState<ProfileStats>> = _statsState

    private val _updateProfileState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val updateProfileState: StateFlow<UiState<Unit>> = _updateProfileState

    private val _passwordState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val passwordState: StateFlow<UiState<Unit>> = _passwordState

    private var userJob: Job? = null

    fun getCurrentEmail(): String = authRepository.currentUser?.email.orEmpty()

    fun getCurrentUid(): String = authRepository.currentUser?.uid.orEmpty()

    fun startObservingProfile() {
        val uid = getCurrentUid()
        if (uid.isBlank()) {
            _userState.value = UiState.Error("You are not signed in.")
            return
        }
        if (userJob?.isActive != true) {
            _userState.value = UiState.Loading
            userJob = viewModelScope.launch {
                userRepository.observeUser(uid).collect { res ->
                    _userState.value = res.fold(
                        onSuccess = { UiState.Success(it) },
                        onFailure = { UiState.Error(it.message ?: "Failed to load profile.") }
                    )
                }
            }
        }
        refreshCounts()
    }

    fun refreshCounts() {
        val uid = getCurrentUid()
        if (uid.isBlank()) return
        viewModelScope.launch {
            _statsState.value = UiState.Loading
            val roomsDeferred = async { roomRepository.getJoinedRoomsCount(uid) }
            val notesDeferred = async { noteRepository.getMyNotesCount(uid) }
            val doubtsDeferred = async { doubtRepository.getMyDoubtsCount(uid) }

            val roomsCount = roomsDeferred.await().getOrNull() ?: 0L
            val notesCount = notesDeferred.await().getOrNull() ?: 0L
            val doubtsCount = doubtsDeferred.await().getOrNull() ?: 0L

            _statsState.value = UiState.Success(
                ProfileStats(
                    roomsCount = roomsCount,
                    notesCount = notesCount,
                    doubtsCount = doubtsCount
                )
            )
        }
    }

    fun loadUserOnce() {
        val uid = getCurrentUid()
        if (uid.isBlank()) {
            _userState.value = UiState.Error("You are not signed in.")
            return
        }
        viewModelScope.launch {
            _userState.value = UiState.Loading
            val res = userRepository.getUser(uid)
            _userState.value = res.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Could not load your profile.") }
            )
        }
    }

    fun saveProfileChanges(
        fullName: String,
        academicYear: String,
        subjects: List<String>,
        photoBase64: String
    ) {
        val uid = getCurrentUid()
        if (uid.isBlank()) {
            _updateProfileState.value = UiState.Error("You are not signed in.")
            return
        }
        viewModelScope.launch {
            _updateProfileState.value = UiState.Loading
            val res = userRepository.updateProfile(
                uid = uid,
                fullName = fullName.trim(),
                academicYear = academicYear.trim(),
                subjects = subjects,
                photoBase64 = photoBase64
            )
            _updateProfileState.value = res.fold(
                onSuccess = { UiState.Success(Unit) },
                onFailure = { UiState.Error(it.message ?: "Could not update profile.") }
            )
        }
    }

    fun saveNotificationPreferences(
        notificationsEnabled: Boolean,
        emailAlertsEnabled: Boolean
    ) {
        val uid = getCurrentUid()
        if (uid.isBlank()) return
        viewModelScope.launch {
            userRepository.updateNotificationPreferences(
                uid = uid,
                notificationsEnabled = notificationsEnabled,
                emailAlertsEnabled = emailAlertsEnabled
            )
        }
    }

    fun changePassword(currentPassword: String, newPassword: String) {
        viewModelScope.launch {
            _passwordState.value = UiState.Loading
            val res = authRepository.changePassword(currentPassword, newPassword)
            _passwordState.value = res.fold(
                onSuccess = { UiState.Success(Unit) },
                onFailure = { err ->
                    UiState.Error(err.message ?: "Could not update password. Check your current password.")
                }
            )
        }
    }

    fun resetUpdateState() {
        _updateProfileState.value = UiState.Idle
    }

    fun resetPasswordState() {
        _passwordState.value = UiState.Idle
    }
}
