package com.example.engine

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.model.BrushEngineType
import com.example.model.BrushPreset
import com.example.model.FlipDirection
import com.example.model.RulerMode
import com.example.model.ShapeAssistType
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class RulerState(
    val mode: RulerMode = RulerMode.NONE,
    val centerX: Float = 512f,
    val centerY: Float = 512f,
    val angleDegrees: Float = 0f,
    val radius: Float = 240f,
    val kaleidoscopeSegments: Int = 6,
    val id: String = java.util.UUID.randomUUID().toString()
) {
    val isSnapGuide: Boolean
        get() = mode == RulerMode.STRAIGHT || mode == RulerMode.CIRCLE || mode == RulerMode.RADIAL

    val isSymmetryGuide: Boolean
        get() = mode == RulerMode.SYMMETRY_VERTICAL ||
            mode == RulerMode.SYMMETRY_HORIZONTAL ||
            mode == RulerMode.SYMMETRY_QUAD ||
            mode == RulerMode.KALEIDOSCOPE
}

object BrushEngine {

    private val dstOutXfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    private val srcAtopXfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)

    fun isDirectionalBrush(engineType: BrushEngineType): Boolean = when (engineType) {
        BrushEngineType.OIL_BRISTLE,
        BrushEngineType.FLAT_BRUSH,
        BrushEngineType.FAN_BRUSH,
        BrushEngineType.DRY_BRUSH,
        BrushEngineType.PALETTE_KNIFE,
        BrushEngineType.DOUBLE_LINE,
        BrushEngineType.STITCH_DASH,
        BrushEngineType.RIBBON_WAVE -> true
        else -> false
    }

    fun generateSymmetryTransforms(
        point: PointF,
        ruler: RulerState,
        canvasWidth: Int,
        canvasHeight: Int
    ): List<PointF> {
        val cx = ruler.centerX.coerceIn(0f, canvasWidth.toFloat())
        val cy = ruler.centerY.coerceIn(0f, canvasHeight.toFloat())

        return when (ruler.mode) {
            RulerMode.SYMMETRY_VERTICAL -> listOf(
                point,
                PointF(2f * cx - point.x, point.y)
            )
            RulerMode.SYMMETRY_HORIZONTAL -> listOf(
                point,
                PointF(point.x, 2f * cy - point.y)
            )
            RulerMode.SYMMETRY_QUAD -> listOf(
                point,
                PointF(2f * cx - point.x, point.y),
                PointF(point.x, 2f * cy - point.y),
                PointF(2f * cx - point.x, 2f * cy - point.y)
            )
            RulerMode.KALEIDOSCOPE -> {
                val n = ruler.kaleidoscopeSegments.coerceIn(3, 12)
                val dx = point.x - cx
                val dy = point.y - cy
                val r = hypot(dx, dy)
                val baseAngle = atan2(dy, dx)
                val step = (2.0 * PI / n).toFloat()
                List(n) { i ->
                    val a = baseAngle + step * i
                    PointF(cx + r * cos(a), cy + r * sin(a))
                }
            }
            else -> listOf(point)
        }
    }

    fun generateSymmetryTransformsForRulers(
        point: PointF,
        rulers: List<RulerState>,
        canvasWidth: Int,
        canvasHeight: Int
    ): List<PointF> {
        val symRulers = rulers.filter { it.isSymmetryGuide }
        if (symRulers.isEmpty()) return listOf(point)
        var points = listOf(point)
        for (sym in symRulers) {
            val next = points.flatMap { generateSymmetryTransforms(it, sym, canvasWidth, canvasHeight) }
            if (next.size <= 32) {
                points = next
            } else {
                break
            }
        }
        return points
    }

    fun distanceToRulerGuide(point: PointF, ruler: RulerState): Float {
        return when (ruler.mode) {
            RulerMode.STRAIGHT -> {
                val rad = Math.toRadians(ruler.angleDegrees.toDouble())
                val ux = cos(rad).toFloat()
                val uy = sin(rad).toFloat()
                val dx = point.x - ruler.centerX
                val dy = point.y - ruler.centerY
                kotlin.math.abs(dx * uy - dy * ux)
            }
            RulerMode.CIRCLE -> {
                val r = hypot(point.x - ruler.centerX, point.y - ruler.centerY)
                kotlin.math.abs(r - ruler.radius)
            }
            RulerMode.RADIAL -> {
                hypot(point.x - ruler.centerX, point.y - ruler.centerY)
            }
            else -> Float.MAX_VALUE
        }
    }

    fun findBestSnapRuler(
        point: PointF,
        rulers: List<RulerState>,
        preferredRulerId: String? = null
    ): RulerState? {
        val snapRulers = rulers.filter { it.isSnapGuide }
        if (snapRulers.isEmpty()) return null
        if (snapRulers.size == 1) return snapRulers.first()
        preferredRulerId?.let { pref ->
            snapRulers.firstOrNull { it.id == pref }?.let { return it }
        }
        return snapRulers.minByOrNull { distanceToRulerGuide(point, it) }
    }

    fun shortestAngleDelta(fromRad: Float, toRad: Float): Float {
        var delta = (toRad - fromRad) % (2.0 * PI).toFloat()
        if (delta > PI.toFloat()) delta -= (2.0 * PI).toFloat()
        if (delta < -PI.toFloat()) delta += (2.0 * PI).toFloat()
        return delta
    }

    fun interpolateCircleArcPoints(
        fromAngle: Float,
        toAngle: Float,
        ruler: RulerState,
        maxStepDeg: Float = 3.5f
    ): List<PointF> {
        val delta = shortestAngleDelta(fromAngle, toAngle)
        val maxStepRad = Math.toRadians(maxStepDeg.toDouble()).toFloat().coerceAtLeast(0.02f)
        val steps = kotlin.math.ceil(kotlin.math.abs(delta) / maxStepRad).toInt().coerceIn(1, 180)
        val pts = ArrayList<PointF>(steps)
        for (i in 1..steps) {
            val a = fromAngle + delta * (i.toFloat() / steps.toFloat())
            pts.add(
                PointF(
                    ruler.centerX + ruler.radius * cos(a),
                    ruler.centerY + ruler.radius * sin(a)
                )
            )
        }
        return pts
    }

    fun snapPointToRuler(
        point: PointF,
        anchorStart: PointF?,
        ruler: RulerState,
        lockedRadialAngleRad: Float? = null,
        straightOriginOverride: PointF? = null
    ): PointF {
        return when (ruler.mode) {
            RulerMode.STRAIGHT -> {
                val rad = Math.toRadians(ruler.angleDegrees.toDouble())
                val ux = cos(rad).toFloat()
                val uy = sin(rad).toFloat()
                val origin = straightOriginOverride ?: anchorStart ?: PointF(ruler.centerX, ruler.centerY)
                val dx = point.x - origin.x
                val dy = point.y - origin.y
                val proj = dx * ux + dy * uy
                PointF(origin.x + proj * ux, origin.y + proj * uy)
            }
            RulerMode.CIRCLE -> {
                val dx = point.x - ruler.centerX
                val dy = point.y - ruler.centerY
                val dist = hypot(dx, dy)
                val angle = if (dist >= 1.5f) {
                    atan2(dy, dx)
                } else if (anchorStart != null) {
                    atan2(anchorStart.y - ruler.centerY, anchorStart.x - ruler.centerX)
                } else {
                    0f
                }
                PointF(
                    ruler.centerX + ruler.radius * cos(angle),
                    ruler.centerY + ruler.radius * sin(angle)
                )
            }
            RulerMode.RADIAL -> {
                val dx = point.x - ruler.centerX
                val dy = point.y - ruler.centerY
                val baseAngle = lockedRadialAngleRad ?: run {
                    val start = anchorStart ?: return point
                    atan2(start.y - ruler.centerY, start.x - ruler.centerX)
                }
                val ux = cos(baseAngle)
                val uy = sin(baseAngle)
                // Signed projection onto the locked ray so dragging through the vanishing point never flips arbitrarily
                val proj = (dx * ux + dy * uy).coerceAtLeast(0f)
                PointF(
                    ruler.centerX + proj * ux,
                    ruler.centerY + proj * uy
                )
            }
            else -> point
        }
    }

    fun drawStrokeSegment(
        targetBitmap: Bitmap,
        from: PointF,
        to: PointF,
        brush: BrushPreset,
        sizePx: Float,
        opacity: Float,
        colorInt: Int,
        isEraser: Boolean,
        alphaLock: Boolean,
        selectionClipPath: Path?,
        rulers: List<RulerState>,
        strokeDistanceSoFar: Float = 0f,
        fadeInEnabled: Boolean = false,
        fallbackAngleRad: Float? = null,
        rng: Random = Random.Default
    ): Float {
        if (targetBitmap.isRecycled) return strokeDistanceSoFar
        val canvas = Canvas(targetBitmap)
        return drawStrokeSegmentOnCanvas(
            canvas = canvas,
            canvasWidth = targetBitmap.width,
            canvasHeight = targetBitmap.height,
            from = from,
            to = to,
            brush = brush,
            sizePx = sizePx,
            opacity = opacity,
            colorInt = colorInt,
            isEraser = isEraser,
            alphaLock = alphaLock,
            selectionClipPath = selectionClipPath,
            rulers = rulers,
            strokeDistanceSoFar = strokeDistanceSoFar,
            fadeInEnabled = fadeInEnabled,
            fallbackAngleRad = fallbackAngleRad,
            rng = rng
        )
    }

    fun drawStrokeSegmentOnCanvas(
        canvas: Canvas,
        canvasWidth: Int,
        canvasHeight: Int,
        from: PointF,
        to: PointF,
        brush: BrushPreset,
        sizePx: Float,
        opacity: Float,
        colorInt: Int,
        isEraser: Boolean,
        alphaLock: Boolean,
        selectionClipPath: Path?,
        rulers: List<RulerState>,
        strokeDistanceSoFar: Float = 0f,
        fadeInEnabled: Boolean = false,
        fallbackAngleRad: Float? = null,
        rng: Random = Random.Default
    ): Float {
        if (selectionClipPath != null) {
            canvas.save()
            canvas.clipPath(selectionClipPath)
        }

        val fromPoints = generateSymmetryTransformsForRulers(from, rulers, canvasWidth, canvasHeight)
        val toPoints = generateSymmetryTransformsForRulers(to, rulers, canvasWidth, canvasHeight)
        val pairCount = minOf(fromPoints.size, toPoints.size)

        val dist = hypot(to.x - from.x, to.y - from.y)
        val stepSize = (sizePx * brush.spacing).coerceAtLeast(1.5f)
        val isSinglePoint = dist < 0.001f
        val steps = if (isSinglePoint) 0 else (dist / stepSize).toInt().coerceAtLeast(1)
        val startStep = if (isSinglePoint) 0 else 1

        val effectiveColor = if (isEraser) Color.BLACK else colorInt
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true
            color = effectiveColor
        }

        if (isEraser) {
            paint.xfermode = dstOutXfermode
        } else if (alphaLock) {
            paint.xfermode = srcAtopXfermode
        }

        val auxPaint = Paint(paint)
        val scratchRect = RectF()
        val scratchPath = Path()
        val effectiveAlpha = (opacity.coerceIn(0.02f, 1f) * brush.defaultOpacity * 255f).toInt().coerceIn(1, 255)

        for (pairIdx in 0 until pairCount) {
            val p0 = fromPoints[pairIdx]
            val p1 = toPoints[pairIdx]
            val pairDist = hypot(p1.x - p0.x, p1.y - p0.y)
            val segmentAngleRad = if (pairDist >= 0.5f) {
                atan2(p1.y - p0.y, p1.x - p0.x)
            } else {
                fallbackAngleRad ?: 0f
            }

            for (s in startStep..steps) {
                val t = if (steps == 0) 1f else s.toFloat() / steps.toFloat()
                val x = p0.x + (p1.x - p0.x) * t
                val y = p0.y + (p1.y - p0.y) * t
                val currentDist = strokeDistanceSoFar + dist * t

                val taperFactor = if (fadeInEnabled && brush.taperStart > 0f) {
                    (currentDist / (sizePx * 3.5f)).coerceIn(0.28f, 1f)
                } else 1f

                val stampSize = (sizePx * taperFactor).coerceAtLeast(1f)
                stampBrush(
                    canvas = canvas,
                    x = x,
                    y = y,
                    strokeAngleRad = segmentAngleRad,
                    sizePx = stampSize,
                    alpha = effectiveAlpha,
                    colorInt = effectiveColor,
                    brush = brush,
                    isEraser = isEraser,
                    paint = paint,
                    auxPaint = auxPaint,
                    scratchRect = scratchRect,
                    scratchPath = scratchPath,
                    stepIndex = s,
                    currentDist = currentDist,
                    rng = rng
                )
            }
        }

        if (selectionClipPath != null) {
            canvas.restore()
        }
        return strokeDistanceSoFar + dist
    }

    /**
     * Renders SOLID_ROUND and NEON_GLOW strokes as single smooth quadratic Bezier vector paths
     * per symmetry branch so zoomed strokes remain razor-sharp with uniform color/opacity.
     */
    fun drawSmoothVectorPathStrokeOnCanvas(
        canvas: Canvas,
        canvasWidth: Int,
        canvasHeight: Int,
        points: List<PointF>,
        brush: BrushPreset,
        sizePx: Float,
        opacity: Float,
        colorInt: Int,
        isEraser: Boolean,
        alphaLock: Boolean,
        selectionClipPath: Path?,
        rulers: List<RulerState>,
        exactGeometry: Boolean = false,
        outlineColorInt: Int = Color.BLACK,
        outlineWidthRatio: Float = 0.28f
    ) {
        if (points.isEmpty()) return
        if (selectionClipPath != null) {
            canvas.save()
            canvas.clipPath(selectionClipPath)
        }

        val effectiveAlpha = (opacity.coerceIn(0.02f, 1f) * brush.defaultOpacity * 255f).toInt().coerceIn(1, 255)
        val effectiveColor = if (isEraser) Color.BLACK else colorInt
        val effectiveXfer = when {
            isEraser -> dstOutXfermode
            alphaLock -> srcAtopXfermode
            else -> null
        }

        val symCount = generateSymmetryTransformsForRulers(points[0], rulers, canvasWidth, canvasHeight).size
        val branches: List<List<PointF>> = if (symCount <= 1) {
            listOf(points)
        } else {
            val perBranch = List(symCount) { ArrayList<PointF>(points.size) }
            for (pt in points) {
                val transformed = generateSymmetryTransformsForRulers(pt, rulers, canvasWidth, canvasHeight)
                for (b in 0 until minOf(symCount, transformed.size)) {
                    perBranch[b].add(transformed[b])
                }
            }
            perBranch
        }

        val isNeon = brush.engineType == BrushEngineType.NEON_GLOW && !isEraser
        val isOutline = brush.engineType == BrushEngineType.OUTLINE_STROKE
        val borderWidth = if (isOutline) (sizePx * outlineWidthRatio.coerceIn(0.05f, 1.5f)).coerceAtLeast(1f) else 0f
        val radius = (sizePx / 2f).coerceAtLeast(0.5f)
        val blur = if (!isNeon && !isOutline && brush.hardness < 0.7f && radius > 2f) {
            BlurMaskFilter((radius * (1f - brush.hardness)).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        } else null

        if (isOutline && !isEraser) {
            val useSaveLayer = effectiveAlpha < 255
            val layerSave = if (useSaveLayer) {
                val layerPaint = Paint().apply {
                    alpha = effectiveAlpha
                    if (effectiveXfer != null) xfermode = effectiveXfer
                }
                canvas.saveLayer(0f, 0f, canvasWidth.toFloat(), canvasHeight.toFloat(), layerPaint)
            } else -1

            val paintAlpha = if (useSaveLayer) 255 else effectiveAlpha
            val paintXfer = if (useSaveLayer) null else effectiveXfer
            val outerWidth = (sizePx + 2f * borderWidth).coerceAtLeast(1f)
            val innerWidth = sizePx.coerceAtLeast(0.6f)
            val outerRadius = radius + borderWidth

            val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                isDither = true
                color = outlineColorInt
                alpha = paintAlpha
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                if (paintXfer != null) xfermode = paintXfer
            }
            val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                isDither = true
                color = colorInt
                alpha = paintAlpha
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                if (paintXfer != null) xfermode = paintXfer
            }

            val branchPaths = ArrayList<Pair<List<PointF>, Path?>>(branches.size)
            for (branch in branches) {
                if (branch.isEmpty()) continue
                val isDot = branch.size == 1 ||
                    (branch.size == 2 && hypot(branch[1].x - branch[0].x, branch[1].y - branch[0].y) < 0.5f)
                if (isDot) {
                    branchPaths.add(branch to null)
                } else {
                    val p = Path()
                    if (exactGeometry) buildExactPolylinePath(branch, p) else buildQuadraticPath(branch, p)
                    branchPaths.add(branch to p)
                }
            }

            // Pass 1: draw all outer outline branches so intersections merge cleanly
            for ((branch, path) in branchPaths) {
                if (path == null) {
                    outerPaint.style = Paint.Style.FILL
                    canvas.drawCircle(branch[0].x, branch[0].y, outerRadius, outerPaint)
                } else {
                    outerPaint.style = Paint.Style.STROKE
                    outerPaint.strokeWidth = outerWidth
                    canvas.drawPath(path, outerPaint)
                }
            }
            // Pass 2: draw all inner fill branches on top
            for ((branch, path) in branchPaths) {
                if (path == null) {
                    innerPaint.style = Paint.Style.FILL
                    canvas.drawCircle(branch[0].x, branch[0].y, radius, innerPaint)
                } else {
                    innerPaint.style = Paint.Style.STROKE
                    innerPaint.strokeWidth = innerWidth
                    canvas.drawPath(path, innerPaint)
                }
            }

            if (useSaveLayer) {
                canvas.restoreToCount(layerSave)
            }
            if (selectionClipPath != null) {
                canvas.restore()
            }
            return
        }

        val strokePath = Path()
        val effectiveSizePx = if (isOutline && isEraser) (sizePx + 2f * borderWidth) else sizePx
        val effectiveDotRadius = effectiveSizePx / 2f
        for (branch in branches) {
            if (branch.isEmpty()) continue
            val isDot = branch.size == 1 ||
                (branch.size == 2 && hypot(branch[1].x - branch[0].x, branch[1].y - branch[0].y) < 0.5f)

            if (isNeon) {
                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    isDither = true
                    color = colorInt
                    alpha = (effectiveAlpha * 0.55f).toInt().coerceIn(1, 255)
                    maskFilter = BlurMaskFilter((radius * 0.9f).coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL)
                    if (effectiveXfer != null) xfermode = effectiveXfer
                }
                val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    isDither = true
                    color = Color.WHITE
                    alpha = effectiveAlpha
                    if (effectiveXfer != null) xfermode = effectiveXfer
                }
                if (isDot) {
                    glowPaint.style = Paint.Style.FILL
                    corePaint.style = Paint.Style.FILL
                    canvas.drawCircle(branch[0].x, branch[0].y, radius * 1.15f, glowPaint)
                    canvas.drawCircle(branch[0].x, branch[0].y, (radius * 0.42f).coerceAtLeast(1.2f), corePaint)
                } else {
                    if (exactGeometry) {
                        buildExactPolylinePath(branch, strokePath)
                    } else {
                        buildQuadraticPath(branch, strokePath)
                    }
                    glowPaint.style = Paint.Style.STROKE
                    glowPaint.strokeWidth = sizePx * 1.15f
                    glowPaint.strokeCap = Paint.Cap.ROUND
                    glowPaint.strokeJoin = Paint.Join.ROUND
                    corePaint.style = Paint.Style.STROKE
                    corePaint.strokeWidth = (sizePx * 0.42f).coerceAtLeast(1.5f)
                    corePaint.strokeCap = Paint.Cap.ROUND
                    corePaint.strokeJoin = Paint.Join.ROUND
                    canvas.drawPath(strokePath, glowPaint)
                    canvas.drawPath(strokePath, corePaint)
                }
            } else {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    isDither = true
                    color = effectiveColor
                    alpha = effectiveAlpha
                    maskFilter = blur
                    if (effectiveXfer != null) xfermode = effectiveXfer
                }
                if (isDot) {
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(branch[0].x, branch[0].y, effectiveDotRadius, paint)
                } else {
                    if (exactGeometry) {
                        buildExactPolylinePath(branch, strokePath)
                    } else {
                        buildQuadraticPath(branch, strokePath)
                    }
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = effectiveSizePx.coerceAtLeast(1f)
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeJoin = Paint.Join.ROUND
                    canvas.drawPath(strokePath, paint)
                }
            }
        }

        if (selectionClipPath != null) {
            canvas.restore()
        }
    }

    private fun buildExactPolylinePath(points: List<PointF>, outPath: Path) {
        outPath.rewind()
        outPath.moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) {
            outPath.lineTo(points[i].x, points[i].y)
        }
    }

    private fun buildQuadraticPath(points: List<PointF>, outPath: Path) {
        outPath.rewind()
        outPath.moveTo(points[0].x, points[0].y)
        if (points.size == 2) {
            outPath.lineTo(points[1].x, points[1].y)
            return
        }
        for (i in 1 until points.lastIndex) {
            val midX = (points[i].x + points[i + 1].x) * 0.5f
            val midY = (points[i].y + points[i + 1].y) * 0.5f
            outPath.quadTo(points[i].x, points[i].y, midX, midY)
        }
        val last = points.last()
        outPath.lineTo(last.x, last.y)
    }

    fun drawUniformAirbrushStroke(
        targetBitmap: Bitmap,
        points: List<PointF>,
        sizePx: Float,
        opacity: Float,
        colorInt: Int,
        alphaLock: Boolean,
        selectionClipPath: Path?,
        rulers: List<RulerState>,
        isEraser: Boolean = false
    ) {
        if (targetBitmap.isRecycled || points.isEmpty()) return
        drawUniformAirbrushStrokeOnCanvas(
            canvas = Canvas(targetBitmap),
            canvasWidth = targetBitmap.width,
            canvasHeight = targetBitmap.height,
            points = points,
            sizePx = sizePx,
            opacity = opacity,
            colorInt = colorInt,
            alphaLock = alphaLock,
            selectionClipPath = selectionClipPath,
            rulers = rulers,
            isEraser = isEraser
        )
    }

    fun drawUniformAirbrushStrokeOnCanvas(
        canvas: Canvas,
        canvasWidth: Int,
        canvasHeight: Int,
        points: List<PointF>,
        sizePx: Float,
        opacity: Float,
        colorInt: Int,
        alphaLock: Boolean,
        selectionClipPath: Path?,
        rulers: List<RulerState>,
        isEraser: Boolean = false,
        exactGeometry: Boolean = false
    ) {
        if (points.isEmpty()) return
        if (selectionClipPath != null) {
            canvas.save()
            canvas.clipPath(selectionClipPath)
        }

        val mistAlpha = (opacity.coerceIn(0.02f, 1f) * 0.56f * 255f).toInt().coerceIn(1, 255)
        val coreWidth = (sizePx * 0.44f).coerceAtLeast(1.8f)
        val blurRadius = (sizePx * 0.28f).coerceAtLeast(1.5f)
        val effectiveColor = if (isEraser) Color.BLACK else colorInt
        val effectiveXfer = when {
            isEraser -> dstOutXfermode
            alphaLock -> srcAtopXfermode
            else -> null
        }

        val spine = if (exactGeometry) points else buildSmoothHairSpine(points)
        var totalLength = 0f
        for (i in 1 until spine.size) {
            totalLength += hypot(spine[i].x - spine[i - 1].x, spine[i].y - spine[i - 1].y)
        }

        if (spine.size < 2 || totalLength < 1.5f) {
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                isDither = true
                color = effectiveColor
                style = Paint.Style.FILL
                alpha = mistAlpha
                maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
                if (effectiveXfer != null) {
                    xfermode = effectiveXfer
                }
            }
            val transforms = generateSymmetryTransformsForRulers(
                points[0],
                rulers,
                canvasWidth,
                canvasHeight
            )
            val dotRadius = (coreWidth / 2f).coerceAtLeast(0.9f)
            transforms.forEach { pt ->
                canvas.drawCircle(pt.x, pt.y, dotRadius, dotPaint)
            }
            if (selectionClipPath != null) canvas.restore()
            return
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true
            color = effectiveColor
            style = Paint.Style.STROKE
            strokeWidth = coreWidth
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            alpha = mistAlpha
            maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
            if (effectiveXfer != null) {
                xfermode = effectiveXfer
            }
        }

        val symCount = generateSymmetryTransformsForRulers(
            spine[0],
            rulers,
            canvasWidth,
            canvasHeight
        ).size
        val branches: List<List<PointF>> = if (symCount <= 1) {
            listOf(spine)
        } else {
            val perBranch = List(symCount) { ArrayList<PointF>(spine.size) }
            for (pt in spine) {
                val transformed = generateSymmetryTransformsForRulers(
                    pt,
                    rulers,
                    canvasWidth,
                    canvasHeight
                )
                for (b in 0 until minOf(symCount, transformed.size)) {
                    perBranch[b].add(transformed[b])
                }
            }
            perBranch
        }

        val strokePath = Path()
        for (branch in branches) {
            if (branch.size < 2) continue
            strokePath.rewind()
            strokePath.moveTo(branch[0].x, branch[0].y)
            for (i in 1 until branch.size) {
                strokePath.lineTo(branch[i].x, branch[i].y)
            }
            canvas.drawPath(strokePath, strokePaint)
        }

        if (selectionClipPath != null) {
            canvas.restore()
        }
    }

    fun drawDoubleTaperedHairStroke(
        targetBitmap: Bitmap,
        points: List<PointF>,
        sizePx: Float,
        opacity: Float,
        colorInt: Int,
        alphaLock: Boolean,
        selectionClipPath: Path?,
        rulers: List<RulerState>,
        isEraser: Boolean = false
    ) {
        if (targetBitmap.isRecycled || points.isEmpty()) return
        drawDoubleTaperedHairStrokeOnCanvas(
            canvas = Canvas(targetBitmap),
            canvasWidth = targetBitmap.width,
            canvasHeight = targetBitmap.height,
            points = points,
            sizePx = sizePx,
            opacity = opacity,
            colorInt = colorInt,
            alphaLock = alphaLock,
            selectionClipPath = selectionClipPath,
            rulers = rulers,
            isEraser = isEraser
        )
    }

    fun drawDoubleTaperedHairStrokeOnCanvas(
        canvas: Canvas,
        canvasWidth: Int,
        canvasHeight: Int,
        points: List<PointF>,
        sizePx: Float,
        opacity: Float,
        colorInt: Int,
        alphaLock: Boolean,
        selectionClipPath: Path?,
        rulers: List<RulerState>,
        isEraser: Boolean = false,
        exactGeometry: Boolean = false
    ) {
        if (points.isEmpty()) return
        if (selectionClipPath != null) {
            canvas.save()
            canvas.clipPath(selectionClipPath)
        }

        val baseAlpha = (opacity.coerceIn(0.02f, 1f) * 255f).toInt().coerceIn(1, 255)
        val effectiveColor = if (isEraser) Color.BLACK else colorInt
        val effectiveXfer = when {
            isEraser -> dstOutXfermode
            alphaLock -> srcAtopXfermode
            else -> null
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true
            color = effectiveColor
            style = Paint.Style.FILL
            alpha = baseAlpha
            if (effectiveXfer != null) {
                xfermode = effectiveXfer
            }
        }

        val spine = if (exactGeometry) points else buildSmoothHairSpine(points)
        var totalLength = 0f
        val cumDist = FloatArray(spine.size)
        for (i in 1 until spine.size) {
            totalLength += hypot(spine[i].x - spine[i - 1].x, spine[i].y - spine[i - 1].y)
            cumDist[i] = totalLength
        }

        // Keep pointed hair strokes ultra-fine from start tip, through body, to end tip even at large slider sizes
        val halfWidth = (sizePx * 0.058f).coerceIn(0.40f, 3.8f)
        if (spine.size < 2 || totalLength < 1.5f) {
            val transforms = generateSymmetryTransformsForRulers(points[0], rulers, canvasWidth, canvasHeight)
            val dotRadius = (sizePx * 0.045f).coerceIn(0.40f, 1.8f)
            transforms.forEach { pt ->
                canvas.drawCircle(pt.x, pt.y, dotRadius, paint)
            }
            if (selectionClipPath != null) canvas.restore()
            return
        }

        val symCount = generateSymmetryTransformsForRulers(spine[0], rulers, canvasWidth, canvasHeight).size
        val branches: List<List<PointF>> = if (symCount <= 1) {
            listOf(spine)
        } else {
            val perBranch = List(symCount) { ArrayList<PointF>(spine.size) }
            for (pt in spine) {
                val transformed = generateSymmetryTransformsForRulers(pt, rulers, canvasWidth, canvasHeight)
                for (b in 0 until minOf(symCount, transformed.size)) {
                    perBranch[b].add(transformed[b])
                }
            }
            perBranch
        }

        val ribbonPath = Path()
        val leftX = FloatArray(spine.size)
        val leftY = FloatArray(spine.size)
        val rightX = FloatArray(spine.size)
        val rightY = FloatArray(spine.size)

        for (branch in branches) {
            val n = branch.size
            if (n < 2) continue

            for (i in 0 until n) {
                if (i == 0 || i == n - 1) {
                    leftX[i] = branch[i].x
                    leftY[i] = branch[i].y
                    rightX[i] = branch[i].x
                    rightY[i] = branch[i].y
                    continue
                }

                val inDx = branch[i].x - branch[i - 1].x
                val inDy = branch[i].y - branch[i - 1].y
                val inLen = hypot(inDx, inDy)
                val outDx = branch[i + 1].x - branch[i].x
                val outDy = branch[i + 1].y - branch[i].y
                val outLen = hypot(outDx, outDy)

                var tx = 0f
                var ty = 0f
                if (inLen > 0.001f) {
                    tx += inDx / inLen
                    ty += inDy / inLen
                }
                if (outLen > 0.001f) {
                    tx += outDx / outLen
                    ty += outDy / outLen
                }
                val tLen = hypot(tx, ty)
                val ux: Float
                val uy: Float
                if (tLen > 0.001f) {
                    ux = tx / tLen
                    uy = ty / tLen
                } else if (outLen > 0.001f) {
                    ux = outDx / outLen
                    uy = outDy / outLen
                } else {
                    ux = 1f
                    uy = 0f
                }

                val nx = -uy
                val ny = ux
                val wFactor = computeHairTaperWidthFactor(cumDist[i], totalLength, sizePx)
                val r = (halfWidth * wFactor).coerceAtLeast(0.01f)
                leftX[i] = branch[i].x + nx * r
                leftY[i] = branch[i].y + ny * r
                rightX[i] = branch[i].x - nx * r
                rightY[i] = branch[i].y - ny * r
            }

            ribbonPath.rewind()
            ribbonPath.moveTo(branch[0].x, branch[0].y)
            for (i in 1 until n - 1) {
                ribbonPath.lineTo(leftX[i], leftY[i])
            }
            ribbonPath.lineTo(branch[n - 1].x, branch[n - 1].y)
            for (i in (n - 2) downTo 1) {
                ribbonPath.lineTo(rightX[i], rightY[i])
            }
            ribbonPath.close()
            canvas.drawPath(ribbonPath, paint)
        }

        if (selectionClipPath != null) {
            canvas.restore()
        }
    }

    private fun buildSmoothHairSpine(points: List<PointF>): List<PointF> {
        if (points.size <= 1) return points
        val filtered = ArrayList<PointF>(points.size)
        filtered.add(points[0])
        for (i in 1 until points.lastIndex) {
            val prev = filtered.last()
            val cur = points[i]
            if (hypot(cur.x - prev.x, cur.y - prev.y) >= 1.4f) {
                filtered.add(cur)
            }
        }
        val last = points.last()
        if (hypot(last.x - filtered.last().x, last.y - filtered.last().y) >= 0.4f || filtered.size == 1) {
            filtered.add(last)
        }
        if (filtered.size <= 2) return filtered

        // Two-pass Chaikin corner-cutting (keeping start & end endpoints fixed) for silky smooth curves
        var current: List<PointF> = filtered
        repeat(2) {
            if (current.size >= 3) {
                val next = ArrayList<PointF>(current.size * 2)
                next.add(current.first())
                for (i in 0 until current.lastIndex) {
                    val p0 = current[i]
                    val p1 = current[i + 1]
                    if (i > 0) {
                        next.add(PointF(p0.x * 0.75f + p1.x * 0.25f, p0.y * 0.75f + p1.y * 0.25f))
                    }
                    if (i < current.lastIndex - 1) {
                        next.add(PointF(p0.x * 0.25f + p1.x * 0.75f, p0.y * 0.25f + p1.y * 0.75f))
                    }
                }
                next.add(current.last())
                current = next
            }
        }

        // Subdivide remaining longer gaps so tips and curves stay ultra-smooth
        val subdivided = ArrayList<PointF>(current.size * 2)
        subdivided.add(current[0])
        for (i in 0 until current.lastIndex) {
            val a = current[i]
            val b = current[i + 1]
            val segLen = hypot(b.x - a.x, b.y - a.y)
            if (segLen > 2.4f) {
                val steps = (segLen / 2.0f).toInt().coerceAtLeast(2)
                for (s in 1 until steps) {
                    val t = s.toFloat() / steps.toFloat()
                    subdivided.add(PointF(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
                }
            }
            subdivided.add(b)
        }
        return subdivided
    }

    fun computeHairTaperWidthFactor(distance: Float, totalLength: Float, sizePx: Float): Float {
        if (totalLength <= 0f) return 0f
        val tipLen = minOf(totalLength * 0.30f, (sizePx * 2.2f).coerceIn(18f, 68f))
        if (tipLen <= 0f) return 1f
        val d = distance.coerceIn(0f, totalLength)
        val uStart = (d / tipLen).coerceIn(0f, 1f)
        val uEnd = ((totalLength - d) / tipLen).coerceIn(0f, 1f)
        val sStart = uStart * uStart * uStart * (3f - 2f * uStart)
        val sEnd = uEnd * uEnd * uEnd * (3f - 2f * uEnd)
        return (sStart * sEnd).coerceIn(0f, 1f)
    }

    private fun stampBrush(
        canvas: Canvas,
        x: Float,
        y: Float,
        strokeAngleRad: Float,
        sizePx: Float,
        alpha: Int,
        colorInt: Int,
        brush: BrushPreset,
        isEraser: Boolean,
        paint: Paint,
        auxPaint: Paint,
        scratchRect: RectF,
        scratchPath: Path,
        stepIndex: Int,
        currentDist: Float,
        rng: Random = Random.Default
    ) {
        val radius = sizePx / 2f

        when (brush.engineType) {
            BrushEngineType.SOLID_ROUND,
            BrushEngineType.OUTLINE_STROKE -> {
                paint.shader = null
                paint.maskFilter = if (brush.hardness < 0.7f && radius > 2f) {
                    BlurMaskFilter((radius * (1f - brush.hardness)).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
                } else {
                    null
                }
                paint.alpha = alpha
                canvas.drawCircle(x, y, radius, paint)
            }

            BrushEngineType.SOFT_AIRBRUSH -> {
                val centerColor = Color.argb(
                    (alpha * 0.45f).toInt().coerceIn(1, 255),
                    Color.red(colorInt),
                    Color.green(colorInt),
                    Color.blue(colorInt)
                )
                val edgeColor = Color.argb(0, Color.red(colorInt), Color.green(colorInt), Color.blue(colorInt))
                paint.shader = RadialGradient(x, y, radius.coerceAtLeast(1f), centerColor, edgeColor, Shader.TileMode.CLAMP)
                canvas.drawCircle(x, y, radius, paint)
            }

            BrushEngineType.WATERCOLOR -> {
                val jx = x + (rng.nextFloat() - 0.5f) * sizePx * 0.14f
                val jy = y + (rng.nextFloat() - 0.5f) * sizePx * 0.14f
                val inner = Color.argb(
                    (alpha * 0.25f).toInt().coerceIn(1, 255),
                    Color.red(colorInt),
                    Color.green(colorInt),
                    Color.blue(colorInt)
                )
                val outerRing = Color.argb(
                    (alpha * 0.42f).toInt().coerceIn(1, 255),
                    Color.red(colorInt),
                    Color.green(colorInt),
                    Color.blue(colorInt)
                )
                val clear = Color.argb(0, Color.red(colorInt), Color.green(colorInt), Color.blue(colorInt))
                paint.shader = RadialGradient(
                    jx, jy, radius.coerceAtLeast(2f),
                    intArrayOf(inner, outerRing, clear),
                    floatArrayOf(0f, 0.78f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(jx, jy, radius, paint)
            }

            BrushEngineType.OIL_BRISTLE -> {
                paint.shader = null
                val angle = strokeAngleRad + (PI / 2.0).toFloat()
                val bristles = 5
                for (b in 0 until bristles) {
                    val frac = (b - bristles / 2f) / (bristles / 2f)
                    val offset = frac * radius * 0.72f
                    val bx = x + cos(angle) * offset
                    val by = y + sin(angle) * offset
                    paint.alpha = (alpha * (0.55f + 0.45f * rng.nextFloat())).toInt().coerceIn(1, 255)
                    canvas.drawCircle(bx, by, (radius * 0.34f).coerceAtLeast(1.2f), paint)
                }
            }

            BrushEngineType.GRAPHITE_PENCIL,
            BrushEngineType.CHARCOAL -> {
                paint.shader = null
                val grains = if (brush.engineType == BrushEngineType.CHARCOAL) 12 else 6
                val spread = radius * (0.65f + brush.scatter)
                for (g in 0 until grains) {
                    val gx = x + (rng.nextFloat() - 0.5f) * 2f * spread
                    val gy = y + (rng.nextFloat() - 0.5f) * 2f * spread
                    val gr = (radius * (0.14f + rng.nextFloat() * 0.25f)).coerceAtLeast(0.8f)
                    paint.alpha = (alpha * (0.25f + rng.nextFloat() * 0.65f)).toInt().coerceIn(1, 255)
                    canvas.drawCircle(gx, gy, gr, paint)
                }
            }

            BrushEngineType.CALLIGRAPHY -> {
                paint.shader = null
                paint.alpha = alpha
                canvas.save()
                canvas.translate(x, y)
                canvas.rotate(-38f)
                scratchRect.set(-radius, -radius * 0.28f, radius, radius * 0.28f)
                canvas.drawOval(scratchRect, paint)
                canvas.restore()
            }

            BrushEngineType.NEON_GLOW -> {
                paint.shader = null
                auxPaint.set(paint)
                auxPaint.style = Paint.Style.FILL
                auxPaint.color = colorInt
                auxPaint.alpha = (alpha * 0.55f).toInt().coerceIn(1, 255)
                auxPaint.maskFilter = BlurMaskFilter((radius * 0.9f).coerceAtLeast(4f), BlurMaskFilter.Blur.NORMAL)
                canvas.drawCircle(x, y, radius * 1.15f, auxPaint)

                auxPaint.color = Color.WHITE
                auxPaint.alpha = alpha
                auxPaint.maskFilter = null
                canvas.drawCircle(x, y, (radius * 0.42f).coerceAtLeast(1.5f), auxPaint)
            }

            BrushEngineType.PARTICLE_SPRAY -> {
                paint.shader = null
                val count = 14
                for (i in 0 until count) {
                    val ang = rng.nextFloat() * (2f * PI.toFloat())
                    val dist = sqrt(rng.nextFloat()) * radius * 1.25f
                    val px = x + cos(ang) * dist
                    val py = y + sin(ang) * dist
                    val pr = (sizePx * 0.04f + rng.nextFloat() * sizePx * 0.06f).coerceAtLeast(1f)
                    paint.alpha = (alpha * (0.4f + rng.nextFloat() * 0.6f)).toInt().coerceIn(1, 255)
                    canvas.drawCircle(px, py, pr, paint)
                }
            }

            BrushEngineType.PIXEL_SQUARE -> {
                paint.shader = null
                paint.isAntiAlias = false
                paint.alpha = alpha
                val grid = sizePx.coerceAtLeast(4f)
                val gx = (x / grid).roundToInt() * grid
                val gy = (y / grid).roundToInt() * grid
                canvas.drawRect(gx - grid / 2f, gy - grid / 2f, gx + grid / 2f, gy + grid / 2f, paint)
            }

            BrushEngineType.SPARKLE_STAR -> {
                paint.shader = null
                val sx = x + (rng.nextFloat() - 0.5f) * sizePx * 0.9f
                val sy = y + (rng.nextFloat() - 0.5f) * sizePx * 0.9f
                val sr = (radius * (0.5f + rng.nextFloat() * 0.7f)).coerceAtLeast(3f)
                paint.alpha = alpha
                drawFourPointStar(canvas, sx, sy, sr, paint, scratchPath)
            }

            BrushEngineType.HALFTONE_DOT -> {
                paint.shader = null
                paint.alpha = alpha
                val cell = (sizePx * 0.55f).coerceAtLeast(6f)
                val gx = (x / cell).roundToInt() * cell
                val gy = (y / cell).roundToInt() * cell
                canvas.drawCircle(gx, gy, (cell * 0.34f).coerceAtLeast(1.5f), paint)
            }

            BrushEngineType.DOTTED_CHAIN -> {
                paint.shader = null
                paint.alpha = alpha
                canvas.drawCircle(x, y, radius * 0.72f, paint)
            }

            BrushEngineType.DASHED_TECHNICAL -> {
                if (stepIndex % 2 == 0) {
                    paint.shader = null
                    paint.alpha = alpha
                    canvas.drawCircle(x, y, radius, paint)
                }
            }

            BrushEngineType.FLAT_BRUSH -> {
                paint.shader = null
                val strokeAngleDeg = Math.toDegrees(strokeAngleRad.toDouble()).toFloat()
                canvas.save()
                canvas.translate(x, y)
                canvas.rotate(strokeAngleDeg)
                val bristles = 6
                for (b in 0 until bristles) {
                    val frac = (b / (bristles - 1f)) * 2f - 1f
                    val yOff = frac * radius * 0.85f
                    paint.alpha = (alpha * (0.65f + 0.35f * rng.nextFloat())).toInt().coerceIn(1, 255)
                    scratchRect.set(-radius * 0.36f, yOff - radius * 0.16f, radius * 0.36f, yOff + radius * 0.16f)
                    canvas.drawRoundRect(
                        scratchRect,
                        radius * 0.12f, radius * 0.12f,
                        paint
                    )
                }
                canvas.restore()
            }

            BrushEngineType.FAN_BRUSH -> {
                paint.shader = null
                val baseAngle = strokeAngleRad
                val rays = 9
                for (r in 0 until rays) {
                    val spreadAngle = baseAngle + ((r / (rays - 1f)) - 0.5f) * 1.45f + (PI / 2.0).toFloat()
                    val distOut = radius * (0.4f + 0.55f * (1f - kotlin.math.abs((r / (rays - 1f)) - 0.5f)))
                    val bx = x + cos(spreadAngle) * distOut
                    val by = y + sin(spreadAngle) * distOut
                    paint.alpha = (alpha * (0.45f + 0.4f * rng.nextFloat())).toInt().coerceIn(1, 255)
                    canvas.drawCircle(bx, by, (radius * 0.16f).coerceAtLeast(1.1f), paint)
                }
            }

            BrushEngineType.DRY_BRUSH -> {
                paint.shader = null
                val strokeAngle = strokeAngleRad + (PI / 2.0).toFloat()
                val tufts = 10
                for (t in 0 until tufts) {
                    if (rng.nextFloat() < 0.32f) continue
                    val offset = (rng.nextFloat() - 0.5f) * 2f * radius * 0.95f
                    val jitterAlong = (rng.nextFloat() - 0.5f) * radius * 0.35f
                    val bx = x + cos(strokeAngle) * offset + jitterAlong
                    val by = y + sin(strokeAngle) * offset + jitterAlong
                    paint.alpha = (alpha * (0.3f + 0.6f * rng.nextFloat())).toInt().coerceIn(1, 255)
                    canvas.drawCircle(bx, by, (radius * (0.12f + 0.22f * rng.nextFloat())).coerceAtLeast(1f), paint)
                }
            }

            BrushEngineType.PALETTE_KNIFE -> {
                paint.shader = null
                val deg = Math.toDegrees(strokeAngleRad.toDouble()).toFloat() + 18f
                canvas.save()
                canvas.translate(x, y)
                canvas.rotate(deg)
                paint.alpha = (alpha * 0.92f).toInt().coerceIn(1, 255)
                canvas.drawRect(-radius * 0.28f, -radius, radius * 0.28f, radius, paint)
                paint.alpha = (alpha * 0.35f).toInt().coerceIn(1, 255)
                canvas.drawRect(-radius * 0.34f, -radius * 1.02f, -radius * 0.2f, radius * 1.02f, paint)
                canvas.restore()
            }

            BrushEngineType.SUMI_INK -> {
                paint.shader = null
                paint.alpha = alpha
                canvas.drawCircle(x, y, radius.coerceAtLeast(1.2f), paint)
                if (rng.nextFloat() < 0.22f) {
                    val sx = x + (rng.nextFloat() - 0.5f) * radius * 1.65f
                    val sy = y + (rng.nextFloat() - 0.5f) * radius * 1.65f
                    paint.alpha = (alpha * 0.45f).toInt().coerceIn(1, 255)
                    canvas.drawCircle(sx, sy, (radius * 0.18f).coerceAtLeast(0.9f), paint)
                }
            }

            BrushEngineType.MECHANICAL_PENCIL -> {
                paint.shader = null
                paint.alpha = (alpha * (0.78f + 0.22f * rng.nextFloat())).toInt().coerceIn(1, 255)
                val gx = x + (rng.nextFloat() - 0.5f) * radius * 0.25f
                val gy = y + (rng.nextFloat() - 0.5f) * radius * 0.25f
                canvas.drawCircle(gx, gy, (radius * 0.72f).coerceAtLeast(0.9f), paint)
            }

            BrushEngineType.CHALK_ROUGH -> {
                paint.shader = null
                val grains = 14
                for (g in 0 until grains) {
                    val gx = x + (rng.nextFloat() - 0.5f) * 2.1f * radius
                    val gy = y + (rng.nextFloat() - 0.5f) * 2.1f * radius
                    val size = (radius * (0.14f + 0.26f * rng.nextFloat())).coerceAtLeast(1f)
                    paint.alpha = (alpha * (0.28f + 0.65f * rng.nextFloat())).toInt().coerceIn(1, 255)
                    canvas.drawRect(gx - size * 0.5f, gy - size * 0.5f, gx + size * 0.5f, gy + size * 0.5f, paint)
                }
            }

            BrushEngineType.DOUBLE_LINE -> {
                paint.shader = null
                paint.alpha = alpha
                val perp = strokeAngleRad + (PI / 2.0).toFloat()
                val offset = radius * 0.65f
                val subRadius = (radius * 0.28f).coerceAtLeast(1.2f)
                canvas.drawCircle(x + cos(perp) * offset, y + sin(perp) * offset, subRadius, paint)
                canvas.drawCircle(x - cos(perp) * offset, y - sin(perp) * offset, subRadius, paint)
            }

            BrushEngineType.STITCH_DASH -> {
                paint.shader = null
                if ((stepIndex / 2) % 2 == 0) {
                    val deg = Math.toDegrees(strokeAngleRad.toDouble()).toFloat()
                    canvas.save()
                    canvas.translate(x, y)
                    canvas.rotate(deg)
                    paint.alpha = alpha
                    scratchRect.set(-radius * 0.9f, -radius * 0.35f, radius * 0.9f, radius * 0.35f)
                    canvas.drawRoundRect(
                        scratchRect,
                        radius * 0.3f, radius * 0.3f,
                        paint
                    )
                    canvas.restore()
                }
            }

            BrushEngineType.RIBBON_WAVE -> {
                paint.shader = null
                val wave = 0.68f + 0.32f * kotlin.math.abs(cos(currentDist * 0.045f))
                val deg = Math.toDegrees(strokeAngleRad.toDouble()).toFloat()
                canvas.save()
                canvas.translate(x, y)
                canvas.rotate(deg)
                paint.alpha = alpha
                scratchRect.set(-radius * 0.4f, -radius * wave, radius * 0.4f, radius * wave)
                canvas.drawOval(scratchRect, paint)
                canvas.restore()
            }

            BrushEngineType.BOKEH_CIRCLE -> {
                paint.shader = null
                val bx = x + (rng.nextFloat() - 0.5f) * sizePx * 1.1f
                val by = y + (rng.nextFloat() - 0.5f) * sizePx * 1.1f
                val br = (radius * (0.45f + rng.nextFloat() * 0.7f)).coerceAtLeast(3f)
                paint.alpha = (alpha * 0.32f).toInt().coerceIn(1, 255)
                canvas.drawCircle(bx, by, br, paint)
                auxPaint.set(paint)
                auxPaint.maskFilter = null
                auxPaint.style = Paint.Style.STROKE
                auxPaint.strokeWidth = (br * 0.14f).coerceAtLeast(1.2f)
                auxPaint.alpha = (alpha * 0.78f).toInt().coerceIn(1, 255)
                canvas.drawCircle(bx, by, br, auxPaint)
            }

            BrushEngineType.FOLIAGE_LEAF -> {
                paint.shader = null
                val lx = x + (rng.nextFloat() - 0.5f) * sizePx * 0.9f
                val ly = y + (rng.nextFloat() - 0.5f) * sizePx * 0.9f
                val lr = (radius * (0.45f + rng.nextFloat() * 0.6f)).coerceAtLeast(3.5f)
                val rot = rng.nextFloat() * 360f
                canvas.save()
                canvas.translate(lx, ly)
                canvas.rotate(rot)
                paint.alpha = (alpha * (0.65f + 0.35f * rng.nextFloat())).toInt().coerceIn(1, 255)
                scratchPath.reset()
                scratchPath.moveTo(0f, -lr)
                scratchPath.quadTo(lr * 0.85f, 0f, 0f, lr)
                scratchPath.quadTo(-lr * 0.85f, 0f, 0f, -lr)
                scratchPath.close()
                canvas.drawPath(scratchPath, paint)
                canvas.restore()
            }

            BrushEngineType.RAINBOW_CHROMATIC -> {
                auxPaint.set(paint)
                auxPaint.shader = null
                auxPaint.maskFilter = null
                auxPaint.style = Paint.Style.FILL
                val hue = (currentDist * 0.9f) % 360f
                auxPaint.color = Color.HSVToColor(alpha, floatArrayOf(if (hue < 0f) hue + 360f else hue, 0.9f, 1f))
                canvas.drawCircle(x, y, radius, auxPaint)
            }

            BrushEngineType.HAIR_TAPERED -> {
                paint.shader = null
                paint.maskFilter = null
                paint.alpha = alpha
                val startTaperLen = (sizePx * 1.4f).coerceIn(8f, 38f)
                val u = (currentDist / startTaperLen).coerceIn(0f, 1f)
                val smooth = u * u * (3f - 2f * u)
                val taperedRadius = (radius * (0.05f + 0.95f * smooth)).coerceAtLeast(0.55f)
                canvas.drawCircle(x, y, taperedRadius, paint)
            }
        }
    }

    private fun drawFourPointStar(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint, scratchPath: Path) {
        val inner = r * 0.25f
        scratchPath.reset()
        scratchPath.moveTo(cx, cy - r)
        scratchPath.lineTo(cx + inner, cy - inner)
        scratchPath.lineTo(cx + r, cy)
        scratchPath.lineTo(cx + inner, cy + inner)
        scratchPath.lineTo(cx, cy + r)
        scratchPath.lineTo(cx - inner, cy + inner)
        scratchPath.lineTo(cx - r, cy)
        scratchPath.lineTo(cx - inner, cy - inner)
        scratchPath.close()
        canvas.drawPath(scratchPath, paint)
    }

    fun applySmudge(
        bitmap: Bitmap,
        from: PointF,
        to: PointF,
        sizePx: Float,
        strength: Float = 0.55f,
        selectionClipPath: Path? = null
    ) {
        if (bitmap.isRecycled) return
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return
        val clipRegion = selectionClipPath?.let { path ->
            val bounds = android.graphics.Region(0, 0, w, h)
            android.graphics.Region().apply { setPath(path, bounds) }
        }
        val radius = (sizePx / 2f).toInt().coerceIn(3, 48)
        val dist = hypot(to.x - from.x, to.y - from.y)
        val steps = (dist / (radius * 0.45f).coerceAtLeast(2f)).toInt().coerceIn(1, 16)
        val invRadius = 1f / radius.toFloat()

        for (s in 0 until steps) {
            val t0 = s.toFloat() / steps
            val t1 = (s + 1).toFloat() / steps
            val sx = (from.x + (to.x - from.x) * t0).roundToInt()
            val sy = (from.y + (to.y - from.y) * t0).roundToInt()
            val dx = (from.x + (to.x - from.x) * t1).roundToInt()
            val dy = (from.y + (to.y - from.y) * t1).roundToInt()

            val dstL = (dx - radius).coerceAtLeast(0)
            val dstT = (dy - radius).coerceAtLeast(0)
            val dstR = (dx + radius + 1).coerceAtMost(w)
            val dstB = (dy + radius + 1).coerceAtMost(h)
            val rw = dstR - dstL
            val rh = dstB - dstT
            if (rw <= 0 || rh <= 0) continue

            val minSrcX = (sx + (dstL - dx)).coerceIn(0, w - 1)
            val minSrcY = (sy + (dstT - dy)).coerceIn(0, h - 1)
            val maxSrcX = (sx + (dstR - 1 - dx)).coerceIn(0, w - 1)
            val maxSrcY = (sy + (dstB - 1 - dy)).coerceIn(0, h - 1)
            val sw = maxSrcX - minSrcX + 1
            val sh = maxSrcY - minSrcY + 1

            val srcPixels = IntArray(sw * sh)
            val dstPixels = IntArray(rw * rh)
            bitmap.getPixels(srcPixels, 0, sw, minSrcX, minSrcY, sw, sh)
            bitmap.getPixels(dstPixels, 0, rw, dstL, dstT, rw, rh)

            for (ry in 0 until rh) {
                val gy = dstT + ry
                val oy = gy - dy
                val sampleY = (sy + oy).coerceIn(minSrcY, maxSrcY) - minSrcY
                val srcRowOffset = sampleY * sw
                val dstRowOffset = ry * rw
                for (rx in 0 until rw) {
                    val gx = dstL + rx
                    if (clipRegion != null && !clipRegion.contains(gx, gy)) continue
                    val ox = gx - dx
                    val distNorm = hypot(ox.toFloat(), oy.toFloat()) * invRadius
                    if (distNorm <= 1f) {
                        val sampleX = (sx + ox).coerceIn(minSrcX, maxSrcX) - minSrcX
                        val idx = dstRowOffset + rx
                        val wBlend = strength * (1f - distNorm)
                        dstPixels[idx] = blendArgb(dstPixels[idx], srcPixels[srcRowOffset + sampleX], wBlend)
                    }
                }
            }
            bitmap.setPixels(dstPixels, 0, rw, dstL, dstT, rw, rh)
        }
    }

    fun applyLocalBlur(
        bitmap: Bitmap,
        center: PointF,
        sizePx: Float,
        selectionClipPath: Path? = null
    ) {
        if (bitmap.isRecycled) return
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return
        val clipRegion = selectionClipPath?.let { path ->
            val bounds = android.graphics.Region(0, 0, w, h)
            android.graphics.Region().apply { setPath(path, bounds) }
        }
        val radius = (sizePx / 2f).toInt().coerceIn(4, 38)
        val dstL = (center.x.roundToInt() - radius).coerceAtLeast(0)
        val dstT = (center.y.roundToInt() - radius).coerceAtLeast(0)
        val dstR = (center.x.roundToInt() + radius + 1).coerceAtMost(w)
        val dstB = (center.y.roundToInt() + radius + 1).coerceAtMost(h)
        val rw = dstR - dstL
        val rh = dstB - dstT
        if (rw <= 0 || rh <= 0) return

        val srcL = (dstL - 1).coerceAtLeast(0)
        val srcT = (dstT - 1).coerceAtLeast(0)
        val srcR = (dstR + 1).coerceAtMost(w)
        val srcB = (dstB + 1).coerceAtMost(h)
        val sw = srcR - srcL
        val sh = srcB - srcT

        val src = IntArray(sw * sh)
        val dst = IntArray(rw * rh)
        bitmap.getPixels(src, 0, sw, srcL, srcT, sw, sh)
        bitmap.getPixels(dst, 0, rw, dstL, dstT, rw, rh)

        for (ry in 0 until rh) {
            val gy = dstT + ry
            for (rx in 0 until rw) {
                val gx = dstL + rx
                if (clipRegion != null && !clipRegion.contains(gx, gy)) continue
                val distNorm = hypot((gx - center.x), (gy - center.y)) / radius
                if (distNorm > 1f) continue
                var aSum = 0
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (ky in -1..1) {
                    val sy = (gy + ky).coerceIn(srcT, srcB - 1) - srcT
                    val rowOff = sy * sw
                    for (kx in -1..1) {
                        val sx = (gx + kx).coerceIn(srcL, srcR - 1) - srcL
                        val p = src[rowOff + sx]
                        aSum += Color.alpha(p)
                        rSum += Color.red(p)
                        gSum += Color.green(p)
                        bSum += Color.blue(p)
                    }
                }
                dst[ry * rw + rx] = Color.argb(aSum / 9, rSum / 9, gSum / 9, bSum / 9)
            }
        }
        bitmap.setPixels(dst, 0, rw, dstL, dstT, rw, rh)
    }

    fun buildTrianglePath(start: PointF, end: PointF): Path {
        val topX = (start.x + end.x) / 2f
        val topY = minOf(start.y, end.y)
        val bottomY = maxOf(start.y, end.y)
        val leftX = minOf(start.x, end.x)
        val rightX = maxOf(start.x, end.x)
        return Path().apply {
            moveTo(topX, topY)
            lineTo(rightX, bottomY)
            lineTo(leftX, bottomY)
            close()
        }
    }

    fun buildStarPath(start: PointF, end: PointF): Path {
        val cx = (start.x + end.x) / 2f
        val cy = (start.y + end.y) / 2f
        val rx = (kotlin.math.abs(end.x - start.x) / 2f).coerceAtLeast(2f)
        val ry = (kotlin.math.abs(end.y - start.y) / 2f).coerceAtLeast(2f)
        val path = Path()
        val points = 10
        for (i in 0 until points) {
            val angle = -PI / 2.0 + i * PI / 5.0
            val factor = if (i % 2 == 0) 1f else 0.42f
            val px = cx + (cos(angle) * rx * factor).toFloat()
            val py = cy + (sin(angle) * ry * factor).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        return path
    }

    fun drawShape(
        bitmap: Bitmap,
        shapeType: ShapeAssistType,
        start: PointF,
        end: PointF,
        sizePx: Float,
        opacity: Float,
        colorInt: Int,
        filled: Boolean,
        alphaLock: Boolean
    ) {
        if (bitmap.isRecycled) return
        drawShapeOnCanvas(
            canvas = Canvas(bitmap),
            shapeType = shapeType,
            start = start,
            end = end,
            sizePx = sizePx,
            opacity = opacity,
            colorInt = colorInt,
            filled = filled,
            alphaLock = alphaLock
        )
    }

    fun drawShapeOnCanvas(
        canvas: Canvas,
        shapeType: ShapeAssistType,
        start: PointF,
        end: PointF,
        sizePx: Float,
        opacity: Float,
        colorInt: Int,
        filled: Boolean,
        alphaLock: Boolean
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInt
            alpha = (opacity * 255).toInt().coerceIn(1, 255)
            style = if (filled && shapeType != ShapeAssistType.LINE) Paint.Style.FILL else Paint.Style.STROKE
            strokeWidth = sizePx
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            if (alphaLock) xfermode = srcAtopXfermode
        }
        when (shapeType) {
            ShapeAssistType.LINE -> canvas.drawLine(start.x, start.y, end.x, end.y, paint)
            ShapeAssistType.RECTANGLE -> canvas.drawRect(
                minOf(start.x, end.x),
                minOf(start.y, end.y),
                maxOf(start.x, end.x),
                maxOf(start.y, end.y),
                paint
            )
            ShapeAssistType.CIRCLE -> {
                val rect = RectF(
                    minOf(start.x, end.x),
                    minOf(start.y, end.y),
                    maxOf(start.x, end.x),
                    maxOf(start.y, end.y)
                )
                canvas.drawOval(rect, paint)
            }
            ShapeAssistType.TRIANGLE -> canvas.drawPath(buildTrianglePath(start, end), paint)
            ShapeAssistType.STAR -> canvas.drawPath(buildStarPath(start, end), paint)
        }
    }

    fun drawLassoFill(
        targetBitmap: Bitmap,
        points: List<PointF>,
        opacity: Float,
        colorInt: Int,
        alphaLock: Boolean,
        selectionClipPath: Path?,
        rulers: List<RulerState>,
        isEraser: Boolean = false
    ) {
        if (targetBitmap.isRecycled || points.size < 3) return
        drawLassoFillOnCanvas(
            canvas = Canvas(targetBitmap),
            canvasWidth = targetBitmap.width,
            canvasHeight = targetBitmap.height,
            points = points,
            opacity = opacity,
            colorInt = colorInt,
            alphaLock = alphaLock,
            selectionClipPath = selectionClipPath,
            rulers = rulers,
            isEraser = isEraser
        )
    }

    fun drawLassoFillOnCanvas(
        canvas: Canvas,
        canvasWidth: Int,
        canvasHeight: Int,
        points: List<PointF>,
        opacity: Float,
        colorInt: Int,
        alphaLock: Boolean,
        selectionClipPath: Path?,
        rulers: List<RulerState>,
        isEraser: Boolean = false
    ) {
        if (points.size < 3) return
        if (selectionClipPath != null) {
            canvas.save()
            canvas.clipPath(selectionClipPath)
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            isDither = true
            style = Paint.Style.FILL
            if (isEraser) {
                color = Color.BLACK
                alpha = (opacity.coerceIn(0.02f, 1f) * 255f).toInt().coerceIn(1, 255)
                xfermode = dstOutXfermode
            } else {
                color = colorInt
                alpha = (opacity.coerceIn(0.02f, 1f) * 255f).toInt().coerceIn(1, 255)
                if (alphaLock) {
                    xfermode = srcAtopXfermode
                }
            }
        }

        val symCount = generateSymmetryTransformsForRulers(
            points[0],
            rulers,
            canvasWidth,
            canvasHeight
        ).size
        val branches: List<List<PointF>> = if (symCount <= 1) {
            listOf(points)
        } else {
            val perBranch = List(symCount) { ArrayList<PointF>(points.size) }
            for (pt in points) {
                val transformed = generateSymmetryTransformsForRulers(
                    pt,
                    rulers,
                    canvasWidth,
                    canvasHeight
                )
                for (b in 0 until minOf(symCount, transformed.size)) {
                    perBranch[b].add(transformed[b])
                }
            }
            perBranch
        }

        val fillPath = Path().apply { fillType = Path.FillType.WINDING }
        for (branch in branches) {
            if (branch.size < 3) continue
            fillPath.rewind()
            fillPath.moveTo(branch[0].x, branch[0].y)
            for (i in 1 until branch.size) {
                fillPath.lineTo(branch[i].x, branch[i].y)
            }
            fillPath.close()
            canvas.drawPath(fillPath, fillPaint)
        }

        if (selectionClipPath != null) {
            canvas.restore()
        }
    }

    fun drawMangaPanel(
        bitmap: Bitmap,
        start: PointF,
        end: PointF,
        borderWidth: Float,
        borderColor: Int,
        fillWhiteInside: Boolean
    ) {
        if (bitmap.isRecycled) return
        drawMangaPanelOnCanvas(
            canvas = Canvas(bitmap),
            start = start,
            end = end,
            borderWidth = borderWidth,
            borderColor = borderColor,
            fillWhiteInside = fillWhiteInside
        )
    }

    fun drawMangaPanelOnCanvas(
        canvas: Canvas,
        start: PointF,
        end: PointF,
        borderWidth: Float,
        borderColor: Int,
        fillWhiteInside: Boolean
    ) {
        val rect = RectF(
            minOf(start.x, end.x),
            minOf(start.y, end.y),
            maxOf(start.x, end.x),
            maxOf(start.y, end.y)
        )
        if (fillWhiteInside) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            canvas.drawRect(rect, fillPaint)
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = borderWidth.coerceAtLeast(3f)
            strokeJoin = Paint.Join.MITER
        }
        canvas.drawRect(rect, strokePaint)
    }

    fun drawTextOnLayer(
        bitmap: Bitmap,
        text: String,
        x: Float,
        y: Float,
        fontSizePx: Float,
        colorInt: Int,
        bold: Boolean,
        italic: Boolean,
        alphaLock: Boolean = false
    ) {
        if (bitmap.isRecycled || text.isBlank()) return
        drawTextOnCanvas(
            canvas = Canvas(bitmap),
            text = text,
            x = x,
            y = y,
            fontSizePx = fontSizePx,
            colorInt = colorInt,
            bold = bold,
            italic = italic,
            alphaLock = alphaLock
        )
    }

    fun drawTextOnCanvas(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        fontSizePx: Float,
        colorInt: Int,
        bold: Boolean,
        italic: Boolean,
        alphaLock: Boolean = false
    ) {
        if (text.isBlank()) return
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorInt
            textSize = fontSizePx.coerceAtLeast(16f)
            typeface = Typeface.create(Typeface.SANS_SERIF, style)
            textAlign = Paint.Align.CENTER
            if (alphaLock) xfermode = srcAtopXfermode
        }
        val lines = text.split("\n")
        val lineHeight = paint.fontSpacing
        val startY = y - ((lines.size - 1) * lineHeight) / 2f
        lines.forEachIndexed { i, line ->
            canvas.drawText(line, x, startY + i * lineHeight, paint)
        }
    }

    fun transformBitmap(
        source: Bitmap,
        direction: FlipDirection,
        keepOriginalSize: Boolean
    ): Bitmap {
        val w = source.width
        val h = source.height
        val swapsDimensions = !keepOriginalSize && (
            direction == FlipDirection.ROTATE_90_CW ||
                direction == FlipDirection.ROTATE_90_CCW ||
                direction == FlipDirection.DIAGONAL_MAIN ||
                direction == FlipDirection.DIAGONAL_ANTI
            )
        val outW = if (swapsDimensions) h else w
        val outH = if (swapsDimensions) w else h

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val matrix = Matrix()

        when (direction) {
            FlipDirection.HORIZONTAL -> {
                matrix.postScale(-1f, 1f, w / 2f, h / 2f)
            }
            FlipDirection.VERTICAL -> {
                matrix.postScale(1f, -1f, w / 2f, h / 2f)
            }
            FlipDirection.BOTH_180 -> {
                matrix.postScale(-1f, -1f, w / 2f, h / 2f)
            }
            FlipDirection.ROTATE_90_CW -> {
                matrix.postTranslate(-w / 2f, -h / 2f)
                matrix.postRotate(90f)
                matrix.postTranslate(outW / 2f, outH / 2f)
            }
            FlipDirection.ROTATE_90_CCW -> {
                matrix.postTranslate(-w / 2f, -h / 2f)
                matrix.postRotate(-90f)
                matrix.postTranslate(outW / 2f, outH / 2f)
            }
            FlipDirection.DIAGONAL_MAIN -> {
                // Reflection across main diagonal (x <-> y)
                matrix.postTranslate(-w / 2f, -h / 2f)
                matrix.postScale(-1f, 1f)
                matrix.postRotate(90f)
                matrix.postTranslate(outW / 2f, outH / 2f)
            }
            FlipDirection.DIAGONAL_ANTI -> {
                // Reflection across anti-diagonal
                matrix.postTranslate(-w / 2f, -h / 2f)
                matrix.postScale(-1f, 1f)
                matrix.postRotate(-90f)
                matrix.postTranslate(outW / 2f, outH / 2f)
            }
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return out
    }

    private fun blendArgb(dst: Int, src: Int, weight: Float): Int {
        val sa = Color.alpha(src)
        val da = Color.alpha(dst)
        val a = (da + (sa - da) * weight).toInt().coerceIn(0, 255)
        if (a == 0) return Color.TRANSPARENT
        val r = (Color.red(dst) + (Color.red(src) - Color.red(dst)) * weight).toInt().coerceIn(0, 255)
        val g = (Color.green(dst) + (Color.green(src) - Color.green(dst)) * weight).toInt().coerceIn(0, 255)
        val b = (Color.blue(dst) + (Color.blue(src) - Color.blue(dst)) * weight).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    fun computeTransformMatrix(
        srcWidth: Int,
        srcHeight: Int,
        boxWidth: Float,
        boxHeight: Float,
        canvasWidth: Int,
        canvasHeight: Int,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        rotationDeg: Float,
        flipH: Boolean,
        flipV: Boolean
    ): Matrix {
        val safeSrcW = srcWidth.coerceAtLeast(1).toFloat()
        val safeSrcH = srcHeight.coerceAtLeast(1).toFloat()
        val safeBoxW = if (boxWidth > 0f) boxWidth else safeSrcW
        val safeBoxH = if (boxHeight > 0f) boxHeight else safeSrcH
        val baseScaleX = safeBoxW / safeSrcW
        val baseScaleY = safeBoxH / safeSrcH
        val sx = if (flipH) -scale else scale
        val sy = if (flipV) -scale else scale

        return Matrix().apply {
            postTranslate(-safeSrcW / 2f, -safeSrcH / 2f)
            postScale(baseScaleX * sx, baseScaleY * sy)
            postRotate(rotationDeg)
            postTranslate(canvasWidth / 2f + offsetX, canvasHeight / 2f + offsetY)
        }
    }

    fun computeTransformCorners(
        boxWidth: Float,
        boxHeight: Float,
        canvasWidth: Int,
        canvasHeight: Int,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        rotationDeg: Float,
        flipH: Boolean,
        flipV: Boolean
    ): FloatArray {
        val hw = boxWidth / 2f
        val hh = boxHeight / 2f
        val pts = floatArrayOf(
            -hw, -hh,
            hw, -hh,
            hw, hh,
            -hw, hh
        )
        val matrix = Matrix().apply {
            postScale(if (flipH) -scale else scale, if (flipV) -scale else scale)
            postRotate(rotationDeg)
            postTranslate(canvasWidth / 2f + offsetX, canvasHeight / 2f + offsetY)
        }
        matrix.mapPoints(pts)
        return pts
    }

    fun drawTransformedBitmap(
        canvas: Canvas,
        source: Bitmap,
        boxWidth: Float,
        boxHeight: Float,
        canvasWidth: Int,
        canvasHeight: Int,
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        rotationDeg: Float,
        flipH: Boolean,
        flipV: Boolean,
        paint: Paint
    ) {
        if (source.isRecycled) return
        val matrix = computeTransformMatrix(
            srcWidth = source.width,
            srcHeight = source.height,
            boxWidth = boxWidth,
            boxHeight = boxHeight,
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
            offsetX = offsetX,
            offsetY = offsetY,
            scale = scale,
            rotationDeg = rotationDeg,
            flipH = flipH,
            flipV = flipV
        )
        canvas.drawBitmap(source, matrix, paint)
    }
}
