package com.mik.eclicare2.Activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.mik.eclicare2.Views.ManualVideoScreen
import com.mik.eclicare2.ui.theme.Eclicare2Theme
import java.util.concurrent.Executors

class ManualVideoActivity : ComponentActivity() {
    private val cameraExecutor by lazy { Executors.newSingleThreadExecutor() }

    @OptIn(ExperimentalPermissionsApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Eclicare2Theme {
                ManualVideoScreen(
                    onBackClick = { finish() },
                    onVideoRecorded = { uri: Uri ->
                        startActivity(Intent(this, VideoProcessingActivity::class.java).apply {
                            putExtra(VideoProcessingActivity.EXTRA_VIDEO_URI, uri.toString())
                        })
                        finish()
                    },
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