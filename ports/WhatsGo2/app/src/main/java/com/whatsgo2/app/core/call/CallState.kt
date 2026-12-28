package com.whatsgo2.app.core.call

enum class CallDirection { OUTGOING, INCOMING }

enum class CallStage {
    CALLING, RINGING, INCOMING, CONNECTING, ACTIVE,
    ENDED, NO_ANSWER, DECLINED, BUSY, FAILED;

    val isTerminal: Boolean
        get() = when (this) {
            ENDED, NO_ANSWER, DECLINED, BUSY, FAILED -> true
            else -> false
        }
}

enum class AudioRouteType { EARPIECE, SPEAKER, BLUETOOTH, WIRED }

data class AudioRoute(val type: AudioRouteType, val deviceId: Int, val label: String)

/** Who asked to switch an audio call to video. */
enum class VideoRequest { NONE, INCOMING, OUTGOING }

data class CallParticipant(
    val jid: String,
    val name: String,
    val avatarPath: String?,
    val state: String = "",
    val handRaised: Boolean = false
)

data class CallReactionUi(val id: Long, val emoji: String, val name: String)

data class CallUiState(
    val callId: String?,
    val peerJid: String,
    val displayName: String,
    val avatarPath: String?,
    val direction: CallDirection,
    val isVideo: Boolean,
    val stage: CallStage,
    val activeSinceElapsed: Long = 0L,
    val activeSinceWall: Long = 0L,
    val durationSeconds: Int = 0,
    val muted: Boolean = false,
    val route: AudioRoute? = null,
    val availableRoutes: List<AudioRoute> = emptyList(),
    val reconnecting: Boolean = false,
    val expanded: Boolean = true,
    val needsMicPermission: Boolean = false,
    val endReason: String? = null,
    // video
    val localVideoOn: Boolean = false,
    val remoteVideoOn: Boolean = false,
    val frontCamera: Boolean = true,
    val videoRequest: VideoRequest = VideoRequest.NONE,
    val needsCameraPermission: Boolean = false,
    val voicemail: Boolean = false,
    val recording: Boolean = false,
    // multi-party + extras
    val peerMuted: Boolean = false,
    val participants: List<CallParticipant> = emptyList(),
    val reactions: List<CallReactionUi> = emptyList()
) {
    val isTerminal: Boolean get() = stage.isTerminal

    /** Two or more remote people besides you. */
    val isGroup: Boolean get() = participants.size >= 2
}