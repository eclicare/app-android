package com.mik.eclicare2.Views

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Build
import android.util.Log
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
import com.mik.eclicare2.Activities.ImageProcessingActivity
import com.yalantis.ucrop.UCrop
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ExecutorService

@RequiresApi(Build.VERSION_CODES.LOLLIPOP)
@Composable
fun PreconfiguredCameraScreenWithGallery(
    onBackClick: () -> Unit,
    cameraExecutor: ExecutorService,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // --- Permisos ---
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCameraPermission = it }

    // --- Configuración UCrop y Galería ---
    val uCropLauncher = rememberLauncherForActivityResult(contract = ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.let { data ->
                UCrop.getOutput(data)?.let { uri ->
                    context.startActivity(Intent(context, ImageProcessingActivity::class.java).apply {
                        putExtra("IMAGE_URI", uri.toString())
                    })
                }
            }
        }
    }

    val startCrop = { sourceUri: Uri ->
        try {
            val destUri = Uri.fromFile(File(context.cacheDir, "cropped_fixed_${System.currentTimeMillis()}.jpg"))
            val options = UCrop.Options().apply {
                setFreeStyleCropEnabled(true)
                setShowCropFrame(true)
                setShowCropGrid(true)
            }
            uCropLauncher.launch(UCrop.of(sourceUri, destUri).withOptions(options).getIntent(context))
        } catch (e: Exception) { Log.e("UCrop", "Error", e) }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let { startCrop(it) }
    }

    // --- Estados de Cámara ---
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    // ESTADO PARA EL CARGANDO (Spinner)
    var isCapturing by remember { mutableStateOf(false) }

    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

    // --- Inicialización ---
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (!hasCameraPermission) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Text("Permisos requeridos", color = Color.White)
        }
        return
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Vista Previa
        AndroidView(
            factory = { ctx -> PreviewView(ctx).also { pv -> previewView = pv } },
            modifier = Modifier.fillMaxSize()
        )

        // PANEL INFORMATIVO
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp)
                .background(Color(0x80000000), shape = MaterialTheme.shapes.medium)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("🔬 MODO CIENTÍFICO (PRECONFIGURADO)", color = Color.Green, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("ISO: 100 (Fijo)", color = Color.White, fontSize = 12.sp)
            Text("Tiempo Exp: 5 segundos (Fijo)", color = Color.White, fontSize = 12.sp)
            Text("Balance Blancos: Daylight (6500K)", color = Color.White, fontSize = 12.sp)
            Text("Enfoque: Infinito (Fijo)", color = Color.White, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Text("⚠️ La vista previa será lenta (0.2 FPS)", color = Color.Yellow, fontSize = 10.sp)
        }

        // BOTONES DE CONTROL
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color(0x80000000))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Galería
                ControlButton(
                    onClick = {
                        if(!isCapturing) galleryLauncher.launch("image/*")
                    },
                    icon = Icons.Filled.PhotoLibrary,
                    label = "Galería"
                )

                // Disparo (Captura) CON SPINNER DE CARGA
                val coroutineScope = rememberCoroutineScope()

                // Usamos un Box para centrar el icono o el spinner
                Box(contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = {
                            // Bloqueamos si ya está capturando
                            if (!isCapturing) {
                                coroutineScope.launch {
                                    imageCapture?.let { ic ->
                                        isCapturing = true // ACTIVAR CARGA
                                        takePhoto(
                                            imageCapture = ic,
                                            context = context,
                                            onImageSaved = { uri ->
                                                isCapturing = false // DESACTIVAR (ÉXITO)
                                                startCrop(uri)
                                            },
                                            onError = {
                                                isCapturing = false // DESACTIVAR (ERROR)
                                            }
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.size(80.dp)
                    ) {
                        if (isCapturing) {
                            // CÍRCULO DE CARGA
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(50.dp),
                                strokeWidth = 4.dp
                            )
                        } else {
                            // ICONO NORMAL
                            Icon(
                                Icons.Filled.Camera,
                                contentDescription = "Capturar",
                                tint = Color.White,
                                modifier = Modifier.size(60.dp)
                            )
                        }
                    }
                }

                // Switch Cámara
                ControlButton(
                    onClick = {
                        if(!isCapturing) {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                                CameraSelector.LENS_FACING_FRONT
                            else
                                CameraSelector.LENS_FACING_BACK
                        }
                    },
                    icon = Icons.Filled.SwitchCamera,
                    label = "Cámara"
                )
            }
        }

        // Botón Volver
        IconButton(
            onClick = onBackClick,
            enabled = !isCapturing, // Desactivar si está capturando
            modifier = Modifier.align(Alignment.TopStart).padding(16.dp)
        ) {
            Icon(Icons.Default.ArrowBack, "Volver", tint = if(isCapturing) Color.Gray else Color.White)
        }
    }

    // BINDING PRECONFIGURADO
    LaunchedEffect(previewView, lensFacing) {
        previewView?.let { pv ->
            bindPreconfiguredCameraUseCases(
                cameraProviderFuture,
                lifecycleOwner,
                pv,
                lensFacing
            ) { ic -> imageCapture = ic }
        }
    }
}

// --- FUNCIÓN PARA CAPTURAR FOTO (ACTUALIZADA CON CALLBACK DE ERROR) ---
private fun takePhoto(
    imageCapture: ImageCapture,
    context: Context,
    onImageSaved: (Uri) -> Unit,
    onError: (ImageCaptureException) -> Unit // Nuevo parámetro para manejar errores
) {
    val photoFile = File(
        context.cacheDir,
        "preconfigured_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
    )

    val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

    imageCapture.takePicture(
        outputOptions,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                val savedUri = Uri.fromFile(photoFile)
                Log.d("PreconfiguredCamera", "Foto guardada: $savedUri")
                onImageSaved(savedUri)
            }

            override fun onError(exc: ImageCaptureException) {
                Log.e("PreconfiguredCamera", "Error capturando foto: ${exc.message}", exc)
                onError(exc) // Avisamos a la UI para quitar el spinner
            }
        }
    )
}

// --- LÓGICA DE CÁMARA PRECONFIGURADA ---
@RequiresApi(Build.VERSION_CODES.LOLLIPOP)
@OptIn(ExperimentalCamera2Interop::class)
fun bindPreconfiguredCameraUseCases(
    cameraProviderFuture: ListenableFuture<ProcessCameraProvider>,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    lensFacing: Int,
    onImageCapture: (ImageCapture) -> Unit,
) {
    try {
        val cameraProvider = cameraProviderFuture.get()

        val previewBuilder = Preview.Builder()
        val previewExtender = Camera2Interop.Extender(previewBuilder)

        previewExtender.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
        previewExtender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
        previewExtender.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT)
        previewExtender.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
        previewExtender.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, 100)
        previewExtender.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, 5_000_000_000L) // 5 Segundos
        previewExtender.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, 0.0f)

        val preview = previewBuilder.build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }

        val imageCaptureBuilder = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setTargetRotation(previewView.display.rotation)

        val captureExtender = Camera2Interop.Extender(imageCaptureBuilder)

        captureExtender.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
        captureExtender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
        captureExtender.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT)
        captureExtender.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
        captureExtender.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, 100)
        captureExtender.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, 5_000_000_000L) // 5 Segundos
        captureExtender.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, 0.0f)

        val imageCapture = imageCaptureBuilder.build()

        val cameraSelector = CameraSelector.Builder().requireLensFacing(lensFacing).build()

        cameraProvider.unbindAll()
        cameraProvider.bindToLifecycle(
            lifecycleOwner,
            cameraSelector,
            preview,
            imageCapture
        )

        onImageCapture(imageCapture)
        Log.d("PreconfiguredCamera", "Cámara configurada: ISO 100, Exp 5s, WB Daylight, Focus Infinito")

    } catch (exc: Exception) {
        Log.e("PreconfiguredCamera", "Error vinculando cámara", exc)
    }
}