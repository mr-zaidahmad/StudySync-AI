package com.zaid.studysync.data.remote

import androidx.core.text.HtmlCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class TranscriptFetcher {

    companion object {
        private const val MAX_TRANSCRIPT_CHARS = 12_000
        private const val TIMEOUT_MS = 10_000
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }

    /**
     * Best-effort fetch of a YouTube video's captions/transcript trimmed cleanly to ~12,000 chars.
     * Returns null safely if captions are disabled, unavailable, or blocked so callers always fall back smoothly.
     */
    suspend fun fetchTranscript(videoId: String): String? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        return@withContext try {
            val watchHtml = fetchText("https://www.youtube.com/watch?v=$videoId") ?: return@withContext null
            val tracksArrayJson = extractCaptionTracksArray(watchHtml) ?: return@withContext null
            val tracks = JSONArray(tracksArrayJson)
            if (tracks.length() == 0) return@withContext null

            val chosenTrack = pickBestTrack(tracks) ?: return@withContext null
            val rawBaseUrl = chosenTrack.optString("baseUrl", "")
            if (rawBaseUrl.isBlank()) return@withContext null

            val unescapedUrl = rawBaseUrl.replace("\\u0026", "&")
            val json3Url = if (unescapedUrl.contains("fmt=")) {
                unescapedUrl
            } else {
                "$unescapedUrl&fmt=json3"
            }

            val captionBody = fetchText(json3Url)
            val parsed = parseJson3Transcript(captionBody)
                ?: fetchText(unescapedUrl)?.let { parseXmlTranscript(it) }

            parsed?.trim()?.takeIf { it.isNotEmpty() }?.let { trimCleanly(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchText(urlString: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            }
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun extractCaptionTracksArray(html: String): String? {
        val marker = "\"captionTracks\":"
        val markerIdx = html.indexOf(marker)
        if (markerIdx < 0) return null
        val arrayStart = html.indexOf('[', markerIdx + marker.length)
        if (arrayStart < 0) return null

        var depth = 0
        var inString = false
        var escape = false
        for (i in arrayStart until html.length) {
            val c = html[i]
            if (escape) {
                escape = false
                continue
            }
            if (c == '\\') {
                escape = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '[') depth++
                else if (c == ']') {
                    depth--
                    if (depth == 0) {
                        return html.substring(arrayStart, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun pickBestTrack(tracks: JSONArray): JSONObject? {
        var englishManual: JSONObject? = null
        var englishAuto: JSONObject? = null
        var firstFallback: JSONObject? = null

        for (i in 0 until tracks.length()) {
            val obj = tracks.optJSONObject(i) ?: continue
            if (firstFallback == null) firstFallback = obj
            val lang = obj.optString("languageCode", "")
            val kind = obj.optString("kind", "")
            if (lang.startsWith("en", ignoreCase = true)) {
                if (kind == "asr") {
                    if (englishAuto == null) englishAuto = obj
                } else {
                    if (englishManual == null) englishManual = obj
                }
            }
        }
        return englishManual ?: englishAuto ?: firstFallback
    }

    private fun parseJson3Transcript(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return try {
            val root = JSONObject(raw)
            val events = root.optJSONArray("events") ?: return null
            val sb = StringBuilder()
            for (i in 0 until events.length()) {
                val event = events.optJSONObject(i) ?: continue
                val segs = event.optJSONArray("segs") ?: continue
                for (j in 0 until segs.length()) {
                    val utf8 = segs.optJSONObject(j)?.optString("utf8", "").orEmpty()
                    if (utf8.isNotBlank() && utf8 != "\n") {
                        sb.append(utf8.replace('\n', ' ')).append(' ')
                    }
                }
                if (sb.length > MAX_TRANSCRIPT_CHARS + 500) break
            }
            normalizeWhitespace(sb.toString()).takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseXmlTranscript(xml: String): String? {
        if (xml.isBlank()) return null
        val regex = Regex("<text[^>]*>(.*?)</text>", setOf(RegexOption.DOT_MATCHES_ALL))
        val sb = StringBuilder()
        for (match in regex.findAll(xml)) {
            val decoded = HtmlCompat.fromHtml(
                match.groupValues[1],
                HtmlCompat.FROM_HTML_MODE_LEGACY
            ).toString()
            if (decoded.isNotBlank()) {
                sb.append(decoded).append(' ')
            }
            if (sb.length > MAX_TRANSCRIPT_CHARS + 500) break
        }
        return normalizeWhitespace(sb.toString()).takeIf { it.isNotEmpty() }
    }

    private fun normalizeWhitespace(input: String): String {
        return input.replace(Regex("\\s+"), " ").trim()
    }

    private fun trimCleanly(text: String): String {
        if (text.length <= MAX_TRANSCRIPT_CHARS) return text
        val sliced = text.substring(0, MAX_TRANSCRIPT_CHARS)
        val lastSpace = sliced.lastIndexOf(' ')
        return if (lastSpace > MAX_TRANSCRIPT_CHARS - 200) {
            sliced.substring(0, lastSpace).trim()
        } else {
            sliced.trim()
        }
    }
}
