package com.zaid.studysync.data.model

data class User(
    val uid: String = "",
    val fullName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val photoBase64: String = "",
    val academicYear: String = "",
    val subjects: List<String> = emptyList(),
    val profileCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val notificationsEnabled: Boolean = true,
    val emailAlertsEnabled: Boolean = false
)
