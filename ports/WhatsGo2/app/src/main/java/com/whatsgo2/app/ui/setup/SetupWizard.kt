@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.whatsgo2.app.ui.setup

import androidx.compose.ui.semantics.Role

import androidx.compose.foundation.selection.selectableGroup

import androidx.compose.foundation.selection.selectable

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import com.whatsgo2.app.ui.theme.ThemeSettings
import com.whatsgo2.app.ui.theme.PaletteSwatch
import com.whatsgo2.app.ui.theme.ColorPalette
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WavingHand
import androidx.compose.material3.*
import androidx.graphics.shapes.RoundedPolygon
import androidx.compose.material3.MaterialShapes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Forum
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch
import com.whatsgo2.app.data.SettingsRepository
import com.whatsgo2.app.core.EDIT_HISTORY_KEY
import com.whatsgo2.app.core.VIEW_ONCE_UNLIMITED_KEY
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.whatsgo2.app.R
import com.whatsgo2.app.ui.call.ScallopShape
import com.whatsgo2.app.ui.call.rememberReducedMotion
import com.whatsgo2.app.ui.theme.ChoiceOption
import com.whatsgo2.app.ui.theme.ConnectedChoiceRow
import com.whatsgo2.app.ui.theme.DarkModeOption
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import com.whatsgo2.app.ui.theme.spatialDefault

/** The steps before linking a phone, in order. */
enum class SetupStep { WELCOME, HOW_IT_WORKS, PERMISSIONS, HISTORY, MESSAGES, STYLE }

/** Pages counted in "Step n of m": everything after the welcome, plus linking the phone at the end. */
internal val SETUP_PAGES = SetupStep.entries.size

/**
 * First-run setup, modelled on a Pixel phone's setup: one task per page, a large heading at the
 * top, Back on the left and the next step on the right. It ends by handing over to linking.
 */
@Composable
fun SetupWizard(
    step: SetupStep,
    onStepChange: (SetupStep) -> Unit,
    theme: ThemeSettings,
    onDarkModeChange: (DarkModeOption) -> Unit,
    onPaletteChange: (ColorPalette) -> Unit,
    onPureBlackChange: (Boolean) -> Unit,
    historyRange: com.whatsgo2.app.core.HistoryRange,
    onHistoryRangeChange: (com.whatsgo2.app.core.HistoryRange) -> Unit,
    onFinish: () -> Unit
) {
    val reduced = rememberReducedMotion()
    fun next() {
        val following = SetupStep.entries.getOrNull(step.ordinal + 1)
        if (following == null) onFinish() else onStepChange(following)
    }
    fun back() { SetupStep.entries.getOrNull(step.ordinal - 1)?.let(onStepChange) }
    BackHandler(enabled = step != SetupStep.WELCOME) { back() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                if (reduced) fadeIn(effectsDefault()) togetherWith fadeOut(effectsFast())
                else (slideInHorizontally(spatialDefault()) { if (forward) it / 4 else -it / 4 } + fadeIn(effectsDefault())) togetherWith
                    (slideOutHorizontally(spatialDefault()) { if (forward) -it / 4 else it / 4 } + fadeOut(effectsFast()))
            },
            label = "setup-step"
        ) { shown ->
            when (shown) {
                SetupStep.WELCOME -> WelcomePage(reduced, onStart = ::next)
                SetupStep.HOW_IT_WORKS -> SetupPage(
                    icon = Icons.Filled.Devices,
                    step = 1,
                    seatShape = MaterialShapes.Cookie6Sided,
                    title = R.string.setup_how_title,
                    body = R.string.setup_how_body,
                    onBack = ::back,
                    nextLabel = R.string.setup_i_understand,
                    onNext = ::next
                ) { HowItWorks() }
                SetupStep.PERMISSIONS -> SetupPage(
                    icon = Icons.Filled.Notifications,
                    step = 2,
                    seatShape = MaterialShapes.Clover4Leaf,
                    title = R.string.setup_permissions_title,
                    body = R.string.setup_permissions_body,
                    onBack = ::back,
                    nextLabel = R.string.setup_next,
                    onNext = ::next
                ) { Permissions() }
                SetupStep.HISTORY -> SetupPage(
                    icon = Icons.Filled.Sync,
                    step = 3,
                    seatShape = MaterialShapes.Cookie12Sided,
                    title = R.string.setup_history_title,
                    body = R.string.setup_history_body,
                    onBack = ::back,
                    nextLabel = R.string.setup_next,
                    onNext = ::next
                ) { HistoryPicker(historyRange, onHistoryRangeChange) }
                SetupStep.MESSAGES -> SetupPage(
                    icon = Icons.Filled.Forum,
                    step = 4,
                    seatShape = MaterialShapes.Flower,
                    title = R.string.setup_messages_title,
                    body = R.string.setup_messages_body,
                    onBack = ::back,
                    nextLabel = R.string.setup_next,
                    onNext = ::next
                ) { MessagePicker() }
                SetupStep.STYLE -> SetupPage(
                    icon = Icons.Filled.Palette,
                    step = 5,
                    seatShape = MaterialShapes.Sunny,
                    title = R.string.setup_style_title,
                    body = R.string.setup_style_body,
                    onBack = ::back,
                    nextLabel = R.string.setup_link_phone,
                    onNext = ::next
                ) { StylePicker(theme, onDarkModeChange, onPaletteChange, onPureBlackChange) }
            }
        }
    }
}

/** The first page: a greeting over slowly turning shapes, and one button. */
@Composable
private fun WelcomePage(reduced: Boolean, onStart: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val turn = if (reduced) 0f else {
                val spin = rememberInfiniteTransition(label = "welcome")
                spin.animateFloat(0f, 360f, infiniteRepeatable(tween(40_000, easing = LinearEasing)), label = "turn").value
            }
            ShapeSeat(MaterialShapes.Cookie12Sided.toShape(), cs.primaryContainer, 260.dp, Modifier.rotate(turn).offset(x = (-40).dp, y = (-30).dp))
            ShapeSeat(MaterialShapes.Clover8Leaf.toShape(), cs.tertiaryContainer, 150.dp, Modifier.rotate(-turn * 1.5f).offset(x = 90.dp, y = 90.dp))
            ShapeSeat(MaterialShapes.Pill.toShape(), cs.secondaryContainer, 90.dp, Modifier.offset(x = 100.dp, y = (-110).dp))
            Icon(
                Icons.Filled.WavingHand, null,
                Modifier.size(72.dp).offset(x = (-40).dp, y = (-30).dp),
                tint = cs.onPrimaryContainer
            )
        }
        Text(
            stringResource(R.string.setup_hi_there),
            style = MaterialTheme.typography.displayMediumEmphasized,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            stringResource(R.string.setup_welcome_body),
            style = MaterialTheme.typography.bodyLarge,
            color = cs.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp, bottom = 32.dp)
        )
        Button(
            onClick = onStart,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) { Text(stringResource(R.string.setup_get_started)) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ShapeSeat(shape: Shape, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(shape).background(color))
}

/**
 * One setup step: heading block, the step's own content, and Back and Next along the bottom.
 * Either button is left out when it has nothing to do. Linking uses it too.
 */
@Composable
internal fun SetupPage(
    icon: ImageVector,
    title: Int,
    body: Int,
    onBack: (() -> Unit)?,
    nextLabel: Int?,
    onNext: () -> Unit,
    nextEnabled: Boolean = true,
    /** 1-based position in the setup; the linking page is the last one. Null hides the progress. */
    step: Int = SETUP_PAGES - 1,
    seatShape: RoundedPolygon = MaterialShapes.Cookie9Sided,
    content: @Composable ColumnScope.() -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
        ) {
            Spacer(Modifier.height(24.dp))
            // where you are in the setup, as a wavy bar that grows with each page
            val total = SETUP_PAGES - 1
            val fraction by animateFloatAsState(step.toFloat() / total, label = "setup-progress")
            Text(
                stringResource(R.string.setup_step_of, step, total),
                style = MaterialTheme.typography.labelLarge,
                color = cs.onSurfaceVariant
            )
            LinearWavyProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
            Spacer(Modifier.height(32.dp))
            Box(
                Modifier.size(72.dp).clip(seatShape.toShape()).background(cs.primaryContainer),
                contentAlignment = Alignment.Center
            ) { Icon(icon, null, Modifier.size(32.dp), tint = cs.onPrimaryContainer) }
            Text(
                stringResource(title),
                style = MaterialTheme.typography.headlineLargeEmphasized,
                modifier = Modifier.padding(top = 24.dp).semantics { heading() }
            )
            Text(
                stringResource(body),
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp, bottom = 24.dp)
            )
            content()
            Spacer(Modifier.height(24.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.ui_back))
            }
            Spacer(Modifier.weight(1f))
            if (nextLabel != null) Button(
                onClick = onNext, enabled = nextEnabled, shapes = ButtonDefaults.shapes(),
                modifier = Modifier.heightIn(min = 56.dp)
            ) { Text(stringResource(nextLabel), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** Rows that sit together as one card: big outer corners, small corners where they meet. */
@Composable
internal fun GroupedRow(index: Int, count: Int, content: @Composable () -> Unit) {
    val top = if (index == 0) 24.dp else 4.dp
    val bottom = if (index == count - 1) 24.dp else 4.dp
    Surface(
        shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
    ) { content() }
}

@Composable
private fun HowItWorks() {
    val points = listOf(
        Triple(Icons.Filled.PhoneAndroid, R.string.setup_how_phone_title, R.string.setup_how_phone_body),
        Triple(Icons.Filled.Sync, R.string.setup_how_sync_title, R.string.setup_how_sync_body),
        Triple(Icons.Filled.Lock, R.string.setup_how_private_title, R.string.setup_how_private_body),
        Triple(Icons.Filled.Security, R.string.setup_how_unofficial_title, R.string.setup_how_unofficial_body)
    )
    points.forEachIndexed { i, (icon, title, body) ->
        GroupedRow(i, points.size) {
            ListItem(
                headlineContent = { Text(stringResource(title)) },
                supportingContent = { Text(stringResource(body)) },
                leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
        }
    }
}

private class PermissionItem(val permission: String, val icon: ImageVector, val title: Int, val body: Int)

@Composable
private fun Permissions() {
    val context = LocalContext.current
    val items = buildList {
        if (Build.VERSION.SDK_INT >= 33) add(
            PermissionItem(Manifest.permission.POST_NOTIFICATIONS, Icons.Filled.Notifications,
                R.string.setup_permission_notifications, R.string.setup_permission_notifications_body)
        )
        add(PermissionItem(Manifest.permission.RECORD_AUDIO, Icons.Filled.Mic,
            R.string.setup_permission_microphone, R.string.setup_permission_microphone_body))
        add(PermissionItem(Manifest.permission.CAMERA, Icons.Filled.Camera,
            R.string.setup_permission_camera, R.string.setup_permission_camera_body))
    }
    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    // re-read on return from the system dialog or from settings
    var refresh by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    items.forEachIndexed { i, item ->
        val on = remember(refresh) { granted(item.permission) }
        GroupedRow(i, items.size) {
            ListItem(
                headlineContent = { Text(stringResource(item.title)) },
                supportingContent = { Text(stringResource(item.body)) },
                leadingContent = { Icon(item.icon, null, tint = MaterialTheme.colorScheme.primary) },
                trailingContent = {
                    // a permission can only be withdrawn in system settings, so the switch only turns on
                    Switch(
                        checked = on,
                        onCheckedChange = { if (!on) launcher.launch(item.permission) },
                        thumbContent = if (on) ({ Icon(Icons.Filled.Check, null, Modifier.size(SwitchDefaults.IconSize)) }) else null
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
        }
    }
    Text(
        stringResource(R.string.setup_permissions_later),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, start = 4.dp)
    )
}

private class MessageOption(
    val key: String, val default: Boolean, val icon: ImageVector, val title: Int, val body: Int
)

/** The three message behaviours worth choosing up front, saved the moment they change. */
@Composable
private fun MessagePicker() {
    val context = LocalContext.current
    val repo = remember { SettingsRepository(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val options = listOf(
        MessageOption(VIEW_ONCE_UNLIMITED_KEY, true, Icons.Filled.AllInclusive,
            R.string.ui_unlimited_view_once, R.string.ui_unlimited_view_once_body),
        MessageOption("anti_delete_messages", false, Icons.Filled.DeleteOutline,
            R.string.ui_keep_deleted_messages, R.string.ui_keep_message_content_visible_and_mark),
        MessageOption(EDIT_HISTORY_KEY, false, Icons.Filled.History,
            R.string.ui_edit_history, R.string.ui_edit_history_body)
    )
    options.forEachIndexed { i, option ->
        val on by repo.observeBoolean(option.key, option.default).collectAsState(initial = option.default)
        GroupedRow(i, options.size) {
            ListItem(
                headlineContent = { Text(stringResource(option.title)) },
                supportingContent = { Text(stringResource(option.body)) },
                leadingContent = { Icon(option.icon, null, tint = MaterialTheme.colorScheme.primary) },
                trailingContent = {
                    Switch(
                        checked = on,
                        onCheckedChange = null,
                        thumbContent = if (on) ({ Icon(Icons.Filled.Check, null, Modifier.size(SwitchDefaults.IconSize)) }) else null
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.toggleable(value = on, role = Role.Switch) {
                    scope.launch { repo.setBoolean(option.key, it) }
                }
            )
        }
    }
    Text(
        stringResource(R.string.setup_messages_later),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, start = 4.dp)
    )
}

@Composable
private fun HistoryPicker(
    selected: com.whatsgo2.app.core.HistoryRange,
    onSelect: (com.whatsgo2.app.core.HistoryRange) -> Unit
) {
    val options = listOf(
        Triple(com.whatsgo2.app.core.HistoryRange.RECENT, R.string.setup_history_recent, R.string.setup_history_recent_body),
        Triple(com.whatsgo2.app.core.HistoryRange.MONTH, R.string.setup_history_month, R.string.setup_history_month_body),
        Triple(com.whatsgo2.app.core.HistoryRange.YEAR, R.string.setup_history_year, R.string.setup_history_year_body),
        Triple(com.whatsgo2.app.core.HistoryRange.EVERYTHING, R.string.setup_history_everything, R.string.setup_history_everything_body)
    )
    Column(Modifier.selectableGroup()) {
        options.forEachIndexed { i, (range, title, body) ->
            GroupedRow(i, options.size) {
                ListItem(
                    headlineContent = { Text(stringResource(title)) },
                    supportingContent = { Text(stringResource(body)) },
                    leadingContent = { RadioButton(selected = range == selected, onClick = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.selectable(selected = range == selected, role = Role.RadioButton) { onSelect(range) }
                )
            }
        }
    }
    Text(
        stringResource(R.string.setup_history_later),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp, start = 4.dp)
    )
}

/** The colours offered during setup; Settings has the full set. */
private val SETUP_PALETTES = listOf(
    ColorPalette.WHATSGO, ColorPalette.BLUE, ColorPalette.PURPLE, ColorPalette.ROSE, ColorPalette.AMBER
)

@Composable
private fun StylePicker(
    theme: ThemeSettings,
    onDarkModeChange: (DarkModeOption) -> Unit,
    onPaletteChange: (ColorPalette) -> Unit,
    onPureBlackChange: (Boolean) -> Unit
) {
    val options = listOf(DarkModeOption.SYSTEM, DarkModeOption.LIGHT, DarkModeOption.DARK)
    ConnectedChoiceRow(
        options = listOf(
            ChoiceOption(stringResource(R.string.setup_theme_system)),
            ChoiceOption(stringResource(R.string.setup_theme_light)),
            ChoiceOption(stringResource(R.string.setup_theme_dark))
        ),
        selectedIndex = options.indexOf(theme.darkModeOption),
        onSelect = { onDarkModeChange(options[it]) }
    )
    val dark = theme.darkModeOption == DarkModeOption.DARK ||
        (theme.darkModeOption == DarkModeOption.SYSTEM && isSystemInDarkTheme())
    // true black only changes the dark theme, so it is offered only there
    AnimatedVisibility(visible = dark) {
        Box(Modifier.padding(top = 16.dp)) {
            GroupedRow(0, 1) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.ui_pure_black)) },
                    supportingContent = { Text(stringResource(R.string.ui_true_black_surfaces_in_dark_theme)) },
                    leadingContent = { Icon(Icons.Filled.Contrast, null, tint = MaterialTheme.colorScheme.primary) },
                    trailingContent = {
                        Switch(
                            checked = theme.pureBlack,
                            onCheckedChange = null,
                            thumbContent = if (theme.pureBlack) {
                                { Icon(Icons.Filled.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
                            } else null
                        )
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.toggleable(
                        value = theme.pureBlack, role = Role.Switch, onValueChange = onPureBlackChange
                    )
                )
            }
        }
    }
    Text(
        stringResource(R.string.setup_colors),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 24.dp, bottom = 12.dp).semantics { heading() }
    )
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        SETUP_PALETTES.forEach { palette ->
            PaletteSwatch(
                palette = palette,
                selected = !theme.dynamicColorEnabled && theme.palette == palette,
                color = palette.preview,
                onClick = { onPaletteChange(palette) }
            )
        }
    }
    Spacer(Modifier.height(24.dp))
    // a small chat drawn in the chosen theme
    val cs = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = cs.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(cs.tertiaryContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.DarkMode, null, Modifier.size(18.dp), tint = cs.onTertiaryContainer)
                }
                Text(stringResource(R.string.setup_preview_name), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
            }
            PreviewBubble(stringResource(R.string.setup_preview_incoming), mine = false)
            PreviewBubble(stringResource(R.string.setup_preview_outgoing), mine = true)
        }
    }
}

@Composable
private fun ColumnScope.PreviewBubble(text: String, mine: Boolean) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (mine) cs.primaryContainer else cs.surfaceContainerHigh,
        contentColor = if (mine) cs.onPrimaryContainer else cs.onSurface,
        modifier = Modifier.align(if (mine) Alignment.End else Alignment.Start).widthIn(max = 260.dp)
    ) { Text(text, Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) }
}

/** Shown once after the phone is linked: the setup's one celebration. */
@Composable
fun SetupCompleteScreen(onStart: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val reduced = rememberReducedMotion()
    Surface(Modifier.fillMaxSize(), color = cs.surface) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val turn = if (reduced) 0f else {
                    val spin = rememberInfiniteTransition(label = "done")
                    spin.animateFloat(0f, 360f, infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Restart), label = "turn").value
                }
                ShapeSeat(ScallopShape(9, 0.08f), cs.primaryContainer, 200.dp, Modifier.rotate(turn))
                Icon(Icons.Filled.Check, null, Modifier.size(80.dp), tint = cs.onPrimaryContainer)
            }
            Text(
                stringResource(R.string.setup_all_set),
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                stringResource(R.string.setup_all_set_body),
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp, bottom = 32.dp)
            )
            Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.setup_start_chatting))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
