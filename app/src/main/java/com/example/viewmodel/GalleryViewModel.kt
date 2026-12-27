package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ArtworkRepository
import com.example.data.CustomPresetRepository
import com.example.data.db.ArtworkEntity
import com.example.data.db.StudioDatabase
import com.example.engine.SvgExporter
import com.example.model.CanvasBackgroundStyle
import com.example.model.CanvasUnit
import com.example.model.CustomCanvasPreset
import com.example.model.ExportFormat
import com.example.model.JpegExportQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface GalleryEvent {
    data class OpenStudio(val projectId: String) : GalleryEvent
    data class ShowMessage(val message: String) : GalleryEvent
    data class ShareReady(val uri: Uri, val mimeType: String) : GalleryEvent
}

class GalleryViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = StudioDatabase.getInstance(application).artworkDao()
    val repository = ArtworkRepository(application, dao)
    val customPresetRepository = CustomPresetRepository(application)

    val artworks: StateFlow<List<ArtworkEntity>> = repository.artworks
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val customPresets: StateFlow<List<CustomCanvasPreset>> = customPresetRepository.presets

    private val _events = MutableSharedFlow<GalleryEvent>()
    val events = _events.asSharedFlow()

    fun addCustomPreset(
        name: String,
        widthValue: Float,
        heightValue: Float,
        unit: CanvasUnit,
        onSaved: ((CustomCanvasPreset) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val saved = customPresetRepository.addPreset(name, widthValue, heightValue, unit)
            onSaved?.invoke(saved)
            _events.emit(GalleryEvent.ShowMessage("Medida \"${saved.name}\" guardada"))
        }
    }

    fun updateCustomPreset(
        id: String,
        name: String,
        widthValue: Float,
        heightValue: Float,
        unit: CanvasUnit
    ) {
        viewModelScope.launch {
            val ok = customPresetRepository.updatePreset(id, name, widthValue, heightValue, unit)
            if (ok) {
                _events.emit(GalleryEvent.ShowMessage("Medida actualizada"))
            }
        }
    }

    fun deleteCustomPreset(id: String) {
        viewModelScope.launch {
            val ok = customPresetRepository.deletePreset(id)
            if (ok) {
                _events.emit(GalleryEvent.ShowMessage("Medida eliminada"))
            }
        }
    }

    fun createNewArtwork(
        title: String,
        width: Int,
        height: Int,
        backgroundStyle: CanvasBackgroundStyle,
        requestedExportWidth: Int? = null,
        requestedExportHeight: Int? = null
    ) {
        viewModelScope.launch {
            val safeW = width.coerceIn(256, 2048)
            val safeH = height.coerceIn(256, 2048)
            val cleanTitle = title.trim().ifEmpty { "Obra sin título" }
            val created = repository.createNewProject(
                title = cleanTitle,
                width = safeW,
                height = safeH,
                backgroundStyle = backgroundStyle,
                requestedExportWidth = requestedExportWidth,
                requestedExportHeight = requestedExportHeight
            )
            _events.emit(GalleryEvent.OpenStudio(created.id))
        }
    }

    suspend fun loadExportTarget(id: String): Pair<Int, Int>? = repository.loadExportTarget(id)

    fun importPhotoAsArtwork(uri: Uri) {
        viewModelScope.launch {
            val created = repository.createProjectFromImageUri(uri, "Ilustración importada")
            if (created != null) {
                _events.emit(GalleryEvent.OpenStudio(created.id))
            } else {
                _events.emit(GalleryEvent.ShowMessage("No se pudo abrir la imagen seleccionada"))
            }
        }
    }

    fun renameArtwork(id: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameArtwork(id, newTitle)
        }
    }

    fun duplicateArtwork(id: String) {
        viewModelScope.launch {
            repository.duplicateArtwork(id)
            _events.emit(GalleryEvent.ShowMessage("Obra duplicada"))
        }
    }

    fun deleteArtwork(id: String) {
        viewModelScope.launch {
            repository.deleteArtwork(id)
            _events.emit(GalleryEvent.ShowMessage("Obra eliminada"))
        }
    }

    fun exportArtwork(
        id: String,
        format: ExportFormat = ExportFormat.PNG,
        transparentBg: Boolean = false,
        jpegQuality: JpegExportQuality = JpegExportQuality.HIGH,
        jpegQualityPercent: Int? = null,
        shareInstead: Boolean = false
    ) {
        viewModelScope.launch {
            val loaded = repository.loadProject(id) ?: return@launch
            if (format == ExportFormat.SVG) {
                val svgMarkup = withContext(Dispatchers.Default) {
                    SvgExporter.exportToSvg(
                        layers = loaded.layers,
                        width = loaded.entity.width,
                        height = loaded.entity.height,
                        backgroundStyle = loaded.backgroundStyle,
                        includeBackground = !transparentBg,
                        folders = loaded.folders,
                        title = loaded.entity.title
                    )
                }
                loaded.layers.forEach { it.bitmap.recycle() }
                if (shareInstead) {
                    val uri = repository.createShareSvgUri(svgMarkup, loaded.entity.title)
                    if (uri != null) {
                        _events.emit(GalleryEvent.ShareReady(uri, ExportFormat.SVG.mimeType))
                    } else {
                        _events.emit(GalleryEvent.ShowMessage("Error al preparar SVG"))
                    }
                } else {
                    val ok = repository.exportSvgToGallery(svgMarkup, loaded.entity.title)
                    _events.emit(
                        GalleryEvent.ShowMessage(
                            if (ok) "SVG guardado en Descargas/DuzPaint" else "Error al exportar SVG"
                        )
                    )
                }
                return@launch
            }

            val asPng = format == ExportFormat.PNG
            val effectiveBg = if (!asPng && loaded.backgroundStyle == CanvasBackgroundStyle.TRANSPARENT) {
                CanvasBackgroundStyle.WHITE
            } else {
                loaded.backgroundStyle
            }
            val composite = withContext(Dispatchers.Default) {
                ArtworkRepository.compositeLayers(
                    loaded.layers,
                    loaded.entity.width,
                    loaded.entity.height,
                    effectiveBg,
                    includeBackground = if (asPng) !transparentBg else true,
                    folders = loaded.folders,
                    targetLongestPx = if (!asPng) {
                        jpegQuality.resolveTargetLongestPx(
                            canvasWidth = loaded.entity.width,
                            canvasHeight = loaded.entity.height,
                            requestedLongestPx = maxOf(
                                loaded.requestedExportWidth ?: 0,
                                loaded.requestedExportHeight ?: 0
                            )
                        )
                    } else null
                )
            }
            if (shareInstead) {
                val uri = repository.createShareUri(
                    bitmap = composite,
                    title = loaded.entity.title,
                    asPng = asPng,
                    jpegQuality = jpegQuality,
                    jpegQualityPercentOverride = jpegQualityPercent
                )
                composite.recycle()
                loaded.layers.forEach { it.bitmap.recycle() }
                if (uri != null) {
                    _events.emit(GalleryEvent.ShareReady(uri, format.mimeType))
                } else {
                    _events.emit(GalleryEvent.ShowMessage("Error al preparar archivo"))
                }
            } else {
                val ok = repository.exportToGallery(
                    bitmap = composite,
                    title = loaded.entity.title,
                    asPng = asPng,
                    jpegQuality = jpegQuality,
                    jpegQualityPercentOverride = jpegQualityPercent
                )
                composite.recycle()
                loaded.layers.forEach { it.bitmap.recycle() }
                _events.emit(
                    GalleryEvent.ShowMessage(
                        if (ok) "Guardada en Imágenes/DuzPaint" else "Error al exportar imagen"
                    )
                )
            }
        }
    }
}
