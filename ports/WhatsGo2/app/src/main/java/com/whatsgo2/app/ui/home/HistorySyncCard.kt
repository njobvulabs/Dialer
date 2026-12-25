package com.whatsgo2.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault

/** While the first history sync runs, how far it has got. Chats keep appearing below as it goes. */
@Composable
fun HistorySyncCard(progress: Int?) {
    // keep the last value while the card slides away
    var shown by remember { mutableIntStateOf(0) }
    val visible = progress != null && progress < 100
    if (visible) shown = progress!!
    val animated by animateFloatAsState(shown / 100f, effectsDefault(), label = "history-progress")
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(spatialDefault()) + fadeIn(effectsDefault()),
        exit = shrinkVertically(spatialDefault()) + fadeOut(effectsFast())
    ) {
        val cs = MaterialTheme.colorScheme
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = cs.secondaryContainer,
            contentColor = cs.onSecondaryContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Sync, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.ui_syncing_chat_history),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    Text(stringResource(R.string.ui_percent_x, shown), style = MaterialTheme.typography.labelLarge)
                }
                LinearProgressIndicator(
                    progress = { animated },
                    modifier = Modifier.fillMaxWidth().semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(shown / 100f, 0f..1f)
                    },
                    color = cs.primary,
                    trackColor = cs.surfaceContainerHighest
                )
                Text(
                    stringResource(R.string.ui_syncing_chat_history_body),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
