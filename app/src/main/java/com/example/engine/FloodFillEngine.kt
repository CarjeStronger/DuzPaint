package com.example.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.abs

object FloodFillEngine {

    private class FillMaskResult(
        val visited: BooleanArray,
        val minX: Int,
        val maxX: Int,
        val minY: Int,
        val maxY: Int,
        val hasAny: Boolean
    )

    /**
     * Fast scanline flood fill supporting reference sampling (e.g. composite or reference layer)
     * and gap expansion to eliminate anti-aliased white halos around lineart.
     */
    fun floodFill(
        targetBitmap: Bitmap,
        sampleBitmap: Bitmap,
        startX: Int,
        startY: Int,
        fillColor: Int,
        tolerance: Int = 36,
        expandPx: Int = 1
    ): Boolean {
        if (targetBitmap.isRecycled || sampleBitmap.isRecycled) return false
        val w = targetBitmap.width
        val h = targetBitmap.height
        if (w <= 0 || h <= 0) return false
        if (sampleBitmap.width != w || sampleBitmap.height != h) return false
        if (startX !in 0 until w || startY !in 0 until h) return false

        val samplePixels = IntArray(w * h)
        sampleBitmap.getPixels(samplePixels, 0, w, 0, 0, w, h)

        val targetPixels = if (targetBitmap === sampleBitmap) {
            samplePixels
        } else {
            IntArray(w * h).also { targetBitmap.getPixels(it, 0, w, 0, 0, w, h) }
        }

        val seedColor = samplePixels[startY * w + startX]
        if (targetBitmap === sampleBitmap && colorsMatch(seedColor, fillColor, 4)) return false

        val fillResult = scanlineFillMask(samplePixels, w, h, startX, startY, tolerance)
        if (!fillResult.hasAny) return false
        val visited = fillResult.visited

        // Apply optional expansion (1-3px) only within expanded bounding box for speed
        val exp = expandPx.coerceIn(0, 3)
        val xStart = (fillResult.minX - exp).coerceAtLeast(0)
        val xEnd = (fillResult.maxX + exp).coerceAtMost(w - 1)
        val yStart = (fillResult.minY - exp).coerceAtLeast(0)
        val yEnd = (fillResult.maxY + exp).coerceAtMost(h - 1)

        val finalMask = if (exp > 0) {
            var current = visited
            repeat(exp) {
                val next = current.clone()
                for (y in yStart..yEnd) {
                    val row = y * w
                    for (x in xStart..xEnd) {
                        val i = row + x
                        if (!current[i]) {
                            val hasNeighbor = (x > 0 && current[i - 1]) ||
                                (x < w - 1 && current[i + 1]) ||
                                (y > 0 && current[i - w]) ||
                                (y < h - 1 && current[i + w])
                            if (hasNeighbor) next[i] = true
                        }
                    }
                }
                current = next
            }
            current
        } else visited

        for (y in yStart..yEnd) {
            val row = y * w
            for (x in xStart..xEnd) {
                val i = row + x
                if (finalMask[i]) {
                    targetPixels[i] = fillColor
                }
            }
        }
        targetBitmap.setPixels(targetPixels, 0, w, 0, 0, w, h)
        return true
    }

    /**
     * Optimized Magic Wand selection: uses scanline flood fill + boundary-edge contour tracing
     * with collinear merging so the resulting Path is lightweight and renders smoothly at 60fps.
     */
    fun magicWandSelectionPath(
        sampleBitmap: Bitmap,
        startX: Int,
        startY: Int,
        tolerance: Int = 32
    ): Path? {
        if (sampleBitmap.isRecycled) return null
        val w = sampleBitmap.width
        val h = sampleBitmap.height
        if (w <= 0 || h <= 0) return null
        if (startX !in 0 until w || startY !in 0 until h) return null

        val pixels = IntArray(w * h)
        sampleBitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val fillResult = scanlineFillMask(pixels, w, h, startX, startY, tolerance)
        if (!fillResult.hasAny) return null

        return traceBoundaryContourPath(
            visited = fillResult.visited,
            w = w,
            h = h,
            minX = fillResult.minX,
            maxX = fillResult.maxX,
            minY = fillResult.minY,
            maxY = fillResult.maxY
        )
    }

    private fun scanlineFillMask(
        pixels: IntArray,
        w: Int,
        h: Int,
        startX: Int,
        startY: Int,
        tolerance: Int
    ): FillMaskResult {
        val visited = BooleanArray(w * h)
        val seed = pixels[startY * w + startX]
        val seedA = (seed ushr 24) and 0xFF
        val seedR = (seed ushr 16) and 0xFF
        val seedG = (seed ushr 8) and 0xFF
        val seedB = seed and 0xFF
        val tol = tolerance.coerceAtLeast(0)

        fun matches(c: Int): Boolean {
            val da = ((c ushr 24) and 0xFF) - seedA
            if (da > tol || da < -tol) return false
            val dr = ((c ushr 16) and 0xFF) - seedR
            if (dr > tol || dr < -tol) return false
            val dg = ((c ushr 8) and 0xFF) - seedG
            if (dg > tol || dg < -tol) return false
            val db = (c and 0xFF) - seedB
            return db in -tol..tol
        }

        var cap = maxOf(2048, (w + h) * 4)
        var stackX = IntArray(cap)
        var stackY = IntArray(cap)
        var sp = 0

        fun push(px: Int, py: Int) {
            if (sp == cap) {
                cap *= 2
                stackX = stackX.copyOf(cap)
                stackY = stackY.copyOf(cap)
            }
            stackX[sp] = px
            stackY[sp] = py
            sp++
        }

        var minX = startX
        var maxX = startX
        var minY = startY
        var maxY = startY
        var hasAny = false

        push(startX, startY)
        while (sp > 0) {
            sp--
            val sx = stackX[sp]
            val sy = stackY[sp]
            val row = sy * w
            if (visited[row + sx] || !matches(pixels[row + sx])) continue

            var xL = sx
            while (xL > 0 && !visited[row + xL - 1] && matches(pixels[row + xL - 1])) {
                xL--
            }
            var xR = sx
            while (xR < w - 1 && !visited[row + xR + 1] && matches(pixels[row + xR + 1])) {
                xR++
            }
            for (x in xL..xR) {
                visited[row + x] = true
            }
            hasAny = true
            if (xL < minX) minX = xL
            if (xR > maxX) maxX = xR
            if (sy < minY) minY = sy
            if (sy > maxY) maxY = sy

            if (sy > 0) {
                val upRow = row - w
                var inSpan = false
                for (x in xL..xR) {
                    val m = !visited[upRow + x] && matches(pixels[upRow + x])
                    if (m && !inSpan) {
                        push(x, sy - 1)
                        inSpan = true
                    } else if (!m) {
                        inSpan = false
                    }
                }
            }
            if (sy < h - 1) {
                val dnRow = row + w
                var inSpan = false
                for (x in xL..xR) {
                    val m = !visited[dnRow + x] && matches(pixels[dnRow + x])
                    if (m && !inSpan) {
                        push(x, sy + 1)
                        inSpan = true
                    } else if (!m) {
                        inSpan = false
                    }
                }
            }
        }

        return FillMaskResult(visited, minX, maxX, minY, maxY, hasAny)
    }

    private fun traceBoundaryContourPath(
        visited: BooleanArray,
        w: Int,
        h: Int,
        minX: Int,
        maxX: Int,
        minY: Int,
        maxY: Int
    ): Path {
        // 4 directed edge bits per pixel: 1=TOP(R), 2=RIGHT(D), 4=BOTTOM(L), 8=LEFT(U)
        val edgeFlags = ByteArray(w * h)
        for (y in minY..maxY) {
            val row = y * w
            for (x in minX..maxX) {
                val idx = row + x
                if (!visited[idx]) continue
                var bits = 0
                if (y == 0 || !visited[idx - w]) bits = bits or 1
                if (x == w - 1 || !visited[idx + 1]) bits = bits or 2
                if (y == h - 1 || !visited[idx + w]) bits = bits or 4
                if (x == 0 || !visited[idx - 1]) bits = bits or 8
                if (bits != 0) edgeFlags[idx] = bits.toByte()
            }
        }

        // Direction vectors: 0=RIGHT, 1=DOWN, 2=LEFT, 3=UP
        val dx = intArrayOf(1, 0, -1, 0)
        val dy = intArrayOf(0, 1, 0, -1)

        fun hasEdge(gx: Int, gy: Int, dir: Int): Boolean {
            return when (dir) {
                0 -> gx in 0 until w && gy in 0 until h && (edgeFlags[gy * w + gx].toInt() and 1) != 0
                1 -> (gx - 1) in 0 until w && gy in 0 until h && (edgeFlags[gy * w + (gx - 1)].toInt() and 2) != 0
                2 -> (gx - 1) in 0 until w && (gy - 1) in 0 until h && (edgeFlags[(gy - 1) * w + (gx - 1)].toInt() and 4) != 0
                else -> gx in 0 until w && (gy - 1) in 0 until h && (edgeFlags[(gy - 1) * w + gx].toInt() and 8) != 0
            }
        }

        fun consumeEdge(gx: Int, gy: Int, dir: Int) {
            val idx: Int
            val mask: Int
            when (dir) {
                0 -> { idx = gy * w + gx; mask = 1 }
                1 -> { idx = gy * w + (gx - 1); mask = 2 }
                2 -> { idx = (gy - 1) * w + (gx - 1); mask = 4 }
                else -> { idx = (gy - 1) * w + gx; mask = 8 }
            }
            edgeFlags[idx] = (edgeFlags[idx].toInt() and mask.inv()).toByte()
        }

        val path = Path().apply { fillType = Path.FillType.EVEN_ODD }
        val maxLoopSteps = (maxX - minX + 2) * (maxY - minY + 2) * 4 + 16

        for (y in minY..maxY) {
            val row = y * w
            for (x in minX..maxX) {
                val cellIdx = row + x
                while (edgeFlags[cellIdx].toInt() != 0) {
                    val f = edgeFlags[cellIdx].toInt()
                    val startDir: Int
                    val startGx: Int
                    val startGy: Int
                    when {
                        (f and 1) != 0 -> { startDir = 0; startGx = x; startGy = y }
                        (f and 2) != 0 -> { startDir = 1; startGx = x + 1; startGy = y }
                        (f and 4) != 0 -> { startDir = 2; startGx = x + 1; startGy = y + 1 }
                        else -> { startDir = 3; startGx = x; startGy = y + 1 }
                    }

                    consumeEdge(startGx, startGy, startDir)
                    path.moveTo(startGx.toFloat(), startGy.toFloat())
                    var gx = startGx + dx[startDir]
                    var gy = startGy + dy[startDir]
                    var curDir = startDir
                    var steps = 0

                    while ((gx != startGx || gy != startGy) && steps < maxLoopSteps) {
                        steps++
                        val rightDir = (curDir + 1) and 3
                        val leftDir = (curDir + 3) and 3
                        val nextDir = when {
                            hasEdge(gx, gy, rightDir) -> rightDir
                            hasEdge(gx, gy, curDir) -> curDir
                            hasEdge(gx, gy, leftDir) -> leftDir
                            else -> -1
                        }
                        if (nextDir == -1) break

                        if (nextDir != curDir) {
                            path.lineTo(gx.toFloat(), gy.toFloat())
                        }
                        consumeEdge(gx, gy, nextDir)
                        gx += dx[nextDir]
                        gy += dy[nextDir]
                        curDir = nextDir
                    }
                    path.close()
                }
            }
        }
        return path
    }

    private fun colorsMatch(c1: Int, c2: Int, tolerance: Int): Boolean {
        val da = abs(((c1 ushr 24) and 0xFF) - ((c2 ushr 24) and 0xFF))
        if (da > tolerance) return false
        val dr = abs(((c1 ushr 16) and 0xFF) - ((c2 ushr 16) and 0xFF))
        if (dr > tolerance) return false
        val dg = abs(((c1 ushr 8) and 0xFF) - ((c2 ushr 8) and 0xFF))
        if (dg > tolerance) return false
        val db = abs((c1 and 0xFF) - (c2 and 0xFF))
        return db <= tolerance
    }
}
