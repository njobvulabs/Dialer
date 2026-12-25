package com.whatsgo2.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.ui.components.Avatar
import com.whatsgo2.app.ui.components.AvatarFallback
import com.whatsgo2.app.ui.theme.WallpaperBackground
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** A saved contact who is on WhatsApp. */
data class NewChatContact(val jid: String, val name: String, val avatarPath: String?)

private sealed interface NumberCheck {
    data object Idle : NumberCheck
    data object Checking : NumberCheck
    data object NotOnWhatsApp : NumberCheck
    data object Failed : NumberCheck
}

/**
 * Starts a chat: pick a saved contact, or type any phone number. Opened from the new chat
 * button on the chat list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatScreen(
    loadContacts: suspend () -> List<NewChatContact>,
    lookUpNumber: suspend (String) -> String?,
    own: NewChatContact? = null,
    onBack: () -> Unit,
    onOpenChat: (jid: String, name: String, avatarPath: String?) -> Unit,
    onAvatarClick: (ChatItem) -> Unit = {},
    avatars: Map<String, String> = emptyMap(),
    onAvatarNeeded: (String) -> Unit = {},
    wallpaperUri: String? = null,
    wallpaperDim: Float = 0f
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var contacts by remember { mutableStateOf<List<NewChatContact>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var numberOpen by rememberSaveable { mutableStateOf(false) }
    var number by rememberSaveable { mutableStateOf("") }
    var check by remember { mutableStateOf<NumberCheck>(NumberCheck.Idle) }
    LaunchedEffect(Unit) { contacts = loadContacts() }

    fun startNumberChat() {
        if (check == NumberCheck.Checking || number.count(Char::isDigit) < 7) return
        check = NumberCheck.Checking
        scope.launch {
            check = try {
                val jid = lookUpNumber(number)
                if (jid == null) NumberCheck.NotOnWhatsApp
                else {
                    onOpenChat(jid, PhoneFormatter.format(context, jid), null)
                    NumberCheck.Idle
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                NumberCheck.Failed
            }
        }
    }

    val shown = remember(contacts, query, own?.jid) {
        val all = contacts.orEmpty().filter { it.jid != own?.jid }
        val q = query.trim()
        if (q.isEmpty()) all
        else {
            val digits = q.filter(Char::isDigit)
            all.filter { c ->
                c.name.contains(q, ignoreCase = true) ||
                    (digits.isNotEmpty() && c.jid.substringBefore("@").contains(digits))
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        // the home screen's wallpaper carries on behind the contacts
        WallpaperBackground(uri = wallpaperUri, dim = wallpaperDim)
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.ui_new_chat), maxLines = 1)
                        contacts?.let {
                            Text(
                                pluralStringResource(R.plurals.ui_contacts_count, it.size, it.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text(stringResource(R.string.ui_search_name_or_number)) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, stringResource(R.string.ui_clear_search))
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )
            LazyColumn(
                Modifier.fillMaxSize().imePadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
            ) {
                item(key = "number") {
                    PhoneNumberCard(
                        open = numberOpen,
                        number = number,
                        check = check,
                        onOpen = { numberOpen = true },
                        onNumberChange = { number = it; check = NumberCheck.Idle },
                        onStart = ::startNumberChat
                    )
                }
                val ownShown = own?.takeIf { me ->
                    val q = query.trim()
                    q.isEmpty() || me.name.contains(q, ignoreCase = true) ||
                        q.filter(Char::isDigit).let { it.isNotEmpty() && me.jid.substringBefore("@").contains(it) }
                }
                val list = contacts
                when {
                    list == null -> item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    shown.isEmpty() && ownShown == null -> item(key = "empty") {
                        Text(
                            stringResource(if (list.isEmpty()) R.string.ui_no_contacts_on_whatsapp else R.string.ui_no_matching_contacts),
                            Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        item(key = "header") {
                            Text(
                                stringResource(R.string.ui_contacts_on_whatsapp),
                                Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (ownShown != null) item(key = "own") {
                            val photo = avatars[ownShown.jid] ?: ownShown.avatarPath
                            LaunchedEffect(ownShown.jid, photo == null) { if (photo == null) onAvatarNeeded(ownShown.jid) }
                            ContactRow(
                                contact = ownShown.copy(name = stringResource(R.string.ui_x_you, ownShown.name)),
                                photo = photo,
                                first = true,
                                last = shown.isEmpty(),
                                onClick = { onOpenChat(ownShown.jid, ownShown.name, photo) },
                                onAvatarClick = {
                                    onAvatarClick(ChatItem(id = ownShown.jid, name = ownShown.name, lastMessage = "", avatarPath = photo))
                                }
                            )
                        }
                        // grouped rows: big corners at both ends of the list, small ones where rows meet
                        itemsIndexed(shown, key = { _, c -> c.jid }) { index, contact ->
                            // photos are fetched as rows come into view, and show once saved
                            val photo = avatars[contact.jid] ?: contact.avatarPath
                            LaunchedEffect(contact.jid, photo == null) { if (photo == null) onAvatarNeeded(contact.jid) }
                            ContactRow(
                                contact = contact,
                                photo = photo,
                                first = index == 0 && ownShown == null,
                                last = index == shown.lastIndex,
                                onClick = { onOpenChat(contact.jid, contact.name, photo) },
                                onAvatarClick = {
                                    onAvatarClick(ChatItem(id = contact.jid, name = contact.name, lastMessage = "", avatarPath = photo))
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneNumberCard(
    open: Boolean,
    number: String,
    check: NumberCheck,
    onOpen: () -> Unit,
    onNumberChange: (String) -> Unit,
    onStart: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = cs.secondaryContainer,
        contentColor = cs.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            ListItem(
                headlineContent = { Text(stringResource(R.string.ui_message_a_phone_number)) },
                supportingContent = { Text(stringResource(R.string.ui_message_a_phone_number_hint)) },
                leadingContent = { Icon(Icons.Filled.Dialpad, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(enabled = !open, onClick = onOpen)
            )
            AnimatedVisibility(
                visible = open,
                enter = expandVertically(spatialDefault()) + fadeIn(effectsDefault()),
                exit = shrinkVertically(spatialDefault()) + fadeOut(effectsFast())
            ) {
                Column(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val error = when (check) {
                        NumberCheck.NotOnWhatsApp -> R.string.ui_number_not_on_whatsapp
                        NumberCheck.Failed -> R.string.ui_couldn_t_check_number
                        else -> null
                    }
                    OutlinedTextField(
                        value = number,
                        onValueChange = { onNumberChange(it.filter { c -> c.isDigit() || c in "+ -()" }.take(24)) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.ui_phone_number)) },
                        placeholder = { Text("+91 98765 43210") },
                        supportingText = { Text(stringResource(error ?: R.string.ui_include_country_code)) },
                        isError = error != null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { onStart() })
                    )
                    Button(
                        onClick = onStart,
                        enabled = check != NumberCheck.Checking && number.count(Char::isDigit) >= 7,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    ) {
                        if (check == NumberCheck.Checking) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Chat, null)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ui_start_chat))
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactRow(
    contact: NewChatContact, photo: String?, first: Boolean, last: Boolean,
    onClick: () -> Unit, onAvatarClick: () -> Unit
) {
    val context = LocalContext.current
    val top = if (first) 20.dp else 4.dp
    val bottom = if (last) 20.dp else 4.dp
    val phone = remember(contact.jid) { PhoneFormatter.format(context, contact.jid) }
    Surface(
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
    ) {
        ListItem(
            headlineContent = { Text(contact.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(phone, maxLines = 1) },
            leadingContent = {
                Avatar(
                    image = photo, size = 44.dp, fallback = AvatarFallback.Initial(contact.name),
                    modifier = Modifier.clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClickLabel = stringResource(R.string.ui_view_x_profile, contact.name),
                        onClick = onAvatarClick
                    )
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(onClick = onClick)
        )
    }
}
