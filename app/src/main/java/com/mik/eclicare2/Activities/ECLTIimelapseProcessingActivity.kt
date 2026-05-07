package com.mik.eclicare2.Activities

import com.mik.eclicare2.Views.ECLTimelapseProcessingScreen
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import com.mik.eclicare2.ui.theme.Eclicare2Theme
import androidx.core.net.toUri

class ECLTimelapseProcessingActivity : ComponentActivity() {
    companion object {
        const val EXTRA_IMAGE_URIS = "extra_image_uris"
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Obtener la lista de URIs de imágenes
        val uriStrings = intent.getStringArrayListExtra(EXTRA_IMAGE_URIS)
        val imageUris = uriStrings?.map { it.toUri() } ?: emptyList()

        setContent {
            Eclicare2Theme {
                ECLTimelapseProcessingScreen(
                    imageUris = imageUris,
                    onBackClick = { finish() }
                )
            }
        }
    }
}