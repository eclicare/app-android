package com.mik.eclicare2.model

import android.util.Log
import com.mik.eclicare2.Utils.Constants
import com.mik.eclicare2.Utils.UnsafeOkHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class TimelapseRegistro(
    val id: String,
    val type: String,
    val numFrames: Int,
    val date: String,
    val imagePaths: List<String>,
    val labValues: List<Float>,
    val xyzValues: List<Float>,
    val vValues: List<Float>,
    val redAvgValues: List<Float>,
    val redPixelsValues: List<Float>,
    val saturationValues: List<Float>,
    val contrastValues: List<Float>,
    val rmsValues: List<Float>,
    val kmeansValues: List<Float>
) {
    // Funciones helper para obtener promedios
    fun getLabAverage() = if (labValues.isNotEmpty())
        "%.2f".format(labValues.average()) else "N/A"

    fun getXyzAverage() = if (xyzValues.isNotEmpty())
        "%.2f".format(xyzValues.average()) else "N/A"

    fun getVAverage() = if (vValues.isNotEmpty())
        "%.2f".format(vValues.average()) else "N/A"

    fun getRedAverage() = if (redAvgValues.isNotEmpty())
        "%.2f".format(redAvgValues.average()) else "N/A"
}

suspend fun fetchTimelapseRecords(): List<TimelapseRegistro> = withContext(Dispatchers.IO) {
    try {
        val client = UnsafeOkHttpClient.get()
        val request = Request.Builder()
            .url(Constants.GET_TIMELAPSE_RESULTS_URL)
            .get()
            .build()

        val response = client.newCall(request).execute()
        val jsonString = response.body?.string() ?: ""

        Log.d("TimelapseRecords", "Response: $jsonString")

        if (jsonString.isEmpty()) {
            throw Exception("Respuesta vacía del servidor")
        }

        val json = JSONObject(jsonString)

        if (json.optInt("success", 0) != 1) {
            throw Exception(json.optString("message", "Error desconocido"))
        }

        val dataArray = json.getJSONArray("data")
        val records = mutableListOf<TimelapseRegistro>()

        for (i in 0 until dataArray.length()) {
            val obj = dataArray.getJSONObject(i)

            // Parsear arrays JSON
            val labArray = obj.optJSONArray("lab_values")
            val xyzArray = obj.optJSONArray("xyz_values")
            val vArray = obj.optJSONArray("v_values")
            val redAvgArray = obj.optJSONArray("red_avg_values")
            val redPixelsArray = obj.optJSONArray("red_pixels_values")
            val saturationArray = obj.optJSONArray("saturation_values")
            val contrastArray = obj.optJSONArray("contrast_values")
            val rmsArray = obj.optJSONArray("rms_values")
            val kmeansArray = obj.optJSONArray("kmeans_values")
            val imagePathsArray = obj.optJSONArray("image_paths") ?: JSONArray()
            val imagePaths = mutableListOf<String>()
            for (j in 0 until imagePathsArray.length()) {
                imagePaths.add(imagePathsArray.getString(j))
            }

            records.add(
                TimelapseRegistro(
                    id = obj.optString("id", ""),
                    type = obj.optString("type", "ECL_Timelapse"),
                    numFrames = obj.optInt("num_frames", 0),
                    date = obj.optString("date", ""),
                    imagePaths = imagePaths,
                    labValues = labArray?.toFloatList() ?: emptyList(),
                    xyzValues = xyzArray?.toFloatList() ?: emptyList(),
                    vValues = vArray?.toFloatList() ?: emptyList(),
                    redAvgValues = redAvgArray?.toFloatList() ?: emptyList(),
                    redPixelsValues = redPixelsArray?.toFloatList() ?: emptyList(),
                    saturationValues = saturationArray?.toFloatList() ?: emptyList(),
                    contrastValues = contrastArray?.toFloatList() ?: emptyList(),
                    rmsValues = rmsArray?.toFloatList() ?: emptyList(),
                    kmeansValues = kmeansArray?.toFloatList() ?: emptyList()
                )
            )
        }

        Log.d("TimelapseRecords", "Parsed ${records.size} time-lapse records")
        records
    } catch (e: Exception) {
        Log.e("TimelapseRecords", "Error: ${e.message}")
        throw e
    }
}

// Helper para convertir JSONArray a List<Float>
private fun org.json.JSONArray.toFloatList(): List<Float> {
    val list = mutableListOf<Float>()
    for (i in 0 until this.length()) {
        list.add(this.optDouble(i, 0.0).toFloat())
    }
    return list
}