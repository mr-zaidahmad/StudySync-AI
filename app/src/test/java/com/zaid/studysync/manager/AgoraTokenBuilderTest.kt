package com.zaid.studysync.manager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgoraTokenBuilderTest {

    private val sampleAppId = "970CA35de60c44645bbae8a215061b33"
    private val sampleAppCert = "5CFd2fd1755d40ecb72977518be15d3b"

    @Test
    fun buildRtcTokenWithUserAccount_startsWith007AndRoundTripsValidSignature() {
        val channelName = "studyRoom42"
        val userAccount = "firebaseUid123456"
        val expire = 3600

        val token = AgoraTokenBuilder.buildRtcTokenWithUserAccount(
            appId = sampleAppId,
            appCertificate = sampleAppCert,
            channelName = channelName,
            userAccount = userAccount,
            expireSeconds = expire
        )

        assertTrue("Token must be non-blank", token.isNotBlank())
        assertTrue("Token must start with 007", token.startsWith("007"))

        val parsed = AgoraTokenBuilder.parseAndVerifyRtcToken(token, sampleAppCert)
        assertNotNull("Token must unpack cleanly", parsed)
        parsed!!
        assertEquals("007", parsed.version)
        assertEquals(sampleAppId, parsed.appId)
        assertEquals(expire, parsed.expire)
        assertTrue("Salt must be positive", parsed.salt in 1..99_999_999)
        assertEquals(AgoraTokenBuilder.SERVICE_TYPE_RTC, parsed.serviceType)
        assertEquals(channelName, parsed.channelName)
        assertEquals(userAccount, parsed.userAccount)
        assertEquals(expire, parsed.privileges[AgoraTokenBuilder.PRIVILEGE_JOIN_CHANNEL])
        assertEquals(expire, parsed.privileges[AgoraTokenBuilder.PRIVILEGE_PUBLISH_AUDIO_STREAM])
        assertEquals(expire, parsed.privileges[AgoraTokenBuilder.PRIVILEGE_PUBLISH_VIDEO_STREAM])
        assertEquals(expire, parsed.privileges[AgoraTokenBuilder.PRIVILEGE_PUBLISH_DATA_STREAM])
        assertTrue("HMAC signature must verify with correct certificate", parsed.signatureValid)
    }

    @Test
    fun parseAndVerifyRtcToken_rejectsWrongCertificate() {
        val token = AgoraTokenBuilder.buildRtcTokenWithUserAccount(
            appId = sampleAppId,
            appCertificate = sampleAppCert,
            channelName = "roomA",
            userAccount = "uidA",
            expireSeconds = 3600
        )

        val wrongCert = "00000000000000000000000000000000"
        val parsed = AgoraTokenBuilder.parseAndVerifyRtcToken(token, wrongCert)
        assertNotNull(parsed)
        assertFalse("Signature must fail with wrong certificate", parsed!!.signatureValid)
    }

    @Test
    fun parseAndVerifyRtcToken_matchesOfficialAgoraVector() {
        // Official expected Token007 vector from AgoraIO/Tools AccessToken2Test.java
        val officialToken =
            "007eJxTYBBbsMMnKq7p9Hf/HcIX5kce9b518kCiQgSr5Zrp4X1Tu6UUGCzNDZwdjU1TUs0Mkk1MzExMk5ISUy0SjQxNDcwMk4yN3b8IMEQwMTAwMoAwBIL4CgzmKeZGxmamqUmWFsYmFqbGluapxqnGaZYpJmYGSSkpiVwMRhYWRsYmhkbmxgDCaiTj"

        val parsed = AgoraTokenBuilder.parseAndVerifyRtcToken(officialToken, sampleAppCert)
        assertNotNull("Must parse official Agora 007 vector", parsed)
        parsed!!
        assertEquals(sampleAppId, parsed.appId)
        assertEquals(1111111, parsed.issueTs)
        assertEquals(600, parsed.expire)
        assertEquals(1, parsed.salt)
        assertEquals("7d72365eb983485397e3e3f9d460bdda", parsed.channelName)
        assertEquals("2882341273", parsed.userAccount)
        assertEquals(600, parsed.privileges[AgoraTokenBuilder.PRIVILEGE_JOIN_CHANNEL])
        assertTrue("Signature must match official Agora HMAC-SHA256 vector", parsed.signatureValid)
    }

    @Test
    fun buildRtcTokenWithUserAccount_returnsEmptyForInvalidCredentials() {
        val invalidToken = AgoraTokenBuilder.buildRtcTokenWithUserAccount(
            appId = "short-id",
            appCertificate = sampleAppCert,
            channelName = "roomA",
            userAccount = "uidA"
        )
        assertEquals("", invalidToken)
    }
}
