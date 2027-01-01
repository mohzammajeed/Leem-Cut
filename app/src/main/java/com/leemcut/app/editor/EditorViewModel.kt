package com.leemcut.app.editor

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.leemcut.app.data.AspectRatioPreset
import com.leemcut.app.data.BackgroundStyle
import com.leemcut.app.data.ColorAdjustment
import com.leemcut.app.data.EasingType
import com.leemcut.app.data.FilterPreset
import com.leemcut.app.data.Keyframe
import com.leemcut.app.data.ProjectData
import com.leemcut.app.data.ProjectRepository
import com.leemcut.app.data.SpeedCurvePreset
import com.leemcut.app.data.TemplateItem
import com.leemcut.app.data.TimelineClip
import com.leemcut.app.data.TrackType
import com.leemcut.app.data.TransitionType
import com.leemcut.app.data.VideoEffectType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class EditorToolTab {
    NONE, EDIT, SPEED, TRANSFORM, KEYFRAME, FILTER, ADJUST, EFFECT, TEXT, STICKER, AUDIO, RATIO, EXPORT
}

data class EditorUiState(
    val project: ProjectData? = null,
    val selectedTrackType: TrackType? = null,
    val selectedClipId: String? = null,
    val playheadMs: Long = 0L,
    val isPlaying: Boolean = false,
    val timelineZoom: Float = 1f, // 0.5x .. 4.0x
    val activeToolTab: EditorToolTab = EditorToolTab.NONE,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val autoSavedBadge: Boolean = false,
    val statusMessage: String? = null
) {
    val selectedClip: TimelineClip?
        get() = project?.tracks
            ?.flatMap { it.clips }
            ?.firstOrNull { it.id == selectedClipId }
}

class EditorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ProjectRepository(application)

    private val _projects = MutableStateFlow<List<ProjectData>>(emptyList())
    val projects: StateFlow<List<ProjectData>> = _projects.asStateFlow()

    private val _templates = MutableStateFlow<List<TemplateItem>>(repository.getTemplates())
    val templates: StateFlow<List<TemplateItem>> = _templates.asStateFlow()

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<ProjectData>()
    private val redoStack = ArrayDeque<ProjectData>()
    private var autoSaveJob: Job? = null
    private var playJob: Job? = null
    private var playerDrivenPlayback = false

    init {
        refreshProjects()
    }

    fun refreshProjects() {
        viewModelScope.launch {
            _projects.value = repository.listProjects()
        }
    }

    fun createNewProject(name: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val project = repository.createProject(name = name)
            refreshProjects()
            openProject(project)
            onCreated(project.id)
        }
    }

    fun createFromTemplate(template: TemplateItem, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val project = repository.createFromTemplate(template)
            refreshProjects()
            openProject(project)
            onCreated(project.id)
        }
    }

    fun createFromTemplateWithMedia(
        template: TemplateItem,
        items: List<com.leemcut.app.data.DeviceMediaItem>,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            var cursor = 0L
            val mainClips = items.map { item ->
                val dur = item.durationMs.coerceAtLeast(2500L)
                val clip = TimelineClip(
                    label = item.name,
                    uriString = item.uri.toString(),
                    trackType = TrackType.MAIN_VIDEO,
                    startMs = cursor,
                    durationMs = dur,
                    sourceTrimEndMs = dur,
                    filter = template.filter,
                    effect = template.effect,
                    speedCurve = template.speedCurve
                )
                cursor += dur
                clip
            }
            val textClip = TimelineClip(
                label = "Title",
                trackType = TrackType.TEXT,
                startMs = 200L,
                durationMs = (cursor - 400L).coerceAtLeast(1500L),
                textContent = template.title,
                textColorHex = 0xFFFFFFFF,
                textSizeSp = 28f
            )
            val baseProject = repository.createProject(
                name = template.title,
                aspectRatio = template.aspectRatio
            )
            val updated = baseProject.copy(
                thumbnailColorHex = template.accentColorHex,
                tracks = baseProject.tracks.map { track ->
                    when (track.type) {
                        TrackType.MAIN_VIDEO -> track.copy(clips = mainClips)
                        TrackType.TEXT -> track.copy(clips = listOf(textClip))
                        else -> track
                    }
                }
            )
            repository.saveProject(updated)
            refreshProjects()
            openProject(updated)
            onCreated(updated.id)
        }
    }

    fun createProjectWithMedia(
        name: String,
        items: List<com.leemcut.app.data.DeviceMediaItem>,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            var cursor = 0L
            val clips = items.map { item ->
                val clip = TimelineClip(
                    label = item.name,
                    uriString = item.uri.toString(),
                    trackType = TrackType.MAIN_VIDEO,
                    startMs = cursor,
                    durationMs = item.durationMs.coerceAtLeast(1000L),
                    sourceTrimEndMs = item.durationMs.coerceAtLeast(1000L)
                )
                cursor += clip.durationMs
                clip
            }
            val base = repository.createProject(name = name)
            val withMedia = base.copy(
                tracks = base.tracks.map { t ->
                    if (t.type == TrackType.MAIN_VIDEO) t.copy(clips = clips) else t
                }
            )
            val saved = repository.saveProject(withMedia)
            refreshProjects()
            openProject(saved)
            onCreated(saved.id)
        }
    }

    fun addMediaItems(items: List<com.leemcut.app.data.DeviceMediaItem>) {
        if (items.isEmpty()) return
        mutateProject { project ->
            val mainTrack = project.tracks.firstOrNull { it.type == TrackType.MAIN_VIDEO } ?: return@mutateProject project
            var cursor = mainTrack.clips.maxOfOrNull { it.startMs + it.durationMs } ?: 0L
            val newClips = items.map { item ->
                val clip = TimelineClip(
                    label = item.name,
                    uriString = item.uri.toString(),
                    trackType = TrackType.MAIN_VIDEO,
                    startMs = cursor,
                    durationMs = item.durationMs.coerceAtLeast(1000L),
                    sourceTrimEndMs = item.durationMs.coerceAtLeast(1000L)
                )
                cursor += clip.durationMs
                clip
            }
            _uiState.update {
                it.copy(selectedTrackType = TrackType.MAIN_VIDEO, selectedClipId = newClips.first().id)
            }
            project.copy(
                tracks = project.tracks.map { t ->
                    if (t.type == TrackType.MAIN_VIDEO) t.copy(clips = t.clips + newClips) else t
                }
            )
        }
    }

    fun openProjectById(id: String) {
        viewModelScope.launch {
            repository.loadProject(id)?.let { openProject(it) }
        }
    }

    private fun openProject(project: ProjectData) {
        undoStack.clear()
        redoStack.clear()
        val firstClip = project.tracks.firstOrNull { it.clips.isNotEmpty() }?.clips?.firstOrNull()
        _uiState.value = EditorUiState(
            project = project,
            selectedTrackType = firstClip?.trackType,
            selectedClipId = firstClip?.id,
            playheadMs = 0L,
            canUndo = false,
            canRedo = false
        )
    }

    fun renameProject(id: String, newName: String) {
        viewModelScope.launch {
            repository.renameProject(id, newName)
            refreshProjects()
        }
    }

    fun duplicateProject(id: String) {
        viewModelScope.launch {
            repository.duplicateProject(id)
            refreshProjects()
        }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch {
            repository.deleteProject(id)
            refreshProjects()
        }
    }

    fun selectClip(trackType: TrackType, clipId: String) {
        _uiState.update {
            it.copy(selectedTrackType = trackType, selectedClipId = clipId)
        }
    }

    fun setActiveTool(tab: EditorToolTab) {
        _uiState.update {
            it.copy(activeToolTab = if (it.activeToolTab == tab) EditorToolTab.NONE else tab)
        }
    }

    fun setPlayhead(ms: Long) {
        val maxDur = _uiState.value.project?.totalDurationMs?.coerceAtLeast(1000L) ?: 1000L
        _uiState.update { it.copy(playheadMs = ms.coerceIn(0L, maxDur)) }
    }

    /**
     * When true, the playhead is advanced by the real video player instead of the
     * internal ticker, so the timeline stays in sync with what is being previewed.
     */
    fun setPlayerDrivenPlayback(enabled: Boolean) {
        playerDrivenPlayback = enabled
    }

    fun togglePlay() {
        val currentlyPlaying = _uiState.value.isPlaying
        if (currentlyPlaying) {
            playJob?.cancel()
            _uiState.update { it.copy(isPlaying = false) }
        } else {
            _uiState.update { it.copy(isPlaying = true) }
            playJob?.cancel()
            playJob = viewModelScope.launch {
                while (true) {
                    delay(50L)
                    if (playerDrivenPlayback) continue
                    val project = _uiState.value.project ?: break
                    val total = project.totalDurationMs.coerceAtLeast(1000L)
                    val next = _uiState.value.playheadMs + 50L
                    if (next >= total) {
                        _uiState.update { it.copy(playheadMs = 0L, isPlaying = false) }
                        break
                    } else {
                        _uiState.update { it.copy(playheadMs = next) }
                    }
                }
            }
        }
    }

    fun setZoom(zoom: Float) {
        _uiState.update { it.copy(timelineZoom = zoom.coerceIn(0.5f, 4f)) }
    }

    fun toggleSnap() {
        mutateProject { it.copy(snapEnabled = !it.snapEnabled) }
    }

    fun toggleMagnetic() {
        mutateProject { it.copy(magneticTimeline = !it.magneticTimeline) }
    }

    fun addMediaClip(uri: Uri, label: String, trackType: TrackType = TrackType.MAIN_VIDEO, durationMs: Long = 5000L) {
        mutateProject { project ->
            val targetTrack = project.tracks.firstOrNull { it.type == trackType } ?: return@mutateProject project
            val start = if (trackType == TrackType.MAIN_VIDEO) {
                targetTrack.clips.maxOfOrNull { it.startMs + it.durationMs } ?: 0L
            } else {
                _uiState.value.playheadMs
            }
            val newClip = TimelineClip(
                label = label,
                uriString = uri.toString(),
                trackType = trackType,
                startMs = start,
                durationMs = durationMs
            )
            _uiState.update { it.copy(selectedTrackType = trackType, selectedClipId = newClip.id) }
            project.copy(
                tracks = project.tracks.map { t ->
                    if (t.type == trackType) t.copy(clips = t.clips + newClip) else t
                }
            )
        }
    }

    fun addTextClip(text: String, colorHex: Long = 0xFFFFFFFF, sizeSp: Float = 28f) {
        val clean = text.trim().ifEmpty { "Text" }
        mutateProject { project ->
            val newClip = TimelineClip(
                label = clean.take(18),
                trackType = TrackType.TEXT,
                startMs = _uiState.value.playheadMs,
                durationMs = 3000L,
                textContent = clean,
                posY = 0.35f,
                textColorHex = colorHex,
                textSizeSp = sizeSp
            )
            _uiState.update { it.copy(selectedTrackType = TrackType.TEXT, selectedClipId = newClip.id) }
            project.copy(
                tracks = project.tracks.map { t ->
                    if (t.type == TrackType.TEXT) t.copy(clips = t.clips + newClip) else t
                }
            )
        }
    }

    fun selectOverlay(id: String) {
        val clip = _uiState.value.project?.tracks?.flatMap { it.clips }?.firstOrNull { it.id == id } ?: return
        _uiState.update { it.copy(selectedTrackType = clip.trackType, selectedClipId = id) }
    }

    fun addStickerClip(glyph: String) {
        mutateProject { project ->
            val newClip = TimelineClip(
                label = glyph,
                trackType = TrackType.STICKER,
                startMs = _uiState.value.playheadMs,
                durationMs = 3000L,
                stickerGlyph = glyph,
                posX = 0.3f,
                posY = -0.35f
            )
            _uiState.update { it.copy(selectedTrackType = TrackType.STICKER, selectedClipId = newClip.id) }
            project.copy(
                tracks = project.tracks.map { t ->
                    if (t.type == TrackType.STICKER) t.copy(clips = t.clips + newClip) else t
                }
            )
        }
    }

    /** Background music from the phone. A new pick replaces the old one. */
    fun addMusic(uri: Uri, title: String) {
        mutateProject { project ->
            val length = project.tracks.firstOrNull { it.type == TrackType.MAIN_VIDEO }
                ?.clips?.sumOf { it.durationMs } ?: 0L
            val music = TimelineClip(
                label = title,
                uriString = uri.toString(),
                trackType = TrackType.AUDIO,
                startMs = 0L,
                durationMs = length.coerceAtLeast(1000L),
                textFontKey = "music"
            )
            _uiState.update { it.copy(selectedTrackType = TrackType.AUDIO, selectedClipId = music.id, statusMessage = "Music added") }
            project.copy(
                tracks = project.tracks.map { t ->
                    if (t.type == TrackType.AUDIO) t.copy(clips = t.clips.filterNot { it.textFontKey == "music" } + music) else t
                }
            )
        }
    }

    fun addAudioClip(title: String) {
        mutateProject { project ->
            val newClip = TimelineClip(
                label = title,
                trackType = TrackType.AUDIO,
                startMs = _uiState.value.playheadMs,
                durationMs = 6000L
            )
            _uiState.update { it.copy(selectedTrackType = TrackType.AUDIO, selectedClipId = newClip.id) }
            project.copy(
                tracks = project.tracks.map { t ->
                    if (t.type == TrackType.AUDIO) t.copy(clips = t.clips + newClip) else t
                }
            )
        }
    }

    fun addAdjustmentLayer() {
        mutateProject { project ->
            val newClip = TimelineClip(
                label = "Adjust Layer",
                trackType = TrackType.ADJUSTMENT,
                startMs = _uiState.value.playheadMs,
                durationMs = 4000L
            )
            _uiState.update { it.copy(selectedTrackType = TrackType.ADJUSTMENT, selectedClipId = newClip.id) }
            project.copy(
                tracks = project.tracks.map { t ->
                    if (t.type == TrackType.ADJUSTMENT) t.copy(clips = t.clips + newClip) else t
                }
            )
        }
    }

    fun splitSelectedClip() {
        val clip = _uiState.value.selectedClip ?: return
        val splitPoint = _uiState.value.playheadMs
        val rel = if (splitPoint in (clip.startMs + 250L) until (clip.startMs + clip.durationMs - 250L)) {
            splitPoint - clip.startMs
        } else {
            clip.durationMs / 2L
        }
        if (rel < 200L || clip.durationMs - rel < 200L) return

        val firstPart = clip.copy(
            durationMs = rel,
            sourceTrimEndMs = clip.sourceTrimStartMs + rel
        )
        val secondPart = clip.copy(
            id = UUID.randomUUID().toString(),
            label = "${clip.label} B",
            startMs = clip.startMs + rel,
            durationMs = clip.durationMs - rel,
            sourceTrimStartMs = clip.sourceTrimStartMs + rel
        )
        mutateProject { project ->
            project.copy(
                tracks = project.tracks.map { t ->
                    if (t.type == clip.trackType) {
                        val updated = t.clips.flatMap { c ->
                            if (c.id == clip.id) listOf(firstPart, secondPart) else listOf(c)
                        }
                        t.copy(clips = updated)
                    } else t
                }
            )
        }
        _uiState.update { it.copy(selectedClipId = secondPart.id, statusMessage = "Clip split") }
    }

    fun deleteSelectedClip() {
        val clip = _uiState.value.selectedClip ?: return
        mutateProject { project ->
            project.copy(
                tracks = project.tracks.map { t ->
                    if (t.type == clip.trackType) {
                        val remaining = t.clips.filterNot { it.id == clip.id }
                        val finalClips = if (project.magneticTimeline && t.type == TrackType.MAIN_VIDEO) {
                            compactClips(remaining)
                        } else remaining
                        t.copy(clips = finalClips)
                    } else t
                }
            )
        }
        _uiState.update { it.copy(selectedClipId = null, selectedTrackType = null) }
    }

    fun duplicateSelectedClip() {
        val clip = _uiState.value.selectedClip ?: return
        val copy = clip.copy(
            id = UUID.randomUUID().toString(),
            label = "${clip.label} Copy",
            startMs = clip.startMs + clip.durationMs
        )
        mutateProject { project ->
            project.copy(
                tracks = project.tracks.map { t ->
                    if (t.type == clip.trackType) t.copy(clips = insertAfter(t, clip.id, copy)) else t
                }
            )
        }
        _uiState.update { it.copy(selectedClipId = copy.id) }
    }

    fun toggleMuteSelected() {
        updateSelectedClip { it.copy(isMuted = !it.isMuted) }
    }

    fun toggleReverseSelected() {
        updateSelectedClip { it.copy(isReversed = !it.isReversed) }
        _uiState.update { it.copy(statusMessage = "Reverse toggled") }
    }

    fun freezeFrameSelected() {
        val clip = _uiState.value.selectedClip ?: return
        val freeze = clip.copy(
            id = UUID.randomUUID().toString(),
            label = "Freeze Frame",
            startMs = clip.startMs + clip.durationMs,
            durationMs = 2000L,
            isFrozenFrame = true,
            speed = 1f
        )
        mutateProject { project ->
            project.copy(
                tracks = project.tracks.map { t ->
                    if (t.type == clip.trackType) t.copy(clips = insertAfter(t, clip.id, freeze)) else t
                }
            )
        }
        _uiState.update { it.copy(selectedClipId = freeze.id, statusMessage = "Freeze frame added") }
    }

    fun extractAudioFromSelected() {
        val clip = _uiState.value.selectedClip ?: return
        if (clip.trackType != TrackType.MAIN_VIDEO && clip.trackType != TrackType.OVERLAY) return
        val audioClip = TimelineClip(
            label = "${clip.label} (Audio)",
            uriString = clip.uriString,
            trackType = TrackType.AUDIO,
            startMs = clip.startMs,
            durationMs = clip.durationMs,
            sourceTrimStartMs = clip.sourceTrimStartMs,
            sourceTrimEndMs = clip.sourceTrimEndMs,
            speed = clip.speed,
            volume = clip.volume,
            textFontKey = "extracted"
        )
        mutateProject { project ->
            project.copy(
                tracks = project.tracks.map { t ->
                    when (t.type) {
                        clip.trackType -> t.copy(clips = t.clips.map { if (it.id == clip.id) it.copy(isMuted = true) else it })
                        TrackType.AUDIO -> t.copy(clips = t.clips + audioClip)
                        else -> t
                    }
                }
            )
        }
        _uiState.update { it.copy(statusMessage = "Audio extracted to Audio track") }
    }

    fun updateSpeed(speed: Float, curve: SpeedCurvePreset? = null) {
        updateSelectedClip { c ->
            c.copy(
                speed = speed.coerceIn(0.25f, 4f),
                speedCurve = curve ?: c.speedCurve
            )
        }
    }

    fun updateTransform(
        rotationDeg: Float? = null,
        flipH: Boolean? = null,
        flipV: Boolean? = null,
        scale: Float? = null,
        posX: Float? = null,
        posY: Float? = null,
        opacity: Float? = null
    ) {
        updateSelectedClip { c ->
            c.copy(
                rotationDeg = rotationDeg ?: c.rotationDeg,
                flipHorizontal = flipH ?: c.flipHorizontal,
                flipVertical = flipV ?: c.flipVertical,
                scale = scale ?: c.scale,
                posX = posX ?: c.posX,
                posY = posY ?: c.posY,
                opacity = opacity ?: c.opacity
            )
        }
    }

    fun addKeyframeAtPlayhead(easing: EasingType = EasingType.EASE_IN_OUT) {
        val clip = _uiState.value.selectedClip ?: return
        val offset = (_uiState.value.playheadMs - clip.startMs).coerceIn(0L, clip.durationMs)
        val kf = Keyframe(
            timeOffsetMs = offset,
            posX = clip.posX,
            posY = clip.posY,
            scale = clip.scale,
            rotationDeg = clip.rotationDeg,
            opacity = clip.opacity,
            easing = easing
        )
        updateSelectedClip { c ->
            c.copy(keyframes = (c.keyframes + kf).sortedBy { it.timeOffsetMs })
        }
        _uiState.update { it.copy(statusMessage = "Keyframe added (${easing.label})") }
    }

    fun removeKeyframe(kfId: String) {
        updateSelectedClip { c -> c.copy(keyframes = c.keyframes.filterNot { it.id == kfId }) }
    }

    fun updateFilter(filter: FilterPreset, intensity: Float? = null) {
        updateSelectedClip { c ->
            c.copy(filter = filter, filterIntensity = intensity ?: c.filterIntensity)
        }
    }

    fun updateAdjustment(transform: (ColorAdjustment) -> ColorAdjustment) {
        updateSelectedClip { c -> c.copy(adjustment = transform(c.adjustment)) }
    }

    fun updateEffect(effect: VideoEffectType, intensity: Float? = null) {
        updateSelectedClip { c ->
            c.copy(effect = effect, effectIntensity = intensity ?: c.effectIntensity)
        }
    }

    fun updateTransition(transition: TransitionType) {
        updateSelectedClip { c -> c.copy(transition = transition) }
    }

    fun updateAspectRatio(preset: AspectRatioPreset, customW: Int? = null, customH: Int? = null) {
        mutateProject { p ->
            p.copy(
                aspectRatio = preset,
                customWidth = customW ?: p.customWidth,
                customHeight = customH ?: p.customHeight
            )
        }
    }

    fun updateBackground(style: BackgroundStyle, colorHex: Long? = null) {
        mutateProject { p ->
            p.copy(backgroundStyle = style, backgroundColorHex = colorHex ?: p.backgroundColorHex)
        }
    }

    fun updateSelectedClip(transform: (TimelineClip) -> TimelineClip) {
        val clipId = _uiState.value.selectedClipId ?: return
        mutateProject { project ->
            project.copy(
                tracks = project.tracks.map { t ->
                    t.copy(clips = t.clips.map { c -> if (c.id == clipId) transform(c) else c })
                }
            )
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        _uiState.value.project?.let { redoStack.addLast(it) }
        _uiState.update {
            it.copy(
                project = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleAutoSave(prev)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        _uiState.value.project?.let { undoStack.addLast(it) }
        _uiState.update {
            it.copy(
                project = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        scheduleAutoSave(next)
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun mutateProject(transform: (ProjectData) -> ProjectData) {
        val current = _uiState.value.project ?: return
        val updated = transform(current)
        if (updated == current) return
        if (undoStack.size >= 50) undoStack.removeFirst()
        undoStack.addLast(current)
        redoStack.clear()
        _uiState.update {
            it.copy(
                project = updated,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                autoSavedBadge = false
            )
        }
        scheduleAutoSave(updated)
    }

    private fun scheduleAutoSave(project: ProjectData) {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(450L)
            repository.saveProject(project)
            _uiState.update { it.copy(autoSavedBadge = true) }
            refreshProjects()
        }
    }

    /** Places [added] right after the source clip; on the main track later clips move along. */
    private fun insertAfter(track: com.leemcut.app.data.Track, afterId: String, added: TimelineClip): List<TimelineClip> {
        val list = track.clips.toMutableList()
        list.add(list.indexOfFirst { it.id == afterId } + 1, added)
        if (track.type != TrackType.MAIN_VIDEO) return list
        var cursor = 0L
        return list.map { c -> c.copy(startMs = cursor).also { cursor += c.durationMs } }
    }

    private fun compactClips(clips: List<TimelineClip>): List<TimelineClip> {
        var cursor = 0L
        return clips.sortedBy { it.startMs }.map { clip ->
            val moved = clip.copy(startMs = cursor)
            cursor += clip.durationMs
            moved
        }
    }

    override fun onCleared() {
        super.onCleared()
        playJob?.cancel()
        autoSaveJob?.cancel()
    }
}
