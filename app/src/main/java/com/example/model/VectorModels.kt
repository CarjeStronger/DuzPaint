package com.example.model

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Region
import com.example.engine.RulerState
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

sealed class VectorElement {
    abstract val id: String
    abstract fun computeBounds(canvasWidth: Int, canvasHeight: Int): RectF

    data class BrushStroke(
        override val id: String = UUID.randomUUID().toString(),
        val points: List<PointF>,
        val brushId: String,
        val sizePx: Float,
        val opacity: Float,
        val colorInt: Int,
        val isEraser: Boolean = false,
        val alphaLock: Boolean = false,
        val selectionPoints: List<PointF>? = null,
        val rulers: List<RulerState> = emptyList(),
        val fadeInEnabled: Boolean = false,
        val seed: Long = 0L,
        val fallbackAngleRad: Float? = null,
        val hardnessOverride: Float? = null,
        val spacingOverride: Float? = null,
        val engineTypeOverride: BrushEngineType? = null,
        val defaultOpacityOverride: Float? = null,
        val taperStartOverride: Float? = null,
        val scatterOverride: Float? = null,
        val rulerSnapped: Boolean = false,
        val outlineColorInt: Int = android.graphics.Color.BLACK,
        val outlineWidthRatio: Float = 0.28f
    ) : VectorElement() {
        @Transient
        private var cachedBounds: RectF? = null

        override fun computeBounds(canvasWidth: Int, canvasHeight: Int): RectF {
            cachedBounds?.let { return it }
            if (points.isEmpty()) return RectF(0f, 0f, 0f, 0f).also { cachedBounds = it }
            val hasSym = rulers.any { it.isSymmetryGuide }
            if (hasSym) {
                return RectF(0f, 0f, canvasWidth.toFloat(), canvasHeight.toFloat()).also { cachedBounds = it }
            }
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (pt in points) {
                if (pt.x < minX) minX = pt.x
                if (pt.y < minY) minY = pt.y
                if (pt.x > maxX) maxX = pt.x
                if (pt.y > maxY) maxY = pt.y
            }
            val isOutline = engineTypeOverride == BrushEngineType.OUTLINE_STROKE || brushId == "outline_border"
            val outlinePad = if (isOutline) sizePx * outlineWidthRatio.coerceAtLeast(0.05f) else 0f
            val pad = (sizePx * 2.2f + outlinePad).coerceAtLeast(16f)
            return RectF(minX - pad, minY - pad, maxX + pad, maxY + pad).also { cachedBounds = it }
        }
    }

    data class Shape(
        override val id: String = UUID.randomUUID().toString(),
        val shapeType: ShapeAssistType,
        val start: PointF,
        val end: PointF,
        val sizePx: Float,
        val opacity: Float,
        val colorInt: Int,
        val filled: Boolean,
        val alphaLock: Boolean = false,
        val rotationDeg: Float = 0f
    ) : VectorElement() {
        override fun computeBounds(canvasWidth: Int, canvasHeight: Int): RectF {
            val pad = sizePx.coerceAtLeast(8f)
            return RectF(
                minOf(start.x, end.x) - pad,
                minOf(start.y, end.y) - pad,
                maxOf(start.x, end.x) + pad,
                maxOf(start.y, end.y) + pad
            )
        }
    }

    data class MangaPanel(
        override val id: String = UUID.randomUUID().toString(),
        val start: PointF,
        val end: PointF,
        val borderWidth: Float,
        val borderColor: Int,
        val rotationDeg: Float = 0f
    ) : VectorElement() {
        override fun computeBounds(canvasWidth: Int, canvasHeight: Int): RectF {
            val pad = borderWidth.coerceAtLeast(8f)
            return RectF(
                minOf(start.x, end.x) - pad,
                minOf(start.y, end.y) - pad,
                maxOf(start.x, end.x) + pad,
                maxOf(start.y, end.y) + pad
            )
        }
    }

    data class LassoFill(
        override val id: String = UUID.randomUUID().toString(),
        val points: List<PointF>,
        val opacity: Float,
        val colorInt: Int,
        val alphaLock: Boolean = false,
        val selectionPoints: List<PointF>? = null,
        val rulers: List<RulerState> = emptyList(),
        val isEraser: Boolean = false
    ) : VectorElement() {
        @Transient
        private var cachedBounds: RectF? = null

        override fun computeBounds(canvasWidth: Int, canvasHeight: Int): RectF {
            cachedBounds?.let { return it }
            if (points.isEmpty()) return RectF(0f, 0f, 0f, 0f).also { cachedBounds = it }
            if (rulers.any { it.isSymmetryGuide }) {
                return RectF(0f, 0f, canvasWidth.toFloat(), canvasHeight.toFloat()).also { cachedBounds = it }
            }
            var minX = Float.POSITIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (pt in points) {
                if (pt.x < minX) minX = pt.x
                if (pt.y < minY) minY = pt.y
                if (pt.x > maxX) maxX = pt.x
                if (pt.y > maxY) maxY = pt.y
            }
            val pad = 4f
            return RectF(minX - pad, minY - pad, maxX + pad, maxY + pad).also { cachedBounds = it }
        }
    }

    data class TextStamp(
        override val id: String = UUID.randomUUID().toString(),
        val text: String,
        val x: Float,
        val y: Float,
        val sizePx: Float,
        val colorInt: Int,
        val bold: Boolean,
        val italic: Boolean,
        val alphaLock: Boolean = false,
        val rotationDeg: Float = 0f
    ) : VectorElement() {
        override fun computeBounds(canvasWidth: Int, canvasHeight: Int): RectF {
            val estWidth = (text.length * sizePx * 0.75f).coerceAtLeast(sizePx * 2f)
            return RectF(x - 16f, y - sizePx * 1.4f, x + estWidth + 16f, y + sizePx * 0.6f)
        }
    }
}

fun VectorElement.BrushStroke.resolveBrushPreset(): BrushPreset {
    val base = BrushCatalog.allBrushes.firstOrNull { it.id == brushId }
        ?: BrushCatalog.allBrushes.first()
    return base.copy(
        engineType = engineTypeOverride ?: base.engineType,
        hardness = hardnessOverride ?: base.hardness,
        spacing = spacingOverride ?: base.spacing,
        defaultOpacity = defaultOpacityOverride ?: base.defaultOpacity,
        taperStart = taperStartOverride ?: base.taperStart,
        scatter = scatterOverride ?: base.scatter
    )
}

fun buildPathFromPoints(points: List<PointF>?): Path? {
    if (points == null || points.size < 3) return null
    return Path().apply {
        fillType = Path.FillType.WINDING
        moveTo(points[0].x, points[0].y)
        for (i in 1 until points.size) {
            lineTo(points[i].x, points[i].y)
        }
        close()
    }
}

fun samplePathToPolygon(path: Path?, maxPoints: Int = 600): List<PointF>? {
    if (path == null || path.isEmpty) return null
    val pm = android.graphics.PathMeasure(path, false)
    val pts = ArrayList<PointF>()
    val pos = FloatArray(2)
    do {
        val len = pm.length
        if (len <= 0f) continue
        val stepCount = (len / 3f).toInt().coerceIn(8, maxPoints)
        for (i in 0 until stepCount) {
            val d = len * (i.toFloat() / stepCount.toFloat())
            if (pm.getPosTan(d, pos, null)) {
                pts.add(PointF(pos[0], pos[1]))
            }
        }
    } while (pm.nextContour() && pts.size < maxPoints * 2)
    return if (pts.size >= 3) pts else null
}

enum class SelectionContainment { INSIDE, OUTSIDE, PARTIAL }

fun classifyElementAgainstSelection(
    element: VectorElement,
    selectionPath: Path,
    canvasWidth: Int,
    canvasHeight: Int
): SelectionContainment {
    val clipRegion = Region(0, 0, canvasWidth.coerceAtLeast(1), canvasHeight.coerceAtLeast(1))
    val selRegion = Region()
    selRegion.setPath(selectionPath, clipRegion)
    val ptsToCheck: List<PointF> = when (element) {
        is VectorElement.BrushStroke -> element.points
        is VectorElement.LassoFill -> element.points
        else -> {
            val b = element.computeBounds(canvasWidth, canvasHeight)
            listOf(
                PointF(b.left, b.top),
                PointF(b.right, b.top),
                PointF(b.right, b.bottom),
                PointF(b.left, b.bottom),
                PointF(b.centerX(), b.centerY())
            )
        }
    }
    if (ptsToCheck.isEmpty()) return SelectionContainment.OUTSIDE
    var anyIn = false
    var anyOut = false
    for (pt in ptsToCheck) {
        if (selRegion.contains(pt.x.toInt(), pt.y.toInt())) {
            anyIn = true
        } else {
            anyOut = true
        }
        if (anyIn && anyOut) return SelectionContainment.PARTIAL
    }
    return if (anyIn) SelectionContainment.INSIDE else SelectionContainment.OUTSIDE
}

private fun normalizeAngleDegrees(deg: Float): Float {
    var a = deg % 360f
    if (a > 180f) a -= 360f
    if (a <= -180f) a += 360f
    return a
}

fun transformVectorElement(
    element: VectorElement,
    matrix: Matrix,
    scale: Float,
    rotationDeg: Float,
    flipH: Boolean,
    flipV: Boolean
): VectorElement {
    val ptBuf = FloatArray(2)
    fun mapPt(pt: PointF): PointF {
        ptBuf[0] = pt.x
        ptBuf[1] = pt.y
        matrix.mapPoints(ptBuf)
        return PointF(ptBuf[0], ptBuf[1])
    }
    fun mapAngleRad(angleRad: Float): Float {
        ptBuf[0] = cos(angleRad)
        ptBuf[1] = sin(angleRad)
        matrix.mapVectors(ptBuf)
        return atan2(ptBuf[1], ptBuf[0])
    }
    fun mapRuler(ruler: RulerState): RulerState {
        val newCenter = mapPt(PointF(ruler.centerX, ruler.centerY))
        val newAngleRad = mapAngleRad(Math.toRadians(ruler.angleDegrees.toDouble()).toFloat())
        return ruler.copy(
            centerX = newCenter.x,
            centerY = newCenter.y,
            angleDegrees = normalizeAngleDegrees(Math.toDegrees(newAngleRad.toDouble()).toFloat()),
            radius = (ruler.radius * scale).coerceAtLeast(1f)
        )
    }
    val flippedParity = flipH xor flipV
    return when (element) {
        is VectorElement.BrushStroke -> element.copy(
            points = element.points.map(::mapPt),
            sizePx = (element.sizePx * scale).coerceAtLeast(0.5f),
            selectionPoints = element.selectionPoints?.map(::mapPt),
            rulers = element.rulers.map(::mapRuler),
            fallbackAngleRad = element.fallbackAngleRad?.let(::mapAngleRad)
        )
        is VectorElement.LassoFill -> element.copy(
            points = element.points.map(::mapPt),
            selectionPoints = element.selectionPoints?.map(::mapPt),
            rulers = element.rulers.map(::mapRuler)
        )
        is VectorElement.Shape -> {
            if (element.shapeType == ShapeAssistType.LINE) {
                element.copy(
                    start = mapPt(element.start),
                    end = mapPt(element.end),
                    sizePx = (element.sizePx * scale).coerceAtLeast(0.5f),
                    rotationDeg = 0f
                )
            } else {
                val oldCenter = PointF(
                    (element.start.x + element.end.x) / 2f,
                    (element.start.y + element.end.y) / 2f
                )
                val newCenter = mapPt(oldCenter)
                val nhw = (abs(element.end.x - element.start.x) / 2f) * scale
                val nhh = (abs(element.end.y - element.start.y) / 2f) * scale
                val nextRot = normalizeAngleDegrees(
                    (if (flippedParity) -element.rotationDeg else element.rotationDeg) + rotationDeg
                )
                element.copy(
                    start = PointF(newCenter.x - nhw, newCenter.y - nhh),
                    end = PointF(newCenter.x + nhw, newCenter.y + nhh),
                    sizePx = (element.sizePx * scale).coerceAtLeast(0.5f),
                    rotationDeg = nextRot
                )
            }
        }
        is VectorElement.MangaPanel -> {
            val oldCenter = PointF(
                (element.start.x + element.end.x) / 2f,
                (element.start.y + element.end.y) / 2f
            )
            val newCenter = mapPt(oldCenter)
            val nhw = (abs(element.end.x - element.start.x) / 2f) * scale
            val nhh = (abs(element.end.y - element.start.y) / 2f) * scale
            val nextRot = normalizeAngleDegrees(
                (if (flippedParity) -element.rotationDeg else element.rotationDeg) + rotationDeg
            )
            element.copy(
                start = PointF(newCenter.x - nhw, newCenter.y - nhh),
                end = PointF(newCenter.x + nhw, newCenter.y + nhh),
                borderWidth = (element.borderWidth * scale).coerceAtLeast(0.5f),
                rotationDeg = nextRot
            )
        }
        is VectorElement.TextStamp -> {
            val newPos = mapPt(PointF(element.x, element.y))
            val nextRot = normalizeAngleDegrees(
                (if (flippedParity) -element.rotationDeg else element.rotationDeg) + rotationDeg
            )
            element.copy(
                x = newPos.x,
                y = newPos.y,
                sizePx = (element.sizePx * scale).coerceAtLeast(4f),
                rotationDeg = nextRot
            )
        }
    }
}

fun transformVectorElements(
    elements: List<VectorElement>,
    matrix: Matrix,
    scale: Float,
    rotationDeg: Float,
    flipH: Boolean,
    flipV: Boolean
): List<VectorElement> = elements.map { el ->
    transformVectorElement(el, matrix, scale, rotationDeg, flipH, flipV)
}

object VectorJsonCodec {
    fun encode(elements: List<VectorElement>): String {
        val arr = JSONArray()
        for (el in elements) {
            val obj = JSONObject()
            obj.put("id", el.id)
            when (el) {
                is VectorElement.BrushStroke -> {
                    obj.put("type", "stroke")
                    obj.put("brushId", el.brushId)
                    obj.put("sizePx", el.sizePx.toDouble())
                    obj.put("opacity", el.opacity.toDouble())
                    obj.put("colorInt", el.colorInt)
                    obj.put("isEraser", el.isEraser)
                    obj.put("alphaLock", el.alphaLock)
                    obj.put("fadeInEnabled", el.fadeInEnabled)
                    obj.put("seed", el.seed)
                    el.fallbackAngleRad?.let { obj.put("fallbackAngleRad", it.toDouble()) }
                    el.engineTypeOverride?.let { obj.put("engineType", it.name) }
                    el.hardnessOverride?.let { obj.put("hardness", it.toDouble()) }
                    el.spacingOverride?.let { obj.put("spacing", it.toDouble()) }
                    el.defaultOpacityOverride?.let { obj.put("defaultOpacity", it.toDouble()) }
                    el.taperStartOverride?.let { obj.put("taperStart", it.toDouble()) }
                    el.scatterOverride?.let { obj.put("scatter", it.toDouble()) }
                    if (el.rulerSnapped) obj.put("rulerSnapped", true)
                    val isOutline = el.engineTypeOverride == BrushEngineType.OUTLINE_STROKE || el.brushId == "outline_border"
                    if (isOutline || el.outlineColorInt != android.graphics.Color.BLACK) {
                        obj.put("outlineColorInt", el.outlineColorInt)
                    }
                    if (isOutline || kotlin.math.abs(el.outlineWidthRatio - 0.28f) > 0.001f) {
                        obj.put("outlineWidthRatio", el.outlineWidthRatio.toDouble())
                    }
                    obj.put("points", encodePoints(el.points))
                    el.selectionPoints?.let { obj.put("selection", encodePoints(it)) }
                    if (el.rulers.isNotEmpty()) obj.put("rulers", encodeRulers(el.rulers))
                }
                is VectorElement.Shape -> {
                    obj.put("type", "shape")
                    obj.put("shapeType", el.shapeType.name)
                    obj.put("sx", el.start.x.toDouble())
                    obj.put("sy", el.start.y.toDouble())
                    obj.put("ex", el.end.x.toDouble())
                    obj.put("ey", el.end.y.toDouble())
                    obj.put("sizePx", el.sizePx.toDouble())
                    obj.put("opacity", el.opacity.toDouble())
                    obj.put("colorInt", el.colorInt)
                    obj.put("filled", el.filled)
                    obj.put("alphaLock", el.alphaLock)
                    if (el.rotationDeg != 0f) obj.put("rotationDeg", el.rotationDeg.toDouble())
                }
                is VectorElement.MangaPanel -> {
                    obj.put("type", "manga")
                    obj.put("sx", el.start.x.toDouble())
                    obj.put("sy", el.start.y.toDouble())
                    obj.put("ex", el.end.x.toDouble())
                    obj.put("ey", el.end.y.toDouble())
                    obj.put("borderWidth", el.borderWidth.toDouble())
                    obj.put("borderColor", el.borderColor)
                    if (el.rotationDeg != 0f) obj.put("rotationDeg", el.rotationDeg.toDouble())
                }
                is VectorElement.LassoFill -> {
                    obj.put("type", "lasso")
                    obj.put("opacity", el.opacity.toDouble())
                    obj.put("colorInt", el.colorInt)
                    obj.put("alphaLock", el.alphaLock)
                    obj.put("isEraser", el.isEraser)
                    obj.put("points", encodePoints(el.points))
                    el.selectionPoints?.let { obj.put("selection", encodePoints(it)) }
                    if (el.rulers.isNotEmpty()) obj.put("rulers", encodeRulers(el.rulers))
                }
                is VectorElement.TextStamp -> {
                    obj.put("type", "text")
                    obj.put("text", el.text)
                    obj.put("x", el.x.toDouble())
                    obj.put("y", el.y.toDouble())
                    obj.put("sizePx", el.sizePx.toDouble())
                    obj.put("colorInt", el.colorInt)
                    obj.put("bold", el.bold)
                    obj.put("italic", el.italic)
                    obj.put("alphaLock", el.alphaLock)
                    if (el.rotationDeg != 0f) obj.put("rotationDeg", el.rotationDeg.toDouble())
                }
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decode(raw: String): List<VectorElement> = runCatching {
        if (raw.isBlank()) return emptyList()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                when (obj.optString("type")) {
                    "stroke" -> {
                        val pts = decodePoints(obj.optJSONArray("points"))
                        if (pts.isEmpty()) continue
                        val engineOverride = obj.optString("engineType", "").takeIf { it.isNotEmpty() }?.let {
                            runCatching { BrushEngineType.valueOf(it) }.getOrNull()
                        }
                        add(
                            VectorElement.BrushStroke(
                                id = id,
                                points = pts,
                                brushId = obj.optString("brushId", BrushCatalog.allBrushes.first().id),
                                sizePx = obj.optDouble("sizePx", 16.0).toFloat(),
                                opacity = obj.optDouble("opacity", 1.0).toFloat(),
                                colorInt = obj.optInt("colorInt", android.graphics.Color.BLACK),
                                isEraser = obj.optBoolean("isEraser", false),
                                alphaLock = obj.optBoolean("alphaLock", false),
                                selectionPoints = decodePoints(obj.optJSONArray("selection")).takeIf { it.size >= 3 },
                                rulers = decodeRulers(obj.optJSONArray("rulers")),
                                fadeInEnabled = obj.optBoolean("fadeInEnabled", false),
                                seed = obj.optLong("seed", 0L),
                                fallbackAngleRad = if (obj.has("fallbackAngleRad")) obj.optDouble("fallbackAngleRad").toFloat() else null,
                                engineTypeOverride = engineOverride,
                                hardnessOverride = if (obj.has("hardness")) obj.optDouble("hardness").toFloat() else null,
                                spacingOverride = if (obj.has("spacing")) obj.optDouble("spacing").toFloat() else null,
                                defaultOpacityOverride = if (obj.has("defaultOpacity")) obj.optDouble("defaultOpacity").toFloat() else null,
                                taperStartOverride = if (obj.has("taperStart")) obj.optDouble("taperStart").toFloat() else null,
                                scatterOverride = if (obj.has("scatter")) obj.optDouble("scatter").toFloat() else null,
                                rulerSnapped = obj.optBoolean("rulerSnapped", false),
                                outlineColorInt = obj.optInt("outlineColorInt", android.graphics.Color.BLACK),
                                outlineWidthRatio = obj.optDouble("outlineWidthRatio", 0.28).toFloat().coerceIn(0.05f, 1.5f)
                            )
                        )
                    }
                    "shape" -> {
                        val shapeType = runCatching {
                            ShapeAssistType.valueOf(obj.optString("shapeType", ShapeAssistType.RECTANGLE.name))
                        }.getOrDefault(ShapeAssistType.RECTANGLE)
                        add(
                            VectorElement.Shape(
                                id = id,
                                shapeType = shapeType,
                                start = PointF(obj.optDouble("sx").toFloat(), obj.optDouble("sy").toFloat()),
                                end = PointF(obj.optDouble("ex").toFloat(), obj.optDouble("ey").toFloat()),
                                sizePx = obj.optDouble("sizePx", 8.0).toFloat(),
                                opacity = obj.optDouble("opacity", 1.0).toFloat(),
                                colorInt = obj.optInt("colorInt", android.graphics.Color.BLACK),
                                filled = obj.optBoolean("filled", false),
                                alphaLock = obj.optBoolean("alphaLock", false),
                                rotationDeg = obj.optDouble("rotationDeg", 0.0).toFloat()
                            )
                        )
                    }
                    "manga" -> {
                        add(
                            VectorElement.MangaPanel(
                                id = id,
                                start = PointF(obj.optDouble("sx").toFloat(), obj.optDouble("sy").toFloat()),
                                end = PointF(obj.optDouble("ex").toFloat(), obj.optDouble("ey").toFloat()),
                                borderWidth = obj.optDouble("borderWidth", 6.0).toFloat(),
                                borderColor = obj.optInt("borderColor", android.graphics.Color.BLACK),
                                rotationDeg = obj.optDouble("rotationDeg", 0.0).toFloat()
                            )
                        )
                    }
                    "lasso" -> {
                        val pts = decodePoints(obj.optJSONArray("points"))
                        if (pts.size < 3) continue
                        add(
                            VectorElement.LassoFill(
                                id = id,
                                points = pts,
                                opacity = obj.optDouble("opacity", 1.0).toFloat(),
                                colorInt = obj.optInt("colorInt", android.graphics.Color.BLACK),
                                alphaLock = obj.optBoolean("alphaLock", false),
                                selectionPoints = decodePoints(obj.optJSONArray("selection")).takeIf { it.size >= 3 },
                                rulers = decodeRulers(obj.optJSONArray("rulers")),
                                isEraser = obj.optBoolean("isEraser", false)
                            )
                        )
                    }
                    "text" -> {
                        add(
                            VectorElement.TextStamp(
                                id = id,
                                text = obj.optString("text", ""),
                                x = obj.optDouble("x").toFloat(),
                                y = obj.optDouble("y").toFloat(),
                                sizePx = obj.optDouble("sizePx", 32.0).toFloat(),
                                colorInt = obj.optInt("colorInt", android.graphics.Color.BLACK),
                                bold = obj.optBoolean("bold", false),
                                italic = obj.optBoolean("italic", false),
                                alphaLock = obj.optBoolean("alphaLock", false),
                                rotationDeg = obj.optDouble("rotationDeg", 0.0).toFloat()
                            )
                        )
                    }
                }
            }
        }
    }.getOrElse { emptyList() }

    private fun encodePoints(points: List<PointF>): JSONArray {
        val arr = JSONArray()
        for (p in points) {
            arr.put(p.x.toDouble())
            arr.put(p.y.toDouble())
        }
        return arr
    }

    private fun decodePoints(arr: JSONArray?): List<PointF> {
        if (arr == null || arr.length() < 2) return emptyList()
        val count = arr.length() / 2
        return List(count) { i ->
            PointF(arr.optDouble(i * 2).toFloat(), arr.optDouble(i * 2 + 1).toFloat())
        }
    }

    private fun encodeRulers(rulers: List<RulerState>): JSONArray {
        val arr = JSONArray()
        for (r in rulers) {
            if (!r.isSymmetryGuide) continue
            arr.put(
                JSONObject().apply {
                    put("mode", r.mode.name)
                    put("cx", r.centerX.toDouble())
                    put("cy", r.centerY.toDouble())
                    put("angle", r.angleDegrees.toDouble())
                    put("radius", r.radius.toDouble())
                    put("k", r.kaleidoscopeSegments)
                }
            )
        }
        return arr
    }

    private fun decodeRulers(arr: JSONArray?): List<RulerState> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mode = runCatching { RulerMode.valueOf(obj.optString("mode")) }.getOrNull() ?: continue
                add(
                    RulerState(
                        mode = mode,
                        centerX = obj.optDouble("cx", 512.0).toFloat(),
                        centerY = obj.optDouble("cy", 512.0).toFloat(),
                        angleDegrees = obj.optDouble("angle", 0.0).toFloat(),
                        radius = obj.optDouble("radius", 240.0).toFloat(),
                        kaleidoscopeSegments = obj.optInt("k", 6)
                    )
                )
            }
        }
    }
}
