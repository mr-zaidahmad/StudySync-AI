package com.zaid.studysync.data.model

data class Note(
    val id: String = "",
    val ownerId: String = "",
    val roomId: String = "",
    val lectureTitle: String = "",
    val title: String = "",
    val content: String = "",
    val videoTimestampSeconds: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
