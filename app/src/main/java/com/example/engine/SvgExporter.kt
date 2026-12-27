package com.example.engine

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.util.Base64
import com.example.model.BrushEngineType
import com.example.model.CanvasBackgroundStyle
import com.example.model.CanvasLayer
import com.example.model.LayerBlendMode
import com.example.model.LayerFolder
import com.example.model.ShapeAssistType
import com.example.model.VectorElement
import com.example.model.resolveBrushPreset
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Exports a DuzPaint project (layers, folders, blend modes, vector strokes,
 * shapes, manga panels, lasso fill/erase, text stamps, and optional raster bases)
 * as standards-compliant scalable SVG 1.1 markup.
 */
object SvgExporter {

    fun exportToSvg(
        layers: List<CanvasLayer>,
        width: Int,
        height: Int,
        backgroundStyle: CanvasBackgroundStyle,
        includeBackground: Boolean = true,
        folders: List<LayerFolder> = emptyList(),
        title: String = "DuzPaint"
    ): String {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        val folderById = folders.associateBy { it.id }

        val defs = StringBuilder()
        val body = StringBuilder()
        var defCounter = 0
        fun nextId(prefix: String): String = "${prefix}_${defCounter++}"

        if (includeBackground && backgroundStyle != CanvasBackgroundStyle.TRANSPARENT) {
            body.append("  <rect x=\"0\" y=\"0\" width=\"$safeW\" height=\"$safeH\" fill=\"${colorToHex(backgroundStyle.colorInt)}\"/>\n")
        }

        val visibleLayers = layers.filter { layer ->
            val folder = layer.folderId?.let { folderById[it] }
            layer.isVisible && (folder == null || folder.isVisible)
        }

        visibleLayers.forEach { layer ->
            val folder = layer.folderId?.let { folderById[it] }
            val effectiveOpacity = (layer.opacity * (folder?.opacity ?: 1f)).coerceIn(0f, 1f)
            if (effectiveOpacity <= 0.001f) return@forEach

            val blendCss = blendModeToCss(layer.blendMode)
            val attrs = StringBuilder()
            attrs.append("id=\"${escapeXml(layer.id)}\"")
            if (effectiveOpacity < 0.999f) {
                attrs.append(" opacity=\"${fmt(effectiveOpacity)}\"")
            }
            if (blendCss != null) {
                attrs.append(" style=\"mix-blend-mode:$blendCss\"")
            }

            // Build layer content split around erasers using SVG masks so erasers truly cut holes
            val layerContent = StringBuilder()
            val baseRaster = when {
                layer.vectorBaseBitmap != null && !layer.vectorBaseBitmap.isRecycled -> layer.vectorBaseBitmap
                layer.vectorElements.isEmpty() && !layer.bitmap.isRecycled -> layer.bitmap
                else -> null
            }
            val baseImageMarkup = baseRaster?.let { encodeRasterIfVisible(it, safeW, safeH) }

            val hasErasers = layer.vectorElements.any { el ->
                (el is VectorElement.BrushStroke && el.isEraser) ||
                    (el is VectorElement.LassoFill && el.isEraser)
            }

            if (!hasErasers) {
                if (baseImageMarkup != null) {
                    layerContent.append("    ").append(baseImageMarkup).append('\n')
                }
                layer.vectorElements.forEach { el ->
                    appendVectorElement(layerContent, defs, el, safeW, safeH, ::nextId, maskCutout = false, indent = "    ")
                }
            } else {
                // Accumulate content progressively, wrapping earlier content whenever an eraser mask occurs
                var currentMarkup = StringBuilder()
                if (baseImageMarkup != null) {
                    currentMarkup.append("      ").append(baseImageMarkup).append('\n')
                }
                layer.vectorElements.forEach { el ->
                    val isEraser = (el is VectorElement.BrushStroke && el.isEraser) ||
                        (el is VectorElement.LassoFill && el.isEraser)
                    if (isEraser) {
                        val maskId = nextId("mask")
                        defs.append("    <mask id=\"$maskId\">\n")
                        defs.append("      <rect x=\"0\" y=\"0\" width=\"$safeW\" height=\"$safeH\" fill=\"#ffffff\"/>\n")
                        appendVectorElement(defs, defs, el, safeW, safeH, ::nextId, maskCutout = true, indent = "      ")
                        defs.append("    </mask>\n")
                        val wrapped = StringBuilder()
                        wrapped.append("    <g mask=\"url(#$maskId)\">\n")
                        wrapped.append(currentMarkup)
                        wrapped.append("    </g>\n")
                        currentMarkup = wrapped
                    } else {
                        appendVectorElement(currentMarkup, defs, el, safeW, safeH, ::nextId, maskCutout = false, indent = "      ")
                    }
                }
                layerContent.append(currentMarkup)
            }

            if (layerContent.isNotEmpty()) {
                body.append("  <g $attrs>\n")
                body.append(layerContent)
                body.append("  </g>\n")
            }
        }

        val hasLayers = body.isNotEmpty()
        if (hasLayers) {
            defs.insert(
                0,
                "    <clipPath id=\"artboard_clip\">\n" +
                    "      <rect x=\"0\" y=\"0\" width=\"$safeW\" height=\"$safeH\"/>\n" +
                    "    </clipPath>\n"
            )
        }

        val svg = StringBuilder(defs.length + body.length + 512)
        svg.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" ")
        svg.append("width=\"$safeW\" height=\"$safeH\" viewBox=\"0 0 $safeW $safeH\">\n")
        svg.append("  <title>${escapeXml(title)}</title>\n")
        if (defs.isNotEmpty()) {
            svg.append("  <defs>\n")
            svg.append(defs)
            svg.append("  </defs>\n")
        }
        if (hasLayers) {
            svg.append("  <g clip-path=\"url(#artboard_clip)\">\n")
            svg.append(body)
            svg.append("  </g>\n")
        }
        svg.append("</svg>\n")
        return svg.toString()
    }

    private fun appendVectorElement(
        out: StringBuilder,
        defs: StringBuilder,
        element: VectorElement,
        canvasW: Int,
        canvasH: Int,
        nextId: (String) -> String,
        maskCutout: Boolean,
        indent: String
    ) {
        when (element) {
            is VectorElement.BrushStroke -> {
                if (element.points.isEmpty()) return
                val brush = element.resolveBrushPreset()
                val symRulers = element.rulers.filter { it.isSymmetryGuide }
                val basePoints = element.points
                val transformedSets = expandSymmetricPointLists(basePoints, symRulers, canvasW, canvasH)
                val strokeHex = if (maskCutout) "#000000" else colorToHex(element.colorInt)
                val baseAlpha = (Color.alpha(element.colorInt) / 255f * element.opacity).coerceIn(0f, 1f)
                val strokeOpacity = if (maskCutout) element.opacity.coerceIn(0f, 1f) else baseAlpha
                val clipAttr = buildClipPathAttr(defs, element.selectionPoints, nextId)
                val openGroup = clipAttr != null
                if (openGroup) out.append("$indent<g $clipAttr>\n")
                val innerIndent = if (openGroup) "$indent  " else indent

                if (brush.engineType == BrushEngineType.OUTLINE_STROKE && !maskCutout) {
                    val borderW = (element.sizePx * element.outlineWidthRatio.coerceIn(0.05f, 1.5f)).coerceAtLeast(1f)
                    val outerW = (element.sizePx + 2f * borderW).coerceAtLeast(1f)
                    val innerW = element.sizePx.coerceAtLeast(0.6f)
                    val outlineHex = colorToHex(element.outlineColorInt)
                    val fillHex = colorToHex(element.colorInt)
                    val wrapOpacity = strokeOpacity < 0.999f
                    if (wrapOpacity) out.append("$innerIndent<g opacity=\"${fmt(strokeOpacity)}\">\n")
                    val pathIndent = if (wrapOpacity) "$innerIndent  " else innerIndent
                    transformedSets.forEach { pts ->
                        if (pts.size == 1) {
                            val p = pts[0]
                            out.append("$pathIndent<circle cx=\"${fmt(p.x)}\" cy=\"${fmt(p.y)}\" r=\"${fmt(outerW / 2f)}\" fill=\"$outlineHex\"/>\n")
                        } else {
                            val d = buildQuadraticPathD(pts)
                            if (d.isNotEmpty()) {
                                out.append("$pathIndent<path d=\"$d\" fill=\"none\" stroke=\"$outlineHex\" stroke-width=\"${fmt(outerW)}\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>\n")
                            }
                        }
                    }
                    transformedSets.forEach { pts ->
                        if (pts.size == 1) {
                            val p = pts[0]
                            out.append("$pathIndent<circle cx=\"${fmt(p.x)}\" cy=\"${fmt(p.y)}\" r=\"${fmt(innerW / 2f)}\" fill=\"$fillHex\"/>\n")
                        } else {
                            val d = buildQuadraticPathD(pts)
                            if (d.isNotEmpty()) {
                                out.append("$pathIndent<path d=\"$d\" fill=\"none\" stroke=\"$fillHex\" stroke-width=\"${fmt(innerW)}\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>\n")
                            }
                        }
                    }
                    if (wrapOpacity) out.append("$innerIndent</g>\n")
                } else transformedSets.forEach { pts ->
                    if (brush.engineType == BrushEngineType.HAIR_TAPERED && pts.size >= 2) {
                        val polyD = buildDoubleTaperedHairPathD(pts, element.sizePx)
                        if (polyD.isNotEmpty()) {
                            out.append("$innerIndent<path d=\"$polyD\" fill=\"$strokeHex\" fill-opacity=\"${fmt(strokeOpacity)}\"/>\n")
                        }
                    } else if (brush.engineType == BrushEngineType.NEON_GLOW && !maskCutout) {
                        val d = buildQuadraticPathD(pts)
                        if (d.isNotEmpty()) {
                            out.append("$innerIndent<path d=\"$d\" fill=\"none\" stroke=\"$strokeHex\" stroke-width=\"${fmt(element.sizePx * 1.9f)}\" stroke-linecap=\"round\" stroke-linejoin=\"round\" stroke-opacity=\"${fmt(strokeOpacity * 0.35f)}\"/>\n")
                            out.append("$innerIndent<path d=\"$d\" fill=\"none\" stroke=\"#ffffff\" stroke-width=\"${fmt((element.sizePx * 0.45f).coerceAtLeast(1.2f))}\" stroke-linecap=\"round\" stroke-linejoin=\"round\" stroke-opacity=\"${fmt(strokeOpacity)}\"/>\n")
                        }
                    } else if (pts.size == 1) {
                        val p = pts[0]
                        val r = (element.sizePx / 2f).coerceAtLeast(0.5f)
                        out.append("$innerIndent<circle cx=\"${fmt(p.x)}\" cy=\"${fmt(p.y)}\" r=\"${fmt(r)}\" fill=\"$strokeHex\" fill-opacity=\"${fmt(strokeOpacity)}\"/>\n")
                    } else {
                        val d = buildQuadraticPathD(pts)
                        if (d.isNotEmpty()) {
                            val strokeW = element.sizePx.coerceAtLeast(0.6f)
                            val cap = if (brush.engineType == BrushEngineType.PIXEL_SQUARE) "square" else "round"
                            val join = if (brush.engineType == BrushEngineType.PIXEL_SQUARE) "miter" else "round"
                            out.append("$innerIndent<path d=\"$d\" fill=\"none\" stroke=\"$strokeHex\" stroke-width=\"${fmt(strokeW)}\" stroke-linecap=\"$cap\" stroke-linejoin=\"$join\" stroke-opacity=\"${fmt(strokeOpacity)}\"/>\n")
                        }
                    }
                }
                if (openGroup) out.append("$indent</g>\n")
            }

            is VectorElement.Shape -> {
                val hex = colorToHex(element.colorInt)
                val alpha = (Color.alpha(element.colorInt) / 255f * element.opacity).coerceIn(0f, 1f)
                val left = minOf(element.start.x, element.end.x)
                val top = minOf(element.start.y, element.end.y)
                val right = maxOf(element.start.x, element.end.x)
                val bottom = maxOf(element.start.y, element.end.y)
                val w = (right - left).coerceAtLeast(0.5f)
                val h = (bottom - top).coerceAtLeast(0.5f)
                val fillAttr = if (element.filled && element.shapeType != ShapeAssistType.LINE) {
                    "fill=\"$hex\" fill-opacity=\"${fmt(alpha)}\" stroke=\"none\""
                } else {
                    "fill=\"none\" stroke=\"$hex\" stroke-width=\"${fmt(element.sizePx.coerceAtLeast(1f))}\" stroke-linecap=\"round\" stroke-linejoin=\"round\" stroke-opacity=\"${fmt(alpha)}\""
                }

                val rotCx = (left + right) / 2f
                val rotCy = (top + bottom) / 2f
                val openRot = element.rotationDeg != 0f
                val shapeIndent = if (openRot) "$indent  " else indent
                if (openRot) out.append("$indent<g transform=\"rotate(${fmt(element.rotationDeg)} ${fmt(rotCx)} ${fmt(rotCy)})\">\n")
                when (element.shapeType) {
                    ShapeAssistType.LINE -> {
                        out.append("$shapeIndent<line x1=\"${fmt(element.start.x)}\" y1=\"${fmt(element.start.y)}\" x2=\"${fmt(element.end.x)}\" y2=\"${fmt(element.end.y)}\" $fillAttr/>\n")
                    }
                    ShapeAssistType.RECTANGLE -> {
                        out.append("$shapeIndent<rect x=\"${fmt(left)}\" y=\"${fmt(top)}\" width=\"${fmt(w)}\" height=\"${fmt(h)}\" $fillAttr/>\n")
                    }
                    ShapeAssistType.CIRCLE -> {
                        out.append("$shapeIndent<ellipse cx=\"${fmt((left + right) / 2f)}\" cy=\"${fmt((top + bottom) / 2f)}\" rx=\"${fmt(w / 2f)}\" ry=\"${fmt(h / 2f)}\" $fillAttr/>\n")
                    }
                    ShapeAssistType.TRIANGLE -> {
                        val ptsStr = "${fmt((left + right) / 2f)},${fmt(top)} ${fmt(right)},${fmt(bottom)} ${fmt(left)},${fmt(bottom)}"
                        out.append("$shapeIndent<polygon points=\"$ptsStr\" $fillAttr/>\n")
                    }
                    ShapeAssistType.STAR -> {
                        val cx = (left + right) / 2f
                        val cy = (top + bottom) / 2f
                        val rx = w / 2f
                        val ry = h / 2f
                        val ptsBuilder = StringBuilder()
                        for (i in 0 until 10) {
                            val angle = -PI / 2.0 + i * PI / 5.0
                            val factor = if (i % 2 == 0) 1.0 else 0.42
                            val x = cx + (cos(angle) * rx * factor).toFloat()
                            val y = cy + (sin(angle) * ry * factor).toFloat()
                            if (i > 0) ptsBuilder.append(' ')
                            ptsBuilder.append("${fmt(x)},${fmt(y)}")
                        }
                        out.append("$shapeIndent<polygon points=\"$ptsBuilder\" $fillAttr/>\n")
                    }
                }
                if (openRot) out.append("$indent</g>\n")
            }

            is VectorElement.MangaPanel -> {
                val left = minOf(element.start.x, element.end.x)
                val top = minOf(element.start.y, element.end.y)
                val w = kotlin.math.abs(element.end.x - element.start.x).coerceAtLeast(1f)
                val h = kotlin.math.abs(element.end.y - element.start.y).coerceAtLeast(1f)
                val hex = colorToHex(element.borderColor)
                if (element.rotationDeg != 0f) {
                    val rotCx = left + w / 2f
                    val rotCy = top + h / 2f
                    out.append("$indent<g transform=\"rotate(${fmt(element.rotationDeg)} ${fmt(rotCx)} ${fmt(rotCy)})\">\n")
                    out.append("$indent  <rect x=\"${fmt(left)}\" y=\"${fmt(top)}\" width=\"${fmt(w)}\" height=\"${fmt(h)}\" fill=\"none\" stroke=\"$hex\" stroke-width=\"${fmt(element.borderWidth.coerceAtLeast(1f))}\"/>\n")
                    out.append("$indent</g>\n")
                } else {
                    out.append("$indent<rect x=\"${fmt(left)}\" y=\"${fmt(top)}\" width=\"${fmt(w)}\" height=\"${fmt(h)}\" fill=\"none\" stroke=\"$hex\" stroke-width=\"${fmt(element.borderWidth.coerceAtLeast(1f))}\"/>\n")
                }
            }

            is VectorElement.LassoFill -> {
                if (element.points.size < 3) return
                val symRulers = element.rulers.filter { it.isSymmetryGuide }
                val transformedSets = expandSymmetricPointLists(element.points, symRulers, canvasW, canvasH)
                val fillHex = if (maskCutout) "#000000" else colorToHex(element.colorInt)
                val alpha = if (maskCutout) {
                    element.opacity.coerceIn(0f, 1f)
                } else {
                    (Color.alpha(element.colorInt) / 255f * element.opacity).coerceIn(0f, 1f)
                }
                val clipAttr = buildClipPathAttr(defs, element.selectionPoints, nextId)
                val openGroup = clipAttr != null
                if (openGroup) out.append("$indent<g $clipAttr>\n")
                val innerIndent = if (openGroup) "$indent  " else indent
                transformedSets.forEach { pts ->
                    val d = buildClosedPolygonPathD(pts)
                    if (d.isNotEmpty()) {
                        out.append("$innerIndent<path d=\"$d\" fill=\"$fillHex\" fill-opacity=\"${fmt(alpha)}\" fill-rule=\"nonzero\"/>\n")
                    }
                }
                if (openGroup) out.append("$indent</g>\n")
            }

            is VectorElement.TextStamp -> {
                val hex = colorToHex(element.colorInt)
                val alpha = (Color.alpha(element.colorInt) / 255f).coerceIn(0f, 1f)
                val weight = if (element.bold) "bold" else "normal"
                val style = if (element.italic) "italic" else "normal"
                val rotAttr = if (element.rotationDeg != 0f) {
                    " transform=\"rotate(${fmt(element.rotationDeg)} ${fmt(element.x)} ${fmt(element.y)})\""
                } else ""
                out.append(
                    "$indent<text x=\"${fmt(element.x)}\" y=\"${fmt(element.y)}\" " +
                        "fill=\"$hex\" fill-opacity=\"${fmt(alpha)}\" " +
                        "font-family=\"sans-serif\" font-size=\"${fmt(element.sizePx)}\" " +
                        "font-weight=\"$weight\" font-style=\"$style\"$rotAttr>${escapeXml(element.text)}</text>\n"
                )
            }
        }
    }

    private fun buildClipPathAttr(
        defs: StringBuilder,
        selectionPoints: List<PointF>?,
        nextId: (String) -> String
    ): String? {
        if (selectionPoints == null || selectionPoints.size < 3) return null
        val d = buildClosedPolygonPathD(selectionPoints)
        if (d.isEmpty()) return null
        val clipId = nextId("clip")
        defs.append("    <clipPath id=\"$clipId\"><path d=\"$d\"/></clipPath>\n")
        return "clip-path=\"url(#$clipId)\""
    }

    private fun expandSymmetricPointLists(
        points: List<PointF>,
        rulers: List<RulerState>,
        canvasW: Int,
        canvasH: Int
    ): List<List<PointF>> {
        if (rulers.isEmpty()) return listOf(points)
        val firstTransforms = BrushEngine.generateSymmetryTransformsForRulers(points.first(), rulers, canvasW, canvasH)
        val count = firstTransforms.size.coerceAtLeast(1)
        val buckets = List(count) { mutableListOf<PointF>() }
        for (pt in points) {
            val transformed = BrushEngine.generateSymmetryTransformsForRulers(pt, rulers, canvasW, canvasH)
            for (i in 0 until minOf(count, transformed.size)) {
                buckets[i].add(transformed[i])
            }
        }
        return buckets.filter { it.isNotEmpty() }
    }

    private fun buildQuadraticPathD(points: List<PointF>): String {
        if (points.isEmpty()) return ""
        val sb = StringBuilder()
        sb.append("M ").append(fmt(points[0].x)).append(' ').append(fmt(points[0].y))
        if (points.size == 2) {
            sb.append(" L ").append(fmt(points[1].x)).append(' ').append(fmt(points[1].y))
            return sb.toString()
        }
        for (i in 1 until points.lastIndex) {
            val midX = (points[i].x + points[i + 1].x) / 2f
            val midY = (points[i].y + points[i + 1].y) / 2f
            sb.append(" Q ")
                .append(fmt(points[i].x)).append(' ').append(fmt(points[i].y)).append(' ')
                .append(fmt(midX)).append(' ').append(fmt(midY))
        }
        val last = points.last()
        sb.append(" L ").append(fmt(last.x)).append(' ').append(fmt(last.y))
        return sb.toString()
    }

    private fun buildClosedPolygonPathD(points: List<PointF>): String {
        if (points.size < 3) return ""
        val sb = StringBuilder()
        sb.append("M ").append(fmt(points[0].x)).append(' ').append(fmt(points[0].y))
        for (i in 1 until points.size) {
            sb.append(" L ").append(fmt(points[i].x)).append(' ').append(fmt(points[i].y))
        }
        sb.append(" Z")
        return sb.toString()
    }

    private fun buildDoubleTaperedHairPathD(points: List<PointF>, sizePx: Float): String {
        if (points.size < 2) return ""
        val cumDist = FloatArray(points.size)
        for (i in 1 until points.size) {
            cumDist[i] = cumDist[i - 1] + hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        }
        val totalLen = cumDist.last().coerceAtLeast(1f)
        val maxHalfW = ((sizePx * 0.12f).coerceIn(0.6f, 3.6f)) / 2f
        val leftSide = mutableListOf<PointF>()
        val rightSide = mutableListOf<PointF>()
        for (i in points.indices) {
            val prev = points[(i - 1).coerceAtLeast(0)]
            val next = points[(i + 1).coerceAtMost(points.lastIndex)]
            val angle = atan2(next.y - prev.y, next.x - prev.x)
            val nx = -sin(angle)
            val ny = cos(angle)
            val factor = BrushEngine.computeHairTaperWidthFactor(cumDist[i], totalLen, sizePx)
            val hw = (maxHalfW * factor).coerceAtLeast(0.08f)
            leftSide.add(PointF(points[i].x + nx * hw, points[i].y + ny * hw))
            rightSide.add(PointF(points[i].x - nx * hw, points[i].y - ny * hw))
        }
        return buildClosedPolygonPathD(leftSide + rightSide.asReversed())
    }

    private fun encodeRasterIfVisible(bitmap: Bitmap, canvasW: Int, canvasH: Int): String? {
        if (bitmap.isRecycled) return null
        val w = bitmap.width
        val h = bitmap.height
        val row = IntArray(w)
        var hasVisible = false
        outer@ for (y in 0 until h) {
            bitmap.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if ((row[x] ushr 24) != 0) {
                    hasVisible = true
                    break@outer
                }
            }
        }
        if (!hasVisible) return null
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        return "<image x=\"0\" y=\"0\" width=\"$canvasW\" height=\"$canvasH\" preserveAspectRatio=\"none\" href=\"data:image/png;base64,$b64\"/>"
    }

    private fun blendModeToCss(mode: LayerBlendMode): String? = when (mode) {
        LayerBlendMode.NORMAL -> null
        LayerBlendMode.MULTIPLY -> "multiply"
        LayerBlendMode.SCREEN -> "screen"
        LayerBlendMode.OVERLAY -> "overlay"
        LayerBlendMode.DARKEN -> "darken"
        LayerBlendMode.LIGHTEN -> "lighten"
        LayerBlendMode.ADD -> "plus-lighter"
        LayerBlendMode.XOR -> "exclusion"
        LayerBlendMode.SRC_ATOP -> null
    }

    private fun colorToHex(colorInt: Int): String =
        String.format(Locale.US, "#%02X%02X%02X", Color.red(colorInt), Color.green(colorInt), Color.blue(colorInt))

    private fun fmt(value: Float): String =
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.').ifEmpty { "0" }

    private fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
