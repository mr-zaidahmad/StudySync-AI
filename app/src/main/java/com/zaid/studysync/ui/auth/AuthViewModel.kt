package com.zaid.studysync.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zaid.studysync.data.model.User
import com.zaid.studysync.data.repository.AuthRepository
import com.zaid.studysync.data.repository.UserRepository
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AuthViewModel : ViewModel() {

    private val authRepository = AuthRepository()
    private val userRepository = UserRepository()

    // Login: Success(true) = profile already set up, Success(false) = go to Profile Setup
    private val _loginState = MutableStateFlow<UiState<Boolean>>(UiState.Idle)
    val loginState: StateFlow<UiState<Boolean>> = _loginState

    private val _signUpState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val signUpState: StateFlow<UiState<Unit>> = _signUpState

    private val _resetState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val resetState: StateFlow<UiState<Unit>> = _resetState

    private val _profileState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val profileState: StateFlow<UiState<Unit>> = _profileState

    var currentUserProfile: User? = null
        private set

    fun isLoggedIn(): Boolean = authRepository.isLoggedIn()

    fun getCurrentUserId(): String? = authRepository.currentUser?.uid

    fun getCurrentDisplayName(): String? = authRepository.currentUser?.displayName

    fun getCurrentUserEmail(): String? = authRepository.currentUser?.email

    fun logIn(email: String, password: String) {
        viewModelScope.launch {
            _loginState.value = UiState.Loading
            val result = authRepository.logIn(email.trim(), password)
            if (result.isSuccess) {
                val firebaseUser = result.getOrNull()
                val uid = firebaseUser?.uid.orEmpty()
                val profile = userRepository.getUser(uid).getOrNull()
                val profileCompleted = profile?.profileCompleted ?: false
                currentUserProfile = profile ?: User(
                    uid = uid,
                    fullName = firebaseUser?.displayName.orEmpty(),
                    email = firebaseUser?.email ?: email.trim(),
                    profileCompleted = profileCompleted
                )
                _loginState.value = UiState.Success(profileCompleted)
            } else {
                _loginState.value = UiState.Error(
                    result.exceptionOrNull()?.message ?: "Something went wrong"
                )
            }
        }
    }

    fun signUp(fullName: String, email: String, password: String) {
        viewModelScope.launch {
            _signUpState.value = UiState.Loading
            val result = authRepository.signUp(fullName.trim(), email.trim(), password)
            if (result.isSuccess) {
                val firebaseUser = result.getOrNull()
                val user = User(
                    uid = firebaseUser?.uid.orEmpty(),
                    fullName = fullName.trim(),
                    email = email.trim(),
                    profileCompleted = false
                )
                currentUserProfile = user
                if (firebaseUser != null) {
                    // If this fails, the profile is saved later in Profile Setup anyway
                    userRepository.createUser(user)
                }
                _signUpState.value = UiState.Success(Unit)
            } else {
                _signUpState.value = UiState.Error(
                    result.exceptionOrNull()?.message ?: "Something went wrong"
                )
            }
        }
    }

    fun sendPasswordReset(email: String) {
        viewModelScope.launch {
            _resetState.value = UiState.Loading
            val result = authRepository.sendPasswordReset(email.trim())
            _resetState.value = if (result.isSuccess) {
                UiState.Success(Unit)
            } else {
                UiState.Error(result.exceptionOrNull()?.message ?: "Something went wrong")
            }
        }
    }

    fun saveProfile(
        fullName: String,
        academicYear: String,
        subjects: List<String> = emptyList(),
        photoBase64: String? = null
    ) {
        viewModelScope.launch {
            val currentUser = authRepository.currentUser
            if (currentUser == null) {
                _profileState.value = UiState.Error("You are not signed in")
                return@launch
            }
            _profileState.value = UiState.Loading
            val trimmedName = fullName.trim()
            val email = currentUser.email.orEmpty()
            val result = userRepository.saveProfile(
                uid = currentUser.uid,
                fullName = trimmedName,
                academicYear = academicYear,
                subjects = subjects,
                email = email,
                photoBase64 = photoBase64
            )
            if (result.isSuccess) {
                currentUserProfile = User(
                    uid = currentUser.uid,
                    fullName = trimmedName,
                    email = email,
                    photoBase64 = photoBase64.orEmpty(),
                    academicYear = academicYear,
                    subjects = subjects,
                    profileCompleted = true
                )
                _profileState.value = UiState.Success(Unit)
            } else {
                _profileState.value = UiState.Error(
                    result.exceptionOrNull()?.message
                        ?: "Could not save your profile. Please try again"
                )
            }
        }
    }

    fun resetStates() {
        _loginState.value = UiState.Idle
        _signUpState.value = UiState.Idle
        _resetState.value = UiState.Idle
        _profileState.value = UiState.Idle
    }
}
