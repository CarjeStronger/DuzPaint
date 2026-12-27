package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.PointF
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ArtworkRepository
import com.example.data.LayerMetadataSnapshot
import com.example.data.SavedBrushSetting
import com.example.data.SavedBrushState
import com.example.data.db.ArtworkEntity
import com.example.data.db.StudioDatabase
import com.example.engine.BrushEngine
import com.example.engine.FilterEngine
import com.example.engine.FloodFillEngine
import com.example.engine.RulerState
import com.example.engine.TimelapseVideoEncoder
import com.example.engine.VectorRenderer
import com.example.engine.SvgExporter
import com.example.model.AppliedLayerFilter
import com.example.model.BrushCatalog
import com.example.model.BrushEngineType
import com.example.model.BrushPreset
import com.example.model.CanvasBackgroundStyle
import com.example.model.CanvasLayer
import com.example.model.CustomColorPalette
import com.example.model.ExportFormat
import com.example.model.FilterType
import com.example.model.FlipDirection
import com.example.model.JpegExportQuality
import com.example.model.LayerBlendMode
import com.example.model.LayerFolder
import com.example.model.RulerMode
import com.example.model.ShapeAssistType
import com.example.model.SelectionContainment
import com.example.model.StudioTool
import com.example.model.VectorElement
import com.example.model.classifyElementAgainstSelection
import com.example.model.formatDrawingDuration
import com.example.model.samplePathToPolygon
import com.example.model.transformVectorElements
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class BitmapUndoEntry(
    val layerId: String,
    val before: UndoBitmapRef,
    val after: UndoBitmapRef,
    val beforeFilter: AppliedLayerFilter? = null,
    val afterFilter: AppliedLayerFilter? = null,
    val beforeVectors: List<VectorElement>? = null,
    val afterVectors: List<VectorElement>? = null,
    val beforeVectorBase: UndoBitmapRef? = null,
    val afterVectorBase: UndoBitmapRef? = null
)

data class StructureSnapshot(
    val layers: List<LayerMetadataSnapshot>,
    val folders: List<LayerFolder>,
    val activeLayerIndex: Int,
    val backgroundStyle: CanvasBackgroundStyle
)

sealed interface UndoAction {
    data class SingleLayer(val entry: BitmapUndoEntry) : UndoAction
    data class BatchLayers(
        val entries: List<BitmapUndoEntry>,
        val beforeWidth: Int,
        val beforeHeight: Int,
        val afterWidth: Int,
        val afterHeight: Int
    ) : UndoAction
    data class StructureOnly(
        val before: StructureSnapshot,
        val after: StructureSnapshot,
        val coalesceKey: String? = null
    ) : UndoAction
    data class LayerLifecycle(
        val before: StructureSnapshot,
        val after: StructureSnapshot,
        val removedBitmaps: Map<String, UndoBitmapRef> = emptyMap(),
        val addedBitmaps: Map<String, UndoBitmapRef> = emptyMap(),
        val modifiedBitmaps: List<BitmapUndoEntry> = emptyList()
    ) : UndoAction
}

data class TransformPreviewState(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val opacity: Float = 1f,
    val originalLayerOpacity: Float = 1f,
    val isImportedImage: Boolean = false,
    val previousActiveLayerIndex: Int = 0,
    val sourceBitmap: Bitmap? = null,
    val boxWidth: Float = 0f,
    val boxHeight: Float = 0f,
    val isSelectionTransform: Boolean = false,
    val baseBitmapOutsideSelection: Bitmap? = null,
    val initialOffsetX: Float = 0f,
    val initialOffsetY: Float = 0f,
    val originalSelectionPoints: List<PointF>? = null,
    val targetFolderId: String? = null,
    val folderLayerIds: Set<String> = emptySet(),
    val folderSelectionSnapshots: Map<String, Pair<Bitmap, Bitmap>> = emptyMap(),
    val folderFullSnapshots: Map<String, Bitmap> = emptyMap(),
    val originalFolderOpacity: Float = 1f,
    val vectorSelectionInsideIds: Map<String, Set<String>> = emptyMap(),
    val vectorSelectionBaseSplits: Map<String, Pair<Bitmap, Bitmap>> = emptyMap()
)

data class StudioUiState(
    val isLoading: Boolean = true,
    val project: ArtworkEntity? = null,
    val backgroundStyle: CanvasBackgroundStyle = CanvasBackgroundStyle.WHITE,
    val layers: List<CanvasLayer> = emptyList(),
    val folders: List<LayerFolder> = emptyList(),
    val activeLayerIndex: Int = 0,
    val selectedFolderId: String? = null,
    val activeTool: StudioTool = StudioTool.BRUSH,
    val activeBrush: BrushPreset = BrushCatalog.allBrushes.first(),
    val activeStrokeLabel: String = "Trazo Sólido Continuo",
    val activeEraserBrush: BrushPreset = BrushCatalog.allBrushes.first(),
    val eraserStrokeLabel: String = "Trazo Sólido Continuo",
    val brushSize: Float = 16f,
    val brushOpacity: Float = 1f,
    val eraserSize: Float = 36f,
    val eraserOpacity: Float = 1f,
    val stabilizerLevel: Int = 4,
    val eraserStabilizerLevel: Int = 4,
    val fadeInTaper: Boolean = false,
    val shapeAssist: ShapeAssistType = ShapeAssistType.RECTANGLE,
    val shapeFilled: Boolean = false,
    val bucketTolerance: Int = 36,
    val bucketExpand: Int = 1,
    val lassoFillEraseMode: Boolean = false,
    val activeColor: Color = Color(0xFF141724),
    val outlineColor: Color = Color(0xFF000000),
    val outlineWidthRatio: Float = 0.28f,
    val recentColors: List<Color> = listOf(
        Color(0xFF141724), Color(0xFFFFFFFF), Color(0xFF38BDF8),
        Color(0xFFFB7185), Color(0xFFFBBF24), Color(0xFF34D399)
    ),
    val customPalettes: List<CustomColorPalette> = emptyList(),
    val rulers: List<RulerState> = emptyList(),
    val activeRulerId: String? = null,
    val isMovingRulerMode: Boolean = false,
    val selectionPath: Path? = null,
    val transformState: TransformPreviewState? = null,
    val eyedropperColor: Color? = null,
    val eyedropperCanvasPos: PointF? = null,
    val timelapseFrames: List<File> = emptyList(),
    val drawingDurationMs: Long = 0L,
    val isExportingVideo: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val strokeCount: Int = 0,
    val canvasTick: Long = 0L,
    val isBusy: Boolean = false,
    val activeVectorLayerId: String? = null,
    val activeVectorStroke: VectorElement.BrushStroke? = null,
    val requestedExportWidth: Int? = null,
    val requestedExportHeight: Int? = null
) {
    val activeLayer: CanvasLayer?
        get() = layers.getOrNull(activeLayerIndex)

    val activeRuler: RulerState?
        get() = rulers.firstOrNull { it.id == activeRulerId } ?: rulers.lastOrNull()

    val rulerState: RulerState
        get() = activeRuler ?: RulerState(mode = RulerMode.NONE)

    val currentStrokeSize: Float
        get() = if (activeTool == StudioTool.ERASER) eraserSize else brushSize

    val currentStrokeOpacity: Float
        get() = if (activeTool == StudioTool.ERASER) eraserOpacity else brushOpacity

    val currentStabilizerLevel: Int
        get() = if (activeTool == StudioTool.ERASER || (activeTool == StudioTool.LASSO_FILL && lassoFillEraseMode)) {
            eraserStabilizerLevel
        } else {
            stabilizerLevel
        }

    val currentDrawingBrush: BrushPreset
        get() = if (activeTool == StudioTool.ERASER) activeEraserBrush else activeBrush

    val allAvailableBrushes: List<BrushPreset>
        get() = BrushCatalog.allBrushes

    fun isLayerEffectivelyVisible(layer: CanvasLayer): Boolean {
        val folderVisible = layer.folderId?.let { fId ->
            folders.firstOrNull { it.id == fId }?.isVisible
        } ?: true
        return layer.isVisible && folderVisible
    }

    fun effectiveLayerOpacity(layer: CanvasLayer): Float {
        val folderOpacity = layer.folderId?.let { fId ->
            folders.firstOrNull { it.id == fId }?.opacity
        } ?: 1f
        return (layer.opacity * folderOpacity).coerceIn(0f, 1f)
    }
}

sealed interface StudioEvent {
    data class Toast(val message: String) : StudioEvent
    data class ShareReady(val uri: Uri, val mimeType: String) : StudioEvent
    data object NavigateBack : StudioEvent
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = StudioDatabase.getInstance(application).artworkDao()
    private val repository = ArtworkRepository(application, dao)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<StudioEvent>()
    val events = _events.asSharedFlow()

    private val undoStack = ArrayDeque<UndoAction>()
    private val redoStack = ArrayDeque<UndoAction>()
    private val undoCacheRoot = File(application.cacheDir, "undo_history")
    private var undoSessionDir = File(undoCacheRoot, UUID.randomUUID().toString())
    private var undoSpillJob: Job? = null
    private var lastStructureCoalesceKey: String? = null
    private var lastStructureCoalesceAtMs: Long = 0L

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                undoCacheRoot.listFiles()?.forEach { child ->
                    if (child.absolutePath != undoSessionDir.absolutePath) {
                        child.deleteRecursively()
                    }
                }
            }
        }
    }
    private var currentStrokeBeforeBitmap: Bitmap? = null
    private var currentStrokeDistance = 0f
    private var hasMovedInCurrentStroke = false
    private var activeBrushIsDeferredDot = false
    private var lastStrokeAngleRad: Float? = null
    private var lastSmoothedPoint: PointF? = null
    private var strokeAnchorPoint: PointF? = null
    private var activeStrokeSnapRulerId: String? = null
    private var activeStrokeSnapMode: RulerMode = RulerMode.NONE
    private var activeStrokeStraightOrigin: PointF? = null
    private var activeStrokeStraightProj: Float = 0f
    private var activeStrokeCircleAngleRad: Float? = null
    private var activeStrokeRadialAngleRad: Float? = null
    private var activeSelectionPoints: List<PointF>? = null
    private var sessionTimerJob: Job? = null
    private var sessionActive: Boolean = false
    private var structureSaveJob: Job? = null
    private var thumbnailSaveJob: Job? = null
    private var brushSaveJob: Job? = null
    private var timelapseJob: Job? = null
    private val layerSaveJobs = mutableMapOf<String, Job>()
    private val dirtyLayerIds = linkedSetOf<String>()
    private val layerRevisions = mutableMapOf<String, Long>()
    private val filterBaseBitmaps = mutableMapOf<String, Bitmap>()
    private val perBrushSettings = mutableMapOf<String, SavedBrushSetting>()
    private val perEraserSettings = mutableMapOf<String, SavedBrushSetting>()
    private val currentStrokePoints = mutableListOf<PointF>()
    private var currentStrokeSeed: Long = 0L
    private var currentStrokeSelectionPoints: List<PointF>? = null
    private var hairDirtyBounds: android.graphics.RectF? = null
    private var brushStateRestored = false
    private var isExiting = false

    fun loadProject(projectId: String) {
        isExiting = false
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            if (!brushStateRestored) {
                brushStateRestored = true
                restoreSavedBrushState()
            }
            val loaded = repository.loadProject(projectId)
            if (loaded == null) {
                _events.emit(StudioEvent.Toast("No se encontró el proyecto"))
                _events.emit(StudioEvent.NavigateBack)
                return@launch
            }
            undoSpillJob?.cancel()
            undoStack.forEach { recycleUndoAction(it) }
            undoStack.clear()
            redoStack.forEach { recycleUndoAction(it) }
            redoStack.clear()
            val oldUndoDir = undoSessionDir
            undoSessionDir = File(undoCacheRoot, UUID.randomUUID().toString())
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { oldUndoDir.deleteRecursively() }
            }
            lastStructureCoalesceKey = null
            lastStructureCoalesceAtMs = 0L
            dirtyLayerIds.clear()
            layerRevisions.clear()
            currentStrokePoints.clear()
            filterBaseBitmaps.values.forEach { if (!it.isRecycled) it.recycle() }
            filterBaseBitmaps.clear()
            val restoredActiveIndex = loaded.activeLayerId
                ?.let { savedId -> loaded.layers.indexOfFirst { it.id == savedId } }
                ?.takeIf { it >= 0 }
                ?: (loaded.layers.size - 1).coerceAtLeast(0)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    project = loaded.entity,
                    backgroundStyle = loaded.backgroundStyle,
                    layers = loaded.layers,
                    folders = loaded.folders,
                    activeLayerIndex = restoredActiveIndex,
                    rulers = emptyList(),
                    activeRulerId = null,
                    isMovingRulerMode = false,
                    timelapseFrames = loaded.timelapseFrames,
                    drawingDurationMs = loaded.entity.drawingDurationMs,
                    strokeCount = loaded.entity.strokeCount,
                    canUndo = false,
                    canRedo = false,
                    canvasTick = it.canvasTick + 1,
                    requestedExportWidth = loaded.requestedExportWidth,
                    requestedExportHeight = loaded.requestedExportHeight
                )
            }
            if (sessionActive) {
                startDurationTicker()
            }
        }
    }

    private fun applySavedOverrides(brush: BrushPreset, setting: SavedBrushSetting?): BrushPreset {
        if (setting == null) return brush
        return brush.copy(
            hardness = setting.hardness ?: brush.hardness,
            spacing = setting.spacing ?: brush.spacing,
            scatter = setting.scatter ?: brush.scatter,
            defaultOpacity = setting.defaultOpacity ?: brush.defaultOpacity,
            taperStart = setting.taperStart ?: brush.taperStart
        )
    }

    private fun captureSettingFrom(brush: BrushPreset, size: Float, opacity: Float): SavedBrushSetting {
        val base = BrushCatalog.allBrushes.firstOrNull { it.id == brush.id }
        return SavedBrushSetting(
            size = size,
            opacity = opacity,
            hardness = brush.hardness.takeIf { base == null || kotlin.math.abs(it - base.hardness) > 0.001f },
            spacing = brush.spacing.takeIf { base == null || kotlin.math.abs(it - base.spacing) > 0.001f },
            scatter = brush.scatter.takeIf { base == null || kotlin.math.abs(it - base.scatter) > 0.001f },
            defaultOpacity = brush.defaultOpacity.takeIf { base == null || kotlin.math.abs(it - base.defaultOpacity) > 0.001f },
            taperStart = brush.taperStart.takeIf { base == null || kotlin.math.abs(it - base.taperStart) > 0.001f }
        )
    }

    private suspend fun restoreSavedBrushState() {
        val loadedPalettes = repository.loadCustomPalettes()
        if (loadedPalettes.isNotEmpty()) {
            _uiState.update { it.copy(customPalettes = loadedPalettes) }
        }
        val catalog = BrushCatalog.allBrushes
        val saved = repository.loadBrushState() ?: return
        perBrushSettings.clear()
        perBrushSettings.putAll(saved.perBrushSettings)
        perEraserSettings.clear()
        perEraserSettings.putAll(saved.perEraserSettings)

        fun resolveRestoredBrush(
            brushId: String,
            engineName: String,
            setting: SavedBrushSetting?
        ): BrushPreset {
            val basePreset = catalog.firstOrNull { it.id == brushId } ?: BrushCatalog.allBrushes.first()
            val parsedEngine = runCatching { BrushEngineType.valueOf(engineName) }
                .getOrDefault(basePreset.engineType)
            val withEngine = if (parsedEngine == basePreset.engineType) {
                basePreset
            } else {
                val enginePreset = BrushCatalog.allBrushes.firstOrNull { it.engineType == parsedEngine }
                basePreset.copy(
                    engineType = parsedEngine,
                    spacing = enginePreset?.spacing ?: basePreset.spacing,
                    hardness = enginePreset?.hardness ?: basePreset.hardness,
                    taperStart = enginePreset?.taperStart ?: basePreset.taperStart,
                    taperEnd = enginePreset?.taperEnd ?: basePreset.taperEnd,
                    scatter = enginePreset?.scatter ?: basePreset.scatter
                )
            }
            return applySavedOverrides(withEngine, setting)
        }

        val restoredBrush = resolveRestoredBrush(
            saved.activeBrushId,
            saved.activeEngineType,
            perBrushSettings[saved.activeBrushId]
        )
        val cleanLabel = saved.activeStrokeLabel
            .takeIf { it.isNotBlank() && !it.contains("Afinado", ignoreCase = true) && !it.contains("Pluma G", ignoreCase = true) }
            ?: strokeLabelForEngine(restoredBrush.engineType)

        val restoredEraser = resolveRestoredBrush(
            saved.activeEraserBrushId,
            saved.activeEraserEngineType,
            perEraserSettings[saved.activeEraserBrushId]
        )
        val cleanEraserLabel = saved.activeEraserStrokeLabel
            .takeIf { it.isNotBlank() && !it.contains("Afinado", ignoreCase = true) && !it.contains("Pluma G", ignoreCase = true) }
            ?: strokeLabelForEngine(restoredEraser.engineType)

        _uiState.update {
            it.copy(
                activeBrush = restoredBrush,
                activeStrokeLabel = cleanLabel,
                activeEraserBrush = restoredEraser,
                eraserStrokeLabel = cleanEraserLabel,
                brushSize = saved.brushSize,
                brushOpacity = saved.brushOpacity,
                eraserSize = saved.eraserSize,
                eraserOpacity = saved.eraserOpacity,
                stabilizerLevel = saved.stabilizerLevel,
                eraserStabilizerLevel = saved.eraserStabilizerLevel,
                outlineColor = Color(saved.outlineColorInt),
                outlineWidthRatio = saved.outlineWidthRatio.coerceIn(0.08f, 0.80f)
            )
        }
    }

    private fun buildSavedBrushState(): SavedBrushState {
        val s = _uiState.value
        perBrushSettings[s.activeBrush.id] = captureSettingFrom(s.activeBrush, s.brushSize, s.brushOpacity)
        perEraserSettings[s.activeEraserBrush.id] = captureSettingFrom(s.activeEraserBrush, s.eraserSize, s.eraserOpacity)
        return SavedBrushState(
            activeBrushId = s.activeBrush.id,
            activeEngineType = s.activeBrush.engineType.name,
            activeStrokeLabel = s.activeStrokeLabel,
            brushSize = s.brushSize,
            brushOpacity = s.brushOpacity,
            eraserSize = s.eraserSize,
            eraserOpacity = s.eraserOpacity,
            stabilizerLevel = s.stabilizerLevel,
            perBrushSettings = perBrushSettings.toMap(),
            activeEraserBrushId = s.activeEraserBrush.id,
            activeEraserEngineType = s.activeEraserBrush.engineType.name,
            activeEraserStrokeLabel = s.eraserStrokeLabel,
            perEraserSettings = perEraserSettings.toMap(),
            eraserStabilizerLevel = s.eraserStabilizerLevel,
            outlineColorInt = s.outlineColor.toArgb(),
            outlineWidthRatio = s.outlineWidthRatio
        )
    }

    private fun scheduleBrushAutosave() {
        brushSaveJob?.cancel()
        val snapshot = buildSavedBrushState()
        brushSaveJob = viewModelScope.launch {
            delay(220L)
            repository.saveBrushStateAsync(snapshot)
        }
    }

    private fun flushBrushStateImmediately() {
        brushSaveJob?.cancel()
        brushSaveJob = null
        repository.saveBrushStateAsync(buildSavedBrushState())
    }

    private fun strokeLabelForEngine(engineType: BrushEngineType): String = when (engineType) {
        BrushEngineType.SOLID_ROUND -> "Trazo Sólido Continuo"
        BrushEngineType.HAIR_TAPERED -> "Trazo Cabello (Puntiagudo)"
        BrushEngineType.CALLIGRAPHY -> "Trazo Caligráfico"
        BrushEngineType.DOUBLE_LINE -> "Trazo Doble Paralelo"
        BrushEngineType.DASHED_TECHNICAL -> "Trazo Discontinuo"
        BrushEngineType.DOTTED_CHAIN -> "Trazo Punteado"
        BrushEngineType.RIBBON_WAVE -> "Trazo Cinta Ondulada"
        BrushEngineType.FLAT_BRUSH -> "Brocha Plana"
        BrushEngineType.FAN_BRUSH -> "Brocha Abanico"
        BrushEngineType.DRY_BRUSH -> "Brocha Seca"
        BrushEngineType.OIL_BRISTLE -> "Brocha Óleo"
        BrushEngineType.SUMI_INK -> "Brocha Sumi-e"
        BrushEngineType.SOFT_AIRBRUSH -> "Trazo Difuminado"
        BrushEngineType.WATERCOLOR -> "Trazo Acuarela"
        BrushEngineType.GRAPHITE_PENCIL -> "Trazo Lápiz Grafito"
        BrushEngineType.CHARCOAL -> "Trazo Carboncillo"
        BrushEngineType.NEON_GLOW -> "Trazo Neón Luminoso"
        BrushEngineType.PARTICLE_SPRAY -> "Trazo Spray"
        BrushEngineType.SPARKLE_STAR -> "Trazo Destellos"
        BrushEngineType.FOLIAGE_LEAF -> "Trazo de Hojas"
        BrushEngineType.HALFTONE_DOT -> "Trazo Semitono"
        BrushEngineType.PIXEL_SQUARE -> "Trazo Píxel"
        BrushEngineType.OUTLINE_STROKE -> "Trazo con Contorno"
        else -> BrushCatalog.allBrushes.firstOrNull { it.engineType == engineType }?.name ?: "Trazo Personalizado"
    }

    fun setStudioSessionActive(active: Boolean) {
        sessionActive = active
        if (active) {
            startDurationTicker()
        } else {
            sessionTimerJob?.cancel()
            sessionTimerJob = null
            flushProgressOnBackground()
        }
    }

    private fun startDurationTicker() {
        if (sessionTimerJob?.isActive == true) return
        sessionTimerJob = viewModelScope.launch {
            var elapsedSinceSync = 0
            while (isActive) {
                delay(1_000L)
                val state = _uiState.value
                if (!state.isLoading && state.project != null) {
                    val nextDuration = state.drawingDurationMs + 1_000L
                    _uiState.update { it.copy(drawingDurationMs = nextDuration) }
                    elapsedSinceSync++
                    if (elapsedSinceSync >= 15) {
                        elapsedSinceSync = 0
                        repository.updateDrawingDuration(state.project.id, nextDuration)
                    }
                }
            }
        }
    }

    private fun markLayerDirty(layerId: String) {
        dirtyLayerIds.add(layerId)
        layerRevisions[layerId] = (layerRevisions[layerId] ?: 0L) + 1L
    }

    private fun flushProgressOnBackground() {
        flushBrushStateImmediately()
        if (isExiting) return
        val state = _uiState.value
        val project = state.project ?: return
        if (state.isLoading) return

        // If user paused/left mid-stroke, include the active layer so partial strokes are not lost
        if (currentStrokeBeforeBitmap != null) {
            state.activeLayer?.let { markLayerDirty(it.id) }
        }

        structureSaveJob?.cancel()
        thumbnailSaveJob?.cancel()
        layerSaveJobs.values.forEach { it.cancel() }
        layerSaveJobs.clear()

        val dirtyCopies = mutableMapOf<String, Bitmap>()
        val dirtyVectors = mutableMapOf<String, Pair<List<VectorElement>, Bitmap?>>()
        dirtyLayerIds.toList().forEach { id ->
            val targetLayer = state.layers.firstOrNull { it.id == id }
            val bmp = targetLayer?.bitmap
            if (bmp != null && !bmp.isRecycled) {
                dirtyCopies[id] = bmp.copy(Bitmap.Config.ARGB_8888, false)
            }
            if (targetLayer != null) {
                val baseCopy = targetLayer.vectorBaseBitmap
                    ?.takeIf { !it.isRecycled }
                    ?.copy(Bitmap.Config.ARGB_8888, false)
                dirtyVectors[id] = targetLayer.vectorElements to baseCopy
            }
        }
        dirtyLayerIds.clear()

        val allLayerCopies = state.layers.mapNotNull { layer ->
            if (layer.bitmap.isRecycled) null
            else layer.copy(bitmap = layer.bitmap.copy(Bitmap.Config.ARGB_8888, false))
        }

        repository.flushProjectSnapshotAsync(
            entity = project,
            backgroundStyle = state.backgroundStyle,
            layerMetas = snapshotMetas(state.layers),
            dirtyLayerCopies = dirtyCopies,
            allLayerCopies = allLayerCopies,
            folders = state.folders,
            strokeCount = state.strokeCount,
            drawingDurationMs = state.drawingDurationMs,
            activeLayerId = state.activeLayer?.id,
            dirtyVectors = dirtyVectors
        )
    }

    private fun recycleTransformBitmaps(t: TransformPreviewState?) {
        if (t == null) return
        if (t.isImportedImage || t.isSelectionTransform) {
            t.sourceBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
        t.baseBitmapOutsideSelection?.let { if (!it.isRecycled) it.recycle() }
        t.folderSelectionSnapshots.values.forEach { (patch, outside) ->
            if (!patch.isRecycled) patch.recycle()
            if (!outside.isRecycled) outside.recycle()
        }
        t.folderFullSnapshots.values.forEach { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        t.vectorSelectionBaseSplits.values.forEach { (patch, outside) ->
            if (!patch.isRecycled) patch.recycle()
            if (!outside.isRecycled) outside.recycle()
        }
    }

    private fun applyOpacityToVectorElement(element: VectorElement, factor: Float): VectorElement {
        if (factor >= 0.999f) return element
        val clamped = factor.coerceIn(0.01f, 1f)
        return when (element) {
            is VectorElement.BrushStroke -> element.copy(opacity = (element.opacity * clamped).coerceIn(0.01f, 1f))
            is VectorElement.Shape -> element.copy(opacity = (element.opacity * clamped).coerceIn(0.01f, 1f))
            is VectorElement.LassoFill -> element.copy(opacity = (element.opacity * clamped).coerceIn(0.01f, 1f))
            is VectorElement.MangaPanel -> {
                val a = (android.graphics.Color.alpha(element.borderColor) * clamped).toInt().coerceIn(1, 255)
                element.copy(borderColor = (element.borderColor and 0x00FFFFFF) or (a shl 24))
            }
            is VectorElement.TextStamp -> {
                val a = (android.graphics.Color.alpha(element.colorInt) * clamped).toInt().coerceIn(1, 255)
                element.copy(colorInt = (element.colorInt and 0x00FFFFFF) or (a shl 24))
            }
        }
    }

    private fun classifyLayerVectorSelection(
        layer: CanvasLayer,
        selPath: Path,
        canvasW: Int,
        canvasH: Int
    ): Set<String>? {
        if (layer.vectorElements.isEmpty()) return null
        val insideIds = HashSet<String>()
        for (el in layer.vectorElements) {
            when (classifyElementAgainstSelection(el, selPath, canvasW, canvasH)) {
                SelectionContainment.INSIDE -> insideIds.add(el.id)
                SelectionContainment.OUTSIDE -> Unit
                SelectionContainment.PARTIAL -> return null
            }
        }
        return insideIds
    }

    private fun transformRasterBitmap(
        source: Bitmap,
        canvasW: Int,
        canvasH: Int,
        t: TransformPreviewState,
        paint: android.graphics.Paint
    ): Bitmap {
        val out = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
        if (!source.isRecycled) {
            BrushEngine.drawTransformedBitmap(
                canvas = Canvas(out),
                source = source,
                boxWidth = canvasW.toFloat(),
                boxHeight = canvasH.toFloat(),
                canvasWidth = canvasW,
                canvasHeight = canvasH,
                offsetX = t.offsetX,
                offsetY = t.offsetY,
                scale = t.scale,
                rotationDeg = t.rotationDeg,
                flipH = t.flipH,
                flipV = t.flipV,
                paint = paint
            )
        }
        return out
    }

    private fun buildRelTransformMatrix(w: Int, h: Int, t: TransformPreviewState): Matrix =
        Matrix().apply {
            postTranslate(-(w / 2f + t.initialOffsetX), -(h / 2f + t.initialOffsetY))
            postScale(if (t.flipH) -t.scale else t.scale, if (t.flipV) -t.scale else t.scale)
            postRotate(t.rotationDeg)
            postTranslate(w / 2f + t.offsetX, h / 2f + t.offsetY)
        }

    private fun extractSelectionPair(
        fullSource: Bitmap,
        selPath: Path,
        left: Int,
        top: Int,
        patchW: Int,
        patchH: Int
    ): Pair<Bitmap, Bitmap> {
        // Uses SRC_IN / DST_OUT path masking for full compatibility across legacy/software renderers
        val selectedPatch = Bitmap.createBitmap(patchW, patchH, Bitmap.Config.ARGB_8888)
        val patchCanvas = Canvas(selectedPatch)
        val maskPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
            color = android.graphics.Color.BLACK
        }
        patchCanvas.save()
        patchCanvas.translate(-left.toFloat(), -top.toFloat())
        patchCanvas.drawPath(selPath, maskPaint)
        patchCanvas.restore()
        val srcInPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        }
        patchCanvas.drawBitmap(fullSource, -left.toFloat(), -top.toFloat(), srcInPaint)

        val outsideCanvas = Canvas(fullSource)
        val clearPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
            color = android.graphics.Color.BLACK
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
        }
        outsideCanvas.drawPath(selPath, clearPaint)
        return selectedPatch to fullSource
    }

    private fun buildFolderTransformState(state: StudioUiState, folderId: String): TransformPreviewState? {
        val folder = state.folders.firstOrNull { it.id == folderId } ?: return null
        val project = state.project ?: return null
        val folderLayers = state.layers.filter { it.folderId == folderId && !it.bitmap.isRecycled }
        if (folderLayers.isEmpty()) return null
        val w = project.width
        val h = project.height
        val selPath = state.selectionPath?.takeIf { !it.isEmpty }
        val layerIds = folderLayers.map { it.id }.toSet()

        return if (selPath != null) {
            val rawBounds = android.graphics.RectF()
            selPath.computeBounds(rawBounds, true)
            val left = rawBounds.left.toInt().coerceIn(0, (w - 1).coerceAtLeast(0))
            val top = rawBounds.top.toInt().coerceIn(0, (h - 1).coerceAtLeast(0))
            val right = kotlin.math.ceil(rawBounds.right.toDouble()).toInt().coerceIn(left + 1, w)
            val bottom = kotlin.math.ceil(rawBounds.bottom.toDouble()).toInt().coerceIn(top + 1, h)
            val patchW = (right - left).coerceAtLeast(1)
            val patchH = (bottom - top).coerceAtLeast(1)
            val snapshots = HashMap<String, Pair<Bitmap, Bitmap>>(folderLayers.size)
            val vectorInsideMap = HashMap<String, Set<String>>()
            val vectorBaseSplits = HashMap<String, Pair<Bitmap, Bitmap>>()
            for (layer in folderLayers) {
                val pureVectorInside = classifyLayerVectorSelection(layer, selPath, w, h)
                if (pureVectorInside != null) {
                    vectorInsideMap[layer.id] = pureVectorInside
                    val base = layer.vectorBaseBitmap
                    if (base != null && !base.isRecycled) {
                        val baseCopy = base.copy(Bitmap.Config.ARGB_8888, true)
                        vectorBaseSplits[layer.id] = extractSelectionPair(baseCopy, selPath, left, top, patchW, patchH)
                    }
                } else {
                    val fullSource = if (layer.vectorElements.isNotEmpty()) {
                        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                            VectorRenderer.rebuildLayerBitmap(layer.copy(bitmap = bmp), w, h)
                        }
                    } else {
                        layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                    }
                    snapshots[layer.id] = extractSelectionPair(fullSource, selPath, left, top, patchW, patchH)
                }
            }
            val initOffsetX = (left + patchW / 2f) - w / 2f
            val initOffsetY = (top + patchH / 2f) - h / 2f
            val selPts = activeSelectionPoints?.map { PointF(it.x, it.y) }
                ?: samplePathToPolygon(selPath, maxPoints = 600)
            TransformPreviewState(
                offsetX = initOffsetX,
                offsetY = initOffsetY,
                initialOffsetX = initOffsetX,
                initialOffsetY = initOffsetY,
                scale = 1f,
                rotationDeg = 0f,
                opacity = 1f,
                originalLayerOpacity = 1f,
                isSelectionTransform = true,
                boxWidth = patchW.toFloat(),
                boxHeight = patchH.toFloat(),
                originalSelectionPoints = selPts,
                targetFolderId = folderId,
                folderLayerIds = layerIds,
                folderSelectionSnapshots = snapshots,
                originalFolderOpacity = folder.opacity,
                vectorSelectionInsideIds = vectorInsideMap,
                vectorSelectionBaseSplits = vectorBaseSplits
            )
        } else {
            // Vector layers render directly in vector during live preview (no raster snapshot needed!)
            TransformPreviewState(
                opacity = folder.opacity,
                originalLayerOpacity = folder.opacity,
                boxWidth = w.toFloat(),
                boxHeight = h.toFloat(),
                targetFolderId = folderId,
                folderLayerIds = layerIds,
                originalFolderOpacity = folder.opacity
            )
        }
    }

    private fun buildSelectionTransformState(state: StudioUiState): TransformPreviewState? {
        val layer = state.activeLayer ?: return null
        val project = state.project ?: return null
        val selPath = state.selectionPath ?: return null
        if (selPath.isEmpty || layer.bitmap.isRecycled) return null

        val w = project.width
        val h = project.height
        val rawBounds = android.graphics.RectF()
        selPath.computeBounds(rawBounds, true)
        val left = rawBounds.left.toInt().coerceIn(0, (w - 1).coerceAtLeast(0))
        val top = rawBounds.top.toInt().coerceIn(0, (h - 1).coerceAtLeast(0))
        val right = kotlin.math.ceil(rawBounds.right.toDouble()).toInt().coerceIn(left + 1, w)
        val bottom = kotlin.math.ceil(rawBounds.bottom.toDouble()).toInt().coerceIn(top + 1, h)
        val patchW = (right - left).coerceAtLeast(1)
        val patchH = (bottom - top).coerceAtLeast(1)
        if (patchW <= 0 || patchH <= 0) return null

        val initOffsetX = (left + patchW / 2f) - w / 2f
        val initOffsetY = (top + patchH / 2f) - h / 2f
        val selPts = activeSelectionPoints?.map { PointF(it.x, it.y) }
            ?: samplePathToPolygon(selPath, maxPoints = 600)

        // Pure-vector selection path: keep every vector element lossless during preview and commit
        val pureVectorInside = classifyLayerVectorSelection(layer, selPath, w, h)
        if (pureVectorInside != null) {
            val baseSplits = if (layer.vectorBaseBitmap != null && !layer.vectorBaseBitmap.isRecycled) {
                val baseCopy = layer.vectorBaseBitmap.copy(Bitmap.Config.ARGB_8888, true)
                mapOf(layer.id to extractSelectionPair(baseCopy, selPath, left, top, patchW, patchH))
            } else {
                emptyMap()
            }
            return TransformPreviewState(
                offsetX = initOffsetX,
                offsetY = initOffsetY,
                initialOffsetX = initOffsetX,
                initialOffsetY = initOffsetY,
                scale = 1f,
                rotationDeg = 0f,
                opacity = 1f,
                originalLayerOpacity = layer.opacity,
                isSelectionTransform = true,
                boxWidth = patchW.toFloat(),
                boxHeight = patchH.toFloat(),
                originalSelectionPoints = selPts,
                vectorSelectionInsideIds = mapOf(layer.id to pureVectorInside),
                vectorSelectionBaseSplits = baseSplits
            )
        }

        // Raster or partial mid-stroke cut fallback
        val fullSource = if (layer.vectorElements.isNotEmpty()) {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
                val tempLayer = layer.copy(bitmap = bmp)
                VectorRenderer.rebuildLayerBitmap(tempLayer, w, h)
            }
        } else {
            layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        }

        val (selectedPatch, outsideBase) = extractSelectionPair(fullSource, selPath, left, top, patchW, patchH)

        return TransformPreviewState(
            offsetX = initOffsetX,
            offsetY = initOffsetY,
            initialOffsetX = initOffsetX,
            initialOffsetY = initOffsetY,
            scale = 1f,
            rotationDeg = 0f,
            opacity = 1f,
            originalLayerOpacity = layer.opacity,
            isSelectionTransform = true,
            sourceBitmap = selectedPatch,
            baseBitmapOutsideSelection = outsideBase,
            boxWidth = patchW.toFloat(),
            boxHeight = patchH.toFloat(),
            originalSelectionPoints = selPts
        )
    }

    fun selectTool(tool: StudioTool) {
        _uiState.update { state ->
            val currentTransform = state.transformState
            if (tool != StudioTool.TRANSFORM) {
                recycleTransformBitmaps(currentTransform)
            }
            val nextTransform = if (tool == StudioTool.TRANSFORM && currentTransform == null) {
                state.selectedFolderId?.let { fId -> buildFolderTransformState(state, fId) }
                    ?: buildSelectionTransformState(state)
                    ?: run {
                        val activeOpacity = state.activeLayer?.opacity ?: 1f
                        val w = state.project?.width?.toFloat() ?: 0f
                        val h = state.project?.height?.toFloat() ?: 0f
                        TransformPreviewState(
                            opacity = activeOpacity,
                            originalLayerOpacity = activeOpacity,
                            boxWidth = w,
                            boxHeight = h
                        )
                    }
            } else if (tool != StudioTool.TRANSFORM) {
                null
            } else {
                currentTransform
            }

            state.copy(
                activeTool = tool,
                transformState = nextTransform,
                eyedropperColor = null,
                eyedropperCanvasPos = null
            )
        }
    }

    fun selectBrush(brush: BrushPreset) {
        val currentState = _uiState.value
        perBrushSettings[currentState.activeBrush.id] = captureSettingFrom(
            currentState.activeBrush,
            currentState.brushSize,
            currentState.brushOpacity
        )
        val savedForBrush = perBrushSettings[brush.id]
        val nextSize = savedForBrush?.size ?: brush.defaultSize
        val nextOpacity = savedForBrush?.opacity ?: brush.defaultOpacity
        val tunedBrush = applySavedOverrides(brush, savedForBrush)
        perBrushSettings[brush.id] = captureSettingFrom(tunedBrush, nextSize, nextOpacity)
        _uiState.update {
            it.copy(
                activeBrush = tunedBrush,
                activeStrokeLabel = strokeLabelForEngine(tunedBrush.engineType),
                brushSize = nextSize,
                brushOpacity = nextOpacity,
                activeTool = StudioTool.BRUSH
            )
        }
        flushBrushStateImmediately()
    }

    fun setStrokeType(engineType: BrushEngineType, label: String, forEraser: Boolean = false) {
        if (forEraser) {
            setEraserStrokeType(engineType, label)
            return
        }
        val matchingPreset = _uiState.value.allAvailableBrushes.firstOrNull { it.engineType == engineType }
        _uiState.update { state ->
            val updatedBrush = if (matchingPreset != null) {
                applySavedOverrides(matchingPreset, perBrushSettings[matchingPreset.id])
            } else {
                state.activeBrush.copy(engineType = engineType)
            }
            state.copy(
                activeBrush = updatedBrush,
                activeStrokeLabel = label,
                activeTool = StudioTool.BRUSH
            )
        }
        flushBrushStateImmediately()
    }

    fun selectEraserBrush(brush: BrushPreset) {
        val currentState = _uiState.value
        perEraserSettings[currentState.activeEraserBrush.id] = captureSettingFrom(
            currentState.activeEraserBrush,
            currentState.eraserSize,
            currentState.eraserOpacity
        )
        val savedForBrush = perEraserSettings[brush.id]
        val nextSize = savedForBrush?.size ?: brush.defaultSize.coerceAtLeast(18f)
        val nextOpacity = savedForBrush?.opacity ?: brush.defaultOpacity
        val tunedBrush = applySavedOverrides(brush, savedForBrush)
        perEraserSettings[brush.id] = captureSettingFrom(tunedBrush, nextSize, nextOpacity)
        _uiState.update {
            it.copy(
                activeEraserBrush = tunedBrush,
                eraserStrokeLabel = strokeLabelForEngine(tunedBrush.engineType),
                eraserSize = nextSize,
                eraserOpacity = nextOpacity,
                activeTool = StudioTool.ERASER
            )
        }
        flushBrushStateImmediately()
    }

    fun setEraserStrokeType(engineType: BrushEngineType, label: String) {
        val matchingPreset = _uiState.value.allAvailableBrushes.firstOrNull { it.engineType == engineType }
        _uiState.update { state ->
            val updatedBrush = if (matchingPreset != null) {
                applySavedOverrides(matchingPreset, perEraserSettings[matchingPreset.id])
            } else {
                state.activeEraserBrush.copy(engineType = engineType)
            }
            state.copy(
                activeEraserBrush = updatedBrush,
                eraserStrokeLabel = label,
                activeTool = StudioTool.ERASER
            )
        }
        flushBrushStateImmediately()
    }

    fun setBrushSize(size: Float) {
        val clamped = size.coerceIn(1f, 220f)
        _uiState.update { state ->
            perBrushSettings[state.activeBrush.id] = captureSettingFrom(state.activeBrush, clamped, state.brushOpacity)
            state.copy(brushSize = clamped)
        }
        scheduleBrushAutosave()
    }

    fun setBrushOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.02f, 1f)
        _uiState.update { state ->
            perBrushSettings[state.activeBrush.id] = captureSettingFrom(state.activeBrush, state.brushSize, clamped)
            state.copy(brushOpacity = clamped)
        }
        scheduleBrushAutosave()
    }

    fun setActiveSize(size: Float) {
        val clamped = size.coerceIn(1f, 220f)
        _uiState.update { state ->
            if (state.activeTool == StudioTool.ERASER) {
                perEraserSettings[state.activeEraserBrush.id] = captureSettingFrom(state.activeEraserBrush, clamped, state.eraserOpacity)
                state.copy(eraserSize = clamped)
            } else {
                perBrushSettings[state.activeBrush.id] = captureSettingFrom(state.activeBrush, clamped, state.brushOpacity)
                state.copy(brushSize = clamped)
            }
        }
        scheduleBrushAutosave()
    }

    fun setActiveOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.02f, 1f)
        _uiState.update { state ->
            if (state.activeTool == StudioTool.ERASER) {
                perEraserSettings[state.activeEraserBrush.id] = captureSettingFrom(state.activeEraserBrush, state.eraserSize, clamped)
                state.copy(eraserOpacity = clamped)
            } else {
                perBrushSettings[state.activeBrush.id] = captureSettingFrom(state.activeBrush, state.brushSize, clamped)
                state.copy(brushOpacity = clamped)
            }
        }
        scheduleBrushAutosave()
    }

    fun updateBrushAdjustments(
        forEraser: Boolean,
        size: Float? = null,
        opacity: Float? = null,
        hardness: Float? = null,
        spacing: Float? = null,
        scatter: Float? = null,
        flow: Float? = null,
        taperStart: Float? = null
    ) {
        _uiState.update { state ->
            if (forEraser) {
                val nextSize = size?.coerceIn(1f, 220f) ?: state.eraserSize
                val nextOpacity = opacity?.coerceIn(0.02f, 1f) ?: state.eraserOpacity
                val nextBrush = state.activeEraserBrush.copy(
                    hardness = hardness?.coerceIn(0.05f, 1f) ?: state.activeEraserBrush.hardness,
                    spacing = spacing?.coerceIn(0.03f, 1f) ?: state.activeEraserBrush.spacing,
                    scatter = scatter?.coerceIn(0f, 1f) ?: state.activeEraserBrush.scatter,
                    defaultOpacity = flow?.coerceIn(0.05f, 1f) ?: state.activeEraserBrush.defaultOpacity,
                    taperStart = taperStart?.coerceIn(0f, 1f) ?: state.activeEraserBrush.taperStart
                )
                perEraserSettings[nextBrush.id] = captureSettingFrom(nextBrush, nextSize, nextOpacity)
                state.copy(
                    activeEraserBrush = nextBrush,
                    eraserSize = nextSize,
                    eraserOpacity = nextOpacity
                )
            } else {
                val nextSize = size?.coerceIn(1f, 220f) ?: state.brushSize
                val nextOpacity = opacity?.coerceIn(0.02f, 1f) ?: state.brushOpacity
                val nextBrush = state.activeBrush.copy(
                    hardness = hardness?.coerceIn(0.05f, 1f) ?: state.activeBrush.hardness,
                    spacing = spacing?.coerceIn(0.03f, 1f) ?: state.activeBrush.spacing,
                    scatter = scatter?.coerceIn(0f, 1f) ?: state.activeBrush.scatter,
                    defaultOpacity = flow?.coerceIn(0.05f, 1f) ?: state.activeBrush.defaultOpacity,
                    taperStart = taperStart?.coerceIn(0f, 1f) ?: state.activeBrush.taperStart
                )
                perBrushSettings[nextBrush.id] = captureSettingFrom(nextBrush, nextSize, nextOpacity)
                state.copy(
                    activeBrush = nextBrush,
                    brushSize = nextSize,
                    brushOpacity = nextOpacity
                )
            }
        }
        scheduleBrushAutosave()
    }

    fun resetBrushAdjustments(forEraser: Boolean) {
        _uiState.update { state ->
            if (forEraser) {
                val base = BrushCatalog.allBrushes.firstOrNull { it.id == state.activeEraserBrush.id }
                    ?: BrushCatalog.allBrushes.first()
                val restored = base.copy(engineType = state.activeEraserBrush.engineType)
                val nextSize = base.defaultSize.coerceAtLeast(18f)
                perEraserSettings[restored.id] = SavedBrushSetting(nextSize, base.defaultOpacity)
                state.copy(
                    activeEraserBrush = restored,
                    eraserSize = nextSize,
                    eraserOpacity = base.defaultOpacity
                )
            } else {
                val base = BrushCatalog.allBrushes.firstOrNull { it.id == state.activeBrush.id }
                    ?: BrushCatalog.allBrushes.first()
                val restored = base.copy(engineType = state.activeBrush.engineType)
                perBrushSettings[restored.id] = SavedBrushSetting(base.defaultSize, base.defaultOpacity)
                state.copy(
                    activeBrush = restored,
                    brushSize = base.defaultSize,
                    brushOpacity = base.defaultOpacity
                )
            }
        }
        flushBrushStateImmediately()
    }

    fun createCustomPalette(name: String, includeActiveColor: Boolean = true): String {
        val cleanName = name.trim().ifBlank { "Mi paleta" }
        val newId = UUID.randomUUID().toString()
        val state = _uiState.value
        val seedColors = if (includeActiveColor) listOf(state.activeColor.toArgb()) else emptyList()
        val updated = state.customPalettes + CustomColorPalette(
            id = newId,
            name = cleanName,
            colorsArgb = seedColors
        )
        _uiState.update { it.copy(customPalettes = updated) }
        repository.saveCustomPalettesAsync(updated)
        return newId
    }

    fun renameCustomPalette(paletteId: String, newName: String) {
        val cleanName = newName.trim()
        if (cleanName.isBlank()) return
        val updated = _uiState.value.customPalettes.map {
            if (it.id == paletteId) it.copy(name = cleanName) else it
        }
        _uiState.update { it.copy(customPalettes = updated) }
        repository.saveCustomPalettesAsync(updated)
    }

    fun deleteCustomPalette(paletteId: String) {
        val updated = _uiState.value.customPalettes.filterNot { it.id == paletteId }
        _uiState.update { it.copy(customPalettes = updated) }
        repository.saveCustomPalettesAsync(updated)
    }

    fun addColorToCustomPalette(paletteId: String, color: Color) {
        val argb = color.toArgb()
        val updated = _uiState.value.customPalettes.map { palette ->
            if (palette.id != paletteId) {
                palette
            } else if (palette.colorsArgb.contains(argb) || palette.colorsArgb.size >= 48) {
                palette
            } else {
                palette.copy(colorsArgb = palette.colorsArgb + argb)
            }
        }
        _uiState.update { it.copy(customPalettes = updated) }
        repository.saveCustomPalettesAsync(updated)
    }

    fun removeColorFromCustomPalette(paletteId: String, colorArgb: Int) {
        val updated = _uiState.value.customPalettes.map { palette ->
            if (palette.id == paletteId) {
                palette.copy(colorsArgb = palette.colorsArgb.filterNot { it == colorArgb })
            } else {
                palette
            }
        }
        _uiState.update { it.copy(customPalettes = updated) }
        repository.saveCustomPalettesAsync(updated)
    }

    fun setStabilizer(level: Int, forEraser: Boolean? = null) {
        val clamped = level.coerceIn(0, 10)
        _uiState.update { state ->
            val targetEraser = forEraser ?: (
                state.activeTool == StudioTool.ERASER ||
                    (state.activeTool == StudioTool.LASSO_FILL && state.lassoFillEraseMode)
                )
            if (targetEraser) {
                state.copy(eraserStabilizerLevel = clamped)
            } else {
                state.copy(stabilizerLevel = clamped)
            }
        }
        scheduleBrushAutosave()
    }

    fun setFadeInTaper(enabled: Boolean) {
        _uiState.update { it.copy(fadeInTaper = enabled) }
    }

    fun setShapeAssist(type: ShapeAssistType) {
        _uiState.update { it.copy(shapeAssist = type) }
    }

    fun setShapeFilled(filled: Boolean) {
        _uiState.update { it.copy(shapeFilled = filled) }
    }

    fun setBucketTolerance(tolerance: Int) {
        _uiState.update { it.copy(bucketTolerance = tolerance.coerceIn(0, 120)) }
    }

    fun setBucketExpand(expand: Int) {
        _uiState.update { it.copy(bucketExpand = expand.coerceIn(0, 3)) }
    }

    fun selectColor(color: Color) {
        _uiState.update { state ->
            val updatedRecent = (listOf(color) + state.recentColors.filter { it != color }).take(14)
            state.copy(activeColor = color, recentColors = updatedRecent)
        }
    }

    fun selectOutlineColor(color: Color) {
        _uiState.update { state ->
            val updatedRecent = (listOf(color) + state.recentColors.filter { it != color }).take(14)
            state.copy(outlineColor = color, recentColors = updatedRecent)
        }
        scheduleBrushAutosave()
    }

    fun setOutlineWidthRatio(ratio: Float) {
        val clamped = ratio.coerceIn(0.08f, 0.80f)
        _uiState.update { it.copy(outlineWidthRatio = clamped) }
        scheduleBrushAutosave()
    }

    fun addRuler(mode: RulerMode) {
        if (mode == RulerMode.NONE) {
            clearAllRulers()
            return
        }
        val project = _uiState.value.project ?: return
        _uiState.update { state ->
            val baseX = project.width / 2f
            val baseY = project.height / 2f
            val shift = ((state.rulers.size % 5) - 2) * 36f
            val candidateX = (baseX + if (state.rulers.any { kotlin.math.hypot(it.centerX - baseX, it.centerY - baseY) < 24f }) shift else 0f)
                .coerceIn(48f, (project.width - 48f).coerceAtLeast(48f))
            val candidateY = (baseY + if (state.rulers.any { kotlin.math.hypot(it.centerX - baseX, it.centerY - baseY) < 24f }) shift else 0f)
                .coerceIn(48f, (project.height - 48f).coerceAtLeast(48f))
            val newRuler = RulerState(
                mode = mode,
                centerX = candidateX,
                centerY = candidateY,
                angleDegrees = if (mode == RulerMode.STRAIGHT && state.rulers.any { it.mode == RulerMode.STRAIGHT }) 45f else 0f,
                radius = minOf(project.width, project.height) * 0.25f,
                kaleidoscopeSegments = 6
            )
            state.copy(
                rulers = state.rulers + newRuler,
                activeRulerId = newRuler.id
            )
        }
    }

    fun selectRuler(id: String) {
        _uiState.update { state ->
            if (state.rulers.any { it.id == id }) state.copy(activeRulerId = id) else state
        }
    }

    fun removeRuler(id: String) {
        _uiState.update { state ->
            val remaining = state.rulers.filterNot { it.id == id }
            val nextActive = if (state.activeRulerId == id) remaining.lastOrNull()?.id else state.activeRulerId
            state.copy(
                rulers = remaining,
                activeRulerId = nextActive,
                isMovingRulerMode = if (remaining.isEmpty()) false else state.isMovingRulerMode
            )
        }
    }

    fun clearAllRulers() {
        _uiState.update {
            it.copy(
                rulers = emptyList(),
                activeRulerId = null,
                isMovingRulerMode = false
            )
        }
    }

    fun toggleMovingRulerMode(enabled: Boolean? = null) {
        _uiState.update { state ->
            val next = enabled ?: !state.isMovingRulerMode
            state.copy(isMovingRulerMode = if (state.rulers.isEmpty()) false else next)
        }
    }

    fun updateRulerParams(
        rulerId: String? = null,
        centerX: Float? = null,
        centerY: Float? = null,
        angleDegrees: Float? = null,
        radius: Float? = null,
        kaleidoscopeSegments: Int? = null
    ) {
        val project = _uiState.value.project
        _uiState.update { state ->
            val targetId = rulerId ?: state.activeRuler?.id ?: return@update state
            val minX = -(project?.width?.times(0.25f) ?: 200f)
            val maxX = (project?.width?.times(1.25f) ?: 1400f)
            val minY = -(project?.height?.times(0.25f) ?: 200f)
            val maxY = (project?.height?.times(1.25f) ?: 1400f)
            val updated = state.rulers.map { r ->
                if (r.id != targetId) r
                else r.copy(
                    centerX = (centerX ?: r.centerX).coerceIn(minX, maxX),
                    centerY = (centerY ?: r.centerY).coerceIn(minY, maxY),
                    angleDegrees = angleDegrees ?: r.angleDegrees,
                    radius = (radius ?: r.radius).coerceIn(30f, 1200f),
                    kaleidoscopeSegments = (kaleidoscopeSegments ?: r.kaleidoscopeSegments).coerceIn(3, 12)
                )
            }
            state.copy(rulers = updated, activeRulerId = targetId)
        }
    }

    fun resetRulerCenter(rulerId: String? = null) {
        val project = _uiState.value.project ?: return
        updateRulerParams(
            rulerId = rulerId,
            centerX = project.width / 2f,
            centerY = project.height / 2f,
            angleDegrees = 0f
        )
    }

    // --- Drawing Gesture Handlers ---

    fun onStrokeBegin(canvasPoint: PointF) {
        val state = _uiState.value
        if (state.activeTool == StudioTool.EYEDROPPER) {
            sampleEyedropperAt(canvasPoint)
            return
        }

        val layer = state.activeLayer ?: return
        if (layer.bitmap.isRecycled) return
        if (!state.isLayerEffectivelyVisible(layer)) {
            viewModelScope.launch { _events.emit(StudioEvent.Toast("La capa o su carpeta está oculta")) }
            return
        }

        when (state.activeTool) {
            StudioTool.BUCKET -> {
                performFloodFill(canvasPoint)
                return
            }
            StudioTool.MAGIC_WAND -> {
                performMagicWand(canvasPoint)
                return
            }
            StudioTool.BRUSH, StudioTool.ERASER, StudioTool.SMUDGE, StudioTool.BLUR -> {
                currentStrokeBeforeBitmap?.let { prevBefore ->
                    if (!prevBefore.isRecycled) prevBefore.recycle()
                }
                currentStrokeBeforeBitmap = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                currentStrokeDistance = 0f
                hasMovedInCurrentStroke = false
                lastStrokeAngleRad = null
                currentStrokePoints.clear()
                hairDirtyBounds = null
                val snapRuler = BrushEngine.findBestSnapRuler(canvasPoint, state.rulers)
                activeStrokeSnapRulerId = snapRuler?.id
                activeStrokeSnapMode = snapRuler?.mode ?: RulerMode.NONE
                activeStrokeCircleAngleRad = null
                activeStrokeRadialAngleRad = null
                activeStrokeStraightOrigin = null
                activeStrokeStraightProj = 0f

                val snapped = when (snapRuler?.mode) {
                    RulerMode.STRAIGHT -> {
                        val distToLine = BrushEngine.distanceToRulerGuide(canvasPoint, snapRuler)
                        val origin = if (distToLine <= 48f) {
                            PointF(snapRuler.centerX, snapRuler.centerY)
                        } else {
                            PointF(canvasPoint.x, canvasPoint.y)
                        }
                        activeStrokeStraightOrigin = origin
                        val rad = Math.toRadians(snapRuler.angleDegrees.toDouble())
                        val ux = kotlin.math.cos(rad).toFloat()
                        val uy = kotlin.math.sin(rad).toFloat()
                        activeStrokeStraightProj = (canvasPoint.x - origin.x) * ux + (canvasPoint.y - origin.y) * uy
                        BrushEngine.snapPointToRuler(
                            canvasPoint,
                            origin,
                            snapRuler,
                            straightOriginOverride = origin
                        )
                    }
                    RulerMode.CIRCLE -> {
                        val a = kotlin.math.atan2(canvasPoint.y - snapRuler.centerY, canvasPoint.x - snapRuler.centerX)
                        activeStrokeCircleAngleRad = a
                        BrushEngine.snapPointToRuler(canvasPoint, canvasPoint, snapRuler)
                    }
                    RulerMode.RADIAL -> {
                        val distFromCenter = kotlin.math.hypot(canvasPoint.x - snapRuler.centerX, canvasPoint.y - snapRuler.centerY)
                        if (distFromCenter >= 24f) {
                            val a = kotlin.math.atan2(canvasPoint.y - snapRuler.centerY, canvasPoint.x - snapRuler.centerX)
                            activeStrokeRadialAngleRad = a
                            BrushEngine.snapPointToRuler(canvasPoint, canvasPoint, snapRuler, lockedRadialAngleRad = a)
                        } else {
                            PointF(snapRuler.centerX, snapRuler.centerY)
                        }
                    }
                    else -> canvasPoint
                }
                strokeAnchorPoint = snapped
                lastSmoothedPoint = snapped
                if (state.activeTool == StudioTool.BRUSH || state.activeTool == StudioTool.ERASER) {
                    currentStrokePoints.add(PointF(snapped.x, snapped.y))
                }
                val isErasing = state.activeTool == StudioTool.ERASER
                val strokeBrush = state.currentDrawingBrush
                activeBrushIsDeferredDot = (state.activeTool == StudioTool.BRUSH || isErasing) &&
                    BrushEngine.isDirectionalBrush(strokeBrush.engineType)

                if (state.activeTool == StudioTool.BRUSH || isErasing) {
                    currentStrokeSeed = Random.nextLong()
                    currentStrokeSelectionPoints = activeSelectionPoints?.map { PointF(it.x, it.y) }
                        ?: samplePathToPolygon(state.selectionPath, maxPoints = 600)
                    val liveStroke = buildActiveBrushVectorStroke(
                        state = state,
                        layer = layer,
                        points = currentStrokePoints.map { PointF(it.x, it.y) },
                        isErasing = isErasing,
                        brush = strokeBrush
                    )
                    _uiState.update {
                        it.copy(
                            activeVectorLayerId = layer.id,
                            activeVectorStroke = liveStroke,
                            canvasTick = it.canvasTick + 1
                        )
                    }
                } else if (state.activeTool == StudioTool.BLUR) {
                    BrushEngine.applyLocalBlur(layer.bitmap, snapped, state.currentStrokeSize, state.selectionPath)
                    markLayerDirty(layer.id)
                    bumpCanvasTick()
                }
            }
            else -> Unit
        }
    }

    fun onStrokeMove(canvasPoint: PointF) {
        val state = _uiState.value
        if (state.activeTool == StudioTool.EYEDROPPER) {
            sampleEyedropperAt(canvasPoint)
            return
        }
        val layer = state.activeLayer ?: return

        when (state.activeTool) {
            StudioTool.BRUSH, StudioTool.ERASER -> {
                val prev = lastSmoothedPoint ?: canvasPoint
                val isErasing = state.activeTool == StudioTool.ERASER
                val strokeBrush = state.currentDrawingBrush
                val isHairStroke = strokeBrush.engineType == BrushEngineType.HAIR_TAPERED
                val isUniformAirbrush = strokeBrush.engineType == BrushEngineType.SOFT_AIRBRUSH
                val isWholePathLiveBrush = isHairStroke || isUniformAirbrush
                val activeStab = if (isErasing) state.eraserStabilizerLevel else state.stabilizerLevel
                val lockedRuler = activeStrokeSnapRulerId?.let { id ->
                    state.rulers.firstOrNull { it.id == id }
                }

                val nextPointsAdded: Boolean = when (lockedRuler?.mode) {
                    RulerMode.STRAIGHT -> {
                        val origin = activeStrokeStraightOrigin ?: strokeAnchorPoint ?: PointF(lockedRuler.centerX, lockedRuler.centerY)
                        val rad = Math.toRadians(lockedRuler.angleDegrees.toDouble())
                        val ux = kotlin.math.cos(rad).toFloat()
                        val uy = kotlin.math.sin(rad).toFloat()
                        val rawProj = (canvasPoint.x - origin.x) * ux + (canvasPoint.y - origin.y) * uy
                        val weight = com.example.engine.StrokeStabilizer.smoothingWeight(activeStab)
                        val nextProj = activeStrokeStraightProj + (rawProj - activeStrokeStraightProj) * weight
                        val snapped = PointF(origin.x + nextProj * ux, origin.y + nextProj * uy)
                        val stepDist = kotlin.math.hypot((snapped.x - prev.x).toDouble(), (snapped.y - prev.y).toDouble()).toFloat()
                        if (stepDist >= 0.7f) {
                            activeStrokeStraightProj = nextProj
                            hasMovedInCurrentStroke = true
                            lastStrokeAngleRad = rad.toFloat()
                            currentStrokePoints.add(snapped)
                            lastSmoothedPoint = snapped
                            true
                        } else false
                    }
                    RulerMode.CIRCLE -> {
                        val prevAngle = activeStrokeCircleAngleRad ?: kotlin.math.atan2(prev.y - lockedRuler.centerY, prev.x - lockedRuler.centerX)
                        val rawDist = kotlin.math.hypot(canvasPoint.x - lockedRuler.centerX, canvasPoint.y - lockedRuler.centerY)
                        if (rawDist >= 4f) {
                            val rawAngle = kotlin.math.atan2(canvasPoint.y - lockedRuler.centerY, canvasPoint.x - lockedRuler.centerX)
                            val delta = BrushEngine.shortestAngleDelta(prevAngle, rawAngle)
                            val weight = com.example.engine.StrokeStabilizer.smoothingWeight(activeStab)
                            val nextAngle = prevAngle + delta * weight
                            val arcDist = kotlin.math.abs(delta * weight) * lockedRuler.radius
                            if (arcDist >= 0.8f) {
                                val arcPts = BrushEngine.interpolateCircleArcPoints(prevAngle, nextAngle, lockedRuler, maxStepDeg = 3.5f)
                                if (arcPts.isNotEmpty()) {
                                    hasMovedInCurrentStroke = true
                                    currentStrokePoints.addAll(arcPts)
                                    val endPt = arcPts.last()
                                    lastStrokeAngleRad = kotlin.math.atan2(endPt.y - prev.y, endPt.x - prev.x)
                                    activeStrokeCircleAngleRad = nextAngle
                                    lastSmoothedPoint = endPt
                                    true
                                } else false
                            } else false
                        } else false
                    }
                    RulerMode.RADIAL -> {
                        val distFromCenter = kotlin.math.hypot(canvasPoint.x - lockedRuler.centerX, canvasPoint.y - lockedRuler.centerY)
                        if (activeStrokeRadialAngleRad == null && distFromCenter >= 10f) {
                            activeStrokeRadialAngleRad = kotlin.math.atan2(canvasPoint.y - lockedRuler.centerY, canvasPoint.x - lockedRuler.centerX)
                        }
                        val lockedAngle = activeStrokeRadialAngleRad
                        if (lockedAngle != null) {
                            val ux = kotlin.math.cos(lockedAngle)
                            val uy = kotlin.math.sin(lockedAngle)
                            val rawProj = ((canvasPoint.x - lockedRuler.centerX) * ux + (canvasPoint.y - lockedRuler.centerY) * uy).coerceAtLeast(0f)
                            val prevProj = ((prev.x - lockedRuler.centerX) * ux + (prev.y - lockedRuler.centerY) * uy).coerceAtLeast(0f)
                            val weight = com.example.engine.StrokeStabilizer.smoothingWeight(activeStab)
                            val nextProj = prevProj + (rawProj - prevProj) * weight
                            val snapped = PointF(lockedRuler.centerX + nextProj * ux, lockedRuler.centerY + nextProj * uy)
                            val stepDist = kotlin.math.hypot((snapped.x - prev.x).toDouble(), (snapped.y - prev.y).toDouble()).toFloat()
                            if (stepDist >= 0.7f) {
                                hasMovedInCurrentStroke = true
                                lastStrokeAngleRad = lockedAngle
                                currentStrokePoints.add(snapped)
                                lastSmoothedPoint = snapped
                                true
                            } else false
                        } else false
                    }
                    else -> {
                        val effectiveStab = if (isWholePathLiveBrush && activeStab == 0) 2 else activeStab
                        val smoothed = com.example.engine.StrokeStabilizer.smooth(
                            previous = prev,
                            raw = canvasPoint,
                            level = effectiveStab
                        )
                        val dx = smoothed.x - prev.x
                        val dy = smoothed.y - prev.y
                        val stepDist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                        val minStep = if (isWholePathLiveBrush) 0.9f else 0.5f
                        if (stepDist >= minStep) {
                            hasMovedInCurrentStroke = true
                            lastStrokeAngleRad = kotlin.math.atan2(dy, dx)
                            currentStrokePoints.add(PointF(smoothed.x, smoothed.y))
                            lastSmoothedPoint = smoothed
                            true
                        } else false
                    }
                }

                if (nextPointsAdded) {
                    val liveStroke = buildActiveBrushVectorStroke(
                        state = state,
                        layer = layer,
                        points = currentStrokePoints.map { PointF(it.x, it.y) },
                        isErasing = isErasing,
                        brush = strokeBrush
                    )
                    _uiState.update {
                        it.copy(
                            activeVectorLayerId = layer.id,
                            activeVectorStroke = liveStroke,
                            canvasTick = it.canvasTick + 1
                        )
                    }
                }
            }
            StudioTool.SMUDGE -> {
                val prev = lastSmoothedPoint ?: canvasPoint
                val smoothed = com.example.engine.StrokeStabilizer.smooth(prev, canvasPoint, state.stabilizerLevel)
                BrushEngine.applySmudge(layer.bitmap, prev, smoothed, state.currentStrokeSize, selectionClipPath = state.selectionPath)
                lastSmoothedPoint = smoothed
                markLayerDirty(layer.id)
                bumpCanvasTick()
            }
            StudioTool.BLUR -> {
                val prev = lastSmoothedPoint ?: canvasPoint
                val smoothed = com.example.engine.StrokeStabilizer.smooth(prev, canvasPoint, state.stabilizerLevel)
                BrushEngine.applyLocalBlur(layer.bitmap, smoothed, state.currentStrokeSize, selectionClipPath = state.selectionPath)
                lastSmoothedPoint = smoothed
                markLayerDirty(layer.id)
                bumpCanvasTick()
            }
            else -> Unit
        }
    }

    fun onStrokeEnd(endPoint: PointF) {
        val state = _uiState.value
        val layer = state.activeLayer

        if (state.activeTool == StudioTool.EYEDROPPER) {
            if (state.eyedropperColor == null) {
                sampleEyedropperAt(endPoint)
            }
            _uiState.value.eyedropperColor?.let { selectColor(it) }
            _uiState.update {
                it.copy(
                    eyedropperColor = null,
                    eyedropperCanvasPos = null,
                    activeTool = StudioTool.BRUSH
                )
            }
            return
        }

        if (layer == null) return

        val before = currentStrokeBeforeBitmap
        if (before != null) {
            val isErasing = state.activeTool == StudioTool.ERASER
            val isVectorBrushTool = state.activeTool == StudioTool.BRUSH || isErasing
            if (isVectorBrushTool && !layer.bitmap.isRecycled) {
                val strokeBrush = state.currentDrawingBrush
                val activeStab = if (isErasing) state.eraserStabilizerLevel else state.stabilizerLevel
                val finalPoints = if (currentStrokePoints.isNotEmpty()) {
                    val pts = currentStrokePoints.mapTo(ArrayList(currentStrokePoints.size + 4)) { PointF(it.x, it.y) }
                    val lastPt = pts.last()
                    val lockedRuler = activeStrokeSnapRulerId?.let { id -> state.rulers.firstOrNull { it.id == id } }
                    when (lockedRuler?.mode) {
                        RulerMode.CIRCLE -> {
                            val prevAngle = activeStrokeCircleAngleRad
                            val rawDist = kotlin.math.hypot(endPoint.x - lockedRuler.centerX, endPoint.y - lockedRuler.centerY)
                            if (prevAngle != null && rawDist >= 4f && activeStab > 0) {
                                val rawAngle = kotlin.math.atan2(endPoint.y - lockedRuler.centerY, endPoint.x - lockedRuler.centerX)
                                val delta = BrushEngine.shortestAngleDelta(prevAngle, rawAngle)
                                val targetAngle = prevAngle + delta * 0.55f
                                pts.addAll(BrushEngine.interpolateCircleArcPoints(prevAngle, targetAngle, lockedRuler, maxStepDeg = 3.5f))
                            }
                        }
                        RulerMode.STRAIGHT -> {
                            val origin = activeStrokeStraightOrigin ?: strokeAnchorPoint
                            val targetEnd = BrushEngine.snapPointToRuler(endPoint, origin, lockedRuler, straightOriginOverride = origin)
                            com.example.engine.StrokeStabilizer.catchUpPoint(lastPt, targetEnd, activeStab)?.let { pts.add(it) }
                        }
                        RulerMode.RADIAL -> {
                            val lockedAngle = activeStrokeRadialAngleRad
                            if (lockedAngle != null) {
                                val targetEnd = BrushEngine.snapPointToRuler(endPoint, strokeAnchorPoint, lockedRuler, lockedRadialAngleRad = lockedAngle)
                                com.example.engine.StrokeStabilizer.catchUpPoint(lastPt, targetEnd, activeStab)?.let { pts.add(it) }
                            }
                        }
                        else -> {
                            com.example.engine.StrokeStabilizer.catchUpPoint(lastPt, endPoint, activeStab)?.let { pts.add(it) }
                        }
                    }
                    pts
                } else {
                    val pt = lastSmoothedPoint ?: strokeAnchorPoint ?: endPoint
                    listOf(PointF(pt.x, pt.y))
                }
                val element = buildActiveBrushVectorStroke(
                    state = state,
                    layer = layer,
                    points = finalPoints,
                    isErasing = isErasing,
                    brush = strokeBrush
                )
                commitVectorElement(layer.id, element, beforeBitmapOwned = before)
            } else {
                commitBitmapChange(
                    layer.id,
                    before,
                    layer.bitmap.copy(Bitmap.Config.ARGB_8888, true),
                    clearVectors = true
                )
            }
            currentStrokeBeforeBitmap = null
        }
        currentStrokePoints.clear()
        currentStrokeSelectionPoints = null
        hairDirtyBounds = null
        hasMovedInCurrentStroke = false
        activeBrushIsDeferredDot = false
        lastStrokeAngleRad = null
        lastSmoothedPoint = null
        strokeAnchorPoint = null
        activeStrokeSnapRulerId = null
        activeStrokeSnapMode = RulerMode.NONE
        activeStrokeStraightOrigin = null
        activeStrokeStraightProj = 0f
        activeStrokeCircleAngleRad = null
        activeStrokeRadialAngleRad = null
        _uiState.update {
            if (it.activeVectorLayerId != null || it.activeVectorStroke != null) {
                it.copy(activeVectorLayerId = null, activeVectorStroke = null)
            } else it
        }
    }

    fun onStrokeCancel() {
        if (_uiState.value.eyedropperColor != null || _uiState.value.eyedropperCanvasPos != null) {
            _uiState.update { it.copy(eyedropperColor = null, eyedropperCanvasPos = null) }
        }
        val before = currentStrokeBeforeBitmap
        val layer = _uiState.value.activeLayer
        val hadActiveVector = _uiState.value.activeVectorStroke != null
        if (before != null) {
            if (!hadActiveVector && layer != null && !layer.bitmap.isRecycled) {
                val canvas = Canvas(layer.bitmap)
                canvas.drawColor(android.graphics.Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
                canvas.drawBitmap(before, 0f, 0f, null)
            }
            before.recycle()
        }
        currentStrokeBeforeBitmap = null
        currentStrokePoints.clear()
        currentStrokeSelectionPoints = null
        hairDirtyBounds = null
        hasMovedInCurrentStroke = false
        activeBrushIsDeferredDot = false
        lastStrokeAngleRad = null
        lastSmoothedPoint = null
        strokeAnchorPoint = null
        activeStrokeSnapRulerId = null
        activeStrokeSnapMode = RulerMode.NONE
        activeStrokeStraightOrigin = null
        activeStrokeStraightProj = 0f
        activeStrokeCircleAngleRad = null
        activeStrokeRadialAngleRad = null
        _uiState.update {
            it.copy(
                activeVectorLayerId = null,
                activeVectorStroke = null,
                canvasTick = it.canvasTick + 1
            )
        }
    }

    private fun buildActiveBrushVectorStroke(
        state: StudioUiState,
        layer: CanvasLayer,
        points: List<PointF>,
        isErasing: Boolean,
        brush: BrushPreset
    ): VectorElement.BrushStroke = VectorElement.BrushStroke(
        points = points,
        brushId = brush.id,
        sizePx = state.currentStrokeSize,
        opacity = state.currentStrokeOpacity,
        colorInt = state.activeColor.toArgb(),
        isEraser = isErasing,
        alphaLock = layer.alphaLock,
        selectionPoints = currentStrokeSelectionPoints,
        rulers = state.rulers.filter { it.isSymmetryGuide },
        fadeInEnabled = state.fadeInTaper,
        seed = currentStrokeSeed,
        fallbackAngleRad = lastStrokeAngleRad,
        engineTypeOverride = brush.engineType,
        hardnessOverride = brush.hardness,
        spacingOverride = brush.spacing,
        defaultOpacityOverride = brush.defaultOpacity,
        taperStartOverride = brush.taperStart,
        scatterOverride = brush.scatter,
        rulerSnapped = activeStrokeSnapMode != RulerMode.NONE,
        outlineColorInt = state.outlineColor.toArgb(),
        outlineWidthRatio = state.outlineWidthRatio
    )

    fun commitShapeOrMangaPanel(start: PointF, end: PointF, isMangaPanel: Boolean) {
        val state = _uiState.value
        val layer = state.activeLayer ?: return
        val element: VectorElement = if (isMangaPanel) {
            VectorElement.MangaPanel(
                start = PointF(start.x, start.y),
                end = PointF(end.x, end.y),
                borderWidth = state.brushSize.coerceAtLeast(4f),
                borderColor = state.activeColor.toArgb()
            )
        } else {
            VectorElement.Shape(
                shapeType = state.shapeAssist,
                start = PointF(start.x, start.y),
                end = PointF(end.x, end.y),
                sizePx = state.brushSize,
                opacity = state.brushOpacity,
                colorInt = state.activeColor.toArgb(),
                filled = state.shapeFilled,
                alphaLock = layer.alphaLock
            )
        }
        commitVectorElement(layer.id, element)
    }

    fun commitLassoPath(points: List<PointF>) {
        if (points.size < 3) return
        val copied = points.map { PointF(it.x, it.y) }
        val path = Path().apply {
            fillType = Path.FillType.WINDING
            moveTo(copied[0].x, copied[0].y)
            for (i in 1 until copied.size) {
                lineTo(copied[i].x, copied[i].y)
            }
            close()
        }
        activeSelectionPoints = copied
        _uiState.update { it.copy(selectionPath = path) }
    }

    fun setLassoFillEraseMode(erase: Boolean) {
        _uiState.update { it.copy(lassoFillEraseMode = erase) }
    }

    fun commitLassoFill(points: List<PointF>) {
        if (points.size < 3) return
        val state = _uiState.value
        val layer = state.activeLayer ?: return
        if (layer.bitmap.isRecycled) return
        if (!state.isLayerEffectivelyVisible(layer)) {
            viewModelScope.launch { _events.emit(StudioEvent.Toast("La capa o su carpeta está oculta")) }
            return
        }
        val element = VectorElement.LassoFill(
            points = points.map { PointF(it.x, it.y) },
            opacity = state.brushOpacity,
            colorInt = state.activeColor.toArgb(),
            alphaLock = layer.alphaLock,
            selectionPoints = activeSelectionPoints?.map { PointF(it.x, it.y) }
                ?: samplePathToPolygon(state.selectionPath, maxPoints = 600),
            rulers = state.rulers.filter { it.isSymmetryGuide },
            isEraser = state.lassoFillEraseMode
        )
        commitVectorElement(layer.id, element)
    }

    fun clearSelection() {
        activeSelectionPoints = null
        _uiState.update { it.copy(selectionPath = null) }
    }

    fun deleteSelectedPixels() {
        val state = _uiState.value
        val layer = state.activeLayer ?: return
        val path = state.selectionPath ?: return
        val project = state.project ?: return
        val before = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        if (layer.vectorElements.isNotEmpty()) {
            VectorRenderer.rebuildLayerBitmap(layer, project.width, project.height)
        }
        val canvas = Canvas(layer.bitmap)
        val clearPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.FILL
            color = android.graphics.Color.BLACK
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
        }
        canvas.drawPath(path, clearPaint)
        commitBitmapChange(layer.id, before, layer.bitmap.copy(Bitmap.Config.ARGB_8888, true), clearVectors = true)
    }

    fun stampText(text: String, x: Float, y: Float, sizePx: Float, bold: Boolean, italic: Boolean) {
        val state = _uiState.value
        val layer = state.activeLayer ?: return
        if (text.isBlank()) return
        val element = VectorElement.TextStamp(
            text = text,
            x = x,
            y = y,
            sizePx = sizePx,
            colorInt = state.activeColor.toArgb(),
            bold = bold,
            italic = italic,
            alphaLock = layer.alphaLock
        )
        commitVectorElement(layer.id, element)
    }

    private fun performFloodFill(point: PointF) {
        val state = _uiState.value
        val layer = state.activeLayer ?: return
        val project = state.project ?: return
        val x = point.x.toInt()
        val y = point.y.toInt()
        if (x !in 0 until project.width || y !in 0 until project.height) return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val before = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)

            val changed = withContext(Dispatchers.Default) {
                val referenceLayer = state.layers.firstOrNull { it.isReference && state.isLayerEffectivelyVisible(it) }
                val sampleBitmap = if (referenceLayer != null) {
                    referenceLayer.bitmap
                } else {
                    ArtworkRepository.compositeLayers(
                        state.layers,
                        project.width,
                        project.height,
                        state.backgroundStyle,
                        includeBackground = true,
                        folders = state.folders
                    )
                }
                val result = FloodFillEngine.floodFill(
                    targetBitmap = layer.bitmap,
                    sampleBitmap = sampleBitmap,
                    startX = x,
                    startY = y,
                    fillColor = state.activeColor.toArgb(),
                    tolerance = state.bucketTolerance,
                    expandPx = state.bucketExpand
                )
                if (referenceLayer == null) sampleBitmap.recycle()
                result
            }

            if (changed) {
                commitBitmapChange(layer.id, before, layer.bitmap.copy(Bitmap.Config.ARGB_8888, true))
            } else {
                before.recycle()
            }
            _uiState.update { it.copy(isBusy = false) }
        }
    }

    private fun performMagicWand(point: PointF) {
        val state = _uiState.value
        val project = state.project ?: return
        val x = point.x.toInt().coerceIn(0, project.width - 1)
        val y = point.y.toInt().coerceIn(0, project.height - 1)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val refLayer = state.layers.firstOrNull { it.isReference && state.isLayerEffectivelyVisible(it) } ?: state.activeLayer
            val path = withContext(Dispatchers.Default) {
                refLayer?.let {
                    FloodFillEngine.magicWandSelectionPath(it.bitmap, x, y, state.bucketTolerance)
                }
            }
            activeSelectionPoints = path?.let { samplePathToPolygon(it, maxPoints = 600) }
            _uiState.update { it.copy(selectionPath = path, isBusy = false) }
        }
    }

    fun sampleEyedropperAt(point: PointF) {
        val state = _uiState.value
        val project = state.project ?: return
        val x = point.x.toInt().coerceIn(0, project.width - 1)
        val y = point.y.toInt().coerceIn(0, project.height - 1)
        val pixel = ArtworkRepository.sampleCompositePixelAt(
            layers = state.layers,
            width = project.width,
            height = project.height,
            x = x,
            y = y,
            backgroundStyle = state.backgroundStyle,
            folders = state.folders
        )
        _uiState.update {
            it.copy(
                eyedropperColor = Color(pixel),
                eyedropperCanvasPos = PointF(x.toFloat(), y.toFloat())
            )
        }
    }

    fun activateBrushHoldEyedropper(point: PointF) {
        onStrokeCancel()
        sampleEyedropperAt(point)
        _uiState.value.eyedropperColor?.let { selectColor(it) }
    }

    fun updateBrushHoldEyedropper(point: PointF) {
        sampleEyedropperAt(point)
        _uiState.value.eyedropperColor?.let { selectColor(it) }
    }

    fun finishBrushHoldEyedropper() {
        _uiState.update {
            it.copy(
                eyedropperColor = null,
                eyedropperCanvasPos = null
            )
        }
    }

    // --- Transform Tool ---

    fun updateTransform(
        offsetX: Float? = null,
        offsetY: Float? = null,
        scale: Float? = null,
        rotationDeg: Float? = null,
        flipH: Boolean? = null,
        flipV: Boolean? = null,
        opacity: Float? = null
    ) {
        _uiState.update { state ->
            val activeOpacity = state.activeLayer?.opacity ?: 1f
            val w = state.project?.width?.toFloat() ?: 0f
            val h = state.project?.height?.toFloat() ?: 0f
            val t = state.transformState ?: TransformPreviewState(
                opacity = activeOpacity,
                originalLayerOpacity = activeOpacity,
                boxWidth = w,
                boxHeight = h
            )
            state.copy(
                transformState = t.copy(
                    offsetX = offsetX ?: t.offsetX,
                    offsetY = offsetY ?: t.offsetY,
                    scale = (scale ?: t.scale).coerceIn(0.1f, 5f),
                    rotationDeg = rotationDeg ?: t.rotationDeg,
                    flipH = flipH ?: t.flipH,
                    flipV = flipV ?: t.flipV,
                    opacity = (opacity ?: t.opacity).coerceIn(0.05f, 1f)
                )
            )
        }
    }

    fun resetTransform() {
        _uiState.update { state ->
            val t = state.transformState ?: return@update state
            state.copy(
                transformState = t.copy(
                    offsetX = t.initialOffsetX,
                    offsetY = t.initialOffsetY,
                    scale = 1f,
                    rotationDeg = 0f,
                    flipH = false,
                    flipV = false,
                    opacity = when {
                        t.isImportedImage || t.isSelectionTransform -> 1f
                        t.targetFolderId != null -> t.originalFolderOpacity
                        else -> t.originalLayerOpacity
                    }
                )
            )
        }
    }

    fun applyTransform() {
        val state = _uiState.value
        val layer = state.activeLayer ?: return
        val t = state.transformState ?: return
        val drawPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        val w = layer.bitmap.width
        val h = layer.bitmap.height
        val boxW = if (t.boxWidth > 0f) t.boxWidth else w.toFloat()
        val boxH = if (t.boxHeight > 0f) t.boxHeight else h.toFloat()
        val nextOpacity = t.opacity.coerceIn(0.05f, 1f)

        if (t.isImportedImage && t.sourceBitmap != null) {
            val beforeLayers = state.layers.filterNot { it.id == layer.id }
            val beforeSnap = StructureSnapshot(
                layers = snapshotMetas(beforeLayers),
                folders = state.folders,
                activeLayerIndex = t.previousActiveLayerIndex.coerceIn(0, (beforeLayers.size - 1).coerceAtLeast(0)),
                backgroundStyle = state.backgroundStyle
            )
            val src = t.sourceBitmap
            if (!src.isRecycled) {
                layer.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
                BrushEngine.drawTransformedBitmap(
                    canvas = Canvas(layer.bitmap),
                    source = src,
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
                    paint = drawPaint
                )
                src.recycle()
            }
            val updatedLayers = state.layers.map {
                if (it.id == layer.id) it.copy(opacity = nextOpacity) else it
            }
            val nextCount = state.strokeCount + 1
            _uiState.update {
                it.copy(
                    layers = updatedLayers,
                    transformState = null,
                    activeTool = StudioTool.BRUSH,
                    strokeCount = nextCount,
                    canvasTick = it.canvasTick + 1
                )
            }
            if (beforeLayers.isNotEmpty() && !layer.bitmap.isRecycled) {
                recordLayerLifecycle(
                    before = beforeSnap,
                    after = captureStructureSnapshot(),
                    addedBitmaps = mapOf(layer.id to UndoBitmapRef.copyOf(layer.bitmap))
                )
            }
            persistLayerBitmapAndStructure(layer.id, layer.bitmap)
            captureTimelapseSnapshot(nextCount)
            viewModelScope.launch {
                _events.emit(StudioEvent.Toast("Imagen añadida a la capa"))
            }
        } else if (t.targetFolderId == null && t.isSelectionTransform && layer.id in t.vectorSelectionInsideIds) {
            val insideIds = t.vectorSelectionInsideIds[layer.id].orEmpty()
            val relMatrix = buildRelTransformMatrix(w, h, t)
            val beforeBmp = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
            val prevVectors = layer.vectorElements
            val prevBase = layer.vectorBaseBitmap
            val prevBaseRef = prevBase?.takeIf { !it.isRecycled }?.let { UndoBitmapRef.copyOf(it) }
            val nextVectors = prevVectors.map { el ->
                if (el.id in insideIds) {
                    val transformed = transformVectorElements(listOf(el), relMatrix, t.scale, t.rotationDeg, t.flipH, t.flipV).first()
                    applyOpacityToVectorElement(transformed, t.opacity)
                } else el
            }
            val nextBase: Bitmap? = t.vectorSelectionBaseSplits[layer.id]?.let { (patchBmp, outsideBmp) ->
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { out ->
                    val c = Canvas(out)
                    if (!outsideBmp.isRecycled) c.drawBitmap(outsideBmp, 0f, 0f, null)
                    if (!patchBmp.isRecycled) {
                        drawPaint.alpha = (t.opacity.coerceIn(0.05f, 1f) * 255f).toInt().coerceIn(1, 255)
                        BrushEngine.drawTransformedBitmap(
                            canvas = c, source = patchBmp, boxWidth = boxW, boxHeight = boxH,
                            canvasWidth = w, canvasHeight = h, offsetX = t.offsetX, offsetY = t.offsetY,
                            scale = t.scale, rotationDeg = t.rotationDeg, flipH = t.flipH, flipV = t.flipV, paint = drawPaint
                        )
                        drawPaint.alpha = 255
                    }
                }
            } ?: prevBase
            val updatedLayer = layer.copy(vectorElements = nextVectors, vectorBaseBitmap = nextBase, activeFilter = null)
            VectorRenderer.rebuildLayerBitmap(updatedLayer, w, h)
            val afterBmp = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
            val movedSelPath = state.selectionPath?.let { oldPath -> Path(oldPath).apply { transform(relMatrix) } }
            val movedSelPts = t.originalSelectionPoints?.let { origPts ->
                val flat = FloatArray(origPts.size * 2)
                for (i in origPts.indices) {
                    flat[i * 2] = origPts[i].x
                    flat[i * 2 + 1] = origPts[i].y
                }
                relMatrix.mapPoints(flat)
                List(origPts.size) { i -> PointF(flat[i * 2], flat[i * 2 + 1]) }
            }
            recycleTransformBitmaps(t)
            activeSelectionPoints = movedSelPts
            filterBaseBitmaps.remove(layer.id)?.let { if (!it.isRecycled) it.recycle() }
            pushUndoAction(
                UndoAction.SingleLayer(
                    BitmapUndoEntry(
                        layerId = layer.id,
                        before = UndoBitmapRef.from(beforeBmp),
                        after = UndoBitmapRef.copyOf(afterBmp),
                        beforeFilter = layer.activeFilter,
                        afterFilter = null,
                        beforeVectors = prevVectors,
                        afterVectors = nextVectors,
                        beforeVectorBase = prevBaseRef,
                        afterVectorBase = nextBase?.takeIf { !it.isRecycled }?.let { UndoBitmapRef.copyOf(it) }
                    )
                )
            )
            val nextCount = state.strokeCount + 1
            _uiState.update {
                it.copy(
                    layers = it.layers.map { l -> if (l.id == layer.id) updatedLayer else l },
                    transformState = null,
                    selectionPath = movedSelPath,
                    activeTool = StudioTool.BRUSH,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = false,
                    strokeCount = nextCount,
                    canvasTick = it.canvasTick + 1
                )
            }
            scheduleDebouncedLayerBitmapAndStructure(layer.id, afterBmp)
            scheduleDebouncedThumbnailRefresh()
            captureTimelapseSnapshot(nextCount)
        } else if (t.isSelectionTransform && t.sourceBitmap != null && t.baseBitmapOutsideSelection != null) {
            val before = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
            layer.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
            val canvas = Canvas(layer.bitmap)
            if (!t.baseBitmapOutsideSelection.isRecycled) {
                canvas.drawBitmap(t.baseBitmapOutsideSelection, 0f, 0f, null)
            }
            drawPaint.alpha = (t.opacity.coerceIn(0.05f, 1f) * 255f).toInt().coerceIn(1, 255)
            if (!t.sourceBitmap.isRecycled) {
                BrushEngine.drawTransformedBitmap(
                    canvas = canvas,
                    source = t.sourceBitmap,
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
                    paint = drawPaint
                )
            }
            drawPaint.alpha = 255
            val relMatrix = buildRelTransformMatrix(w, h, t)
            val movedSelPath = state.selectionPath?.let { oldPath -> Path(oldPath).apply { transform(relMatrix) } }
            val movedSelPts = t.originalSelectionPoints?.let { origPts ->
                val flat = FloatArray(origPts.size * 2)
                for (i in origPts.indices) {
                    flat[i * 2] = origPts[i].x
                    flat[i * 2 + 1] = origPts[i].y
                }
                relMatrix.mapPoints(flat)
                List(origPts.size) { i -> PointF(flat[i * 2], flat[i * 2 + 1]) }
            }
            recycleTransformBitmaps(t)
            activeSelectionPoints = movedSelPts
            _uiState.update {
                it.copy(
                    transformState = null,
                    selectionPath = movedSelPath,
                    activeTool = StudioTool.BRUSH,
                    canvasTick = it.canvasTick + 1
                )
            }
            commitBitmapChange(layer.id, before, layer.bitmap.copy(Bitmap.Config.ARGB_8888, true), clearVectors = true)
        } else if (t.targetFolderId != null && t.folderLayerIds.isNotEmpty()) {
            val targetFolderId = t.targetFolderId
            val targetLayers = state.layers.filter { it.id in t.folderLayerIds && !it.bitmap.isRecycled }
            if (targetLayers.isEmpty()) {
                recycleTransformBitmaps(t)
                _uiState.update { it.copy(transformState = null, activeTool = StudioTool.BRUSH) }
                return
            }
            val beforeSnap = captureStructureSnapshot(state)
            val modifiedEntries = ArrayList<BitmapUndoEntry>(targetLayers.size)
            val modifiedAfterById = HashMap<String, Bitmap>(targetLayers.size)
            val updatedLayerMap = HashMap<String, CanvasLayer>(targetLayers.size)
            val relMatrix = if (t.isSelectionTransform) buildRelTransformMatrix(w, h, t) else null
            for (fLayer in targetLayers) {
                val fw = fLayer.bitmap.width
                val fh = fLayer.bitmap.height
                val beforeBmp = fLayer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                val prevVectors = fLayer.vectorElements
                val prevBase = fLayer.vectorBaseBitmap
                val prevBaseRef = prevBase?.takeIf { !it.isRecycled }?.let { UndoBitmapRef.copyOf(it) }
                val nextLayer: CanvasLayer = if (t.isSelectionTransform && fLayer.id in t.vectorSelectionInsideIds && relMatrix != null) {
                    val insideIds = t.vectorSelectionInsideIds[fLayer.id].orEmpty()
                    val nextVectors = prevVectors.map { el ->
                        if (el.id in insideIds) {
                            val transformed = transformVectorElements(listOf(el), relMatrix, t.scale, t.rotationDeg, t.flipH, t.flipV).first()
                            applyOpacityToVectorElement(transformed, t.opacity)
                        } else el
                    }
                    val nextBase: Bitmap? = t.vectorSelectionBaseSplits[fLayer.id]?.let { (patchBmp, outsideBmp) ->
                        Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888).also { out ->
                            val c = Canvas(out)
                            if (!outsideBmp.isRecycled) c.drawBitmap(outsideBmp, 0f, 0f, null)
                            if (!patchBmp.isRecycled) {
                                drawPaint.alpha = (t.opacity.coerceIn(0.05f, 1f) * 255f).toInt().coerceIn(1, 255)
                                BrushEngine.drawTransformedBitmap(
                                    canvas = c, source = patchBmp, boxWidth = boxW, boxHeight = boxH,
                                    canvasWidth = fw, canvasHeight = fh, offsetX = t.offsetX, offsetY = t.offsetY,
                                    scale = t.scale, rotationDeg = t.rotationDeg, flipH = t.flipH, flipV = t.flipV, paint = drawPaint
                                )
                                drawPaint.alpha = 255
                            }
                        }
                    } ?: prevBase
                    fLayer.copy(vectorElements = nextVectors, vectorBaseBitmap = nextBase).also {
                        VectorRenderer.rebuildLayerBitmap(it, fw, fh)
                    }
                } else if (t.isSelectionTransform) {
                    fLayer.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
                    val targetCanvas = Canvas(fLayer.bitmap)
                    val pair = t.folderSelectionSnapshots[fLayer.id]
                    if (pair != null) {
                        val (patchBmp, outsideBmp) = pair
                        if (!outsideBmp.isRecycled) targetCanvas.drawBitmap(outsideBmp, 0f, 0f, null)
                        if (!patchBmp.isRecycled) {
                            drawPaint.alpha = (t.opacity.coerceIn(0.05f, 1f) * 255f).toInt().coerceIn(1, 255)
                            BrushEngine.drawTransformedBitmap(
                                canvas = targetCanvas, source = patchBmp, boxWidth = boxW, boxHeight = boxH,
                                canvasWidth = fw, canvasHeight = fh, offsetX = t.offsetX, offsetY = t.offsetY,
                                scale = t.scale, rotationDeg = t.rotationDeg, flipH = t.flipH, flipV = t.flipV, paint = drawPaint
                            )
                            drawPaint.alpha = 255
                        }
                    }
                    fLayer.copy(vectorElements = emptyList(), vectorBaseBitmap = null)
                } else if (prevVectors.isNotEmpty()) {
                    val fullMatrix = BrushEngine.computeTransformMatrix(
                        srcWidth = fw, srcHeight = fh, boxWidth = fw.toFloat(), boxHeight = fh.toFloat(),
                        canvasWidth = fw, canvasHeight = fh, offsetX = t.offsetX, offsetY = t.offsetY,
                        scale = t.scale, rotationDeg = t.rotationDeg, flipH = t.flipH, flipV = t.flipV
                    )
                    val nextVectors = transformVectorElements(prevVectors, fullMatrix, t.scale, t.rotationDeg, t.flipH, t.flipV)
                    drawPaint.alpha = 255
                    val nextBase = prevBase?.takeIf { !it.isRecycled }?.let {
                        transformRasterBitmap(it, fw, fh, t, drawPaint)
                    }
                    fLayer.copy(vectorElements = nextVectors, vectorBaseBitmap = nextBase).also {
                        VectorRenderer.rebuildLayerBitmap(it, fw, fh)
                    }
                } else {
                    fLayer.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
                    drawPaint.alpha = 255
                    BrushEngine.drawTransformedBitmap(
                        canvas = Canvas(fLayer.bitmap), source = beforeBmp,
                        boxWidth = fw.toFloat(), boxHeight = fh.toFloat(), canvasWidth = fw, canvasHeight = fh,
                        offsetX = t.offsetX, offsetY = t.offsetY, scale = t.scale, rotationDeg = t.rotationDeg,
                        flipH = t.flipH, flipV = t.flipV, paint = drawPaint
                    )
                    fLayer.copy(vectorElements = emptyList())
                }
                updatedLayerMap[fLayer.id] = nextLayer
                val afterBmp = fLayer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                modifiedAfterById[fLayer.id] = afterBmp
                modifiedEntries.add(
                    BitmapUndoEntry(
                        layerId = fLayer.id,
                        before = UndoBitmapRef.from(beforeBmp),
                        after = UndoBitmapRef.copyOf(afterBmp),
                        beforeFilter = fLayer.activeFilter,
                        afterFilter = fLayer.activeFilter,
                        beforeVectors = prevVectors,
                        afterVectors = nextLayer.vectorElements,
                        beforeVectorBase = prevBaseRef,
                        afterVectorBase = nextLayer.vectorBaseBitmap?.takeIf { !it.isRecycled }?.let { UndoBitmapRef.copyOf(it) }
                    )
                )
            }
            val movedSelPath = if (t.isSelectionTransform && relMatrix != null) {
                state.selectionPath?.let { oldPath -> Path(oldPath).apply { transform(relMatrix) } }
            } else {
                state.selectionPath
            }
            val movedSelPts = if (t.isSelectionTransform && relMatrix != null) {
                t.originalSelectionPoints?.let { origPts ->
                    val flat = FloatArray(origPts.size * 2)
                    for (i in origPts.indices) {
                        flat[i * 2] = origPts[i].x
                        flat[i * 2 + 1] = origPts[i].y
                    }
                    relMatrix.mapPoints(flat)
                    List(origPts.size) { i -> PointF(flat[i * 2], flat[i * 2 + 1]) }
                }
            } else {
                activeSelectionPoints
            }
            val updatedLayers = state.layers.map { l -> updatedLayerMap[l.id] ?: l }
            val updatedFolders = if (!t.isSelectionTransform && kotlin.math.abs(nextOpacity - t.originalFolderOpacity) > 0.0005f) {
                state.folders.map { f -> if (f.id == targetFolderId) f.copy(opacity = nextOpacity) else f }
            } else {
                state.folders
            }
            recycleTransformBitmaps(t)
            activeSelectionPoints = movedSelPts
            val nextCount = state.strokeCount + 1
            _uiState.update {
                it.copy(
                    layers = updatedLayers,
                    folders = updatedFolders,
                    transformState = null,
                    selectionPath = movedSelPath,
                    activeTool = StudioTool.BRUSH,
                    strokeCount = nextCount,
                    canvasTick = it.canvasTick + 1
                )
            }
            recordLayerLifecycle(
                before = beforeSnap,
                after = captureStructureSnapshot(),
                modifiedBitmaps = modifiedEntries
            )
            modifiedAfterById.forEach { (id, bmp) ->
                scheduleDebouncedLayerBitmapAndStructure(id, bmp)
            }
            scheduleDebouncedThumbnailRefresh()
            captureTimelapseSnapshot(nextCount)
        } else {
            val beforeSnap = captureStructureSnapshot(state)
            val before = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
            val prevVectors = layer.vectorElements
            val prevBase = layer.vectorBaseBitmap
            val prevBaseRef = prevBase?.takeIf { !it.isRecycled }?.let { UndoBitmapRef.copyOf(it) }
            val hasVectors = prevVectors.isNotEmpty()
            val opacityChanged = kotlin.math.abs(nextOpacity - t.originalLayerOpacity) > 0.0005f
            val updatedLayer: CanvasLayer = if (hasVectors) {
                val fullMatrix = BrushEngine.computeTransformMatrix(
                    srcWidth = w, srcHeight = h, boxWidth = w.toFloat(), boxHeight = h.toFloat(),
                    canvasWidth = w, canvasHeight = h, offsetX = t.offsetX, offsetY = t.offsetY,
                    scale = t.scale, rotationDeg = t.rotationDeg, flipH = t.flipH, flipV = t.flipV
                )
                val nextVectors = transformVectorElements(prevVectors, fullMatrix, t.scale, t.rotationDeg, t.flipH, t.flipV)
                drawPaint.alpha = 255
                val nextBase = prevBase?.takeIf { !it.isRecycled }?.let {
                    transformRasterBitmap(it, w, h, t, drawPaint)
                }
                layer.copy(
                    opacity = nextOpacity,
                    activeFilter = if (opacityChanged) null else layer.activeFilter,
                    vectorElements = nextVectors,
                    vectorBaseBitmap = nextBase
                ).also {
                    VectorRenderer.rebuildLayerBitmap(it, w, h)
                }
            } else {
                val copy = layer.bitmap.copy(Bitmap.Config.ARGB_8888, false)
                layer.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
                BrushEngine.drawTransformedBitmap(
                    canvas = Canvas(layer.bitmap),
                    source = copy,
                    boxWidth = w.toFloat(),
                    boxHeight = h.toFloat(),
                    canvasWidth = w,
                    canvasHeight = h,
                    offsetX = t.offsetX,
                    offsetY = t.offsetY,
                    scale = t.scale,
                    rotationDeg = t.rotationDeg,
                    flipH = t.flipH,
                    flipV = t.flipV,
                    paint = drawPaint
                )
                copy.recycle()
                if (opacityChanged) layer.copy(opacity = nextOpacity, activeFilter = null)
                else layer.copy(opacity = nextOpacity)
            }
            val updatedLayers = state.layers.map { if (it.id == layer.id) updatedLayer else it }
            val afterBitmap = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
            val undoEntry = BitmapUndoEntry(
                layerId = layer.id,
                before = UndoBitmapRef.from(before),
                after = UndoBitmapRef.copyOf(afterBitmap),
                beforeFilter = layer.activeFilter,
                afterFilter = if (opacityChanged) null else layer.activeFilter,
                beforeVectors = if (hasVectors) prevVectors else null,
                afterVectors = if (hasVectors) updatedLayer.vectorElements else null,
                beforeVectorBase = if (hasVectors) prevBaseRef else null,
                afterVectorBase = if (hasVectors) updatedLayer.vectorBaseBitmap?.takeIf { !it.isRecycled }?.let { UndoBitmapRef.copyOf(it) } else null
            )
            if (opacityChanged) {
                filterBaseBitmaps.remove(layer.id)?.let { if (!it.isRecycled) it.recycle() }
                val nextCount = state.strokeCount + 1
                _uiState.update {
                    it.copy(
                        layers = updatedLayers,
                        transformState = null,
                        activeTool = StudioTool.BRUSH,
                        strokeCount = nextCount,
                        canvasTick = it.canvasTick + 1
                    )
                }
                recordLayerLifecycle(
                    before = beforeSnap,
                    after = captureStructureSnapshot(),
                    modifiedBitmaps = listOf(undoEntry)
                )
                scheduleDebouncedLayerBitmapAndStructure(layer.id, afterBitmap)
                scheduleDebouncedThumbnailRefresh()
                captureTimelapseSnapshot(nextCount)
            } else {
                val nextCount = state.strokeCount + 1
                pushUndoAction(UndoAction.SingleLayer(undoEntry))
                _uiState.update {
                    it.copy(
                        layers = updatedLayers,
                        transformState = null,
                        activeTool = StudioTool.BRUSH,
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = false,
                        strokeCount = nextCount,
                        canvasTick = it.canvasTick + 1
                    )
                }
                scheduleDebouncedLayerBitmapAndStructure(layer.id, afterBitmap)
                scheduleDebouncedThumbnailRefresh()
                captureTimelapseSnapshot(nextCount)
            }
        }
    }

    fun cancelTransform() {
        val state = _uiState.value
        val t = state.transformState
        if (t?.isImportedImage == true) {
            val tempLayer = state.activeLayer
            recycleTransformBitmaps(t)
            val updated = if (tempLayer != null && state.layers.size > 1) {
                state.layers.filterNot { it.id == tempLayer.id }
            } else {
                state.layers
            }
            if (tempLayer != null && updated.size < state.layers.size) {
                recycleBitmapsAfterTimelapse(listOf(tempLayer.bitmap))
            }
            _uiState.update {
                it.copy(
                    layers = updated,
                    activeLayerIndex = t.previousActiveLayerIndex.coerceIn(0, updated.lastIndex.coerceAtLeast(0)),
                    transformState = null,
                    activeTool = StudioTool.BRUSH,
                    canvasTick = it.canvasTick + 1
                )
            }
        } else {
            recycleTransformBitmaps(t)
            _uiState.update { it.copy(transformState = null, activeTool = StudioTool.BRUSH) }
        }
    }

    // --- Layer Operations ---

    fun selectLayer(index: Int) {
        var selectedLayerId: String? = null
        var projectId: String? = null
        _uiState.update { state ->
            if (index in state.layers.indices) {
                selectedLayerId = state.layers[index].id
                projectId = state.project?.id
                state.copy(activeLayerIndex = index, selectedFolderId = null)
            } else {
                state
            }
        }
        val pid = projectId
        val lid = selectedLayerId
        if (pid != null && lid != null) {
            viewModelScope.launch {
                repository.saveActiveLayerId(pid, lid)
            }
        }
    }

    fun selectFolder(folderId: String?) {
        _uiState.update { state ->
            if (folderId == null || state.folders.any { it.id == folderId }) {
                state.copy(selectedFolderId = folderId)
            } else {
                state
            }
        }
    }

    fun startMoveFolder(folderId: String) {
        val state = _uiState.value
        if (state.folders.none { it.id == folderId }) return
        val hasLayers = state.layers.any { it.folderId == folderId && !it.bitmap.isRecycled }
        if (!hasLayers) {
            viewModelScope.launch {
                _events.emit(StudioEvent.Toast("La carpeta no tiene capas para mover"))
            }
            return
        }
        selectFolder(folderId)
        selectTool(StudioTool.TRANSFORM)
    }

    fun addNewLayer(clippedMask: Boolean = false, folderId: String? = null) {
        val state = _uiState.value
        val project = state.project ?: return
        val beforeSnap = captureStructureSnapshot(state)
        val explicitFolderId = folderId
        val targetFolderId = explicitFolderId ?: state.activeLayer?.folderId
        val insertIndex = if (explicitFolderId != null) {
            val lastInFolder = state.layers.indexOfLast { it.folderId == explicitFolderId }
            if (lastInFolder >= 0) lastInFolder + 1 else state.layers.size
        } else {
            (state.activeLayerIndex + 1).coerceAtMost(state.layers.size)
        }
        val canClip = clippedMask && insertIndex > 0
        val newLayer = CanvasLayer(
            id = UUID.randomUUID().toString(),
            name = if (canClip) "Máscara ${state.layers.size + 1}" else "Capa ${state.layers.size + 1}",
            bitmap = Bitmap.createBitmap(project.width, project.height, Bitmap.Config.ARGB_8888),
            clippedToBelow = canClip,
            folderId = targetFolderId
        )
        val updated = state.layers.toMutableList().apply { add(insertIndex, newLayer) }
        val updatedFolders = if (targetFolderId != null) {
            state.folders.map { if (it.id == targetFolderId) it.copy(isExpanded = true) else it }
        } else state.folders

        _uiState.update {
            it.copy(
                layers = updated,
                folders = updatedFolders,
                activeLayerIndex = insertIndex,
                canvasTick = it.canvasTick + 1
            )
        }
        recordLayerLifecycle(
            before = beforeSnap,
            after = captureStructureSnapshot(),
            addedBitmaps = mapOf(newLayer.id to UndoBitmapRef.copyOf(newLayer.bitmap))
        )
        persistLayerBitmapAndStructure(newLayer.id, newLayer.bitmap)
    }

    // --- Layer Folder Operations ---

    fun createFolder(name: String? = null, layerIdsToGroup: Set<String> = emptySet()) {
        val state = _uiState.value
        val beforeSnap = captureStructureSnapshot(state)
        val cleanName = name?.trim()?.takeIf { it.isNotEmpty() } ?: "Carpeta ${state.folders.size + 1}"
        val folder = LayerFolder(id = UUID.randomUUID().toString(), name = cleanName, isExpanded = true)
        val activeId = state.activeLayer?.id

        val updatedLayers = if (layerIdsToGroup.isEmpty()) {
            state.layers
        } else {
            val selected = state.layers
                .filter { it.id in layerIdsToGroup }
                .map { it.copy(folderId = folder.id) }
            val topSelectedIdx = state.layers.indexOfLast { it.id in layerIdsToGroup }
            val beforeUnselected = state.layers.subList(0, topSelectedIdx + 1).filter { it.id !in layerIdsToGroup }
            val afterUnselected = if (topSelectedIdx + 1 < state.layers.size) {
                state.layers.subList(topSelectedIdx + 1, state.layers.size).filter { it.id !in layerIdsToGroup }
            } else emptyList()
            beforeUnselected + selected + afterUnselected
        }

        val nextActiveIndex = activeId?.let { id -> updatedLayers.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 } ?: state.activeLayerIndex.coerceIn(0, (updatedLayers.size - 1).coerceAtLeast(0))

        _uiState.update {
            it.copy(
                folders = it.folders + folder,
                layers = updatedLayers,
                activeLayerIndex = nextActiveIndex,
                canvasTick = it.canvasTick + 1
            )
        }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
        viewModelScope.launch {
            val msg = if (layerIdsToGroup.isEmpty()) "Carpeta '$cleanName' creada" else "${layerIdsToGroup.size} capas guardadas en '$cleanName'"
            _events.emit(StudioEvent.Toast(msg))
        }
    }

    fun toggleFolderExpanded(folderId: String) {
        val beforeSnap = captureStructureSnapshot()
        updateFolderById(folderId) { it.copy(isExpanded = !it.isExpanded) }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
    }

    fun toggleFolderVisibility(folderId: String) {
        val beforeSnap = captureStructureSnapshot()
        updateFolderById(folderId) { it.copy(isVisible = !it.isVisible) }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
    }

    fun renameFolder(folderId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val beforeSnap = captureStructureSnapshot()
        updateFolderById(folderId) { it.copy(name = clean) }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
    }

    fun setFolderOpacity(folderId: String, opacity: Float) {
        val beforeSnap = captureStructureSnapshot()
        updateFolderById(folderId) { it.copy(opacity = opacity.coerceIn(0f, 1f)) }
        recordStructureChange(beforeSnap, captureStructureSnapshot(), coalesceKey = "folder_opacity:$folderId")
        scheduleDebouncedStructurePersist()
    }

    fun deleteFolder(folderId: String) {
        val beforeSnap = captureStructureSnapshot()
        _uiState.update { state ->
            val updatedLayers = state.layers.map { if (it.folderId == folderId) it.copy(folderId = null) else it }
            val updatedFolders = state.folders.filterNot { it.id == folderId }
            state.copy(
                folders = updatedFolders,
                layers = updatedLayers,
                selectedFolderId = if (state.selectedFolderId == folderId) null else state.selectedFolderId,
                canvasTick = state.canvasTick + 1
            )
        }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
    }

    fun assignLayerToFolder(layerIndex: Int, folderId: String?) {
        val state = _uiState.value
        if (layerIndex !in state.layers.indices) return
        val beforeSnap = captureStructureSnapshot(state)
        val existingLayer = state.layers[layerIndex]
        val oldFolderId = existingLayer.folderId
        val targetLayer = existingLayer.copy(folderId = folderId)
        val remaining = state.layers.toMutableList().apply { removeAt(layerIndex) }

        val insertAt = if (folderId != null) {
            val lastSiblingIdx = remaining.indexOfLast { it.folderId == folderId }
            if (lastSiblingIdx >= 0) lastSiblingIdx + 1 else remaining.size
        } else {
            val lastOldSiblingIdx = if (oldFolderId != null) {
                remaining.indexOfLast { it.folderId == oldFolderId }
            } else -1
            if (lastOldSiblingIdx >= 0) lastOldSiblingIdx + 1 else layerIndex.coerceAtMost(remaining.size)
        }
        remaining.add(insertAt, targetLayer)

        val updatedFolders = if (folderId != null) {
            state.folders.map { if (it.id == folderId) it.copy(isExpanded = true) else it }
        } else state.folders

        _uiState.update {
            it.copy(
                folders = updatedFolders,
                layers = remaining,
                activeLayerIndex = insertAt,
                canvasTick = it.canvasTick + 1
            )
        }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
        viewModelScope.launch {
            val msg = if (folderId != null) {
                val fName = updatedFolders.firstOrNull { it.id == folderId }?.name ?: "carpeta"
                "'${targetLayer.name}' movida a '$fName'"
            } else {
                "'${targetLayer.name}' fuera de la carpeta"
            }
            _events.emit(StudioEvent.Toast(msg))
        }
    }

    fun assignSelectedLayersToFolder(layerIds: Set<String>, folderId: String) {
        if (layerIds.isEmpty()) return
        val state = _uiState.value
        val beforeSnap = captureStructureSnapshot(state)
        val activeId = state.activeLayer?.id
        val moved = state.layers
            .filter { it.id in layerIds }
            .map { it.copy(folderId = folderId) }
        val remaining = state.layers.filter { it.id !in layerIds }
        val lastSiblingIdx = remaining.indexOfLast { it.folderId == folderId }
        val updated = if (lastSiblingIdx >= 0) {
            remaining.subList(0, lastSiblingIdx + 1) + moved + remaining.subList(lastSiblingIdx + 1, remaining.size)
        } else {
            remaining + moved
        }
        val updatedFolders = state.folders.map { if (it.id == folderId) it.copy(isExpanded = true) else it }
        val nextActive = activeId?.let { id -> updated.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 } ?: 0
        _uiState.update {
            it.copy(
                folders = updatedFolders,
                layers = updated,
                activeLayerIndex = nextActive,
                canvasTick = it.canvasTick + 1
            )
        }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
        viewModelScope.launch {
            val fName = updatedFolders.firstOrNull { it.id == folderId }?.name ?: "carpeta"
            _events.emit(StudioEvent.Toast("${moved.size} capas movidas a '$fName'"))
        }
    }

    fun ungroupSelectedLayers(layerIds: Set<String>) {
        if (layerIds.isEmpty()) return
        val state = _uiState.value
        val activeId = state.activeLayer?.id
        val groupedTargetIds = state.layers
            .filter { it.id in layerIds && it.folderId != null }
            .map { it.id }
            .toSet()
        if (groupedTargetIds.isEmpty()) return
        val beforeSnap = captureStructureSnapshot(state)

        val extracted = state.layers
            .filter { it.id in groupedTargetIds }
            .map { it.copy(folderId = null) }
        val remaining = state.layers.filter { it.id !in groupedTargetIds }
        val updated = remaining + extracted
        val nextActive = activeId?.let { id -> updated.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 } ?: 0

        _uiState.update {
            it.copy(layers = updated, activeLayerIndex = nextActive, canvasTick = it.canvasTick + 1)
        }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
        viewModelScope.launch {
            _events.emit(StudioEvent.Toast("${extracted.size} capas fuera de carpeta"))
        }
    }

    private fun updateFolderById(folderId: String, transform: (LayerFolder) -> LayerFolder) {
        _uiState.update { state ->
            val updated = state.folders.map { if (it.id == folderId) transform(it) else it }
            state.copy(folders = updated, canvasTick = state.canvasTick + 1)
        }
    }

    // --- Flip & Rotate Image in All Directions ---

    fun flipOrRotateImage(direction: FlipDirection, wholeImage: Boolean) {
        val state = _uiState.value
        val project = state.project ?: return

        if (!wholeImage) {
            val layer = state.activeLayer ?: return
            viewModelScope.launch {
                _uiState.update { it.copy(isBusy = true) }
                val (before, after) = withContext(Dispatchers.Default) {
                    val beforeCopy = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                    val transformed = BrushEngine.transformBitmap(layer.bitmap, direction, keepOriginalSize = true)
                    beforeCopy to transformed
                }
                layer.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
                Canvas(layer.bitmap).drawBitmap(after, 0f, 0f, null)
                after.recycle()
                commitBitmapChange(layer.id, before, layer.bitmap.copy(Bitmap.Config.ARGB_8888, true))
                _uiState.update { it.copy(isBusy = false) }
                _events.emit(StudioEvent.Toast("${direction.label} en '${layer.name}'"))
            }
            return
        }

        val oldW = project.width
        val oldH = project.height
        val sourceLayers = state.layers
        val currentRulers = state.rulers
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val (undoEntries, newLayers, oldBitmaps) = withContext(Dispatchers.Default) {
                val entries = mutableListOf<BitmapUndoEntry>()
                val oldList = mutableListOf<Bitmap>()
                val updatedList = sourceLayers.map { layer ->
                    val before = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                    val transformed = BrushEngine.transformBitmap(layer.bitmap, direction, keepOriginalSize = false)
                    val after = transformed.copy(Bitmap.Config.ARGB_8888, true)
                    entries.add(
                        BitmapUndoEntry(
                            layerId = layer.id,
                            before = UndoBitmapRef.from(before),
                            after = UndoBitmapRef.from(after),
                            beforeFilter = layer.activeFilter,
                            afterFilter = null
                        )
                    )
                    oldList.add(layer.bitmap)
                    layer.copy(bitmap = transformed, activeFilter = null)
                }
                Triple(entries, updatedList, oldList)
            }
            filterBaseBitmaps.values.forEach { if (!it.isRecycled) it.recycle() }
            filterBaseBitmaps.clear()
            val newW = newLayers.firstOrNull()?.bitmap?.width ?: oldW
            val newH = newLayers.firstOrNull()?.bitmap?.height ?: oldH

            val transformedRulers = currentRulers.map { r ->
                transformRulerForFlip(r, direction, oldW.toFloat(), oldH.toFloat())
            }

            val action = UndoAction.BatchLayers(
                entries = undoEntries,
                beforeWidth = oldW,
                beforeHeight = oldH,
                afterWidth = newW,
                afterHeight = newH
            )
            pushUndoAction(action)
            val nextCount = _uiState.value.strokeCount + 1
            val updatedProject = project.copy(width = newW, height = newH)
            _uiState.update {
                it.copy(
                    project = updatedProject,
                    layers = newLayers,
                    rulers = transformedRulers,
                    selectionPath = null,
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = false,
                    strokeCount = nextCount,
                    isBusy = false,
                    canvasTick = it.canvasTick + 1
                )
            }
            val revs = newLayers.associate { layer ->
                markLayerDirty(layer.id)
                layer.id to (layerRevisions[layer.id] ?: 1L)
            }
            recycleBitmapsAfterTimelapse(oldBitmaps)
            captureTimelapseSnapshot(nextCount)
            repository.saveProjectState(
                updatedProject,
                _uiState.value.backgroundStyle,
                newLayers,
                nextCount,
                _uiState.value.drawingDurationMs,
                _uiState.value.folders
            )
            revs.forEach { (id, rev) ->
                if (layerRevisions[id] == rev) dirtyLayerIds.remove(id)
            }
            _events.emit(StudioEvent.Toast("${direction.label} aplicado a toda la imagen"))
        }
    }

    private fun transformRulerForFlip(
        r: RulerState,
        dir: FlipDirection,
        w: Float,
        h: Float
    ): RulerState = when (dir) {
        FlipDirection.HORIZONTAL -> r.copy(
            centerX = w - r.centerX,
            angleDegrees = if (r.mode == RulerMode.STRAIGHT) -r.angleDegrees else r.angleDegrees
        )
        FlipDirection.VERTICAL -> r.copy(
            centerY = h - r.centerY,
            angleDegrees = if (r.mode == RulerMode.STRAIGHT) -r.angleDegrees else r.angleDegrees
        )
        FlipDirection.BOTH_180 -> r.copy(centerX = w - r.centerX, centerY = h - r.centerY)
        FlipDirection.ROTATE_90_CW -> r.copy(
            centerX = h - r.centerY,
            centerY = r.centerX,
            angleDegrees = r.angleDegrees + 90f
        )
        FlipDirection.ROTATE_90_CCW -> r.copy(
            centerX = r.centerY,
            centerY = w - r.centerX,
            angleDegrees = r.angleDegrees - 90f
        )
        FlipDirection.DIAGONAL_MAIN -> r.copy(
            centerX = r.centerY,
            centerY = r.centerX,
            angleDegrees = 90f - r.angleDegrees
        )
        FlipDirection.DIAGONAL_ANTI -> r.copy(
            centerX = h - r.centerY,
            centerY = w - r.centerX,
            angleDegrees = -90f - r.angleDegrees
        )
    }

    fun renameLayer(index: Int, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val beforeSnap = captureStructureSnapshot()
        updateLayerAt(index) { it.copy(name = clean) }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
    }

    fun importImageAsLayer(uri: Uri) {
        val state = _uiState.value
        val project = state.project ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val imported = repository.decodeUriBitmap(uri, maxOf(project.width, project.height))
            if (imported != null) {
                // Clean up any previous pending imported image bitmap if replaced
                _uiState.value.transformState?.sourceBitmap?.let { prev ->
                    if (!prev.isRecycled && prev != imported) prev.recycle()
                }
                val latestState = _uiState.value
                val baseFitScale = minOf(
                    (project.width * 0.86f) / imported.width.coerceAtLeast(1),
                    (project.height * 0.86f) / imported.height.coerceAtLeast(1)
                )
                val boxW = (imported.width * baseFitScale).coerceAtLeast(24f)
                val boxH = (imported.height * baseFitScale).coerceAtLeast(24f)

                val layerBitmap = Bitmap.createBitmap(project.width, project.height, Bitmap.Config.ARGB_8888)
                val targetFolderId = latestState.activeLayer?.folderId
                val newLayer = CanvasLayer(
                    id = UUID.randomUUID().toString(),
                    name = "Imagen ${latestState.layers.size + 1}",
                    bitmap = layerBitmap,
                    folderId = targetFolderId,
                    opacity = 1f
                )
                val prevIndex = latestState.activeLayerIndex
                val insertIndex = (prevIndex + 1).coerceAtMost(latestState.layers.size)
                val updated = latestState.layers.toMutableList().apply { add(insertIndex, newLayer) }
                val placementTransform = TransformPreviewState(
                    offsetX = 0f,
                    offsetY = 0f,
                    scale = 1f,
                    rotationDeg = 0f,
                    flipH = false,
                    flipV = false,
                    opacity = 1f,
                    originalLayerOpacity = 1f,
                    isImportedImage = true,
                    previousActiveLayerIndex = prevIndex,
                    sourceBitmap = imported,
                    boxWidth = boxW,
                    boxHeight = boxH
                )
                _uiState.update {
                    it.copy(
                        layers = updated,
                        activeLayerIndex = insertIndex,
                        activeTool = StudioTool.TRANSFORM,
                        transformState = placementTransform,
                        isBusy = false,
                        canvasTick = it.canvasTick + 1
                    )
                }
            } else {
                _uiState.update { it.copy(isBusy = false) }
                _events.emit(StudioEvent.Toast("No se pudo importar la imagen"))
            }
        }
    }

    fun duplicateLayer(index: Int) {
        val state = _uiState.value
        val src = state.layers.getOrNull(index) ?: return
        val beforeSnap = captureStructureSnapshot(state)
        val copy = src.copy(
            id = UUID.randomUUID().toString(),
            name = "${src.name} copia",
            bitmap = src.bitmap.copy(Bitmap.Config.ARGB_8888, true),
            activeFilter = null,
            vectorBaseBitmap = src.vectorBaseBitmap?.takeIf { !it.isRecycled }?.copy(Bitmap.Config.ARGB_8888, true)
        )
        val updated = state.layers.toMutableList().apply { add(index + 1, copy) }
        _uiState.update {
            it.copy(layers = updated, activeLayerIndex = index + 1, canvasTick = it.canvasTick + 1)
        }
        recordLayerLifecycle(
            before = beforeSnap,
            after = captureStructureSnapshot(),
            addedBitmaps = mapOf(copy.id to UndoBitmapRef.copyOf(copy.bitmap))
        )
        persistLayerBitmapAndStructure(copy.id, copy.bitmap)
    }

    fun deleteLayer(index: Int) {
        val state = _uiState.value
        if (state.layers.size <= 1 || index !in state.layers.indices) return
        val beforeSnap = captureStructureSnapshot(state)
        val removed = state.layers[index]
        val removedCopy = if (!removed.bitmap.isRecycled) {
            mapOf(removed.id to UndoBitmapRef.copyOf(removed.bitmap))
        } else {
            emptyMap()
        }
        layerSaveJobs.remove(removed.id)?.cancel()
        filterBaseBitmaps.remove(removed.id)?.let { if (!it.isRecycled) it.recycle() }
        val updated = state.layers.toMutableList().apply { removeAt(index) }
        _uiState.update {
            it.copy(
                layers = updated,
                activeLayerIndex = index.coerceAtMost(updated.lastIndex),
                canvasTick = it.canvasTick + 1
            )
        }
        recordLayerLifecycle(
            before = beforeSnap,
            after = captureStructureSnapshot(),
            removedBitmaps = removedCopy
        )
        recycleBitmapsAfterTimelapse(listOf(removed.bitmap))
        persistStructureNow()
    }

    fun moveLayer(index: Int, delta: Int) {
        val state = _uiState.value
        if (index !in state.layers.indices || delta == 0) return
        val step = if (delta > 0) 1 else -1
        val neighborIdx = index + step
        if (neighborIdx !in state.layers.indices) return
        val beforeSnap = captureStructureSnapshot(state)

        val folderMap = state.folders.associateBy { it.id }
        val mutable = state.layers.toMutableList()
        val item = mutable[index]
        val neighbor = mutable[neighborIdx]
        val neighborFolder = neighbor.folderId?.let { folderMap[it] }

        if (item.folderId == neighbor.folderId) {
            mutable[index] = neighbor
            mutable[neighborIdx] = item
            _uiState.update {
                it.copy(layers = mutable, activeLayerIndex = neighborIdx, canvasTick = it.canvasTick + 1)
            }
            recordStructureChange(beforeSnap, captureStructureSnapshot())
            scheduleDebouncedStructurePersist()
            return
        }

        if (neighborFolder != null && !neighborFolder.isExpanded) {
            // Jump over the entire collapsed folder without entering it
            var jumpTarget = neighborIdx
            while (jumpTarget + step in mutable.indices && mutable[jumpTarget + step].folderId == neighborFolder.id) {
                jumpTarget += step
            }
            val removed = mutable.removeAt(index)
            val insertIdx = jumpTarget
            mutable.add(insertIdx, removed)
            _uiState.update {
                it.copy(layers = mutable, activeLayerIndex = insertIdx, canvasTick = it.canvasTick + 1)
            }
            recordStructureChange(beforeSnap, captureStructureSnapshot())
            scheduleDebouncedStructurePersist()
            return
        }

        // Cross an open folder boundary cleanly while preserving every layer setting
        val movedItem = item.copy(folderId = neighbor.folderId)
        mutable[index] = neighbor
        mutable[neighborIdx] = movedItem
        _uiState.update {
            it.copy(layers = mutable, activeLayerIndex = neighborIdx, canvasTick = it.canvasTick + 1)
        }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        scheduleDebouncedStructurePersist()
    }

    fun moveLayerToFront(index: Int) {
        val state = _uiState.value
        if (index !in state.layers.indices || index == state.layers.lastIndex) return
        val beforeSnap = captureStructureSnapshot(state)
        val mutable = state.layers.toMutableList()
        val moved = mutable.removeAt(index).copy(folderId = null)
        mutable.add(moved)
        if (mutable.isNotEmpty() && mutable[0].clippedToBelow) {
            mutable[0] = mutable[0].copy(clippedToBelow = false)
        }
        _uiState.update {
            it.copy(
                layers = mutable,
                activeLayerIndex = mutable.lastIndex,
                canvasTick = it.canvasTick + 1
            )
        }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        scheduleDebouncedStructurePersist()
    }

    fun moveLayerToBack(index: Int) {
        val state = _uiState.value
        if (index !in state.layers.indices || index == 0) return
        val beforeSnap = captureStructureSnapshot(state)
        val mutable = state.layers.toMutableList()
        val moved = mutable.removeAt(index).copy(folderId = null, clippedToBelow = false)
        mutable.add(0, moved)
        _uiState.update {
            it.copy(
                layers = mutable,
                activeLayerIndex = 0,
                canvasTick = it.canvasTick + 1
            )
        }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        scheduleDebouncedStructurePersist()
    }

    fun mergeLayerDown(index: Int) {
        val state = _uiState.value
        if (index <= 0 || index !in state.layers.indices) return
        val beforeSnap = captureStructureSnapshot(state)
        val top = state.layers[index]
        val bottom = state.layers[index - 1]
        val before = bottom.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val removedCopies = if (!top.bitmap.isRecycled) {
            mapOf(top.id to UndoBitmapRef.copyOf(top.bitmap))
        } else {
            emptyMap()
        }

        val mergedBitmap = Bitmap.createBitmap(
            bottom.bitmap.width,
            bottom.bitmap.height,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(mergedBitmap)
        val workPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        com.example.engine.LayerBlendCompositor.drawLayerStack(
            canvas = canvas,
            layers = listOf(bottom, top),
            width = bottom.bitmap.width,
            height = bottom.bitmap.height,
            isVisible = { !it.bitmap.isRecycled },
            effectiveAlpha = { (it.opacity * 255f).toInt().coerceIn(0, 255) },
            layerPaint = workPaint,
            drawLayerBitmap = { targetCanvas, layer, _, p ->
                targetCanvas.drawBitmap(layer.bitmap, 0f, 0f, p)
            }
        )
        bottom.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
        Canvas(bottom.bitmap).drawBitmap(mergedBitmap, 0f, 0f, null)
        mergedBitmap.recycle()

        val after = bottom.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        layerSaveJobs.remove(top.id)?.cancel()
        filterBaseBitmaps.remove(top.id)?.let { if (!it.isRecycled) it.recycle() }
        filterBaseBitmaps.remove(bottom.id)?.let { if (!it.isRecycled) it.recycle() }

        val updated = state.layers.toMutableList().apply {
            this[index - 1] = this[index - 1].copy(
                opacity = 1f,
                blendMode = LayerBlendMode.NORMAL,
                activeFilter = null
            )
            removeAt(index)
        }
        val newCount = state.strokeCount + 1
        _uiState.update {
            it.copy(
                layers = updated,
                activeLayerIndex = index - 1,
                strokeCount = newCount,
                canvasTick = it.canvasTick + 1
            )
        }
        recordLayerLifecycle(
            before = beforeSnap,
            after = captureStructureSnapshot(),
            removedBitmaps = removedCopies,
            modifiedBitmaps = listOf(
                BitmapUndoEntry(
                    layerId = bottom.id,
                    before = UndoBitmapRef.from(before),
                    after = UndoBitmapRef.copyOf(after),
                    beforeFilter = bottom.activeFilter,
                    afterFilter = null
                )
            )
        )
        recycleBitmapsAfterTimelapse(listOf(top.bitmap))
        scheduleDebouncedLayerBitmapAndStructure(bottom.id, after)
        scheduleDebouncedThumbnailRefresh()
        captureTimelapseSnapshot(newCount)
    }

    fun mergeSelectedLayers(layerIds: Set<String>) {
        val state = _uiState.value
        val selectedIndices = state.layers.indices.filter { state.layers[it].id in layerIds }
        if (selectedIndices.size < 2) return
        val beforeSnap = captureStructureSnapshot(state)

        val firstIdx = selectedIndices.first()
        val bottom = state.layers[firstIdx]
        val before = bottom.bitmap.copy(Bitmap.Config.ARGB_8888, true)

        val mergedBitmap = Bitmap.createBitmap(
            bottom.bitmap.width,
            bottom.bitmap.height,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(mergedBitmap)
        val workPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        val selectedLayers = selectedIndices.map { state.layers[it] }
        com.example.engine.LayerBlendCompositor.drawLayerStack(
            canvas = canvas,
            layers = selectedLayers,
            width = bottom.bitmap.width,
            height = bottom.bitmap.height,
            isVisible = { !it.bitmap.isRecycled },
            effectiveAlpha = { (it.opacity * 255f).toInt().coerceIn(0, 255) },
            layerPaint = workPaint,
            drawLayerBitmap = { targetCanvas, layer, _, p ->
                targetCanvas.drawBitmap(layer.bitmap, 0f, 0f, p)
            }
        )

        bottom.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
        Canvas(bottom.bitmap).drawBitmap(mergedBitmap, 0f, 0f, null)
        mergedBitmap.recycle()

        val after = bottom.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val removedBitmaps = mutableListOf<Bitmap>()
        val removedCopies = mutableMapOf<String, UndoBitmapRef>()
        val updated = state.layers.toMutableList()
        for (i in selectedIndices.size - 1 downTo 1) {
            val removeIdx = selectedIndices[i]
            val removed = updated[removeIdx]
            if (!removed.bitmap.isRecycled) {
                removedCopies[removed.id] = UndoBitmapRef.copyOf(removed.bitmap)
            }
            layerSaveJobs.remove(removed.id)?.cancel()
            filterBaseBitmaps.remove(removed.id)?.let { if (!it.isRecycled) it.recycle() }
            removedBitmaps.add(removed.bitmap)
            updated.removeAt(removeIdx)
        }
        filterBaseBitmaps.remove(bottom.id)?.let { if (!it.isRecycled) it.recycle() }
        updated[firstIdx] = updated[firstIdx].copy(
            opacity = 1f,
            blendMode = LayerBlendMode.NORMAL,
            clippedToBelow = false,
            activeFilter = null
        )

        val newCount = state.strokeCount + 1
        _uiState.update {
            it.copy(
                layers = updated,
                activeLayerIndex = firstIdx,
                strokeCount = newCount,
                canvasTick = it.canvasTick + 1
            )
        }
        recordLayerLifecycle(
            before = beforeSnap,
            after = captureStructureSnapshot(),
            removedBitmaps = removedCopies,
            modifiedBitmaps = listOf(
                BitmapUndoEntry(
                    layerId = bottom.id,
                    before = UndoBitmapRef.from(before),
                    after = UndoBitmapRef.copyOf(after),
                    beforeFilter = bottom.activeFilter,
                    afterFilter = null
                )
            )
        )
        recycleBitmapsAfterTimelapse(removedBitmaps)
        scheduleDebouncedLayerBitmapAndStructure(bottom.id, after)
        scheduleDebouncedThumbnailRefresh()
        captureTimelapseSnapshot(newCount)
        viewModelScope.launch {
            _events.emit(StudioEvent.Toast("${selectedIndices.size} capas unidas"))
        }
    }

    fun clearActiveLayer() {
        val layer = _uiState.value.activeLayer ?: return
        val before = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        layer.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
        commitBitmapChange(layer.id, before, layer.bitmap.copy(Bitmap.Config.ARGB_8888, true))
    }

    fun toggleLayerVisibility(index: Int) {
        val beforeSnap = captureStructureSnapshot()
        updateLayerAt(index) { it.copy(isVisible = !it.isVisible) }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
    }

    fun setLayerOpacity(index: Int, opacity: Float) {
        val state = _uiState.value
        val layerId = state.layers.getOrNull(index)?.id ?: return
        val beforeSnap = captureStructureSnapshot(state)
        updateLayerAt(index) { it.copy(opacity = opacity.coerceIn(0f, 1f)) }
        recordStructureChange(beforeSnap, captureStructureSnapshot(), coalesceKey = "layer_opacity:$layerId")
        scheduleDebouncedStructurePersist()
    }

    fun setLayerBlendMode(index: Int, mode: LayerBlendMode) {
        val beforeSnap = captureStructureSnapshot()
        updateLayerAt(index) { it.copy(blendMode = mode) }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
    }

    fun toggleLayerAlphaLock(index: Int) {
        val beforeSnap = captureStructureSnapshot()
        updateLayerAt(index) { it.copy(alphaLock = !it.alphaLock) }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
    }

    fun toggleLayerClipping(index: Int) {
        if (index <= 0) return
        val beforeSnap = captureStructureSnapshot()
        updateLayerAt(index) { it.copy(clippedToBelow = !it.clippedToBelow) }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
    }

    fun toggleLayerReference(index: Int) {
        val beforeSnap = captureStructureSnapshot()
        _uiState.update { state ->
            val updated = state.layers.mapIndexed { i, layer ->
                if (i == index) layer.copy(isReference = !layer.isReference)
                else layer.copy(isReference = false)
            }
            state.copy(layers = updated, canvasTick = state.canvasTick + 1)
        }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
    }

    fun setCanvasBackground(style: CanvasBackgroundStyle) {
        val beforeSnap = captureStructureSnapshot()
        _uiState.update { it.copy(backgroundStyle = style, canvasTick = it.canvasTick + 1) }
        recordStructureChange(beforeSnap, captureStructureSnapshot())
        persistStructureNow()
    }

    private fun updateLayerAt(index: Int, transform: (CanvasLayer) -> CanvasLayer) {
        _uiState.update { state ->
            if (index !in state.layers.indices) return@update state
            val updated = state.layers.toMutableList().apply {
                this[index] = transform(this[index])
            }
            state.copy(layers = updated, canvasTick = state.canvasTick + 1)
        }
    }

    private fun snapshotMetas(layers: List<CanvasLayer>): List<LayerMetadataSnapshot> {
        return layers.map {
            LayerMetadataSnapshot(
                id = it.id,
                name = it.name,
                isVisible = it.isVisible,
                opacity = it.opacity,
                blendMode = it.blendMode,
                alphaLock = it.alphaLock,
                clippedToBelow = it.clippedToBelow,
                isReference = it.isReference,
                folderId = it.folderId,
                activeFilter = it.activeFilter
            )
        }
    }

    private fun persistStructureNow() {
        val state = _uiState.value
        val projectId = state.project?.id ?: return
        val metas = snapshotMetas(state.layers)
        val folders = state.folders
        val bg = state.backgroundStyle
        val strokes = state.strokeCount
        val duration = state.drawingDurationMs
        val activeLayerId = state.activeLayer?.id
        structureSaveJob?.cancel()
        viewModelScope.launch {
            repository.persistStructureSnapshot(projectId, bg, metas, folders, strokes, duration, activeLayerId)
        }
        scheduleDebouncedThumbnailRefresh()
    }

    private fun scheduleDebouncedStructurePersist() {
        structureSaveJob?.cancel()
        structureSaveJob = viewModelScope.launch {
            delay(250L)
            val state = _uiState.value
            val projectId = state.project?.id ?: return@launch
            repository.persistStructureSnapshot(
                projectId,
                state.backgroundStyle,
                snapshotMetas(state.layers),
                state.folders,
                state.strokeCount,
                state.drawingDurationMs,
                state.activeLayer?.id
            )
            scheduleDebouncedThumbnailRefresh()
        }
    }

    private fun persistLayerBitmapAndStructure(layerId: String, sourceBitmap: Bitmap) {
        layerSaveJobs.remove(layerId)?.cancel()
        val state = _uiState.value
        val projectId = state.project?.id ?: return
        if (sourceBitmap.isRecycled) return
        markLayerDirty(layerId)
        val rev = layerRevisions[layerId] ?: 1L
        val copy = sourceBitmap.copy(Bitmap.Config.ARGB_8888, false)
        val metas = snapshotMetas(state.layers)
        val folders = state.folders
        val bg = state.backgroundStyle
        val strokes = state.strokeCount
        val duration = state.drawingDurationMs
        val activeLayerId = state.activeLayer?.id
        val targetLayer = state.layers.firstOrNull { it.id == layerId }
        val vecList = targetLayer?.vectorElements
        val vecBaseCopy = targetLayer?.vectorBaseBitmap?.takeIf { !it.isRecycled }?.copy(Bitmap.Config.ARGB_8888, false)
        layerSaveJobs[layerId] = viewModelScope.launch {
            repository.persistLayerPngAndStructure(
                projectId,
                layerId,
                copy,
                bg,
                metas,
                folders,
                strokes,
                duration,
                activeLayerId,
                vecList,
                vecBaseCopy
            )
            if (layerRevisions[layerId] == rev) {
                dirtyLayerIds.remove(layerId)
            }
        }
        scheduleDebouncedThumbnailRefresh()
    }

    private fun scheduleDebouncedLayerBitmapAndStructure(layerId: String, snapshotBitmap: Bitmap) {
        markLayerDirty(layerId)
        val rev = layerRevisions[layerId] ?: 1L
        layerSaveJobs[layerId]?.cancel()
        layerSaveJobs[layerId] = viewModelScope.launch {
            delay(280L)
            val state = _uiState.value
            val projectId = state.project?.id ?: return@launch
            if (snapshotBitmap.isRecycled) return@launch
            val copy = snapshotBitmap.copy(Bitmap.Config.ARGB_8888, false)
            val targetLayer = state.layers.firstOrNull { it.id == layerId }
            val vecList = targetLayer?.vectorElements
            val vecBaseCopy = targetLayer?.vectorBaseBitmap?.takeIf { !it.isRecycled }?.copy(Bitmap.Config.ARGB_8888, false)
            repository.persistLayerPngAndStructure(
                projectId,
                layerId,
                copy,
                state.backgroundStyle,
                snapshotMetas(state.layers),
                state.folders,
                state.strokeCount,
                state.drawingDurationMs,
                state.activeLayer?.id,
                vecList,
                vecBaseCopy
            )
            if (layerRevisions[layerId] == rev) {
                dirtyLayerIds.remove(layerId)
            }
        }
    }

    private fun scheduleDebouncedThumbnailRefresh() {
        thumbnailSaveJob?.cancel()
        thumbnailSaveJob = viewModelScope.launch {
            delay(650L)
            val state = _uiState.value
            val project = state.project ?: return@launch
            if (state.isLoading || state.layers.isEmpty()) return@launch
            val allLayerCopies = state.layers.mapNotNull { layer ->
                if (layer.bitmap.isRecycled) null
                else layer.copy(bitmap = layer.bitmap.copy(Bitmap.Config.ARGB_8888, false))
            }
            if (allLayerCopies.isEmpty()) return@launch
            repository.refreshThumbnailAndEntityAsync(
                entity = project,
                backgroundStyle = state.backgroundStyle,
                allLayerCopies = allLayerCopies,
                folders = state.folders,
                strokeCount = state.strokeCount,
                drawingDurationMs = state.drawingDurationMs
            )
        }
    }

    private fun recycleBitmapsAfterTimelapse(bitmaps: List<Bitmap>) {
        if (bitmaps.isEmpty()) return
        val job = timelapseJob
        if (job == null || !job.isActive) {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
            return
        }
        viewModelScope.launch {
            job.join()
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    // --- Filters FX ---

    fun applyFilterToActiveLayer(filterType: FilterType, intensity: Float) {
        val state = _uiState.value
        if (state.isBusy) return
        val project = state.project ?: return
        val layer = state.activeLayer ?: return
        if (layer.bitmap.isRecycled) return
        val previousFilter = layer.activeFilter
        val nextFilter = AppliedLayerFilter(filterType, intensity)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val before = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)

            var baseBitmap = filterBaseBitmaps[layer.id]?.takeIf { !it.isRecycled }
            var needsDiskBaseSave = false
            if (baseBitmap == null) {
                val diskBase = if (previousFilter != null) {
                    repository.loadFilterBaseBitmap(project.id, layer.id)
                } else null
                if (diskBase != null) {
                    baseBitmap = diskBase
                    filterBaseBitmaps[layer.id] = diskBase
                } else {
                    baseBitmap = before.copy(Bitmap.Config.ARGB_8888, true)
                    filterBaseBitmaps[layer.id] = baseBitmap
                    needsDiskBaseSave = true
                }
            }

            if (needsDiskBaseSave) {
                repository.saveFilterBaseBitmap(
                    project.id,
                    layer.id,
                    baseBitmap.copy(Bitmap.Config.ARGB_8888, false)
                )
            }

            val filtered = withContext(Dispatchers.Default) {
                FilterEngine.applyFilter(
                    source = baseBitmap,
                    filterType = filterType,
                    intensity = intensity,
                    accentColor = state.activeColor.toArgb()
                )
            }
            layer.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
            Canvas(layer.bitmap).drawBitmap(filtered, 0f, 0f, null)
            filtered.recycle()

            _uiState.update { cur ->
                val updatedLayers = cur.layers.map {
                    if (it.id == layer.id) it.copy(activeFilter = nextFilter) else it
                }
                cur.copy(layers = updatedLayers, isBusy = false)
            }
            commitBitmapChange(
                layerId = layer.id,
                before = before,
                after = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true),
                beforeFilter = previousFilter,
                afterFilter = nextFilter,
                clearActiveFilter = false
            )
            val toastMsg = if (previousFilter != null) {
                "Filtro actualizado: '${filterType.label}'"
            } else {
                "Filtro '${filterType.label}' aplicado"
            }
            _events.emit(StudioEvent.Toast(toastMsg))
        }
    }

    fun removeFilterFromActiveLayer() {
        val state = _uiState.value
        if (state.isBusy) return
        val project = state.project ?: return
        val layer = state.activeLayer ?: return
        if (layer.bitmap.isRecycled) return
        val previousFilter = layer.activeFilter ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val baseBitmap = filterBaseBitmaps[layer.id]?.takeIf { !it.isRecycled }
                ?: repository.loadFilterBaseBitmap(project.id, layer.id)?.also {
                    filterBaseBitmaps[layer.id] = it
                }

            if (baseBitmap != null) {
                val before = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                layer.bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
                Canvas(layer.bitmap).drawBitmap(baseBitmap, 0f, 0f, null)
                _uiState.update { cur ->
                    val updatedLayers = cur.layers.map {
                        if (it.id == layer.id) it.copy(activeFilter = null) else it
                    }
                    cur.copy(layers = updatedLayers, isBusy = false)
                }
                commitBitmapChange(
                    layerId = layer.id,
                    before = before,
                    after = layer.bitmap.copy(Bitmap.Config.ARGB_8888, true),
                    beforeFilter = previousFilter,
                    afterFilter = null,
                    clearActiveFilter = false
                )
                _events.emit(StudioEvent.Toast("Filtro '${previousFilter.filterType.label}' quitado"))
            } else {
                val beforeSnap = captureStructureSnapshot(_uiState.value)
                _uiState.update { cur ->
                    val updatedLayers = cur.layers.map {
                        if (it.id == layer.id) it.copy(activeFilter = null) else it
                    }
                    cur.copy(layers = updatedLayers, isBusy = false, canvasTick = cur.canvasTick + 1)
                }
                recordStructureChange(beforeSnap, captureStructureSnapshot())
                persistStructureNow()
                _events.emit(StudioEvent.Toast("Filtro quitado"))
            }
        }
    }

    // --- Undo / Redo / Persistence / Export ---

    private fun captureStructureSnapshot(state: StudioUiState = _uiState.value): StructureSnapshot {
        return StructureSnapshot(
            layers = snapshotMetas(state.layers),
            folders = state.folders,
            activeLayerIndex = state.activeLayerIndex,
            backgroundStyle = state.backgroundStyle
        )
    }

    private fun recordStructureChange(
        before: StructureSnapshot,
        after: StructureSnapshot,
        coalesceKey: String? = null
    ) {
        if (before == after) return
        val now = System.currentTimeMillis()
        val last = undoStack.lastOrNull()
        val canCoalesce = coalesceKey != null &&
            last is UndoAction.StructureOnly &&
            last.coalesceKey == coalesceKey &&
            lastStructureCoalesceKey == coalesceKey &&
            (now - lastStructureCoalesceAtMs) <= 1200L
        if (canCoalesce && last is UndoAction.StructureOnly) {
            undoStack.removeLast()
            if (last.before != after) {
                undoStack.addLast(last.copy(after = after))
            }
            redoStack.forEach { recycleUndoAction(it) }
            redoStack.clear()
            lastStructureCoalesceAtMs = now
            _uiState.update {
                it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false)
            }
            return
        }
        pushUndoAction(
            UndoAction.StructureOnly(
                before = before,
                after = after,
                coalesceKey = coalesceKey
            )
        )
        if (coalesceKey != null) {
            lastStructureCoalesceKey = coalesceKey
            lastStructureCoalesceAtMs = now
        }
        _uiState.update {
            it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false)
        }
    }

    private fun recordLayerLifecycle(
        before: StructureSnapshot,
        after: StructureSnapshot,
        removedBitmaps: Map<String, UndoBitmapRef> = emptyMap(),
        addedBitmaps: Map<String, UndoBitmapRef> = emptyMap(),
        modifiedBitmaps: List<BitmapUndoEntry> = emptyList()
    ) {
        pushUndoAction(
            UndoAction.LayerLifecycle(
                before = before,
                after = after,
                removedBitmaps = removedBitmaps,
                addedBitmaps = addedBitmaps,
                modifiedBitmaps = modifiedBitmaps
            )
        )
        _uiState.update {
            it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false)
        }
    }

    private fun applyStructureSnapshot(
        targetSnap: StructureSnapshot,
        availableBitmaps: Map<String, UndoBitmapRef>,
        modifiedBitmaps: List<BitmapUndoEntry>,
        isUndo: Boolean,
        isLifecycle: Boolean
    ) {
        val state = _uiState.value
        val project = state.project
        val currentById = state.layers.associateBy { it.id }
        val modifiedById = modifiedBitmaps.associateBy { it.layerId }
        val survivingIds = targetSnap.layers.mapTo(mutableSetOf()) { it.id }
        val touchedIds = mutableListOf<String>()

        val restoredLayers = targetSnap.layers.map { meta ->
            val existing = currentById[meta.id]
            val mod = modifiedById[meta.id]
            val bitmap = when {
                existing != null && !existing.bitmap.isRecycled -> {
                    if (mod != null) {
                        val srcRef = if (isUndo) mod.before else mod.after
                        if (srcRef.drawInto(existing.bitmap)) {
                            touchedIds.add(meta.id)
                        }
                        filterBaseBitmaps.remove(meta.id)?.let { if (!it.isRecycled) it.recycle() }
                    }
                    existing.bitmap
                }
                availableBitmaps[meta.id] != null -> {
                    touchedIds.add(meta.id)
                    availableBitmaps.getValue(meta.id).copyMutable()
                        ?: Bitmap.createBitmap(
                            project?.width ?: 1024,
                            project?.height ?: 1024,
                            Bitmap.Config.ARGB_8888
                        )
                }
                else -> {
                    touchedIds.add(meta.id)
                    Bitmap.createBitmap(
                        project?.width ?: 1024,
                        project?.height ?: 1024,
                        Bitmap.Config.ARGB_8888
                    )
                }
            }
            CanvasLayer(
                id = meta.id,
                name = meta.name,
                bitmap = bitmap,
                isVisible = meta.isVisible,
                opacity = meta.opacity,
                blendMode = meta.blendMode,
                alphaLock = meta.alphaLock,
                clippedToBelow = meta.clippedToBelow,
                isReference = meta.isReference,
                folderId = meta.folderId,
                activeFilter = meta.activeFilter,
                vectorElements = when {
                    mod != null -> (if (isUndo) mod.beforeVectors else mod.afterVectors) ?: emptyList()
                    existing != null -> existing.vectorElements
                    else -> emptyList()
                },
                vectorBaseBitmap = when {
                    mod != null -> (if (isUndo) mod.beforeVectorBase else mod.afterVectorBase)?.copyMutable()
                    existing != null -> existing.vectorBaseBitmap
                    else -> null
                }
            )
        }

        val discardedBitmaps = mutableListOf<Bitmap>()
        state.layers.forEach { live ->
            if (live.id !in survivingIds) {
                layerSaveJobs.remove(live.id)?.cancel()
                filterBaseBitmaps.remove(live.id)?.let { if (!it.isRecycled) it.recycle() }
                if (!live.bitmap.isRecycled) {
                    discardedBitmaps.add(live.bitmap)
                }
            }
        }

        val nextActiveIndex = targetSnap.activeLayerIndex.coerceIn(0, (restoredLayers.size - 1).coerceAtLeast(0))
        _uiState.update {
            it.copy(
                layers = restoredLayers,
                folders = targetSnap.folders,
                activeLayerIndex = nextActiveIndex,
                backgroundStyle = targetSnap.backgroundStyle,
                transformState = if (isLifecycle && it.transformState?.isImportedImage == true) null else it.transformState,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                canvasTick = it.canvasTick + 1
            )
        }

        if (discardedBitmaps.isNotEmpty()) {
            recycleBitmapsAfterTimelapse(discardedBitmaps)
        }
        if (isLifecycle) {
            touchedIds.forEach { markLayerDirty(it) }
            flushProgressOnBackground()
            scheduleDebouncedThumbnailRefresh()
        } else {
            persistStructureNow()
        }
    }

    private fun pushUndoAction(action: UndoAction) {
        undoStack.addLast(action)
        while (undoStack.size > MAX_UNDO_STEPS) {
            recycleUndoAction(undoStack.removeFirst())
        }
        redoStack.forEach { recycleUndoAction(it) }
        redoStack.clear()
        lastStructureCoalesceKey = null
        lastStructureCoalesceAtMs = 0L
        scheduleUndoSpill()
    }

    private fun collectRefsToSpill(stack: ArrayDeque<UndoAction>): List<UndoBitmapRef> {
        val refs = mutableListOf<UndoBitmapRef>()
        var seenBitmapActions = 0
        for (i in stack.size - 1 downTo 0) {
            val action = stack[i]
            if (action is UndoAction.StructureOnly) continue
            seenBitmapActions++
            if (seenBitmapActions <= MAX_HOT_BITMAP_ACTIONS) continue
            when (action) {
                is UndoAction.SingleLayer -> {
                    if (action.entry.before.isInMemory()) refs.add(action.entry.before)
                    if (action.entry.after.isInMemory()) refs.add(action.entry.after)
                    action.entry.beforeVectorBase?.takeIf { it.isInMemory() }?.let { refs.add(it) }
                    action.entry.afterVectorBase?.takeIf { it.isInMemory() }?.let { refs.add(it) }
                }
                is UndoAction.BatchLayers -> {
                    action.entries.forEach {
                        if (it.before.isInMemory()) refs.add(it.before)
                        if (it.after.isInMemory()) refs.add(it.after)
                        it.beforeVectorBase?.takeIf { ref -> ref.isInMemory() }?.let { ref -> refs.add(ref) }
                        it.afterVectorBase?.takeIf { ref -> ref.isInMemory() }?.let { ref -> refs.add(ref) }
                    }
                }
                is UndoAction.LayerLifecycle -> {
                    action.removedBitmaps.values.forEach { if (it.isInMemory()) refs.add(it) }
                    action.addedBitmaps.values.forEach { if (it.isInMemory()) refs.add(it) }
                    action.modifiedBitmaps.forEach {
                        if (it.before.isInMemory()) refs.add(it.before)
                        if (it.after.isInMemory()) refs.add(it.after)
                        it.beforeVectorBase?.takeIf { ref -> ref.isInMemory() }?.let { ref -> refs.add(ref) }
                        it.afterVectorBase?.takeIf { ref -> ref.isInMemory() }?.let { ref -> refs.add(ref) }
                    }
                }
                is UndoAction.StructureOnly -> Unit
            }
        }
        return refs
    }

    private fun scheduleUndoSpill() {
        val toSpill = collectRefsToSpill(undoStack) + collectRefsToSpill(redoStack)
        if (toSpill.isEmpty()) return
        val dir = undoSessionDir
        val prev = undoSpillJob
        undoSpillJob = viewModelScope.launch(Dispatchers.IO) {
            prev?.join()
            for (ref in toSpill) {
                ref.spillToDisk(dir)
            }
        }
    }

    private fun recycleUndoAction(action: UndoAction) {
        when (action) {
            is UndoAction.SingleLayer -> {
                action.entry.before.dispose()
                action.entry.after.dispose()
                action.entry.beforeVectorBase?.dispose()
                action.entry.afterVectorBase?.dispose()
            }
            is UndoAction.BatchLayers -> {
                action.entries.forEach {
                    it.before.dispose()
                    it.after.dispose()
                    it.beforeVectorBase?.dispose()
                    it.afterVectorBase?.dispose()
                }
            }
            is UndoAction.StructureOnly -> Unit
            is UndoAction.LayerLifecycle -> {
                action.removedBitmaps.values.forEach { it.dispose() }
                action.addedBitmaps.values.forEach { it.dispose() }
                action.modifiedBitmaps.forEach {
                    it.before.dispose()
                    it.after.dispose()
                    it.beforeVectorBase?.dispose()
                    it.afterVectorBase?.dispose()
                }
            }
        }
    }

    private fun isBitmapCompletelyTransparent(bmp: Bitmap): Boolean {
        if (bmp.isRecycled) return true
        val w = bmp.width
        val h = bmp.height
        val row = IntArray(w)
        for (y in 0 until h) {
            bmp.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if ((row[x] ushr 24) != 0) return false
            }
        }
        return true
    }

    private fun commitVectorElement(
        layerId: String,
        element: VectorElement,
        beforeBitmapOwned: Bitmap? = null
    ) {
        val layer = _uiState.value.layers.firstOrNull { it.id == layerId } ?: run {
            beforeBitmapOwned?.let { if (!it.isRecycled) it.recycle() }
            return
        }
        if (layer.bitmap.isRecycled) {
            beforeBitmapOwned?.let { if (!it.isRecycled) it.recycle() }
            return
        }

        val beforeBmp = beforeBitmapOwned ?: layer.bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val prevVectors = layer.vectorElements
        val newVectors = prevVectors + element
        val hadExistingBase = layer.vectorBaseBitmap != null && !layer.vectorBaseBitmap.isRecycled
        val beforeBaseRef = if (hadExistingBase) UndoBitmapRef.copyOf(layer.vectorBaseBitmap) else null
        val newBaseBitmap = when {
            hadExistingBase -> layer.vectorBaseBitmap
            prevVectors.isEmpty() && !beforeBmp.isRecycled && !isBitmapCompletelyTransparent(beforeBmp) ->
                beforeBmp.copy(Bitmap.Config.ARGB_8888, true)
            else -> null
        }
        val afterBaseRef = if (newBaseBitmap != null && !newBaseBitmap.isRecycled) {
            UndoBitmapRef.copyOf(newBaseBitmap)
        } else {
            null
        }

        val canvas = Canvas(layer.bitmap)
        VectorRenderer.drawElement(canvas, layer.bitmap.width, layer.bitmap.height, element)

        val beforeFilter = layer.activeFilter
        pushUndoAction(
            UndoAction.SingleLayer(
                BitmapUndoEntry(
                    layerId = layerId,
                    before = UndoBitmapRef.from(beforeBmp),
                    after = UndoBitmapRef.copyOf(layer.bitmap),
                    beforeFilter = beforeFilter,
                    afterFilter = null,
                    beforeVectors = prevVectors,
                    afterVectors = newVectors,
                    beforeVectorBase = beforeBaseRef,
                    afterVectorBase = afterBaseRef
                )
            )
        )

        filterBaseBitmaps.remove(layerId)?.let { if (!it.isRecycled) it.recycle() }

        val newCount = _uiState.value.strokeCount + 1
        _uiState.update { state ->
            val updatedLayers = state.layers.map { l ->
                if (l.id == layerId) {
                    l.copy(
                        activeFilter = null,
                        vectorElements = newVectors,
                        vectorBaseBitmap = newBaseBitmap
                    )
                } else l
            }
            state.copy(
                layers = updatedLayers,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                strokeCount = newCount,
                canvasTick = state.canvasTick + 1
            )
        }
        scheduleDebouncedLayerBitmapAndStructure(layerId, layer.bitmap)
        scheduleDebouncedThumbnailRefresh()
        captureTimelapseSnapshot(newCount)
    }

    private fun commitBitmapChange(
        layerId: String,
        before: Bitmap,
        after: Bitmap,
        beforeFilter: AppliedLayerFilter? = _uiState.value.layers.firstOrNull { it.id == layerId }?.activeFilter,
        afterFilter: AppliedLayerFilter? = null,
        clearActiveFilter: Boolean = true,
        clearVectors: Boolean = true
    ) {
        val targetLayer = _uiState.value.layers.firstOrNull { it.id == layerId }
        val prevVectors = if (clearVectors) (targetLayer?.vectorElements ?: emptyList()) else null
        val afterVectors = if (clearVectors) emptyList<VectorElement>() else null
        val prevBaseRef = if (clearVectors) {
            targetLayer?.vectorBaseBitmap?.takeIf { !it.isRecycled }?.let { UndoBitmapRef.copyOf(it) }
        } else {
            null
        }
        val effectiveAfterFilter = if (clearActiveFilter) null else afterFilter
        pushUndoAction(
            UndoAction.SingleLayer(
                BitmapUndoEntry(
                    layerId = layerId,
                    before = UndoBitmapRef.from(before),
                    after = UndoBitmapRef.copyOf(after),
                    beforeFilter = beforeFilter,
                    afterFilter = effectiveAfterFilter,
                    beforeVectors = prevVectors,
                    afterVectors = afterVectors,
                    beforeVectorBase = prevBaseRef,
                    afterVectorBase = null
                )
            )
        )

        if (clearActiveFilter) {
            filterBaseBitmaps.remove(layerId)?.let { if (!it.isRecycled) it.recycle() }
        }

        val newCount = _uiState.value.strokeCount + 1
        _uiState.update { state ->
            val updatedLayers = state.layers.map { l ->
                if (l.id != layerId) return@map l
                val nextFilter = if (clearActiveFilter) null else l.activeFilter
                if (clearVectors) {
                    l.copy(
                        activeFilter = nextFilter,
                        vectorElements = emptyList(),
                        vectorBaseBitmap = null
                    )
                } else if (nextFilter != l.activeFilter) {
                    l.copy(activeFilter = nextFilter)
                } else {
                    l
                }
            }
            state.copy(
                layers = updatedLayers,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                strokeCount = newCount,
                canvasTick = state.canvasTick + 1
            )
        }
        scheduleDebouncedLayerBitmapAndStructure(layerId, after)
        scheduleDebouncedThumbnailRefresh()
        captureTimelapseSnapshot(newCount)
    }

    fun undo() {
        val action = undoStack.removeLastOrNull() ?: return
        lastStructureCoalesceKey = null
        lastStructureCoalesceAtMs = 0L
        when (action) {
            is UndoAction.SingleLayer -> {
                val entry = action.entry
                val layer = _uiState.value.layers.firstOrNull { it.id == entry.layerId }
                if (layer != null && !layer.bitmap.isRecycled) {
                    entry.before.drawInto(layer.bitmap)
                }
                val restoredVectors = entry.beforeVectors
                val restoredBase = if (restoredVectors != null) entry.beforeVectorBase?.copyMutable() else null
                redoStack.addLast(action)
                _uiState.update { state ->
                    val updatedLayers = if (layer != null && (layer.activeFilter != entry.beforeFilter || restoredVectors != null)) {
                        state.layers.map {
                            if (it.id == entry.layerId) {
                                it.copy(
                                    activeFilter = entry.beforeFilter,
                                    vectorElements = restoredVectors ?: it.vectorElements,
                                    vectorBaseBitmap = if (restoredVectors != null) restoredBase else it.vectorBaseBitmap
                                )
                            } else it
                        }
                    } else state.layers
                    state.copy(
                        layers = updatedLayers,
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = redoStack.isNotEmpty(),
                        canvasTick = state.canvasTick + 1
                    )
                }
                if (layer != null) {
                    scheduleDebouncedLayerBitmapAndStructure(entry.layerId, layer.bitmap)
                    scheduleDebouncedThumbnailRefresh()
                }
            }
            is UndoAction.BatchLayers -> {
                val state = _uiState.value
                val map = action.entries.associateBy { it.layerId }
                val discarded = mutableListOf<Bitmap>()
                val restoredLayers = state.layers.map { layer ->
                    val e = map[layer.id]
                    if (e != null) {
                        val copy = e.before.copyMutable()
                        if (copy != null) {
                            if (!layer.bitmap.isRecycled) discarded.add(layer.bitmap)
                            val restoredVectors = e.beforeVectors
                            val restoredBase = if (restoredVectors != null) e.beforeVectorBase?.copyMutable() else null
                            layer.copy(
                                bitmap = copy,
                                activeFilter = e.beforeFilter,
                                vectorElements = restoredVectors ?: layer.vectorElements,
                                vectorBaseBitmap = if (restoredVectors != null) restoredBase else layer.vectorBaseBitmap
                            )
                        } else layer
                    } else layer
                }
                redoStack.addLast(action)
                _uiState.update {
                    it.copy(
                        project = it.project?.copy(width = action.beforeWidth, height = action.beforeHeight),
                        layers = restoredLayers,
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = redoStack.isNotEmpty(),
                        canvasTick = it.canvasTick + 1
                    )
                }
                if (discarded.isNotEmpty()) recycleBitmapsAfterTimelapse(discarded)
                action.entries.forEach { markLayerDirty(it.layerId) }
                flushProgressOnBackground()
            }
            is UndoAction.StructureOnly -> {
                redoStack.addLast(action)
                applyStructureSnapshot(
                    targetSnap = action.before,
                    availableBitmaps = emptyMap(),
                    modifiedBitmaps = emptyList(),
                    isUndo = true,
                    isLifecycle = false
                )
            }
            is UndoAction.LayerLifecycle -> {
                redoStack.addLast(action)
                applyStructureSnapshot(
                    targetSnap = action.before,
                    availableBitmaps = action.removedBitmaps,
                    modifiedBitmaps = action.modifiedBitmaps,
                    isUndo = true,
                    isLifecycle = true
                )
            }
        }
        scheduleUndoSpill()
    }

    fun redo() {
        val action = redoStack.removeLastOrNull() ?: return
        lastStructureCoalesceKey = null
        lastStructureCoalesceAtMs = 0L
        when (action) {
            is UndoAction.SingleLayer -> {
                val entry = action.entry
                val layer = _uiState.value.layers.firstOrNull { it.id == entry.layerId }
                if (layer != null && !layer.bitmap.isRecycled) {
                    entry.after.drawInto(layer.bitmap)
                }
                val restoredVectors = entry.afterVectors
                val restoredBase = if (restoredVectors != null) entry.afterVectorBase?.copyMutable() else null
                undoStack.addLast(action)
                _uiState.update { state ->
                    val updatedLayers = if (layer != null && (layer.activeFilter != entry.afterFilter || restoredVectors != null)) {
                        state.layers.map {
                            if (it.id == entry.layerId) {
                                it.copy(
                                    activeFilter = entry.afterFilter,
                                    vectorElements = restoredVectors ?: it.vectorElements,
                                    vectorBaseBitmap = if (restoredVectors != null) restoredBase else it.vectorBaseBitmap
                                )
                            } else it
                        }
                    } else state.layers
                    state.copy(
                        layers = updatedLayers,
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = redoStack.isNotEmpty(),
                        canvasTick = state.canvasTick + 1
                    )
                }
                if (layer != null) {
                    scheduleDebouncedLayerBitmapAndStructure(entry.layerId, layer.bitmap)
                    scheduleDebouncedThumbnailRefresh()
                }
            }
            is UndoAction.BatchLayers -> {
                val state = _uiState.value
                val map = action.entries.associateBy { it.layerId }
                val discarded = mutableListOf<Bitmap>()
                val restoredLayers = state.layers.map { layer ->
                    val e = map[layer.id]
                    if (e != null) {
                        val copy = e.after.copyMutable()
                        if (copy != null) {
                            if (!layer.bitmap.isRecycled) discarded.add(layer.bitmap)
                            val restoredVectors = e.afterVectors
                            val restoredBase = if (restoredVectors != null) e.afterVectorBase?.copyMutable() else null
                            layer.copy(
                                bitmap = copy,
                                activeFilter = e.afterFilter,
                                vectorElements = restoredVectors ?: layer.vectorElements,
                                vectorBaseBitmap = if (restoredVectors != null) restoredBase else layer.vectorBaseBitmap
                            )
                        } else layer
                    } else layer
                }
                undoStack.addLast(action)
                _uiState.update {
                    it.copy(
                        project = it.project?.copy(width = action.afterWidth, height = action.afterHeight),
                        layers = restoredLayers,
                        canUndo = undoStack.isNotEmpty(),
                        canRedo = redoStack.isNotEmpty(),
                        canvasTick = it.canvasTick + 1
                    )
                }
                if (discarded.isNotEmpty()) recycleBitmapsAfterTimelapse(discarded)
                action.entries.forEach { markLayerDirty(it.layerId) }
                flushProgressOnBackground()
            }
            is UndoAction.StructureOnly -> {
                undoStack.addLast(action)
                applyStructureSnapshot(
                    targetSnap = action.after,
                    availableBitmaps = emptyMap(),
                    modifiedBitmaps = emptyList(),
                    isUndo = false,
                    isLifecycle = false
                )
            }
            is UndoAction.LayerLifecycle -> {
                undoStack.addLast(action)
                applyStructureSnapshot(
                    targetSnap = action.after,
                    availableBitmaps = action.addedBitmaps,
                    modifiedBitmaps = action.modifiedBitmaps,
                    isUndo = false,
                    isLifecycle = true
                )
            }
        }
        scheduleUndoSpill()
    }

    private fun captureTimelapseSnapshot(strokeIdx: Int) {
        val state = _uiState.value
        val project = state.project ?: return
        val frameIndex = maxOf(strokeIdx, state.timelapseFrames.size + 1)
        val layersSnapshot = state.layers.toList()
        val foldersSnapshot = state.folders.toList()
        val bgStyle = state.backgroundStyle
        val width = project.width
        val height = project.height
        val prevJob = timelapseJob
        timelapseJob = viewModelScope.launch {
            prevJob?.join()
            val composite = withContext(Dispatchers.Default) {
                ArtworkRepository.compositeLayersScaled(
                    layers = layersSnapshot,
                    width = width,
                    height = height,
                    backgroundStyle = bgStyle,
                    maxDim = 640,
                    includeBackground = true,
                    folders = foldersSnapshot
                )
            }
            val file = repository.appendTimelapseFrame(project.id, frameIndex, composite)
            composite.recycle()
            _uiState.update { it.copy(timelapseFrames = it.timelapseFrames + file) }
        }
    }

    fun exportTimelapseVideo(
        frameDelayMs: Int,
        includeDurationBadge: Boolean,
        shareInstead: Boolean
    ) {
        val state = _uiState.value
        val project = state.project ?: return
        val frames = state.timelapseFrames
        if (frames.isEmpty()) {
            viewModelScope.launch {
                _events.emit(StudioEvent.Toast("Dibuja algunos trazos primero para generar el video"))
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isExportingVideo = true) }
            val exportDir = File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportDir, "timelapse_${project.id}.mp4")
            val badge = if (includeDurationBadge) {
                "Tiempo: ${formatDrawingDuration(state.drawingDurationMs)}"
            } else {
                null
            }
            val encodedOk = withContext(Dispatchers.Default) {
                TimelapseVideoEncoder.encodeTimelapseMp4(
                    frames = frames,
                    outputFile = outFile,
                    frameDelayMs = frameDelayMs,
                    durationBadgeText = badge
                )
            }
            if (!encodedOk) {
                _uiState.update { it.copy(isExportingVideo = false) }
                _events.emit(StudioEvent.Toast("No se pudo generar el video MP4"))
                return@launch
            }
            if (shareInstead) {
                val uri = repository.createShareVideoUri(outFile)
                _uiState.update { it.copy(isExportingVideo = false) }
                if (uri != null) {
                    _events.emit(StudioEvent.ShareReady(uri, "video/mp4"))
                } else {
                    _events.emit(StudioEvent.Toast("Error al preparar el video"))
                }
            } else {
                val saved = repository.exportVideoToGallery(outFile, project.title)
                outFile.delete()
                _uiState.update { it.copy(isExportingVideo = false) }
                _events.emit(
                    StudioEvent.Toast(
                        if (saved) "Timelapse guardado en Películas/DuzPaint" else "No se pudo guardar el video"
                    )
                )
            }
        }
    }

    fun saveAndExit() {
        if (isExiting) return
        isExiting = true
        flushBrushStateImmediately()
        val state = _uiState.value
        val project = state.project ?: run {
            viewModelScope.launch { _events.emit(StudioEvent.NavigateBack) }
            return
        }
        viewModelScope.launch {
            sessionTimerJob?.cancel()
            structureSaveJob?.cancel()
            thumbnailSaveJob?.cancel()
            layerSaveJobs.values.forEach { it.cancel() }
            layerSaveJobs.clear()
            dirtyLayerIds.clear()
            _uiState.update { it.copy(isBusy = true) }
            val updated = repository.saveProjectState(
                project,
                state.backgroundStyle,
                state.layers,
                state.strokeCount,
                state.drawingDurationMs,
                state.folders,
                state.activeLayer?.id
            )
            _uiState.update { it.copy(project = updated, isBusy = false) }
            _events.emit(StudioEvent.NavigateBack)
        }
    }

    fun saveNow() {
        flushBrushStateImmediately()
        val state = _uiState.value
        val project = state.project ?: return
        structureSaveJob?.cancel()
        thumbnailSaveJob?.cancel()
        layerSaveJobs.values.forEach { it.cancel() }
        layerSaveJobs.clear()
        dirtyLayerIds.clear()
        viewModelScope.launch {
            val updated = repository.saveProjectState(
                project,
                state.backgroundStyle,
                state.layers,
                state.strokeCount,
                state.drawingDurationMs,
                state.folders,
                state.activeLayer?.id
            )
            _uiState.update { it.copy(project = updated) }
            _events.emit(StudioEvent.Toast("Proyecto guardado"))
        }
    }

    fun exportArtwork(
        format: ExportFormat,
        transparentBg: Boolean,
        shareInstead: Boolean,
        jpegQuality: JpegExportQuality = JpegExportQuality.HIGH,
        jpegQualityPercent: Int? = null
    ) {
        val state = _uiState.value
        val project = state.project ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            if (format == ExportFormat.SVG) {
                val svgMarkup = withContext(Dispatchers.Default) {
                    SvgExporter.exportToSvg(
                        layers = state.layers,
                        width = project.width,
                        height = project.height,
                        backgroundStyle = state.backgroundStyle,
                        includeBackground = !transparentBg,
                        folders = state.folders,
                        title = project.title
                    )
                }
                if (shareInstead) {
                    val uri = repository.createShareSvgUri(svgMarkup, project.title)
                    _uiState.update { it.copy(isBusy = false) }
                    if (uri != null) {
                        _events.emit(StudioEvent.ShareReady(uri, ExportFormat.SVG.mimeType))
                    } else {
                        _events.emit(StudioEvent.Toast("Error al preparar archivo SVG"))
                    }
                } else {
                    val ok = repository.exportSvgToGallery(svgMarkup, project.title)
                    _uiState.update { it.copy(isBusy = false) }
                    _events.emit(
                        StudioEvent.Toast(
                            if (ok) "SVG exportado a Descargas/DuzPaint" else "No se pudo exportar SVG"
                        )
                    )
                }
                return@launch
            }

            val asPng = format == ExportFormat.PNG
            val effectiveBg = if (!asPng && state.backgroundStyle == CanvasBackgroundStyle.TRANSPARENT) {
                CanvasBackgroundStyle.WHITE
            } else {
                state.backgroundStyle
            }
            val composite = withContext(Dispatchers.Default) {
                ArtworkRepository.compositeLayers(
                    state.layers,
                    project.width,
                    project.height,
                    effectiveBg,
                    includeBackground = if (asPng) !transparentBg else true,
                    folders = state.folders,
                    targetLongestPx = if (!asPng) {
                        jpegQuality.resolveTargetLongestPx(
                            canvasWidth = project.width,
                            canvasHeight = project.height,
                            requestedLongestPx = maxOf(
                                state.requestedExportWidth ?: 0,
                                state.requestedExportHeight ?: 0
                            )
                        )
                    } else null
                )
            }
            if (shareInstead) {
                val uri = repository.createShareUri(
                    bitmap = composite,
                    title = project.title,
                    asPng = asPng,
                    jpegQuality = jpegQuality,
                    jpegQualityPercentOverride = jpegQualityPercent
                )
                composite.recycle()
                _uiState.update { it.copy(isBusy = false) }
                if (uri != null) {
                    _events.emit(StudioEvent.ShareReady(uri, format.mimeType))
                } else {
                    _events.emit(StudioEvent.Toast("Error al preparar archivo"))
                }
            } else {
                val ok = repository.exportToGallery(
                    bitmap = composite,
                    title = project.title,
                    asPng = asPng,
                    jpegQuality = jpegQuality,
                    jpegQualityPercentOverride = jpegQualityPercent
                )
                composite.recycle()
                _uiState.update { it.copy(isBusy = false) }
                _events.emit(
                    StudioEvent.Toast(
                        if (ok) "Obra exportada a Imágenes/DuzPaint" else "No se pudo exportar"
                    )
                )
            }
        }
    }

    private fun bumpCanvasTick() {
        _uiState.update { it.copy(canvasTick = it.canvasTick + 1) }
    }

    override fun onCleared() {
        super.onCleared()
        flushProgressOnBackground()
        sessionTimerJob?.cancel()
        structureSaveJob?.cancel()
        thumbnailSaveJob?.cancel()
        layerSaveJobs.values.forEach { it.cancel() }
        layerSaveJobs.clear()
        val tlActive = timelapseJob?.isActive == true
        timelapseJob?.cancel()
        if (!tlActive) {
            _uiState.value.layers.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        }
        recycleTransformBitmaps(_uiState.value.transformState)
        filterBaseBitmaps.values.forEach { if (!it.isRecycled) it.recycle() }
        filterBaseBitmaps.clear()
        undoSpillJob?.cancel()
        undoStack.forEach { recycleUndoAction(it) }
        redoStack.forEach { recycleUndoAction(it) }
        val dirToClean = undoSessionDir
        runCatching { dirToClean.deleteRecursively() }
    }

    companion object {
        private const val MAX_UNDO_STEPS = 300
        private const val MAX_HOT_BITMAP_ACTIONS = 14
    }
}
