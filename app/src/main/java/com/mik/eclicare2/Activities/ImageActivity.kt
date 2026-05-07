package com.mik.eclicare2.Activities

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.mik.eclicare2.ui.theme.Eclicare2Theme
import com.mik.eclicare2.Views.CameraScreen

class ImageActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Eclicare2Theme {
                // Simplemente llamamos al Composable principal
                CameraScreen(
                    onBackClick = { finish() }
                )
            }
        }
    }
}