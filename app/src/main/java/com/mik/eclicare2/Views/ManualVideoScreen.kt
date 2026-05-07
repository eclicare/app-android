package com.mik.eclicare2.Views

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.camera.video.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.accompanist.permissions.*
import com.google.common.util.concurrent.ListenableFuture
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ExecutorService
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mik.eclicare2.R
import com.mik.eclicare2.viewmodels.VideoProcessingViewModel

@ExperimentalPermissionsApi
@SuppressLint("MissingPermission")
@OptIn(ExperimentalCamera2Interop::class)
@Composable
fun ManualVideoScreen(
    onBackClick: () -> Unit,
    onVideoRecorded: (Uri) -> Unit,
    cameraExecutor: ExecutorService
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Altura reservada para la barra superior para evitar solapamientos
    val topBarHeight = 60.dp

    var showOptions by remember { mutableStateOf(true) }

    // Launcher para seleccionar video de galería
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { onVideoRecorded(it) }
    }

    if (showOptions) {
        // --- PANTALLA DE OPCIONES (SELECCIONAR / GRABAR) ---
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier.padding(32.dp)
            ) {
                Icon(
                    Icons.Default.Videocam,
                    contentDescription = "Video",
                    tint = Color.White,
                    modifier = Modifier.size(64.dp)
                )

                Text(
                    stringResource(R.string.como_video),
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall
                )

                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = { showOptions = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2196F3)
                    )
                ) {
                    Icon(Icons.Default.Videocam, "Grabar", tint = Color.White)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.grabar_video), color = Color.White, style = MaterialTheme.typography.bodyLarge)
                }

                Button(
                    onClick = { videoPickerLauncher.launch("video/*") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF4CAF50)
                    )
                ) {
                    Icon(Icons.Default.VideoLibrary, "Seleccionar", tint = Color.White)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.select_galeria), color = Color.White, style = MaterialTheme.typography.bodyLarge)
                }
            }

            // Botón de atrás (alineado arriba a la izquierda)
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp)
            ) {
                Icon(Icons.Default.ArrowBack, "Volver", tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
    } else {
        // --- PANTALLA DE GRABACIÓN CON CONTROLES MANUALES ---

        // 1) Pedir permisos
        val perms = rememberMultiplePermissionsState(
            listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        )
        LaunchedEffect(Unit) { perms.launchMultiplePermissionRequest() }
        if (!perms.allPermissionsGranted) {
            Column(
                Modifier.fillMaxSize().background(Color.Black).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Necesito permisos de cámara y audio", color = Color.White)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { perms.launchMultiplePermissionRequest() }) {
                    Text("Conceder permisos", color = Color.White)
                }
            }
            return
        }

        // 2) Estados de captura
        var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_BACK) }
        var previewView by remember { mutableStateOf<PreviewView?>(null) }
        var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
        var isRecording by remember { mutableStateOf(false) }
        var recording by remember { mutableStateOf<Recording?>(null) }

        // Estados Manuales
        var preRecordISO by remember { mutableStateOf(100) }
        // Empezamos con un valor seguro (1/30s = 33ms) para que al entrar no crashee directo
        var preRecordExposureTime by remember { mutableStateOf(33_000_000L) }

        // Estados visuales
        var currentISO by remember { mutableStateOf(100) }
        var currentExposureTime by remember { mutableStateOf(33_000_000L) }

        val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            // A) Vista previa
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).also { pv -> previewView = pv }
                },
                modifier = Modifier.fillMaxSize()
            )

            // B) Barra Superior Personalizada (Para evitar overlap)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topBarHeight)
                    .background(Color(0x40000000)) // Fondo semi-transparente para que se vea la flecha
                    .align(Alignment.TopStart)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.Default.ArrowBack, "Volver", tint = Color.White)
                }
            }

            // C) PANEL DE CONTROLES MANUALES (Visible si no graba)
            if (!isRecording) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        // SOLUCIÓN VISUAL: Bajamos el panel para que no toque la flecha
                        .padding(top = topBarHeight)
                        .fillMaxWidth()
                        .background(Color(0xCC000000))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "⚙️ Ajustes antes de grabar",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )

                    HorizontalDivider(color = Color.Gray, thickness = 1.dp)

                    // Mostrar valores actuales
                    val expText = if (currentExposureTime >= 1_000_000_000L)
                        "${currentExposureTime / 1_000_000_000L}s"
                    else
                        "${currentExposureTime / 1_000_000L}ms"

                    Text(
                        "ISO: $currentISO | Exposición: $expText",
                        color = Color(0xFF4CAF50),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )

                    // Controles de ISO
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ISO", color = Color.White, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(100, 200, 400, 800, 1600).forEach { iso ->
                                FilterChip(
                                    selected = currentISO == iso,
                                    onClick = {
                                        preRecordISO = iso
                                        currentISO = iso
                                    },
                                    label = { Text("$iso", fontSize = 10.sp) }
                                )
                            }
                        }
                    }

                    // Controles de Tiempo de Exposición
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Tiempo (Demo Testers)", color = Color.White, fontWeight = FontWeight.Medium)

                        // Fila 1: Tiempos "Seguros"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                33_000_000L to "33ms",
                                100_000_000L to "100ms",
                                200_000_000L to "200ms"
                            ).forEach { (time, label) ->
                                FilterChip(
                                    selected = currentExposureTime == time,
                                    onClick = {
                                        preRecordExposureTime = time
                                        currentExposureTime = time
                                    },
                                    label = { Text(label, fontSize = 10.sp) }
                                )
                            }
                        }

                        // Fila 2: Tiempos "PELIGROSOS" (Demo de error)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                1_000_000_000L to "1s",
                                2_000_000_000L to "2s",
                                5_000_000_000L to "5s (Error)" // Etiqueta clara para demo
                            ).forEach { (time, label) ->
                                FilterChip(
                                    selected = currentExposureTime == time,
                                    onClick = {
                                        preRecordExposureTime = time
                                        currentExposureTime = time
                                    },
                                    label = {
                                        Text(
                                            label,
                                            fontSize = 10.sp,
                                            color = if(time >= 1_000_000_000L) Color.Red else Color.Unspecified
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color.Red.copy(alpha = 0.3f)
                                    )
                                )
                            }
                        }
                    }

                    Text(
                        "⚠️ Valores rojos causarán lentitud o cierre forzoso (Demo)",
                        color = Color.Yellow,
                        fontSize = 11.sp,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                    )
                }
            }

            // D) CONTROLES DE GRABACIÓN (Fondo)
            Column(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color(0x80000000))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Indicador de grabación
                if (isRecording) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.FiberManualRecord,
                            contentDescription = null,
                            tint = Color.Red,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "GRABANDO (FPS BAJOS)",
                            color = Color.Red,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Cambiar lente
                    if (!isRecording) {
                        ControlButton(
                            onClick = {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                                    CameraSelector.LENS_FACING_FRONT
                                else
                                    CameraSelector.LENS_FACING_BACK
                            },
                            icon = Icons.Filled.SwitchCamera,
                            label = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                                stringResource(R.string.trasera)
                            else
                                stringResource(R.string.frontal)
                        )
                    }

                    // BOTÓN PRINCIPAL: Grabar / Detener
                    IconButton(
                        onClick = {
                            videoCapture?.let { vc ->
                                if (!isRecording) {
                                    // INICIAR GRABACIÓN
                                    val cv = ContentValues().apply {
                                        put(
                                            MediaStore.Video.Media.DISPLAY_NAME,
                                            SimpleDateFormat("yyyy-MM-dd-HH-mm-ss-SSS", Locale.US)
                                                .format(Date()) + ".mp4"
                                        )
                                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                                        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Eclicare2")
                                    }
                                    val options = MediaStoreOutputOptions
                                        .Builder(
                                            context.contentResolver,
                                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                                        )
                                        .setContentValues(cv)
                                        .build()

                                    val pending = vc.output
                                        .prepareRecording(context, options)
                                        .apply { withAudioEnabled() }
                                        .start(ContextCompat.getMainExecutor(context)) { event ->
                                            when (event) {
                                                is VideoRecordEvent.Start -> {
                                                    isRecording = true
                                                    Log.d("VideoCapture", "Grabando...")
                                                }
                                                is VideoRecordEvent.Finalize -> {
                                                    isRecording = false
                                                    recording = null
                                                    if (!event.hasError()) {
                                                        val uri = event.outputResults.outputUri
                                                        onVideoRecorded(uri)
                                                    } else {
                                                        Log.e("VideoCapture", "Error fatal: ${event.error}")
                                                    }
                                                }
                                            }
                                        }
                                    recording = pending
                                } else {
                                    // DETENER GRABACIÓN
                                    // Aquí es donde fallará con 5s de exposición
                                    try {
                                        recording?.stop()
                                    } catch (e: Exception) {
                                        Log.e("VideoCapture", "Excepción al detener: $e")
                                    }
                                }
                            }
                        },
                        modifier = Modifier.size(72.dp)
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Filled.Stop else Icons.Filled.Videocam,
                            contentDescription = if (isRecording) "Detener" else "Grabar",
                            tint = if (isRecording) Color.Red else Color.White,
                            modifier = Modifier.size(48.dp)
                        )
                    }

                    // Botón para volver a opciones
                    if (!isRecording) {
                        ControlButton(
                            onClick = { showOptions = true },
                            icon = Icons.Filled.ArrowBack,
                            label = "Opciones"
                        )
                    }
                }
            }
        }

        // 3) BIND DE CÁMARA (Permite 5s para demostración)
        LaunchedEffect(previewView, lensFacing, preRecordISO, preRecordExposureTime) {
            previewView?.let { pv ->
                val cp = cameraProviderFuture.get()

                // A) PREVIEW
                val previewBuilder = Preview.Builder()
                val previewCamera2 = Camera2Interop.Extender(previewBuilder)

                previewCamera2.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_OFF)
                previewCamera2.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                previewCamera2.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
                previewCamera2.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, preRecordISO)
                previewCamera2.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, preRecordExposureTime)

                val preview = previewBuilder.build().also { it.setSurfaceProvider(pv.surfaceProvider) }

                // B) VIDEO CAPTURE (Aquí es donde 5s causa problemas)
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(Quality.HIGHEST))
                    .build()

                val videoCaptureBuilder = VideoCapture.Builder(recorder)
                val videoCaptureCamera2 = Camera2Interop.Extender(videoCaptureBuilder)

                videoCaptureCamera2.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_OFF)
                videoCaptureCamera2.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                videoCaptureCamera2.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
                videoCaptureCamera2.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, preRecordISO)
                videoCaptureCamera2.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, preRecordExposureTime)

                val vc = videoCaptureBuilder.build()

                val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()

                try {
                    cp.unbindAll()
                    cp.bindToLifecycle(lifecycleOwner, selector, preview, vc)
                    videoCapture = vc
                } catch (e: Exception) {
                    Log.e("VideoCamera", "Error config: ${e.message}")
                }
            }
        }
    }
}

@Composable
fun ControlButton(
    onClick: () -> Unit,
    icon: ImageVector,
    label: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
            Icon(imageVector = icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(28.dp))
        }
        Text(text = label, color = Color.White, fontSize = 10.sp)
    }
}
@Composable
private fun ControlButton2(
    onClick: () -> Unit,
    icon: ImageVector,
    label: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(56.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
        }
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp
        )
    }
}
