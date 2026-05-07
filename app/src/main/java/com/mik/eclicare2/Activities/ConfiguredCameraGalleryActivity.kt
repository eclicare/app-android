package com.mik.eclicare2.Activities

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.mik.eclicare2.Views.PreconfiguredCameraScreenWithGallery
import com.mik.eclicare2.ui.theme.Eclicare2Theme
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class ConfiguredCameraGalleryActivity : ComponentActivity() {
    private lateinit var cameraExecutor: ExecutorService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cameraExecutor = Executors.newSingleThreadExecutor()

        setContent {
            Eclicare2Theme {
                // Llamamos a la nueva pantalla preconfigurada
                PreconfiguredCameraScreenWithGallery(
                    onBackClick = { finish() },
                    cameraExecutor = cameraExecutor
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}