package com.whatsgo2.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.chat.MediaViewerScreen
import com.whatsgo2.app.ui.chat.ViewerAction
import com.whatsgo2.app.ui.chat.models.MediaType
import com.whatsgo2.app.ui.home.rememberProfilePhotos

/**
 * Someone's profile photo in the app's one image viewer ([MediaViewerScreen]). Shows the cached
 * preview at once and swaps in the full-size photo when it arrives.
 */
@Composable
fun PersonPhotoContent(
    jid: String,
    name: String,
    previewPath: String?,
    onDismiss: () -> Unit,
    actions: List<ViewerAction> = emptyList()
) {
    val photos = rememberProfilePhotos(jid, previewPath)
    val path = photos.full ?: photos.preview
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (path != null) {
            MediaViewerScreen(
                mediaType = MediaType.IMAGE, filePath = path, onBack = onDismiss, title = name, extraActions = actions
            )
        } else if (!photos.loadingFull) {
            Text(stringResource(R.string.ui_no_profile_photo), color = Color.White, modifier = Modifier.align(Alignment.Center))
        }
        if (photos.loadingFull) {
            Surface(
                modifier = Modifier.align(if (path != null) Alignment.TopEnd else Alignment.Center)
                    .statusBarsPadding().padding(16.dp),
                shape = CircleShape, color = Color.Black.copy(alpha = 0.55f)
            ) {
                CircularProgressIndicator(Modifier.padding(10.dp).size(24.dp), strokeWidth = 2.dp, color = Color.White)
            }
        }
    }
}

/** Full-screen dialog host for a photo viewer, for screens that can't overlay their own content. */
@Composable
fun PhotoViewerDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BackHandler(onBack = onDismiss)
        content()
    }
}

/** A local photo (e.g. your own avatar) in the shared viewer, with optional extra actions. */
@Composable
fun LocalPhotoViewer(path: String, title: String?, onDismiss: () -> Unit, actions: List<ViewerAction> = emptyList()) {
    PhotoViewerDialog(onDismiss) {
        MediaViewerScreen(MediaType.IMAGE, path, onBack = onDismiss, title = title, extraActions = actions)
    }
}
