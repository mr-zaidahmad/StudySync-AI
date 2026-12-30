package com.zaid.studysync.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.zaid.studysync.data.model.ChatMessage
import com.zaid.studysync.utils.Constants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class ChatRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    fun observeMessages(roomId: String): Flow<Result<List<ChatMessage>>> = callbackFlow {
        val registration = db.collection(Constants.COLLECTION_ROOMS)
            .document(roomId)
            .collection(Constants.SUBCOLLECTION_MESSAGES)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(error))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(ChatMessage::class.java)?.let {
                            if (it.id.isBlank()) it.copy(id = doc.id) else it
                        }
                    }
                    .orEmpty()
                trySend(Result.success(list))
            }
        awaitClose { registration.remove() }
    }

    suspend fun sendMessage(
        roomId: String,
        senderId: String,
        senderName: String,
        text: String
    ): Result<Unit> {
        return try {
            val messagesRef = db.collection(Constants.COLLECTION_ROOMS)
                .document(roomId)
                .collection(Constants.SUBCOLLECTION_MESSAGES)
            val docRef = messagesRef.document()
            val payload = hashMapOf<String, Any>(
                "id" to docRef.id,
                "senderId" to senderId,
                "senderName" to senderName.take(100),
                "text" to text.trim().take(2000),
                "createdAt" to System.currentTimeMillis()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
