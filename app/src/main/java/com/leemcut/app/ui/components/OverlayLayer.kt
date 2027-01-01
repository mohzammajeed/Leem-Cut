package com.leemcut.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import com.leemcut.app.data.TimelineClip
import com.leemcut.app.export.OverlayBox
import com.leemcut.app.export.drawOverlays
import kotlin.math.abs

/**
 * Text and stickers on the preview. Touch one to select it; drag to move,
 * pinch to resize and twist with two fingers to rotate.
 */
@Composable
fun OverlayLayer(
    items: List<TimelineClip>,
    frameRatio: Float,
    onSelect: (String) -> Unit,
    onChange: (TimelineClip) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragged by remember { mutableStateOf<TimelineClip?>(null) }
    var boxes by remember { mutableStateOf(emptyList<OverlayBox>()) }
    val current by rememberUpdatedState(items)
    val select by rememberUpdatedState(onSelect)
    val change by rememberUpdatedState(onChange)

    Canvas(
        modifier.aspectRatio(frameRatio).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val hit = boxes.lastOrNull {
                    abs(down.position.x - it.x) <= it.halfW + 24 && abs(down.position.y - it.y) <= it.halfH + 24
                } ?: return@awaitEachGesture
                var clip = current.firstOrNull { it.id == hit.id } ?: return@awaitEachGesture
                select(clip.id)
                var moved = false
                do {
                    val event = awaitPointerEvent()
                    val pan = event.calculatePan()
                    val zoom = event.calculateZoom()
                    val turn = event.calculateRotation()
                    if (pan.getDistance() > 0f || zoom != 1f || turn != 0f) {
                        moved = true
                        clip = clip.copy(
                            posX = (clip.posX + pan.x / size.width).coerceIn(-0.5f, 0.5f),
                            posY = (clip.posY + pan.y / size.height).coerceIn(-0.5f, 0.5f),
                            scale = (clip.scale * zoom).coerceIn(0.3f, 5f),
                            rotationDeg = clip.rotationDeg + turn
                        )
                        dragged = clip
                    }
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                // Saved once per gesture, so one Undo reverses it.
                if (moved) change(clip)
                dragged = null
            }
        }
    ) {
        val shown = items.map { if (it.id == dragged?.id) dragged!! else it }
        drawIntoCanvas {
            boxes = drawOverlays(it.nativeCanvas, shown, size.width.toInt(), size.height.toInt())
        }
    }
}
