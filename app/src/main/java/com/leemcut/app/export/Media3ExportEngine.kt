package com.leemcut.app.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.leemcut.app.data.AspectRatioPreset
import com.leemcut.app.data.ProjectData
import com.leemcut.app.data.TrackType
import com.leemcut.app.gl.ColorGradeGlEffect
import java.io.File

data class ExportConfig(
    val resolutionHeight: Int = 1080, // 480, 720, 1080, 2160
    val fps: Int = 30
)

/**
 * Native Media3 Transformer export engine.
 * Zero watermark, zero subscription, zero external FFmpeg binary bloat.
 *
 * Runs inside a foreground service ([ExportService]) on Android 14+ so the OS cannot
 * stop the app mid-export, and every step is guarded so a failure reports an error
 * instead of closing the app.
 */
@UnstableApi
class Media3ExportEngine(private val context: Context) {

    private var activeTransformer: Transformer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var progressRunnable: Runnable? = null
    private var serviceRunning = false

    fun exportProject(
        project: ProjectData,
        config: ExportConfig,
        onProgress: (Int) -> Unit,
        onCompleted: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val mainClips = project.tracks
                .firstOrNull { it.type == TrackType.MAIN_VIDEO }
                ?.clips
                ?.filter { !it.uriString.isNullOrBlank() }
                .orEmpty()

            if (mainClips.isEmpty()) {
                onError("Add at least one video or image clip from your device to export.")
                return
            }

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeName = project.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "leemcut" }
            val outputFile = File(exportDir, "${safeName}_${System.currentTimeMillis()}.mp4")

            val (targetW, targetH) = computeDimensions(
                project.aspectRatio, project.customWidth, project.customHeight, config.resolutionHeight
            )

            val editedItems = mainClips.mapNotNull { clip -> buildEditedItem(clip, targetW, targetH, config) }
            if (editedItems.isEmpty()) {
                onError("None of the selected clips could be prepared for export.")
                return
            }

            val sequence = EditedMediaItemSequence(editedItems)
            val composition = Composition.Builder(sequence).build()

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        stopPolling()
                        stopForegroundService()
                        runCatching { onProgress(100) }
                        onCompleted(outputFile)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        stopPolling()
                        stopForegroundService()
                        onError(exportException.message ?: "Export failed. Please try again.")
                    }
                })
                .build()

            startForegroundService()
            activeTransformer = transformer
            transformer.start(composition, outputFile.absolutePath)
            startPolling(transformer, onProgress)
        } catch (t: Throwable) {
            stopPolling()
            stopForegroundService()
            onError(t.message ?: "Export could not start on this device.")
        }
    }

    private fun buildEditedItem(
        clip: com.leemcut.app.data.TimelineClip,
        targetW: Int,
        targetH: Int,
        config: ExportConfig
    ): EditedMediaItem? {
        return runCatching {
            val uri = Uri.parse(clip.uriString)
            // Still images need an explicit duration + frame rate for the Transformer.
            val isImage = runCatching {
                context.contentResolver.getType(uri)?.startsWith("image/") == true
            }.getOrDefault(false)

            val mediaItemBuilder = MediaItem.Builder().setUri(uri)
            if (!isImage) {
                val start = clip.sourceTrimStartMs.coerceAtLeast(0L)
                val end = if (clip.sourceTrimEndMs > start) clip.sourceTrimEndMs
                else start + clip.durationMs.coerceAtLeast(1000L)
                if (end > start) {
                    mediaItemBuilder.setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(start)
                            .setEndPositionMs(end)
                            .build()
                    )
                }
            }
            val mediaItem = mediaItemBuilder.build()

            val videoEffects = mutableListOf<Effect>()
            videoEffects.add(Presentation.createForWidthAndHeight(targetW, targetH, Presentation.LAYOUT_SCALE_TO_FIT))

            val scaleX = (if (clip.flipHorizontal) -1f else 1f) * clip.scale
            val scaleY = (if (clip.flipVertical) -1f else 1f) * clip.scale
            if (scaleX != 1f || scaleY != 1f || clip.rotationDeg != 0f) {
                videoEffects.add(
                    ScaleAndRotateTransformation.Builder()
                        .setScale(scaleX, scaleY)
                        .setRotationDegrees(-clip.rotationDeg)
                        .build()
                )
            }

            videoEffects.add(
                ColorGradeGlEffect(
                    adjustment = clip.adjustment,
                    filter = clip.filter,
                    filterIntensity = clip.filterIntensity,
                    videoEffect = clip.effect,
                    effectIntensity = clip.effectIntensity
                )
            )

            if (clip.speed != 1f && clip.speed in 0.25f..4f) {
                videoEffects.add(SpeedChangeEffect(clip.speed))
            }

            val itemBuilder = EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(clip.isMuted)
                .setEffects(Effects(emptyList(), videoEffects))
            if (isImage) {
                itemBuilder.setDurationUs(clip.durationMs.coerceAtLeast(1000L) * 1000L)
                itemBuilder.setFrameRate(config.fps.toFloat())
            }
            itemBuilder.build()
        }.getOrNull()
    }

    private fun startPolling(transformer: Transformer, onProgress: (Int) -> Unit) {
        val progressHolder = ProgressHolder()
        progressRunnable = object : Runnable {
            override fun run() {
                runCatching {
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        val p = progressHolder.progress.coerceIn(0, 99)
                        onProgress(p)
                        ExportService.update(context, "Exporting… $p%", p)
                    }
                    if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                        mainHandler.postDelayed(this, 250)
                    }
                }.onFailure {
                    // Never let a progress failure crash the app.
                    stopPolling()
                }
            }
        }
        mainHandler.post(progressRunnable!!)
    }

    fun cancel() {
        stopPolling()
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
        stopForegroundService()
    }

    private fun stopPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private fun startForegroundService() {
        runCatching {
            ExportService.ensureChannel(context)
            val intent = Intent(context, ExportService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            serviceRunning = true
        }
    }

    private fun stopForegroundService() {
        if (!serviceRunning) return
        serviceRunning = false
        runCatching { context.stopService(Intent(context, ExportService::class.java)) }
    }

    private fun computeDimensions(
        preset: AspectRatioPreset,
        customW: Int,
        customH: Int,
        maxH: Int
    ): Pair<Int, Int> {
        val rawW = if (preset == AspectRatioPreset.CUSTOM) customW.coerceAtLeast(320) else preset.ratioWidth
        val rawH = if (preset == AspectRatioPreset.CUSTOM) customH.coerceAtLeast(320) else preset.ratioHeight
        val isPortrait = rawH >= rawW
        val h = if (isPortrait) maxH else (maxH * rawH / rawW)
        val w = if (isPortrait) (maxH * rawW / rawH) else maxH
        // Ensure even dimensions for H.264 encoders
        return Pair((w / 2) * 2, (h / 2) * 2)
    }
}
