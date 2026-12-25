package com.whatsgo2.app.ui.group

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.R
import com.whatsgo2.app.core.GroupInfoData
import com.whatsgo2.app.core.GroupMember
import com.whatsgo2.app.core.MemberAction
import com.whatsgo2.app.core.canAddMembers
import com.whatsgo2.app.core.canEditInfo
import com.whatsgo2.app.core.canManage
import com.whatsgo2.app.core.copyUriToCacheFile
import com.whatsgo2.app.core.iAmAdmin
import com.whatsgo2.app.core.isMember
import com.whatsgo2.app.di.appViewModel
import com.whatsgo2.app.ui.TimeFormatter
import com.whatsgo2.app.ui.chat.ViewerAction
import com.whatsgo2.app.ui.chat.timerLabel
import com.whatsgo2.app.ui.components.Avatar
import com.whatsgo2.app.ui.components.ConfirmDialog
import com.whatsgo2.app.ui.components.PersonPhotoContent
import com.whatsgo2.app.ui.components.PhotoViewerDialog
import com.whatsgo2.app.ui.components.SquareCropDialog
import com.whatsgo2.app.ui.chat.AttachmentLibrary
import com.whatsgo2.app.ui.chat.AttachmentLibrarySheet
import com.whatsgo2.app.ui.chat.LibraryMediaKind
import com.whatsgo2.app.ui.home.ChatItem
import com.whatsgo2.app.ui.home.ProfileAction
import com.whatsgo2.app.ui.home.ProfileActionTile
import com.whatsgo2.app.ui.home.ProfileHero
import com.whatsgo2.app.ui.home.SettingsCategoryTopBar
import com.whatsgo2.app.ui.home.rememberProfilePhotos
import com.whatsgo2.app.ui.settings.components.SettingsToggleItem
import com.whatsgo2.app.ui.settings.components.TonalIcon
import com.whatsgo2.app.ui.theme.GroupedItem
import com.whatsgo2.app.ui.theme.PredictiveBackLayer
import com.whatsgo2.app.ui.theme.SettingsSectionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val NAME_LIMIT = 100
private const val DESCRIPTION_LIMIT = 2048
private const val DESCRIPTION_COLLAPSED_LINES = 4
private const val SEARCHABLE_MEMBER_COUNT = 12

private enum class Sheet { NAME, TIMER, INVITE, ADD_MEMBERS, REQUESTS, LINK_GROUP }

private class Confirmation(val title: String, val body: String, val confirm: String, val run: () -> Unit)

/**
 * Group info and every group setting. What you can change follows the group's permissions; anything
 * you can't change is either hidden or shown read-only.
 *
 * [onMessageGroup] shows a Message button (used outside the chat itself); [onOpenChat] lets you
 * message a member.
 */
@Composable
fun GroupInfoScreen(
    jid: String,
    fallbackName: String,
    fallbackAvatar: String?,
    onBack: () -> Unit,
    onMessageGroup: (() -> Unit)? = null,
    onOpenChat: ((ChatItem) -> Unit)? = null,
    viewModel: GroupInfoViewModel = appViewModel(key = "group-info:$jid")
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val scope = rememberCoroutineScope()
    LaunchedEffect(jid) { viewModel.load(jid) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { Toast.makeText(context, resources.getString(it), Toast.LENGTH_SHORT).show() }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val info = state.info
    val name = info?.name?.takeIf { it.isNotBlank() } ?: fallbackName
    val photos = rememberProfilePhotos(jid, fallbackAvatar)
    val hasPhoto = photos.full != null || photos.preview != null

    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var selectedMember by remember { mutableStateOf<GroupMember?>(null) }
    var confirmation by remember { mutableStateOf<Confirmation?>(null) }
    var showPermissions by rememberSaveable { mutableStateOf(false) }
    var showPhoto by rememberSaveable { mutableStateOf(false) }
    var cropPath by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }

    // the photo is copied first, then cropped square: a group photo has no free crop
    fun useUri(uri: android.net.Uri) {
        scope.launch {
            val path = withContext(Dispatchers.IO) { copyUriToCacheFile(context, uri, "jpg") }
            if (path != null) cropPath = path
            else Toast.makeText(context, resources.getString(R.string.ui_couldn_t_use_that_photo), Toast.LENGTH_SHORT).show()
        }
    }
    // the app's own gallery first; Android's picker stays one tap away inside it
    val systemPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) useUri(uri)
    }
    var showLibrary by rememberSaveable { mutableStateOf(false) }
    val pickPhoto = { showLibrary = true }

    if (showLibrary) AttachmentLibrarySheet(
        library = AttachmentLibrary.GALLERY,
        kinds = setOf(LibraryMediaKind.PHOTO),
        selectionLimit = 1,
        onDismiss = { showLibrary = false },
        onOpenSystemPicker = {
            showLibrary = false
            systemPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onConfirm = { uris ->
            showLibrary = false
            uris.firstOrNull()?.let(::useUri)
        }
    )

    fun confirmRemovePhoto() {
        confirmation = Confirmation(
            resources.getString(R.string.ui_remove_group_photo),
            resources.getString(R.string.ui_remove_group_photo_body),
            resources.getString(R.string.ui_remove)
        ) { viewModel.removePhoto() }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            SettingsCategoryTopBar(title = stringResource(R.string.ui_group_info), onBack = onBack)
            // fixed-height slot, so the list doesn't jump when a change starts
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "hero") {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box {
                            ProfileHero(
                                chat = ChatItem(jid, name, "", isGroup = true, avatarPath = fallbackAvatar),
                                photos = photos, size = 144.dp,
                                onClick = {
                                    if (!hasPhoto && !photos.loadingFull && info?.canEditInfo == true) pickPhoto()
                                    else showPhoto = true
                                }
                            )
                            if (info?.canEditInfo == true) {
                                FilledIconButton(
                                    onClick = pickPhoto, enabled = !state.busy,
                                    modifier = Modifier.align(Alignment.BottomEnd).size(48.dp)
                                ) { Icon(Icons.Filled.CameraAlt, stringResource(R.string.ui_change_group_photo)) }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false)
                            )
                            if (info?.canEditInfo == true) {
                                IconButton(onClick = { sheet = Sheet.NAME }, enabled = !state.busy) {
                                    Icon(Icons.Filled.Edit, stringResource(R.string.ui_change_group_name))
                                }
                            }
                        }
                        Text(
                            if (info == null) stringResource(R.string.ui_group)
                            else stringResource(R.string.ui_group_x_members, info.memberCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (info == null) {
                    item(key = "loading") {
                        Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (state.loading) CircularProgressIndicator()
                            else Text(
                                stringResource(R.string.ui_group_info_unavailable),
                                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    return@LazyColumn
                }

                item(key = "actions") {
                    val actions = buildList {
                        onMessageGroup?.let {
                            add(ProfileAction(Icons.AutoMirrored.Filled.Chat, stringResource(R.string.ui_message), filled = true, onClick = it))
                        }
                        if (info.canAddMembers) {
                            add(ProfileAction(Icons.Filled.PersonAdd, stringResource(R.string.ui_add)) { sheet = Sheet.ADD_MEMBERS })
                        }
                        if (info.isMember && info.inviteLink.isNotBlank()) {
                            add(ProfileAction(Icons.Filled.Link, stringResource(R.string.ui_link)) { sheet = Sheet.INVITE })
                        }
                    }
                    if (actions.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            actions.forEachIndexed { i, action ->
                                ProfileActionTile(action, index = i, count = actions.size, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                if (!info.isMember) {
                    item(key = "not-member") {
                        GroupedItem { Text(stringResource(R.string.ui_not_in_group), style = MaterialTheme.typography.bodyLarge) }
                        Spacer(Modifier.height(12.dp))
                    }
                }

                if (info.description.isNotBlank() || info.canEditInfo) {
                    item(key = "description") {
                        DescriptionCard(info, enabled = !state.busy, onSave = viewModel::setDescription)
                    }
                }

                item(key = "settings") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Spacer(Modifier.height(16.dp))
                        SettingsSectionLabel(stringResource(R.string.ui_group_settings))
                        val showInvite = info.isMember && info.inviteLink.isNotBlank()
                        val showRequests = info.iAmAdmin && info.joinApproval
                        val count = 2 + (if (showInvite) 1 else 0) + (if (showRequests) 1 else 0)
                        var index = 0
                        InfoRow(
                            Icons.Filled.Timer, stringResource(R.string.ui_disappearing_messages_2),
                            timerLabel(resources, info.ephemeralSeconds), index++, count,
                            onClick = if (info.canEditInfo && !state.busy) ({ sheet = Sheet.TIMER }) else null
                        )
                        if (showInvite) InfoRow(
                            Icons.Filled.Link, stringResource(R.string.ui_invite_link), info.inviteLink, index++, count,
                            onClick = { sheet = Sheet.INVITE }
                        )
                        if (showRequests) InfoRow(
                            Icons.Filled.HowToReg, stringResource(R.string.ui_join_requests),
                            if (state.requests.isEmpty()) stringResource(R.string.ui_no_join_requests)
                            else pluralStringResource(R.plurals.ui_people_waiting, state.requests.size, state.requests.size),
                            index++, count, badge = state.requests.size,
                            onClick = { viewModel.refreshRequests(); sheet = Sheet.REQUESTS }
                        )
                        InfoRow(
                            Icons.Filled.Security, stringResource(R.string.ui_group_permissions),
                            stringResource(
                                if (info.iAmAdmin) R.string.ui_group_permissions_admin_body
                                else R.string.ui_group_permissions_member_body
                            ),
                            index, count, onClick = { showPermissions = true }
                        )
                    }
                }

                if (info.linkedParent.isNotBlank()) {
                    item(key = "parent") {
                        Column {
                            Spacer(Modifier.height(16.dp))
                            InfoRow(
                                Icons.Filled.Groups, stringResource(R.string.ui_community),
                                state.communityName.ifBlank { stringResource(R.string.ui_part_of_a_community) }, 0, 1
                            )
                        }
                    }
                }

                if (info.isCommunity) {
                    item(key = "community") {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Spacer(Modifier.height(16.dp))
                            SettingsSectionLabel(stringResource(R.string.ui_community_groups))
                            val count = state.communityGroups.size + if (info.iAmAdmin) 1 else 0
                            if (info.iAmAdmin) InfoRow(
                                Icons.Filled.GroupAdd, stringResource(R.string.ui_add_existing_group), null, 0, count,
                                onClick = if (!state.busy) ({ sheet = Sheet.LINK_GROUP }) else null
                            )
                            state.communityGroups.forEachIndexed { i, group ->
                                val index = i + if (info.iAmAdmin) 1 else 0
                                GroupedItem(index = index, count = count) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TonalIcon(Icons.Filled.Group)
                                        Spacer(Modifier.width(16.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(group.name, style = MaterialTheme.typography.bodyLarge)
                                            if (group.isDefault) Text(
                                                stringResource(R.string.ui_announcement_group),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        // the announcement group is part of the community itself
                                        if (info.iAmAdmin && !group.isDefault) IconButton(
                                            enabled = !state.busy,
                                            onClick = {
                                                confirmation = Confirmation(
                                                    resources.getString(R.string.ui_remove_x_from_community, group.name),
                                                    resources.getString(R.string.ui_remove_from_community_body),
                                                    resources.getString(R.string.ui_remove)
                                                ) { viewModel.unlinkGroup(group.jid) }
                                            }
                                        ) { Icon(Icons.Filled.LinkOff, stringResource(R.string.ui_remove_x_from_community, group.name)) }
                                    }
                                }
                            }
                        }
                    }
                }

                val members = if (query.isBlank()) info.members
                else info.members.filter { it.name.contains(query.trim(), ignoreCase = true) }
                item(key = "members-header") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Spacer(Modifier.height(16.dp))
                        SettingsSectionLabel(stringResource(R.string.ui_x_members, info.memberCount))
                        if (info.memberCount > SEARCHABLE_MEMBER_COUNT) {
                            OutlinedTextField(
                                value = query, onValueChange = { query = it }, singleLine = true,
                                shape = androidx.compose.foundation.shape.CircleShape,
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                placeholder = { Text(stringResource(R.string.ui_search_people)) },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            )
                        }
                    }
                }
                if (info.canAddMembers && query.isBlank()) {
                    item(key = "add-member") {
                        InfoRow(
                            Icons.Filled.PersonAdd, stringResource(R.string.ui_add_members), null,
                            0, members.size + 1, onClick = if (!state.busy) ({ sheet = Sheet.ADD_MEMBERS }) else null
                        )
                    }
                }
                val offset = if (info.canAddMembers && query.isBlank()) 1 else 0
                items(members.size, key = { "m:" + members[it].jid }) { i ->
                    val member = members[i]
                    LaunchedEffect(member.jid) { viewModel.requestAvatar(member.jid) }
                    val hasActions = !member.isMe && (onOpenChat != null || info.canManage(member))
                    MemberRow(
                        member, state.avatars[member.jid], i + offset, members.size + offset,
                        onClick = if (hasActions) ({ selectedMember = member }) else null
                    )
                }

                item(key = "footer") {
                    Column {
                        if (info.createdAt > 0) {
                            val date = TimeFormatter.date(info.createdAt * 1000)
                            Text(
                                if (info.createdBy.isBlank()) stringResource(R.string.ui_created_on_x, date)
                                else stringResource(R.string.ui_created_by_x_on_y, info.createdBy, date),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                            )
                        }
                        if (info.isMember) {
                            Spacer(Modifier.height(8.dp))
                            GroupedItem(
                                color = MaterialTheme.colorScheme.errorContainer,
                                enabled = !state.busy,
                                onClick = {
                                    confirmation = Confirmation(
                                        resources.getString(R.string.ui_leave_x, name),
                                        resources.getString(R.string.ui_leave_group_body),
                                        resources.getString(R.string.ui_leave)
                                    ) { viewModel.leave() }
                                }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Spacer(Modifier.width(16.dp))
                                    Text(
                                        stringResource(R.string.ui_leave_group), style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        PredictiveBackLayer(visible = showPermissions && info != null, onBack = { showPermissions = false }) {
            if (info != null) PermissionsPage(info, state.busy, viewModel) { showPermissions = false }
        }
    }

    if (info != null) when (sheet) {
        Sheet.NAME -> EditTextDialog(
            stringResource(R.string.ui_group_name), info.name, NAME_LIMIT, singleLine = true, allowEmpty = false,
            onSave = { viewModel.rename(it); sheet = null }, onDismiss = { sheet = null }
        )
        Sheet.TIMER -> TimerSheet(
            info.ephemeralSeconds,
            onPick = { viewModel.setDisappearing(it); sheet = null }, onDismiss = { sheet = null }
        )
        Sheet.INVITE -> InviteSheet(
            info.inviteLink, canReset = info.iAmAdmin && !state.busy,
            onReset = {
                sheet = null
                confirmation = Confirmation(
                    resources.getString(R.string.ui_reset_link),
                    resources.getString(R.string.ui_reset_link_body),
                    resources.getString(R.string.ui_reset)
                ) { viewModel.resetInviteLink() }
            },
            onDismiss = { sheet = null }
        )
        Sheet.ADD_MEMBERS -> AddMembersSheet(
            candidates = viewModel::addCandidates,
            onAdd = { picked ->
                viewModel.updateMembers(picked.associate { it.id to it.name }, MemberAction.ADD)
                sheet = null
            },
            onDismiss = { sheet = null }
        )
        Sheet.REQUESTS -> JoinRequestsSheet(
            state.requests, state.avatars, state.busy,
            onResolve = viewModel::resolveRequest, onDismiss = { sheet = null }
        )
        Sheet.LINK_GROUP -> LinkGroupSheet(
            candidates = viewModel::communityCandidates,
            onPick = { viewModel.linkGroup(it.id); sheet = null }, onDismiss = { sheet = null }
        )
        null -> Unit
    }

    selectedMember?.let { chosen ->
        // follow the live list: their role may change, or they may leave, while the sheet is open
        val member = info?.members?.firstOrNull { it.jid == chosen.jid }
        if (member == null) {
            LaunchedEffect(chosen.jid) { selectedMember = null }
        } else {
            val manage = info.canManage(member) && !state.busy
            val avatar = state.avatars[member.jid]
            val person = mapOf(member.jid to member.name)
            MemberSheet(
                member, avatar,
                onMessage = onOpenChat?.let { open ->
                    { selectedMember = null; open(ChatItem(member.jid, member.name, "", avatarPath = avatar)) }
                },
                onToggleAdmin = if (manage) ({
                    viewModel.updateMembers(person, if (member.isAdmin) MemberAction.DEMOTE else MemberAction.PROMOTE)
                    selectedMember = null
                }) else null,
                onRemove = if (manage) ({
                    selectedMember = null
                    confirmation = Confirmation(
                        resources.getString(R.string.ui_remove_x_from_group, member.name),
                        resources.getString(R.string.ui_remove_member_body),
                        resources.getString(R.string.ui_remove)
                    ) { viewModel.updateMembers(person, MemberAction.REMOVE) }
                }) else null,
                onDismiss = { selectedMember = null }
            )
        }
    }

    confirmation?.let { c ->
        ConfirmDialog(
            title = c.title, text = c.body, confirmLabel = c.confirm, destructive = true,
            onConfirm = { confirmation = null; c.run() }, onDismiss = { confirmation = null }
        )
    }

    if (state.failures.isNotEmpty()) {
        FailuresDialog(state.failures, info?.inviteLink.orEmpty(), viewModel::dismissFailures)
    }

    if (showPhoto) {
        val changeLabel = stringResource(R.string.ui_change)
        val removeLabel = stringResource(R.string.ui_remove)
        val actions = if (info?.canEditInfo != true) emptyList() else buildList {
            add(ViewerAction(Icons.Filled.CameraAlt, changeLabel) { showPhoto = false; pickPhoto() })
            if (hasPhoto) add(ViewerAction(Icons.Filled.Delete, removeLabel) { showPhoto = false; confirmRemovePhoto() })
        }
        PhotoViewerDialog(onDismiss = { showPhoto = false }) {
            PersonPhotoContent(jid, name, fallbackAvatar, onDismiss = { showPhoto = false }, actions = actions)
        }
    }

    cropPath?.let { path ->
        fun close() {
            File(path).delete()
            cropPath = null
        }
        SquareCropDialog(
            path, stringResource(R.string.ui_set_group_photo),
            onCropped = { viewModel.setPhoto(it); close() }, onDismiss = { close() }
        )
    }
}

/** A settings row: tonal icon, title and current value, optionally pressable. */
@Composable
private fun InfoRow(
    icon: ImageVector,
    title: String,
    value: String?,
    index: Int,
    count: Int,
    badge: Int = 0,
    onClick: (() -> Unit)? = null
) {
    GroupedItem(index = index, count = count, onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TonalIcon(icon)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                if (value != null) Text(
                    value, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            if (badge > 0) {
                Spacer(Modifier.width(8.dp))
                Badge(containerColor = MaterialTheme.colorScheme.primary) { Text(badge.toString()) }
            }
        }
    }
}

@Composable
private fun DescriptionCard(info: GroupInfoData, enabled: Boolean, onSave: (String) -> Unit) {
    var expanded by rememberSaveable(info.description) { mutableStateOf(false) }
    var overflows by remember(info.description) { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf(info.description) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val cs = MaterialTheme.colorScheme
    val length = draft.codePointCount(0, draft.length)
    val changed = draft.trim() != info.description.trim()
    val startEditing = {
        draft = info.description
        editing = true
    }
    androidx.compose.runtime.LaunchedEffect(editing) { if (editing) focus.requestFocus() }
    GroupedItem(onClick = if (info.canEditInfo && enabled && !editing) startEditing else null) {
        Column(Modifier.fillMaxWidth().animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.ui_description), style = MaterialTheme.typography.labelLarge,
                    color = cs.primary, modifier = Modifier.weight(1f)
                )
                if (info.canEditInfo && !editing) Icon(
                    Icons.Filled.Edit, stringResource(R.string.ui_change_description),
                    tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            if (editing) {
                androidx.compose.material3.TextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(stringResource(R.string.ui_add_a_description)) },
                    isError = length > DESCRIPTION_LIMIT,
                    supportingText = { Text(stringResource(R.string.ui_x_of_y_characters, length, DESCRIPTION_LIMIT)) },
                    maxLines = 8,
                    colors = androidx.compose.material3.TextFieldDefaults.colors(
                        focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        errorContainerColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { editing = false }) { Text(stringResource(R.string.ui_cancel)) }
                    Spacer(Modifier.width(8.dp))
                    androidx.compose.material3.Button(
                        onClick = { onSave(draft.trim()); editing = false },
                        enabled = enabled && changed && length <= DESCRIPTION_LIMIT
                    ) { Text(stringResource(R.string.ui_save)) }
                }
            } else {
                Text(
                    info.description.ifBlank { stringResource(R.string.ui_add_a_description) },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (info.description.isBlank()) cs.onSurfaceVariant else cs.onSurface,
                    maxLines = if (expanded) Int.MAX_VALUE else DESCRIPTION_COLLAPSED_LINES,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow }
                )
                if (overflows) TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(if (expanded) R.string.ui_show_less else R.string.ui_read_more))
                }
            }
        }
    }
}

@Composable
private fun MemberRow(member: GroupMember, avatar: String?, index: Int, count: Int, onClick: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    GroupedItem(index = index, count = count, onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Avatar(image = avatar, size = 44.dp)
            Spacer(Modifier.width(16.dp))
            Text(
                if (member.isMe) stringResource(R.string.ui_you) else member.name,
                style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (member.isAdmin || member.isSuperAdmin) {
                Spacer(Modifier.width(8.dp))
                Surface(shape = androidx.compose.foundation.shape.CircleShape, color = cs.primaryContainer) {
                    Text(
                        stringResource(if (member.isSuperAdmin) R.string.ui_group_admin else R.string.ui_admin),
                        style = MaterialTheme.typography.labelMedium, color = cs.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/** Who may do what. Switches read as "members can…", and only admins can move them. */
@Composable
private fun PermissionsPage(info: GroupInfoData, busy: Boolean, viewModel: GroupInfoViewModel, onBack: () -> Unit) {
    val enabled = info.iAmAdmin && !busy
    Column(Modifier.fillMaxSize()) {
        SettingsCategoryTopBar(title = stringResource(R.string.ui_group_permissions), onBack = onBack)
        Box(Modifier.fillMaxWidth().height(4.dp)) { if (busy) LinearProgressIndicator(Modifier.fillMaxWidth()) }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item { SettingsSectionLabel(stringResource(R.string.ui_members_can)) }
            item {
                SettingsToggleItem(
                    Icons.Filled.Edit, stringResource(R.string.ui_perm_edit_settings),
                    stringResource(R.string.ui_perm_edit_settings_body), checked = !info.locked,
                    onCheckedChange = { viewModel.setOnlyAdminsEditInfo(!it) }, enabled = enabled, index = 0, count = 3
                )
            }
            item {
                SettingsToggleItem(
                    Icons.AutoMirrored.Filled.Chat, stringResource(R.string.ui_send_messages),
                    stringResource(R.string.ui_perm_send_body), checked = !info.announce,
                    onCheckedChange = { viewModel.setOnlyAdminsSend(!it) }, enabled = enabled, index = 1, count = 3
                )
            }
            item {
                SettingsToggleItem(
                    Icons.Filled.PersonAdd, stringResource(R.string.ui_perm_add_members),
                    stringResource(R.string.ui_perm_add_members_body), checked = !info.adminAddOnly,
                    onCheckedChange = { viewModel.setOnlyAdminsAdd(!it) }, enabled = enabled, index = 2, count = 3
                )
            }
            item {
                Spacer(Modifier.height(16.dp))
                SettingsSectionLabel(stringResource(R.string.ui_admins))
            }
            item {
                SettingsToggleItem(
                    Icons.Filled.HowToReg, stringResource(R.string.ui_perm_approval),
                    stringResource(R.string.ui_perm_approval_body), checked = info.joinApproval,
                    onCheckedChange = viewModel::setJoinApproval, enabled = enabled, index = 0, count = 1
                )
            }
            item {
                Text(
                    stringResource(if (info.iAmAdmin) R.string.ui_perm_admin_hint else R.string.ui_perm_only_admins_hint),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    }
}
