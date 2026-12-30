package com.zaid.studysync.data.repository

import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.zaid.studysync.data.model.Note
import com.zaid.studysync.utils.Constants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class NoteRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    private val notes = db.collection(Constants.COLLECTION_NOTES)

    fun observeMyNotes(ownerId: String): Flow<Result<List<Note>>> = callbackFlow {
        val registration = notes
            .whereEqualTo("ownerId", ownerId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(error))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(Note::class.java)?.let {
                            if (it.id.isBlank()) it.copy(id = doc.id) else it
                        }
                    }
                    ?.sortedByDescending { it.createdAt }
                    .orEmpty()
                trySend(Result.success(list))
            }
        awaitClose { registration.remove() }
    }

    suspend fun saveNote(
        existingNoteId: String?,
        ownerId: String,
        roomId: String,
        lectureTitle: String,
        title: String,
        content: String,
        videoTimestampSeconds: Int
    ): Result<Note> {
        return try {
            val now = System.currentTimeMillis()
            if (existingNoteId.isNullOrBlank()) {
                val docRef = notes.document()
                val data = hashMapOf<String, Any>(
                    "id" to docRef.id,
                    "ownerId" to ownerId,
                    "roomId" to roomId,
                    "lectureTitle" to lectureTitle,
                    "title" to title.trim(),
                    "content" to content.trim(),
                    "videoTimestampSeconds" to videoTimestampSeconds.coerceAtLeast(0),
                    "createdAt" to now,
                    "updatedAt" to now
                )
                docRef.set(data).await()
                Result.success(
                    Note(
                        id = docRef.id,
                        ownerId = ownerId,
                        roomId = roomId,
                        lectureTitle = lectureTitle,
                        title = title.trim(),
                        content = content.trim(),
                        videoTimestampSeconds = videoTimestampSeconds.coerceAtLeast(0),
                        createdAt = now,
                        updatedAt = now
                    )
                )
            } else {
                notes.document(existingNoteId).update(
                    mapOf(
                        "title" to title.trim(),
                        "content" to content.trim(),
                        "videoTimestampSeconds" to videoTimestampSeconds.coerceAtLeast(0),
                        "updatedAt" to now
                    )
                ).await()
                Result.success(
                    Note(
                        id = existingNoteId,
                        ownerId = ownerId,
                        roomId = roomId,
                        lectureTitle = lectureTitle,
                        title = title.trim(),
                        content = content.trim(),
                        videoTimestampSeconds = videoTimestampSeconds.coerceAtLeast(0),
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteNote(noteId: String): Result<Unit> {
        return try {
            notes.document(noteId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMyNotesCount(uid: String): Result<Long> {
        return try {
            val count = notes.whereEqualTo("ownerId", uid)
                .count()
                .get(AggregateSource.SERVER)
                .await()
                .count
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
