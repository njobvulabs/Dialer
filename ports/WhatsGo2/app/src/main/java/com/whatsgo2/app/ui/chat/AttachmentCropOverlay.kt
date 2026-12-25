package com.whatsgo2.app.ui.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.whatsgo2.app.R
import com.whatsgo2.app.data.media.CropFrame
import com.whatsgo2.app.data.media.MediaPoint
import kotlin.math.abs

@Composable
internal fun CropOverlay(
    frame: CropFrame,
    gutter: Dp,
    interactive: Boolean,
    modifier: Modifier,
    onChange: (CropFrame) -> Unit
) {
    val current by rememberUpdatedState(frame)
    val applyCrop by rememberUpdatedState(onChange)
    var draft by remember(interactive) { mutableStateOf<CropFrame?>(null) }
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = 0.68f)
    val handleColor = MaterialTheme.colorScheme.primary
    val description = stringResource(R.string.attachment_crop)
    val tighten = stringResource(R.string.attachment_crop_tighten)
    val widen = stringResource(R.string.attachment_crop_widen)
    val controls = if (interactive) Modifier.semantics {
        contentDescription = description
        customActions = listOf(
            CustomAccessibilityAction(tighten) { applyCrop(current.zoom(0.85f, current.center())); true },
            CustomAccessibilityAction(widen) { applyCrop(current.zoom(1.15f, current.center())); true }
        )
    }.pointerInput(gutter) {
        val inset = gutter.roundToPx().toFloat()
        awaitEachGesture {
            val down = awaitFirstDown()
            val width = size.width - 2 * inset
            val height = size.height - 2 * inset
            if (width <= 0f || height <= 0f) return@awaitEachGesture

            fun normalized(at: Offset) = MediaPoint((at.x - inset) / width, (at.y - inset) / height)

            val start = current
            var next = start
            val hit = normalized(down.position)
            val horizontal = nearestEdge(hit.x, start.left, start.right, minOf(26.dp.toPx() / width, start.width * 0.25f))
            val vertical = nearestEdge(hit.y, start.top, start.bottom, minOf(26.dp.toPx() / height, start.height * 0.25f))
            val withinX = hit.x in start.left..start.right
            val withinY = hit.y in start.top..start.bottom
            val xEdge = horizontal.takeIf { withinY || vertical != 0 } ?: 0
            val yEdge = vertical.takeIf { withinX || horizontal != 0 } ?: 0
            val canPan = withinX && withinY
            var wasPinching = false
            var singlePan = Offset.Zero
            try {
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.any { it.isConsumed }) return@awaitEachGesture
                    val touches = event.changes.count { it.pressed && it.previousPressed }
                    if (touches > 0) {
                        val pan = event.calculatePan()
                        val dx = pan.x / width
                        val dy = pan.y / height
                        next = when {
                            touches >= 2 -> {
                                wasPinching = true
                                next.zoom(event.calculateZoom(), normalized(event.calculateCentroid(useCurrent = false)))
                                    .move(dx, dy)
                            }
                            wasPinching -> next.move(dx, dy)
                            xEdge != 0 || yEdge != 0 -> {
                                singlePan += Offset(dx, dy)
                                start.resize(xEdge, yEdge, singlePan.x, singlePan.y)
                            }
                            canPan -> {
                                singlePan += Offset(dx, dy)
                                start.move(singlePan.x, singlePan.y)
                            }
                            else -> next
                        }
                        if (next != start || draft != null) {
                            draft = next
                            event.changes.forEach { it.consume() }
                        }
                    }
                } while (event.changes.any { it.pressed })
                if (next != start) applyCrop(next)
            } finally {
                draft = null
            }
        }
    } else Modifier

    Canvas(modifier.then(controls)) {
        val crop = draft ?: frame
        val inset = gutter.roundToPx().toFloat()
        val width = (size.width - 2 * inset).coerceAtLeast(0f)
        val height = (size.height - 2 * inset).coerceAtLeast(0f)
        val left = inset + crop.left * width
        val top = inset + crop.top * height
        val right = inset + crop.right * width
        val bottom = inset + crop.bottom * height
        val cropWidth = right - left
        val cropHeight = bottom - top
        drawRect(scrim, Offset(inset, inset), Size(width, top - inset))
        drawRect(scrim, Offset(inset, bottom), Size(width, inset + height - bottom))
        drawRect(scrim, Offset(inset, top), Size(left - inset, cropHeight))
        drawRect(scrim, Offset(right, top), Size(inset + width - right, cropHeight))
        if (!interactive) return@Canvas

        drawRect(Color.White, Offset(left, top), Size(cropWidth, cropHeight), style = Stroke(1.5.dp.toPx()))
        for (part in listOf(1f / 3, 2f / 3)) {
            val x = left + cropWidth * part
            val y = top + cropHeight * part
            drawLine(Color.White.copy(alpha = 0.55f), Offset(x, top), Offset(x, bottom))
            drawLine(Color.White.copy(alpha = 0.55f), Offset(left, y), Offset(right, y))
        }
        val centerX = (left + right) / 2
        val centerY = (top + bottom) / 2
        val handles = listOf(
            Offset(left, top), Offset(right, top), Offset(left, bottom), Offset(right, bottom),
            Offset(centerX, top), Offset(centerX, bottom), Offset(left, centerY), Offset(right, centerY)
        )
        handles.forEach { center ->
            drawCircle(Color.White, 7.dp.toPx(), center)
            drawCircle(handleColor, 4.dp.toPx(), center)
        }
    }
}

private fun CropFrame.center() = MediaPoint((left + right) / 2, (top + bottom) / 2)

private fun nearestEdge(value: Float, start: Float, end: Float, tolerance: Float): Int {
    val fromStart = abs(value - start)
    val fromEnd = abs(value - end)
    return when {
        minOf(fromStart, fromEnd) > tolerance -> 0
        fromStart <= fromEnd -> -1
        else -> 1
    }
}
