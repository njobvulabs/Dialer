package com.whatsgo2.app.ui.theme

import android.widget.Toast
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Texture
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.components.AppBottomSheet
import com.whatsgo2.app.ui.settings.components.SettingsToggleItem
import com.whatsgo2.app.ui.settings.components.TonalIcon
import kotlin.math.roundToInt

private const val SWATCH_SATURATION = 0.6f

/**
 * The doodle pattern for chats: on or off, a colour or gradient behind it, the colour and strength
 * of the doodles, and a reset. A preview shows the result as you change it.
 */
@Composable
internal fun ChatPatternSection(pattern: ChatPattern, viewModel: ThemeViewModel) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val resetDoneMessage = stringResource(R.string.ui_pattern_reset_done)
    var customOpen by rememberSaveable { mutableStateOf(false) }
    val count = if (pattern.enabled) 4 else 1
    var strength by remember(pattern.strength) { mutableFloatStateOf(pattern.strength) }
    var dim by remember(pattern.dim) { mutableFloatStateOf(pattern.dim) }

    SettingsSectionLabel(stringResource(R.string.ui_pattern_wallpaper))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SettingsToggleItem(
            icon = Icons.Filled.Texture,
            title = stringResource(R.string.ui_pattern_wallpaper_title),
            subtitle = stringResource(R.string.ui_pattern_wallpaper_summary),
            checked = pattern.enabled,
            onCheckedChange = viewModel::setChatPatternEnabled,
            index = 0, count = count
        )
        if (pattern.enabled) {
            GroupedItem(index = 1, count = count) {
                // what the chat will look like, as you choose
                Box(Modifier.fillMaxWidth().height(168.dp).clip(RoundedCornerShape(20.dp))) {
                    PatternWallpaper(pattern.copy(strength = strength, dim = dim))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.ui_pattern_amoled), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.ui_pattern_amoled_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Switch(checked = pattern.amoled, onCheckedChange = viewModel::setChatPatternAmoled)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.ui_pattern_background),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PatternPreset.entries.forEach { preset ->
                        BackdropSwatch(
                            colors = ChatPattern(background = preset.id).backdrop(cs),
                            label = stringResource(preset.labelRes),
                            selected = pattern.background == preset.id,
                            onClick = { viewModel.setChatPatternBackground(preset.id) }
                        )
                    }
                    val custom = ChatPattern.parseCustom(pattern.background)
                    BackdropSwatch(
                        colors = custom ?: listOf(cs.surfaceContainerHighest, cs.surfaceContainerHighest),
                        label = stringResource(R.string.ui_pattern_custom),
                        selected = custom != null,
                        custom = true,
                        onClick = { customOpen = true }
                    )
                }
            }
            GroupedItem(index = 2, count = count) {
                Text(
                    stringResource(R.string.ui_pattern_doodle_colour),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(8.dp))
                ConnectedChoiceRow(
                    options = PatternTint.entries.map { ChoiceOption(stringResource(it.labelRes)) },
                    selectedIndex = PatternTint.entries.indexOf(pattern.tint),
                    onSelect = { viewModel.setChatPatternTint(PatternTint.entries[it]) }
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.ui_pattern_strength),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${(strength * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                }
                Slider(
                    value = strength,
                    onValueChange = { strength = it },
                    onValueChangeFinished = { viewModel.setChatPatternStrength(strength) },
                    valueRange = 0.05f..0.6f,
                    modifier = Modifier.semantics { stateDescription = "${(strength * 100).roundToInt()}%" }
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.ui_pattern_dim),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${(dim * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                }
                Slider(
                    value = dim,
                    onValueChange = { dim = it },
                    onValueChangeFinished = { viewModel.setChatPatternDim(dim) },
                    valueRange = 0f..1f,
                    modifier = Modifier.semantics { stateDescription = "${(dim * 100).roundToInt()}% dimmed" }
                )
            }
            GroupedItem(
                index = 3, count = count,
                onClick = {
                    viewModel.resetChatPattern()
                    Toast.makeText(context, resetDoneMessage, Toast.LENGTH_SHORT).show()
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TonalIcon(Icons.Filled.Restore)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        stringResource(R.string.ui_pattern_reset),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
    if (pattern.enabled) Text(
        stringResource(R.string.ui_pattern_wallpaper_note),
        Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp),
        style = MaterialTheme.typography.bodySmall,
        color = cs.onSurfaceVariant
    )
    Spacer(Modifier.height(24.dp))

    if (customOpen) {
        CustomBackdropSheet(
            initial = ChatPattern.parseCustom(pattern.background),
            onDismiss = { customOpen = false },
            onApply = { first, second ->
                viewModel.setChatPatternBackground(ChatPattern.custom(first, second))
                customOpen = false
            }
        )
    }
}

@Composable
private fun BackdropSwatch(colors: List<Color>, label: String, selected: Boolean, onClick: () -> Unit, custom: Boolean = false) {
    val corner by animateDpAsState(if (selected) 18.dp else 28.dp, spatialDefault(), label = "backdrop-corner")
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.width(64.dp).clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(56.dp)
                .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
                .background(Brush.linearGradient(if (colors.size == 1) listOf(colors[0], colors[0]) else colors))
                .border(1.dp, cs.outlineVariant, RoundedCornerShape(corner.coerceAtLeast(0.dp))),
            contentAlignment = Alignment.Center
        ) {
            val onSwatch = if (colors.map { it.luminance() }.average() > 0.45) Color.Black else Color.White
            when {
                selected -> Icon(Icons.Filled.Check, null, tint = onSwatch)
                custom -> Icon(Icons.Filled.Tune, null, tint = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) cs.primary else cs.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/** Two sliders for a colour: which colour, and how bright. */
@Composable
private fun ColourPicker(title: String, hue: Float, brightness: Float, onHue: (Float) -> Unit, onBrightness: (Float) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(10.dp)).background(Color.hsv(hue, SWATCH_SATURATION, brightness)))
            Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
        }
        Text(stringResource(R.string.ui_pattern_hue), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(value = hue, onValueChange = onHue, valueRange = 0f..360f)
        Text(stringResource(R.string.ui_pattern_brightness), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(value = brightness, onValueChange = onBrightness, valueRange = 0.2f..1f)
    }
}

@Composable
private fun CustomBackdropSheet(initial: List<Color>?, onDismiss: () -> Unit, onApply: (Color, Color?) -> Unit) {
    fun hsv(color: Color?, fallbackHue: Float): Pair<Float, Float> {
        if (color == null) return fallbackHue to 0.85f
        val out = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), out)
        return out[0] to out[2].coerceIn(0.2f, 1f)
    }
    val firstStart = remember { hsv(initial?.getOrNull(0), 215f) }
    val secondStart = remember { hsv(initial?.getOrNull(1), 285f) }
    var hue1 by remember { mutableFloatStateOf(firstStart.first) }
    var value1 by remember { mutableFloatStateOf(firstStart.second) }
    var hue2 by remember { mutableFloatStateOf(secondStart.first) }
    var value2 by remember { mutableFloatStateOf(secondStart.second) }
    var gradient by remember { mutableStateOf(initial == null || initial.size > 1) }
    val first = Color.hsv(hue1, SWATCH_SATURATION, value1)
    val second = if (gradient) Color.hsv(hue2, SWATCH_SATURATION, value2) else null

    AppBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                stringResource(R.string.ui_pattern_custom_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )
            Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(20.dp))) {
                PatternWallpaper(ChatPattern(enabled = true, background = ChatPattern.custom(first, second)))
            }
            ColourPicker(stringResource(R.string.ui_pattern_first_colour), hue1, value1, { hue1 = it }, { value1 = it })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ui_pattern_gradient), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = gradient, onCheckedChange = { gradient = it })
            }
            if (gradient) ColourPicker(stringResource(R.string.ui_pattern_second_colour), hue2, value2, { hue2 = it }, { value2 = it })
            Button(onClick = { onApply(first, second) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.ui_pattern_apply))
            }
        }
    }
}
