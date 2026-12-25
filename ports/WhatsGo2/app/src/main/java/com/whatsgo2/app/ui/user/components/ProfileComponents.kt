package com.whatsgo2.app.ui.user.components

import com.whatsgo2.app.ui.theme.AvatarStyle
import com.whatsgo2.app.ui.theme.LocalAvatarStyle
import com.whatsgo2.app.ui.theme.polygon
import com.whatsgo2.app.ui.theme.shape
import com.whatsgo2.app.R

import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import com.whatsgo2.app.ui.theme.Corner
import coil3.compose.AsyncImage
import com.whatsgo2.app.ui.settings.components.TonalIcon
import com.whatsgo2.app.ui.theme.GroupedItem
import com.whatsgo2.app.ui.theme.SettingsSectionLabel
import com.whatsgo2.app.ui.theme.spatialFast

/** Photo or initials, clipped to [shape]. Shared by the settings hero and the profile screen. */
@Composable
fun ProfileAvatarImage(
    avatarUri: String?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = LocalAvatarStyle.current.shape(),
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    content: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(container)
            .then(modifier),
        contentAlignment = Alignment.Center
    ) {
        if (!avatarUri.isNullOrBlank()) {
            AsyncImage(
                model = avatarUri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            // by code point, so an emoji at the start of a name is not cut in half
            val initials = name.split(" ").filter { it.isNotBlank() }.take(2)
                .joinToString("") { String(Character.toChars(it.codePointAt(0))).uppercase() }
            if (initials.isEmpty()) {
                Icon(Icons.Filled.Person, stringResource(R.string.ui_profile_photo), Modifier.size(size / 2), tint = content)
            } else {
                Text(
                    initials,
                    style = if (size >= 96.dp) MaterialTheme.typography.displaySmall
                    else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = content
                )
            }
        }
    }
}

/** A library shape blended into another: [progress] 0 is [from], 1 is [to]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cubics = morph.asCubics(progress.coerceIn(0f, 1f))
        val path = androidx.compose.ui.graphics.Path()
        path.moveTo(cubics.first().anchor0X, cubics.first().anchor0Y)
        cubics.forEach { path.cubicTo(it.control0X, it.control0Y, it.control1X, it.control1Y, it.anchor1X, it.anchor1Y) }
        path.close()
        // the shape's own size is not fixed: fit what it drew to the box it fills
        val bounds = path.getBounds()
        path.transform(Matrix().apply {
            scale(size.width / bounds.width, size.height / bounds.height)
            translate(-bounds.left, -bounds.top)
        })
        return Outline.Generic(path)
    }
}

/**
 * Large avatar: tap to view, camera badge to change. It has the outline chosen for photos, and
 * changes shape while pressed. Both are disabled while a photo is being saved.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProfileAvatar(
    avatarUri: String?,
    name: String,
    onAvatarClick: () -> Unit,
    onChangeClick: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    size: Dp = 128.dp
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val style = LocalAvatarStyle.current
    val morph = remember(style) {
        Morph(style.polygon(), if (style == AvatarStyle.CIRCLE) MaterialShapes.Cookie9Sided else MaterialShapes.Circle)
    }
    val progress by animateFloatAsState(if (pressed) 1f else 0f, spatialFast(), label = "avatar-morph")
    val shape = remember(progress) { MorphShape(morph, progress) }
    val hasPhoto = !avatarUri.isNullOrBlank()

    Box(modifier.size(size)) {
        ProfileAvatarImage(
            avatarUri = avatarUri, name = name, size = size, shape = shape,
            container = MaterialTheme.colorScheme.primary,
            content = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.clickable(
                interactionSource = src, indication = LocalIndication.current,
                enabled = !busy,
                role = Role.Button,
                onClickLabel = if (hasPhoto) stringResource(R.string.ui_view_photo) else stringResource(R.string.ui_add_photo),
                onClick = onAvatarClick
            )
        )
        if (busy) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                ContainedLoadingIndicator(Modifier.size(56.dp))
            }
        }
        Surface(
            onClick = onChangeClick,
            enabled = !busy,
            modifier = Modifier.align(Alignment.BottomEnd).size(48.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            border = BorderStroke(3.dp, MaterialTheme.colorScheme.primaryContainer)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.CameraAlt, stringResource(R.string.ui_change_photo), Modifier.size(22.dp))
            }
        }
    }
}

/** Profile hero: one tonal container with the avatar, name and phone number. */
@Composable
fun ProfileHero(
    avatarUri: String?,
    name: String,
    subtitle: String,
    busy: Boolean,
    onAvatarClick: () -> Unit,
    onChangePhotoClick: () -> Unit
) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Corner.ExtraLarge),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ProfileAvatar(
                avatarUri = avatarUri, name = name,
                onAvatarClick = onAvatarClick, onChangeClick = onChangePhotoClick,
                busy = busy
            )
            Spacer(Modifier.height(16.dp))
            Text(
                name.ifEmpty { stringResource(R.string.ui_your_name) },
                style = MaterialTheme.typography.headlineMedium,
                // a placeholder is plain, so it does not read as a name
                fontWeight = if (name.isEmpty()) FontWeight.Normal else FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotEmpty()) Text(
                subtitle,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

/** One row of a grouped list. Editable rows open the edit dialog. */
@Composable
fun ProfileFieldItem(
    icon: ImageVector,
    label: String,
    value: String,
    onEditClick: () -> Unit,
    index: Int,
    count: Int,
    editable: Boolean = true,
    maxLines: Int = 2,
    iconBg: Color = MaterialTheme.colorScheme.secondaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    GroupedItem(
        index = index, count = count,
        onClick = if (editable) onEditClick else null
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TonalIcon(icon, iconBg, iconTint)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    value.ifEmpty { stringResource(R.string.ui_not_set) },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = maxLines, overflow = TextOverflow.Ellipsis,
                    color = if (value.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.onSurface
                )
            }
            if (editable) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Filled.Create, stringResource(R.string.ui_edit_x, label), Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun ProfileEditDialog(
    title: String,
    currentValue: String,
    hint: String,
    maxLength: Int,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    prefix: String? = null,
    validate: (String) -> String? = { null }
) {
    // saved, so turning the phone keeps what was typed
    var text by rememberSaveable { mutableStateOf(currentValue) }
    val error = validate(text) ?: if (text.isBlank() && currentValue.isNotBlank()) stringResource(R.string.ui_cant_be_empty) else null
    val canSave = text.isNotBlank() && error == null
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun save() { if (canSave) { onSave(text.trim()); onDismiss() } }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Corner.ExtraLarge),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(Modifier.padding(24.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= maxLength) text = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    placeholder = { Text(hint) },
                    prefix = prefix?.let { { Text(it) } },
                    singleLine = true,
                    isError = error != null,
                    supportingText = {
                        Row(Modifier.fillMaxWidth()) {
                            Text(error ?: "", Modifier.weight(1f))
                            Text(
                                "${text.length}/$maxLength",
                                color = if (text.length >= maxLength) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    shape = RoundedCornerShape(Corner.Large),
                    trailingIcon = {
                        if (text.isNotEmpty()) {
                            IconButton(onClick = { text = "" }) {
                                Icon(Icons.Filled.Close, stringResource(R.string.ui_clear), Modifier.size(18.dp))
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() })
                )
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(com.whatsgo2.app.R.string.ui_cancel)) }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { save() }, enabled = canSave) { Text(stringResource(com.whatsgo2.app.R.string.ui_save)) }
                }
            }
        }
    }
}

@Composable
fun ProfileSectionLabel(text: String) = SettingsSectionLabel(text)

