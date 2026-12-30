package com.zaid.studysync.data.model

data class StudyRoom(
    val id: String = "",
    val name: String = "",
    val videoUrl: String = "",
    val videoId: String = "",
    val videoTitle: String = "",
    val videoThumbnail: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val code: String = "",
    val status: String = "waiting",
    val memberIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val startedAt: Long? = null,
    val endedAt: Long? = null
)
