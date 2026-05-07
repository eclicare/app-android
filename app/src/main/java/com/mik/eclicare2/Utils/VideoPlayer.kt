package com.mik.eclicare2.Utils

import android.net.Uri
import android.view.ViewGroup
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView

/*
@Composable
fun VideoPlayer2(
    videoUri: Uri,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Memoizamos el player para no recrearlo en cada recomposición
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            playWhenReady = false
            prepare()
        }
    }

    // AndroidView para el PlayerView de ExoPlayer
    AndroidView(
        factory = {
            PlayerView(context).apply {
                player = exoPlayer
                useController = true
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
        },
        modifier = modifier
    )

    // Liberar recursos al salir
    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }
}
*/