package com.whatsgo2.app.ui.navigation

import com.whatsgo2.app.session.getSession
import com.whatsgo2.app.ui.updates.statusPerson
import com.whatsgo2.app.di.appContainer
import androidx.compose.ui.platform.LocalContext
import com.whatsgo2.app.di.appViewModel

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.whatsgo2.app.ui.theme.spatialNoBounce
import com.whatsgo2.app.ui.theme.effectsSlow
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateDp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.whatsgo2.app.ui.chat.MediaViewerScreen
import com.whatsgo2.app.ui.chat.models.MediaType
import com.whatsgo2.app.ui.call.CallOverlay
import com.whatsgo2.app.ui.home.ChatAppRoot
import com.whatsgo2.app.ui.home.ConversationOverlay
import com.whatsgo2.app.ui.home.OpenChat
import com.whatsgo2.app.ui.theme.ThemeViewModel
import com.whatsgo2.app.ui.updates.StatusViewerScreen
import com.whatsgo2.app.ui.updates.UpdatesViewModel
import com.whatsgo2.app.ui.updates.statusContact
import com.whatsgo2.app.ui.updates.statusOwnerStartIndex
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data class StatusRoute(val senderJid: String, val fromMe: Boolean)
@Serializable data class MediaRoute(val type: String, val filePath: String)

@Composable
fun AppNavGraph(themeViewModel: ThemeViewModel) {
    val nav = rememberNavController()
    val startCall = com.whatsgo2.app.ui.call.rememberCallStarter()
    var openChat by rememberSaveable { mutableStateOf<OpenChat?>(null) }
    var statusSender by rememberSaveable { mutableStateOf<String?>(null) }
    var statusFromMe by rememberSaveable { mutableStateOf(false) }
    // where the tapped status card was, so the viewer opens out of it and closes back into it
    var statusOrigin by remember { mutableStateOf(Offset.Unspecified) }
    var lastStatusSender by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize()) {
    // Chat and settings are layers inside the home page and animate themselves over it.
    // A photo or video grows out of that page, which stays put underneath until it is covered.
    NavHost(
        navController = nav,
        startDestination = HomeRoute,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None }
    ) {
        composable<HomeRoute>(exitTransition = { ExitTransition.KeepUntilTransitionsFinished }) {
            Box(Modifier.fillMaxSize()) {
                ChatAppRoot(
                    onOpenChat = { jid, name, avatar, channel -> openChat = OpenChat(jid, name, avatar, channel) },
                    onOpenStatus = { sender, fromMe, origin -> statusFromMe = fromMe; statusOrigin = origin; statusSender = sender },
                    themeViewModel = themeViewModel
                )
                ConversationOverlay(
                    chat = openChat,
                    onBack = { openChat = null },
                    onOpenMedia = { type, path -> nav.navigate(MediaRoute(type.name, path)) },
                    onOpenChat = { jid, name, avatar -> openChat = OpenChat(jid, name, avatar) },
                    onOpenStatus = { sender, fromMe -> statusFromMe = fromMe; statusOrigin = Offset.Unspecified; statusSender = sender },
                    themeViewModel = themeViewModel
                )
            }
        }
        composable<MediaRoute>(
            enterTransition = { mediaEnter() },
            popExitTransition = { mediaExit() }
        ) { entry ->
            val route = entry.toRoute<MediaRoute>()
            val mediaType = runCatching { MediaType.valueOf(route.type) }.getOrNull()
            if (mediaType == null) LaunchedEffect(Unit) { nav.popBackStack() }
            else MediaViewerScreen(mediaType, route.filePath, onBack = { nav.popBackStack() })
        }

    }
    statusSender?.let { lastStatusSender = it }
    val appContext = LocalContext.current.applicationContext
    LaunchedEffect(statusSender != null) { if (statusSender != null) appContainer(appContext).voicePlayer.pause() }
    BackHandler(enabled = statusSender != null) { statusSender = null }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val origin = if (statusOrigin.isSpecified) TransformOrigin(
            (statusOrigin.x / w).coerceIn(0f, 1f), (statusOrigin.y / h).coerceIn(0f, 1f)
        ) else TransformOrigin.Center
        androidx.compose.animation.AnimatedVisibility(
            visible = statusSender != null,
            enter = scaleIn(spatialNoBounce(), initialScale = STATUS_START_SCALE, transformOrigin = origin) + fadeIn(effectsDefault()),
            exit = scaleOut(spatialNoBounce(), targetScale = STATUS_START_SCALE, transformOrigin = origin) + fadeOut(effectsFast())
        ) {
            // the corners open from the card's rounding to the full screen as it grows, and close again
            val corner by transition.animateDp(transitionSpec = { spatialNoBounce() }, label = "status corner") {
                if (it == EnterExitState.Visible) 0.dp else 28.dp
            }
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(corner)).background(Color.Black)) {
                StatusOverlay(senderJid = lastStatusSender, fromMe = statusFromMe, onClose = { statusSender = null },
                    onMessage = { jid, name, avatar -> statusSender = null; openChat = OpenChat(jid, name, avatar) },
                    onCall = { jid, name, avatar, video -> statusSender = null; startCall(jid, name, avatar, video) })
            }
        }
    }
    CallOverlay(onOpenChat = { jid, name, avatar ->
        val clean = jid.replace(Regex(":\\d+@"), "@")
        openChat = OpenChat(clean, name, avatar)
        nav.popBackStack(HomeRoute, inclusive = false)
    })
    }
}


private const val MEDIA_START_SCALE = 0.85f

/** A status starts this small, at the card it was opened from. */
private const val STATUS_START_SCALE = 0.2f

private fun mediaEnter() = scaleIn(spatialNoBounce(), initialScale = MEDIA_START_SCALE) + fadeIn(effectsSlow())

private fun mediaExit() = scaleOut(spatialNoBounce(), targetScale = MEDIA_START_SCALE) + fadeOut(effectsSlow())

@Composable
private fun StatusOverlay(senderJid: String, fromMe: Boolean, onClose: () -> Unit, onMessage: (String, String, String?) -> Unit, onCall: (String, String, String?, Boolean) -> Unit) {
            val vm: UpdatesViewModel = appViewModel()
            val snapshot by vm.statusSnapshot.collectAsStateWithLifecycle()
            val viewerCounts by vm.viewerCounts.collectAsStateWithLifecycle()
            val contacts by vm.contacts.collectAsStateWithLifecycle()
            // Keep the original ordering stable as viewing a status changes its viewed flag.
            var order by remember { mutableStateOf<List<String>?>(null) }
            var swipeDirection by remember { mutableStateOf(1) }
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            var selected by rememberSaveable { mutableStateOf(if (fromMe) "" else senderJid) }
            val hidden by vm.hiddenSenders.collectAsStateWithLifecycle()
            val hiddenNow = hidden
            if (order == null && snapshot.loaded && hiddenNow != null) {
                val openedHidden = !fromMe && statusPerson(senderJid) in hiddenNow
                val groups = snapshot.statuses
                    .filter { !it.fromMe && (statusPerson(it.senderJid) in hiddenNow) == openedHidden }
                    .groupBy { it.senderJid }
                    .entries.sortedByDescending { entry -> entry.value.maxOf { it.timestamp } }
                val contacts = groups.filter { entry -> entry.value.any { !it.viewed } } +
                    groups.filter { entry -> entry.value.all { it.viewed } }
                order = (if (snapshot.statuses.any { it.fromMe }) listOf("") else emptyList()) + contacts.map { it.key }
            }
            val available = order.orEmpty().filter { sender ->
                snapshot.statuses.any { if (sender.isEmpty()) it.fromMe else !it.fromMe && it.senderJid == sender }
            }
            val statuses = snapshot.statuses.filter {
                if (selected.isEmpty()) it.fromMe else !it.fromMe && it.senderJid == selected
            }.sortedBy { it.timestamp }
            LaunchedEffect(snapshot.loaded, statuses, available) {
                if (snapshot.loaded && order != null && statuses.isEmpty()) {
                    if (available.isEmpty()) onClose() else selected = available.first()
                }
            }
            if (statuses.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                AnimatedContent(
                    targetState = selected,
                    transitionSpec = {
                        val sign = swipeDirection * if (rtl) -1 else 1
                        slideInHorizontally(spatialNoBounce()) { it * sign } togetherWith
                            slideOutHorizontally(spatialNoBounce()) { -it * sign }
                    },
                    label = "status owner"
                ) { sender ->
                    val ownerStatuses = snapshot.statuses.filter {
                        if (sender.isEmpty()) it.fromMe else !it.fromMe && it.senderJid == sender
                    }.sortedBy { it.timestamp }
                    val contact = statusContact(contacts, if (sender.isEmpty()) ownerStatuses.firstOrNull()?.senderJid.orEmpty() else sender)
                    val ownerName = contact?.name?.takeIf { it.isNotBlank() }
                    val pendingForOwner by vm.pendingReceipts(ownerStatuses.firstOrNull()?.senderJid.orEmpty()).collectAsStateWithLifecycle(0)
                    if (ownerStatuses.isNotEmpty()) StatusViewerScreen(
                        statuses = ownerStatuses,
                        startIndex = statusOwnerStartIndex(swipeDirection, ownerStatuses.size),
                        displayName = ownerName,
                        avatarPath = contact?.avatarPath,
                        onCall = { status, video -> onCall(status.senderJid.replace(Regex(":\\d+@"), "@"), ownerName ?: status.senderName, contact?.avatarPath, video) },
                        onMessage = { status -> onMessage(status.senderJid.replace(Regex(":\\d+@"), "@"), ownerName ?: status.senderName, contact?.avatarPath) },
                        active = sender == selected,
                        onViewed = { if (!it.fromMe && !it.viewed) vm.markViewed(it.senderJid, listOf(it.id)) },
                        onDownload = vm::downloadStatus,
                        onDelete = vm::deleteStatus,
                        onClose = { if (sender == selected) onClose() },
                        onSwipeUser = { direction ->
                            if (sender == selected) {
                                val index = available.indexOf(selected)
                                val next = available.getOrNull(index + direction)
                                if (next != null) {
                                    swipeDirection = direction
                                    selected = next
                                    true
                                } else {
                                    false
                                }
                            } else false
                        },
                        viewerCounts = viewerCounts,
                        viewers = vm::viewers,
                        onReply = vm::replyToStatus,
                        pendingReceipts = pendingForOwner,
                        onSendReceipt = { vm.sendReceipts(ownerStatuses.first().senderJid) }
                    )
                }
            }
}
