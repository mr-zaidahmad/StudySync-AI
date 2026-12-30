package com.zaid.studysync.data.model

data class RoomMember(
    val id: String = "",
    val uid: String = "",
    val name: String = "",
    val photoUrl: String = "",
    val photoBase64: String = "",
    val role: String = "member",
    val joinedAt: Long = System.currentTimeMillis()
)
