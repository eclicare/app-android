package com.mik.eclicare2.Activities

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.mik.eclicare2.Views.VideoResultsScreen

class VideoResultsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Obtener todos los parámetros del Intent
        val results = intent.getFloatArrayExtra("results")?.toList() ?: emptyList()
        val metricName = intent.getStringExtra("metric_name") ?: "Análisis"
        val analysisMode = intent.getStringExtra("analysis_mode") ?: "Desconocido"

        setContent {
            VideoResultsScreen(
                results = results,
                metricName = metricName,
                analysisMode = analysisMode,
                onBack = { finish() }
            )
        }
    }
}