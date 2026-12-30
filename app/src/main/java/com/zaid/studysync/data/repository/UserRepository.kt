package com.zaid.studysync.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.zaid.studysync.data.model.User
import com.zaid.studysync.utils.Constants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class UserRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {

    private val users = db.collection(Constants.COLLECTION_USERS)

    suspend fun createUser(user: User): Result<Unit> {
        return try {
            val data = mapOf(
                "uid" to user.uid,
                "fullName" to user.fullName,
                "email" to user.email,
                "photoUrl" to user.photoUrl,
                "photoBase64" to user.photoBase64,
                "academicYear" to user.academicYear,
                "subjects" to user.subjects,
                "profileCompleted" to user.profileCompleted,
                "createdAt" to user.createdAt,
                "notificationsEnabled" to user.notificationsEnabled,
                "emailAlertsEnabled" to user.emailAlertsEnabled
            )
            users.document(user.uid).set(data).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUser(uid: String): Result<User?> {
        return try {
            val snapshot = users.document(uid).get().await()
            Result.success(snapshot.toObject(User::class.java))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeUser(uid: String): Flow<Result<User?>> = callbackFlow {
        val registration = users.document(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(Result.failure(error))
                return@addSnapshotListener
            }
            trySend(Result.success(snapshot?.toObject(User::class.java)))
        }
        awaitClose { registration.remove() }
    }

    suspend fun saveProfile(
        uid: String,
        fullName: String,
        academicYear: String,
        subjects: List<String>,
        email: String = "",
        photoBase64: String? = null
    ): Result<Unit> {
        return try {
            val data = mutableMapOf<String, Any>(
                "uid" to uid,
                "fullName" to fullName,
                "academicYear" to academicYear,
                "subjects" to subjects,
                "profileCompleted" to true
            )
            if (email.isNotBlank()) {
                data["email"] = email
            }
            if (photoBase64 != null) {
                data["photoBase64"] = photoBase64
            }
            users.document(uid).set(data, SetOptions.merge()).await()
            updateAuthDisplayName(fullName)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        uid: String,
        fullName: String,
        academicYear: String,
        subjects: List<String>,
        photoBase64: String
    ): Result<Unit> {
        return try {
            val data = mapOf(
                "fullName" to fullName,
                "academicYear" to academicYear,
                "subjects" to subjects,
                "photoBase64" to photoBase64
            )
            users.document(uid).set(data, SetOptions.merge()).await()
            updateAuthDisplayName(fullName)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateNotificationPreferences(
        uid: String,
        notificationsEnabled: Boolean,
        emailAlertsEnabled: Boolean
    ): Result<Unit> {
        return try {
            val data = mapOf(
                "notificationsEnabled" to notificationsEnabled,
                "emailAlertsEnabled" to emailAlertsEnabled
            )
            users.document(uid).set(data, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchUsersByName(query: String, excludeUid: String): Result<List<User>> {
        return try {
            val clean = query.trim().lowercase()
            if (clean.isEmpty()) return Result.success(emptyList())
            val snapshot = users.limit(50).get().await()
            val matched = snapshot.toObjects(User::class.java).filter { user ->
                user.uid != excludeUid &&
                    (user.fullName.lowercase().contains(clean) ||
                        user.email.lowercase().contains(clean))
            }.take(10)
            Result.success(matched)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun updateAuthDisplayName(fullName: String) {
        val current = auth.currentUser ?: return
        if (fullName.isBlank() || current.displayName == fullName) return
        try {
            val updates = UserProfileChangeRequest.Builder()
                .setDisplayName(fullName)
                .build()
            current.updateProfile(updates).await()
        } catch (_: Exception) {
            // Firestore is the source of truth; Auth displayName sync is best-effort
        }
    }
}
