package com.whatsgo2.app.ui.home

import com.whatsgo2.app.ui.theme.shape
import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource

import com.whatsgo2.app.di.appViewModel

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.core.call.CallManager
import com.whatsgo2.app.ui.theme.Corner
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.spatialFast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun rememberProfilePhotos(jid: String, initialPreview: String?): ProfilePhotoState {
    val viewModel: ProfilePhotoViewModel = appViewModel(key = "profile-photo:$jid")
    LaunchedEffect(jid, initialPreview) { viewModel.load(jid, initialPreview) }
    val state by viewModel.photos.collectAsStateWithLifecycle()
    return state
}

@Composable
internal fun ProfileCardOverlay(
    chat: ChatItem?,
    onDismiss: () -> Unit,
    onChat: (ChatItem) -> Unit,
    onInfo: (ChatItem) -> Unit,
    onOpenPhoto: (ChatItem) -> Unit
) {
    var last by remember { mutableStateOf<ChatItem?>(null) }
    if (chat != null) last = chat
    val visible = chat != null

    BackHandler(enabled = visible, onBack = onDismiss)

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(effectsDefault()),
        exit = fadeOut(effectsFast())
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.Center
        ) {
            last?.let { c ->
                ProfileCard(
                    chat = c,
                    onDismiss = onDismiss,
                    onChat = onChat,
                    onInfo = onInfo,
                    onOpenPhoto = onOpenPhoto,
                    modifier = Modifier.animateEnterExit(
                        enter = scaleIn(spatialDefault(), initialScale = 0.86f) + fadeIn(effectsDefault()),
                        exit = scaleOut(effectsFast(), targetScale = 0.9f) + fadeOut(effectsFast())
                    )
                )
            }
        }
    }
}

@Composable
private fun ProfileCard(
    chat: ChatItem,
    onDismiss: () -> Unit,
    onChat: (ChatItem) -> Unit,
    onInfo: (ChatItem) -> Unit,
    onOpenPhoto: (ChatItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val photos = rememberProfilePhotos(chat.id, chat.avatarPath)

    var phone by remember(chat.id) { mutableStateOf("") }
    LaunchedEffect(chat.id) {
        if (!chat.isGroup) {
            phone = withContext(Dispatchers.Default) {
                runCatching { PhoneFormatter.format(context, chat.id) }.getOrDefault("")
            }
        }
    }
    val subtitle = when {
        chat.isGroup -> stringResource(R.string.ui_group)
        chat.isOnline -> stringResource(R.string.ui_online_2)
        else -> phone
    }

    val callsEnabled by com.whatsgo2.app.ui.calls.rememberCallsEnabled()
    var pendingVideo by remember { mutableStateOf<Boolean?>(null) }
    fun startCall(video: Boolean) {
        CallManager.startOutgoing(context, chat.id, chat.name, photos.preview ?: chat.avatarPath, video)
        onDismiss()
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val video = pendingVideo
        pendingVideo = null
        if (granted && video != null) startCall(video)
        else Toast.makeText(context, resources.getString(R.string.ui_microphone_access_is_needed_to_place), Toast.LENGTH_SHORT).show()
    }
    fun requestCall(video: Boolean) {
        val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        if (ok) startCall(video) else { pendingVideo = video; micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
    }

    val actions = buildList {
        add(ProfileAction(Icons.Filled.ChatBubble, stringResource(R.string.ui_chat), filled = true) { onChat(chat) })
        if (!chat.isGroup && callsEnabled) {
            add(ProfileAction(Icons.Filled.Call, stringResource(R.string.ui_call)) { requestCall(false) })
            add(ProfileAction(Icons.Filled.Videocam, stringResource(R.string.ui_video)) { requestCall(true) })
        }
        add(ProfileAction(Icons.Filled.Info, stringResource(R.string.ui_info)) { onInfo(chat) })
    }

    Surface(
        modifier = modifier
            .padding(24.dp)
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .pointerInput(Unit) { detectTapGestures { } },
        shape = RoundedCornerShape(Corner.ExtraLarge),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ProfileHero(chat = chat, photos = photos, size = 144.dp, onClick = { onOpenPhoto(chat) })
            Spacer(Modifier.height(16.dp))
            Text(
                chat.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (chat.isOnline && !chat.isGroup) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                actions.forEachIndexed { i, a ->
                    ProfileActionTile(a, index = i, count = actions.size, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun ProfileHero(
    chat: ChatItem,
    photos: ProfilePhotoState,
    size: Dp,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val corner by animateDpAsState(
        if (pressed) Corner.ExtraLarge else size / 2, spatialFast(), label = "hero-corner"
    )
    val style = com.whatsgo2.app.ui.theme.LocalAvatarStyle.current
    val shape: androidx.compose.ui.graphics.Shape =
        if (style == com.whatsgo2.app.ui.theme.AvatarStyle.CIRCLE) RoundedCornerShape(corner.coerceAtLeast(0.dp))
        else style.shape()
    val shown = photos.full ?: photos.preview

    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(
                interactionSource = src, indication = null, role = Role.Button,
                onClickLabel = stringResource(R.string.ui_view_profile_photo), onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Person, contentDescription = null,
            modifier = Modifier.size(size / 2),
            tint = MaterialTheme.colorScheme.onPrimaryContainer
        )
        if (shown != null) {
            val request = remember(shown) {
                ImageRequest.Builder(context).data(File(shown)).crossfade(true).build()
            }
            coil3.compose.AsyncImage(
                model = request,
                contentDescription = stringResource(R.string.ui_x_profile_photo, chat.name),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        // small "full image still loading" badge
        AnimatedVisibility(
            visible = photos.loadingFull && shown != null,
            modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
            enter = scaleIn(spatialFast()) + fadeIn(effectsDefault()),
            exit = scaleOut(effectsFast()) + fadeOut(effectsFast())
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                CircularProgressIndicator(Modifier.padding(6.dp).size(16.dp), strokeWidth = 2.dp)
            }
        }
    }
}


internal class ProfileAction(
    val icon: ImageVector,
    val label: String,
    val filled: Boolean = false,
    val onClick: () -> Unit
)

@Composable
internal fun ProfileActionTile(
    action: ProfileAction,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val startC by animateDpAsState(
        if (pressed) Corner.Medium else if (index == 0) Corner.ExtraLarge else Corner.Tight,
        spatialFast(), label = "tile-start"
    )
    val endC by animateDpAsState(
        if (pressed) Corner.Medium else if (index == count - 1) Corner.ExtraLarge else Corner.Tight,
        spatialFast(), label = "tile-end"
    )
    val s = startC.coerceAtLeast(0.dp)
    val e = endC.coerceAtLeast(0.dp)
    Surface(
        onClick = action.onClick,
        interactionSource = src,
        modifier = modifier,
        shape = RoundedCornerShape(topStart = s, bottomStart = s, topEnd = e, bottomEnd = e),
        color = if (action.filled) cs.primary else cs.secondaryContainer,
        contentColor = if (action.filled) cs.onPrimary else cs.onSecondaryContainer
    ) {
        Column(
            Modifier.heightIn(min = 76.dp).padding(horizontal = 4.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(action.icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(6.dp))
            Text(action.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
