package com.example.ui.gallery

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.db.ArtworkEntity
import com.example.model.CanvasUnit
import com.example.model.CustomCanvasPreset
import com.example.model.formatDrawingDuration
import com.example.ui.studio.ExportDialog
import com.example.ui.theme.resolveScreenLayoutProfile
import com.example.viewmodel.GalleryEvent
import com.example.viewmodel.GalleryViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class CustomPresetEditorState(
    val existing: CustomCanvasPreset? = null,
    val initialWidth: Float = 21f,
    val initialHeight: Float = 29.7f,
    val initialUnit: CanvasUnit = CanvasUnit.CENTIMETERS
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    viewModel: GalleryViewModel,
    onOpenProject: (String) -> Unit
) {
    val artworks by viewModel.artworks.collectAsStateWithLifecycle()
    val customPresets by viewModel.customPresets.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showNewCanvasSheet by remember { mutableStateOf(false) }
    var presetEditorState by remember { mutableStateOf<CustomPresetEditorState?>(null) }
    var deletePresetTarget by remember { mutableStateOf<CustomCanvasPreset?>(null) }
    var renameTarget by remember { mutableStateOf<ArtworkEntity?>(null) }
    var exportTarget by remember { mutableStateOf<ArtworkEntity?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importPhotoAsArtwork(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is GalleryEvent.OpenStudio -> onOpenProject(event.projectId)
                is GalleryEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is GalleryEvent.ShareReady -> {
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

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewCanvasSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("fab_new_canvas")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Crear nuevo lienzo")
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            val profile = resolveScreenLayoutProfile(maxWidth, maxHeight)
            val useHorizontalHero = maxWidth >= 640.dp
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = profile.galleryMinCardSize),
                contentPadding = PaddingValues(
                    start = profile.galleryHorizontalPadding,
                    end = profile.galleryHorizontalPadding,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 88.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(if (profile.isCompactControls) 10.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(if (profile.isCompactControls) 10.dp else 12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1280.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    StudioHeroHeader(
                        horizontalLayout = useHorizontalHero,
                        compact = profile.isCompactControls,
                        onImportPhoto = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }

                if (artworks.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyGalleryCard()
                    }
                } else {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.my_gallery),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${artworks.size} obras",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(artworks, key = { it.id }) { artwork ->
                    ArtworkCard(
                        artwork = artwork,
                        onOpen = { onOpenProject(artwork.id) },
                        onRename = { renameTarget = artwork },
                        onDuplicate = { viewModel.duplicateArtwork(artwork.id) },
                        onExport = { exportTarget = artwork },
                        onDelete = { viewModel.deleteArtwork(artwork.id) }
                    )
                }
                }
            }
        }
    }

    if (showNewCanvasSheet) {
        NewCanvasBottomSheet(
            customPresets = customPresets,
            onDismiss = { showNewCanvasSheet = false },
            onRequestAddCustomPreset = { widthValue, heightValue, unit ->
                presetEditorState = CustomPresetEditorState(
                    existing = null,
                    initialWidth = widthValue,
                    initialHeight = heightValue,
                    initialUnit = unit
                )
            },
            onRequestEditCustomPreset = { preset ->
                presetEditorState = CustomPresetEditorState(
                    existing = preset,
                    initialWidth = preset.widthValue,
                    initialHeight = preset.heightValue,
                    initialUnit = preset.unit
                )
            },
            onRequestDeleteCustomPreset = { preset ->
                deletePresetTarget = preset
            },
            onCreate = { title, width, height, bgStyle, requestedWidthPx, requestedHeightPx ->
                showNewCanvasSheet = false
                viewModel.createNewArtwork(
                    title = title,
                    width = width,
                    height = height,
                    backgroundStyle = bgStyle,
                    requestedExportWidth = requestedWidthPx,
                    requestedExportHeight = requestedHeightPx
                )
            }
        )
    }

    presetEditorState?.let { editor ->
        CustomPresetDialog(
            existing = editor.existing,
            initialWidth = editor.initialWidth,
            initialHeight = editor.initialHeight,
            initialUnit = editor.initialUnit,
            onDismiss = { presetEditorState = null },
            onSave = { name, widthValue, heightValue, unit ->
                val existing = editor.existing
                if (existing == null) {
                    viewModel.addCustomPreset(name, widthValue, heightValue, unit)
                } else {
                    viewModel.updateCustomPreset(existing.id, name, widthValue, heightValue, unit)
                }
                presetEditorState = null
            }
        )
    }

    deletePresetTarget?.let { target ->
        DeletePresetConfirmDialog(
            preset = target,
            onDismiss = { deletePresetTarget = null },
            onConfirm = {
                viewModel.deleteCustomPreset(target.id)
                deletePresetTarget = null
            }
        )
    }

    renameTarget?.let { target ->
        RenameArtworkDialog(
            initialTitle = target.title,
            onDismiss = { renameTarget = null },
            onConfirm = { newTitle ->
                viewModel.renameArtwork(target.id, newTitle)
                renameTarget = null
            }
        )
    }

    exportTarget?.let { target ->
        val savedTarget by produceState<Pair<Int, Int>?>(initialValue = null, target.id) {
            value = viewModel.loadExportTarget(target.id)
        }
        ExportDialog(
            canvasWidth = target.width,
            canvasHeight = target.height,
            requestedLongestPx = savedTarget?.let { maxOf(it.first, it.second) },
            onExportGallery = { format, transparent, quality, qualityPercent ->
                viewModel.exportArtwork(
                    id = target.id,
                    format = format,
                    transparentBg = transparent,
                    jpegQuality = quality,
                    jpegQualityPercent = qualityPercent,
                    shareInstead = false
                )
            },
            onShare = { format, transparent, quality, qualityPercent ->
                viewModel.exportArtwork(
                    id = target.id,
                    format = format,
                    transparentBg = transparent,
                    jpegQuality = quality,
                    jpegQualityPercent = qualityPercent,
                    shareInstead = true
                )
            },
            onDismiss = { exportTarget = null }
        )
    }
}

@Composable
private fun StudioHeroHeader(
    horizontalLayout: Boolean,
    compact: Boolean,
    onImportPhoto: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (compact) 144.dp else 168.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_atelier_hero_1797385808712),
                contentDescription = "Mesa de dibujo digital DuzPaint",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x550E1017),
                                Color(0xCC0E1017),
                                Color(0xF5151822)
                            )
                        )
                    )
            )
            if (horizontalLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.studio_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFD6DDF0)
                        )
                    }
                    Button(
                        onClick = onImportPhoto,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("btn_hero_import_photo")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Importar foto", maxLines = 1)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(if (compact) 14.dp else 18.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = if (compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displaySmall,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.studio_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFD6DDF0)
                    )

                    Button(
                        onClick = onImportPhoto,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("btn_hero_import_photo")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Importar foto", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyGalleryCard() {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = stringResource(R.string.no_artworks_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.no_artworks_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ArtworkCard(
    artwork: ArtworkEntity,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateLabel = remember(artwork.updatedAt) {
        SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(artwork.updatedAt))
    }
    val durationLabel = remember(artwork.drawingDurationMs) {
        formatDrawingDuration(artwork.drawingDurationMs)
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("artwork_card_${artwork.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(Color(0xFF202432))
            ) {
                val thumbContext = LocalContext.current
                val thumbFile = remember(artwork.id, artwork.thumbnailPath) {
                    File(artwork.thumbnailPath).takeIf { it.exists() }
                        ?: File(thumbContext.filesDir, "artworks/${artwork.id}/thumbnail.png")
                }
                val thumbRequest = remember(thumbContext, thumbFile, artwork.id, artwork.updatedAt) {
                    val cacheKey = "${artwork.id}_${artwork.updatedAt}"
                    ImageRequest.Builder(thumbContext)
                        .data(thumbFile)
                        .memoryCacheKey(cacheKey)
                        .diskCacheKey(cacheKey)
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = "Miniatura de ${artwork.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Surface(
                    color = Color(0xBB0E1017),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Layers,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${artwork.layerCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }

                Surface(
                    color = Color(0xBB0E1017),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .testTag("artwork_duration_badge_${artwork.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = durationLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = artwork.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${artwork.width}×${artwork.height} · $dateLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Duración: $durationLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("artwork_menu_${artwork.id}")
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Opciones de ${artwork.title}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Renombrar") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = { menuExpanded = false; onRename() }
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicar") },
                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                            onClick = { menuExpanded = false; onDuplicate() }
                        )
                        DropdownMenuItem(
                            text = { Text("Exportar") },
                            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                            onClick = { menuExpanded = false; onExport() }
                        )
                        DropdownMenuItem(
                            text = { Text("Eliminar", color = MaterialTheme.colorScheme.secondary) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}



@Composable
private fun RenameArtworkDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renombrar obra") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("Nombre") }
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
