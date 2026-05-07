package com.mik.eclicare2.Activities

import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.mik.eclicare2.Views.ImageProcessingScreen
import com.mik.eclicare2.ui.theme.Eclicare2Theme

class ImageProcessingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Retrieve the image URI
        val imageUriString = intent.getStringExtra("IMAGE_URI")
        val imageUri = imageUriString?.let { Uri.parse(it) }

        // ✅ NUEVO: Detectar si es RAW o JPEG
        val isRaw = intent.getBooleanExtra("IS_RAW", false)

        Log.d("ImageProcessingActivity", """
            🔍 INFORMACIÓN DE IMAGEN:
            - URI: $imageUri
            - Es RAW: $isRaw
            - Tipo MIME: ${imageUri?.let { contentResolver.getType(it) }}
        """.trimIndent())

        // Retrieve ALL pre-rendering parameters
        val preRenderingSettings = hashMapOf(
            "PRE_GAIN" to intent.getFloatExtra("PRE_GAIN", 0.00f).toString(),
            "PRE_SHADOWS" to intent.getFloatExtra("PRE_SHADOWS", 0f).toString(),
            "PRE_CONTRAST" to intent.getFloatExtra("PRE_CONTRAST", 0f).toString(),
            "PRE_WHITE_POINT" to intent.getFloatExtra("PRE_WHITE_POINT", 0f).toString(),
            "PRE_BLACK_POINT" to intent.getFloatExtra("PRE_BLACK_POINT", 0f).toString(),
            "PRE_SATURATION" to intent.getFloatExtra("PRE_SATURATION", 1.00f).toString(),
            "PRE_DETAIL" to intent.getFloatExtra("PRE_DETAIL", 0f).toString(),
            "PRE_TEMPERATURE" to intent.getIntExtra("PRE_TEMPERATURE", 6500).toString(),
            "PRE_TINT" to intent.getFloatExtra("PRE_TINT", 0f).toString(),
            "PRE_TEMPORAL_NOISE_REDUCTION" to intent.getIntExtra("PRE_TEMPORAL_NOISE_REDUCTION", 0).toString(),
            "PRE_MOTION_THRESHOLD" to intent.getIntExtra("PRE_MOTION_THRESHOLD", 16).toString(),
            "PRE_SPATIAL_NOISE_REDUCTION" to intent.getIntExtra("PRE_SPATIAL_NOISE_REDUCTION", 0).toString(),
            "PRE_CHROMA_DENOISE_STRENGTH" to intent.getFloatExtra("PRE_CHROMA_DENOISE_STRENGTH", 0f).toString(),
            "PRE_VIDEO_CODEC" to (intent.getStringExtra("PRE_VIDEO_CODEC") ?: "H265"),
            "PRE_COLOR_SPACE" to (intent.getStringExtra("PRE_COLOR_SPACE") ?: "BT.709"),
            "PRE_MAX_BIT_RATE" to intent.getIntExtra("PRE_MAX_BIT_RATE", 60).toString(),
            "PRE_KEYFRAME_INTERVAL" to intent.getIntExtra("PRE_KEYFRAME_INTERVAL", 60).toString(),
            "PRE_BIT_DEPTH" to intent.getIntExtra("PRE_BIT_DEPTH", 8).toString(),
            "PRE_PIXEL_FORMAT" to (intent.getStringExtra("PRE_PIXEL_FORMAT") ?: "4:2:0"),
            // ✅ NUEVO: Agregar flag RAW a los settings
            "IS_RAW_FORMAT" to isRaw.toString()
        )

        setContent {
            Eclicare2Theme {
                imageUri?.let {
                    ImageProcessingScreen(
                        imageUri = it,
                        isRawFormat = isRaw, // ✅ NUEVO parámetro
                        preRenderingSettings = preRenderingSettings,
                        onBackClick = { finish() }
                    )
                }
            }
        }
    }
}