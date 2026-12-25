package com.whatsgo2.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.whatsgo2.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

internal const val MAX_ZOOM = 5f
private const val MAX_DECODE_PX = 2048
/** WhatsApp shows profile photos at up to 640×640. */
private const val MAX_OUTPUT_PX = 640
private const val MIN_OUTPUT_PX = 192

/**
 * Full-screen square crop for profile and group photos: drag to move, pinch or use the slider to
 * zoom. The circle shows what the round avatar will keep. [onCropped] receives a square JPEG in the
 * cache folder; [confirmLabel] names the button that does it.
 */
@Composable
fun SquareCropDialog(sourcePath: String, confirmLabel: String, onCropped: (File) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember(sourcePath) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, sourcePath) {
        value = withContext(Dispatchers.IO) { decodeForCrop(sourcePath) }
        if (value == null) failed = true
    }
    var zoom by remember(sourcePath) { mutableFloatStateOf(1f) }
    var pan by remember(sourcePath) { mutableStateOf(Offset.Zero) }
    var frame by remember { mutableFloatStateOf(0f) }
    var saving by remember { mutableStateOf(false) }

    fun move(newZoom: Float, newPan: Offset) {
        val image = bitmap ?: return
        zoom = newZoom.coerceIn(1f, MAX_ZOOM)
        val (maxX, maxY) = CropGeometry(image.width, image.height, frame).maxPan(zoom)
        pan = Offset(newPan.x.coerceIn(-maxX, maxX), newPan.y.coerceIn(-maxY, maxY))
    }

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
                    stringResource(R.string.ui_crop_photo), color = Color.White,
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 8.dp)
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val image = bitmap
                when {
                    failed -> Text(stringResource(R.string.ui_couldn_t_use_that_photo), color = Color.White)
                    image == null -> CircularProgressIndicator(color = Color.White)
                    else -> {
                        val shown = remember(image) { image.asImageBitmap() }
                        val description = stringResource(R.string.ui_crop_photo_hint)
                        Canvas(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clipToBounds()
                                .onSizeChanged { frame = it.width.toFloat() }
                                .semantics { contentDescription = description }
                                .pointerInput(image) {
                                    detectTransformGestures { _, drag, pinch, _ -> move(zoom * pinch, pan + drag) }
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
                }
            }
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.ZoomIn, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(12.dp))
                    val zoomLabel = stringResource(R.string.ui_zoom)
                    Slider(
                        value = zoom, onValueChange = { move(it, pan) }, valueRange = 1f..MAX_ZOOM,
                        enabled = bitmap != null, modifier = Modifier.weight(1f).semantics { contentDescription = zoomLabel }
                    )
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    enabled = bitmap != null && frame > 0f && !saving,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    onClick = {
                        val image = bitmap ?: return@Button
                        saving = true
                        val square = CropGeometry(image.width, image.height, frame).square(zoom, pan.x, pan.y)
                        scope.launch {
                            val file = withContext(Dispatchers.IO) { writeSquare(context, image, square) }
                            saving = false
                            if (file != null) onCropped(file) else failed = true
                        }
                    }
                ) {
                    if (saving) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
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

/** The picture upright and no larger than needed. Null if it can't be read. */
internal fun decodeForCrop(path: String): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= 28) {
        // ImageDecoder applies the camera's rotation itself
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_DECODE_PX) {
                val ratio = MAX_DECODE_PX.toFloat() / longest
                decoder.setTargetSize(
                    (info.size.width * ratio).roundToInt().coerceAtLeast(1),
                    (info.size.height * ratio).roundToInt().coerceAtLeast(1)
                )
            }
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_DECODE_PX) sample *= 2
        val decoded = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        val degrees = when (
            ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f || decoded == null) decoded
        else Bitmap.createBitmap(
            decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(degrees) }, true
        )
    }
}.onFailure { Log.w("SquareCrop", "could not decode the picture", it) }.getOrNull()

internal fun writeSquare(context: Context, image: Bitmap, square: CropSquare): File? = runCatching {
    val cut = Bitmap.createBitmap(image, square.left, square.top, square.size, square.size)
    val side = square.size.coerceIn(MIN_OUTPUT_PX, MAX_OUTPUT_PX)
    val sized = Bitmap.createScaledBitmap(cut, side, side, true)
    val file = File(context.cacheDir, "cropped_photo_${System.currentTimeMillis()}.jpg")
    file.outputStream().use { check(sized.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
    file
}.onFailure { Log.w("SquareCrop", "could not save the crop", it) }.getOrNull()
