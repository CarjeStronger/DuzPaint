package com.example.ui.studio

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Merge
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.engine.RulerState
import com.example.model.AppliedLayerFilter
import com.example.model.CanvasBackgroundStyle
import com.example.model.CanvasLayer
import com.example.model.ExportFormat
import com.example.model.FilterCategory
import com.example.model.FilterType
import com.example.model.FlipDirection
import com.example.model.JpegExportQuality
import com.example.model.LayerBlendMode
import com.example.model.LayerFolder
import com.example.model.RulerMode
import com.example.model.formatDrawingDuration
import com.example.viewmodel.StudioUiState
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.roundToInt

private sealed interface LayerSheetRow {
    val key: String

    data class FolderHeader(
        val folder: LayerFolder,
        val childCount: Int
    ) : LayerSheetRow {
        override val key: String = "folder_${folder.id}"
    }

    data class LayerEntry(
        val index: Int,
        val layer: CanvasLayer,
        val insideFolder: Boolean
    ) : LayerSheetRow {
        override val key: String = layer.id
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersSheet(
    uiState: StudioUiState,
    onSelectLayer: (Int) -> Unit,
    onAddLayer: (Boolean) -> Unit,
    onAddLayerToFolder: (String) -> Unit,
    onRenameLayer: (Int, String) -> Unit,
    onImportImageLayer: () -> Unit,
    onDuplicateLayer: (Int) -> Unit,
    onDeleteLayer: (Int) -> Unit,
    onMoveLayer: (Int, Int) -> Unit,
    onMoveLayerToFront: (Int) -> Unit,
    onMoveLayerToBack: (Int) -> Unit,
    onMergeDown: (Int) -> Unit,
    onMergeSelected: (Set<String>) -> Unit,
    onCreateFolder: (String, Set<String>) -> Unit,
    onSelectFolder: (String) -> Unit,
    onMoveFolder: (String) -> Unit,
    onToggleFolderExpanded: (String) -> Unit,
    onToggleFolderVisibility: (String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onSetFolderOpacity: (String, Float) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onAssignLayerToFolder: (Int, String?) -> Unit,
    onAssignSelectedToFolder: (Set<String>, String) -> Unit,
    onUngroupSelected: (Set<String>) -> Unit,
    onClearLayer: () -> Unit,
    onToggleVisibility: (Int) -> Unit,
    onOpacityChange: (Int, Float) -> Unit,
    onBlendModeChange: (Int, LayerBlendMode) -> Unit,
    onToggleAlphaLock: (Int) -> Unit,
    onToggleClipping: (Int) -> Unit,
    onToggleReference: (Int) -> Unit,
    onFlipLayer: (FlipDirection) -> Unit,
    onBackgroundChange: (CanvasBackgroundStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeLayer = uiState.activeLayer
    var blendDropdownOpen by remember { mutableStateOf(false) }
    var renameLayerIndex by remember { mutableStateOf<Int?>(null) }
    var renameFolderId by remember { mutableStateOf<String?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var groupMenuOpen by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedLayerIds by remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(uiState.layers) {
        val validIds = uiState.layers.map { it.id }.toSet()
        selectedLayerIds = selectedLayerIds.intersect(validIds)
        if (uiState.layers.size <= 1 && uiState.folders.isEmpty()) {
            selectionMode = false
            selectedLayerIds = emptySet()
        }
    }

    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val spacingPx = with(density) { 8.dp.toPx() }
    val fallbackItemHeightPx = with(density) { 64.dp.toPx() }
    var draggedLayerId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val currentLayers by rememberUpdatedState(uiState.layers)
    val currentOnMoveLayer by rememberUpdatedState(onMoveLayer)
    val currentOnSelectLayer by rememberUpdatedState(onSelectLayer)

    val rows = remember(uiState.layers, uiState.folders) {
        val result = mutableListOf<LayerSheetRow>()
        val folderMap = uiState.folders.associateBy { it.id }
        val countsByFolder = uiState.layers.groupingBy { it.folderId }.eachCount()

        // Empty folders displayed at the top so user sees newly created folders right away
        uiState.folders.forEach { folder ->
            if ((countsByFolder[folder.id] ?: 0) == 0) {
                result.add(LayerSheetRow.FolderHeader(folder, 0))
            }
        }

        val emittedFolders = mutableSetOf<String>()
        for (idx in uiState.layers.indices.reversed()) {
            val layer = uiState.layers[idx]
            val fId = layer.folderId
            val folder = fId?.let { folderMap[it] }
            if (folder != null) {
                if (emittedFolders.add(folder.id)) {
                    result.add(LayerSheetRow.FolderHeader(folder, countsByFolder[folder.id] ?: 0))
                    if (folder.isExpanded) {
                        for (cIdx in uiState.layers.indices.reversed()) {
                            val child = uiState.layers[cIdx]
                            if (child.folderId == folder.id) {
                                result.add(LayerSheetRow.LayerEntry(cIdx, child, insideFolder = true))
                            }
                        }
                    }
                }
            } else {
                result.add(LayerSheetRow.LayerEntry(idx, layer, insideFolder = false))
            }
        }
        result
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (uiState.folders.isEmpty()) "Capas (${uiState.layers.size})"
                    else "Capas (${uiState.layers.size}) · ${uiState.folders.size} carp.",
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onImportImageLayer, modifier = Modifier.testTag("btn_layer_import_image")) {
                    Icon(Icons.Default.Image, contentDescription = "Importar imagen como capa")
                }
                IconButton(
                    onClick = { showCreateFolderDialog = true },
                    modifier = Modifier.testTag("btn_new_folder")
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = "Nueva carpeta de capas")
                }
                FilledTonalButton(
                    onClick = { onAddLayer(false) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("btn_add_layer")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Nueva capa", maxLines = 1)
                }
            }

            // Active layer properties bar
            if (activeLayer != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                OutlinedButton(onClick = { blendDropdownOpen = true }) {
                                    Text("Fusión: ${activeLayer.blendMode.label}")
                                }
                                DropdownMenu(
                                    expanded = blendDropdownOpen,
                                    onDismissRequest = { blendDropdownOpen = false }
                                ) {
                                    LayerBlendMode.entries.forEach { mode ->
                                        DropdownMenuItem(
                                            text = { Text(mode.label) },
                                            onClick = {
                                                onBlendModeChange(uiState.activeLayerIndex, mode)
                                                blendDropdownOpen = false
                                            }
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Opacidad ${(activeLayer.opacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }

                        Slider(
                            value = activeLayer.opacity,
                            onValueChange = { onOpacityChange(uiState.activeLayerIndex, it) },
                            valueRange = 0f..1f
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = activeLayer.alphaLock,
                                onClick = { onToggleAlphaLock(uiState.activeLayerIndex) },
                                label = { Text("Bloqueo Alfa") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            )
                            FilterChip(
                                selected = activeLayer.isReference,
                                onClick = { onToggleReference(uiState.activeLayerIndex) },
                                label = { Text("Capa Ref") }
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            LayerActionMiniButton(
                                icon = Icons.Default.Edit,
                                label = "Nombre",
                                onClick = { renameLayerIndex = uiState.activeLayerIndex },
                                modifier = Modifier.testTag("btn_rename_layer")
                            )
                            LayerActionMiniButton(
                                icon = Icons.Default.ContentCopy,
                                label = "Duplicar",
                                onClick = { onDuplicateLayer(uiState.activeLayerIndex) }
                            )
                            LayerActionMiniButton(
                                icon = Icons.Default.Merge,
                                label = if (selectionMode) "Unir (${selectedLayerIds.size})" else "Unir",
                                enabled = selectionMode && selectedLayerIds.size >= 2,
                                onClick = {
                                    onMergeSelected(selectedLayerIds)
                                    selectedLayerIds = emptySet()
                                    selectionMode = false
                                },
                                modifier = Modifier.testTag("btn_merge_layers")
                            )
                            LayerActionMiniButton(
                                icon = Icons.Default.LayersClear,
                                label = "Limpiar",
                                onClick = onClearLayer
                            )
                            if (activeLayer.folderId != null) {
                                LayerActionMiniButton(
                                    icon = Icons.Default.RemoveCircleOutline,
                                    label = "Sacar",
                                    onClick = { onAssignLayerToFolder(uiState.activeLayerIndex, null) },
                                    modifier = Modifier.testTag("btn_active_layer_ungroup")
                                )
                            }
                            LayerActionMiniButton(
                                icon = Icons.Default.Delete,
                                label = "Borrar",
                                enabled = uiState.layers.size > 1,
                                onClick = { onDeleteLayer(uiState.activeLayerIndex) },
                                modifier = Modifier.testTag("btn_delete_active_layer")
                            )
                        }
                    }
                }
            }

            // Multi-layer selection bar linked directly to Merge & Folder Grouping
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectionMode,
                    enabled = uiState.layers.isNotEmpty(),
                    onClick = {
                        selectionMode = !selectionMode
                        selectedLayerIds = emptySet()
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (selectionMode) Icons.Default.Close else Icons.Default.Checklist,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (selectionMode) "Cancelar (${selectedLayerIds.size})" else "Seleccionar") },
                    modifier = Modifier.testTag("btn_select_layers")
                )

                if (selectionMode) {
                    FilledTonalButton(
                        onClick = {
                            onMergeSelected(selectedLayerIds)
                            selectedLayerIds = emptySet()
                            selectionMode = false
                        },
                        enabled = selectedLayerIds.size >= 2,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("btn_merge_selected")
                    ) {
                        Icon(Icons.Default.Merge, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Unir (${selectedLayerIds.size})")
                    }

                    Box {
                        FilledTonalButton(
                            onClick = {
                                if (uiState.folders.isEmpty()) {
                                    showCreateFolderDialog = true
                                } else {
                                    groupMenuOpen = true
                                }
                            },
                            enabled = selectedLayerIds.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("btn_group_folder")
                        ) {
                            Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Agrupar (${selectedLayerIds.size})")
                        }
                        DropdownMenu(
                            expanded = groupMenuOpen,
                            onDismissRequest = { groupMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("+ Crear carpeta nueva") },
                                leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                                onClick = {
                                    groupMenuOpen = false
                                    showCreateFolderDialog = true
                                }
                            )
                            uiState.folders.forEach { folder ->
                                DropdownMenuItem(
                                    text = { Text("Mover a: ${folder.name}") },
                                    leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                                    onClick = {
                                        groupMenuOpen = false
                                        onAssignSelectedToFolder(selectedLayerIds, folder.id)
                                        selectedLayerIds = emptySet()
                                        selectionMode = false
                                    }
                                )
                            }
                        }
                    }

                    val selectedInFoldersCount = uiState.layers.count { it.id in selectedLayerIds && it.folderId != null }
                    if (selectedInFoldersCount > 0) {
                        FilledTonalButton(
                            onClick = {
                                onUngroupSelected(selectedLayerIds)
                                selectedLayerIds = emptySet()
                                selectionMode = false
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("btn_ungroup_selected")
                        ) {
                            Icon(Icons.Default.RemoveCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sacar ($selectedInFoldersCount)")
                        }
                    }
                } else if (uiState.layers.size > 1) {
                    Text(
                        text = "Mantén presionada una capa para reordenar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Layer & Folder list top-to-bottom
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 140.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(rows, key = { it.key }) { rowItem ->
                    when (rowItem) {
                        is LayerSheetRow.FolderHeader -> {
                            val folder = rowItem.folder
                            val isSelectedFolder = uiState.selectedFolderId == folder.id
                            var folderMenuOpen by remember { mutableStateOf(false) }
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelectedFolder) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                },
                                border = BorderStroke(
                                    if (isSelectedFolder) 1.5.dp else 1.dp,
                                    if (isSelectedFolder) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectFolder(folder.id) }
                                    .testTag("folder_item_${folder.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 2.dp, end = 4.dp, top = 4.dp, bottom = 6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        IconButton(
                                            onClick = { onToggleFolderExpanded(folder.id) },
                                            modifier = Modifier.testTag("btn_folder_expand_${folder.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (folder.isExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                                contentDescription = if (folder.isExpanded) "Contraer carpeta" else "Expandir carpeta",
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Icon(
                                            imageVector = if (folder.isExpanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = if (isSelectedFolder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = folder.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${rowItem.childCount} capas · ${(folder.opacity * 100).roundToInt()}%" +
                                                    if (isSelectedFolder) " · Seleccionada" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isSelectedFolder) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onAddLayerToFolder(folder.id) },
                                            modifier = Modifier.testTag("btn_folder_add_layer_${folder.id}")
                                        ) {
                                            Icon(
                                                Icons.Default.Add,
                                                contentDescription = "Agregar capa en ${folder.name}",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(onClick = { onToggleFolderVisibility(folder.id) }) {
                                            Icon(
                                                imageVector = if (folder.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                contentDescription = if (folder.isVisible) "Ocultar carpeta" else "Mostrar carpeta",
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        Box {
                                            IconButton(
                                                onClick = { folderMenuOpen = true },
                                                modifier = Modifier.testTag("btn_folder_menu_${folder.id}")
                                            ) {
                                                Icon(
                                                    Icons.Default.MoreVert,
                                                    contentDescription = "Opciones de carpeta",
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = folderMenuOpen,
                                                onDismissRequest = { folderMenuOpen = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Mover carpeta") },
                                                    leadingIcon = { Icon(Icons.Default.OpenWith, contentDescription = null) },
                                                    onClick = {
                                                        folderMenuOpen = false
                                                        onMoveFolder(folder.id)
                                                    },
                                                    modifier = Modifier.testTag("menu_folder_move_${folder.id}")
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Renombrar carpeta") },
                                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                                    onClick = {
                                                        folderMenuOpen = false
                                                        renameFolderId = folder.id
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Eliminar carpeta (desagrupar)") },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Default.Delete,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.secondary
                                                        )
                                                    },
                                                    onClick = {
                                                        folderMenuOpen = false
                                                        onDeleteFolder(folder.id)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    if (folder.isExpanded) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 26.dp, end = 10.dp)
                                        ) {
                                            Text("Opacidad", style = MaterialTheme.typography.labelSmall)
                                            Slider(
                                                value = folder.opacity,
                                                onValueChange = { onSetFolderOpacity(folder.id, it) },
                                                valueRange = 0f..1f,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        is LayerSheetRow.LayerEntry -> {
                            val idx = rowItem.index
                            val layer = rowItem.layer
                            val selected = idx == uiState.activeLayerIndex
                            val checkedForMerge = layer.id in selectedLayerIds
                            val isDragging = draggedLayerId == layer.id
                            var moveFolderMenuOpen by remember { mutableStateOf(false) }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = if (rowItem.insideFolder) 12.dp else 0.dp)
                            ) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = when {
                                        isDragging -> MaterialTheme.colorScheme.primaryContainer
                                        selectionMode && checkedForMerge -> MaterialTheme.colorScheme.secondaryContainer
                                        selected -> MaterialTheme.colorScheme.primaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    border = BorderStroke(
                                        if (isDragging || (selectionMode && checkedForMerge)) 1.5.dp else 1.dp,
                                        when {
                                            selectionMode && checkedForMerge -> MaterialTheme.colorScheme.secondary
                                            selected || isDragging -> MaterialTheme.colorScheme.primary
                                            rowItem.insideFolder -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (isDragging) 1f else 0f)
                                        .graphicsLayer {
                                            translationY = if (isDragging) dragOffsetY else 0f
                                            scaleX = if (isDragging) 1.02f else 1f
                                            scaleY = if (isDragging) 1.02f else 1f
                                            shadowElevation = if (isDragging) 12f else 0f
                                        }
                                        .pointerInput(layer.id, selectionMode) {
                                            if (!selectionMode) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = {
                                                        draggedLayerId = layer.id
                                                        dragOffsetY = 0f
                                                        val startIdx = currentLayers.indexOfFirst { it.id == layer.id }
                                                        if (startIdx >= 0) currentOnSelectLayer(startIdx)
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        val currentIdx = currentLayers.indexOfFirst { it.id == layer.id }
                                                        if (currentIdx < 0) return@detectDragGesturesAfterLongPress
                                                        val itemHeight = listState.layoutInfo.visibleItemsInfo
                                                            .firstOrNull { it.key == layer.id }
                                                            ?.size?.toFloat() ?: fallbackItemHeightPx
                                                        val stepPitch = itemHeight + spacingPx
                                                        val threshold = stepPitch * 0.55f

                                                        var nextOffset = dragOffsetY + dragAmount.y
                                                        if (currentIdx == currentLayers.lastIndex && nextOffset < 0f) {
                                                            nextOffset = nextOffset.coerceAtLeast(-18f)
                                                        }
                                                        if (currentIdx == 0 && nextOffset > 0f) {
                                                            nextOffset = nextOffset.coerceAtMost(18f)
                                                        }
                                                        dragOffsetY = nextOffset

                                                        if (dragOffsetY < -threshold && currentIdx < currentLayers.lastIndex) {
                                                            currentOnMoveLayer(currentIdx, 1)
                                                            dragOffsetY += stepPitch
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        } else if (dragOffsetY > threshold && currentIdx > 0) {
                                                            currentOnMoveLayer(currentIdx, -1)
                                                            dragOffsetY -= stepPitch
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        draggedLayerId = null
                                                        dragOffsetY = 0f
                                                    },
                                                    onDragCancel = {
                                                        draggedLayerId = null
                                                        dragOffsetY = 0f
                                                    }
                                                )
                                            }
                                        }
                                        .clickable {
                                            if (selectionMode) {
                                                selectedLayerIds = if (checkedForMerge) {
                                                    selectedLayerIds - layer.id
                                                } else {
                                                    selectedLayerIds + layer.id
                                                }
                                            } else {
                                                onSelectLayer(idx)
                                            }
                                        }
                                        .testTag("layer_item_${layer.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (selectionMode) {
                                            Checkbox(
                                                checked = checkedForMerge,
                                                onCheckedChange = { checked ->
                                                    selectedLayerIds = if (checked) {
                                                        selectedLayerIds + layer.id
                                                    } else {
                                                        selectedLayerIds - layer.id
                                                    }
                                                },
                                                modifier = Modifier.testTag("chk_layer_${layer.id}")
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.DragIndicator,
                                                contentDescription = "Mantén presionado para reordenar",
                                                tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        val layerThumb = rememberLayerThumbnail(layer)
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color(0xFF2B3042))
                                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (layerThumb != null) {
                                                Image(
                                                    bitmap = layerThumb,
                                                    contentDescription = "Vista previa ${layer.name}",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.size(40.dp)
                                                )
                                            }
                                            if (layer.clippedToBelow) {
                                                Text(
                                                    text = "↳",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier
                                                        .align(Alignment.TopStart)
                                                        .background(Color(0xCC0E1017), RoundedCornerShape(bottomEnd = 4.dp))
                                                        .padding(horizontal = 3.dp)
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = layer.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${layer.blendMode.label} · ${(layer.opacity * 100).roundToInt()}%" +
                                                    (if (layer.clippedToBelow) " · Másc" else "") +
                                                    (if (layer.alphaLock) " · Alfa" else "") +
                                                    (if (layer.isReference) " · Ref" else ""),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (layer.clippedToBelow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (idx > 0) {
                                            IconButton(
                                                onClick = { onToggleClipping(idx) },
                                                modifier = Modifier.testTag("btn_layer_clipping_${layer.id}")
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(
                                                            if (layer.clippedToBelow) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                            else Color.Transparent
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Default.ContentCut,
                                                        contentDescription = "Crear o quitar máscara de recorte",
                                                        tint = if (layer.clippedToBelow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                        IconButton(onClick = { onToggleVisibility(idx) }) {
                                            Icon(
                                                imageVector = if (layer.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                contentDescription = if (layer.isVisible) "Ocultar capa" else "Mostrar capa",
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        Box {
                                            IconButton(
                                                onClick = { moveFolderMenuOpen = true },
                                                modifier = Modifier.testTag("btn_layer_folder_${layer.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.MoreVert,
                                                    contentDescription = "Más opciones de capa",
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = moveFolderMenuOpen,
                                                onDismissRequest = { moveFolderMenuOpen = false }
                                            ) {
                                                if (layer.folderId != null) {
                                                    DropdownMenuItem(
                                                        text = { Text("Sacar de carpeta") },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Default.RemoveCircleOutline,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.secondary
                                                            )
                                                        },
                                                        onClick = {
                                                            moveFolderMenuOpen = false
                                                            onAssignLayerToFolder(idx, null)
                                                        }
                                                    )
                                                }
                                                uiState.folders.forEach { folder ->
                                                    if (folder.id != layer.folderId) {
                                                        DropdownMenuItem(
                                                            text = { Text("Mover a: ${folder.name}") },
                                                            leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                                                            onClick = {
                                                                moveFolderMenuOpen = false
                                                                onAssignLayerToFolder(idx, folder.id)
                                                            }
                                                        )
                                                    }
                                                }
                                                if (uiState.layers.size > 1) {
                                                    DropdownMenuItem(
                                                        text = { Text("Mandar al principio") },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Default.VerticalAlignTop,
                                                                contentDescription = null
                                                            )
                                                        },
                                                        enabled = idx < uiState.layers.lastIndex,
                                                        onClick = {
                                                            moveFolderMenuOpen = false
                                                            onMoveLayerToFront(idx)
                                                        },
                                                        modifier = Modifier.testTag("menu_layer_to_front_${layer.id}")
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Mandar al fondo") },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Default.VerticalAlignBottom,
                                                                contentDescription = null
                                                            )
                                                        },
                                                        enabled = idx > 0,
                                                        onClick = {
                                                            moveFolderMenuOpen = false
                                                            onMoveLayerToBack(idx)
                                                        },
                                                        modifier = Modifier.testTag("menu_layer_to_back_${layer.id}")
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text("Voltear horizontal") },
                                                    leadingIcon = { Icon(Icons.Default.SwapHoriz, contentDescription = null) },
                                                    onClick = {
                                                        moveFolderMenuOpen = false
                                                        onSelectLayer(idx)
                                                        onFlipLayer(FlipDirection.HORIZONTAL)
                                                    },
                                                    modifier = Modifier.testTag("menu_layer_flip_h_${layer.id}")
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Voltear vertical") },
                                                    leadingIcon = { Icon(Icons.Default.SwapVert, contentDescription = null) },
                                                    onClick = {
                                                        moveFolderMenuOpen = false
                                                        onSelectLayer(idx)
                                                        onFlipLayer(FlipDirection.VERTICAL)
                                                    },
                                                    modifier = Modifier.testTag("menu_layer_flip_v_${layer.id}")
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Renombrar capa") },
                                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                                    onClick = {
                                                        moveFolderMenuOpen = false
                                                        renameLayerIndex = idx
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Duplicar capa") },
                                                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                                    onClick = {
                                                        moveFolderMenuOpen = false
                                                        onDuplicateLayer(idx)
                                                    }
                                                )
                                                if (uiState.layers.size > 1) {
                                                    DropdownMenuItem(
                                                        text = { Text("Borrar capa") },
                                                        leadingIcon = {
                                                            Icon(
                                                                Icons.Default.Delete,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.secondary
                                                            )
                                                        },
                                                        onClick = {
                                                            moveFolderMenuOpen = false
                                                            onDeleteLayer(idx)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Canvas Background Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Fondo:", style = MaterialTheme.typography.labelMedium)
                CanvasBackgroundStyle.entries.forEach { bg ->
                    FilterChip(
                        selected = uiState.backgroundStyle == bg,
                        onClick = { onBackgroundChange(bg) },
                        label = { Text(bg.label) }
                    )
                }
            }
        }
    }

    renameLayerIndex?.let { idx ->
        val currentName = uiState.layers.getOrNull(idx)?.name ?: "Capa"
        var editedName by remember(idx) { mutableStateOf(currentName) }
        AlertDialog(
            onDismissRequest = { renameLayerIndex = null },
            title = { Text("Modificar capa") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    singleLine = true,
                    label = { Text("Nombre de la capa") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameLayer(idx, editedName)
                    renameLayerIndex = null
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { renameLayerIndex = null }) { Text("Cancelar") }
            }
        )
    }

    renameFolderId?.let { fId ->
        val currentName = uiState.folders.firstOrNull { it.id == fId }?.name ?: "Carpeta"
        var editedName by remember(fId) { mutableStateOf(currentName) }
        AlertDialog(
            onDismissRequest = { renameFolderId = null },
            title = { Text("Renombrar carpeta") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    singleLine = true,
                    label = { Text("Nombre de la carpeta") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameFolder(fId, editedName)
                    renameFolderId = null
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { renameFolderId = null }) { Text("Cancelar") }
            }
        )
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            layers = uiState.layers,
            folders = uiState.folders,
            initialFolderName = "Carpeta ${uiState.folders.size + 1}",
            initialSelectedLayerIds = if (selectionMode) selectedLayerIds else emptySet(),
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name, chosenLayerIds ->
                onCreateFolder(name, chosenLayerIds)
                showCreateFolderDialog = false
                if (selectionMode) {
                    selectedLayerIds = emptySet()
                    selectionMode = false
                }
            }
        )
    }
}

@Composable
private fun CreateFolderDialog(
    layers: List<CanvasLayer>,
    folders: List<LayerFolder>,
    initialFolderName: String,
    initialSelectedLayerIds: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (String, Set<String>) -> Unit
) {
    var folderName by remember { mutableStateOf(initialFolderName) }
    var chosenIds by remember { mutableStateOf(initialSelectedLayerIds) }
    val folderMap = remember(folders) { folders.associateBy { it.id } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva carpeta de capas") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    singleLine = true,
                    label = { Text("Nombre de la carpeta") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Mover capas a esta carpeta (${chosenIds.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = {
                            chosenIds = if (chosenIds.size == layers.size) emptySet()
                            else layers.map { it.id }.toSet()
                        }
                    ) {
                        Text(if (chosenIds.size == layers.size) "Ninguna" else "Todas")
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    layers.reversed().forEach { layer ->
                        val checked = layer.id in chosenIds
                        val currentFolderName = layer.folderId?.let { folderMap[it]?.name }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (checked) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    chosenIds = if (checked) chosenIds - layer.id else chosenIds + layer.id
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        chosenIds = if (isChecked) chosenIds + layer.id else chosenIds - layer.id
                                    }
                                )
                                val dialogThumb = rememberLayerThumbnail(layer, maxDim = 72)
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF2B3042)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (dialogThumb != null) {
                                        Image(
                                            bitmap = dialogThumb,
                                            contentDescription = null,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = layer.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (currentFolderName != null) {
                                        Text(
                                            text = "En: $currentFolderName",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(folderName, chosenIds) },
                modifier = Modifier.testTag("btn_confirm_create_folder")
            ) {
                Text("Crear carpeta")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun rememberLayerThumbnail(
    layer: CanvasLayer,
    maxDim: Int = 96
): ImageBitmap? {
    val bmp = layer.bitmap
    val genId = if (bmp.isRecycled) -1 else bmp.generationId
    val thumb by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = layer.id,
        key2 = genId,
        key3 = maxDim
    ) {
        if (bmp.isRecycled) {
            value = null
            return@produceState
        }
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching {
                if (bmp.isRecycled) return@runCatching null
                val w = bmp.width.coerceAtLeast(1)
                val h = bmp.height.coerceAtLeast(1)
                val longest = maxOf(w, h)
                val scale = (maxDim.toFloat() / longest.toFloat()).coerceAtMost(1f)
                val tw = (w * scale).toInt().coerceAtLeast(1)
                val th = (h * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(scaled)
                val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(bmp, null, android.graphics.Rect(0, 0, tw, th), paint)
                scaled.asImageBitmap()
            }.getOrNull()
        }
    }
    return thumb
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiltersFxSheet(
    activeLayerName: String,
    currentFilter: AppliedLayerFilter?,
    onApplyFilter: (FilterType, Float) -> Unit,
    onRemoveFilter: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedFilter by remember(currentFilter) {
        mutableStateOf(currentFilter?.filterType ?: FilterType.EXTRACT_LINEART)
    }
    var intensity by remember(currentFilter) {
        mutableFloatStateOf(currentFilter?.intensity ?: 0.6f)
    }
    val groupedFilters = remember {
        FilterCategory.entries.map { category ->
            category to FilterType.entries.filter { it.category == category }
        }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Filtros FX", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = "Capa: $activeLayerName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }

            if (currentFilter != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("banner_active_filter")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Filtro activo: ${currentFilter.filterType.label}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (currentFilter.filterType.hasIntensity) {
                                Text(
                                    text = "Intensidad actual: ${(currentFilter.intensity * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(
                            onClick = {
                                onRemoveFilter()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("btn_remove_filter_inline")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Quitar")
                        }
                    }
                }
            }

            if (selectedFilter.hasIntensity) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Intensidad: ${selectedFilter.label}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${(intensity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = intensity,
                            onValueChange = { intensity = it },
                            valueRange = 0.05f..1f
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 140.dp, max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                groupedFilters.forEach { (category, filters) ->
                    item(key = "header_${category.name}") {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                        )
                    }
                    items(filters, key = { it.name }) { filter ->
                        val isSelected = selectedFilter == filter
                        val isApplied = currentFilter?.filterType == filter
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                if (isSelected) 1.5.dp else 1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedFilter = filter
                                    if (currentFilter?.filterType == filter) {
                                        intensity = currentFilter.intensity
                                    }
                                }
                                .testTag("filter_${filter.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = filter.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        lineHeight = 17.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isApplied || isSelected) {
                                    Surface(
                                        color = if (isApplied) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(99.dp)
                                    ) {
                                        Text(
                                            text = if (isApplied) "Aplicado" else "Activo",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isApplied) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (currentFilter != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onRemoveFilter()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(0.42f)
                            .height(50.dp)
                            .testTag("btn_remove_filter")
                    ) {
                        Text("Quitar filtro", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = {
                            onApplyFilter(selectedFilter, intensity)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(0.58f)
                            .height(50.dp)
                            .testTag("btn_apply_filter")
                    ) {
                        Text(
                            text = if (currentFilter.filterType == selectedFilter) "Actualizar" else "Aplicar nuevo",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Button(
                    onClick = {
                        onApplyFilter(selectedFilter, intensity)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("btn_apply_filter")
                ) {
                    Text(
                        text = "Aplicar '${selectedFilter.label}'",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulersAndSymmetrySheet(
    rulers: List<RulerState>,
    activeRulerId: String?,
    isMovingRulerMode: Boolean,
    onAddRuler: (RulerMode) -> Unit,
    onSelectRuler: (String) -> Unit,
    onRemoveRuler: (String) -> Unit,
    onClearAllRulers: () -> Unit,
    onToggleMoveMode: () -> Unit,
    onUpdateParams: (rulerId: String, angle: Float?, radius: Float?, segments: Int?) -> Unit,
    onResetCenter: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeRuler = rulers.firstOrNull { it.id == activeRulerId } ?: rulers.lastOrNull()
    val addableModes = remember { RulerMode.entries.filter { it != RulerMode.NONE } }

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
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Reglas y Simetría", style = MaterialTheme.typography.headlineSmall)
                if (rulers.isNotEmpty()) {
                    TextButton(
                        onClick = onClearAllRulers,
                        modifier = Modifier.testTag("btn_clear_rulers")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Quitar todas")
                    }
                }
            }

            Text(
                text = "Agrega las reglas que necesites. Toca el círculo central de cualquier regla en el lienzo para moverla.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (rulers.isNotEmpty()) {
                FilterChip(
                    selected = isMovingRulerMode,
                    onClick = onToggleMoveMode,
                    leadingIcon = {
                        Icon(Icons.Default.OpenWith, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(if (isMovingRulerMode) "Modo mover reglas activo" else "Mover al tocar cualquier línea") },
                    modifier = Modifier.testTag("btn_toggle_move_rulers_sheet")
                )
            }

            Text(
                text = "Agregar regla",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                addableModes.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { mode ->
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onAddRuler(mode) }
                                    .testTag("btn_add_ruler_${mode.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            if (rulers.isNotEmpty()) {
                Text(
                    text = "Reglas activas (${rulers.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rulers.forEachIndexed { idx, ruler ->
                        val isSelected = activeRuler?.id == ruler.id
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectRuler(ruler.id) }
                                .testTag("active_ruler_${ruler.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${idx + 1}. ${ruler.mode.label}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Text(
                                        text = "Centro (${ruler.centerX.roundToInt()}, ${ruler.centerY.roundToInt()})" +
                                            when (ruler.mode) {
                                                RulerMode.STRAIGHT -> " · ${ruler.angleDegrees.roundToInt()}°"
                                                RulerMode.CIRCLE -> " · R ${ruler.radius.roundToInt()} px"
                                                RulerMode.KALEIDOSCOPE -> " · ${ruler.kaleidoscopeSegments} ejes"
                                                else -> ""
                                            },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onResetCenter(ruler.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = "Centrar regla", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onRemoveRuler(ruler.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Eliminar regla",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (activeRuler != null) {
                when (activeRuler.mode) {
                    RulerMode.STRAIGHT -> {
                        Text(
                            text = "Ángulo de regla: ${activeRuler.angleDegrees.roundToInt()}°",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = activeRuler.angleDegrees,
                            onValueChange = { onUpdateParams(activeRuler.id, it, null, null) },
                            valueRange = -180f..180f
                        )
                    }
                    RulerMode.CIRCLE -> {
                        Text(
                            text = "Radio circular: ${activeRuler.radius.roundToInt()} px",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = activeRuler.radius,
                            onValueChange = { onUpdateParams(activeRuler.id, null, it, null) },
                            valueRange = 30f..1200f
                        )
                    }
                    RulerMode.KALEIDOSCOPE -> {
                        Text(
                            text = "Ejes de caleidoscopio: ${activeRuler.kaleidoscopeSegments}",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Slider(
                            value = activeRuler.kaleidoscopeSegments.toFloat(),
                            onValueChange = { onUpdateParams(activeRuler.id, null, null, it.roundToInt()) },
                            valueRange = 3f..12f,
                            steps = 8
                        )
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
fun TextStampDialog(
    onDismiss: () -> Unit,
    onConfirm: (text: String, sizePx: Float, bold: Boolean, italic: Boolean) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var fontSize by remember { mutableFloatStateOf(64f) }
    var bold by remember { mutableStateOf(true) }
    var italic by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insertar texto en capa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Escribe tu texto o diálogo manga") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Tamaño: ${fontSize.roundToInt()} px", style = MaterialTheme.typography.labelSmall)
                Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 24f..180f)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = bold, onCheckedChange = { bold = it })
                        Text("Negrita")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = italic, onCheckedChange = { italic = it })
                        Text("Cursiva")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text, fontSize, bold, italic) },
                enabled = text.isNotBlank()
            ) {
                Text("Estampar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun TimelapsePlayerDialog(
    frames: List<File>,
    drawingDurationMs: Long,
    isExportingVideo: Boolean,
    onSaveVideo: (speedMs: Int, includeDurationBadge: Boolean) -> Unit,
    onShareVideo: (speedMs: Int, includeDurationBadge: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var currentIndex by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var speedMs by remember { mutableIntStateOf(160) }
    var includeDurationBadge by remember { mutableStateOf(true) }
    val durationLabel = remember(drawingDurationMs) { formatDrawingDuration(drawingDurationMs) }

    LaunchedEffect(isPlaying, frames.size, speedMs) {
        while (isPlaying && frames.isNotEmpty()) {
            delay(speedMs.toLong())
            currentIndex = (currentIndex + 1) % frames.size
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isExportingVideo) onDismiss() },
        title = { Text("Timelapse del proceso (${frames.size} pasos)") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Tiempo dibujando: $durationLabel",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (frames.isEmpty()) {
                    Text(
                        text = "Dibuja algunos trazos para generar el timelapse automáticamente.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    AsyncImage(
                        model = frames[currentIndex.coerceIn(frames.indices)],
                        contentDescription = "Fotograma timelapse",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(MaterialTheme.shapes.small)
                            .background(Color(0xFF0E1017))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { isPlaying = !isPlaying }) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pausar" else "Reproducir"
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = speedMs == 240, onClick = { speedMs = 240 }, label = { Text("1x") })
                            FilterChip(selected = speedMs == 120, onClick = { speedMs = 120 }, label = { Text("2x") })
                            FilterChip(selected = speedMs == 55, onClick = { speedMs = 55 }, label = { Text("4x") })
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isExportingVideo) {
                                includeDurationBadge = !includeDurationBadge
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = includeDurationBadge,
                            enabled = !isExportingVideo,
                            onCheckedChange = { includeDurationBadge = it }
                        )
                        Text(
                            text = "Incluir tiempo de dibujo en el video",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    if (isExportingVideo) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Guardando video MP4...", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (frames.isNotEmpty()) {
                Button(
                    enabled = !isExportingVideo,
                    onClick = { onSaveVideo(speedMs, includeDurationBadge) },
                    modifier = Modifier.testTag("btn_save_timelapse_video")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Guardar video")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Cerrar") }
            }
        },
        dismissButton = {
            if (frames.isNotEmpty()) {
                Row {
                    TextButton(
                        enabled = !isExportingVideo,
                        onClick = { onShareVideo(speedMs, includeDurationBadge) },
                        modifier = Modifier.testTag("btn_share_timelapse_video")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Compartir")
                    }
                    TextButton(
                        enabled = !isExportingVideo,
                        onClick = onDismiss
                    ) {
                        Text("Cerrar")
                    }
                }
            }
        }
    )
}

@Composable
fun ExportDialog(
    canvasWidth: Int = 0,
    canvasHeight: Int = 0,
    requestedLongestPx: Int? = null,
    onExportGallery: (
        format: ExportFormat,
        transparent: Boolean,
        jpegQuality: JpegExportQuality,
        jpegQualityPercent: Int?
    ) -> Unit,
    onShare: (
        format: ExportFormat,
        transparent: Boolean,
        jpegQuality: JpegExportQuality,
        jpegQualityPercent: Int?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedFormat by remember { mutableStateOf(ExportFormat.PNG) }
    var transparent by remember { mutableStateOf(false) }
    var jpegSliderValue by remember { mutableFloatStateOf(72f) }
    val jpegQuality = JpegExportQuality.fromSlider(jpegSliderValue)
    val jpegCompressPercent = JpegExportQuality.compressPercentFromSlider(jpegSliderValue)
    val isTransparentApplicable = selectedFormat == ExportFormat.PNG || selectedFormat == ExportFormat.SVG

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Exportar obra") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedFormat == ExportFormat.PNG,
                        onClick = { selectedFormat = ExportFormat.PNG },
                        label = { Text("PNG", maxLines = 1) },
                        modifier = Modifier.testTag("chip_export_png")
                    )
                    FilterChip(
                        selected = selectedFormat == ExportFormat.JPEG,
                        onClick = {
                            selectedFormat = ExportFormat.JPEG
                            transparent = false
                        },
                        label = { Text("JPEG", maxLines = 1) },
                        modifier = Modifier.testTag("chip_export_jpg")
                    )
                    FilterChip(
                        selected = selectedFormat == ExportFormat.SVG,
                        onClick = { selectedFormat = ExportFormat.SVG },
                        label = { Text("SVG", maxLines = 1) },
                        modifier = Modifier.testTag("chip_export_svg")
                    )
                }

                when (selectedFormat) {
                    ExportFormat.PNG -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = transparent,
                                onCheckedChange = { transparent = it },
                                modifier = Modifier.testTag("checkbox_export_transparent")
                            )
                            Text("PNG con fondo transparente")
                        }
                    }
                    ExportFormat.SVG -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = transparent,
                                onCheckedChange = { transparent = it },
                                modifier = Modifier.testTag("checkbox_export_transparent")
                            )
                            Text("SVG con fondo transparente")
                        }
                        Text(
                            text = "Exportación en vectores escalables sin pérdida de nitidez.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    ExportFormat.JPEG -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Calidad JPEG",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = jpegQuality.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("text_jpg_quality_label")
                                )
                            }
                            Slider(
                                value = jpegSliderValue,
                                onValueChange = { jpegSliderValue = it },
                                valueRange = 0f..100f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("slider_jpg_quality")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                JpegExportQuality.entries.forEach { tier ->
                                    val isCurrent = jpegQuality == tier
                                    Text(
                                        text = tier.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isCurrent) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = JpegExportQuality.detailFromSlider(
                                    progress = jpegSliderValue,
                                    canvasWidth = canvasWidth,
                                    canvasHeight = canvasHeight,
                                    requestedLongestPx = requestedLongestPx
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("text_jpg_quality_detail")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onExportGallery(
                        selectedFormat,
                        isTransparentApplicable && transparent,
                        jpegQuality,
                        if (selectedFormat == ExportFormat.JPEG) jpegCompressPercent else null
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("button_export_confirm")
            ) {
                Text(
                    if (selectedFormat == ExportFormat.SVG) "Guardar en Descargas" else "Guardar en Galería"
                )
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        onShare(
                            selectedFormat,
                            isTransparentApplicable && transparent,
                            jpegQuality,
                            if (selectedFormat == ExportFormat.JPEG) jpegCompressPercent else null
                        )
                        onDismiss()
                    },
                    modifier = Modifier.testTag("button_export_share")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Compartir")
                }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        }
    )
}

@Composable
private fun LayerActionMiniButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val alpha = if (enabled) 1f else 0.38f
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
        )
    }
}

