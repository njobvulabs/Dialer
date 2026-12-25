package com.whatsgo.app.ui.chat

import androidx.compose.runtime.staticCompositionLocalOf
import com.whatsgo.app.data.media.VoicePlayer

val LocalVoicePlayer = staticCompositionLocalOf<VoicePlayer> { error("VoicePlayer unavailable") }
