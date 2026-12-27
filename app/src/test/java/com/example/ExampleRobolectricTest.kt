package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.ArtworkRepository
import com.example.data.CustomPresetRepository
import com.example.engine.BrushEngine
import com.example.engine.FilterEngine
import com.example.engine.FloodFillEngine
import com.example.engine.RulerState
import com.example.model.BrushCatalog
import com.example.model.BrushCategory
import com.example.model.BrushEngineType
import com.example.model.CanvasBackgroundStyle
import com.example.model.CanvasLayer
import com.example.model.CanvasPresets
import com.example.model.CanvasUnit
import com.example.model.FilterType
import com.example.model.FlipDirection
import com.example.model.JpegExportQuality
import com.example.model.LayerFolder
import com.example.model.RulerMode
import com.example.model.ShapeAssistType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("DuzPaint", appName)
    }

    @Test
    fun `kaleidoscope symmetry generates exact segment count`() {
        val ruler = RulerState(
            mode = RulerMode.KALEIDOSCOPE,
            centerX = 100f,
            centerY = 100f,
            kaleidoscopeSegments = 8
        )
        val pts = BrushEngine.generateSymmetryTransforms(PointF(140f, 100f), ruler, 200, 200)
        assertEquals(8, pts.size)
    }

    @Test
    fun `flood fill colors contiguous region`() {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        val changed = FloodFillEngine.floodFill(bmp, bmp, 10, 10, Color.CYAN, tolerance = 20, expandPx = 0)
        assertTrue(changed)
        assertEquals(Color.CYAN, bmp.getPixel(32, 32))
        bmp.recycle()
    }

    @Test
    fun `brush catalog includes distinct brochas and styles and filter invert works`() {
        assertEquals(20, BrushCatalog.allBrushes.size)
        assertEquals(BrushCatalog.allBrushes.size, BrushCatalog.allBrushes.distinctBy { it.engineType }.size)
        assertTrue(BrushCatalog.allBrushes.any { it.category == BrushCategory.BRUSHES })
        assertTrue(BrushCatalog.allBrushes.any { it.engineType == BrushEngineType.HAIR_TAPERED })
        assertTrue(BrushCatalog.allBrushes.any { it.engineType == BrushEngineType.OUTLINE_STROKE })
        assertTrue(BrushEngineType.entries.none { it.name == "G_PEN_TAPERED" })
        assertTrue(BrushEngineType.entries.size >= 28)
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.BLACK)
        val inverted = FilterEngine.applyFilter(bmp, FilterType.INVERT, 1f)
        assertEquals(Color.WHITE, inverted.getPixel(8, 8))
        bmp.recycle()
        inverted.recycle()
    }

    @Test
    fun `canvas units include px, mm, cm, m and preserve aspect ratio`() {
        assertEquals(
            listOf(CanvasUnit.PIXELS, CanvasUnit.MILLIMETERS, CanvasUnit.CENTIMETERS, CanvasUnit.METERS),
            CanvasUnit.entries
        )
        assertEquals(1024, CanvasUnit.PIXELS.toPixels(1024f))
        assertEquals(CanvasUnit.MILLIMETERS.toPixels(210f), CanvasUnit.CENTIMETERS.toPixels(21f))
        assertEquals(CanvasUnit.CENTIMETERS.toPixels(21f), CanvasUnit.METERS.toPixels(0.21f))
        assertEquals("1024 × 1024 px", CanvasUnit.PIXELS.formatDimensions(1024, 1024))
        assertEquals(1024 to 2048, CanvasUnit.METERS.fitToCanvasPixels(1f, 2f))
        assertEquals("1.5 × 2 m", CanvasUnit.METERS.formatRawDimensions(1.5f, 2f))
    }

    @Test
    fun `canvas background options are strictly white and transparent`() {
        assertEquals(listOf(CanvasBackgroundStyle.WHITE, CanvasBackgroundStyle.TRANSPARENT), CanvasBackgroundStyle.entries)
    }

    @Test
    fun `shape tool offers geometric shapes and executes cleanly`() {
        assertEquals(
            listOf(
                ShapeAssistType.LINE,
                ShapeAssistType.RECTANGLE,
                ShapeAssistType.CIRCLE,
                ShapeAssistType.TRIANGLE,
                ShapeAssistType.STAR
            ),
            ShapeAssistType.entries
        )
        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        ShapeAssistType.entries.forEach { shape ->
            BrushEngine.drawShape(
                bitmap = bmp,
                shapeType = shape,
                start = PointF(10f, 10f),
                end = PointF(90f, 90f),
                sizePx = 4f,
                opacity = 1f,
                colorInt = Color.MAGENTA,
                filled = shape != ShapeAssistType.LINE,
                alphaLock = false
            )
        }
        bmp.recycle()
    }

    @Test
    fun `jpeg export quality includes low, medium, high, and 4k scaling`() {
        assertEquals(
            listOf(
                JpegExportQuality.LOW,
                JpegExportQuality.MEDIUM,
                JpegExportQuality.HIGH,
                JpegExportQuality.UHD_4K
            ),
            JpegExportQuality.entries
        )
        val src = Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888)
        val upscaled4k = ArtworkRepository.prepareBitmapForExport(src, asPng = false, JpegExportQuality.UHD_4K)
        assertEquals(3840, upscaled4k.width)
        assertEquals(1920, upscaled4k.height)
        if (upscaled4k != src) upscaled4k.recycle()
        src.recycle()
    }

    @Test
    fun `filters expose ibisPaint illustration categories and line color filter tints strokes`() {
        assertEquals(4, com.example.model.FilterCategory.entries.size)
        assertTrue(FilterType.entries.all { it.description.isNotBlank() })
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.TRANSPARENT)
        bmp.setPixel(4, 4, Color.BLACK)
        val tinted = FilterEngine.applyFilter(bmp, FilterType.LINE_COLOR, 1f, accentColor = Color.MAGENTA)
        assertEquals(Color.MAGENTA, tinted.getPixel(4, 4))
        assertEquals(Color.TRANSPARENT, tinted.getPixel(0, 0))
        bmp.recycle()
        tinted.recycle()
    }

    @Test
    fun `drawing duration formats cleanly in seconds, minutes, and hours`() {
        assertEquals("0s", com.example.model.formatDrawingDuration(0L))
        assertEquals("45s", com.example.model.formatDrawingDuration(45_000L))
        assertEquals("3m 15s", com.example.model.formatDrawingDuration(195_000L))
        assertEquals("1h 25m", com.example.model.formatDrawingDuration((85 * 60) * 1000L))
    }

    @Test
    fun `timelapse encoder aligns video dimensions to multiples of 16`() {
        val (w, h) = com.example.engine.TimelapseVideoEncoder.computeAlignedDimensions(1080, 1620, maxDim = 720)
        assertEquals(0, w % 16)
        assertEquals(0, h % 16)
        assertTrue(w in 160..720)
        assertTrue(h in 160..720)
    }

    @Test
    fun `multiple symmetry rulers chain transforms and best snap ruler picks nearest guide`() {
        val symRulers = listOf(
            RulerState(mode = RulerMode.SYMMETRY_VERTICAL, centerX = 100f, centerY = 100f),
            RulerState(mode = RulerMode.SYMMETRY_HORIZONTAL, centerX = 100f, centerY = 100f)
        )
        val combined = BrushEngine.generateSymmetryTransformsForRulers(
            point = PointF(60f, 70f),
            rulers = symRulers,
            canvasWidth = 200,
            canvasHeight = 200
        )
        assertEquals(4, combined.size)

        val straightNear = RulerState(
            id = "near_line",
            mode = RulerMode.STRAIGHT,
            centerX = 100f,
            centerY = 100f,
            angleDegrees = 0f
        )
        val circleFar = RulerState(
            id = "far_circle",
            mode = RulerMode.CIRCLE,
            centerX = 500f,
            centerY = 500f,
            radius = 80f
        )
        val chosen = BrushEngine.findBestSnapRuler(
            point = PointF(120f, 104f),
            rulers = symRulers + listOf(straightNear, circleFar)
        )
        assertEquals("near_line", chosen?.id)
    }

    @Test
    fun `flip transform supports all directions and dimension swaps`() {
        val src = Bitmap.createBitmap(20, 10, Bitmap.Config.ARGB_8888)
        src.eraseColor(Color.TRANSPARENT)

        val hFlip = BrushEngine.transformBitmap(src, FlipDirection.HORIZONTAL, keepOriginalSize = false)
        assertEquals(20, hFlip.width)
        assertEquals(10, hFlip.height)
        hFlip.recycle()

        val vFlip = BrushEngine.transformBitmap(src, FlipDirection.VERTICAL, keepOriginalSize = false)
        assertEquals(20, vFlip.width)
        assertEquals(10, vFlip.height)
        vFlip.recycle()

        val rot90 = BrushEngine.transformBitmap(src, FlipDirection.ROTATE_90_CW, keepOriginalSize = false)
        assertEquals(10, rot90.width)
        assertEquals(20, rot90.height)
        rot90.recycle()

        val diag = BrushEngine.transformBitmap(src, FlipDirection.DIAGONAL_MAIN, keepOriginalSize = false)
        assertEquals(10, diag.width)
        assertEquals(20, diag.height)
        diag.recycle()

        val diagKeep = BrushEngine.transformBitmap(src, FlipDirection.DIAGONAL_ANTI, keepOriginalSize = true)
        assertEquals(20, diagKeep.width)
        assertEquals(10, diagKeep.height)
        diagKeep.recycle()

        assertEquals(7, FlipDirection.entries.size)
        src.recycle()
    }

    @Test
    fun `hidden folder hides child layers and scales effective opacity`() {
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.RED)
        val folderHidden = LayerFolder(id = "f1", name = "Carpeta 1", isVisible = false, opacity = 0.5f)
        val folderVisible = LayerFolder(id = "f2", name = "Carpeta 2", isVisible = true, opacity = 0.5f)
        val hiddenChild = CanvasLayer(id = "l1", name = "Capa 1", bitmap = bmp, isVisible = true, opacity = 0.8f, folderId = "f1")
        val visibleChild = CanvasLayer(id = "l2", name = "Capa 2", bitmap = bmp, isVisible = true, opacity = 0.8f, folderId = "f2")
        val ungroupedLayer = CanvasLayer(id = "l3", name = "Capa 3", bitmap = bmp, isVisible = true, opacity = 0.6f, folderId = null)

        val state = com.example.viewmodel.StudioUiState(
            layers = listOf(hiddenChild, visibleChild, ungroupedLayer),
            folders = listOf(folderHidden, folderVisible)
        )

        assertEquals(false, state.isLayerEffectivelyVisible(hiddenChild))
        assertEquals(0.4f, state.effectiveLayerOpacity(hiddenChild), 0.001f)
        assertEquals(true, state.isLayerEffectivelyVisible(visibleChild))
        assertEquals(0.4f, state.effectiveLayerOpacity(visibleChild), 0.001f)
        assertEquals(true, state.isLayerEffectivelyVisible(ungroupedLayer))
        assertEquals(0.6f, state.effectiveLayerOpacity(ungroupedLayer), 0.001f)

        val out = ArtworkRepository.compositeLayers(
            layers = listOf(hiddenChild, visibleChild, ungroupedLayer),
            width = 8,
            height = 8,
            backgroundStyle = CanvasBackgroundStyle.WHITE,
            folders = listOf(folderHidden, folderVisible)
        )
        assertEquals(8, out.width)
        assertEquals(8, out.height)
        out.recycle()
        bmp.recycle()
    }

    @Test
    fun `folder creation, moving layers in, adding layer, and removing layer persist on disk`() {
        kotlinx.coroutines.runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(
                context,
                com.example.data.db.StudioDatabase::class.java
            ).allowMainThreadQueries().build()
            try {
                val repo = ArtworkRepository(context, db.artworkDao())
                val entity = repo.createNewProject("Prueba", 64, 64, CanvasBackgroundStyle.WHITE)
                val initial = repo.loadProject(entity.id)!!
                val baseLayer = initial.layers.first()

                val folder = LayerFolder(id = "folder_ink", name = "Entintado", isVisible = true, isExpanded = true, opacity = 0.9f)
                val addedBmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
                val addedMeta = com.example.data.LayerMetadataSnapshot(
                    id = "layer_added",
                    name = "Capa en carpeta",
                    isVisible = true,
                    opacity = 1f,
                    blendMode = com.example.model.LayerBlendMode.NORMAL,
                    alphaLock = false,
                    clippedToBelow = false,
                    isReference = false,
                    folderId = folder.id
                )
                val baseMetaMovedIn = com.example.data.LayerMetadataSnapshot(
                    id = baseLayer.id,
                    name = baseLayer.name,
                    isVisible = baseLayer.isVisible,
                    opacity = baseLayer.opacity,
                    blendMode = baseLayer.blendMode,
                    alphaLock = baseLayer.alphaLock,
                    clippedToBelow = false,
                    isReference = false,
                    folderId = folder.id
                )

                repo.persistLayerPngAndStructure(
                    projectId = entity.id,
                    layerId = addedMeta.id,
                    bitmapCopy = addedBmp,
                    backgroundStyle = CanvasBackgroundStyle.WHITE,
                    layerMetas = listOf(baseMetaMovedIn, addedMeta),
                    folders = listOf(folder),
                    strokeCount = 1,
                    drawingDurationMs = 5000L
                )

                val reloadedInFolder = repo.loadProject(entity.id)!!
                assertEquals(1, reloadedInFolder.folders.size)
                assertEquals("Entintado", reloadedInFolder.folders.first().name)
                assertEquals(2, reloadedInFolder.layers.size)
                assertTrue(reloadedInFolder.layers.all { it.folderId == folder.id })
                reloadedInFolder.layers.forEach { it.bitmap.recycle() }

                // Now remove baseLayer from folder and verify persistence
                repo.persistStructureSnapshot(
                    projectId = entity.id,
                    backgroundStyle = CanvasBackgroundStyle.WHITE,
                    layerMetas = listOf(addedMeta, baseMetaMovedIn.copy(folderId = null)),
                    folders = listOf(folder),
                    strokeCount = 1,
                    drawingDurationMs = 5000L
                )

                val reloadedAfterRemove = repo.loadProject(entity.id)!!
                assertEquals(folder.id, reloadedAfterRemove.layers[0].folderId)
                assertEquals(null, reloadedAfterRemove.layers[1].folderId)
                reloadedAfterRemove.layers.forEach { it.bitmap.recycle() }
                initial.layers.forEach { it.bitmap.recycle() }
                repo.deleteArtwork(entity.id)
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `scaled composite and single pixel sampler preserve dimensions and color`() {
        val layerBmp = Bitmap.createBitmap(1280, 640, Bitmap.Config.ARGB_8888)
        layerBmp.eraseColor(Color.TRANSPARENT)
        layerBmp.setPixel(100, 100, Color.BLUE)
        val layer = CanvasLayer(id = "l1", name = "Capa 1", bitmap = layerBmp)

        val scaled = ArtworkRepository.compositeLayersScaled(
            layers = listOf(layer),
            width = 1280,
            height = 640,
            backgroundStyle = CanvasBackgroundStyle.WHITE,
            maxDim = 640
        )
        assertEquals(640, scaled.width)
        assertEquals(320, scaled.height)
        scaled.recycle()

        val sampledBlue = ArtworkRepository.sampleCompositePixelAt(
            layers = listOf(layer),
            width = 1280,
            height = 640,
            x = 100,
            y = 100,
            backgroundStyle = CanvasBackgroundStyle.WHITE
        )
        assertEquals(Color.BLUE, sampledBlue)

        val sampledWhite = ArtworkRepository.sampleCompositePixelAt(
            layers = listOf(layer),
            width = 1280,
            height = 640,
            x = 0,
            y = 0,
            backgroundStyle = CanvasBackgroundStyle.WHITE
        )
        assertEquals(Color.WHITE, sampledWhite)
        layerBmp.recycle()
    }

    @Test
    fun `active layer filter and pre-filter base bitmap persist across project reloads`() {
        kotlinx.coroutines.runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(
                context,
                com.example.data.db.StudioDatabase::class.java
            ).allowMainThreadQueries().build()
            try {
                val repo = ArtworkRepository(context, db.artworkDao())
                val entity = repo.createNewProject("Filtro Persistente", 32, 32, CanvasBackgroundStyle.WHITE)
                val initial = repo.loadProject(entity.id)!!
                val layer = initial.layers.first()

                val baseBmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(Color.BLUE)
                }
                repo.saveFilterBaseBitmap(entity.id, layer.id, baseBmp.copy(Bitmap.Config.ARGB_8888, false))

                val applied = com.example.model.AppliedLayerFilter(FilterType.GAUSSIAN_BLUR, 0.75f)
                val filteredCopy = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(Color.CYAN)
                }
                val metaWithFilter = com.example.data.LayerMetadataSnapshot(
                    id = layer.id,
                    name = layer.name,
                    isVisible = layer.isVisible,
                    opacity = layer.opacity,
                    blendMode = layer.blendMode,
                    alphaLock = layer.alphaLock,
                    clippedToBelow = layer.clippedToBelow,
                    isReference = layer.isReference,
                    folderId = layer.folderId,
                    activeFilter = applied
                )

                repo.persistLayerPngAndStructure(
                    projectId = entity.id,
                    layerId = layer.id,
                    bitmapCopy = filteredCopy,
                    backgroundStyle = CanvasBackgroundStyle.WHITE,
                    layerMetas = listOf(metaWithFilter),
                    folders = emptyList(),
                    strokeCount = 1,
                    drawingDurationMs = 1000L
                )

                val reloaded = repo.loadProject(entity.id)!!
                val reloadedFilter = reloaded.layers.first().activeFilter
                assertEquals(FilterType.GAUSSIAN_BLUR, reloadedFilter?.filterType)
                assertEquals(0.75f, reloadedFilter?.intensity ?: 0f, 0.001f)

                val loadedBase = repo.loadFilterBaseBitmap(entity.id, layer.id)
                assertEquals(Color.BLUE, loadedBase?.getPixel(10, 10))

                repo.deleteFilterBaseBitmap(entity.id, layer.id)
                assertEquals(null, repo.loadFilterBaseBitmap(entity.id, layer.id))

                loadedBase?.recycle()
                baseBmp.recycle()
                reloaded.layers.forEach { it.bitmap.recycle() }
                initial.layers.forEach { it.bitmap.recycle() }
                repo.deleteArtwork(entity.id)
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `optimized brush engines draw strokes without error`() {
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val engines = listOf(
            BrushEngineType.NEON_GLOW,
            BrushEngineType.CALLIGRAPHY,
            BrushEngineType.FLAT_BRUSH,
            BrushEngineType.FOLIAGE_LEAF,
            BrushEngineType.RAINBOW_CHROMATIC,
            BrushEngineType.SPARKLE_STAR,
            BrushEngineType.BOKEH_CIRCLE,
            BrushEngineType.RIBBON_WAVE,
            BrushEngineType.STITCH_DASH
        )
        engines.forEach { engineType ->
            val preset = BrushCatalog.allBrushes.firstOrNull { it.engineType == engineType }
                ?: BrushCatalog.allBrushes.first().copy(engineType = engineType)
            val dist = BrushEngine.drawStrokeSegment(
                targetBitmap = bmp,
                from = PointF(16f, 24f),
                to = PointF(108f, 96f),
                brush = preset,
                sizePx = 18f,
                opacity = 0.85f,
                colorInt = Color.BLUE,
                isEraser = false,
                alphaLock = false,
                selectionClipPath = null,
                rulers = emptyList(),
                strokeDistanceSoFar = 0f,
                fadeInEnabled = true
            )
            assertTrue(dist > 0f)
        }
        bmp.recycle()
    }

    @Test
    fun `optimized filter engine handles motion blur, edge outline, and recycled guard`() {
        val bmp = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.TRANSPARENT)
        bmp.setPixel(0, 0, Color.RED)
        bmp.setPixel(12, 12, Color.GREEN)

        val outline = FilterEngine.applyFilter(bmp, FilterType.STROKE_OUTLINE, 0.8f, accentColor = Color.WHITE)
        assertEquals(24, outline.width)
        assertEquals(Color.WHITE, outline.getPixel(1, 0))
        outline.recycle()

        val motion = FilterEngine.applyFilter(bmp, FilterType.MOTION_BLUR, 0.6f)
        assertEquals(24, motion.width)
        assertTrue(Color.alpha(motion.getPixel(13, 12)) > 0)
        motion.recycle()

        bmp.recycle()
        val recycledResult = FilterEngine.applyFilter(bmp, FilterType.INVERT, 1f)
        assertEquals(1, recycledResult.width)
        recycledResult.recycle()
    }

    @Test
    fun `flood fill handles dilation and guards mismatched or recycled bitmaps`() {
        val target = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        val sample = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        sample.eraseColor(Color.WHITE)
        for (x in 0 until 24) sample.setPixel(x, 12, Color.BLACK)

        val changed = FloodFillEngine.floodFill(
            targetBitmap = target,
            sampleBitmap = sample,
            startX = 6,
            startY = 6,
            fillColor = Color.GREEN,
            tolerance = 10,
            expandPx = 1
        )
        assertTrue(changed)
        assertEquals(Color.GREEN, target.getPixel(6, 6))
        // Dilation by 1px fills boundary line y=12
        assertEquals(Color.GREEN, target.getPixel(6, 12))

        val wrongSizeSample = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        assertEquals(false, FloodFillEngine.floodFill(target, wrongSizeSample, 2, 2, Color.RED, 10, 0))
        wrongSizeSample.recycle()

        sample.recycle()
        assertEquals(false, FloodFillEngine.floodFill(target, sample, 2, 2, Color.RED, 10, 0))
        target.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `brushes stay uniform without default fade taper except double-tapered hair stroke`() {
        val defaultState = com.example.viewmodel.StudioUiState()
        assertEquals(false, defaultState.fadeInTaper)
        val nonHairBrushes = BrushCatalog.allBrushes.filter { it.engineType != BrushEngineType.HAIR_TAPERED }
        assertTrue(nonHairBrushes.all { it.taperStart == 0f && it.taperEnd == 0f })

        val hairBrush = BrushCatalog.allBrushes.first { it.engineType == BrushEngineType.HAIR_TAPERED }
        assertTrue(hairBrush.taperStart > 0f && hairBrush.taperEnd > 0f)

        assertTrue(BrushEngine.isDirectionalBrush(BrushEngineType.FLAT_BRUSH))
        assertTrue(BrushEngine.isDirectionalBrush(BrushEngineType.PALETTE_KNIFE))
        assertTrue(BrushEngine.isDirectionalBrush(BrushEngineType.OIL_BRISTLE))
        assertEquals(false, BrushEngine.isDirectionalBrush(BrushEngineType.SOLID_ROUND))
        assertEquals(false, BrushEngine.isDirectionalBrush(BrushEngineType.HAIR_TAPERED))

        val startFactor = BrushEngine.computeHairTaperWidthFactor(0f, 200f, 18f)
        val tipMidFactor = BrushEngine.computeHairTaperWidthFactor(18f, 200f, 18f)
        val bodyLeftFactor = BrushEngine.computeHairTaperWidthFactor(40f, 200f, 18f)
        val midFactor = BrushEngine.computeHairTaperWidthFactor(100f, 200f, 18f)
        val bodyRightFactor = BrushEngine.computeHairTaperWidthFactor(160f, 200f, 18f)
        val endFactor = BrushEngine.computeHairTaperWidthFactor(200f, 200f, 18f)
        assertEquals(0f, startFactor, 0.001f)
        assertTrue(tipMidFactor in 0.01f..0.30f)
        assertEquals(1f, bodyLeftFactor, 0.001f)
        assertEquals(1f, midFactor, 0.001f)
        assertEquals(1f, bodyRightFactor, 0.001f)
        assertEquals(0f, endFactor, 0.001f)

        val hairBmp = Bitmap.createBitmap(200, 128, Bitmap.Config.ARGB_8888)
        BrushEngine.drawDoubleTaperedHairStroke(
            targetBitmap = hairBmp,
            points = listOf(PointF(20f, 64f), PointF(100f, 64f), PointF(180f, 64f)),
            sizePx = 50f,
            opacity = 1f,
            colorInt = Color.BLACK,
            alphaLock = false,
            selectionClipPath = null,
            rulers = emptyList()
        )
        assertTrue(Color.alpha(hairBmp.getPixel(100, 64)) > 200)
        // Even at size 50, body remains ultra-fine (~5.8px wide), so 6px off-centerline is transparent
        assertEquals(0, Color.alpha(hairBmp.getPixel(100, 58)))
        assertEquals(0, Color.alpha(hairBmp.getPixel(100, 70)))
        // Both start and end tips stay razor-fine near the endpoints
        assertEquals(0, Color.alpha(hairBmp.getPixel(24, 62)))
        assertEquals(0, Color.alpha(hairBmp.getPixel(176, 66)))

        BrushEngine.drawDoubleTaperedHairStroke(
            targetBitmap = hairBmp,
            points = listOf(PointF(10f, 64f), PointF(64f, 44f), PointF(118f, 64f)),
            sizePx = 18f,
            opacity = 1f,
            colorInt = Color.BLACK,
            alphaLock = false,
            selectionClipPath = null,
            rulers = listOf(RulerState(mode = RulerMode.SYMMETRY_VERTICAL, centerX = 64f, centerY = 64f))
        )
        BrushEngine.drawDoubleTaperedHairStroke(
            targetBitmap = hairBmp,
            points = listOf(PointF(30f, 30f)),
            sizePx = 18f,
            opacity = 1f,
            colorInt = Color.BLACK,
            alphaLock = false,
            selectionClipPath = null,
            rulers = emptyList()
        )
        hairBmp.recycle()

        val airBmp = Bitmap.createBitmap(240, 128, Bitmap.Config.ARGB_8888)
        BrushEngine.drawUniformAirbrushStroke(
            targetBitmap = airBmp,
            points = listOf(PointF(30f, 64f), PointF(120f, 64f), PointF(210f, 64f)),
            sizePx = 50f,
            opacity = 1f,
            colorInt = Color.BLACK,
            alphaLock = false,
            selectionClipPath = null,
            rulers = emptyList()
        )
        val startAlpha = Color.alpha(airBmp.getPixel(36, 64))
        val midAlpha = Color.alpha(airBmp.getPixel(120, 64))
        val endAlpha = Color.alpha(airBmp.getPixel(204, 64))
        assertTrue(startAlpha > 60 && midAlpha > 60 && endAlpha > 60)
        assertTrue(kotlin.math.abs(startAlpha - midAlpha) <= 12)
        assertTrue(kotlin.math.abs(endAlpha - midAlpha) <= 12)

        BrushEngine.drawUniformAirbrushStroke(
            targetBitmap = airBmp,
            points = listOf(PointF(50f, 24f)),
            sizePx = 50f,
            opacity = 0.8f,
            colorInt = Color.BLACK,
            alphaLock = false,
            selectionClipPath = null,
            rulers = listOf(RulerState(mode = RulerMode.SYMMETRY_VERTICAL, centerX = 120f, centerY = 64f))
        )
        assertTrue(Color.alpha(airBmp.getPixel(190, 24)) > 30)
        airBmp.recycle()

        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val flatPreset = BrushCatalog.allBrushes.first { it.engineType == BrushEngineType.FLAT_BRUSH }
        val angleRad = (Math.PI / 2.0).toFloat()
        val d1 = BrushEngine.drawStrokeSegment(
            targetBitmap = bmp,
            from = PointF(64f, 20f),
            to = PointF(64f, 90f),
            brush = flatPreset,
            sizePx = 24f,
            opacity = 1f,
            colorInt = Color.BLACK,
            isEraser = false,
            alphaLock = false,
            selectionClipPath = null,
            rulers = emptyList(),
            strokeDistanceSoFar = 0f,
            fadeInEnabled = false,
            fallbackAngleRad = angleRad
        )
        assertEquals(70f, d1, 0.01f)

        val d2 = BrushEngine.drawStrokeSegment(
            targetBitmap = bmp,
            from = PointF(64f, 90f),
            to = PointF(64f, 90f),
            brush = flatPreset,
            sizePx = 24f,
            opacity = 1f,
            colorInt = Color.BLACK,
            isEraser = false,
            alphaLock = false,
            selectionClipPath = null,
            rulers = emptyList(),
            strokeDistanceSoFar = d1,
            fadeInEnabled = false,
            fallbackAngleRad = angleRad
        )
        assertEquals(d1, d2, 0.01f)
        bmp.recycle()
    }

    @Test
    fun `flushProjectSnapshotAsync persists dirty layer bitmaps, thumbnail, and duration`() {
        kotlinx.coroutines.runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(
                context,
                com.example.data.db.StudioDatabase::class.java
            ).allowMainThreadQueries().build()
            try {
                val repo = ArtworkRepository(context, db.artworkDao())
                val entity = repo.createNewProject("Progreso", 32, 32, CanvasBackgroundStyle.WHITE)
                val loaded = repo.loadProject(entity.id)!!
                val layer = loaded.layers.first()
                layer.bitmap.setPixel(10, 10, Color.MAGENTA)

                val meta = com.example.data.LayerMetadataSnapshot(
                    id = layer.id,
                    name = layer.name,
                    isVisible = layer.isVisible,
                    opacity = layer.opacity,
                    blendMode = layer.blendMode,
                    alphaLock = layer.alphaLock,
                    clippedToBelow = layer.clippedToBelow,
                    isReference = layer.isReference,
                    folderId = layer.folderId,
                    activeFilter = layer.activeFilter
                )
                val job = repo.flushProjectSnapshotAsync(
                    entity = loaded.entity,
                    backgroundStyle = loaded.backgroundStyle,
                    layerMetas = listOf(meta),
                    dirtyLayerCopies = mapOf(layer.id to layer.bitmap.copy(Bitmap.Config.ARGB_8888, false)),
                    allLayerCopies = listOf(layer.copy(bitmap = layer.bitmap.copy(Bitmap.Config.ARGB_8888, false))),
                    folders = loaded.folders,
                    strokeCount = 5,
                    drawingDurationMs = 12_000L
                )
                job.join()

                val reloaded = repo.loadProject(entity.id)!!
                assertEquals(Color.MAGENTA, reloaded.layers.first().bitmap.getPixel(10, 10))
                assertEquals(5, reloaded.entity.strokeCount)
                assertEquals(12_000L, reloaded.entity.drawingDurationMs)
                assertTrue(java.io.File(reloaded.entity.thumbnailPath).exists())

                reloaded.layers.forEach { it.bitmap.recycle() }
                loaded.layers.forEach { it.bitmap.recycle() }
                repo.deleteArtwork(entity.id)
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `brush state autosaves and reloads active brush, stroke label, and per-brush settings`() {
        kotlinx.coroutines.runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(
                context,
                com.example.data.db.StudioDatabase::class.java
            ).allowMainThreadQueries().build()
            try {
                val repo = ArtworkRepository(context, db.artworkDao())
                val stateToSave = com.example.data.SavedBrushState(
                    activeBrushId = "hair_tapered",
                    activeEngineType = BrushEngineType.HAIR_TAPERED.name,
                    activeStrokeLabel = "Trazo Cabello (Punta fina inicio/fin)",
                    brushSize = 24f,
                    brushOpacity = 0.85f,
                    eraserSize = 48f,
                    eraserOpacity = 0.7f,
                    stabilizerLevel = 6,
                    perBrushSettings = mapOf(
                        "hair_tapered" to com.example.data.SavedBrushSetting(24f, 0.85f),
                        "hard_marker" to com.example.data.SavedBrushSetting(12f, 1f)
                    )
                )
                repo.saveBrushStateAsync(stateToSave).join()
                val loaded = repo.loadBrushState()
                assertEquals("hair_tapered", loaded?.activeBrushId)
                assertEquals(BrushEngineType.HAIR_TAPERED.name, loaded?.activeEngineType)
                assertEquals("Trazo Cabello (Punta fina inicio/fin)", loaded?.activeStrokeLabel)
                assertEquals(24f, loaded?.brushSize ?: 0f, 0.01f)
                assertEquals(0.85f, loaded?.brushOpacity ?: 0f, 0.01f)
                assertEquals(48f, loaded?.eraserSize ?: 0f, 0.01f)
                assertEquals(0.7f, loaded?.eraserOpacity ?: 0f, 0.01f)
                assertEquals(6, loaded?.stabilizerLevel)
                assertEquals(12f, loaded?.perBrushSettings?.get("hard_marker")?.size ?: 0f, 0.01f)
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `magic wand contour tracing produces bounded even-odd path even with inner holes`() {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        for (y in 10 until 50) {
            for (x in 10 until 50) {
                bmp.setPixel(x, y, Color.CYAN)
            }
        }
        // Carve a hole in the center
        for (y in 24 until 36) {
            for (x in 24 until 36) {
                bmp.setPixel(x, y, Color.BLACK)
            }
        }

        val path = FloodFillEngine.magicWandSelectionPath(bmp, 15, 15, tolerance = 12)
        assertTrue(path != null && !path.isEmpty)
        assertEquals(android.graphics.Path.FillType.EVEN_ODD, path?.fillType)
        val bounds = android.graphics.RectF()
        path?.computeBounds(bounds, true)
        assertEquals(10f, bounds.left, 0.1f)
        assertEquals(10f, bounds.top, 0.1f)
        assertEquals(50f, bounds.right, 0.1f)
        assertEquals(50f, bounds.bottom, 0.1f)
        bmp.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `eraser applies any brush engine shape and softness cleanly using DST_OUT`() {
        val hairEraseBmp = Bitmap.createBitmap(200, 128, Bitmap.Config.ARGB_8888)
        hairEraseBmp.eraseColor(Color.RED)
        BrushEngine.drawDoubleTaperedHairStroke(
            targetBitmap = hairEraseBmp,
            points = listOf(PointF(20f, 64f), PointF(100f, 64f), PointF(180f, 64f)),
            sizePx = 50f,
            opacity = 1f,
            colorInt = Color.BLACK,
            alphaLock = false,
            selectionClipPath = null,
            rulers = emptyList(),
            isEraser = true
        )
        assertEquals(0, Color.alpha(hairEraseBmp.getPixel(100, 64)))
        assertEquals(255, Color.alpha(hairEraseBmp.getPixel(100, 50)))
        hairEraseBmp.recycle()

        val airEraseBmp = Bitmap.createBitmap(240, 128, Bitmap.Config.ARGB_8888)
        airEraseBmp.eraseColor(Color.BLUE)
        BrushEngine.drawUniformAirbrushStroke(
            targetBitmap = airEraseBmp,
            points = listOf(PointF(30f, 64f), PointF(120f, 64f), PointF(210f, 64f)),
            sizePx = 50f,
            opacity = 1f,
            colorInt = Color.BLACK,
            alphaLock = false,
            selectionClipPath = null,
            rulers = emptyList(),
            isEraser = true
        )
        val startRemaining = Color.alpha(airEraseBmp.getPixel(36, 64))
        val midRemaining = Color.alpha(airEraseBmp.getPixel(120, 64))
        val endRemaining = Color.alpha(airEraseBmp.getPixel(204, 64))
        assertTrue(startRemaining in 1..220 && midRemaining in 1..220 && endRemaining in 1..220)
        assertTrue(kotlin.math.abs(startRemaining - midRemaining) <= 12)
        assertTrue(kotlin.math.abs(endRemaining - midRemaining) <= 12)
        airEraseBmp.recycle()

        val pixelBrush = BrushCatalog.allBrushes.first { it.engineType == BrushEngineType.PIXEL_SQUARE }
        val pixelEraseBmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        pixelEraseBmp.eraseColor(Color.GREEN)
        BrushEngine.drawStrokeSegment(
            targetBitmap = pixelEraseBmp,
            from = PointF(32f, 32f),
            to = PointF(32f, 32f),
            brush = pixelBrush,
            sizePx = 16f,
            opacity = 1f,
            colorInt = Color.BLACK,
            isEraser = true,
            alphaLock = false,
            selectionClipPath = null,
            rulers = emptyList()
        )
        assertEquals(0, Color.alpha(pixelEraseBmp.getPixel(32, 32)))
        assertEquals(255, Color.alpha(pixelEraseBmp.getPixel(4, 4)))
        pixelEraseBmp.recycle()
    }

    @Test
    fun `active eraser brush and per-eraser settings persist across sessions`() {
        kotlinx.coroutines.runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(
                context,
                com.example.data.db.StudioDatabase::class.java
            ).allowMainThreadQueries().build()
            try {
                val repo = ArtworkRepository(context, db.artworkDao())
                val savedBrushState = com.example.data.SavedBrushState(
                    activeBrushId = "hard_marker",
                    activeEngineType = BrushEngineType.SOLID_ROUND.name,
                    activeStrokeLabel = "Trazo Sólido Continuo",
                    brushSize = 16f,
                    brushOpacity = 1f,
                    eraserSize = 44f,
                    eraserOpacity = 0.65f,
                    stabilizerLevel = 4,
                    activeEraserBrushId = "watercolor",
                    activeEraserEngineType = BrushEngineType.WATERCOLOR.name,
                    activeEraserStrokeLabel = "Trazo Acuarela",
                    perEraserSettings = mapOf("watercolor" to com.example.data.SavedBrushSetting(44f, 0.65f))
                )
                repo.saveBrushStateAsync(savedBrushState).join()
                val reloaded = repo.loadBrushState()
                assertEquals("watercolor", reloaded?.activeEraserBrushId)
                assertEquals(BrushEngineType.WATERCOLOR.name, reloaded?.activeEraserEngineType)
                assertEquals(44f, reloaded?.perEraserSettings?.get("watercolor")?.size ?: 0f, 0.01f)
            } finally {
                db.close()
            }
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `lasso fill fills interior, respects alpha lock, and mirrors with symmetry ruler`() {
        val bmp = Bitmap.createBitmap(120, 100, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.TRANSPARENT)

        val square = listOf(
            PointF(10f, 20f),
            PointF(40f, 20f),
            PointF(40f, 60f),
            PointF(10f, 60f)
        )
        BrushEngine.drawLassoFill(
            targetBitmap = bmp,
            points = square,
            opacity = 1f,
            colorInt = Color.MAGENTA,
            alphaLock = false,
            selectionClipPath = null,
            rulers = listOf(RulerState(mode = RulerMode.SYMMETRY_VERTICAL, centerX = 60f, centerY = 50f))
        )
        // Interior pixel filled
        assertEquals(Color.MAGENTA, bmp.getPixel(25, 40))
        // Exterior pixel remains transparent
        assertEquals(Color.TRANSPARENT, bmp.getPixel(5, 5))
        // Mirrored pixel across x=60 (25 -> 95) filled
        assertEquals(Color.MAGENTA, bmp.getPixel(95, 40))

        // Alpha lock test: only opaque pixels change
        val alphaBmp = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        alphaBmp.eraseColor(Color.TRANSPARENT)
        for (y in 20 until 40) {
            for (x in 20 until 40) {
                alphaBmp.setPixel(x, y, Color.BLUE)
            }
        }
        val bigSquare = listOf(
            PointF(10f, 10f),
            PointF(60f, 10f),
            PointF(60f, 60f),
            PointF(10f, 60f)
        )
        BrushEngine.drawLassoFill(
            targetBitmap = alphaBmp,
            points = bigSquare,
            opacity = 1f,
            colorInt = Color.GREEN,
            alphaLock = true,
            selectionClipPath = null,
            rulers = emptyList()
        )
        assertEquals(Color.GREEN, alphaBmp.getPixel(30, 30))
        assertEquals(Color.TRANSPARENT, alphaBmp.getPixel(50, 50))

        bmp.recycle()
        alphaBmp.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `transformed image placement handles move, scale, flipH, and opacity`() {
        // Source 20x10: left half RED, right half BLUE
        val src = Bitmap.createBitmap(20, 10, Bitmap.Config.ARGB_8888)
        for (y in 0 until 10) {
            for (x in 0 until 20) {
                src.setPixel(x, y, if (x < 10) Color.RED else Color.BLUE)
            }
        }
        val dst = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        dst.eraseColor(Color.TRANSPARENT)

        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 128
        }
        // Fit to 40x20, scale 1.5 -> 60x30, flipH -> BLUE on left, RED on right, shift +10x, -10y
        BrushEngine.drawTransformedBitmap(
            canvas = android.graphics.Canvas(dst),
            source = src,
            boxWidth = 40f,
            boxHeight = 20f,
            canvasWidth = 100,
            canvasHeight = 100,
            offsetX = 10f,
            offsetY = -10f,
            scale = 1.5f,
            rotationDeg = 0f,
            flipH = true,
            flipV = false,
            paint = paint
        )
        // Center is (60, 40); width is 60 -> spans x=[30,90], y=[25,55]
        val leftPixel = dst.getPixel(45, 40)
        val rightPixel = dst.getPixel(75, 40)
        assertEquals(Color.BLUE, Color.rgb(Color.red(leftPixel), Color.green(leftPixel), Color.blue(leftPixel)))
        assertEquals(Color.RED, Color.rgb(Color.red(rightPixel), Color.green(rightPixel), Color.blue(rightPixel)))
        assertTrue(Color.alpha(leftPixel) in 120..136)
        assertEquals(Color.TRANSPARENT, dst.getPixel(10, 10))

        val corners = BrushEngine.computeTransformCorners(
            boxWidth = 40f,
            boxHeight = 20f,
            canvasWidth = 100,
            canvasHeight = 100,
            offsetX = 10f,
            offsetY = -10f,
            scale = 1.5f,
            rotationDeg = 0f,
            flipH = false,
            flipV = false
        )
        assertEquals(30f, corners[0], 0.1f)
        assertEquals(25f, corners[1], 0.1f)
        assertEquals(90f, corners[4], 0.1f)
        assertEquals(55f, corners[5], 0.1f)

        src.recycle()
        dst.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `all blend modes apply strictly to selected layer without corrupting other layers or background`() {
        val w = 60
        val h = 60
        val baseBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            for (y in 0 until h) {
                for (x in 0 until 40) {
                    setPixel(x, y, Color.rgb(200, 100, 50))
                }
            }
        }
        val activeBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            for (y in 15 until 45) {
                for (x in 20 until 55) {
                    setPixel(x, y, Color.rgb(60, 180, 220))
                }
            }
        }
        val topBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            for (y in 20 until 35) {
                for (x in 25 until 35) {
                    setPixel(x, y, Color.GREEN)
                }
            }
        }

        // 1) For EVERY blend mode on Layer 1:
        //    - Layer 0 outside Layer 1 remains untouched
        //    - Layer 2 (NORMAL) on top remains exact GREEN
        com.example.model.LayerBlendMode.entries.forEach { mode ->
            val l0 = CanvasLayer("l0", "Base", baseBmp, blendMode = com.example.model.LayerBlendMode.NORMAL)
            val l1 = CanvasLayer("l1", "Activa", activeBmp, blendMode = mode)
            val l2 = CanvasLayer("l2", "Superior", topBmp, blendMode = com.example.model.LayerBlendMode.NORMAL)
            val out = ArtworkRepository.compositeLayers(
                layers = listOf(l0, l1, l2),
                width = w,
                height = h,
                backgroundStyle = CanvasBackgroundStyle.WHITE
            )
            // Untouched Layer 0 pixel outside Layer 1 (x=5, y=5)
            assertEquals("Mode $mode altered untouched Layer 0", Color.rgb(200, 100, 50), out.getPixel(5, 5))
            // Layer 2 on top stays exact GREEN (x=30, y=28)
            assertEquals("Mode $mode altered Layer 2", Color.GREEN, out.getPixel(30, 28))

            if (mode == com.example.model.LayerBlendMode.SRC_ATOP) {
                // Outside Layer 0 on white paper (x=50, y=30) must remain WHITE
                assertEquals("SRC_ATOP bled onto white background", Color.WHITE, out.getPixel(50, 30))
            }
            if (mode == com.example.model.LayerBlendMode.XOR) {
                // Overlap (x=22, y=20) cuts cleanly to WHITE paper, not black
                assertEquals("XOR did not reveal clean white paper", Color.WHITE, out.getPixel(22, 20))
            }
            out.recycle()
        }

        // 2) Clipped child honors its OWN blend mode strictly inside base silhouette
        val clipBase = CanvasLayer("cb", "Base", baseBmp, blendMode = com.example.model.LayerBlendMode.NORMAL)
        val clipChild = CanvasLayer(
            "cc", "Clipped", activeBmp,
            blendMode = com.example.model.LayerBlendMode.MULTIPLY,
            clippedToBelow = true
        )
        val clipOut = ArtworkRepository.compositeLayers(
            layers = listOf(clipBase, clipChild),
            width = w,
            height = h,
            backgroundStyle = CanvasBackgroundStyle.WHITE
        )
        // Outside base silhouette (x=50, y=30), clipped child must NOT appear
        assertEquals(Color.WHITE, clipOut.getPixel(50, 30))
        // Inside overlap (x=25, y=30), multiply produces darker tone than either NORMAL layer alone
        val overlap = clipOut.getPixel(25, 30)
        assertTrue(Color.red(overlap) < 100 && Color.green(overlap) < 100)
        clipOut.recycle()

        // 3) Bottom-most layer with SRC_ATOP remains visible
        val singleAtop = CanvasLayer("sa", "Solo", baseBmp, blendMode = com.example.model.LayerBlendMode.SRC_ATOP)
        val soloOut = ArtworkRepository.compositeLayers(
            layers = listOf(singleAtop),
            width = w,
            height = h,
            backgroundStyle = CanvasBackgroundStyle.WHITE
        )
        assertEquals(Color.rgb(200, 100, 50), soloOut.getPixel(10, 10))
        soloOut.recycle()

        baseBmp.recycle()
        activeBmp.recycle()
        topBmp.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `clipping layer above folder clips to all visible layers inside folder and hides when base is hidden`() {
        val w = 64
        val h = 40
        // Layer A (left half inside folder): x=8..24
        val bmpA = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            for (y in 5 until 35) for (x in 8 until 24) setPixel(x, y, Color.rgb(220, 80, 80))
        }
        // Layer B (right half inside folder): x=28..44
        val bmpB = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            for (y in 5 until 35) for (x in 28 until 44) setPixel(x, y, Color.rgb(80, 140, 230))
        }
        // Layer C (hidden top layer inside folder)
        val bmpC = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.MAGENTA)
        }
        // Full-canvas shading layer clipped above the folder
        val shadeBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(100, 100, 200))
        }

        val folder = LayerFolder(id = "f_char", name = "Personaje", isVisible = true)
        val lA = CanvasLayer("a", "Piel", bmpA, folderId = folder.id)
        val lB = CanvasLayer("b", "Ropa", bmpB, folderId = folder.id)
        val lC = CanvasLayer("c", "Oculta", bmpC, isVisible = false, folderId = folder.id)
        val clipNormal = CanvasLayer("cn", "Recorte Normal", shadeBmp, clippedToBelow = true, folderId = null)

        // 1) NORMAL clipped above folder covers BOTH A and B, stays WHITE in gap & outside
        val outNormal = ArtworkRepository.compositeLayers(
            layers = listOf(lA, lB, lC, clipNormal),
            width = w,
            height = h,
            backgroundStyle = CanvasBackgroundStyle.WHITE,
            folders = listOf(folder)
        )
        assertEquals(Color.rgb(100, 100, 200), outNormal.getPixel(16, 20)) // over A
        assertEquals(Color.rgb(100, 100, 200), outNormal.getPixel(36, 20)) // over B
        assertEquals(Color.WHITE, outNormal.getPixel(26, 20)) // gap between A and B
        assertEquals(Color.WHITE, outNormal.getPixel(55, 20)) // outside folder
        outNormal.recycle()

        // 2) MULTIPLY clipped above folder multiplies onto BOTH A and B, stays WHITE outside
        val clipMult = clipNormal.copy(blendMode = com.example.model.LayerBlendMode.MULTIPLY)
        val outMult = ArtworkRepository.compositeLayers(
            layers = listOf(lA, lB, lC, clipMult),
            width = w,
            height = h,
            backgroundStyle = CanvasBackgroundStyle.WHITE,
            folders = listOf(folder)
        )
        assertTrue(Color.red(outMult.getPixel(16, 20)) < 120) // multiplied over A
        assertTrue(Color.red(outMult.getPixel(36, 20)) < 60)  // multiplied over B
        assertEquals(Color.WHITE, outMult.getPixel(55, 20))   // outside folder stays WHITE
        outMult.recycle()

        // 3) Clipped layer above a HIDDEN folder stays hidden (never paints over whole canvas)
        val hiddenFolder = folder.copy(isVisible = false)
        val outHidden = ArtworkRepository.compositeLayers(
            layers = listOf(lA, lB, lC, clipNormal),
            width = w,
            height = h,
            backgroundStyle = CanvasBackgroundStyle.WHITE,
            folders = listOf(hiddenFolder)
        )
        assertEquals(Color.WHITE, outHidden.getPixel(16, 20))
        assertEquals(Color.WHITE, outHidden.getPixel(55, 20))
        outHidden.recycle()

        // 4) Eyedropper sample matches folder clipping
        val sampledOnA = ArtworkRepository.sampleCompositePixelAt(
            layers = listOf(lA, lB, lC, clipNormal),
            width = w, height = h, x = 16, y = 20,
            backgroundStyle = CanvasBackgroundStyle.WHITE,
            folders = listOf(folder)
        )
        val sampledOutside = ArtworkRepository.sampleCompositePixelAt(
            layers = listOf(lA, lB, lC, clipNormal),
            width = w, height = h, x = 55, y = 20,
            backgroundStyle = CanvasBackgroundStyle.WHITE,
            folders = listOf(folder)
        )
        assertEquals(Color.rgb(100, 100, 200), sampledOnA)
        assertEquals(Color.WHITE, sampledOutside)

        bmpA.recycle()
        bmpB.recycle()
        bmpC.recycle()
        shadeBmp.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `undo and redo cover layer and folder creation, edits, grouping, deletion, and merge`() {
        kotlinx.coroutines.runBlocking {
            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            val db = com.example.data.db.StudioDatabase.getInstance(app)
            val repo = ArtworkRepository(app, db.artworkDao())
            val entity = repo.createNewProject("UndoTest", 32, 32, CanvasBackgroundStyle.WHITE)
            val vm = com.example.viewmodel.StudioViewModel(app)
            vm.loadProject(entity.id)

            // Wait for async project load on Robolectric main looper
            val deadline = System.currentTimeMillis() + 5000L
            while (vm.uiState.value.isLoading && System.currentTimeMillis() < deadline) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                Thread.sleep(15)
            }
            assertEquals(false, vm.uiState.value.isLoading)
            assertEquals(1, vm.uiState.value.layers.size)
            val baseLayerId = vm.uiState.value.layers[0].id
            vm.uiState.value.layers[0].bitmap.eraseColor(Color.BLUE)

            // 1) Create new layer and paint it RED
            vm.addNewLayer()
            assertEquals(2, vm.uiState.value.layers.size)
            val layer2Id = vm.uiState.value.layers[1].id
            vm.uiState.value.layers[1].bitmap.eraseColor(Color.RED)

            // 2) Modify layer 2: rename, opacity, blendMode, clipping, visibility
            vm.renameLayer(1, "Sombras")
            vm.setLayerOpacity(1, 0.5f)
            vm.setLayerBlendMode(1, com.example.model.LayerBlendMode.MULTIPLY)
            vm.toggleLayerClipping(1)
            vm.toggleLayerVisibility(1)

            // 3) Create folder grouping both layers, rename folder, then delete folder
            vm.createFolder("Personaje", setOf(baseLayerId, layer2Id))
            val folderId = vm.uiState.value.folders.first().id
            vm.renameFolder(folderId, "Heroe")
            vm.deleteFolder(folderId)
            assertEquals(0, vm.uiState.value.folders.size)

            // 4) Undo deleteFolder -> folder "Heroe" restored with both layers inside
            vm.undo()
            assertEquals(1, vm.uiState.value.folders.size)
            assertEquals("Heroe", vm.uiState.value.folders.first().name)
            assertTrue(vm.uiState.value.layers.all { it.folderId == folderId })

            // 5) Undo renameFolder -> "Personaje"
            vm.undo()
            assertEquals("Personaje", vm.uiState.value.folders.first().name)

            // 6) Undo createFolder -> no folders, all layer settings preserved
            vm.undo()
            assertEquals(0, vm.uiState.value.folders.size)
            val l2 = vm.uiState.value.layers[1]
            assertEquals("Sombras", l2.name)
            assertEquals(0.5f, l2.opacity, 0.001f)
            assertEquals(com.example.model.LayerBlendMode.MULTIPLY, l2.blendMode)
            assertEquals(true, l2.clippedToBelow)
            assertEquals(false, l2.isVisible)

            // 7) Undo visibility, clipping, blendMode, opacity, rename
            vm.undo(); assertEquals(true, vm.uiState.value.layers[1].isVisible)
            vm.undo(); assertEquals(false, vm.uiState.value.layers[1].clippedToBelow)
            vm.undo(); assertEquals(com.example.model.LayerBlendMode.NORMAL, vm.uiState.value.layers[1].blendMode)
            vm.undo(); assertEquals(1f, vm.uiState.value.layers[1].opacity, 0.001f)
            vm.undo(); assertEquals("Capa 2", vm.uiState.value.layers[1].name)

            // 8) Undo addNewLayer -> back to 1 layer; Redo -> layer 2 restored!
            vm.undo()
            assertEquals(1, vm.uiState.value.layers.size)
            vm.redo()
            assertEquals(2, vm.uiState.value.layers.size)

            // 9) Delete layer 2, Undo -> layer 2 restored with its bitmap pixels
            vm.uiState.value.layers[1].bitmap.eraseColor(Color.GREEN)
            vm.deleteLayer(1)
            assertEquals(1, vm.uiState.value.layers.size)
            vm.undo()
            assertEquals(2, vm.uiState.value.layers.size)
            assertEquals(Color.GREEN, vm.uiState.value.layers[1].bitmap.getPixel(5, 5))

            // 10) Merge layer down, Undo -> both layers restored with original pixels
            vm.mergeLayerDown(1)
            assertEquals(1, vm.uiState.value.layers.size)
            vm.undo()
            assertEquals(2, vm.uiState.value.layers.size)
            assertEquals(Color.BLUE, vm.uiState.value.layers[0].bitmap.getPixel(5, 5))
            assertEquals(Color.GREEN, vm.uiState.value.layers[1].bitmap.getPixel(5, 5))

            // 11) Redo mergeLayerDown -> merged back to 1 layer
            vm.redo()
            assertEquals(1, vm.uiState.value.layers.size)
            assertEquals(Color.GREEN, vm.uiState.value.layers[0].bitmap.getPixel(5, 5))

            // 12) Reorder after duplicating
            vm.duplicateLayer(0)
            assertEquals(2, vm.uiState.value.layers.size)
            val dupId = vm.uiState.value.layers[1].id
            vm.moveLayer(1, -1)
            assertEquals(dupId, vm.uiState.value.layers[0].id)
            vm.undo()
            assertEquals(dupId, vm.uiState.value.layers[1].id)
            vm.redo()
            assertEquals(dupId, vm.uiState.value.layers[0].id)

            // 13) Canvas background undo/redo
            vm.setCanvasBackground(CanvasBackgroundStyle.TRANSPARENT)
            assertEquals(CanvasBackgroundStyle.TRANSPARENT, vm.uiState.value.backgroundStyle)
            vm.undo()
            assertEquals(CanvasBackgroundStyle.WHITE, vm.uiState.value.backgroundStyle)
            vm.redo()
            assertEquals(CanvasBackgroundStyle.TRANSPARENT, vm.uiState.value.backgroundStyle)

            repo.deleteArtwork(entity.id)
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `smudge and local blur work along all four canvas corners and borders`() {
        val w = 80
        val h = 80
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        // Paint a RED block near each of the 4 corners leaving the corner pixels WHITE
        for (y in 4 until 16) for (x in 4 until 16) bmp.setPixel(x, y, Color.RED)
        for (y in 4 until 16) for (x in w - 16 until w - 4) bmp.setPixel(x, y, Color.RED)
        for (y in h - 16 until h - 4) for (x in 4 until 16) bmp.setPixel(x, y, Color.RED)
        for (y in h - 16 until h - 4) for (x in w - 16 until w - 4) bmp.setPixel(x, y, Color.RED)

        // Smudge from inside each RED block directly into each outer corner pixel
        BrushEngine.applySmudge(bmp, PointF(10f, 10f), PointF(0f, 0f), sizePx = 40f, strength = 0.8f)
        BrushEngine.applySmudge(bmp, PointF(w - 11f, 10f), PointF(w - 1f, 0f), sizePx = 40f, strength = 0.8f)
        BrushEngine.applySmudge(bmp, PointF(10f, h - 11f), PointF(0f, h - 1f), sizePx = 40f, strength = 0.8f)
        BrushEngine.applySmudge(bmp, PointF(w - 11f, h - 11f), PointF(w - 1f, h - 1f), sizePx = 40f, strength = 0.8f)

        // Every single corner pixel must have pulled RED (green/blue dropped below 255)
        assertTrue(Color.green(bmp.getPixel(0, 0)) < 200)
        assertTrue(Color.green(bmp.getPixel(w - 1, 0)) < 200)
        assertTrue(Color.green(bmp.getPixel(0, h - 1)) < 200)
        assertTrue(Color.green(bmp.getPixel(w - 1, h - 1)) < 200)

        // Also smudge along the top edge slightly outside bounds (y = -2)
        for (x in 30 until 50) {
            for (y in 2 until 10) bmp.setPixel(x, y, Color.BLUE)
        }
        BrushEngine.applySmudge(bmp, PointF(40f, 5f), PointF(40f, -2f), sizePx = 32f, strength = 0.8f)
        assertTrue(Color.red(bmp.getPixel(40, 0)) < 200)

        // Local blur right on corner (0, 0) runs cleanly and modifies edge pixels
        val blurBmp = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)
        blurBmp.eraseColor(Color.WHITE)
        blurBmp.setPixel(0, 0, Color.BLACK)
        BrushEngine.applyLocalBlur(blurBmp, PointF(0f, 0f), sizePx = 24f)
        assertTrue(Color.red(blurBmp.getPixel(0, 0)) > 0)

        bmp.recycle()
        blurBmp.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `undo redo handles 40 plus actions beyond old 24 limit with lossless disk spill`() {
        kotlinx.coroutines.runBlocking {
            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            val db = com.example.data.db.StudioDatabase.getInstance(app)
            val repo = ArtworkRepository(app, db.artworkDao())
            val entity = repo.createNewProject("DeepUndoTest", 32, 32, CanvasBackgroundStyle.WHITE)
            val vm = com.example.viewmodel.StudioViewModel(app)
            vm.loadProject(entity.id)

            val deadline = System.currentTimeMillis() + 5000L
            while (vm.uiState.value.isLoading && System.currentTimeMillis() < deadline) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                Thread.sleep(15)
            }
            assertEquals(false, vm.uiState.value.isLoading)

            // Perform 35 distinct brush strokes (well over the old 24-action cap!)
            for (i in 0 until 35) {
                vm.onStrokeBegin(PointF((i % 28 + 2).toFloat(), (i / 28 * 10 + 5).toFloat()))
                vm.onStrokeMove(PointF((i % 28 + 3).toFloat(), (i / 28 * 10 + 6).toFloat()))
                vm.onStrokeEnd(PointF((i % 28 + 3).toFloat(), (i / 28 * 10 + 6).toFloat()))
            }

            // Plus layer + folder operations + eraser stroke
            vm.addNewLayer()
            vm.createFolder("Carpeta Profunda")
            val fid = vm.uiState.value.folders.first().id
            vm.renameFolder(fid, "Carpeta Editada")
            vm.setLayerOpacity(1, 0.4f)
            vm.selectTool(com.example.model.StudioTool.ERASER)
            vm.onStrokeBegin(PointF(10f, 10f))
            vm.onStrokeEnd(PointF(10f, 10f))

            // Give background disk spill a moment to complete for older entries
            Thread.sleep(400)

            // Undo all 40 actions back to the initial blank single layer
            val expectedUndos = 35 + 1 + 1 + 1 + 1 + 1
            var undone = 0
            while (vm.uiState.value.canUndo && undone < expectedUndos + 5) {
                vm.undo()
                undone++
            }
            assertEquals(expectedUndos, undone)
            assertEquals(1, vm.uiState.value.layers.size)
            assertEquals(0, vm.uiState.value.folders.size)
            assertEquals(Color.TRANSPARENT, vm.uiState.value.layers[0].bitmap.getPixel(2, 5))

            // Redo all 40 actions back to the final state
            var redone = 0
            while (vm.uiState.value.canRedo && redone < expectedUndos + 5) {
                vm.redo()
                redone++
            }
            assertEquals(expectedUndos, redone)
            assertEquals(2, vm.uiState.value.layers.size)
            assertEquals(1, vm.uiState.value.folders.size)
            assertEquals("Carpeta Editada", vm.uiState.value.folders.first().name)
            assertEquals(0.4f, vm.uiState.value.layers[1].opacity, 0.001f)

            repo.deleteArtwork(entity.id)
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `last selected layer persists and restores when reopening a project`() {
        kotlinx.coroutines.runBlocking {
            val app = ApplicationProvider.getApplicationContext<android.app.Application>()
            val db = com.example.data.db.StudioDatabase.getInstance(app)
            val repo = ArtworkRepository(app, db.artworkDao())
            val entity = repo.createNewProject("ActiveLayerTest", 32, 32, CanvasBackgroundStyle.WHITE)

            // Session 1: create 3 layers, select the middle layer (index 1), and save
            val vm1 = com.example.viewmodel.StudioViewModel(app)
            vm1.loadProject(entity.id)
            val d1 = System.currentTimeMillis() + 5000L
            while (vm1.uiState.value.isLoading && System.currentTimeMillis() < d1) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                Thread.sleep(15)
            }
            vm1.addNewLayer() // index 1
            vm1.addNewLayer() // index 2
            val middleLayerId = vm1.uiState.value.layers[1].id
            vm1.selectLayer(1)
            assertEquals(1, vm1.uiState.value.activeLayerIndex)
            vm1.saveNow()
            Thread.sleep(250)

            // Session 2: reopen the project in a fresh ViewModel and verify index 1 (middleLayerId) is restored
            val vm2 = com.example.viewmodel.StudioViewModel(app)
            vm2.loadProject(entity.id)
            val d2 = System.currentTimeMillis() + 5000L
            while (vm2.uiState.value.isLoading && System.currentTimeMillis() < d2) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                Thread.sleep(15)
            }
            assertEquals(3, vm2.uiState.value.layers.size)
            assertEquals(1, vm2.uiState.value.activeLayerIndex)
            assertEquals(middleLayerId, vm2.uiState.value.activeLayer?.id)

            repo.deleteArtwork(entity.id)
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `lasso fill erase mode clears interior pixels, respects opacity and symmetry`() {
        val bmp = Bitmap.createBitmap(120, 100, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.RED)

        val square = listOf(
            PointF(10f, 20f),
            PointF(40f, 20f),
            PointF(40f, 60f),
            PointF(10f, 60f)
        )
        BrushEngine.drawLassoFill(
            targetBitmap = bmp,
            points = square,
            opacity = 1f,
            colorInt = Color.BLACK,
            alphaLock = false,
            selectionClipPath = null,
            rulers = listOf(RulerState(mode = RulerMode.SYMMETRY_VERTICAL, centerX = 60f, centerY = 50f)),
            isEraser = true
        )
        // Interior erased on both sides of vertical symmetry axis
        assertEquals(Color.TRANSPARENT, bmp.getPixel(25, 40))
        assertEquals(Color.TRANSPARENT, bmp.getPixel(95, 40))
        // Exterior stays solid RED
        assertEquals(Color.RED, bmp.getPixel(5, 5))

        // Partial opacity erase reduces alpha without fully clearing
        val halfBmp = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        halfBmp.eraseColor(Color.BLUE)
        val region = listOf(
            PointF(10f, 10f),
            PointF(50f, 10f),
            PointF(50f, 50f),
            PointF(10f, 50f)
        )
        BrushEngine.drawLassoFill(
            targetBitmap = halfBmp,
            points = region,
            opacity = 0.5f,
            colorInt = Color.BLACK,
            alphaLock = false,
            selectionClipPath = null,
            rulers = emptyList(),
            isEraser = true
        )
        val remainingAlpha = Color.alpha(halfBmp.getPixel(30, 30))
        assertTrue(remainingAlpha in 100..155)
        assertEquals(255, Color.alpha(halfBmp.getPixel(70, 70)))

        bmp.recycle()
        halfBmp.recycle()
    }

    @Test
    fun `standard paper templates replace legacy presets and preserve proportions`() {
        val ids = CanvasPresets.items.map { it.id }
        assertTrue(ids.containsAll(listOf("a3", "a4", "a5", "a6", "carta", "oficio", "tabloide")))
        val legacyIds = listOf("sq_1024", "sd_portrait", "hd_vertical", "manga_page", "landscape_hd")
        assertTrue(legacyIds.none { it in ids })

        val a3 = CanvasPresets.items.first { it.id == "a3" }
        assertEquals(2048, a3.height)
        val a3Ratio = a3.width.toFloat() / a3.height.toFloat()
        assertEquals(297f / 420f, a3Ratio, 0.01f)

        val tabloide = CanvasPresets.items.first { it.id == "tabloide" }
        assertEquals(2048, tabloide.height)
        val tabRatio = tabloide.width.toFloat() / tabloide.height.toFloat()
        assertEquals(279.4f / 431.8f, tabRatio, 0.01f)
    }

    @Test
    fun `custom canvas presets support create, update, delete, and disk persistence`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = CustomPresetRepository(context)

        val created = repo.addPreset("Lona Principal", 1.5f, 3f, CanvasUnit.METERS)
        assertEquals("1.5 × 3 m", created.displayDimensions())
        assertEquals(1024 to 2048, created.resolvedPixels)

        // Fresh instance reads from disk
        val reloaded = CustomPresetRepository(context)
        assertEquals(1, reloaded.presets.value.size)
        assertEquals("Lona Principal", reloaded.presets.value.first().name)

        // Update preset
        val updatedOk = reloaded.updatePreset(created.id, "Cartel Exterior", 80f, 120f, CanvasUnit.CENTIMETERS)
        assertTrue(updatedOk)
        val reloadedAfterUpdate = CustomPresetRepository(context)
        val edited = reloadedAfterUpdate.presets.value.first()
        assertEquals("Cartel Exterior", edited.name)
        assertEquals("80 × 120 cm", edited.displayDimensions())

        // Delete preset
        val deletedOk = reloadedAfterUpdate.deletePreset(created.id)
        assertTrue(deletedOk)
        val reloadedAfterDelete = CustomPresetRepository(context)
        assertTrue(reloadedAfterDelete.presets.value.isEmpty())
    }

    @Test
    fun `vector json codec round-trips all five vector element types`() {
        val brush = com.example.model.VectorElement.BrushStroke(
            id = "b1",
            points = listOf(PointF(10f, 20f), PointF(50f, 60f), PointF(90f, 40f)),
            brushId = "charcoal",
            sizePx = 14f,
            opacity = 0.75f,
            colorInt = Color.RED,
            isEraser = false,
            alphaLock = true,
            selectionPoints = listOf(PointF(0f, 0f), PointF(100f, 0f), PointF(100f, 100f)),
            rulers = listOf(RulerState(id = "sym1", mode = RulerMode.SYMMETRY_VERTICAL, centerX = 50f, centerY = 50f)),
            fadeInEnabled = true,
            seed = 123456789L,
            fallbackAngleRad = 0.5f,
            hardnessOverride = 0.8f,
            spacingOverride = 0.15f,
            engineTypeOverride = BrushEngineType.CHARCOAL,
            defaultOpacityOverride = 0.9f,
            taperStartOverride = 0.2f,
            scatterOverride = 0.3f
        )
        val shape = com.example.model.VectorElement.Shape(
            id = "s1",
            shapeType = ShapeAssistType.STAR,
            start = PointF(12f, 18f),
            end = PointF(88f, 92f),
            sizePx = 6f,
            opacity = 0.9f,
            colorInt = Color.BLUE,
            filled = true,
            alphaLock = false
        )
        val panel = com.example.model.VectorElement.MangaPanel(
            id = "p1",
            start = PointF(5f, 5f),
            end = PointF(95f, 95f),
            borderWidth = 8f,
            borderColor = Color.BLACK
        )
        val lasso = com.example.model.VectorElement.LassoFill(
            id = "l1",
            points = listOf(PointF(10f, 10f), PointF(40f, 10f), PointF(40f, 40f), PointF(10f, 40f)),
            opacity = 0.65f,
            colorInt = Color.MAGENTA,
            alphaLock = false,
            selectionPoints = null,
            rulers = listOf(RulerState(id = "sym2", mode = RulerMode.SYMMETRY_HORIZONTAL, centerX = 50f, centerY = 50f)),
            isEraser = true
        )
        val text = com.example.model.VectorElement.TextStamp(
            id = "t1",
            text = "¡Hola vector!",
            x = 25f,
            y = 75f,
            sizePx = 28f,
            colorInt = Color.GREEN,
            bold = true,
            italic = true,
            alphaLock = true
        )

        val encoded = com.example.model.VectorJsonCodec.encode(listOf(brush, shape, panel, lasso, text))
        val decoded = com.example.model.VectorJsonCodec.decode(encoded)
        assertEquals(5, decoded.size)

        val dBrush = decoded[0] as com.example.model.VectorElement.BrushStroke
        assertEquals("b1", dBrush.id)
        assertEquals(3, dBrush.points.size)
        assertEquals(123456789L, dBrush.seed)
        assertEquals(BrushEngineType.CHARCOAL, dBrush.engineTypeOverride)
        assertEquals(1, dBrush.rulers.size)
        assertTrue(dBrush.alphaLock)

        val dShape = decoded[1] as com.example.model.VectorElement.Shape
        assertEquals(ShapeAssistType.STAR, dShape.shapeType)
        assertTrue(dShape.filled)

        val dPanel = decoded[2] as com.example.model.VectorElement.MangaPanel
        assertEquals(8f, dPanel.borderWidth, 0.01f)

        val dLasso = decoded[3] as com.example.model.VectorElement.LassoFill
        assertTrue(dLasso.isEraser)
        assertEquals(4, dLasso.points.size)

        val dText = decoded[4] as com.example.model.VectorElement.TextStamp
        assertEquals("¡Hola vector!", dText.text)
        assertTrue(dText.bold && dText.italic && dText.alphaLock)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `vector renderer replays textured scatter strokes deterministically with identical seed`() {
        val brushId = BrushCatalog.allBrushes.firstOrNull { it.engineType == BrushEngineType.PARTICLE_SPRAY }?.id
            ?: BrushCatalog.allBrushes.first().id
        val stroke = com.example.model.VectorElement.BrushStroke(
            points = listOf(PointF(20f, 30f), PointF(60f, 65f), PointF(108f, 40f)),
            brushId = brushId,
            sizePx = 22f,
            opacity = 0.85f,
            colorInt = Color.MAGENTA,
            seed = 987654321L,
            engineTypeOverride = BrushEngineType.PARTICLE_SPRAY
        )
        val bmpA = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val bmpB = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        com.example.engine.VectorRenderer.drawBrushStroke(android.graphics.Canvas(bmpA), 128, 128, stroke)
        com.example.engine.VectorRenderer.drawBrushStroke(android.graphics.Canvas(bmpB), 128, 128, stroke)

        val pixelsA = IntArray(128 * 128)
        val pixelsB = IntArray(128 * 128)
        bmpA.getPixels(pixelsA, 0, 128, 0, 0, 128, 128)
        bmpB.getPixels(pixelsB, 0, 128, 0, 0, 128, 128)
        assertTrue(pixelsA.any { Color.alpha(it) > 0 })
        assertTrue(pixelsA.contentEquals(pixelsB))

        bmpA.recycle()
        bmpB.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `vector layers persist on disk and upscale crisply on high-res composite export`() {
        kotlinx.coroutines.runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = androidx.room.Room.inMemoryDatabaseBuilder(
                context,
                com.example.data.db.StudioDatabase::class.java
            ).allowMainThreadQueries().build()
            try {
                val repo = ArtworkRepository(context, db.artworkDao())
                val entity = repo.createNewProject("Vector Test", 256, 256, CanvasBackgroundStyle.WHITE)
                val initial = repo.loadProject(entity.id)!!
                val layer = initial.layers.first()

                val vecStroke = com.example.model.VectorElement.BrushStroke(
                    points = listOf(PointF(20f, 128f), PointF(236f, 128f)),
                    brushId = "hard_marker",
                    sizePx = 12f,
                    opacity = 1f,
                    colorInt = Color.BLUE,
                    engineTypeOverride = BrushEngineType.SOLID_ROUND,
                    seed = 42L
                )
                val meta = com.example.data.LayerMetadataSnapshot(
                    id = layer.id,
                    name = layer.name,
                    isVisible = layer.isVisible,
                    opacity = layer.opacity,
                    blendMode = layer.blendMode,
                    alphaLock = layer.alphaLock,
                    clippedToBelow = layer.clippedToBelow,
                    isReference = layer.isReference,
                    folderId = layer.folderId
                )
                repo.persistLayerPngAndStructure(
                    projectId = entity.id,
                    layerId = layer.id,
                    bitmapCopy = layer.bitmap.copy(Bitmap.Config.ARGB_8888, false),
                    backgroundStyle = CanvasBackgroundStyle.WHITE,
                    layerMetas = listOf(meta),
                    folders = emptyList(),
                    strokeCount = 1,
                    drawingDurationMs = 1000L,
                    vectorElements = listOf(vecStroke)
                )

                val reloaded = repo.loadProject(entity.id)!!
                val reloadedLayer = reloaded.layers.first()
                assertEquals(1, reloadedLayer.vectorElements.size)

                val upscaled = ArtworkRepository.compositeLayers(
                    layers = listOf(reloadedLayer),
                    width = 256,
                    height = 256,
                    backgroundStyle = CanvasBackgroundStyle.WHITE,
                    targetLongestPx = 1024
                )
                assertEquals(1024, upscaled.width)
                assertEquals(1024, upscaled.height)
                // Center line at 4x scale (512, 512) must be pure blue
                assertEquals(Color.BLUE, upscaled.getPixel(512, 512))
                // Outside stroke remains white background
                assertEquals(Color.WHITE, upscaled.getPixel(100, 100))

                upscaled.recycle()
                reloaded.layers.forEach { it.bitmap.recycle() }
                initial.layers.forEach { it.bitmap.recycle() }
                repo.deleteArtwork(entity.id)
            } finally {
                db.close()
            }
        }
    }

    @Test
    fun `adaptive layout profile classifies compact phones, modern phones, landscape, and graphic tablets`() {
        val oldCompact = com.example.ui.theme.resolveScreenLayoutProfile(320.dp, 568.dp)
        assertEquals(com.example.ui.theme.ScreenLayoutClass.COMPACT_PHONE, oldCompact.layoutClass)
        assertEquals(false, oldCompact.useSideToolRail)
        assertEquals(true, oldCompact.isCompactControls)
        assertEquals(3, oldCompact.toolsGridColumns)
        assertEquals(2, oldCompact.templateGridColumns)

        val modernPhone = com.example.ui.theme.resolveScreenLayoutProfile(412.dp, 915.dp)
        assertEquals(com.example.ui.theme.ScreenLayoutClass.STANDARD_PHONE, modernPhone.layoutClass)
        assertEquals(false, modernPhone.useSideToolRail)
        assertEquals(3, modernPhone.toolsGridColumns)
        assertEquals(2, modernPhone.templateGridColumns)

        val shortLandscape = com.example.ui.theme.resolveScreenLayoutProfile(740.dp, 360.dp)
        assertEquals(com.example.ui.theme.ScreenLayoutClass.SHORT_LANDSCAPE, shortLandscape.layoutClass)
        assertEquals(true, shortLandscape.useSideToolRail)
        assertEquals(true, shortLandscape.isCompactControls)
        assertEquals(4, shortLandscape.toolsGridColumns)

        val mediumTablet = com.example.ui.theme.resolveScreenLayoutProfile(768.dp, 1024.dp)
        assertEquals(com.example.ui.theme.ScreenLayoutClass.TABLET_MEDIUM, mediumTablet.layoutClass)
        assertEquals(true, mediumTablet.useSideToolRail)
        assertEquals(3, mediumTablet.templateGridColumns)

        val graphicTablet = com.example.ui.theme.resolveScreenLayoutProfile(1280.dp, 800.dp)
        assertEquals(com.example.ui.theme.ScreenLayoutClass.TABLET_EXPANDED, graphicTablet.layoutClass)
        assertEquals(true, graphicTablet.useSideToolRail)
        assertEquals(true, graphicTablet.isTablet)
        assertEquals(4, graphicTablet.toolsGridColumns)
        assertEquals(3, graphicTablet.templateGridColumns)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `committed brush stroke renders immediately onto layer bitmap before zooming and supports undo redo`() = kotlinx.coroutines.runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.viewmodel.StudioViewModel(app)
        val projectId = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val db = com.example.data.db.StudioDatabase.getInstance(app)
            val repo = ArtworkRepository(app, db.artworkDao())
            repo.createNewProject("Trazo Visible", 128, 128, CanvasBackgroundStyle.WHITE).id
        }
        vm.loadProject(projectId)
        val deadline = System.currentTimeMillis() + 5000L
        while ((vm.uiState.value.isLoading || vm.uiState.value.layers.isEmpty()) && System.currentTimeMillis() < deadline) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(15L)
        }
        assertEquals(false, vm.uiState.value.isLoading)
        val layerBefore = vm.uiState.value.activeLayer!!
        assertEquals(0, Color.alpha(layerBefore.bitmap.getPixel(64, 64)))

        vm.selectColor(androidx.compose.ui.graphics.Color.Red)
        vm.setActiveSize(20f)
        vm.onStrokeBegin(PointF(24f, 64f))
        vm.onStrokeMove(PointF(64f, 64f))
        vm.onStrokeMove(PointF(104f, 64f))
        vm.onStrokeEnd(PointF(104f, 64f))

        val layerAfter = vm.uiState.value.activeLayer!!
        assertEquals(1, layerAfter.vectorElements.size)
        assertEquals(null, vm.uiState.value.activeVectorStroke)
        // Must be immediately visible on layer.bitmap even at default zoomed-out view
        assertTrue(Color.alpha(layerAfter.bitmap.getPixel(64, 64)) > 200)
        assertEquals(Color.RED, layerAfter.bitmap.getPixel(64, 64))

        vm.undo()
        val layerUndone = vm.uiState.value.activeLayer!!
        assertEquals(0, layerUndone.vectorElements.size)
        assertEquals(0, Color.alpha(layerUndone.bitmap.getPixel(64, 64)))

        vm.redo()
        val layerRedone = vm.uiState.value.activeLayer!!
        assertEquals(1, layerRedone.vectorElements.size)
        assertEquals(Color.RED, layerRedone.bitmap.getPixel(64, 64))
    }

    @Test
    fun `jpeg quality slider maps cleanly to Baja, Media, Alta, and 4K labels and compression percentages`() {
        assertEquals(JpegExportQuality.LOW, JpegExportQuality.fromSlider(0f))
        assertEquals("Baja", JpegExportQuality.fromSlider(25f).label)
        assertEquals(JpegExportQuality.MEDIUM, JpegExportQuality.fromSlider(40f))
        assertEquals("Media", JpegExportQuality.fromSlider(55f).label)
        assertEquals(JpegExportQuality.HIGH, JpegExportQuality.fromSlider(72f))
        assertEquals("Alta", JpegExportQuality.fromSlider(80f).label)
        assertEquals(JpegExportQuality.UHD_4K, JpegExportQuality.fromSlider(90f))
        assertEquals("4K", JpegExportQuality.fromSlider(100f).label)
        assertEquals(3840, JpegExportQuality.fromSlider(100f).targetLongestPx)

        val lowPct = JpegExportQuality.compressPercentFromSlider(0f)
        val medPct = JpegExportQuality.compressPercentFromSlider(40f)
        val highPct = JpegExportQuality.compressPercentFromSlider(72f)
        val uhdPct = JpegExportQuality.compressPercentFromSlider(100f)
        assertTrue(lowPct in 45..65)
        assertTrue(medPct in 66..84)
        assertTrue(highPct in 85..95)
        assertEquals(100, uhdPct)
        assertTrue(lowPct < medPct && medPct < highPct && highPct < uhdPct)
        assertTrue(JpegExportQuality.detailFromSlider(95f).contains("4K"))
    }

    @Test
    fun `svg exporter generates valid vector svg with paths, shapes, escaped text, eraser masks, and background toggle`() {
        val bmp = Bitmap.createBitmap(200, 150, Bitmap.Config.ARGB_8888)
        val layer = CanvasLayer(
            id = "layer_vec",
            name = "Vectores",
            bitmap = bmp,
            isVisible = true,
            opacity = 0.9f,
            vectorElements = listOf(
                com.example.model.VectorElement.BrushStroke(
                    id = "stroke_1",
                    points = listOf(PointF(10f, 20f), PointF(80f, 40f), PointF(150f, 25f)),
                    brushId = "hard_marker",
                    sizePx = 8f,
                    opacity = 1f,
                    colorInt = Color.RED,
                    engineTypeOverride = BrushEngineType.SOLID_ROUND,
                    seed = 7L
                ),
                com.example.model.VectorElement.BrushStroke(
                    id = "eraser_1",
                    points = listOf(PointF(40f, 10f), PointF(40f, 80f)),
                    brushId = "hard_marker",
                    sizePx = 12f,
                    opacity = 1f,
                    colorInt = Color.BLACK,
                    isEraser = true,
                    engineTypeOverride = BrushEngineType.SOLID_ROUND,
                    seed = 8L
                ),
                com.example.model.VectorElement.Shape(
                    id = "shape_rect",
                    shapeType = ShapeAssistType.RECTANGLE,
                    start = PointF(15f, 50f),
                    end = PointF(70f, 110f),
                    sizePx = 4f,
                    opacity = 1f,
                    colorInt = Color.BLUE,
                    filled = true
                ),
                com.example.model.VectorElement.Shape(
                    id = "shape_circle",
                    shapeType = ShapeAssistType.CIRCLE,
                    start = PointF(90f, 50f),
                    end = PointF(150f, 110f),
                    sizePx = 3f,
                    opacity = 1f,
                    colorInt = Color.GREEN,
                    filled = false
                ),
                com.example.model.VectorElement.Shape(
                    id = "shape_tri",
                    shapeType = ShapeAssistType.TRIANGLE,
                    start = PointF(155f, 50f),
                    end = PointF(195f, 110f),
                    sizePx = 3f,
                    opacity = 1f,
                    colorInt = Color.CYAN,
                    filled = false
                ),
                com.example.model.VectorElement.TextStamp(
                    id = "txt_1",
                    text = "A < B & \"C\"",
                    x = 20f,
                    y = 135f,
                    sizePx = 18f,
                    colorInt = Color.BLACK,
                    bold = true,
                    italic = false
                )
            )
        )

        val svgWithBg = com.example.engine.SvgExporter.exportToSvg(
            layers = listOf(layer),
            width = 200,
            height = 150,
            backgroundStyle = CanvasBackgroundStyle.WHITE,
            includeBackground = true,
            folders = emptyList(),
            title = "Obra & Prueba"
        )
        assertTrue(svgWithBg.contains("<svg"))
        assertTrue(svgWithBg.contains("viewBox=\"0 0 200 150\""))
        assertTrue(svgWithBg.contains("<path"))
        assertTrue(svgWithBg.contains("<rect"))
        assertTrue(svgWithBg.contains("<ellipse"))
        assertTrue(svgWithBg.contains("<polygon"))
        assertTrue(svgWithBg.contains("<mask"))
        assertTrue(svgWithBg.contains("A &lt; B &amp; &quot;C&quot;"))
        assertTrue(svgWithBg.contains("</svg>"))

        val svgTransparent = com.example.engine.SvgExporter.exportToSvg(
            layers = listOf(layer),
            width = 200,
            height = 150,
            backgroundStyle = CanvasBackgroundStyle.WHITE,
            includeBackground = false,
            folders = emptyList(),
            title = "Transparente"
        )
        assertTrue(!svgTransparent.contains("id=\"canvas-bg\""))
        assertTrue(!svgTransparent.contains("<rect x=\"0\" y=\"0\" width=\"200\" height=\"150\" fill=\"#FFFFFF\""))

        bmp.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `4K JPEG export respects custom canvas maximum resolution of 4000 px or more without downscaling`() = kotlinx.coroutines.runBlocking {
        // Smaller than 3840 -> upscales to standard 4K (3840 px)
        assertEquals(3840, JpegExportQuality.UHD_4K.resolveTargetLongestPx(1448, 2048))
        assertTrue(JpegExportQuality.detailFromSlider(95f, 1448, 2048).contains("3840 px"))

        // Equal to or larger than 4000 -> uses canvas maximum, never downscaled to 3840
        assertEquals(4000, JpegExportQuality.UHD_4K.resolveTargetLongestPx(4000, 3000))
        assertEquals(5200, JpegExportQuality.UHD_4K.resolveTargetLongestPx(2048, 1536, requestedLongestPx = 5200))
        assertTrue(JpegExportQuality.detailFromSlider(95f, 2048, 1536, requestedLongestPx = 4500).contains("4500 px"))
        assertTrue(JpegExportQuality.detailFromSlider(95f, 4000, 3000).contains("máximo de la mesa"))

        // Non-4K qualities remain unaffected
        assertEquals(null, JpegExportQuality.HIGH.resolveTargetLongestPx(4000, 3000))

        // Verify persistence and duplication of custom requested export size in repository
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.db.StudioDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val repo = ArtworkRepository(context, db.artworkDao())
            val entity = repo.createNewProject(
                title = "Mural 4500",
                width = 2048,
                height = 1024,
                backgroundStyle = CanvasBackgroundStyle.WHITE,
                requestedExportWidth = 4500,
                requestedExportHeight = 2250
            )
            val loaded = repo.loadProject(entity.id)!!
            assertEquals(4500, loaded.requestedExportWidth)
            assertEquals(2250, loaded.requestedExportHeight)
            assertEquals(4500 to 2250, repo.loadExportTarget(entity.id))

            val copy = repo.duplicateArtwork(entity.id)!!
            assertEquals(4500 to 2250, repo.loadExportTarget(copy.id))

            loaded.layers.forEach { it.bitmap.recycle() }
            repo.deleteArtwork(entity.id)
            repo.deleteArtwork(copy.id)
        } finally {
            db.close()
        }

        // Verify compositeLayers outputs full 4000 px (not 3840 px) for a narrow 2000x50 strip requested at 4000 px
        val stripBmp = Bitmap.createBitmap(2000, 50, Bitmap.Config.ARGB_8888)
        val stripLayer = CanvasLayer(id = "l_strip", name = "Strip", bitmap = stripBmp)
        val target = JpegExportQuality.UHD_4K.resolveTargetLongestPx(2000, 50, requestedLongestPx = 4000)
        val out = ArtworkRepository.compositeLayers(
            layers = listOf(stripLayer),
            width = 2000,
            height = 50,
            backgroundStyle = CanvasBackgroundStyle.WHITE,
            targetLongestPx = target
        )
        assertEquals(4000, out.width)
        assertEquals(100, out.height)
        out.recycle()
        stripBmp.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun `brush strokes extending past artboard bounds are strictly clipped on canvas and SVG export`() {
        val hostBmp = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        val hostCanvas = android.graphics.Canvas(hostBmp)
        hostCanvas.translate(50f, 50f)

        val layerBmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val outOfBoundsStroke = com.example.model.VectorElement.BrushStroke(
            id = "oob_stroke",
            points = listOf(PointF(-40f, 50f), PointF(50f, 50f), PointF(140f, 50f)),
            brushId = "hard_marker",
            sizePx = 24f,
            opacity = 1f,
            colorInt = Color.RED,
            engineTypeOverride = BrushEngineType.SOLID_ROUND,
            seed = 11L
        )
        val layer = CanvasLayer(
            id = "l_clip",
            name = "Clip",
            bitmap = layerBmp,
            vectorElements = emptyList()
        )
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

        // Render an in-progress active stroke that extends well past [-40..140] across a 100x100 artboard
        com.example.engine.VectorRenderer.drawLayerVectors(
            canvas = hostCanvas,
            layer = layer,
            canvasWidth = 100,
            canvasHeight = 100,
            paint = paint,
            activeStroke = outOfBoundsStroke
        )

        // Inside the 100x100 artboard (at host coords 100, 100 => canvas 50, 50) must be painted RED
        assertEquals(Color.RED, hostBmp.getPixel(100, 100))
        // Immediately outside left & right edges (host x=40 => canvas -10, host x=160 => canvas 110) must stay TRANSPARENT
        assertEquals(0, Color.alpha(hostBmp.getPixel(40, 100)))
        assertEquals(0, Color.alpha(hostBmp.getPixel(160, 100)))

        // Also check SVG export includes explicit artboard clipPath
        val svg = com.example.engine.SvgExporter.exportToSvg(
            layers = listOf(layer.copy(vectorElements = listOf(outOfBoundsStroke))),
            width = 100,
            height = 100,
            backgroundStyle = CanvasBackgroundStyle.WHITE,
            includeBackground = true,
            folders = emptyList(),
            title = "Clip Test"
        )
        assertTrue(svg.contains("id=\"artboard_clip\""))
        assertTrue(svg.contains("clip-path=\"url(#artboard_clip)\""))

        layerBmp.recycle()
        hostBmp.recycle()
    }

    @Test
    fun strokeStabilizerAndIndependentPersistenceWorkCorrectly() = kotlinx.coroutines.runBlocking {
        val raw = PointF(100f, 50f)
        val prev = PointF(0f, 0f)

        // Level 0 passes raw input untouched and skips catch-up
        assertEquals(1f, com.example.engine.StrokeStabilizer.smoothingWeight(0), 0.0001f)
        val untouched = com.example.engine.StrokeStabilizer.smooth(prev, raw, 0)
        assertEquals(100f, untouched.x, 0.001f)
        assertEquals(50f, untouched.y, 0.001f)
        assertEquals(null, com.example.engine.StrokeStabilizer.catchUpPoint(prev, raw, 0))
        assertEquals("Apagado", com.example.engine.StrokeStabilizer.describeLevel(0))

        // Level 10 applies strong smoothing and catches up ~55% on release
        assertTrue(com.example.engine.StrokeStabilizer.smoothingWeight(10) < 0.25f)
        val smoothed = com.example.engine.StrokeStabilizer.smooth(prev, raw, 10)
        assertTrue(smoothed.x > 0f && smoothed.x < 30f)
        assertTrue(smoothed.y > 0f && smoothed.y < 15f)
        val catchUp = com.example.engine.StrokeStabilizer.catchUpPoint(PointF(0f, 0f), PointF(10f, 0f), 8)
        org.junit.Assert.assertNotNull(catchUp)
        assertEquals(5.5f, catchUp!!.x, 0.01f)
        assertEquals(null, com.example.engine.StrokeStabilizer.catchUpPoint(PointF(0f, 0f), PointF(1f, 0f), 8))
        assertEquals("Máximo", com.example.engine.StrokeStabilizer.describeLevel(10))

        // Independent brush & eraser stabilizer persistence
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.db.StudioDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val repo = ArtworkRepository(context, db.artworkDao())
            val saved = com.example.data.SavedBrushState(
                activeBrushId = "hard_marker",
                activeEngineType = "SOLID_ROUND",
                activeStrokeLabel = "Trazo Sólido Continuo",
                brushSize = 14f,
                brushOpacity = 0.9f,
                eraserSize = 22f,
                eraserOpacity = 1f,
                stabilizerLevel = 7,
                eraserStabilizerLevel = 3
            )
            repo.saveBrushStateAsync(saved).join()
            val loaded = repo.loadBrushState()
            org.junit.Assert.assertNotNull(loaded)
            assertEquals(7, loaded!!.stabilizerLevel)
            assertEquals(3, loaded.eraserStabilizerLevel)
        } finally {
            db.close()
        }
    }

    @Test
    fun layerOrderCustomPalettesAndBrushAdjustmentsWorkAndPersist() = kotlinx.coroutines.runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            app,
            com.example.data.db.StudioDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val repo = ArtworkRepository(app, db.artworkDao())

            // 1. Custom color palette persistence
            val palettes = listOf(
                com.example.model.CustomColorPalette(
                    id = "pal_1",
                    name = "Atardecer",
                    colorsArgb = listOf(Color.RED, Color.YELLOW, Color.MAGENTA)
                )
            )
            repo.saveCustomPalettesAsync(palettes).join()
            val loadedPalettes = repo.loadCustomPalettes()
            assertEquals(1, loadedPalettes.size)
            assertEquals("Atardecer", loadedPalettes.first().name)
            assertEquals(listOf(Color.RED, Color.YELLOW, Color.MAGENTA), loadedPalettes.first().colorsArgb)

            // 2. Per-brush adjustment overrides persistence
            val savedState = com.example.data.SavedBrushState(
                activeBrushId = "hard_marker",
                activeEngineType = "SOLID_ROUND",
                activeStrokeLabel = "Trazo Sólido Continuo",
                brushSize = 24f,
                brushOpacity = 0.85f,
                eraserSize = 32f,
                eraserOpacity = 0.9f,
                stabilizerLevel = 5,
                perBrushSettings = mapOf(
                    "hard_marker" to com.example.data.SavedBrushSetting(
                        size = 24f,
                        opacity = 0.85f,
                        hardness = 0.35f,
                        spacing = 0.42f,
                        scatter = 0.6f,
                        defaultOpacity = 0.72f,
                        taperStart = 0.5f
                    )
                ),
                eraserStabilizerLevel = 2
            )
            repo.saveBrushStateAsync(savedState).join()
            val restored = repo.loadBrushState()
            org.junit.Assert.assertNotNull(restored)
            val tuned = restored!!.perBrushSettings["hard_marker"]
            org.junit.Assert.assertNotNull(tuned)
            assertEquals(0.35f, tuned!!.hardness!!, 0.001f)
            assertEquals(0.42f, tuned.spacing!!, 0.001f)
            assertEquals(0.6f, tuned.scatter!!, 0.001f)
            assertEquals(0.72f, tuned.defaultOpacity!!, 0.001f)
            assertEquals(0.5f, tuned.taperStart!!, 0.001f)

            // 3. Layer send-to-front & send-to-back via ViewModel + clipping safety
            val vm = com.example.viewmodel.StudioViewModel(app)
            val b0 = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            val b1 = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            val b2 = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            val layers = listOf(
                CanvasLayer(id = "L0", name = "Fondo", bitmap = b0),
                CanvasLayer(id = "L1", name = "Media", bitmap = b1, clippedToBelow = true),
                CanvasLayer(id = "L2", name = "Superior", bitmap = b2)
            )
            val stateField = vm.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val flow = stateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.viewmodel.StudioUiState>
            flow.value = flow.value.copy(isLoading = false, layers = layers, activeLayerIndex = 0)

            vm.moveLayerToFront(0)
            assertEquals(listOf("L1", "L2", "L0"), vm.uiState.value.layers.map { it.id })
            assertEquals(2, vm.uiState.value.activeLayerIndex)

            vm.moveLayerToBack(1) // Move L2 to back
            assertEquals(listOf("L2", "L1", "L0"), vm.uiState.value.layers.map { it.id })
            assertEquals(0, vm.uiState.value.activeLayerIndex)
            org.junit.Assert.assertFalse(vm.uiState.value.layers.first().clippedToBelow)

            // Move clipped L1 to back -> clipping cleared safely
            vm.moveLayerToBack(1)
            assertEquals(listOf("L1", "L2", "L0"), vm.uiState.value.layers.map { it.id })
            org.junit.Assert.assertFalse(vm.uiState.value.layers.first().clippedToBelow)

            b0.recycle()
            b1.recycle()
            b2.recycle()
        } finally {
            db.close()
        }
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun lassoTransformMovesOnlySelectionAndRulerSnapIsExact() {
        // 1. Straight ruler snapping stays strictly on the guide line
        val straightRuler = com.example.engine.RulerState(
            id = "r_str",
            mode = com.example.model.RulerMode.STRAIGHT,
            centerX = 100f,
            centerY = 100f,
            angleDegrees = 0f
        )
        val snappedStraight = com.example.engine.BrushEngine.snapPointToRuler(
            point = android.graphics.PointF(165f, 128f),
            anchorStart = android.graphics.PointF(100f, 100f),
            ruler = straightRuler,
            straightOriginOverride = android.graphics.PointF(100f, 100f)
        )
        assertEquals(165f, snappedStraight.x, 0.01f)
        assertEquals(100f, snappedStraight.y, 0.01f)

        // 2. Circle ruler snapping and arc interpolation stay strictly at ruler.radius
        val circleRuler = com.example.engine.RulerState(
            id = "r_cir",
            mode = com.example.model.RulerMode.CIRCLE,
            centerX = 200f,
            centerY = 200f,
            radius = 80f
        )
        val snappedCircle = com.example.engine.BrushEngine.snapPointToRuler(
            point = android.graphics.PointF(215f, 204f),
            anchorStart = android.graphics.PointF(280f, 200f),
            ruler = circleRuler
        )
        val distCircle = kotlin.math.hypot(snappedCircle.x - 200f, snappedCircle.y - 200f)
        assertEquals(80f, distCircle, 0.05f)

        val shortestDelta = com.example.engine.BrushEngine.shortestAngleDelta(
            Math.toRadians(170.0).toFloat(),
            Math.toRadians(-170.0).toFloat()
        )
        assertEquals(Math.toRadians(20.0).toFloat(), shortestDelta, 0.001f)

        val arcPts = com.example.engine.BrushEngine.interpolateCircleArcPoints(
            fromAngle = 0f,
            toAngle = (kotlin.math.PI / 2.0).toFloat(),
            ruler = circleRuler,
            maxStepDeg = 5f
        )
        org.junit.Assert.assertTrue(arcPts.size >= 18)
        arcPts.forEach { pt ->
            val r = kotlin.math.hypot(pt.x - 200f, pt.y - 200f)
            assertEquals(80f, r, 0.05f)
        }

        // 3. Radial ruler snapping projects onto the locked ray and never flips past center
        val radialRuler = com.example.engine.RulerState(
            id = "r_rad",
            mode = com.example.model.RulerMode.RADIAL,
            centerX = 50f,
            centerY = 50f
        )
        val lockedAngle = 0f
        val snappedRadForward = com.example.engine.BrushEngine.snapPointToRuler(
            point = android.graphics.PointF(120f, 75f),
            anchorStart = android.graphics.PointF(80f, 50f),
            ruler = radialRuler,
            lockedRadialAngleRad = lockedAngle
        )
        assertEquals(120f, snappedRadForward.x, 0.01f)
        assertEquals(50f, snappedRadForward.y, 0.01f)
        val snappedRadBehind = com.example.engine.BrushEngine.snapPointToRuler(
            point = android.graphics.PointF(20f, 60f),
            anchorStart = android.graphics.PointF(80f, 50f),
            ruler = radialRuler,
            lockedRadialAngleRad = lockedAngle
        )
        assertEquals(50f, snappedRadBehind.x, 0.01f)
        assertEquals(50f, snappedRadBehind.y, 0.01f)

        // 4. VectorJsonCodec round-trip preserves rulerSnapped flag
        val stroke = com.example.model.VectorElement.BrushStroke(
            points = listOf(android.graphics.PointF(10f, 10f), android.graphics.PointF(90f, 10f)),
            brushId = "hard_marker",
            sizePx = 6f,
            opacity = 1f,
            colorInt = Color.BLACK,
            rulerSnapped = true
        )
        val encoded = com.example.model.VectorJsonCodec.encode(listOf(stroke))
        val decoded = com.example.model.VectorJsonCodec.decode(encoded)
        assertEquals(1, decoded.size)
        val decodedStroke = decoded.first() as com.example.model.VectorElement.BrushStroke
        org.junit.Assert.assertTrue(decodedStroke.rulerSnapped)

        // 5. Selection-only transform moves pixels inside lasso while outside stays stationary
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.viewmodel.StudioViewModel(app)
        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        // Red block inside selection (15..35, 15..35)
        for (y in 15 until 35) for (x in 15 until 35) bmp.setPixel(x, y, Color.RED)
        // Blue block outside selection (70..90, 70..90)
        for (y in 70 until 90) for (x in 70 until 90) bmp.setPixel(x, y, Color.BLUE)

        val stateField = vm.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = stateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.viewmodel.StudioUiState>
        flow.value = flow.value.copy(
            isLoading = false,
            project = com.example.data.db.ArtworkEntity(
                id = "test_lasso",
                title = "Test Lasso",
                width = 100,
                height = 100,
                backgroundStyle = "WHITE",
                layerCount = 1,
                strokeCount = 0,
                thumbnailPath = "",
                createdAt = 1L,
                updatedAt = 1L
            ),
            layers = listOf(CanvasLayer(id = "L0", name = "Capa", bitmap = bmp)),
            activeLayerIndex = 0
        )

        vm.commitLassoPath(
            listOf(
                android.graphics.PointF(10f, 10f),
                android.graphics.PointF(40f, 10f),
                android.graphics.PointF(40f, 40f),
                android.graphics.PointF(10f, 40f)
            )
        )
        vm.selectTool(com.example.model.StudioTool.TRANSFORM)
        val preview = vm.uiState.value.transformState
        org.junit.Assert.assertNotNull(preview)
        org.junit.Assert.assertTrue(preview!!.isSelectionTransform)
        val outsideBmp = preview.baseBitmapOutsideSelection!!
        assertEquals(Color.BLUE, outsideBmp.getPixel(80, 80))
        assertEquals(0, Color.alpha(outsideBmp.getPixel(25, 25)))
        assertEquals(Color.RED, preview.sourceBitmap!!.getPixel(15, 15))

        flow.value = flow.value.copy(
            transformState = preview.copy(
                offsetX = preview.offsetX + 20f,
                offsetY = preview.offsetY + 20f
            )
        )
        vm.applyTransform()

        val resultBmp = vm.uiState.value.layers.first().bitmap
        // Blue block outside selection stayed stationary
        assertEquals(Color.BLUE, resultBmp.getPixel(80, 80))
        // Original red area was cut out
        assertEquals(0, Color.alpha(resultBmp.getPixel(25, 25)))
        // Red block moved by (+20, +20) to around (45, 45)
        assertEquals(Color.RED, resultBmp.getPixel(45, 45))

        bmp.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun folderTransformMovesAllLayersInFolderAndRespectsSelection() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.viewmodel.StudioViewModel(app)

        val folder = LayerFolder(id = "F1", name = "Grupo", isExpanded = true, opacity = 0.8f)
        val bmpInside1 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val bmpInside2 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val bmpOutside = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        for (y in 15 until 35) for (x in 15 until 35) {
            bmpInside1.setPixel(x, y, Color.RED)
            bmpInside2.setPixel(x, y, Color.GREEN)
        }
        for (y in 70 until 90) for (x in 70 until 90) {
            bmpOutside.setPixel(x, y, Color.BLUE)
        }
        // Also place a yellow mark outside lasso on layer 1 inside folder
        for (y in 70 until 85) for (x in 15 until 30) {
            bmpInside1.setPixel(x, y, Color.YELLOW)
        }

        val stateField = vm.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = stateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.viewmodel.StudioUiState>
        flow.value = flow.value.copy(
            isLoading = false,
            project = com.example.data.db.ArtworkEntity(
                id = "test_folder_move",
                title = "Test Folder Move",
                width = 100,
                height = 100,
                backgroundStyle = "WHITE",
                layerCount = 3,
                strokeCount = 0,
                thumbnailPath = "",
                createdAt = 1L,
                updatedAt = 1L
            ),
            folders = listOf(folder),
            layers = listOf(
                CanvasLayer(id = "L0", name = "Fondo", bitmap = bmpOutside),
                CanvasLayer(id = "L1", name = "Adentro 1", bitmap = bmpInside1, folderId = "F1"),
                CanvasLayer(id = "L2", name = "Adentro 2", bitmap = bmpInside2, folderId = "F1")
            ),
            activeLayerIndex = 0
        )

        // 1. Folder + lasso selection transform moves only selected area on BOTH layers inside F1
        vm.commitLassoPath(
            listOf(
                android.graphics.PointF(10f, 10f),
                android.graphics.PointF(40f, 10f),
                android.graphics.PointF(40f, 40f),
                android.graphics.PointF(10f, 40f)
            )
        )
        vm.startMoveFolder("F1")
        val selPreview = vm.uiState.value.transformState
        org.junit.Assert.assertNotNull(selPreview)
        assertEquals("F1", selPreview!!.targetFolderId)
        org.junit.Assert.assertTrue(selPreview.isSelectionTransform)
        assertEquals(setOf("L1", "L2"), selPreview.folderLayerIds)

        flow.value = flow.value.copy(
            transformState = selPreview.copy(
                offsetX = selPreview.offsetX + 20f,
                offsetY = selPreview.offsetY + 20f
            )
        )
        vm.applyTransform()

        // Outside layer untouched
        assertEquals(Color.BLUE, vm.uiState.value.layers[0].bitmap.getPixel(80, 80))
        // Unselected region inside folder layer 1 untouched
        assertEquals(Color.YELLOW, vm.uiState.value.layers[1].bitmap.getPixel(22, 77))
        // Selected regions on BOTH folder layers moved (+20, +20)
        assertEquals(0, Color.alpha(vm.uiState.value.layers[1].bitmap.getPixel(25, 25)))
        assertEquals(Color.RED, vm.uiState.value.layers[1].bitmap.getPixel(45, 45))
        assertEquals(0, Color.alpha(vm.uiState.value.layers[2].bitmap.getPixel(25, 25)))
        assertEquals(Color.GREEN, vm.uiState.value.layers[2].bitmap.getPixel(45, 45))

        // 2. Clear selection and transform WHOLE folder (also shifts yellow pixel on L1 + updates folder opacity)
        vm.clearSelection()
        vm.startMoveFolder("F1")
        val fullPreview = vm.uiState.value.transformState
        org.junit.Assert.assertNotNull(fullPreview)
        assertEquals("F1", fullPreview!!.targetFolderId)
        org.junit.Assert.assertFalse(fullPreview.isSelectionTransform)
        assertEquals(0.8f, fullPreview.opacity, 0.001f)

        flow.value = flow.value.copy(
            transformState = fullPreview.copy(offsetX = 10f, offsetY = 0f, opacity = 0.5f)
        )
        vm.applyTransform()

        // Both folder layers shifted by +10 on X
        assertEquals(Color.RED, vm.uiState.value.layers[1].bitmap.getPixel(55, 45))
        assertEquals(Color.YELLOW, vm.uiState.value.layers[1].bitmap.getPixel(32, 77))
        assertEquals(Color.GREEN, vm.uiState.value.layers[2].bitmap.getPixel(55, 45))
        // Folder opacity updated
        assertEquals(0.5f, vm.uiState.value.folders.first().opacity, 0.001f)
        // Layer outside folder stayed completely stationary
        assertEquals(Color.BLUE, vm.uiState.value.layers[0].bitmap.getPixel(80, 80))

        // 3. Selecting an individual layer clears selectedFolderId
        vm.selectLayer(0)
        org.junit.Assert.assertNull(vm.uiState.value.selectedFolderId)

        bmpInside1.recycle()
        bmpInside2.recycle()
        bmpOutside.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun vectorTransformKeepsElementsVectorAcrossLayerFolderAndSelection() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.viewmodel.StudioViewModel(app)

        val strokeInside = com.example.model.VectorElement.BrushStroke(
            id = "s_in",
            points = listOf(android.graphics.PointF(20f, 20f), android.graphics.PointF(30f, 30f)),
            brushId = com.example.model.BrushCatalog.allBrushes.first().id,
            sizePx = 4f,
            opacity = 1f,
            colorInt = Color.RED
        )
        val strokeOutside = com.example.model.VectorElement.BrushStroke(
            id = "s_out",
            points = listOf(android.graphics.PointF(75f, 75f), android.graphics.PointF(85f, 85f)),
            brushId = com.example.model.BrushCatalog.allBrushes.first().id,
            sizePx = 4f,
            opacity = 1f,
            colorInt = Color.BLUE
        )
        val shapeRect = com.example.model.VectorElement.Shape(
            id = "sh_1",
            shapeType = com.example.model.ShapeAssistType.RECTANGLE,
            start = android.graphics.PointF(20f, 20f),
            end = android.graphics.PointF(40f, 40f),
            sizePx = 2f,
            opacity = 1f,
            colorInt = Color.GREEN,
            filled = true
        )
        val mangaPanel = com.example.model.VectorElement.MangaPanel(
            id = "mp_1",
            start = android.graphics.PointF(15f, 15f),
            end = android.graphics.PointF(45f, 45f),
            borderWidth = 3f,
            borderColor = Color.BLACK
        )
        val textStamp = com.example.model.VectorElement.TextStamp(
            id = "tx_1",
            text = "Hola",
            x = 25f,
            y = 30f,
            sizePx = 12f,
            colorInt = Color.MAGENTA,
            bold = true,
            italic = false
        )

        val folder = com.example.model.LayerFolder(id = "VF1", name = "Vectores", opacity = 1f)
        val bmpL0 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val bmpL1 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val bmpL2 = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val layer0 = CanvasLayer(id = "VL0", name = "Lazo Vec", bitmap = bmpL0, vectorElements = listOf(strokeInside, strokeOutside))
        val layer1 = CanvasLayer(id = "VL1", name = "Formas", bitmap = bmpL1, folderId = "VF1", vectorElements = listOf(shapeRect, mangaPanel))
        val layer2 = CanvasLayer(id = "VL2", name = "Texto", bitmap = bmpL2, folderId = "VF1", vectorElements = listOf(textStamp))
        com.example.engine.VectorRenderer.rebuildLayerBitmap(layer0, 100, 100)
        com.example.engine.VectorRenderer.rebuildLayerBitmap(layer1, 100, 100)
        com.example.engine.VectorRenderer.rebuildLayerBitmap(layer2, 100, 100)

        val stateField = vm.javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = stateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.viewmodel.StudioUiState>
        flow.value = flow.value.copy(
            isLoading = false,
            project = com.example.data.db.ArtworkEntity(
                id = "test_vector_transform",
                title = "Vector Transform",
                width = 100,
                height = 100,
                backgroundStyle = "WHITE",
                layerCount = 3,
                strokeCount = 5,
                thumbnailPath = "",
                createdAt = 1L,
                updatedAt = 1L
            ),
            folders = listOf(folder),
            layers = listOf(layer0, layer1, layer2),
            activeLayerIndex = 0
        )

        // 1. Lasso selection transform on pure vector layer moves only inside stroke and keeps both as vectors
        vm.commitLassoPath(
            listOf(
                android.graphics.PointF(10f, 10f),
                android.graphics.PointF(45f, 10f),
                android.graphics.PointF(45f, 45f),
                android.graphics.PointF(10f, 45f)
            )
        )
        vm.selectTool(com.example.model.StudioTool.TRANSFORM)
        val selT = vm.uiState.value.transformState!!
        org.junit.Assert.assertTrue(selT.isSelectionTransform)
        org.junit.Assert.assertEquals(setOf("s_in"), selT.vectorSelectionInsideIds["VL0"])
        flow.value = flow.value.copy(
            transformState = selT.copy(offsetX = selT.offsetX + 10f, offsetY = selT.offsetY + 5f, scale = 1.5f)
        )
        vm.applyTransform()

        val vl0AfterSel = vm.uiState.value.layers[0].vectorElements
        assertEquals(2, vl0AfterSel.size)
        val movedIn = vl0AfterSel.first { it.id == "s_in" } as com.example.model.VectorElement.BrushStroke
        val keptOut = vl0AfterSel.first { it.id == "s_out" } as com.example.model.VectorElement.BrushStroke
        assertEquals(6f, movedIn.sizePx, 0.01f)
        assertEquals(4f, keptOut.sizePx, 0.01f)
        assertEquals(75f, keptOut.points[0].x, 0.01f)
        assertEquals(75f, keptOut.points[0].y, 0.01f)
        org.junit.Assert.assertTrue(movedIn.points[0].x > 20f)

        // Undo restores exact original vector coordinates & size
        vm.undo()
        val vl0Restored = vm.uiState.value.layers[0].vectorElements
        val restoredIn = vl0Restored.first { it.id == "s_in" } as com.example.model.VectorElement.BrushStroke
        assertEquals(4f, restoredIn.sizePx, 0.01f)
        assertEquals(20f, restoredIn.points[0].x, 0.01f)

        // 2. Full single-layer vector transform preserves vectors, scales stroke, and Undo restores
        vm.clearSelection()
        vm.selectLayer(1)
        vm.selectTool(com.example.model.StudioTool.TRANSFORM)
        val layerT = vm.uiState.value.transformState!!
        flow.value = flow.value.copy(
            transformState = layerT.copy(offsetX = 12f, offsetY = -4f, scale = 2f, rotationDeg = 30f)
        )
        vm.applyTransform()

        val vl1After = vm.uiState.value.layers[1].vectorElements
        assertEquals(2, vl1After.size)
        val rectAfter = vl1After.first { it.id == "sh_1" } as com.example.model.VectorElement.Shape
        val panelAfter = vl1After.first { it.id == "mp_1" } as com.example.model.VectorElement.MangaPanel
        assertEquals(4f, rectAfter.sizePx, 0.01f)
        assertEquals(30f, rectAfter.rotationDeg, 0.01f)
        assertEquals(6f, panelAfter.borderWidth, 0.01f)
        assertEquals(30f, panelAfter.rotationDeg, 0.01f)

        // 3. Full folder vector transform rotates/scales ALL folder layers and leaves outside layer untouched
        vm.startMoveFolder("VF1")
        val folderT = vm.uiState.value.transformState!!
        flow.value = flow.value.copy(
            transformState = folderT.copy(offsetX = 5f, offsetY = 5f, scale = 1.5f, rotationDeg = 15f)
        )
        vm.applyTransform()

        val vl1Folder = vm.uiState.value.layers[1].vectorElements
        val vl2Folder = vm.uiState.value.layers[2].vectorElements
        assertEquals(2, vl1Folder.size)
        assertEquals(1, vl2Folder.size)
        val rectFolder = vl1Folder.first { it.id == "sh_1" } as com.example.model.VectorElement.Shape
        val textFolder = vl2Folder.first { it.id == "tx_1" } as com.example.model.VectorElement.TextStamp
        assertEquals(45f, rectFolder.rotationDeg, 0.01f)
        assertEquals(6f, rectFolder.sizePx, 0.01f)
        assertEquals(15f, textFolder.rotationDeg, 0.01f)
        assertEquals(18f, textFolder.sizePx, 0.01f)
        // Layer outside folder stayed completely untouched
        val outsideStrokeAfter = vm.uiState.value.layers[0].vectorElements
            .first { it.id == "s_in" } as com.example.model.VectorElement.BrushStroke
        assertEquals(20f, outsideStrokeAfter.points[0].x, 0.01f)

        // 4. JSON round-trip preserves rotationDeg & SVG export includes rotate(...)
        val encoded = com.example.model.VectorJsonCodec.encode(listOf(rectFolder, panelAfter, textFolder))
        val decoded = com.example.model.VectorJsonCodec.decode(encoded)
        assertEquals(3, decoded.size)
        assertEquals(45f, (decoded[0] as com.example.model.VectorElement.Shape).rotationDeg, 0.01f)
        assertEquals(30f, (decoded[1] as com.example.model.VectorElement.MangaPanel).rotationDeg, 0.01f)
        assertEquals(15f, (decoded[2] as com.example.model.VectorElement.TextStamp).rotationDeg, 0.01f)

        val svg = com.example.engine.SvgExporter.exportToSvg(
            layers = vm.uiState.value.layers,
            width = 100,
            height = 100,
            backgroundStyle = com.example.model.CanvasBackgroundStyle.WHITE,
            folders = vm.uiState.value.folders
        )
        org.junit.Assert.assertTrue("SVG should contain rotate(45", svg.contains("rotate(45"))
        org.junit.Assert.assertTrue("SVG should contain rotate(15", svg.contains("rotate(15"))

        bmpL0.recycle()
        bmpL1.recycle()
        bmpL2.recycle()
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun outlineBrushRendersCustomBorderColorPersistsAndExportsSvg() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = com.example.viewmodel.StudioViewModel(app)

        val outlineBrush = com.example.model.BrushCatalog.allBrushes.firstOrNull {
            it.id == "outline_border" && it.engineType == com.example.model.BrushEngineType.OUTLINE_STROKE
        }
        org.junit.Assert.assertNotNull("Catalog must contain Contorno brush", outlineBrush)

        // Update outline color and width ratio in ViewModel
        vm.selectBrush(outlineBrush!!)
        vm.selectColor(androidx.compose.ui.graphics.Color(0xFFFFFFFF))
        vm.selectOutlineColor(androidx.compose.ui.graphics.Color(0xFFFF0000))
        vm.setOutlineWidthRatio(0.40f)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFF0000), vm.uiState.value.outlineColor)
        assertEquals(0.40f, vm.uiState.value.outlineWidthRatio, 0.001f)

        // Render a horizontal outline stroke at y=50 with sizePx=10 and borderWidth=4 (outerW=18 -> half=9)
        val stroke = com.example.model.VectorElement.BrushStroke(
            id = "out_1",
            points = listOf(android.graphics.PointF(20f, 50f), android.graphics.PointF(80f, 50f)),
            brushId = outlineBrush.id,
            sizePx = 10f,
            opacity = 1f,
            colorInt = Color.WHITE,
            engineTypeOverride = com.example.model.BrushEngineType.OUTLINE_STROKE,
            outlineColorInt = Color.RED,
            outlineWidthRatio = 0.40f
        )
        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val layer = CanvasLayer(id = "OL1", name = "Contorno", bitmap = bmp, vectorElements = listOf(stroke))
        com.example.engine.VectorRenderer.rebuildLayerBitmap(layer, 100, 100)

        // Center of stroke should be WHITE fill; 7px away from center should be RED outline; 15px away should be transparent
        assertEquals(Color.WHITE, bmp.getPixel(50, 50))
        assertEquals(Color.RED, bmp.getPixel(50, 43))
        assertEquals(Color.RED, bmp.getPixel(50, 57))
        assertEquals(0, Color.alpha(bmp.getPixel(50, 35)))

        // JSON codec round-trips outlineColorInt and outlineWidthRatio
        val encoded = com.example.model.VectorJsonCodec.encode(listOf(stroke))
        val decoded = com.example.model.VectorJsonCodec.decode(encoded)
        assertEquals(1, decoded.size)
        val decodedStroke = decoded.first() as com.example.model.VectorElement.BrushStroke
        assertEquals(Color.RED, decodedStroke.outlineColorInt)
        assertEquals(0.40f, decodedStroke.outlineWidthRatio, 0.001f)

        // Transforming vector stroke keeps outlineColorInt and outlineWidthRatio intact while scaling sizePx
        val matrix = android.graphics.Matrix().apply { postScale(2f, 2f, 50f, 50f) }
        val transformed = com.example.model.transformVectorElement(
            stroke, matrix, scale = 2f, rotationDeg = 0f, flipH = false, flipV = false
        ) as com.example.model.VectorElement.BrushStroke
        assertEquals(Color.RED, transformed.outlineColorInt)
        assertEquals(0.40f, transformed.outlineWidthRatio, 0.001f)
        assertEquals(20f, transformed.sizePx, 0.01f)

        // SVG export emits outer RED path (#ff0000) before inner WHITE path (#ffffff)
        val svg = com.example.engine.SvgExporter.exportToSvg(
            layers = listOf(layer),
            width = 100,
            height = 100,
            backgroundStyle = com.example.model.CanvasBackgroundStyle.TRANSPARENT
        )
        val redIdx = svg.indexOf("stroke=\"#ff0000\"", ignoreCase = true)
        val whiteIdx = svg.indexOf("stroke=\"#ffffff\"", ignoreCase = true)
        org.junit.Assert.assertTrue("SVG should contain red outline stroke", redIdx >= 0)
        org.junit.Assert.assertTrue("SVG should contain white fill stroke", whiteIdx >= 0)
        org.junit.Assert.assertTrue("Outer outline path must be emitted before inner fill path", redIdx < whiteIdx)

        bmp.recycle()
    }
}
