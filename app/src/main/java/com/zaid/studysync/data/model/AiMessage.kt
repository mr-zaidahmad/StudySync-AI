package com.zaid.studysync.data.model

data class AiMessage(
    val id: String = "",
    val sender: String = "user",
    val text: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
