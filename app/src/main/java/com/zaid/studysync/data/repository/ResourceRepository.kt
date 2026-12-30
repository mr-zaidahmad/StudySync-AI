package com.zaid.studysync.data.repository

import com.zaid.studysync.data.model.LearningResource
import kotlinx.coroutines.flow.first

class ResourceRepository(
    private val aiRepository: AiRepository = AiRepository(),
    private val roomRepository: RoomRepository = RoomRepository(),
    private val doubtRepository: DoubtRepository = DoubtRepository()
) {

    suspend fun getRecommendedResources(
        uid: String,
        preferredTopic: String = ""
    ): Result<List<LearningResource>> {
        val topics = mutableListOf<String>()
        if (preferredTopic.isNotBlank()) {
            topics.add(preferredTopic.trim())
        }

        val activeRooms = roomRepository.observeActiveRoomsForUser(uid).first().getOrNull().orEmpty()
        val pastRooms = roomRepository.observePastRoomsForUser(uid).first().getOrNull().orEmpty()
        val allRooms = (activeRooms + pastRooms).distinctBy { it.id }

        allRooms.forEach { room ->
            if (room.videoTitle.isNotBlank() && !room.videoTitle.equals("YouTube Video", true)) {
                topics.add(room.videoTitle)
            }
            if (room.name.isNotBlank()) {
                topics.add(room.name)
            }
        }

        val roomIds = allRooms.map { it.id }.take(20)
        val questions = if (roomIds.isNotEmpty()) {
            doubtRepository.observeDoubtsForRooms(roomIds)
                .first()
                .getOrNull()
                .orEmpty()
                .map { it.question }
        } else {
            emptyList()
        }

        return aiRepository.generateRecommendedResources(
            lectureTopics = topics,
            recentQuestions = questions
        )
    }
}
