package com.whatsgo2.app.ui.chat

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whatsgo2.app.R
import com.whatsgo2.app.core.PhoneFormatter
import com.whatsgo2.app.core.POLL_MAX_OPTION
import com.whatsgo2.app.core.POLL_MAX_OPTIONS
import com.whatsgo2.app.core.POLL_MAX_QUESTION
import com.whatsgo2.app.core.POLL_MIN_OPTIONS
import com.whatsgo2.app.core.PollOptionTally
import com.whatsgo2.app.core.PollVoter
import com.whatsgo2.app.core.PollTally
import com.whatsgo2.app.core.cleanPollOption
import com.whatsgo2.app.core.db.OWN_REACTOR
import com.whatsgo2.app.core.db.PollVoteDao
import com.whatsgo2.app.core.pollCanBeSent
import com.whatsgo2.app.core.pollOptionHash
import com.whatsgo2.app.ui.TimeFormatter
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.components.Avatar
import com.whatsgo2.app.ui.components.AvatarFallback
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.spatialFast
import kotlinx.coroutines.flow.Flow

private val OptionShape = RoundedCornerShape(14.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PollBubbleBody(
    poll: PollTally,
    canVote: Boolean,
    onVote: (String) -> Unit,
    onShowVotes: () -> Unit,
    onLongClick: () -> Unit,
    footer: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier) {
        Text(
            when {
                poll.single -> stringResource(R.string.poll_select_one)
                poll.selectable > 1 -> stringResource(R.string.poll_select_up_to, poll.selectable)
                else -> stringResource(R.string.poll_select_multiple)
            },
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (option in poll.options) {
                PollOptionRow(
                    option = option,
                    voters = poll.voters,
                    single = poll.single,
                    enabled = canVote,
                    onClick = { onVote(option.name) },
                    onLongClick = onLongClick
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) { footer() }
        HorizontalDivider(Modifier.padding(top = 6.dp), color = Color.White.copy(alpha = 0.18f))
        val hasVotes = poll.voters > 0
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .then(if (hasVotes) Modifier.clickable(role = Role.Button, onClick = onShowVotes) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Text(
                stringResource(if (hasVotes) R.string.poll_view_votes else R.string.poll_no_votes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (hasVotes) cs.primary else cs.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PollOptionRow(
    option: PollOptionTally,
    voters: Int,
    single: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val fraction by animateFloatAsState(
        if (voters > 0) option.votes.toFloat() / voters else 0f, spatialDefault(), label = "poll-fraction"
    )
    val selectedText = stringResource(
        if (option.mine) R.string.poll_option_selected else R.string.poll_option_not_selected
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clip(OptionShape)
            .combinedClickable(
                enabled = enabled,
                role = if (single) Role.RadioButton else Role.Checkbox,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .semantics(mergeDescendants = true) {
                selected = option.mine
                stateDescription = selectedText
            }
            .padding(horizontal = 4.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        PollMarker(selected = option.mine, single = single, modifier = Modifier.padding(top = 1.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    option.name,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(10.dp))
                VoterStack(option.voters)
                if (option.voters.isNotEmpty()) Spacer(Modifier.width(6.dp))
                VoteCount(option.votes)
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(if (option.mine) cs.primary else Color.White.copy(alpha = 0.55f))
                )
            }
        }
    }
}

@Composable
private fun PollMarker(selected: Boolean, single: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val corner by animateDpAsState(
        if (single) 11.dp else if (selected) 8.dp else 6.dp, spatialFast(), label = "poll-marker-corner"
    )
    val fill by animateColorAsState(if (selected) cs.primary else Color.Transparent, effectsDefault(), label = "poll-marker-fill")
    val tick by animateFloatAsState(if (selected) 1f else 0f, spatialFast(), label = "poll-marker-tick")
    Box(
        modifier
            .size(22.dp)
            .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
            .background(fill)
            .border(2.dp, if (selected) cs.primary else Color.White.copy(alpha = 0.6f), RoundedCornerShape(corner.coerceAtLeast(0.dp))),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Check, null, tint = cs.onPrimary,
            modifier = Modifier.size(14.dp).graphicsLayer { scaleX = tick; scaleY = tick; alpha = tick }
        )
    }
}

@Composable
private fun VoterStack(voters: List<PollVoter>) {
    val you = stringResource(R.string.ui_you)
    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
        voters.take(3).forEach { voter ->
            val own = voter.jid == OWN_REACTOR
            val name = if (own) you else voter.name.ifBlank { voter.jid.substringBefore('@') }
            Avatar(
                if (own) null else voter.avatarPath, 20.dp,
                modifier = Modifier.border(1.5.dp, Color(0x66000000), CircleShape),
                shape = CircleShape,
                fallback = AvatarFallback.Initial(name)
            )
        }
    }
}

@Composable
private fun VoteCount(votes: Int) {
    AnimatedContent(
        targetState = votes,
        transitionSpec = {
            val up = targetState > initialState
            (slideInVertically(spatialFast()) { if (up) it else -it } + fadeIn(effectsDefault())) togetherWith
                (slideOutVertically(spatialFast()) { if (up) -it else it } + fadeOut(effectsFast())) using
                SizeTransform(clip = false)
        },
        label = "poll-count"
    ) { value ->
        Text(
            value.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun CreatePollSheet(onDismiss: () -> Unit, onSend: (question: String, options: List<String>, multiple: Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    var question by rememberSaveable { mutableStateOf("") }
    var options by rememberSaveable(
        stateSaver = listSaver<List<String>, String>(save = { it }, restore = { it })
    ) { mutableStateOf(listOf("", "")) }
    var multiple by rememberSaveable { mutableStateOf(false) }
    val cleaned = options.map(::cleanPollOption)
    val duplicates = cleaned.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
    val sendable = pollCanBeSent(question, options)

    AppBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding()
        ) {
            Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp).semantics { heading() }) {
                Text(
                    stringResource(R.string.poll_eyebrow),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = cs.primary
                )
                Text(
                    stringResource(R.string.poll_create_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = question,
                onValueChange = { if (it.length <= POLL_MAX_QUESTION) question = it },
                label = { Text(stringResource(R.string.poll_question_label)) },
                shape = RoundedCornerShape(16.dp),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { index, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { text ->
                            if (text.length <= POLL_MAX_OPTION) {
                                options = options.toMutableList().also { it[index] = text.replace('\n', ' ') }
                            }
                        },
                        label = { Text(stringResource(R.string.poll_option_label, index + 1)) },
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        isError = cleaned[index] in duplicates,
                        supportingText = if (cleaned[index] in duplicates) {
                            { Text(stringResource(R.string.poll_duplicate_option)) }
                        } else null,
                        trailingIcon = if (options.size > POLL_MIN_OPTIONS) {
                            {
                                IconButton(onClick = { options = options.toMutableList().also { it.removeAt(index) } }) {
                                    Icon(Icons.Filled.Close, stringResource(R.string.poll_remove_option, index + 1))
                                }
                            }
                        } else null,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = if (index == options.lastIndex) ImeAction.Done else ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            FilledTonalButton(
                onClick = { options = options + "" },
                enabled = options.size < POLL_MAX_OPTIONS,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (options.size < POLL_MAX_OPTIONS) stringResource(R.string.poll_add_option)
                    else stringResource(R.string.poll_options_limit, POLL_MAX_OPTIONS)
                )
            }
            Spacer(Modifier.height(16.dp))
            Surface(shape = RoundedCornerShape(20.dp), color = cs.surfaceContainerHigh) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.poll_allow_multiple)) },
                    supportingContent = { Text(stringResource(R.string.poll_allow_multiple_hint)) },
                    trailingContent = {
                        Switch(
                            checked = multiple,
                            onCheckedChange = null,
                            thumbContent = if (multiple) {
                                { Icon(Icons.Filled.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
                            } else null
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(role = Role.Switch) { multiple = !multiple }
                )
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { onSend(question.trim(), options, multiple) },
                enabled = sendable,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Icon(Icons.Filled.Poll, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.poll_send), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private data class Voter(val jid: String, val name: String, val avatarPath: String?, val timestamp: Long)

@Composable
internal fun PollVotesSheet(
    question: String,
    poll: PollTally,
    votes: Flow<List<PollVoteDao.Row>>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val rows by votes.collectAsStateWithLifecycle(initialValue = null)
    val you = stringResource(R.string.ui_you)
    val byHash = remember(poll.options.map { it.name }) { poll.options.associate { pollOptionHash(it.name) to it.name } }
    AppBottomSheet(onDismiss = onDismiss) {
        val loaded = rows
        val votersByOption: Map<String, List<Voter>>? = loaded?.let { list ->
            val out = HashMap<String, MutableList<Voter>>()
            for (row in list) for (hash in row.hashes.split(',')) {
                val option = byHash[hash] ?: continue
                out.getOrPut(option) { mutableListOf() }.add(Voter(row.voterJid, row.name, row.avatarPath, row.timestamp))
            }
            out.mapValues { (_, voters) ->
                voters.sortedWith(compareByDescending<Voter> { it.jid == OWN_REACTOR }.thenByDescending { it.timestamp })
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(horizontal = 4.dp).semantics { heading() }) {
                Text(
                    stringResource(R.string.poll_votes_title).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = cs.primary
                )
                Text(question, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 3)
                Text(
                    pluralStringResource(R.plurals.poll_voters_count, poll.voters, poll.voters),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            if (votersByOption == null) {
                CircularProgressIndicator(Modifier.padding(24.dp).align(Alignment.CenterHorizontally))
            } else LazyColumn(
                Modifier.heightIn(max = 520.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                poll.options.forEach { option ->
                    val voters = votersByOption[option.name].orEmpty()
                    val percent = if (poll.voters > 0) Math.round(option.votes * 100f / poll.voters) else 0
                    item(key = "h-" + option.name) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp, bottom = 8.dp)
                                .padding(horizontal = 4.dp)
                                .semantics(mergeDescendants = true) { heading() }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    option.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    stringResource(R.string.poll_option_summary, pluralStringResource(R.plurals.poll_votes_count, option.votes, option.votes), percent),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (option.mine) cs.primary else cs.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            val fraction by animateFloatAsState(
                                if (poll.voters > 0) option.votes.toFloat() / poll.voters else 0f, spatialDefault(), label = "votes-fraction"
                            )
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(cs.surfaceContainerHighest)) {
                                Box(
                                    Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape)
                                        .background(if (option.mine) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.6f))
                                )
                            }
                        }
                    }
                    if (voters.isEmpty()) item(key = "n-" + option.name) {
                        Text(
                            stringResource(R.string.poll_no_votes_option),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    } else itemsIndexed(voters, key = { _, v -> option.name + "|" + v.jid }) { i, voter ->
                        val mine = voter.jid == OWN_REACTOR
                        val name = when {
                            mine -> you
                            voter.name.isNotBlank() -> voter.name
                            else -> PhoneFormatter.format(context, voter.jid)
                        }
                        val top = if (i == 0) 20.dp else 4.dp
                        val bottom = if (i == voters.lastIndex) 20.dp else 4.dp
                        Surface(
                            shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
                            color = cs.surfaceContainerHigh
                        ) {
                            ListItem(
                                headlineContent = { Text(name, maxLines = 1) },
                                supportingContent = { Text(TimeFormatter.relative(context, voter.timestamp * 1000L)) },
                                leadingContent = { Avatar(if (mine) null else voter.avatarPath, 40.dp, fallback = AvatarFallback.Initial(name)) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                    }
                }
            }
        }
    }
}
