package com.whatsgo2.app.ui.setup

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.whatsgo2.app.R
import com.whatsgo2.app.core.HistoryImport
import com.whatsgo2.app.core.historyReadyToOpen
import com.whatsgo2.app.ui.call.DigitRollText
import com.whatsgo2.app.ui.call.rememberReducedMotion
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault
import com.whatsgo2.app.ui.theme.spatialSlow
import kotlinx.coroutines.delay
import java.text.NumberFormat

private enum class SyncStage(val title: Int) {
    CONNECTING(R.string.sync_stage_connecting),
    CHATS(R.string.sync_stage_chats),
    MESSAGES(R.string.sync_stage_messages),
    READY(R.string.sync_stage_ready)
}

private val TIPS = listOf(
    R.string.sync_tip_keep_open,
    R.string.sync_tip_private,
    R.string.sync_tip_background,
    R.string.sync_tip_organise,
    R.string.sync_tip_channels
)

private const val TIP_MS = 4_500L
/** How long before someone may skip the wait. */
private const val SKIP_AFTER_MS = 15_000L
/** Lets the finished state be seen before the chats open. */
private const val READY_HOLD_MS = 1_200L

/**
 * Shown after linking while the first part of the history is saved, so that half-imported chats
 * are never on show. [percent] is what has arrived; [saved] is what is stored, which decides
 * when [onReady] runs.
 */
@Composable
fun HistorySyncScreen(percent: Int?, saved: HistoryImport, connected: Boolean, onReady: () -> Unit) {
    // saved, so that resizing the window doesn't start the wait again
    val startedAt = rememberSaveable { SystemClock.elapsedRealtime() }
    var waited by remember { mutableLongStateOf(SystemClock.elapsedRealtime() - startedAt) }
    LaunchedEffect(Unit) {
        while (true) {
            waited = SystemClock.elapsedRealtime() - startedAt
            delay(500)
        }
    }
    val ready = historyReadyToOpen(saved, waited)
    val finish by rememberUpdatedState(onReady)
    LaunchedEffect(ready) {
        if (ready) {
            delay(READY_HOLD_MS)
            finish()
        }
    }
    val stage = when {
        ready -> SyncStage.READY
        (percent ?: 0) > 0 -> SyncStage.MESSAGES
        saved.chats > 0 -> SyncStage.CHATS
        else -> SyncStage.CONNECTING
    }
    var tip by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(TIP_MS)
            tip = (tip + 1) % TIPS.size
        }
    }
    SyncContent(
        stage = stage,
        percent = percent?.takeIf { it > 0 },
        saved = saved,
        tip = TIPS[tip],
        connected = connected,
        canSkip = !ready && waited >= SKIP_AFTER_MS,
        onSkip = onReady
    )
}

@Composable
private fun SyncContent(
    stage: SyncStage,
    percent: Int?,
    saved: HistoryImport,
    tip: Int,
    connected: Boolean,
    canSkip: Boolean,
    onSkip: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val reduced = rememberReducedMotion()
    Surface(Modifier.fillMaxSize(), color = cs.surface) {
        BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.TopCenter) {
            // smaller in a floating window, where height is short
            val heroSize = min(220.dp, maxHeight * 0.3f)
            val fullHeight = maxHeight
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .heightIn(min = fullHeight).padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Hero(stage, percent, reduced, Modifier.size(heroSize))
                Spacer(Modifier.height(32.dp))
                AnimatedContent(
                    targetState = stage,
                    transitionSpec = { textChange(reduced) },
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    label = "sync-stage"
                ) { shown ->
                    Text(
                        stringResource(shown.title),
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().semantics { heading() }
                    )
                }
                AnimatedContent(
                    targetState = if (connected) tip else R.string.sync_waiting_connection,
                    transitionSpec = { textChange(reduced) },
                    label = "sync-tip"
                ) { shown ->
                    Text(
                        stringResource(shown),
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        // room for two lines, so a longer tip doesn't move everything below
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                    )
                }
                Spacer(Modifier.height(24.dp))
                Progress(stage, percent)
                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Count(saved.chats, R.string.sync_count_chats, start = true, Modifier.weight(1f))
                    Count(saved.messages, R.string.sync_count_messages, start = false, Modifier.weight(1f))
                }
                // keeps its space, so appearing doesn't shift the screen
                Box(Modifier.padding(top = 16.dp).heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = canSkip, enter = fadeIn(effectsDefault()), exit = fadeOut(effectsFast())
                    ) {
                        FilledTonalButton(onClick = onSkip, modifier = Modifier.heightIn(min = 56.dp)) {
                            Text(stringResource(R.string.sync_open_now))
                        }
                    }
                }
            }
        }
    }
}

private fun <T> androidx.compose.animation.AnimatedContentTransitionScope<T>.textChange(reduced: Boolean) =
    if (reduced) fadeIn(effectsDefault<Float>()) togetherWith fadeOut(effectsFast<Float>())
    else (fadeIn(effectsDefault()) + slideInVertically(spatialDefault()) { it / 2 }) togetherWith
        (fadeOut(effectsFast()) + slideOutVertically(effectsDefault()) { -it / 2 })

/** The percentage in a slowly turning shape that changes with each stage. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Hero(stage: SyncStage, percent: Int?, reduced: Boolean, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val turn = if (reduced) 0f else {
        val spin = rememberInfiniteTransition(label = "sync")
        spin.animateFloat(
            0f, 360f, infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Restart), label = "turn"
        ).value
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = {
                if (reduced) fadeIn(effectsDefault()) togetherWith fadeOut(effectsFast())
                else (fadeIn(effectsDefault()) + scaleIn(spatialSlow(), initialScale = 0.7f)) togetherWith
                    (fadeOut(effectsDefault()) + scaleOut(spatialDefault(), targetScale = 1.1f))
            },
            label = "sync-shape"
        ) { shown ->
            val shape = when (shown) {
                SyncStage.CONNECTING -> MaterialShapes.Cookie6Sided
                SyncStage.CHATS -> MaterialShapes.Clover8Leaf
                SyncStage.MESSAGES -> MaterialShapes.Cookie12Sided
                SyncStage.READY -> MaterialShapes.SoftBurst
            }.toShape()
            val color = if (shown == SyncStage.READY) cs.primary else cs.primaryContainer
            Box(Modifier.fillMaxSize().rotate(turn).background(color, shape))
        }
        when {
            stage == SyncStage.READY ->
                Icon(Icons.Filled.Check, null, Modifier.fillMaxSize(0.4f), tint = cs.onPrimary)
            percent == null -> LoadingIndicator(Modifier.fillMaxSize(0.45f), color = cs.onPrimaryContainer)
            // the progress bar below tells screen readers the same figure
            else -> DigitRollText(
                stringResource(R.string.ui_percent_x, percent),
                MaterialTheme.typography.displayMedium,
                cs.onPrimaryContainer,
                Modifier.clearAndSetSemantics {}
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Progress(stage: SyncStage, percent: Int?) {
    val modifier = Modifier.fillMaxWidth()
    if (percent == null && stage != SyncStage.READY) LinearWavyProgressIndicator(modifier)
    else {
        val shown by animateFloatAsState(
            if (stage == SyncStage.READY) 1f else (percent ?: 0) / 100f, spatialSlow(), label = "sync-bar"
        )
        LinearWavyProgressIndicator(progress = { shown.coerceIn(0f, 1f) }, modifier = modifier)
    }
}

/** One half of the pair of running totals. */
@Composable
private fun Count(value: Int, label: Int, start: Boolean, modifier: Modifier) {
    val shown by animateIntAsState(value, tween(600), label = "sync-count")
    val outer = 28.dp
    val inner = 4.dp
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(
            topStart = if (start) outer else inner, bottomStart = if (start) outer else inner,
            topEnd = if (start) inner else outer, bottomEnd = if (start) inner else outer
        )
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                NumberFormat.getIntegerInstance().format(shown),
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum")
            )
            Text(
                stringResource(label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
