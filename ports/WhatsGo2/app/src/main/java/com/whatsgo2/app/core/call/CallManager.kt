package com.whatsgo2.app.core.call

import com.whatsgo2.app.R

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.whatsgo2.app.core.ChatSession
import com.whatsgo2.app.core.LoginEvent
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.session.getSession
import com.whatsgo2.app.core.db.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import com.whatsgo2.app.core.db.CallLogEntity
import com.whatsgo2.app.core.db.CallOutcome

object CallManager {
    private const val TAG = "CallManager"
    private const val NO_ANSWER_TIMEOUT_MS = 45_000L
    private const val UPGRADE_TIMEOUT_MS = 30_000L
    private const val REACTION_LIFETIME_MS = 3_000L
    /** Matches the engine's stale-offer cutoff: older offers are missed calls, not voice chats. */
    private const val LATE_OFFER_SEC = 60L
    /** Offers older than this (long offline) go in the log without a notification. */
    private const val MISSED_NOTIFY_MAX_AGE_SEC = 6 * 60 * 60L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow<CallUiState?>(null)
    val state: StateFlow<CallUiState?> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<CallMessage>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val messages: SharedFlow<CallMessage> = _messages.asSharedFlow()
    private fun notice(text: String) { _messages.tryEmit(CallMessage.Notice(text)) }

    fun isCurrentCall(id: String): Boolean = _state.value?.let { it.callId == id && !it.isTerminal } == true

    private lateinit var appContext: Context
    private var session: ChatSession? = null
    private var tonesJob: Job? = null
    private var timeoutJob: Job? = null
    private var dismissJob: Job? = null
    private var routerJob: Job? = null
    private var upgradeJob: Job? = null
    private var router: CallAudioRouter? = null
    private var proximity: ProximityController? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private var token = 0L
    private var netLost = false
    private var phaseReconnecting = false
    private var timedOutNoAnswer = false
    private var videoNegotiated = false      // both sides can already send video (no StartVideo needed)
    private var reactionSeq = 0L
    // for the call log row written when the call finishes
    private var callStartedAt = 0L
    private var prefsJob: Job? = null
    private var voicemailJob: Job? = null
    private var taker: VoicemailTaker? = null
    private var recorder: CallRecorder? = null
    private var recorderIsVoicemail = false
    private var callGroupJid: String? = null
    private var callIsGroupOffer = false
    private val pendingOutgoingEvents = ArrayList<LoginEvent>()

    @Synchronized
    fun attach(context: Context, session: ChatSession = getSession(context)) {
        appContext = context.applicationContext
        if (this.session === session && tonesJob?.isActive == true) return
        this.session = session
        tonesJob?.cancel()
        tonesJob = scope.launch { _state.collect { CallTones.onState(appContext, it) } }
        prefsJob?.cancel()
        val repo = com.whatsgo2.app.data.SettingsRepository(appContext)
        prefsJob = scope.launch {
            launch { repo.observeBoolean(com.whatsgo2.app.core.CALL_RING_KEY, true).collect { com.whatsgo2.app.core.CallPrefs.ring = it } }
            launch { repo.observeBoolean(com.whatsgo2.app.core.CALL_VIBRATE_KEY, true).collect { com.whatsgo2.app.core.CallPrefs.vibrate = it } }
            launch { repo.observeBoolean(com.whatsgo2.app.core.CALL_FULL_SCREEN_KEY, true).collect { com.whatsgo2.app.core.CallPrefs.fullScreen = it } }
            launch {
                combine(
                    repo.observeString(com.whatsgo2.app.core.CALL_REJECT_MODE_KEY, com.whatsgo2.app.core.CALL_RULE_OFF),
                    repo.observeStringSet(com.whatsgo2.app.core.CALL_REJECT_USERS_KEY)
                ) { m, u -> com.whatsgo2.app.core.CallRule(m, u) }.collect { com.whatsgo2.app.core.CallPrefs.reject = it }
            }
            launch {
                combine(
                    repo.observeString(com.whatsgo2.app.core.CALL_BUSY_MODE_KEY, com.whatsgo2.app.core.CALL_RULE_OFF),
                    repo.observeStringSet(com.whatsgo2.app.core.CALL_BUSY_USERS_KEY)
                ) { m, u -> com.whatsgo2.app.core.CallRule(m, u) }.collect { com.whatsgo2.app.core.CallPrefs.busy = it }
            }
            launch { repo.observeBoolean(com.whatsgo2.app.core.CALL_MISSED_ALERT_KEY, true).collect { com.whatsgo2.app.core.CallPrefs.missedAlert = it } }
            launch {
                combine(
                    repo.observeString(com.whatsgo2.app.core.CALL_VM_MODE_KEY, com.whatsgo2.app.core.CALL_RULE_OFF),
                    repo.observeStringSet(com.whatsgo2.app.core.CALL_VM_USERS_KEY)
                ) { m, u -> com.whatsgo2.app.core.CallRule(m, u) }.collect { com.whatsgo2.app.core.CallPrefs.voicemail = it }
            }
            launch { repo.observeString(com.whatsgo2.app.core.CALL_VM_DELAY_KEY, "20").collect { com.whatsgo2.app.core.CallPrefs.voicemailDelaySec = it.toIntOrNull() ?: 20 } }
            launch { repo.observeString(com.whatsgo2.app.core.CALL_VM_RECORD_KEY, com.whatsgo2.app.core.CALL_VM_RECORD_BEEP).collect { com.whatsgo2.app.core.CallPrefs.voicemailRecordFromAnswer = it == com.whatsgo2.app.core.CALL_VM_RECORD_ANSWER } }
            launch { repo.observeBoolean(com.whatsgo2.app.core.CALL_VM_GREETING_REC_KEY, true).collect { com.whatsgo2.app.core.CallPrefs.voicemailRecordGreeting = it } }
            launch { repo.observeBoolean(com.whatsgo2.app.core.CALL_VM_BEEP_KEY, true).collect { com.whatsgo2.app.core.CallPrefs.voicemailBeep = it } }
            launch {
                combine(
                    repo.observeBoolean(com.whatsgo2.app.core.CALLS_ENABLED_KEY, false),
                    repo.observeString(com.whatsgo2.app.core.CALL_VM_MODE_KEY, com.whatsgo2.app.core.CALL_RULE_OFF)
                ) { calls, vm -> calls || vm != com.whatsgo2.app.core.CALL_RULE_OFF }
                    .distinctUntilChanged()
                    .withIndex()
                    .collect { (i, needed) -> if (needed) com.whatsgo2.app.push.PushSetup.enableForCalls(appContext, userAction = i > 0) }
            }
            launch { repo.observeString(com.whatsgo2.app.core.CALL_VM_MAX_KEY, "60").collect { com.whatsgo2.app.core.CallPrefs.voicemailMaxSec = it.toIntOrNull() ?: 60 } }
        }
    }

    // ---------------------------------------------------------------- user actions

    fun startOutgoing(context: Context, jid: String, name: String, avatarPath: String?, isVideo: Boolean) {
        attach(context)
        val sess = session ?: return
        val cur = _state.value
        if (cur != null && !cur.isTerminal) { update { it.copy(expanded = true) }; return }
        if (!sess.callsEnabled) { notice(appContext.getString(R.string.ui_calls_are_off)); return }
        if (!hasMic()) { notice(appContext.getString(R.string.ui_microphone_permission_is_required_to_place)); return }

        beginCall()
        videoNegotiated = isVideo
        _state.value = CallUiState(
            callId = null, peerJid = jid, displayName = name, avatarPath = avatarPath,
            direction = CallDirection.OUTGOING, isVideo = isVideo, stage = CallStage.CALLING
        )
        ensureService()
        startNoAnswerTimer()

        val t = token
        scope.launch {
            val sharp = runCatching { withContext(Dispatchers.IO) { sess.qualityAvatar(jid) } }.getOrNull()
            if (sharp != null && t == token) update { it.copy(avatarPath = sharp) }
        }
        scope.launch {
            val id = withContext(Dispatchers.IO) { sess.initiateCall(jid, isVideo) }
            if (t != token) {
                if (id != null) withContext(Dispatchers.IO) { sess.hangupCall(id) }
                return@launch
            }
            if (id == null) { finish(CallStage.FAILED, "initiate_failed"); return@launch }
            update { it.copy(callId = id) }
            val pending = pendingOutgoingEvents.toList()
            pendingOutgoingEvents.clear()
            pending.filter { eventCallId(it) == id }.forEach(::onEvent)
            if (_state.value?.callId == id && _state.value?.isTerminal == false) startAudio(id)
        }
    }

    fun accept() {
        val s = _state.value ?: return
        val id = s.callId ?: return
        val sess = session ?: return
        if (s.stage != CallStage.INCOMING) return
        voicemailJob?.cancel()
        if (!hasMic()) { update { it.copy(needsMicPermission = true, expanded = true) }; return }
        val transition = CallStateMachine.action(s, CallStateMachine.Action.Accept) ?: return
        _state.value = transition.state
        val t = token
        scope.launch {
            val ok = withContext(Dispatchers.IO) { sess.answerCall(id) }
            if (t != token) return@launch
            if (!ok) { finish(CallStage.FAILED, "answer_failed"); return@launch }
            startAudio(id)
        }
    }

    /** Microphone is required; camera is optional (the call just starts with your camera off). */
    fun onMicPermissionResult(granted: Boolean) {
        update { it.copy(needsMicPermission = false) }
        if (!granted) notice(appContext.getString(R.string.ui_microphone_access_is_needed_to_answer))
        else if (_state.value?.voicemail == true) takeOver()
        else accept()
    }

    fun onCameraPermissionResult(granted: Boolean) {
        update { it.copy(needsCameraPermission = false) }
        if (granted) startLocalVideo() else notice(appContext.getString(R.string.ui_camera_access_is_needed_for_video))
    }

    fun reject() {
        val s = _state.value ?: return
        if (s.stage != CallStage.INCOMING) { hangup(); return }
        voicemailJob?.cancel()
        val transition = CallStateMachine.action(s, CallStateMachine.Action.Reject) ?: return
        val id = s.callId
        val sess = session
        if (id != null && sess != null) scope.launch(Dispatchers.IO) { sess.rejectCall(id) }
        transition.effects.filterIsInstance<CallStateMachine.Effect.Finish>().forEach { finish(it.stage, it.reason) }
    }

    fun hangup() {
        val s = _state.value ?: return
        if (s.isTerminal) return
        if (s.stage == CallStage.INCOMING) { reject(); return }
        val transition = CallStateMachine.action(s, CallStateMachine.Action.Hangup(timedOutNoAnswer)) ?: return
        val id = s.callId
        val sess = session
        if (id != null && sess != null) scope.launch(Dispatchers.IO) { sess.hangupCall(id) }
        transition.effects.filterIsInstance<CallStateMachine.Effect.Finish>().forEach { finish(it.stage, it.reason) }
    }

    fun toggleMute() {
        val s = _state.value ?: return
        val transition = CallStateMachine.action(s, CallStateMachine.Action.ToggleMute) ?: return
        _state.value = transition.state
        transition.effects.filterIsInstance<CallStateMachine.Effect.SetMuted>().forEach {
            CallAudioBridge.setMuted(it.muted)
        }
    }

    fun selectRoute(route: AudioRoute) { router?.select(route) }
    fun expand() = update { it.copy(expanded = true) }
    fun minimize() = update { if (it.isTerminal) it else it.copy(expanded = false) }

    fun dismiss() {
        dismissJob?.cancel()
        val s = _state.value
        if (s != null && s.isTerminal) _state.value = null
    }

    fun minimizeOrDismiss() {
        val s = _state.value ?: return
        if (s.isTerminal) dismiss() else minimize()
    }

    fun callAgain() {
        val s = _state.value ?: return
        if (!s.isTerminal) return
        startOutgoing(appContext, s.peerJid, s.displayName, s.avatarPath, s.isVideo)
    }

    // ---------------------------------------------------------------- video

    fun toggleCamera() {
        val s = _state.value ?: return
        if (s.stage != CallStage.ACTIVE) return
        if (s.localVideoOn) stopLocalVideo() else startLocalVideo()
    }

    private fun startLocalVideo() {
        val s = _state.value ?: return
        val id = s.callId ?: return
        val sess = session ?: return
        if (s.stage != CallStage.ACTIVE) return
        if (!hasCamera()) { update { it.copy(needsCameraPermission = true, expanded = true) }; return }

        val needUpgrade = !videoNegotiated
        update {
            it.copy(
                localVideoOn = true, needsCameraPermission = false, isVideo = true,
                videoRequest = if (needUpgrade) VideoRequest.OUTGOING else it.videoRequest
            )
        }
        CallVideoBridge.setCallbacks(
            sink = { au, ms -> sendVideoFrame(au, ms) },
            onOrientation = { q -> onLocalOrientation(q) }
        )
        scope.launch(Dispatchers.IO) {
            if (needUpgrade) sess.startCallVideo(id) else sess.setCallVideoEnabled(id, true)
        }
        if (needUpgrade) {
            upgradeJob?.cancel()
            upgradeJob = scope.launch {
                delay(UPGRADE_TIMEOUT_MS)
                update { if (it.videoRequest == VideoRequest.OUTGOING) it.copy(videoRequest = VideoRequest.NONE) else it }
            }
        }
        preferSpeaker()
        syncProximity()
    }

    private fun stopLocalVideo() {
        val s = _state.value ?: return
        val id = s.callId
        val sess = session
        update {
            it.copy(localVideoOn = false,
                videoRequest = if (it.videoRequest == VideoRequest.OUTGOING) VideoRequest.NONE else it.videoRequest)
        }
        if (id != null && sess != null) scope.launch(Dispatchers.IO) { sess.stopCallVideo(id) }
        syncProximity()
    }

    fun switchCamera() = update { it.copy(frontCamera = !it.frontCamera) }

    /** App went to the background: the camera stops, tell the peer instead of freezing the picture. */
    fun setCameraSuspended(suspended: Boolean) {
        val s = _state.value ?: return
        val id = s.callId ?: return
        if (!s.localVideoOn) return
        scope.launch(Dispatchers.IO) { session?.setCallVideoEnabled(id, !suspended) }
    }

    fun acceptVideoUpgrade() {
        val s = _state.value ?: return
        val id = s.callId ?: return
        if (s.videoRequest != VideoRequest.INCOMING) return
        videoNegotiated = true
        update { it.copy(videoRequest = VideoRequest.NONE, isVideo = true) }
        scope.launch(Dispatchers.IO) { session?.acceptCallVideo(id) }
        if (hasCamera()) startLocalVideo()       // no prompt: without permission you just watch
        preferSpeaker()
        syncProximity()
    }

    /** meowcaller has no explicit "reject upgrade"; stopping video is the closest signal. */
    fun declineVideoUpgrade() {
        val s = _state.value ?: return
        val id = s.callId ?: return
        update { it.copy(videoRequest = VideoRequest.NONE) }
        scope.launch(Dispatchers.IO) { session?.stopCallVideo(id) }
    }

    fun sendVideoFrame(accessUnit: ByteArray, durationMs: Long) {
        val id = _state.value?.callId ?: return
        session?.pushCallVideoFrame(id, accessUnit, durationMs)
    }

    private fun onLocalOrientation(quarterTurns: Int) {
        val id = _state.value?.callId ?: return
        scope.launch(Dispatchers.IO) { session?.setCallVideoOrientation(id, quarterTurns) }
    }

    // ---------------------------------------------------------------- reactions + people

    fun sendReaction(emoji: String) {
        val s = _state.value ?: return
        val id = s.callId ?: return
        if (s.stage != CallStage.ACTIVE) return
        scope.launch(Dispatchers.IO) { session?.sendCallReaction(id, emoji) }
        addReaction(emoji, "You")
    }

    private fun addReaction(emoji: String, name: String) {
        val r = CallReactionUi(++reactionSeq, emoji, name)
        update { it.copy(reactions = (it.reactions + r).takeLast(12)) }
        scope.launch {
            delay(REACTION_LIFETIME_MS)
            update { it.copy(reactions = it.reactions - r) }
        }
    }

    fun addParticipants(jids: List<String>) {
        val s = _state.value ?: return
        val id = s.callId ?: return
        val sess = session ?: return
        if (jids.isEmpty() || s.stage != CallStage.ACTIVE) return
        notice(appContext.resources.getQuantityString(R.plurals.ui_adding_people, jids.size, jids.size))
        scope.launch {
            val failed = withContext(Dispatchers.IO) { jids.count { !sess.addCallParticipant(id, it) } }
            if (failed > 0) notice("Couldn’t add $failed ${if (failed == 1) "person" else "people"}")
        }
    }

    // ---------------------------------------------------------------- engine events

    fun onEngineEvent(event: LoginEvent) {
        scope.launch { onEvent(event) }
    }

    private fun onEvent(ev: LoginEvent) {
        val id = eventCallId(ev)
        val current = _state.value
        if (id != null && current?.direction == CallDirection.OUTGOING &&
            current.callId == null && !current.isTerminal) {
            if (pendingOutgoingEvents.size == 32) pendingOutgoingEvents.removeAt(0)
            pendingOutgoingEvents.add(ev)
            return
        }
        when (ev) {
            is LoginEvent.IncomingCall -> onIncoming(ev)
            is LoginEvent.CallStateChanged -> onPhase(ev.callId, ev.phase)
            is LoginEvent.CallEnded -> onRemoteEnded(ev.callId, ev.reason)
            is LoginEvent.CallVideoState -> onVideoState(ev)
            is LoginEvent.CallReaction -> onReaction(ev)
            is LoginEvent.CallParticipants -> onParticipants(ev)
            is LoginEvent.CallPeerMuted -> {
                val s = _state.value
                if (s != null && !s.isTerminal && s.callId == ev.callId) update { it.copy(peerMuted = ev.muted) }
            }
            else -> Unit
        }
    }

    private fun onIncoming(ev: LoginEvent.IncomingCall) {
        val sess = session ?: return
        if (!ev.ring) {
            if (!ev.isGroup && handledByRule(ev)) return
            logOnlyOffer(ev)
            return
        }
        val cur = _state.value
        if (cur != null && !cur.isTerminal) {            // already in a call: beep, decline, leave a missed-call entry
            scope.launch(Dispatchers.IO) { sess.rejectCall(ev.callId) }
            CallTones.callWaiting()
            record(ev.callId, ev.peerJid, ev.groupJid, ev.isGroup, ev.isVideo, incoming = true,
                outcome = CallOutcome.MISSED, startedAt = ev.timestamp * 1000, durationSec = 0)
            scope.launch {
                val (name, _) = resolveContact(ev.peerJid)
                CallNotifications.showMissed(appContext, name)
                notice(appContext.getString(R.string.ui_x_called_while_you_were_on, name))
            }
            return
        }
        beginCall()
        callGroupJid = ev.groupJid.ifBlank { null }
        callIsGroupOffer = ev.isGroup
        videoNegotiated = ev.isVideo
        _state.value = CallUiState(
            callId = ev.callId, peerJid = ev.peerJid, displayName = fallbackName(ev.peerJid),
            avatarPath = null, direction = CallDirection.INCOMING, isVideo = ev.isVideo,
            stage = CallStage.INCOMING
        )
        ensureService()
        val t = token
        scope.launch {
            val (name, avatar) = resolveContact(ev.peerJid)
            if (t == token) update { it.copy(displayName = name, avatarPath = avatar) }
        }
        if (!ev.isGroup && !ev.isVideo && com.whatsgo2.app.core.CallPrefs.voicemail.matches(userOf(ev.peerJid))) {
            scheduleVoicemail(ev.callId)
        }
    }

    private fun scheduleVoicemail(id: String) {
        voicemailJob?.cancel()
        val t = token
        voicemailJob = scope.launch {
            delay(com.whatsgo2.app.core.CallPrefs.voicemailDelaySec * 1000L)
            val s = _state.value
            if (t == token && s != null && s.callId == id && s.stage == CallStage.INCOMING) takeMessage(id)
        }
    }

    private fun takeMessage(id: String) {
        val sess = session ?: return
        val t = token
        val vt = VoicemailTaker(appContext, sess, id, com.whatsgo2.app.core.CallPrefs.voicemailMaxSec, com.whatsgo2.app.core.CallPrefs.voicemailRecordFromAnswer, com.whatsgo2.app.core.CallPrefs.voicemailBeep, com.whatsgo2.app.core.CallPrefs.voicemailRecordGreeting)
        taker = vt
        CallAudioBridge.tap = vt::onFrame
        update { it.copy(voicemail = true, stage = CallStage.CONNECTING, expanded = false) }
        scope.launch {
            val ok = withContext(Dispatchers.IO) { sess.answerCall(id) }
            if (t != token) return@launch
            if (!ok) finish(CallStage.FAILED, "answer_failed")
        }
    }

    fun toggleRecording() {
        val s = _state.value ?: return
        if (s.isTerminal || s.voicemail) return
        if (recorder != null) { stopRecording(s); return }
        if (s.stage != CallStage.ACTIVE) return
        val r = CallRecorder(appContext)
        r.start(scope)
        recorder = r
        CallAudioBridge.micTap = r::micFrame
        CallAudioBridge.peerTap = r::peerFrame
        update { it.copy(recording = true) }
        notice(appContext.getString(R.string.call_recording_started))
    }

    private fun stopRecording(s: CallUiState) {
        val r = recorder ?: return
        val name = s.displayName
        recorder = null
        val asVoicemail = recorderIsVoicemail
        recorderIsVoicemail = false
        CallAudioBridge.micTap = null
        CallAudioBridge.peerTap = null
        update { it.copy(recording = false) }
        if (asVoicemail) {
            val sess = session
            val callId = s.callId
            val peer = s.peerJid.replace(Regex(":\\d+@"), "@")
            if (sess == null || callId == null) return
            scope.launch(Dispatchers.IO) {
                val seconds = r.seconds
                val file = java.io.File(appContext.filesDir, "voicemail/$callId.wav")
                if (seconds >= 1 && r.finishTo(file)) {
                    sess.voicemails.insert(
                        com.whatsgo2.app.core.db.VoicemailEntity(callId, peer, file.absolutePath, seconds, System.currentTimeMillis(), false)
                    )
                    withContext(Dispatchers.Main) { CallNotifications.showVoicemail(appContext, name, seconds) }
                } else r.finishTo(java.io.File(appContext.cacheDir, "discard.wav"))
            }
            return
        }
        val peerJid = s.peerJid.replace(Regex(":\\d+@"), "@")
        scope.launch(Dispatchers.IO) {
            val saved = r.seconds >= 1 && r.finishTo(CallRecordings.newFile(appContext, peerJid))
            if (saved) CallRecordings.changed() else if (r.seconds < 1) r.finishTo(java.io.File(appContext.cacheDir, "discard.wav"))
            withContext(Dispatchers.Main) {
                if (saved) CallNotifications.showRecordingSaved(appContext, name)
                else notice(appContext.getString(R.string.call_recording_failed))
            }
        }
    }

    fun takeOver() {
        val s = _state.value ?: return
        val id = s.callId ?: return
        if (!s.voicemail || s.isTerminal) return
        if (!hasMic()) { update { it.copy(needsMicPermission = true, expanded = true) }; return }
        voicemailJob?.cancel()
        CallAudioBridge.tap = null
        val pcm = taker?.stop() ?: ByteArray(0)
        taker = null
        val r = CallRecorder(appContext)
        r.start(scope, pcm)
        recorder = r
        recorderIsVoicemail = true
        CallAudioBridge.micTap = r::micFrame
        CallAudioBridge.peerTap = r::peerFrame
        val now = SystemClock.elapsedRealtime()
        update {
            it.copy(
                voicemail = false,
                recording = true,
                expanded = true,
                activeSinceElapsed = if (it.stage == CallStage.ACTIVE) now else it.activeSinceElapsed,
                activeSinceWall = if (it.stage == CallStage.ACTIVE) System.currentTimeMillis() else it.activeSinceWall
            )
        }
        startAudio(id)
        syncProximity()
    }

    private fun finishVoicemail(s: CallUiState) {
        val vt = taker ?: return
        taker = null
        CallAudioBridge.tap = null
        val pcm = vt.stop()
        val sess = session ?: return
        val callId = s.callId ?: return
        val peer = s.peerJid.replace(Regex(":\\d+@"), "@")
        val name = s.displayName
        scope.launch(Dispatchers.IO) {
            val seconds = pcm.size / (Wav.RATE * 2)
            if (seconds < 1) {
                withContext(Dispatchers.Main) { CallNotifications.showMissed(appContext, name) }
                return@launch
            }
            val file = java.io.File(appContext.filesDir, "voicemail/$callId.wav")
            Wav.write(file, pcm)
            sess.voicemails.insert(
                com.whatsgo2.app.core.db.VoicemailEntity(callId, peer, file.absolutePath, seconds, System.currentTimeMillis(), false)
            )
            withContext(Dispatchers.Main) { CallNotifications.showVoicemail(appContext, name, seconds) }
        }
    }

    private fun handledByRule(ev: LoginEvent.IncomingCall): Boolean {
        val user = userOf(ev.peerJid)
        val rejected = com.whatsgo2.app.core.CallPrefs.reject.matches(user)
        if (!rejected && !com.whatsgo2.app.core.CallPrefs.busy.matches(user)) return false
        val outcome = if (rejected) CallOutcome.DECLINED else CallOutcome.MISSED
        record(ev.callId, ev.peerJid, null, false, ev.isVideo, incoming = true,
            outcome = outcome, startedAt = ev.timestamp * 1000, durationSec = 0)
        if (!rejected) scope.launch {
            val (name, _) = resolveContact(ev.peerJid)
            CallNotifications.showMissed(appContext, name)
        }
        return true
    }

    /**
     * An offer the engine decided not to ring: one that arrived late (offline sync) or a group
     * voice chat. It only goes in the call log; a late 1:1 or group call also gets a missed-call
     * notification, like WhatsApp shows after you come back online.
     */
    private fun logOnlyOffer(ev: LoginEvent.IncomingCall) {
        val ageSec = System.currentTimeMillis() / 1000 - ev.timestamp
        val late = ageSec > LATE_OFFER_SEC
        val outcome = if (ev.isGroup && !late) CallOutcome.VOICE_CHAT else CallOutcome.MISSED
        Log.i(TAG, "logging offer without ringing: outcome=$outcome group=${ev.isGroup} age=${ageSec}s")
        record(ev.callId, ev.peerJid, ev.groupJid, ev.isGroup, ev.isVideo, incoming = true,
            outcome = outcome, startedAt = ev.timestamp * 1000, durationSec = 0)
        if (outcome == CallOutcome.MISSED && ageSec < MISSED_NOTIFY_MAX_AGE_SEC) scope.launch {
            val (name, _) = resolveContact(ev.peerJid)
            CallNotifications.showMissed(appContext, name)
        }
    }

    private fun record(
        callId: String, peerJid: String, groupJid: String?, isGroup: Boolean, isVideo: Boolean,
        incoming: Boolean, outcome: CallOutcome, startedAt: Long, durationSec: Long
    ) {
        val sess = session ?: return
        val entry = CallLogEntity(
            callId = callId, peerJid = peerJid.replace(Regex(":\\d+@"), "@"),
            groupJid = groupJid?.ifBlank { null }, isGroup = isGroup, isVideo = isVideo,
            incoming = incoming, outcome = outcome.name, startedAt = startedAt, durationSec = durationSec
        )
        scope.launch(Dispatchers.IO) {
            runCatching { sess.callLog.insert(entry) }.onFailure { Log.w(TAG, "call log write failed", it) }
        }
    }

    private fun onPhase(id: String, phase: String) {
        val s = _state.value ?: return
        val transition = CallStateMachine.phase(s, id, phase) ?: return
        _state.value = transition.state
        transition.effects.forEach { effect ->
            when (effect) {
                CallStateMachine.Effect.Activate -> activate()
                CallStateMachine.Effect.Reconnecting -> { phaseReconnecting = true; syncReconnecting() }
                CallStateMachine.Effect.StopNoAnswerTimer -> timeoutJob?.cancel()
                else -> Unit
            }
        }
    }

    private fun onVideoState(ev: LoginEvent.CallVideoState) {
        val s = _state.value ?: return
        if (s.isTerminal || s.callId != ev.callId) return
        Log.i(TAG, "video state: active=${ev.active} upgrade=${ev.upgrade} raw=${ev.raw} orient=${ev.orientation}")
        if (ev.orientation in 0..3) CallVideoBridge.setOrientation("", ev.orientation)
        when {
            ev.upgrade && !videoNegotiated ->
                update { it.copy(videoRequest = VideoRequest.INCOMING, expanded = true) }
            ev.active -> {
                videoNegotiated = true
                upgradeJob?.cancel()
                update { it.copy(remoteVideoOn = true, isVideo = true, videoRequest = VideoRequest.NONE) }
                CallVideoBridge.requestKeyFrame()
                preferSpeaker(); syncProximity()
            }
            ev.raw == 4 -> {                      // peer acknowledged our upgrade
                videoNegotiated = true
                upgradeJob?.cancel()
                update { it.copy(videoRequest = VideoRequest.NONE) }
                CallVideoBridge.requestKeyFrame()
            }
            else -> update {
                it.copy(remoteVideoOn = false,
                    videoRequest = if (it.videoRequest == VideoRequest.INCOMING) VideoRequest.NONE else it.videoRequest)
            }
        }
    }

    private fun onReaction(ev: LoginEvent.CallReaction) {
        val s = _state.value ?: return
        if (s.isTerminal || s.callId != ev.callId) return
        if (ev.removed || ev.emoji.isBlank()) return
        val user = userOf(ev.senderJid)
        val name = s.participants.firstOrNull { userOf(it.jid) == user }?.name ?: s.displayName
        addReaction(ev.emoji, name)
    }

    private fun onParticipants(ev: LoginEvent.CallParticipants) {
        val s = _state.value ?: return
        if (s.isTerminal || s.callId != ev.callId) return
        val own = session?.ownJID()?.let(::userOf).orEmpty()
        val t = token
        scope.launch {
            val list = withContext(Dispatchers.IO) {
                val arr = runCatching { JSONArray(ev.json) }.getOrNull() ?: return@withContext emptyList()
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.getJSONObject(i)
                    val jid = o.optString("jid")
                    if (jid.isBlank() || userOf(jid) == own) null
                    else {
                        val (name, avatar) = resolveContact(jid)
                        CallParticipant(jid, name, avatar, o.optString("state"), o.optBoolean("hand"))
                    }
                }
            }
            if (t == token) update { it.copy(participants = list) }
        }
    }

    private fun onRemoteEnded(id: String, reason: String) {
        val s = _state.value ?: return
        val transition = CallStateMachine.ended(s, id, reason) ?: return
        Log.i(TAG, "call ended: reason='$reason' stage=${s.stage} dir=${s.direction}")
        transition.effects.forEach { effect ->
            when (effect) {
                CallStateMachine.Effect.MissedIncoming -> CallNotifications.showMissed(appContext, s.displayName)
                is CallStateMachine.Effect.Finish -> finish(effect.stage, effect.reason)
                else -> Unit
            }
        }
    }

    // ---------------------------------------------------------------- internals

    private fun eventCallId(event: LoginEvent): String? = when (event) {
        is LoginEvent.CallStateChanged -> event.callId
        is LoginEvent.CallEnded -> event.callId
        is LoginEvent.CallVideoState -> event.callId
        is LoginEvent.CallReaction -> event.callId
        is LoginEvent.CallParticipants -> event.callId
        is LoginEvent.CallPeerMuted -> event.callId
        else -> null
    }

    private fun beginCall() {
        token++
        pendingOutgoingEvents.clear()
        netLost = false; phaseReconnecting = false; timedOutNoAnswer = false; videoNegotiated = false
        dismissJob?.cancel(); timeoutJob?.cancel(); upgradeJob?.cancel()
        callStartedAt = System.currentTimeMillis()
        callGroupJid = null
        callIsGroupOffer = false
    }

    private fun activate() {
        timeoutJob?.cancel()
        phaseReconnecting = false
        val s = _state.value ?: return
        if (s.stage == CallStage.ACTIVE) { syncReconnecting(); return }
        update {
            it.copy(
                stage = CallStage.ACTIVE,
                activeSinceElapsed = SystemClock.elapsedRealtime(),
                activeSinceWall = System.currentTimeMillis(),
                reconnecting = netLost
            )
        }
        if (s.voicemail) {
            taker?.start(scope) { hangup() }
            return
        }
        syncProximity()
        // calls that started as video begin sending right away (camera is optional)
        if (s.isVideo && hasCamera()) startLocalVideo()
    }

    private fun syncReconnecting() = update { it.copy(reconnecting = netLost || phaseReconnecting) }

    private fun startNoAnswerTimer() {
        timeoutJob?.cancel()
        timeoutJob = scope.launch {
            delay(NO_ANSWER_TIMEOUT_MS)
            val s = _state.value
            if (s != null && (s.stage == CallStage.CALLING || s.stage == CallStage.RINGING)) {
                timedOutNoAnswer = true
                hangup()
            }
        }
    }

    private fun startAudio(id: String) {
        val sess = session ?: return
        val s = _state.value ?: return
        CallAudioBridge.start(appContext, sess, id, scope)
        CallAudioBridge.setMuted(s.muted)

        router?.stop()
        router = CallAudioRouter(appContext).also { it.start(preferSpeaker = s.isVideo) }
        routerJob?.cancel()
        routerJob = scope.launch {
            val r = router ?: return@launch
            combine(r.routes, r.selected) { routes, sel -> routes to sel }.collect { (routes, sel) ->
                update { it.copy(availableRoutes = routes, route = sel) }
                syncProximity()
            }
        }
        registerNetwork()
    }

    private fun preferSpeaker() {
        val r = router ?: return
        if (r.selected.value?.type != AudioRouteType.EARPIECE) return
        r.routes.value.firstOrNull { it.type == AudioRouteType.SPEAKER }?.let(r::select)
    }

    private fun syncProximity() {
        val s = _state.value
        val wantOff = s != null && s.stage == CallStage.ACTIVE && !s.isVideo &&
                !s.localVideoOn && !s.remoteVideoOn && s.route?.type == AudioRouteType.EARPIECE
        if (wantOff) {
            if (proximity == null) proximity = ProximityController(appContext)
            proximity?.acquire()
        } else proximity?.release()
    }

    private fun registerNetwork() {
        if (networkCallback != null) return
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { scope.launch { netLost = false; syncReconnecting() } }
            override fun onLost(network: Network) { scope.launch { netLost = true; syncReconnecting() } }
        }
        if (runCatching { cm.registerDefaultNetworkCallback(cb) }.isSuccess) networkCallback = cb
    }

    private fun teardownMedia() {
        runCatching { CallAudioBridge.stop() }
        runCatching { CallVideoBridge.releaseAll() }
        routerJob?.cancel(); routerJob = null
        router?.stop(); router = null
        proximity?.release()
        networkCallback?.let { cb ->
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            runCatching { cm.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
    }

    private fun finish(stage: CallStage, reason: String?) {
        val s = _state.value ?: return
        if (s.isTerminal) return
        token++
        timeoutJob?.cancel(); upgradeJob?.cancel(); voicemailJob?.cancel()
        if (s.voicemail) finishVoicemail(s)
        stopRecording(s)
        teardownMedia()

        val duration = if (s.activeSinceElapsed > 0 && !s.voicemail)
            ((SystemClock.elapsedRealtime() - s.activeSinceElapsed) / 1000).toInt() else 0
        val surface = stage == CallStage.NO_ANSWER || stage == CallStage.DECLINED ||
                stage == CallStage.BUSY || stage == CallStage.FAILED
        val incoming = s.direction == CallDirection.INCOMING
        val outcome = when {
            s.voicemail -> CallOutcome.MISSED
            s.activeSinceElapsed > 0 -> CallOutcome.ANSWERED
            incoming && reason == "rejected_locally" -> CallOutcome.DECLINED
            incoming -> CallOutcome.MISSED
            else -> CallOutcome.UNANSWERED
        }
        record(
            callId = s.callId ?: "local_$callStartedAt", peerJid = s.peerJid, groupJid = callGroupJid,
            isGroup = callIsGroupOffer || s.isGroup, isVideo = s.isVideo, incoming = incoming,
            outcome = outcome, startedAt = callStartedAt, durationSec = duration.toLong()
        )
        _state.value = s.copy(
            stage = stage, durationSeconds = duration, muted = false, reconnecting = false,
            needsMicPermission = false, needsCameraPermission = false, endReason = reason,
            localVideoOn = false, remoteVideoOn = false, videoRequest = VideoRequest.NONE,
            peerMuted = false, reactions = emptyList(),
            expanded = if (surface) true else s.expanded
        )

        dismissJob?.cancel()
        val wasLive = s.stage == CallStage.CONNECTING || s.stage == CallStage.ACTIVE
        val delayMs = when {
            stage == CallStage.ENDED && !wasLive -> 0L
            stage == CallStage.ENDED -> 1_200L
            stage == CallStage.FAILED -> 2_500L
            else -> -1L
        }
        when {
            delayMs == 0L -> _state.value = null
            delayMs > 0 -> dismissJob = scope.launch {
                delay(delayMs)
                if (_state.value?.stage == stage) _state.value = null
            }
        }
    }

    private fun update(block: (CallUiState) -> CallUiState) = _state.update { it?.let(block) }

    private fun hasMic() = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasCamera() = ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private fun ensureService() {
        try {
            ContextCompat.startForegroundService(appContext, Intent(appContext, CallService::class.java))
        } catch (e: Exception) {
            Log.w(TAG, "foreground service start refused: ${e.message}")
            _state.value?.let { CallNotifications.notify(appContext, it) }
        }
    }

    private fun userOf(jid: String) = jid.substringBefore(':').substringBefore('@')

    /** Shown for a moment before the contact lookup finishes. Never show a raw LID as if it were a number. */
    private fun fallbackName(jid: String) =
        if (jid.endsWith("@lid")) "Unknown" else userOf(jid)

    /**
     * Name + avatar for a JID. Tries the exact JID, the device-stripped JID and the phone-number JID,
     * then the Go store, and only then formats a phone number. A bare LID is never printed as a number.
     */
    internal suspend fun resolveContact(rawJid: String): Pair<String, String?> = withContext(Dispatchers.IO) {
        val jid = rawJid.replace(Regex(":\\d+@"), "@")
        val user = userOf(jid)
        val candidates = listOf(jid, "$user@s.whatsapp.net").distinct()
        val db = AppDatabase.get(appContext)

        var avatar: String? = null
        var saved: String? = null
        for (c in candidates) {
            if (avatar == null) avatar = runCatching { db.contactDao().observeByJid(c).firstOrNull()?.avatarPath }.getOrNull()
            if (saved == null) saved = runCatching { db.contactDao().getName(c) }.getOrNull()
                ?.takeIf { it.isNotBlank() && !PhoneFormatter.isPhoneLike(it) }
        }
        val name = saved
            ?: runCatching { session?.contactName(jid) }.getOrNull()
                ?.takeIf { it.isNotBlank() && !PhoneFormatter.isPhoneLike(it) }
            ?: if (jid.endsWith("@lid")) "Unknown"
            else runCatching { PhoneFormatter.format(appContext, jid) }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: user
        val sharp = runCatching {
            candidates.firstNotNullOfOrNull { session?.qualityAvatar(it) }
        }.getOrNull()
        name to (sharp ?: avatar)
    }
}

/** Turns the screen off when the phone is held to the ear (earpiece, voice-only). */
private class ProximityController(context: Context) {
    private val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var lock: PowerManager.WakeLock? = null

    fun acquire() {
        if (lock?.isHeld == true) return
        runCatching {
            if (pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                lock = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "WhatsGo2:CallProximity")
                    .apply { acquire(4 * 60 * 60 * 1000L) }
            }
        }
    }

    fun release() {
        runCatching { lock?.let { if (it.isHeld) it.release() } }
        lock = null
    }
}
