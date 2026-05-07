package com.mik.eclicare2.Activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.mik.eclicare2.Views.VideoAnalysisScreen
import com.mik.eclicare2.ui.theme.Eclicare2Theme

class VideoProcessingActivity : ComponentActivity() {
    companion object {
        const val EXTRA_VIDEO_URI = "extra_video_uri"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uriString = intent?.getStringExtra(EXTRA_VIDEO_URI) ?: run { finish(); return }
        val videoUri = Uri.parse(uriString)

        // AGREGAR ESTA LÍNEA
        try {
            contentResolver.takePersistableUriPermission(
                videoUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        setContent {
            Eclicare2Theme {
                VideoAnalysisScreen(videoUri = videoUri, onBack = { finish() })
            }
        }
    }
}
