package com.whatsgo2.app.ui.call

import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.components.ChatPicker
import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whatsgo2.app.ui.home.ChatItem
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import java.io.File

private fun userOf(jid: String) = jid.substringBefore(':').substringBefore('@')

@Composable
fun AddParticipantSheet(
    chats: List<ChatItem>,
    alreadyInCall: Set<String>,                 // JIDs of people on the call (self excluded by the caller)
    onAdd: (List<ChatItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val excluded = remember(alreadyInCall) { alreadyInCall.map(::userOf).toSet() }
    AppBottomSheet(onDismiss = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Text(
                stringResource(R.string.ui_add_to_call),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace, letterSpacing = 1.6.sp,
                color = scheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.ui_who_should_join), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            ChatPicker(
                chats = chats,
                eligible = { !it.isGroup && !it.isChannel && userOf(it.id) !in excluded },
                searchHint = stringResource(R.string.ui_search_people),
                emptyText = stringResource(R.string.ui_no_one_else_to_add_yet),
                listMaxHeight = 420.dp
            ) { picked ->
                AnimatedVisibility(
                    visible = picked.isNotEmpty(),
                    enter = expandVertically(spatialDefault()) + fadeIn(effectsDefault()),
                    exit = shrinkVertically(spatialDefault()) + fadeOut(effectsFast())
                ) {
                    Column {
                        Spacer(Modifier.height(16.dp))
                        CallPillButton(
                            label = if (picked.size == 1) stringResource(R.string.ui_add_1_person) else stringResource(R.string.ui_add_x_people, picked.size),
                            icon = Icons.Filled.PersonAdd,
                            container = scheme.primary, content = scheme.onPrimary,
                            onClick = { onAdd(picked) },
                            modifier = Modifier.fillMaxWidth(), height = 64.dp
                        )
                    }
                }
            }
        }
    }
}
