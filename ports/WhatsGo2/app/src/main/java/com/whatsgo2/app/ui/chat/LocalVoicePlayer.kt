package com.whatsgo2.app.ui.chat

import androidx.compose.runtime.staticCompositionLocalOf
import com.whatsgo2.app.data.media.VoicePlayer

val LocalVoicePlayer = staticCompositionLocalOf<VoicePlayer> { error("VoicePlayer unavailable") }
