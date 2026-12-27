package com.example.ui.gallery

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CanvasBackgroundStyle
import com.example.model.CanvasPreset
import com.example.model.CanvasPresets
import com.example.model.CanvasUnit
import com.example.model.CustomCanvasPreset
import com.example.ui.theme.resolveScreenLayoutProfile

@Composable
private fun PaperAspectIcon(
    width: Float,
    height: Float,
    accentColor: Color,
    boxSize: Int = 34
) {
    val safeW = width.coerceAtLeast(0.01f)
    val safeH = height.coerceAtLeast(0.01f)
    val maxSide = maxOf(safeW, safeH)
    val minVisual = 10f
    val maxVisual = (boxSize - 6).toFloat()
    val rectW = ((safeW / maxSide) * maxVisual).coerceIn(minVisual, maxVisual)
    val rectH = ((safeH / maxSide) * maxVisual).coerceIn(minVisual, maxVisual)

    Box(
        modifier = Modifier.size(boxSize.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = rectW.dp, height = rectH.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(accentColor.copy(alpha = 0.18f))
                .border(1.2.dp, accentColor, RoundedCornerShape(3.dp))
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewCanvasBottomSheet(
    customPresets: List<CustomCanvasPreset>,
    initialPreset: CanvasPreset? = null,
    initialCustomPreset: CustomCanvasPreset? = null,
    onDismiss: () -> Unit,
    onRequestAddCustomPreset: (widthValue: Float, heightValue: Float, unit: CanvasUnit) -> Unit,
    onRequestEditCustomPreset: (CustomCanvasPreset) -> Unit,
    onRequestDeleteCustomPreset: (CustomCanvasPreset) -> Unit,
    onCreate: (
        title: String,
        width: Int,
        height: Int,
        bg: CanvasBackgroundStyle,
        requestedWidthPx: Int,
        requestedHeightPx: Int
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val defaultPreset = initialPreset ?: CanvasPresets.items.find { it.id == "a4" } ?: CanvasPresets.items.first()

    val startUnit = initialCustomPreset?.unit ?: defaultPreset.defaultUnit
    val startSelectionId = initialCustomPreset?.let { "custom_${it.id}" } ?: defaultPreset.id
    val startWidthText = initialCustomPreset?.let { it.unit.formatValue(it.widthValue) }
        ?: startUnit.formatFromMillimeters(defaultPreset.widthMm)
    val startHeightText = initialCustomPreset?.let { it.unit.formatValue(it.heightValue) }
        ?: startUnit.formatFromMillimeters(defaultPreset.heightMm)

    var title by remember(startSelectionId) {
        mutableStateOf(
            initialCustomPreset?.name ?: initialPreset?.title ?: "Mi ilustración"
        )
    }
    var selectedUnit by remember { mutableStateOf(startUnit) }
    var selectedPresetId by remember { mutableStateOf(startSelectionId) }
    var customWidth by remember { mutableStateOf(startWidthText) }
    var customHeight by remember { mutableStateOf(startHeightText) }
    var selectedBg by remember { mutableStateOf(CanvasBackgroundStyle.WHITE) }

    val activeStandardPreset = remember(selectedPresetId) {
        CanvasPresets.items.find { it.id == selectedPresetId }
    }
    val activeCustomPreset = remember(selectedPresetId, customPresets) {
        if (selectedPresetId.startsWith("custom_")) {
            val id = selectedPresetId.removePrefix("custom_")
            customPresets.find { it.id == id }
        } else {
            null
        }
    }

    val currentNumericW = remember(activeStandardPreset, activeCustomPreset, customWidth, selectedUnit) {
        when {
            activeStandardPreset != null -> selectedUnit.fromMillimeters(activeStandardPreset.widthMm)
            activeCustomPreset != null -> activeCustomPreset.unit.convertValue(activeCustomPreset.widthValue, selectedUnit)
            else -> CanvasUnit.parseDecimal(customWidth)?.takeIf { it > 0f } ?: selectedUnit.fromMillimeters(210f)
        }
    }
    val currentNumericH = remember(activeStandardPreset, activeCustomPreset, customHeight, selectedUnit) {
        when {
            activeStandardPreset != null -> selectedUnit.fromMillimeters(activeStandardPreset.heightMm)
            activeCustomPreset != null -> activeCustomPreset.unit.convertValue(activeCustomPreset.heightValue, selectedUnit)
            else -> CanvasUnit.parseDecimal(customHeight)?.takeIf { it > 0f } ?: selectedUnit.fromMillimeters(297f)
        }
    }

    val resolvedPixels = remember(activeStandardPreset, activeCustomPreset, currentNumericW, currentNumericH, selectedUnit) {
        when {
            activeStandardPreset != null -> activeStandardPreset.width to activeStandardPreset.height
            activeCustomPreset != null -> activeCustomPreset.resolvedPixels
            else -> selectedUnit.fitToCanvasPixels(currentNumericW, currentNumericH)
        }
    }
    val resolvedWidthPx = resolvedPixels.first
    val resolvedHeightPx = resolvedPixels.second
    val rawExportPixels = remember(activeStandardPreset, activeCustomPreset, currentNumericW, currentNumericH, selectedUnit) {
        val rawW = when {
            activeStandardPreset != null -> CanvasUnit.MILLIMETERS.toRawPixels(activeStandardPreset.widthMm)
            activeCustomPreset != null -> activeCustomPreset.unit.toRawPixels(activeCustomPreset.widthValue)
            else -> selectedUnit.toRawPixels(currentNumericW)
        }
        val rawH = when {
            activeStandardPreset != null -> CanvasUnit.MILLIMETERS.toRawPixels(activeStandardPreset.heightMm)
            activeCustomPreset != null -> activeCustomPreset.unit.toRawPixels(activeCustomPreset.heightValue)
            else -> selectedUnit.toRawPixels(currentNumericH)
        }
        val pxW = kotlin.math.round(rawW).toInt().coerceAtLeast(CanvasUnit.MIN_CANVAS_PX)
        val pxH = kotlin.math.round(rawH).toInt().coerceAtLeast(CanvasUnit.MIN_CANVAS_PX)
        pxW to pxH
    }
    val rawExportWidthPx = rawExportPixels.first
    val rawExportHeightPx = rawExportPixels.second
    val isProportionallyScaled = remember(rawExportWidthPx, rawExportHeightPx) {
        maxOf(rawExportWidthPx, rawExportHeightPx) > CanvasUnit.MAX_CANVAS_PX + 1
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Nuevo lienzo",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Título de la obra") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_canvas_title")
            )

            Text(
                text = "Unidad de medida",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                CanvasUnit.entries.forEach { unit ->
                    FilterChip(
                        selected = selectedUnit == unit,
                        onClick = {
                            if (selectedUnit != unit) {
                                val nextW = when {
                                    activeStandardPreset != null -> unit.formatFromMillimeters(activeStandardPreset.widthMm)
                                    activeCustomPreset != null -> unit.formatValue(
                                        activeCustomPreset.unit.convertValue(activeCustomPreset.widthValue, unit)
                                    )
                                    else -> unit.formatValue(selectedUnit.convertValue(currentNumericW, unit))
                                }
                                val nextH = when {
                                    activeStandardPreset != null -> unit.formatFromMillimeters(activeStandardPreset.heightMm)
                                    activeCustomPreset != null -> unit.formatValue(
                                        activeCustomPreset.unit.convertValue(activeCustomPreset.heightValue, unit)
                                    )
                                    else -> unit.formatValue(selectedUnit.convertValue(currentNumericH, unit))
                                }
                                selectedUnit = unit
                                customWidth = nextW
                                customHeight = nextH
                            }
                        },
                        label = {
                            Text(
                                text = "${unit.label} (${unit.symbol})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("chip_unit_${unit.symbol}")
                    )
                }
            }

            // Custom saved presets inside sheet
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Medidas personalizadas",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = {
                        onRequestAddCustomPreset(currentNumericW, currentNumericH, selectedUnit)
                    },
                    modifier = Modifier.testTag("btn_sheet_new_custom_preset")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Nueva")
                }
            }

            if (customPresets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    customPresets.forEach { preset ->
                        val active = selectedPresetId == "custom_${preset.id}"
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPresetId = "custom_${preset.id}"
                                    selectedUnit = preset.unit
                                    customWidth = preset.unit.formatValue(preset.widthValue)
                                    customHeight = preset.unit.formatValue(preset.heightValue)
                                }
                                .testTag("custom_preset_${preset.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PaperAspectIcon(
                                    width = preset.widthValue,
                                    height = preset.heightValue,
                                    accentColor = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                                    boxSize = 26
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val (pw, ph) = preset.resolvedPixels
                                    Text(
                                        text = "${preset.displayDimensions()} · $pw × $ph px",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onRequestEditCustomPreset(preset) },
                                    modifier = Modifier.testTag("btn_edit_preset_${preset.id}")
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = "Modificar ${preset.name}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onRequestDeleteCustomPreset(preset) },
                                    modifier = Modifier.testTag("btn_delete_preset_${preset.id}")
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Eliminar ${preset.name}",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "Plantillas estándar",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val cols = resolveScreenLayoutProfile(maxWidth, maxHeight).templateGridColumns
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CanvasPresets.items.chunked(cols).forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowPresets.forEach { preset ->
                                val active = selectedPresetId == preset.id
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            selectedPresetId = preset.id
                                            customWidth = selectedUnit.formatFromMillimeters(preset.widthMm)
                                            customHeight = selectedUnit.formatFromMillimeters(preset.heightMm)
                                        }
                                        .testTag("preset_${preset.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        PaperAspectIcon(
                                            width = preset.widthMm,
                                            height = preset.heightMm,
                                            accentColor = MaterialTheme.colorScheme.primary,
                                            boxSize = 26
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = preset.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = selectedUnit.formatPhysicalDimensions(preset.widthMm, preset.heightMm),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            repeat(cols - rowPresets.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = customWidth,
                    onValueChange = {
                        selectedPresetId = "manual"
                        customWidth = filterMeasureInput(it, selectedUnit)
                    },
                    label = { Text("Ancho (${selectedUnit.symbol})") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (selectedUnit == CanvasUnit.PIXELS) KeyboardType.Number else KeyboardType.Decimal
                    ),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_canvas_width")
                )
                IconButton(
                    onClick = {
                        val oldW = customWidth
                        customWidth = customHeight
                        customHeight = oldW
                        selectedPresetId = "manual"
                    },
                    modifier = Modifier.testTag("btn_swap_canvas_orientation")
                ) {
                    Icon(
                        Icons.Default.SwapHoriz,
                        contentDescription = "Intercambiar ancho y alto",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = customHeight,
                    onValueChange = {
                        selectedPresetId = "manual"
                        customHeight = filterMeasureInput(it, selectedUnit)
                    },
                    label = { Text("Alto (${selectedUnit.symbol})") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (selectedUnit == CanvasUnit.PIXELS) KeyboardType.Number else KeyboardType.Decimal
                    ),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_canvas_height")
                )
            }

            OutlinedButton(
                onClick = {
                    onRequestAddCustomPreset(currentNumericW, currentNumericH, selectedUnit)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("btn_save_current_as_preset")
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Guardar medida actual")
            }

            if (selectedUnit != CanvasUnit.PIXELS || isProportionallyScaled) {
                val rawLongest = maxOf(rawExportWidthPx, rawExportHeightPx)
                val uhdNote = if (rawLongest > 3840) " · 4K: $rawLongest px" else ""
                val scaleNote = if (isProportionallyScaled) " · escala proporcional$uhdNote" else ""
                Text(
                    text = "Equivalencia en lienzo: $resolvedWidthPx × $resolvedHeightPx px$scaleNote",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = "Fondo del lienzo",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CanvasBackgroundStyle.entries.forEach { bg ->
                    FilterChip(
                        selected = selectedBg == bg,
                        onClick = { selectedBg = bg },
                        leadingIcon = {
                            if (bg == CanvasBackgroundStyle.WHITE) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                ) {
                                    Row(Modifier.fillMaxSize()) {
                                        Column(Modifier.weight(1f).fillMaxSize()) {
                                            Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFFE2E6F0)))
                                            Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF94A3B8)))
                                        }
                                        Column(Modifier.weight(1f).fillMaxSize()) {
                                            Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF94A3B8)))
                                            Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFFE2E6F0)))
                                        }
                                    }
                                }
                            }
                        },
                        label = { Text(bg.label, maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chip_bg_${bg.name.lowercase()}")
                    )
                }
            }

            Button(
                onClick = {
                    onCreate(
                        title,
                        resolvedWidthPx,
                        resolvedHeightPx,
                        selectedBg,
                        rawExportWidthPx,
                        rawExportHeightPx
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("btn_confirm_create_canvas")
            ) {
                Text("Abrir estudio de dibujo")
            }
        }
    }
}

@Composable
fun CustomPresetDialog(
    existing: CustomCanvasPreset?,
    initialWidth: Float,
    initialHeight: Float,
    initialUnit: CanvasUnit,
    onDismiss: () -> Unit,
    onSave: (name: String, widthValue: Float, heightValue: Float, unit: CanvasUnit) -> Unit
) {
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var unit by remember(existing) { mutableStateOf(existing?.unit ?: initialUnit) }
    var widthText by remember(existing) {
        mutableStateOf((existing?.unit ?: initialUnit).formatValue(existing?.widthValue ?: initialWidth))
    }
    var heightText by remember(existing) {
        mutableStateOf((existing?.unit ?: initialUnit).formatValue(existing?.heightValue ?: initialHeight))
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val parsedW = CanvasUnit.parseDecimal(widthText)?.takeIf { it > 0f }
    val parsedH = CanvasUnit.parseDecimal(heightText)?.takeIf { it > 0f }
    val previewPixels = if (parsedW != null && parsedH != null) {
        unit.fitToCanvasPixels(parsedW, parsedH)
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (existing == null) "Nueva medida personalizada" else "Editar medida personalizada")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMessage = null
                    },
                    label = { Text("Nombre de la mesa") },
                    placeholder = { Text("Ej: Lona 1 × 2 m") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_custom_preset_name")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    CanvasUnit.entries.forEach { option ->
                        FilterChip(
                            selected = unit == option,
                            onClick = {
                                if (unit != option) {
                                    val w = CanvasUnit.parseDecimal(widthText)
                                    val h = CanvasUnit.parseDecimal(heightText)
                                    if (w != null && w > 0f) {
                                        widthText = option.formatValue(unit.convertValue(w, option))
                                    }
                                    if (h != null && h > 0f) {
                                        heightText = option.formatValue(unit.convertValue(h, option))
                                    }
                                    unit = option
                                }
                            },
                            label = { Text(option.symbol) },
                            modifier = Modifier.testTag("dialog_chip_unit_${option.symbol}")
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = widthText,
                        onValueChange = {
                            widthText = filterMeasureInput(it, unit)
                            errorMessage = null
                        },
                        label = { Text("Ancho (${unit.symbol})") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (unit == CanvasUnit.PIXELS) KeyboardType.Number else KeyboardType.Decimal
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_custom_preset_width")
                    )
                    IconButton(
                        onClick = {
                            val tmp = widthText
                            widthText = heightText
                            heightText = tmp
                        },
                        modifier = Modifier.testTag("btn_dialog_swap_orientation")
                    ) {
                        Icon(
                            Icons.Default.SwapHoriz,
                            contentDescription = "Intercambiar ancho y alto",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(
                        value = heightText,
                        onValueChange = {
                            heightText = filterMeasureInput(it, unit)
                            errorMessage = null
                        },
                        label = { Text("Alto (${unit.symbol})") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (unit == CanvasUnit.PIXELS) KeyboardType.Number else KeyboardType.Decimal
                        ),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_custom_preset_height")
                    )
                }

                if (previewPixels != null) {
                    val (pw, ph) = previewPixels
                    Text(
                        text = "Resolución de lienzo: $pw × $ph px",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val cleanName = name.trim()
                    val w = CanvasUnit.parseDecimal(widthText)
                    val h = CanvasUnit.parseDecimal(heightText)
                    when {
                        cleanName.isEmpty() -> errorMessage = "Escribe un nombre para la medida"
                        w == null || w <= 0f || h == null || h <= 0f ->
                            errorMessage = "Ingresa un ancho y alto válidos mayores a 0"
                        else -> onSave(cleanName, w, h, unit)
                    }
                },
                modifier = Modifier.testTag("btn_save_custom_preset")
            ) {
                Text(if (existing == null) "Guardar" else "Actualizar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun DeletePresetConfirmDialog(
    preset: CustomCanvasPreset,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Eliminar medida") },
        text = {
            Text("¿Deseas eliminar \"${preset.name}\" (${preset.displayDimensions()})?")
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("btn_confirm_delete_preset")
            ) {
                Text("Eliminar", color = MaterialTheme.colorScheme.secondary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

internal fun filterMeasureInput(raw: String, unit: CanvasUnit): String {
    if (unit == CanvasUnit.PIXELS) return raw.filter(Char::isDigit).take(4)
    val sb = StringBuilder()
    var hasDecimal = false
    for (ch in raw) {
        when {
            ch.isDigit() -> sb.append(ch)
            (ch == '.' || ch == ',') && !hasDecimal -> {
                if (sb.isEmpty()) sb.append('0')
                sb.append('.')
                hasDecimal = true
            }
        }
        if (sb.length >= 7) break
    }
    return sb.toString()
}
