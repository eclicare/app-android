package com.mik.eclicare2.Utils

import android.content.Context
import android.net.Uri
import android.util.Log
import android.util.Size
import android.hardware.camera2.CaptureRequest
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.LifecycleOwner
import com.mik.eclicare2.Utils.ImageUtils.takePictureSuspend
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun rememberCameraState(lifecycleOwner: LifecycleOwner): CameraState {
    val context = LocalContext.current
    return remember { CameraState(context, lifecycleOwner) }
}

class CameraState(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
) {
    var cameraSelector: CameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
    var flashMode: MyFlashMode = MyFlashMode.OFF
    var focusMode: String = "AUTO"
    var timerSeconds: Int = 0

    private var preview: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null // Holds the bound Camera object

    // Existing advanced camera parameters
    private var advancedFocalLength: Float? = null
    private var advancedISO: Int? = null
    private var advancedExposureTime: Long? = null
    private var advancedResolution: Size? = null

    // --- NEW PRE-RENDERING PARAMETERS ---
    private var _currentGainEV by mutableStateOf(0.00f)
    var currentGainEV: Float
        get() = _currentGainEV
        set(value) {
            _currentGainEV = value
            setExposureCompensation(value)
        }

    var currentShadows by mutableStateOf(0f)
    var currentContrast by mutableStateOf(0f)
    var currentWhitePoint by mutableStateOf(0f)
    var currentBlackPoint by mutableStateOf(0f)

    var currentSaturation by mutableStateOf(1.00f)
    var currentDetail by mutableStateOf(0f)

    private var _currentTemperature by mutableStateOf(6500)
    var currentTemperature: Int
        get() = _currentTemperature
        set(value) {
            _currentTemperature = value
            Log.w("CameraState", "Setting Temperature directly by Kelvin is advanced and might need Camera2 API usage.")
        }
    var currentTint by mutableStateOf(0f)

    var currentTemporalNoiseReduction by mutableStateOf(0)
    var currentMotionThreshold by mutableStateOf(16)
    var currentSpatialNoiseReduction by mutableStateOf(0)
    var currentChromaDenoiseStrength by mutableStateOf(0f)

    var videoCodec by mutableStateOf("H265")
    var colorSpace by mutableStateOf("BT.709")
    var maxBitRate by mutableStateOf(60)
    var keyframeInterval by mutableStateOf(60)
    var bitDepth by mutableStateOf(8)
    var pixelFormat by mutableStateOf("4:2:0")


    val readOnlyFocalLength: Float get() = advancedFocalLength ?: 27.0f
    val readOnlyISO: Int get() = advancedISO ?: 100
    val readOnlyExposureTime: Long get() = advancedExposureTime ?: 200_000_000L
    val readOnlyResolution: Size get() = advancedResolution ?: Size(1920, 1080)


    init {
        initCamera()
    }

    private fun initCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            cameraProvider = cameraProviderFuture.get()
            bindCameraUseCases()
        }, context.mainExecutor)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun bindCameraUseCases() {
        cameraProvider?.unbindAll()

        preview = Preview.Builder().build()

        val builder = ImageCapture.Builder()
            .setTargetResolution(advancedResolution ?: Size(1920, 1080))

        val camera2Extender = Camera2Interop.Extender(builder)

        camera2Extender.setCaptureRequestOption(
            CaptureRequest.SENSOR_SENSITIVITY,
            advancedISO ?: 100
        )
        camera2Extender.setCaptureRequestOption(
            CaptureRequest.SENSOR_EXPOSURE_TIME,
            advancedExposureTime ?: 200_000_000L
        )
        camera2Extender.setCaptureRequestOption(
            CaptureRequest.LENS_FOCAL_LENGTH,
            advancedFocalLength ?: 27.0f
        )

        imageCapture = builder
            .setFlashMode(flashMode.cameraXValue)
            .build()

        Log.d(
            "CameraState",
            "bindCameraUseCases: ISO=${advancedISO ?: 100}, Exposure=${advancedExposureTime ?: 200_000_000L}, " +
                    "Focal=${advancedFocalLength ?: 27.0f}, Resolution=${advancedResolution ?: Size(1920, 1080)}, " +
                    "Gain (EV)=${_currentGainEV}, Temp=${_currentTemperature}, Tint=${currentTint}, " +
                    "Saturation=${currentSaturation}, Detail=${currentDetail}"
        )

        camera = cameraProvider?.bindToLifecycle(
            lifecycleOwner,
            cameraSelector,
            preview,
            imageCapture
        )

        // After binding the lifecycle, we can access CameraControl
        // and apply exposure compensation (Gain)
        camera?.cameraControl?.let { control ->
            val cameraInfo = camera?.cameraInfo
            val exposureState = cameraInfo?.exposureState

            if (exposureState?.isExposureCompensationSupported == true) {
                val range = exposureState.exposureCompensationRange
                val step = exposureState.exposureCompensationStep.toFloat()

                val lowerBound = range.lower.toFloat() * step
                val upperBound = range.upper.toFloat() * step

                val clampedEv = _currentGainEV.coerceIn(lowerBound, upperBound)
                val index = (clampedEv / step).toInt()
                val finalIndex = index.coerceIn(range.lower, range.upper)

                control.setExposureCompensationIndex(finalIndex)
                Log.d("CameraState", "Applied Gain: ${_currentGainEV} EV (mapped to index: $finalIndex)")
            } else {
                Log.w("CameraState", "Exposure Compensation not supported on this device.")
            }
        }
    }

    fun bindPreview(previewView: PreviewView) {
        preview?.setSurfaceProvider(previewView.surfaceProvider)
    }

    suspend fun takePhoto(): Uri? {
        if (timerSeconds > 0) {
            delay(timerSeconds * 1000L)
        }
        val imageCapture = imageCapture ?: return null

        val photoFile = createFile()
        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

        return try {
            imageCapture.takePictureSuspend(outputOptions, context.mainExecutor)
            Uri.fromFile(photoFile)
        } catch (exc: Exception) {
            exc.printStackTrace()
            Log.e("CameraState", "Error taking photo: ${exc.message}")
            null
        }
    }

    fun toggleFlashMode() {
        flashMode = when (flashMode) {
            MyFlashMode.OFF -> MyFlashMode.ON
            MyFlashMode.ON -> MyFlashMode.AUTO
            MyFlashMode.AUTO -> MyFlashMode.OFF
        }
        bindCameraUseCases()
    }

    fun toggleCameraSelector() {
        cameraSelector = if (cameraSelector == CameraSelector.DEFAULT_BACK_CAMERA)
            CameraSelector.DEFAULT_FRONT_CAMERA
        else
            CameraSelector.DEFAULT_BACK_CAMERA
        bindCameraUseCases()
    }

    fun toggleFocusMode() {
        focusMode = if (focusMode == "AUTO") "MACRO" else "AUTO"
        Log.w("CameraState", "Focus mode toggle is illustrative; actual implementation requires CameraX FocusMeteringAction.")
    }

    fun setFocalLength(focal: Float) {
        advancedFocalLength = focal
        bindCameraUseCases()
    }

    fun setISO(iso: Int) {
        advancedISO = iso
        bindCameraUseCases()
    }

    fun setExposureTime(time: Long) {
        advancedExposureTime = time
        bindCameraUseCases()
    }

    fun setResolution(resolution: Size) {
        advancedResolution = resolution
        bindCameraUseCases()
    }

    private fun setExposureCompensation(ev: Float) {
        camera?.cameraControl?.let { control ->
            val cameraInfo = camera?.cameraInfo
            val exposureState = cameraInfo?.exposureState

            if (exposureState?.isExposureCompensationSupported == true) {
                val range = exposureState.exposureCompensationRange
                val step = exposureState.exposureCompensationStep.toFloat()

                val lowerBound = range.lower.toFloat() * step
                val upperBound = range.upper.toFloat() * step

                val clampedEv = ev.coerceIn(lowerBound, upperBound)
                val index = (clampedEv / step).toInt()
                val finalIndex = index.coerceIn(range.lower, range.upper)

                control.setExposureCompensationIndex(finalIndex)
                Log.d("CameraState", "Setting Exposure Compensation: ${ev} EV (mapped to index: $finalIndex)")
            } else {
                Log.w("CameraState", "Exposure Compensation is not supported on this device.")
            }
        }
    }

    fun setShadows(value: Float) {
        currentShadows = value
        Log.d("CameraState", "Shadows set to: $value%. (Post-processing or advanced Camera2 API)")
    }

    fun setContrast(value: Float) {
        currentContrast = value
        Log.d("CameraState", "Contrast set to: $value%. (Post-processing or advanced Camera2 API)")
    }

    fun setWhitePoint(value: Float) {
        currentWhitePoint = value
        Log.d("CameraState", "White Point set to: $value%. (Post-processing or advanced Camera2 API)")
    }

    fun setBlackPoint(value: Float) {
        currentBlackPoint = value
        Log.d("CameraState", "Black Point set to: $value%. (Post-processing or advanced Camera2 API)")
    }

    fun setSaturation(value: Float) {
        currentSaturation = value
        Log.d("CameraState", "Saturation set to: $value. (Likely post-processing)")
    }

    fun setDetail(value: Float) {
        currentDetail = value
        Log.d("CameraState", "Detail set to: $value%. (Likely post-processing)")
    }

    fun setTint(value: Float) {
        currentTint = value
        Log.d("CameraState", "Tint set to: $value%. (Advanced White Balance control)")
    }

    fun setTemporalNoiseReduction(level: Int) {
        currentTemporalNoiseReduction = level
        Log.d("CameraState", "Temporal Noise Reduction: $level (Not directly controlled by CameraX for stills).")
    }

    fun setMotionThreshold(threshold: Int) {
        currentMotionThreshold = threshold
        Log.d("CameraState", "Motion Threshold: $threshold (Relevant for video/advanced stills).")
    }

    fun setSpatialNoiseReduction(level: Int) {
        currentSpatialNoiseReduction = level
        Log.d("CameraState", "Spatial Noise Reduction: $level (Not directly controlled by CameraX for stills).")
    }

    fun setChromaDenoiseStrength(strength: Float) {
        currentChromaDenoiseStrength = strength
        Log.d("CameraState", "Chroma Denoise Strength: $strength% (Not directly controlled by CameraX for stills).")
    }


    private fun createFile(): File {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val storageDir = context.cacheDir
        return File(storageDir, "IMG_$timeStamp.jpg")
    }

    enum class MyFlashMode(val cameraXValue: Int) {
        OFF(ImageCapture.FLASH_MODE_OFF),
        ON(ImageCapture.FLASH_MODE_ON),
        AUTO(ImageCapture.FLASH_MODE_AUTO)
    }
}