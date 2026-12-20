package com.example.engine3d

import android.content.Context
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Persists user-brushed Grip & Magnesia maps per climbing route in app-private storage.
 */
class GripMapStorage(private val context: Context) {

    private fun fileFor(routeId: String): File =
        File(context.filesDir, "grip_brush_${routeId}.bin")

    fun save(routeId: String, field: RockSurfaceField) {
        val delta = field.exportBrushState()
        val chalk = field.exportChalkState()
        runCatching {
            DataOutputStream(fileFor(routeId).outputStream().buffered()).use { out ->
                out.writeInt(delta.size)
                for (v in delta) out.writeFloat(v)
                out.writeInt(chalk.size)
                for (v in chalk) out.writeFloat(v)
            }
        }
    }

    fun loadInto(routeId: String, field: RockSurfaceField): Boolean {
        val file = fileFor(routeId)
        if (!file.exists()) return false
        return runCatching {
            DataInputStream(file.inputStream().buffered()).use { input ->
                val deltaLen = input.readInt()
                val delta = FloatArray(deltaLen) { input.readFloat() }
                val chalkLen = input.readInt()
                val chalk = FloatArray(chalkLen) { input.readFloat() }
                field.importBrushState(delta, chalk)
            }
            true
        }.getOrDefault(false)
    }

    fun clear(routeId: String) {
        runCatching { fileFor(routeId).delete() }
    }
}
