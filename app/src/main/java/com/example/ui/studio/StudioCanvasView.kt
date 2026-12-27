package com.example.ui.studio

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import com.example.engine.BrushEngine
import com.example.engine.LayerBlendCompositor
import com.example.engine.RulerState
import com.example.engine.VectorRenderer
import com.example.model.CanvasBackgroundStyle
import com.example.model.LayerBlendMode
import com.example.model.RulerMode
import com.example.model.ShapeAssistType
import com.example.model.StudioTool
import com.example.viewmodel.StudioUiState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class ViewportTransform(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val rotationDeg: Float = 0f,
    val flipH: Boolean = false,
    val flipV: Boolean = false
)

private enum class RulerDragPart {
    MOVE, ROTATE, RADIUS
}

@Composable
fun StudioCanvasView(
    uiState: StudioUiState,
    viewport: ViewportTransform,
    showSizePreviewOverlay: Boolean = false,
    onViewportChange: (ViewportTransform) -> Unit,
    onSelectRuler: (String) -> Unit,
    onUpdateRuler: (rulerId: String, centerX: Float?, centerY: Float?, angleDeg: Float?, radius: Float?) -> Unit,
    onStrokeBegin: (PointF) -> Unit,
    onStrokeMove: (PointF) -> Unit,
    onStrokeEnd: (PointF) -> Unit,
    onStrokeCancel: () -> Unit,
    onCommitLasso: (List<PointF>) -> Unit,
    onCommitLassoFill: (List<PointF>) -> Unit = {},
    onCommitShapeOrPanel: (PointF, PointF, Boolean) -> Unit,
    onRequestTextAt: (PointF) -> Unit,
    onUpdateTransformDelta: (dx: Float, dy: Float, scaleFactor: Float, rotDeg: Float) -> Unit,
    onTwoFingerUndo: () -> Unit,
    onThreeFingerRedo: () -> Unit,
    onBrushHoldEyedropperBegin: (PointF) -> Unit = {},
    onBrushHoldEyedropperMove: (PointF) -> Unit = {},
    onBrushHoldEyedropperEnd: () -> Unit = {},
    onStylusEraserActiveChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val project = uiState.project ?: return
    val haptic = LocalHapticFeedback.current
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val lassoPoints = remember { mutableStateListOf<PointF>() }
    var shapeDragStart by remember { mutableStateOf<PointF?>(null) }
    var shapeDragEnd by remember { mutableStateOf<PointF?>(null) }
    var activeCursorCanvasPos by remember { mutableStateOf<PointF?>(null) }

    val currentUiState by rememberUpdatedState(uiState)
    val currentViewport by rememberUpdatedState(viewport)
    val currentOnViewportChange by rememberUpdatedState(onViewportChange)
    val currentOnSelectRuler by rememberUpdatedState(onSelectRuler)
    val currentOnUpdateRuler by rememberUpdatedState(onUpdateRuler)
    val currentOnStrokeBegin by rememberUpdatedState(onStrokeBegin)
    val currentOnStrokeMove by rememberUpdatedState(onStrokeMove)
    val currentOnStrokeEnd by rememberUpdatedState(onStrokeEnd)
    val currentOnStrokeCancel by rememberUpdatedState(onStrokeCancel)
    val currentOnCommitLasso by rememberUpdatedState(onCommitLasso)
    val currentOnCommitLassoFill by rememberUpdatedState(onCommitLassoFill)
    val currentOnCommitShapeOrPanel by rememberUpdatedState(onCommitShapeOrPanel)
    val currentOnRequestTextAt by rememberUpdatedState(onRequestTextAt)
    val currentOnUpdateTransformDelta by rememberUpdatedState(onUpdateTransformDelta)
    val currentOnTwoFingerUndo by rememberUpdatedState(onTwoFingerUndo)
    val currentOnThreeFingerRedo by rememberUpdatedState(onThreeFingerRedo)
    val currentOnBrushHoldEyedropperBegin by rememberUpdatedState(onBrushHoldEyedropperBegin)
    val currentOnBrushHoldEyedropperMove by rememberUpdatedState(onBrushHoldEyedropperMove)
    val currentOnBrushHoldEyedropperEnd by rememberUpdatedState(onBrushHoldEyedropperEnd)
    val currentOnStylusEraserActiveChange by rememberUpdatedState(onStylusEraserActiveChange)

    val dashPhase = if (uiState.selectionPath != null) rememberMarchingDashPhase() else 0f
    val layerPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val shadowPaint = remember { Paint().apply { color = android.graphics.Color.argb(120, 0, 0, 0) } }
    val solidBgPaint = remember { Paint() }
    val checkerPaint = remember { createCheckerboardPaint() }
    val previewPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    val transformBoxPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(56, 189, 248)
            style = Paint.Style.STROKE
        }
    }
    val transformBoxWhitePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
        }
    }
    val transformHandleFillPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
        }
    }
    val transformHandleStrokePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(56, 189, 248)
            style = Paint.Style.STROKE
        }
    }
    val transformBoxPath = remember { Path() }
    val lassoScratchPath = remember { Path().apply { fillType = Path.FillType.WINDING } }
    val lassoFillPreviewPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
    }
    val lassoPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(56, 189, 248)
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    val lassoOutlineWhitePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    val composeSelectionPath = remember(uiState.selectionPath) {
        uiState.selectionPath?.asComposePath()
    }
    val loupeEraserDash = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }
    var cachedEraserDashScale by remember { mutableFloatStateOf(-1f) }
    var cachedEraserDashEffect by remember { mutableStateOf<PathEffect?>(null) }

    fun currentTotalScale(): Float {
        if (viewSize.width == 0 || viewSize.height == 0) return 1f
        val fitScale = minOf(
            (viewSize.width * 0.9f) / project.width.toFloat(),
            (viewSize.height * 0.85f) / project.height.toFloat()
        ).coerceAtLeast(0.05f)
        return fitScale * currentViewport.scale
    }

    // Helper: screen coordinates -> canvas pixel coordinates
    fun screenToCanvas(sx: Float, sy: Float): PointF {
        if (viewSize.width == 0 || viewSize.height == 0) return PointF(0f, 0f)
        val vp = currentViewport
        val totalScale = currentTotalScale()
        val centerX = viewSize.width / 2f + vp.offsetX
        val centerY = viewSize.height / 2f + vp.offsetY

        val dx = sx - centerX
        val dy = sy - centerY
        val rad = Math.toRadians(-vp.rotationDeg.toDouble())
        val rx = (dx * cos(rad) - dy * sin(rad)).toFloat()
        val ry = (dx * sin(rad) + dy * cos(rad)).toFloat()

        val sxScale = if (vp.flipH) -totalScale else totalScale
        val syScale = if (vp.flipV) -totalScale else totalScale

        return PointF(
            rx / sxScale + project.width / 2f,
            ry / syScale + project.height / 2f
        )
    }

    // Helper: canvas pixel coordinates -> screen coordinates
    fun canvasToScreen(cx: Float, cy: Float): Offset {
        if (viewSize.width == 0 || viewSize.height == 0) return Offset.Zero
        val vp = currentViewport
        val totalScale = currentTotalScale()
        val centerX = viewSize.width / 2f + vp.offsetX
        val centerY = viewSize.height / 2f + vp.offsetY

        val sxScale = if (vp.flipH) -totalScale else totalScale
        val syScale = if (vp.flipV) -totalScale else totalScale

        val dx = (cx - project.width / 2f) * sxScale
        val dy = (cy - project.height / 2f) * syScale
        val rad = Math.toRadians(vp.rotationDeg.toDouble())
        val rx = (dx * cos(rad) - dy * sin(rad)).toFloat()
        val ry = (dx * sin(rad) + dy * cos(rad)).toFloat()

        return Offset(centerX + rx, centerY + ry)
    }

    fun findRulerHit(screenPos: Offset, canvasPos: PointF, state: StudioUiState, handleRadiusPx: Float, bodyThresholdPx: Float): Triple<RulerState, RulerDragPart, PointF>? {
        val rulers = state.rulers
        if (rulers.isEmpty()) return null
        val totalScale = currentTotalScale().coerceAtLeast(0.05f)
        val ordered = rulers.sortedBy { it.id == state.activeRuler?.id } // active checked last -> reversed wins

        // 1) Check interactive handles on ALL rulers first (always draggable!)
        for (r in ordered.asReversed()) {
            if (r.mode == RulerMode.STRAIGHT) {
                val rad = Math.toRadians(r.angleDegrees.toDouble())
                val knobDist = 110f / totalScale
                val rotScreen = canvasToScreen(
                    r.centerX + cos(rad).toFloat() * knobDist,
                    r.centerY + sin(rad).toFloat() * knobDist
                )
                if (hypot(screenPos.x - rotScreen.x, screenPos.y - rotScreen.y) <= handleRadiusPx) {
                    return Triple(r, RulerDragPart.ROTATE, PointF(0f, 0f))
                }
            } else if (r.mode == RulerMode.CIRCLE) {
                val radScreen = canvasToScreen(r.centerX + r.radius, r.centerY)
                if (hypot(screenPos.x - radScreen.x, screenPos.y - radScreen.y) <= handleRadiusPx) {
                    return Triple(r, RulerDragPart.RADIUS, PointF(0f, 0f))
                }
            }

            val moveScreen = canvasToScreen(r.centerX, r.centerY)
            if (hypot(screenPos.x - moveScreen.x, screenPos.y - moveScreen.y) <= handleRadiusPx) {
                return Triple(r, RulerDragPart.MOVE, PointF(r.centerX - canvasPos.x, r.centerY - canvasPos.y))
            }
        }

        // 2) When Move Ruler mode is active, touching ANYWHERE on a ruler line/circle moves that ruler
        if (state.isMovingRulerMode) {
            val canvasThreshold = bodyThresholdPx / totalScale
            for (r in ordered.asReversed()) {
                val hit = when (r.mode) {
                    RulerMode.NONE -> false
                    RulerMode.STRAIGHT -> {
                        val rad = Math.toRadians(r.angleDegrees.toDouble())
                        val ux = cos(rad).toFloat()
                        val uy = sin(rad).toFloat()
                        abs((canvasPos.x - r.centerX) * uy - (canvasPos.y - r.centerY) * ux) <= canvasThreshold
                    }
                    RulerMode.CIRCLE -> {
                        val dist = hypot(canvasPos.x - r.centerX, canvasPos.y - r.centerY)
                        abs(dist - r.radius) <= canvasThreshold
                    }
                    RulerMode.SYMMETRY_VERTICAL -> abs(canvasPos.x - r.centerX) <= canvasThreshold
                    RulerMode.SYMMETRY_HORIZONTAL -> abs(canvasPos.y - r.centerY) <= canvasThreshold
                    RulerMode.SYMMETRY_QUAD ->
                        abs(canvasPos.x - r.centerX) <= canvasThreshold || abs(canvasPos.y - r.centerY) <= canvasThreshold
                    RulerMode.RADIAL -> {
                        val dx = canvasPos.x - r.centerX
                        val dy = canvasPos.y - r.centerY
                        (0 until 12).any { i ->
                            val a = i * PI / 6.0
                            val ux = cos(a).toFloat()
                            val uy = sin(a).toFloat()
                            val proj = dx * ux + dy * uy
                            proj >= -canvasThreshold && abs(dx * uy - dy * ux) <= canvasThreshold
                        }
                    }
                    RulerMode.KALEIDOSCOPE -> {
                        val n = r.kaleidoscopeSegments.coerceIn(3, 12)
                        val dx = canvasPos.x - r.centerX
                        val dy = canvasPos.y - r.centerY
                        (0 until n).any { i ->
                            val a = 2.0 * PI * i / n
                            val ux = cos(a).toFloat()
                            val uy = sin(a).toFloat()
                            val proj = dx * ux + dy * uy
                            proj >= -canvasThreshold && abs(dx * uy - dy * ux) <= canvasThreshold
                        }
                    }
                }
                if (hit) {
                    return Triple(r, RulerDragPart.MOVE, PointF(r.centerX - canvasPos.x, r.centerY - canvasPos.y))
                }
            }
        }
        return null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D13))
            .onSizeChanged { viewSize = it }
            .pointerInput(project.id) {
                awaitPointerEventScope {
                    val handleRadiusPx = 32f * density
                    val bodyThresholdPx = 36f * density
                    val tapTouchSlopPx = 14f * density
                    val holdTouchSlopPx = 10f * density
                    val holdTriggerMs = 420L
                    var activeSingleStroke = false
                    var multiTouchActive = false
                    var brushHoldPending = false
                    var brushHoldTriggered = false
                    var brushHoldStartScreenPos = Offset.Zero
                    var brushHoldStartCanvasPt = PointF(0f, 0f)
                    var pendingTapTool: StudioTool? = null
                    var tapDownScreenPos = Offset.Zero
                    var tapDownCanvasPt = PointF(0f, 0f)
                    var tapCanceled = false
                    var draggingRulerId: String? = null
                    var draggingRulerPart: RulerDragPart? = null
                    var rulerDragOffsetCanvas = PointF(0f, 0f)
                    var maxFingersInGesture = 0
                    var prevPressedCount = 0
                    var gestureStartTime = 0L
                    var totalFingerMove = 0f
                    var cumulativeRotation = 0f
                    var rotationUnlocked = false
                    var prevCentroid = Offset.Zero
                    var prevSpan = 0f
                    var prevAngle = 0f
                    var prevTransformCanvasPt = PointF(0f, 0f)
                    var resizingTransformCorner = false
                    var prevCornerDistCanvas = 1f
                    var lastStylusSeenAtMs = 0L
                    var stylusTailEraserActive = false
                    val palmRejectGraceMs = 350L

                    while (true) {
                        val event = if (brushHoldPending) {
                            val remaining = (holdTriggerMs - (System.currentTimeMillis() - gestureStartTime)).coerceAtLeast(1L)
                            val timedEvent = withTimeoutOrNull(remaining) { awaitPointerEvent() }
                            if (timedEvent == null) {
                                if (activeSingleStroke && !multiTouchActive && maxFingersInGesture == 1) {
                                    brushHoldPending = false
                                    brushHoldTriggered = true
                                    activeSingleStroke = false
                                    activeCursorCanvasPos = null
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    currentOnBrushHoldEyedropperBegin(brushHoldStartCanvasPt)
                                } else {
                                    brushHoldPending = false
                                }
                                continue
                            }
                            timedEvent
                        } else {
                            awaitPointerEvent()
                        }
                        val nowMs = System.currentTimeMillis()
                        val changes = event.changes
                        val stylusChanges = changes.filter {
                            it.type == PointerType.Stylus || it.type == PointerType.Eraser
                        }
                        if (stylusChanges.isNotEmpty()) {
                            lastStylusSeenAtMs = nowMs
                        }
                        val palmRejectionActive = stylusChanges.isNotEmpty() || (nowMs - lastStylusSeenAtMs) < palmRejectGraceMs
                        val effectiveChanges = if (palmRejectionActive) {
                            val nonTouch = changes.filter { it.type != PointerType.Touch }
                            if (nonTouch.isNotEmpty()) nonTouch else emptyList()
                        } else {
                            changes
                        }
                        val pressed = effectiveChanges.filter { it.pressed }
                        val state = currentUiState

                        // Auto-switch to Eraser when using a graphic tablet stylus tail end
                        val isStylusTailPressed = pressed.any { it.type == PointerType.Eraser }
                        if (isStylusTailPressed && !stylusTailEraserActive) {
                            stylusTailEraserActive = true
                            currentOnStylusEraserActiveChange(true)
                        } else if (!isStylusTailPressed && pressed.isEmpty() && stylusTailEraserActive) {
                            stylusTailEraserActive = false
                            currentOnStylusEraserActiveChange(false)
                        }

                        // Hover cursor preview for graphic tablet styluses and mice
                        if (pressed.isEmpty()) {
                            val hoverPointer = changes.firstOrNull {
                                it.type == PointerType.Stylus || it.type == PointerType.Eraser || it.type == PointerType.Mouse
                            }
                            if (hoverPointer != null) {
                                if (event.type == PointerEventType.Exit) {
                                    activeCursorCanvasPos = null
                                } else if (event.type == PointerEventType.Move || event.type == PointerEventType.Enter) {
                                    activeCursorCanvasPos = screenToCanvas(hoverPointer.position.x, hoverPointer.position.y)
                                }
                            }
                        }

                        if (effectiveChanges.isEmpty()) {
                            continue
                        }

                        if (pressed.size >= 2) {
                            maxFingersInGesture = maxOf(maxFingersInGesture, pressed.size)
                            pendingTapTool = null
                            tapCanceled = true
                            brushHoldPending = false
                            if (brushHoldTriggered) {
                                brushHoldTriggered = false
                                currentOnBrushHoldEyedropperEnd()
                            }
                            activeCursorCanvasPos = null
                            draggingRulerId = null
                            draggingRulerPart = null
                            if (activeSingleStroke) {
                                // Cancel accidental initial stroke/eyedropper when a second finger lands for pinch/pan
                                if (state.activeTool == StudioTool.EYEDROPPER || System.currentTimeMillis() - gestureStartTime < 180L) {
                                    currentOnStrokeCancel()
                                } else {
                                    currentOnStrokeEnd(screenToCanvas(pressed[0].position.x, pressed[0].position.y))
                                }
                                activeSingleStroke = false
                                shapeDragStart = null
                                shapeDragEnd = null
                                lassoPoints.clear()
                            }

                            val p0 = pressed[0].position
                            val p1 = pressed[1].position
                            val centroid = (p0 + p1) / 2f
                            val span = hypot(p1.x - p0.x, p1.y - p0.y)
                            val angle = atan2(p1.y - p0.y, p1.x - p0.x)

                            if (!multiTouchActive || prevPressedCount < 2) {
                                multiTouchActive = true
                                rotationUnlocked = false
                                cumulativeRotation = 0f
                                prevCentroid = centroid
                                prevSpan = span
                                prevAngle = angle
                            } else {
                                val dCentroid = centroid - prevCentroid
                                totalFingerMove += hypot(dCentroid.x, dCentroid.y)
                                val scaleFactor = if (prevSpan > 8f && span > 8f) span / prevSpan else 1f
                                var rawDAngle = Math.toDegrees((angle - prevAngle).toDouble()).toFloat()
                                if (rawDAngle > 180f) rawDAngle -= 360f
                                if (rawDAngle < -180f) rawDAngle += 360f

                                cumulativeRotation += rawDAngle
                                if (!rotationUnlocked && abs(cumulativeRotation) > 8f) {
                                    rotationUnlocked = true
                                }
                                val dAngle = if (rotationUnlocked) rawDAngle else 0f

                                if (state.activeTool == StudioTool.TRANSFORM) {
                                    val prevC = screenToCanvas(prevCentroid.x, prevCentroid.y)
                                    val currC = screenToCanvas(centroid.x, centroid.y)
                                    currentOnUpdateTransformDelta(
                                        currC.x - prevC.x,
                                        currC.y - prevC.y,
                                        scaleFactor,
                                        dAngle
                                    )
                                } else {
                                    val vp = currentViewport
                                    val newScale = (vp.scale * scaleFactor).coerceIn(0.15f, 64f)
                                    val actualScale = newScale / vp.scale
                                    val rad = Math.toRadians(dAngle.toDouble())
                                    val cx = viewSize.width / 2f + vp.offsetX
                                    val cy = viewSize.height / 2f + vp.offsetY
                                    val vx = prevCentroid.x - cx
                                    val vy = prevCentroid.y - cy
                                    val rvx = (vx * cos(rad) - vy * sin(rad)).toFloat() * actualScale
                                    val rvy = (vx * sin(rad) + vy * cos(rad)).toFloat() * actualScale
                                    val newCx = centroid.x - rvx
                                    val newCy = centroid.y - rvy

                                    currentOnViewportChange(
                                        vp.copy(
                                            scale = newScale,
                                            offsetX = newCx - viewSize.width / 2f,
                                            offsetY = newCy - viewSize.height / 2f,
                                            rotationDeg = vp.rotationDeg + dAngle
                                        )
                                    )
                                }

                                prevCentroid = centroid
                                prevSpan = span
                                prevAngle = angle
                            }
                            changes.forEach { it.consume() }
                        } else if (pressed.size == 1 && !multiTouchActive) {
                            val pos = pressed.first().position
                            val canvasPt = screenToCanvas(pos.x, pos.y)
                            if (event.type == PointerEventType.Press && prevPressedCount == 0) {
                                gestureStartTime = System.currentTimeMillis()
                                maxFingersInGesture = 1
                                totalFingerMove = 0f
                                pendingTapTool = null
                                tapCanceled = false
                                tapDownScreenPos = pos
                                tapDownCanvasPt = canvasPt
                                brushHoldPending = false
                                brushHoldTriggered = false

                                val rulerHit = findRulerHit(pos, canvasPt, state, handleRadiusPx, bodyThresholdPx)
                                if (rulerHit != null) {
                                    draggingRulerId = rulerHit.first.id
                                    draggingRulerPart = rulerHit.second
                                    rulerDragOffsetCanvas = rulerHit.third
                                    currentOnSelectRuler(rulerHit.first.id)
                                    changes.forEach { it.consume() }
                                } else if (state.isMovingRulerMode && state.rulers.isNotEmpty()) {
                                    // In explicit "Mover reglas" mode, prevent accidental strokes if touch missed
                                    changes.forEach { it.consume() }
                                } else {
                                    when (state.activeTool) {
                                        StudioTool.LASSO, StudioTool.LASSO_FILL -> {
                                            lassoPoints.clear()
                                            lassoPoints.add(canvasPt)
                                            activeSingleStroke = true
                                        }
                                        StudioTool.MANGA_FRAME, StudioTool.SHAPE -> {
                                            shapeDragStart = canvasPt
                                            shapeDragEnd = canvasPt
                                            activeSingleStroke = true
                                        }
                                        StudioTool.BRUSH, StudioTool.ERASER, StudioTool.SMUDGE, StudioTool.BLUR -> {
                                            activeCursorCanvasPos = canvasPt
                                            if (state.activeTool == StudioTool.BRUSH) {
                                                brushHoldPending = true
                                                brushHoldStartScreenPos = pos
                                                brushHoldStartCanvasPt = canvasPt
                                            }
                                            currentOnStrokeBegin(canvasPt)
                                            activeSingleStroke = true
                                        }
                                        StudioTool.TRANSFORM -> {
                                            val t = state.transformState
                                            resizingTransformCorner = false
                                            if (t != null) {
                                                val boxW = if (t.boxWidth > 0f) t.boxWidth else project.width.toFloat()
                                                val boxH = if (t.boxHeight > 0f) t.boxHeight else project.height.toFloat()
                                                val corners = BrushEngine.computeTransformCorners(
                                                    boxWidth = boxW,
                                                    boxHeight = boxH,
                                                    canvasWidth = project.width,
                                                    canvasHeight = project.height,
                                                    offsetX = t.offsetX,
                                                    offsetY = t.offsetY,
                                                    scale = t.scale,
                                                    rotationDeg = t.rotationDeg,
                                                    flipH = t.flipH,
                                                    flipV = t.flipV
                                                )
                                                val s0 = canvasToScreen(corners[0], corners[1])
                                                val s1 = canvasToScreen(corners[2], corners[3])
                                                val s2 = canvasToScreen(corners[4], corners[5])
                                                val boxSideA = hypot(s1.x - s0.x, s1.y - s0.y)
                                                val boxSideB = hypot(s2.x - s1.x, s2.y - s1.y)
                                                val effectiveCornerRadius = minOf(
                                                    handleRadiusPx,
                                                    minOf(boxSideA, boxSideB) * 0.28f
                                                ).coerceAtLeast(16f * density)
                                                val hitCorner = (0 until 4).any { i ->
                                                    val cornerScreen = canvasToScreen(corners[i * 2], corners[i * 2 + 1])
                                                    hypot(pos.x - cornerScreen.x, pos.y - cornerScreen.y) <= effectiveCornerRadius
                                                }
                                                if (hitCorner) {
                                                    val centerX = project.width / 2f + t.offsetX
                                                    val centerY = project.height / 2f + t.offsetY
                                                    resizingTransformCorner = true
                                                    prevCornerDistCanvas = hypot(canvasPt.x - centerX, canvasPt.y - centerY).coerceAtLeast(8f)
                                                }
                                            }
                                            prevTransformCanvasPt = canvasPt
                                            activeSingleStroke = true
                                        }
                                        StudioTool.BUCKET, StudioTool.MAGIC_WAND, StudioTool.TEXT -> {
                                            // Defer until clean single-finger tap release so pinch/zoom never triggers fill or wand
                                            pendingTapTool = state.activeTool
                                            changes.forEach { it.consume() }
                                        }
                                        else -> {
                                            currentOnStrokeBegin(canvasPt)
                                            activeSingleStroke = true
                                        }
                                    }
                                }
                            } else if (event.type == PointerEventType.Move && draggingRulerId != null) {
                                val targetRuler = state.rulers.firstOrNull { it.id == draggingRulerId }
                                if (targetRuler != null) {
                                    when (draggingRulerPart) {
                                        RulerDragPart.MOVE -> {
                                            currentOnUpdateRuler(
                                                targetRuler.id,
                                                canvasPt.x + rulerDragOffsetCanvas.x,
                                                canvasPt.y + rulerDragOffsetCanvas.y,
                                                null,
                                                null
                                            )
                                        }
                                        RulerDragPart.ROTATE -> {
                                            val deg = Math.toDegrees(
                                                atan2(
                                                    (canvasPt.y - targetRuler.centerY).toDouble(),
                                                    (canvasPt.x - targetRuler.centerX).toDouble()
                                                )
                                            ).toFloat()
                                            currentOnUpdateRuler(targetRuler.id, null, null, deg, null)
                                        }
                                        RulerDragPart.RADIUS -> {
                                            val newRadius = hypot(
                                                canvasPt.x - targetRuler.centerX,
                                                canvasPt.y - targetRuler.centerY
                                            ).coerceIn(30f, 1200f)
                                            currentOnUpdateRuler(targetRuler.id, null, null, null, newRadius)
                                        }
                                        null -> Unit
                                    }
                                }
                                changes.forEach { it.consume() }
                            } else if (event.type == PointerEventType.Move && brushHoldTriggered) {
                                currentOnBrushHoldEyedropperMove(canvasPt)
                                changes.forEach { it.consume() }
                            } else if (event.type == PointerEventType.Move && pendingTapTool != null) {
                                if (hypot(pos.x - tapDownScreenPos.x, pos.y - tapDownScreenPos.y) > tapTouchSlopPx) {
                                    tapCanceled = true
                                    pendingTapTool = null
                                }
                                changes.forEach { it.consume() }
                            } else if (event.type == PointerEventType.Move && activeSingleStroke) {
                                if (brushHoldPending &&
                                    hypot(pos.x - brushHoldStartScreenPos.x, pos.y - brushHoldStartScreenPos.y) > holdTouchSlopPx
                                ) {
                                    // Cancel hold-eyedropper when user moves to paint
                                    brushHoldPending = false
                                }
                                when (state.activeTool) {
                                    StudioTool.LASSO -> {
                                        // Raw responsive tracking so selection lasso hugs exactly what the user traces
                                        val last = lassoPoints.lastOrNull()
                                        if (last == null || hypot(canvasPt.x - last.x, canvasPt.y - last.y) >= 1.2f) {
                                            lassoPoints.add(PointF(canvasPt.x, canvasPt.y))
                                        }
                                    }
                                    StudioTool.LASSO_FILL -> {
                                        val last = lassoPoints.lastOrNull()
                                        val smoothed = com.example.engine.StrokeStabilizer.smooth(
                                            previous = last,
                                            raw = canvasPt,
                                            level = state.currentStabilizerLevel
                                        )
                                        if (last == null || hypot(smoothed.x - last.x, smoothed.y - last.y) >= 1.5f) {
                                            lassoPoints.add(smoothed)
                                        }
                                    }
                                    StudioTool.MANGA_FRAME, StudioTool.SHAPE -> shapeDragEnd = canvasPt
                                    StudioTool.TRANSFORM -> {
                                        val t = state.transformState
                                        if (resizingTransformCorner && t != null) {
                                            val centerX = project.width / 2f + t.offsetX
                                            val centerY = project.height / 2f + t.offsetY
                                            val currDist = hypot(canvasPt.x - centerX, canvasPt.y - centerY).coerceAtLeast(8f)
                                            val ratio = (currDist / prevCornerDistCanvas).coerceIn(0.65f, 1.5f)
                                            currentOnUpdateTransformDelta(0f, 0f, ratio, 0f)
                                            prevCornerDistCanvas = currDist
                                        } else {
                                            val dxCanvas = canvasPt.x - prevTransformCanvasPt.x
                                            val dyCanvas = canvasPt.y - prevTransformCanvasPt.y
                                            currentOnUpdateTransformDelta(dxCanvas, dyCanvas, 1f, 0f)
                                            prevTransformCanvasPt = canvasPt
                                        }
                                    }
                                    StudioTool.BRUSH, StudioTool.ERASER, StudioTool.SMUDGE, StudioTool.BLUR -> {
                                        activeCursorCanvasPos = canvasPt
                                        currentOnStrokeMove(canvasPt)
                                    }
                                    else -> currentOnStrokeMove(canvasPt)
                                }
                                changes.forEach { it.consume() }
                            }
                        } else if (pressed.isEmpty()) {
                            val hasActiveHover = changes.any {
                                (it.type == PointerType.Stylus || it.type == PointerType.Eraser || it.type == PointerType.Mouse) &&
                                    event.type != PointerEventType.Exit
                            }
                            if (!hasActiveHover) {
                                activeCursorCanvasPos = null
                            }
                            brushHoldPending = false
                            if (brushHoldTriggered) {
                                brushHoldTriggered = false
                                currentOnBrushHoldEyedropperEnd()
                            }
                            val elapsed = System.currentTimeMillis() - gestureStartTime
                            if (multiTouchActive && elapsed < 260L && totalFingerMove < 24f && maxFingersInGesture >= 3) {
                                currentOnThreeFingerRedo()
                            }
                            val tapTool = pendingTapTool
                            if (tapTool != null && !multiTouchActive && maxFingersInGesture == 1 && !tapCanceled && elapsed <= 450L) {
                                when (tapTool) {
                                    StudioTool.BUCKET, StudioTool.MAGIC_WAND -> currentOnStrokeBegin(tapDownCanvasPt)
                                    StudioTool.TEXT -> currentOnRequestTextAt(tapDownCanvasPt)
                                    else -> Unit
                                }
                            }
                            if (activeSingleStroke) {
                                val lastPos = changes.firstOrNull()?.position ?: Offset.Zero
                                val canvasPt = screenToCanvas(lastPos.x, lastPos.y)
                                when (state.activeTool) {
                                    StudioTool.LASSO -> {
                                        val last = lassoPoints.lastOrNull()
                                        if (last == null || hypot(canvasPt.x - last.x, canvasPt.y - last.y) >= 1.2f) {
                                            lassoPoints.add(PointF(canvasPt.x, canvasPt.y))
                                        }
                                        currentOnCommitLasso(lassoPoints.toList())
                                        lassoPoints.clear()
                                    }
                                    StudioTool.LASSO_FILL -> {
                                        currentOnCommitLassoFill(lassoPoints.toList())
                                        lassoPoints.clear()
                                    }
                                    StudioTool.MANGA_FRAME -> {
                                        val start = shapeDragStart
                                        val end = shapeDragEnd
                                        if (start != null && end != null) {
                                            currentOnCommitShapeOrPanel(start, end, true)
                                        }
                                        shapeDragStart = null
                                        shapeDragEnd = null
                                    }
                                    StudioTool.SHAPE -> {
                                        val start = shapeDragStart
                                        val end = shapeDragEnd
                                        if (start != null && end != null) {
                                            currentOnCommitShapeOrPanel(start, end, false)
                                        }
                                        shapeDragStart = null
                                        shapeDragEnd = null
                                    }
                                    else -> {
                                        shapeDragStart = null
                                        shapeDragEnd = null
                                        currentOnStrokeEnd(canvasPt)
                                    }
                                }
                            }
                            activeSingleStroke = false
                            multiTouchActive = false
                            pendingTapTool = null
                            tapCanceled = false
                            draggingRulerId = null
                            draggingRulerPart = null
                            resizingTransformCorner = false
                            rotationUnlocked = false
                            cumulativeRotation = 0f
                            maxFingersInGesture = 0
                        }
                        prevPressedCount = pressed.size
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read tick to force live canvas redraw on every brushstroke
            val tick = uiState.canvasTick
            if (tick < 0L) return@Canvas

            val fitScale = minOf(
                (size.width * 0.9f) / project.width.toFloat(),
                (size.height * 0.85f) / project.height.toFloat()
            ).coerceAtLeast(0.05f)
            val totalScale = fitScale * viewport.scale
            val cx = size.width / 2f + viewport.offsetX
            val cy = size.height / 2f + viewport.offsetY

            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                nc.save()
                nc.translate(cx, cy)
                nc.rotate(viewport.rotationDeg)
                nc.scale(
                    if (viewport.flipH) -totalScale else totalScale,
                    if (viewport.flipV) -totalScale else totalScale
                )
                nc.translate(-project.width / 2f, -project.height / 2f)

                // Drop shadow under artboard
                nc.drawRect(8f, 10f, project.width + 8f, project.height + 10f, shadowPaint)

                // Artboard background or transparency checkerboard
                drawArtboardBackground(
                    canvas = nc,
                    width = project.width,
                    height = project.height,
                    style = uiState.backgroundStyle,
                    solidPaint = solidBgPaint,
                    checkerPaint = checkerPaint
                )

                // Compute visible canvas-space bounding rect for fast vector viewport culling
                val visibleWorldBounds = computeVisibleWorldBounds(
                    viewWidth = size.width,
                    viewHeight = size.height,
                    canvasWidth = project.width,
                    canvasHeight = project.height,
                    viewport = viewport,
                    totalScale = totalScale
                )

                // Clip artboard content strictly to canvas bounds so strokes never bleed outside
                nc.save()
                nc.clipRect(0f, 0f, project.width.toFloat(), project.height.toFloat())

                // Draw layer stack with isolated offscreen buffer & per-layer blend modes
                val activeTransform = uiState.transformState
                val useLiveVectors = totalScale > 1.05f
                LayerBlendCompositor.drawLayerStack(
                    canvas = nc,
                    layers = uiState.layers,
                    width = project.width,
                    height = project.height,
                    isVisible = { layer -> uiState.isLayerEffectivelyVisible(layer) },
                    effectiveAlpha = { layer ->
                        val isFolderTarget = activeTransform != null &&
                            !activeTransform.isSelectionTransform &&
                            uiState.activeTool == StudioTool.TRANSFORM &&
                            layer.id in activeTransform.folderLayerIds
                        val isTransformTarget = activeTransform != null &&
                            !activeTransform.isSelectionTransform &&
                            uiState.activeTool == StudioTool.TRANSFORM &&
                            activeTransform.targetFolderId == null &&
                            layer.id == uiState.activeLayer?.id
                        when {
                            isFolderTarget -> {
                                (layer.opacity * activeTransform!!.opacity * 255f).toInt().coerceIn(0, 255)
                            }
                            isTransformTarget -> {
                                val folderOpacity = layer.folderId?.let { fId ->
                                    uiState.folders.firstOrNull { it.id == fId }?.opacity
                                } ?: 1f
                                (activeTransform!!.opacity * folderOpacity * 255f).toInt().coerceIn(0, 255)
                            }
                            else -> {
                                (uiState.effectiveLayerOpacity(layer) * 255f).toInt().coerceIn(0, 255)
                            }
                        }
                    },
                    layerPaint = layerPaint,
                    drawLayerBitmap = { targetCanvas, layer, idx, p ->
                        drawSingleLayerBitmap(
                            nc = targetCanvas,
                            layer = layer,
                            isActive = idx == uiState.activeLayerIndex,
                            uiState = uiState,
                            paint = p,
                            w = project.width,
                            h = project.height,
                            useLiveVectors = useLiveVectors,
                            visibleWorldBounds = visibleWorldBounds
                        )
                    }
                )

                // Live Shape / Manga frame drag preview
                val sStart = shapeDragStart
                val sEnd = shapeDragEnd
                if (sStart != null && sEnd != null) {
                    val isManga = uiState.activeTool == StudioTool.MANGA_FRAME
                    previewPaint.color = uiState.activeColor.toArgb()
                    previewPaint.alpha = if (isManga) 255 else (uiState.brushOpacity * 255).toInt().coerceIn(20, 255)
                    previewPaint.style = if (!isManga && uiState.shapeFilled && uiState.shapeAssist != ShapeAssistType.LINE) {
                        Paint.Style.FILL
                    } else {
                        Paint.Style.STROKE
                    }
                    previewPaint.strokeWidth = uiState.brushSize.coerceAtLeast(3f)
                    when {
                        isManga -> {
                            nc.drawRect(
                                minOf(sStart.x, sEnd.x), minOf(sStart.y, sEnd.y),
                                maxOf(sStart.x, sEnd.x), maxOf(sStart.y, sEnd.y),
                                previewPaint
                            )
                        }
                        uiState.shapeAssist == ShapeAssistType.LINE -> {
                            nc.drawLine(sStart.x, sStart.y, sEnd.x, sEnd.y, previewPaint)
                        }
                        uiState.shapeAssist == ShapeAssistType.CIRCLE -> {
                            nc.drawOval(
                                minOf(sStart.x, sEnd.x), minOf(sStart.y, sEnd.y),
                                maxOf(sStart.x, sEnd.x), maxOf(sStart.y, sEnd.y),
                                previewPaint
                            )
                        }
                        uiState.shapeAssist == ShapeAssistType.TRIANGLE -> {
                            nc.drawPath(BrushEngine.buildTrianglePath(sStart, sEnd), previewPaint)
                        }
                        uiState.shapeAssist == ShapeAssistType.STAR -> {
                            nc.drawPath(BrushEngine.buildStarPath(sStart, sEnd), previewPaint)
                        }
                        else -> {
                            nc.drawRect(
                                minOf(sStart.x, sEnd.x), minOf(sStart.y, sEnd.y),
                                maxOf(sStart.x, sEnd.x), maxOf(sStart.y, sEnd.y),
                                previewPaint
                            )
                        }
                    }
                }
                nc.restore()

                // Live Transform bounding box & corner resize handles
                if (uiState.activeTool == StudioTool.TRANSFORM && activeTransform != null) {
                    val boxW = if (activeTransform.boxWidth > 0f) activeTransform.boxWidth else project.width.toFloat()
                    val boxH = if (activeTransform.boxHeight > 0f) activeTransform.boxHeight else project.height.toFloat()
                    val corners = BrushEngine.computeTransformCorners(
                        boxWidth = boxW,
                        boxHeight = boxH,
                        canvasWidth = project.width,
                        canvasHeight = project.height,
                        offsetX = activeTransform.offsetX,
                        offsetY = activeTransform.offsetY,
                        scale = activeTransform.scale,
                        rotationDeg = activeTransform.rotationDeg,
                        flipH = activeTransform.flipH,
                        flipV = activeTransform.flipV
                    )
                    transformBoxPath.rewind()
                    transformBoxPath.moveTo(corners[0], corners[1])
                    transformBoxPath.lineTo(corners[2], corners[3])
                    transformBoxPath.lineTo(corners[4], corners[5])
                    transformBoxPath.lineTo(corners[6], corners[7])
                    transformBoxPath.close()

                    transformBoxWhitePaint.strokeWidth = 4f / totalScale
                    nc.drawPath(transformBoxPath, transformBoxWhitePaint)
                    transformBoxPaint.strokeWidth = 2.2f / totalScale
                    nc.drawPath(transformBoxPath, transformBoxPaint)

                    val handleRadius = (10f * density) / totalScale
                    transformHandleStrokePaint.strokeWidth = (2.6f * density) / totalScale
                    for (i in 0 until 4) {
                        val cx = corners[i * 2]
                        val cy = corners[i * 2 + 1]
                        nc.drawCircle(cx, cy, handleRadius, transformHandleFillPaint)
                        nc.drawCircle(cx, cy, handleRadius, transformHandleStrokePaint)
                    }
                    // Center pivot marker
                    val pivotX = project.width / 2f + activeTransform.offsetX
                    val pivotY = project.height / 2f + activeTransform.offsetY
                    nc.drawCircle(pivotX, pivotY, (5f * density) / totalScale, transformHandleFillPaint)
                    nc.drawCircle(pivotX, pivotY, (5f * density) / totalScale, transformHandleStrokePaint)
                }

                // Selection subtle outside mask + marching ants path
                uiState.selectionPath?.let { rawSelPath ->
                    if (!rawSelPath.isEmpty && uiState.activeTool != StudioTool.TRANSFORM) {
                        val maskPath = Path().apply {
                            fillType = Path.FillType.EVEN_ODD
                            addRect(0f, 0f, project.width.toFloat(), project.height.toFloat(), Path.Direction.CW)
                            addPath(rawSelPath)
                        }
                        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = 0x3A0E1017
                            style = Paint.Style.FILL
                        }
                        nc.drawPath(maskPath, maskPaint)
                    }
                }
                composeSelectionPath?.let { composePath ->
                    if (uiState.activeTool != StudioTool.TRANSFORM) {
                        drawPath(
                            path = composePath,
                            color = Color.White,
                            style = Stroke(width = 2.5f / totalScale)
                        )
                        drawPath(
                            path = composePath,
                            color = Color(0xFF0E1017),
                            style = Stroke(
                                width = 2.5f / totalScale,
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(14f / totalScale, 14f / totalScale),
                                    phase = dashPhase / totalScale
                                )
                            )
                        )
                    }
                }

                // Live Lasso / Lasso Fill in-progress path
                if (lassoPoints.size > 1) {
                    val isLassoFill = uiState.activeTool == StudioTool.LASSO_FILL
                    lassoScratchPath.rewind()
                    lassoScratchPath.moveTo(lassoPoints[0].x, lassoPoints[0].y)
                    for (i in 1 until lassoPoints.size) {
                        lassoScratchPath.lineTo(lassoPoints[i].x, lassoPoints[i].y)
                    }
                    if (isLassoFill && lassoPoints.size >= 3) {
                        nc.save()
                        nc.clipRect(0f, 0f, project.width.toFloat(), project.height.toFloat())
                        lassoScratchPath.close()
                        val isLassoErase = uiState.lassoFillEraseMode
                        val baseColor = if (isLassoErase) 0xFFFB7185.toInt() else uiState.activeColor.toArgb()
                        val previewAlpha = (uiState.brushOpacity.coerceIn(0.08f, 1f) * if (isLassoErase) 160f else 200f).toInt().coerceIn(28, 220)
                        lassoFillPreviewPaint.color = baseColor
                        lassoFillPreviewPaint.alpha = previewAlpha

                        val symCount = BrushEngine.generateSymmetryTransformsForRulers(
                            lassoPoints[0],
                            uiState.rulers,
                            project.width,
                            project.height
                        ).size
                        if (symCount <= 1) {
                            nc.drawPath(lassoScratchPath, lassoFillPreviewPaint)
                            lassoOutlineWhitePaint.strokeWidth = 3.2f / totalScale
                            lassoPaint.strokeWidth = 1.6f / totalScale
                            nc.drawPath(lassoScratchPath, lassoOutlineWhitePaint)
                            nc.drawPath(lassoScratchPath, lassoPaint)
                        } else {
                            val perBranch = List(symCount) { ArrayList<PointF>(lassoPoints.size) }
                            for (pt in lassoPoints) {
                                val t = BrushEngine.generateSymmetryTransformsForRulers(pt, uiState.rulers, project.width, project.height)
                                for (b in 0 until minOf(symCount, t.size)) {
                                    perBranch[b].add(t[b])
                                }
                            }
                            lassoOutlineWhitePaint.strokeWidth = 3.2f / totalScale
                            lassoPaint.strokeWidth = 1.6f / totalScale
                            for (branch in perBranch) {
                                if (branch.size < 3) continue
                                lassoScratchPath.rewind()
                                lassoScratchPath.moveTo(branch[0].x, branch[0].y)
                                for (i in 1 until branch.size) lassoScratchPath.lineTo(branch[i].x, branch[i].y)
                                lassoScratchPath.close()
                                nc.drawPath(lassoScratchPath, lassoFillPreviewPaint)
                                nc.drawPath(lassoScratchPath, lassoOutlineWhitePaint)
                                nc.drawPath(lassoScratchPath, lassoPaint)
                            }
                        }
                        nc.restore()
                    } else {
                        lassoPaint.strokeWidth = 3f / totalScale
                        nc.drawPath(lassoScratchPath, lassoPaint)
                    }
                }

                // All active Ruler / Symmetry / Kaleidoscope overlays with touch handles
                val activeId = uiState.activeRuler?.id
                uiState.rulers.forEach { ruler ->
                    drawRulerGuide(
                        ruler = ruler,
                        isActive = ruler.id == activeId,
                        isMoveMode = uiState.isMovingRulerMode,
                        w = project.width.toFloat(),
                        h = project.height.toFloat(),
                        totalScale = totalScale
                    )
                }

                // Live Brush / Eraser Cursor Circle on canvas while touching
                val cursorPt = activeCursorCanvasPos
                if (cursorPt != null && (uiState.activeTool == StudioTool.ERASER || uiState.activeTool == StudioTool.BRUSH || uiState.activeTool == StudioTool.SMUDGE || uiState.activeTool == StudioTool.BLUR)) {
                    val radius = (uiState.currentStrokeSize / 2f).coerceAtLeast(1f)
                    val isErasing = uiState.activeTool == StudioTool.ERASER
                    val ringColor = if (isErasing) Color(0xFFFB7185) else Color(0xFF38BDF8)
                    val centerOffset = Offset(cursorPt.x, cursorPt.y)

                    if (isErasing) {
                        drawCircle(
                            color = ringColor.copy(alpha = 0.14f),
                            radius = radius,
                            center = centerOffset
                        )
                        if (abs(totalScale - cachedEraserDashScale) > 0.01f || cachedEraserDashEffect == null) {
                            cachedEraserDashScale = totalScale
                            cachedEraserDashEffect = PathEffect.dashPathEffect(
                                floatArrayOf(10f / totalScale, 8f / totalScale),
                                0f
                            )
                        }
                    }
                    drawCircle(
                        color = Color.White,
                        radius = radius,
                        center = centerOffset,
                        style = Stroke(width = (3.4f / totalScale).coerceAtLeast(0.03f))
                    )
                    drawCircle(
                        color = ringColor,
                        radius = radius,
                        center = centerOffset,
                        style = Stroke(
                            width = (2.0f / totalScale).coerceAtLeast(0.02f),
                            pathEffect = if (isErasing) cachedEraserDashEffect else null
                        )
                    )
                }

                nc.restore()
            }

            // Centered Size & Opacity Preview Circle when adjusting Brush/Eraser sliders
            if (showSizePreviewOverlay) {
                val maxPreviewR = (minOf(size.width, size.height) * 0.42f).coerceAtLeast(24f)
                val previewRadius = ((uiState.currentStrokeSize / 2f) * totalScale).coerceIn(4f, maxPreviewR)
                val center = Offset(size.width / 2f, size.height / 2f)
                val isErasing = uiState.activeTool == StudioTool.ERASER
                val ringColor = if (isErasing) Color(0xFFFB7185) else Color(0xFF38BDF8)
                val fillColor = if (isErasing) {
                    ringColor.copy(alpha = 0.22f * uiState.currentStrokeOpacity)
                } else {
                    uiState.activeColor.copy(alpha = uiState.currentStrokeOpacity)
                }

                drawCircle(
                    color = fillColor,
                    radius = previewRadius,
                    center = center
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.55f),
                    radius = previewRadius + 1.5f,
                    center = center,
                    style = Stroke(width = 4f)
                )
                drawCircle(
                    color = Color.White,
                    radius = previewRadius,
                    center = center,
                    style = Stroke(width = 2.5f)
                )
                drawCircle(
                    color = ringColor,
                    radius = previewRadius,
                    center = center,
                    style = Stroke(
                        width = 2f,
                        pathEffect = if (isErasing) loupeEraserDash else null
                    )
                )
            }

            // Floating Eyedropper Loupe
            val dropColor = uiState.eyedropperColor
            val dropPos = uiState.eyedropperCanvasPos
            if (dropColor != null && dropPos != null) {
                val loupeCenter = Offset(size.width / 2f, 110f)
                drawCircle(color = dropColor, radius = 44f, center = loupeCenter)
                drawCircle(color = Color.White, radius = 44f, center = loupeCenter, style = Stroke(width = 5f))
                drawCircle(color = Color.Black, radius = 49f, center = loupeCenter, style = Stroke(width = 2f))
            }
        }
    }
}

@Composable
private fun rememberMarchingDashPhase(): Float {
    val marchingTransition = rememberInfiniteTransition(label = "marchingAnts")
    val dashPhase by marchingTransition.animateFloat(
        initialValue = 0f,
        targetValue = 28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dashPhase"
    )
    return dashPhase
}

private fun createCheckerboardPaint(): Paint {
    val cell = 32
    val tile = Bitmap.createBitmap(cell * 2, cell * 2, Bitmap.Config.ARGB_8888)
    val tileCanvas = android.graphics.Canvas(tile)
    val light = Paint().apply { color = android.graphics.Color.rgb(225, 228, 235) }
    val dark = Paint().apply { color = android.graphics.Color.rgb(185, 190, 200) }
    tileCanvas.drawRect(0f, 0f, (cell * 2).toFloat(), (cell * 2).toFloat(), light)
    tileCanvas.drawRect(cell.toFloat(), 0f, (cell * 2).toFloat(), cell.toFloat(), dark)
    tileCanvas.drawRect(0f, cell.toFloat(), cell.toFloat(), (cell * 2).toFloat(), dark)
    return Paint().apply {
        shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
}

private fun drawArtboardBackground(
    canvas: android.graphics.Canvas,
    width: Int,
    height: Int,
    style: CanvasBackgroundStyle,
    solidPaint: Paint,
    checkerPaint: Paint
) {
    if (style != CanvasBackgroundStyle.TRANSPARENT) {
        solidPaint.color = style.colorInt
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), solidPaint)
    } else {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), checkerPaint)
    }
}

private fun computeVisibleWorldBounds(
    viewWidth: Float,
    viewHeight: Float,
    canvasWidth: Int,
    canvasHeight: Int,
    viewport: ViewportTransform,
    totalScale: Float
): RectF {
    val safeScale = totalScale.coerceAtLeast(0.05f)
    val cx = viewWidth / 2f + viewport.offsetX
    val cy = viewHeight / 2f + viewport.offsetY
    val rad = Math.toRadians(-viewport.rotationDeg.toDouble())
    val cosR = cos(rad).toFloat()
    val sinR = sin(rad).toFloat()
    val sxScale = if (viewport.flipH) -safeScale else safeScale
    val syScale = if (viewport.flipV) -safeScale else safeScale

    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY

    val cornersX = floatArrayOf(0f, viewWidth, viewWidth, 0f)
    val cornersY = floatArrayOf(0f, 0f, viewHeight, viewHeight)
    for (i in 0 until 4) {
        val dx = cornersX[i] - cx
        val dy = cornersY[i] - cy
        val rx = dx * cosR - dy * sinR
        val ry = dx * sinR + dy * cosR
        val wx = rx / sxScale + canvasWidth / 2f
        val wy = ry / syScale + canvasHeight / 2f
        if (wx < minX) minX = wx
        if (wy < minY) minY = wy
        if (wx > maxX) maxX = wx
        if (wy > maxY) maxY = wy
    }
    val pad = (24f / safeScale).coerceAtLeast(2f)
    return RectF(
        (minX - pad).coerceIn(0f, canvasWidth.toFloat()),
        (minY - pad).coerceIn(0f, canvasHeight.toFloat()),
        (maxX + pad).coerceIn(0f, canvasWidth.toFloat()),
        (maxY + pad).coerceIn(0f, canvasHeight.toFloat())
    )
}

private fun drawSingleLayerBitmap(
    nc: android.graphics.Canvas,
    layer: com.example.model.CanvasLayer,
    isActive: Boolean,
    uiState: StudioUiState,
    paint: Paint,
    w: Int,
    h: Int,
    useLiveVectors: Boolean,
    visibleWorldBounds: RectF
) {
    val t = uiState.transformState
    val isFolderTransformTarget = t != null &&
        uiState.activeTool == StudioTool.TRANSFORM &&
        t.targetFolderId != null &&
        layer.id in t.folderLayerIds
    val isSingleTransformTarget = isActive &&
        uiState.activeTool == StudioTool.TRANSFORM &&
        t != null &&
        t.targetFolderId == null
    if ((isFolderTransformTarget || isSingleTransformTarget) && t != null) {
        if (t.isSelectionTransform && layer.id in t.vectorSelectionInsideIds) {
            val insideIds = t.vectorSelectionInsideIds[layer.id].orEmpty()
            val savedAlpha = paint.alpha
            val baseSplit = t.vectorSelectionBaseSplits[layer.id]
            if (baseSplit != null && !baseSplit.second.isRecycled) {
                paint.alpha = 255
                nc.drawBitmap(baseSplit.second, 0f, 0f, paint)
            }
            // Draw unselected vectors crisply in place
            for (el in layer.vectorElements) {
                if (el.id !in insideIds) {
                    VectorRenderer.drawElement(nc, w, h, el)
                }
            }
            // Draw selected vectors + optional base patch transformed live at full vector resolution
            val relMatrix = android.graphics.Matrix().apply {
                postTranslate(-(w / 2f + t.initialOffsetX), -(h / 2f + t.initialOffsetY))
                postScale(if (t.flipH) -t.scale else t.scale, if (t.flipV) -t.scale else t.scale)
                postRotate(t.rotationDeg)
                postTranslate(w / 2f + t.offsetX, h / 2f + t.offsetY)
            }
            val floatPaint = Paint(paint).apply {
                alpha = (t.opacity.coerceIn(0.05f, 1f) * 255f).toInt().coerceIn(1, 255)
            }
            val layerSave = nc.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), floatPaint)
            if (baseSplit != null && !baseSplit.first.isRecycled) {
                val boxW = if (t.boxWidth > 0f) t.boxWidth else baseSplit.first.width.toFloat()
                val boxH = if (t.boxHeight > 0f) t.boxHeight else baseSplit.first.height.toFloat()
                BrushEngine.drawTransformedBitmap(
                    canvas = nc,
                    source = baseSplit.first,
                    boxWidth = boxW,
                    boxHeight = boxH,
                    canvasWidth = w,
                    canvasHeight = h,
                    offsetX = t.offsetX,
                    offsetY = t.offsetY,
                    scale = t.scale,
                    rotationDeg = t.rotationDeg,
                    flipH = t.flipH,
                    flipV = t.flipV,
                    paint = paint.apply { alpha = 255 }
                )
            }
            nc.save()
            nc.concat(relMatrix)
            for (el in layer.vectorElements) {
                if (el.id in insideIds) {
                    VectorRenderer.drawElement(nc, w, h, el)
                }
            }
            nc.restore()
            nc.restoreToCount(layerSave)
            paint.alpha = savedAlpha
        } else if (t.isSelectionTransform) {
            val pair = if (isFolderTransformTarget) {
                t.folderSelectionSnapshots[layer.id]
            } else {
                val s = t.sourceBitmap
                val o = t.baseBitmapOutsideSelection
                if (s != null && o != null) s to o else null
            }
            val savedAlpha = paint.alpha
            if (pair != null) {
                val (srcBitmap, outsideBitmap) = pair
                if (!outsideBitmap.isRecycled) {
                    paint.alpha = 255
                    nc.drawBitmap(outsideBitmap, 0f, 0f, paint)
                }
                if (!srcBitmap.isRecycled) {
                    paint.alpha = (t.opacity.coerceIn(0.05f, 1f) * 255f).toInt().coerceIn(1, 255)
                    val boxW = if (t.boxWidth > 0f) t.boxWidth else srcBitmap.width.toFloat()
                    val boxH = if (t.boxHeight > 0f) t.boxHeight else srcBitmap.height.toFloat()
                    BrushEngine.drawTransformedBitmap(
                        canvas = nc,
                        source = srcBitmap,
                        boxWidth = boxW,
                        boxHeight = boxH,
                        canvasWidth = w,
                        canvasHeight = h,
                        offsetX = t.offsetX,
                        offsetY = t.offsetY,
                        scale = t.scale,
                        rotationDeg = t.rotationDeg,
                        flipH = t.flipH,
                        flipV = t.flipV,
                        paint = paint
                    )
                }
            }
            paint.alpha = savedAlpha
        } else if (layer.vectorElements.isNotEmpty() && t.sourceBitmap == null) {
            // Render vector layer/folder directly through transform matrix so preview NEVER pixelates
            val fullMatrix = BrushEngine.computeTransformMatrix(
                srcWidth = w,
                srcHeight = h,
                boxWidth = w.toFloat(),
                boxHeight = h.toFloat(),
                canvasWidth = w,
                canvasHeight = h,
                offsetX = t.offsetX,
                offsetY = t.offsetY,
                scale = t.scale,
                rotationDeg = t.rotationDeg,
                flipH = t.flipH,
                flipV = t.flipV
            )
            val layerSave = nc.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), paint)
            nc.concat(fullMatrix)
            val base = layer.vectorBaseBitmap
            if (base != null && !base.isRecycled) {
                nc.drawBitmap(base, 0f, 0f, null)
            }
            for (el in layer.vectorElements) {
                VectorRenderer.drawElement(nc, w, h, el)
            }
            nc.restoreToCount(layerSave)
        } else {
            val srcBitmap = if (isFolderTransformTarget) {
                t.folderFullSnapshots[layer.id]?.takeIf { !it.isRecycled } ?: layer.bitmap
            } else {
                if (t.sourceBitmap != null && !t.sourceBitmap.isRecycled) t.sourceBitmap else layer.bitmap
            }
            if (srcBitmap.isRecycled) return
            val boxW = if (t.boxWidth > 0f) t.boxWidth else w.toFloat()
            val boxH = if (t.boxHeight > 0f) t.boxHeight else h.toFloat()
            BrushEngine.drawTransformedBitmap(
                canvas = nc,
                source = srcBitmap,
                boxWidth = boxW,
                boxHeight = boxH,
                canvasWidth = w,
                canvasHeight = h,
                offsetX = t.offsetX,
                offsetY = t.offsetY,
                scale = t.scale,
                rotationDeg = t.rotationDeg,
                flipH = t.flipH,
                flipV = t.flipV,
                paint = paint
            )
        }
    } else {
        val activeStroke = if (isActive && layer.id == uiState.activeVectorLayerId) uiState.activeVectorStroke else null
        val shouldRenderVectors = (layer.vectorElements.isNotEmpty() && useLiveVectors) || activeStroke != null
        if (shouldRenderVectors) {
            VectorRenderer.drawLayerVectors(
                canvas = nc,
                layer = layer,
                canvasWidth = w,
                canvasHeight = h,
                paint = paint,
                visibleWorldBounds = visibleWorldBounds,
                activeStroke = activeStroke
            )
        } else {
            if (layer.bitmap.isRecycled) return
            nc.drawBitmap(layer.bitmap, 0f, 0f, paint)
        }
    }
}

private fun DrawScope.drawRulerGuide(
    ruler: RulerState,
    isActive: Boolean,
    isMoveMode: Boolean,
    w: Float,
    h: Float,
    totalScale: Float
) {
    if (ruler.mode == RulerMode.NONE) return
    val baseAlpha = if (isActive || isMoveMode) 0.88f else 0.48f
    val guideColor = when (ruler.mode) {
        RulerMode.SYMMETRY_VERTICAL, RulerMode.SYMMETRY_HORIZONTAL, RulerMode.SYMMETRY_QUAD ->
            Color(0xFFFB7185).copy(alpha = baseAlpha)
        RulerMode.KALEIDOSCOPE ->
            Color(0xFFFBBF24).copy(alpha = baseAlpha)
        else ->
            Color(0xFF38BDF8).copy(alpha = baseAlpha)
    }
    val strokeW = ((if (isActive) 2.5f else 1.8f) / totalScale).coerceAtLeast(0.02f)

    when (ruler.mode) {
        RulerMode.NONE -> Unit
        RulerMode.STRAIGHT -> {
            val rad = Math.toRadians(ruler.angleDegrees.toDouble())
            val dx = cos(rad).toFloat() * maxOf(w, h) * 1.6f
            val dy = sin(rad).toFloat() * maxOf(w, h) * 1.6f
            drawLine(
                color = guideColor,
                start = Offset(ruler.centerX - dx, ruler.centerY - dy),
                end = Offset(ruler.centerX + dx, ruler.centerY + dy),
                strokeWidth = strokeW
            )
            // Rotate handle along the straight ruler line
            val knobDist = 110f / totalScale
            val rotCenter = Offset(
                ruler.centerX + cos(rad).toFloat() * knobDist,
                ruler.centerY + sin(rad).toFloat() * knobDist
            )
            val rotR = (10.5f / totalScale).coerceAtLeast(0.15f)
            drawCircle(color = Color(0xFF0E1017), radius = rotR, center = rotCenter)
            drawCircle(color = guideColor, radius = rotR, center = rotCenter, style = Stroke(width = strokeW))
            drawCircle(color = Color.White, radius = rotR * 0.38f, center = rotCenter)
        }
        RulerMode.CIRCLE -> {
            drawCircle(
                color = guideColor,
                radius = ruler.radius,
                center = Offset(ruler.centerX, ruler.centerY),
                style = Stroke(width = strokeW)
            )
            // Radius resize handle on circumference
            val radCenter = Offset(ruler.centerX + ruler.radius, ruler.centerY)
            val radR = (10.5f / totalScale).coerceAtLeast(0.15f)
            drawCircle(color = Color(0xFF0E1017), radius = radR, center = radCenter)
            drawCircle(color = guideColor, radius = radR, center = radCenter, style = Stroke(width = strokeW))
            drawCircle(color = Color.White, radius = radR * 0.38f, center = radCenter)
        }
        RulerMode.RADIAL -> {
            val len = maxOf(w, h) * 1.5f
            for (i in 0 until 12) {
                val a = (i * PI / 6.0)
                drawLine(
                    color = guideColor.copy(alpha = baseAlpha * 0.65f),
                    start = Offset(ruler.centerX, ruler.centerY),
                    end = Offset(
                        ruler.centerX + (cos(a) * len).toFloat(),
                        ruler.centerY + (sin(a) * len).toFloat()
                    ),
                    strokeWidth = strokeW
                )
            }
        }
        RulerMode.SYMMETRY_VERTICAL -> {
            drawLine(
                color = guideColor,
                start = Offset(ruler.centerX, -h * 0.25f),
                end = Offset(ruler.centerX, h * 1.25f),
                strokeWidth = strokeW
            )
        }
        RulerMode.SYMMETRY_HORIZONTAL -> {
            drawLine(
                color = guideColor,
                start = Offset(-w * 0.25f, ruler.centerY),
                end = Offset(w * 1.25f, ruler.centerY),
                strokeWidth = strokeW
            )
        }
        RulerMode.SYMMETRY_QUAD -> {
            drawLine(guideColor, Offset(ruler.centerX, -h * 0.25f), Offset(ruler.centerX, h * 1.25f), strokeW)
            drawLine(guideColor, Offset(-w * 0.25f, ruler.centerY), Offset(w * 1.25f, ruler.centerY), strokeW)
        }
        RulerMode.KALEIDOSCOPE -> {
            val n = ruler.kaleidoscopeSegments.coerceIn(3, 12)
            val len = maxOf(w, h) * 1.5f
            for (i in 0 until n) {
                val a = (2.0 * PI * i / n)
                drawLine(
                    color = guideColor.copy(alpha = baseAlpha * 0.85f),
                    start = Offset(ruler.centerX, ruler.centerY),
                    end = Offset(
                        ruler.centerX + (cos(a) * len).toFloat(),
                        ruler.centerY + (sin(a) * len).toFloat()
                    ),
                    strokeWidth = strokeW
                )
            }
        }
    }

    // Center Move Handle (present on every ruler so touching & dragging moves any ruler)
    val handleCenter = Offset(ruler.centerX, ruler.centerY)
    val handleR = ((if (isActive) 14.5f else 12f) / totalScale).coerceAtLeast(0.2f)
    drawCircle(
        color = Color(0xDD0E1017),
        radius = handleR,
        center = handleCenter
    )
    drawCircle(
        color = if (isActive) Color.White else guideColor,
        radius = handleR,
        center = handleCenter,
        style = Stroke(width = strokeW)
    )
    val crossSpan = handleR * 0.55f
    drawLine(
        color = guideColor,
        start = Offset(handleCenter.x - crossSpan, handleCenter.y),
        end = Offset(handleCenter.x + crossSpan, handleCenter.y),
        strokeWidth = strokeW
    )
    drawLine(
        color = guideColor,
        start = Offset(handleCenter.x, handleCenter.y - crossSpan),
        end = Offset(handleCenter.x, handleCenter.y + crossSpan),
        strokeWidth = strokeW
    )
}
