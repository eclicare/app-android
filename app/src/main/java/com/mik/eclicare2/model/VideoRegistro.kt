package com.mik.eclicare2.model

// Modelo VideoRegistro simplificado para datos de servidor
data class VideoRegistro(
    val id: Long,
    val videoPath: String,
    val analysisMode: String,
    val timestamp: String,
    val totalFrames: Int,
    val llabAvg: String?, // Los valores vienen como strings del servidor
    val xyzAvg: String?,
    val vhsvAvg: String?,
    val redAvg: String?,
    val date: String,
    val createdAt: String
) {
    // Funciones para convertir strings a float para mostrar
    fun getLabAverage(): Float {
        return try {
            llabAvg?.toFloatOrNull() ?: 0f
        } catch (e: Exception) {
            0f
        }
    }

    fun getXyzAverage(): Float {
        return try {
            xyzAvg?.toFloatOrNull() ?: 0f
        } catch (e: Exception) {
            0f
        }
    }

    fun getVhsvAverage(): Float {
        return try {
            vhsvAvg?.toFloatOrNull() ?: 0f
        } catch (e: Exception) {
            0f
        }
    }

    fun getRedAverage(): Float {
        return try {
            redAvg?.toFloatOrNull() ?: 0f
        } catch (e: Exception) {
            0f
        }
    }
}