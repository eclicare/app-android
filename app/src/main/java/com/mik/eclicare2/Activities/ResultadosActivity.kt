package com.mik.eclicare2.Activities

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.mik.eclicare2.Views.ResultadosScreen
import com.mik.eclicare2.ui.theme.Eclicare2Theme

class ResultadosActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Eclicare2Theme {
                // Recuperamos el HashMap enviado en el Intent
                val results = intent.getSerializableExtra("results") as? HashMap<String, Float>
                ResultadosScreen(results = results, onBackClick = { finish() })
            }
        }
    }
}
