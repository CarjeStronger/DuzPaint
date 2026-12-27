package com.example.data

import android.content.Context
import com.example.model.CanvasUnit
import com.example.model.CustomCanvasPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class CustomPresetRepository(context: Context) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val lock = Any()

    private val _presets = MutableStateFlow(readPresets())
    val presets: StateFlow<List<CustomCanvasPreset>> = _presets.asStateFlow()

    suspend fun addPreset(
        name: String,
        widthValue: Float,
        heightValue: Float,
        unit: CanvasUnit
    ): CustomCanvasPreset = withContext(Dispatchers.IO) {
        val cleanName = name.trim().ifEmpty { "Medida personalizada" }
        val safeW = widthValue.coerceAtLeast(MIN_VALUE)
        val safeH = heightValue.coerceAtLeast(MIN_VALUE)
        val preset = CustomCanvasPreset(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            widthValue = safeW,
            heightValue = safeH,
            unit = unit,
            createdAt = System.currentTimeMillis()
        )
        synchronized(lock) {
            val updated = listOf(preset) + _presets.value
            writePresetsAtomically(updated)
            _presets.value = updated
        }
        preset
    }

    suspend fun updatePreset(
        id: String,
        name: String,
        widthValue: Float,
        heightValue: Float,
        unit: CanvasUnit
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanName = name.trim().ifEmpty { "Medida personalizada" }
        val safeW = widthValue.coerceAtLeast(MIN_VALUE)
        val safeH = heightValue.coerceAtLeast(MIN_VALUE)
        synchronized(lock) {
            val current = _presets.value
            if (current.none { it.id == id }) return@withContext false
            val updated = current.map { existing ->
                if (existing.id == id) {
                    existing.copy(
                        name = cleanName,
                        widthValue = safeW,
                        heightValue = safeH,
                        unit = unit
                    )
                } else {
                    existing
                }
            }
            writePresetsAtomically(updated)
            _presets.value = updated
            true
        }
    }

    suspend fun deletePreset(id: String): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = _presets.value
            val updated = current.filterNot { it.id == id }
            if (updated.size == current.size) return@withContext false
            writePresetsAtomically(updated)
            _presets.value = updated
            true
        }
    }

    private fun readPresets(): List<CustomCanvasPreset> = synchronized(lock) {
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = file.readText()
            if (raw.isBlank()) return emptyList()
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val width = obj.optDouble("widthValue", Double.NaN).toFloat()
                    val height = obj.optDouble("heightValue", Double.NaN).toFloat()
                    if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) continue
                    val unit = CanvasUnit.fromSymbol(obj.optString("unit", CanvasUnit.CENTIMETERS.symbol))
                    val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    add(CustomCanvasPreset(id, name, width, height, unit, createdAt))
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun writePresetsAtomically(presets: List<CustomCanvasPreset>) {
        val array = JSONArray()
        presets.forEach { preset ->
            array.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("widthValue", preset.widthValue.toDouble())
                    put("heightValue", preset.heightValue.toDouble())
                    put("unit", preset.unit.symbol)
                    put("createdAt", preset.createdAt)
                }
            )
        }
        val parent = file.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(array.toString())
        if (file.exists() && !tmp.renameTo(file)) {
            file.writeText(array.toString())
            tmp.delete()
        } else if (!file.exists()) {
            tmp.renameTo(file)
        }
    }

    companion object {
        private const val FILE_NAME = "custom_canvas_presets.json"
        private const val MIN_VALUE = 0.01f
    }
}
