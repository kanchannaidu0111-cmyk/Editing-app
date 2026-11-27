package com.example.media

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.example.engine.KeyframeInterpolator
import com.example.model.TimelineClip
import kotlin.math.abs

@OptIn(UnstableApi::class)
class MotionBlurGlEffect(
    private val clip: TimelineClip
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return MotionBlurShaderProgram(clip, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return clip.motionBlur <= 0.01f
    }
}

@OptIn(UnstableApi::class)
private class MotionBlurShaderProgram(
    private val clip: TimelineClip,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private var glProgram: GlProgram? = null
    private var width = 1
    private var height = 1

    init {
        try {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER).apply {
                setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
                )
            }
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        width = inputWidth
        height = inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        val localMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
        val curr = KeyframeInterpolator.evaluateClip(clip, localMs)
        val prev = KeyframeInterpolator.evaluateClip(clip, (localMs - 33L).coerceAtLeast(0L))

        val dx = (curr.posX - prev.posX)
        val dy = (curr.posY - prev.posY)
        val dScale = (curr.scale - prev.scale)
        val dRot = (curr.rotationDeg - prev.rotationDeg)

        val motionEnergy = (abs(dx) * 8f + abs(dy) * 8f + abs(dScale) * 5f + abs(dRot) * 0.15f)
            .coerceIn(0.18f, 1.4f)
        val strength = (clip.motionBlur.coerceIn(0f, 1f) * 0.032f * motionEnergy)

        // Direction vector combines translational velocity with subtle horizontal cinematic streak
        val dirX = if (abs(dx) > 0.001f) dx * 12f else 0.7f
        val dirY = if (abs(dy) > 0.001f) -dy * 12f else 0.25f

        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatsUniform("uBlurDir", floatArrayOf(dirX * strength, dirY * strength))
            program.setFloatUniform("uRadialStrength", strength * (0.45f + abs(dScale) * 2.5f))
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram?.delete() }
        glProgram = null
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uBlurDir;
            uniform float uRadialStrength;
            varying vec2 vTexSamplingCoord;
            void main() {
                vec2 center = vTexSamplingCoord - vec2(0.5);
                vec2 velocity = uBlurDir + center * uRadialStrength;
                vec4 acc = vec4(0.0);
                for (int i = -4; i <= 4; i++) {
                    float t = float(i) / 4.0;
                    vec2 uv = clamp(vTexSamplingCoord + velocity * t, 0.001, 0.999);
                    acc += texture2D(uTexSampler, uv);
                }
                gl_FragColor = acc / 9.0;
            }
        """
    }
}
