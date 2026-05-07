package com.mik.eclicare2.Activities

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.mik.eclicare2.Views.CropDecisionScreen
import com.mik.eclicare2.ui.theme.Eclicare2Theme

class CropDecisionActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val imageUriString = intent.getStringExtra("IMAGE_URI")
        val imageUri       = imageUriString?.let { Uri.parse(it) }
        val isRaw          = intent.getBooleanExtra("IS_RAW", false)

        setContent {
            Eclicare2Theme {
                imageUri?.let { uri ->
                    CropDecisionScreen(
                        imageUri    = uri,
                        isRaw       = isRaw,
                        onBackClick = { finish() },
                        onDone      = { finish() }   // vuelve al stack tras lanzar ImageProcessingActivity
                    )
                }
            }
        }
    }
}