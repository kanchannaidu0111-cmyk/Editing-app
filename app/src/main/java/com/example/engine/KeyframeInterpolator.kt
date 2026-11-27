package com.example.engine

import com.example.model.ClipAnimation
import com.example.model.EasingType
import com.example.model.Keyframe
import com.example.model.OverlayClip
import com.example.model.TextOverlayItem
import com.example.model.TimelineClip
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

data class TransformState(
    val posX: Float = 0f,
    val posY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f
)

object KeyframeInterpolator {

    fun evaluateClip(clip: TimelineClip, localTimeMs: Long): TransformState {
        val base = interpolateKeyframes(
            keyframes = clip.keyframes,
            localTimeMs = localTimeMs,
            defaultState = TransformState(
                posX = clip.posX,
                posY = clip.posY,
                scale = clip.scale,
                rotationDeg = clip.rotationDeg,
                opacity = clip.opacity
            )
        )
        return applyAnimations(
            state = base,
            localTimeMs = localTimeMs,
            totalDurationMs = clip.effectiveDurationMs,
            animIn = clip.animationIn,
            animOut = clip.animationOut,
            animDurationMs = clip.animationDurationMs
        )
    }

    fun evaluateOverlay(overlay: OverlayClip, localTimeMs: Long): TransformState {
        val base = interpolateKeyframes(
            keyframes = overlay.keyframes,
            localTimeMs = localTimeMs,
            defaultState = TransformState(
                posX = overlay.posX,
                posY = overlay.posY,
                scale = overlay.scale,
                rotationDeg = overlay.rotationDeg,
                opacity = overlay.opacity
            )
        )
        return applyAnimations(
            state = base,
            localTimeMs = localTimeMs,
            totalDurationMs = overlay.durationMs,
            animIn = overlay.animationIn,
            animOut = ClipAnimation.NONE,
            animDurationMs = overlay.animationDurationMs
        )
    }

    fun evaluateText(item: TextOverlayItem, localTimeMs: Long): TransformState {
        val base = interpolateKeyframes(
            keyframes = item.keyframes,
            localTimeMs = localTimeMs,
            defaultState = TransformState(
                posX = item.posX,
                posY = item.posY,
                scale = item.scale,
                rotationDeg = item.rotationDeg,
                opacity = item.opacity
            )
        )
        return applyAnimations(
            state = base,
            localTimeMs = localTimeMs,
            totalDurationMs = item.durationMs,
            animIn = item.animationIn,
            animOut = ClipAnimation.NONE,
            animDurationMs = item.animationDurationMs
        )
    }

    fun interpolateKeyframes(
        keyframes: List<Keyframe>,
        localTimeMs: Long,
        defaultState: TransformState
    ): TransformState {
        if (keyframes.isEmpty()) return defaultState
        val sorted = keyframes.sortedBy { it.timeOffsetMs }
        if (sorted.size == 1 || localTimeMs <= sorted.first().timeOffsetMs) {
            val k = sorted.first()
            return TransformState(k.posX, k.posY, k.scale, k.rotationDeg, k.opacity)
        }
        if (localTimeMs >= sorted.last().timeOffsetMs) {
            val k = sorted.last()
            return TransformState(k.posX, k.posY, k.scale, k.rotationDeg, k.opacity)
        }

        val index = sorted.indexOfLast { it.timeOffsetMs <= localTimeMs }.coerceIn(0, sorted.lastIndex - 1)
        val prev = sorted[index]
        val next = sorted[index + 1]
        val span = (next.timeOffsetMs - prev.timeOffsetMs).coerceAtLeast(1L).toFloat()
        val rawT = ((localTimeMs - prev.timeOffsetMs) / span).coerceIn(0f, 1f)
        val t = applyEasing(rawT, next.easing)

        return TransformState(
            posX = lerp(prev.posX, next.posX, t),
            posY = lerp(prev.posY, next.posY, t),
            scale = lerp(prev.scale, next.scale, t),
            rotationDeg = lerp(prev.rotationDeg, next.rotationDeg, t),
            opacity = lerp(prev.opacity, next.opacity, t).coerceIn(0f, 1f)
        )
    }

    private fun applyAnimations(
        state: TransformState,
        localTimeMs: Long,
        totalDurationMs: Long,
        animIn: ClipAnimation,
        animOut: ClipAnimation,
        animDurationMs: Long
    ): TransformState {
        var result = state
        val dur = animDurationMs.coerceIn(150L, totalDurationMs.coerceAtLeast(150L))

        // Entrance animation
        if (animIn != ClipAnimation.NONE && localTimeMs < dur) {
            val p = (localTimeMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            val eased = applyEasing(p, EasingType.EASE_OUT)
            result = when (animIn) {
                ClipAnimation.FADE -> result.copy(opacity = result.opacity * eased)
                ClipAnimation.SLIDE_UP -> result.copy(
                    posY = result.posY + (1f - eased) * 0.45f,
                    opacity = result.opacity * eased
                )
                ClipAnimation.SLIDE_LEFT -> result.copy(
                    posX = result.posX + (1f - eased) * 0.65f,
                    opacity = result.opacity * eased
                )
                ClipAnimation.POP_ZOOM -> {
                    val spring = applyEasing(p, EasingType.SPRING)
                    result.copy(
                        scale = result.scale * (0.35f + 0.65f * spring),
                        opacity = result.opacity * (p * 1.4f).coerceAtMost(1f)
                    )
                }
                ClipAnimation.SPIN_IN -> result.copy(
                    rotationDeg = result.rotationDeg + (1f - eased) * -180f,
                    scale = result.scale * (0.4f + 0.6f * eased),
                    opacity = result.opacity * eased
                )
                ClipAnimation.KEN_BURNS -> result
                ClipAnimation.PULSE -> result
                ClipAnimation.NONE -> result
            }
        }

        // Continuous / loop style animations
        if (animIn == ClipAnimation.KEN_BURNS && totalDurationMs > 0L) {
            val progress = (localTimeMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
            result = result.copy(
                scale = result.scale * (1.0f + 0.14f * progress),
                posX = result.posX + (progress - 0.5f) * 0.06f
            )
        } else if (animIn == ClipAnimation.PULSE) {
            val wave = sin(2.0 * PI * (localTimeMs % 1200L) / 1200.0).toFloat()
            result = result.copy(scale = result.scale * (1f + 0.06f * wave))
        }

        // Exit animation
        val outStart = (totalDurationMs - dur).coerceAtLeast(0L)
        if (animOut != ClipAnimation.NONE && localTimeMs > outStart && totalDurationMs > 0L) {
            val p = ((localTimeMs - outStart).toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            val eased = applyEasing(p, EasingType.EASE_IN)
            result = when (animOut) {
                ClipAnimation.FADE -> result.copy(opacity = result.opacity * (1f - eased))
                ClipAnimation.SLIDE_UP -> result.copy(
                    posY = result.posY - eased * 0.45f,
                    opacity = result.opacity * (1f - eased)
                )
                ClipAnimation.SLIDE_LEFT -> result.copy(
                    posX = result.posX - eased * 0.65f,
                    opacity = result.opacity * (1f - eased)
                )
                ClipAnimation.POP_ZOOM -> result.copy(
                    scale = result.scale * (1f - 0.65f * eased),
                    opacity = result.opacity * (1f - eased)
                )
                ClipAnimation.SPIN_IN -> result.copy(
                    rotationDeg = result.rotationDeg + eased * 180f,
                    opacity = result.opacity * (1f - eased)
                )
                else -> result
            }
        }

        return result
    }

    fun applyEasing(t: Float, easing: EasingType): Float {
        val x = t.coerceIn(0f, 1f)
        return when (easing) {
            EasingType.LINEAR -> x
            EasingType.EASE_IN -> x * x * x
            EasingType.EASE_OUT -> 1f - (1f - x).pow(3f)
            EasingType.EASE_IN_OUT ->
                if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3f) / 2f
            EasingType.SPRING -> {
                if (x == 0f || x == 1f) x
                else (2.0.pow(-8.0 * x) * sin((x * 10.0 - 0.75) * (2.0 * PI) / 3.0) + 1.0).toFloat()
            }
        }
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
