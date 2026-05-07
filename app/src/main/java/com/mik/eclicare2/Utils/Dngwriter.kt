package com.mik.eclicare2.Utils

import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.media.Image
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.exifinterface.media.ExifInterface

/**
 * Utilidad para guardar imágenes RAW en formato DNG
 * Preserva TODA la información del sensor sin procesamiento
 * Ideal para señales ECL de baja intensidad
 */
object DngWriter {

    /**
     * Guarda una imagen RAW como DNG (Digital Negative)
     * @param image Imagen RAW del sensor (ImageFormat.RAW_SENSOR)
     * @param captureResult Resultado de captura con metadatos
     * @param characteristics Características de la cámara
     * @param filename Nombre del archivo (sin extensión)
     * @param context Contexto de Android
     * @return Uri del archivo guardado o null si falla
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun saveImageAsDng(
        image: Image,
        captureResult: CaptureResult?,
        characteristics: CameraCharacteristics,
        filename: String,
        context: Context,
        orientationDegrees: Int = 0   // ← NUEVO, rotación en grados (0, 90, 180, 270)
    ): Uri? {
        return try {
            val dngCreator = captureResult?.let { DngCreator(characteristics, it) }

            if (dngCreator != null) {
                // El sensor trasero suele estar orientado 90° respecto al dispositivo.
                // Hay que compensar: (sensorOrientation - deviceRotation + 360) % 360
                val sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
                val totalRotation = (sensorOrientation - orientationDegrees + 360) % 360

                val exifOrientation = when (totalRotation) {
                    90  -> ExifInterface.ORIENTATION_ROTATE_90
                    180 -> ExifInterface.ORIENTATION_ROTATE_180
                    270 -> ExifInterface.ORIENTATION_ROTATE_270
                    else -> ExifInterface.ORIENTATION_NORMAL
                }
                dngCreator.setOrientation(exifOrientation)
                Log.d("DngWriter", "sensor=$sensorOrientation device=$orientationDegrees total=$totalRotation EXIF=$exifOrientation")
            }

            // Guardar en MediaStore
            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "${filename}.dng")
                put(MediaStore.Images.Media.MIME_TYPE, "image/x-adobe-dng")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Eclicare2_ECL")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            Log.d("DngWriter", "Insertando en MediaStore...")

            val uri = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            )

            if (uri == null) {
                Log.e("DngWriter", "❌ MediaStore.insert retornó null")
                dngCreator?.close()
                return null
            }

            Log.d("DngWriter", "URI obtenido: $uri")

            // Escribir DNG
            var writeSuccess = false
            context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                Log.d("DngWriter", "Escribiendo datos DNG...")
                dngCreator?.writeImage(outputStream, image)
                writeSuccess = true
                Log.d("DngWriter", "✅ writeImage completado")
            }

            if (!writeSuccess) {
                Log.e("DngWriter", "❌ No se pudo abrir outputStream")
                dngCreator?.close()
                return null
            }

            dngCreator?.close()
            Log.d("DngWriter", "DngCreator cerrado")

            // Marcar como completado
            contentValues.clear()
            contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
            val updated = context.contentResolver.update(uri, contentValues, null, null)
            Log.d("DngWriter", "MediaStore actualizado (rows=$updated)")

            Log.d("DngWriter", "=== ✅ DNG GUARDADO EXITOSAMENTE: $uri ===")
            uri

        } catch (e: Exception) {
            Log.e("DngWriter", "=== ❌ ERROR GUARDANDO DNG ===")
            Log.e("DngWriter", "Tipo: ${e.javaClass.simpleName}")
            Log.e("DngWriter", "Mensaje: ${e.message}")
            Log.e("DngWriter", "Stack trace:")
            e.printStackTrace()
            null
        }
    }

    /**
     * Obtiene las características de la cámara
     */
    fun getCameraCharacteristics(context: Context, cameraId: String): CameraCharacteristics {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return cameraManager.getCameraCharacteristics(cameraId)
    }
}