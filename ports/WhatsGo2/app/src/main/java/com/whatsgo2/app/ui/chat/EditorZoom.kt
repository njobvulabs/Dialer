package com.whatsgo2.app.ui.chat

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import com.whatsgo2.app.ui.theme.spatialNoBounce
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val EDITOR_MAX_ZOOM = 5f
/** Where a double tap zooms to. */
private const val DOUBLE_TAP_ZOOM = 2.5f

/** How a picture is magnified: [scale] about its middle, then moved by [offset] pixels. */
internal data class ViewZoom(val scale: Float = 1f, val offset: Offset = Offset.Zero) {
    val zoomed get() = scale > 1.001f

    /**
     * After a pinch by [factor] around [focus], measured from the middle of the view, while the
     * fingers moved by [pan]. What was under the fingers stays under them, and a picture of size
     * [content] is never dragged further than its edge reaching the edge of the [view].
     */
    fun pinched(factor: Float, focus: Offset, pan: Offset, content: Size, view: Size): ViewZoom {
        val next = (scale * factor).coerceIn(1f, EDITOR_MAX_ZOOM)
        val moved = focus - (focus - offset) * (next / scale) + pan
        val reachX = ((content.width * next - view.width) / 2f).coerceAtLeast(0f)
        val reachY = ((content.height * next - view.height) / 2f).coerceAtLeast(0f)
        return ViewZoom(next, Offset(moved.x.coerceIn(-reachX, reachX), moved.y.coerceIn(-reachY, reachY)))
    }
}

/** The zoom of the picture being edited. Only how it is shown: the picture itself is untouched. */
@Stable
internal class EditorZoomState(private val scope: CoroutineScope) {
    var value by mutableStateOf(ViewZoom())
        private set
    /** Size of the picture as laid out before zooming, in pixels. */
    var content = Size.Zero
    var view = Size.Zero
    private var glide: Job? = null

    fun pinch(factor: Float, focus: Offset, pan: Offset) {
        glide?.cancel()
        value = value.pinched(factor, focus, pan, content, view)
    }

    fun reset() {
        glide?.cancel()
        value = ViewZoom()
    }

    /** Glides to [scale], keeping what is at [focus] in place. */
    fun zoomTo(scale: Float, focus: Offset = Offset.Zero) {
        glide?.cancel()
        val from = value
        val target = from.pinched(scale / from.scale, focus, Offset.Zero, content, view)
        glide = scope.launch {
            animate(0f, 1f, animationSpec = spatialNoBounce()) { t, _ ->
                value = ViewZoom(
                    lerp(from.scale, target.scale, t),
                    androidx.compose.ui.geometry.lerp(from.offset, target.offset, t)
                )
            }
        }
    }

    fun toggle(focus: Offset) {
        if (value.zoomed) zoomTo(1f) else zoomTo(DOUBLE_TAP_ZOOM, focus)
    }
}

@Composable
internal fun rememberEditorZoomState(): EditorZoomState {
    val scope = rememberCoroutineScope()
    return remember(scope) { EditorZoomState(scope) }
}

/**
 * Pinching zooms and two fingers move the picture, whatever tool is open. With [oneFinger], when
 * no tool needs the finger, a drag also moves a zoomed picture and a double tap zooms in or out.
 *
 * Goes on the container of the zoomed picture, ahead of the tools drawing on it.
 */
internal fun Modifier.editorZoomGestures(state: EditorZoomState, oneFinger: Boolean): Modifier =
    onSizeChanged { state.view = it.toSize() }
        .pointerInput(state, oneFinger) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var pinching = false
                var dragging = false
                var travelled = Offset.Zero
                do {
                    // seen before the drawing and text tools, which give up once a change is consumed
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } >= 2) pinching = true
                    if (pinching) {
                        val focus = event.calculateCentroid(useCurrent = false)
                        if (focus != Offset.Unspecified) {
                            state.pinch(event.calculateZoom(), focus - size.toSize().center, event.calculatePan())
                        }
                        // the finger left after a pinch must not start drawing
                        event.changes.forEach { it.consume() }
                    } else if (oneFinger && state.value.zoomed) {
                        val change = event.changes.firstOrNull { it.pressed } ?: continue
                        travelled += change.positionChange()
                        if (!dragging && travelled.getDistance() > viewConfiguration.touchSlop) dragging = true
                        if (dragging) {
                            state.pinch(1f, Offset.Zero, change.positionChange())
                            change.consume()
                        }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
        .pointerInput(state, oneFinger) {
            if (!oneFinger) return@pointerInput
            detectTapGestures(onDoubleTap = { state.toggle(it - size.toSize().center) })
        }
