package com.zaid.studysync.manager

import com.google.firebase.firestore.FirebaseFirestore
import com.zaid.studysync.utils.Constants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class PlaybackSyncState(
    val isPlaying: Boolean = false,
    val positionSeconds: Double = 0.0,
    val updatedAt: Long = 0L,
    val updatedById: String = "",
    val updatedByName: String = ""
)

class VideoSyncManager(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    private fun syncStateDoc(roomId: String) = db.collection(Constants.COLLECTION_ROOMS)
        .document(roomId)
        .collection(Constants.SUBCOLLECTION_SYNC)
        .document(Constants.DOC_SYNC_STATE)

    fun observePlaybackState(roomId: String): Flow<PlaybackSyncState?> = callbackFlow {
        val registration = syncStateDoc(roomId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val isPlaying = snapshot.getBoolean("isPlaying") ?: false
                val pos = (snapshot.get("positionSeconds") as? Number)?.toDouble() ?: 0.0
                val updatedAt = (snapshot.get("updatedAt") as? Number)?.toLong() ?: 0L
                val updatedById = snapshot.getString("updatedById").orEmpty()
                val updatedByName = snapshot.getString("updatedByName").orEmpty()
                trySend(
                    PlaybackSyncState(
                        isPlaying = isPlaying,
                        positionSeconds = pos.coerceAtLeast(0.0),
                        updatedAt = updatedAt,
                        updatedById = updatedById,
                        updatedByName = updatedByName
                    )
                )
            } else {
                trySend(null)
            }
        }
        awaitClose { registration.remove() }
    }

    suspend fun updatePlaybackState(
        roomId: String,
        isPlaying: Boolean,
        positionSeconds: Double,
        userId: String,
        userName: String,
        updatedAt: Long = System.currentTimeMillis()
    ): Result<Long> {
        return try {
            val payload = hashMapOf<String, Any>(
                "isPlaying" to isPlaying,
                "positionSeconds" to positionSeconds.coerceAtLeast(0.0),
                "updatedAt" to updatedAt,
                "updatedById" to userId,
                "updatedByName" to userName
            )
            syncStateDoc(roomId).set(payload).await()
            Result.success(updatedAt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
