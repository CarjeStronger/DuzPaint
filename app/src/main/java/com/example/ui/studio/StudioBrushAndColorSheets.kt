package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BrushCatalog
import com.example.model.BrushCategory
import com.example.model.BrushEngineType
import com.example.model.BrushPreset
import com.example.model.CustomColorPalette
import com.example.model.StudioPalettes
import com.example.model.StudioTool
import com.example.viewmodel.StudioUiState
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private sealed interface BrushSheetFilter {
    data object All : BrushSheetFilter
    data class Category(val category: BrushCategory) : BrushSheetFilter
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrushStudioSheet(
    uiState: StudioUiState,
    onSelectBrush: (BrushPreset, Boolean) -> Unit,
    onStabilizerChange: (level: Int, forEraser: Boolean) -> Unit,
    onUpdateBrushAdjustments: (
        forEraser: Boolean,
        size: Float?,
        opacity: Float?,
        hardness: Float?,
        spacing: Float?,
        scatter: Float?,
        flow: Float?,
        taperStart: Float?
    ) -> Unit,
    onResetBrushAdjustments: (forEraser: Boolean) -> Unit,
    onFadeInTaperChange: (Boolean) -> Unit,
    onOutlineColorChange: (Color) -> Unit = {},
    onOutlineWidthRatioChange: (Float) -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val forEraser = uiState.activeTool == StudioTool.ERASER
    var showAdjustmentsTab by remember { mutableStateOf(false) }
    var expandOutlineWheel by remember { mutableStateOf(false) }
    val currentSelection = if (forEraser) uiState.activeEraserBrush else uiState.activeBrush
    val isOutlineBrushSelected = !forEraser && currentSelection.engineType == BrushEngineType.OUTLINE_STROKE
    var selectedFilter by remember {
        mutableStateOf<BrushSheetFilter>(
            BrushSheetFilter.Category(currentSelection.category)
        )
    }

    val allBrushes = uiState.allAvailableBrushes
    val filteredBrushes = remember(selectedFilter, allBrushes) {
        when (val f = selectedFilter) {
            BrushSheetFilter.All -> allBrushes
            is BrushSheetFilter.Category -> allBrushes.filter { it.category == f.category }
        }
    }
    val tabEntries: List<BrushSheetFilter> = remember {
        listOf(BrushSheetFilter.All) + BrushCategory.entries.map { BrushSheetFilter.Category(it) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = {
                        if (showAdjustmentsTab) {
                            showAdjustmentsTab = false
                        } else {
                            onDismiss()
                        }
                    },
                    modifier = Modifier.testTag("btn_brush_sheet_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Retroceder",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "Pinceles y Brochas",
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            val shownSize = if (forEraser) uiState.eraserSize else uiState.brushSize
            val shownOpacity = if (forEraser) uiState.eraserOpacity else uiState.brushOpacity
            val adjustmentsLabel = if (forEraser) "Ajustes borrador" else "Ajustes pincel"

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (showAdjustmentsTab) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
                border = BorderStroke(
                    1.dp,
                    if (showAdjustmentsTab) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showAdjustmentsTab = !showAdjustmentsTab }
                    .testTag("btn_brush_adjustments_toggle")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (showAdjustmentsTab) {
                                Icons.AutoMirrored.Filled.ArrowBack
                            } else {
                                Icons.Default.Tune
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = adjustmentsLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showAdjustmentsTab) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    if (showAdjustmentsTab) {
                        Text(
                            text = "Ver lista",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (showAdjustmentsTab) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 180.dp, max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Live Preview Card
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentSelection.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Dureza ${(currentSelection.hardness * 100).roundToInt()}% · Espac. ${(currentSelection.spacing * 100).roundToInt()}% · Disp. ${(currentSelection.scatter * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            EngineStrokePreview(
                                engineType = currentSelection.engineType,
                                defaultSize = shownSize.coerceIn(8f, 60f),
                                tint = if (isOutlineBrushSelected) uiState.activeColor else MaterialTheme.colorScheme.primary,
                                outlineColor = uiState.outlineColor,
                                outlineWidthRatio = uiState.outlineWidthRatio,
                                modifier = Modifier
                                    .width(96.dp)
                                    .height(34.dp)
                            )
                        }
                    }

                    if (isOutlineBrushSelected) {
                        OutlineColorControlCard(
                            fillColor = uiState.activeColor,
                            outlineColor = uiState.outlineColor,
                            brushSize = shownSize,
                            outlineWidthRatio = uiState.outlineWidthRatio,
                            recentColors = uiState.recentColors,
                            expandedWheel = expandOutlineWheel,
                            onToggleWheel = { expandOutlineWheel = !expandOutlineWheel },
                            onSelectOutlineColor = onOutlineColorChange,
                            onOutlineWidthRatioChange = onOutlineWidthRatioChange
                        )
                    }

                    BrushTuneSlider(
                        label = "Tamaño",
                        valueText = "${shownSize.roundToInt()} px",
                        value = shownSize,
                        range = 1f..220f,
                        testTag = "slider_brush_tune_size",
                        onValueChange = {
                            onUpdateBrushAdjustments(forEraser, it, null, null, null, null, null, null)
                        }
                    )
                    BrushTuneSlider(
                        label = "Opacidad",
                        valueText = "${(shownOpacity * 100).roundToInt()}%",
                        value = shownOpacity,
                        range = 0.02f..1f,
                        testTag = "slider_brush_tune_opacity",
                        onValueChange = {
                            onUpdateBrushAdjustments(forEraser, null, it, null, null, null, null, null)
                        }
                    )
                    BrushTuneSlider(
                        label = "Dureza del borde",
                        valueText = "${(currentSelection.hardness * 100).roundToInt()}%",
                        value = currentSelection.hardness,
                        range = 0.05f..1f,
                        testTag = "slider_brush_tune_hardness",
                        onValueChange = {
                            onUpdateBrushAdjustments(forEraser, null, null, it, null, null, null, null)
                        }
                    )
                    BrushTuneSlider(
                        label = "Espaciado",
                        valueText = "${(currentSelection.spacing * 100).roundToInt()}%",
                        value = currentSelection.spacing,
                        range = 0.03f..1f,
                        testTag = "slider_brush_tune_spacing",
                        onValueChange = {
                            onUpdateBrushAdjustments(forEraser, null, null, null, it, null, null, null)
                        }
                    )
                    BrushTuneSlider(
                        label = "Dispersión",
                        valueText = "${(currentSelection.scatter * 100).roundToInt()}%",
                        value = currentSelection.scatter,
                        range = 0f..1f,
                        testTag = "slider_brush_tune_scatter",
                        onValueChange = {
                            onUpdateBrushAdjustments(forEraser, null, null, null, null, it, null, null)
                        }
                    )
                    BrushTuneSlider(
                        label = "Flujo (intensidad)",
                        valueText = "${(currentSelection.defaultOpacity * 100).roundToInt()}%",
                        value = currentSelection.defaultOpacity,
                        range = 0.05f..1f,
                        testTag = "slider_brush_tune_flow",
                        onValueChange = {
                            onUpdateBrushAdjustments(forEraser, null, null, null, null, null, it, null)
                        }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Punta fina al iniciar",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Afina el comienzo de cada trazo",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.fadeInTaper,
                            onCheckedChange = { enabled ->
                                onFadeInTaperChange(enabled)
                                if (enabled && currentSelection.taperStart <= 0.01f) {
                                    onUpdateBrushAdjustments(forEraser, null, null, null, null, null, null, 0.45f)
                                }
                            },
                            modifier = Modifier.testTag("switch_brush_taper_start")
                        )
                    }

                    OutlinedButton(
                        onClick = { onResetBrushAdjustments(forEraser) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_reset_brush_adjustments")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (forEraser) "Restablecer valores del borrador" else "Restablecer valores del pincel")
                    }
                }
            } else {
                if (isOutlineBrushSelected) {
                    OutlineQuickColorStrip(
                        fillColor = uiState.activeColor,
                        outlineColor = uiState.outlineColor,
                        brushSize = shownSize,
                        outlineWidthRatio = uiState.outlineWidthRatio,
                        recentColors = uiState.recentColors,
                        onSelectOutlineColor = onOutlineColorChange,
                        onOutlineWidthRatioChange = onOutlineWidthRatioChange,
                        onOpenFullPicker = {
                            expandOutlineWheel = true
                            showAdjustmentsTab = true
                        }
                    )
                }
                ScrollableTabRow(
                    selectedTabIndex = tabEntries.indexOf(selectedFilter).coerceAtLeast(0),
                    containerColor = Color.Transparent,
                    edgePadding = 0.dp
                ) {
                    tabEntries.forEach { filter ->
                        val label = when (filter) {
                            BrushSheetFilter.All -> "Todos"
                            is BrushSheetFilter.Category -> filter.category.label
                        }
                        val tag = when (filter) {
                            BrushSheetFilter.All -> "all"
                            is BrushSheetFilter.Category -> filter.category.name.lowercase()
                        }
                        Tab(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            text = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag("brush_tab_$tag")
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 140.dp, max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(filteredBrushes, key = { it.id }) { brush ->
                        val selected = brush.id == currentSelection.id
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectBrush(brush, forEraser)
                                }
                                .testTag("brush_item_${brush.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Brush,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = brush.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = Color.White
                                    )
                                }

                                EngineStrokePreview(
                                    engineType = brush.engineType,
                                    defaultSize = brush.defaultSize,
                                    tint = if (brush.engineType == BrushEngineType.OUTLINE_STROKE && !forEraser) {
                                        uiState.activeColor
                                    } else if (selected) {
                                        Color(0xFF38BDF8)
                                    } else {
                                        Color(0xFFCBD5E1)
                                    },
                                    outlineColor = uiState.outlineColor,
                                    outlineWidthRatio = uiState.outlineWidthRatio,
                                    modifier = Modifier.width(68.dp).height(24.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrushTuneSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .testTag(testTag)
        )
    }
}

private val defaultOutlineQuickColors = listOf(
    Color(0xFF000000),
    Color(0xFFFFFFFF),
    Color(0xFFEF4444),
    Color(0xFFF97316),
    Color(0xFFFACC15),
    Color(0xFF22C55E),
    Color(0xFF38BDF8),
    Color(0xFF6366F1),
    Color(0xFFEC4899)
)

@Composable
private fun OutlineQuickColorStrip(
    fillColor: Color,
    outlineColor: Color,
    brushSize: Float,
    outlineWidthRatio: Float,
    recentColors: List<Color>,
    onSelectOutlineColor: (Color) -> Unit,
    onOutlineWidthRatioChange: (Float) -> Unit,
    onOpenFullPicker: () -> Unit
) {
    val swatches = remember(recentColors) {
        (defaultOutlineQuickColors + recentColors).distinctBy { it.toArgb() }.take(12)
    }
    val hex = remember(outlineColor) {
        String.format("#%06X", 0xFFFFFF and outlineColor.toArgb())
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("outline_quick_color_strip")
    ) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(outlineColor)
                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(fillColor)
                        )
                    }
                    Text(
                        text = "Color del contorno",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = hex,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onOpenFullPicker,
                    modifier = Modifier.testTag("btn_outline_open_wheel")
                ) {
                    Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Más", style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                swatches.forEachIndexed { idx, swatch ->
                    val selected = swatch.toArgb() == outlineColor.toArgb()
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onSelectOutlineColor(swatch) }
                            .testTag("outline_quick_swatch_$idx")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Color de contorno seleccionado",
                                    tint = if (swatch.luminance() > 0.5f) Color.Black else Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
            val borderPx = (brushSize * outlineWidthRatio.coerceIn(0.08f, 0.80f)).coerceAtLeast(1f).roundToInt()
            val borderPct = (outlineWidthRatio * 100).roundToInt()
            Box(modifier = Modifier.padding(end = 6.dp, bottom = 6.dp)) {
                BrushTuneSlider(
                    label = "Grosor del contorno",
                    valueText = "$borderPx px ($borderPct%)",
                    value = outlineWidthRatio,
                    range = 0.08f..0.80f,
                    testTag = "slider_outline_quick_width",
                    onValueChange = onOutlineWidthRatioChange
                )
            }
        }
    }
}

@Composable
private fun OutlineColorControlCard(
    fillColor: Color,
    outlineColor: Color,
    brushSize: Float,
    outlineWidthRatio: Float,
    recentColors: List<Color>,
    expandedWheel: Boolean,
    onToggleWheel: () -> Unit,
    onSelectOutlineColor: (Color) -> Unit,
    onOutlineWidthRatioChange: (Float) -> Unit
) {
    val hsv = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(outlineColor.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }

    LaunchedEffect(outlineColor) {
        val currentInt = Color.hsv(hue.coerceIn(0f, 360f), sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f)).toArgb()
        if (currentInt != outlineColor.toArgb()) {
            val arr = FloatArray(3)
            android.graphics.Color.colorToHSV(outlineColor.toArgb(), arr)
            hue = arr[0]
            sat = arr[1]
            value = arr[2]
        }
    }

    val swatches = remember(recentColors) {
        (defaultOutlineQuickColors + recentColors).distinctBy { it.toArgb() }.take(14)
    }
    val hex = remember(outlineColor) {
        String.format("#%06X", 0xFFFFFF and outlineColor.toArgb())
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("outline_color_control_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(outlineColor)
                            .border(1.5.dp, Color.White.copy(alpha = 0.65f), CircleShape)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(fillColor)
                        )
                    }
                    Column {
                        Text(
                            text = "Color del contorno",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = hex,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilterChip(
                    selected = expandedWheel,
                    onClick = onToggleWheel,
                    label = { Text(if (expandedWheel) "Ocultar" else "Rueda", maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("btn_outline_toggle_wheel")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                swatches.forEachIndexed { idx, swatch ->
                    val selected = swatch.toArgb() == outlineColor.toArgb()
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                val arr = FloatArray(3)
                                android.graphics.Color.colorToHSV(swatch.toArgb(), arr)
                                hue = arr[0]; sat = arr[1]; value = arr[2]
                                onSelectOutlineColor(swatch)
                            }
                            .testTag("outline_swatch_$idx")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Color de contorno seleccionado",
                                    tint = if (swatch.luminance() > 0.5f) Color.Black else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (expandedWheel) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val wheelSize = minOf(maxWidth - 16.dp, 200.dp).coerceAtLeast(150.dp)
                    HsvWheelControl(
                        hue = hue,
                        sat = sat,
                        value = value,
                        onHueChange = {
                            hue = it
                            onSelectOutlineColor(Color.hsv(hue, sat, value))
                        },
                        onSvChange = { s, v ->
                            sat = s
                            value = v
                            onSelectOutlineColor(Color.hsv(hue, sat, value))
                        },
                        modifier = Modifier.size(wheelSize)
                    )
                }
                BrushTuneSlider(
                    label = "Matiz",
                    valueText = "${hue.roundToInt()}°",
                    value = hue,
                    range = 0f..360f,
                    testTag = "slider_outline_hue",
                    onValueChange = {
                        hue = it
                        onSelectOutlineColor(Color.hsv(hue, sat, value))
                    }
                )
                BrushTuneSlider(
                    label = "Saturación",
                    valueText = "${(sat * 100).roundToInt()}%",
                    value = sat,
                    range = 0f..1f,
                    testTag = "slider_outline_sat",
                    onValueChange = {
                        sat = it
                        onSelectOutlineColor(Color.hsv(hue, sat, value))
                    }
                )
                BrushTuneSlider(
                    label = "Brillo",
                    valueText = "${(value * 100).roundToInt()}%",
                    value = value,
                    range = 0f..1f,
                    testTag = "slider_outline_val",
                    onValueChange = {
                        value = it
                        onSelectOutlineColor(Color.hsv(hue, sat, value))
                    }
                )
            }

            val borderPx = (brushSize * outlineWidthRatio.coerceIn(0.08f, 0.80f)).coerceAtLeast(1f).roundToInt()
            val borderPct = (outlineWidthRatio * 100).roundToInt()
            BrushTuneSlider(
                label = "Grosor del contorno",
                valueText = "$borderPx px ($borderPct%)",
                value = outlineWidthRatio,
                range = 0.08f..0.80f,
                testTag = "slider_outline_width_ratio",
                onValueChange = onOutlineWidthRatioChange
            )
        }
    }
}

private data class StrokeTypeOption(
    val engineType: BrushEngineType,
    val title: String
)

private val strokeTypeOptions = listOf(
    StrokeTypeOption(BrushEngineType.SOLID_ROUND, "Trazo Sólido Continuo"),
    StrokeTypeOption(BrushEngineType.OUTLINE_STROKE, "Trazo con Contorno"),
    StrokeTypeOption(BrushEngineType.HAIR_TAPERED, "Trazo Cabello (Punta fina inicio/fin)"),
    StrokeTypeOption(BrushEngineType.CALLIGRAPHY, "Trazo Caligráfico"),
    StrokeTypeOption(BrushEngineType.DOUBLE_LINE, "Trazo Doble Paralelo"),
    StrokeTypeOption(BrushEngineType.DASHED_TECHNICAL, "Trazo Discontinuo"),
    StrokeTypeOption(BrushEngineType.DOTTED_CHAIN, "Trazo Punteado"),
    StrokeTypeOption(BrushEngineType.RIBBON_WAVE, "Trazo Cinta Ondulada"),
    StrokeTypeOption(BrushEngineType.FLAT_BRUSH, "Brocha Plana"),
    StrokeTypeOption(BrushEngineType.FAN_BRUSH, "Brocha Abanico"),
    StrokeTypeOption(BrushEngineType.DRY_BRUSH, "Brocha Seca"),
    StrokeTypeOption(BrushEngineType.OIL_BRISTLE, "Brocha Óleo"),
    StrokeTypeOption(BrushEngineType.SUMI_INK, "Brocha Sumi-e"),
    StrokeTypeOption(BrushEngineType.SOFT_AIRBRUSH, "Trazo Difuminado / Aerógrafo"),
    StrokeTypeOption(BrushEngineType.WATERCOLOR, "Trazo Acuarela"),
    StrokeTypeOption(BrushEngineType.GRAPHITE_PENCIL, "Trazo Lápiz Grafito"),
    StrokeTypeOption(BrushEngineType.CHARCOAL, "Trazo Carboncillo"),
    StrokeTypeOption(BrushEngineType.NEON_GLOW, "Trazo Neón Luminoso"),
    StrokeTypeOption(BrushEngineType.PARTICLE_SPRAY, "Trazo Spray"),
    StrokeTypeOption(BrushEngineType.SPARKLE_STAR, "Trazo Destellos"),
    StrokeTypeOption(BrushEngineType.FOLIAGE_LEAF, "Trazo de Hojas"),
    StrokeTypeOption(BrushEngineType.HALFTONE_DOT, "Trazo Semitono"),
    StrokeTypeOption(BrushEngineType.PIXEL_SQUARE, "Trazo Píxel")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StrokeTypeSheet(
    uiState: StudioUiState,
    forEraser: Boolean = uiState.activeTool == StudioTool.ERASER,
    onSelectStrokeType: (BrushEngineType, String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currentEngine = if (forEraser) uiState.activeEraserBrush.engineType else uiState.activeBrush.engineType

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (forEraser) "Tipos de trazo (Borrador)" else "Tipos de trazo",
                style = MaterialTheme.typography.headlineSmall
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 140.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(strokeTypeOptions, key = { it.engineType.name }) { opt ->
                    val selected = currentEngine == opt.engineType
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectStrokeType(opt.engineType, opt.title)
                                onDismiss()
                            }
                            .testTag("stroke_option_${opt.engineType.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = opt.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            EngineStrokePreview(
                                engineType = opt.engineType,
                                defaultSize = 18f,
                                tint = if (opt.engineType == BrushEngineType.OUTLINE_STROKE && !forEraser) {
                                    uiState.activeColor
                                } else if (selected) {
                                    Color(0xFF38BDF8)
                                } else {
                                    Color(0xFFCBD5E1)
                                },
                                outlineColor = uiState.outlineColor,
                                outlineWidthRatio = uiState.outlineWidthRatio,
                                modifier = Modifier.width(74.dp).height(24.dp)
                            )
                            if (selected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Seleccionado",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EngineStrokePreview(
    engineType: BrushEngineType,
    defaultSize: Float,
    tint: Color,
    outlineColor: Color = Color.Black,
    outlineWidthRatio: Float = 0.28f,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val basePath = Path().apply {
            moveTo(4f, h * 0.72f)
            cubicTo(w * 0.35f, 2f, w * 0.65f, h - 2f, w - 4f, h * 0.3f)
        }
        val baseW = (defaultSize * 0.24f).coerceIn(2.6f, 8.5f)
        when (engineType) {
            BrushEngineType.HAIR_TAPERED -> {
                val samples = 44
                for (i in 0..samples) {
                    val t = i / samples.toFloat()
                    val omt = 1f - t
                    val x = omt * omt * omt * 4f +
                        3f * omt * omt * t * (w * 0.35f) +
                        3f * omt * t * t * (w * 0.65f) +
                        t * t * t * (w - 4f)
                    val y = omt * omt * omt * (h * 0.72f) +
                        3f * omt * omt * t * 2f +
                        3f * omt * t * t * (h - 2f) +
                        t * t * t * (h * 0.3f)
                    val tipT = 0.26f
                    val factor = when {
                        t < tipT -> {
                            val u = (t / tipT).coerceIn(0f, 1f)
                            u * u * u * (3f - 2f * u)
                        }
                        t > 1f - tipT -> {
                            val u = ((1f - t) / tipT).coerceIn(0f, 1f)
                            u * u * u * (3f - 2f * u)
                        }
                        else -> 1f
                    }
                    val r = ((baseW * 0.16f) * factor).coerceAtLeast(0.16f)
                    drawCircle(color = tint, radius = r, center = Offset(x, y))
                }
            }
            BrushEngineType.DASHED_TECHNICAL, BrushEngineType.STITCH_DASH -> {
                drawPath(
                    path = basePath,
                    color = tint,
                    style = Stroke(
                        width = baseW,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                    )
                )
            }
            BrushEngineType.DOTTED_CHAIN -> {
                drawPath(
                    path = basePath,
                    color = tint,
                    style = Stroke(
                        width = baseW * 1.1f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 11f), 0f)
                    )
                )
            }
            BrushEngineType.DOUBLE_LINE -> {
                val upper = Path().apply {
                    moveTo(4f, h * 0.56f)
                    cubicTo(w * 0.35f, -2f, w * 0.65f, h - 7f, w - 4f, h * 0.16f)
                }
                val lower = Path().apply {
                    moveTo(4f, h * 0.86f)
                    cubicTo(w * 0.35f, 7f, w * 0.65f, h + 3f, w - 4f, h * 0.46f)
                }
                drawPath(upper, tint, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
                drawPath(lower, tint, style = Stroke(width = 2.2f, cap = StrokeCap.Round))
            }
            BrushEngineType.FLAT_BRUSH, BrushEngineType.OIL_BRISTLE, BrushEngineType.DRY_BRUSH -> {
                for (i in -1..1) {
                    val shift = i * 3.2f
                    val p = Path().apply {
                        moveTo(4f, h * 0.72f + shift)
                        cubicTo(w * 0.35f, 2f + shift, w * 0.65f, h - 2f + shift, w - 4f, h * 0.3f + shift)
                    }
                    drawPath(p, tint.copy(alpha = if (i == 0) 1f else 0.6f), style = Stroke(width = 2.1f, cap = StrokeCap.Round))
                }
            }
            BrushEngineType.FAN_BRUSH -> {
                for (i in -2..2) {
                    val shift = i * 2.4f
                    val p = Path().apply {
                        moveTo(4f, h * 0.72f)
                        cubicTo(w * 0.35f, 2f + shift, w * 0.65f, h - 2f + shift, w - 4f, h * 0.3f + shift * 1.2f)
                    }
                    drawPath(p, tint.copy(alpha = 0.65f), style = Stroke(width = 1.5f, cap = StrokeCap.Round))
                }
            }
            BrushEngineType.NEON_GLOW -> {
                drawPath(basePath, tint.copy(alpha = 0.4f), style = Stroke(width = baseW * 2.2f, cap = StrokeCap.Round))
                drawPath(basePath, Color.White, style = Stroke(width = (baseW * 0.7f).coerceAtLeast(2f), cap = StrokeCap.Round))
            }
            BrushEngineType.OUTLINE_STROKE -> {
                val innerW = baseW.coerceAtLeast(4f)
                val borderW = (innerW * outlineWidthRatio.coerceIn(0.08f, 0.80f)).coerceAtLeast(1.8f)
                val outerW = innerW + 2f * borderW
                if (outlineColor.luminance() < 0.14f) {
                    drawPath(
                        basePath,
                        Color.White.copy(alpha = 0.28f),
                        style = Stroke(width = outerW + 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                drawPath(
                    basePath,
                    outlineColor,
                    style = Stroke(width = outerW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    basePath,
                    tint,
                    style = Stroke(width = innerW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
            BrushEngineType.RAINBOW_CHROMATIC -> {
                drawPath(
                    path = basePath,
                    brush = Brush.horizontalGradient(
                        listOf(Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF22C55E), Color(0xFF38BDF8), Color(0xFFA855F7))
                    ),
                    style = Stroke(width = baseW * 1.25f, cap = StrokeCap.Round)
                )
            }
            BrushEngineType.BOKEH_CIRCLE, BrushEngineType.HALFTONE_DOT -> {
                for (i in 0..4) {
                    val x = 10f + i * ((w - 20f) / 4f)
                    val y = h * (if (i % 2 == 0) 0.65f else 0.32f)
                    drawCircle(tint.copy(alpha = 0.35f), radius = 5f, center = Offset(x, y))
                    drawCircle(tint, radius = 5f, center = Offset(x, y), style = Stroke(width = 1.6f))
                }
            }
            BrushEngineType.SPARKLE_STAR, BrushEngineType.FOLIAGE_LEAF, BrushEngineType.PARTICLE_SPRAY -> {
                for (i in 0..5) {
                    val x = 8f + i * ((w - 16f) / 5f)
                    val y = h * (if (i % 2 == 0) 0.62f else 0.35f)
                    drawCircle(tint, radius = if (i % 2 == 0) 3.4f else 2.2f, center = Offset(x, y))
                }
            }
            BrushEngineType.PIXEL_SQUARE -> {
                for (i in 0..5) {
                    val x = 6f + i * ((w - 16f) / 5f)
                    val y = h * 0.5f - (if (i % 2 == 0) 2f else 7f)
                    drawRect(tint, topLeft = Offset(x, y), size = Size(7f, 7f))
                }
            }
            BrushEngineType.SOFT_AIRBRUSH -> {
                drawPath(
                    path = basePath,
                    color = tint.copy(alpha = 0.22f),
                    style = Stroke(width = baseW * 2.1f, cap = StrokeCap.Round)
                )
                drawPath(
                    path = basePath,
                    color = tint.copy(alpha = 0.45f),
                    style = Stroke(width = baseW * 1.15f, cap = StrokeCap.Round)
                )
            }
            else -> {
                drawPath(
                    path = basePath,
                    color = tint.copy(
                        alpha = if (engineType == BrushEngineType.WATERCOLOR) 0.55f else 1f
                    ),
                    style = Stroke(width = baseW, cap = StrokeCap.Round)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorWheelSheet(
    activeColor: Color,
    recentColors: List<Color>,
    customPalettes: List<CustomColorPalette>,
    onSelectColor: (Color) -> Unit,
    onCreateCustomPalette: (name: String, includeActiveColor: Boolean) -> String,
    onRenameCustomPalette: (paletteId: String, newName: String) -> Unit,
    onDeleteCustomPalette: (paletteId: String) -> Unit,
    onAddColorToCustomPalette: (paletteId: String, color: Color) -> Unit,
    onRemoveColorFromCustomPalette: (paletteId: String, colorArgb: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hsv = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(activeColor.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var sat by remember { mutableFloatStateOf(hsv[1]) }
    var value by remember { mutableFloatStateOf(hsv[2]) }
    var selectedPresetIndex by remember { mutableIntStateOf(0) }
    var selectedCustomPaletteId by remember { mutableStateOf<String?>(null) }
    var editingPaletteSwatches by remember { mutableStateOf(false) }
    var showCreatePaletteDialog by remember { mutableStateOf(false) }
    var renamePaletteTarget by remember { mutableStateOf<CustomColorPalette?>(null) }
    var deletePaletteTarget by remember { mutableStateOf<CustomColorPalette?>(null) }

    LaunchedEffect(customPalettes) {
        if (selectedCustomPaletteId != null && customPalettes.none { it.id == selectedCustomPaletteId }) {
            selectedCustomPaletteId = null
            editingPaletteSwatches = false
        }
    }

    val currentColor = Color.hsv(hue.coerceIn(0f, 360f), sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    val hexString = remember(currentColor) {
        String.format("#%06X", 0xFFFFFF and currentColor.toArgb())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Rueda Cromática y Paletas", style = MaterialTheme.typography.headlineSmall)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(hexString, style = MaterialTheme.typography.labelSmall)
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(currentColor)
                            .border(2.dp, Color.White, CircleShape)
                    )
                }
            }

            // Interactive HSV Wheel (Hue Ring + SV Square) scaled to available width
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                val wheelSize = minOf(maxWidth - 16.dp, 248.dp).coerceAtLeast(164.dp)
                HsvWheelControl(
                    hue = hue,
                    sat = sat,
                    value = value,
                    onHueChange = {
                        hue = it
                        onSelectColor(Color.hsv(hue, sat, value))
                    },
                    onSvChange = { s, v ->
                        sat = s
                        value = v
                        onSelectColor(Color.hsv(hue, sat, value))
                    },
                    modifier = Modifier.size(wheelSize)
                )
            }

            // Fine HSB Sliders
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Matiz (${hue.roundToInt()}°)", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = hue,
                    onValueChange = {
                        hue = it
                        onSelectColor(Color.hsv(hue, sat, value))
                    },
                    valueRange = 0f..360f
                )
                Text("Saturación (${(sat * 100).roundToInt()}%)", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = sat,
                    onValueChange = {
                        sat = it
                        onSelectColor(Color.hsv(hue, sat, value))
                    },
                    valueRange = 0f..1f
                )
                Text("Brillo (${(value * 100).roundToInt()}%)", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = value,
                    onValueChange = {
                        value = it
                        onSelectColor(Color.hsv(hue, sat, value))
                    },
                    valueRange = 0f..1f
                )
            }

            // Recent colors
            Text("Colores recientes", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                recentColors.forEach { color ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                width = if (color == activeColor) 2.5.dp else 1.dp,
                                color = if (color == activeColor) Color.White else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable {
                                val arr = FloatArray(3)
                                android.graphics.Color.colorToHSV(color.toArgb(), arr)
                                hue = arr[0]; sat = arr[1]; value = arr[2]
                                onSelectColor(color)
                            }
                    )
                }
            }

            // Curated & Custom palettes header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Paletas", style = MaterialTheme.typography.titleSmall)
                FilledTonalButton(
                    onClick = { showCreatePaletteDialog = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("btn_add_custom_palette")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Nueva paleta", style = MaterialTheme.typography.labelSmall)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                customPalettes.forEach { custom ->
                    FilterChip(
                        selected = selectedCustomPaletteId == custom.id,
                        onClick = {
                            selectedCustomPaletteId = custom.id
                            editingPaletteSwatches = false
                        },
                        label = { Text(custom.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("chip_custom_palette_${custom.id}")
                    )
                }
                StudioPalettes.presets.forEachIndexed { i, p ->
                    FilterChip(
                        selected = selectedCustomPaletteId == null && selectedPresetIndex == i,
                        onClick = {
                            selectedCustomPaletteId = null
                            selectedPresetIndex = i
                            editingPaletteSwatches = false
                        },
                        label = { Text(p.name) }
                    )
                }
            }

            val activeCustomPalette = selectedCustomPaletteId?.let { id ->
                customPalettes.firstOrNull { it.id == id }
            }
            if (activeCustomPalette != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${activeCustomPalette.name} (${activeCustomPalette.colorsArgb.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (activeCustomPalette.colorsArgb.isNotEmpty()) {
                                    TextButton(
                                        onClick = { editingPaletteSwatches = !editingPaletteSwatches },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("btn_edit_palette_swatches")
                                    ) {
                                        Text(
                                            text = if (editingPaletteSwatches) "Listo" else "Quitar",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { renamePaletteTarget = activeCustomPalette },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("btn_rename_custom_palette")
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = "Renombrar paleta",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { deletePaletteTarget = activeCustomPalette },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("btn_delete_custom_palette")
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Eliminar paleta",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(38.dp)
                                    .clickable {
                                        onAddColorToCustomPalette(activeCustomPalette.id, currentColor)
                                    }
                                    .testTag("btn_add_color_to_palette")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = "Agregar color actual a la paleta",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (activeCustomPalette.colorsArgb.isEmpty()) {
                                Text(
                                    text = "Toca + para guardar el color actual",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                activeCustomPalette.colorsArgb.forEach { argb ->
                                    val color = Color(argb)
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(color)
                                            .border(
                                                width = if (color == activeColor) 2.dp else 1.dp,
                                                color = if (color == activeColor) Color.White else MaterialTheme.colorScheme.outline,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                if (editingPaletteSwatches) {
                                                    onRemoveColorFromCustomPalette(activeCustomPalette.id, argb)
                                                } else {
                                                    val arr = FloatArray(3)
                                                    android.graphics.Color.colorToHSV(argb, arr)
                                                    hue = arr[0]; sat = arr[1]; value = arr[2]
                                                    onSelectColor(color)
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (editingPaletteSwatches) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xBB000000)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Quitar color",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        } else if (color == activeColor) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val palette = StudioPalettes.presets[selectedPresetIndex.coerceIn(0, StudioPalettes.presets.lastIndex)]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    palette.colors.forEach { color ->
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(color)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                .clickable {
                                    val arr = FloatArray(3)
                                    android.graphics.Color.colorToHSV(color.toArgb(), arr)
                                    hue = arr[0]; sat = arr[1]; value = arr[2]
                                    onSelectColor(color)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (color == activeColor) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePaletteDialog) {
        var paletteName by remember { mutableStateOf("Mi paleta ${customPalettes.size + 1}") }
        var includeCurrent by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showCreatePaletteDialog = false },
            title = { Text("Nueva paleta personalizada") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = paletteName,
                        onValueChange = { paletteName = it },
                        label = { Text("Nombre de la paleta") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_custom_palette_name")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Incluir color actual", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = includeCurrent,
                            onCheckedChange = { includeCurrent = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val createdId = onCreateCustomPalette(paletteName, includeCurrent)
                        selectedCustomPaletteId = createdId
                        editingPaletteSwatches = false
                        showCreatePaletteDialog = false
                    },
                    enabled = paletteName.trim().isNotEmpty(),
                    modifier = Modifier.testTag("btn_confirm_create_palette")
                ) {
                    Text("Crear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePaletteDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    renamePaletteTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renamePaletteTarget = null },
            title = { Text("Renombrar paleta") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameCustomPalette(target.id, newName)
                        renamePaletteTarget = null
                    },
                    enabled = newName.trim().isNotEmpty()
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamePaletteTarget = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    deletePaletteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deletePaletteTarget = null },
            title = { Text("Eliminar paleta") },
            text = { Text("¿Eliminar \"${target.name}\" y sus ${target.colorsArgb.size} colores guardados?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCustomPalette(target.id)
                        deletePaletteTarget = null
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletePaletteTarget = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun HsvWheelControl(
    hue: Float,
    sat: Float,
    value: Float,
    onHueChange: (Float) -> Unit,
    onSvChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var draggingRing by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val outerR = minOf(cx, cy)
                    val innerR = outerR * 0.74f
                    val dist = hypot(offset.x - cx, offset.y - cy)
                    if (dist >= innerR) {
                        var angle = Math.toDegrees(atan2((offset.y - cy).toDouble(), (offset.x - cx).toDouble())).toFloat()
                        if (angle < 0f) angle += 360f
                        onHueChange(angle)
                    } else {
                        val halfBox = innerR * 0.66f
                        val s = ((offset.x - (cx - halfBox)) / (halfBox * 2f)).coerceIn(0f, 1f)
                        val v = 1f - ((offset.y - (cy - halfBox)) / (halfBox * 2f)).coerceIn(0f, 1f)
                        onSvChange(s, v)
                    }
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val innerR = minOf(cx, cy) * 0.74f
                        draggingRing = hypot(offset.x - cx, offset.y - cy) >= innerR
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val pos = change.position
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val innerR = minOf(cx, cy) * 0.74f
                        if (draggingRing) {
                            var angle = Math.toDegrees(atan2((pos.y - cy).toDouble(), (pos.x - cx).toDouble())).toFloat()
                            if (angle < 0f) angle += 360f
                            onHueChange(angle)
                        } else {
                            val halfBox = innerR * 0.66f
                            val s = ((pos.x - (cx - halfBox)) / (halfBox * 2f)).coerceIn(0f, 1f)
                            val v = 1f - ((pos.y - (cy - halfBox)) / (halfBox * 2f)).coerceIn(0f, 1f)
                            onSvChange(s, v)
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerR = minOf(cx, cy)
            val innerR = outerR * 0.74f
            val ringWidth = outerR - innerR
            val midR = (outerR + innerR) / 2f

            val hueColors = listOf(
                Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
            )
            drawCircle(
                brush = Brush.sweepGradient(hueColors, Offset(cx, cy)),
                radius = midR,
                center = Offset(cx, cy),
                style = Stroke(width = ringWidth)
            )

            // Hue indicator dot
            val hRad = hue * (PI / 180.0)
            val hx = cx + (midR * cos(hRad)).toFloat()
            val hy = cy + (midR * sin(hRad)).toFloat()
            drawCircle(color = Color.White, radius = ringWidth * 0.36f, center = Offset(hx, hy), style = Stroke(width = 3f))

            // SV Square inside ring
            val halfBox = innerR * 0.66f
            val left = cx - halfBox
            val top = cy - halfBox
            val boxSize = halfBox * 2f
            val pureHue = Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f)

            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.White, pureHue),
                    startX = left,
                    endX = left + boxSize
                ),
                topLeft = Offset(left, top),
                size = Size(boxSize, boxSize)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startY = top,
                    endY = top + boxSize
                ),
                topLeft = Offset(left, top),
                size = Size(boxSize, boxSize)
            )

            val svX = left + sat * boxSize
            val svY = top + (1f - value) * boxSize
            drawCircle(color = Color.White, radius = 9f, center = Offset(svX, svY), style = Stroke(width = 3f))
            drawCircle(color = Color.Black, radius = 11f, center = Offset(svX, svY), style = Stroke(width = 1.5f))
        }
    }
}
