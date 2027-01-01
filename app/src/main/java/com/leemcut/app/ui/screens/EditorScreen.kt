package com.leemcut.app.ui.screens

import androidx.compose.material.icons.filled.AutoAwesome
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FilterBAndW
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.leemcut.app.R
import com.leemcut.app.data.FilterPreset
import com.leemcut.app.data.MediaRepository
import com.leemcut.app.data.TrackType
import com.leemcut.app.editor.EditorToolTab
import com.leemcut.app.editor.EditorViewModel
import com.leemcut.app.export.ExportConfig
import com.leemcut.app.export.Media3ExportEngine
import com.leemcut.app.ui.components.EditorToolPanel
import com.leemcut.app.ui.theme.LeemColors
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onAddMediaClick: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val mediaRepo = remember { MediaRepository(context) }
    val state by viewModel.uiState.collectAsState()

    // One back press / one tap = one step. Closes the open tool panel first, then leaves
    // the editor to the home screen. The app never closes from inside the editor.
    BackHandler {
        if (state.activeToolTab != EditorToolTab.NONE) {
            viewModel.setActiveTool(EditorToolTab.NONE)
        } else {
            onBack()
        }
    }

    val project = state.project
    if (project == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LeemColors.Background),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = LeemColors.Mint)
                Spacer(Modifier.height(12.dp))
                Text("Opening project...", color = LeemColors.TextMuted, fontSize = 12.sp)
            }
        }
        return
    }

    val exportEngine = remember { Media3ExportEngine(context) }

    var exportProgress by remember { mutableStateOf<Int?>(null) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var lastExportFile by remember { mutableStateOf<File?>(null) }
    var showExportDone by remember { mutableStateOf<File?>(null) }

    // Auto-select the first clip so the preview and tool panels are usable immediately
    // instead of showing an empty canvas.
    LaunchedEffect(project.id, state.selectedClipId) {
        if (state.selectedClipId == null) {
            val first = project.tracks
                .firstOrNull { it.type == TrackType.MAIN_VIDEO }
                ?.clips
                ?.firstOrNull()
            if (first != null) viewModel.selectClip(TrackType.MAIN_VIDEO, first.id)
        }
    }

    // Real ExoPlayer for video clip preview
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = ExoPlayer.REPEAT_MODE_ONE
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
            exportEngine.cancel()
        }
    }

    val activeClip = state.selectedClip
    val activeUri = remember(activeClip?.uriString) {
        activeClip?.uriString?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
    }
    val activeIsVideo = remember(activeUri) {
        activeUri != null && mediaRepo.isVideoUri(activeUri)
    }
    var activeImageBitmap by remember(activeUri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(activeUri, activeIsVideo) {
        if (activeUri != null && activeIsVideo) {
            activeImageBitmap = null
            exoPlayer.setMediaItem(MediaItem.fromUri(activeUri))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = state.isPlaying
        } else if (activeUri != null) {
            exoPlayer.pause()
            activeImageBitmap = mediaRepo.loadImagePreview(activeUri)
        } else {
            exoPlayer.pause()
            activeImageBitmap = null
        }
    }

    LaunchedEffect(state.isPlaying, activeIsVideo, activeClip?.isMuted, activeClip?.speed) {
        if (activeIsVideo) {
            exoPlayer.playWhenReady = state.isPlaying
            exoPlayer.volume = if (activeClip?.isMuted == true) 0f else (activeClip?.volume ?: 1f)
            exoPlayer.setPlaybackSpeed((activeClip?.speed ?: 1f).coerceIn(0.25f, 4f))
        }
    }

    // Keep the video preview aligned with the timeline while scrubbing.
    LaunchedEffect(state.playheadMs, activeIsVideo, activeClip?.id) {
        if (activeIsVideo && !state.isPlaying) {
            exoPlayer.seekTo((state.playheadMs - (activeClip?.startMs ?: 0L)).coerceAtLeast(0L))
        }
    }

    // While playing, the real player position drives the timeline playhead.
    LaunchedEffect(state.isPlaying, activeIsVideo, activeClip?.id) {
        if (activeIsVideo && state.isPlaying) {
            exoPlayer.seekTo((state.playheadMs - (activeClip?.startMs ?: 0L)).coerceAtLeast(0L))
            while (true) {
                viewModel.setPlayhead((activeClip?.startMs ?: 0L) + exoPlayer.currentPosition)
                delay(60L)
            }
        }
    }

    // Let the view model know the player (not its internal ticker) advances the playhead.
    LaunchedEffect(activeIsVideo) {
        viewModel.setPlayerDrivenPlayback(activeIsVideo)
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearStatus()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LeemColors.Background)
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = LeemColors.TextPrimary)
                }
                Column {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = LeemColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.autoSavedBadge) stringResource(R.string.editor_auto_saved) else project.aspectRatio.label,
                        fontSize = 10.sp,
                        color = LeemColors.Mint
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.undo() }, enabled = state.canUndo) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.editor_undo),
                        tint = if (state.canUndo) LeemColors.TextPrimary else LeemColors.Border
                    )
                }
                IconButton(onClick = { viewModel.redo() }, enabled = state.canRedo) {
                    Icon(
                        Icons.AutoMirrored.Filled.Redo,
                        contentDescription = stringResource(R.string.editor_redo),
                        tint = if (state.canRedo) LeemColors.TextPrimary else LeemColors.Border
                    )
                }
                Button(
                    onClick = { viewModel.setActiveTool(EditorToolTab.EXPORT) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LeemColors.Mint,
                        contentColor = Color(0xFF042219)
                    )
                ) {
                    Text(stringResource(R.string.editor_export), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Preview Canvas Area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            val ratio = (project.aspectRatio.ratioWidth.toFloat() / project.aspectRatio.ratioHeight.toFloat()).coerceIn(0.45f, 2.2f)
            val activeTextClips = project.tracks
                .firstOrNull { it.type == TrackType.TEXT }
                ?.clips
                ?.filter { state.playheadMs in it.startMs..(it.startMs + it.durationMs) }
                .orEmpty()
            val activeStickers = project.tracks
                .firstOrNull { it.type == TrackType.STICKER }
                ?.clips
                ?.filter { state.playheadMs in it.startMs..(it.startMs + it.durationMs) }
                .orEmpty()

            Box(
                modifier = Modifier
                    .fillMaxHeight(0.95f)
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(project.thumbnailColorHex).copy(alpha = 0.55f), Color.Black)
                        )
                    )
                    .border(1.dp, LeemColors.Border, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                val mediaModifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (activeClip != null) {
                            scaleX = activeClip.scale * (if (activeClip.flipHorizontal) -1f else 1f)
                            scaleY = activeClip.scale * (if (activeClip.flipVertical) -1f else 1f)
                            rotationZ = activeClip.rotationDeg
                            alpha = activeClip.opacity
                        }
                    }

                if (activeIsVideo && activeUri != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                            }
                        },
                        update = { view -> view.player = exoPlayer },
                        modifier = mediaModifier
                    )
                } else if (activeImageBitmap != null) {
                    val matrix = remember(activeClip?.adjustment, activeClip?.filter) {
                        ColorMatrix().apply {
                            val sat = (1f + (activeClip?.adjustment?.saturation ?: 0f)).coerceIn(0f, 2f)
                            if (activeClip?.filter == FilterPreset.NOIR || activeClip?.filter == FilterPreset.HIGH_CONTRAST_BW) {
                                setToSaturation(0f)
                            } else {
                                setToSaturation(sat)
                            }
                        }
                    }
                    Image(
                        bitmap = activeImageBitmap!!.asImageBitmap(),
                        contentDescription = activeClip?.label,
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.colorMatrix(matrix),
                        modifier = mediaModifier
                    )
                } else if (activeClip != null && !activeClip.uriString.isNullOrBlank()) {
                    Column(
                        modifier = Modifier.graphicsLayer {
                            scaleX = activeClip.scale * (if (activeClip.flipHorizontal) -1f else 1f)
                            scaleY = activeClip.scale * (if (activeClip.flipVertical) -1f else 1f)
                            rotationZ = activeClip.rotationDeg
                            alpha = activeClip.opacity
                        },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = activeClip.label,
                            style = MaterialTheme.typography.titleLarge,
                            color = LeemColors.TextPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${activeClip.filter.label} • ${activeClip.effect.label} • ${activeClip.speed}x",
                            fontSize = 11.sp,
                            color = LeemColors.Mint
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.clickable(onClick = onAddMediaClick),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, null, tint = LeemColors.Mint, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(6.dp))
                        Text("Tap to open Gallery", color = LeemColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Select videos or photos", color = LeemColors.TextMuted, fontSize = 11.sp)
                    }
                }

                // Filter status chip overlay when a filter/effect is applied
                if (activeClip != null && (activeClip.filter != FilterPreset.NONE || activeClip.isMuted || activeClip.isReversed || activeClip.isFrozenFrame)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = listOfNotNull(
                                activeClip.filter.takeIf { it != FilterPreset.NONE }?.label,
                                if (activeClip.isMuted) "MUTED" else null,
                                if (activeClip.isReversed) "REV" else null,
                                if (activeClip.isFrozenFrame) "FREEZE" else null
                            ).joinToString(" • "),
                            fontSize = 9.sp,
                            color = LeemColors.Mint,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                val p = project
                val custom = p.aspectRatio == com.leemcut.app.data.AspectRatioPreset.CUSTOM
                val ratio = if (custom) p.customWidth.coerceAtLeast(320) / p.customHeight.coerceAtLeast(320).toFloat()
                else p.aspectRatio.ratioWidth / p.aspectRatio.ratioHeight.toFloat()
                com.leemcut.app.ui.components.OverlayLayer(
                    items = activeTextClips + activeStickers,
                    frameRatio = ratio,
                    onSelect = { viewModel.selectOverlay(it) },
                    onChange = { c ->
                        viewModel.updateTransform(
                            posX = c.posX, posY = c.posY, scale = c.scale, rotationDeg = c.rotationDeg
                        )
                    },
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }

        // Transport & Timeline Controls Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LeemColors.Surface)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.togglePlay() }) {
                    Icon(
                        if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = LeemColors.Mint
                    )
                }
                val sec = state.playheadMs / 1000L
                val totalSec = project.totalDurationMs / 1000L
                Text(
                    text = String.format(Locale.US, "%02d:%02d / %02d:%02d", sec / 60, sec % 60, totalSec / 60, totalSec % 60),
                    fontSize = 11.sp,
                    color = LeemColors.TextPrimary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.toggleMagnetic() }) {
                    Icon(
                        Icons.Default.Link,
                        contentDescription = stringResource(R.string.editor_magnetic),
                        tint = if (project.magneticTimeline) LeemColors.Mint else LeemColors.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = { viewModel.setZoom(state.timelineZoom - 0.3f) }) {
                    Icon(Icons.Default.ZoomOut, null, tint = LeemColors.TextMuted, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { viewModel.setZoom(state.timelineZoom + 0.3f) }) {
                    Icon(Icons.Default.ZoomIn, null, tint = LeemColors.TextMuted, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onAddMediaClick) {
                    Icon(Icons.Default.AddPhotoAlternate, null, tint = LeemColors.Mint, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Multi-Track Timeline
        val pixelsPerSec = 42.dp * state.timelineZoom
        val hScroll = rememberScrollState()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .background(Color(0xFF0E0E12))
                .verticalScroll(rememberScrollState())
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                // Track Labels Column
                Column(
                    modifier = Modifier
                        .width(62.dp)
                        .background(LeemColors.Surface)
                        .padding(vertical = 4.dp)
                ) {
                    project.tracks.forEach { track ->
                        Box(
                            modifier = Modifier
                                .height(26.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = track.name,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium,
                                color = LeemColors.TextMuted,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Scrollable Tracks Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(hScroll)
                        .padding(vertical = 4.dp)
                ) {
                    val totalMs = project.totalDurationMs.coerceAtLeast(10_000L)
                    val totalWidth = pixelsPerSec * (totalMs / 1000f) + 120.dp
                    Column(modifier = Modifier.width(totalWidth)) {
                        project.tracks.forEach { track ->
                            val trackColor = trackAccent(track.type)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                                    .padding(vertical = 2.dp)
                            ) {
                                track.clips.forEach { clip ->
                                    val startDp = pixelsPerSec * (clip.startMs / 1000f)
                                    val widthDp = (pixelsPerSec * (clip.durationMs / 1000f)).coerceAtLeast(36.dp)
                                    val selected = clip.id == state.selectedClipId
                                    Surface(
                                        modifier = Modifier
                                            .offset(x = startDp)
                                            .width(widthDp)
                                            .fillMaxHeight()
                                            .clickable {
                                                viewModel.selectClip(track.type, clip.id)
                                                viewModel.setPlayhead(clip.startMs)
                                            },
                                        shape = RoundedCornerShape(5.dp),
                                        color = trackColor.copy(alpha = if (selected) 0.9f else 0.45f),
                                        border = if (selected) BorderStroke(1.5.dp, Color.White) else null
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 4.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = clip.label,
                                                fontSize = 9.sp,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Playhead Indicator
                    val playheadX = pixelsPerSec * (state.playheadMs / 1000f)
                    Box(
                        modifier = Modifier
                            .offset(x = playheadX)
                            .width(2.dp)
                            .height(190.dp)
                            .background(Color.White)
                    )
                }
            }
        }

        // Expandable Tool Panel
        if (state.activeToolTab != EditorToolTab.NONE) {
            EditorToolPanel(
                activeTab = state.activeToolTab,
                project = project,
                selectedClip = state.selectedClip,
                viewModel = viewModel,
                exportProgress = exportProgress,
                exportStatus = exportStatus,
                onStartExport = { res, fps ->
                    exportProgress = 0
                    exportStatus = "Preparing export..."
                    exportEngine.exportProject(
                        project = project,
                        config = ExportConfig(resolutionHeight = res, fps = fps),
                        onProgress = { p -> exportProgress = p },
                        onCompleted = { file ->
                            lastExportFile = file
                            exportProgress = 100
                            exportStatus = "Saved: ${file.name}"
                            showExportDone = file
                        },
                        onError = { err ->
                            exportProgress = null
                            exportStatus = "Export failed: $err"
                            Toast.makeText(context, "Export failed: $err", Toast.LENGTH_LONG).show()
                        }
                    )
                },
                onShareExport = { shareVideo(context, lastExportFile) },
                onAddAdjustmentLayer = { viewModel.addAdjustmentLayer() }
            )
        }

        // Bottom CapCut-style Tool Strip
        val tools = listOf(
            Triple(EditorToolTab.EDIT, Icons.Default.ContentCut, stringResource(R.string.home_tab_edit)),
            Triple(EditorToolTab.AUDIO, Icons.Default.Audiotrack, stringResource(R.string.editor_audio)),
            Triple(EditorToolTab.TEXT, Icons.Default.TextFields, stringResource(R.string.editor_text)),
            Triple(EditorToolTab.STICKER, Icons.Default.EmojiEmotions, stringResource(R.string.editor_stickers)),
            Triple(EditorToolTab.EFFECT, Icons.Default.AutoFixHigh, stringResource(R.string.editor_effects)),
            Triple(EditorToolTab.FILTER, Icons.Default.FilterBAndW, stringResource(R.string.editor_filters)),
            Triple(EditorToolTab.ADJUST, Icons.Default.Tune, stringResource(R.string.editor_adjust)),
            Triple(EditorToolTab.RATIO, Icons.Default.AspectRatio, stringResource(R.string.editor_ratio)),
            Triple(EditorToolTab.SPEED, Icons.Default.Speed, stringResource(R.string.editor_speed)),
            Triple(EditorToolTab.TRANSFORM, Icons.Default.Transform, stringResource(R.string.editor_transform)),
            Triple(EditorToolTab.KEYFRAME, Icons.Default.Diamond, stringResource(R.string.editor_keyframes))
        )
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(LeemColors.Surface)
                .padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(tools) { (tab, icon, label) ->
                val active = state.activeToolTab == tab
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) LeemColors.MintDim else Color.Transparent)
                        .clickable { viewModel.setActiveTool(tab) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (active) LeemColors.Mint else LeemColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = label,
                        fontSize = 10.sp,
                        color = if (active) LeemColors.Mint else LeemColors.TextMuted
                    )
                }
            }
            // Additional quick tools mapped to editor panels
            items(listOf("Overlay", "Captions", "Voiceover", "Cutout", "Chroma key", "Crop", "Stabilize", "Background", "AI tools")) { name ->
                Column(
                    modifier = Modifier
                        .clickable {
                            val tab = when (name) {
                                "Overlay" -> EditorToolTab.STICKER
                                "Captions" -> EditorToolTab.TEXT
                                "Voiceover" -> EditorToolTab.AUDIO
                                "Cutout", "Crop" -> EditorToolTab.TRANSFORM
                                "Chroma key" -> EditorToolTab.FILTER
                                "Stabilize" -> EditorToolTab.EFFECT
                                "Background" -> EditorToolTab.RATIO
                                "AI tools" -> EditorToolTab.ADJUST
                                else -> EditorToolTab.EDIT
                            }
                            viewModel.setActiveTool(tab)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = name, tint = LeemColors.TextPrimary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(2.dp))
                    Text(name, fontSize = 10.sp, color = LeemColors.TextMuted)
                }
            }
        }
    }

    // Export success dialog — shows the saved location and lets the user share it.
    showExportDone?.let { file ->
        AlertDialog(
            onDismissRequest = { showExportDone = null },
            containerColor = LeemColors.SurfaceElevated,
            icon = { Icon(Icons.Default.Check, null, tint = LeemColors.Mint, modifier = Modifier.size(30.dp)) },
            title = { Text("Export completed!", color = LeemColors.TextPrimary) },
            text = {
                Column {
                    Text(
                        "Your video is saved without any watermark.",
                        color = LeemColors.TextPrimary,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Saved location:", color = LeemColors.TextMuted, fontSize = 11.sp)
                    Text(
                        file.absolutePath,
                        color = LeemColors.Sky,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    shareVideo(context, file)
                    showExportDone = null
                }) { Text("Share Video", color = LeemColors.Mint, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showExportDone = null }) {
                    Text("Done", color = LeemColors.TextMuted)
                }
            }
        )
    }
}

/** Share an exported video safely (never crashes if the file or provider is unavailable). */
private fun shareVideo(context: android.content.Context, file: File?) {
    if (file == null || !file.exists()) {
        Toast.makeText(context, "Export a video first", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(share, "Share Video"))
    }.onFailure {
        Toast.makeText(context, "Sharing is not available", Toast.LENGTH_SHORT).show()
    }
}

private fun trackAccent(type: TrackType): Color = when (type) {
    TrackType.MAIN_VIDEO -> Color(0xFF0EA5E9)
    TrackType.OVERLAY -> Color(0xFF6366F1)
    TrackType.TEXT -> Color(0xFFF59E0B)
    TrackType.STICKER -> Color(0xFFEC4899)
    TrackType.EFFECT -> Color(0xFFA855F7)
    TrackType.ADJUSTMENT -> Color(0xFF14B8A6)
    TrackType.AUDIO -> Color(0xFF10B981)
}
