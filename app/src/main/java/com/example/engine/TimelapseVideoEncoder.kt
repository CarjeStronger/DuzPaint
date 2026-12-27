package com.example.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.roundToInt

object TimelapseVideoEncoder {

    private const val MIME_AVC = MediaFormat.MIMETYPE_VIDEO_AVC
    private const val TIMEOUT_US = 10_000L

    private class FrameRenderCache {
        val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        val dstRect = RectF()
        val badgeRect = RectF()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 14, 16, 23)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(180, 56, 189, 248)
        }
    }

    fun encodeTimelapseMp4(
        frames: List<File>,
        outputFile: File,
        frameDelayMs: Int,
        durationBadgeText: String?
    ): Boolean {
        if (frames.isEmpty()) return false
        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()

        val firstBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(frames.first().absolutePath, firstBounds)
        val srcW = firstBounds.outWidth.coerceAtLeast(320)
        val srcH = firstBounds.outHeight.coerceAtLeast(320)

        val (videoW, videoH) = computeAlignedDimensions(srcW, srcH, maxDim = 720)
        val frameDurationUs = (frameDelayMs.coerceIn(40, 500) * 1000L)
        val endHoldCount = ((1200L / (frameDurationUs / 1000L)).toInt()).coerceIn(2, 18)

        return runCatching {
            encodeWithYuv420(
                frames = frames,
                outputFile = outputFile,
                videoW = videoW,
                videoH = videoH,
                frameDurationUs = frameDurationUs,
                endHoldCount = endHoldCount,
                durationBadgeText = durationBadgeText
            )
        }.getOrElse {
            if (outputFile.exists()) outputFile.delete()
            runCatching {
                encodeWithInputSurface(
                    frames = frames,
                    outputFile = outputFile,
                    videoW = videoW,
                    videoH = videoH,
                    frameDelayMs = frameDelayMs.coerceIn(40, 500),
                    endHoldCount = endHoldCount,
                    durationBadgeText = durationBadgeText
                )
            }.getOrDefault(false)
        }
    }

    fun computeAlignedDimensions(srcW: Int, srcH: Int, maxDim: Int = 720): Pair<Int, Int> {
        val longest = maxOf(srcW, srcH).coerceAtLeast(1)
        val scale = maxDim.toFloat() / longest.toFloat()
        val rawW = (srcW * scale).roundToInt()
        val rawH = (srcH * scale).roundToInt()
        val alignedW = (((rawW + 8) / 16) * 16).coerceIn(160, maxDim)
        val alignedH = (((rawH + 8) / 16) * 16).coerceIn(160, maxDim)
        return alignedW to alignedH
    }

    private fun encodeWithYuv420(
        frames: List<File>,
        outputFile: File,
        videoW: Int,
        videoH: Int,
        frameDurationUs: Long,
        endHoldCount: Int,
        durationBadgeText: String?
    ): Boolean {
        val format = MediaFormat.createVideoFormat(MIME_AVC, videoW, videoH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 2_200_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 30)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MIME_AVC)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var trackIndex = -1
        val bufferInfo = MediaCodec.BufferInfo()

        val frameBitmap = Bitmap.createBitmap(videoW, videoH, Bitmap.Config.ARGB_8888)
        val argbPixels = IntArray(videoW * videoH)
        var yuvScratch: ByteArray? = null
        val renderCache = FrameRenderCache()

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            val totalSteps = frames.size + endHoldCount - 1
            var inputDone = false
            var outputDone = false
            var step = 0
            var lastDecodedPath: String? = null

            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        if (step > totalSteps) {
                            codec.queueInputBuffer(
                                inIndex,
                                0,
                                0,
                                step * frameDurationUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val file = frames[step.coerceAtMost(frames.lastIndex)]
                            if (file.absolutePath != lastDecodedPath) {
                                renderFrameToBitmap(file, frameBitmap, durationBadgeText, renderCache)
                                frameBitmap.getPixels(argbPixels, 0, videoW, 0, 0, videoW, videoH)
                                lastDecodedPath = file.absolutePath
                            }

                            val ptsUs = step * frameDurationUs
                            val image = runCatching { codec.getInputImage(inIndex) }.getOrNull()
                            if (image != null) {
                                fillYuv420Image(image, argbPixels, videoW, videoH)
                                image.close()
                                val bufferSize = videoW * videoH * 3 / 2
                                codec.queueInputBuffer(inIndex, 0, bufferSize, ptsUs, 0)
                            } else {
                                val buffer = codec.getInputBuffer(inIndex)
                                    ?: throw IllegalStateException("No input buffer available")
                                val needed = videoW * videoH * 3 / 2
                                val yuv = yuvScratch?.takeIf { it.size == needed }
                                    ?: ByteArray(needed).also { yuvScratch = it }
                                fillSemiPlanarNv12(argbPixels, videoW, videoH, yuv)
                                buffer.clear()
                                buffer.put(yuv)
                                codec.queueInputBuffer(inIndex, 0, needed, ptsUs, 0)
                            }
                            step++
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIndex >= 0 -> {
                        val encodedData = codec.getOutputBuffer(outIndex)
                        if (encodedData != null && bufferInfo.size > 0 &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                            muxerStarted
                        ) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            return outputFile.exists() && outputFile.length() > 0L
        } finally {
            frameBitmap.recycle()
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }
    }

    private fun encodeWithInputSurface(
        frames: List<File>,
        outputFile: File,
        videoW: Int,
        videoH: Int,
        frameDelayMs: Int,
        endHoldCount: Int,
        durationBadgeText: String?
    ): Boolean {
        val format = MediaFormat.createVideoFormat(MIME_AVC, videoW, videoH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 2_200_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 30)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val codec = MediaCodec.createEncoderByType(MIME_AVC)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var trackIndex = -1
        val bufferInfo = MediaCodec.BufferInfo()
        val frameBitmap = Bitmap.createBitmap(videoW, videoH, Bitmap.Config.ARGB_8888)
        var surface: android.view.Surface? = null

        fun drain(endOfStream: Boolean) {
            if (endOfStream) codec.signalEndOfInputStream()
            while (true) {
                val outIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                    }
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIndex >= 0 -> {
                        val encoded = codec.getOutputBuffer(outIndex)
                        if (encoded != null && bufferInfo.size > 0 &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                            muxerStarted
                        ) {
                            encoded.position(bufferInfo.offset)
                            encoded.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }
        }

        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface = codec.createInputSurface()
            codec.start()

            val totalSteps = frames.size + endHoldCount - 1
            var lastPath: String? = null
            val renderCache = FrameRenderCache()
            for (step in 0..totalSteps) {
                val file = frames[step.coerceAtMost(frames.lastIndex)]
                if (file.absolutePath != lastPath) {
                    renderFrameToBitmap(file, frameBitmap, durationBadgeText, renderCache)
                    lastPath = file.absolutePath
                }
                val canvas = surface.lockCanvas(null)
                canvas.drawBitmap(frameBitmap, 0f, 0f, null)
                surface.unlockCanvasAndPost(canvas)
                drain(endOfStream = false)
                Thread.sleep(frameDelayMs.toLong())
            }
            drain(endOfStream = true)
            return outputFile.exists() && outputFile.length() > 0L
        } finally {
            frameBitmap.recycle()
            runCatching { surface?.release() }
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }
    }

    private fun renderFrameToBitmap(
        frameFile: File,
        target: Bitmap,
        durationBadgeText: String?,
        cache: FrameRenderCache
    ) {
        if (target.isRecycled) return
        val canvas = Canvas(target)
        canvas.drawColor(Color.rgb(14, 16, 23))

        val decoded = BitmapFactory.decodeFile(frameFile.absolutePath)
        if (decoded != null && !decoded.isRecycled) {
            try {
                val scale = minOf(
                    target.width.toFloat() / decoded.width.coerceAtLeast(1),
                    target.height.toFloat() / decoded.height.coerceAtLeast(1)
                )
                val dw = decoded.width * scale
                val dh = decoded.height * scale
                val left = (target.width - dw) / 2f
                val top = (target.height - dh) / 2f
                cache.dstRect.set(left, top, left + dw, top + dh)
                canvas.drawBitmap(decoded, null, cache.dstRect, cache.bitmapPaint)
            } finally {
                if (!decoded.isRecycled) decoded.recycle()
            }
        }

        if (!durationBadgeText.isNullOrBlank()) {
            val textSize = (target.width * 0.036f).coerceIn(16f, 28f)
            cache.textPaint.textSize = textSize
            val textWidth = cache.textPaint.measureText(durationBadgeText)
            val padX = textSize * 0.75f
            val padY = textSize * 0.48f
            val margin = target.width * 0.03f
            val boxW = textWidth + padX * 2f
            val boxH = textSize + padY * 2f
            cache.badgeRect.set(
                target.width - margin - boxW,
                target.height - margin - boxH,
                target.width - margin,
                target.height - margin
            )
            canvas.drawRoundRect(cache.badgeRect, boxH / 2f, boxH / 2f, cache.bgPaint)
            canvas.drawRoundRect(cache.badgeRect, boxH / 2f, boxH / 2f, cache.borderPaint)
            val fm = cache.textPaint.fontMetrics
            val baseline = cache.badgeRect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(durationBadgeText, cache.badgeRect.left + padX, baseline, cache.textPaint)
        }
    }

    private fun fillYuv420Image(image: Image, argb: IntArray, width: Int, height: Int) {
        val planes = image.planes
        val yPlane = planes[0]
        val uPlane = planes[1]
        val vPlane = planes[2]

        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val yRowStride = yPlane.rowStride
        val yPixStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixStride = vPlane.pixelStride

        for (j in 0 until height) {
            val rowOffset = j * width
            val yRowPos = j * yRowStride
            for (i in 0 until width) {
                val c = argb[rowOffset + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                yBuf.put(yRowPos + i * yPixStride, y.toByte())

                if ((j and 1) == 0 && (i and 1) == 0) {
                    val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val uvY = j shr 1
                    val uvX = i shr 1
                    uBuf.put(uvY * uRowStride + uvX * uPixStride, u.toByte())
                    vBuf.put(uvY * vRowStride + uvX * vPixStride, v.toByte())
                }
            }
        }
    }

    private fun fillSemiPlanarNv12(argb: IntArray, width: Int, height: Int, out: ByteArray) {
        val frameSize = width * height
        var yIndex = 0
        var uvIndex = frameSize
        for (j in 0 until height) {
            val rowOffset = j * width
            for (i in 0 until width) {
                val c = argb[rowOffset + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                out[yIndex++] = y.toByte()
                if ((j and 1) == 0 && (i and 1) == 0) {
                    val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    out[uvIndex++] = u.toByte()
                    out[uvIndex++] = v.toByte()
                }
            }
        }
    }
}
