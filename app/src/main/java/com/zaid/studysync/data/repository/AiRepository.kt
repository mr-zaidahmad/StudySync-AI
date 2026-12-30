package com.zaid.studysync.data.repository

import com.zaid.studysync.data.model.LearningResource
import com.zaid.studysync.data.remote.GeminiService
import com.zaid.studysync.data.remote.GeminiTurn
import com.zaid.studysync.data.remote.TranscriptFetcher
import com.zaid.studysync.utils.TimeFormatter
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

class AiRepository(
    private val geminiService: GeminiService = GeminiService(),
    private val transcriptFetcher: TranscriptFetcher = TranscriptFetcher()
) {

    companion object {
        private const val MAX_AI_ANSWER_CHARS = 9_500
        private val transcriptCache = ConcurrentHashMap<String, String>()
    }

    private suspend fun getCachedTranscript(videoId: String): String? {
        if (videoId.isBlank()) return null
        transcriptCache[videoId]?.let { cached ->
            return cached.ifBlank { null }
        }
        val fetched = transcriptFetcher.fetchTranscript(videoId)
        transcriptCache[videoId] = fetched.orEmpty()
        return fetched
    }

    suspend fun generateDoubtExplanation(
        question: String,
        roomName: String,
        videoTitle: String,
        videoUrl: String,
        videoId: String,
        timestampSeconds: Int
    ): Result<String> {
        val transcript = getCachedTranscript(videoId)
        val formattedTime = TimeFormatter.formatVideoSeconds(timestampSeconds)

        val systemInstruction = buildString {
            append("You are StudySync AI, a patient and knowledgeable collaborative study tutor helping a student understand a lecture.")
            if (transcript != null) {
                append(" A transcript excerpt from the lecture video is provided below so you can ground your answer in what is taught.")
            } else {
                append(" Video captions were unavailable, so tutor the student thoughtfully based on the lecture title, study room topic, and timestamp context.")
            }
            append(" Explain concepts clearly in 2 to 4 short, readable paragraphs with simple examples. Wrap important key terms in **double asterisks** so they stand out cleanly.")
        }

        val prompt = buildString {
            if (roomName.isNotBlank()) appendLine("Study Room: $roomName")
            if (videoTitle.isNotBlank()) appendLine("Lecture Video Title: $videoTitle")
            if (videoUrl.isNotBlank()) appendLine("Lecture URL: $videoUrl")
            appendLine("Question asked at video timestamp: $formattedTime ($timestampSeconds seconds)")
            if (!transcript.isNullOrBlank()) {
                appendLine()
                appendLine("Lecture Transcript Excerpt:")
                appendLine(transcript)
            }
            appendLine()
            appendLine("Student's Question:")
            append(question.trim())
        }

        return geminiService.generateContent(
            prompt = prompt,
            systemInstruction = systemInstruction,
            maxOutputTokens = 1024
        ).map { answer ->
            answer.trim().take(MAX_AI_ANSWER_CHARS)
        }
    }

    suspend fun sendChatMessage(
        history: List<GeminiTurn>,
        roomName: String,
        videoTitle: String,
        videoId: String,
        currentTimestampSeconds: Int
    ): Result<String> {
        val transcript = getCachedTranscript(videoId)
        val formattedTime = TimeFormatter.formatVideoSeconds(currentTimestampSeconds)

        val systemInstruction = buildString {
            append("You are StudySync AI, a friendly, concise, always-online collaborative learning buddy for students.")
            if (videoTitle.isNotBlank() || roomName.isNotBlank()) {
                append(" The student is studying")
                if (roomName.isNotBlank()) append(" in room \"$roomName\"")
                if (videoTitle.isNotBlank()) append(" watching lecture \"$videoTitle\"")
                if (currentTimestampSeconds > 0) append(" near timestamp $formattedTime")
                append(".")
            }
            if (!transcript.isNullOrBlank()) {
                append("\n\nLecture transcript context (use when relevant):\n")
                append(transcript)
            } else if (videoTitle.isNotBlank() || roomName.isNotBlank()) {
                append(" Video captions are not available, so tutor based on the lecture topic and general subject knowledge.")
            }
            append("\n\nKeep answers clear, structured, and student-friendly in 1 to 3 short paragraphs. Highlight key terms using **term**.")
        }

        return geminiService.generateChat(
            history = history,
            systemInstruction = systemInstruction,
            maxOutputTokens = 1024
        ).map { it.trim().take(MAX_AI_ANSWER_CHARS) }
    }

    suspend fun generateRecommendedResources(
        lectureTopics: List<String>,
        recentQuestions: List<String>
    ): Result<List<LearningResource>> {
        val topicsText = if (lectureTopics.isNotEmpty()) {
            lectureTopics.distinct().take(6).joinToString("; ")
        } else {
            "Computer Science, Mathematics, Physics, Study Skills"
        }
        val questionsText = if (recentQuestions.isNotEmpty()) {
            recentQuestions.distinct().take(6).joinToString("; ")
        } else {
            "None yet"
        }

        val prompt = """
            Based on these student lecture topics: $topicsText
            And these recent student questions: $questionsText
            Recommend 5 high-value learning resources (YouTube videos or web articles) that will help them master these concepts.
            Respond ONLY with a valid JSON array of objects, each with these exact keys:
            - "title": string (concise resource title)
            - "reasonTag": string (short uppercase tag like "BECAUSE YOU STUDIED SIMULATION" or "FOR YOUR DOUBT ON DERIVATIVES")
            - "type": string ("Video" or "Article")
            - "source": string (e.g. "YouTube", "Khan Academy", "MIT OpenCourseWare", "3Blue1Brown", "Coursera")
            - "duration": string (e.g. "12 min" or "6 min read")
            - "matchScore": integer (85 to 99)
            - "searchQuery": string (exact clean search query for YouTube or Google)
        """.trimIndent()

        val result = geminiService.generateContent(
            prompt = prompt,
            systemInstruction = "Return strictly valid JSON array only. Do not include markdown formatting or prose outside the JSON array.",
            maxOutputTokens = 1200,
            jsonOutput = true
        )

        return result.mapCatching { rawJson ->
            parseResourcesJson(rawJson)
        }
    }

    private fun parseResourcesJson(raw: String): List<LearningResource> {
        var cleaned = raw.trim()
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        }
        val array = if (cleaned.startsWith("[")) {
            JSONArray(cleaned)
        } else {
            val obj = JSONObject(cleaned)
            obj.optJSONArray("resources") ?: JSONArray()
        }

        val items = mutableListOf<LearningResource>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val title = obj.optString("title", "").trim()
            if (title.isEmpty()) continue
            val reasonTag = obj.optString("reasonTag", "RECOMMENDED FOR YOU").trim().uppercase()
            val type = obj.optString("type", "Video").trim()
            val source = obj.optString("source", if (type.equals("Video", true)) "YouTube" else "Web Article").trim()
            val duration = obj.optString("duration", if (type.equals("Video", true)) "10 min" else "5 min read").trim()
            val matchScore = obj.optInt("matchScore", 92).coerceIn(75, 99)
            val searchQuery = obj.optString("searchQuery", title).trim().ifEmpty { title }

            val encoded = URLEncoder.encode(searchQuery, "UTF-8")
            val url = if (type.equals("Video", true) || source.contains("YouTube", ignoreCase = true)) {
                "https://www.youtube.com/results?search_query=$encoded"
            } else {
                "https://www.google.com/search?q=$encoded"
            }

            items.add(
                LearningResource(
                    id = "res_$i",
                    title = title,
                    url = url,
                    reasonTag = reasonTag,
                    source = "$source • $type",
                    duration = duration,
                    matchScore = matchScore
                )
            )
        }
        if (items.isEmpty()) {
            throw IllegalStateException("Could not parse recommended resources from AI.")
        }
        return items
    }
}
