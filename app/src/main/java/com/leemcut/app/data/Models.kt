package com.leemcut.app.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class TrackType {
    MAIN_VIDEO,
    OVERLAY,
    TEXT,
    STICKER,
    AUDIO,
    EFFECT,
    ADJUSTMENT
}

@Serializable
enum class AspectRatioPreset(
    val label: String,
    val ratioWidth: Int,
    val ratioHeight: Int
) {
    RATIO_9_16("9:16", 9, 16),
    RATIO_16_9("16:9", 16, 9),
    RATIO_1_1("1:1", 1, 1),
    RATIO_4_5("4:5", 4, 5),
    RATIO_3_4("3:4", 3, 4),
    ORIGINAL("Original", 9, 16),
    CUSTOM("Custom", 1080, 1920)
}

@Serializable
enum class BackgroundStyle {
    BLACK,
    BLUR_LOW,
    BLUR_HIGH,
    WHITE,
    COLOR
}

@Serializable
enum class EasingType(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease In"),
    EASE_OUT("Ease Out"),
    EASE_IN_OUT("Ease In-Out"),
    BOUNCE("Bounce")
}

@Serializable
enum class SpeedCurvePreset(val label: String, val points: List<Float>) {
    NORMAL("Normal", listOf(1f, 1f, 1f, 1f, 1f)),
    MONTAGE("Montage", listOf(1f, 3f, 0.5f, 2.5f, 1f)),
    HERO("Hero", listOf(1f, 2.5f, 0.3f, 0.3f, 2.5f)),
    BULLET("Bullet", listOf(3f, 2f, 0.25f, 2f, 3f)),
    JUMP_CUT("Jump Cut", listOf(2f, 0.5f, 2.5f, 0.5f, 2f)),
    FLASH_IN("Flash In", listOf(0.4f, 0.8f, 1.8f, 3f, 1f)),
    FLASH_OUT("Flash Out", listOf(1f, 3f, 1.8f, 0.8f, 0.4f))
}

@Serializable
enum class FilterPreset(val label: String, val category: String) {
    NONE("None", "Basic"),
    CINEMATIC("Cinematic", "Film"),
    TEAL_ORANGE("Teal & Orange", "Film"),
    MOODY("Moody", "Dark"),
    WARM_SUNSET("Warm Sunset", "Life"),
    COOL_WINTER("Cool Winter", "Life"),
    VINTAGE_90S("Vintage 90s", "Retro"),
    KODAK("Kodak Gold", "Retro"),
    NOIR("B&W Noir", "Mono"),
    HIGH_CONTRAST_BW("Crisp B&W", "Mono"),
    CYBERPUNK("Cyberpunk", "Vibrant"),
    DREAMY("Dreamy", "Soft"),
    FOOD_POP("Food Pop", "Life"),
    FOREST("Forest", "Nature")
}

@Serializable
enum class VideoEffectType(val label: String, val category: String) {
    NONE("None", "Basic"),
    VHS_GLITCH("VHS Glitch", "Glitch"),
    CHROMATIC("Chromatic", "Glitch"),
    BLUR_DREAM("Gaussian Blur", "Lens"),
    SHARPEN_PRO("Edge Sharpen", "Lens"),
    FILM_GRAIN("Film Grain", "Retro"),
    FLASH_WHITE("White Flash", "Party"),
    VIGNETTE_DARK("Dark Vignette", "Frame"),
    SEPIA_OLD("Old Sepia", "Retro"),
    NIGHT_VISION("Night Vision", "Style"),
    PIXELATE("Mosaic", "Style")
}

@Serializable
enum class TransitionType(val label: String) {
    NONE("None"),
    FADE_BLACK("Fade Black"),
    FADE_WHITE("Fade White"),
    DISSOLVE("Dissolve"),
    ZOOM_IN("Zoom In"),
    SLIDE_LEFT("Slide Left"),
    SLIDE_RIGHT("Slide Right"),
    SPIN("Spin"),
    GLITCH("Glitch")
}

@Serializable
data class Keyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeOffsetMs: Long,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val easing: EasingType = EasingType.EASE_IN_OUT
)

@Serializable
data class ColorAdjustment(
    val brightness: Float = 0f,      // -1f..1f
    val contrast: Float = 0f,        // -1f..1f
    val saturation: Float = 0f,      // -1f..1f
    val exposure: Float = 0f,        // -1f..1f
    val highlights: Float = 0f,      // -1f..1f
    val shadows: Float = 0f,         // -1f..1f
    val temperature: Float = 0f,     // -1f..1f
    val vignette: Float = 0f,        // 0f..1f
    val sharpen: Float = 0f,         // 0f..1f
    val hue: Float = 0f,             // -180f..180f
    val fade: Float = 0f             // 0f..1f
) {
    val isDefault: Boolean
        get() = brightness == 0f && contrast == 0f && saturation == 0f &&
            exposure == 0f && highlights == 0f && shadows == 0f &&
            temperature == 0f && vignette == 0f && sharpen == 0f &&
            hue == 0f && fade == 0f
}

@Serializable
data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val uriString: String? = null,
    val trackType: TrackType,
    val startMs: Long,
    val durationMs: Long,
    val sourceTrimStartMs: Long = 0L,
    val sourceTrimEndMs: Long = 0L,
    val speed: Float = 1f,
    val speedCurve: SpeedCurvePreset = SpeedCurvePreset.NORMAL,
    val isReversed: Boolean = false,
    val isFrozenFrame: Boolean = false,
    val isMuted: Boolean = false,
    val volume: Float = 1f,
    val rotationDeg: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val scale: Float = 1f,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val opacity: Float = 1f,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 0f,
    val cropBottom: Float = 0f,
    val filter: FilterPreset = FilterPreset.NONE,
    val filterIntensity: Float = 0.8f,
    val adjustment: ColorAdjustment = ColorAdjustment(),
    val effect: VideoEffectType = VideoEffectType.NONE,
    val effectIntensity: Float = 0.6f,
    val transition: TransitionType = TransitionType.NONE,
    val keyframes: List<Keyframe> = emptyList(),
    // Text / Sticker fields
    val textContent: String = "",
    val textColorHex: Long = 0xFFFFFFFF,
    val textBgColorHex: Long = 0x00000000,
    val textSizeSp: Float = 26f,
    val textFontKey: String = "default",
    val stickerGlyph: String = ""
)

@Serializable
data class Track(
    val id: String = UUID.randomUUID().toString(),
    val type: TrackType,
    val name: String,
    val isMuted: Boolean = false,
    val isLocked: Boolean = false,
    val isHidden: Boolean = false,
    val clips: List<TimelineClip> = emptyList()
)

@Serializable
data class ProjectData(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_9_16,
    val customWidth: Int = 1080,
    val customHeight: Int = 1920,
    val backgroundStyle: BackgroundStyle = BackgroundStyle.BLACK,
    val backgroundColorHex: Long = 0xFF000000,
    val snapEnabled: Boolean = true,
    val magneticTimeline: Boolean = true,
    val isDraft: Boolean = true,
    val thumbnailColorHex: Long = 0xFF1E293B,
    val tracks: List<Track> = defaultTracks()
) {
    val totalDurationMs: Long
        get() = tracks.flatMap { it.clips }
            .maxOfOrNull { it.startMs + it.durationMs } ?: 0L

    companion object {
        fun defaultTracks(): List<Track> = listOf(
            Track(type = TrackType.MAIN_VIDEO, name = "Main"),
            Track(type = TrackType.OVERLAY, name = "Overlay"),
            Track(type = TrackType.TEXT, name = "Text"),
            Track(type = TrackType.STICKER, name = "Stickers"),
            Track(type = TrackType.EFFECT, name = "Effects"),
            Track(type = TrackType.ADJUSTMENT, name = "Adjust"),
            Track(type = TrackType.AUDIO, name = "Audio")
        )
    }
}

@Serializable
data class TemplateItem(
    val id: String,
    val title: String,
    val category: String,
    val durationSec: Int,
    val aspectRatio: AspectRatioPreset,
    val accentColorHex: Long,
    val clipCount: Int,
    val isTrending: Boolean,
    val filter: FilterPreset,
    val effect: VideoEffectType,
    val speedCurve: SpeedCurvePreset,
    val description: String,
    val downloadableSizeKb: Int
)

@Serializable
data class RemoteAssetItem(
    val id: String,
    val name: String,
    val category: String,
    val sizeKb: Int,
    val downloadUrl: String,
    val previewGlyph: String = ""
)
