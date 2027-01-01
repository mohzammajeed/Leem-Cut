package com.leemcut.app.ui.components

import androidx.compose.runtime.collectAsState
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leemcut.app.R
import com.leemcut.app.assets.DownloadedAssets
import com.leemcut.app.assets.RemoteAssetCache
import com.leemcut.app.data.AspectRatioPreset
import com.leemcut.app.data.BackgroundStyle
import com.leemcut.app.data.ColorAdjustment
import com.leemcut.app.data.EasingType
import com.leemcut.app.data.FilterPreset
import com.leemcut.app.data.ProjectData
import com.leemcut.app.data.SpeedCurvePreset
import com.leemcut.app.data.TimelineClip
import com.leemcut.app.data.VideoEffectType
import com.leemcut.app.editor.EditorToolTab
import com.leemcut.app.editor.EditorViewModel
import com.leemcut.app.ui.theme.LeemColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorToolPanel(
    activeTab: EditorToolTab,
    project: ProjectData,
    selectedClip: TimelineClip?,
    viewModel: EditorViewModel,
    exportProgress: Int?,
    exportStatus: String?,
    onStartExport: (Int, Int) -> Unit,
    onShareExport: () -> Unit,
    onAddAdjustmentLayer: () -> Unit
) {
    // Downloaded assets from the Online Library become usable directly here.
    val context = LocalContext.current
    val downloaded = remember(activeTab) { DownloadedAssets(context) }
    val downloadedFilters = remember(activeTab) { downloaded.filters() }
    val downloadedEffects = remember(activeTab) { downloaded.effects() }
    val downloadedAudio = remember(activeTab) { downloaded.musicNames() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp),
        color = LeemColors.SurfaceElevated,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState())
        ) {
            when (activeTab) {
                EditorToolTab.EDIT -> {
                    val clip = selectedClip
                    if (clip == null) {
                        HintText("Select a clip on the timeline to edit it.")
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ActionChip(Icons.Default.CallSplit, stringResource(R.string.editor_split)) { viewModel.splitSelectedClip() }
                            ActionChip(Icons.Default.ContentCopy, stringResource(R.string.editor_duplicate)) { viewModel.duplicateSelectedClip() }
                            ActionChip(Icons.Default.Delete, stringResource(R.string.editor_delete)) { viewModel.deleteSelectedClip() }
                            ActionChip(Icons.Default.SwapHoriz, stringResource(R.string.editor_reverse)) { viewModel.toggleReverseSelected() }
                            ActionChip(Icons.Default.PauseCircle, stringResource(R.string.editor_freeze)) { viewModel.freezeFrameSelected() }
                            ActionChip(Icons.Default.Audiotrack, stringResource(R.string.editor_extract_audio)) { viewModel.extractAudioFromSelected() }
                            ActionChip(
                                if (clip.isMuted) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                if (clip.isMuted) stringResource(R.string.editor_unmute) else stringResource(R.string.editor_mute)
                            ) { viewModel.toggleMuteSelected() }
                            ActionChip(Icons.Default.Add, "Adjust Layer", onAddAdjustmentLayer)
                        }
                    }
                }

                EditorToolTab.SPEED -> {
                    val clip = selectedClip
                    if (clip == null) {
                        HintText("Select a clip to adjust speed or speed curves.")
                    } else {
                        LabeledSlider("Speed", clip.speed, 0.25f..4f, "${String.format("%.2f", clip.speed)}x") {
                            viewModel.updateSpeed(it)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Curve Speed Presets", style = MaterialTheme.typography.labelMedium, color = LeemColors.TextMuted)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                            items(SpeedCurvePreset.entries) { preset ->
                                FilterChip(
                                    selected = clip.speedCurve == preset,
                                    onClick = { viewModel.updateSpeed(preset.points.average().toFloat().coerceIn(0.25f, 4f), preset) },
                                    label = { Text(preset.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LeemColors.Mint,
                                        selectedLabelColor = Color(0xFF042219)
                                    )
                                )
                            }
                        }
                    }
                }

                EditorToolTab.TRANSFORM -> {
                    val clip = selectedClip
                    if (clip == null) {
                        HintText("Select a clip to rotate, flip, scale, or move.")
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActionChip(Icons.Default.RotateRight, "+90°") {
                                viewModel.updateTransform(rotationDeg = (clip.rotationDeg + 90f) % 360f)
                            }
                            ActionChip(Icons.Default.Flip, "Flip H") {
                                viewModel.updateTransform(flipH = !clip.flipHorizontal)
                            }
                            ActionChip(Icons.Default.SwapHoriz, "Flip V") {
                                viewModel.updateTransform(flipV = !clip.flipVertical)
                            }
                        }
                        LabeledSlider("Scale", clip.scale, 0.3f..3f, "${(clip.scale * 100).toInt()}%") {
                            viewModel.updateTransform(scale = it)
                        }
                        LabeledSlider("Opacity", clip.opacity, 0f..1f, "${(clip.opacity * 100).toInt()}%") {
                            viewModel.updateTransform(opacity = it)
                        }
                        LabeledSlider("Rotation", clip.rotationDeg, -180f..180f, "${clip.rotationDeg.toInt()}°") {
                            viewModel.updateTransform(rotationDeg = it)
                        }
                    }
                }

                EditorToolTab.KEYFRAME -> {
                    val clip = selectedClip
                    if (clip == null) {
                        HintText("Select a clip to add position/scale/rotation/opacity keyframes.")
                    } else {
                        var chosenEasing by remember { mutableStateOf(EasingType.EASE_IN_OUT) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            ActionChip(Icons.Default.Diamond, "Add Keyframe") {
                                viewModel.addKeyframeAtPlayhead(chosenEasing)
                            }
                            Text("${clip.keyframes.size} keyframes", style = MaterialTheme.typography.labelMedium, color = LeemColors.Mint)
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                            items(EasingType.entries) { easing ->
                                FilterChip(
                                    selected = chosenEasing == easing,
                                    onClick = { chosenEasing = easing },
                                    label = { Text(easing.label, fontSize = 10.sp) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        clip.keyframes.forEach { kf ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "◆ ${kf.timeOffsetMs}ms • ${kf.easing.label} • scale ${(kf.scale * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LeemColors.TextPrimary
                                )
                                TextButton(onClick = { viewModel.removeKeyframe(kf.id) }) {
                                    Text("Remove", color = LeemColors.Rose, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }

                EditorToolTab.FILTER -> {
                    val clip = selectedClip
                    if (clip == null) {
                        HintText("Select a clip to apply filters.")
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items((FilterPreset.entries + downloadedFilters).distinct()) { preset ->
                                FilterChip(
                                    selected = clip.filter == preset,
                                    onClick = { viewModel.updateFilter(preset) },
                                    label = { Text(preset.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LeemColors.Mint,
                                        selectedLabelColor = Color(0xFF042219)
                                    )
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LabeledSlider("Intensity", clip.filterIntensity, 0f..1f, "${(clip.filterIntensity * 100).toInt()}%") {
                            viewModel.updateFilter(clip.filter, it)
                        }
                    }
                }

                EditorToolTab.ADJUST -> {
                    val clip = selectedClip
                    if (clip == null) {
                        HintText("Select a clip or adjustment layer to color grade.")
                    } else {
                        val a = clip.adjustment
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { viewModel.updateAdjustment { ColorAdjustment() } }) {
                                Icon(Icons.Default.Refresh, null, modifier = Modifier.size(14.dp), tint = LeemColors.Mint)
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.adj_reset), color = LeemColors.Mint, fontSize = 11.sp)
                            }
                        }
                        LabeledSlider(stringResource(R.string.adj_brightness), a.brightness, -1f..1f) { v -> viewModel.updateAdjustment { it.copy(brightness = v) } }
                        LabeledSlider(stringResource(R.string.adj_contrast), a.contrast, -1f..1f) { v -> viewModel.updateAdjustment { it.copy(contrast = v) } }
                        LabeledSlider(stringResource(R.string.adj_saturation), a.saturation, -1f..1f) { v -> viewModel.updateAdjustment { it.copy(saturation = v) } }
                        LabeledSlider(stringResource(R.string.adj_exposure), a.exposure, -1f..1f) { v -> viewModel.updateAdjustment { it.copy(exposure = v) } }
                        LabeledSlider(stringResource(R.string.adj_highlights), a.highlights, -1f..1f) { v -> viewModel.updateAdjustment { it.copy(highlights = v) } }
                        LabeledSlider(stringResource(R.string.adj_shadows), a.shadows, -1f..1f) { v -> viewModel.updateAdjustment { it.copy(shadows = v) } }
                        LabeledSlider(stringResource(R.string.adj_temperature), a.temperature, -1f..1f) { v -> viewModel.updateAdjustment { it.copy(temperature = v) } }
                        LabeledSlider(stringResource(R.string.adj_vignette), a.vignette, 0f..1f) { v -> viewModel.updateAdjustment { it.copy(vignette = v) } }
                        LabeledSlider(stringResource(R.string.adj_sharpen), a.sharpen, 0f..1f) { v -> viewModel.updateAdjustment { it.copy(sharpen = v) } }
                        LabeledSlider(stringResource(R.string.adj_hue), a.hue, -180f..180f) { v -> viewModel.updateAdjustment { it.copy(hue = v) } }
                        LabeledSlider(stringResource(R.string.adj_fade), a.fade, 0f..1f) { v -> viewModel.updateAdjustment { it.copy(fade = v) } }
                    }
                }

                EditorToolTab.EFFECT -> {
                    Text("Transition (fade in)", style = MaterialTheme.typography.labelMedium, color = LeemColors.TextMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            com.leemcut.app.data.TransitionType.NONE,
                            com.leemcut.app.data.TransitionType.FADE_BLACK,
                            com.leemcut.app.data.TransitionType.FADE_WHITE
                        ).forEach { type ->
                            FilterChip(
                                selected = selectedClip?.transition == type,
                                onClick = { viewModel.updateTransition(type) },
                                label = { Text(type.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    val clip = selectedClip
                    if (clip == null) {
                        HintText("Select a clip to apply OpenGL GPU effects.")
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items((VideoEffectType.entries + downloadedEffects).distinct()) { eff ->
                                FilterChip(
                                    selected = clip.effect == eff,
                                    onClick = { viewModel.updateEffect(eff) },
                                    label = { Text(eff.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LeemColors.Sky,
                                        selectedLabelColor = Color(0xFF041D2E)
                                    )
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LabeledSlider("Intensity", clip.effectIntensity, 0f..1f, "${(clip.effectIntensity * 100).toInt()}%") {
                            viewModel.updateEffect(clip.effect, it)
                        }
                    }
                }

                EditorToolTab.TEXT -> {
                    val ui by viewModel.uiState.collectAsState()
                    val selected = ui.selectedClip?.takeIf { it.trackType == com.leemcut.app.data.TrackType.TEXT }
                    var input by remember(selected?.id) { mutableStateOf(selected?.textContent ?: "") }
                    var textColor by remember(selected?.id) { mutableStateOf(selected?.textColorHex ?: 0xFFFFFFFFL) }
                    val palette = listOf(0xFFFFFFFFL, 0xFF16F2B3L, 0xFF38BDF8L, 0xFFFBBF24L, 0xFFFB7185L, 0xFFA78BFAL)
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Enter text (supports Urdu/Arabic/Hindi/Bengali)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LeemColors.Mint,
                            unfocusedBorderColor = LeemColors.Border
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            palette.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .clickable { textColor = hex }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                viewModel.addTextClip(input.ifBlank { "Text" }, colorHex = textColor)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = LeemColors.Mint, contentColor = Color(0xFF042219))
                        ) {
                            Text("Add Text", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (selected != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                if (input.isNotBlank()) viewModel.updateSelectedClip {
                                    it.copy(textContent = input.trim(), label = input.trim().take(18), textColorHex = textColor)
                                }
                            }) { Text("Save changes") }
                            Button(onClick = { viewModel.deleteSelectedClip() }) { Text("Delete") }
                        }
                    }
                }

                EditorToolTab.STICKER -> {
                    Text("Starter Stickers (more download on demand)", style = MaterialTheme.typography.labelMedium, color = LeemColors.TextMuted)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        RemoteAssetCache.starterStickers.forEach { emoji ->
                            Surface(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clickable { viewModel.addStickerClip(emoji) },
                                shape = RoundedCornerShape(10.dp),
                                color = LeemColors.Surface
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(emoji, fontSize = 22.sp)
                                }
                            }
                        }
                    }
                }

                EditorToolTab.AUDIO -> {
                    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri != null) {
                            runCatching {
                                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            viewModel.addMusic(uri, "Music")
                        }
                    }
                    Button(onClick = { musicPicker.launch(arrayOf("audio/*")) }) {
                        Text("🎵 Add music from phone")
                    }
                    if (selectedClip != null) {
                        Spacer(Modifier.height(8.dp))
                        LabeledSlider(
                            "Clip Volume",
                            if (selectedClip.isMuted) 0f else selectedClip.volume,
                            0f..2f,
                            if (selectedClip.isMuted) "Muted" else "${(selectedClip.volume * 100).toInt()}%"
                        ) { newVol ->
                            viewModel.updateSelectedClip {
                                it.copy(volume = newVol, isMuted = newVol <= 0.01f)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("On-Demand Audio Packs (cached locally)", style = MaterialTheme.typography.labelMedium, color = LeemColors.TextMuted)
                    Spacer(Modifier.height(6.dp))
                    RemoteAssetCache.starterAudioLibrary.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.addAudioClip(item.name) }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${item.previewGlyph}  ${item.name}", color = LeemColors.TextPrimary, fontSize = 13.sp)
                            Text("${item.sizeKb} KB • + Add", color = LeemColors.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (downloadedAudio.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Downloaded from Library", style = MaterialTheme.typography.labelMedium, color = LeemColors.Mint)
                        Spacer(Modifier.height(4.dp))
                        downloadedAudio.forEach { name ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.addAudioClip(name) }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("🎵  $name", color = LeemColors.TextPrimary, fontSize = 13.sp)
                                Text("+ Add", color = LeemColors.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                EditorToolTab.RATIO -> {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AspectRatioPreset.entries) { ratio ->
                            FilterChip(
                                selected = project.aspectRatio == ratio,
                                onClick = { viewModel.updateAspectRatio(ratio) },
                                label = { Text(ratio.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LeemColors.Mint,
                                    selectedLabelColor = Color(0xFF042219)
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Canvas Background", style = MaterialTheme.typography.labelMedium, color = LeemColors.TextMuted)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        items(BackgroundStyle.entries) { bg ->
                            FilterChip(
                                selected = project.backgroundStyle == bg,
                                onClick = { viewModel.updateBackground(bg) },
                                label = { Text(bg.name.replace("_", " "), fontSize = 10.sp) }
                            )
                        }
                    }
                }

                EditorToolTab.EXPORT -> {
                    var res by remember { mutableIntStateOf(1080) }
                    var fps by remember { mutableIntStateOf(30) }
                    Text(stringResource(R.string.export_no_watermark), style = MaterialTheme.typography.labelMedium, color = LeemColors.Mint)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(480, 720, 1080, 2160).forEach { r ->
                            FilterChip(
                                selected = res == r,
                                onClick = { res = r },
                                label = { Text(if (r == 2160) "4K" else "${r}p", fontSize = 11.sp) }
                            )
                        }
                        listOf(30, 60).forEach { f ->
                            FilterChip(
                                selected = fps == f,
                                onClick = { fps = f },
                                label = { Text("${f}fps", fontSize = 11.sp) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (exportProgress != null) {
                        LinearProgressIndicator(
                            progress = { exportProgress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = LeemColors.Mint
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    exportStatus?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = LeemColors.Sky)
                        Spacer(Modifier.height(6.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onStartExport(res, fps) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = LeemColors.Mint, contentColor = Color(0xFF042219))
                        ) {
                            Text(stringResource(R.string.export_start), fontWeight = FontWeight.Bold)
                        }
                        if (exportProgress == 100) {
                            Button(
                                onClick = onShareExport,
                                colors = ButtonDefaults.buttonColors(containerColor = LeemColors.Sky, contentColor = Color(0xFF041D2E))
                            ) {
                                Text(stringResource(R.string.export_share))
                            }
                        }
                    }
                }

                EditorToolTab.NONE -> Unit
            }
        }
    }
}

@Composable
private fun ActionChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = LeemColors.Surface,
        border = BorderStroke(1.dp, LeemColors.Border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = LeemColors.Mint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, fontSize = 11.sp, color = LeemColors.TextPrimary)
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String = String.format("%.2f", value),
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = LeemColors.TextPrimary)
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = LeemColors.Mint)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = LeemColors.Mint,
                activeTrackColor = LeemColors.Mint,
                inactiveTrackColor = LeemColors.Border
            )
        )
    }
}

@Composable
private fun HintText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = LeemColors.TextMuted,
        modifier = Modifier.padding(vertical = 12.dp)
    )
}
