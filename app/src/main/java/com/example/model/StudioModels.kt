package com.example.model

import android.graphics.Bitmap
import android.graphics.PorterDuff
import androidx.compose.ui.graphics.Color

enum class StudioTool(val label: String) {
    BRUSH("Pincel"),
    ERASER("Borrador"),
    SMUDGE("Difuminar"),
    BLUR("Desenfoque"),
    BUCKET("Relleno"),
    EYEDROPPER("Gotero"),
    LASSO("Lazo"),
    LASSO_FILL("Relleno lazo"),
    MAGIC_WAND("Varita"),
    TRANSFORM("Transformar"),
    TEXT("Texto"),
    MANGA_FRAME("Viñeta"),
    SHAPE("Formas")
}

enum class ShapeAssistType(val label: String) {
    LINE("Línea"),
    RECTANGLE("Rectángulo"),
    CIRCLE("Círculo"),
    TRIANGLE("Triángulo"),
    STAR("Estrella")
}

enum class BrushCategory(val label: String) {
    INK("Entintado"),
    BRUSHES("Brochas"),
    PAINT("Pintura"),
    SKETCH("Boceto"),
    FX("Efectos")
}

enum class BrushEngineType {
    SOLID_ROUND,
    SOFT_AIRBRUSH,
    PARTICLE_SPRAY,
    WATERCOLOR,
    OIL_BRISTLE,
    GRAPHITE_PENCIL,
    CHARCOAL,
    CALLIGRAPHY,
    NEON_GLOW,
    PIXEL_SQUARE,
    SPARKLE_STAR,
    HALFTONE_DOT,
    DOTTED_CHAIN,
    DASHED_TECHNICAL,
    FLAT_BRUSH,
    FAN_BRUSH,
    DRY_BRUSH,
    PALETTE_KNIFE,
    SUMI_INK,
    MECHANICAL_PENCIL,
    CHALK_ROUGH,
    DOUBLE_LINE,
    STITCH_DASH,
    RIBBON_WAVE,
    BOKEH_CIRCLE,
    FOLIAGE_LEAF,
    RAINBOW_CHROMATIC,
    HAIR_TAPERED,
    OUTLINE_STROKE
}

data class BrushPreset(
    val id: String,
    val name: String,
    val category: BrushCategory,
    val engineType: BrushEngineType,
    val defaultSize: Float,
    val defaultOpacity: Float,
    val hardness: Float,
    val spacing: Float,
    val taperStart: Float = 0f,
    val taperEnd: Float = 0f,
    val scatter: Float = 0f
)

object BrushCatalog {
    val allBrushes: List<BrushPreset> = listOf(
        // Entintado
        BrushPreset("hard_marker", "Rotulador", BrushCategory.INK, BrushEngineType.SOLID_ROUND, 16f, 1f, 0.96f, 0.1f),
        BrushPreset("hair_tapered", "Cabello Puntiagudo", BrushCategory.INK, BrushEngineType.HAIR_TAPERED, 14f, 1f, 0.96f, 0.05f, taperStart = 0.45f, taperEnd = 0.45f),
        BrushPreset("calligraphy", "Caligrafía Biselada", BrushCategory.INK, BrushEngineType.CALLIGRAPHY, 26f, 1f, 0.95f, 0.06f),
        BrushPreset("outline_border", "Contorno", BrushCategory.INK, BrushEngineType.OUTLINE_STROKE, 24f, 1f, 1f, 0.08f),

        // Brochas artísticas
        BrushPreset("flat_bristle", "Brocha Plana", BrushCategory.BRUSHES, BrushEngineType.FLAT_BRUSH, 44f, 0.92f, 0.85f, 0.10f),
        BrushPreset("fan_brush", "Brocha Abanico", BrushCategory.BRUSHES, BrushEngineType.FAN_BRUSH, 58f, 0.78f, 0.7f, 0.14f),
        BrushPreset("dry_brush", "Brocha Seca", BrushCategory.BRUSHES, BrushEngineType.DRY_BRUSH, 46f, 0.75f, 0.65f, 0.16f, scatter = 0.25f),
        BrushPreset("palette_knife", "Brocha Espátula", BrushCategory.BRUSHES, BrushEngineType.PALETTE_KNIFE, 48f, 0.96f, 0.92f, 0.08f),
        BrushPreset("sumi_brush", "Brocha Sumi-e", BrushCategory.BRUSHES, BrushEngineType.SUMI_INK, 34f, 0.95f, 0.9f, 0.09f),

        // Pintura
        BrushPreset("airbrush_norm", "Aerógrafo Suave", BrushCategory.PAINT, BrushEngineType.SOFT_AIRBRUSH, 50f, 1f, 0.12f, 0.12f),
        BrushPreset("watercolor", "Acuarela", BrushCategory.PAINT, BrushEngineType.WATERCOLOR, 48f, 0.38f, 0.28f, 0.14f),
        BrushPreset("oil_impasto", "Óleo Texturizado", BrushCategory.PAINT, BrushEngineType.OIL_BRISTLE, 38f, 0.88f, 0.75f, 0.12f),

        // Boceto
        BrushPreset("graphite", "Lápiz Grafito", BrushCategory.SKETCH, BrushEngineType.GRAPHITE_PENCIL, 7f, 0.78f, 0.65f, 0.12f, scatter = 0.1f),
        BrushPreset("charcoal", "Carboncillo", BrushCategory.SKETCH, BrushEngineType.CHARCOAL, 22f, 0.82f, 0.45f, 0.14f, scatter = 0.3f),
        BrushPreset("rough_chalk", "Tiza / Pastel", BrushCategory.SKETCH, BrushEngineType.CHALK_ROUGH, 26f, 0.8f, 0.5f, 0.16f, scatter = 0.35f),

        // Efectos
        BrushPreset("neon_glow", "Neón Luminoso", BrushCategory.FX, BrushEngineType.NEON_GLOW, 20f, 1f, 0.85f, 0.08f),
        BrushPreset("spray_particles", "Spray Partículas", BrushCategory.FX, BrushEngineType.PARTICLE_SPRAY, 54f, 0.75f, 0.8f, 0.25f, scatter = 1f),
        BrushPreset("sparkle_star", "Destellos Estrella", BrushCategory.FX, BrushEngineType.SPARKLE_STAR, 36f, 0.95f, 0.95f, 0.9f, scatter = 0.85f),
        BrushPreset("foliage_leaves", "Brocha de Hojas", BrushCategory.FX, BrushEngineType.FOLIAGE_LEAF, 36f, 0.92f, 0.9f, 0.65f, scatter = 0.7f),
        BrushPreset("pixel_art", "Pixel Art", BrushCategory.FX, BrushEngineType.PIXEL_SQUARE, 16f, 1f, 1f, 0.25f)
    )
}

enum class LayerBlendMode(val label: String, val porterDuff: PorterDuff.Mode) {
    NORMAL("Normal", PorterDuff.Mode.SRC_OVER),
    MULTIPLY("Multiplicar", PorterDuff.Mode.MULTIPLY),
    SCREEN("Trama", PorterDuff.Mode.SCREEN),
    OVERLAY("Superponer", PorterDuff.Mode.OVERLAY),
    DARKEN("Oscurecer", PorterDuff.Mode.DARKEN),
    LIGHTEN("Aclarar", PorterDuff.Mode.LIGHTEN),
    ADD("Añadir (Brillo)", PorterDuff.Mode.ADD),
    XOR("Exclusivo (XOR)", PorterDuff.Mode.XOR),
    SRC_ATOP("Recorte (Atop)", PorterDuff.Mode.SRC_ATOP)
}

data class LayerFolder(
    val id: String,
    val name: String,
    val isVisible: Boolean = true,
    val isExpanded: Boolean = true,
    val opacity: Float = 1f
)

data class AppliedLayerFilter(
    val filterType: FilterType,
    val intensity: Float
)

data class CanvasLayer(
    val id: String,
    val name: String,
    val bitmap: Bitmap,
    val isVisible: Boolean = true,
    val opacity: Float = 1f,
    val blendMode: LayerBlendMode = LayerBlendMode.NORMAL,
    val alphaLock: Boolean = false,
    val clippedToBelow: Boolean = false,
    val isReference: Boolean = false,
    val folderId: String? = null,
    val activeFilter: AppliedLayerFilter? = null,
    val vectorElements: List<VectorElement> = emptyList(),
    val vectorBaseBitmap: Bitmap? = null
)

enum class FlipDirection(val label: String, val subtitle: String) {
    HORIZONTAL("Voltear Horizontal", "Espejo Izquierda ↔ Derecha"),
    VERTICAL("Voltear Vertical", "Espejo Arriba ↕ Abajo"),
    BOTH_180("Voltear 180°", "Invierte Horizontal y Vertical"),
    DIAGONAL_MAIN("Diagonal ↘", "Reflejo en diagonal principal"),
    DIAGONAL_ANTI("Diagonal ↙", "Reflejo en diagonal inversa"),
    ROTATE_90_CW("Rotar 90° Der", "Giro un cuarto a la derecha"),
    ROTATE_90_CCW("Rotar 90° Izq", "Giro un cuarto a la izquierda")
}

enum class RulerMode(val label: String) {
    NONE("Sin regla"),
    STRAIGHT("Regla recta"),
    CIRCLE("Regla circular"),
    RADIAL("Perspectiva radial"),
    SYMMETRY_VERTICAL("Espejo vertical"),
    SYMMETRY_HORIZONTAL("Espejo horizontal"),
    SYMMETRY_QUAD("Simetría cuádruple"),
    KALEIDOSCOPE("Caleidoscopio")
}

enum class FilterCategory(val label: String) {
    LINEART("Dibujo y Lineart"),
    FX("Efectos e Iluminación"),
    BLUR_SHARP("Desenfoque y Nitidez"),
    COLOR("Color y Tono")
}

enum class FilterType(
    val label: String,
    val description: String,
    val category: FilterCategory,
    val hasIntensity: Boolean = true
) {
    EXTRACT_LINEART("Extraer Dibujo Lineal", "Convierte fotos o bocetos en líneas limpias", FilterCategory.LINEART, true),
    LINE_COLOR("Cambiar Color de Trazo", "Tiñe el lineart con el color activo", FilterCategory.LINEART, false),
    STROKE_OUTLINE("Trazo / Contorno Exterior", "Añade un borde sólido alrededor del dibujo", FilterCategory.LINEART, true),

    OUTER_GLOW("Resplandor Exterior", "Crea un halo luminoso alrededor de la capa", FilterCategory.FX, true),
    DROP_SHADOW("Sombra Paralela", "Proyecta una sombra suave bajo el dibujo", FilterCategory.FX, true),
    CHROMATIC_ABERRATION("Aberración Cromática", "Desfase RGB estilo anime o glitch", FilterCategory.FX, true),
    MANGA_HALFTONE("Trama de Puntos (Manga)", "Convierte tonos en trama de cómic", FilterCategory.FX, true),

    GAUSSIAN_BLUR("Desenfoque Gaussiano", "Suaviza sombras, luces o fondos", FilterCategory.BLUR_SHARP, true),
    MOTION_BLUR("Desenfoque de Movimiento", "Efecto dinámico de velocidad en trazo", FilterCategory.BLUR_SHARP, true),
    SHARPEN("Enfocar / Nitidez", "Realza detalles y define los bordes", FilterCategory.BLUR_SHARP, true),

    BRIGHTNESS_CONTRAST("Brillo y Contraste", "Equilibra luz y fuerza tonal de la capa", FilterCategory.COLOR, true),
    HUE_SATURATION("Saturación de Color", "Intensifica o suaviza los colores", FilterCategory.COLOR, true),
    GRAYSCALE("Escala de Grises", "Convierte la capa a blanco y negro", FilterCategory.COLOR, false),
    INVERT("Invertir Colores", "Invierte tonos para negativos o lineart", FilterCategory.COLOR, false),
    PIXELATE("Mosaico / Pixelado", "Transforma la capa en bloques pixel art", FilterCategory.COLOR, true)
}

enum class CanvasBackgroundStyle(val label: String, val colorInt: Int) {
    WHITE("Fondo blanco", android.graphics.Color.WHITE),
    TRANSPARENT("Fondo transparente", android.graphics.Color.TRANSPARENT)
}

enum class ExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    PNG("PNG", "png", "image/png"),
    JPEG("JPEG", "jpg", "image/jpeg"),
    SVG("SVG", "svg", "image/svg+xml")
}

enum class JpegExportQuality(
    val label: String,
    val detail: String,
    val compressQuality: Int,
    val targetLongestPx: Int? = null
) {
    LOW("Baja", "Calidad 60% · Archivo ligero", 60),
    MEDIUM("Media", "Calidad 82% · Equilibrado", 82),
    HIGH("Alta", "Calidad 95% · Máximo detalle", 95),
    UHD_4K("4K", "Resolución 4K (mín. 3840 px o máx. mesa) · 98%", 98, targetLongestPx = 3840);

    fun resolveTargetLongestPx(
        canvasWidth: Int,
        canvasHeight: Int,
        requestedLongestPx: Int? = null
    ): Int? {
        val baseTarget = targetLongestPx ?: return null
        val canvasLongest = maxOf(
            canvasWidth.coerceAtLeast(1),
            canvasHeight.coerceAtLeast(1),
            (requestedLongestPx ?: 0).coerceAtLeast(0)
        )
        return maxOf(baseTarget, canvasLongest)
    }

    companion object {
        fun fromSlider(progress: Float): JpegExportQuality = when {
            progress <= 25f -> LOW
            progress <= 55f -> MEDIUM
            progress <= 80f -> HIGH
            else -> UHD_4K
        }

        fun compressPercentFromSlider(progress: Float): Int {
            val p = progress.coerceIn(0f, 100f)
            return when {
                p <= 25f -> (48f + (p / 25f) * 17f).toInt()
                p <= 55f -> (66f + ((p - 25f) / 30f) * 18f).toInt()
                p <= 80f -> (85f + ((p - 55f) / 25f) * 10f).toInt()
                else -> (96f + ((p - 80f) / 20f) * 4f).toInt()
            }.coerceIn(45, 100)
        }

        fun detailFromSlider(
            progress: Float,
            canvasWidth: Int = 0,
            canvasHeight: Int = 0,
            requestedLongestPx: Int? = null
        ): String {
            val quality = fromSlider(progress)
            val pct = compressPercentFromSlider(progress)
            return when (quality) {
                LOW -> "Compresión $pct% · Archivo muy ligero"
                MEDIUM -> "Compresión $pct% · Equilibrio entre peso y nitidez"
                HIGH -> "Compresión $pct% · Resolución original y gran detalle"
                UHD_4K -> {
                    val canvasLongest = maxOf(canvasWidth, canvasHeight, requestedLongestPx ?: 0)
                    val resolved = if (canvasLongest > 0) {
                        UHD_4K.resolveTargetLongestPx(canvasWidth, canvasHeight, requestedLongestPx) ?: 3840
                    } else {
                        3840
                    }
                    if (canvasLongest > 3840) {
                        "Compresión $pct% · Resolución 4K (${resolved} px, máximo de la mesa)"
                    } else {
                        "Compresión $pct% · Resolución 4K (${resolved} px)"
                    }
                }
            }
        }
    }
}

enum class CanvasUnit(val symbol: String, val label: String) {
    PIXELS("px", "Píxeles"),
    MILLIMETERS("mm", "Milímetros"),
    CENTIMETERS("cm", "Centímetros"),
    METERS("m", "Metros");

    fun toRawPixels(value: Float): Float = when (this) {
        PIXELS -> value
        MILLIMETERS -> value * PX_PER_MM
        CENTIMETERS -> value * PX_PER_CM
        METERS -> value * PX_PER_M
    }

    fun toPixels(value: Float): Int =
        kotlin.math.round(toRawPixels(value)).toInt().coerceIn(MIN_CANVAS_PX, MAX_CANVAS_PX)

    fun fitToCanvasPixels(widthValue: Float, heightValue: Float): Pair<Int, Int> {
        val rawW = toRawPixels(widthValue).coerceAtLeast(1f)
        val rawH = toRawPixels(heightValue).coerceAtLeast(1f)
        val maxDim = maxOf(rawW, rawH)
        val scale = when {
            maxDim > MAX_CANVAS_PX -> MAX_CANVAS_PX / maxDim
            maxDim < MIN_CANVAS_PX -> MIN_CANVAS_PX / maxDim
            else -> 1f
        }
        val fittedW = kotlin.math.round(rawW * scale).toInt().coerceIn(MIN_CANVAS_PX, MAX_CANVAS_PX)
        val fittedH = kotlin.math.round(rawH * scale).toInt().coerceIn(MIN_CANVAS_PX, MAX_CANVAS_PX)
        return fittedW to fittedH
    }

    fun toMillimeters(value: Float): Float = when (this) {
        PIXELS -> value / PX_PER_MM
        MILLIMETERS -> value
        CENTIMETERS -> value * 10f
        METERS -> value * 1000f
    }

    fun fromMillimeters(mm: Float): Float = when (this) {
        PIXELS -> mm * PX_PER_MM
        MILLIMETERS -> mm
        CENTIMETERS -> mm / 10f
        METERS -> mm / 1000f
    }

    fun convertValue(value: Float, targetUnit: CanvasUnit): Float =
        if (this == targetUnit) value else targetUnit.fromMillimeters(toMillimeters(value))

    fun formatValue(value: Float): String = when (this) {
        PIXELS -> kotlin.math.round(value).toInt().toString()
        MILLIMETERS -> formatTrimmed(value, decimals = 1)
        CENTIMETERS -> formatTrimmed(value, decimals = 1)
        METERS -> formatTrimmed(value, decimals = 3)
    }

    fun formatNumber(px: Int): String = when (this) {
        PIXELS -> px.toString()
        MILLIMETERS -> formatTrimmed(px / PX_PER_MM, decimals = 1)
        CENTIMETERS -> formatTrimmed(px / PX_PER_CM, decimals = 1)
        METERS -> formatTrimmed(px / PX_PER_M, decimals = 3)
    }

    fun formatFromMillimeters(mm: Float): String = when (this) {
        PIXELS -> kotlin.math.round(mm * PX_PER_MM).toInt().toString()
        MILLIMETERS -> formatTrimmed(mm, decimals = 1)
        CENTIMETERS -> formatTrimmed(mm / 10f, decimals = 1)
        METERS -> formatTrimmed(mm / 1000f, decimals = 3)
    }

    fun formatDimensions(widthPx: Int, heightPx: Int): String =
        "${formatNumber(widthPx)} × ${formatNumber(heightPx)} $symbol"

    fun formatRawDimensions(widthValue: Float, heightValue: Float): String =
        "${formatValue(widthValue)} × ${formatValue(heightValue)} $symbol"

    fun formatPhysicalDimensions(widthMm: Float, heightMm: Float): String {
        if (this == PIXELS) {
            val (pxW, pxH) = MILLIMETERS.fitToCanvasPixels(widthMm, heightMm)
            return "$pxW × $pxH px"
        }
        return "${formatFromMillimeters(widthMm)} × ${formatFromMillimeters(heightMm)} $symbol"
    }

    companion object {
        const val MIN_CANVAS_PX = 256
        const val MAX_CANVAS_PX = 2048
        const val BASE_DPI = 150f
        private const val PX_PER_MM = BASE_DPI / 25.4f
        private const val PX_PER_CM = BASE_DPI / 2.54f
        private const val PX_PER_M = BASE_DPI / 0.0254f

        fun parseDecimal(input: String): Float? =
            input.trim().replace(',', '.').toFloatOrNull()

        fun fromSymbol(symbol: String): CanvasUnit =
            entries.find { it.symbol.equals(symbol, ignoreCase = true) || it.name.equals(symbol, ignoreCase = true) }
                ?: PIXELS

        private fun formatTrimmed(value: Float, decimals: Int): String {
            val pattern = "%.${decimals}f"
            val formatted = String.format(java.util.Locale.US, pattern, value)
            if (!formatted.contains('.')) return formatted
            return formatted.trimEnd('0').trimEnd('.')
        }
    }
}

data class CanvasPreset(
    val id: String,
    val title: String,
    val category: String,
    val widthMm: Float,
    val heightMm: Float,
    val defaultUnit: CanvasUnit = CanvasUnit.MILLIMETERS
) {
    private val resolved: Pair<Int, Int>
        get() = CanvasUnit.MILLIMETERS.fitToCanvasPixels(widthMm, heightMm)

    val width: Int
        get() = resolved.first

    val height: Int
        get() = resolved.second

    val subtitle: String
        get() = defaultUnit.formatPhysicalDimensions(widthMm, heightMm)
}

object CanvasPresets {
    val items = listOf(
        CanvasPreset("a3", "A3", "Serie ISO", 297f, 420f, CanvasUnit.MILLIMETERS),
        CanvasPreset("a4", "A4", "Serie ISO", 210f, 297f, CanvasUnit.MILLIMETERS),
        CanvasPreset("a5", "A5", "Serie ISO", 148f, 210f, CanvasUnit.MILLIMETERS),
        CanvasPreset("a6", "A6", "Serie ISO", 105f, 148f, CanvasUnit.MILLIMETERS),
        CanvasPreset("carta", "Carta", "Estándar", 215.9f, 279.4f, CanvasUnit.CENTIMETERS),
        CanvasPreset("oficio", "Oficio", "Estándar", 215.9f, 355.6f, CanvasUnit.CENTIMETERS),
        CanvasPreset("tabloide", "Tabloide", "Estándar", 279.4f, 431.8f, CanvasUnit.CENTIMETERS),
        CanvasPreset("media_carta", "Media Carta", "Estándar", 139.7f, 215.9f, CanvasUnit.CENTIMETERS),
        CanvasPreset("ejecutivo", "Ejecutivo", "Estándar", 184.2f, 266.7f, CanvasUnit.CENTIMETERS),
        CanvasPreset("poster_50x70", "Póster 50×70", "Gran formato", 500f, 700f, CanvasUnit.CENTIMETERS)
    )
}

data class CustomCanvasPreset(
    val id: String,
    val name: String,
    val widthValue: Float,
    val heightValue: Float,
    val unit: CanvasUnit,
    val createdAt: Long = System.currentTimeMillis()
) {
    val resolvedPixels: Pair<Int, Int>
        get() = unit.fitToCanvasPixels(widthValue, heightValue)

    fun displayDimensions(): String = unit.formatRawDimensions(widthValue, heightValue)
}

data class ColorPalettePreset(
    val name: String,
    val colors: List<Color>
)

data class CustomColorPalette(
    val id: String,
    val name: String,
    val colorsArgb: List<Int>,
    val createdAt: Long = System.currentTimeMillis()
)

object StudioPalettes {
    val presets = listOf(
        ColorPalettePreset(
            "Esenciales",
            listOf(
                Color(0xFF000000), Color(0xFFFFFFFF), Color(0xFF64748B), Color(0xFFEF4444),
                Color(0xFFF97316), Color(0xFFFACC15), Color(0xFF22C55E), Color(0xFF06B6D4),
                Color(0xFF3B82F6), Color(0xFF8B5CF6), Color(0xFFEC4899), Color(0xFF78350F)
            )
        ),
        ColorPalettePreset(
            "Piel y Retrato",
            listOf(
                Color(0xFFFFF1E6), Color(0xFFFDE2CE), Color(0xFFF9C9A9), Color(0xFFE8A882),
                Color(0xFFC9825B), Color(0xFF9E5A3C), Color(0xFF6E3B25), Color(0xFF3E1F14),
                Color(0xFFF4978E), Color(0xFFE56B6F), Color(0xFFB56576), Color(0xFF6D597A)
            )
        ),
        ColorPalettePreset(
            "Neón Cyberpunk",
            listOf(
                Color(0xFF0B0C14), Color(0xFF1A1B2E), Color(0xFF00F5D4), Color(0xFF00BBF9),
                Color(0xFF9B5DE5), Color(0xFFF15BB5), Color(0xFFFEE440), Color(0xFFFF006E),
                Color(0xFFFB5607), Color(0xFF3A86FF), Color(0xFF8338EC), Color(0xFFE0FBFC)
            )
        ),
        ColorPalettePreset(
            "Acuarela Pastel",
            listOf(
                Color(0xFFFFADAD), Color(0xFFFFD6A5), Color(0xFFFDFFB6), Color(0xFFCAFFBF),
                Color(0xFF9BF6FF), Color(0xFFA0C4FF), Color(0xFFBDB2FF), Color(0xFFFFC6FF),
                Color(0xFFFDF8F5), Color(0xFFE2ECE9), Color(0xFFBEE1E6), Color(0xFFCDD5AE)
            )
        )
    )
}

fun formatDrawingDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0L -> "${hours}h ${minutes}m"
        minutes > 0L -> "${minutes}m ${seconds}s"
        else -> "${seconds}s"
    }
}
