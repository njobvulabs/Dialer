package com.whatsgo2.app.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.settings.components.TonalIcon
import com.whatsgo2.app.ui.theme.GroupedItem

private const val EVERYONE = "all"
private const val CONTACTS = "contacts"
private const val NOBODY = "none"
private const val SAME_AS_LAST_SEEN = "match_last_seen"
/** Set on the phone: contacts except some people. It can be shown but not chosen here. */
private const val CONTACTS_EXCEPT = "contact_blacklist"

private class Choice(val value: String, @StringRes val label: Int)

private class Audience(
    /** The setting's name on the server. */
    val key: String,
    @StringRes val label: Int,
    @StringRes val title: Int,
    val icon: ImageVector,
    val choices: List<Choice>
)

private val people = listOf(
    Choice(EVERYONE, R.string.privacy_everyone),
    Choice(CONTACTS, R.string.privacy_my_contacts),
    Choice(NOBODY, R.string.privacy_nobody)
)

private val audiences = listOf(
    Audience("last", R.string.privacy_last_seen, R.string.privacy_last_seen_title, Icons.Filled.Schedule, people),
    Audience(
        "online", R.string.privacy_online, R.string.privacy_online_title, Icons.Filled.Circle,
        listOf(Choice(EVERYONE, R.string.privacy_everyone), Choice(SAME_AS_LAST_SEEN, R.string.privacy_same_as_last_seen))
    ),
    Audience("profile", R.string.ui_profile_photo, R.string.privacy_profile_title, Icons.Filled.AccountCircle, people),
    Audience("status", R.string.ui_about, R.string.privacy_about_title, Icons.Filled.Info, people),
    Audience("groupadd", R.string.privacy_groups, R.string.privacy_groups_title, Icons.Filled.GroupAdd, people)
)

@StringRes
private fun labelOf(audience: Audience, value: String?): Int? = when (value) {
    null, "" -> null
    CONTACTS_EXCEPT -> R.string.privacy_contacts_except
    else -> audience.choices.firstOrNull { it.value == value }?.label
}

/**
 * Who can see your last seen, online status, profile photo and about, and who can add you to
 * groups. These live on the WhatsApp server, so they follow your account to your other devices.
 */
@Composable
internal fun PrivacyAudienceCard(
    state: PrivacyState,
    saveFailed: Boolean,
    onRetry: () -> Unit,
    onChange: (name: String, value: String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Text(
        stringResource(R.string.privacy_who_can_see),
        Modifier.padding(start = 4.dp, bottom = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = cs.primary
    )
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        audiences.forEachIndexed { i, audience ->
            val values = (state as? PrivacyState.Loaded)?.values
            val summary = when (state) {
                PrivacyState.Loading -> stringResource(R.string.privacy_loading)
                PrivacyState.Failed -> stringResource(R.string.privacy_load_failed)
                is PrivacyState.Loaded -> labelOf(audience, values?.get(audience.key))?.let { stringResource(it) } ?: ""
            }
            GroupedItem(
                index = i, count = audiences.size,
                onClick = {
                    when (state) {
                        is PrivacyState.Loaded -> open = audience.key
                        PrivacyState.Failed -> onRetry()
                        PrivacyState.Loading -> {}
                    }
                }
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TonalIcon(audience.icon)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(audience.label), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(summary, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
    if (saveFailed) Text(
        stringResource(R.string.privacy_save_failed),
        Modifier.padding(start = 4.dp, top = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = cs.error
    )

    val editing = audiences.firstOrNull { it.key == open }
    val values = (state as? PrivacyState.Loaded)?.values
    if (editing != null && values != null) {
        AppBottomSheet(onDismiss = { open = null }) {
            Text(
                stringResource(editing.title),
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge
            )
            val current = values[editing.key]
            editing.choices.forEach { choice ->
                Row(
                    Modifier.fillMaxWidth()
                        .selectable(selected = current == choice.value, role = Role.RadioButton) {
                            onChange(editing.key, choice.value)
                            open = null
                        }
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = current == choice.value, onClick = null, modifier = Modifier.padding(12.dp))
                    Text(stringResource(choice.label), style = MaterialTheme.typography.bodyLarge)
                }
            }
            // a choice made on the phone that can't be picked here is shown, not lost
            if (current == CONTACTS_EXCEPT) Text(
                stringResource(R.string.privacy_contacts_except),
                Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.navigationBarsPadding().height(16.dp))
        }
    }
}
