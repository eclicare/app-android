package com.mik.eclicare2.model

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.mik.eclicare2.Utils.UnsafeOkHttpClient
import com.mik.eclicare2.Utils.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

// Modelo para registros de fotos (existente)
data class Registro(
    val id: Int,
    val image: String,
    val llab: Double,
    val xyz: Double,
    val vhsv: Double,
    val red: Double,
    val porcentaje: Double,
    val saturacion: Double,
    val contraste: Double,
    val rms: Double,
    val kmeans: Double,
    val date: String
)

// Singleton para manejar la base de datos local
object DatabaseSingleton {
    private var database: SQLiteDatabase? = null

    fun initialize(context: Context) {
        try {
            if (database == null) {
                val dbHelper = DatabaseHelper(context)
                database = dbHelper.writableDatabase
                Log.d("DatabaseSingleton", "Database initialized successfully")
            }
        } catch (e: Exception) {
            Log.e("DatabaseSingleton", "Error initializing database: ${e.message}")
            e.printStackTrace()
        }
    }

    fun getDatabase(): SQLiteDatabase {
        return database ?: throw IllegalStateException(
            "Database not initialized. Call DatabaseSingleton.initialize(context) first."
        )
    }

    fun isInitialized(): Boolean {
        return database != null
    }
}

// Función existente para obtener registros de fotos desde API
suspend fun fetchRecords(): List<Registro> = withContext(Dispatchers.IO) {
    val client = UnsafeOkHttpClient.get()
    val request = Request.Builder()
        .url(Constants.GET_RESULTS_URL)
        .get()
        .build()

    val response = client.newCall(request).execute()
    val jsonString = response.body?.string()

    Log.d("fetchRecords", "Response received: $jsonString")

    val json = JSONObject(jsonString ?: "{}")
    Log.d("fetchRecords", "Success: ${json.optInt("success", 0)}")
    Log.d("fetchRecords", "Message: ${json.optString("message")}")

    if (json.optInt("success", 0) != 1) {
        throw Exception("Error fetching records: ${json.optString("message")}")
    }

    val dataArray = json.optJSONArray("data")
    Log.d("fetchRecords", "Data array length: ${dataArray?.length() ?: 0}")

    val recordList = mutableListOf<Registro>()
    if (dataArray != null) {
        for (i in 0 until dataArray.length()) {
            val item = dataArray.getJSONObject(i)
            val record = Registro(
                id = item.optInt("id"),
                image = item.optString("image"),
                llab = item.optDouble("llab"),
                xyz = item.optDouble("xyz"),
                vhsv = item.optDouble("vhsv"),
                red = item.optDouble("red"),
                porcentaje = item.optDouble("porcentaje"),
                saturacion = item.optDouble("saturacion"),
                contraste = item.optDouble("contraste"),
                rms = item.optDouble("rms"),
                kmeans = item.optDouble("kmeans"),
                date = item.optString("date")
            )
            recordList.add(record)
            Log.d("fetchRecords", "Added record ID: ${record.id}")
        }
    }

    Log.d("fetchRecords", "Total records fetched: ${recordList.size}")
    recordList
}

// Función para obtener registros de videos desde API (como las fotos)
suspend fun fetchVideoRecords(): List<VideoRegistro> {
    return withContext(Dispatchers.IO) {
        try {
            val client = UnsafeOkHttpClient.get()

            val request = Request.Builder()
                .url(Constants.GET_VIDEO_RESULTS_URL)
                .get()
                .header("Cache-Control", "no-cache, no-store, must-revalidate")
                .header("Pragma", "no-cache")
                .header("Expires", "0")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            Log.d("VideoRecords", "Response: $responseBody")

            if (responseBody.isEmpty()) {
                throw Exception("Respuesta vacía del servidor")
            }

            val json = JSONObject(responseBody)

            if (json.optInt("success", 0) != 1) {
                throw Exception(json.optString("message", "Error desconocido"))
            }

            val dataArray = json.getJSONArray("data")
            val records = mutableListOf<VideoRegistro>()

            for (i in 0 until dataArray.length()) {
                val obj = dataArray.getJSONObject(i)

                // Construir URL completa si no está
                var videoUrl = obj.optString("video_url", "")
                if (videoUrl.isEmpty()) {
                    val videoFile = obj.optString("video", "")
                    videoUrl = "${Constants.VIDEO_BASE_URL}$videoFile"
                }

                records.add(
                    VideoRegistro(
                        id = obj.optLong("id", 0L),
                        videoPath = obj.optString("video", ""), // 👈 aquí guardas la ruta o nombre de archivo
                        analysisMode = obj.optString("analysis_mode", ""),
                        timestamp = obj.optString("timestamp", ""), // asegúrate que el JSON devuelve "timestamp"
                        totalFrames = obj.optInt("total_frames", 0),
                        llabAvg = obj.optString("llab_avg", null),
                        xyzAvg = obj.optString("xyz_avg", null),
                        vhsvAvg = obj.optString("vhsv_avg", null),
                        redAvg = obj.optString("red_avg", null),
                        date = obj.optString("date", ""),
                        createdAt = obj.optString("created_at", "")
                    )
                )

            }

            Log.d("VideoRecords", "Parsed ${records.size} records")
            records
        } catch (e: Exception) {
            Log.e("VideoRecords", "Error: ${e.message}")
            throw e
        }
    }
}
