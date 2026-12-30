package com.zaid.studysync.manager

import android.content.Context
import android.util.Log
import com.zaid.studysync.BuildConfig
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.UserInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

sealed class VoiceConnectionState {
    object Disconnected : VoiceConnectionState()
    object Connecting : VoiceConnectionState()
    object Connected : VoiceConnectionState()
    data class Reconnecting(val reason: String = "Reconnecting audio...") : VoiceConnectionState()
    data class Error(val message: String) : VoiceConnectionState()
}

class AgoraVoiceManager(context: Context) {

    companion object {
        private const val TAG = "AgoraVoiceManager"
        private const val TOKEN_EXPIRE_SECONDS = 3600
        private val sdkLifecycleLock = Any()
        private const val SPEAKING_VOLUME_THRESHOLD = 15
    }

    private val appContext = context.applicationContext
    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isDestroyed = AtomicBoolean(false)

    @Volatile
    private var rtcEngine: RtcEngine? = null

    @Volatile
    private var currentAppId: String = ""

    @Volatile
    private var currentAppCertificate: String = ""

    @Volatile
    private var currentChannelName: String = ""

    @Volatile
    private var currentFirebaseUid: String = ""

    @Volatile
    private var userInitiatedLeave: Boolean = false

    private val uidToFirebaseUid = ConcurrentHashMap<Int, String>()
    private val joinedRemoteNumericUids = ConcurrentHashMap.newKeySet<Int>()
    private val mutedRemoteNumericUids = ConcurrentHashMap.newKeySet<Int>()

    private val _connectionState = MutableStateFlow<VoiceConnectionState>(VoiceConnectionState.Disconnected)
    val connectionState: StateFlow<VoiceConnectionState> = _connectionState

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted

    private val _isSpeakerOn = MutableStateFlow(true)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn

    private val _isRemoteAudioMuted = MutableStateFlow(false)
    val isRemoteAudioMuted: StateFlow<Boolean> = _isRemoteAudioMuted

    private val _connectedMemberIds = MutableStateFlow<Set<String>>(emptySet())
    val connectedMemberIds: StateFlow<Set<String>> = _connectedMemberIds

    private val _speakingMemberIds = MutableStateFlow<Set<String>>(emptySet())
    val speakingMemberIds: StateFlow<Set<String>> = _speakingMemberIds

    private val _mutedMemberIds = MutableStateFlow<Set<String>>(emptySet())
    val mutedMemberIds: StateFlow<Set<String>> = _mutedMemberIds

    private val rtcEventHandler = object : IRtcEngineEventHandler() {

        override fun onLocalUserRegistered(uid: Int, userAccount: String?) {
            if (!userAccount.isNullOrBlank()) {
                uidToFirebaseUid[uid] = userAccount
                recomputeMemberSets()
            }
        }

        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            if (isDestroyed.get() || userInitiatedLeave) return
            Log.d(TAG, "onJoinChannelSuccess channel=$channel uid=$uid")
            val localUid = currentFirebaseUid
            if (localUid.isNotBlank()) {
                uidToFirebaseUid[uid] = localUid
            }
            _connectionState.value = VoiceConnectionState.Connected
            recomputeMemberSets()

            val engine = rtcEngine
            if (engine != null) {
                engine.muteLocalAudioStream(_isMuted.value)
                engine.setEnableSpeakerphone(_isSpeakerOn.value)
                engine.muteAllRemoteAudioStreams(_isRemoteAudioMuted.value)
            }
        }

        override fun onRejoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            if (isDestroyed.get() || userInitiatedLeave) return
            val localUid = currentFirebaseUid
            if (localUid.isNotBlank()) {
                uidToFirebaseUid[uid] = localUid
            }
            _connectionState.value = VoiceConnectionState.Connected
            recomputeMemberSets()
        }

        override fun onTokenPrivilegeWillExpire(token: String?) {
            if (isDestroyed.get() || userInitiatedLeave) return
            Log.d(TAG, "onTokenPrivilegeWillExpire -> renewing token")
            renewCurrentChannelToken(isRequestToken = false)
        }

        override fun onRequestToken() {
            if (isDestroyed.get() || userInitiatedLeave) return
            Log.d(TAG, "onRequestToken -> renewing token")
            renewCurrentChannelToken(isRequestToken = true)
        }

        override fun onUserJoined(uid: Int, elapsed: Int) {
            if (isDestroyed.get()) return
            joinedRemoteNumericUids.add(uid)

            val engine = rtcEngine
            if (engine != null && !uidToFirebaseUid.containsKey(uid)) {
                val info = UserInfo()
                val res = engine.getUserInfoByUid(uid, info)
                if (res == 0 && !info.userAccount.isNullOrBlank()) {
                    uidToFirebaseUid[uid] = info.userAccount
                }
            }
            recomputeMemberSets()
        }

        override fun onUserInfoUpdated(uid: Int, userInfo: UserInfo?) {
            if (isDestroyed.get()) return
            val account = userInfo?.userAccount
            if (!account.isNullOrBlank()) {
                uidToFirebaseUid[uid] = account
                recomputeMemberSets()
            }
        }

        override fun onUserOffline(uid: Int, reason: Int) {
            joinedRemoteNumericUids.remove(uid)
            mutedRemoteNumericUids.remove(uid)
            val resolvedAccount = uidToFirebaseUid[uid]
            if (!resolvedAccount.isNullOrBlank()) {
                _speakingMemberIds.value = _speakingMemberIds.value - resolvedAccount
            }
            recomputeMemberSets()
        }

        override fun onUserMuteAudio(uid: Int, muted: Boolean) {
            if (muted) {
                mutedRemoteNumericUids.add(uid)
                val resolvedAccount = uidToFirebaseUid[uid]
                if (!resolvedAccount.isNullOrBlank()) {
                    _speakingMemberIds.value = _speakingMemberIds.value - resolvedAccount
                }
            } else {
                mutedRemoteNumericUids.remove(uid)
            }
            recomputeMemberSets()
        }

        override fun onAudioVolumeIndication(
            speakers: Array<out AudioVolumeInfo>?,
            totalVolume: Int
        ) {
            if (isDestroyed.get() || _connectionState.value !is VoiceConnectionState.Connected) {
                _speakingMemberIds.value = emptySet()
                return
            }

            if (speakers == null) {
                _speakingMemberIds.value = emptySet()
                return
            }

            val mutedSet = _mutedMemberIds.value
            val activeSpeakers = HashSet<String>()
            for (speaker in speakers) {
                if (speaker.volume > SPEAKING_VOLUME_THRESHOLD) {
                    val resolvedUid = if (speaker.uid == 0) {
                        if (_isMuted.value) null else currentFirebaseUid.takeIf { it.isNotBlank() }
                    } else {
                        uidToFirebaseUid[speaker.uid]
                    }
                    if (!resolvedUid.isNullOrBlank() && !mutedSet.contains(resolvedUid)) {
                        activeSpeakers.add(resolvedUid)
                    }
                }
            }
            _speakingMemberIds.value = activeSpeakers
        }

        override fun onLeaveChannel(stats: RtcStats?) {
            if (!isDestroyed.get() && userInitiatedLeave) {
                _connectionState.value = VoiceConnectionState.Disconnected
            }
        }

        override fun onConnectionInterrupted() {
            if (isDestroyed.get() || userInitiatedLeave) return
            if (_connectionState.value is VoiceConnectionState.Connected ||
                _connectionState.value is VoiceConnectionState.Connecting
            ) {
                _connectionState.value = VoiceConnectionState.Reconnecting("Connection interrupted. Reconnecting...")
            }
        }

        override fun onConnectionLost() {
            if (isDestroyed.get() || userInitiatedLeave) return
            Log.e(TAG, "onConnectionLost")
            _speakingMemberIds.value = emptySet()
            _connectionState.value =
                VoiceConnectionState.Error("Voice connection lost. Check your internet connection.")
        }

        override fun onConnectionStateChanged(state: Int, reason: Int) {
            if (isDestroyed.get()) return
            Log.d(TAG, "onConnectionStateChanged state=$state reason=$reason")
            when (state) {
                Constants.CONNECTION_STATE_CONNECTING -> {
                    if (!userInitiatedLeave) {
                        _connectionState.value = VoiceConnectionState.Connecting
                    }
                }
                Constants.CONNECTION_STATE_CONNECTED -> {
                    if (!userInitiatedLeave) {
                        _connectionState.value = VoiceConnectionState.Connected
                    }
                }
                Constants.CONNECTION_STATE_RECONNECTING -> {
                    if (!userInitiatedLeave) {
                        _connectionState.value =
                            VoiceConnectionState.Reconnecting("Reconnecting voice audio...")
                    }
                }
                Constants.CONNECTION_STATE_FAILED -> {
                    _speakingMemberIds.value = emptySet()
                    if (!userInitiatedLeave) {
                        Log.e(TAG, "onConnectionStateChanged FAILED reason=$reason")
                        _connectionState.value =
                            VoiceConnectionState.Error(mapConnectionFailedReason(reason))
                    }
                }
                Constants.CONNECTION_STATE_DISCONNECTED -> {
                    _speakingMemberIds.value = emptySet()
                    if (userInitiatedLeave) {
                        _connectionState.value = VoiceConnectionState.Disconnected
                    }
                }
            }
        }

        override fun onError(err: Int) {
            if (isDestroyed.get()) return
            Log.e(TAG, "onError code=$err")
            val code = abs(err)
            if (code == Constants.ERR_JOIN_CHANNEL_REJECTED &&
                (_connectionState.value is VoiceConnectionState.Connected ||
                    _connectionState.value is VoiceConnectionState.Connecting)
            ) {
                return
            }
            _speakingMemberIds.value = emptySet()
            _connectionState.value = VoiceConnectionState.Error(mapAgoraErrorCode(err))
        }
    }

    fun isVoiceActive(): Boolean {
        return when (_connectionState.value) {
            is VoiceConnectionState.Connecting,
            is VoiceConnectionState.Connected,
            is VoiceConnectionState.Reconnecting -> true
            else -> false
        }
    }

    fun joinChannel(roomId: String, firebaseUid: String) {
        if (isDestroyed.get()) return

        val appId = BuildConfig.AGORA_APP_ID.trim()
        val appCert = BuildConfig.AGORA_APP_CERTIFICATE.trim()

        if (!AgoraTokenBuilder.isValidHex32(appId)) {
            _connectionState.value = VoiceConnectionState.Error(
                "Invalid or missing AGORA_APP_ID in local.properties (must be 32 hex chars)."
            )
            return
        }

        if (appCert.isNotBlank() && !AgoraTokenBuilder.isValidHex32(appCert)) {
            _connectionState.value = VoiceConnectionState.Error(
                "Invalid AGORA_APP_CERTIFICATE in local.properties (must be 32 hex chars)."
            )
            return
        }

        if (roomId.isBlank() || firebaseUid.isBlank()) {
            _connectionState.value = VoiceConnectionState.Error("Cannot join voice without an active room session.")
            return
        }

        // Prevent Agora duplicate join error -17
        val activeState = _connectionState.value
        val alreadyActiveSameRoom = (activeState is VoiceConnectionState.Connecting ||
            activeState is VoiceConnectionState.Connected ||
            activeState is VoiceConnectionState.Reconnecting) && currentChannelName == roomId
        if (alreadyActiveSameRoom) {
            return
        }

        val switchingChannel = currentChannelName.isNotBlank() && currentChannelName != roomId
        currentAppId = appId
        currentAppCertificate = appCert
        currentChannelName = roomId
        currentFirebaseUid = firebaseUid
        userInitiatedLeave = false
        joinedRemoteNumericUids.clear()
        mutedRemoteNumericUids.clear()
        _isMuted.value = false
        _isSpeakerOn.value = true
        _isRemoteAudioMuted.value = false
        _speakingMemberIds.value = emptySet()
        _mutedMemberIds.value = emptySet()
        _connectedMemberIds.value = emptySet()
        _connectionState.value = VoiceConnectionState.Connecting

        workerScope.launch {
            synchronized(sdkLifecycleLock) {
                if (isDestroyed.get()) return@launch

                val engine = ensureEngineLocked(appId)
                if (engine == null) {
                    _connectionState.value = VoiceConnectionState.Error(
                        "Failed to initialize voice engine. Please check your Agora App ID."
                    )
                    return@launch
                }

                if (switchingChannel) {
                    engine.leaveChannel()
                }

                val token: String? = if (appCert.isNotBlank()) {
                    val generated = AgoraTokenBuilder.buildRtcTokenWithUserAccount(
                        appId = appId,
                        appCertificate = appCert,
                        channelName = roomId,
                        userAccount = firebaseUid,
                        expireSeconds = TOKEN_EXPIRE_SECONDS
                    )
                    if (generated.isBlank()) {
                        Log.e(TAG, "AgoraTokenBuilder returned blank token for channel=$roomId")
                        _connectionState.value = VoiceConnectionState.Error(
                            "Could not generate Agora RTC token. Check AGORA_APP_ID and AGORA_APP_CERTIFICATE."
                        )
                        return@launch
                    }
                    generated
                } else {
                    null
                }

                val options = ChannelMediaOptions().apply {
                    channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                    clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
                    autoSubscribeAudio = true
                    publishMicrophoneTrack = true
                }

                val result = try {
                    engine.joinChannelWithUserAccount(token, roomId, firebaseUid, options)
                } catch (e: SecurityException) {
                    Log.e(TAG, "joinChannelWithUserAccount SecurityException", e)
                    _connectionState.value = VoiceConnectionState.Error(
                        "Microphone permission is required for voice calls."
                    )
                    return@launch
                } catch (e: Exception) {
                    Log.e(TAG, "joinChannelWithUserAccount Exception", e)
                    _connectionState.value = VoiceConnectionState.Error(
                        e.message ?: "Unable to join voice channel."
                    )
                    return@launch
                }

                if (result != 0) {
                    val absCode = abs(result)
                    if (absCode == Constants.ERR_JOIN_CHANNEL_REJECTED) {
                        Log.w(TAG, "joinChannelWithUserAccount returned -17 (already in channel)")
                        return@launch
                    }
                    Log.e(TAG, "joinChannelWithUserAccount failed with code=$result")
                    currentChannelName = ""
                    _connectionState.value = VoiceConnectionState.Error(mapAgoraErrorCode(result))
                }
            }
        }
    }

    private fun renewCurrentChannelToken(isRequestToken: Boolean) {
        val appId = currentAppId
        val appCert = currentAppCertificate
        val channel = currentChannelName
        val uid = currentFirebaseUid

        if (appCert.isBlank()) {
            if (isRequestToken) {
                Log.e(TAG, "onRequestToken triggered while AGORA_APP_CERTIFICATE is blank")
                _connectionState.value = VoiceConnectionState.Error(
                    "Agora token authentication required. Add AGORA_APP_CERTIFICATE to local.properties and rebuild (Error 110)."
                )
            }
            return
        }

        if (!AgoraTokenBuilder.isValidHex32(appId) || !AgoraTokenBuilder.isValidHex32(appCert) ||
            channel.isBlank() || uid.isBlank()
        ) {
            return
        }

        workerScope.launch {
            synchronized(sdkLifecycleLock) {
                if (isDestroyed.get() || userInitiatedLeave) return@launch
                val newToken = AgoraTokenBuilder.buildRtcTokenWithUserAccount(
                    appId = appId,
                    appCertificate = appCert,
                    channelName = channel,
                    userAccount = uid,
                    expireSeconds = TOKEN_EXPIRE_SECONDS
                )
                if (newToken.isNotBlank()) {
                    val res = rtcEngine?.renewToken(newToken)
                    Log.d(TAG, "renewToken result=$res")
                }
            }
        }
    }

    fun toggleMute(): Boolean {
        val nextMuted = !_isMuted.value
        setMuted(nextMuted)
        return nextMuted
    }

    fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        if (muted && currentFirebaseUid.isNotBlank()) {
            _speakingMemberIds.value = _speakingMemberIds.value - currentFirebaseUid
        }
        recomputeMemberSets()
        workerScope.launch {
            synchronized(sdkLifecycleLock) {
                rtcEngine?.muteLocalAudioStream(muted)
            }
        }
    }

    fun toggleSpeaker(): Boolean {
        val nextSpeaker = !_isSpeakerOn.value
        setSpeakerOn(nextSpeaker)
        return nextSpeaker
    }

    fun setSpeakerOn(enabled: Boolean) {
        _isSpeakerOn.value = enabled
        workerScope.launch {
            synchronized(sdkLifecycleLock) {
                rtcEngine?.setEnableSpeakerphone(enabled)
            }
        }
    }

    fun toggleRemoteAudioMute(): Boolean {
        val nextMuted = !_isRemoteAudioMuted.value
        _isRemoteAudioMuted.value = nextMuted
        workerScope.launch {
            synchronized(sdkLifecycleLock) {
                rtcEngine?.muteAllRemoteAudioStreams(nextMuted)
            }
        }
        return nextMuted
    }

    fun leaveChannel() {
        userInitiatedLeave = true
        currentChannelName = ""
        joinedRemoteNumericUids.clear()
        mutedRemoteNumericUids.clear()
        _isMuted.value = false
        _isSpeakerOn.value = true
        _isRemoteAudioMuted.value = false
        _connectedMemberIds.value = emptySet()
        _speakingMemberIds.value = emptySet()
        _mutedMemberIds.value = emptySet()
        _connectionState.value = VoiceConnectionState.Disconnected

        workerScope.launch {
            synchronized(sdkLifecycleLock) {
                try {
                    rtcEngine?.leaveChannel()
                } catch (_: Exception) {
                    // Ignore cleanup errors
                }
            }
        }
    }

    fun destroy() {
        if (!isDestroyed.compareAndSet(false, true)) return
        userInitiatedLeave = true
        currentChannelName = ""
        joinedRemoteNumericUids.clear()
        mutedRemoteNumericUids.clear()
        _isMuted.value = false
        _isSpeakerOn.value = true
        _isRemoteAudioMuted.value = false
        _connectedMemberIds.value = emptySet()
        _speakingMemberIds.value = emptySet()
        _mutedMemberIds.value = emptySet()
        _connectionState.value = VoiceConnectionState.Disconnected

        workerScope.launch {
            synchronized(sdkLifecycleLock) {
                try {
                    rtcEngine?.leaveChannel()
                } catch (_: Exception) {
                    // Ignore cleanup errors
                }
                rtcEngine = null
                try {
                    RtcEngine.destroy()
                } catch (_: Exception) {
                    // Ignore destroy errors
                }
            }
        }
    }

    private fun ensureEngineLocked(appId: String): RtcEngine? {
        rtcEngine?.let { return it }
        return try {
            val config = RtcEngineConfig().apply {
                mContext = appContext
                mAppId = appId
                mEventHandler = rtcEventHandler
            }
            val created = RtcEngine.create(config)
            created.enableAudio()
            created.setChannelProfile(Constants.CHANNEL_PROFILE_COMMUNICATION)
            created.setDefaultAudioRoutetoSpeakerphone(true)
            created.enableAudioVolumeIndication(250, 3, true)
            rtcEngine = created
            created
        } catch (e: Exception) {
            Log.e(TAG, "RtcEngine.create failed", e)
            null
        }
    }

    private fun recomputeMemberSets() {
        val state = _connectionState.value
        val isLocallyJoined = !userInitiatedLeave &&
            (state is VoiceConnectionState.Connected || state is VoiceConnectionState.Reconnecting)

        val connected = HashSet<String>()
        if (isLocallyJoined && currentFirebaseUid.isNotBlank()) {
            connected.add(currentFirebaseUid)
        }
        for (remoteUid in joinedRemoteNumericUids) {
            val account = uidToFirebaseUid[remoteUid]
            if (!account.isNullOrBlank()) {
                connected.add(account)
            }
        }
        _connectedMemberIds.value = connected

        val muted = HashSet<String>()
        if (_isMuted.value && currentFirebaseUid.isNotBlank()) {
            muted.add(currentFirebaseUid)
        }
        for (mutedRemoteUid in mutedRemoteNumericUids) {
            val account = uidToFirebaseUid[mutedRemoteUid]
            if (!account.isNullOrBlank()) {
                muted.add(account)
            }
        }
        _mutedMemberIds.value = muted
    }

    private fun mapAgoraErrorCode(rawErr: Int): String {
        val absCode = abs(rawErr)
        val hasCertificate = BuildConfig.AGORA_APP_CERTIFICATE.trim().isNotBlank()
        val detail = when (absCode) {
            Constants.ERR_INVALID_APP_ID ->
                "Invalid Agora App ID. Verify AGORA_APP_ID in local.properties."
            Constants.ERR_INVALID_CHANNEL_NAME ->
                "Invalid voice channel name."
            Constants.ERR_TOKEN_EXPIRED,
            Constants.ERR_INVALID_TOKEN ->
                if (hasCertificate) {
                    "Agora token authentication failed. Check that AGORA_APP_ID and AGORA_APP_CERTIFICATE in local.properties match your Agora Console project."
                } else {
                    "Agora project requires token authentication. Add AGORA_APP_CERTIFICATE to local.properties and rebuild."
                }
            Constants.ERR_NOT_INITIALIZED ->
                "Voice engine could not be initialized."
            Constants.ERR_NO_PERMISSION ->
                "Microphone permission is required for voice calls."
            Constants.ERR_JOIN_CHANNEL_REJECTED ->
                "Voice call request was rejected while reconnecting."
            else ->
                if (hasCertificate) {
                    "Voice connection failed. Check your internet connection, AGORA_APP_ID, and AGORA_APP_CERTIFICATE."
                } else {
                    "Voice connection failed. Check your internet connection or AGORA_APP_ID / AGORA_APP_CERTIFICATE settings."
                }
        }
        return "$detail (Error $rawErr)"
    }

    private fun mapConnectionFailedReason(reason: Int): String {
        val hasCertificate = BuildConfig.AGORA_APP_CERTIFICATE.trim().isNotBlank()
        val detail = when (reason) {
            Constants.CONNECTION_CHANGED_INVALID_APP_ID ->
                "Invalid Agora App ID. Check AGORA_APP_ID in local.properties."
            Constants.CONNECTION_CHANGED_TOKEN_EXPIRED,
            Constants.CONNECTION_CHANGED_INVALID_TOKEN,
            Constants.CONNECTION_CHANGED_REJECTED_BY_SERVER ->
                if (hasCertificate) {
                    "Agora rejected authentication. Verify AGORA_APP_ID and AGORA_APP_CERTIFICATE in local.properties match your Agora Console project."
                } else {
                    "Agora rejected connection without a token. Add AGORA_APP_CERTIFICATE to local.properties and rebuild."
                }
            else ->
                "Voice connection lost. Check your internet connection."
        }
        return "$detail (Error $reason)"
    }
}
