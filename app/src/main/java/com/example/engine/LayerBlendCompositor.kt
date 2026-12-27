package com.example.engine

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Build
import androidx.annotation.RequiresApi
import com.example.model.CanvasLayer
import com.example.model.LayerBlendMode

/**
 * Shared layer compositing engine that isolates every blend mode and clipping mask
 * strictly to its target base layer or entire base folder across the live canvas,
 * exports, thumbnails, and layer merges.
 */
object LayerBlendCompositor {

    private val dstInXfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    private val srcAtopXfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)

    private data class IndexedLayer(val index: Int, val layer: CanvasLayer)

    @RequiresApi(Build.VERSION_CODES.Q)
    fun toAndroidBlendMode(mode: LayerBlendMode): BlendMode = when (mode) {
        LayerBlendMode.NORMAL -> BlendMode.SRC_OVER
        LayerBlendMode.MULTIPLY -> BlendMode.MULTIPLY
        LayerBlendMode.SCREEN -> BlendMode.SCREEN
        LayerBlendMode.OVERLAY -> BlendMode.OVERLAY
        LayerBlendMode.DARKEN -> BlendMode.DARKEN
        LayerBlendMode.LIGHTEN -> BlendMode.LIGHTEN
        LayerBlendMode.ADD -> BlendMode.PLUS
        LayerBlendMode.XOR -> BlendMode.XOR
        LayerBlendMode.SRC_ATOP -> BlendMode.SRC_ATOP
    }

    fun applyBlendMode(paint: Paint, mode: LayerBlendMode) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.xfermode = null
            paint.blendMode = if (mode == LayerBlendMode.NORMAL) null else toAndroidBlendMode(mode)
        } else {
            paint.xfermode = if (mode == LayerBlendMode.NORMAL) null else PorterDuffXfermode(mode.porterDuff)
        }
    }

    fun clearBlendMode(paint: Paint) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            paint.blendMode = null
        }
        paint.xfermode = null
    }

    fun drawLayerStack(
        canvas: Canvas,
        layers: List<CanvasLayer>,
        width: Int,
        height: Int,
        isVisible: (CanvasLayer) -> Boolean,
        effectiveAlpha: (CanvasLayer) -> Int,
        layerPaint: Paint,
        drawLayerBitmap: (Canvas, CanvasLayer, Int, Paint) -> Unit
    ) {
        if (layers.isEmpty() || width <= 0 || height <= 0) return

        val indexed = layers.mapIndexed { i, layer -> IndexedLayer(i, layer) }
        val stackSave = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
        drawIndexedRange(
            canvas = canvas,
            entries = indexed,
            width = width,
            height = height,
            isVisible = isVisible,
            effectiveAlpha = effectiveAlpha,
            workPaint = layerPaint,
            drawLayerBitmap = drawLayerBitmap,
            allowFolderGrouping = true
        )
        canvas.restoreToCount(stackSave)
    }

    /**
     * Draws a contiguous list of layers while treating each contiguous folder run as
     * a single base unit when external layers placed above it have `clippedToBelow = true`.
     * This ensures a clipped layer above a folder clips to ALL visible layers inside that
     * folder (including inner clipped layers), and never leaks if the base or top inner
     * layer is hidden.
     */
    private fun drawIndexedRange(
        canvas: Canvas,
        entries: List<IndexedLayer>,
        width: Int,
        height: Int,
        isVisible: (CanvasLayer) -> Boolean,
        effectiveAlpha: (CanvasLayer) -> Int,
        workPaint: Paint,
        drawLayerBitmap: (Canvas, CanvasLayer, Int, Paint) -> Unit,
        allowFolderGrouping: Boolean
    ) {
        var drawnAnyBelow = false
        var pos = 0

        while (pos < entries.size) {
            val first = entries[pos]
            val folderId = first.layer.folderId

            if (allowFolderGrouping && folderId != null) {
                // Collect the entire contiguous folder run
                var folderEnd = pos
                while (folderEnd + 1 < entries.size && entries[folderEnd + 1].layer.folderId == folderId) {
                    folderEnd++
                }
                val folderEntries = entries.subList(pos, folderEnd + 1)

                // Collect any external clipped layers immediately above this folder
                var clipEnd = folderEnd
                while (clipEnd + 1 < entries.size &&
                    entries[clipEnd + 1].layer.clippedToBelow &&
                    entries[clipEnd + 1].layer.folderId != folderId
                ) {
                    clipEnd++
                }
                val clippedAbove = if (clipEnd > folderEnd) {
                    entries.subList(folderEnd + 1, clipEnd + 1)
                } else {
                    emptyList()
                }

                val hasVisibleInFolder = folderEntries.any { isVisible(it.layer) }
                if (!hasVisibleInFolder) {
                    // Folder is hidden/empty: any clipped layers attached above it stay hidden
                    pos = clipEnd + 1
                    continue
                }

                if (clippedAbove.isNotEmpty()) {
                    val groupSave = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
                    drawIndexedRange(
                        canvas = canvas,
                        entries = folderEntries,
                        width = width,
                        height = height,
                        isVisible = isVisible,
                        effectiveAlpha = effectiveAlpha,
                        workPaint = workPaint,
                        drawLayerBitmap = drawLayerBitmap,
                        allowFolderGrouping = false
                    )
                    for (clipped in clippedAbove) {
                        if (!isVisible(clipped.layer)) continue
                        drawClippedLayerOntoSilhouette(
                            canvas = canvas,
                            clipped = clipped,
                            width = width,
                            height = height,
                            clippedAlpha = effectiveAlpha(clipped.layer),
                            workPaint = workPaint,
                            drawLayerBitmap = drawLayerBitmap,
                            drawMaskSilhouette = { maskCanvas, p ->
                                drawIndexedRange(
                                    canvas = maskCanvas,
                                    entries = folderEntries,
                                    width = width,
                                    height = height,
                                    isVisible = isVisible,
                                    effectiveAlpha = effectiveAlpha,
                                    workPaint = p,
                                    drawLayerBitmap = drawLayerBitmap,
                                    allowFolderGrouping = false
                                )
                            }
                        )
                    }
                    clearBlendMode(workPaint)
                    canvas.restoreToCount(groupSave)
                } else {
                    drawIndexedRange(
                        canvas = canvas,
                        entries = folderEntries,
                        width = width,
                        height = height,
                        isVisible = isVisible,
                        effectiveAlpha = effectiveAlpha,
                        workPaint = workPaint,
                        drawLayerBitmap = drawLayerBitmap,
                        allowFolderGrouping = false
                    )
                }

                drawnAnyBelow = true
                pos = clipEnd + 1
            } else {
                // Single base layer unit (either root-level or inside a folder)
                var clipEnd = pos
                while (clipEnd + 1 < entries.size && entries[clipEnd + 1].layer.clippedToBelow) {
                    clipEnd++
                }
                val clippedChildren = if (clipEnd > pos) {
                    entries.subList(pos + 1, clipEnd + 1)
                } else {
                    emptyList()
                }

                if (!isVisible(first.layer)) {
                    // Base layer is hidden: any clipped layers attached directly to it stay hidden
                    pos = clipEnd + 1
                    continue
                }

                // If bottom-most visible layer has SRC_ATOP with nothing underneath it,
                // keep it visible instead of vanishing against transparent space.
                val effectiveMode = if (first.layer.blendMode == LayerBlendMode.SRC_ATOP && !drawnAnyBelow) {
                    LayerBlendMode.NORMAL
                } else {
                    first.layer.blendMode
                }

                if (clippedChildren.isNotEmpty()) {
                    val groupPaint = if (effectiveMode == LayerBlendMode.NORMAL) {
                        null
                    } else {
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).also {
                            applyBlendMode(it, effectiveMode)
                        }
                    }
                    val groupSave = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), groupPaint)

                    clearBlendMode(workPaint)
                    workPaint.alpha = effectiveAlpha(first.layer)
                    drawLayerBitmap(canvas, first.layer, first.index, workPaint)

                    for (clipped in clippedChildren) {
                        if (!isVisible(clipped.layer)) continue
                        drawClippedLayerOntoSilhouette(
                            canvas = canvas,
                            clipped = clipped,
                            width = width,
                            height = height,
                            clippedAlpha = effectiveAlpha(clipped.layer),
                            workPaint = workPaint,
                            drawLayerBitmap = drawLayerBitmap,
                            drawMaskSilhouette = { maskCanvas, p ->
                                clearBlendMode(p)
                                p.alpha = 255
                                drawLayerBitmap(maskCanvas, first.layer, first.index, p)
                            }
                        )
                    }

                    clearBlendMode(workPaint)
                    canvas.restoreToCount(groupSave)
                } else {
                    applyBlendMode(workPaint, effectiveMode)
                    workPaint.alpha = effectiveAlpha(first.layer)
                    drawLayerBitmap(canvas, first.layer, first.index, workPaint)
                    clearBlendMode(workPaint)
                }

                drawnAnyBelow = true
                pos = clipEnd + 1
            }
        }
    }

    private fun drawClippedLayerOntoSilhouette(
        canvas: Canvas,
        clipped: IndexedLayer,
        width: Int,
        height: Int,
        clippedAlpha: Int,
        workPaint: Paint,
        drawLayerBitmap: (Canvas, CanvasLayer, Int, Paint) -> Unit,
        drawMaskSilhouette: (Canvas, Paint) -> Unit
    ) {
        val mode = clipped.layer.blendMode
        if (mode == LayerBlendMode.NORMAL || mode == LayerBlendMode.SRC_ATOP) {
            clearBlendMode(workPaint)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                workPaint.blendMode = BlendMode.SRC_ATOP
            } else {
                workPaint.xfermode = srcAtopXfermode
            }
            workPaint.alpha = clippedAlpha
            drawLayerBitmap(canvas, clipped.layer, clipped.index, workPaint)
            clearBlendMode(workPaint)
            return
        }

        // Mask the clipped layer strictly to the base silhouette (single layer OR combined folder),
        // then restore onto the group using the clipped layer's OWN blend mode.
        val blendPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).also {
            applyBlendMode(it, mode)
        }
        val clipSave = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), blendPaint)

        clearBlendMode(workPaint)
        workPaint.alpha = clippedAlpha
        drawLayerBitmap(canvas, clipped.layer, clipped.index, workPaint)

        val dstInPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            dstInPaint.blendMode = BlendMode.DST_IN
        } else {
            dstInPaint.xfermode = dstInXfermode
        }
        val maskSave = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), dstInPaint)
        drawMaskSilhouette(canvas, workPaint)
        canvas.restoreToCount(maskSave)

        clearBlendMode(workPaint)
        canvas.restoreToCount(clipSave)
    }
}
