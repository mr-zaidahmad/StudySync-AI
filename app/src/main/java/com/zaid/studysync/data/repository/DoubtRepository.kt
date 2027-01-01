package com.zaid.studysync.data.repository

import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FirebaseFirestore
import com.zaid.studysync.data.model.Doubt
import com.zaid.studysync.utils.Constants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class DoubtRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    private val doubts = db.collection(Constants.COLLECTION_DOUBTS)

    fun observeDoubtsForRooms(roomIds: List<String>): Flow<Result<List<Doubt>>> = callbackFlow {
        val cleanIds = roomIds.distinct().take(30)
        if (cleanIds.isEmpty()) {
            trySend(Result.success(emptyList()))
            close()
            return@callbackFlow
        }

        val registration = doubts
            .whereIn("roomId", cleanIds)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(error))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(Doubt::class.java)?.let {
                            if (it.id.isBlank()) it.copy(id = doc.id) else it
                        }
                    }
                    ?.sortedWith(compareBy<Doubt> { it.videoTimestampSeconds }.thenBy { it.createdAt })
                    .orEmpty()
                trySend(Result.success(list))
            }
        awaitClose { registration.remove() }
    }

    fun observeDoubt(doubtId: String): Flow<Result<Doubt?>> = callbackFlow {
        if (doubtId.isBlank()) {
            trySend(Result.success(null))
            close()
            return@callbackFlow
        }
        val registration = doubts.document(doubtId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(Result.failure(error))
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val doubt = snapshot.toObject(Doubt::class.java)?.let {
                    if (it.id.isBlank()) it.copy(id = snapshot.id) else it
                }
                trySend(Result.success(doubt))
            } else {
                trySend(Result.success(null))
            }
        }
        awaitClose { registration.remove() }
    }

    suspend fun getDoubtById(doubtId: String): Result<Doubt?> {
        return try {
            val doc = doubts.document(doubtId).get().await()
            val doubt = doc.toObject(Doubt::class.java)?.let {
                if (it.id.isBlank()) it.copy(id = doc.id) else it
            }
            Result.success(doubt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun raiseDoubt(
        roomId: String,
        roomName: String,
        askedById: String,
        askedByName: String,
        question: String,
        videoTimestampSeconds: Int,
        aiAnswer: String = ""
    ): Result<Doubt> {
        return try {
            val docRef = doubts.document()
            val now = System.currentTimeMillis()
            val cleanQuestion = question.trim()
            val safeAnswer = aiAnswer.trim().take(9500)
            val data = hashMapOf<String, Any>(
                "id" to docRef.id,
                "roomId" to roomId,
                "roomName" to roomName.take(100),
                "askedById" to askedById,
                "askedByName" to askedByName.take(100),
                "question" to cleanQuestion,
                "aiAnswer" to safeAnswer,
                "videoTimestampSeconds" to videoTimestampSeconds.coerceAtLeast(0),
                "createdAt" to now
            )
            docRef.set(data).await()
            Result.success(
                Doubt(
                    id = docRef.id,
                    roomId = roomId,
                    roomName = roomName,
                    askedById = askedById,
                    askedByName = askedByName,
                    question = cleanQuestion,
                    aiAnswer = safeAnswer,
                    videoTimestampSeconds = videoTimestampSeconds.coerceAtLeast(0),
                    createdAt = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateAiAnswer(doubtId: String, aiAnswer: String): Result<Unit> {
        if (doubtId.isBlank()) return Result.failure(IllegalArgumentException("Missing doubt ID."))
        return try {
            val safeAnswer = aiAnswer.trim().take(9500)
            doubts.document(doubtId).update("aiAnswer", safeAnswer).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteDoubt(doubtId: String): Result<Unit> {
        if (doubtId.isBlank()) return Result.failure(IllegalArgumentException("Missing doubt ID."))
        return try {
            doubts.document(doubtId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMyDoubtsCount(uid: String): Result<Long> {
        return try {
            val count = doubts.whereEqualTo("askedById", uid)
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
