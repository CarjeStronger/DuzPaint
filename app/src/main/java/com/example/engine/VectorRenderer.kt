package com.example.engine

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.example.model.BrushEngineType
import com.example.model.CanvasLayer
import com.example.model.VectorElement
import com.example.model.buildPathFromPoints
import com.example.model.resolveBrushPreset
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Deterministic vector renderer that replays strokes, shapes, manga panels,
 * lasso fills, and text stamps directly onto any Android Canvas (live zoomed
 * screen viewport, layer bitmap, or high-resolution export target).
 */
object VectorRenderer {

    fun drawElement(
        canvas: Canvas,
        canvasWidth: Int,
        canvasHeight: Int,
        element: VectorElement
    ) {
        val clipSave = canvas.save()
        canvas.clipRect(0f, 0f, canvasWidth.toFloat(), canvasHeight.toFloat())
        when (element) {
            is VectorElement.BrushStroke -> drawBrushStroke(canvas, canvasWidth, canvasHeight, element)
            is VectorElement.Shape -> {
                if (element.rotationDeg != 0f) {
                    val cx = (element.start.x + element.end.x) / 2f
                    val cy = (element.start.y + element.end.y) / 2f
                    canvas.save()
                    canvas.rotate(element.rotationDeg, cx, cy)
                }
                BrushEngine.drawShapeOnCanvas(
                    canvas = canvas,
                    shapeType = element.shapeType,
                    start = element.start,
                    end = element.end,
                    sizePx = element.sizePx,
                    opacity = element.opacity,
                    colorInt = element.colorInt,
                    filled = element.filled,
                    alphaLock = element.alphaLock
                )
                if (element.rotationDeg != 0f) canvas.restore()
            }
            is VectorElement.MangaPanel -> {
                if (element.rotationDeg != 0f) {
                    val cx = (element.start.x + element.end.x) / 2f
                    val cy = (element.start.y + element.end.y) / 2f
                    canvas.save()
                    canvas.rotate(element.rotationDeg, cx, cy)
                }
                BrushEngine.drawMangaPanelOnCanvas(
                    canvas = canvas,
                    start = element.start,
                    end = element.end,
                    borderWidth = element.borderWidth,
                    borderColor = element.borderColor,
                    fillWhiteInside = false
                )
                if (element.rotationDeg != 0f) canvas.restore()
            }
            is VectorElement.LassoFill -> {
                val clipPath = buildPathFromPoints(element.selectionPoints)
                BrushEngine.drawLassoFillOnCanvas(
                    canvas = canvas,
                    canvasWidth = canvasWidth,
                    canvasHeight = canvasHeight,
                    points = element.points,
                    opacity = element.opacity,
                    colorInt = element.colorInt,
                    alphaLock = element.alphaLock,
                    selectionClipPath = clipPath,
                    rulers = element.rulers,
                    isEraser = element.isEraser
                )
            }
            is VectorElement.TextStamp -> {
                if (element.rotationDeg != 0f) {
                    canvas.save()
                    canvas.rotate(element.rotationDeg, element.x, element.y)
                }
                BrushEngine.drawTextOnCanvas(
                    canvas = canvas,
                    text = element.text,
                    x = element.x,
                    y = element.y,
                    fontSizePx = element.sizePx,
                    colorInt = element.colorInt,
                    bold = element.bold,
                    italic = element.italic,
                    alphaLock = element.alphaLock
                )
                if (element.rotationDeg != 0f) canvas.restore()
            }
        }
        canvas.restoreToCount(clipSave)
    }

    fun drawBrushStroke(
        canvas: Canvas,
        canvasWidth: Int,
        canvasHeight: Int,
        stroke: VectorElement.BrushStroke
    ) {
        val points = stroke.points
        if (points.isEmpty()) return
        val brush = stroke.resolveBrushPreset()
        val clipPath = buildPathFromPoints(stroke.selectionPoints)

        when (brush.engineType) {
            BrushEngineType.HAIR_TAPERED -> {
                BrushEngine.drawDoubleTaperedHairStrokeOnCanvas(
                    canvas = canvas,
                    canvasWidth = canvasWidth,
                    canvasHeight = canvasHeight,
                    points = points,
                    sizePx = stroke.sizePx,
                    opacity = stroke.opacity,
                    colorInt = stroke.colorInt,
                    alphaLock = stroke.alphaLock,
                    selectionClipPath = clipPath,
                    rulers = stroke.rulers,
                    isEraser = stroke.isEraser,
                    exactGeometry = stroke.rulerSnapped
                )
            }
            BrushEngineType.SOFT_AIRBRUSH -> {
                BrushEngine.drawUniformAirbrushStrokeOnCanvas(
                    canvas = canvas,
                    canvasWidth = canvasWidth,
                    canvasHeight = canvasHeight,
                    points = points,
                    sizePx = stroke.sizePx,
                    opacity = stroke.opacity,
                    colorInt = stroke.colorInt,
                    alphaLock = stroke.alphaLock,
                    selectionClipPath = clipPath,
                    rulers = stroke.rulers,
                    isEraser = stroke.isEraser,
                    exactGeometry = stroke.rulerSnapped
                )
            }
            BrushEngineType.SOLID_ROUND,
            BrushEngineType.NEON_GLOW,
            BrushEngineType.OUTLINE_STROKE -> {
                BrushEngine.drawSmoothVectorPathStrokeOnCanvas(
                    canvas = canvas,
                    canvasWidth = canvasWidth,
                    canvasHeight = canvasHeight,
                    points = points,
                    brush = brush,
                    sizePx = stroke.sizePx,
                    opacity = stroke.opacity,
                    colorInt = stroke.colorInt,
                    isEraser = stroke.isEraser,
                    alphaLock = stroke.alphaLock,
                    selectionClipPath = clipPath,
                    rulers = stroke.rulers,
                    exactGeometry = stroke.rulerSnapped,
                    outlineColorInt = stroke.outlineColorInt,
                    outlineWidthRatio = stroke.outlineWidthRatio
                )
            }
            else -> {
                val rng = Random(stroke.seed)
                if (points.size == 1) {
                    BrushEngine.drawStrokeSegmentOnCanvas(
                        canvas = canvas,
                        canvasWidth = canvasWidth,
                        canvasHeight = canvasHeight,
                        from = points[0],
                        to = points[0],
                        brush = brush,
                        sizePx = stroke.sizePx,
                        opacity = stroke.opacity,
                        colorInt = stroke.colorInt,
                        isEraser = stroke.isEraser,
                        alphaLock = stroke.alphaLock,
                        selectionClipPath = clipPath,
                        rulers = stroke.rulers,
                        strokeDistanceSoFar = 0f,
                        fadeInEnabled = stroke.fadeInEnabled,
                        fallbackAngleRad = stroke.fallbackAngleRad ?: 0f,
                        rng = rng
                    )
                    return
                }
                var distSoFar = 0f
                var lastAngle = stroke.fallbackAngleRad
                for (i in 0 until points.lastIndex) {
                    val p0 = points[i]
                    val p1 = points[i + 1]
                    val dx = p1.x - p0.x
                    val dy = p1.y - p0.y
                    if (hypot(dx, dy) >= 0.5f) {
                        lastAngle = atan2(dy, dx)
                    }
                    distSoFar = BrushEngine.drawStrokeSegmentOnCanvas(
                        canvas = canvas,
                        canvasWidth = canvasWidth,
                        canvasHeight = canvasHeight,
                        from = p0,
                        to = p1,
                        brush = brush,
                        sizePx = stroke.sizePx,
                        opacity = stroke.opacity,
                        colorInt = stroke.colorInt,
                        isEraser = stroke.isEraser,
                        alphaLock = stroke.alphaLock,
                        selectionClipPath = clipPath,
                        rulers = stroke.rulers,
                        strokeDistanceSoFar = distSoFar,
                        fadeInEnabled = stroke.fadeInEnabled,
                        fallbackAngleRad = lastAngle,
                        rng = rng
                    )
                }
            }
        }
    }

    /**
     * Draws a layer's optional raster base plus all vector elements (and optional in-progress stroke)
     * inside an isolated layer buffer so opacity, blend modes, alpha lock, and erasers compose cleanly.
     */
    fun drawLayerVectors(
        canvas: Canvas,
        layer: CanvasLayer,
        canvasWidth: Int,
        canvasHeight: Int,
        paint: Paint,
        visibleWorldBounds: RectF? = null,
        activeStroke: VectorElement.BrushStroke? = null
    ) {
        val cullBounds = visibleWorldBounds ?: RectF(0f, 0f, canvasWidth.toFloat(), canvasHeight.toFloat())
        val saveBounds = RectF(
            cullBounds.left.coerceIn(0f, canvasWidth.toFloat()),
            cullBounds.top.coerceIn(0f, canvasHeight.toFloat()),
            cullBounds.right.coerceIn(0f, canvasWidth.toFloat()),
            cullBounds.bottom.coerceIn(0f, canvasHeight.toFloat())
        )
        if (saveBounds.width() <= 0f || saveBounds.height() <= 0f) return

        val layerSave = canvas.saveLayer(saveBounds, paint)
        canvas.clipRect(0f, 0f, canvasWidth.toFloat(), canvasHeight.toFloat())
        val base = layer.vectorBaseBitmap
        if (base != null && !base.isRecycled) {
            canvas.drawBitmap(base, 0f, 0f, null)
        } else if (layer.vectorElements.isEmpty() && !layer.bitmap.isRecycled) {
            canvas.drawBitmap(layer.bitmap, 0f, 0f, null)
        }
        val elements = layer.vectorElements
        for (i in elements.indices) {
            val el = elements[i]
            if (visibleWorldBounds == null || RectF.intersects(el.computeBounds(canvasWidth, canvasHeight), visibleWorldBounds)) {
                drawElement(canvas, canvasWidth, canvasHeight, el)
            }
        }
        if (activeStroke != null) {
            drawBrushStroke(canvas, canvasWidth, canvasHeight, activeStroke)
        }
        canvas.restoreToCount(layerSave)
    }

    /**
     * Rebuilds a layer's raster bitmap directly from its base raster + vector elements.
     */
    fun rebuildLayerBitmap(layer: CanvasLayer, width: Int, height: Int) {
        if (layer.bitmap.isRecycled) return
        val canvas = Canvas(layer.bitmap)
        canvas.drawColor(android.graphics.Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
        val base = layer.vectorBaseBitmap
        if (base != null && !base.isRecycled) {
            canvas.drawBitmap(base, 0f, 0f, null)
        }
        for (el in layer.vectorElements) {
            drawElement(canvas, width, height, el)
        }
    }
}
