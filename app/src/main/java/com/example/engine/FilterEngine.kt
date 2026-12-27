package com.example.engine

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.model.FilterType
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

object FilterEngine {

    /**
     * Applies any of the 15 ibisPaint-inspired FX filters onto a copy of [source] and returns it.
     * [intensity] is normalized in [0f, 1f] (0.5f is neutral for bipolar filters like Brightness).
     */
    fun applyFilter(
        source: Bitmap,
        filterType: FilterType,
        intensity: Float,
        accentColor: Int = Color.CYAN
    ): Bitmap {
        if (source.isRecycled) return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val w = source.width.coerceAtLeast(1)
        val h = source.height.coerceAtLeast(1)
        val out = source.copy(Bitmap.Config.ARGB_8888, true)

        when (filterType) {
            FilterType.BRIGHTNESS_CONTRAST -> {
                val contrast = 0.5f + intensity * 1.2f // 0.5..1.7
                val brightness = (intensity - 0.5f) * 140f
                val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
                val cm = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                applyColorMatrix(out, cm)
            }

            FilterType.HUE_SATURATION -> {
                val sat = intensity * 2f // 0..2
                val cm = ColorMatrix().apply { setSaturation(sat) }
                applyColorMatrix(out, cm)
            }

            FilterType.GRAYSCALE -> {
                val cm = ColorMatrix().apply { setSaturation(0f) }
                applyColorMatrix(out, cm)
            }

            FilterType.LINE_COLOR -> {
                val pixels = IntArray(w * h)
                out.getPixels(pixels, 0, w, 0, 0, w, h)
                val tr = Color.red(accentColor)
                val tg = Color.green(accentColor)
                val tb = Color.blue(accentColor)
                for (i in pixels.indices) {
                    val a = Color.alpha(pixels[i])
                    if (a > 0) {
                        pixels[i] = Color.argb(a, tr, tg, tb)
                    }
                }
                out.setPixels(pixels, 0, w, 0, 0, w, h)
            }

            FilterType.INVERT -> {
                val pixels = IntArray(w * h)
                out.getPixels(pixels, 0, w, 0, 0, w, h)
                for (i in pixels.indices) {
                    val c = pixels[i]
                    val a = Color.alpha(c)
                    if (a > 0) {
                        pixels[i] = Color.argb(a, 255 - Color.red(c), 255 - Color.green(c), 255 - Color.blue(c))
                    }
                }
                out.setPixels(pixels, 0, w, 0, 0, w, h)
            }

            FilterType.GAUSSIAN_BLUR -> {
                val radius = (intensity * 22f).roundToInt().coerceIn(1, 24)
                fastBoxBlur(out, radius)
                fastBoxBlur(out, radius)
            }

            FilterType.MOTION_BLUR -> {
                val radius = (intensity * 24f).roundToInt().coerceIn(2, 26)
                val src = IntArray(w * h)
                val dst = IntArray(w * h)
                out.getPixels(src, 0, w, 0, 0, w, h)
                val div = radius * 2 + 1
                for (y in 0 until h) {
                    val row = y * w
                    var aSum = 0
                    var rSum = 0
                    var gSum = 0
                    var bSum = 0
                    for (i in -radius..radius) {
                        val c = src[row + i.coerceIn(0, w - 1)]
                        aSum += Color.alpha(c)
                        rSum += Color.red(c)
                        gSum += Color.green(c)
                        bSum += Color.blue(c)
                    }
                    for (x in 0 until w) {
                        dst[row + x] = Color.argb(aSum / div, rSum / div, gSum / div, bSum / div)
                        val cOut = src[row + (x - radius).coerceIn(0, w - 1)]
                        val cIn = src[row + (x + radius + 1).coerceIn(0, w - 1)]
                        aSum += Color.alpha(cIn) - Color.alpha(cOut)
                        rSum += Color.red(cIn) - Color.red(cOut)
                        gSum += Color.green(cIn) - Color.green(cOut)
                        bSum += Color.blue(cIn) - Color.blue(cOut)
                    }
                }
                out.setPixels(dst, 0, w, 0, 0, w, h)
            }

            FilterType.SHARPEN -> {
                val strength = (intensity * 1.4f).coerceIn(0.2f, 1.5f)
                val src = IntArray(w * h)
                val dst = IntArray(w * h)
                out.getPixels(src, 0, w, 0, 0, w, h)
                System.arraycopy(src, 0, dst, 0, src.size)
                for (y in 1 until h - 1) {
                    for (x in 1 until w - 1) {
                        val idx = y * w + x
                        val c = src[idx]
                        val a = Color.alpha(c)
                        if (a > 0) {
                            val up = src[(y - 1) * w + x]
                            val dn = src[(y + 1) * w + x]
                            val lf = src[y * w + (x - 1)]
                            val rt = src[y * w + (x + 1)]
                            val r = (Color.red(c) * (1f + 4f * strength) - (Color.red(up) + Color.red(dn) + Color.red(lf) + Color.red(rt)) * strength).roundToInt().coerceIn(0, 255)
                            val g = (Color.green(c) * (1f + 4f * strength) - (Color.green(up) + Color.green(dn) + Color.green(lf) + Color.green(rt)) * strength).roundToInt().coerceIn(0, 255)
                            val b = (Color.blue(c) * (1f + 4f * strength) - (Color.blue(up) + Color.blue(dn) + Color.blue(lf) + Color.blue(rt)) * strength).roundToInt().coerceIn(0, 255)
                            dst[idx] = Color.argb(a, r, g, b)
                        }
                    }
                }
                out.setPixels(dst, 0, w, 0, 0, w, h)
            }

            FilterType.PIXELATE -> {
                val block = (intensity * 36f).roundToInt().coerceIn(4, 40)
                val sw = (w / block).coerceAtLeast(1)
                val sh = (h / block).coerceAtLeast(1)
                val small = Bitmap.createScaledBitmap(out, sw, sh, false)
                val pixelated = Bitmap.createScaledBitmap(small, w, h, false)
                small.recycle()
                out.eraseColor(Color.TRANSPARENT)
                Canvas(out).drawBitmap(pixelated, 0f, 0f, null)
                pixelated.recycle()
            }

            FilterType.EXTRACT_LINEART -> {
                val pixels = IntArray(w * h)
                out.getPixels(pixels, 0, w, 0, 0, w, h)
                val lum = IntArray(w * h)
                for (i in pixels.indices) {
                    val c = pixels[i]
                    lum[i] = (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100
                }
                val threshold = (60 + (1f - intensity) * 150).toInt()
                for (y in 1 until h - 1) {
                    for (x in 1 until w - 1) {
                        val idx = y * w + x
                        val gx = abs(lum[idx + 1] - lum[idx - 1])
                        val gy = abs(lum[idx + w] - lum[idx - w])
                        val edge = gx + gy
                        val darkInk = (255 - lum[idx])
                        val alpha = if (edge > 28 || darkInk > threshold) {
                            ((edge * 2.5f + max(0, darkInk - threshold) * 2f)).toInt().coerceIn(0, 255)
                        } else 0
                        pixels[idx] = if (alpha > 15) Color.argb(alpha, 15, 18, 28) else Color.TRANSPARENT
                    }
                }
                out.setPixels(pixels, 0, w, 0, 0, w, h)
            }

            FilterType.OUTER_GLOW -> {
                val alphaMask = out.extractAlpha()
                try {
                    val glowRadius = (intensity * 28f).coerceAtLeast(4f)
                    val glowCanvas = Canvas(out)
                    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = accentColor
                        maskFilter = BlurMaskFilter(glowRadius, BlurMaskFilter.Blur.OUTER)
                    }
                    glowCanvas.drawBitmap(alphaMask, 0f, 0f, glowPaint)
                    glowCanvas.drawBitmap(source, 0f, 0f, null)
                } finally {
                    alphaMask.recycle()
                }
            }

            FilterType.DROP_SHADOW -> {
                val alphaMask = out.extractAlpha()
                try {
                    val offset = (intensity * 24f).coerceAtLeast(4f)
                    val blurRadius = (intensity * 18f).coerceAtLeast(3f)
                    out.eraseColor(Color.TRANSPARENT)
                    val shadowCanvas = Canvas(out)
                    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(170, 10, 12, 20)
                        maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
                    }
                    shadowCanvas.drawBitmap(alphaMask, offset * 0.75f, offset, shadowPaint)
                    shadowCanvas.drawBitmap(source, 0f, 0f, null)
                } finally {
                    alphaMask.recycle()
                }
            }

            FilterType.STROKE_OUTLINE -> {
                val strokePx = (intensity * 14f).roundToInt().coerceIn(2, 16)
                val step = max(1, strokePx / 3)
                val r2 = strokePx * strokePx
                val pixels = IntArray(w * h)
                val result = IntArray(w * h)
                out.getPixels(pixels, 0, w, 0, 0, w, h)
                System.arraycopy(pixels, 0, result, 0, pixels.size)
                for (y in 0 until h) {
                    val yMin = max(0, y - strokePx)
                    val yMax = min(h - 1, y + strokePx)
                    for (x in 0 until w) {
                        val idx = y * w + x
                        if (Color.alpha(pixels[idx]) < 20) {
                            val xMin = max(0, x - strokePx)
                            val xMax = min(w - 1, x + strokePx)
                            var foundOpaque = false
                            loop@ for (ny in yMin..yMax step step) {
                                val dy = ny - y
                                val dy2 = dy * dy
                                val nRow = ny * w
                                for (nx in xMin..xMax step step) {
                                    val dx = nx - x
                                    if (dx * dx + dy2 <= r2 && Color.alpha(pixels[nRow + nx]) > 120) {
                                        foundOpaque = true
                                        break@loop
                                    }
                                }
                            }
                            if (foundOpaque) result[idx] = accentColor
                        }
                    }
                }
                out.setPixels(result, 0, w, 0, 0, w, h)
            }

            FilterType.CHROMATIC_ABERRATION -> {
                val shift = (intensity * 18f).roundToInt().coerceIn(2, 22)
                val src = IntArray(w * h)
                val dst = IntArray(w * h)
                out.getPixels(src, 0, w, 0, 0, w, h)
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        val rx = (x - shift).coerceIn(0, w - 1)
                        val bx = (x + shift).coerceIn(0, w - 1)
                        val cCenter = src[y * w + x]
                        val cR = src[y * w + rx]
                        val cB = src[y * w + bx]
                        val a = max(Color.alpha(cCenter), max(Color.alpha(cR), Color.alpha(cB)))
                        dst[y * w + x] = Color.argb(a, Color.red(cR), Color.green(cCenter), Color.blue(cB))
                    }
                }
                out.setPixels(dst, 0, w, 0, 0, w, h)
            }

            FilterType.MANGA_HALFTONE -> {
                val cell = (6 + (1f - intensity) * 12).roundToInt().coerceIn(5, 18)
                val src = IntArray(w * h)
                out.getPixels(src, 0, w, 0, 0, w, h)
                out.eraseColor(Color.TRANSPARENT)
                val canvas = Canvas(out)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 22, 30) }
                for (y in cell / 2 until h step cell) {
                    for (x in cell / 2 until w step cell) {
                        val c = src[y * w + x]
                        val a = Color.alpha(c)
                        if (a > 20) {
                            val lum = (Color.red(c) * 0.3f + Color.green(c) * 0.59f + Color.blue(c) * 0.11f) / 255f
                            val darkness = 1f - lum
                            val r = (cell * 0.48f * darkness).coerceAtLeast(0.8f)
                            if (darkness > 0.08f) {
                                paint.alpha = a
                                canvas.drawCircle(x.toFloat(), y.toFloat(), r, paint)
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    private fun applyColorMatrix(bitmap: Bitmap, matrix: ColorMatrix) {
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
        bitmap.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bitmap)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(copy, 0f, 0f, paint)
        copy.recycle()
    }

    private fun fastBoxBlur(bitmap: Bitmap, radius: Int) {
        val w = bitmap.width
        val h = bitmap.height
        val pix = IntArray(w * h)
        bitmap.getPixels(pix, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        val div = radius * 2 + 1

        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val c = pix[row + i.coerceIn(0, w - 1)]
                aSum += Color.alpha(c)
                rSum += Color.red(c)
                gSum += Color.green(c)
                bSum += Color.blue(c)
            }
            for (x in 0 until w) {
                tmp[row + x] = Color.argb(aSum / div, rSum / div, gSum / div, bSum / div)
                val outIdx = (x - radius).coerceIn(0, w - 1)
                val inIdx = (x + radius + 1).coerceIn(0, w - 1)
                val cOut = pix[row + outIdx]
                val cIn = pix[row + inIdx]
                aSum += Color.alpha(cIn) - Color.alpha(cOut)
                rSum += Color.red(cIn) - Color.red(cOut)
                gSum += Color.green(cIn) - Color.green(cOut)
                bSum += Color.blue(cIn) - Color.blue(cOut)
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val c = tmp[i.coerceIn(0, h - 1) * w + x]
                aSum += Color.alpha(c)
                rSum += Color.red(c)
                gSum += Color.green(c)
                bSum += Color.blue(c)
            }
            for (y in 0 until h) {
                pix[y * w + x] = Color.argb(aSum / div, rSum / div, gSum / div, bSum / div)
                val outIdx = (y - radius).coerceIn(0, h - 1)
                val inIdx = (y + radius + 1).coerceIn(0, h - 1)
                val cOut = tmp[outIdx * w + x]
                val cIn = tmp[inIdx * w + x]
                aSum += Color.alpha(cIn) - Color.alpha(cOut)
                rSum += Color.red(cIn) - Color.red(cOut)
                gSum += Color.green(cIn) - Color.green(cOut)
                bSum += Color.blue(cIn) - Color.blue(cOut)
            }
        }
        bitmap.setPixels(pix, 0, w, 0, 0, w, h)
    }

    fun tintColor(color: Int): PorterDuffColorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
}
