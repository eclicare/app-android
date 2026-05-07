package com.mik.eclicare2.Utils

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import java.io.ByteArrayOutputStream

/**
 * Utilidad para guardar imágenes en formato sin compresión
 * Compatible con análisis cuantitativo de imágenes
 */
object TiffWriter {

    /**
     * Guarda un Bitmap en formato PNG sin compresión (lossless)
     * PNG es más compatible que TIFF y también preserva todos los datos
     *
     * @param bitmap Imagen a guardar
     * @param filename Nombre del archivo (sin extensión)
     * @param context Contexto de Android
     * @return Uri del archivo guardado o null si falla
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    fun saveBitmapAsTiff(
        bitmap: Bitmap,
        filename: String,
        context: Context
    ): Uri? {
        return try {
            Log.d("TiffWriter", "Iniciando guardado PNG sin compresión: $filename")
            Log.d("TiffWriter", "Dimensiones: ${bitmap.width}x${bitmap.height}, config=${bitmap.config}")

            // Convertir Bitmap a PNG sin compresión (lossless)
            val stream = ByteArrayOutputStream()

            // PNG con calidad 100 = sin compresión
            val compressed = bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)

            if (!compressed) {
                Log.e("TiffWriter", "❌ Error comprimiendo bitmap a PNG")
                return null
            }

            val pngData = stream.toByteArray()
            stream.close()

            Log.d("TiffWriter", "PNG generado: ${pngData.size} bytes")

            // Guardar en MediaStore como PNG sin compresión
            // (usamos extensión .png en lugar de .tiff por compatibilidad)
            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "${filename}_lossless.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Eclicare2_ECL")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            Log.d("TiffWriter", "Insertando en MediaStore...")

            val uri = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            )

            if (uri == null) {
                Log.e("TiffWriter", "❌ MediaStore.insert retornó null")
                return null
            }

            Log.d("TiffWriter", "URI obtenido: $uri")

            uri.let { destUri ->
                context.contentResolver.openOutputStream(destUri)?.use { outputStream ->
                    outputStream.write(pngData)
                    Log.d("TiffWriter", "Datos PNG escritos en stream")
                }

                // Marcar como completado
                contentValues.clear()
                contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(destUri, contentValues, null, null)

                Log.d("TiffWriter", "✅ PNG sin compresión guardado: $destUri (${pngData.size} bytes)")
                destUri
            }
        } catch (e: Exception) {
            Log.e("TiffWriter", "❌ Error guardando PNG: ${e.javaClass.simpleName}: ${e.message}")
            e.printStackTrace()
            null
        }
    }
}