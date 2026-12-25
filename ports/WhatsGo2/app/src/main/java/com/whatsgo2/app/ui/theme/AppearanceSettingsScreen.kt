package com.whatsgo2.app.ui.theme

import androidx.compose.runtime.saveable.rememberSaveable

import androidx.compose.ui.graphics.luminance

import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource

import com.whatsgo2.app.di.appViewModel

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.annotation.StringRes
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.ui.graphics.vector.ImageVector
import com.whatsgo2.app.ui.settings.components.CategoryCard
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.whatsgo2.app.ui.settings.components.SettingsToggleItem
import com.whatsgo2.app.ui.settings.components.TonalIcon
import java.io.File
import kotlin.math.roundToInt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

/** The screens opened from Appearance, each with the settings for one part of the app. */
enum class AppearanceScreen(
    @StringRes val titleRes: Int,
    @StringRes val summaryRes: Int,
    val icon: ImageVector
) {
    HOME(R.string.ui_home_screen, R.string.ui_home_screen_summary, Icons.Filled.Home),
    CHAT(R.string.ui_chat_screen, R.string.ui_chat_screen_summary, Icons.AutoMirrored.Filled.Chat)
}

@Composable
fun AppearanceSettingsContent(
    onOpenScreen: (AppearanceScreen) -> Unit,
    viewModel: ThemeViewModel = appViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var editingCustom by rememberSaveable { mutableStateOf(false) }
    if (editingCustom) {
        CustomPaletteSheet(
            initialSeed = Color(settings.customSeed),
            dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
            onDismiss = { editingCustom = false },
            onApply = { seed ->
                viewModel.setCustomPalette(seed)
                editingCustom = false
            }
        )
    }
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val dynamicOn = settings.dynamicColorEnabled && supportsDynamic
    val maxHz = remember { RefreshRate.maxRate(context) }
    val coroutineScope = rememberCoroutineScope()
    val supportsHighRefresh = maxHz >= 90f

    data class ThemeOption(val mode: DarkModeOption, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)
    val themeOptions = listOf(
        ThemeOption(DarkModeOption.SYSTEM, stringResource(R.string.ui_system), Icons.Filled.PhoneAndroid),
        ThemeOption(DarkModeOption.LIGHT, stringResource(R.string.ui_light), Icons.Filled.LightMode),
        ThemeOption(DarkModeOption.DARK, stringResource(R.string.ui_dark), Icons.Filled.DarkMode)
    )

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 120.dp)
    ) {
        Spacer(Modifier.height(12.dp))

        SettingsSectionLabel(stringResource(R.string.ui_theme))
        ConnectedChoiceRow(
            options = themeOptions.map { ChoiceOption(it.label, it.icon) },
            selectedIndex = themeOptions.indexOfFirst { it.mode == settings.darkModeOption }.coerceAtLeast(0),
            onSelect = { viewModel.setDarkModeOption(themeOptions[it].mode) }
        )

        Spacer(Modifier.height(24.dp))
        SettingsSectionLabel(stringResource(R.string.ui_colors))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SettingsToggleItem(
                icon = Icons.Filled.ColorLens,
                title = stringResource(R.string.ui_wallpaper_colors),
                subtitle = if (supportsDynamic) stringResource(R.string.ui_tint_the_app_using_colors_from)
                else stringResource(R.string.ui_requires_android_12_or_higher),
                checked = dynamicOn, enabled = supportsDynamic,
                onCheckedChange = viewModel::setDynamicColorEnabled,
                index = 0, count = 3
            )
            GroupedItem(index = 1, count = 3) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TonalIcon(Icons.Filled.Palette)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(stringResource(R.string.ui_color_palette), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            if (dynamicOn) stringResource(R.string.ui_pick_one_to_replace_wallpaper_colors) else stringResource(R.string.ui_accent_colors_across_the_app),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ColorPalette.entries.forEach { p ->
                        PaletteSwatch(
                            palette = p,
                            selected = !dynamicOn && settings.palette == p,
                            color = if (p == ColorPalette.CUSTOM) Color(settings.customSeed) else p.preview,
                            // the custom swatch always opens its picker
                            onClick = { if (p == ColorPalette.CUSTOM) editingCustom = true else viewModel.setPalette(p) }
                        )
                    }
                }
            }
            SettingsToggleItem(
                icon = Icons.Filled.Contrast,
                title = stringResource(R.string.ui_pure_black),
                subtitle = stringResource(R.string.ui_true_black_surfaces_in_dark_theme),
                checked = settings.pureBlack,
                onCheckedChange = viewModel::setPureBlack,
                index = 2, count = 3
            )
        }

        Spacer(Modifier.height(24.dp))
        SettingsSectionLabel(stringResource(R.string.ui_screens))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AppearanceScreen.entries.forEachIndexed { index, screen ->
                CategoryCard(
                    icon = screen.icon,
                    title = stringResource(screen.titleRes),
                    subtitle = stringResource(screen.summaryRes),
                    onClick = { onOpenScreen(screen) },
                    index = index, count = AppearanceScreen.entries.size
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        SettingsSectionLabel(stringResource(R.string.ui_display))
        SettingsToggleItem(
            icon = Icons.Filled.Speed,
            title = stringResource(R.string.ui_high_refresh_rate),
            subtitle = if (supportsHighRefresh)
                stringResource(R.string.ui_ask_the_display_to_run_at, maxHz.toInt())
            else stringResource(R.string.ui_your_display_doesn_t_support_high),
            checked = settings.highRefreshRate && supportsHighRefresh,
            enabled = supportsHighRefresh,
            onCheckedChange = viewModel::setHighRefreshRate
        )
    }
}

@Composable
fun AppearanceScreenContent(screen: AppearanceScreen, viewModel: ThemeViewModel = appViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 120.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        if (screen == AppearanceScreen.CHAT) ChatPatternSection(settings.chatPattern, viewModel)
        if (screen == AppearanceScreen.HOME) {
            SettingsToggleItem(
                icon = Icons.Filled.Badge,
                title = stringResource(R.string.ui_home_title_account_name),
                subtitle = stringResource(R.string.ui_home_title_account_name_summary),
                checked = settings.homeTitleAccountName,
                onCheckedChange = viewModel::setHomeTitleAccountName,
                index = 0, count = 3
            )
            SettingsToggleItem(
                icon = Icons.Filled.EditOff,
                title = stringResource(R.string.ui_hide_new_chat),
                subtitle = stringResource(R.string.ui_hide_new_chat_summary),
                checked = settings.homeHideNewChat,
                onCheckedChange = viewModel::setHomeHideNewChat,
                index = 1, count = 3
            )
            SettingsToggleItem(
                icon = Icons.Filled.Archive,
                title = stringResource(R.string.ui_archived_in_list),
                subtitle = stringResource(R.string.ui_archived_in_list_summary),
                checked = settings.homeArchivedInList,
                onCheckedChange = viewModel::setHomeArchivedInList,
                index = 2, count = 3
            )
            Spacer(Modifier.height(24.dp))
            SettingsSectionLabel(stringResource(R.string.ui_avatar_shape))
            AvatarStylePicker(settings.avatarStyle, viewModel::setAvatarStyle)
            Spacer(Modifier.height(24.dp))
        }
        SettingsSectionLabel(stringResource(R.string.ui_wallpaper))
        when (screen) {
            AppearanceScreen.HOME -> WallpaperSetting(
                title = stringResource(R.string.ui_home_wallpaper),
                namePrefix = "home_wallpaper_",
                uri = settings.homeWallpaperUri,
                dim = settings.homeWallpaperDim,
                onWallpaperChange = viewModel::setHomeWallpaper,
                onDimChange = viewModel::setHomeWallpaperDim,
                // the switch only means something once there is an image
                extraItem = if (settings.homeWallpaperUri == null) null else { index, count ->
                    SettingsToggleItem(
                        icon = Icons.Filled.Tab,
                        title = stringResource(R.string.ui_wallpaper_on_all_tabs),
                        subtitle = stringResource(R.string.ui_wallpaper_on_all_tabs_summary),
                        checked = settings.homeWallpaperAllTabs,
                        onCheckedChange = viewModel::setHomeWallpaperAllTabs,
                        index = index, count = count
                    )
                }
            )
            AppearanceScreen.CHAT -> WallpaperSetting(
                title = stringResource(R.string.ui_chat_wallpaper),
                namePrefix = "chat_wallpaper_",
                uri = settings.wallpaperUri,
                dim = settings.wallpaperDim,
                onWallpaperChange = viewModel::setWallpaper,
                onDimChange = viewModel::setWallpaperDim
            )
        }
    }
}

/** Each choice is drawn in its own shape, so there is nothing to imagine. */
@Composable
private fun AvatarStylePicker(selected: AvatarStyle, onSelect: (AvatarStyle) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceEvenly) {
        AvatarStyle.entries.forEach { style ->
            val on = style == selected
            val label = stringResource(
                when (style) {
                    AvatarStyle.CIRCLE -> R.string.ui_shape_circle
                    AvatarStyle.SQUIRCLE -> R.string.ui_shape_squircle
                    AvatarStyle.COOKIE -> R.string.ui_shape_cookie
                    AvatarStyle.CLOVER -> R.string.ui_shape_clover
                }
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(style) }
                    .padding(8.dp)
            ) {
                Box(Modifier.size(56.dp).clip(style.shape()).background(if (on) cs.primary else cs.surfaceContainerHighest))
                Spacer(Modifier.height(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) cs.primary else cs.onSurfaceVariant)
            }
        }
    }
}

/** Picks, crops, dims and removes one wallpaper. */
@Composable
internal fun WallpaperSetting(
    title: String,
    namePrefix: String,
    uri: String?,
    dim: Float,
    onWallpaperChange: (String?) -> Unit,
    onDimChange: (Float) -> Unit,
    /** One more row at the bottom of the group. */
    extraItem: (@Composable (index: Int, count: Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val coroutineScope = rememberCoroutineScope()

    var pendingCropFile by remember { mutableStateOf<File?>(null) }
    val wallpaperPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { picked ->
        if (picked != null) {
            coroutineScope.launch {
                val temp = copyPickedImageToCache(context, picked)
                if (temp != null) pendingCropFile = temp
                else Toast.makeText(context, resources.getString(R.string.ui_couldn_t_read_that_image), Toast.LENGTH_SHORT).show()
            }
        }
    }

    var dimSlider by remember(uri) { mutableFloatStateOf(dim) }
    var dimEditing by remember { mutableStateOf(false) }
    LaunchedEffect(dim) {
        if (!dimEditing) dimSlider = dim
    }

    val ownCount = if (uri != null) 2 else 1
    val count = ownCount + if (extraItem != null) 1 else 0
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        GroupedItem(
            index = 0, count = count,
            onClick = {
                wallpaperPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TonalIcon(
                    Icons.Filled.Wallpaper,
                    bg = MaterialTheme.colorScheme.tertiaryContainer,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium)
                    Text(
                        if (uri != null) stringResource(R.string.ui_custom_image) else stringResource(R.string.ui_tap_to_choose_an_image),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                if (uri != null) {
                    AsyncImage(
                        model = File(uri),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                    )
                    IconButton(
                        onClick = {
                            File(uri).delete()
                            onWallpaperChange(null)
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.Close, stringResource(R.string.ui_remove_wallpaper),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp))
                    }
                } else {
                    Icon(Icons.Filled.ChevronRight, null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                }
            }
        }

        if (uri != null) {
            GroupedItem(index = 1, count = count) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    WallpaperDimPreview(uri = uri, dim = dimSlider)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.ui_wallpaper_dim),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f))
                            Text("${(dimSlider * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Slider(
                            value = dimSlider,
                            onValueChange = { dimEditing = true; dimSlider = it },
                            onValueChangeFinished = {
                                dimEditing = false
                                onDimChange(dimSlider)
                            },
                            valueRange = 0f..1f,
                            modifier = Modifier.semantics {
                                stateDescription = "${(dimSlider * 100).roundToInt()}% dimmed"
                            }
                        )
                    }
                }
            }
        }

        extraItem?.invoke(ownCount, count)
    }

    pendingCropFile?.let { file ->
        WallpaperCropDialog(
            sourceFile = file,
            namePrefix = namePrefix,
            onConfirm = { result ->
                onWallpaperChange(result.absolutePath)
                pendingCropFile = null
            },
            onDismiss = { pendingCropFile = null }
        )
    }
}

@Composable
private fun WallpaperDimPreview(uri: String, dim: Float) {
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))) {
        AsyncImage(
            model = File(uri), contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (dim > 0f) {
            Box(Modifier.fillMaxSize().background(
                MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = dim.coerceIn(0f, 1f))
            ))
        }
    }
}

@Composable
internal fun PaletteSwatch(palette: ColorPalette, selected: Boolean, color: Color, onClick: () -> Unit) {
    val corner by animateDpAsState(if (selected) 18.dp else 28.dp, spatialDefault(), label = "swatch-corner")
    Column(
        Modifier.width(64.dp).clip(RoundedCornerShape(16.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(56.dp)
                .clip(RoundedCornerShape(corner.coerceAtLeast(0.dp)))
                .background(color),
            contentAlignment = Alignment.Center
        ) {
            when {
                selected && palette == ColorPalette.CUSTOM -> Icon(Icons.Filled.Edit, stringResource(R.string.ui_edit_custom_palette), tint = Color.White)
                selected -> Icon(Icons.Filled.Check, null, tint = Color.White)
                palette == ColorPalette.CUSTOM -> Icon(Icons.Filled.Tune, null, tint = Color.White)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(palette.labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private suspend fun copyPickedImageToCache(
    context: android.content.Context,
    uri: Uri
): File? = withContext(Dispatchers.IO) {
    runCatching {
        val dest = File(context.cacheDir, "wallpaper_src_${System.currentTimeMillis()}.bin")
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: run {
            android.util.Log.e("WallpaperPicker", "openInputStream returned null for $uri")
            return@runCatching null
        }
        if (dest.length() > 0) dest else { dest.delete(); null }
    }.onFailure {
        android.util.Log.e("WallpaperPicker", "copy failed for $uri", it)
    }.getOrNull()
}