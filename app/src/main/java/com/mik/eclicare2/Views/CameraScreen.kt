package com.mik.eclicare2.Views
import androidx.compose.ui.res.stringResource
import com.mik.eclicare2.R
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.util.Size
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.accompanist.permissions.*
import com.mik.eclicare2.Activities.ImageProcessingActivity
import com.mik.eclicare2.Utils.CustomNavigationBar
import com.mik.eclicare2.Utils.rememberCameraState
import com.yalantis.ucrop.UCrop
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun CameraScreen(
    onBackClick: () -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA)
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraState = rememberCameraState(lifecycleOwner)

    // Estado para mostrar mensajes de debug
    var debugMessage by remember { mutableStateOf("") }
    val defaultDebug = stringResource(R.string.esperando_accion)
    if (debugMessage.isEmpty()) {
        debugMessage = defaultDebug
    }
    // << PASO CLAVE 1: Launcher para recibir el resultado de UCrop >>
    val uCropLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        Log.d("UCrop", "Resultado recibido: ${result.resultCode}")
        debugMessage = "Resultado UCrop: ${result.resultCode}"

        when (result.resultCode) {
            Activity.RESULT_OK -> {
                result.data?.let { data ->
                    val croppedImageUri = UCrop.getOutput(data)
                    Log.d("UCrop", "Imagen recortada: $croppedImageUri")
                    debugMessage = "Imagen recortada exitosamente"

                    croppedImageUri?.let { uri ->
                        // Navegamos a la pantalla de procesamiento con la URI RECORTADA
                        val intent = Intent(context, ImageProcessingActivity::class.java).apply {
                            putExtra("IMAGE_URI", uri.toString())

                            // --- IMPORTANT: Pass the pre-rendering settings ---
                            // It's better to pass them as a Bundle or a custom data class if many.
                            // For simplicity, we'll pass them individually for now.
                            // Ensure these keys match what you'll retrieve in ImageProcessingActivity
                            putExtra("PRE_GAIN", cameraState.currentGainEV)
                            putExtra("PRE_SHADOWS", cameraState.currentShadows)
                            putExtra("PRE_CONTRAST", cameraState.currentContrast)
                            putExtra("PRE_WHITE_POINT", cameraState.currentWhitePoint)
                            putExtra("PRE_BLACK_POINT", cameraState.currentBlackPoint)
                            putExtra("PRE_SATURATION", cameraState.currentSaturation)
                            putExtra("PRE_DETAIL", cameraState.currentDetail)
                            putExtra("PRE_TEMPERATURE", cameraState.currentTemperature)
                            putExtra("PRE_TINT", cameraState.currentTint)
                            putExtra("PRE_TEMPORAL_NOISE_REDUCTION", cameraState.currentTemporalNoiseReduction)
                            putExtra("PRE_MOTION_THRESHOLD", cameraState.currentMotionThreshold)
                            putExtra("PRE_SPATIAL_NOISE_REDUCTION", cameraState.currentSpatialNoiseReduction)
                            putExtra("PRE_CHROMA_DENOISE_STRENGTH", cameraState.currentChromaDenoiseStrength)
                            putExtra("PRE_VIDEO_CODEC", cameraState.videoCodec)
                            putExtra("PRE_COLOR_SPACE", cameraState.colorSpace)
                            putExtra("PRE_MAX_BIT_RATE", cameraState.maxBitRate)
                            putExtra("PRE_KEYFRAME_INTERVAL", cameraState.keyframeInterval)
                            putExtra("PRE_BIT_DEPTH", cameraState.bitDepth)
                            putExtra("PRE_PIXEL_FORMAT", cameraState.pixelFormat)
                            // Resolution and Frame Rate are already handled by `currentResolution` if needed elsewhere
                        }
                        context.startActivity(intent)
                    }
                } ?: run {
                    debugMessage = "Error: No se pudo obtener la imagen recortada"
                }
            }
            UCrop.RESULT_ERROR -> {
                val cropError = UCrop.getError(result.data!!)
                Log.e("UCrop", "Error en UCrop: $cropError")
                debugMessage = "Error en UCrop: ${cropError?.message}"
            }
            Activity.RESULT_CANCELED -> {
                Log.d("UCrop", "UCrop cancelado por el usuario")
                debugMessage = "Recorte cancelado"
            }
        }
    }

    // << PASO CLAVE 2: Función para iniciar UCrop >>
    val startCrop = { sourceUri: Uri ->
        try {
            Log.d("UCrop", "Iniciando UCrop con URI: $sourceUri")
            debugMessage = "Iniciando recorte..."

            // Creamos una URI de destino para la imagen recortada
            val destinationFileName = "cropped_image_${System.currentTimeMillis()}.jpg"
            val destinationUri = Uri.fromFile(File(context.cacheDir, destinationFileName))

            Log.d("UCrop", "URI destino: $destinationUri")

            // Configuramos las opciones de UCrop
            val options = UCrop.Options().apply {
                try {
                    setToolbarColor(ContextCompat.getColor(context, android.R.color.holo_blue_dark))
                    setStatusBarColor(ContextCompat.getColor(context, android.R.color.holo_blue_dark))
                    setActiveControlsWidgetColor(ContextCompat.getColor(context, android.R.color.holo_green_light))
                    setToolbarWidgetColor(ContextCompat.getColor(context, android.R.color.white))
                } catch (e: Exception) {
                    Log.w("UCrop", "Error configurando colores: ${e.message}")
                }

                setHideBottomControls(false)
                setFreeStyleCropEnabled(true)
                setShowCropFrame(true)
                setShowCropGrid(true)
            }

            // Creamos y lanzamos el Intent de UCrop
            val uCropIntent = UCrop.of(sourceUri, destinationUri)
                .withOptions(options)
                .getIntent(context)

            Log.d("UCrop", "Lanzando UCrop Intent")
            uCropLauncher.launch(uCropIntent)

        } catch (e: Exception) {
            Log.e("UCrop", "Error iniciando UCrop: ${e.message}")
            debugMessage = "Error: ${e.message}"
        }
    }

    // Launcher para seleccionar imagen de la galería
    val selectImageFromGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        Log.d("Gallery", "URI seleccionada: $uri")
        uri?.let {
            debugMessage = "Imagen seleccionada de galería"
            startCrop(it)
        } ?: run {
            debugMessage = "No se seleccionó imagen"
        }
    }

    // Permisos
    LaunchedEffect(Unit) {
        if (!cameraPermissionState.status.isGranted) {
            cameraPermissionState.launchPermissionRequest()
        }
    }

    if (cameraPermissionState.status.isGranted) {
        Column(modifier = Modifier.fillMaxSize()) {
            CustomNavigationBar(
                title = "Capturar Imagen",
                canNavigateBack = true,
                onBackClick = onBackClick
            )

            // Mensaje de debug
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Text(
                    text = "Debug: $debugMessage",
                    modifier = Modifier.padding(8.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            cameraState.bindPreview(this)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // --- Scrollable Column for all Camera Controls ---
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()) // Enables scrolling for controls
                    .padding(horizontal = 16.dp, vertical = 8.dp) // Add vertical padding
            ) {
                AdvancedParametersSelection(cameraState)
                Divider(modifier = Modifier.padding(vertical = 16.dp)) // Visual separator
                PreRenderingSettingsControls(cameraState) // New controls added here
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Button(onClick = {
                    debugMessage = "Abriendo galería..."
                    selectImageFromGalleryLauncher.launch("image/*")
                }) {
                    Text(stringResource(R.string.galeria))
                }

                Button(onClick = {
                    debugMessage = "Capturando foto..."
                    coroutineScope.launch {
                        try {
                            val uri = cameraState.takePhoto()
                            Log.d("Camera", "Foto capturada: $uri")
                            uri?.let {
                                debugMessage = "Foto capturada, iniciando recorte..."
                                startCrop(it)
                            } ?: run {
                                debugMessage = "Error: No se pudo capturar la foto"
                            }
                        } catch (e: Exception) {
                            Log.e("Camera", "Error capturando foto: ${e.message}")
                            debugMessage = "Error capturando: ${e.message}"
                        }
                    }
                }) {
                    Text(stringResource(R.string.capturar))
                }
            }
        }
    } else {
        // UI para solicitar permisos
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("Necesito permiso de cámara para poder tomar fotos.")
            Spacer(Modifier.height(8.dp))
            Button(onClick = { cameraPermissionState.launchPermissionRequest() }) {
                Text("Conceder permiso")
            }
        }
    }
}


@Composable
fun PreRenderingSettingsControls(cameraState: com.mik.eclicare2.Utils.CameraState) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.ajustes_prerender),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Gain (EV)
        Text(text = stringResource(R.string.gain_label, cameraState.currentGainEV))
        Slider(
            value = cameraState.currentGainEV,
            onValueChange = { newValue ->
                cameraState.currentGainEV = newValue
            },
            valueRange = -5f..5f,
            steps = 9
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Shadows
        Text(text = stringResource(R.string.sombras_label, cameraState.currentShadows))
        Slider(
            value = cameraState.currentShadows,
            onValueChange = { newValue ->
                cameraState.setShadows(newValue)
            },
            valueRange = -100f..100f,
            steps = 20
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Contrast
        Text(text = stringResource(R.string.contraste_label, cameraState.currentContrast))
        Slider(
            value = cameraState.currentContrast,
            onValueChange = { newValue ->
                cameraState.setContrast(newValue)
            },
            valueRange = -100f..100f,
            steps = 20
        )
        Spacer(modifier = Modifier.height(8.dp))

        // White Point
        Text(text = stringResource(R.string.punto_blanco_label, cameraState.currentWhitePoint))
        Slider(
            value = cameraState.currentWhitePoint,
            onValueChange = { newValue ->
                cameraState.setWhitePoint(newValue)
            },
            valueRange = 0f..100f,
            steps = 10
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Black Point
        Text(text = stringResource(R.string.punto_negro_label, cameraState.currentBlackPoint))
        Slider(
            value = cameraState.currentBlackPoint,
            onValueChange = { newValue ->
                cameraState.setBlackPoint(newValue)
            },
            valueRange = 0f..100f,
            steps = 10
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Saturation
        Text(text = stringResource(R.string.saturacion_label, cameraState.currentSaturation))
        Slider(
            value = cameraState.currentSaturation,
            onValueChange = { newValue ->
                cameraState.setSaturation(newValue)
            },
            valueRange = 0.0f..2.0f,
            steps = 19
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Detail
        Text(text = stringResource(R.string.detalle_label, cameraState.currentDetail))
        Slider(
            value = cameraState.currentDetail,
            onValueChange = { newValue ->
                cameraState.setDetail(newValue)
            },
            valueRange = 0f..100f,
            steps = 10
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Temperature
        Text(text = stringResource(R.string.temperatura_label, cameraState.currentTemperature))
        Slider(
            value = cameraState.currentTemperature.toFloat(),
            onValueChange = { newValue ->
                cameraState.currentTemperature = newValue.toInt()
            },
            valueRange = 2500f..8000f,
            steps = 55
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Tint
        Text(text = stringResource(R.string.tint_label, cameraState.currentTint))
        Slider(
            value = cameraState.currentTint,
            onValueChange = { newValue ->
                cameraState.setTint(newValue)
            },
            valueRange = -100f..100f,
            steps = 19
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Noise reduction info
        Text(
            text = stringResource(
                R.string.reduccion_ruido_temporal_info,
                cameraState.currentTemporalNoiseReduction.toString()
            ),
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray
        )
        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(
                R.string.umbral_movimiento_info,
                cameraState.currentMotionThreshold.toString()
            ),
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray
        )
        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(
                R.string.reduccion_ruido_espacial_info,
                cameraState.currentSpatialNoiseReduction.toString()
            ),
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray
        )
        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(
                R.string.fuerza_denoise_chroma_info,
                cameraState.currentChromaDenoiseStrength
            ),
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Video info
        Text(
            text = stringResource(R.string.config_video_info),
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            text = stringResource(R.string.video_codec_label, cameraState.videoCodec.toString())
        )
        Text(
            text = stringResource(R.string.color_space_label, cameraState.colorSpace.toString())
        )
        Text(
            text = stringResource(R.string.max_bit_rate_label, cameraState.maxBitRate)
        )
        Text(
            text = stringResource(R.string.keyframe_interval_label, cameraState.keyframeInterval)
        )
        Text(
            text = stringResource(R.string.bit_depth_label, cameraState.bitDepth)
        )
        Text(
            text = stringResource(R.string.pixel_format_label, cameraState.pixelFormat.toString())
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

// Resto de las funciones composables sin cambios...
@Composable
fun ImprovedCircularAreaOverlay(
    radius: Float,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    Canvas(modifier = modifier) {
        val center = size.center
        val actualRadius = with(density) {
            minOf(radius.dp.toPx(), minOf(size.width, size.height) / 2.5f)
        }

        drawRect(
            color = Color.Black.copy(alpha = 0.6f),
            size = size
        )

        drawCircle(
            color = Color.Transparent,
            radius = actualRadius,
            center = center,
            blendMode = androidx.compose.ui.graphics.BlendMode.Clear
        )

        drawCircle(
            color = Color.Green.copy(alpha = 0.8f),
            radius = actualRadius,
            center = center,
            style = Stroke(width = 3.dp.toPx())
        )

        drawCircle(
            color = Color.White.copy(alpha = 0.9f),
            radius = actualRadius + 2.dp.toPx(),
            center = center,
            style = Stroke(width = 1.dp.toPx())
        )

        val crossLength = actualRadius * 0.4f
        val strokeWidth = 2.5.dp.toPx()

        drawLine(
            color = Color.Green.copy(alpha = 0.9f),
            start = Offset(center.x - crossLength, center.y),
            end = Offset(center.x + crossLength, center.y),
            strokeWidth = strokeWidth
        )
        drawLine(
            color = Color.Green.copy(alpha = 0.9f),
            start = Offset(center.x, center.y - crossLength),
            end = Offset(center.x, center.y + crossLength),
            strokeWidth = strokeWidth
        )

        drawCircle(
            color = Color.Green,
            radius = 4.dp.toPx(),
            center = center
        )
    }
}

@Composable
fun AdvancedParametersSelection(cameraState: com.mik.eclicare2.Utils.CameraState) {
    Column(modifier = Modifier.fillMaxWidth()) {
        val focalOptions = listOf(27.0f, 35.0f, 50.0f)
        var selectedFocal by remember { mutableStateOf(cameraState.readOnlyFocalLength) } // Changed to readOnlyFocalLength
        var focalExpanded by remember { mutableStateOf(false) }

        Text(text = "Selecciona Focal", modifier = Modifier.padding(horizontal = 8.dp))
        Box(modifier = Modifier.padding(8.dp)) {
            Button(onClick = { focalExpanded = true }) {
                Text("Focal: $selectedFocal mm")
            }
            DropdownMenu(
                expanded = focalExpanded,
                onDismissRequest = { focalExpanded = false }
            ) {
                focalOptions.forEach { focal ->
                    DropdownMenuItem(
                        text = { Text("$focal mm") },
                        onClick = {
                            selectedFocal = focal
                            cameraState.setFocalLength(focal)
                            focalExpanded = false
                        }
                    )
                }
            }
        }

        val isoOptions = listOf(100, 200, 400, 800)
        var selectedISO by remember { mutableStateOf(cameraState.readOnlyISO) } // Changed to readOnlyISO
        var isoExpanded by remember { mutableStateOf(false) }

        Text(text = "Selecciona ISO", modifier = Modifier.padding(horizontal = 8.dp))
        Box(modifier = Modifier.padding(8.dp)) {
            Button(onClick = { isoExpanded = true }) {
                Text("ISO: $selectedISO")
            }
            DropdownMenu(
                expanded = isoExpanded,
                onDismissRequest = { isoExpanded = false }
            ) {
                isoOptions.forEach { iso ->
                    DropdownMenuItem(
                        text = { Text("$iso") },
                        onClick = {
                            selectedISO = iso
                            cameraState.setISO(iso)
                            isoExpanded = false
                        }
                    )
                }
            }
        }

        val shutterOptions = listOf(200_000_000L, 100_000_000L, 50_000_000L)
        var selectedShutter by remember { mutableStateOf(cameraState.readOnlyExposureTime) } // Changed to readOnlyExposureTime
        var shutterExpanded by remember { mutableStateOf(false) }

        Text(text = "Selecciona Shutter Speed", modifier = Modifier.padding(horizontal = 8.dp))
        Box(modifier = Modifier.padding(8.dp)) {
            Button(onClick = { shutterExpanded = true }) {
                Text("Shutter: 1/${(1_000_000_000L / selectedShutter)}")
            }
            DropdownMenu(
                expanded = shutterExpanded,
                onDismissRequest = { shutterExpanded = false }
            ) {
                shutterOptions.forEach { shutter ->
                    DropdownMenuItem(
                        text = { Text("${(1_000_000_000L / shutter)}") },
                        onClick = {
                            selectedShutter = shutter
                            cameraState.setExposureTime(shutter)
                            shutterExpanded = false
                        }
                    )
                }
            }
        }

        val resolutionOptions = listOf(Size(1920, 1080), Size(1280, 720), Size(640, 480))
        var selectedResolution by remember { mutableStateOf(cameraState.readOnlyResolution) } // Changed to readOnlyResolution
        var resolutionExpanded by remember { mutableStateOf(false) }

        Text(text = "Selecciona Resolución", modifier = Modifier.padding(horizontal = 8.dp))
        Box(modifier = Modifier.padding(8.dp)) {
            Button(onClick = { resolutionExpanded = true }) {
                Text("Resolución: ${selectedResolution.width}x${selectedResolution.height}")
            }
            DropdownMenu(
                expanded = resolutionExpanded,
                onDismissRequest = { resolutionExpanded = false }
            ) {
                resolutionOptions.forEach { res ->
                    DropdownMenuItem(
                        text = { Text("${res.width}x${res.height}") },
                        onClick = {
                            selectedResolution = res
                            cameraState.setResolution(res)
                            resolutionExpanded = false
                        }
                    )
                }
            }
        }
    }
}