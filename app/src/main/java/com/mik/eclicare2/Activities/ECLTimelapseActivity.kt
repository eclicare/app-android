package com.mik.eclicare2.Activities

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.media.ImageReader
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.view.KeyEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.mik.eclicare2.Utils.CustomNavigationBar
import com.mik.eclicare2.ui.theme.Eclicare2Theme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import android.content.ContentValues
import android.media.Image
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi

class ECLTimelapseActivity : ComponentActivity() {
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var bluetoothTriggerEnabled = false
    private var onBluetoothTrigger: (() -> Unit)? = null

    // NUEVO: Reconocimiento de voz
    private var speechRecognizer: SpeechRecognizer? = null
    private var voiceTriggerEnabled = false
    private var onVoiceTrigger: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Inicializar SpeechRecognizer
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)

        setContent {
            Eclicare2Theme {
                ECLTimelapseScreen(
                    onBackClick = { finish() },
                    onSequenceComplete = { uris ->
                        val intent = Intent(this, ECLTimelapseProcessingActivity::class.java).apply {
                            putStringArrayListExtra(
                                ECLTimelapseProcessingActivity.EXTRA_IMAGE_URIS,
                                ArrayList(uris.map { it.toString() })
                            )
                        }
                        startActivity(intent)
                        finish()
                    },
                    cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager,
                    onCameraDeviceReady = { device -> cameraDevice = device },
                    onCaptureSessionReady = { session -> captureSession = session },
                    onImageReaderReady = { reader -> imageReader = reader },
                    onBluetoothTriggerChanged = { enabled, callback ->
                        bluetoothTriggerEnabled = enabled
                        onBluetoothTrigger = callback
                    },
                    onVoiceTriggerChanged = { enabled, callback ->
                        voiceTriggerEnabled = enabled
                        onVoiceTrigger = callback
                        if (enabled) {
                            startVoiceRecognition()
                        } else {
                            stopVoiceRecognition()
                        }
                    }
                )
            }
        }
    }

    private fun startVoiceRecognition() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            Log.e("ECLTimelapse", "Sin permiso de audio")
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                Log.d("ECLTimelapse", "🎤 Listo para escuchar")
            }

            override fun onBeginningOfSpeech() {
                Log.d("ECLTimelapse", "🎤 Detectando voz...")
            }

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                Log.d("ECLTimelapse", "🎤 Fin de voz")
            }

            override fun onError(error: Int) {
                Log.e("ECLTimelapse", "🎤 Error: $error")
                // Reiniciar reconocimiento si sigue activado
                if (voiceTriggerEnabled) {
                    android.os.Handler(mainLooper).postDelayed({
                        if (voiceTriggerEnabled) {
                            speechRecognizer?.startListening(intent)
                        }
                    }, 500)
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                matches?.forEach { text ->
                    Log.d("ECLTimelapse", "🎤 Detectado: '$text'")
                    val lowercaseText = text.lowercase()
                    if (lowercaseText.contains("foto") ||
                        lowercaseText.contains("captura") ||
                        lowercaseText.contains("dispara") ||
                        lowercaseText.contains("ahora")) {
                        Log.d("ECLTimelapse", "🎤 ✅ Comando de voz reconocido!")
                        onVoiceTrigger?.invoke()
                        return@forEach
                    }
                }

                // Reiniciar reconocimiento continuo
                if (voiceTriggerEnabled) {
                    android.os.Handler(mainLooper).postDelayed({
                        if (voiceTriggerEnabled) {
                            speechRecognizer?.startListening(intent)
                        }
                    }, 300)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                matches?.forEach { text ->
                    Log.d("ECLTimelapse", "🎤 Parcial: '$text'")
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        speechRecognizer?.startListening(intent)
    }

    private fun stopVoiceRecognition() {
        speechRecognizer?.stopListening()
        speechRecognizer?.cancel()
        Log.d("ECLTimelapse", "🎤 Reconocimiento de voz detenido")
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // Si el trigger Bluetooth está activado, detectar teclas
        if (bluetoothTriggerEnabled && event != null) {
            when (keyCode) {
                KeyEvent.KEYCODE_SPACE,           // Barra espaciadora
                KeyEvent.KEYCODE_VOLUME_UP,       // Volumen arriba
                KeyEvent.KEYCODE_VOLUME_DOWN,     // Volumen abajo
                KeyEvent.KEYCODE_CAMERA,          // Botón de cámara (shutter remoto)
                KeyEvent.KEYCODE_ENTER -> {       // Enter
                    Log.d("ECLTimelapse", "🔵 Trigger Bluetooth detectado: keyCode=$keyCode")
                    onBluetoothTrigger?.invoke()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        super.onDestroy()
        stopVoiceRecognition()
        speechRecognizer?.destroy()
        captureSession?.close()
        cameraDevice?.close()
        imageReader?.close()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ECLTimelapseScreen(
    onBackClick: () -> Unit,
    onSequenceComplete: (List<Uri>) -> Unit,
    cameraManager: CameraManager,
    onCameraDeviceReady: (CameraDevice) -> Unit,
    onCaptureSessionReady: (CameraCaptureSession) -> Unit,
    onImageReaderReady: (ImageReader) -> Unit,
    onBluetoothTriggerChanged: (Boolean, () -> Unit) -> Unit,
    onVoiceTriggerChanged: (Boolean, () -> Unit) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // Verificar permisos
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    // Launcher para solicitar permiso de cámara
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
        if (isGranted) {
            Log.d("ECLTimelapse", "✅ Permiso de cámara concedido")
        } else {
            Log.e("ECLTimelapse", "❌ Permiso de cámara denegado")
        }
    }

    // Launcher para solicitar permiso de audio
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasAudioPermission = isGranted
        if (isGranted) {
            Log.d("ECLTimelapse", "✅ Permiso de audio concedido")
        } else {
            Log.e("ECLTimelapse", "❌ Permiso de audio denegado")
        }
    }

    // Configuración ECL
    var exposureTimeNs by remember { mutableLongStateOf(5_000_000_000L) } // 5s
    var iso by remember { mutableIntStateOf(100) }
    var numFrames by remember { mutableIntStateOf(2) }
    var intervalMs by remember { mutableLongStateOf(1000L) }

    // Estados
    var isCapturing by remember { mutableStateOf(false) }
    var capturedFrames by remember { mutableIntStateOf(0) }
    var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
    var cameraReady by remember { mutableStateOf(false) }

    // NUEVO: Estado para controlar visibilidad del panel de configuración
    var showConfigPanel by remember { mutableStateOf(true) }

    // Estados para triggers remotos - AMBOS disponibles
    var bluetoothTriggerEnabled by remember { mutableStateOf(false) }
    var waitingForBluetoothTrigger by remember { mutableStateOf(false) }

    var voiceTriggerEnabled by remember { mutableStateOf(false) }
    var isListeningVoice by remember { mutableStateOf(false) }

    // NUEVO: Referencias mutables para cámara y sesión
    var currentCameraDevice by remember { mutableStateOf<CameraDevice?>(null) }
    var currentCaptureSession by remember { mutableStateOf<CameraCaptureSession?>(null) }

    // ELIMINADO: updatePreview y LaunchedEffect
    // El preview debe ser SIEMPRE automático para verse bien
    // Solo aplicamos ISO/Exposición manual durante la CAPTURA // Cambiado de waitingForVoiceTrigger

    // Función para iniciar captura (reutilizable para botón, Bluetooth y Voz)
    val startCapture = {
        if (cameraReady && !isCapturing) {
            isCapturing = true
            capturedFrames = 0
            waitingForBluetoothTrigger = false
            isListeningVoice = false // Detener escucha al capturar

            coroutineScope.launch {
                val capturedUris = mutableListOf<Uri>()

                for (frameIndex in 0 until numFrames) {
                    if (!isCapturing) break

                    Log.d("ECLTimelapse", "Iniciando captura frame $frameIndex - ${System.currentTimeMillis()}")

                    val uri = captureImageCamera2(
                        context, cameraManager, iso, exposureTimeNs,
                        onImageReaderReady, frameIndex
                    )

                    if (uri != null) {
                        capturedUris.add(uri)
                        capturedFrames++
                        Log.d("ECLTimelapse", "Frame $capturedFrames/$numFrames capturado - ${System.currentTimeMillis()}")
                    } else {
                        Log.e("ECLTimelapse", "Error capturando frame $frameIndex")
                        break
                    }

                    if (frameIndex < numFrames - 1 && intervalMs > 0) {
                        delay(intervalMs)
                    }
                }

                isCapturing = false
                if (capturedUris.size == numFrames) {
                    delay(500)
                    onSequenceComplete(capturedUris)
                }
            }
        }
    }

    // Configurar callback de Bluetooth trigger
    LaunchedEffect(bluetoothTriggerEnabled, waitingForBluetoothTrigger) {
        onBluetoothTriggerChanged(bluetoothTriggerEnabled && waitingForBluetoothTrigger) {
            startCapture()
        }
    }

    // Configurar callback de Voice trigger - SIMPLIFICADO: el switch activa directamente
    LaunchedEffect(voiceTriggerEnabled) {
        if (voiceTriggerEnabled) {
            isListeningVoice = true
            onVoiceTriggerChanged(true) {
                startCapture()
            }
        } else {
            isListeningVoice = false
            onVoiceTriggerChanged(false) {}
        }
    }

    if (!hasCameraPermission) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    Icons.Default.CameraAlt,
                    contentDescription = "Cámara",
                    tint = Color.White,
                    modifier = Modifier.size(64.dp)
                )
                Text(
                    "Permiso de cámara requerido",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "Esta función necesita acceso a la cámara para capturar imágenes ECL",
                    color = Color.Gray,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 32.dp),
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                ) {
                    Text("Conceder permiso")
                }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        CustomNavigationBar(
            title = "ECL Time-lapse",
            canNavigateBack = true,
            onBackClick = onBackClick
        )

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            // Preview con Camera2 puro
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        surfaceView = this
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                Log.d("ECLTimelapse", "Surface creado")
                                openCamera(
                                    ctx, cameraManager, holder.surface,
                                    iso, exposureTimeNs,
                                    onCameraDeviceReady = { device ->
                                        onCameraDeviceReady(device)
                                        currentCameraDevice = device
                                    },
                                    onCaptureSessionReady = { session ->
                                        onCaptureSessionReady(session)
                                        currentCaptureSession = session
                                    },
                                    onImageReaderReady,
                                    onReady = {
                                        cameraReady = true
                                    }
                                )
                            }
                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                cameraReady = false
                                currentCameraDevice = null
                                currentCaptureSession = null
                            }
                        })
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // NUEVO: Indicador compacto de parámetros cuando el panel está oculto
            if (!showConfigPanel && !isCapturing) {
                Card(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xCC000000))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "ISO $iso",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text("•", color = Color.Gray)
                        Text(
                            "${exposureTimeNs / 1_000_000_000L}s",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text("•", color = Color.Gray)
                        Text(
                            "$numFrames frames",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text("•", color = Color.Gray)
                        Text(
                            "${intervalMs}ms",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Panel de configuración (ahora colapsable y scrollable)
            if (showConfigPanel && !isCapturing) {
                Card(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(16.dp)
                        .heightIn(max = 500.dp), // Altura máxima
                    colors = CardDefaults.cardColors(containerColor = Color(0xCC000000))
                ) {
                    Column(
                        Modifier
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState()), // Hacer scrollable
                        verticalArrangement = Arrangement.spacedBy(8.dp) // Reducido de 12dp a 8dp
                    ) {
                        Text("⚙️ Configuración ECL", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        HorizontalDivider(color = Color.Gray)

                        // ISO
                        Text("ISO: $iso", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(50, 100, 200, 400, 800, 1600).forEach { isoValue ->
                                FilterChip(
                                    selected = iso == isoValue,
                                    onClick = { iso = isoValue },
                                    label = { Text("$isoValue") }
                                )
                            }
                        }

                        // Exposición
                        Text("Exposición: ${exposureTimeNs / 1_000_000_000L}s", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(1L to "1s", 2L to "2s", 5L to "5s", 10L to "10s").forEach { (time, label) ->
                                FilterChip(
                                    selected = exposureTimeNs == time * 1_000_000_000L,
                                    onClick = { exposureTimeNs = time * 1_000_000_000L },
                                    label = { Text(label) }
                                )
                            }
                        }

                        // Número de frames
                        Text("Número de imágenes: $numFrames", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(2, 3, 5, 7, 10).forEach { num ->
                                FilterChip(
                                    selected = numFrames == num,
                                    onClick = { numFrames = num },
                                    label = { Text("$num") }
                                )
                            }
                        }

                        // Intervalo
                        Text("Intervalo: ${intervalMs}ms", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0L to "0ms", 500L to "0.5s", 1000L to "1s", 2000L to "2s").forEach { (interval, label) ->
                                FilterChip(
                                    selected = intervalMs == interval,
                                    onClick = { intervalMs = interval },
                                    label = { Text(label) }
                                )
                            }
                        }

                        HorizontalDivider(color = Color.Gray)

                        // Switch de Bluetooth (para mandos remotos)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "🔵 Bluetooth",
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                                Text(
                                    "Mando remoto • Teclado BT",
                                    color = Color.Gray,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = bluetoothTriggerEnabled,
                                onCheckedChange = { bluetoothTriggerEnabled = it }
                            )
                        }

                        // Switch de Disparo por Voz (SIMPLIFICADO)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "🎤 Voz",
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                                Text(
                                    "\"foto\" • \"captura\" • \"ahora\"",
                                    color = Color.Gray,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = voiceTriggerEnabled,
                                onCheckedChange = {
                                    if (it && !hasAudioPermission) {
                                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        voiceTriggerEnabled = it
                                    }
                                }
                            )
                        }

                        val totalTimeSec = (exposureTimeNs / 1_000_000_000L * numFrames) + (intervalMs / 1000L * (numFrames - 1))
                        Text(
                            "⏱️ Tiempo: ${totalTimeSec}s (${totalTimeSec / 60}min ${totalTimeSec % 60}s)",
                            color = Color.Yellow,
                            fontSize = 11.sp
                        )

                        Spacer(Modifier.height(4.dp)) // Espaciado reducido

                        // NUEVO: Botón para confirmar y ocultar panel
                        Button(
                            onClick = { showConfigPanel = false },
                            modifier = Modifier.fillMaxWidth().height(44.dp), // Altura reducida
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                        ) {
                            Icon(Icons.Default.Check, "Confirmar", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Confirmar", fontSize = 14.sp)
                        }
                    }
                }
            }

            // Panel de progreso
            if (isCapturing) {
                Card(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xCC000000))
                ) {
                    Column(
                        Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("📸 Capturando ECL", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(
                            progress = { capturedFrames / numFrames.toFloat() },
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )
                        Text("Imagen $capturedFrames / $numFrames", color = Color.White, fontSize = 16.sp)
                    }
                }
            }

            // Panel de espera de trigger por Voz (COMPACTO)
            if (isListeningVoice && !isCapturing) {
                Card(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xCCFF6F00))
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 3.dp
                        )
                        Column {
                            Text(
                                "🎤 Escuchando",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Di: foto • captura • dispara • ahora",
                                color = Color(0xFFFFE0B2),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // Panel de espera Bluetooth (COMPACTO)
            if (waitingForBluetoothTrigger && !isCapturing) {
                Card(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xCC1976D2))
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 3.dp
                        )
                        Column {
                            Text(
                                "🔵 Esperando Bluetooth",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Presiona: Espacio • Enter • Volumen",
                                color = Color(0xFFBBDEFB),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // NUEVO: FAB para reabrir el panel de configuración (solo visible cuando está oculto)
            if (!showConfigPanel && !isCapturing) {
                FloatingActionButton(
                    onClick = { showConfigPanel = true },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp),
                    containerColor = Color(0xFF2196F3)
                ) {
                    Icon(Icons.Default.Settings, "Configuración", tint = Color.White)
                }
            }

            // Botón de captura (SIMPLIFICADO)
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Color(0x80000000)).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isCapturing) {
                    Button(
                        onClick = {
                            isCapturing = false
                            capturedFrames = 0
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Stop, "Cancelar")
                        Spacer(Modifier.width(8.dp))
                        Text("Cancelar captura")
                    }
                } else if (bluetoothTriggerEnabled) {
                    // Modo Bluetooth: mostrar botón para activar espera
                    Button(
                        onClick = {
                            if (cameraReady) {
                                waitingForBluetoothTrigger = true
                                Log.d("ECLTimelapse", "🔵 Esperando trigger Bluetooth")
                            }
                        },
                        enabled = cameraReady,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1976D2))
                    ) {
                        Icon(Icons.Default.Bluetooth, "Bluetooth")
                        Spacer(Modifier.width(8.dp))
                        Text(if (cameraReady) "Esperar señal Bluetooth" else "Preparando...")
                    }
                } else if (isListeningVoice) {
                    // Modo Voz: mostrar que está escuchando
                    Button(
                        onClick = {
                            voiceTriggerEnabled = false // Desactivar voz
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF6F00))
                    ) {
                        Icon(Icons.Default.MicOff, "Detener")
                        Spacer(Modifier.width(8.dp))
                        Text("Detener reconocimiento de voz")
                    }
                } else {
                    // Modo normal: captura directa
                    Button(
                        onClick = {
                            if (cameraReady) {
                                startCapture()
                            }
                        },
                        enabled = cameraReady,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CameraAlt, "Capturar")
                        Spacer(Modifier.width(8.dp))
                        Text(if (cameraReady) "Iniciar captura ECL" else "Preparando cámara...")
                    }
                }
            }
        }
    }
}

// Abrir cámara con Camera2 puro
private fun openCamera(
    context: Context,
    cameraManager: CameraManager,
    surface: Surface,
    iso: Int,
    exposureTimeNs: Long,
    onCameraDeviceReady: (CameraDevice) -> Unit,
    onCaptureSessionReady: (CameraCaptureSession) -> Unit,
    onImageReaderReady: (ImageReader) -> Unit,
    onReady: () -> Unit
) {
    try {
        val cameraId = cameraManager.cameraIdList[0]

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Log.e("ECLTimelapse", "Sin permiso de cámara")
            return
        }

        cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                Log.d("ECLTimelapse", "Cámara abierta")
                onCameraDeviceReady(camera)

                // Crear ImageReader
                val imageReader = ImageReader.newInstance(1920, 1080, ImageFormat.JPEG, 2)
                onImageReaderReady(imageReader)

                // Crear sesión de captura
                camera.createCaptureSession(
                    listOf(surface, imageReader.surface),
                    object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            Log.d("ECLTimelapse", "Sesión configurada")
                            onCaptureSessionReady(session)

                            // CRÍTICO: Preview con modo AUTOMÁTICO para que se vea bien
                            // Los parámetros manuales (ISO, exposición) solo se usan en la CAPTURA
                            val previewRequest = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                addTarget(surface)
                                // Modo automático para preview fluido
                                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                                set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                                set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                                set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                            }.build()

                            session.setRepeatingRequest(previewRequest, null, null)
                            Log.d("ECLTimelapse", "Preview configurado en modo AUTOMÁTICO")
                            onReady()
                        }

                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            Log.e("ECLTimelapse", "Fallo configurando sesión")
                        }
                    },
                    null
                )
            }

            override fun onDisconnected(camera: CameraDevice) {
                Log.d("ECLTimelapse", "Cámara desconectada")
                camera.close()
            }

            override fun onError(camera: CameraDevice, error: Int) {
                Log.e("ECLTimelapse", "Error en cámara: $error")
                camera.close()
            }
        }, null)

    } catch (e: Exception) {
        Log.e("ECLTimelapse", "Error abriendo cámara: ${e.message}")
    }
}

// Capturar imagen con Camera2 - DUAL FORMAT: DNG + JPG
private suspend fun captureImageCamera2(
    context: Context,
    cameraManager: CameraManager,
    iso: Int,
    exposureTimeNs: Long,
    onImageReaderReady: (ImageReader) -> Unit,
    frameIndex: Int
): Uri? = kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
    try {
        val cameraId = cameraManager.cameraIdList[0]

        // Verificar que la cámara soporta RAW
        val characteristics = cameraManager.getCameraCharacteristics(cameraId)
        val capabilities = characteristics.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        val supportsRaw = capabilities?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW) == true

        if (!supportsRaw) {
            Log.e("ECLTimelapse", "❌ La cámara NO soporta captura RAW")
            continuation.resume(null) {}
            return@suspendCancellableCoroutine
        }

        // Obtener tamaño óptimo para RAW
        val streamConfigMap = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val rawSizes = streamConfigMap?.getOutputSizes(ImageFormat.RAW_SENSOR)

        if (rawSizes == null || rawSizes.isEmpty()) {
            Log.e("ECLTimelapse", "❌ No hay tamaños RAW disponibles")
            continuation.resume(null) {}
            return@suspendCancellableCoroutine
        }

        val rawSize = rawSizes[0] // Usar el tamaño más grande (mejor calidad)
        Log.d("ECLTimelapse", "✅ Captura RAW soportada: ${rawSize.width}x${rawSize.height}")

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            continuation.resume(null) {}
            return@suspendCancellableCoroutine
        }

        // CRÍTICO: Pequeño delay para asegurar que la cámara anterior se cerró completamente
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    Log.d("ECLTimelapse", "📷 Cámara abierta para frame $frameIndex")

                    // ========== DUAL CAPTURE: Crear DOS ImageReaders ==========
                    // 1. RAW para DNG (análisis científico)
                    val rawImageReader = ImageReader.newInstance(rawSize.width, rawSize.height, ImageFormat.RAW_SENSOR, 2)

                    // 2. JPEG para procesamiento in-app
                    val jpegImageReader = ImageReader.newInstance(1920, 1080, ImageFormat.JPEG, 2)

                    onImageReaderReady(jpegImageReader) // Reportar el JPEG reader
                    // ===========================================================

                    var imageProcessed = false
                    var captureStartTime = 0L
                    var savedCaptureResult: android.hardware.camera2.TotalCaptureResult? = null
                    var savedRawImage: Image? = null  // ← CAMBIO: RAW separado
                    var savedJpegImage: Image? = null // ← CAMBIO: JPEG separado
                    var imageReceivedTime = 0L

                    // Función para procesar AMBAS imágenes cuando tenemos TODO
                    @RequiresApi(Build.VERSION_CODES.Q)
                    fun processImagesIfReady() {  // ← CAMBIO: plural "Images"
                        if (imageProcessed) return

                        val rawImg = savedRawImage
                        val jpegImg = savedJpegImage
                        val result = savedCaptureResult

                        if (rawImg != null && jpegImg != null && result != null) {
                            try {
                                imageProcessed = true

                                val captureDuration = imageReceivedTime - captureStartTime
                                Log.d("ECLTimelapse", "📸 Procesando imágenes (recibidas después de ${captureDuration}ms)")

                                val timestamp = SimpleDateFormat("yyyy-MM-dd-HH-mm-ss", Locale.US).format(Date())
                                val baseFilename = "ECL_${timestamp}_frame_$frameIndex"

                                var jpegUri: Uri? = null

                                // ========== 1️⃣ Guardar JPG (para procesamiento in-app) ==========
                                try {
                                    Log.d("ECLTimelapse", "Guardando JPG...")
                                    val jpegBuffer = jpegImg.planes[0].buffer
                                    val jpegBytes = ByteArray(jpegBuffer.remaining())
                                    jpegBuffer.get(jpegBytes)

                                    Log.d("ECLTimelapse", "💾 Tamaño JPG: ${jpegBytes.size} bytes")

                                    val jpegFile = File(context.getExternalFilesDir(null), "$baseFilename.jpg")
                                    FileOutputStream(jpegFile).use { it.write(jpegBytes) }
                                    saveImageToGallery(context, jpegFile)

                                    jpegUri = Uri.fromFile(jpegFile)
                                    Log.d("ECLTimelapse", "✅ JPG guardado: ${jpegFile.name}")

                                } catch (e: Exception) {
                                    Log.e("ECLTimelapse", "❌ Error guardando JPG: ${e.message}")
                                    e.printStackTrace()
                                }

                                // ========== 2️⃣ Guardar DNG (para análisis científico) ==========
                                try {
                                    Log.d("ECLTimelapse", "Guardando DNG (RAW)...")

                                    val dngUri = com.mik.eclicare2.Utils.DngWriter.saveImageAsDng(
                                        rawImg,
                                        result,
                                        characteristics,
                                        baseFilename,
                                        context
                                    )

                                    if (dngUri != null) {
                                        Log.d("ECLTimelapse", "✅ DNG guardado: $baseFilename.dng")
                                    } else {
                                        Log.e("ECLTimelapse", "❌ Error guardando DNG")
                                    }

                                } catch (e: Exception) {
                                    Log.e("ECLTimelapse", "❌ Excepción guardando DNG: ${e.message}")
                                    e.printStackTrace()
                                }
                                // ===========================================================

                                // Limpiar recursos
                                rawImg.close()
                                jpegImg.close()
                                rawImageReader.close()
                                jpegImageReader.close()
                                camera.close()

                                Log.d("ECLTimelapse", "✅ Frame $frameIndex completado (DNG + JPG)")
                                continuation.resume(jpegUri) {} // ← Retornar JPG para procesamiento

                            } catch (e: Exception) {
                                Log.e("ECLTimelapse", "❌ Error procesando imágenes: ${e.message}")
                                e.printStackTrace()
                                rawImg?.close()
                                jpegImg?.close()
                                rawImageReader.close()
                                jpegImageReader.close()
                                camera.close()
                                continuation.resume(null) {}
                            }
                        }
                    }

                    // ========== Listener para imagen RAW ==========
                    rawImageReader.setOnImageAvailableListener({ reader ->
                        if (imageProcessed) return@setOnImageAvailableListener

                        val image = reader.acquireLatestImage()
                        if (image != null) {
                            Log.d("ECLTimelapse", "📸 Imagen RAW recibida")
                            savedRawImage = image
                            imageReceivedTime = System.currentTimeMillis()
                            processImagesIfReady()
                        }
                    }, null)

                    // ========== Listener para imagen JPEG ==========
                    jpegImageReader.setOnImageAvailableListener({ reader ->
                        if (imageProcessed) return@setOnImageAvailableListener

                        val image = reader.acquireLatestImage()
                        if (image != null) {
                            Log.d("ECLTimelapse", "📸 Imagen JPEG recibida")
                            savedJpegImage = image
                            processImagesIfReady()
                        }
                    }, null)

                    // ========== Crear sesión con AMBAS superficies ==========
                    camera.createCaptureSession(
                        listOf(rawImageReader.surface, jpegImageReader.surface), // ← CAMBIO: DOS superficies
                        object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(session: CameraCaptureSession) {
                                Log.d("ECLTimelapse", "⚙️ Sesión configurada para frame $frameIndex (DNG + JPG)")

                                val captureRequest = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                                    // ========== AMBOS targets para captura simultánea ==========
                                    addTarget(rawImageReader.surface)  // ← RAW
                                    addTarget(jpegImageReader.surface) // ← JPEG
                                    // ===========================================================

                                    // CONFIGURACIÓN MANUAL
                                    set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_OFF)
                                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                                    set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
                                    set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                                    set(CaptureRequest.SENSOR_SENSITIVITY, iso)
                                    set(CaptureRequest.SENSOR_EXPOSURE_TIME, exposureTimeNs)
                                    set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)

                                    // Configuración adicional
                                    set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF)
                                    set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF)
                                    set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_OFF)
                                    set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_OFF)
                                    set(CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE, CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_OFF)
                                }.build()

                                captureStartTime = System.currentTimeMillis()
                                Log.d("ECLTimelapse", "🎬 Iniciando captura frame $frameIndex - ISO:$iso Exp:${exposureTimeNs / 1_000_000}ms")

                                session.capture(captureRequest, object : CameraCaptureSession.CaptureCallback() {
                                    override fun onCaptureStarted(
                                        session: CameraCaptureSession,
                                        request: CaptureRequest,
                                        timestamp: Long,
                                        frameNumber: Long
                                    ) {
                                        Log.d("ECLTimelapse", "▶️ Captura iniciada - timestamp: $timestamp")
                                    }

                                    override fun onCaptureCompleted(
                                        session: CameraCaptureSession,
                                        request: CaptureRequest,
                                        result: TotalCaptureResult
                                    ) {
                                        val actualIso = result.get(CaptureResult.SENSOR_SENSITIVITY)
                                        val actualExp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME)
                                        Log.d("ECLTimelapse", "✔️ Captura completada - ISO: $actualIso, Exp: ${actualExp?.div(1_000_000)}ms")

                                        savedCaptureResult = result
                                        Log.d("ECLTimelapse", "✅ CaptureResult guardado")
                                        processImagesIfReady()

                                        // Timeout de seguridad
                                        val delayMs = when {
                                            exposureTimeNs >= 3_000_000_000L -> 2000L
                                            exposureTimeNs >= 1_000_000_000L -> 1000L
                                            else -> 500L
                                        }

                                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                            if (!imageProcessed) {
                                                Log.e("ECLTimelapse", "❌ Timeout frame $frameIndex")
                                                savedRawImage?.close()    // ← CAMBIO
                                                savedJpegImage?.close()   // ← CAMBIO
                                                rawImageReader.close()    // ← CAMBIO
                                                jpegImageReader.close()   // ← CAMBIO
                                                camera.close()
                                                continuation.resume(null) {}
                                            }
                                        }, delayMs + (exposureTimeNs / 1_000_000L))
                                    }

                                    override fun onCaptureFailed(
                                        session: CameraCaptureSession,
                                        request: CaptureRequest,
                                        failure: CaptureFailure
                                    ) {
                                        Log.e("ECLTimelapse", "❌ Captura fallida frame $frameIndex: ${failure.reason}")
                                        camera.close()
                                        continuation.resume(null) {}
                                    }
                                }, null)
                            }

                            override fun onConfigureFailed(session: CameraCaptureSession) {
                                Log.e("ECLTimelapse", "❌ Configuración fallida frame $frameIndex")
                                camera.close()
                                continuation.resume(null) {}
                            }
                        },
                        null
                    )
                }

                override fun onDisconnected(camera: CameraDevice) {
                    Log.d("ECLTimelapse", "🔌 Cámara desconectada frame $frameIndex")
                    camera.close()
                    continuation.resume(null) {}
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    Log.e("ECLTimelapse", "❌ Error en cámara frame $frameIndex: code=$error")
                    camera.close()
                    continuation.resume(null) {}
                }
            }, null)
        }, 100) // Delay de 100ms antes de abrir la cámara

    } catch (e: Exception) {
        Log.e("ECLTimelapse", "❌ Error general: ${e.message}")
        continuation.resume(null) {}
    }
}

fun saveImageToGallery(context: Context, imageFile: File) {
    try {
        val contentValues = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, imageFile.name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/Eclicare2/Timelapse"
            )
            put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
        }

        val uri = context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            contentValues
        )

        uri?.let { destUri ->
            context.contentResolver.openOutputStream(destUri)?.use { outputStream ->
                imageFile.inputStream().use { inputStream ->
                    inputStream.copyTo(outputStream)
                }
            }
            Log.d("ECLTimelapse", "✅ Imagen guardada en galería: ${imageFile.name}")
        }
    } catch (e: Exception) {
        Log.e("ECLTimelapse", "❌ Error guardando en galería: ${e.message}")
    }
}