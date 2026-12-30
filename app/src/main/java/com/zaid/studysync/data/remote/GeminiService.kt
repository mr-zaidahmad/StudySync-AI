package com.zaid.studysync.data.remote

import com.zaid.studysync.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

data class GeminiTurn(
    val role: String,
    val text: String
)

class GeminiService {

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val PRIMARY_MODEL = "gemini-3.8-flash"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
    }

    suspend fun generateContent(
        prompt: String,
        systemInstruction: String? = null,
        maxOutputTokens: Int = 1024,
        jsonOutput: Boolean = false
    ): Result<String> {
        return generateChat(
            history = listOf(GeminiTurn(role = "user", text = prompt)),
            systemInstruction = systemInstruction,
            maxOutputTokens = maxOutputTokens,
            jsonOutput = jsonOutput
        )
    }

    suspend fun generateChat(
        history: List<GeminiTurn>,
        systemInstruction: String? = null,
        maxOutputTokens: Int = 1024,
        jsonOutput: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException(
                    "Gemini API key is missing. Add GEMINI_API_KEY to local.properties and rebuild the app."
                )
            )
        }
        if (history.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Prompt cannot be empty."))
        }

        val requestJson = buildRequestBody(
            history = history,
            systemInstruction = systemInstruction,
            maxOutputTokens = maxOutputTokens,
            jsonOutput = jsonOutput
        )

        val primaryResult = executeRequest(PRIMARY_MODEL, apiKey, requestJson)
        if (primaryResult.shouldFallbackToLite) {
            val fallbackResult = executeRequest(FALLBACK_MODEL, apiKey, requestJson)
            return@withContext fallbackResult.toResult()
        }
        return@withContext primaryResult.toResult()
    }

    private fun buildRequestBody(
        history: List<GeminiTurn>,
        systemInstruction: String?,
        maxOutputTokens: Int,
        jsonOutput: Boolean
    ): String {
        val root = JSONObject()

        if (!systemInstruction.isNullOrBlank()) {
            val sysParts = JSONArray().put(JSONObject().put("text", systemInstruction.trim()))
            root.put("systemInstruction", JSONObject().put("parts", sysParts))
        }

        val contentsArray = JSONArray()
        for (turn in history) {
            if (turn.text.isBlank()) continue
            val role = if (turn.role == "model") "model" else "user"
            val partsArray = JSONArray().put(JSONObject().put("text", turn.text))
            contentsArray.put(
                JSONObject()
                    .put("role", role)
                    .put("parts", partsArray)
            )
        }
        root.put("contents", contentsArray)

        val genConfig = JSONObject().put("maxOutputTokens", maxOutputTokens)
        if (jsonOutput) {
            genConfig.put("responseMimeType", "application/json")
        }
        root.put("generationConfig", genConfig)

        return root.toString()
    }

    private data class HttpCallResult(
        val text: String? = null,
        val errorMessage: String? = null,
        val statusCode: Int = 0
    ) {
        val shouldFallbackToLite: Boolean
            get() = statusCode == 404 || statusCode == 503

        fun toResult(): Result<String> {
            return if (text != null) {
                Result.success(text)
            } else {
                Result.failure(IllegalStateException(errorMessage ?: "Could not get response from Gemini AI."))
            }
        }
    }

    private fun executeRequest(
        model: String,
        apiKey: String,
        bodyJson: String
    ): HttpCallResult {
        var connection: HttpURLConnection? = null
        return try {
            val endpoint = "$BASE_URL/$model:generateContent"
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("x-goog-api-key", apiKey)
            }

            connection.outputStream.use { out ->
                out.write(bodyJson.toByteArray(Charsets.UTF_8))
                out.flush()
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val rawResponse = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
                val parsedText = extractCandidateText(rawResponse)
                if (parsedText != null) {
                    HttpCallResult(text = parsedText, statusCode = code)
                } else {
                    HttpCallResult(
                        errorMessage = "Gemini returned an empty response. Try rephrasing your question.",
                        statusCode = code
                    )
                }
            } else {
                val mappedError = mapHttpError(code, rawResponse)
                HttpCallResult(errorMessage = mappedError, statusCode = code)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SocketTimeoutException) {
            HttpCallResult(errorMessage = "Gemini AI request timed out. Please try again.")
        } catch (_: UnknownHostException) {
            HttpCallResult(errorMessage = "No internet connection. Connect to the internet to use StudySync AI.")
        } catch (e: IOException) {
            HttpCallResult(errorMessage = e.message ?: "Network error while contacting Gemini AI.")
        } catch (e: Exception) {
            HttpCallResult(errorMessage = e.message ?: "Unexpected error calling Gemini AI.")
        } finally {
            connection?.disconnect()
        }
    }

    private fun extractCandidateText(rawJson: String): String? {
        if (rawJson.isBlank()) return null
        return try {
            val json = JSONObject(rawJson)
            val candidates = json.optJSONArray("candidates") ?: return null
            if (candidates.length() == 0) return null
            val firstCandidate = candidates.optJSONObject(0) ?: return null
            val content = firstCandidate.optJSONObject("content") ?: return null
            val parts = content.optJSONArray("parts") ?: return null

            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                val t = part.optString("text", "")
                if (t.isNotEmpty()) {
                    if (sb.isNotEmpty()) sb.append("\n")
                    sb.append(t)
                }
            }
            sb.toString().trim().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun mapHttpError(code: Int, rawError: String): String {
        val serverMsg = try {
            JSONObject(rawError).optJSONObject("error")?.optString("message", "").orEmpty()
        } catch (_: Exception) {
            ""
        }
        return when (code) {
            429 -> "Free API rate limit reached, wait a few seconds and try again."
            401, 403 -> "Invalid Gemini API key — check local.properties."
            400 -> {
                if (serverMsg.contains("API key", ignoreCase = true) ||
                    serverMsg.contains("API_KEY", ignoreCase = true)
                ) {
                    "Invalid Gemini API key — check local.properties."
                } else {
                    serverMsg.ifBlank { "Bad request sent to Gemini AI." }
                }
            }
            404, 503 -> "Gemini model is temporarily unavailable. Please try again."
            else -> serverMsg.ifBlank { "Gemini AI returned error ($code). Please try again." }
        }
    }
}
