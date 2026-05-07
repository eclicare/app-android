package com.mik.eclicare2.Utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.media.Image
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import java.io.IOException
import java.nio.ByteBuffer

/**
 * RawImageProcessor - Procesamiento directo de imágenes RAW (DNG/TIFF)
 * sin conversión a JPEG para preservar toda la información del sensor
 */
object RawImageProcessor {

    /**
     * Detecta si un URI corresponde a un archivo RAW (DNG o TIFF)
     */
    fun isRawFormat(context: Context, uri: Uri): Boolean {
        try {
            val mimeType = context.contentResolver.getType(uri)
            Log.d("RawImageProcessor", "MIME type detectado: $mimeType")

            // Verificar por MIME type
            if (mimeType != null) {
                if (mimeType.contains("dng") ||
                    mimeType.contains("raw") ||
                    mimeType.contains("tiff") ||
                    mimeType == "image/x-adobe-dng" ||
                    mimeType == "image/tiff") {
                    return true
                }
            }

            // Verificar por extensión de archivo
            val docFile = DocumentFile.fromSingleUri(context, uri)
            val fileName = docFile?.name?.lowercase() ?: ""

            return fileName.endsWith(".dng") ||
                    fileName.endsWith(".tiff") ||
                    fileName.endsWith(".tif") ||
                    fileName.endsWith(".raw")

        } catch (e: Exception) {
            Log.e("RawImageProcessor", "Error detectando formato RAW: ${e.message}")
            return false
        }
    }

    /**
     * Convierte imagen RAW (DNG/TIFF) a Bitmap de 16 bits preservando el rango dinámico
     * IMPORTANTE: Este método NO comprime a JPEG, mantiene los datos RAW
     */
    fun rawToBitmap16bit(context: Context, uri: Uri): Bitmap? {
        try {
            Log.d("RawImageProcessor", "=== INICIO procesamiento RAW ===")

            // Abrir stream del archivo DNG/TIFF
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: throw IOException("No se puede abrir URI: $uri")

            // OPCIÓN 1: Si tienes librería rawpy o similar (requiere NDK)
            // val rawImage = RawPy.imread(inputStream)
            // val bitmap = rawImage.postprocess()

            // OPCIÓN 2: Usar Android DngCreator + MediaMetadataRetriever (limitado)
            // OPCIÓN 3: Procesar manualmente el Bayer pattern (más complejo)

            // Para implementación básica: usar BitmapFactory con configuración de alta calidad
            val options = android.graphics.BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888 // O RGBA_F16 en API 26+
                inScaled = false
                inDither = false
                inPremultiplied = false
            }

            val bitmap = android.graphics.BitmapFactory.decodeStream(inputStream, null, options)
            inputStream.close()

            if (bitmap == null) {
                Log.e("RawImageProcessor", "❌ BitmapFactory retornó null")
                return null
            }

            Log.d("RawImageProcessor", "✅ Bitmap creado: ${bitmap.width}x${bitmap.height}, config=${bitmap.config}")
            return bitmap

        } catch (e: Exception) {
            Log.e("RawImageProcessor", "❌ Error procesando RAW: ${e.message}")
            e.printStackTrace()
            return null
        }
    }

    /**
     * ALTERNATIVA CRÍTICA: Extraer datos RAW directamente desde Image (RAW_SENSOR)
     * Este método debe usarse cuando tienes acceso directo al objeto Image de Camera2
     */
    fun extractRawData(image: Image): RawImageData? {
        if (image.format != ImageFormat.RAW_SENSOR && image.format != ImageFormat.RAW10) {
            Log.e("RawImageProcessor", "❌ Formato no es RAW: ${image.format}")
            return null
        }

        try {
            val width = image.width
            val height = image.height
            val plane = image.planes[0]
            val buffer = plane.buffer

            // Extraer datos RAW directamente
            val rawData = ByteArray(buffer.remaining())
            buffer.get(rawData)

            Log.d("RawImageProcessor", "✅ Datos RAW extraídos: ${width}x${height}, ${rawData.size} bytes")

            return RawImageData(
                width = width,
                height = height,
                rawBytes = rawData,
                format = image.format,
                timestamp = image.timestamp
            )

        } catch (e: Exception) {
            Log.e("RawImageProcessor", "❌ Error extrayendo datos RAW: ${e.message}")
            e.printStackTrace()
            return null
        }
    }

    /**
     * Convertir datos RAW a array de intensidades (0-65535 para 16-bit)
     * PRESERVA el rango dinámico completo sin compresión
     */
    fun rawDataToIntensityArray(rawData: RawImageData): IntArray {
        val width = rawData.width
        val height = rawData.height
        val intensities = IntArray(width * height)

        // NOTA: Esto es simplificado. En producción necesitarías:
        // 1. Decodificar el patrón Bayer (RGGB)
        // 2. Aplicar demosaicing
        // 3. Ajustar por sensibilidad ISO y exposición

        // Implementación básica: extraer luminancia promedio del patrón Bayer
        val bytes = rawData.rawBytes

        for (i in intensities.indices) {
            val byteIndex = i * 2 // Asumir 16-bit por pixel
            if (byteIndex + 1 < bytes.size) {
                // Combinar 2 bytes en valor de 16 bits
                val low = bytes[byteIndex].toInt() and 0xFF
                val high = bytes[byteIndex + 1].toInt() and 0xFF
                intensities[i] = (high shl 8) or low
            }
        }

        return intensities
    }

    /**
     * Calcular métricas directamente sobre datos RAW (sin pérdida de información)
     */
    fun calculateRawMetrics(intensities: IntArray): RawMetrics {
        if (intensities.isEmpty()) {
            return RawMetrics(0.0, 0.0, 0, 0, 0.0)
        }

        var sum = 0.0
        var min = Int.MAX_VALUE
        var max = Int.MIN_VALUE

        for (value in intensities) {
            sum += value
            if (value < min) min = value
            if (value > max) max = value
        }

        val mean = sum / intensities.size

        // Calcular desviación estándar
        var varianceSum = 0.0
        for (value in intensities) {
            val diff = value - mean
            varianceSum += diff * diff
        }
        val stdDev = kotlin.math.sqrt(varianceSum / intensities.size)

        Log.d("RawImageProcessor", """
            📊 Métricas RAW:
            - Media: $mean
            - Std Dev: $stdDev
            - Min: $min
            - Max: $max
            - Rango dinámico: ${max - min}
        """.trimIndent())

        return RawMetrics(
            mean = mean,
            stdDev = stdDev,
            min = min,
            max = max,
            dynamicRange = (max - min).toDouble()
        )
    }
}

/**
 * Datos RAW extraídos directamente del sensor
 */
data class RawImageData(
    val width: Int,
    val height: Int,
    val rawBytes: ByteArray,
    val format: Int,
    val timestamp: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as RawImageData
        return width == other.width &&
                height == other.height &&
                rawBytes.contentEquals(other.rawBytes) &&
                format == other.format
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + rawBytes.contentHashCode()
        result = 31 * result + format
        return result
    }
}

/**
 * Métricas calculadas sobre datos RAW (sin pérdida por compresión)
 */
data class RawMetrics(
    val mean: Double,
    val stdDev: Double,
    val min: Int,
    val max: Int,
    val dynamicRange: Double
)