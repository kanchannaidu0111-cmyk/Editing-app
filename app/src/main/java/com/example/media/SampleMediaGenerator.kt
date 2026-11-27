package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class SampleAssets(
    val sceneImageUri: String,
    val studioPrismUri: String,
    val kineticVideoUri: String,
    val kineticIsVideo: Boolean,
    val synthAudioUri: String
)

object SampleMediaGenerator {

    suspend fun ensureSampleAssets(context: Context): SampleAssets = withContext(Dispatchers.IO) {
        val sampleDir = File(context.filesDir, "samples").apply { mkdirs() }

        val sceneFile = File(sampleDir, "sample_neon_tokyo.jpg")
        if (!sceneFile.exists()) {
            saveDrawableAsJpeg(context, R.drawable.img_sample_scene_1795752769109, sceneFile)
        }

        val prismFile = File(sampleDir, "sample_studio_prism.jpg")
        if (!prismFile.exists()) {
            saveDrawableAsJpeg(context, R.drawable.img_studio_hero_1795752768805, prismFile)
        }

        val audioFile = File(sampleDir, "sample_synth_beat.wav")
        if (!audioFile.exists()) {
            generateSynthBeatWav(audioFile, durationSeconds = 12)
        }

        val videoFile = File(sampleDir, "sample_kinetic_pulse.mp4")
        val hasVideo = if (isValidVideoFile(videoFile)) {
            true
        } else {
            videoFile.delete()
            generateKineticSampleMp4(videoFile, durationMs = 3500L)
        }

        SampleAssets(
            sceneImageUri = Uri.fromFile(sceneFile).toString(),
            studioPrismUri = Uri.fromFile(prismFile).toString(),
            kineticVideoUri = Uri.fromFile(if (hasVideo) videoFile else prismFile).toString(),
            kineticIsVideo = hasVideo,
            synthAudioUri = Uri.fromFile(audioFile).toString()
        )
    }

    private fun isValidVideoFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4096L) return false
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val dur = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            dur >= 500L
        } catch (_: Exception) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun saveDrawableAsJpeg(context: Context, resId: Int, target: File) {
        val bmp = BitmapFactory.decodeResource(context.resources, resId) ?: return
        FileOutputStream(target).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        bmp.recycle()
    }

    private fun generateSynthBeatWav(target: File, durationSeconds: Int) {
        val sampleRate = 44100
        val totalSamples = sampleRate * durationSeconds
        val pcmBytes = ByteArray(totalSamples * 2)
        val buffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)

        val bpm = 116.0
        val beatSamples = (sampleRate * 60.0 / bpm).toInt()
        val notesHz = doubleArrayOf(220.0, 261.63, 329.63, 392.0, 293.66, 349.23, 440.0, 329.63)

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val beatIndex = i / beatSamples
            val beatPos = (i % beatSamples).toDouble() / beatSamples

            // Warm sub-bass kick envelope on every beat
            val kickEnv = kotlin.math.exp(-beatPos * 9.0)
            val kickFreq = 52.0 + 75.0 * kotlin.math.exp(-beatPos * 22.0)
            val kick = sin(2.0 * PI * kickFreq * (beatPos * beatSamples / sampleRate)) * kickEnv * 0.55

            // Ambient synth arpeggio pad
            val note = notesHz[beatIndex % notesHz.size]
            val padEnv = sin(PI * beatPos).coerceAtLeast(0.0)
            val pad = (sin(2.0 * PI * note * t) * 0.6 + sin(2.0 * PI * (note * 1.5) * t) * 0.25) * padEnv * 0.30

            // Crisp off-beat hi-hat pulse
            val hatPos = ((i + beatSamples / 2) % beatSamples).toDouble() / beatSamples
            val hatEnv = kotlin.math.exp(-hatPos * 28.0)
            val hat = sin(2.0 * PI * 3200.0 * t + cos(2.0 * PI * 1470.0 * t)) * hatEnv * 0.12

            val mixed = (kick + pad + hat).coerceIn(-0.95, 0.95)
            buffer.putShort((mixed * 32767.0).toInt().toShort())
        }

        val byteRate = sampleRate * 2
        val dataSize = pcmBytes.size
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1) // PCM
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(byteRate)
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray())
            putInt(dataSize)
        }

        FileOutputStream(target).use { out ->
            out.write(header.array())
            out.write(pcmBytes)
        }
    }

    private fun generateKineticSampleMp4(target: File, durationMs: Long): Boolean {
        var encoder: MediaCodec? = null
        var inputSurface: android.view.Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var samplesWritten = 0

        return runCatching {
            val width = 720
            val height = 1280
            val fps = 24
            val frameCount = ((durationMs / 1000f) * fps).toInt().coerceAtLeast(24)

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).also { codec ->
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                inputSurface = codec.createInputSurface()
                codec.start()
            }

            muxer = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 10f
            }
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 46f
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }

            fun drainEncoder(endOfStream: Boolean) {
                val codec = encoder ?: return
                val m = muxer ?: return
                if (endOfStream) codec.signalEndOfInputStream()
                var tries = 0
                while (tries < 150) {
                    val outIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            tries++
                        }
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                trackIndex = m.addTrack(codec.outputFormat)
                                m.start()
                                muxerStarted = true
                            }
                        }
                        outIndex >= 0 -> {
                            tries = 0
                            val encodedData = codec.getOutputBuffer(outIndex)
                            if (encodedData != null && bufferInfo.size > 0 &&
                                (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted
                            ) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                m.writeSampleData(trackIndex, encodedData, bufferInfo)
                                samplesWritten++
                            }
                            codec.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            val surface = inputSurface ?: return false
            for (frame in 0 until frameCount) {
                val canvas: Canvas = surface.lockCanvas(null)
                try {
                    val progress = frame.toFloat() / frameCount.toFloat()
                    bgPaint.shader = LinearGradient(
                        0f, 0f, width.toFloat(), height.toFloat(),
                        intArrayOf(
                            Color.rgb(11, 13, 18),
                            Color.rgb(18, 34, 48),
                            Color.rgb(40, 22, 46)
                        ),
                        null,
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

                    val cx = width / 2f + sin(progress * 2f * PI).toFloat() * 90f
                    val cy = height / 2f + cos(progress * 2f * PI).toFloat() * 140f

                    ringPaint.color = Color.argb(210, 0, 229, 195)
                    canvas.drawCircle(cx, cy, 170f + 45f * sin(progress * 4f * PI).toFloat(), ringPaint)

                    ringPaint.color = Color.argb(180, 255, 107, 74)
                    canvas.drawCircle(width - cx + 120f, height - cy, 120f, ringPaint)

                    val barCount = 16
                    val barWidth = 22f
                    val gap = 14f
                    val totalW = barCount * (barWidth + gap)
                    val startX = (width - totalW) / 2f
                    for (b in 0 until barCount) {
                        val h = 60f + 160f * kotlin.math.abs(sin(progress * 6f * PI + b * 0.45)).toFloat()
                        barPaint.color = if (b % 2 == 0) Color.rgb(0, 229, 195) else Color.rgb(255, 107, 74)
                        val bx = startX + b * (barWidth + gap)
                        canvas.drawRoundRect(bx, height * 0.72f - h / 2f, bx + barWidth, height * 0.72f + h / 2f, 10f, 10f, barPaint)
                    }

                    canvas.drawText("STUDIO PULSE", width / 2f, height * 0.24f, textPaint)
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                Thread.sleep(16L)
                drainEncoder(false)
            }

            drainEncoder(true)
            true
        }.getOrDefault(false).let { ok ->
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { inputSurface?.release() }
            if (muxerStarted && samplesWritten > 0) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }

            if (ok && samplesWritten > 0 && isValidVideoFile(target)) {
                true
            } else {
                target.delete()
                false
            }
        }
    }
}
