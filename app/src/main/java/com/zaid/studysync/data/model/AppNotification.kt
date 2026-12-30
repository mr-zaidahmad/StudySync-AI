package com.zaid.studysync.data.model

data class AppNotification(
    val id: String = "",
    val userId: String = "",
    val type: String = "invite",
    val title: String = "",
    val message: String = "",
    val relatedId: String = "",
    val read: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
