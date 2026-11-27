package com.example.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class AspectRatioPreset(
    val label: String,
    val widthRatio: Int,
    val heightRatio: Int
) {
    RATIO_9_16("9:16", 9, 16),
    RATIO_16_9("16:9", 16, 9),
    RATIO_1_1("1:1", 1, 1),
    RATIO_4_5("4:5", 4, 5);

    val floatRatio: Float
        get() = widthRatio.toFloat() / heightRatio.toFloat()
}

@Serializable
enum class ClipMediaType {
    VIDEO,
    IMAGE
}

@Serializable
enum class EasingType(val label: String) {
    LINEAR("Linear"),
    EASE_IN("Ease In"),
    EASE_OUT("Ease Out"),
    EASE_IN_OUT("Ease In-Out"),
    SPRING("Spring")
}

@Serializable
enum class ClipAnimation(val label: String) {
    NONE("None"),
    FADE("Fade"),
    SLIDE_UP("Slide Up"),
    SLIDE_LEFT("Slide Left"),
    POP_ZOOM("Pop Zoom"),
    SPIN_IN("Spin In"),
    KEN_BURNS("Ken Burns"),
    PULSE("Pulse")
}

@Serializable
enum class ColorFilterPreset(
    val label: String,
    val contrastDelta: Float,
    val saturationDelta: Float,
    val hueDelta: Float,
    val redGain: Float,
    val greenGain: Float,
    val blueGain: Float
) {
    ORIGINAL("Original", 0f, 0f, 0f, 1f, 1f, 1f),
    CYBER_NEON("Cyber Neon", 0.22f, 35f, -8f, 0.92f, 1.08f, 1.18f),
    WARM_FILM("Warm Film", 0.12f, 12f, 6f, 1.14f, 1.02f, 0.88f),
    NOIR("Noir Mono", 0.35f, -100f, 0f, 1f, 1f, 1f),
    TEAL_ORANGE("Teal & Orange", 0.18f, 22f, -4f, 1.10f, 1.00f, 1.12f),
    VIVID("Vivid Pop", 0.16f, 42f, 0f, 1.05f, 1.05f, 1.05f)
}

@Serializable
enum class TextFontStyle(val label: String) {
    MODERN_BOLD("Modern"),
    EDITORIAL_MONO("Timecode"),
    CLEAN_SANS("Clean")
}

@Serializable
data class Keyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeOffsetMs: Long,
    val posX: Float = 0f,         // Normalized -1f..1f
    val posY: Float = 0f,         // Normalized -1f..1f
    val scale: Float = 1f,        // 0.1f..4.0f
    val rotationDeg: Float = 0f,  // -360f..360f
    val opacity: Float = 1f,      // 0f..1f
    val easing: EasingType = EasingType.EASE_IN_OUT
)

@Serializable
data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val sourceUri: String,
    val mediaType: ClipMediaType,
    val displayName: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val speed: Float = 1f,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val posX: Float = 0f,
    val posY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val animationIn: ClipAnimation = ClipAnimation.NONE,
    val animationOut: ClipAnimation = ClipAnimation.NONE,
    val animationDurationMs: Long = 600L,
    val colorFilter: ColorFilterPreset = ColorFilterPreset.ORIGINAL,
    val brightness: Float = 0f,   // -0.5f..0.5f
    val contrast: Float = 0f,     // -0.5f..0.8f
    val saturation: Float = 0f,   // -100f..100f
    val motionBlur: Float = 0f,   // 0f..1f
    val keyframes: List<Keyframe> = emptyList()
) {
    val effectiveDurationMs: Long
        get() = (((trimEndMs - trimStartMs).coerceAtLeast(300L)) / speed.coerceIn(0.25f, 4f)).toLong()
}

@Serializable
data class OverlayClip(
    val id: String = UUID.randomUUID().toString(),
    val sourceUri: String,
    val mediaType: ClipMediaType,
    val displayName: String,
    val startMs: Long = 0L,
    val durationMs: Long = 3000L,
    val sourceDurationMs: Long = 3000L,
    val trimStartMs: Long = 0L,
    val posX: Float = 0.28f,
    val posY: Float = -0.25f,
    val scale: Float = 0.42f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val animationIn: ClipAnimation = ClipAnimation.POP_ZOOM,
    val animationDurationMs: Long = 450L,
    val keyframes: List<Keyframe> = emptyList()
)

@Serializable
data class TextOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val startMs: Long = 0L,
    val durationMs: Long = 3000L,
    val posX: Float = 0f,
    val posY: Float = 0.3f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val textColorHex: Long = 0xFFFFFFFF,
    val backgroundColorHex: Long = 0xAA0B0D12,
    val hasBackgroundPill: Boolean = true,
    val fontStyle: TextFontStyle = TextFontStyle.MODERN_BOLD,
    val animationIn: ClipAnimation = ClipAnimation.SLIDE_UP,
    val animationDurationMs: Long = 450L,
    val keyframes: List<Keyframe> = emptyList()
)

@Serializable
data class AudioTrackItem(
    val id: String = UUID.randomUUID().toString(),
    val sourceUri: String,
    val displayName: String,
    val startMs: Long = 0L,
    val durationMs: Long = 6000L,
    val sourceDurationMs: Long = 6000L,
    val trimStartMs: Long = 0L,
    val volume: Float = 0.85f,
    val fadeInMs: Long = 300L,
    val fadeOutMs: Long = 400L,
    val waveformPeaks: List<Float> = emptyList()
)

@Serializable
data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Untitled Edit",
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_9_16,
    val fps: Int = 30,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val clips: List<TimelineClip> = emptyList(),
    val overlayClips: List<OverlayClip> = emptyList(),
    val textOverlays: List<TextOverlayItem> = emptyList(),
    val audioTracks: List<AudioTrackItem> = emptyList(),
    val thumbnailPath: String? = null
) {
    val totalDurationMs: Long
        get() {
            val mainDuration = clips.sumOf { it.effectiveDurationMs }
            val overlayEnd = overlayClips.maxOfOrNull { it.startMs + it.durationMs } ?: 0L
            val textEnd = textOverlays.maxOfOrNull { it.startMs + it.durationMs } ?: 0L
            val audioEnd = audioTracks.maxOfOrNull { it.startMs + it.durationMs } ?: 0L
            return maxOf(mainDuration, overlayEnd, textEnd, audioEnd, 1000L)
        }

    val mainTrackDurationMs: Long
        get() = clips.sumOf { it.effectiveDurationMs }
}

@Serializable
enum class ExportResolution(
    val label: String,
    val shortEdgePx: Int,
    val description: String
) {
    RES_720P("720p HD", 720, "Fast social upload"),
    RES_1080P("1080p Full HD", 1080, "Crisp creator standard"),
    RES_1440P("2K QHD", 1440, "High-detail reels"),
    RES_4K("4K UHD", 2160, "Maximum studio clarity");

    fun computeOutputDimensions(aspectRatio: AspectRatioPreset): Pair<Int, Int> {
        val (w, h) = when (aspectRatio) {
            AspectRatioPreset.RATIO_9_16 -> {
                val width = shortEdgePx
                val height = ((shortEdgePx * 16f) / 9f).toInt()
                width to height
            }
            AspectRatioPreset.RATIO_16_9 -> {
                val height = shortEdgePx
                val width = ((shortEdgePx * 16f) / 9f).toInt()
                width to height
            }
            AspectRatioPreset.RATIO_1_1 -> shortEdgePx to shortEdgePx
            AspectRatioPreset.RATIO_4_5 -> {
                val width = shortEdgePx
                val height = ((shortEdgePx * 5f) / 4f).toInt()
                width to height
            }
        }
        // Align to even pixel dimensions required by H.264/H.265 hardware encoders
        return (w and 1.inv()) to (h and 1.inv())
    }
}

@Serializable
enum class ExportCodec(val label: String, val mimeType: String) {
    H264("H.264 (AVC)", "video/avc"),
    H265("H.265 (HEVC)", "video/hevc")
}

@Serializable
enum class ExportBitrateQuality(val label: String, val multiplier: Float) {
    STANDARD("Standard", 1.0f),
    HIGH("High", 1.6f),
    MASTER("Master", 2.4f)
}

@Serializable
data class ExportConfig(
    val resolution: ExportResolution = ExportResolution.RES_1080P,
    val fps: Int = 30,
    val codec: ExportCodec = ExportCodec.H264,
    val quality: ExportBitrateQuality = ExportBitrateQuality.HIGH
) {
    fun targetBitrateBps(): Int {
        val base = when (resolution) {
            ExportResolution.RES_720P -> 6_000_000
            ExportResolution.RES_1080P -> 12_000_000
            ExportResolution.RES_1440P -> 20_000_000
            ExportResolution.RES_4K -> 36_000_000
        }
        val fpsFactor = if (fps >= 60) 1.4f else 1.0f
        return (base * quality.multiplier * fpsFactor).toInt()
    }
}
