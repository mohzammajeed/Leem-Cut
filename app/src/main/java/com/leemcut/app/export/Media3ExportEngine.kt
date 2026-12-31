package com.leemcut.app.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import com.leemcut.app.data.AspectRatioPreset
import com.leemcut.app.data.ProjectData
import com.leemcut.app.data.TrackType
import com.leemcut.app.data.TransitionType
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

            val overlayItems = project.tracks
                .filter { !it.isHidden && (it.type == TrackType.TEXT || it.type == TrackType.STICKER) }
                .flatMap { it.clips }

            val extracted = project.tracks
                .filter { it.type == TrackType.AUDIO && !it.isMuted }
                .flatMap { it.clips }
                .filter { it.textFontKey == "extracted" && !it.isMuted }
            val exportClips = mainClips.map { c ->
                if (c.isMuted && extracted.any { it.uriString == c.uriString && it.startMs == c.startMs }) c.copy(isMuted = false) else c
            }

            val editedItems = exportClips.mapNotNull { clip -> buildEditedItem(clip, overlayItems, targetW, targetH, config) }
            if (editedItems.isEmpty()) {
                onError("None of the selected clips could be prepared for export.")
                return
            }

            val sequence = EditedMediaItemSequence(editedItems)
            // Music the user picked from the phone: loops under the video and ends with it.
            val music = project.tracks
                .filter { it.type == TrackType.AUDIO && !it.isMuted }
                .flatMap { it.clips }
                .firstOrNull { it.textFontKey == "music" && !it.isMuted && !it.uriString.isNullOrBlank() }
            val sequences = mutableListOf(sequence)
            if (music != null) {
                val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(music.uriString)))
                    .setRemoveVideo(true)
                    .build()
                sequences.add(EditedMediaItemSequence(listOf(musicItem), true))
            }
            val composition = Composition.Builder(sequences)
                // Keeps sound working when some clips are photos, muted or silent.
                .experimentalSetForceAudioTrack(true)
                .build()

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        stopPolling()
                        stopForegroundService()
                        runCatching { onProgress(100) }
                        // Copy off the main thread so large videos do not freeze the app.
                        Thread {
                            val saved = saveToGallery(outputFile)
                            mainHandler.post {
                                if (!saved) Toast.makeText(context, "Could not save to gallery. Use Share to keep the video.", Toast.LENGTH_LONG).show()
                                onCompleted(outputFile)
                            }
                        }.start()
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

    /** Puts a copy in Movies/LeemCut so it shows in the gallery (Android 10+). */
    private fun saveToGallery(file: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val resolver = context.contentResolver
        var target: Uri? = null
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/LeemCut")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            target = uri
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            true
        } catch (t: Throwable) {
            target?.let { runCatching { resolver.delete(it, null, null) } }
            false
        }
    }

    /** Saves the last frame of the clip as a picture, used for Freeze Frame. */
    private fun extractFrame(source: Uri, clip: com.leemcut.app.data.TimelineClip): Uri {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, source)
            val endMs = if (clip.sourceTrimEndMs > clip.sourceTrimStartMs) clip.sourceTrimEndMs else clip.sourceTrimStartMs
            val frame = retriever.getFrameAtTime(
                (endMs - 100L).coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST
            )!!
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "freeze_${clip.id}.jpg")
            file.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            return Uri.fromFile(file)
        } finally {
            retriever.release()
        }
    }

    /** Fades a clip in from black or white over its first half second. */
    private fun fadeIn(toWhite: Boolean): RgbMatrix = object : RgbMatrix {
        private var firstUs: Long? = null

        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
            val start = firstUs ?: presentationTimeUs.also { firstUs = it }
            val k = ((presentationTimeUs - start) / 500_000f).coerceIn(0f, 1f)
            val add = if (toWhite) 1f - k else 0f
            // Column-major 4x4 matrix: the last column is added to the colour.
            return floatArrayOf(
                k, 0f, 0f, 0f,
                0f, k, 0f, 0f,
                0f, 0f, k, 0f,
                add, add, add, 1f
            )
        }
    }

    private fun buildEditedItem(
        clip: com.leemcut.app.data.TimelineClip,
        overlayItems: List<com.leemcut.app.data.TimelineClip>,
        targetW: Int,
        targetH: Int,
        config: ExportConfig
    ): EditedMediaItem? {
        return runCatching {
            var uri = Uri.parse(clip.uriString)
            // Still images need an explicit duration + frame rate for the Transformer.
            var isImage = runCatching {
                context.contentResolver.getType(uri)?.startsWith("image/") == true
            }.getOrDefault(false)
            if (clip.isFrozenFrame && !isImage) {
                uri = extractFrame(uri, clip)
                isImage = true
            }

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

            if (clip.opacity < 1f) {
                val o = clip.opacity.coerceIn(0f, 1f)
                videoEffects.add(object : RgbMatrix {
                    override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean) = floatArrayOf(
                        o, 0f, 0f, 0f,
                        0f, o, 0f, 0f,
                        0f, 0f, o, 0f,
                        0f, 0f, 0f, 1f
                    )
                })
            }

            if (clip.transition == TransitionType.FADE_BLACK || clip.transition == TransitionType.FADE_WHITE) {
                videoEffects.add(fadeIn(toWhite = clip.transition == TransitionType.FADE_WHITE))
            }

            if (overlayItems.isNotEmpty()) {
                // Rotate/scale can change the frame size, so restore it before drawing on top.
                videoEffects.add(Presentation.createForWidthAndHeight(targetW, targetH, Presentation.LAYOUT_SCALE_TO_FIT))
                val speed = if (clip.speed in 0.25f..4f) clip.speed else 1f
                val overlay: TextureOverlay = TimelineOverlay(overlayItems, clip.startMs, speed, targetW, targetH)
                videoEffects.add(OverlayEffect(ImmutableList.of(overlay)))
            }

            val audioProcessors = mutableListOf<AudioProcessor>()
            if (clip.speed != 1f && clip.speed in 0.25f..4f) {
                audioProcessors.add(SonicAudioProcessor().apply { setSpeed(clip.speed) })
            }

            val itemBuilder = EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(clip.isMuted)
                .setEffects(Effects(audioProcessors, videoEffects))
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
        // The chosen quality (e.g. 1080) is the SHORT side: 9:16 -> 1080x1920.
        val isPortrait = rawH >= rawW
        val w = if (isPortrait) maxH else (maxH * rawW / rawH)
        val h = if (isPortrait) (maxH * rawH / rawW) else maxH
        // Ensure even dimensions for H.264 encoders
        return Pair((w / 2) * 2, (h / 2) * 2)
    }
}
