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
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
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
import java.nio.ByteBuffer
import java.nio.ByteOrder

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

    private companion object {
        const val SAMPLE_RATE = 44100
    }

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
            var isFallbackRetry = false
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

            val prepared = mainClips.map { it to buildEditedItem(it, overlayItems, targetW, targetH, config) }
            prepared.firstOrNull { it.second == null }?.let {
                onError("Could not prepare \"${it.first.label}\". Remove it or add it again.")
                return
            }
            val sequences = mutableListOf(EditedMediaItemSequence(prepared.map { it.second!! }))

            // Every audio clip (music, voiceover, sound effects, extracted sound) gets its own
            // sequence, delayed to its place on the timeline, and Transformer mixes them.
            val totalMs = mainClips.maxOf { it.startMs + it.durationMs }
            project.tracks
                .filter { it.type == TrackType.AUDIO && !it.isMuted }
                .flatMap { it.clips }
                .filter { !it.isMuted && !it.uriString.isNullOrBlank() && it.startMs < totalMs }
                .forEach { sequences.add(buildAudioSequence(it, totalMs)) }

            fun newComposition() = Composition.Builder(sequences.toList())
                // Keeps sound working when some clips are photos, muted or silent.
                .experimentalSetForceAudioTrack(true)
                .build()
            val composition = newComposition()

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
                        val msg = exportException.message ?: ""
                        if (msg.contains("Video frame processing", ignoreCase = true) && !isFallbackRetry) {
                            isFallbackRetry = true
                            stopPolling()
                            // Retry once at a lower size, keeping every edit the user made.
                            runCatching {
                                val (w, h) = computeDimensions(
                                    project.aspectRatio, project.customWidth, project.customHeight,
                                    config.resolutionHeight.coerceAtMost(720)
                                )
                                val items = mainClips.map { buildEditedItem(it, overlayItems, w, h, config)!! }
                                sequences[0] = EditedMediaItemSequence(items)
                                val retryTransformer = Transformer.Builder(context)
                                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                                    .addListener(this)
                                    .build()
                                activeTransformer = retryTransformer
                                retryTransformer.start(newComposition(), outputFile.absolutePath)
                                startPolling(retryTransformer, onProgress)
                                return
                            }
                        }
                        stopPolling()
                        stopForegroundService()
                        onError(msg.ifBlank { "Export failed. Please try again." })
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

    /** Puts a copy in Movies/LeemCut so it shows in the gallery (Android 8+). */
    @Suppress("DEPRECATION")
    private fun saveToGallery(file: File): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return try {
                val moviesDir = android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_MOVIES
                )
                val outDir = File(moviesDir, "LeemCut").apply { mkdirs() }
                val dest = File(outDir, file.name)
                file.inputStream().use { input -> dest.outputStream().use { output -> input.copyTo(output) } }
                android.media.MediaScannerConnection.scanFile(
                    context,
                    arrayOf(dest.absolutePath),
                    arrayOf("video/mp4"),
                    null
                )
                true
            } catch (_: Throwable) {
                false
            }
        }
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

            val audioProcessors = audioProcessors(clip.speed, clip.volume)

            val itemBuilder = EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(clip.isMuted)
                .setEffects(Effects(audioProcessors, videoEffects))
            if (isImage) {
                itemBuilder.setDurationUs(clip.durationMs.coerceAtLeast(1000L) * 1000L)
                itemBuilder.setFrameRate(config.fps)
            }
            itemBuilder.build()
        }.getOrNull()
    }

    /** Same sample rate and channel count for every input, so they can be mixed. */
    private fun audioProcessors(speed: Float, volume: Float): List<AudioProcessor> {
        val sonic = SonicAudioProcessor().apply {
            if (speed != 1f && speed in 0.25f..4f) setSpeed(speed)
            setOutputSampleRateHz(SAMPLE_RATE)
        }
        val v = volume.coerceIn(0f, 2f)
        val mixer = ChannelMixingAudioProcessor().apply {
            putChannelMixingMatrix(ChannelMixingMatrix.create(1, 2).scaleBy(v))
            putChannelMixingMatrix(ChannelMixingMatrix.create(2, 2).scaleBy(v))
            // 5.1 sound: front left/right, centre and rear folded into stereo.
            putChannelMixingMatrix(
                ChannelMixingMatrix(6, 2, floatArrayOf(
                    1f, 0f, 0f, 1f, .7f, .7f, 0f, 0f, .7f, 0f, 0f, .7f
                )).scaleBy(v)
            )
        }
        return listOf(sonic, mixer)
    }

    private fun buildAudioSequence(
        clip: com.leemcut.app.data.TimelineClip,
        totalMs: Long
    ): EditedMediaItemSequence {
        val isMusic = clip.textFontKey == "music"
        val start = clip.sourceTrimStartMs.coerceAtLeast(0L)
        val speed = if (clip.speed in 0.25f..4f) clip.speed else 1f
        val media = MediaItem.Builder().setUri(Uri.parse(clip.uriString))
        if (!isMusic) {
            val length = clip.durationMs.coerceAtMost(totalMs - clip.startMs).coerceAtLeast(100L)
            var end = start + (length * speed).toLong()
            if (clip.sourceTrimEndMs > start) end = end.coerceAtMost(clip.sourceTrimEndMs)
            media.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(start)
                    .setEndPositionMs(end)
                    .build()
            )
        }
        val item = EditedMediaItem.Builder(media.build())
            .setRemoveVideo(true)
            .setEffects(Effects(audioProcessors(speed, clip.volume), emptyList()))
            .build()
        val items = mutableListOf(item)
        if (!isMusic && clip.startMs > 0L) items.add(0, silence(clip.startMs))
        // Music loops under the whole video and ends with it.
        return EditedMediaItemSequence(items, isMusic)
    }

    /** A silent WAV file, used to delay an audio clip (Media3 1.4 has no gap item). */
    private fun silence(durationMs: Long): EditedMediaItem {
        val dataSize = (durationMs * SAMPLE_RATE / 1000L).toInt() * 4
        val file = File(context.cacheDir, "exports/silence_$durationMs.wav")
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(2).putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 4)
            .putShort(4).putShort(16).put("data".toByteArray()).putInt(dataSize)
        file.outputStream().use { out ->
            out.write(header.array())
            val zeros = ByteArray(8192)
            var left = dataSize
            while (left > 0) {
                val n = minOf(left, zeros.size)
                out.write(zeros, 0, n)
                left -= n
            }
        }
        return EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(file)))
            .setEffects(Effects(audioProcessors(1f, 1f), emptyList()))
            .build()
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
