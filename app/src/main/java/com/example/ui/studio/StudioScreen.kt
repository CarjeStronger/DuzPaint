package com.example.ui.studio

import android.content.Intent
import android.graphics.PointF
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.ShapeAssistType
import com.example.model.StudioTool
import com.example.ui.theme.resolveScreenLayoutProfile
import com.example.viewmodel.StudioEvent
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class ActiveSheet {
    NONE, TOOLS, BRUSHES, COLOR, LAYERS, FILTERS, RULERS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    projectId: String,
    viewModel: StudioViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var viewport by remember { mutableStateOf(ViewportTransform()) }
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var pendingTextPoint by remember { mutableStateOf<PointF?>(null) }
    var showTimelapseDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var toolsHidden by remember { mutableStateOf(false) }
    var sizePreviewActive by remember { mutableStateOf(false) }
    var sizePreviewTrigger by remember { mutableLongStateOf(0L) }
    var stylusEraserRestoreTool by remember { mutableStateOf<StudioTool?>(null) }

    LaunchedEffect(sizePreviewTrigger) {
        if (sizePreviewTrigger > 0L) {
            sizePreviewActive = true
            delay(1100L)
            sizePreviewActive = false
        }
    }

    val layerPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            activeSheet = ActiveSheet.NONE
            toolsHidden = false
            viewModel.importImageAsLayer(uri)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.setStudioSessionActive(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.setStudioSessionActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.setStudioSessionActive(true)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setStudioSessionActive(false)
        }
    }

    LaunchedEffect(projectId) {
        viewModel.loadProject(projectId)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is StudioEvent.Toast -> snackbarHostState.showSnackbar(event.message)
                is StudioEvent.NavigateBack -> onNavigateBack()
                is StudioEvent.ShareReady -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = event.mimeType
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Compartir obra de DuzPaint"))
                }
            }
        }
    }

    BackHandler {
        if (uiState.activeTool == StudioTool.TRANSFORM && uiState.transformState != null) {
            viewModel.cancelTransform()
        } else {
            viewModel.saveAndExit()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color(0xFF0B0D13),
        contentColor = Color.White
    ) { _ ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val profile = resolveScreenLayoutProfile(maxWidth, maxHeight)
            val horizontalSafeInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
            val topBarEndPad = if (profile.isCompactControls) 48.dp else 54.dp
            val topBarStartPad = if (profile.isCompactControls) 4.dp else 8.dp
            val contextualTopPad = if (profile.isShortLandscape) 48.dp else 54.dp
            val contextualStartPad = (if (profile.useSideToolRail) profile.sideToolRailReservedStartPadding else 8.dp)
            val contextualEndPad = if (profile.useSideToolRail) 56.dp else 8.dp

            if (uiState.isLoading) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                // Main multi-touch & stylus Canvas Surface
                StudioCanvasView(
                    uiState = uiState,
                    viewport = viewport,
                    showSizePreviewOverlay = sizePreviewActive,
                    onViewportChange = { viewport = it },
                    onSelectRuler = viewModel::selectRuler,
                    onUpdateRuler = { id, cx, cy, angleDeg, radius ->
                        viewModel.updateRulerParams(
                            rulerId = id,
                            centerX = cx,
                            centerY = cy,
                            angleDegrees = angleDeg,
                            radius = radius
                        )
                    },
                    onStrokeBegin = viewModel::onStrokeBegin,
                    onStrokeMove = viewModel::onStrokeMove,
                    onStrokeEnd = viewModel::onStrokeEnd,
                    onStrokeCancel = viewModel::onStrokeCancel,
                    onCommitLasso = viewModel::commitLassoPath,
                    onCommitLassoFill = viewModel::commitLassoFill,
                    onCommitShapeOrPanel = viewModel::commitShapeOrMangaPanel,
                    onRequestTextAt = { pt -> pendingTextPoint = pt },
                    onUpdateTransformDelta = { dxCanvas, dyCanvas, scaleFactor, rotDeg ->
                        val current = uiState.transformState
                        if (current != null) {
                            viewModel.updateTransform(
                                offsetX = current.offsetX + dxCanvas,
                                offsetY = current.offsetY + dyCanvas,
                                scale = current.scale * scaleFactor,
                                rotationDeg = current.rotationDeg + rotDeg
                            )
                        }
                    },
                    onTwoFingerUndo = viewModel::undo,
                    onThreeFingerRedo = viewModel::redo,
                    onBrushHoldEyedropperBegin = viewModel::activateBrushHoldEyedropper,
                    onBrushHoldEyedropperMove = viewModel::updateBrushHoldEyedropper,
                    onBrushHoldEyedropperEnd = viewModel::finishBrushHoldEyedropper,
                    onStylusEraserActiveChange = { tailActive ->
                        if (tailActive) {
                            val currentTool = uiState.activeTool
                            if (currentTool != StudioTool.ERASER && stylusEraserRestoreTool == null) {
                                stylusEraserRestoreTool = currentTool
                                viewModel.selectTool(StudioTool.ERASER)
                            }
                        } else {
                            stylusEraserRestoreTool?.let { restore ->
                                stylusEraserRestoreTool = null
                                viewModel.selectTool(restore)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Top Studio Control Bar (respects horizontal cutouts & centers on tablets)
                AnimatedVisibility(
                    visible = !toolsHidden,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(horizontalSafeInsets)
                        .statusBarsPadding()
                        .padding(start = topBarStartPad, end = topBarEndPad, top = 4.dp)
                ) {
                    StudioTopBar(
                        uiState = uiState,
                        viewport = viewport,
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onZoomBy = { factor ->
                            viewport = viewport.copy(scale = (viewport.scale * factor).coerceIn(0.15f, 64f))
                        },
                        onResetViewport = { viewport = ViewportTransform() },
                        onOpenRulers = { activeSheet = ActiveSheet.RULERS },
                        onOpenTimelapse = { showTimelapseDialog = true },
                        onSave = viewModel::saveNow,
                        onExport = { showExportDialog = true },
                        modifier = Modifier.widthIn(max = 680.dp)
                    )
                }

                // Persistent Hide / Show Tools Toggle Button (top-right)
                Surface(
                    color = if (toolsHidden) Color(0xD9141822) else MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shape = CircleShape,
                    border = BorderStroke(
                        1.dp,
                        if (toolsHidden) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(horizontalSafeInsets)
                        .statusBarsPadding()
                        .padding(top = 4.dp, end = 4.dp)
                ) {
                    IconButton(
                        onClick = { toolsHidden = !toolsHidden },
                        modifier = Modifier.testTag("btn_toggle_tools_visibility")
                    ) {
                        Icon(
                            imageVector = if (toolsHidden) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = if (toolsHidden) "Mostrar herramientas" else "Ocultar herramientas",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                // Canonical Vertical Left Tool Rail for Tablets, Graphic Tablets & Short Landscape Phones
                AnimatedVisibility(
                    visible = profile.useSideToolRail && !toolsHidden,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .windowInsetsPadding(horizontalSafeInsets)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(
                            start = 4.dp,
                            top = if (profile.isShortLandscape) 48.dp else 54.dp,
                            bottom = 8.dp
                        )
                ) {
                    StudioSideToolRail(
                        uiState = uiState,
                        compact = profile.isShortLandscape,
                        onSelectBrushMode = {
                            viewModel.selectTool(StudioTool.BRUSH)
                            sizePreviewTrigger = System.currentTimeMillis()
                        },
                        onSelectEraserMode = {
                            viewModel.selectTool(StudioTool.ERASER)
                            sizePreviewTrigger = System.currentTimeMillis()
                        },
                        onOpenTools = { activeSheet = ActiveSheet.TOOLS },
                        onOpenBrushes = { activeSheet = ActiveSheet.BRUSHES },
                        onOpenColor = { activeSheet = ActiveSheet.COLOR },
                        onOpenLayers = { activeSheet = ActiveSheet.LAYERS }
                    )
                }

                // Contextual Floating Bars (Selection / Transform / Bucket / Shape / Lasso)
                AnimatedVisibility(
                    visible = !toolsHidden,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(horizontalSafeInsets)
                        .statusBarsPadding()
                        .padding(
                            top = contextualTopPad,
                            start = contextualStartPad,
                            end = contextualEndPad
                        )
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                    if (uiState.selectionPath != null && uiState.activeTool != StudioTool.TRANSFORM) {
                        Surface(
                            color = Color(0xEE141822),
                            contentColor = Color.White,
                            shape = RoundedCornerShape(99.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                Text(
                                    text = "Selección",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(start = 4.dp, end = 2.dp)
                                )
                                IconButton(
                                    onClick = { viewModel.selectTool(StudioTool.TRANSFORM) },
                                    modifier = Modifier.testTag("btn_move_selection")
                                ) {
                                    Icon(
                                        Icons.Default.OpenWith,
                                        contentDescription = "Mover área seleccionada",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                IconButton(
                                    onClick = viewModel::deleteSelectedPixels,
                                    modifier = Modifier.testTag("btn_delete_selection")
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Borrar área seleccionada",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                IconButton(
                                    onClick = viewModel::clearSelection,
                                    modifier = Modifier.testTag("btn_clear_selection")
                                ) {
                                    Icon(
                                        Icons.Default.Deselect,
                                        contentDescription = "Deseleccionar",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.activeTool == StudioTool.SHAPE) {
                        Surface(
                            color = Color(0xEE141822),
                            contentColor = Color.White,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 560.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ShapeAssistType.entries.forEach { shape ->
                                    val selected = uiState.shapeAssist == shape
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.setShapeAssist(shape) },
                                        leadingIcon = {
                                            ShapeMiniGlyph(
                                                shape = shape,
                                                filled = uiState.shapeFilled && shape != ShapeAssistType.LINE,
                                                tint = Color.White
                                            )
                                        },
                                        label = { Text(shape.label, color = Color.White, maxLines = 1) },
                                        modifier = Modifier.testTag("shape_option_${shape.name.lowercase()}")
                                    )
                                }
                                if (uiState.shapeAssist != ShapeAssistType.LINE) {
                                    FilterChip(
                                        selected = uiState.shapeFilled,
                                        onClick = { viewModel.setShapeFilled(!uiState.shapeFilled) },
                                        label = { Text("Relleno", color = Color.White, maxLines = 1) },
                                        modifier = Modifier.testTag("shape_toggle_fill")
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.activeTool == StudioTool.LASSO_FILL) {
                        val lassoAccent = if (uiState.lassoFillEraseMode) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            color = Color(0xEE141822),
                            contentColor = Color.White,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, lassoAccent.copy(alpha = 0.75f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = !uiState.lassoFillEraseMode,
                                    onClick = { viewModel.setLassoFillEraseMode(false) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.FormatColorFill,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("Rellenar", color = Color.White, maxLines = 1) },
                                    modifier = Modifier.testTag("lasso_fill_mode_fill")
                                )
                                FilterChip(
                                    selected = uiState.lassoFillEraseMode,
                                    onClick = { viewModel.setLassoFillEraseMode(true) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.AutoFixNormal,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("Borrar", color = Color.White, maxLines = 1) },
                                    modifier = Modifier.testTag("lasso_fill_mode_erase")
                                )
                            }
                        }
                    }

                    if (uiState.rulers.isNotEmpty()) {
                        Surface(
                            color = Color(0xEE141822),
                            contentColor = Color.White,
                            shape = RoundedCornerShape(99.dp),
                            border = BorderStroke(
                                1.dp,
                                if (uiState.isMovingRulerMode) MaterialTheme.colorScheme.primary else Color(0xFF32394D)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Reglas (${uiState.rulers.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier
                                        .clickable { activeSheet = ActiveSheet.RULERS }
                                        .padding(horizontal = 4.dp)
                                )
                                FilterChip(
                                    selected = uiState.isMovingRulerMode,
                                    onClick = { viewModel.toggleMovingRulerMode() },
                                    leadingIcon = {
                                        Icon(Icons.Default.OpenWith, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    },
                                    label = { Text(if (uiState.isMovingRulerMode) "Mover activo" else "Mover", color = Color.White, maxLines = 1) },
                                    modifier = Modifier.testTag("chip_move_rulers_bar")
                                )
                                TextButton(
                                    onClick = { activeSheet = ActiveSheet.RULERS },
                                    modifier = Modifier.testTag("btn_bar_add_ruler")
                                ) {
                                    Text("+ Agregar", color = Color.White)
                                }
                            }
                        }
                    }

                    if (uiState.activeTool == StudioTool.BUCKET || uiState.activeTool == StudioTool.MAGIC_WAND) {
                        Surface(
                            color = Color(0xEE141822),
                            contentColor = Color.White,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, Color(0xFF32394D)),
                            modifier = Modifier.widthIn(max = 360.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Tolerancia: ${uiState.bucketTolerance}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Slider(
                                    value = uiState.bucketTolerance.toFloat(),
                                    onValueChange = { viewModel.setBucketTolerance(it.roundToInt()) },
                                    valueRange = 0f..110f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("slider_tolerance")
                                )
                            }
                        }
                    }
                }
                }

                // Center size & opacity badge while adjusting Brush/Eraser sliders
                if (sizePreviewActive) {
                    val isErasing = uiState.activeTool == StudioTool.ERASER
                    Surface(
                        color = Color(0xCC0E1017),
                        shape = RoundedCornerShape(99.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isErasing) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = (-88).dp)
                    ) {
                        Text(
                            text = if (isErasing) {
                                "Borr.: ${uiState.eraserSize.roundToInt()} px · Opac. ${(uiState.eraserOpacity * 100).roundToInt()}% · Est. ${uiState.eraserStabilizerLevel}"
                            } else {
                                "Pincel: ${uiState.brushSize.roundToInt()} px · Opac. ${(uiState.brushOpacity * 100).roundToInt()}% · Est. ${uiState.stabilizerLevel}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Bottom Ergonomic Dock (Transform panel while placing/transforming, otherwise adaptive Dock or Slider pill)
                val activeTransform = uiState.transformState
                val isTransforming = uiState.activeTool == StudioTool.TRANSFORM && activeTransform != null
                AnimatedVisibility(
                    visible = isTransforming || !toolsHidden,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(horizontalSafeInsets)
                        .navigationBarsPadding()
                        .padding(
                            start = if (profile.useSideToolRail && !isTransforming) profile.sideToolRailReservedStartPadding else 6.dp,
                            end = 6.dp,
                            top = 2.dp,
                            bottom = 4.dp
                        )
                ) {
                    if (isTransforming && activeTransform != null) {
                        TransformControlsPanel(
                            transform = activeTransform,
                            compact = profile.isCompactControls,
                            onScaleChange = { viewModel.updateTransform(scale = it) },
                            onOpacityChange = { viewModel.updateTransform(opacity = it) },
                            onToggleFlipH = { viewModel.updateTransform(flipH = !activeTransform.flipH) },
                            onToggleFlipV = { viewModel.updateTransform(flipV = !activeTransform.flipV) },
                            onRotate90 = { viewModel.updateTransform(rotationDeg = activeTransform.rotationDeg + 90f) },
                            onReset = viewModel::resetTransform,
                            onCancel = viewModel::cancelTransform,
                            onApply = viewModel::applyTransform
                        )
                    } else {
                        StudioBottomDock(
                            uiState = uiState,
                            showToolBar = !profile.useSideToolRail,
                            sliderMaxWidth = profile.studioSliderPanelMaxWidth,
                            onSizeChange = { newSize ->
                                viewModel.setActiveSize(newSize)
                                sizePreviewTrigger = System.currentTimeMillis()
                            },
                            onOpacityChange = { newOpacity ->
                                viewModel.setActiveOpacity(newOpacity)
                                sizePreviewTrigger = System.currentTimeMillis()
                            },
                            onStabilizerChange = { newLevel ->
                                viewModel.setStabilizer(newLevel)
                                sizePreviewTrigger = System.currentTimeMillis()
                            },
                            onSelectBrushMode = {
                                viewModel.selectTool(StudioTool.BRUSH)
                                sizePreviewTrigger = System.currentTimeMillis()
                            },
                            onSelectEraserMode = {
                                viewModel.selectTool(StudioTool.ERASER)
                                sizePreviewTrigger = System.currentTimeMillis()
                            },
                            onOpenTools = { activeSheet = ActiveSheet.TOOLS },
                            onOpenBrushes = { activeSheet = ActiveSheet.BRUSHES },
                            onOpenColor = { activeSheet = ActiveSheet.COLOR },
                            onOpenLayers = { activeSheet = ActiveSheet.LAYERS }
                        )
                    }
                }

                if (uiState.isBusy) {
                    Surface(
                        color = Color(0xAA0E1017),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp))
                            Text("Procesando...", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
    }

    // Bottom Sheets
    when (activeSheet) {
        ActiveSheet.NONE -> Unit
        ActiveSheet.TOOLS -> ToolsGridSheet(
            activeTool = uiState.activeTool,
            onSelectTool = { tool ->
                viewModel.selectTool(tool)
                activeSheet = ActiveSheet.NONE
            },
            onOpenFilters = {
                activeSheet = ActiveSheet.FILTERS
            },
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
        ActiveSheet.BRUSHES -> BrushStudioSheet(
            uiState = uiState,
            onSelectBrush = { brush, forEraser ->
                if (forEraser) {
                    viewModel.selectEraserBrush(brush)
                } else {
                    viewModel.selectBrush(brush)
                }
            },
            onStabilizerChange = { level, forEraser ->
                viewModel.setStabilizer(level, forEraser = forEraser)
            },
            onUpdateBrushAdjustments = viewModel::updateBrushAdjustments,
            onResetBrushAdjustments = viewModel::resetBrushAdjustments,
            onFadeInTaperChange = viewModel::setFadeInTaper,
            onOutlineColorChange = viewModel::selectOutlineColor,
            onOutlineWidthRatioChange = viewModel::setOutlineWidthRatio,
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
        ActiveSheet.COLOR -> ColorWheelSheet(
            activeColor = uiState.activeColor,
            recentColors = uiState.recentColors,
            customPalettes = uiState.customPalettes,
            onSelectColor = viewModel::selectColor,
            onCreateCustomPalette = viewModel::createCustomPalette,
            onRenameCustomPalette = viewModel::renameCustomPalette,
            onDeleteCustomPalette = viewModel::deleteCustomPalette,
            onAddColorToCustomPalette = viewModel::addColorToCustomPalette,
            onRemoveColorFromCustomPalette = viewModel::removeColorFromCustomPalette,
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
        ActiveSheet.LAYERS -> LayersSheet(
            uiState = uiState,
            onSelectLayer = viewModel::selectLayer,
            onAddLayer = { clipped -> viewModel.addNewLayer(clipped) },
            onAddLayerToFolder = { folderId -> viewModel.addNewLayer(clippedMask = false, folderId = folderId) },
            onRenameLayer = viewModel::renameLayer,
            onImportImageLayer = {
                layerPhotoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onDuplicateLayer = viewModel::duplicateLayer,
            onDeleteLayer = viewModel::deleteLayer,
            onMoveLayer = viewModel::moveLayer,
            onMoveLayerToFront = viewModel::moveLayerToFront,
            onMoveLayerToBack = viewModel::moveLayerToBack,
            onMergeDown = viewModel::mergeLayerDown,
            onMergeSelected = viewModel::mergeSelectedLayers,
            onCreateFolder = { name, ids -> viewModel.createFolder(name = name, layerIdsToGroup = ids) },
            onSelectFolder = viewModel::selectFolder,
            onMoveFolder = { folderId ->
                viewModel.startMoveFolder(folderId)
                activeSheet = ActiveSheet.NONE
            },
            onToggleFolderExpanded = viewModel::toggleFolderExpanded,
            onToggleFolderVisibility = viewModel::toggleFolderVisibility,
            onRenameFolder = viewModel::renameFolder,
            onSetFolderOpacity = viewModel::setFolderOpacity,
            onDeleteFolder = viewModel::deleteFolder,
            onAssignLayerToFolder = viewModel::assignLayerToFolder,
            onAssignSelectedToFolder = viewModel::assignSelectedLayersToFolder,
            onUngroupSelected = viewModel::ungroupSelectedLayers,
            onClearLayer = viewModel::clearActiveLayer,
            onToggleVisibility = viewModel::toggleLayerVisibility,
            onOpacityChange = viewModel::setLayerOpacity,
            onBlendModeChange = viewModel::setLayerBlendMode,
            onToggleAlphaLock = viewModel::toggleLayerAlphaLock,
            onToggleClipping = viewModel::toggleLayerClipping,
            onToggleReference = viewModel::toggleLayerReference,
            onFlipLayer = { dir -> viewModel.flipOrRotateImage(dir, wholeImage = false) },
            onBackgroundChange = viewModel::setCanvasBackground,
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
        ActiveSheet.FILTERS -> FiltersFxSheet(
            activeLayerName = uiState.activeLayer?.name ?: "Capa",
            currentFilter = uiState.activeLayer?.activeFilter,
            onApplyFilter = viewModel::applyFilterToActiveLayer,
            onRemoveFilter = viewModel::removeFilterFromActiveLayer,
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
        ActiveSheet.RULERS -> RulersAndSymmetrySheet(
            rulers = uiState.rulers,
            activeRulerId = uiState.activeRuler?.id,
            isMovingRulerMode = uiState.isMovingRulerMode,
            onAddRuler = viewModel::addRuler,
            onSelectRuler = viewModel::selectRuler,
            onRemoveRuler = viewModel::removeRuler,
            onClearAllRulers = viewModel::clearAllRulers,
            onToggleMoveMode = { viewModel.toggleMovingRulerMode() },
            onUpdateParams = { rulerId, angle, radius, segs ->
                viewModel.updateRulerParams(
                    rulerId = rulerId,
                    angleDegrees = angle,
                    radius = radius,
                    kaleidoscopeSegments = segs
                )
            },
            onResetCenter = { rulerId -> viewModel.resetRulerCenter(rulerId) },
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
    }

    pendingTextPoint?.let { pt ->
        TextStampDialog(
            onDismiss = { pendingTextPoint = null },
            onConfirm = { txt, sizePx, bold, italic ->
                viewModel.stampText(txt, pt.x, pt.y, sizePx, bold, italic)
                pendingTextPoint = null
            }
        )
    }

    if (showTimelapseDialog) {
        TimelapsePlayerDialog(
            frames = uiState.timelapseFrames,
            drawingDurationMs = uiState.drawingDurationMs,
            isExportingVideo = uiState.isExportingVideo,
            onSaveVideo = { speedMs, includeBadge ->
                viewModel.exportTimelapseVideo(speedMs, includeBadge, shareInstead = false)
            },
            onShareVideo = { speedMs, includeBadge ->
                viewModel.exportTimelapseVideo(speedMs, includeBadge, shareInstead = true)
            },
            onDismiss = { showTimelapseDialog = false }
        )
    }

    if (showExportDialog) {
        ExportDialog(
            canvasWidth = uiState.project?.width ?: 0,
            canvasHeight = uiState.project?.height ?: 0,
            requestedLongestPx = maxOf(
                uiState.requestedExportWidth ?: 0,
                uiState.requestedExportHeight ?: 0
            ).takeIf { it > 0 },
            onExportGallery = { format, transp, quality, qualityPercent ->
                viewModel.exportArtwork(
                    format = format,
                    transparentBg = transp,
                    shareInstead = false,
                    jpegQuality = quality,
                    jpegQualityPercent = qualityPercent
                )
            },
            onShare = { format, transp, quality, qualityPercent ->
                viewModel.exportArtwork(
                    format = format,
                    transparentBg = transp,
                    shareInstead = true,
                    jpegQuality = quality,
                    jpegQualityPercent = qualityPercent
                )
            },
            onDismiss = { showExportDialog = false }
        )
    }
}

@Composable
private fun StudioTopBar(
    uiState: StudioUiState,
    viewport: ViewportTransform,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onZoomBy: (Float) -> Unit,
    onResetViewport: () -> Unit,
    onOpenRulers: () -> Unit,
    onOpenTimelapse: () -> Unit,
    onSave: () -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color(0xEB141822),
        contentColor = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0xFF32394D)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 3.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterHorizontally)
        ) {
            TopBarLabeledAction(
                icon = Icons.AutoMirrored.Filled.Undo,
                label = "Desh.",
                enabled = uiState.canUndo,
                onClick = onUndo,
                modifier = Modifier.testTag("btn_undo")
            )
            TopBarLabeledAction(
                icon = Icons.AutoMirrored.Filled.Redo,
                label = "Reh.",
                enabled = uiState.canRedo,
                onClick = onRedo,
                modifier = Modifier.testTag("btn_redo")
            )

            // Zoom cluster: [-] [Zoom % (tap to reset)] [+]
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.padding(horizontal = 1.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    modifier = Modifier.padding(horizontal = 1.dp, vertical = 1.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = viewport.scale > 0.16f) { onZoomBy(0.75f) }
                            .testTag("btn_zoom_out")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomOut,
                            contentDescription = "Alejar zoom",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onResetViewport)
                            .padding(horizontal = 3.dp, vertical = 1.dp)
                            .testTag("btn_reset_zoom")
                    ) {
                        Text(
                            text = "${(viewport.scale * 100).roundToInt()}%",
                            fontSize = 9.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Zoom",
                            fontSize = 7.5.sp,
                            lineHeight = 8.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = viewport.scale < 63.5f) { onZoomBy(1.35f) }
                            .testTag("btn_zoom_in")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomIn,
                            contentDescription = "Acercar zoom",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            TopBarLabeledAction(
                icon = Icons.Default.Straighten,
                label = if (uiState.rulers.isNotEmpty()) "Reg(${uiState.rulers.size})" else "Reglas",
                active = uiState.rulers.isNotEmpty(),
                onClick = onOpenRulers,
                modifier = Modifier.testTag("btn_rulers")
            )
            TopBarLabeledAction(
                icon = Icons.Default.PlayCircleOutline,
                label = "Video",
                onClick = onOpenTimelapse,
                modifier = Modifier.testTag("btn_timelapse")
            )
            TopBarLabeledAction(
                icon = Icons.Default.Save,
                label = "Guard.",
                onClick = onSave,
                modifier = Modifier.testTag("btn_save_now")
            )
            TopBarLabeledAction(
                icon = Icons.Default.Download,
                label = "Exp.",
                onClick = onExport,
                modifier = Modifier.testTag("btn_export")
            )
        }
    }
}

@Composable
private fun TopBarLabeledAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tint = when {
        !enabled -> Color.White.copy(alpha = 0.34f)
        active -> MaterialTheme.colorScheme.primary
        else -> Color.White
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            color = when {
                !enabled -> Color.White.copy(alpha = 0.38f)
                active -> MaterialTheme.colorScheme.primary
                else -> Color.White
            },
            maxLines = 1
        )
    }
}

private enum class ActiveSliderTab { SIZE, OPACITY, STABILIZER }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioBottomDock(
    uiState: StudioUiState,
    showToolBar: Boolean = true,
    sliderMaxWidth: androidx.compose.ui.unit.Dp = 324.dp,
    onSizeChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onStabilizerChange: (Int) -> Unit,
    onSelectBrushMode: () -> Unit,
    onSelectEraserMode: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenBrushes: () -> Unit,
    onOpenColor: () -> Unit,
    onOpenLayers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isErasing = uiState.activeTool == StudioTool.ERASER
    val isPainting = uiState.activeTool == StudioTool.BRUSH
    val isLassoFill = uiState.activeTool == StudioTool.LASSO_FILL
    val isLasso = uiState.activeTool == StudioTool.LASSO
    val showSizeSlider = uiState.activeTool in setOf(
        StudioTool.BRUSH,
        StudioTool.ERASER,
        StudioTool.SMUDGE,
        StudioTool.BLUR,
        StudioTool.SHAPE,
        StudioTool.MANGA_FRAME
    )
    val showOpacitySlider = showSizeSlider || isLassoFill
    val showStabilizerSlider = uiState.activeTool in setOf(
        StudioTool.BRUSH,
        StudioTool.ERASER,
        StudioTool.SMUDGE,
        StudioTool.BLUR,
        StudioTool.LASSO_FILL,
        StudioTool.LASSO
    )
    val showAnySlider = showSizeSlider || showOpacitySlider || showStabilizerSlider

    var selectedTab by remember { mutableStateOf(ActiveSliderTab.SIZE) }
    val effectiveTab = when {
        selectedTab == ActiveSliderTab.SIZE && showSizeSlider -> ActiveSliderTab.SIZE
        selectedTab == ActiveSliderTab.OPACITY && showOpacitySlider -> ActiveSliderTab.OPACITY
        selectedTab == ActiveSliderTab.STABILIZER && showStabilizerSlider -> ActiveSliderTab.STABILIZER
        showSizeSlider -> ActiveSliderTab.SIZE
        showOpacitySlider -> ActiveSliderTab.OPACITY
        else -> ActiveSliderTab.STABILIZER
    }

    Column(
        modifier = modifier.widthIn(max = 460.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Ultra-compact single-slider card switching cleanly between Tam. / Opac. / Est.
        if (showAnySlider) {
            val isLassoErase = isLassoFill && uiState.lassoFillEraseMode
            val sizeAccent = if (isErasing || isLassoErase) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            val stabAccent = if (isErasing || isLassoErase) MaterialTheme.colorScheme.secondary else Color(0xFF34D399)

            Surface(
                color = Color(0xE6141822),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (isErasing || isLassoErase) MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)
                    else Color(0xFF32394D)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = sliderMaxWidth)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showSizeSlider) {
                            MiniParamTab(
                                label = "${if (isErasing) "Borr." else "Tam."} ${uiState.currentStrokeSize.roundToInt()}px",
                                selected = effectiveTab == ActiveSliderTab.SIZE,
                                accent = sizeAccent,
                                onClick = { selectedTab = ActiveSliderTab.SIZE },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tab_slider_size")
                            )
                        }
                        if (showOpacitySlider) {
                            MiniParamTab(
                                label = "Opac. ${(uiState.currentStrokeOpacity * 100).roundToInt()}%",
                                selected = effectiveTab == ActiveSliderTab.OPACITY,
                                accent = MaterialTheme.colorScheme.tertiary,
                                onClick = { selectedTab = ActiveSliderTab.OPACITY },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tab_slider_opacity")
                            )
                        }
                        if (showStabilizerSlider) {
                            MiniParamTab(
                                label = "Est. ${uiState.currentStabilizerLevel}",
                                selected = effectiveTab == ActiveSliderTab.STABILIZER,
                                accent = stabAccent,
                                onClick = { selectedTab = ActiveSliderTab.STABILIZER },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tab_slider_stabilizer")
                            )
                        }
                    }

                    when (effectiveTab) {
                        ActiveSliderTab.SIZE -> CompactSliderRow(
                            label = if (isErasing) "Borr." else "Tam.",
                            labelColor = sizeAccent,
                            valueText = "${uiState.currentStrokeSize.roundToInt()}px",
                            value = uiState.currentStrokeSize,
                            valueRange = 1f..220f,
                            onValueChange = onSizeChange,
                            onDecrement = {
                                onSizeChange((uiState.currentStrokeSize.roundToInt() - 1).toFloat().coerceIn(1f, 220f))
                            },
                            onIncrement = {
                                onSizeChange((uiState.currentStrokeSize.roundToInt() + 1).toFloat().coerceIn(1f, 220f))
                            },
                            minusTag = "btn_size_minus",
                            sliderTag = "slider_active_size",
                            plusTag = "btn_size_plus",
                            minusContentDesc = "Reducir tamaño",
                            plusContentDesc = "Aumentar tamaño",
                            trackAccent = sizeAccent
                        )
                        ActiveSliderTab.OPACITY -> CompactSliderRow(
                            label = "Opac.",
                            labelColor = MaterialTheme.colorScheme.tertiary,
                            valueText = "${(uiState.currentStrokeOpacity * 100).roundToInt()}%",
                            value = uiState.currentStrokeOpacity,
                            valueRange = 0.02f..1f,
                            onValueChange = onOpacityChange,
                            onDecrement = {
                                onOpacityChange((uiState.currentStrokeOpacity - 0.05f).coerceIn(0.02f, 1f))
                            },
                            onIncrement = {
                                onOpacityChange((uiState.currentStrokeOpacity + 0.05f).coerceIn(0.02f, 1f))
                            },
                            minusTag = "btn_opacity_minus",
                            sliderTag = "slider_active_opacity",
                            plusTag = "btn_opacity_plus",
                            minusContentDesc = "Reducir opacidad",
                            plusContentDesc = "Aumentar opacidad",
                            trackAccent = MaterialTheme.colorScheme.tertiary
                        )
                        ActiveSliderTab.STABILIZER -> CompactSliderRow(
                            label = "Est.",
                            labelColor = stabAccent,
                            valueText = "${uiState.currentStabilizerLevel}/10",
                            value = uiState.currentStabilizerLevel.toFloat(),
                            valueRange = 0f..10f,
                            onValueChange = { onStabilizerChange(it.roundToInt().coerceIn(0, 10)) },
                            onDecrement = {
                                onStabilizerChange((uiState.currentStabilizerLevel - 1).coerceIn(0, 10))
                            },
                            onIncrement = {
                                onStabilizerChange((uiState.currentStabilizerLevel + 1).coerceIn(0, 10))
                            },
                            minusTag = "btn_stabilizer_minus",
                            sliderTag = "slider_active_stabilizer",
                            plusTag = "btn_stabilizer_plus",
                            minusContentDesc = "Reducir estabilizador",
                            plusContentDesc = "Aumentar estabilizador",
                            trackAccent = stabAccent
                        )
                    }
                }
            }
        }

        // Smaller ibisPaint-style Dock with compact icons & labels
        if (showToolBar) {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (isPainting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isPainting) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onSelectBrushMode)
                            .minimumInteractiveComponentSize()
                            .testTag("btn_mode_paint")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_tool_brush),
                                contentDescription = "Modo pintar",
                                tint = if (isPainting) MaterialTheme.colorScheme.onPrimary else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Pintar",
                                fontSize = 8.5.sp,
                                lineHeight = 9.5.sp,
                                fontWeight = if (isPainting) FontWeight.Bold else FontWeight.Medium,
                                color = if (isPainting) MaterialTheme.colorScheme.onPrimary else Color.White
                            )
                        }
                    }

                    Surface(
                        color = if (isErasing) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isErasing) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onSelectEraserMode)
                            .minimumInteractiveComponentSize()
                            .testTag("btn_mode_erase")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_tool_eraser),
                                contentDescription = "Modo borrar",
                                tint = if (isErasing) MaterialTheme.colorScheme.onSecondary else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Borrar",
                                fontSize = 8.5.sp,
                                lineHeight = 9.5.sp,
                                fontWeight = if (isErasing) FontWeight.Bold else FontWeight.Medium,
                                color = if (isErasing) MaterialTheme.colorScheme.onSecondary else Color.White
                            )
                        }
                    }
                }

                val isAuxToolActive = !isPainting && !isErasing
                Surface(
                    color = if (isAuxToolActive) Color(0xFF1F3452) else Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                    border = if (isAuxToolActive) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenTools)
                        .minimumInteractiveComponentSize()
                        .testTag("btn_open_tools")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Handyman,
                            contentDescription = "Herramientas",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Herr.",
                            fontSize = 8.5.sp,
                            lineHeight = 9.5.sp,
                            maxLines = 1,
                            fontWeight = if (isAuxToolActive) FontWeight.Bold else FontWeight.Normal,
                            color = Color.White
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenBrushes)
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("btn_open_brushes")
                ) {
                    Icon(
                        imageVector = Icons.Default.Gesture,
                        contentDescription = "Pinceles",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Pincel", fontSize = 8.5.sp, lineHeight = 9.5.sp, maxLines = 1, color = Color.White)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenColor)
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("btn_open_color")
                ) {
                    Box(
                        modifier = Modifier
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(uiState.activeColor)
                            .border(1.5.dp, Color.White, CircleShape)
                    )
                    Text("Color", fontSize = 8.5.sp, lineHeight = 9.5.sp, maxLines = 1, color = Color.White)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenLayers)
                        .minimumInteractiveComponentSize()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("btn_open_layers")
                ) {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = "Capas",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Capas (${uiState.layers.size})", fontSize = 8.5.sp, lineHeight = 9.5.sp, maxLines = 1, color = Color.White)
                }
            }
        }
        }
    }
}

@Composable
private fun MiniParamTab(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.22f) else Color.Transparent,
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent.copy(alpha = 0.85f) else Color(0xFF2B3142)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else Color.White.copy(alpha = 0.82f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun StudioSideToolRail(
    uiState: StudioUiState,
    compact: Boolean,
    onSelectBrushMode: () -> Unit,
    onSelectEraserMode: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenBrushes: () -> Unit,
    onOpenColor: () -> Unit,
    onOpenLayers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isErasing = uiState.activeTool == StudioTool.ERASER
    val isPainting = uiState.activeTool == StudioTool.BRUSH
    val isAuxToolActive = !isPainting && !isErasing
    val railWidth = if (compact) 52.dp else 56.dp
    val vPad = if (compact) 2.dp else 3.dp
    val spacing = if (compact) 2.dp else 3.dp

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = Color.White,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .width(railWidth)
            .testTag("studio_side_tool_rail")
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 2.dp, vertical = vPad),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing)
        ) {
            Surface(
                color = if (isPainting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (isPainting) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onSelectBrushMode)
                    .testTag("btn_mode_paint")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = vPad)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_tool_brush),
                        contentDescription = "Modo pintar",
                        tint = if (isPainting) MaterialTheme.colorScheme.onPrimary else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Pintar",
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        maxLines = 1,
                        fontWeight = if (isPainting) FontWeight.Bold else FontWeight.Medium,
                        color = if (isPainting) MaterialTheme.colorScheme.onPrimary else Color.White
                    )
                }
            }

            Surface(
                color = if (isErasing) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (isErasing) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onSelectEraserMode)
                    .testTag("btn_mode_erase")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = vPad)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_tool_eraser),
                        contentDescription = "Modo borrar",
                        tint = if (isErasing) MaterialTheme.colorScheme.onSecondary else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Borrar",
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        maxLines = 1,
                        fontWeight = if (isErasing) FontWeight.Bold else FontWeight.Medium,
                        color = if (isErasing) MaterialTheme.colorScheme.onSecondary else Color.White
                    )
                }
            }

            Surface(
                color = if (isAuxToolActive) Color(0xFF1F3452) else Color.Transparent,
                shape = RoundedCornerShape(8.dp),
                border = if (isAuxToolActive) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenTools)
                    .testTag("btn_open_tools")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = vPad)
                ) {
                    Icon(
                        imageVector = Icons.Default.Handyman,
                        contentDescription = "Herramientas",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Herr.",
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        maxLines = 1,
                        fontWeight = if (isAuxToolActive) FontWeight.Bold else FontWeight.Normal,
                        color = Color.White
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenBrushes)
                    .padding(vertical = vPad)
                    .testTag("btn_open_brushes")
            ) {
                Icon(
                    imageVector = Icons.Default.Gesture,
                    contentDescription = "Pinceles",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text("Pincel", fontSize = 8.sp, lineHeight = 9.sp, maxLines = 1, color = Color.White)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenColor)
                    .padding(vertical = vPad)
                    .testTag("btn_open_color")
            ) {
                Box(
                    modifier = Modifier
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(uiState.activeColor)
                        .border(1.5.dp, Color.White, CircleShape)
                )
                Text("Color", fontSize = 8.sp, lineHeight = 9.sp, maxLines = 1, color = Color.White)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenLayers)
                    .padding(vertical = vPad)
                    .testTag("btn_open_layers")
            ) {
                Icon(
                    imageVector = Icons.Default.Layers,
                    contentDescription = "Capas",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Text("Capas", fontSize = 8.sp, lineHeight = 9.sp, maxLines = 1, color = Color.White)
            }
        }
    }
}

@Composable
private fun TransformControlsPanel(
    transform: com.example.viewmodel.TransformPreviewState,
    compact: Boolean = false,
    onScaleChange: (Float) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onToggleFlipH: () -> Unit,
    onToggleFlipV: () -> Unit,
    onRotate90: () -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSliderTab by remember { mutableStateOf(0) } // 0 = Tam., 1 = Opac.
    Surface(
        color = Color(0xE8141822),
        contentColor = Color.White,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = if (compact) 316.dp else 356.dp)
            .testTag("transform_controls_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Single compact action row: Label + quick flip/rotate/reset + cancel/apply
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Text(
                        text = when {
                            transform.targetFolderId != null && transform.isSelectionTransform -> "Carp.Sel"
                            transform.targetFolderId != null -> "Carp."
                            transform.isSelectionTransform -> "Sel."
                            transform.isImportedImage -> "Img."
                            else -> "Mover"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp, end = 2.dp)
                    )
                    IconButton(
                        onClick = onToggleFlipH,
                        modifier = Modifier.testTag("btn_transform_flip_h")
                    ) {
                        Icon(
                            Icons.Default.Flip,
                            contentDescription = "Voltear horizontal",
                            tint = if (transform.flipH) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleFlipV,
                        modifier = Modifier.testTag("btn_transform_flip_v")
                    ) {
                        Icon(
                            Icons.Default.SwapVert,
                            contentDescription = "Voltear vertical",
                            tint = if (transform.flipV) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onRotate90,
                        modifier = Modifier.testTag("btn_transform_rotate_90")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.RotateRight,
                            contentDescription = "Rotar 90 grados",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("btn_transform_reset")
                    ) {
                        Icon(
                            Icons.Default.RestartAlt,
                            contentDescription = "Restablecer",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = Color(0xFF232939),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFF3A4258)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(width = 34.dp, height = 30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onCancel)
                            .testTag("btn_transform_cancel")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Cancelar",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(width = 38.dp, height = 30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onApply)
                            .testTag("btn_transform_apply")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "Aplicar",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Compact single tabbed slider row: Tam. | Opac.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    listOf(0 to "Tam.", 1 to "Opac.").forEach { (idx, label) ->
                        val selected = activeSliderTab == idx
                        Surface(
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color.Transparent,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { activeSliderTab = idx }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else Color(0xFFCBD5E1),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    if (activeSliderTab == 0) {
                        CompactSliderRow(
                            label = "T",
                            labelColor = MaterialTheme.colorScheme.primary,
                            valueText = "${(transform.scale * 100f).roundToInt()}%",
                            value = transform.scale,
                            valueRange = 0.1f..4f,
                            onValueChange = onScaleChange,
                            onDecrement = { onScaleChange((transform.scale - 0.05f).coerceIn(0.1f, 5f)) },
                            onIncrement = { onScaleChange((transform.scale + 0.05f).coerceIn(0.1f, 5f)) },
                            minusTag = "btn_transform_scale_minus",
                            sliderTag = "slider_transform_scale",
                            plusTag = "btn_transform_scale_plus",
                            minusContentDesc = "Reducir tamaño",
                            plusContentDesc = "Aumentar tamaño",
                            trackAccent = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        CompactSliderRow(
                            label = "O",
                            labelColor = MaterialTheme.colorScheme.tertiary,
                            valueText = "${(transform.opacity * 100f).roundToInt()}%",
                            value = transform.opacity,
                            valueRange = 0.05f..1f,
                            onValueChange = onOpacityChange,
                            onDecrement = { onOpacityChange((transform.opacity - 0.05f).coerceIn(0.05f, 1f)) },
                            onIncrement = { onOpacityChange((transform.opacity + 0.05f).coerceIn(0.05f, 1f)) },
                            minusTag = "btn_transform_opacity_minus",
                            sliderTag = "slider_transform_opacity",
                            plusTag = "btn_transform_opacity_plus",
                            minusContentDesc = "Reducir opacidad",
                            plusContentDesc = "Aumentar opacidad",
                            trackAccent = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactSliderRow(
    label: String,
    labelColor: Color,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    minusTag: String,
    sliderTag: String,
    plusTag: String,
    minusContentDesc: String,
    plusContentDesc: String,
    trackAccent: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = labelColor,
            modifier = Modifier.width(34.dp),
            maxLines = 1
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(0xFF232939))
                .clickable(onClick = onDecrement)
                .testTag(minusTag)
        ) {
            Icon(
                Icons.Default.Remove,
                contentDescription = minusContentDesc,
                tint = Color.White,
                modifier = Modifier.size(12.dp)
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            thumb = {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.5.dp, trackAccent, CircleShape)
                )
            },
            track = { sliderState ->
                val span = (sliderState.valueRange.endInclusive - sliderState.valueRange.start).coerceAtLeast(0.0001f)
                val fraction = ((sliderState.value - sliderState.valueRange.start) / span).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0xFF2E3548))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(3.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(trackAccent)
                    )
                }
            },
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
                .testTag(sliderTag)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(0xFF232939))
                .clickable(onClick = onIncrement)
                .testTag(plusTag)
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = plusContentDesc,
                tint = Color.White,
                modifier = Modifier.size(12.dp)
            )
        }
        Surface(
            color = Color(0xFF232939),
            shape = RoundedCornerShape(5.dp),
            modifier = Modifier.width(38.dp)
        ) {
            Text(
                text = valueText,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun ShapeMiniGlyph(
    shape: ShapeAssistType,
    filled: Boolean,
    tint: Color
) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val pad = 2f
        val w = size.width - pad * 2f
        val h = size.height - pad * 2f
        val stroke = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (shape) {
            ShapeAssistType.LINE -> {
                drawLine(
                    color = tint,
                    start = Offset(pad, size.height - pad),
                    end = Offset(size.width - pad, pad),
                    strokeWidth = 2.4f,
                    cap = StrokeCap.Round
                )
            }
            ShapeAssistType.RECTANGLE -> {
                drawRect(
                    color = tint,
                    topLeft = Offset(pad, pad),
                    size = Size(w, h),
                    style = if (filled) Fill else stroke
                )
            }
            ShapeAssistType.CIRCLE -> {
                drawOval(
                    color = tint,
                    topLeft = Offset(pad, pad),
                    size = Size(w, h),
                    style = if (filled) Fill else stroke
                )
            }
            ShapeAssistType.TRIANGLE -> {
                val p = Path().apply {
                    moveTo(size.width / 2f, pad)
                    lineTo(size.width - pad, size.height - pad)
                    lineTo(pad, size.height - pad)
                    close()
                }
                drawPath(path = p, color = tint, style = if (filled) Fill else stroke)
            }
            ShapeAssistType.STAR -> {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val rOuter = minOf(w, h) / 2f
                val rInner = rOuter * 0.44f
                val p = Path()
                for (i in 0 until 10) {
                    val a = -PI / 2.0 + i * PI / 5.0
                    val r = if (i % 2 == 0) rOuter else rInner
                    val x = cx + (cos(a) * r).toFloat()
                    val y = cy + (sin(a) * r).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                drawPath(path = p, color = tint, style = if (filled) Fill else stroke)
            }
        }
    }
}

private sealed interface ToolGridEntry {
    data class Tool(val tool: StudioTool) : ToolGridEntry
    data object Filters : ToolGridEntry
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolsGridSheet(
    activeTool: StudioTool,
    onSelectTool: (StudioTool) -> Unit,
    onOpenFilters: () -> Unit,
    onDismiss: () -> Unit
) {
    val gridEntries = remember {
        StudioTool.entries
            .filter { it != StudioTool.BRUSH && it != StudioTool.ERASER }
            .map { ToolGridEntry.Tool(it) } + ToolGridEntry.Filters
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141822)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            val profile = resolveScreenLayoutProfile(maxWidth, maxHeight)
            val cols = profile.toolsGridColumns
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = profile.sheetHorizontalPadding)
                    .navigationBarsPadding()
                    .padding(bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Herramientas", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                gridEntries.chunked(cols).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { entry ->
                            when (entry) {
                                is ToolGridEntry.Tool -> {
                                    val tool = entry.tool
                                    val selected = tool == activeTool
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = if (selected) Color(0xFF1F3452) else Color(0xFF1E2331),
                                        border = BorderStroke(
                                            1.5.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else Color(0xFF32394D)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clickable { onSelectTool(tool) }
                                            .testTag("tool_${tool.name.lowercase()}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            ToolIconView(
                                                tool = tool,
                                                tint = Color.White
                                            )
                                            Text(
                                                text = tool.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                ToolGridEntry.Filters -> {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = Color(0xFF1E2331),
                                        border = BorderStroke(1.5.dp, Color(0xFF32394D)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clickable(onClick = onOpenFilters)
                                            .testTag("tool_filters")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = "Filtros",
                                                tint = Color.White
                                            )
                                            Text(
                                                text = "Filtros",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolIconView(
    tool: StudioTool,
    tint: Color,
    modifier: Modifier = Modifier
) {
    when (tool) {
        StudioTool.BRUSH -> Icon(
            painter = painterResource(id = R.drawable.ic_tool_brush),
            contentDescription = tool.label,
            tint = tint,
            modifier = modifier
        )
        StudioTool.ERASER -> Icon(
            painter = painterResource(id = R.drawable.ic_tool_eraser),
            contentDescription = tool.label,
            tint = tint,
            modifier = modifier
        )
        StudioTool.LASSO_FILL -> Icon(
            painter = painterResource(id = R.drawable.ic_tool_lasso_fill),
            contentDescription = tool.label,
            tint = tint,
            modifier = modifier
        )
        else -> Icon(
            imageVector = toolIcon(tool),
            contentDescription = tool.label,
            tint = tint,
            modifier = modifier
        )
    }
}

private fun toolIcon(tool: StudioTool): ImageVector = when (tool) {
    StudioTool.BRUSH -> Icons.Default.Brush
    StudioTool.ERASER -> Icons.Default.AutoFixNormal
    StudioTool.SMUDGE -> Icons.Default.TouchApp
    StudioTool.BLUR -> Icons.Default.BlurOn
    StudioTool.BUCKET -> Icons.Default.FormatColorFill
    StudioTool.EYEDROPPER -> Icons.Default.Colorize
    StudioTool.LASSO -> Icons.Default.CropFree
    StudioTool.LASSO_FILL -> Icons.Default.FormatColorFill
    StudioTool.MAGIC_WAND -> Icons.Default.AutoFixHigh
    StudioTool.TRANSFORM -> Icons.Default.OpenWith
    StudioTool.TEXT -> Icons.Default.TextFields
    StudioTool.MANGA_FRAME -> Icons.Default.GridView
    StudioTool.SHAPE -> Icons.Default.Category
}
