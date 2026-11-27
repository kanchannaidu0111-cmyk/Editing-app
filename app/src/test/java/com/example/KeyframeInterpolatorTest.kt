package com.example

import com.example.engine.KeyframeInterpolator
import com.example.engine.TransformState
import com.example.model.AspectRatioPreset
import com.example.model.ClipMediaType
import com.example.model.EasingType
import com.example.model.ExportResolution
import com.example.model.Keyframe
import com.example.model.TimelineClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyframeInterpolatorTest {

    @Test
    fun linearInterpolationMidpointIsExact() {
        val keyframes = listOf(
            Keyframe(timeOffsetMs = 0L, posX = -0.5f, scale = 1.0f, rotationDeg = 0f, opacity = 0.5f, easing = EasingType.LINEAR),
            Keyframe(timeOffsetMs = 1000L, posX = 0.5f, scale = 2.0f, rotationDeg = 90f, opacity = 1.0f, easing = EasingType.LINEAR)
        )
        val mid = KeyframeInterpolator.interpolateKeyframes(keyframes, 500L, TransformState())
        assertEquals(0.0f, mid.posX, 0.001f)
        assertEquals(1.5f, mid.scale, 0.001f)
        assertEquals(45.0f, mid.rotationDeg, 0.01f)
        assertEquals(0.75f, mid.opacity, 0.001f)
    }

    @Test
    fun clipEffectiveDurationAccountsForTrimAndSpeed() {
        val clip = TimelineClip(
            sourceUri = "file:///sample.mp4",
            mediaType = ClipMediaType.VIDEO,
            displayName = "Test",
            sourceDurationMs = 10_000L,
            trimStartMs = 2_000L,
            trimEndMs = 8_000L,
            speed = 2.0f
        )
        assertEquals(3_000L, clip.effectiveDurationMs)
    }

    @Test
    fun highResolutionExportDimensionsAreEvenAndAccurate() {
        val (w4k, h4k) = ExportResolution.RES_4K.computeOutputDimensions(AspectRatioPreset.RATIO_9_16)
        assertEquals(2160, w4k)
        assertEquals(3840, h4k)
        assertTrue(w4k % 2 == 0 && h4k % 2 == 0)

        val (w1080, h1080) = ExportResolution.RES_1080P.computeOutputDimensions(AspectRatioPreset.RATIO_16_9)
        assertEquals(1920, w1080)
        assertEquals(1080, h1080)
        assertTrue(w1080 % 2 == 0 && h1080 % 2 == 0)
    }
}
