package com.mik.eclicare2.Views

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.media.ImageReader
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.accompanist.permissions.*
import java.nio.ByteBuffer
import java.util.concurrent.Executors

@SuppressLint("MissingPermission")
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun RawCaptureScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val cameraManager = remember {
        context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    }
    val backgroundExecutor = remember { Executors.newSingleThreadExecutor() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    // 1) Permiso de cámara
    val cameraPermState = rememberPermissionState(Manifest.permission.CAMERA)
    LaunchedEffect(Unit) {
        if (!cameraPermState.status.isGranted) {
            cameraPermState.launchPermissionRequest()
        }
    }
    if (!cameraPermState.status.isGranted) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text("Necesito permiso de cámara")
            Spacer(Modifier.height(8.dp))
            Button(onClick = { cameraPermState.launchPermissionRequest() }) {
                Text("Conceder")
            }
        }
        return
    }

    // 2) Estados de UI y sesión
    var textureView by remember { mutableStateOf<TextureView?>(null) }
    var captureSession by remember { mutableStateOf<CameraCaptureSession?>(null) }

    // 3) ImageReader en RAW_SENSOR
    val imageReader = remember {
        ImageReader.newInstance(640, 480, ImageFormat.RAW_SENSOR, 2)
    }

    // 4) Listener RAW frames
    DisposableEffect(imageReader) {
        imageReader.setOnImageAvailableListener({ reader ->
            val image = reader.acquireNextImage()
            val buffer: ByteBuffer = image.planes[0].buffer
            val data = ByteArray(buffer.remaining()).also { buffer.get(it) }
            Log.d("RawCapture", "RAW frame bytes: ${data.size}")
            // TODO: procesa ‘data’ con tu pipeline de ImageUtils
            image.close()
        }, mainHandler)

        onDispose {
            captureSession?.close()
            imageReader.close()
            backgroundExecutor.shutdown()
        }
    }

    // 5) TextureView + apertura de cámara
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(
                        surfaceTexture: SurfaceTexture,
                        width: Int,
                        height: Int
                    ) {
                        // Preparamos Surface para la sesión (aunque no lo muestres)
                        surfaceTexture.setDefaultBufferSize(640, 480)
                        val previewSurface = Surface(surfaceTexture)

                        val cameraId = cameraManager.cameraIdList.first()
                        cameraManager.openCamera(
                            cameraId,
                            object : CameraDevice.StateCallback() {
                                override fun onOpened(device: CameraDevice) {
                                    val requestBuilder = device
                                        .createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                                        .apply {
                                            addTarget(imageReader.surface)
                                            addTarget(previewSurface)
                                            set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_OFF)
                                            set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                                            set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
                                            set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                                            // TODO: fija aquí SENSOR_EXPOSURE_TIME, SENSOR_SENSITIVITY, COLOR_CORRECTION_GAINS…
                                        }

                                    device.createCaptureSession(
                                        listOf(imageReader.surface, previewSurface),
                                        object : CameraCaptureSession.StateCallback() {
                                            override fun onConfigured(session: CameraCaptureSession) {
                                                captureSession = session
                                                session.setRepeatingRequest(
                                                    requestBuilder.build(),
                                                    null,
                                                    mainHandler
                                                )
                                            }
                                            override fun onConfigureFailed(session: CameraCaptureSession) {
                                                Log.e("RawCapture", "Configuración fallida")
                                            }
                                        },
                                        mainHandler
                                    )
                                }
                                override fun onDisconnected(device: CameraDevice) {
                                    device.close()
                                }
                                override fun onError(device: CameraDevice, error: Int) {
                                    device.close()
                                    Log.e("RawCapture", "Error apertura cámara: $error")
                                }
                            },
                            mainHandler  // handler para callbacks de openCamera
                        )
                    }

                    override fun onSurfaceTextureSizeChanged(
                        surface: SurfaceTexture,
                        width: Int,
                        height: Int
                    ) = Unit

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        captureSession?.close()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                }
                textureView = this
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
    )

    // 6) Botón Volver
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Spacer(Modifier.weight(1f))
        Button(onClick = onBack, Modifier.fillMaxWidth()) {
            Text("Volver")
        }
    }
}
