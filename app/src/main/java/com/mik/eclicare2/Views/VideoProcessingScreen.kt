package com.mik.eclicare2.Views

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.Alignment

@Composable
fun VideoProcessingScreen(
    videoUri: Uri,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    // Mantener la referencia a VideoView
    var videoView by remember { mutableStateOf<VideoView?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // 1) Reproductor de video
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(videoUri)
                    // MediaController para controles
                    MediaController(ctx).also { mc ->
                        mc.setAnchorView(this)
                        setMediaController(mc)
                    }
                    // Opcional: preparar la vista pero no iniciar
                }.also { videoView = it }
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        )

        Spacer(modifier = Modifier.height(8.dp))

        // 2) Botones Play / Pause
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(onClick = { videoView?.start() }) {
                Text("Play")
            }
            Button(onClick = { videoView?.pause() }) {
                Text("Pause")
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // 3) Botón Volver
        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Volver")
        }
    }
}
