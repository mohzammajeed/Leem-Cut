package com.leemcut.app.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import com.leemcut.app.data.TimelineClip
import com.leemcut.app.data.TrackType

/**
 * Burns the Text and Sticker tracks into the exported video.
 * One instance is created per main clip, so time is measured from that clip's first frame.
 * Positions match the editor preview: text bottom-centre, stickers top-right.
 */
@UnstableApi
class TimelineOverlay(
    private val items: List<TimelineClip>,
    private val clipStartMs: Long,
    private val speed: Float,
    private val width: Int,
    private val height: Int
) : BitmapOverlay() {

    private var firstUs: Long? = null
    private var lastKey: List<String>? = null
    private var lastBitmap: Bitmap? = null

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val start = firstUs ?: presentationTimeUs.also { firstUs = it }
        val timelineMs = clipStartMs + ((presentationTimeUs - start) / 1000f * speed).toLong()
        val active = items.filter { timelineMs >= it.startMs && timelineMs < it.startMs + it.durationMs }
        val key = active.map { it.id }
        lastBitmap?.let { if (key == lastKey) return it }

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        drawOverlays(Canvas(bitmap), active, width, height)
        lastKey = key
        lastBitmap = bitmap
        return bitmap
    }

}

/** Where an item is on the frame: centre and half size in pixels. */
data class OverlayBox(val id: String, val x: Float, val y: Float, val halfW: Float, val halfH: Float)

/**
 * Draws text and stickers. The editor preview and the export both use this, so they match.
 * posX / posY are offsets from the centre as a fraction of the frame.
 */
fun drawOverlays(canvas: Canvas, items: List<TimelineClip>, width: Int, height: Int): List<OverlayBox> {
    val unit = minOf(width, height) / 360f
    val maxWidth = (width - 24 * unit).toInt().coerceAtLeast(1)
    return items.map { clip ->
        val isText = clip.trackType == TrackType.TEXT
        val content = if (isText) clip.textContent else clip.stickerGlyph
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isText) clip.textColorHex.toInt() else Color.WHITE
            textSize = (if (isText) clip.textSizeSp.coerceIn(14f, 34f) else 40f) * unit
            if (isText) {
                typeface = Typeface.DEFAULT_BOLD
                setShadowLayer(3 * unit, 0f, unit, Color.BLACK)
            }
        }
        val textWidth = Layout.getDesiredWidth(content, paint).toInt().plus(2).coerceAtMost(maxWidth)
        val layout = StaticLayout.Builder
            .obtain(content, 0, content.length, paint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        val x = width * (0.5f + clip.posX)
        val y = height * (0.5f + clip.posY)
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(clip.rotationDeg)
        canvas.scale(clip.scale, clip.scale)
        canvas.translate(-textWidth / 2f, -layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()
        OverlayBox(clip.id, x, y, textWidth * clip.scale / 2f, layout.height * clip.scale / 2f)
    }
}
