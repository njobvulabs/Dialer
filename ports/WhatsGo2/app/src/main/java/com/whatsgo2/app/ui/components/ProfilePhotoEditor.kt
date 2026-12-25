package com.whatsgo2.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.whatsgo2.app.R
import com.whatsgo2.app.data.media.CropFrame
import com.whatsgo2.app.ui.chat.CropOverlay
import com.whatsgo2.app.ui.theme.effectsDefault
import com.whatsgo2.app.ui.theme.effectsFast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** The longest side of a photo kept in its own shape, as WhatsApp allows for a profile photo. */
private const val MAX_SIDE_PX = 720

/** How the photo becomes the profile photo. */
enum class ProfilePhotoMethod { SQUARE, FREE }

/**
 * One full-screen editor for a profile photo, with a switch for how it is cropped. Square keeps
 * the old way: move and zoom the photo inside the circle WhatsApp shows. Free shows the whole photo
 * and lets any edge or corner be dragged; leaving it alone keeps all of it. Changing the method
 * keeps the photo and the other method's framing. [onDone] gets a JPEG in the cache folder and
 * whether it was kept in its own shape ([ProfilePhotoMethod.FREE]); [onMethodChange] lets the caller
 * remember the choice.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProfilePhotoEditor(
    sourcePath: String,
    confirmLabel: String,
    initialMethod: ProfilePhotoMethod,
    onMethodChange: (ProfilePhotoMethod) -> Unit,
    onDone: (File, ProfilePhotoMethod) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var method by rememberSaveable { mutableStateOf(initialMethod) }
    var failed by remember(sourcePath) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, sourcePath) {
        value = withContext(Dispatchers.IO) { decodeForCrop(sourcePath) }
        if (value == null) failed = true
    }
    // each method keeps its own framing, so switching back and forth loses nothing
    var zoom by remember(sourcePath) { mutableFloatStateOf(1f) }
    var pan by remember(sourcePath) { mutableStateOf(Offset.Zero) }
    var squareSize by remember { mutableFloatStateOf(0f) }
    var frame by remember(sourcePath) { mutableStateOf(CropFrame()) }
    var saving by remember { mutableStateOf(false) }

    fun moveSquare(newZoom: Float, newPan: Offset) {
        val image = bitmap ?: return
        zoom = newZoom.coerceIn(1f, MAX_ZOOM)
        val (maxX, maxY) = CropGeometry(image.width, image.height, squareSize).maxPan(zoom)
        pan = Offset(newPan.x.coerceIn(-maxX, maxX), newPan.y.coerceIn(-maxY, maxY))
    }

    val untouched = if (method == ProfilePhotoMethod.SQUARE) zoom == 1f && pan == Offset.Zero else frame == CropFrame()

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss, enabled = !saving) {
                    Icon(Icons.Filled.Close, stringResource(R.string.ui_cancel), tint = Color.White)
                }
                Text(
                    stringResource(R.string.ui_set_profile_photo), color = Color.White,
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 8.dp)
                )
                TextButton(
                    onClick = {
                        if (method == ProfilePhotoMethod.SQUARE) { zoom = 1f; pan = Offset.Zero } else frame = CropFrame()
                    },
                    enabled = !saving && !untouched
                ) { Text(stringResource(R.string.ui_reset), color = Color.White) }
            }

            MethodSwitch(
                method = method, enabled = !saving,
                onChange = { method = it; onMethodChange(it) },
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
            )

            Box(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val image = bitmap
                when {
                    failed -> Text(stringResource(R.string.ui_couldn_t_use_that_photo), color = Color.White)
                    image == null -> LoadingIndicator()
                    else -> {
                        val shown = remember(image) { image.asImageBitmap() }
                        AnimatedContent(
                            targetState = method,
                            transitionSpec = { fadeIn(effectsDefault()) togetherWith fadeOut(effectsFast()) },
                            label = "profile photo method"
                        ) { current ->
                            when (current) {
                                ProfilePhotoMethod.SQUARE -> {
                                    val description = stringResource(R.string.ui_crop_photo_hint)
                                    Canvas(
                                        Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clipToBounds()
                                            .onSizeChanged { squareSize = it.width.toFloat() }
                                            .semantics { contentDescription = description }
                                            .pointerInput(image) {
                                                detectTransformGestures { _, drag, pinch, _ -> moveSquare(zoom * pinch, pan + drag) }
                                            }
                                    ) {
                                        val scale = CropGeometry(image.width, image.height, size.width).scale(zoom)
                                        val w = image.width * scale
                                        val h = image.height * scale
                                        drawImage(
                                            shown,
                                            dstOffset = IntOffset(
                                                ((size.width - w) / 2f + pan.x).roundToInt(),
                                                ((size.height - h) / 2f + pan.y).roundToInt()
                                            ),
                                            dstSize = IntSize(w.roundToInt(), h.roundToInt())
                                        )
                                        // dim everything outside the circle the avatar keeps
                                        val outside = Path().apply {
                                            fillType = PathFillType.EvenOdd
                                            addRect(Rect(Offset.Zero, size))
                                            addOval(Rect(Offset.Zero, size))
                                        }
                                        drawPath(outside, Color.Black.copy(alpha = 0.55f))
                                    }
                                }
                                ProfilePhotoMethod.FREE -> Box(
                                    Modifier.aspectRatio(image.width.toFloat() / image.height)
                                ) {
                                    Image(shown, null, Modifier.matchParentSize(), contentScale = ContentScale.FillBounds)
                                    CropOverlay(
                                        frame = frame, gutter = 0.dp, interactive = !saving,
                                        modifier = Modifier.matchParentSize(), onChange = { frame = it }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
                AnimatedVisibility(
                    visible = method == ProfilePhotoMethod.SQUARE,
                    enter = expandVertically() + fadeIn(effectsDefault()),
                    exit = shrinkVertically() + fadeOut(effectsFast())
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(12.dp))
                        val zoomLabel = stringResource(R.string.ui_zoom)
                        Slider(
                            value = zoom, onValueChange = { moveSquare(it, pan) }, valueRange = 1f..MAX_ZOOM,
                            enabled = bitmap != null && !saving,
                            modifier = Modifier.weight(1f).semantics { contentDescription = zoomLabel }
                        )
                    }
                }
                Text(
                    stringResource(
                        if (method == ProfilePhotoMethod.SQUARE) R.string.ui_profile_photo_hint_square
                        else R.string.ui_crop_photo_free_hint
                    ),
                    color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                )
                Button(
                    enabled = bitmap != null && !saving && (method == ProfilePhotoMethod.FREE || squareSize > 0f),
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    onClick = {
                        val image = bitmap ?: return@Button
                        val chosen = method
                        saving = true
                        scope.launch {
                            val file = withContext(Dispatchers.IO) {
                                if (chosen == ProfilePhotoMethod.SQUARE) {
                                    writeSquare(context, image, CropGeometry(image.width, image.height, squareSize).square(zoom, pan.x, pan.y))
                                } else writeFree(context, image, frame)
                            }
                            saving = false
                            if (file != null) onDone(file, chosen) else failed = true
                        }
                    }
                ) {
                    if (saving) LoadingIndicator(Modifier.size(28.dp))
                    else {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(confirmLabel)
                    }
                }
            }
        }
    }
}

/** Square or Free as one connected group: the chosen side is a full pill, its neighbour keeps a small inner corner. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MethodSwitch(
    method: ProfilePhotoMethod,
    enabled: Boolean,
    onChange: (ProfilePhotoMethod) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        MethodButton(
            Icons.Filled.Crop, stringResource(R.string.ui_photo_method_square),
            checked = method == ProfilePhotoMethod.SQUARE, enabled = enabled,
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
            modifier = Modifier.weight(1f)
        ) { onChange(ProfilePhotoMethod.SQUARE) }
        MethodButton(
            Icons.Filled.CropFree, stringResource(R.string.ui_photo_method_free),
            checked = method == ProfilePhotoMethod.FREE, enabled = enabled,
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
            modifier = Modifier.weight(1f)
        ) { onChange(ProfilePhotoMethod.FREE) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MethodButton(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    enabled: Boolean,
    shapes: ToggleButtonShapes,
    modifier: Modifier,
    onSelect: () -> Unit
) {
    ToggleButton(
        checked = checked,
        onCheckedChange = { if (!checked) onSelect() },
        enabled = enabled,
        shapes = shapes,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Icon(icon, null, Modifier.size(ToggleButtonDefaults.IconSize))
        Spacer(Modifier.width(ToggleButtonDefaults.IconSpacing))
        Text(label)
    }
}

/** The part of [image] inside [frame], shrunk to fit [MAX_SIDE_PX] and never enlarged. */
private fun writeFree(context: Context, image: Bitmap, frame: CropFrame): File? = runCatching {
    val x = (frame.left * image.width).roundToInt().coerceIn(0, image.width - 1)
    val y = (frame.top * image.height).roundToInt().coerceIn(0, image.height - 1)
    val width = (frame.width * image.width).roundToInt().coerceIn(1, image.width - x)
    val height = (frame.height * image.height).roundToInt().coerceIn(1, image.height - y)
    val cut = Bitmap.createBitmap(image, x, y, width, height)
    val longest = max(width, height)
    val sized = if (longest <= MAX_SIDE_PX) cut else {
        val scale = MAX_SIDE_PX.toFloat() / longest
        Bitmap.createScaledBitmap(
            cut, (width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1), true
        )
    }
    val file = File(context.cacheDir, "cropped_photo_${System.currentTimeMillis()}.jpg")
    file.outputStream().use { check(sized.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
    file
}.onFailure { Log.w("ProfilePhoto", "could not save the crop", it) }.getOrNull()
