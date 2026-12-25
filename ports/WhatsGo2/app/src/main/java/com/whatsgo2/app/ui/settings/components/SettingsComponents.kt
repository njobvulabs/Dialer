package com.whatsgo2.app.ui.settings.components

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.ui.settings.model.SettingDefinition
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.ui.theme.GroupedItem
import com.whatsgo2.app.ui.theme.GroupedToggleItem
import com.whatsgo2.app.ui.theme.MorphCard
import com.whatsgo2.app.ui.user.components.ProfileAvatarImage

@Composable
fun TonalIcon(
    icon: ImageVector,
    bg: Color = MaterialTheme.colorScheme.secondaryContainer,
    tint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    size: Int = 44
) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint)
    }
}

/** Settings hero: the one expressive moment on the screen (tonal container, big avatar). */
@Composable
fun ProfileCard(
    name: String,
    about: String,
    phone: String,
    avatarUri: String?,
    onEditClick: () -> Unit
) {
    MorphCard(onClick = onEditClick, color = MaterialTheme.colorScheme.primaryContainer) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileAvatarImage(
                avatarUri = avatarUri,
                name = name,
                size = 72.dp,
                container = MaterialTheme.colorScheme.primary,
                content = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name.ifEmpty { stringResource(R.string.ui_your_name) },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    about.ifEmpty { stringResource(R.string.ui_hey_there_i_m_using_whatsgo) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalContentColor.current.copy(alpha = 0.8f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (phone.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        phone,
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalContentColor.current.copy(alpha = 0.65f)
                    )
                }
            }
            FilledIconButton(onClick = onEditClick) {
                Icon(Icons.Filled.Create, stringResource(R.string.ui_edit_profile), Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun CategoryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    index: Int = 0,
    count: Int = 1
) {
    GroupedItem(index = index, count = count, onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TonalIcon(icon)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Filled.ChevronRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
        }
    }
}

/** Toggle row with a check in the thumb when on. The whole row is the touch target. */
@Composable
fun SettingsToggleItem(
    icon: ImageVector?,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    index: Int = 0,
    count: Int = 1,
    /** Drawn under the row, inside the same container. */
    footer: @Composable () -> Unit = {}
) {
    val titleColor = if (enabled) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    GroupedToggleItem(
        checked = checked, onCheckedChange = onCheckedChange,
        index = index, count = count, enabled = enabled
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { TonalIcon(it); Spacer(Modifier.width(14.dp)) }
            Column(Modifier.weight(1f)) {
                Text(
                    title, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium, color = titleColor
                )
                Text(
                    subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                thumbContent = if (checked) {
                    { Icon(Icons.Filled.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
        footer()
    }
}

@Composable
fun ToggleCard(
    def: SettingDefinition,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    index: Int = 0,
    count: Int = 1,
    /** False while a toggle this one depends on is off. */
    dependencyMet: Boolean = true,
    footer: @Composable () -> Unit = {}
) {
    val isEnabled = dependencyMet && (def.enabledIf?.invoke() ?: true)
    val subtitleRes = if (!isEnabled && def.disabledSubtitle != 0) def.disabledSubtitle else def.subtitle
    val subtitle = if (subtitleRes != 0) stringResource(subtitleRes) else ""
    SettingsToggleItem(
        icon = def.icon, title = stringResource(def.title), subtitle = subtitle,
        checked = checked && isEnabled, onCheckedChange = onCheckedChange,
        enabled = isEnabled, index = index, count = count, footer = footer
    )
}

/** A compact warning inside a setting's own container, with the button that fixes it. */
@Composable
fun BlockedSettingNotice(text: String, action: String, onAction: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        color = cs.errorContainer, contentColor = cs.onErrorContainer,
        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onAction, colors = ButtonDefaults.textButtonColors(contentColor = cs.onErrorContainer)) {
                Text(action, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Single choice as a connected button group; the selected segment becomes a pill. */
@Composable
fun SingleSelectCard(
    def: SettingDefinition,
    selectedKey: String,
    onOptionSelected: (String) -> Unit,
    index: Int = 0,
    count: Int = 1
) {
    GroupedItem(index = index, count = count) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            def.icon?.let {
                TonalIcon(
                    it,
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer
                )
                Spacer(Modifier.width(14.dp))
            }
            Text(stringResource(def.title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(12.dp))
        ConnectedChoiceRow(
            options = def.options.map { ChoiceOption(stringResource(it.label), it.icon) },
            selectedIndex = def.options.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0),
            onSelect = { onOptionSelected(def.options[it].key) }
        )
    }
}

@Composable
fun ActionCard(
    def: SettingDefinition,
    onClick: () -> Unit,
    index: Int = 0,
    count: Int = 1
) {
    val cs = MaterialTheme.colorScheme
    GroupedItem(
        index = index, count = count, onClick = onClick,
        color = if (def.isDestructive) cs.errorContainer.copy(alpha = 0.4f) else cs.surfaceContainer
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            def.icon?.let {
                TonalIcon(
                    it,
                    bg = if (def.isDestructive) cs.errorContainer else cs.secondaryContainer,
                    tint = if (def.isDestructive) cs.error else cs.onSecondaryContainer
                )
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(def.title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
                    color = if (def.isDestructive) cs.error else cs.onSurface
                )
                Text(
                    if (def.subtitle != 0) stringResource(def.subtitle) else "", style = MaterialTheme.typography.bodySmall,
                    color = if (def.isDestructive) cs.error.copy(alpha = 0.7f) else cs.onSurfaceVariant
                )
            }
            Icon(Icons.Filled.ChevronRight, null, tint = cs.onSurfaceVariant.copy(alpha = 0.6f))
        }
    }
}

@Composable
fun LogoutDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Logout, null, Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        },
        title = { Text(stringResource(R.string.ui_log_out_2), style = MaterialTheme.typography.headlineSmall) },
        text = {
            Text(
                stringResource(R.string.ui_you_will_stop_receiving_messages_until),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) { Text(stringResource(com.whatsgo2.app.R.string.ui_log_out)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(com.whatsgo2.app.R.string.ui_cancel)) } }
    )
}