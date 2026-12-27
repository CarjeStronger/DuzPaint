package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.db.ArtworkDao
import com.example.data.db.ArtworkEntity
import com.example.engine.LayerBlendCompositor
import com.example.engine.VectorRenderer
import com.example.model.AppliedLayerFilter
import com.example.model.CanvasBackgroundStyle
import com.example.model.CanvasLayer
import com.example.model.FilterType
import com.example.model.JpegExportQuality
import com.example.model.LayerBlendMode
import com.example.model.LayerFolder
import com.example.model.VectorElement
import com.example.model.VectorJsonCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class LayerMetadataSnapshot(
    val id: String,
    val name: String,
    val isVisible: Boolean,
    val opacity: Float,
    val blendMode: LayerBlendMode,
    val alphaLock: Boolean,
    val clippedToBelow: Boolean,
    val isReference: Boolean,
    val folderId: String?,
    val activeFilter: AppliedLayerFilter? = null
)

data class LoadedProject(
    val entity: ArtworkEntity,
    val backgroundStyle: CanvasBackgroundStyle,
    val layers: List<CanvasLayer>,
    val folders: List<LayerFolder>,
    val timelapseFrames: List<File>,
    val activeLayerId: String? = null,
    val requestedExportWidth: Int? = null,
    val requestedExportHeight: Int? = null
)

data class SavedBrushSetting(
    val size: Float,
    val opacity: Float,
    val hardness: Float? = null,
    val spacing: Float? = null,
    val scatter: Float? = null,
    val defaultOpacity: Float? = null,
    val taperStart: Float? = null
)

data class SavedBrushState(
    val activeBrushId: String,
    val activeEngineType: String,
    val activeStrokeLabel: String,
    val brushSize: Float,
    val brushOpacity: Float,
    val eraserSize: Float,
    val eraserOpacity: Float,
    val stabilizerLevel: Int,
    val perBrushSettings: Map<String, SavedBrushSetting> = emptyMap(),
    val activeEraserBrushId: String = "hard_marker",
    val activeEraserEngineType: String = "SOLID_ROUND",
    val activeEraserStrokeLabel: String = "Trazo Sólido Continuo",
    val perEraserSettings: Map<String, SavedBrushSetting> = emptyMap(),
    val eraserStabilizerLevel: Int = stabilizerLevel,
    val outlineColorInt: Int = android.graphics.Color.BLACK,
    val outlineWidthRatio: Float = 0.28f
)

class ArtworkRepository(
    private val context: Context,
    private val dao: ArtworkDao
) {
    private val ioMutex = Mutex()
    private val brushPrefsMutex = Mutex()
    private val palettesMutex = Mutex()
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val artworks: Flow<List<ArtworkEntity>> = dao.observeAll()

    private fun projectDir(id: String): File {
        return File(context.filesDir, "artworks/$id").apply { mkdirs() }
    }

    suspend fun createNewProject(
        title: String,
        width: Int,
        height: Int,
        backgroundStyle: CanvasBackgroundStyle,
        requestedExportWidth: Int? = null,
        requestedExportHeight: Int? = null
    ): ArtworkEntity = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val dir = projectDir(id)

        val baseBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val layerId = UUID.randomUUID().toString()
        val layer = CanvasLayer(id = layerId, name = "Capa 1", bitmap = baseBitmap)

        val thumbFile = File(dir, "thumbnail.png")
        val composite = compositeLayers(listOf(layer), width, height, backgroundStyle)
        saveBitmapPng(composite, thumbFile)
        composite.recycle()

        saveLayerFiles(dir, listOf(layer))
        if (maxOf(requestedExportWidth ?: 0, requestedExportHeight ?: 0) > maxOf(width, height)) {
            writeExportTargetFile(dir, requestedExportWidth, requestedExportHeight)
        }

        val entity = ArtworkEntity(
            id = id,
            title = title,
            width = width,
            height = height,
            backgroundStyle = backgroundStyle.name,
            layerCount = 1,
            strokeCount = 0,
            thumbnailPath = thumbFile.absolutePath,
            createdAt = now,
            updatedAt = now
        )
        dao.upsert(entity)
        baseBitmap.recycle()
        entity
    }

    suspend fun createProjectFromImageUri(uri: Uri, title: String): ArtworkEntity? = withContext(Dispatchers.IO) {
        val decoded = decodeUriBitmap(uri, maxDimension = 1440) ?: return@withContext null
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val dir = projectDir(id)

        val lineartLayer = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
        val layers = listOf(
            CanvasLayer(id = UUID.randomUUID().toString(), name = "Imagen base", bitmap = decoded),
            CanvasLayer(id = UUID.randomUUID().toString(), name = "Capa de dibujo", bitmap = lineartLayer)
        )

        val thumbFile = File(dir, "thumbnail.png")
        val composite = compositeLayers(layers, decoded.width, decoded.height, CanvasBackgroundStyle.WHITE)
        saveBitmapPng(composite, thumbFile)
        composite.recycle()

        saveLayerFiles(dir, layers)

        val entity = ArtworkEntity(
            id = id,
            title = title,
            width = decoded.width,
            height = decoded.height,
            backgroundStyle = CanvasBackgroundStyle.WHITE.name,
            layerCount = layers.size,
            strokeCount = 0,
            thumbnailPath = thumbFile.absolutePath,
            createdAt = now,
            updatedAt = now
        )
        dao.upsert(entity)
        decoded.recycle()
        lineartLayer.recycle()
        entity
    }

    suspend fun loadProject(id: String): LoadedProject? = withContext(Dispatchers.IO) {
        val entity = dao.getById(id) ?: return@withContext null
        val dir = projectDir(id)
        val manifestFile = File(dir, "layers.json")
        val bgStyle = runCatching {
            CanvasBackgroundStyle.valueOf(entity.backgroundStyle)
        }.getOrDefault(CanvasBackgroundStyle.WHITE)

        val loadedLayers = mutableListOf<CanvasLayer>()
        if (manifestFile.exists()) {
            val array = JSONArray(manifestFile.readText())
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val layerId = obj.getString("id")
                val pngFile = File(dir, "layer_$layerId.png")
                val bitmap = if (pngFile.exists()) {
                    BitmapFactory.decodeFile(pngFile.absolutePath)?.copy(Bitmap.Config.ARGB_8888, true)
                } else null
                val safeBitmap = bitmap ?: Bitmap.createBitmap(entity.width, entity.height, Bitmap.Config.ARGB_8888)
                val blend = runCatching {
                    LayerBlendMode.valueOf(obj.optString("blendMode", LayerBlendMode.NORMAL.name))
                }.getOrDefault(LayerBlendMode.NORMAL)

                val filterTypeName = obj.optString("filterType", "")
                val parsedFilter = if (filterTypeName.isNotEmpty()) {
                    runCatching {
                        AppliedLayerFilter(
                            filterType = FilterType.valueOf(filterTypeName),
                            intensity = obj.optDouble("filterIntensity", 0.6).toFloat().coerceIn(0.05f, 1f)
                        )
                    }.getOrNull()
                } else null

                val vecFile = File(dir, "vectors_$layerId.json")
                val vectorElements = if (vecFile.exists()) {
                    runCatching { VectorJsonCodec.decode(vecFile.readText()) }.getOrDefault(emptyList())
                } else emptyList()
                val vecBaseFile = File(dir, "vecbase_$layerId.png")
                val vectorBaseBitmap = if (vectorElements.isNotEmpty() && vecBaseFile.exists()) {
                    BitmapFactory.decodeFile(vecBaseFile.absolutePath)?.copy(Bitmap.Config.ARGB_8888, true)
                } else null

                loadedLayers.add(
                    CanvasLayer(
                        id = layerId,
                        name = obj.optString("name", "Capa ${i + 1}"),
                        bitmap = safeBitmap,
                        isVisible = obj.optBoolean("isVisible", true),
                        opacity = obj.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f),
                        blendMode = blend,
                        alphaLock = obj.optBoolean("alphaLock", false),
                        clippedToBelow = obj.optBoolean("clippedToBelow", false),
                        isReference = obj.optBoolean("isReference", false),
                        folderId = obj.optString("folderId", "").takeIf { it.isNotEmpty() },
                        activeFilter = parsedFilter,
                        vectorElements = vectorElements,
                        vectorBaseBitmap = vectorBaseBitmap
                    )
                )
            }
        }

        if (loadedLayers.isEmpty()) {
            loadedLayers.add(
                CanvasLayer(
                    id = UUID.randomUUID().toString(),
                    name = "Capa 1",
                    bitmap = Bitmap.createBitmap(entity.width, entity.height, Bitmap.Config.ARGB_8888)
                )
            )
        }

        val loadedFolders = mutableListOf<LayerFolder>()
        val foldersFile = File(dir, "folders.json")
        if (foldersFile.exists()) {
            runCatching {
                val arr = JSONArray(foldersFile.readText())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    loadedFolders.add(
                        LayerFolder(
                            id = obj.getString("id"),
                            name = obj.optString("name", "Carpeta ${i + 1}"),
                            isVisible = obj.optBoolean("isVisible", true),
                            isExpanded = obj.optBoolean("isExpanded", true),
                            opacity = obj.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f)
                        )
                    )
                }
            }
        }

        val timelapseDir = File(dir, "timelapse")
        val frames = if (timelapseDir.exists()) {
            timelapseDir.listFiles { f -> f.extension == "jpg" }
                ?.sortedBy { it.name }
                ?: emptyList()
        } else emptyList()

        val activeLayerFile = File(dir, "active_layer.txt")
        val savedActiveLayerId = if (activeLayerFile.exists()) {
            runCatching { activeLayerFile.readText().trim().takeIf { it.isNotEmpty() } }.getOrNull()
        } else null
        val savedExportTarget = readExportTargetFile(dir)

        LoadedProject(
            entity = entity,
            backgroundStyle = bgStyle,
            layers = loadedLayers,
            folders = loadedFolders,
            timelapseFrames = frames,
            activeLayerId = savedActiveLayerId,
            requestedExportWidth = savedExportTarget?.first,
            requestedExportHeight = savedExportTarget?.second
        )
    }

    suspend fun loadExportTarget(id: String): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        readExportTargetFile(File(context.filesDir, "artworks/$id"))
    }

    suspend fun saveProjectState(
        entity: ArtworkEntity,
        backgroundStyle: CanvasBackgroundStyle,
        layers: List<CanvasLayer>,
        strokeCount: Int,
        drawingDurationMs: Long = entity.drawingDurationMs,
        folders: List<LayerFolder> = emptyList(),
        activeLayerId: String? = null
    ): ArtworkEntity = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val dir = projectDir(entity.id)
            saveLayerFiles(dir, layers, folders, activeLayerId)

            val thumbFile = File(dir, "thumbnail.png")
            val composite = compositeLayers(layers, entity.width, entity.height, backgroundStyle, folders = folders)
            val thumbScaled = scaleDownBitmap(composite, 512)
            saveBitmapPng(thumbScaled, thumbFile)
            if (thumbScaled != composite) thumbScaled.recycle()
            composite.recycle()

            val updated = entity.copy(
                width = entity.width,
                height = entity.height,
                backgroundStyle = backgroundStyle.name,
                layerCount = layers.size,
                strokeCount = strokeCount,
                thumbnailPath = thumbFile.absolutePath,
                updatedAt = System.currentTimeMillis(),
                drawingDurationMs = drawingDurationMs.coerceAtLeast(entity.drawingDurationMs)
            )
            dao.upsert(updated)
            updated
        }
    }

    suspend fun saveActiveLayerId(projectId: String, activeLayerId: String) = withContext(Dispatchers.IO) {
        if (activeLayerId.isBlank()) return@withContext
        ioMutex.withLock {
            dao.getById(projectId) ?: return@withLock
            writeActiveLayerIdFile(projectDir(projectId), activeLayerId)
        }
    }

    suspend fun persistStructureSnapshot(
        projectId: String,
        backgroundStyle: CanvasBackgroundStyle,
        layerMetas: List<LayerMetadataSnapshot>,
        folders: List<LayerFolder>,
        strokeCount: Int,
        drawingDurationMs: Long,
        activeLayerId: String? = null
    ) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val existing = dao.getById(projectId) ?: return@withLock
            val dir = projectDir(projectId)
            writeMetadataFiles(dir, layerMetas, folders, activeLayerId)
            dao.upsert(
                existing.copy(
                    backgroundStyle = backgroundStyle.name,
                    layerCount = layerMetas.size,
                    strokeCount = maxOf(existing.strokeCount, strokeCount),
                    drawingDurationMs = maxOf(existing.drawingDurationMs, drawingDurationMs),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun persistLayerPngAndStructure(
        projectId: String,
        layerId: String,
        bitmapCopy: Bitmap,
        backgroundStyle: CanvasBackgroundStyle,
        layerMetas: List<LayerMetadataSnapshot>,
        folders: List<LayerFolder>,
        strokeCount: Int,
        drawingDurationMs: Long,
        activeLayerId: String? = null,
        vectorElements: List<VectorElement>? = null,
        vectorBaseCopy: Bitmap? = null
    ) = withContext(Dispatchers.IO) {
        try {
            ioMutex.withLock {
                val existing = dao.getById(projectId) ?: return@withLock
                val dir = projectDir(projectId)
                saveBitmapPng(bitmapCopy, File(dir, "layer_$layerId.png"))
                if (vectorElements != null) {
                    writeLayerVectorFiles(dir, layerId, vectorElements, vectorBaseCopy)
                }
                writeMetadataFiles(dir, layerMetas, folders, activeLayerId)
                dao.upsert(
                    existing.copy(
                        backgroundStyle = backgroundStyle.name,
                        layerCount = layerMetas.size,
                        strokeCount = maxOf(existing.strokeCount, strokeCount),
                        drawingDurationMs = maxOf(existing.drawingDurationMs, drawingDurationMs),
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        } finally {
            if (!bitmapCopy.isRecycled) {
                bitmapCopy.recycle()
            }
            if (vectorBaseCopy != null && !vectorBaseCopy.isRecycled) {
                vectorBaseCopy.recycle()
            }
        }
    }

    suspend fun saveFilterBaseBitmap(projectId: String, layerId: String, bitmapCopy: Bitmap) = withContext(Dispatchers.IO) {
        try {
            ioMutex.withLock {
                if (bitmapCopy.isRecycled) return@withLock
                dao.getById(projectId) ?: return@withLock
                val dir = projectDir(projectId)
                saveBitmapPng(bitmapCopy, File(dir, "filter_base_$layerId.png"))
            }
        } finally {
            if (!bitmapCopy.isRecycled) {
                bitmapCopy.recycle()
            }
        }
    }

    suspend fun loadFilterBaseBitmap(projectId: String, layerId: String): Bitmap? = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val file = File(projectDir(projectId), "filter_base_$layerId.png")
            if (!file.exists()) return@withLock null
            BitmapFactory.decodeFile(file.absolutePath)?.copy(Bitmap.Config.ARGB_8888, true)
        }
    }

    suspend fun deleteFilterBaseBitmap(projectId: String, layerId: String) = withContext(Dispatchers.IO) {
        ioMutex.withLock {
            val file = File(projectDir(projectId), "filter_base_$layerId.png")
            if (file.exists()) file.delete()
        }
    }

    suspend fun updateDrawingDuration(projectId: String, durationMs: Long) = withContext(Dispatchers.IO) {
        val existing = dao.getById(projectId) ?: return@withContext
        val nextDuration = durationMs.coerceAtLeast(existing.drawingDurationMs)
        dao.updateDrawingDuration(projectId, nextDuration, System.currentTimeMillis())
    }

    fun flushProjectSnapshotAsync(
        entity: ArtworkEntity,
        backgroundStyle: CanvasBackgroundStyle,
        layerMetas: List<LayerMetadataSnapshot>,
        dirtyLayerCopies: Map<String, Bitmap>,
        allLayerCopies: List<CanvasLayer>,
        folders: List<LayerFolder>,
        strokeCount: Int,
        drawingDurationMs: Long,
        activeLayerId: String? = null,
        dirtyVectors: Map<String, Pair<List<VectorElement>, Bitmap?>> = emptyMap()
    ): Job {
        return persistenceScope.launch {
            withContext(NonCancellable) {
                try {
                    ioMutex.withLock {
                        val existing = dao.getById(entity.id) ?: return@withLock
                        val dir = projectDir(entity.id)
                        dirtyLayerCopies.forEach { (layerId, bmp) ->
                            if (!bmp.isRecycled) {
                                saveBitmapPng(bmp, File(dir, "layer_$layerId.png"))
                            }
                        }
                        dirtyVectors.forEach { (layerId, pair) ->
                            writeLayerVectorFiles(dir, layerId, pair.first, pair.second)
                        }
                        writeMetadataFiles(dir, layerMetas, folders, activeLayerId)

                        val thumbFile = File(dir, "thumbnail.png")
                        if (allLayerCopies.isNotEmpty() && allLayerCopies.all { !it.bitmap.isRecycled }) {
                            val composite = compositeLayers(
                                allLayerCopies,
                                entity.width,
                                entity.height,
                                backgroundStyle,
                                folders = folders
                            )
                            val thumbScaled = scaleDownBitmap(composite, 512)
                            saveBitmapPng(thumbScaled, thumbFile)
                            if (thumbScaled != composite) thumbScaled.recycle()
                            composite.recycle()
                        }

                        dao.upsert(
                            existing.copy(
                                width = entity.width,
                                height = entity.height,
                                backgroundStyle = backgroundStyle.name,
                                layerCount = layerMetas.size,
                                strokeCount = maxOf(existing.strokeCount, strokeCount),
                                drawingDurationMs = maxOf(existing.drawingDurationMs, drawingDurationMs),
                                thumbnailPath = thumbFile.absolutePath,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                } finally {
                    dirtyLayerCopies.values.forEach { if (!it.isRecycled) it.recycle() }
                    allLayerCopies.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                }
            }
        }
    }

    fun refreshThumbnailAndEntityAsync(
        entity: ArtworkEntity,
        backgroundStyle: CanvasBackgroundStyle,
        allLayerCopies: List<CanvasLayer>,
        folders: List<LayerFolder>,
        strokeCount: Int,
        drawingDurationMs: Long
    ): Job {
        return persistenceScope.launch {
            withContext(NonCancellable) {
                try {
                    ioMutex.withLock {
                        val existing = dao.getById(entity.id) ?: return@withLock
                        val dir = projectDir(entity.id)
                        val thumbFile = File(dir, "thumbnail.png")
                        if (allLayerCopies.isNotEmpty() && allLayerCopies.all { !it.bitmap.isRecycled }) {
                            val composite = compositeLayers(
                                allLayerCopies,
                                entity.width,
                                entity.height,
                                backgroundStyle,
                                folders = folders
                            )
                            val thumbScaled = scaleDownBitmap(composite, 512)
                            saveBitmapPng(thumbScaled, thumbFile)
                            if (thumbScaled != composite) thumbScaled.recycle()
                            composite.recycle()
                        }
                        dao.upsert(
                            existing.copy(
                                backgroundStyle = backgroundStyle.name,
                                layerCount = allLayerCopies.size.coerceAtLeast(existing.layerCount),
                                strokeCount = maxOf(existing.strokeCount, strokeCount),
                                drawingDurationMs = maxOf(existing.drawingDurationMs, drawingDurationMs),
                                thumbnailPath = thumbFile.absolutePath,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                } finally {
                    allLayerCopies.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                }
            }
        }
    }

    suspend fun appendTimelapseFrame(projectId: String, frameIndex: Int, composite: Bitmap): File =
        withContext(Dispatchers.IO) {
            val timelapseDir = File(projectDir(projectId), "timelapse").apply { mkdirs() }
            val file = File(timelapseDir, "frame_%05d.jpg".format(frameIndex))
            val scaled = scaleDownBitmap(composite, 640)
            FileOutputStream(file).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            if (scaled != composite) scaled.recycle()
            file
        }

    suspend fun renameArtwork(id: String, newTitle: String) = withContext(Dispatchers.IO) {
        val existing = dao.getById(id) ?: return@withContext
        dao.upsert(existing.copy(title = newTitle.trim().ifEmpty { existing.title }))
    }

    suspend fun duplicateArtwork(id: String): ArtworkEntity? = withContext(Dispatchers.IO) {
        val loaded = loadProject(id) ?: return@withContext null
        val newId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val dir = projectDir(newId)
        saveLayerFiles(dir, loaded.layers, loaded.folders, loaded.activeLayerId)
        val srcDir = File(context.filesDir, "artworks/$id")
        if (srcDir.exists()) {
            loaded.layers.forEach { layer ->
                val srcFilterBase = File(srcDir, "filter_base_${layer.id}.png")
                if (srcFilterBase.exists()) {
                    srcFilterBase.copyTo(File(dir, srcFilterBase.name), overwrite = true)
                }
            }
            val srcExportTarget = File(srcDir, "export_target.txt")
            if (srcExportTarget.exists()) {
                srcExportTarget.copyTo(File(dir, srcExportTarget.name), overwrite = true)
            }
        }

        val thumbFile = File(dir, "thumbnail.png")
        val composite = compositeLayers(
            loaded.layers,
            loaded.entity.width,
            loaded.entity.height,
            loaded.backgroundStyle,
            folders = loaded.folders
        )
        val thumbScaled = scaleDownBitmap(composite, 512)
        saveBitmapPng(thumbScaled, thumbFile)
        if (thumbScaled != composite) thumbScaled.recycle()
        composite.recycle()

        loaded.layers.forEach { it.bitmap.recycle() }

        val copyEntity = loaded.entity.copy(
            id = newId,
            title = "${loaded.entity.title} (Copia)",
            thumbnailPath = thumbFile.absolutePath,
            createdAt = now,
            updatedAt = now
        )
        dao.upsert(copyEntity)
        copyEntity
    }

    suspend fun deleteArtwork(id: String) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
        projectDir(id).deleteRecursively()
    }

    suspend fun decodeUriBitmap(uri: Uri, maxDimension: Int = 1440): Bitmap? = withContext(Dispatchers.IO) {
        val raw = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                }
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }
        }.getOrNull() ?: return@withContext null

        val mutable = if (raw.isMutable && raw.config == Bitmap.Config.ARGB_8888) {
            raw
        } else {
            raw.copy(Bitmap.Config.ARGB_8888, true).also { raw.recycle() }
        }

        val scaled = scaleDownBitmap(mutable, maxDimension)
        if (scaled != mutable) {
            mutable.recycle()
        }
        val finalMutable = if (scaled.isMutable) scaled else scaled.copy(Bitmap.Config.ARGB_8888, true).also { scaled.recycle() }
        finalMutable
    }

    suspend fun exportToGallery(
        bitmap: Bitmap,
        title: String,
        asPng: Boolean = true,
        jpegQuality: JpegExportQuality = JpegExportQuality.HIGH,
        jpegQualityPercentOverride: Int? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val safeTitle = title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "duzpaint_art" }
        val ext = if (asPng) "png" else "jpg"
        val mime = if (asPng) "image/png" else "image/jpeg"
        val fileName = "${safeTitle}_${System.currentTimeMillis()}.$ext"
        val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (asPng) 100 else (jpegQualityPercentOverride ?: jpegQuality.compressQuality).coerceIn(10, 100)
        val exportBitmap = prepareBitmapForExport(bitmap, asPng, jpegQuality)

        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DuzPaint")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri == null) {
                false
            } else {
                val ok = runCatching {
                    resolver.openOutputStream(uri)?.use { out ->
                        exportBitmap.compress(format, quality, out)
                    } ?: false
                }.getOrDefault(false)
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                ok
            }
        } else {
            val outDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
            val outFile = File(outDir, fileName)
            runCatching {
                FileOutputStream(outFile).use { out -> exportBitmap.compress(format, quality, out) }
            }.isSuccess
        }
        if (exportBitmap != bitmap) exportBitmap.recycle()
        result
    }

    suspend fun createShareUri(
        bitmap: Bitmap,
        title: String,
        asPng: Boolean = true,
        jpegQuality: JpegExportQuality = JpegExportQuality.HIGH,
        jpegQualityPercentOverride: Int? = null
    ): Uri? =
        withContext(Dispatchers.IO) {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val ext = if (asPng) "png" else "jpg"
            val file = File(exportDir, "share_${title.hashCode()}.$ext")
            val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            val quality = if (asPng) 100 else (jpegQualityPercentOverride ?: jpegQuality.compressQuality).coerceIn(10, 100)
            val exportBitmap = prepareBitmapForExport(bitmap, asPng, jpegQuality)
            val saved = runCatching {
                FileOutputStream(file).use { out -> exportBitmap.compress(format, quality, out) }
            }.isSuccess
            if (exportBitmap != bitmap) exportBitmap.recycle()
            if (!saved) return@withContext null
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }

    suspend fun exportSvgToGallery(
        svgContent: String,
        title: String
    ): Boolean = withContext(Dispatchers.IO) {
        val safeTitle = title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "duzpaint_vector" }
        val fileName = "${safeTitle}_${System.currentTimeMillis()}.svg"
        val bytes = svgContent.toByteArray(Charsets.UTF_8)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "image/svg+xml")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/DuzPaint")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
            val ok = runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    true
                } ?: false
            }.getOrDefault(false)
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            ok
        } else {
            val outDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
            val outFile = File(outDir, fileName)
            runCatching {
                FileOutputStream(outFile).use { out -> out.write(bytes) }
            }.isSuccess
        }
    }

    suspend fun createShareSvgUri(
        svgContent: String,
        title: String
    ): Uri? = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, "share_${title.hashCode()}.svg")
        val saved = runCatching {
            FileOutputStream(file).use { out -> out.write(svgContent.toByteArray(Charsets.UTF_8)) }
        }.isSuccess
        if (!saved) return@withContext null
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun exportVideoToGallery(videoFile: File, title: String): Boolean = withContext(Dispatchers.IO) {
        if (!videoFile.exists() || videoFile.length() == 0L) return@withContext false
        val safeTitle = title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "duzpaint_timelapse" }
        val fileName = "${safeTitle}_timelapse_${System.currentTimeMillis()}.mp4"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/DuzPaint")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
            val ok = runCatching {
                resolver.openOutputStream(uri)?.use { out ->
                    videoFile.inputStream().use { input -> input.copyTo(out) }
                } != null
            }.getOrDefault(false)
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            ok
        } else {
            val outDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
            val outFile = File(outDir, fileName)
            runCatching {
                videoFile.copyTo(outFile, overwrite = true)
            }.isSuccess
        }
    }

    suspend fun createShareVideoUri(videoFile: File): Uri? = withContext(Dispatchers.IO) {
        if (!videoFile.exists() || videoFile.length() == 0L) return@withContext null
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", videoFile)
    }

    private fun saveLayerFiles(
        dir: File,
        layers: List<CanvasLayer>,
        folders: List<LayerFolder> = emptyList(),
        activeLayerId: String? = null
    ) {
        layers.forEach { layer ->
            val pngFile = File(dir, "layer_${layer.id}.png")
            saveBitmapPng(layer.bitmap, pngFile)
            writeLayerVectorFiles(dir, layer.id, layer.vectorElements, layer.vectorBaseBitmap)
        }
        val metas = layers.map {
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
        writeMetadataFiles(dir, metas, folders, activeLayerId)
    }

    private fun writeLayerVectorFiles(
        dir: File,
        layerId: String,
        elements: List<VectorElement>,
        baseBitmap: Bitmap?
    ) {
        val vecFile = File(dir, "vectors_$layerId.json")
        val baseFile = File(dir, "vecbase_$layerId.png")
        if (elements.isEmpty()) {
            if (vecFile.exists()) vecFile.delete()
            if (baseFile.exists()) baseFile.delete()
            return
        }
        writeTextAtomically(vecFile, VectorJsonCodec.encode(elements))
        if (baseBitmap != null && !baseBitmap.isRecycled) {
            saveBitmapPng(baseBitmap, baseFile)
        } else if (baseFile.exists()) {
            baseFile.delete()
        }
    }

    private fun writeActiveLayerIdFile(dir: File, activeLayerId: String?) {
        val clean = activeLayerId?.trim().orEmpty()
        if (clean.isNotEmpty()) {
            writeTextAtomically(File(dir, "active_layer.txt"), clean)
        }
    }

    private fun writeExportTargetFile(dir: File, width: Int?, height: Int?) {
        val w = width?.takeIf { it > 0 } ?: return
        val h = height?.takeIf { it > 0 } ?: return
        writeTextAtomically(File(dir, "export_target.txt"), "$w,$h")
    }

    private fun readExportTargetFile(dir: File): Pair<Int, Int>? {
        val file = File(dir, "export_target.txt")
        if (!file.exists()) return null
        return runCatching {
            val parts = file.readText().trim().split(',')
            if (parts.size != 2) return null
            val w = parts[0].toIntOrNull()?.takeIf { it > 0 } ?: return null
            val h = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
            w to h
        }.getOrNull()
    }

    private fun writeMetadataFiles(
        dir: File,
        layerMetas: List<LayerMetadataSnapshot>,
        folders: List<LayerFolder>,
        activeLayerId: String? = null
    ) {
        val validIds = layerMetas.map { "layer_${it.id}.png" }.toSet()
        dir.listFiles { f -> f.name.startsWith("layer_") && f.extension == "png" }
            ?.forEach { file -> if (file.name !in validIds) file.delete() }
        val validBaseIds = layerMetas.map { "filter_base_${it.id}.png" }.toSet()
        dir.listFiles { f -> f.name.startsWith("filter_base_") && f.extension == "png" }
            ?.forEach { file -> if (file.name !in validBaseIds) file.delete() }
        val validVecIds = layerMetas.map { "vectors_${it.id}.json" }.toSet()
        dir.listFiles { f -> f.name.startsWith("vectors_") && f.extension == "json" }
            ?.forEach { file -> if (file.name !in validVecIds) file.delete() }
        val validVecBaseIds = layerMetas.map { "vecbase_${it.id}.png" }.toSet()
        dir.listFiles { f -> f.name.startsWith("vecbase_") && f.extension == "png" }
            ?.forEach { file -> if (file.name !in validVecBaseIds) file.delete() }

        val array = JSONArray()
        layerMetas.forEach { layer ->
            array.put(
                JSONObject().apply {
                    put("id", layer.id)
                    put("name", layer.name)
                    put("isVisible", layer.isVisible)
                    put("opacity", layer.opacity.toDouble())
                    put("blendMode", layer.blendMode.name)
                    put("alphaLock", layer.alphaLock)
                    put("clippedToBelow", layer.clippedToBelow)
                    put("isReference", layer.isReference)
                    put("folderId", layer.folderId ?: "")
                    put("filterType", layer.activeFilter?.filterType?.name ?: "")
                    put("filterIntensity", (layer.activeFilter?.intensity ?: 0f).toDouble())
                }
            )
        }
        writeTextAtomically(File(dir, "layers.json"), array.toString())

        val folderArray = JSONArray()
        folders.forEach { folder ->
            folderArray.put(
                JSONObject().apply {
                    put("id", folder.id)
                    put("name", folder.name)
                    put("isVisible", folder.isVisible)
                    put("isExpanded", folder.isExpanded)
                    put("opacity", folder.opacity.toDouble())
                }
            )
        }
        writeTextAtomically(File(dir, "folders.json"), folderArray.toString())
        writeActiveLayerIdFile(dir, activeLayerId)
    }

    suspend fun loadBrushState(): SavedBrushState? = withContext(Dispatchers.IO) {
        brushPrefsMutex.withLock {
            val file = File(context.filesDir, "brush_state.json")
            if (!file.exists()) return@withLock null
            runCatching {
                val obj = JSONObject(file.readText())
                val perBrush = mutableMapOf<String, SavedBrushSetting>()
                val perObj = obj.optJSONObject("perBrushSettings")
                if (perObj != null) {
                    val keys = perObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val item = perObj.optJSONObject(key) ?: continue
                        perBrush[key] = SavedBrushSetting(
                            size = item.optDouble("size", 16.0).toFloat().coerceIn(1f, 220f),
                            opacity = item.optDouble("opacity", 1.0).toFloat().coerceIn(0.02f, 1f),
                            hardness = if (item.has("hardness") && !item.isNull("hardness")) item.optDouble("hardness").toFloat().coerceIn(0.05f, 1f) else null,
                            spacing = if (item.has("spacing") && !item.isNull("spacing")) item.optDouble("spacing").toFloat().coerceIn(0.03f, 1f) else null,
                            scatter = if (item.has("scatter") && !item.isNull("scatter")) item.optDouble("scatter").toFloat().coerceIn(0f, 1f) else null,
                            defaultOpacity = if (item.has("defaultOpacity") && !item.isNull("defaultOpacity")) item.optDouble("defaultOpacity").toFloat().coerceIn(0.05f, 1f) else null,
                            taperStart = if (item.has("taperStart") && !item.isNull("taperStart")) item.optDouble("taperStart").toFloat().coerceIn(0f, 1f) else null
                        )
                    }
                }
                val perEraser = mutableMapOf<String, SavedBrushSetting>()
                val perEraserObj = obj.optJSONObject("perEraserSettings")
                if (perEraserObj != null) {
                    val keys = perEraserObj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val item = perEraserObj.optJSONObject(key) ?: continue
                        perEraser[key] = SavedBrushSetting(
                            size = item.optDouble("size", 36.0).toFloat().coerceIn(1f, 220f),
                            opacity = item.optDouble("opacity", 1.0).toFloat().coerceIn(0.02f, 1f),
                            hardness = if (item.has("hardness") && !item.isNull("hardness")) item.optDouble("hardness").toFloat().coerceIn(0.05f, 1f) else null,
                            spacing = if (item.has("spacing") && !item.isNull("spacing")) item.optDouble("spacing").toFloat().coerceIn(0.03f, 1f) else null,
                            scatter = if (item.has("scatter") && !item.isNull("scatter")) item.optDouble("scatter").toFloat().coerceIn(0f, 1f) else null,
                            defaultOpacity = if (item.has("defaultOpacity") && !item.isNull("defaultOpacity")) item.optDouble("defaultOpacity").toFloat().coerceIn(0.05f, 1f) else null,
                            taperStart = if (item.has("taperStart") && !item.isNull("taperStart")) item.optDouble("taperStart").toFloat().coerceIn(0f, 1f) else null
                        )
                    }
                }
                val loadedBrushStab = obj.optInt("stabilizerLevel", 4).coerceIn(0, 10)
                val loadedEraserStab = obj.optInt("eraserStabilizerLevel", loadedBrushStab).coerceIn(0, 10)
                SavedBrushState(
                    activeBrushId = obj.optString("activeBrushId", "hard_marker"),
                    activeEngineType = obj.optString("activeEngineType", "SOLID_ROUND"),
                    activeStrokeLabel = obj.optString("activeStrokeLabel", "Trazo Sólido Continuo"),
                    brushSize = obj.optDouble("brushSize", 16.0).toFloat().coerceIn(1f, 220f),
                    brushOpacity = obj.optDouble("brushOpacity", 1.0).toFloat().coerceIn(0.02f, 1f),
                    eraserSize = obj.optDouble("eraserSize", 36.0).toFloat().coerceIn(1f, 220f),
                    eraserOpacity = obj.optDouble("eraserOpacity", 1.0).toFloat().coerceIn(0.02f, 1f),
                    stabilizerLevel = loadedBrushStab,
                    perBrushSettings = perBrush,
                    activeEraserBrushId = obj.optString("activeEraserBrushId", "hard_marker"),
                    activeEraserEngineType = obj.optString("activeEraserEngineType", "SOLID_ROUND"),
                    activeEraserStrokeLabel = obj.optString("activeEraserStrokeLabel", "Trazo Sólido Continuo"),
                    perEraserSettings = perEraser,
                    eraserStabilizerLevel = loadedEraserStab,
                    outlineColorInt = obj.optInt("outlineColorInt", android.graphics.Color.BLACK),
                    outlineWidthRatio = obj.optDouble("outlineWidthRatio", 0.28).toFloat().coerceIn(0.08f, 0.80f)
                )
            }.getOrNull()
        }
    }

    fun saveBrushStateAsync(state: SavedBrushState): Job {
        return persistenceScope.launch {
            withContext(NonCancellable) {
                brushPrefsMutex.withLock {
                    val file = File(context.filesDir, "brush_state.json")
                    fun SavedBrushSetting.toJson(): JSONObject = JSONObject().apply {
                        put("size", size.toDouble())
                        put("opacity", opacity.toDouble())
                        hardness?.let { put("hardness", it.toDouble()) }
                        spacing?.let { put("spacing", it.toDouble()) }
                        scatter?.let { put("scatter", it.toDouble()) }
                        defaultOpacity?.let { put("defaultOpacity", it.toDouble()) }
                        taperStart?.let { put("taperStart", it.toDouble()) }
                    }
                    val perObj = JSONObject()
                    state.perBrushSettings.forEach { (id, setting) ->
                        perObj.put(id, setting.toJson())
                    }
                    val perEraserObj = JSONObject()
                    state.perEraserSettings.forEach { (id, setting) ->
                        perEraserObj.put(id, setting.toJson())
                    }
                    val root = JSONObject().apply {
                        put("activeBrushId", state.activeBrushId)
                        put("activeEngineType", state.activeEngineType)
                        put("activeStrokeLabel", state.activeStrokeLabel)
                        put("brushSize", state.brushSize.toDouble())
                        put("brushOpacity", state.brushOpacity.toDouble())
                        put("eraserSize", state.eraserSize.toDouble())
                        put("eraserOpacity", state.eraserOpacity.toDouble())
                        put("stabilizerLevel", state.stabilizerLevel)
                        put("eraserStabilizerLevel", state.eraserStabilizerLevel)
                        put("perBrushSettings", perObj)
                        put("activeEraserBrushId", state.activeEraserBrushId)
                        put("activeEraserEngineType", state.activeEraserEngineType)
                        put("activeEraserStrokeLabel", state.activeEraserStrokeLabel)
                        put("perEraserSettings", perEraserObj)
                        put("outlineColorInt", state.outlineColorInt)
                        put("outlineWidthRatio", state.outlineWidthRatio.toDouble())
                    }
                    writeTextAtomically(file, root.toString())
                }
            }
        }
    }

    suspend fun loadCustomPalettes(): List<com.example.model.CustomColorPalette> = withContext(Dispatchers.IO) {
        palettesMutex.withLock {
            val file = File(context.filesDir, "custom_palettes.json")
            if (!file.exists()) return@withLock emptyList()
            runCatching {
                val arr = JSONArray(file.readText())
                val out = ArrayList<com.example.model.CustomColorPalette>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val colorsArr = obj.optJSONArray("colors") ?: JSONArray()
                    val colors = ArrayList<Int>(colorsArr.length())
                    for (j in 0 until colorsArr.length()) {
                        colors.add(colorsArr.optInt(j))
                    }
                    out.add(
                        com.example.model.CustomColorPalette(
                            id = id,
                            name = name,
                            colorsArgb = colors,
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
                out
            }.getOrDefault(emptyList())
        }
    }

    fun saveCustomPalettesAsync(palettes: List<com.example.model.CustomColorPalette>): Job {
        return persistenceScope.launch {
            withContext(NonCancellable) {
                palettesMutex.withLock {
                    val file = File(context.filesDir, "custom_palettes.json")
                    val arr = JSONArray()
                    palettes.forEach { palette ->
                        val colorsArr = JSONArray()
                        palette.colorsArgb.forEach { colorsArr.put(it) }
                        arr.put(
                            JSONObject().apply {
                                put("id", palette.id)
                                put("name", palette.name)
                                put("colors", colorsArr)
                                put("createdAt", palette.createdAt)
                            }
                        )
                    }
                    writeTextAtomically(file, arr.toString())
                }
            }
        }
    }

    private fun writeTextAtomically(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }

    private fun saveBitmapPng(bitmap: Bitmap, file: File) {
        if (bitmap.isRecycled) return
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(tmp).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.fd.sync()
        }
        if (!tmp.renameTo(file)) {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            tmp.delete()
        }
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        if (bitmap.isRecycled) return bitmap
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val nw = (w * ratio).toInt().coerceAtLeast(1)
        val nh = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, nw, nh, true)
    }

    companion object {
        fun prepareBitmapForExport(
            bitmap: Bitmap,
            asPng: Boolean,
            jpegQuality: JpegExportQuality
        ): Bitmap {
            if (asPng || bitmap.isRecycled) return bitmap
            val targetLongest = jpegQuality.targetLongestPx ?: return bitmap
            val w = bitmap.width
            val h = bitmap.height
            val longest = maxOf(w, h)
            if (longest <= 0 || longest >= targetLongest) return bitmap
            val ratio = targetLongest.toFloat() / longest.toFloat()
            val nw = (w * ratio).toInt().coerceAtLeast(1)
            val nh = (h * ratio).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(bitmap, nw, nh, true)
        }

        fun compositeLayers(
            layers: List<CanvasLayer>,
            width: Int,
            height: Int,
            backgroundStyle: CanvasBackgroundStyle,
            includeBackground: Boolean = true,
            folders: List<LayerFolder> = emptyList(),
            targetLongestPx: Int? = null
        ): Bitmap {
            return compositeLayersScaled(
                layers = layers,
                width = width,
                height = height,
                backgroundStyle = backgroundStyle,
                maxDim = targetLongestPx ?: maxOf(width, height).coerceAtLeast(1),
                includeBackground = includeBackground,
                folders = folders,
                allowUpscaleForVectors = targetLongestPx != null
            )
        }

        fun compositeLayersScaled(
            layers: List<CanvasLayer>,
            width: Int,
            height: Int,
            backgroundStyle: CanvasBackgroundStyle,
            maxDim: Int = 640,
            includeBackground: Boolean = true,
            folders: List<LayerFolder> = emptyList(),
            allowUpscaleForVectors: Boolean = false
        ): Bitmap {
            val safeW = width.coerceAtLeast(1)
            val safeH = height.coerceAtLeast(1)
            val longest = maxOf(safeW, safeH)
            val desiredScale = if (allowUpscaleForVectors) {
                (maxDim.toFloat() / longest.toFloat()).coerceIn(0.1f, 8f)
            } else {
                (maxDim.toFloat() / longest.toFloat()).coerceAtMost(1f)
            }
            val (out, scale) = try {
                val targetW = (safeW * desiredScale).toInt().coerceAtLeast(1)
                val targetH = (safeH * desiredScale).toInt().coerceAtLeast(1)
                Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888) to desiredScale
            } catch (_: OutOfMemoryError) {
                val fallbackDim = minOf(maxDim, maxOf(3840, longest))
                val fallbackScale = (fallbackDim.toFloat() / longest.toFloat()).coerceIn(0.1f, 4f)
                val fallbackBmp = try {
                    Bitmap.createBitmap(
                        (safeW * fallbackScale).toInt().coerceAtLeast(1),
                        (safeH * fallbackScale).toInt().coerceAtLeast(1),
                        Bitmap.Config.ARGB_8888
                    )
                } catch (_: OutOfMemoryError) {
                    Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
                }
                val actualScale = fallbackBmp.width.toFloat() / safeW.toFloat()
                fallbackBmp to actualScale
            }
            val canvas = Canvas(out)
            if (includeBackground && backgroundStyle != CanvasBackgroundStyle.TRANSPARENT) {
                canvas.drawColor(backgroundStyle.colorInt)
            }
            if (kotlin.math.abs(scale - 1f) > 0.001f) {
                canvas.scale(scale, scale)
            }
            val folderMap = folders.associateBy { it.id }
            fun effectiveVisible(l: CanvasLayer): Boolean {
                val folderVisible = l.folderId?.let { folderMap[it]?.isVisible } ?: true
                return l.isVisible && folderVisible && !l.bitmap.isRecycled
            }
            fun effectiveAlpha(l: CanvasLayer): Int {
                val folderOpacity = l.folderId?.let { folderMap[it]?.opacity } ?: 1f
                return (l.opacity * folderOpacity * 255).toInt().coerceIn(0, 255)
            }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            LayerBlendCompositor.drawLayerStack(
                canvas = canvas,
                layers = layers,
                width = safeW,
                height = safeH,
                isVisible = ::effectiveVisible,
                effectiveAlpha = ::effectiveAlpha,
                layerPaint = paint,
                drawLayerBitmap = { targetCanvas, layer, _, p ->
                    if (scale > 1.02f && layer.vectorElements.isNotEmpty()) {
                        VectorRenderer.drawLayerVectors(
                            canvas = targetCanvas,
                            layer = layer,
                            canvasWidth = safeW,
                            canvasHeight = safeH,
                            paint = p
                        )
                    } else if (!layer.bitmap.isRecycled) {
                        targetCanvas.drawBitmap(layer.bitmap, 0f, 0f, p)
                    }
                }
            )
            return out
        }

        fun sampleCompositePixelAt(
            layers: List<CanvasLayer>,
            width: Int,
            height: Int,
            x: Int,
            y: Int,
            backgroundStyle: CanvasBackgroundStyle,
            folders: List<LayerFolder> = emptyList()
        ): Int {
            val sx = x.coerceIn(0, (width - 1).coerceAtLeast(0))
            val sy = y.coerceIn(0, (height - 1).coerceAtLeast(0))
            val folderMap = folders.associateBy { it.id }
            fun effectiveVisible(l: CanvasLayer): Boolean {
                val folderVisible = l.folderId?.let { folderMap[it]?.isVisible } ?: true
                return l.isVisible && folderVisible && !l.bitmap.isRecycled
            }
            fun effectiveOpacity(l: CanvasLayer): Float {
                val folderOpacity = l.folderId?.let { folderMap[it]?.opacity } ?: 1f
                return (l.opacity * folderOpacity).coerceIn(0f, 1f)
            }
            fun readLayerPixel(l: CanvasLayer): IntArray {
                if (sx >= l.bitmap.width || sy >= l.bitmap.height) return intArrayOf(0, 0, 0, 0)
                val px = l.bitmap.getPixel(sx, sy)
                val op = effectiveOpacity(l)
                val a = (android.graphics.Color.alpha(px) / 255f) * op
                return intArrayOf(
                    (a * 255f + 0.5f).toInt().coerceIn(0, 255),
                    android.graphics.Color.red(px),
                    android.graphics.Color.green(px),
                    android.graphics.Color.blue(px)
                )
            }

            fun blendChannel(mode: LayerBlendMode, sc: Float, dc: Float): Float = when (mode) {
                LayerBlendMode.NORMAL, LayerBlendMode.SRC_ATOP, LayerBlendMode.XOR -> sc
                LayerBlendMode.MULTIPLY -> sc * dc
                LayerBlendMode.SCREEN -> sc + dc - sc * dc
                LayerBlendMode.OVERLAY -> if (dc < 0.5f) 2f * sc * dc else 1f - 2f * (1f - sc) * (1f - dc)
                LayerBlendMode.DARKEN -> minOf(sc, dc)
                LayerBlendMode.LIGHTEN -> maxOf(sc, dc)
                LayerBlendMode.ADD -> (sc + dc).coerceIn(0f, 1f)
            }

            fun blendPixel(
                dstA: Float, dstR: Float, dstG: Float, dstB: Float,
                srcA: Float, srcR: Float, srcG: Float, srcB: Float,
                mode: LayerBlendMode
            ): FloatArray {
                if (srcA <= 0f && mode != LayerBlendMode.SRC_ATOP) return floatArrayOf(dstA, dstR, dstG, dstB)
                return when (mode) {
                    LayerBlendMode.SRC_ATOP -> {
                        val outA = dstA
                        if (outA <= 0f) floatArrayOf(0f, 0f, 0f, 0f)
                        else {
                            val r = (srcR * srcA + dstR * (1f - srcA)).coerceIn(0f, 1f)
                            val g = (srcG * srcA + dstG * (1f - srcA)).coerceIn(0f, 1f)
                            val b = (srcB * srcA + dstB * (1f - srcA)).coerceIn(0f, 1f)
                            floatArrayOf(outA, r, g, b)
                        }
                    }
                    LayerBlendMode.XOR -> {
                        val outA = srcA * (1f - dstA) + dstA * (1f - srcA)
                        if (outA <= 0f) floatArrayOf(0f, 0f, 0f, 0f)
                        else {
                            val r = ((srcR * srcA * (1f - dstA) + dstR * dstA * (1f - srcA)) / outA).coerceIn(0f, 1f)
                            val g = ((srcG * srcA * (1f - dstA) + dstG * dstA * (1f - srcA)) / outA).coerceIn(0f, 1f)
                            val b = ((srcB * srcA * (1f - dstA) + dstB * dstA * (1f - srcA)) / outA).coerceIn(0f, 1f)
                            floatArrayOf(outA, r, g, b)
                        }
                    }
                    else -> {
                        val outA = (srcA + dstA * (1f - srcA)).coerceIn(0f, 1f)
                        if (outA <= 0f) floatArrayOf(0f, 0f, 0f, 0f)
                        else {
                            val br = blendChannel(mode, srcR, dstR)
                            val bg = blendChannel(mode, srcG, dstG)
                            val bb = blendChannel(mode, srcB, dstB)
                            val r = ((srcA * (1f - dstA) * srcR + dstA * (1f - srcA) * dstR + srcA * dstA * br) / outA).coerceIn(0f, 1f)
                            val g = ((srcA * (1f - dstA) * srcG + dstA * (1f - srcA) * dstG + srcA * dstA * bg) / outA).coerceIn(0f, 1f)
                            val b = ((srcA * (1f - dstA) * srcB + dstA * (1f - srcA) * dstB + srcA * dstA * bb) / outA).coerceIn(0f, 1f)
                            floatArrayOf(outA, r, g, b)
                        }
                    }
                }
            }

            fun compositeRange(
                startDst: FloatArray,
                range: List<CanvasLayer>,
                allowFolderGrouping: Boolean
            ): FloatArray {
                var dstLocal = startDst.copyOf()
                var pos = 0
                var drawnAnyBelow = dstLocal[0] > 0f && !allowFolderGrouping
                while (pos < range.size) {
                    val first = range[pos]
                    val fId = first.folderId
                    if (allowFolderGrouping && fId != null) {
                        var folderEnd = pos
                        while (folderEnd + 1 < range.size && range[folderEnd + 1].folderId == fId) {
                            folderEnd++
                        }
                        val folderLayers = range.subList(pos, folderEnd + 1)
                        var clipEnd = folderEnd
                        while (clipEnd + 1 < range.size &&
                            range[clipEnd + 1].clippedToBelow &&
                            range[clipEnd + 1].folderId != fId
                        ) {
                            clipEnd++
                        }
                        if (folderLayers.none { effectiveVisible(it) }) {
                            pos = clipEnd + 1
                            continue
                        }
                        if (clipEnd > folderEnd) {
                            var grp = compositeRange(
                                floatArrayOf(0f, 0f, 0f, 0f),
                                folderLayers,
                                allowFolderGrouping = false
                            )
                            val baseA = grp[0]
                            for (c in (folderEnd + 1)..clipEnd) {
                                val clipped = range[c]
                                if (!effectiveVisible(clipped)) continue
                                val cp = readLayerPixel(clipped)
                                val clippedMode = if (clipped.blendMode == LayerBlendMode.NORMAL) {
                                    LayerBlendMode.SRC_ATOP
                                } else {
                                    clipped.blendMode
                                }
                                val maskedA = (cp[0] / 255f) * baseA
                                grp = blendPixel(
                                    grp[0], grp[1], grp[2], grp[3],
                                    maskedA, cp[1] / 255f, cp[2] / 255f, cp[3] / 255f,
                                    clippedMode
                                )
                            }
                            dstLocal = blendPixel(
                                dstLocal[0], dstLocal[1], dstLocal[2], dstLocal[3],
                                grp[0], grp[1], grp[2], grp[3],
                                LayerBlendMode.NORMAL
                            )
                        } else {
                            dstLocal = compositeRange(dstLocal, folderLayers, allowFolderGrouping = false)
                        }
                        drawnAnyBelow = true
                        pos = clipEnd + 1
                    } else {
                        var clipEnd = pos
                        while (clipEnd + 1 < range.size && range[clipEnd + 1].clippedToBelow) {
                            clipEnd++
                        }
                        if (!effectiveVisible(first)) {
                            pos = clipEnd + 1
                            continue
                        }
                        val effectiveMode = if (first.blendMode == LayerBlendMode.SRC_ATOP && !drawnAnyBelow) {
                            LayerBlendMode.NORMAL
                        } else {
                            first.blendMode
                        }
                        val basePx = readLayerPixel(first)
                        if (clipEnd > pos) {
                            val baseA = basePx[0] / 255f
                            var grp = floatArrayOf(
                                baseA,
                                basePx[1] / 255f,
                                basePx[2] / 255f,
                                basePx[3] / 255f
                            )
                            for (c in (pos + 1)..clipEnd) {
                                val clipped = range[c]
                                if (effectiveVisible(clipped)) {
                                    val cp = readLayerPixel(clipped)
                                    val clippedMode = if (clipped.blendMode == LayerBlendMode.NORMAL) {
                                        LayerBlendMode.SRC_ATOP
                                    } else {
                                        clipped.blendMode
                                    }
                                    val maskedA = (cp[0] / 255f) * baseA
                                    grp = blendPixel(
                                        grp[0], grp[1], grp[2], grp[3],
                                        maskedA, cp[1] / 255f, cp[2] / 255f, cp[3] / 255f,
                                        clippedMode
                                    )
                                }
                            }
                            dstLocal = blendPixel(
                                dstLocal[0], dstLocal[1], dstLocal[2], dstLocal[3],
                                grp[0], grp[1], grp[2], grp[3],
                                effectiveMode
                            )
                        } else {
                            dstLocal = blendPixel(
                                dstLocal[0], dstLocal[1], dstLocal[2], dstLocal[3],
                                basePx[0] / 255f, basePx[1] / 255f, basePx[2] / 255f, basePx[3] / 255f,
                                effectiveMode
                            )
                        }
                        drawnAnyBelow = true
                        pos = clipEnd + 1
                    }
                }
                return dstLocal
            }

            val dst = compositeRange(
                startDst = if (backgroundStyle != CanvasBackgroundStyle.TRANSPARENT) {
                    val bg = backgroundStyle.colorInt
                    floatArrayOf(
                        android.graphics.Color.alpha(bg) / 255f,
                        android.graphics.Color.red(bg) / 255f,
                        android.graphics.Color.green(bg) / 255f,
                        android.graphics.Color.blue(bg) / 255f
                    )
                } else {
                    floatArrayOf(0f, 0f, 0f, 0f)
                },
                range = layers,
                allowFolderGrouping = true
            )

            return android.graphics.Color.argb(
                (dst[0] * 255f + 0.5f).toInt().coerceIn(0, 255),
                (dst[1] * 255f + 0.5f).toInt().coerceIn(0, 255),
                (dst[2] * 255f + 0.5f).toInt().coerceIn(0, 255),
                (dst[3] * 255f + 0.5f).toInt().coerceIn(0, 255)
            )
        }
    }
}
