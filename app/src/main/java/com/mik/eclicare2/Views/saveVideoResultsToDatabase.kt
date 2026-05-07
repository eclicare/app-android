package com.mik.eclicare2.Views

import android.content.Context
import android.net.Uri
import android.util.Log
import com.mik.eclicare2.Utils.UnsafeOkHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import com.mik.eclicare2.Utils.Constants

class saveVideoResultsToDatabase {

    suspend fun saveVideoResultsToDatabase(
        videoUri: Uri,
        context: Context,
        analysisMode: String,
        labValues: List<Float>,
        xyzValues: List<Float>,
        vValues: List<Float>,
        redAvgValues: List<Float>
    ) {
        withContext(Dispatchers.IO) {
            try {
                val client = UnsafeOkHttpClient.get()

                Log.d("VideoSave", "Iniciando proceso de guardado...")
                Log.d("VideoSave", "Video URI: $videoUri")
                Log.d("VideoSave", "Analysis Mode: $analysisMode")
                Log.d("VideoSave", "Total frames: ${labValues.size}")

                // 1. Convertir el URI del video a un archivo temporal
                val videoFile = getVideoFileFromUri(context, videoUri)
                Log.d("VideoSave", "Archivo temporal creado: ${videoFile.name}, tamaño: ${videoFile.length()} bytes")

                // 2. Subir el video usando uploadVideo.php
                val videoId = System.currentTimeMillis().toString()
                val fileName = videoFile.name
                val mediaType = when {
                    fileName.endsWith(".mp4", ignoreCase = true) -> "video/mp4"
                    fileName.endsWith(".avi", ignoreCase = true) -> "video/x-msvideo"
                    fileName.endsWith(".mov", ignoreCase = true) -> "video/quicktime"
                    fileName.endsWith(".mkv", ignoreCase = true) -> "video/x-matroska"
                    else -> "video/mp4"
                }.toMediaTypeOrNull()

                Log.d("VideoSave", "Media type detectado: $mediaType")

                val uploadBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("id", videoId)
                    .addFormDataPart("tipo", "video_results")
                    .addFormDataPart("video", videoFile.name, videoFile.asRequestBody(mediaType))
                    .build()

                Log.d("VideoSave", "Iniciando subida del video...")

                val uploadRequest = Request.Builder()
                    .url(Constants.UPLOAD_VIDEO_URL)
                    .post(uploadBody)
                    .build()

                val uploadResponse = client.newCall(uploadRequest).execute()
                val responseBody = uploadResponse.body?.string() ?: ""

                Log.d("VideoSave", "Respuesta del servidor (upload): $responseBody")
                Log.d("VideoSave", "Código de respuesta: ${uploadResponse.code}")

                if (responseBody.isEmpty()) {
                    throw Exception("El servidor devolvió una respuesta vacía al subir el video. Código: ${uploadResponse.code}")
                }

                val uploadJson = JSONObject(responseBody)
                if (uploadJson.optInt("success", 0) != 1) {
                    throw Exception("Error al subir el video: ${uploadJson.optString("message")}")
                }

                val videoReference = uploadJson.optString("filename", "video_results-$videoId.mp4")
                val videoUrl = "${Constants.VIDEO_BASE_URL}$videoReference"

                Log.d("VideoSave", "Video subido exitosamente: $videoReference")

                // 3. NUEVO: Verificar que el archivo está disponible en el servidor
                Log.d("VideoSave", "Verificando disponibilidad del video en el servidor...")
                if (!verifyFileExistsWithRetry(client, videoUrl)) {
                    throw Exception("El video se subió pero no está disponible en el servidor después de múltiples intentos")
                }
                Log.d("VideoSave", "✅ Video verificado y accesible en: $videoUrl")

                // 4. Calcular estadísticas de los valores
                val labStats = calculateStats(labValues)
                val xyzStats = calculateStats(xyzValues)
                val vStats = calculateStats(vValues)
                val redStats = calculateStats(redAvgValues)

                Log.d("VideoSave", "Estadísticas calculadas:")
                Log.d("VideoSave", "Lab - Avg: ${labStats.avg}, Min: ${labStats.min}, Max: ${labStats.max}")
                Log.d("VideoSave", "XYZ - Avg: ${xyzStats.avg}, Min: ${xyzStats.min}, Max: ${xyzStats.max}")

                // 5. Insertar los resultados en la base de datos
                val formBody = FormBody.Builder()
                    .add("video", videoReference)
                    .add("video_url", videoUrl) // Guardar URL completa
                    .add("analysis_mode", analysisMode)
                    .add("total_frames", labValues.size.toString())
                    .add("llab_avg", labStats.avg.toString())
                    .add("llab_min", labStats.min.toString())
                    .add("llab_max", labStats.max.toString())
                    .add("xyz_avg", xyzStats.avg.toString())
                    .add("xyz_min", xyzStats.min.toString())
                    .add("xyz_max", xyzStats.max.toString())
                    .add("vhsv_avg", vStats.avg.toString())
                    .add("vhsv_min", vStats.min.toString())
                    .add("vhsv_max", vStats.max.toString())
                    .add("red_avg", redStats.avg.toString())
                    .add("red_min", redStats.min.toString())
                    .add("red_max", redStats.max.toString())
                    .build()

                Log.d("VideoSave", "Insertando resultados en la base de datos...")

                val insertRequest = Request.Builder()
                    .url(Constants.INSERT_VIDEO_RESULTS_URL)
                    .post(formBody)
                    .build()

                val insertResponse = client.newCall(insertRequest).execute()
                val insertResponseBody = insertResponse.body?.string() ?: ""

                Log.d("VideoSave", "Respuesta del servidor (insert): $insertResponseBody")
                Log.d("VideoSave", "Código de respuesta: ${insertResponse.code}")

                if (insertResponseBody.isEmpty()) {
                    throw Exception("El servidor devolvió una respuesta vacía al insertar los resultados. Código: ${insertResponse.code}")
                }

                val insertJson = JSONObject(insertResponseBody)
                if (insertJson.optInt("success", 0) != 1) {
                    throw Exception("Error al insertar resultados de video: ${insertJson.optString("message")}")
                }

                Log.d("saveVideoResultsToDB", "✅ Resultados de video insertados correctamente")
                Log.d("saveVideoResultsToDB", "✅ Video disponible en: $videoUrl")

                // Limpiar archivo temporal
                videoFile.delete()
                Log.d("VideoSave", "Archivo temporal eliminado")

            } catch (e: Exception) {
                Log.e("saveVideoResultsToDB", "Exception: ${e.message}")
                e.printStackTrace()
                throw e
            }
        }
    }

    // NUEVA función: Verificar que el archivo existe con reintentos
    private suspend fun verifyFileExistsWithRetry(
        client: OkHttpClient,
        url: String,
        maxRetries: Int = 5,
        delayMs: Long = 2000
    ): Boolean {
        repeat(maxRetries) { attempt ->
            Log.d("VideoSave", "Intento ${attempt + 1}/$maxRetries de verificación del archivo...")

            if (verifyFileExists(client, url)) {
                Log.d("VideoSave", "✅ Archivo verificado en intento ${attempt + 1}")
                return true
            }

            if (attempt < maxRetries - 1) {
                Log.d("VideoSave", "Archivo no disponible, esperando ${delayMs}ms...")
                delay(delayMs)
            }
        }

        Log.e("VideoSave", "❌ Archivo no disponible después de $maxRetries intentos")
        return false
    }

    // NUEVA función: Verificar que el archivo existe (HEAD request)
    private suspend fun verifyFileExists(client: OkHttpClient, url: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .head() // Solo HEAD, no descarga el archivo
                    .build()

                val response = client.newCall(request).execute()
                val exists = response.isSuccessful && response.code == 200

                Log.d("VideoSave", "Verificación HEAD: $url -> código ${response.code}")

                response.close()
                exists
            } catch (e: Exception) {
                Log.e("VideoSave", "Error verificando archivo: ${e.message}")
                false
            }
        }
    }

    private fun getVideoFileFromUri(context: Context, uri: Uri): File {
        try {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            var originalName = "video.mp4"

            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIndex = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) {
                        originalName = it.getString(nameIndex) ?: "video.mp4"
                    }
                }
            }

            Log.d("VideoSave", "Nombre original del archivo: $originalName")

            val extension = originalName.substringAfterLast('.', "mp4")
            val tempFile = File.createTempFile("upload_video", ".$extension", context.cacheDir)

            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                FileOutputStream(tempFile).use { outputStream ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    var totalBytes = 0

                    while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                        outputStream.write(buffer, 0, bytesRead)
                        totalBytes += bytesRead
                    }

                    Log.d("VideoSave", "Copiados $totalBytes bytes al archivo temporal")
                }
            } ?: throw Exception("No se pudo abrir el InputStream desde el URI del video")

            return tempFile
        } catch (e: Exception) {
            Log.e("VideoSave", "Error al crear archivo temporal: ${e.message}")
            throw e
        }
    }

    data class VideoStats(
        val avg: Float,
        val min: Float,
        val max: Float
    )

    private fun calculateStats(values: List<Float>): VideoStats {
        if (values.isEmpty()) return VideoStats(0f, 0f, 0f)

        val avg = values.average().toFloat()
        val min = values.minOrNull() ?: 0f
        val max = values.maxOrNull() ?: 0f

        return VideoStats(avg, min, max)
    }
}