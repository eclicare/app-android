package com.mik.eclicare2.Views

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mik.eclicare2.Activities.VideoResultsActivity
import com.mik.eclicare2.Utils.Constants
import com.mik.eclicare2.Utils.CustomNavigationBar
import com.mik.eclicare2.Utils.ImageUtils
import com.mik.eclicare2.Utils.UnsafeOkHttpClient
import com.mik.eclicare2.Views.saveVideoResultsToDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RequiresApi(Build.VERSION_CODES.Q)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ECLTimelapseProcessingScreen(
    imageUris: List<Uri>,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val databaseSaver = remember { saveVideoResultsToDatabase() }
    val snackbarHostState = remember { SnackbarHostState() }

    // Estados
    var isProcessing by remember { mutableStateOf(false) }
    var processedFrames by remember { mutableStateOf(0) }
    var totalFrames by remember { mutableStateOf(imageUris.size) }

    // Resultados (TODOS los algoritmos, igual que imágenes individuales)
    var labValues by remember { mutableStateOf<List<Float>>(emptyList()) }
    var xyzValues by remember { mutableStateOf<List<Float>>(emptyList()) }
    var vValues by remember { mutableStateOf<List<Float>>(emptyList()) }
    var redAvgValues by remember { mutableStateOf<List<Float>>(emptyList()) }
    var redPixelsValues by remember { mutableStateOf<List<Float>>(emptyList()) }
    var saturationValues by remember { mutableStateOf<List<Float>>(emptyList()) }
    var contrastValues by remember { mutableStateOf<List<Float>>(emptyList()) }
    var rmsValues by remember { mutableStateOf<List<Float>>(emptyList()) }
    var kmeansValues by remember { mutableStateOf<List<Float>>(emptyList()) }

    // Selector de métrica para gráficos
    var selectedMetric by remember { mutableStateOf("Luminosidad L*ab") }
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        CustomNavigationBar(
            title = "Procesamiento ECL Time-lapse",
            canNavigateBack = true,
            onBackClick = onBackClick
        )

        Scaffold(
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState)
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                // Card informativo
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Secuencia ECL Capturada",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "Se procesará cada imagen de la secuencia para analizar la evolución ECL a lo largo del tiempo.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "📊 Total de imágenes: $totalFrames",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Botón de iniciar análisis
                if (!isProcessing && labValues.isEmpty()) {
                    item {
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    isProcessing = true
                                    processedFrames = 0

                                    val tempLabValues = mutableListOf<Float>()
                                    val tempXyzValues = mutableListOf<Float>()
                                    val tempVValues = mutableListOf<Float>()
                                    val tempRedAvgValues = mutableListOf<Float>()
                                    val tempRedPixelsValues = mutableListOf<Float>()
                                    val tempSaturationValues = mutableListOf<Float>()
                                    val tempContrastValues = mutableListOf<Float>()
                                    val tempRmsValues = mutableListOf<Float>()
                                    val tempKmeansValues = mutableListOf<Float>()

                                    try {
                                        imageUris.forEachIndexed { index, uri ->
                                            withContext(Dispatchers.IO) {
                                                val bitmap = ImageUtils.loadBitmapFromUri(uri, context)
                                                bitmap?.let {
                                                    // Procesar cada imagen con TODOS los algoritmos (9 métricas)
                                                    val lab = ImageUtils.percentageLightnessLab(it)
                                                    val xyz = ImageUtils.percentageLuminanceXYZ(it)
                                                    val v = ImageUtils.percentageValueHSV(it)
                                                    val redAvg = ImageUtils.averageRedChannel(it) / 255f * 100f
                                                    val redPixels = ImageUtils.percentageRedPixelsImproved(it)
                                                    val saturation = ImageUtils.averageSaturationHSV(it)
                                                    val contrast = ImageUtils.luminanceStdDev(it)
                                                    val rms = ImageUtils.rmsBrightness(it)
                                                    val kmeans = ImageUtils.percentageColorKMeans(it, androidx.compose.ui.graphics.Color.Red)

                                                    tempLabValues.add(lab)
                                                    tempXyzValues.add(xyz)
                                                    tempVValues.add(v)
                                                    tempRedAvgValues.add(redAvg)
                                                    tempRedPixelsValues.add(redPixels)
                                                    tempSaturationValues.add(saturation)
                                                    tempContrastValues.add(contrast)
                                                    tempRmsValues.add(rms)
                                                    tempKmeansValues.add(kmeans)

                                                    processedFrames = index + 1
                                                    Log.d("ECLProcessing", "Frame ${index + 1}/$totalFrames procesado")
                                                }
                                            }
                                        }

                                        // Actualizar resultados
                                        labValues = tempLabValues
                                        xyzValues = tempXyzValues
                                        vValues = tempVValues
                                        redAvgValues = tempRedAvgValues
                                        redPixelsValues = tempRedPixelsValues
                                        saturationValues = tempSaturationValues
                                        contrastValues = tempContrastValues
                                        rmsValues = tempRmsValues
                                        kmeansValues = tempKmeansValues

                                        Log.d("ECLProcessing", "Procesamiento completado: ${labValues.size} frames, 9 métricas")

                                    } catch (e: Exception) {
                                        Log.e("ECLProcessing", "Error: ${e.message}")
                                        snackbarHostState.showSnackbar("Error al procesar: ${e.message}")
                                    } finally {
                                        isProcessing = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Iniciar Análisis ECL")
                        }
                    }
                }

                // Progreso del procesamiento
                if (isProcessing) {
                    item {
                        Card {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Procesando secuencia...",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                LinearProgressIndicator(
                                    progress = { processedFrames / totalFrames.toFloat() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Imagen: $processedFrames / $totalFrames",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        "${(processedFrames * 100 / totalFrames)}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Resultados - MOSTRAR TODAS LAS MÉTRICAS
                if (!isProcessing && labValues.isNotEmpty()) {
                    // Mostrar todas las métricas en cards separadas
                    item {
                        Text(
                            "📊 Resultados del Análisis ECL",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Card para cada métrica (TODAS las 9 métricas)
                    items(
                        listOf(
                            "Luminosidad L*ab" to labValues,
                            "Luminancia XYZ" to xyzValues,
                            "Canal V (HSV)" to vValues,
                            "Rojo medio" to redAvgValues,
                            "Píxeles rojos mejorado" to redPixelsValues,
                            "Saturación HSV" to saturationValues,
                            "Contraste luminancia" to contrastValues,
                            "Brillo RMS" to rmsValues,
                            "K-means clustering" to kmeansValues
                        )
                    ) { (metricName, metricData) ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    metricName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )

                                // Mostrar valores en una fila compacta
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    metricData.take(5).forEachIndexed { index, value ->
                                        Surface(
                                            modifier = Modifier.weight(1f),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(
                                                    "${index + 1}",
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    String.format("%.1f", value),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                if (metricData.size > 5) {
                                    Text(
                                        "... y ${metricData.size - 5} más",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // Estadísticas rápidas
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Min: ${String.format("%.2f", metricData.minOrNull() ?: 0f)}",
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        "Max: ${String.format("%.2f", metricData.maxOrNull() ?: 0f)}",
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        "Δ: ${String.format("%.2f", (metricData.maxOrNull() ?: 0f) - (metricData.minOrNull() ?: 0f))}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    // Botones de acción
                    item {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Selecciona una métrica para ver el gráfico detallado:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // Selector de métrica para gráficos
                            ExposedDropdownMenuBox(
                                expanded = expanded,
                                onExpandedChange = { expanded = it },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    readOnly = true,
                                    value = selectedMetric,
                                    onValueChange = {},
                                    label = { Text("Métrica para gráfico") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor()
                                )
                                ExposedDropdownMenu(
                                    expanded = expanded,
                                    onDismissRequest = { expanded = false }
                                ) {
                                    listOf(
                                        "Luminosidad L*ab",
                                        "Luminancia XYZ",
                                        "Canal V (HSV)",
                                        "Rojo medio",
                                        "Píxeles rojos mejorado",
                                        "Saturación HSV",
                                        "Contraste luminancia",
                                        "Brillo RMS",
                                        "K-means clustering"
                                    ).forEach { name ->
                                        DropdownMenuItem(
                                            text = { Text(name) },
                                            onClick = {
                                                selectedMetric = name
                                                expanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            // Botón Ver Gráficos
                            val dataToShare = when (selectedMetric) {
                                "Luminosidad L*ab" -> labValues
                                "Luminancia XYZ" -> xyzValues
                                "Canal V (HSV)" -> vValues
                                "Rojo medio" -> redAvgValues
                                "Píxeles rojos mejorado" -> redPixelsValues
                                "Saturación HSV" -> saturationValues
                                "Contraste luminancia" -> contrastValues
                                "Brillo RMS" -> rmsValues
                                "K-means clustering" -> kmeansValues
                                else -> labValues
                            }

                            Button(
                                onClick = {
                                    val intent = Intent(context, VideoResultsActivity::class.java).apply {
                                        putExtra("results", dataToShare.toFloatArray())
                                        putExtra("metric_name", selectedMetric)
                                        putExtra("analysis_mode", "ECL Time-lapse")
                                    }
                                    context.startActivity(intent)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.ShowChart, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Ver Gráfico de $selectedMetric")
                            }

                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        try {
                                            withContext(Dispatchers.IO) {
                                                saveECLTimelapseToDatabase(
                                                    context = context,
                                                    imageUris = imageUris,
                                                    labValues = labValues,
                                                    xyzValues = xyzValues,
                                                    vValues = vValues,
                                                    redAvgValues = redAvgValues,
                                                    redPixelsValues = redPixelsValues,
                                                    saturationValues = saturationValues,
                                                    contrastValues = contrastValues,
                                                    rmsValues = rmsValues,
                                                    kmeansValues = kmeansValues
                                                )
                                            }
                                            snackbarHostState.showSnackbar(
                                                message = "✅ Time-lapse guardado en BD",
                                                duration = SnackbarDuration.Long
                                            )
                                        } catch (e: Exception) {
                                            snackbarHostState.showSnackbar(
                                                message = "❌ Error: ${e.message}",
                                                duration = SnackbarDuration.Long
                                            )
                                            Log.e("ECLProcessing", "Error guardando: ${e.message}")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Guardar Time-lapse en BD")
                            }

                            // NUEVO: Botón para exportar a CSV
                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        try {
                                            withContext(Dispatchers.IO) {
                                                exportECLResultsToCSV(
                                                    context = context,
                                                    labValues = labValues,
                                                    xyzValues = xyzValues,
                                                    vValues = vValues,
                                                    redAvgValues = redAvgValues,
                                                    redPixelsValues = redPixelsValues,
                                                    saturationValues = saturationValues,
                                                    contrastValues = contrastValues,
                                                    rmsValues = rmsValues,
                                                    kmeansValues = kmeansValues
                                                )
                                            }
                                            snackbarHostState.showSnackbar(
                                                message = "✅ CSV exportado a Downloads/Eclicare2",
                                                duration = SnackbarDuration.Long
                                            )
                                        } catch (e: Exception) {
                                            snackbarHostState.showSnackbar(
                                                message = "❌ Error exportando: ${e.message}",
                                                duration = SnackbarDuration.Long
                                            )
                                            Log.e("ECLProcessing", "Error exportando CSV: ${e.message}")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary
                                )
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Exportar a CSV (9 métricas)")
                            }
                        }
                    }
                }
            }
        }
    }
}

// Función para exportar resultados a CSV (TODAS las métricas)
@RequiresApi(Build.VERSION_CODES.Q)
suspend fun exportECLResultsToCSV(
    context: Context,
    labValues: List<Float>,
    xyzValues: List<Float>,
    vValues: List<Float>,
    redAvgValues: List<Float>,
    redPixelsValues: List<Float>,
    saturationValues: List<Float>,
    contrastValues: List<Float>,
    rmsValues: List<Float>,
    kmeansValues: List<Float>
) {
    val timestamp = java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.US)
        .format(java.util.Date())
    val filename = "ECL_Results_$timestamp.csv"

    // Crear contenido CSV
    val csvContent = buildString {
        // Encabezado
        appendLine("Frame,Lab_Lightness,XYZ_Luminance,HSV_Value,Red_Avg,Red_Pixels,HSV_Saturation,Luminance_Contrast,RMS_Brightness,Kmeans")

        // Datos
        val maxSize = maxOf(
            labValues.size,
            xyzValues.size,
            vValues.size,
            redAvgValues.size,
            redPixelsValues.size,
            saturationValues.size,
            contrastValues.size,
            rmsValues.size,
            kmeansValues.size
        )

        for (i in 0 until maxSize) {
            append("${i + 1},")
            append(labValues.getOrNull(i)?.toString() ?: "")
            append(",")
            append(xyzValues.getOrNull(i)?.toString() ?: "")
            append(",")
            append(vValues.getOrNull(i)?.toString() ?: "")
            append(",")
            append(redAvgValues.getOrNull(i)?.toString() ?: "")
            append(",")
            append(redPixelsValues.getOrNull(i)?.toString() ?: "")
            append(",")
            append(saturationValues.getOrNull(i)?.toString() ?: "")
            append(",")
            append(contrastValues.getOrNull(i)?.toString() ?: "")
            append(",")
            append(rmsValues.getOrNull(i)?.toString() ?: "")
            append(",")
            appendLine(kmeansValues.getOrNull(i)?.toString() ?: "")
        }
    }

    // Guardar en Downloads usando MediaStore
    val contentValues = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, filename)
        put(MediaStore.Downloads.MIME_TYPE, "text/csv")
        put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Eclicare2")
    }

    val uri = context.contentResolver.insert(
        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
        contentValues
    )

    uri?.let { destUri ->
        context.contentResolver.openOutputStream(destUri)?.use { outputStream ->
            outputStream.write(csvContent.toByteArray())
        }
        Log.d("ECLExport", "CSV exportado a: $destUri")
    } ?: throw Exception("No se pudo crear el archivo CSV")
}

// Función para guardar ECL Time-lapse en base de datos
suspend fun saveECLTimelapseToDatabase(
    context: Context,
    imageUris: List<Uri>,
    labValues: List<Float>,
    xyzValues: List<Float>,
    vValues: List<Float>,
    redAvgValues: List<Float>,
    redPixelsValues: List<Float>,
    saturationValues: List<Float>,
    contrastValues: List<Float>,
    rmsValues: List<Float>,
    kmeansValues: List<Float>
) {
    val timelapseId = System.currentTimeMillis().toString()

    try {
        // 1️⃣ PRIMERO: Subir todas las imágenes al servidor
        val uploadedImagePaths = mutableListOf<String>()

        imageUris.forEachIndexed { index, uri ->
            Log.d("ECLTimelapse", "Subiendo imagen $index/${imageUris.size}...")

            val imagePath = uploadTimelapseImage(context, uri, timelapseId, index)
            if (imagePath != null) {
                uploadedImagePaths.add(imagePath)
                Log.d("ECLTimelapse", "✅ Imagen $index subida: $imagePath")
            } else {
                Log.e("ECLTimelapse", "❌ Error subiendo imagen $index")
            }
        }

        // 2️⃣ SEGUNDO: Guardar datos + rutas de imágenes en BD
        val jsonData = org.json.JSONObject().apply {
            put("id", timelapseId)
            put("type", "ECL_Timelapse")
            put("num_frames", labValues.size)
            put("date", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))

            // Array de rutas de imágenes
            put("image_paths", org.json.JSONArray(uploadedImagePaths))

            // Arrays de valores numéricos
            put("lab_values", org.json.JSONArray(labValues))
            put("xyz_values", org.json.JSONArray(xyzValues))
            put("v_values", org.json.JSONArray(vValues))
            put("red_avg_values", org.json.JSONArray(redAvgValues))
            put("red_pixels_values", org.json.JSONArray(redPixelsValues))
            put("saturation_values", org.json.JSONArray(saturationValues))
            put("contrast_values", org.json.JSONArray(contrastValues))
            put("rms_values", org.json.JSONArray(rmsValues))
            put("kmeans_values", org.json.JSONArray(kmeansValues))
        }

        Log.d("ECLTimelapse", "Guardando en BD con ${uploadedImagePaths.size} imágenes")

        val client = UnsafeOkHttpClient.get()
        val requestBody = jsonData.toString().toRequestBody("application/json".toMediaTypeOrNull())
        val request = okhttp3.Request.Builder()
            .url(Constants.INSERT_TIMELAPSE_RESULTS_URL)
            .post(requestBody)
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string() ?: "{}"

        if (!response.isSuccessful) {
            throw Exception("Error HTTP: ${response.code}")
        }

        val responseJson = org.json.JSONObject(responseBody)
        if (responseJson.optInt("success", 0) != 1) {
            throw Exception("Error del servidor: ${responseJson.optString("message")}")
        }

        Log.d("ECLTimelapse", "✅ Time-lapse guardado con ${uploadedImagePaths.size} imágenes")

    } catch (e: Exception) {
        Log.e("ECLTimelapse", "❌ Error: ${e.message}")
        throw e
    }
}

// ✅ NUEVA FUNCIÓN: Subir imagen individual del time-lapse
private suspend fun uploadTimelapseImage(
    context: Context,
    imageUri: Uri,
    timelapseId: String,
    frameIndex: Int
): String? = withContext(Dispatchers.IO) {
    try {
        val inputStream = context.contentResolver.openInputStream(imageUri)
            ?: return@withContext null

        val bytes = inputStream.readBytes()
        inputStream.close()

        val client = UnsafeOkHttpClient.get()

        // Nombre único: timelapse_{id}_frame_{index}.jpg
        val filename = "timelapse_${timelapseId}_frame_${frameIndex}.jpg"

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "image",
                filename,
                bytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
            )
            .addFormDataPart("timelapse_id", timelapseId)
            .addFormDataPart("frame_index", frameIndex.toString())
            .build()

        val request = okhttp3.Request.Builder()
            .url(Constants.UPLOAD_TIMELAPSE_IMAGE_URL) // ← NECESITAS CREAR ESTE ENDPOINT
            .post(requestBody)
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string() ?: "{}"

        if (!response.isSuccessful) {
            Log.e("ECLTimelapse", "Error subiendo imagen: ${response.code}")
            return@withContext null
        }

        val json = org.json.JSONObject(responseBody)
        if (json.optInt("success", 0) == 1) {
            return@withContext json.optString("image_path", null)
        }

        return@withContext null

    } catch (e: Exception) {
        Log.e("ECLTimelapse", "Error en uploadTimelapseImage: ${e.message}")
        return@withContext null
    }
}
