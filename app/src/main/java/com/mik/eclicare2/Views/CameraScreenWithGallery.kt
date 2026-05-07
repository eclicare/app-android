package com.mik.eclicare2.Views

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.common.util.concurrent.ListenableFuture
import com.mik.eclicare2.Activities.CropDecisionActivity
import com.mik.eclicare2.Utils.DngWriter
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ExecutorService
import com.mik.eclicare2.R
import android.view.Surface
import android.view.WindowManager

private const val TAG = "ECL_CAMERA"

private fun navigateToCropDecision(context: Context, uri: Uri, isRaw: Boolean) {
    Log.d(TAG, "navigateToCropDecision: uri=$uri isRaw=$isRaw")
    val intent = Intent(context, CropDecisionActivity::class.java).apply {
        putExtra("IMAGE_URI", uri.toString())
        putExtra("IS_RAW", isRaw)
    }
    context.startActivity(intent)
}

@RequiresApi(Build.VERSION_CODES.Q)
@Composable
fun CameraScreenWithGallery(
    onBackClick: () -> Unit,
    cameraExecutor: ExecutorService,
) {
    val context        = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        Log.d(TAG, "Permiso cámara resultado: $isGranted")
        hasCameraPermission = isGranted
    }

    var flashMode     by remember { mutableStateOf(ImageCapture.FLASH_MODE_OFF) }
    var timerSeconds  by remember { mutableStateOf(0) }
    var lensFacing    by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var imageCapture  by remember { mutableStateOf<ImageCapture?>(null) }
    var supportsRaw   by remember { mutableStateOf(false) }

    var advancedFocalLength  by remember { mutableStateOf(27.0f) }
    var advancedISO          by remember { mutableStateOf(100) }
    var advancedExposureTime by remember { mutableStateOf(200_000_000L) }
    var advancedResolution   by remember { mutableStateOf(Size(1920, 1080)) }

    var currentFocalLength   by remember { mutableStateOf(27.0f) }
    var currentISO           by remember { mutableStateOf(100) }
    var currentExposureTime  by remember { mutableStateOf(200_000_000L) }
    var currentResolution    by remember { mutableStateOf(Size(1920, 1080)) }

    // ── remember: evita recrear la instancia en cada recomposición ──
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }

    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    // ── Diagnóstico de cámaras + soporte RAW ─────────────────
    LaunchedEffect(Unit) {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        try {
            Log.d(TAG, "=== DIAGNÓSTICO DE CÁMARAS ===")
            cameraManager.cameraIdList.forEachIndexed { index, id ->
                val chars      = cameraManager.getCameraCharacteristics(id)
                val facing     = chars.get(CameraCharacteristics.LENS_FACING)
                val caps       = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                val facingStr  = when (facing) {
                    CameraCharacteristics.LENS_FACING_BACK  -> "TRASERA"
                    CameraCharacteristics.LENS_FACING_FRONT -> "FRONTAL"
                    else -> "EXTERNA($facing)"
                }
                val hasRaw = caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
                Log.d(TAG, "  [$index] id=$id facing=$facingStr RAW=$hasRaw caps=${caps?.toList()}")
            }

            val rawCameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars  = cameraManager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                val caps   = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                facing == CameraCharacteristics.LENS_FACING_BACK &&
                        caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
            }
            supportsRaw = rawCameraId != null
            Log.d(TAG, "=== supportsRaw=$supportsRaw  rawCameraId=$rawCameraId ===")

        } catch (e: Exception) {
            Log.e(TAG, "Error diagnóstico cámaras: ${e.message}", e)
            supportsRaw = false
        }
    }

    // ── Galería ───────────────────────────────────────────────
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        Log.d(TAG, "Galería devolvió uri=$uri")
        uri?.let { navigateToCropDecision(context, it, isRaw = false) }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    // ── Sin permiso ───────────────────────────────────────────
    if (!hasCameraPermission) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Permiso de Cámara Requerido", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Esta aplicación necesita acceso a la cámara", color = Color.White, fontSize = 14.sp)
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Conceder Permiso") }
                Button(onClick = onBackClick, colors = ButtonDefaults.buttonColors(containerColor = Color.Gray)) { Text("Volver") }
            }
        }
        return
    }

    // ════════════════════════════════════════════════════════
    // UI principal
    // ════════════════════════════════════════════════════════
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {

        AndroidView(
            factory  = { ctx -> PreviewView(ctx).also { previewView = it } },
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color(0x80000000))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (supportsRaw) {
                Text("📸 MODO RAW ACTIVO (DNG)", color = Color.Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            } else {
                Text("⚠️ Modo JPEG (RAW no soportado)", color = Color.Yellow, fontSize = 12.sp)
            }

            // ── Flash / Cámara / Timer ────────────────────────
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ControlButton(
                    onClick = {
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_OFF  -> ImageCapture.FLASH_MODE_ON
                            ImageCapture.FLASH_MODE_ON   -> ImageCapture.FLASH_MODE_AUTO
                            else                         -> ImageCapture.FLASH_MODE_OFF
                        }
                    },
                    icon = when (flashMode) {
                        ImageCapture.FLASH_MODE_OFF  -> Icons.Filled.FlashOff
                        ImageCapture.FLASH_MODE_ON   -> Icons.Filled.FlashOn
                        ImageCapture.FLASH_MODE_AUTO -> Icons.Filled.FlashAuto
                        else                         -> Icons.Filled.FlashOff
                    },
                    label = when (flashMode) {
                        ImageCapture.FLASH_MODE_OFF  -> "Flash Off"
                        ImageCapture.FLASH_MODE_ON   -> "Flash On"
                        ImageCapture.FLASH_MODE_AUTO -> "Flash Auto"
                        else                         -> "Flash Off"
                    }
                )
                ControlButton(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                            CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                    },
                    icon  = Icons.Filled.SwitchCamera,
                    label = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                        stringResource(R.string.trasera) else stringResource(R.string.frontal)
                )
                ControlButton(
                    onClick = { timerSeconds = when (timerSeconds) { 0 -> 3; 3 -> 5; 5 -> 10; else -> 0 } },
                    icon  = Icons.Filled.Timer,
                    label = if (timerSeconds == 0) "Timer Off" else "${timerSeconds}s"
                )
            }

            // ── Galería / Capturar ────────────────────────────
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {

                ControlButton(
                    onClick = { galleryLauncher.launch("image/*") },
                    icon    = Icons.Filled.PhotoLibrary,
                    label   = stringResource(R.string.galeria)
                )

                val coroutineScope = rememberCoroutineScope()
                ControlButton(
                    onClick = {
                        coroutineScope.launch {
                            // ── PUNTO DE DIAGNÓSTICO 1 ────────────────────
                            Log.d(TAG, "=== BOTÓN CAPTURAR ===")
                            Log.d(TAG, "  supportsRaw   = $supportsRaw")
                            Log.d(TAG, "  imageCapture  = ${if (imageCapture != null) "OK" else "NULL ⚠️"}")
                            Log.d(TAG, "  timerSeconds  = $timerSeconds")
                            Log.d(TAG, "  ISO           = $currentISO")
                            Log.d(TAG, "  exposureTime  = ${currentExposureTime}ns")

                            if (timerSeconds > 0) {
                                Log.d(TAG, "  Esperando timer ${timerSeconds}s...")
                                kotlinx.coroutines.delay(timerSeconds * 1000L)
                                Log.d(TAG, "  Timer completado")
                            }

                            if (supportsRaw) {
                                Log.d(TAG, "  → Rama RAW")
                                val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager
                                val displayRotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    context.display?.rotation ?: Surface.ROTATION_0
                                } else {
                                    @Suppress("DEPRECATION")
                                    windowManager.defaultDisplay.rotation
                                }

                                // Convertir rotación de Surface a grados:
                                val rotationDegrees = when (displayRotation) {
                                    android.view.Surface.ROTATION_0   -> 0
                                    android.view.Surface.ROTATION_90  -> 90
                                    android.view.Surface.ROTATION_180 -> 180
                                    android.view.Surface.ROTATION_270 -> 270
                                    else -> 0
                                }

                                takePhotoRaw(
                                    context              = context,
                                    iso                  = currentISO,
                                    exposureTimeNs       = currentExposureTime,
                                    cameraProviderFuture = cameraProviderFuture,
                                    rotationDegrees      = rotationDegrees,
                                    onImageSaved         = { uri ->
                                        Log.d(TAG, "  ✅ RAW onImageSaved: $uri")
                                        navigateToCropDecision(context, uri, isRaw = true)
                                    }
                                )
                            } else {
                                Log.d(TAG, "  → Rama JPEG")
                                if (imageCapture == null) {
                                    Log.e(TAG, "  ❌ imageCapture es NULL — cámara no inicializada")
                                    return@launch
                                }
                                imageCapture?.let { ic ->
                                    takePhoto(
                                        imageCapture = ic,
                                        context      = context,
                                        onImageSaved = { uri ->
                                            Log.d(TAG, "  ✅ JPEG onImageSaved: $uri")
                                            navigateToCropDecision(context, uri, isRaw = false)
                                        }
                                    )
                                }
                            }
                        }
                    },
                    icon  = Icons.Filled.CameraAlt,
                    label = stringResource(R.string.capturar)
                )
            }

            // ── Controles avanzados ───────────────────────────
            Text(text = stringResource(R.string.control_avanzado), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(
                text     = "Focal: ${currentFocalLength}mm | ISO: $currentISO | Exp: ${currentExposureTime / 1_000_000}ms | Res: ${currentResolution.width}x${currentResolution.height}",
                color    = Color.Gray,
                fontSize = 10.sp
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ControlButton(
                    onClick = {
                        advancedFocalLength = if (currentFocalLength == 27.0f) 35.0f else 27.0f
                        currentFocalLength  = advancedFocalLength
                    },
                    icon  = Icons.Filled.CenterFocusStrong,
                    label = "Focal ${currentFocalLength.toInt()}mm"
                )
                ControlButton(
                    onClick = {
                        advancedISO = when (currentISO) { 50->100; 100->200; 200->400; 400->800; 800->1600; else->50 }
                        currentISO  = advancedISO
                    },
                    icon  = Icons.Filled.Iso,
                    label = "ISO $currentISO"
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                ControlButton(
                    onClick = {
                        advancedExposureTime = when (currentExposureTime) {
                            100_000_000L   -> 200_000_000L;  200_000_000L   -> 500_000_000L
                            500_000_000L   -> 1_000_000_000L; 1_000_000_000L -> 2_000_000_000L
                            2_000_000_000L -> 5_000_000_000L; else           -> 100_000_000L
                        }
                        currentExposureTime = advancedExposureTime
                    },
                    icon  = Icons.Filled.ShutterSpeed,
                    label = "1/${(1_000_000_000L / currentExposureTime).toInt()}s"
                )
                ControlButton(
                    onClick = {
                        advancedResolution = when (currentResolution) {
                            Size(1920, 1080) -> Size(1280, 720)
                            Size(1280, 720)  -> Size(640, 480)
                            else             -> Size(1920, 1080)
                        }
                        currentResolution = advancedResolution
                    },
                    icon  = Icons.Filled.HighQuality,
                    label = "${currentResolution.width}x${currentResolution.height}"
                )
            }
        }

        IconButton(onClick = onBackClick, modifier = Modifier.align(Alignment.TopStart)) {
            Icon(imageVector = Icons.Default.ArrowBack, contentDescription = "Volver", tint = Color.White)
        }
    }

    LaunchedEffect(previewView, lensFacing, flashMode, advancedFocalLength, advancedISO, advancedExposureTime, advancedResolution) {
        previewView?.let { pv ->
            bindCameraUseCases(
                cameraProviderFuture = cameraProviderFuture,
                lifecycleOwner       = lifecycleOwner,
                previewView          = pv,
                lensFacing           = lensFacing,
                flashMode            = flashMode,
                advancedFocalLength  = advancedFocalLength,
                advancedISO          = advancedISO,
                advancedExposureTime = advancedExposureTime,
                advancedResolution   = advancedResolution,
                onImageCapture       = { ic ->
                    Log.d(TAG, "imageCapture asignado: $ic")
                    imageCapture = ic
                }
            )
        }
    }
}

// ════════════════════════════════════════════════════════════
// ControlButton
// ════════════════════════════════════════════════════════════
@Composable
fun ControlButton(
    onClick: () -> Unit,
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
            Icon(imageVector = icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp))
        }
        Text(text = label, color = Color.White, fontSize = 10.sp, maxLines = 1)
    }
}

// ════════════════════════════════════════════════════════════
// bindCameraUseCases
// ════════════════════════════════════════════════════════════
@OptIn(ExperimentalCamera2Interop::class)
fun bindCameraUseCases(
    cameraProviderFuture: ListenableFuture<ProcessCameraProvider>,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    lensFacing: Int,
    flashMode: Int,
    advancedFocalLength: Float,
    advancedISO: Int,
    advancedExposureTime: Long,
    advancedResolution: Size,
    onImageCapture: (ImageCapture) -> Unit,
) {
    try {
        val cameraProvider = cameraProviderFuture.get()

        val previewBuilder = Preview.Builder()
        val previewCamera2 = Camera2Interop.Extender(previewBuilder)
        previewCamera2.setCaptureRequestOption(CaptureRequest.CONTROL_MODE,     CaptureRequest.CONTROL_MODE_OFF)
        previewCamera2.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE,  CaptureRequest.CONTROL_AE_MODE_OFF)
        previewCamera2.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
        previewCamera2.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY,   advancedISO)
        previewCamera2.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, advancedExposureTime)

        val preview = previewBuilder.build().also { it.setSurfaceProvider(previewView.surfaceProvider) }

        val imageCaptureBuilder = ImageCapture.Builder()
            .setTargetRotation(previewView.display.rotation)
            .setTargetResolution(advancedResolution)
            .setFlashMode(flashMode)

        val camera2Extender = Camera2Interop.Extender(imageCaptureBuilder)
        camera2Extender.setCaptureRequestOption(CaptureRequest.CONTROL_MODE,     CaptureRequest.CONTROL_MODE_OFF)
        camera2Extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE,  CaptureRequest.CONTROL_AE_MODE_OFF)
        camera2Extender.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
        camera2Extender.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY,   advancedISO)
        camera2Extender.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, advancedExposureTime)
        camera2Extender.setCaptureRequestOption(CaptureRequest.LENS_FOCAL_LENGTH,    advancedFocalLength)

        val imageCapture   = imageCaptureBuilder.build()
        val cameraSelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()

        cameraProvider.unbindAll()
        cameraProvider.bindToLifecycle(lifecycleOwner, cameraSelector, preview, imageCapture)
        onImageCapture(imageCapture)

        Log.d(TAG, "bindCameraUseCases OK: ISO=$advancedISO Exp=${advancedExposureTime}ns Focal=$advancedFocalLength")

    } catch (exc: Exception) {
        Log.e(TAG, "bindCameraUseCases ERROR", exc)
    }
}

// ════════════════════════════════════════════════════════════
// takePhoto — JPEG con CameraX
// ════════════════════════════════════════════════════════════
private fun takePhoto(
    imageCapture: ImageCapture,
    context: Context,
    onImageSaved: (Uri) -> Unit,
) {
    Log.d(TAG, "takePhoto: iniciando captura JPEG")
    val photoFile = File(
        context.getExternalFilesDir(null),
        SimpleDateFormat("yyyy-MM-dd-HH-mm-ss-SSS", Locale.US).format(System.currentTimeMillis()) + ".jpg"
    )
    val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

    imageCapture.takePicture(outputOptions, ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                val uri = outputFileResults.savedUri ?: Uri.fromFile(photoFile)
                Log.d(TAG, "takePhoto: JPEG guardado en $uri")
                onImageSaved(uri)
            }
            override fun onError(exception: ImageCaptureException) {
                Log.e(TAG, "takePhoto ERROR: ${exception.message}", exception)
            }
        }
    )
}

// ════════════════════════════════════════════════════════════
// takePhotoRaw — DNG con Camera2 API completa
// ════════════════════════════════════════════════════════════
@RequiresApi(Build.VERSION_CODES.Q)
private fun takePhotoRaw(
    context: Context,
    iso: Int,
    exposureTimeNs: Long,
    cameraProviderFuture: ListenableFuture<ProcessCameraProvider>,
    rotationDegrees: Int = 0,
    onImageSaved: (Uri) -> Unit,
) {
    Log.d(TAG, "=== takePhotoRaw INICIO === iso=$iso exp=${exposureTimeNs}ns")

    val handlerThread = HandlerThread("RawCaptureThread").also { it.start() }
    val handler       = Handler(handlerThread.looper)
    val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    try {
        // ── Buscar cámara trasera con RAW ─────────────────────
        val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
            val chars  = cameraManager.getCameraCharacteristics(id)
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            val caps   = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            facing == CameraCharacteristics.LENS_FACING_BACK &&
                    caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true
        }

        if (cameraId == null) {
            Log.e(TAG, "takePhotoRaw: ❌ No hay cámara trasera con RAW")
            handlerThread.quitSafely()
            return
        }
        Log.d(TAG, "takePhotoRaw: cámara RAW id=$cameraId")

        val characteristics = cameraManager.getCameraCharacteristics(cameraId)
        val rawSizes = characteristics
            .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?.getOutputSizes(ImageFormat.RAW_SENSOR)

        if (rawSizes.isNullOrEmpty()) {
            Log.e(TAG, "takePhotoRaw: ❌ No hay tamaños RAW_SENSOR")
            handlerThread.quitSafely()
            return
        }
        val rawSize = rawSizes[0]
        Log.d(TAG, "takePhotoRaw: rawSize=${rawSize.width}x${rawSize.height}")

        val imageReader = ImageReader.newInstance(rawSize.width, rawSize.height, ImageFormat.RAW_SENSOR, 2)

        // ── Las tres referencias atómicas ─────────────────────
        // Necesitamos las tres porque los tres callbacks llegan
        // en orden indeterminado desde hilos distintos.
        val pendingImage  = java.util.concurrent.atomic.AtomicReference<android.media.Image?>(null)
        val pendingResult = java.util.concurrent.atomic.AtomicReference<TotalCaptureResult?>(null)
        val pendingCamera = java.util.concurrent.atomic.AtomicReference<CameraDevice?>(null)

        // ── tryProcessAndSave: sin parámetros, usa las referencias ──
        fun tryProcessAndSave() {
            val img    = pendingImage.get()  ?: run { Log.w(TAG, "tryProcess: img aún null");    return }
            val result = pendingResult.get() ?: run { Log.w(TAG, "tryProcess: result aún null"); return }
            val camera = pendingCamera.get() ?: run { Log.w(TAG, "tryProcess: camera aún null"); return }

            // Evitar doble ejecución: limpiar imagen antes de procesar
            if (!pendingImage.compareAndSet(img, null)) {
                Log.w(TAG, "tryProcess: ya procesado por otra llamada, ignorando")
                return
            }

            Log.d(TAG, "tryProcessAndSave: ✅ los tres disponibles, guardando DNG...")
            try {
                val dngUri = DngWriter.saveImageAsDng(
                    image           = img,
                    captureResult   = result,
                    characteristics = characteristics,
                    filename        = "RAW_${SimpleDateFormat("yyyy-MM-dd-HH-mm-ss-SSS", Locale.US).format(Date())}",
                    context         = context ,
                    orientationDegrees = rotationDegrees
                )
                img.close()
                imageReader.close()
                camera.close()
                handlerThread.quitSafely()

                if (dngUri != null) {
                    Log.d(TAG, "tryProcessAndSave: ✅ DNG guardado $dngUri")
                    android.os.Handler(android.os.Looper.getMainLooper()).post { onImageSaved(dngUri) }
                } else {
                    Log.e(TAG, "tryProcessAndSave: ❌ DngWriter devolvió null")
                }
            } catch (e: Exception) {
                Log.e(TAG, "tryProcessAndSave ERROR: ${e.message}", e)
                img.close()
                camera.close()
                handlerThread.quitSafely()
            }
        }

        // ── ImageReader: guarda imagen y llama tryProcessAndSave ──
        imageReader.setOnImageAvailableListener({ reader ->
            Log.d(TAG, "ImageReader: imagen RAW disponible")
            pendingImage.set(reader.acquireLatestImage())
            handler.post { tryProcessAndSave() }  // intenta procesar
        }, handler)

        // ── Liberar CameraX antes de abrir Camera2 ────────────
        Log.d(TAG, "takePhotoRaw: liberando CameraX...")
        try {
            cameraProviderFuture.get()?.unbindAll()
            Log.d(TAG, "takePhotoRaw: CameraX liberado OK")
        } catch (e: Exception) {
            Log.w(TAG, "takePhotoRaw: warning liberando CameraX: ${e.message}")
        }
        Thread.sleep(300)
        Log.d(TAG, "takePhotoRaw: pausa de liberación completada")

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.e(TAG, "takePhotoRaw: ❌ Sin permiso CAMERA")
            handlerThread.quitSafely()
            return
        }

        Log.d(TAG, "takePhotoRaw: abriendo CameraDevice id=$cameraId...")
        cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {

            override fun onOpened(camera: CameraDevice) {
                Log.d(TAG, "onOpened: ✅ CameraDevice abierto, creando sesión...")
                pendingCamera.set(camera)  // guardar referencia

                camera.createCaptureSession(
                    listOf(imageReader.surface),
                    object : CameraCaptureSession.StateCallback() {

                        override fun onConfigured(session: CameraCaptureSession) {
                            Log.d(TAG, "onConfigured: ✅ sesión lista, disparando captura...")
                            val captureRequest = camera.createCaptureRequest(
                                CameraDevice.TEMPLATE_STILL_CAPTURE
                            ).apply {
                                addTarget(imageReader.surface)
                                set(CaptureRequest.CONTROL_MODE,     CaptureRequest.CONTROL_MODE_OFF)
                                set(CaptureRequest.CONTROL_AE_MODE,  CaptureRequest.CONTROL_AE_MODE_OFF)
                                set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
                                set(CaptureRequest.CONTROL_AF_MODE,  CaptureRequest.CONTROL_AF_MODE_OFF)
                                set(CaptureRequest.SENSOR_SENSITIVITY,   iso)
                                set(CaptureRequest.SENSOR_EXPOSURE_TIME, exposureTimeNs)
                                set(CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE,
                                    CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE_ON)
                            }.build()

                            session.capture(captureRequest, object : CameraCaptureSession.CaptureCallback() {

                                override fun onCaptureStarted(
                                    session: CameraCaptureSession,
                                    request: CaptureRequest,
                                    timestamp: Long,
                                    frameNumber: Long,
                                ) {
                                    Log.d(TAG, "onCaptureStarted: 📸 obturador disparado")
                                }

                                override fun onCaptureCompleted(
                                    session: CameraCaptureSession,
                                    request: CaptureRequest,
                                    result: TotalCaptureResult,
                                ) {
                                    Log.d(TAG, "onCaptureCompleted: ✅ metadata recibida")
                                    pendingResult.set(result)
                                    handler.post { tryProcessAndSave() }  // intenta procesar
                                }

                                override fun onCaptureFailed(
                                    session: CameraCaptureSession,
                                    request: CaptureRequest,
                                    failure: CaptureFailure,
                                ) {
                                    Log.e(TAG, "onCaptureFailed: reason=${failure.reason} wasImageCaptured=${failure.wasImageCaptured()}")
                                    camera.close()
                                    imageReader.close()
                                    handlerThread.quitSafely()
                                }
                            }, handler)
                        }

                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            Log.e(TAG, "onConfigureFailed: ❌")
                            camera.close()
                            imageReader.close()
                            handlerThread.quitSafely()
                        }
                    },
                    handler
                )
            }

            override fun onDisconnected(camera: CameraDevice) {
                Log.w(TAG, "onDisconnected")
                camera.close()
                handlerThread.quitSafely()
            }

            override fun onError(camera: CameraDevice, error: Int) {
                val msg = when (error) {
                    CameraDevice.StateCallback.ERROR_CAMERA_IN_USE      -> "CAMERA_IN_USE (CameraX no se liberó a tiempo)"
                    CameraDevice.StateCallback.ERROR_MAX_CAMERAS_IN_USE -> "MAX_CAMERAS_IN_USE"
                    CameraDevice.StateCallback.ERROR_CAMERA_DISABLED    -> "CAMERA_DISABLED"
                    CameraDevice.StateCallback.ERROR_CAMERA_DEVICE      -> "CAMERA_DEVICE (fallo hardware)"
                    CameraDevice.StateCallback.ERROR_CAMERA_SERVICE     -> "CAMERA_SERVICE"
                    else -> "UNKNOWN error=$error"
                }
                Log.e(TAG, "onError: ❌ $msg")
                camera.close()
                imageReader.close()
                handlerThread.quitSafely()
            }
        }, handler)

    } catch (e: Exception) {
        Log.e(TAG, "takePhotoRaw EXCEPCIÓN: ${e.message}", e)
        handlerThread.quitSafely()
    }
}
