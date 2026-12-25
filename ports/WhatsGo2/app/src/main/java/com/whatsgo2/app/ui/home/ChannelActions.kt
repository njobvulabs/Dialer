package com.whatsgo2.app.ui.home

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.core.ChannelPreview
import com.whatsgo2.app.core.copyUriToCacheFile
import com.whatsgo2.app.ui.chat.formatCount
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.components.Avatar
import com.whatsgo2.app.ui.components.AvatarFallback
import com.whatsgo2.app.ui.components.SquareCropDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ChannelStep { CHOOSE, CREATE, FOLLOW }

/** WhatsApp's limits for a channel's name and description. */
private const val NAME_LIMIT = 100
private const val DESCRIPTION_LIMIT = 2048

/** The sheet behind the Channels tab's add button: create a channel, or follow one by its link. */
@Composable
internal fun ChannelActions(
    viewModel: ChatListViewModel,
    onDismiss: () -> Unit,
    onOpenChannel: (jid: String, name: String) -> Unit
) {
    var step by rememberSaveable { mutableStateOf(ChannelStep.CHOOSE) }
    AppBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (step) {
                ChannelStep.CHOOSE -> {
                    Choice(Icons.Filled.Add, R.string.channel_create, R.string.channel_create_hint) { step = ChannelStep.CREATE }
                    Choice(Icons.Filled.Link, R.string.channel_follow_link, R.string.channel_follow_link_hint) {
                        step = ChannelStep.FOLLOW
                    }
                }
                ChannelStep.CREATE -> CreateChannel(viewModel, onOpenChannel)
                ChannelStep.FOLLOW -> FollowChannel(viewModel, onOpenChannel)
            }
        }
    }
}

@Composable
private fun Choice(icon: androidx.compose.ui.graphics.vector.ImageVector, title: Int, hint: Int, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(hint)) },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick)
    )
}

@Composable
private fun CreateChannel(viewModel: ChatListViewModel, onCreated: (jid: String, name: String) -> Unit) {
    val context = LocalContext.current
    val resources = LocalContext.current.resources
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var agreed by rememberSaveable { mutableStateOf(false) }
    var picturePath by rememberSaveable { mutableStateOf<String?>(null) }
    var cropPath by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val path = withContext(Dispatchers.IO) { copyUriToCacheFile(context, uri, "jpg") }
            if (path != null) cropPath = path
            else Toast.makeText(context, resources.getString(R.string.ui_couldn_t_use_that_photo), Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.channel_create), style = MaterialTheme.typography.headlineSmall)
        val pickLabel = stringResource(R.string.channel_add_picture)
        Avatar(
            image = picturePath, size = 88.dp, shape = CircleShape,
            fallback = AvatarFallback.Glyph(Icons.Filled.AddAPhoto),
            container = MaterialTheme.colorScheme.secondaryContainer,
            content = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.clip(CircleShape).clickable(enabled = !busy, onClickLabel = pickLabel, role = Role.Button) {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        )
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(NAME_LIMIT) },
            label = { Text(stringResource(R.string.channel_name)) },
            singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = description, onValueChange = { description = it.take(DESCRIPTION_LIMIT) },
            label = { Text(stringResource(R.string.channel_description_optional)) },
            maxLines = 4, enabled = !busy, modifier = Modifier.fillMaxWidth()
        )
        Row(
            Modifier.fillMaxWidth().toggleable(value = agreed, enabled = !busy, role = Role.Checkbox) { agreed = it },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Checkbox(checked = agreed, onCheckedChange = null, enabled = !busy)
            Text(stringResource(R.string.channel_terms), style = MaterialTheme.typography.bodyMedium)
        }
        Button(
            onClick = {
                busy = true
                scope.launch {
                    val title = name.trim()
                    viewModel.createChannel(title, description.trim(), picturePath)
                        .onSuccess { onCreated(it, title) }
                        .onFailure {
                            Toast.makeText(context, resources.getString(R.string.channel_create_failed), Toast.LENGTH_LONG).show()
                        }
                    busy = false
                }
            },
            enabled = !busy && agreed && name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(24.dp)) else Text(stringResource(R.string.channel_create))
        }
    }

    cropPath?.let { path ->
        SquareCropDialog(
            path, stringResource(R.string.channel_add_picture),
            onCropped = { picturePath = it.absolutePath; cropPath = null }, onDismiss = { cropPath = null }
        )
    }
}

@Composable
private fun FollowChannel(viewModel: ChatListViewModel, onOpen: (jid: String, name: String) -> Unit) {
    val context = LocalContext.current
    val resources = LocalContext.current.resources
    val scope = rememberCoroutineScope()
    var link by rememberSaveable { mutableStateOf("") }
    var found by remember { mutableStateOf<ChannelPreview?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun failed(message: Int) = Toast.makeText(context, resources.getString(message), Toast.LENGTH_SHORT).show()

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(stringResource(R.string.channel_follow_link), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = link, onValueChange = { link = it; found = null },
            label = { Text(stringResource(R.string.channel_link)) },
            singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth()
        )
        val preview = found
        if (preview != null) {
            ListItem(
                headlineContent = { Text(preview.name) },
                supportingContent = {
                    Column {
                        Text(stringResource(R.string.ui_channel_x_followers, formatCount(preview.subscribers)))
                        if (preview.description.isNotBlank()) Text(preview.description, maxLines = 4)
                    }
                },
                leadingContent = { Icon(Icons.Filled.Campaign, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
        }
        Button(
            onClick = {
                busy = true
                scope.launch {
                    when {
                        preview == null -> viewModel.previewChannel(link)
                            .onSuccess { found = it }
                            .onFailure { failed(R.string.channel_not_found) }
                        preview.followed -> onOpen(preview.jid, preview.name)
                        else -> viewModel.followChannel(preview.jid)
                            .onSuccess { onOpen(preview.jid, preview.name) }
                            .onFailure { failed(R.string.channel_follow_failed) }
                    }
                    busy = false
                }
            },
            enabled = !busy && link.isNotBlank(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(24.dp))
            else Text(stringResource(when {
                preview == null -> R.string.channel_find
                preview.followed -> R.string.channel_open
                else -> R.string.channel_follow
            }))
        }
    }
}
