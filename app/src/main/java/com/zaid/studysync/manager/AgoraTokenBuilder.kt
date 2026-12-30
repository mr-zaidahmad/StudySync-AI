package com.zaid.studysync.manager

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.TreeMap
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Pure Kotlin implementation of Agora's official AccessToken2 ("007") / RtcTokenBuilder2
 * specification matching AgoraIO/Tools (AgoraDynamicKey/java).
 *
 * NOTE: In a production commercial release, token generation must live on a trusted backend
 * server so the App Certificate is never shipped in client binaries. This local generator is
 * strictly for this FYP prototype.
 */
object AgoraTokenBuilder {

    const val VERSION = "007"
    const val SERVICE_TYPE_RTC: Short = 1

    const val PRIVILEGE_JOIN_CHANNEL: Short = 1
    const val PRIVILEGE_PUBLISH_AUDIO_STREAM: Short = 2
    const val PRIVILEGE_PUBLISH_VIDEO_STREAM: Short = 3
    const val PRIVILEGE_PUBLISH_DATA_STREAM: Short = 4

    private val secureRandom = SecureRandom()

    data class ParsedRtcToken(
        val version: String,
        val appId: String,
        val issueTs: Int,
        val expire: Int,
        val salt: Int,
        val serviceType: Short,
        val privileges: Map<Short, Int>,
        val channelName: String,
        val userAccount: String,
        val signatureValid: Boolean
    )

    fun isValidHex32(value: String): Boolean {
        val trimmed = value.trim()
        return trimmed.length == 32 && trimmed.all {
            it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F'
        }
    }

    fun buildRtcTokenWithUserAccount(
        appId: String,
        appCertificate: String,
        channelName: String,
        userAccount: String,
        expireSeconds: Int = 3600
    ): String {
        val cleanAppId = appId.trim()
        val cleanCert = appCertificate.trim()
        val cleanChannel = channelName.trim()
        val cleanAccount = userAccount.trim()

        if (!isValidHex32(cleanAppId) || !isValidHex32(cleanCert) || cleanChannel.isEmpty()) {
            return ""
        }

        val issueTs = (System.currentTimeMillis() / 1000L).toInt()
        val salt = secureRandom.nextInt(99_999_999) + 1
        return buildRtcTokenInternal(
            appId = cleanAppId,
            appCertificate = cleanCert,
            channelName = cleanChannel,
            userAccount = cleanAccount,
            expireSeconds = expireSeconds.coerceAtLeast(1),
            issueTs = issueTs,
            salt = salt
        )
    }

    internal fun buildRtcTokenInternal(
        appId: String,
        appCertificate: String,
        channelName: String,
        userAccount: String,
        expireSeconds: Int,
        issueTs: Int,
        salt: Int
    ): String {
        val privileges = TreeMap<Short, Int>().apply {
            put(PRIVILEGE_JOIN_CHANNEL, expireSeconds)
            put(PRIVILEGE_PUBLISH_AUDIO_STREAM, expireSeconds)
            put(PRIVILEGE_PUBLISH_VIDEO_STREAM, expireSeconds)
            put(PRIVILEGE_PUBLISH_DATA_STREAM, expireSeconds)
        }

        val bodyBuf = LittleEndianBuffer()
            .putString(appId)
            .putInt(issueTs)
            .putInt(expireSeconds)
            .putInt(salt)
            .putShort(1.toShort()) // services count = 1

        // Pack ServiceRtc (serviceType = 1)
        bodyBuf.putShort(SERVICE_TYPE_RTC)
        bodyBuf.putIntMap(privileges)
        bodyBuf.putString(channelName)
        bodyBuf.putString(userAccount)

        val bodyBytes = bodyBuf.asBytes()
        val signingKey = deriveSigningKey(appCertificate, issueTs, salt)
        val signature = hmacSha256(signingKey, bodyBytes)

        val contentBuf = LittleEndianBuffer()
            .putBytes(signature)
            .putRaw(bodyBytes)

        val compressed = zlibCompress(contentBuf.asBytes())
        return VERSION + encodeBase64(compressed)
    }

    fun parseAndVerifyRtcToken(token: String, appCertificate: String): ParsedRtcToken? {
        if (token.length <= VERSION.length || !token.startsWith(VERSION)) return null
        val cleanCert = appCertificate.trim()

        return try {
            val encodedPayload = token.substring(VERSION.length)
            val compressed = decodeBase64(encodedPayload)
            val data = zlibDecompress(compressed)
            val buf = LittleEndianBuffer(data)

            val signature = buf.readBytes()
            val bodyOffset = java.lang.Short.BYTES + signature.size
            if (bodyOffset >= data.size) return null
            val bodyBytes = data.copyOfRange(bodyOffset, data.size)

            val appId = buf.readString()
            val issueTs = buf.readInt()
            val expire = buf.readInt()
            val salt = buf.readInt()
            val servicesCount = buf.readShort()
            if (servicesCount < 1) return null

            val serviceType = buf.readShort()
            if (serviceType != SERVICE_TYPE_RTC) return null
            val privileges = buf.readIntMap()
            val channelName = buf.readString()
            val userAccount = buf.readString()

            val signatureValid = if (isValidHex32(appId) && isValidHex32(cleanCert)) {
                val signingKey = deriveSigningKey(cleanCert, issueTs, salt)
                val expectedSig = hmacSha256(signingKey, bodyBytes)
                MessageDigest.isEqual(signature, expectedSig)
            } else {
                false
            }

            ParsedRtcToken(
                version = VERSION,
                appId = appId,
                issueTs = issueTs,
                expire = expire,
                salt = salt,
                serviceType = serviceType,
                privileges = privileges,
                channelName = channelName,
                userAccount = userAccount,
                signatureValid = signatureValid
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun deriveSigningKey(appCertificate: String, issueTs: Int, salt: Int): ByteArray {
        val issueTsBytes = LittleEndianBuffer().putInt(issueTs).asBytes()
        val firstSign = hmacSha256(issueTsBytes, appCertificate.toByteArray(Charsets.UTF_8))
        val saltBytes = LittleEndianBuffer().putInt(salt).asBytes()
        return hmacSha256(saltBytes, firstSign)
    }

    private fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(message)
    }

    private fun zlibCompress(data: ByteArray): ByteArray {
        val deflater = Deflater()
        val out = ByteArrayOutputStream(data.size.coerceAtLeast(64))
        try {
            deflater.reset()
            deflater.setInput(data)
            deflater.finish()
            val chunk = ByteArray(data.size.coerceAtLeast(64))
            while (!deflater.finished()) {
                val count = deflater.deflate(chunk)
                if (count == 0 && deflater.needsInput()) break
                out.write(chunk, 0, count)
            }
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun zlibDecompress(data: ByteArray): ByteArray {
        val inflater = Inflater()
        val out = ByteArrayOutputStream(data.size.coerceAtLeast(64))
        try {
            inflater.setInput(data)
            val chunk = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(chunk)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    out.write(chunk, 0, count)
                }
            }
            return out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    private const val BASE64_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    internal fun encodeBase64(input: ByteArray): String {
        val sb = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i++].toInt() and 0xFF
            val hasB1 = i < input.size
            val b1 = if (hasB1) input[i++].toInt() and 0xFF else 0
            val hasB2 = i < input.size
            val b2 = if (hasB2) input[i++].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(BASE64_ALPHABET[(triple ushr 18) and 0x3F])
            sb.append(BASE64_ALPHABET[(triple ushr 12) and 0x3F])
            sb.append(if (hasB1) BASE64_ALPHABET[(triple ushr 6) and 0x3F] else '=')
            sb.append(if (hasB2) BASE64_ALPHABET[triple and 0x3F] else '=')
        }
        return sb.toString()
    }

    internal fun decodeBase64(input: String): ByteArray {
        val cleaned = input.filter { !it.isWhitespace() }
        if (cleaned.isEmpty() || cleaned.length % 4 != 0) {
            throw IllegalArgumentException("Invalid Base64 length")
        }
        val out = ByteArrayOutputStream((cleaned.length / 4) * 3)
        var i = 0
        while (i < cleaned.length) {
            val c0 = decodeChar(cleaned[i++])
            val c1 = decodeChar(cleaned[i++])
            val ch2 = cleaned[i++]
            val ch3 = cleaned[i++]
            val c2 = if (ch2 == '=') -1 else decodeChar(ch2)
            val c3 = if (ch3 == '=') -1 else decodeChar(ch3)

            out.write((c0 shl 2) or (c1 ushr 4))
            if (c2 >= 0) {
                out.write(((c1 and 0x0F) shl 4) or (c2 ushr 2))
            }
            if (c3 >= 0) {
                out.write(((c2 and 0x03) shl 6) or c3)
            }
        }
        return out.toByteArray()
    }

    private fun decodeChar(ch: Char): Int {
        val idx = BASE64_ALPHABET.indexOf(ch)
        if (idx < 0) throw IllegalArgumentException("Invalid Base64 char: $ch")
        return idx
    }

    private class LittleEndianBuffer {
        private var buffer: ByteBuffer

        constructor() {
            buffer = ByteBuffer.allocate(1024).order(ByteOrder.LITTLE_ENDIAN)
        }

        constructor(bytes: ByteArray) {
            buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        }

        private fun ensureCapacity(additional: Int) {
            val needed = buffer.position() + additional
            if (needed <= buffer.capacity()) return
            var newCapacity = buffer.capacity()
            while (newCapacity < needed) newCapacity *= 2
            val expanded = ByteBuffer.allocate(newCapacity).order(ByteOrder.LITTLE_ENDIAN)
            buffer.flip()
            expanded.put(buffer)
            buffer = expanded
        }

        fun putShort(v: Short): LittleEndianBuffer {
            ensureCapacity(2)
            buffer.putShort(v)
            return this
        }

        fun putInt(v: Int): LittleEndianBuffer {
            ensureCapacity(4)
            buffer.putInt(v)
            return this
        }

        fun putBytes(v: ByteArray): LittleEndianBuffer {
            putShort(v.size.toShort())
            ensureCapacity(v.size)
            buffer.put(v)
            return this
        }

        fun putRaw(v: ByteArray): LittleEndianBuffer {
            ensureCapacity(v.size)
            buffer.put(v)
            return this
        }

        fun putString(v: String): LittleEndianBuffer = putBytes(v.toByteArray(Charsets.UTF_8))

        fun putIntMap(map: TreeMap<Short, Int>): LittleEndianBuffer {
            putShort(map.size.toShort())
            for ((k, v) in map) {
                putShort(k)
                putInt(v)
            }
            return this
        }

        fun asBytes(): ByteArray {
            val out = ByteArray(buffer.position())
            buffer.rewind()
            buffer.get(out, 0, out.size)
            return out
        }

        fun readShort(): Short = buffer.getShort()

        fun readInt(): Int = buffer.getInt()

        fun readBytes(): ByteArray {
            val len = readShort().toInt() and 0xFFFF
            val out = ByteArray(len)
            buffer.get(out)
            return out
        }

        fun readString(): String = String(readBytes(), Charsets.UTF_8)

        fun readIntMap(): TreeMap<Short, Int> {
            val map = TreeMap<Short, Int>()
            val size = readShort().toInt() and 0xFFFF
            for (i in 0 until size) {
                val k = readShort()
                val v = readInt()
                map[k] = v
            }
            return map
        }
    }
}
