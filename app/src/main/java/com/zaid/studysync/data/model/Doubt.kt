package com.zaid.studysync.data.model

data class Doubt(
    val id: String = "",
    val roomId: String = "",
    val roomName: String = "",
    val askedById: String = "",
    val askedByName: String = "",
    val question: String = "",
    val aiAnswer: String = "",
    val videoTimestampSeconds: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)
