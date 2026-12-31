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
        draw(Canvas(bitmap), active)
        lastKey = key
        lastBitmap = bitmap
        return bitmap
    }

    private fun draw(canvas: Canvas, active: List<TimelineClip>) {
        val unit = minOf(width, height) / 360f
        val textWidth = (width - 24 * unit).toInt().coerceAtLeast(1)

        var bottom = height - 18 * unit
        active.filter { it.trackType == TrackType.TEXT }.asReversed().forEach { clip ->
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = clip.textColorHex.toInt()
                textSize = clip.textSizeSp.coerceIn(14f, 34f) * unit
                typeface = Typeface.DEFAULT_BOLD
                setShadowLayer(3 * unit, 0f, unit, Color.BLACK)
            }
            val layout = StaticLayout.Builder
                .obtain(clip.textContent, 0, clip.textContent.length, paint, textWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .build()
            bottom -= layout.height
            canvas.save()
            canvas.translate(12 * unit, bottom)
            layout.draw(canvas)
            canvas.restore()
        }

        val stickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 26 * unit }
        var right = width - 10 * unit
        active.filter { it.trackType == TrackType.STICKER }.asReversed().forEach { clip ->
            right -= stickerPaint.measureText(clip.stickerGlyph)
            canvas.drawText(clip.stickerGlyph, right, 10 * unit + stickerPaint.textSize, stickerPaint)
            right -= 4 * unit
        }
    }
}
