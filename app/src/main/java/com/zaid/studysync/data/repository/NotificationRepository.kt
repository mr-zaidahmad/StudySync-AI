package com.zaid.studysync.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.zaid.studysync.data.model.AppNotification
import com.zaid.studysync.utils.Constants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class NotificationRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    private val notifications = db.collection(Constants.COLLECTION_NOTIFICATIONS)

    fun observeNotifications(userId: String): Flow<Result<List<AppNotification>>> = callbackFlow {
        val registration = notifications
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(error))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(AppNotification::class.java)?.let {
                            if (it.id.isBlank()) it.copy(id = doc.id) else it
                        }
                    }
                    ?.sortedByDescending { it.createdAt }
                    .orEmpty()
                trySend(Result.success(list))
            }
        awaitClose { registration.remove() }
    }

    suspend fun sendRoomInvite(
        toUserId: String,
        fromUserName: String,
        roomName: String,
        roomId: String
    ): Result<Unit> {
        return try {
            val docRef = notifications.document()
            val data = hashMapOf<String, Any>(
                "id" to docRef.id,
                "userId" to toUserId,
                "type" to Constants.NOTIF_TYPE_INVITE,
                "title" to "Room Invitation",
                "message" to "$fromUserName invited you to join $roomName",
                "relatedId" to roomId,
                "read" to false,
                "createdAt" to System.currentTimeMillis()
            )
            docRef.set(data).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAsRead(notificationId: String): Result<Unit> {
        return try {
            notifications.document(notificationId).update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAllAsRead(notificationIds: List<String>): Result<Unit> {
        if (notificationIds.isEmpty()) return Result.success(Unit)
        return try {
            val batch = db.batch()
            notificationIds.forEach { id ->
                batch.update(notifications.document(id), "read", true)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
