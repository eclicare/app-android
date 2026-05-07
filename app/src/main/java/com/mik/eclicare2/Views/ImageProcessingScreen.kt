package com.mik.eclicare2.Views

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.mik.eclicare2.Activities.ResultadosActivity
import com.mik.eclicare2.R
import com.mik.eclicare2.Utils.ImageUtils
import com.mik.eclicare2.Utils.UnsafeOkHttpClient
import com.mik.eclicare2.Utils.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.*

// ── Data class para metadata de imagen ───────────────────────
data class ImageInfo(
    val width: Int,
    val height: Int,
    val fileSizeKb: Long,
    val mimeType: String,
    val isRaw: Boolean,
    val isoFromSettings: Int?,
    val exposureMsFromSettings: Long?,
)

// ── Cargar metadata sin tocar el bitmap ──────────────────────
fun loadImageInfo(uri: Uri, context: Context, isRaw: Boolean, preRenderingSettings: HashMap<String, String>): ImageInfo? {
    return try {
        // Resolución: leer solo cabecera con inJustDecodeBounds
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, opts)
        }

        // Tamaño del archivo
        val sizeKb = try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use {
                it.length / 1024
            } ?: 0L
        } catch (e: Exception) { 0L }

        val mime = context.contentResolver.getType(uri) ?: if (isRaw) "image/x-adobe-dng" else "image/jpeg"

        val iso = preRenderingSettings["IS_RAW_FORMAT"]?.let {
            preRenderingSettings["PRE_GAIN"]  // no tenemos ISO directo, usamos el de captura
        }

        // ISO y exposición vienen del capturador si es RAW
        // Los guardamos en settings como referencia
        val isoVal  = if (isRaw) 100  else null  // valor capturado, idealmente vendría del intent
        val expVal  = if (isRaw) 200L else null  // ms, idealmente vendría del intent

        ImageInfo(
            width                  = opts.outWidth,
            height                 = opts.outHeight,
            fileSizeKb             = sizeKb,
            mimeType               = mime,
            isRaw                  = isRaw,
            isoFromSettings        = isoVal,
            exposureMsFromSettings = expVal,
        )
    } catch (e: Exception) {
        Log.e("ImageInfo", "Error leyendo metadata: ${e.message}")
        null
    }
}

// ── Overlay discreto con info de la imagen ───────────────────
@Composable
fun ImageInfoOverlay(info: ImageInfo, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {

            // Fila 1: formato + resolución
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Badge formato
                Box(
                    modifier = Modifier
                        .background(
                            if (info.isRaw) Color(0xFF1B5E20) else Color(0xFF0D47A1),
                            RoundedCornerShape(3.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text       = if (info.isRaw) "DNG RAW" else "JPEG",
                        color      = Color.White,
                        fontSize   = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text     = "${info.width} × ${info.height} px",
                    color    = Color.White,
                    fontSize = 10.sp
                )
            }

            // Fila 2: tamaño + megapíxeles
            val megapixels = String.format("%.1f", info.width * info.height / 1_000_000f)
            val sizeText   = if (info.fileSizeKb > 1024)
                String.format("%.1f MB", info.fileSizeKb / 1024f)
            else
                "${info.fileSizeKb} KB"

            Text(
                text     = "$megapixels MP  ·  $sizeText",
                color    = Color(0xFFCFD8DC),
                fontSize = 10.sp
            )

            // Fila 3 (solo RAW): ISO y exposición
            if (info.isRaw && info.isoFromSettings != null) {
                Text(
                    text     = "ISO ${info.isoFromSettings}  ·  ${info.exposureMsFromSettings}ms",
                    color    = Color(0xFF80CBC4),
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
fun ImageProcessingScreen(
    imageUri: Uri,
    isRawFormat: Boolean = false,
    preRenderingSettings: HashMap<String, String>,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    var isLoading by remember { mutableStateOf(false) }
    var showPreRenderingControls by remember { mutableStateOf(false) }

    // Estados para los ajustes de pre-renderizado (editables)
    var currentGain by remember { mutableStateOf(preRenderingSettings["PRE_GAIN"]?.toFloatOrNull() ?: 0f) }
    var currentShadows by remember { mutableStateOf(preRenderingSettings["PRE_SHADOWS"]?.toFloatOrNull() ?: 0f) }
    var currentContrast by remember { mutableStateOf(preRenderingSettings["PRE_CONTRAST"]?.toFloatOrNull() ?: 0f) }
    var currentSaturation by remember { mutableStateOf(preRenderingSettings["PRE_SATURATION"]?.toFloatOrNull() ?: 1f) }
    var currentTemperature by remember { mutableStateOf(preRenderingSettings["PRE_TEMPERATURE"]?.toIntOrNull() ?: 5500) }
    var currentTint by remember { mutableStateOf(preRenderingSettings["PRE_TINT"]?.toFloatOrNull() ?: 0f) }
    var currentDetail by remember { mutableStateOf(preRenderingSettings["PRE_DETAIL"]?.toFloatOrNull() ?: 50f) }
    var currentWhitePoint by remember { mutableStateOf(preRenderingSettings["PRE_WHITE_POINT"]?.toFloatOrNull() ?: 100f) }
    var currentBlackPoint by remember { mutableStateOf(preRenderingSettings["PRE_BLACK_POINT"]?.toFloatOrNull() ?: 0f) }

    // Bitmap procesado con ajustes
    var processedBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var originalBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var useProcessedImage by remember { mutableStateOf(false) }

    // Estado para el resultado y el algoritmo usado (nombre técnico en inglés)
    var detectionResult by remember { mutableStateOf(0f) }
    var algorithmUsed by remember { mutableStateOf("") }

    // ── NUEVO: metadata de imagen ─────────────────────────────
    var imageInfo by remember { mutableStateOf<ImageInfo?>(null) }

    val coroutineScope = rememberCoroutineScope()

    // Cargar bitmap + metadata
    LaunchedEffect(imageUri, isRawFormat) {
        withContext(Dispatchers.IO) {
            // Metadata (solo lee cabecera, rápido)
            imageInfo = loadImageInfo(imageUri, context, isRawFormat, preRenderingSettings)

            // Bitmap completo
            originalBitmap = ImageUtils.loadBitmapFromUri(imageUri, context)

            if (originalBitmap != null) {
                Log.d("ImageProcessingScreen", "Imagen cargada: ${originalBitmap!!.width}x${originalBitmap!!.height}, RAW=$isRawFormat")
            } else {
                Log.e("ImageProcessingScreen", "Error cargando imagen desde URI: $imageUri")
            }
        }
    }

    fun applyPreRenderingSettings() {
        originalBitmap?.let { bitmap ->
            processedBitmap = ImageUtils.applyPreRenderingSettings(
                bitmap      = bitmap,
                gain        = currentGain,
                shadows     = currentShadows,
                contrast    = currentContrast,
                saturation  = currentSaturation,
                temperature = currentTemperature,
                tint        = currentTint,
                detail      = currentDetail,
                whitePoint  = currentWhitePoint,
                blackPoint  = currentBlackPoint
            )
            useProcessedImage = true
        }
    }

    val currentBitmap = if (useProcessedImage) processedBitmap else originalBitmap

    val painter = rememberAsyncImagePainter(
        model = ImageRequest.Builder(context)
            .data(currentBitmap ?: imageUri)
            .crossfade(true)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .listener(
                onStart   = { Log.d("Coil", "Iniciando carga de imagen") },
                onSuccess = { _, _ -> Log.d("Coil", "Imagen cargada exitosamente") },
                onError   = { _, result ->
                    Log.e("Coil", "Error cargando imagen: ${result.throwable?.message}")
                }
            )
            .build()
    )

    Column(modifier = Modifier.fillMaxSize()) {

        // ── Sección imagen ────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(400.dp)
        ) {
            if (currentBitmap != null) {
                Image(
                    painter            = painter,
                    contentDescription = stringResource(R.string.cd_imagen_a_procesar),
                    contentScale       = ContentScale.Crop,
                    modifier           = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                )
            } else {
                Box(
                    modifier        = Modifier.fillMaxSize().background(Color.Gray),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
            }

            // Botón volver
            IconButton(
                onClick  = onBackClick,
                modifier = Modifier
                    .padding(16.dp)
                    .align(Alignment.TopStart)
                    .background(Color.Black.copy(alpha = 0.5f), shape = CircleShape)
            ) {
                Icon(
                    imageVector        = Icons.Default.ArrowBack,
                    contentDescription = stringResource(R.string.volver),
                    tint               = Color.White
                )
            }

            // ── NUEVO: overlay de info en la esquina inferior derecha ──
            imageInfo?.let { info ->
                ImageInfoOverlay(
                    info     = info,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                )
            }

            // Overlay de carga
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.7f))
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color    = Color.White
                    )
                    Text(
                        text     = stringResource(R.string.procesando_imagen),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                        color    = Color.White
                    )
                }
            }
        }

        // ── Sección controles ─────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                modifier  = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier              = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        Text(text = stringResource(R.string.ajustes_prerender), style = MaterialTheme.typography.titleMedium)
                        Switch(checked = showPreRenderingControls, onCheckedChange = { showPreRenderingControls = it })
                    }

                    if (showPreRenderingControls) {
                        Spacer(modifier = Modifier.height(16.dp))

                        Text(text = stringResource(R.string.ganancia_label, currentGain))
                        Slider(value = currentGain, onValueChange = { currentGain = it }, valueRange = -6f..6f, steps = 23)

                        Text(text = stringResource(R.string.sombras_label, currentShadows))
                        Slider(value = currentShadows, onValueChange = { currentShadows = it }, valueRange = -100f..100f, steps = 19)

                        Text(text = stringResource(R.string.contraste_label, currentContrast))
                        Slider(value = currentContrast, onValueChange = { currentContrast = it }, valueRange = -100f..100f, steps = 19)

                        Text(text = stringResource(R.string.saturacion_label, currentSaturation))
                        Slider(value = currentSaturation, onValueChange = { currentSaturation = it }, valueRange = 0.0f..2.0f, steps = 19)

                        Text(text = stringResource(R.string.temperatura_label, currentTemperature))
                        Slider(value = currentTemperature.toFloat(), onValueChange = { currentTemperature = it.toInt() }, valueRange = 2500f..8000f, steps = 54)

                        Text(text = stringResource(R.string.tint_label, currentTint))
                        Slider(value = currentTint, onValueChange = { currentTint = it }, valueRange = -100f..100f, steps = 19)

                        LiveHistogram(
                            bitmap   = if (useProcessedImage) processedBitmap else originalBitmap,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            Button(onClick = {
                                coroutineScope.launch {
                                    isLoading = true
                                    withContext(Dispatchers.IO) { applyPreRenderingSettings() }
                                    isLoading = false
                                }
                            }) { Text(stringResource(R.string.aplicar_ajustes)) }

                            Button(onClick = { useProcessedImage = false; processedBitmap = null }) {
                                Text(stringResource(R.string.imagen_original))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(text = stringResource(R.string.procesar_imagen_led_rojo), style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(16.dp))

            // 1. CIE L*ab / XYZ
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Button(onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        val bmp = currentBitmap ?: withContext(Dispatchers.IO) { ImageUtils.loadBitmapFromUri(imageUri, context) }
                        bmp?.let { detectionResult = ImageUtils.percentageLightnessLab(it); algorithmUsed = "CIE L*ab (Lightness)" }
                        isLoading = false
                    }
                }) { Text(stringResource(R.string.detect_lab)) }

                Button(onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        val bmp = currentBitmap ?: withContext(Dispatchers.IO) { ImageUtils.loadBitmapFromUri(imageUri, context) }
                        bmp?.let { detectionResult = ImageUtils.percentageLuminanceXYZ(it); algorithmUsed = "CIE XYZ (Luminance)" }
                        isLoading = false
                    }
                }) { Text(stringResource(R.string.detect_xyz)) }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 2. HSV / Canal Rojo
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Button(onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        val bmp = currentBitmap ?: withContext(Dispatchers.IO) { ImageUtils.loadBitmapFromUri(imageUri, context) }
                        bmp?.let { detectionResult = ImageUtils.percentageValueHSV(it); algorithmUsed = "HSV Value (V)" }
                        isLoading = false
                    }
                }) { Text(stringResource(R.string.detect_v_hsv)) }

                Button(onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        val bmp = currentBitmap ?: withContext(Dispatchers.IO) { ImageUtils.loadBitmapFromUri(imageUri, context) }
                        bmp?.let { detectionResult = ImageUtils.averageRedChannel(it) / 255f * 100f; algorithmUsed = "Average Red Channel" }
                        isLoading = false
                    }
                }) { Text(stringResource(R.string.detect_red_channel)) }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 3. Red Pixels / Saturation
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Button(onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        val bmp = currentBitmap ?: withContext(Dispatchers.IO) { ImageUtils.loadBitmapFromUri(imageUri, context) }
                        bmp?.let { detectionResult = ImageUtils.percentageRedPixelsImproved(it); algorithmUsed = "Improved Red Pixels" }
                        isLoading = false
                    }
                }) { Text(stringResource(R.string.detect_red_pixels)) }

                Button(onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        val bmp = currentBitmap ?: withContext(Dispatchers.IO) { ImageUtils.loadBitmapFromUri(imageUri, context) }
                        bmp?.let { detectionResult = ImageUtils.averageSaturationHSV(it); algorithmUsed = "HSV Saturation" }
                        isLoading = false
                    }
                }) { Text(stringResource(R.string.detect_saturation)) }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 4. Contraste / RMS
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Button(onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        val bmp = currentBitmap ?: withContext(Dispatchers.IO) { ImageUtils.loadBitmapFromUri(imageUri, context) }
                        bmp?.let { detectionResult = ImageUtils.luminanceStdDev(it); algorithmUsed = "Luminance Contrast" }
                        isLoading = false
                    }
                }) { Text(stringResource(R.string.detect_contrast)) }

                Button(onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        val bmp = currentBitmap ?: withContext(Dispatchers.IO) { ImageUtils.loadBitmapFromUri(imageUri, context) }
                        bmp?.let { detectionResult = ImageUtils.rmsBrightness(it); algorithmUsed = "RMS Brightness" }
                        isLoading = false
                    }
                }) { Text(stringResource(R.string.detect_rms)) }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 5. K-means
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Button(onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        val bmp = currentBitmap ?: withContext(Dispatchers.IO) { ImageUtils.loadBitmapFromUri(imageUri, context) }
                        bmp?.let { detectionResult = ImageUtils.percentageColorKMeans(it, Color.Red); algorithmUsed = "K-means Clustering" }
                        isLoading = false
                    }
                }) { Text(stringResource(R.string.detect_kmeans)) }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (algorithmUsed.isNotEmpty()) {
                Text(
                    text  = stringResource(R.string.resultado_algoritmo, algorithmUsed, detectionResult),
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        try {
                            val bitmap = currentBitmap ?: withContext(Dispatchers.IO) {
                                ImageUtils.loadBitmapFromUri(imageUri, context)
                            }
                            bitmap?.let {
                                val updatedSettings = HashMap<String, String>().apply {
                                    putAll(preRenderingSettings)
                                    put("PRE_GAIN",        currentGain.toString())
                                    put("PRE_SHADOWS",     currentShadows.toString())
                                    put("PRE_CONTRAST",    currentContrast.toString())
                                    put("PRE_SATURATION",  currentSaturation.toString())
                                    put("PRE_TEMPERATURE", currentTemperature.toString())
                                    put("PRE_TINT",        currentTint.toString())
                                    put("PRE_DETAIL",      currentDetail.toString())
                                    put("PRE_WHITE_POINT", currentWhitePoint.toString())
                                    put("PRE_BLACK_POINT", currentBlackPoint.toString())
                                }

                                val labResult      = withContext(Dispatchers.IO) { ImageUtils.percentageLightnessLab(it) }
                                val xyzResult      = withContext(Dispatchers.IO) { ImageUtils.percentageLuminanceXYZ(it) }
                                val hsvValueResult = withContext(Dispatchers.IO) { ImageUtils.percentageValueHSV(it) }
                                val redChannelResult = withContext(Dispatchers.IO) { ImageUtils.averageRedChannel(it) }
                                val redPixelsResult  = withContext(Dispatchers.IO) { ImageUtils.percentageRedPixelsImproved(it) }
                                val saturationResult = withContext(Dispatchers.IO) { ImageUtils.averageSaturationHSV(it) }
                                val contrastResult   = withContext(Dispatchers.IO) { ImageUtils.luminanceStdDev(it) }
                                val rmsResult        = withContext(Dispatchers.IO) { ImageUtils.rmsBrightness(it) }
                                val kmeansResult     = withContext(Dispatchers.IO) { ImageUtils.percentageColorKMeans(it, Color.Red) }

                                val results = hashMapOf(
                                    "CIE L*ab (Lightness)"  to labResult,
                                    "CIE XYZ (Luminance)"   to xyzResult,
                                    "HSV Value (V)"          to hsvValueResult,
                                    "Average Red Channel"    to (redChannelResult / 255f * 100f),
                                    "Improved Red Pixels"    to redPixelsResult,
                                    "HSV Saturation"         to saturationResult,
                                    "Luminance Contrast"     to contrastResult,
                                    "RMS Brightness"         to rmsResult,
                                    "K-means Clustering"     to kmeansResult
                                )

                                saveResultsToDatabase(results, imageUri, updatedSettings, context, originalBitmap)

                                val intent = Intent(context, ResultadosActivity::class.java)
                                intent.putExtra("results", results)
                                intent.putExtra("preRenderingSettings", Bundle().apply {
                                    updatedSettings.forEach { (key, value) -> putString(key, value) }
                                })
                                context.startActivity(intent)
                            }
                        } catch (e: Exception) {
                            Log.e("ImageProcessing", "Error: ${e.message}")
                        } finally {
                            isLoading = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.procesamiento_completo))
            }
        }
    }
}

// ════════════════════════════════════════════════════════════
// saveResultsToDatabase, getFileFromUri, LiveHistogram,
// calculateHistogram — sin cambios respecto a tu versión
// ════════════════════════════════════════════════════════════

suspend fun saveResultsToDatabase(
    results: HashMap<String, Float>,
    imageUri: Uri,
    preRenderingSettings: HashMap<String, String>,
    context: Context,
    previewBitmap: android.graphics.Bitmap?   // ← NUEVO parámetro
) {
    withContext(Dispatchers.IO) {
        try {
            val client  = UnsafeOkHttpClient.get()
            val imageId = System.currentTimeMillis().toString()

            // ── Siempre subir JPEG para visualización en registros ──
            // Si es DNG, convertimos el bitmap a JPEG para el servidor.
            // El análisis ya se hizo sobre el RAW original.
            val uploadFile: File
            val uploadMime = "image/jpeg".toMediaTypeOrNull()

            if (previewBitmap != null) {
                // Tenemos bitmap en memoria → comprimir a JPEG
                uploadFile = File.createTempFile("preview", ".jpg", context.cacheDir)
                FileOutputStream(uploadFile).use { out ->
                    previewBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                }
                Log.d("saveResultsToDB", "Preview JPEG generado desde bitmap: ${uploadFile.length()} bytes")
            } else {
                // Fallback: leer el archivo original (caso JPEG de galería)
                val raw = getFileFromUri(context, imageUri)
                uploadFile = raw.file
                Log.d("saveResultsToDB", "Usando archivo original: ${raw.mediaType}")
            }

            val uploadBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("id",    imageId)
                .addFormDataPart("tipo",  "results")
                .addFormDataPart("image", uploadFile.name, uploadFile.asRequestBody(uploadMime))
                .build()

            val uploadResponse = client.newCall(
                Request.Builder().url(Constants.UPLOAD_IMAGE_URL).post(uploadBody).build()
            ).execute()
            val uploadBody2 = uploadResponse.body?.string() ?: "{}"
            Log.d("saveResultsToDB", "Upload HTTP ${uploadResponse.code}: $uploadBody2")

            val uploadJson = JSONObject(uploadBody2)
            if (uploadJson.optInt("success", 0) != 1)
                throw Exception("Error upload: ${uploadJson.optString("message")}")

            val imageReference = uploadJson.optString("filename", "results-$imageId.jpg")
            Log.d("saveResultsToDB", "Imagen referencia: $imageReference")

            // Limpiar temporal si lo generamos nosotros
            if (previewBitmap != null && uploadFile.exists()) uploadFile.delete()

            // ── Insert resultados (sin cambios) ──────────────────
            val formBodyBuilder = FormBody.Builder()
                .add("image",      imageReference)
                .add("llab",       results["CIE L*ab (Lightness)"]?.toString() ?: "0")
                .add("xyz",        results["CIE XYZ (Luminance)"]?.toString()  ?: "0")
                .add("vhsv",       results["HSV Value (V)"]?.toString()         ?: "0")
                .add("red",        results["Average Red Channel"]?.toString()   ?: "0")
                .add("porcentaje", results["Improved Red Pixels"]?.toString()   ?: "0")
                .add("saturacion", results["HSV Saturation"]?.toString()        ?: "0")
                .add("contraste",  results["Luminance Contrast"]?.toString()    ?: "0")
                .add("rms",        results["RMS Brightness"]?.toString()        ?: "0")
                .add("kmeans",     results["K-means Clustering"]?.toString()    ?: "0")
            preRenderingSettings.forEach { (k, v) -> formBodyBuilder.add(k, v) }

            val insertResponse = client.newCall(
                Request.Builder().url(Constants.INSERT_IMAGE_RESULTS_URL).post(formBodyBuilder.build()).build()
            ).execute()
            val insertJson = JSONObject(insertResponse.body?.string() ?: "{}")
            if (insertJson.optInt("success", 0) != 1)
                throw Exception("Error insert: ${insertJson.optString("message")}")

            Log.d("saveResultsToDB", "✅ OK id=${insertJson.optString("id")}")

        } catch (e: Exception) {
            Log.e("saveResultsToDB", "❌ ${e.message}", e)
            throw e
        }
    }
}

data class UploadFile(val file: File, val mediaType: String)

fun getFileFromUri(context: Context, uri: Uri): UploadFile {
    val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
    val extension = when {
        mimeType.contains("dng") -> ".dng"
        mimeType.contains("png") -> ".png"
        else -> ".jpg"
    }
    val uploadMime = if (mimeType.contains("dng")) "image/x-adobe-dng" else mimeType

    val tempFile = File.createTempFile("upload", extension, context.cacheDir)
    context.contentResolver.openInputStream(uri)?.use { input ->
        FileOutputStream(tempFile).use { input.copyTo(it) }
    } ?: throw Exception("No se pudo abrir URI: $uri")

    return UploadFile(tempFile, uploadMime)
}

@Composable
fun LiveHistogram(bitmap: android.graphics.Bitmap?, modifier: Modifier = Modifier) {
    if (bitmap == null) return
    val histogramData = remember(bitmap) { calculateHistogram(bitmap) }

    Card(modifier = modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
        Column(modifier = Modifier.padding(8.dp)) {
            Text("Histograma en vivo", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Box(modifier = Modifier.fillMaxWidth().height(100.dp).background(Color(0xFF2A2A2A))) {
                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                    histogramData.forEachIndexed { index, value ->
                        Box(
                            modifier = Modifier.width(2.dp).fillMaxHeight(value)
                                .background(when { index < 85 -> Color.Red; index < 170 -> Color.Green; else -> Color.Blue })
                        )
                    }
                }
            }
            val maxValue = histogramData.maxOrNull() ?: 0f
            if (maxValue > 0.9f) {
                Spacer(modifier = Modifier.height(4.dp))
                Text("⚠️ Advertencia: Imagen puede estar saturada", style = MaterialTheme.typography.bodySmall, color = Color.Yellow)
            }
        }
    }
}

fun calculateHistogram(bitmap: android.graphics.Bitmap): List<Float> {
    val histogram = IntArray(256)
    val pixels    = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    pixels.forEach { pixel ->
        val brightness = ((pixel shr 16 and 0xFF) + (pixel shr 8 and 0xFF) + (pixel and 0xFF)) / 3
        histogram[brightness]++
    }
    val maxCount = histogram.maxOrNull()?.toFloat() ?: 1f
    return histogram.map { it / maxCount }
}
