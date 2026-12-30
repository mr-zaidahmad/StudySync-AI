package com.zaid.studysync.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.zaid.studysync.data.model.RoomMember
import com.zaid.studysync.data.model.StudyRoom
import com.zaid.studysync.data.model.User
import com.zaid.studysync.utils.Constants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.random.Random

data class YouTubePreview(
    val videoId: String,
    val title: String,
    val thumbnailUrl: String
)

class RoomRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val userRepository: UserRepository = UserRepository(db),
    private val notificationRepository: NotificationRepository = NotificationRepository(db)
) {

    private val rooms = db.collection(Constants.COLLECTION_ROOMS)

    fun observeActiveRoomsForUser(uid: String): Flow<Result<List<StudyRoom>>> = callbackFlow {
        val registration = rooms
            .whereArrayContains("memberIds", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(error))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(StudyRoom::class.java)?.let {
                            if (it.id.isBlank()) it.copy(id = doc.id) else it
                        }
                    }
                    ?.filter {
                        it.status == Constants.ROOM_STATUS_WAITING ||
                            it.status == Constants.ROOM_STATUS_LIVE
                    }
                    ?.sortedByDescending { it.createdAt }
                    .orEmpty()
                trySend(Result.success(list))
            }
        awaitClose { registration.remove() }
    }

    fun observePastRoomsForUser(uid: String): Flow<Result<List<StudyRoom>>> = callbackFlow {
        val registration = rooms
            .whereArrayContains("memberIds", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(error))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(StudyRoom::class.java)?.let {
                            if (it.id.isBlank()) it.copy(id = doc.id) else it
                        }
                    }
                    ?.filter { it.status == Constants.ROOM_STATUS_ENDED }
                    ?.sortedByDescending { it.createdAt }
                    .orEmpty()
                trySend(Result.success(list))
            }
        awaitClose { registration.remove() }
    }

    fun observeRoom(roomId: String): Flow<Result<StudyRoom?>> = callbackFlow {
        val registration = rooms.document(roomId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(Result.failure(error))
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val room = snapshot.toObject(StudyRoom::class.java)?.let {
                    if (it.id.isBlank()) it.copy(id = snapshot.id) else it
                }
                trySend(Result.success(room))
            } else {
                trySend(Result.success(null))
            }
        }
        awaitClose { registration.remove() }
    }

    fun observeMembers(roomId: String): Flow<Result<List<RoomMember>>> = callbackFlow {
        val registration = rooms.document(roomId)
            .collection(Constants.SUBCOLLECTION_MEMBERS)
            .orderBy("joinedAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(Result.failure(error))
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { doc ->
                        doc.toObject(RoomMember::class.java)?.let {
                            if (it.id.isBlank()) it.copy(id = doc.id) else it
                        }
                    }
                    .orEmpty()
                trySend(Result.success(list))
            }
        awaitClose { registration.remove() }
    }

    suspend fun fetchYouTubeMetadata(
        context: Context,
        videoId: String
    ): Result<YouTubePreview> = withContext(Dispatchers.IO) {
        val fallbackThumb = "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
        if (!isNetworkAvailable(context)) {
            return@withContext Result.failure(
                IOException("No internet connection. Connect to the internet to load preview.")
            )
        }

        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val encodedWatch = URLEncoder.encode(watchUrl, "UTF-8")
        val endpoint = "https://www.youtube.com/oembed?url=$encodedWatch&format=json"

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 7000
            }
            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_OK) {
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val title = json.optString("title").takeIf { it.isNotBlank() } ?: "YouTube Video"
                val thumb = json.optString("thumbnail_url").takeIf { it.isNotBlank() } ?: fallbackThumb
                Result.success(YouTubePreview(videoId = videoId, title = title.take(200), thumbnailUrl = thumb))
            } else {
                // Embedding disabled or video unavailable on oEmbed: fall back to hqdefault thumbnail
                Result.success(YouTubePreview(videoId = videoId, title = "YouTube Video", thumbnailUrl = fallbackThumb))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isNetworkAvailable(context)) {
                Result.failure(IOException("You appear to be offline. Please check your connection."))
            } else {
                Result.success(YouTubePreview(videoId = videoId, title = "YouTube Video", thumbnailUrl = fallbackThumb))
            }
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun createRoom(
        roomName: String,
        videoUrl: String,
        videoId: String,
        videoTitle: String,
        videoThumbnail: String,
        hostUid: String,
        fallbackHostName: String,
        invitedUsers: List<User>
    ): Result<StudyRoom> {
        return try {
            val userProfile = userRepository.getUser(hostUid).getOrNull()
            val realHostName = userProfile?.fullName?.takeIf { it.isNotBlank() }
                ?: fallbackHostName.ifBlank { "Host" }
            val hostPhotoBase64 = userProfile?.photoBase64.orEmpty()

            val uniqueCode = generateUniqueCode()
            val roomRef = rooms.document()
            val roomId = roomRef.id
            val now = System.currentTimeMillis()
            val safeVideoTitle = videoTitle.ifBlank { "YouTube Video" }.take(200)
            val safeThumb = videoThumbnail.ifBlank { "https://img.youtube.com/vi/$videoId/hqdefault.jpg" }.take(500)

            val roomData = hashMapOf<String, Any?>(
                "id" to roomId,
                "name" to roomName.take(150),
                "videoUrl" to videoUrl.take(500),
                "videoId" to videoId.take(50),
                "videoTitle" to safeVideoTitle,
                "videoThumbnail" to safeThumb,
                "hostId" to hostUid,
                "hostName" to realHostName.take(100),
                "code" to uniqueCode,
                "status" to Constants.ROOM_STATUS_WAITING,
                "memberIds" to listOf(hostUid),
                "createdAt" to now,
                "startedAt" to null,
                "endedAt" to null
            )

            val memberRef = roomRef.collection(Constants.SUBCOLLECTION_MEMBERS).document(hostUid)
            val memberData = hashMapOf<String, Any>(
                "id" to hostUid,
                "uid" to hostUid,
                "name" to realHostName.take(100),
                "photoUrl" to "",
                "photoBase64" to hostPhotoBase64,
                "role" to Constants.ROLE_HOST,
                "joinedAt" to now
            )

            val batch = db.batch()
            batch.set(roomRef, roomData)
            batch.set(memberRef, memberData)
            batch.commit().await()

            // Send invites only AFTER the room batch succeeds so isRoomMember() rule passes
            for (friend in invitedUsers) {
                if (friend.uid.isNotBlank() && friend.uid != hostUid) {
                    notificationRepository.sendRoomInvite(
                        toUserId = friend.uid,
                        fromUserName = realHostName,
                        roomName = roomName,
                        roomId = roomId
                    )
                }
            }

            val createdRoom = StudyRoom(
                id = roomId,
                name = roomName,
                videoUrl = videoUrl,
                videoId = videoId,
                videoTitle = safeVideoTitle,
                videoThumbnail = safeThumb,
                hostId = hostUid,
                hostName = realHostName,
                code = uniqueCode,
                status = Constants.ROOM_STATUS_WAITING,
                memberIds = listOf(hostUid),
                createdAt = now,
                startedAt = null,
                endedAt = null
            )
            Result.success(createdRoom)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun joinRoomByCode(
        code: String,
        myUid: String,
        fallbackName: String
    ): Result<StudyRoom> {
        return try {
            val querySnap = rooms.whereEqualTo("code", code).limit(1).get().await()
            val doc = querySnap.documents.firstOrNull()
                ?: return Result.failure(IllegalStateException("Room not found. Check the code and try again."))
            val room = doc.toObject(StudyRoom::class.java)?.let {
                if (it.id.isBlank()) it.copy(id = doc.id) else it
            }
                ?: return Result.failure(IllegalStateException("Room not found. Check the code and try again."))

            joinExistingRoom(room, myUid, fallbackName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun joinRoomById(
        roomId: String,
        myUid: String,
        fallbackName: String
    ): Result<StudyRoom> {
        return try {
            val doc = rooms.document(roomId).get().await()
            if (!doc.exists()) {
                return Result.failure(IllegalStateException("Room not found."))
            }
            val room = doc.toObject(StudyRoom::class.java)?.let {
                if (it.id.isBlank()) it.copy(id = doc.id) else it
            }
                ?: return Result.failure(IllegalStateException("Room not found."))

            joinExistingRoom(room, myUid, fallbackName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun joinExistingRoom(
        room: StudyRoom,
        myUid: String,
        fallbackName: String
    ): Result<StudyRoom> {
        if (room.status == Constants.ROOM_STATUS_ENDED) {
            return Result.failure(IllegalStateException("This session has ended."))
        }

        val roomRef = rooms.document(room.id)
        val memberRef = roomRef.collection(Constants.SUBCOLLECTION_MEMBERS).document(myUid)
        val memberSnap = memberRef.get().await()

        val alreadyInMemberIds = myUid in room.memberIds
        if (alreadyInMemberIds && memberSnap.exists()) {
            return Result.success(room)
        }

        val userProfile = userRepository.getUser(myUid).getOrNull()
        val myName = userProfile?.fullName?.takeIf { it.isNotBlank() }
            ?: fallbackName.ifBlank { "Student" }
        val myPhotoBase64 = userProfile?.photoBase64.orEmpty()
        val myRole = if (room.hostId == myUid) Constants.ROLE_HOST else Constants.ROLE_MEMBER
        val now = System.currentTimeMillis()

        val batch = db.batch()
        if (!alreadyInMemberIds) {
            batch.update(roomRef, "memberIds", FieldValue.arrayUnion(myUid))
        }
        if (!memberSnap.exists()) {
            val memberData = hashMapOf<String, Any>(
                "id" to myUid,
                "uid" to myUid,
                "name" to myName.take(100),
                "photoUrl" to "",
                "photoBase64" to myPhotoBase64,
                "role" to myRole,
                "joinedAt" to now
            )
            batch.set(memberRef, memberData)
        }
        batch.commit().await()

        val updatedMembers = if (alreadyInMemberIds) room.memberIds else room.memberIds + myUid
        return Result.success(room.copy(memberIds = updatedMembers))
    }

    suspend fun startSession(roomId: String): Result<Unit> {
        return try {
            rooms.document(roomId).update(
                mapOf(
                    "status" to Constants.ROOM_STATUS_LIVE,
                    "startedAt" to System.currentTimeMillis()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun leaveOrEndRoom(roomId: String, myUid: String, isHost: Boolean): Result<Unit> {
        return try {
            val roomRef = rooms.document(roomId)
            if (isHost) {
                roomRef.update(
                    mapOf(
                        "status" to Constants.ROOM_STATUS_ENDED,
                        "endedAt" to System.currentTimeMillis()
                    )
                ).await()
            } else {
                val batch = db.batch()
                batch.update(roomRef, "memberIds", FieldValue.arrayRemove(myUid))
                batch.delete(roomRef.collection(Constants.SUBCOLLECTION_MEMBERS).document(myUid))
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeMember(roomId: String, memberUid: String): Result<Unit> {
        return try {
            val roomRef = rooms.document(roomId)
            val batch = db.batch()
            batch.update(roomRef, "memberIds", FieldValue.arrayRemove(memberUid))
            batch.delete(roomRef.collection(Constants.SUBCOLLECTION_MEMBERS).document(memberUid))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getJoinedRoomsCount(uid: String): Result<Long> {
        return try {
            val count = rooms.whereArrayContains("memberIds", uid)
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

    private suspend fun generateUniqueCode(): String {
        repeat(12) {
            val candidate = Random.nextInt(100_000, 1_000_000).toString()
            val existing = rooms.whereEqualTo("code", candidate).limit(1).get().await()
            if (existing.isEmpty) return candidate
        }
        return Random.nextInt(100_000, 1_000_000).toString()
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
