package com.whatsgo2.app.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.theme.ChatWallpaper
import com.whatsgo2.app.ui.theme.WallpaperSetting
import java.security.MessageDigest

/** Sets the wallpaper of one chat. Removing it goes back to the default chat wallpaper. */
@Composable
internal fun ChatWallpaperSheet(
    chatJid: String,
    wallpaper: ChatWallpaper?,
    onWallpaperChange: (String?) -> Unit,
    onDimChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(
                stringResource(R.string.ui_wallpaper),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Text(
                stringResource(R.string.ui_chat_wallpaper_only_here),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            WallpaperSetting(
                title = stringResource(R.string.ui_wallpaper_for_this_chat),
                namePrefix = chatWallpaperPrefix(chatJid),
                uri = wallpaper?.uri,
                dim = wallpaper?.dim ?: 0.6f,
                onWallpaperChange = onWallpaperChange,
                onDimChange = onDimChange
            )
        }
    }
}

/** File name prefix unique to a chat, without putting its JID on disk. */
private fun chatWallpaperPrefix(chatJid: String): String {
    val hash = MessageDigest.getInstance("SHA-256").digest(chatJid.toByteArray())
    return "peer_wallpaper_" + hash.take(8).joinToString("") { "%02x".format(it) } + "_"
}
