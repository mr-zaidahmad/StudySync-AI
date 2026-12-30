package com.zaid.studysync.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zaid.studysync.data.model.Note
import com.zaid.studysync.data.repository.AuthRepository
import com.zaid.studysync.data.repository.NoteRepository
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class NotesViewModel : ViewModel() {

    private val authRepository = AuthRepository()
    private val noteRepository = NoteRepository()

    private val _notesState = MutableStateFlow<UiState<List<Note>>>(UiState.Loading)
    val notesState: StateFlow<UiState<List<Note>>> = _notesState

    private val _saveNoteState = MutableStateFlow<UiState<Note>>(UiState.Idle)
    val saveNoteState: StateFlow<UiState<Note>> = _saveNoteState

    private val _deleteNoteState = MutableStateFlow<UiState<Unit>>(UiState.Idle)
    val deleteNoteState: StateFlow<UiState<Unit>> = _deleteNoteState

    private var notesJob: Job? = null

    fun startObserving() {
        val uid = authRepository.currentUser?.uid
        if (uid.isNullOrBlank()) {
            _notesState.value = UiState.Error("You are not signed in.")
            return
        }
        if (notesJob?.isActive == true) return
        _notesState.value = UiState.Loading
        notesJob = viewModelScope.launch {
            noteRepository.observeMyNotes(uid).collect { res ->
                _notesState.value = res.fold(
                    onSuccess = { UiState.Success(it) },
                    onFailure = { UiState.Error(it.message ?: "Could not load your notes.") }
                )
            }
        }
    }

    fun retry() {
        notesJob?.cancel()
        startObserving()
    }

    fun saveNote(
        existingNoteId: String?,
        roomId: String,
        lectureTitle: String,
        title: String,
        content: String,
        videoTimestampSeconds: Int
    ) {
        val uid = authRepository.currentUser?.uid
        if (uid.isNullOrBlank()) {
            _saveNoteState.value = UiState.Error("You must be signed in to save a note.")
            return
        }
        viewModelScope.launch {
            _saveNoteState.value = UiState.Loading
            val res = noteRepository.saveNote(
                existingNoteId = existingNoteId,
                ownerId = uid,
                roomId = roomId,
                lectureTitle = lectureTitle,
                title = title,
                content = content,
                videoTimestampSeconds = videoTimestampSeconds
            )
            _saveNoteState.value = res.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.message ?: "Could not save note.") }
            )
        }
    }

    fun deleteNote(noteId: String) {
        if (noteId.isBlank()) {
            _deleteNoteState.value = UiState.Error("Invalid note reference.")
            return
        }
        viewModelScope.launch {
            _deleteNoteState.value = UiState.Loading
            val res = noteRepository.deleteNote(noteId)
            _deleteNoteState.value = res.fold(
                onSuccess = { UiState.Success(Unit) },
                onFailure = { UiState.Error(it.message ?: "Could not delete note.") }
            )
        }
    }

    fun resetMutationStates() {
        _saveNoteState.value = UiState.Idle
        _deleteNoteState.value = UiState.Idle
    }
}
