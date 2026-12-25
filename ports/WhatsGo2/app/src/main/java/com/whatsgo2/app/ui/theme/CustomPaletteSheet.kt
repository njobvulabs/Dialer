package com.whatsgo2.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.components.AppBottomSheet
import kotlin.math.roundToInt

/** Starting points for a custom palette, as hues around the colour wheel. */
private val QuickHues = listOf(0, 25, 50, 90, 140, 165, 195, 225, 260, 290, 320, 345)

/**
 * Picks the colour a custom palette is built from: a hue and how vivid it is. The preview is
 * the real generated scheme, in the theme now showing, so it is exactly what you get.
 */
@Composable
internal fun CustomPaletteSheet(initialSeed: Color, dark: Boolean, onDismiss: () -> Unit, onApply: (Int) -> Unit) {
    val start = remember(initialSeed) { ToneGenerator.hueChroma(initialSeed) }
    var hue by remember { mutableFloatStateOf(start.first.toFloat()) }
    var vividness by remember { mutableFloatStateOf(start.second.toFloat().coerceIn(MIN_CHROMA, MAX_CHROMA)) }
    val seed = remember(hue, vividness) { ToneGenerator.seedFrom(hue.toDouble(), vividness.toDouble()) }
    val preview = remember(seed, dark) {
        ToneGenerator.scheme(seed, dark, if (dark) DarkColors else LightColors)
    }

    AppBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                stringResource(R.string.ui_custom_palette),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )
            PalettePreview(preview)

            Text(stringResource(R.string.ui_palette_starting_colour), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                QuickHues.forEach { h ->
                    val color = remember(h) { ToneGenerator.seedFrom(h.toDouble(), 48.0) }
                    val selected = (hue - h).let { kotlin.math.abs(it) < 1f }
                    val label = stringResource(R.string.ui_palette_hue_x, h)
                    Box(
                        Modifier.size(48.dp)
                            .selectable(selected = selected, role = Role.RadioButton) { hue = h.toFloat(); vividness = 48f }
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(color)
                                .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                        )
                    }
                }
            }

            LabeledSlider(
                label = stringResource(R.string.ui_palette_hue),
                value = hue,
                range = 0f..359f,
                state = stringResource(R.string.ui_palette_degrees, hue.roundToInt()),
                track = Brush.horizontalGradient((0..360 step 30).map { ToneGenerator.seedFrom(it.toDouble(), 60.0) }),
                onChange = { hue = it }
            )
            LabeledSlider(
                label = stringResource(R.string.ui_palette_vividness),
                value = vividness,
                range = MIN_CHROMA..MAX_CHROMA,
                state = "${((vividness - MIN_CHROMA) / (MAX_CHROMA - MIN_CHROMA) * 100).roundToInt()}%",
                track = Brush.horizontalGradient(
                    listOf(ToneGenerator.seedFrom(hue.toDouble(), MIN_CHROMA.toDouble()), ToneGenerator.seedFrom(hue.toDouble(), MAX_CHROMA.toDouble()))
                ),
                onChange = { vividness = it }
            )

            Button(
                onClick = { onApply(seed.toArgb()) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) { Text(stringResource(R.string.ui_use_this_palette)) }
        }
    }
}

private const val MIN_CHROMA = 20f
private const val MAX_CHROMA = 80f

/** A slider drawn over a strip showing the colours it moves through. */
@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    state: String,
    track: Brush,
    onChange: (Float) -> Unit
) {
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(state, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(16.dp).clip(RoundedCornerShape(50)).background(track))
            Slider(
                value = value,
                onValueChange = onChange,
                valueRange = range,
                modifier = Modifier.fillMaxWidth().semantics { stateDescription = state; contentDescription = label },
                colors = SliderDefaults.colors(
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    thumbColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    }
}

/** The generated scheme as it would look: tone swatches and two chat bubbles. */
@Composable
private fun PalettePreview(scheme: androidx.compose.material3.ColorScheme) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth().height(40.dp)) {
                val tiles = listOf(scheme.primary, scheme.primaryContainer, scheme.secondaryContainer, scheme.tertiaryContainer, scheme.surfaceContainerHigh)
                tiles.forEachIndexed { i, c ->
                    val outer = 20.dp
                    val inner = 4.dp
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(
                            RoundedCornerShape(
                                topStart = if (i == 0) outer else inner, bottomStart = if (i == 0) outer else inner,
                                topEnd = if (i == tiles.lastIndex) outer else inner, bottomEnd = if (i == tiles.lastIndex) outer else inner
                            )
                        ).background(c)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(20.dp), color = scheme.surfaceContainerHigh, contentColor = scheme.onSurface,
                modifier = Modifier.widthIn(max = 240.dp)
            ) { Text(stringResource(R.string.setup_preview_incoming), Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) }
            Surface(
                shape = RoundedCornerShape(20.dp), color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer,
                modifier = Modifier.align(Alignment.End).widthIn(max = 240.dp)
            ) { Text(stringResource(R.string.setup_preview_outgoing), Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) }
            Surface(shape = RoundedCornerShape(50), color = scheme.primary, contentColor = scheme.onPrimary, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.ui_send_message), Modifier.padding(horizontal = 20.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
