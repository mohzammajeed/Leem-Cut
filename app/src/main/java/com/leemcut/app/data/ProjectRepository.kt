package com.leemcut.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class ProjectRepository(private val context: Context) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val projectsDir: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    suspend fun listProjects(): List<ProjectData> = withContext(Dispatchers.IO) {
        projectsDir.listFiles { f -> f.extension == "json" }
            ?.mapNotNull { file ->
                runCatching { json.decodeFromString<ProjectData>(file.readText()) }.getOrNull()
            }
            ?.sortedByDescending { it.updatedAtMs }
            ?: emptyList()
    }

    suspend fun loadProject(id: String): ProjectData? = withContext(Dispatchers.IO) {
        val file = File(projectsDir, "$id.json")
        if (!file.exists()) return@withContext null
        runCatching { json.decodeFromString<ProjectData>(file.readText()) }.getOrNull()
    }

    suspend fun saveProject(project: ProjectData): ProjectData = withContext(Dispatchers.IO) {
        val updated = project.copy(updatedAtMs = System.currentTimeMillis())
        val file = File(projectsDir, "${updated.id}.json")
        file.writeText(json.encodeToString(updated))
        updated
    }

    suspend fun createProject(
        name: String = "Untitled Project",
        aspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_9_16
    ): ProjectData = withContext(Dispatchers.IO) {
        val project = ProjectData(
            name = name,
            aspectRatio = aspectRatio,
            thumbnailColorHex = accentColors.random()
        )
        saveProject(project)
    }

    suspend fun createFromTemplate(template: TemplateItem): ProjectData = withContext(Dispatchers.IO) {
        val mainClips = (0 until template.clipCount.coerceAtLeast(1)).map { idx ->
            TimelineClip(
                label = "Clip ${idx + 1}",
                trackType = TrackType.MAIN_VIDEO,
                startMs = idx * 3000L,
                durationMs = 3000L,
                filter = template.filter,
                effect = template.effect,
                speedCurve = template.speedCurve,
                transition = if (idx > 0) TransitionType.DISSOLVE else TransitionType.NONE
            )
        }
        val titleClip = TimelineClip(
            label = "Title",
            trackType = TrackType.TEXT,
            startMs = 0L,
            durationMs = 3500L,
            textContent = template.title,
            textSizeSp = 30f,
            textColorHex = 0xFFFFFFFF
        )
        val tracks = ProjectData.defaultTracks().map { track ->
            when (track.type) {
                TrackType.MAIN_VIDEO -> track.copy(clips = mainClips)
                TrackType.TEXT -> track.copy(clips = listOf(titleClip))
                else -> track
            }
        }
        saveProject(
            ProjectData(
                name = template.title,
                aspectRatio = template.aspectRatio,
                thumbnailColorHex = template.accentColorHex,
                tracks = tracks
            )
        )
    }

    suspend fun renameProject(id: String, newName: String): ProjectData? = withContext(Dispatchers.IO) {
        val existing = loadProject(id) ?: return@withContext null
        saveProject(existing.copy(name = newName.trim().ifEmpty { existing.name }))
    }

    suspend fun duplicateProject(id: String): ProjectData? = withContext(Dispatchers.IO) {
        val existing = loadProject(id) ?: return@withContext null
        val copy = existing.copy(
            id = UUID.randomUUID().toString(),
            name = "${existing.name} (Copy)",
            createdAtMs = System.currentTimeMillis(),
            updatedAtMs = System.currentTimeMillis()
        )
        saveProject(copy)
    }

    suspend fun deleteProject(id: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(projectsDir, "$id.json")
        if (file.exists()) file.delete() else false
    }

    fun getTemplates(): List<TemplateItem> = builtInTemplates

    companion object {
        private val accentColors = listOf(
            0xFF0F766E, 0xFF1D4ED8, 0xFF7C3AED, 0xFFBE123C, 0xFFB45309, 0xFF0E7490
        )

        val builtInTemplates = listOf(
            TemplateItem(
                id = "tpl_beat_sync",
                title = "Beat Sync Velocity",
                category = "Trending",
                durationSec = 15,
                aspectRatio = AspectRatioPreset.RATIO_9_16,
                accentColorHex = 0xFF0F766E,
                clipCount = 5,
                isTrending = true,
                filter = FilterPreset.TEAL_ORANGE,
                effect = VideoEffectType.FLASH_WHITE,
                speedCurve = SpeedCurvePreset.MONTAGE,
                description = "Fast-cut velocity edit synced to heavy beats.",
                downloadableSizeKb = 420
            ),
            TemplateItem(
                id = "tpl_urdu_shayari",
                title = "Poetry Reel (Nastaliq)",
                category = "Poetry",
                durationSec = 18,
                aspectRatio = AspectRatioPreset.RATIO_9_16,
                accentColorHex = 0xFF4C1D95,
                clipCount = 3,
                isTrending = true,
                filter = FilterPreset.MOODY,
                effect = VideoEffectType.FILM_GRAIN,
                speedCurve = SpeedCurvePreset.HERO,
                description = "Cinematic slow motion with soft grain for Urdu/Arabic/Hindi poetry.",
                downloadableSizeKb = 280
            ),
            TemplateItem(
                id = "tpl_vlog_travel",
                title = "Travel Vlog Cinematic",
                category = "Travel",
                durationSec = 24,
                aspectRatio = AspectRatioPreset.RATIO_16_9,
                accentColorHex = 0xFF0369A1,
                clipCount = 6,
                isTrending = true,
                filter = FilterPreset.WARM_SUNSET,
                effect = VideoEffectType.VIGNETTE_DARK,
                speedCurve = SpeedCurvePreset.FLASH_IN,
                description = "Wide 16:9 golden-hour travel montage.",
                downloadableSizeKb = 510
            ),
            TemplateItem(
                id = "tpl_retro_vhs",
                title = "90s Retro VHS",
                category = "Retro",
                durationSec = 12,
                aspectRatio = AspectRatioPreset.RATIO_4_5,
                accentColorHex = 0xFF9F1239,
                clipCount = 4,
                isTrending = false,
                filter = FilterPreset.VINTAGE_90S,
                effect = VideoEffectType.VHS_GLITCH,
                speedCurve = SpeedCurvePreset.JUMP_CUT,
                description = "Nostalgic camcorder glitch with warm faded tones.",
                downloadableSizeKb = 360
            ),
            TemplateItem(
                id = "tpl_cyber_gaming",
                title = "Gaming Highlight",
                category = "Gaming",
                durationSec = 16,
                aspectRatio = AspectRatioPreset.RATIO_16_9,
                accentColorHex = 0xFF4338CA,
                clipCount = 4,
                isTrending = true,
                filter = FilterPreset.CYBERPUNK,
                effect = VideoEffectType.CHROMATIC,
                speedCurve = SpeedCurvePreset.BULLET,
                description = "High-energy neon highlights with bullet-time ramps.",
                downloadableSizeKb = 490
            ),
            TemplateItem(
                id = "tpl_noir_drama",
                title = "Noir Film Edit",
                category = "Film",
                durationSec = 14,
                aspectRatio = AspectRatioPreset.RATIO_3_4,
                accentColorHex = 0xFF334155,
                clipCount = 3,
                isTrending = false,
                filter = FilterPreset.NOIR,
                effect = VideoEffectType.FILM_GRAIN,
                speedCurve = SpeedCurvePreset.HERO,
                description = "High-contrast monochrome storytelling.",
                downloadableSizeKb = 210
            )
        )
    }
}
