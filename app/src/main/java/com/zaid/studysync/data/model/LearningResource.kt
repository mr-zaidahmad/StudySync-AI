package com.zaid.studysync.data.model

data class LearningResource(
    val id: String = "",
    val title: String = "",
    val url: String = "",
    val reasonTag: String = "",
    val source: String = "",
    val duration: String = "",
    val matchScore: Int = 0
)
