package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.example.R
import com.example.engine.KeyframeInterpolator
import com.example.model.ClipMediaType
import com.example.model.ColorFilterPreset
import com.example.model.ExportConfig
import com.example.model.OverlayClip
import com.example.model.TextFontStyle
import com.example.model.TextOverlayItem
import com.example.model.TimelineClip
import com.example.model.VideoProject

@OptIn(UnstableApi::class)
object Media3CompositionBuilder {

    fun buildForPreview(context: Context, project: VideoProject): Composition {
        val (w, h) = when (project.aspectRatio) {
            com.example.model.AspectRatioPreset.RATIO_9_16 -> 720 to 1280
            com.example.model.AspectRatioPreset.RATIO_16_9 -> 1280 to 720
            com.example.model.AspectRatioPreset.RATIO_1_1 -> 720 to 720
            com.example.model.AspectRatioPreset.RATIO_4_5 -> 720 to 900
        }
        return buildComposition(context, project, w, h, project.fps, includeTextOverlays = false)
    }

    fun buildForExport(
        context: Context,
        project: VideoProject,
        exportConfig: ExportConfig
    ): Composition {
        val (w, h) = exportConfig.resolution.computeOutputDimensions(project.aspectRatio)
        return buildComposition(context, project, w, h, exportConfig.fps, includeTextOverlays = true)
    }

    private fun buildComposition(
        context: Context,
        project: VideoProject,
        outputWidth: Int,
        outputHeight: Int,
        fps: Int,
        includeTextOverlays: Boolean
    ): Composition {
        val sequences = mutableListOf<EditedMediaItemSequence>()

        // 1. Main Video Track (V1)
        val hasAudioClip = project.clips.any { it.mediaType == ClipMediaType.VIDEO && !it.isMuted && it.volume > 0.01f }
        val hasImageClip = project.clips.any { it.mediaType == ClipMediaType.IMAGE }
        val mainItems = project.clips.map { clip ->
            buildEditedTimelineClip(clip, fps, forceMuteVideo = hasAudioClip && hasImageClip)
        }
        if (mainItems.isNotEmpty()) {
            sequences.add(EditedMediaItemSequence.Builder(mainItems).build())
        }

        // 2. Audio Track (A1)
        val audioItems = project.audioTracks.map { audio ->
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.parse(audio.sourceUri))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(audio.trimStartMs)
                        .setEndPositionMs((audio.trimStartMs + audio.durationMs).coerceAtMost(audio.sourceDurationMs))
                        .build()
                )
                .build()

            val audioProcessors = buildVolumeProcessors(audio.volume)
            EditedMediaItem.Builder(mediaItem)
                .setRemoveVideo(true)
                .setEffects(Effects(audioProcessors, emptyList()))
                .build()
        }
        if (audioItems.isNotEmpty()) {
            sequences.add(
                EditedMediaItemSequence.Builder(audioItems)
                    .setIsLooping(false)
                    .build()
            )
        }

        // 3. Composition-level Effects (Resolution Presentation + Keyframed Text & PiP Overlays)
        val globalVideoEffects = mutableListOf<Effect>()
        globalVideoEffects.add(
            Presentation.createForWidthAndHeight(
                outputWidth,
                outputHeight,
                Presentation.LAYOUT_SCALE_TO_FIT
            )
        )

        val overlays = mutableListOf<androidx.media3.effect.TextureOverlay>()
        if (includeTextOverlays) {
            project.overlayClips.forEach { ov ->
                createAnimatedPipBitmapOverlay(context, ov, outputWidth)?.let { overlays.add(it) }
            }
            project.textOverlays.forEach { textItem ->
                overlays.add(createAnimatedTextBitmapOverlay(context, textItem, outputWidth, outputHeight))
            }
        }
        if (overlays.isNotEmpty()) {
            globalVideoEffects.add(OverlayEffect(overlays))
        }

        return Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), globalVideoEffects))
            .build()
    }

    private fun buildEditedTimelineClip(
        clip: TimelineClip,
        fps: Int,
        forceMuteVideo: Boolean
    ): EditedMediaItem {
        val videoEffects = mutableListOf<Effect>()

        // Keyframe + Animation Matrix Transformation
        val hasMotion = clip.keyframes.isNotEmpty() ||
            clip.animationIn != com.example.model.ClipAnimation.NONE ||
            clip.animationOut != com.example.model.ClipAnimation.NONE ||
            clip.scale != 1f || clip.rotationDeg != 0f || clip.posX != 0f || clip.posY != 0f

        if (hasMotion) {
            videoEffects.add(MatrixTransformation { presentationTimeUs ->
                val localMs = presentationTimeUs / 1000L
                val transform = KeyframeInterpolator.evaluateClip(clip, localMs)
                Matrix().apply {
                    postScale(transform.scale, transform.scale)
                    postRotate(transform.rotationDeg)
                    postTranslate(transform.posX, -transform.posY)
                }
            })
        }

        // Color Grading & Filter Presets
        val totalContrast = (clip.colorFilter.contrastDelta + clip.contrast).coerceIn(-0.9f, 0.9f)
        if (kotlin.math.abs(totalContrast) > 0.01f) {
            videoEffects.add(Contrast(totalContrast))
        }

        val totalSaturation = (clip.colorFilter.saturationDelta + clip.saturation).coerceIn(-100f, 100f)
        val totalLightness = (clip.brightness * 100f).coerceIn(-100f, 100f)
        val totalHue = clip.colorFilter.hueDelta
        if (kotlin.math.abs(totalSaturation) > 0.5f || kotlin.math.abs(totalLightness) > 0.5f || kotlin.math.abs(totalHue) > 0.5f) {
            videoEffects.add(
                HslAdjustment.Builder()
                    .adjustSaturation(totalSaturation)
                    .adjustLightness(totalLightness)
                    .adjustHue(totalHue)
                    .build()
            )
        }

        if (clip.colorFilter != ColorFilterPreset.ORIGINAL && clip.colorFilter != ColorFilterPreset.NOIR) {
            videoEffects.add(
                RgbAdjustment.Builder()
                    .setRedScale(clip.colorFilter.redGain)
                    .setGreenScale(clip.colorFilter.greenGain)
                    .setBlueScale(clip.colorFilter.blueGain)
                    .build()
            )
        }

        if (clip.motionBlur > 0.01f) {
            videoEffects.add(MotionBlurGlEffect(clip))
        }

        val audioProcessors = mutableListOf<AudioProcessor>()
        if (!clip.isMuted && clip.volume < 0.99f) {
            audioProcessors.addAll(buildVolumeProcessors(clip.volume))
        }

        // Apply speed increase/decrease (0.25x..4.0x) on video clips during export
        if (clip.mediaType == ClipMediaType.VIDEO && kotlin.math.abs(clip.speed - 1f) > 0.02f) {
            val clampedSpeed = clip.speed.coerceIn(0.25f, 4.0f)
            val speedPair = Effects.createExperimentalSpeedChangingEffect(object : SpeedProvider {
                override fun getSpeed(presentationTimeUs: Long): Float = clampedSpeed
                override fun getNextSpeedChangeTimeUs(presentationTimeUs: Long): Long = C.TIME_UNSET
            })
            if (!forceMuteVideo && !clip.isMuted && clip.volume > 0.01f) {
                audioProcessors.add(speedPair.first)
            }
            videoEffects.add(speedPair.second)
        }

        return if (clip.mediaType == ClipMediaType.IMAGE) {
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.parse(clip.sourceUri))
                .setImageDurationMs(clip.effectiveDurationMs)
                .build()
            EditedMediaItem.Builder(mediaItem)
                .setFrameRate(fps)
                .setDurationUs(clip.effectiveDurationMs * 1000L)
                .setEffects(Effects(emptyList(), videoEffects))
                .build()
        } else {
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.parse(clip.sourceUri))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs)
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 300L))
                        .build()
                )
                .build()
            EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(forceMuteVideo || clip.isMuted || clip.volume <= 0.01f)
                .setEffects(Effects(audioProcessors, videoEffects))
                .build()
        }
    }

    private fun buildVolumeProcessors(volume: Float): List<AudioProcessor> {
        val gain = volume.coerceIn(0f, 1.5f)
        if (kotlin.math.abs(gain - 1f) < 0.02f) return emptyList()
        val processor = ChannelMixingAudioProcessor()
        processor.putChannelMixingMatrix(ChannelMixingMatrix(1, 1, floatArrayOf(gain)))
        processor.putChannelMixingMatrix(ChannelMixingMatrix(2, 2, floatArrayOf(gain, 0f, 0f, gain)))
        return listOf(processor)
    }

    private fun createAnimatedPipBitmapOverlay(
        context: Context,
        overlay: OverlayClip,
        outputWidth: Int
    ): BitmapOverlay? {
        val uri = Uri.parse(overlay.sourceUri)
        val rawBitmap = runCatching {
            if (overlay.mediaType == ClipMediaType.IMAGE) {
                val stream = if (uri.scheme == "file" && uri.path != null) {
                    java.io.FileInputStream(java.io.File(uri.path!!))
                } else {
                    context.contentResolver.openInputStream(uri)
                }
                stream?.use { android.graphics.BitmapFactory.decodeStream(it) }
            } else {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    if (uri.scheme == "file" && uri.path != null) {
                        retriever.setDataSource(uri.path)
                    } else {
                        retriever.setDataSource(context, uri)
                    }
                    retriever.getFrameAtTime(overlay.trimStartMs * 1000L)
                } finally {
                    runCatching { retriever.release() }
                }
            }
        }.getOrNull() ?: return null

        val targetSize = (outputWidth * 0.45f).toInt().coerceIn(180, 640)
        val scaled = Bitmap.createScaledBitmap(rawBitmap, targetSize, targetSize, true)
        if (scaled != rawBitmap) rawBitmap.recycle()

        return object : BitmapOverlay() {
            override fun getBitmap(presentationTimeUs: Long): Bitmap = scaled

            override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
                val timelineMs = presentationTimeUs / 1000L
                val visible = timelineMs in overlay.startMs..(overlay.startMs + overlay.durationMs)
                if (!visible) {
                    return StaticOverlaySettings.Builder().setAlphaScale(0f).build()
                }
                val localMs = timelineMs - overlay.startMs
                val transform = KeyframeInterpolator.evaluateOverlay(overlay, localMs)
                return StaticOverlaySettings.Builder()
                    .setAlphaScale(transform.opacity.coerceIn(0f, 1f))
                    .setScale(transform.scale, transform.scale)
                    .setRotationDegrees(-transform.rotationDeg)
                    .setBackgroundFrameAnchor(
                        transform.posX.coerceIn(-0.95f, 0.95f),
                        (-transform.posY).coerceIn(-0.95f, 0.95f)
                    )
                    .setOverlayFrameAnchor(0f, 0f)
                    .build()
            }
        }
    }

    private fun createAnimatedTextBitmapOverlay(
        context: Context,
        item: TextOverlayItem,
        outputWidth: Int,
        outputHeight: Int
    ): BitmapOverlay {
        val bitmap = renderTextBitmap(context, item, outputWidth)
        return object : BitmapOverlay() {
            override fun getBitmap(presentationTimeUs: Long): Bitmap = bitmap

            override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
                val timelineMs = presentationTimeUs / 1000L
                val visible = timelineMs in item.startMs..(item.startMs + item.durationMs)
                if (!visible) {
                    return StaticOverlaySettings.Builder()
                        .setAlphaScale(0f)
                        .build()
                }
                val localMs = timelineMs - item.startMs
                val transform = KeyframeInterpolator.evaluateText(item, localMs)
                return StaticOverlaySettings.Builder()
                    .setAlphaScale(transform.opacity.coerceIn(0f, 1f))
                    .setScale(transform.scale, transform.scale)
                    .setRotationDegrees(-transform.rotationDeg)
                    .setBackgroundFrameAnchor(
                        transform.posX.coerceIn(-0.95f, 0.95f),
                        (-transform.posY).coerceIn(-0.95f, 0.95f)
                    )
                    .setOverlayFrameAnchor(0f, 0f)
                    .build()
            }
        }
    }

    private fun renderTextBitmap(
        context: Context,
        item: TextOverlayItem,
        outputWidth: Int
    ): Bitmap {
        val fontSizePx = (outputWidth * 0.055f).coerceIn(28f, 120f)
        val typeface = when (item.fontStyle) {
            TextFontStyle.MODERN_BOLD ->
                ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD
            TextFontStyle.EDITORIAL_MONO ->
                ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
            TextFontStyle.CLEAN_SANS ->
                ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.textColorHex.toInt()
            textSize = fontSizePx
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val lines = item.text.ifBlank { "Text" }.split('\n')
        val maxLineW = lines.maxOf { textPaint.measureText(it) }
        val metrics = textPaint.fontMetrics
        val lineHeight = metrics.descent - metrics.ascent
        val padX = fontSizePx * 0.65f
        val padY = fontSizePx * 0.42f

        val bmpW = (maxLineW + padX * 2f).toInt().coerceAtLeast(32)
        val bmpH = (lineHeight * lines.size + padY * 2f).toInt().coerceAtLeast(32)

        val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        if (item.hasBackgroundPill) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = item.backgroundColorHex.toInt()
            }
            val radius = fontSizePx * 0.45f
            canvas.drawRoundRect(
                RectF(0f, 0f, bmpW.toFloat(), bmpH.toFloat()),
                radius,
                radius,
                bgPaint
            )
        }

        var y = padY - metrics.ascent
        for (line in lines) {
            canvas.drawText(line, bmpW / 2f, y, textPaint)
            y += lineHeight
        }
        return bmp
    }
}
