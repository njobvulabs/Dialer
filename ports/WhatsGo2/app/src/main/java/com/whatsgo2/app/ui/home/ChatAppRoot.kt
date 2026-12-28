package com.whatsgo2.app.ui.home

import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.ui.geometry.Offset
import com.whatsgo2.app.di.appContainer
import com.whatsgo2.app.ui.chat.NowPlayingBar
import com.whatsgo2.app.ui.chat.rememberNowPlaying
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add

import com.whatsgo2.app.ui.calls.CallsScreen
import androidx.compose.ui.res.stringResource

import com.whatsgo2.app.R

import com.whatsgo2.app.di.appViewModel

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.annotation.SuppressLint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import com.whatsgo2.app.core.call.CallManager
import com.whatsgo2.app.ui.call.CallBanner
import com.whatsgo2.app.ui.call.CallOverlay
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.settings.SettingsCategoryContent
import com.whatsgo2.app.ui.settings.SettingsRegistry
import com.whatsgo2.app.ui.settings.SettingsScreen
import com.whatsgo2.app.ui.theme.ChatAppTheme
import com.whatsgo2.app.ui.theme.DarkModeOption
import com.whatsgo2.app.ui.theme.ThemeViewModel
import com.whatsgo2.app.ui.theme.WallpaperBackground
import com.whatsgo2.app.ui.updates.ContactStatusGroup
import com.whatsgo2.app.ui.updates.StatusComposerSheet
import com.whatsgo2.app.ui.updates.StatusViewerScreen
import com.whatsgo2.app.ui.updates.statusContact
import com.whatsgo2.app.ui.updates.UpdatesScreen
import com.whatsgo2.app.ui.updates.UpdatesViewModel
import kotlinx.coroutines.launch
import com.whatsgo2.app.ui.settings.components.LogoutDialog
import com.whatsgo2.app.ui.settings.SupportPromptHost
import com.whatsgo2.app.ui.updates.UpdateDialogs
import com.whatsgo2.app.ui.updates.UpdateState
import com.whatsgo2.app.ui.updates.UpdateViewModel


private val FloatingNavClearance = 110.dp

@SuppressLint("RestrictedApi")
@Composable
fun ChatAppRoot(
    onOpenChat: (String, String, String?, Boolean) -> Unit,
    onOpenStatus: (String, Boolean, androidx.compose.ui.geometry.Offset) -> Unit,
    themeViewModel: ThemeViewModel
) {
    val coroutineScope = rememberCoroutineScope()
    val chatListViewModel: ChatListViewModel = appViewModel()
    val updatesViewModel: UpdatesViewModel = appViewModel()
    val updateViewModel: UpdateViewModel = appViewModel()
    val profileViewModel: com.whatsgo2.app.ui.user.ProfileViewModel = appViewModel()
    val ownProfile by profileViewModel.profile.collectAsStateWithLifecycle()
    val chats by chatListViewModel.chats.collectAsStateWithLifecycle()
    val chatsLoaded by chatListViewModel.chatsLoaded.collectAsStateWithLifecycle()
    val historyProgress by chatListViewModel.historyProgress.collectAsStateWithLifecycle()
    val archivedChats by chatListViewModel.archivedChats.collectAsStateWithLifecycle()
    val unreadChats by chatListViewModel.unreadChats.collectAsStateWithLifecycle()
    val contactAvatars by chatListViewModel.contactAvatars.collectAsStateWithLifecycle()
    val allStatuses by updatesViewModel.allStatuses.collectAsStateWithLifecycle()
    val statusContacts by updatesViewModel.contacts.collectAsStateWithLifecycle()
    val statusAvatars by updatesViewModel.avatars.collectAsStateWithLifecycle()
    val statusViews by updatesViewModel.viewerCounts.collectAsStateWithLifecycle()
    val postingStatus by updatesViewModel.posting.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current

    val callState by CallManager.state.collectAsStateWithLifecycle()
    val showCallBanner = callState?.let { !it.expanded && !it.isTerminal } == true


    ChatAppTheme(themeViewModel = themeViewModel) {
        val themeSettings by themeViewModel.settings.collectAsStateWithLifecycle()
        val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
        val isDark = when (themeSettings.darkModeOption) {
            DarkModeOption.DARK -> true
            DarkModeOption.LIGHT -> false
            DarkModeOption.SYSTEM -> systemDark
        }

        var showLogoutDialog by rememberSaveable { mutableStateOf(false) }
        var showCallSettings by rememberSaveable { mutableStateOf(false) }
        var isLoggingOut by remember { mutableStateOf(false) }
        var searchActive by rememberSaveable { mutableStateOf(false) }
        var searchQuery by rememberSaveable { mutableStateOf("") }
        var menuExpanded by remember { mutableStateOf(false) }
        val bottomPagerState = rememberPagerState(initialPage = 0) { BottomDest.entries.size }
        val selectedBottom = BottomDest.entries[bottomPagerState.currentPage]
        // one swipe moves one tab: a fling never lands further than a neighbour of the tab last at rest,
        // which stops Calls from skipping over Updates to Chats
        val oneTabPerSwipe = remember(bottomPagerState) {
            object : PagerSnapDistance {
                override fun calculateTargetPage(
                    startPage: Int, suggestedTargetPage: Int, velocity: Float, pageSize: Int, pageSpacing: Int
                ): Int {
                    val from = bottomPagerState.settledPage
                    return suggestedTargetPage.coerceIn(startPage - 1, startPage + 1).coerceIn(from - 1, from + 1)
                }
            }
        }

        val openChat: (ChatItem) -> Unit = { onOpenChat(it.id, it.name, it.avatarPath, it.isChannel) }
        var showStatusComposer by rememberSaveable { mutableStateOf(false) }
        var showNewChat by rememberSaveable { mutableStateOf(false) }
        var showChannelActions by rememberSaveable { mutableStateOf(false) }
        var selectedIds by rememberSaveable(stateSaver = StringSetSaver) { mutableStateOf(emptySet<String>()) }
        var showArchived by rememberSaveable { mutableStateOf(false) }
        var showHomeSettings by rememberSaveable { mutableStateOf(false) }
        val hiddenStatusSenders by updatesViewModel.hiddenSenders.collectAsStateWithLifecycle()
        var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
        var settingsCategory by rememberSaveable { mutableStateOf<String?>(null) }
        var showProfileSettings by rememberSaveable { mutableStateOf(false) }
        val selectionMode = selectedIds.isNotEmpty()
        val archivedHasUnread = remember(archivedChats) { archivedChats.any { it.unread > 0 } }
        val archivedHeader: (@Composable () -> Unit)? =
            if (themeSettings.homeArchivedInList && archivedChats.isNotEmpty() && searchQuery.isBlank()) {
                { ArchivedRow(archivedChats.size, archivedHasUnread) { showArchived = true } }
            } else null
        val toggleSelect: (ChatItem) -> Unit = { chat ->
            selectedIds = if (chat.id in selectedIds) selectedIds - chat.id else selectedIds + chat.id
        }
        val onChatTap: (ChatItem) -> Unit = { chat ->
            if (selectionMode) toggleSelect(chat) else openChat(chat)
        }
        // Overlays keep only the chat id, so they survive rotation and process death.
        var profileCardChatId by rememberSaveable { mutableStateOf<String?>(null) }
        var infoChatId by rememberSaveable { mutableStateOf<String?>(null) }
        var photoViewerChatId by rememberSaveable { mutableStateOf<String?>(null) }
        val onAvatarTap: (ChatItem) -> Unit = { chat ->
            if (selectionMode) toggleSelect(chat) else profileCardChatId = chat.id
        }
        LaunchedEffect(chats) {
            if (selectedIds.isNotEmpty()) {
                val ids = chats.mapTo(HashSet()) { it.id }
                selectedIds = selectedIds.filterTo(HashSet()) { it in ids }
            }
        }

        val allChatsListState = rememberLazyListState()
        val chatsListState = rememberLazyListState()
        val groupsListState = rememberLazyListState()
        val unreadListState = rememberLazyListState()

        val channelChats by chatListViewModel.channels.collectAsStateWithLifecycle()
        val channelsLoaded by chatListViewModel.channelsLoaded.collectAsStateWithLifecycle()
        var contactCardName by rememberSaveable { mutableStateOf<String?>(null) }
        fun findChat(id: String?): ChatItem? =
            id?.let { key ->
                chats.firstOrNull { it.id == key } ?: archivedChats.firstOrNull { it.id == key }
                    ?: channelChats.firstOrNull { it.id == key }
                    ?: contactCardName?.let { ChatItem(id = key, name = it, lastMessage = "", avatarPath = contactAvatars[key]) }
            }
        val profileCardChat = findChat(profileCardChatId)
        val infoChat = findChat(infoChatId)
        val photoViewerChat = findChat(photoViewerChatId)

        val tabs = TopTab.entries.toTypedArray()
        val pagerState = rememberPagerState(initialPage = 0) { tabs.size }
        val currentTab by remember { derivedStateOf { tabs[pagerState.currentPage] } }

        val focusManager = LocalFocusManager.current

        val allChats = remember(chats) { chats.filter { !it.isChannel } }
        val directChats = remember(chats) { chats.filter { !it.isGroup && !it.isChannel } }
        val groupChats = remember(chats) { chats.filter { it.isGroup } }
        val searchResults = remember(chats, searchQuery) {
            if (searchQuery.isBlank()) emptyList()
            else chats.filter { chat ->
                chat.name.contains(searchQuery, ignoreCase = true) ||
                        chat.lastMessage.contains(searchQuery, ignoreCase = true)
            }
        }

        LaunchedEffect(selectedBottom) {
            if (selectedBottom != BottomDest.SETTINGS) settingsCategory = null
        }
        LaunchedEffect(pagerState.currentPage) {
            selectedIds = emptySet()
            focusManager.clearFocus()
            searchActive = false
            searchQuery = ""
        }

        LaunchedEffect(bottomPagerState.currentPage) {
            selectedIds = emptySet()
            if (selectedBottom != BottomDest.CHATS) {
                focusManager.clearFocus()
                searchActive = false
                menuExpanded = false
            }
        }

        BackHandler(enabled = showLogoutDialog && !isLoggingOut) { showLogoutDialog = false }
        BackHandler(enabled = showStatusComposer) { showStatusComposer = false }
        BackHandler(enabled = showNewChat) { showNewChat = false }
        BackHandler(enabled = showProfileSettings) { showProfileSettings = false }
        BackHandler(enabled = showArchived) { showArchived = false }
        BackHandler(enabled = selectionMode) { selectedIds = emptySet() }
        BackHandler(enabled = searchActive) {
            focusManager.clearFocus()
            searchActive = false
            searchQuery = ""
        }
        BackHandler(
            enabled = selectedBottom != BottomDest.CHATS
                    && settingsCategory == null
                    && !showProfileSettings
        ) { coroutineScope.launch { bottomPagerState.scrollToPage(0) } }

        LaunchedEffect(Unit) {
            SettingsRegistry.actionHandlers = mapOf(
                "edit_profile"     to { showProfileSettings = true },
                "blocked_contacts" to { },
                "delete_account"   to { },
                "check_updates" to { updateViewModel.check(manual = true) },
            )
        }

        val myStatuses = remember(allStatuses) {
            allStatuses.filter { it.fromMe }.sortedBy { it.timestamp }
        }
        val contactGroups = remember(allStatuses, statusContacts) {
            allStatuses.filter { !it.fromMe }
                .groupBy { it.senderJid }
                .map { (jid, list) ->
                    ContactStatusGroup(
                        senderJid = jid,
                        senderName = statusContact(statusContacts, jid)?.name?.takeIf { it.isNotBlank() }
                            ?: list.firstOrNull()?.senderName ?: jid,
                        statuses = list.sortedBy { it.timestamp }
                    )
                }
                .sortedByDescending { it.latest.timestamp }
        }

        // The filters (All, Chats, Groups, Unread) change by tapping them; a swipe on the chat list
        // moves on to the next tab: Updates, then Calls, then Settings.
        val chatsIdle = !searchActive && selectedIds.isEmpty()
        val swipeNavEnabled = (selectedBottom != BottomDest.CHATS || chatsIdle)
                && settingsCategory == null
                && !showProfileSettings
                && !showStatusComposer

        androidx.compose.runtime.CompositionLocalProvider(
            com.whatsgo2.app.ui.theme.LocalAvatarStyle provides themeSettings.avatarStyle
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {}
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = padding.calculateTopPadding())
                        .then(
                            if (searchActive) {
                                Modifier.pointerInput(Unit) {
                                    detectTapGestures(onPress = {
                                        focusManager.clearFocus()
                                        searchActive = false
                                    })
                                }
                            } else Modifier
                        )
                ) {
                    val voicePlayer = remember(context) { appContainer(context).voicePlayer }
                    val nowPlaying = rememberNowPlaying(voicePlayer)
                    Column(Modifier.fillMaxSize()) {
                        // Minimized call: pill above the top bar (owns the status-bar inset while visible)
                        AnimatedVisibility(
                            visible = showCallBanner,
                            enter = expandVertically(spatialDefault()) + fadeIn(effectsDefault()),
                            exit = shrinkVertically(spatialDefault()) + fadeOut(effectsFast())
                        ) {
                            callState?.let { call ->
                                CallBanner(
                                    state = call,
                                    onOpen = CallManager::expand,
                                    onToggleMute = CallManager::toggleMute,
                                    onEnd = CallManager::hangup,
                                    onAnswer = CallManager::accept,
                                    modifier = Modifier.statusBarsPadding()
                                )
                            }
                        }
                        // audio still playing from a chat, with its own controls
                        NowPlayingBar(
                            nowPlaying, voicePlayer,
                            onOpen = { onOpenChat(it.chatJid, it.chatName, it.avatarPath, it.isChannel) },
                            // under the call pill, which has already cleared the status bar
                            modifier = if (showCallBanner) Modifier else Modifier.statusBarsPadding()
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .then(
                                    if (showCallBanner || nowPlaying != null) Modifier.consumeWindowInsets(WindowInsets.statusBars)
                                    else Modifier
                                )
                        ) {
                            // On all tabs the wallpaper stays still behind the pager; for the chats
                            // page alone it belongs to that page and slides with it.
                            val homeWallpaper = themeSettings.homeWallpaperUri
                            val wallpaperOnAllTabs = themeSettings.homeWallpaperAllTabs
                            if (wallpaperOnAllTabs) {
                                WallpaperBackground(uri = homeWallpaper, dim = themeSettings.homeWallpaperDim)
                            }
                            HorizontalPager(
                                state = bottomPagerState,
                                userScrollEnabled = swipeNavEnabled,
                                beyondViewportPageCount = 0,
                                flingBehavior = PagerDefaults.flingBehavior(
                                    state = bottomPagerState,
                                    pagerSnapDistance = oneTabPerSwipe,
                                    snapAnimationSpec = spring(dampingRatio = 0.9f, stiffness = 350f)
                                ),
                                modifier = Modifier.fillMaxSize()
                            ) { page ->
                                val dest = BottomDest.entries[page]
                                // the filter tabs slide away as the list scrolls
                                val tabsCollapse = remember { TabsCollapseState() }
                                LaunchedEffect(currentTab, dest) { tabsCollapse.reset() }
                                val overWallpaper = homeWallpaper != null &&
                                    (wallpaperOnAllTabs || dest == BottomDest.CHATS)
                                val chromeColor = if (overWallpaper) Color.Transparent
                                    else MaterialTheme.colorScheme.background
                                val pageWallpaper = homeWallpaper.takeIf { overWallpaper && !wallpaperOnAllTabs }
                                HomePage(pageWallpaper, themeSettings.homeWallpaperDim) {
                                    when {
                                        dest == BottomDest.CHATS -> {
                                            val sel = chats.filter { it.id in selectedIds }
                                            val allPinned = sel.isNotEmpty() && sel.all { it.isPinned }
                                            ChatTopBar(
                                                title = ownProfile.name.takeIf { themeSettings.homeTitleAccountName && it.isNotBlank() }
                                                    ?: stringResource(R.string.ui_app_title),
                                                query = searchQuery,
                                                onQueryChange = { value ->
                                                    searchQuery = value
                                                },
                                                searchActive = searchActive,
                                                onSearchActiveChange = { searchActive = it },
                                                menuExpanded = menuExpanded,
                                                onMenuExpandedChange = { menuExpanded = it },
                                                isDark = isDark,
                                                onToggleTheme = {
                                                    coroutineScope.launch {
                                                        themeViewModel.setDarkModeOption(
                                                            if (isDark) DarkModeOption.LIGHT
                                                            else DarkModeOption.DARK
                                                        )
                                                    }
                                                },
                                                archivedHasUnread = archivedHasUnread,
                                                onArchiveClick = { showArchived = true },
                                                onHomeSettings = { showHomeSettings = true },
                                                showArchive = !themeSettings.homeArchivedInList,
                                                // with the floating button hidden, the menu is the way to start a chat
                                                onNewChat = { showNewChat = true }.takeIf { themeSettings.homeHideNewChat },
                                                selectionCount = selectedIds.size,
                                                selectionAllPinned = allPinned,
                                                onSelectionClose = { selectedIds = emptySet() },
                                                onSelectionPin = {
                                                    if (chatListViewModel.setPinned(selectedIds, !allPinned)) selectedIds = emptySet()
                                                    else android.widget.Toast.makeText(context, resources.getString(R.string.ui_you_can_only_pin_3_chats), android.widget.Toast.LENGTH_SHORT).show()
                                                },
                                                onSelectionArchive = {
                                                    chatListViewModel.setArchived(selectedIds, true)
                                                    selectedIds = emptySet()
                                                },
                                                onSelectionDelete = { showDeleteDialog = true },
                                                onSelectAll = {
                                                    // only what the current filter or search is showing
                                                    val shown = when {
                                                        currentTab == TopTab.UNREAD -> unreadChats
                                                        searchQuery.isNotBlank() -> searchResults
                                                        currentTab == TopTab.CHATS -> directChats
                                                        currentTab == TopTab.GROUPS -> groupChats
                                                        else -> allChats
                                                    }
                                                    selectedIds = selectedIds + shown.map { it.id }
                                                },
                                                containerColor = chromeColor
                                            )
                                            HistorySyncCard(historyProgress)
                                            Box(Modifier.collapsingTabs(tabsCollapse)) {
                                                ChatTopTabs(
                                                    selected = currentTab,
                                                    containerColor = chromeColor,
                                                    onSelect = { tab ->
                                                        coroutineScope.launch {
                                                            pagerState.scrollToPage(tabs.indexOf(tab))
                                                        }
                                                    }
                                                )
                                            }
                                        }

                                        dest == BottomDest.UPDATES -> UpdatesTopBar(
                                            onComposeClick = { showStatusComposer = true },
                                            onMenuClick = { settingsCategory = "privacy" },
                                            containerColor = chromeColor
                                        )

                                        else -> SimpleDestinationTopBar(
                                            title = stringResource(dest.labelRes),
                                            containerColor = chromeColor
                                        ) {
                                            if (dest == BottomDest.CALLS) {
                                                androidx.compose.material3.IconButton(onClick = { showCallSettings = true }) {
                                                    androidx.compose.material3.Icon(
                                                        androidx.compose.material.icons.Icons.Filled.Settings,
                                                        contentDescription = stringResource(R.string.call_settings_open)
                                                    )
                                                }
                                            }
                                            if (dest == BottomDest.SETTINGS) {
                                                // asks to confirm before anything is removed
                                                androidx.compose.material3.IconButton(onClick = { showLogoutDialog = true }) {
                                                    androidx.compose.material3.Icon(
                                                        androidx.compose.material.icons.Icons.AutoMirrored.Filled.Logout,
                                                        contentDescription = stringResource(R.string.ui_log_out),
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Box(Modifier.weight(1f).fillMaxWidth().nestedScroll(tabsCollapse.connection)) {
                                        when (dest) {
                                            BottomDest.CHATS -> HorizontalPager(
                                                state = pagerState,
                                                userScrollEnabled = false,
                                                beyondViewportPageCount = 0,
                                                flingBehavior = PagerDefaults.flingBehavior(
                                                    state = pagerState,
                                                    snapAnimationSpec = spring(
                                                        dampingRatio = 0.9f,
                                                        stiffness = 350f
                                                    )
                                                ),
                                                modifier = Modifier.fillMaxSize()
                                            ) { innerPage ->
                                                when (tabs[innerPage]) {
                                                    TopTab.ALL -> ChatList(
                                                        chats = if (searchQuery.isBlank()) allChats else searchResults,
                                                        listState = allChatsListState,
                                                        bottomPadding = FloatingNavClearance,
                                                        onChatClick = onChatTap,
                                                        onAvatarNeeded = chatListViewModel::requestAvatarRefresh,
                                                        selectedIds = selectedIds,
                                                        onChatLongClick = toggleSelect,
                                                        onAvatarClick = onAvatarTap,
                                                        loading = !chatsLoaded,
                                                        header = archivedHeader
                                                    )
                                                    TopTab.CHATS -> ChatList(
                                                        chats = if (searchQuery.isBlank()) directChats else searchResults,
                                                        listState = chatsListState,
                                                        bottomPadding = FloatingNavClearance,
                                                        onChatClick = onChatTap,
                                                        onAvatarNeeded = chatListViewModel::requestAvatarRefresh,
                                                        selectedIds = selectedIds,
                                                        onChatLongClick = toggleSelect,
                                                        onAvatarClick = onAvatarTap,
                                                        loading = !chatsLoaded,
                                                        header = archivedHeader
                                                    )
                                                    TopTab.GROUPS -> ChatList(
                                                        chats = if (searchQuery.isBlank()) groupChats else searchResults,
                                                        listState = groupsListState,
                                                        bottomPadding = FloatingNavClearance,
                                                        onChatClick = onChatTap,
                                                        onAvatarNeeded = chatListViewModel::requestAvatarRefresh,
                                                        selectedIds = selectedIds,
                                                        onChatLongClick = toggleSelect,
                                                        onAvatarClick = onAvatarTap,
                                                        loading = !chatsLoaded,
                                                        header = archivedHeader
                                                    )
                                                    TopTab.UNREAD -> ChatList(
                                                        chats = unreadChats,
                                                        listState = unreadListState,
                                                        bottomPadding = FloatingNavClearance,
                                                        onChatClick = onChatTap,
                                                        onAvatarNeeded = chatListViewModel::requestAvatarRefresh,
                                                        selectedIds = selectedIds,
                                                        onChatLongClick = toggleSelect,
                                                        onAvatarClick = onAvatarTap,
                                                        loading = !chatsLoaded,
                                                        header = archivedHeader
                                                    )
                                                }
                                            }

                                            BottomDest.UPDATES -> UpdatesScreen(
                                                myStatuses = myStatuses,
                                                contactGroups = contactGroups,
                                                onOpenMyStatus = { origin -> onOpenStatus("", true, origin) },
                                                onOpenContactGroup = { g, origin -> onOpenStatus(g.senderJid, false, origin) },
                                                onCompose = { showStatusComposer = true },
                                                avatars = statusAvatars,
                                                onAvatarNeeded = updatesViewModel::requestAvatar,
                                                viewerCounts = statusViews,
                                                posting = postingStatus,
                                                ownAvatar = ownProfile.avatarUri,
                                                ownName = ownProfile.name,
                                                channels = channelChats,
                                                channelsLoaded = channelsLoaded,
                                                onOpenChannel = openChat,
                                                onAddChannel = { showChannelActions = true },
                                                hiddenSenders = hiddenStatusSenders.orEmpty(),
                                                onSetHidden = updatesViewModel::setHidden
                                            )

                                            BottomDest.SETTINGS -> SettingsScreen(
                                                onNavigateToCategory = { settingsCategory = it }
                                            )

                                            BottomDest.CALLS -> CallsScreen(
                                                chats = chats,
                                                bottomPadding = FloatingNavClearance,
                                                onOpenChat = openChat
                                            )
                                        }
                                    }
                                }
                            }
                            SettingsCategoryLayer(
                                categoryId = settingsCategory,
                                onBack = { settingsCategory = null }
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = selectedBottom == BottomDest.CHATS && !selectionMode && !searchActive &&
                            !themeSettings.homeHideNewChat,
                        enter = androidx.compose.animation.scaleIn(com.whatsgo2.app.ui.theme.spatialFast()) +
                            androidx.compose.animation.fadeIn(com.whatsgo2.app.ui.theme.effectsDefault()),
                        exit = androidx.compose.animation.scaleOut(com.whatsgo2.app.ui.theme.effectsFast()) +
                            androidx.compose.animation.fadeOut(com.whatsgo2.app.ui.theme.effectsFast()),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 16.dp, bottom = FloatingNavClearance - 6.dp)
                    ) {
                        androidx.compose.material3.FloatingActionButton(
                            onClick = { showNewChat = true },
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ) {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.Icons.AutoMirrored.Filled.Chat,
                                contentDescription = stringResource(R.string.ui_new_chat)
                            )
                        }
                    }

                    FloatingBottomNav(
                        selected = BottomDest.entries[bottomPagerState.currentPage],
                        onSelect = { newDest ->
                            if (newDest.ordinal == bottomPagerState.currentPage) return@FloatingBottomNav
                            focusManager.clearFocus()
                            searchActive = false
                            coroutineScope.launch { bottomPagerState.scrollToPage(newDest.ordinal) }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 20.dp)
                    )

                    AppearanceShortcutLayer(
                        com.whatsgo2.app.ui.theme.AppearanceScreen.HOME, showHomeSettings
                    ) { showHomeSettings = false }

                    ProfileSettingsOverlay(
                        visible = showProfileSettings,
                        onDismiss = { showProfileSettings = false }
                    )
                    ArchivedChatsOverlay(
                        visible = showArchived, chats = archivedChats,
                        onBack = { showArchived = false },
                        onChatClick = openChat,
                        onUnarchive = { chatListViewModel.setArchived(it, false) },
                        onDelete = { chatListViewModel.deleteChats(it) },
                        onAvatarNeeded = chatListViewModel::requestAvatarRefresh,
                        onAvatarClick = { profileCardChatId = it.id },
                        wallpaperUri = themeSettings.homeWallpaperUri,
                        wallpaperDim = themeSettings.homeWallpaperDim
                    )
                    if (showDeleteDialog) {
                        DeleteChatsDialog(
                            count = selectedIds.size,
                            onConfirm = {
                                chatListViewModel.deleteChats(selectedIds)
                                selectedIds = emptySet()
                                showDeleteDialog = false
                            },
                            onDismiss = { showDeleteDialog = false }
                        )
                    }

                    if (showCallSettings) com.whatsgo2.app.ui.calls.CallSettingsSheet(onDismiss = { showCallSettings = false })
                    if (showLogoutDialog) {
                        LogoutDialog(
                            onConfirm = {
                                showLogoutDialog = false
                                isLoggingOut = true
                                chatListViewModel.logout { serverOk ->
                                    if (!serverOk) {
                                        isLoggingOut = false
                                    }
                                }
                            },
                            onDismiss = { showLogoutDialog = false }
                        )
                    }

                    if (isLoggingOut) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f))
                                .pointerInput(Unit) {},
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.CircularProgressIndicator()
                        }
                    }
                }
            }

            if (showStatusComposer) {
                StatusComposerSheet(
                    onDismiss = { showStatusComposer = false },
                    onPostText = { text, color -> updatesViewModel.postTextStatus(text, color) },
                    onPostImage = { path, caption -> updatesViewModel.postImageStatus(path, caption) },
                    onPostVideo = { path, caption -> updatesViewModel.postVideoStatus(path, caption) },
                    onPostVoice = updatesViewModel::postVoiceStatus
                )
            }

            com.whatsgo2.app.ui.theme.PredictiveBackLayer(visible = showNewChat, onBack = { showNewChat = false }) {
                NewChatScreen(
                    loadContacts = chatListViewModel::newChatContacts,
                    avatars = contactAvatars,
                    onAvatarNeeded = chatListViewModel::requestAvatarRefresh,
                    wallpaperUri = themeSettings.homeWallpaperUri,
                    wallpaperDim = themeSettings.homeWallpaperDim,
                    lookUpNumber = chatListViewModel::lookUpPhoneNumber,
                    own = remember(ownProfile.name, ownProfile.avatarUri) {
                        profileViewModel.ownJid.takeIf { it.contains('@') }?.let { raw ->
                            val jid = raw.substringBefore('@').substringBefore(':') + "@" + raw.substringAfter('@')
                            NewChatContact(
                                jid, ownProfile.name.ifBlank { jid.substringBefore("@") },
                                ownProfile.avatarUri?.let { android.net.Uri.parse(it) }?.takeIf { it.scheme == "file" }?.path
                            )
                        }
                    },
                    onBack = { showNewChat = false },
                    onAvatarClick = { contact -> contactCardName = contact.name; profileCardChatId = contact.id },
                    onOpenChat = { jid, name, avatar ->
                        showNewChat = false
                        onOpenChat(jid, name, avatar, false)
                    }
                )
            }

            if (showChannelActions) {
                ChannelActions(
                    viewModel = chatListViewModel,
                    onDismiss = { showChannelActions = false },
                    onOpenChannel = { jid, name ->
                        showChannelActions = false
                        onOpenChat(jid, name, null, true)
                    }
                )
            }

            UpdateDialogs(updateViewModel)

            // The support dialog only counts the time spent with the home screen completely clear.
            val updateState by updateViewModel.state.collectAsStateWithLifecycle()
            SupportPromptHost(
                calm = updateState == UpdateState.Idle && callState == null && historyProgress == null &&
                    settingsCategory == null && !selectionMode && !searchActive && !menuExpanded &&
                    !showProfileSettings && !showStatusComposer && !showNewChat && !showChannelActions &&
                    !showArchived && !showDeleteDialog && !showLogoutDialog && !isLoggingOut &&
                    profileCardChatId == null && infoChatId == null && photoViewerChatId == null
            )

            ProfileCardOverlay(
                chat = profileCardChat,
                onDismiss = { profileCardChatId = null },
                onChat = { c -> profileCardChatId = null; showNewChat = false; openChat(c) },
                onInfo = { c -> profileCardChatId = null; infoChatId = c.id },
                onOpenPhoto = { c -> profileCardChatId = null; photoViewerChatId = c.id }
            )
            ProfileInfoLayer(
                chat = infoChat,
                onDismiss = { infoChatId = null },
                onOpenPhoto = { photoViewerChatId = it.id },
                onMessage = { c -> infoChatId = null; openChat(c) }
            )
            ProfilePhotoViewer(
                chat = photoViewerChat,
                onDismiss = { photoViewerChatId = null }
            )


        }
        }
    }
}

/** One bottom-nav page, drawn over [wallpaperUri] when there is one. */
@Composable
private fun HomePage(wallpaperUri: String?, dim: Float, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize()) {
        WallpaperBackground(uri = wallpaperUri, dim = dim)
        Column(Modifier.fillMaxSize(), content = content)
    }
}

private val StringSetSaver = androidx.compose.runtime.saveable.Saver<Set<String>, ArrayList<String>>(
    save = { ArrayList(it) },
    restore = { it.toSet() }
)
