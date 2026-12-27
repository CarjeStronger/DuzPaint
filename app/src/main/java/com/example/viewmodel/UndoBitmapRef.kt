package com.example.viewmodel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Memory-bounded snapshot of a layer bitmap for Undo/Redo history.
 *
 * Recent entries stay uncompressed in RAM for instant undo/redo.
 * Older entries spill losslessly as PNG files into the app cache directory
 * so long drawing sessions can undo/redo hundreds of actions without OOM.
 */
class UndoBitmapRef(initialBitmap: Bitmap) {
    private val lock = Any()
    private var memoryBitmap: Bitmap? = initialBitmap
    private var diskFile: File? = null
    private var disposed: Boolean = false
    private val width: Int = initialBitmap.width
    private val height: Int = initialBitmap.height

    fun isInMemory(): Boolean = synchronized(lock) {
        !disposed && memoryBitmap?.let { !it.isRecycled } == true
    }

    /**
     * Losslessly compresses the in-memory bitmap to a temp PNG in [dir] and
     * releases RAM only after the file write finishes atomically.
     */
    fun spillToDisk(dir: File) {
        val snapshotToWrite: Bitmap = synchronized(lock) {
            if (disposed || diskFile != null) return
            val mem = memoryBitmap
            if (mem == null || mem.isRecycled) return
            mem
        }

        if (!dir.exists() && !dir.mkdirs()) return
        val id = UUID.randomUUID().toString()
        val tmpFile = File(dir, "undo_$id.tmp")
        val finalFile = File(dir, "undo_$id.png")

        val wroteOk = try {
            FileOutputStream(tmpFile).use { out ->
                snapshotToWrite.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
            }
            if (tmpFile.renameTo(finalFile)) {
                true
            } else {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
                true
            }
        } catch (_: Throwable) {
            runCatching { tmpFile.delete() }
            runCatching { finalFile.delete() }
            false
        }

        if (!wroteOk) return

        synchronized(lock) {
            if (disposed) {
                runCatching { finalFile.delete() }
                return
            }
            diskFile = finalFile
            memoryBitmap?.let { if (!it.isRecycled) it.recycle() }
            memoryBitmap = null
        }
    }

    /**
     * Replaces [target]'s contents with this snapshot, decoding from disk if spilled.
     */
    fun drawInto(target: Bitmap): Boolean {
        if (target.isRecycled) return false
        val (mem, file) = synchronized(lock) {
            if (disposed) return false
            memoryBitmap to diskFile
        }
        if (mem != null && !mem.isRecycled) {
            synchronized(lock) {
                if (disposed || mem.isRecycled) return false
                target.eraseColor(Color.TRANSPARENT)
                Canvas(target).drawBitmap(mem, 0f, 0f, null)
                return true
            }
        }
        if (file != null && file.exists()) {
            val decoded = decodeMutableFile(file) ?: return false
            target.eraseColor(Color.TRANSPARENT)
            Canvas(target).drawBitmap(decoded, 0f, 0f, null)
            decoded.recycle()
            return true
        }
        return false
    }

    /**
     * Returns an independent mutable ARGB_8888 bitmap copy owned by the caller.
     */
    fun copyMutable(): Bitmap? {
        val (mem, file) = synchronized(lock) {
            if (disposed) return null
            memoryBitmap to diskFile
        }
        if (mem != null && !mem.isRecycled) {
            synchronized(lock) {
                if (disposed || mem.isRecycled) return null
                return mem.copy(Bitmap.Config.ARGB_8888, true)
            }
        }
        if (file != null && file.exists()) {
            return decodeMutableFile(file)
        }
        return null
    }

    /**
     * Releases both RAM bitmap and any spilled temp PNG file.
     */
    fun dispose() {
        val fileToDelete: File?
        val memToRecycle: Bitmap?
        synchronized(lock) {
            if (disposed) return
            disposed = true
            memToRecycle = memoryBitmap
            memoryBitmap = null
            fileToDelete = diskFile
            diskFile = null
        }
        memToRecycle?.let { if (!it.isRecycled) it.recycle() }
        fileToDelete?.let { runCatching { it.delete() } }
    }

    private fun decodeMutableFile(file: File): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply {
                inMutable = true
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            if (decoded.isMutable && decoded.config == Bitmap.Config.ARGB_8888) {
                decoded
            } else {
                val copy = decoded.copy(Bitmap.Config.ARGB_8888, true)
                decoded.recycle()
                copy
            }
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        fun from(bitmap: Bitmap): UndoBitmapRef = UndoBitmapRef(bitmap)
        fun copyOf(source: Bitmap): UndoBitmapRef =
            UndoBitmapRef(source.copy(Bitmap.Config.ARGB_8888, true))
    }
}
