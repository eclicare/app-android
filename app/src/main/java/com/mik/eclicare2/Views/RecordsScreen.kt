package com.mik.eclicare2.Views

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.pluralStringResource
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.videoFrameMillis
import com.mik.eclicare2.R
import com.mik.eclicare2.Utils.Constants
import com.mik.eclicare2.Utils.CustomNavigationBar
import com.mik.eclicare2.Utils.VideoUtils
import com.mik.eclicare2.model.RecordRow
import com.mik.eclicare2.model.Registro
import com.mik.eclicare2.model.TimelapseRegistro
import com.mik.eclicare2.model.VideoRegistro
import com.mik.eclicare2.model.fetchRecords
import com.mik.eclicare2.model.fetchTimelapseRecords
import com.mik.eclicare2.model.fetchVideoRecords
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import kotlinx.coroutines.launch

@UnstableApi
@Composable
fun RecordsScreen(
    onBackClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var photoRecords by remember { mutableStateOf<List<Registro>>(emptyList()) }
    var videoRecords by remember { mutableStateOf<List<VideoRegistro>>(emptyList()) }
    var timelapseRecords by remember { mutableStateOf<List<TimelapseRegistro>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectedTabIndex by remember { mutableStateOf(0) }
    var selectedVideoUrl by remember { mutableStateOf<String?>(null) }
    val tabs = listOf(stringResource(R.string.fotos), stringResource(R.string.videos), stringResource(R.string.timelapse))

    fun loadPhotoRecords() {
        scope.launch {
            isLoading = true
            errorMessage = null
            try {
                photoRecords = fetchRecords()
                Log.d("RecordsScreen", "Loaded ${photoRecords.size} photo records")
            } catch (e: Exception) {
                errorMessage = e.message
                Log.e("RecordsScreen", "Error loading photo records: ${e.message}")
            } finally {
                isLoading = false
            }
        }
    }

    fun loadVideoRecords() {
        scope.launch {
            isLoading = true
            errorMessage = null
            try {
                videoRecords = fetchVideoRecords()
                Log.d("RecordsScreen", "Loaded ${videoRecords.size} video records")
            } catch (e: Exception) {
                errorMessage = e.message
                Log.e("RecordsScreen", "Error loading video records: ${e.message}")
            } finally {
                isLoading = false
            }
        }
    }

    fun loadTimelapseRecords() {
        scope.launch {
            isLoading = true
            errorMessage = null
            try {
                timelapseRecords = fetchTimelapseRecords()
                Log.d("RecordsScreen", "Loaded ${timelapseRecords.size} time-lapse records")
            } catch (e: Exception) {
                errorMessage = e.message
                Log.e("RecordsScreen", "Error loading time-lapse records: ${e.message}")
            } finally {
                isLoading = false
            }
        }
    }

    fun loadCurrentTabRecords() {
        when (selectedTabIndex) {
            0 -> loadPhotoRecords()
            1 -> loadVideoRecords()
            2 -> loadTimelapseRecords()
        }
    }

    LaunchedEffect(selectedTabIndex) {
        loadCurrentTabRecords()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        CustomNavigationBar(
            title = stringResource(R.string.registros_analisis),
            canNavigateBack = true,
            onBackClick = onBackClick
        )

        TabRow(
            selectedTabIndex = selectedTabIndex,
            modifier = Modifier.fillMaxWidth(),
            containerColor = Color.Black,
            contentColor = Color.White
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = { selectedTabIndex = index },
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = when (index) {
                                    0 -> Icons.Default.Image
                                    1 -> Icons.Default.Videocam
                                    2 -> Icons.Default.CameraAlt
                                    else -> Icons.Default.Image
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(title)
                        }
                    },
                    selectedContentColor = Color.White,
                    unselectedContentColor = Color.Gray
                )
            }
        }

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "${stringResource(R.string.cargando)} ${tabs[selectedTabIndex].lowercase()}...",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else if (errorMessage != null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Error: $errorMessage",
                        color = Color.Red,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                    Button(onClick = { loadCurrentTabRecords() }) {
                        Text("Reintentar")
                    }
                }
            }
        } else {
            val currentRecordCount = when (selectedTabIndex) {
                0 -> photoRecords.size
                1 -> videoRecords.size
                2 -> timelapseRecords.size
                else -> 0
            }

            if (currentRecordCount == 0) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No hay registros de ${tabs[selectedTabIndex].lowercase()} disponibles",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = { loadCurrentTabRecords() }) {
                            Text(stringResource(R.string.actualizar))
                        }
                    }
                }
            } else {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.registros_encontrados,
                                currentRecordCount,
                                currentRecordCount
                            ),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = { loadCurrentTabRecords() }) {
                            Text(stringResource(R.string.actualizar))
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp)
                    ) {
                        when (selectedTabIndex) {
                            0 -> items(photoRecords) { record ->
                                PhotoRecordRow(record = record)
                            }
                            1 -> items(videoRecords) { record ->
                                VideoRecordRow(
                                    record = record,
                                    onPlayRequested = { url -> selectedVideoUrl = url } // ← AQUÍ
                                )
                            }
                            2 -> items(timelapseRecords) { record -> // NUEVO
                                TimelapseRecordRow(record = record)
                            }
                        }
                    }
                }
            }
        }

        // Dialog de video embebido (ExoPlayer)
        selectedVideoUrl?.let { url ->
            VideoPlayerDialog(
                url = url,
                onDismiss = { selectedVideoUrl = null }
            )
        }
    }
}

// ------------------------
// filas de la lista
// ------------------------

@Composable
fun PhotoRecordRow(record: Registro) {
    RecordRow(record = record)
}

@Composable
fun TimelapseRecordRow(record: TimelapseRegistro) {
    val context = LocalContext.current
    var showImagesDialog by remember { mutableStateOf(false) }

    // ✅ NUEVO: Obtener URLs de imágenes
    val imageUrls = remember(record.imagePaths) {
        record.imagePaths.map { path ->
            "${Constants.IMAGE_BASE_URL}$path"
        }
    }

    val firstImageUrl = imageUrls.firstOrNull() ?: ""

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            // ✅ NUEVO: Mostrar primera imagen como thumbnail
            if (firstImageUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .background(Color(0xFF333333), RoundedCornerShape(8.dp))
                        .clickable { showImagesDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = coil.request.ImageRequest.Builder(context)
                            .data(firstImageUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = "Time-lapse thumbnail",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )

                    // Badge con número de frames
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .background(Color(0xFF4CAF50), RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${record.numFrames} frames",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Icono para ver secuencia
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(Color(0x80000000), RoundedCornerShape(28.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = "Ver secuencia",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    tint = Color(0xFF4CAF50),
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Time-lapse #${record.id.takeLast(8)}",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${record.numFrames} frames capturados",
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = record.date,
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Promedios de análisis:",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "L*ab: ${record.getLabAverage()}",
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "XYZ: ${record.getXyzAverage()}",
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "V (HSV): ${record.getVAverage()}",
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Rojo: ${record.getRedAverage()}",
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    //  Dialog para ver todas las imágenes
    if (showImagesDialog) {
        TimelapseImagesDialog(
            imageUrls = imageUrls,
            timelapseId = record.id,
            onDismiss = { showImagesDialog = false }
        )
    }
}

//  Dialog para navegar por las imágenes del time-lapse
@Composable
fun TimelapseImagesDialog(
    imageUrls: List<String>,
    timelapseId: String,
    onDismiss: () -> Unit
) {
    var currentIndex by remember { mutableStateOf(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { onDismiss() }
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Imagen actual
                AsyncImage(
                    model = imageUrls.getOrNull(currentIndex) ?: "",
                    contentDescription = "Frame ${currentIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clickable { /* Evitar que se cierre al hacer click en la imagen */ }
                )

                // Controles
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xDD000000)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Frame ${currentIndex + 1} / ${imageUrls.size}",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Botón anterior
                            Button(
                                onClick = {
                                    currentIndex = (currentIndex - 1 + imageUrls.size) % imageUrls.size
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF4CAF50)
                                )
                            ) {
                                Icon(Icons.Default.ArrowBack, "Anterior")
                                Spacer(Modifier.width(4.dp))
                                Text("Anterior")
                            }

                            // Botón siguiente
                            Button(
                                onClick = {
                                    currentIndex = (currentIndex + 1) % imageUrls.size
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF4CAF50)
                                )
                            ) {
                                Text("Siguiente")
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.ArrowForward, "Siguiente")
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Botón cerrar
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Red
                            )
                        ) {
                            Icon(Icons.Default.Close, "Cerrar")
                            Spacer(Modifier.width(8.dp))
                            Text("Cerrar")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VideoRecordRow(
    record: VideoRegistro,
    onPlayRequested: (String) -> Unit
) {
    val context = LocalContext.current
    val videoUrl = VideoUtils().buildVideoUrl(record.videoPath)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            if (videoUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .background(Color(0xFF333333), RoundedCornerShape(8.dp))
                        .clickable { onPlayRequested(videoUrl) },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = coil.request.ImageRequest.Builder(context)
                            .data(videoUrl)
                            .videoFrameMillis(1000)
                            .crossfade(true)
                            .build(),
                        contentDescription = stringResource(R.string.cd_video_thumbnail),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(Color(0x80000000), RoundedCornerShape(28.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play_video),
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {

                    Text(
                        text = stringResource(R.string.video_analysis_id_format, record.id),
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = stringResource(R.string.video_mode_format, record.analysisMode),
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )

                    Text(
                        text = record.timestamp,
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )

                    Text(
                        text = stringResource(R.string.video_frames_format, record.totalFrames),
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(R.string.video_analysis_results),
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.video_lab_avg_format, record.getLabAverage()),
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = stringResource(R.string.video_xyz_avg_format, record.getXyzAverage()),
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.video_v_avg_format, record.getVhsvAverage()),
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = stringResource(R.string.video_red_avg_format, record.getRedAverage()),
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (record.videoPath.isNotBlank() && record.videoPath != "unknown") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.video_filename_format,
                        record.videoPath.split('/').lastOrNull() ?: record.videoPath
                    ),
                    color = Color.Gray,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1
                )
            }
        }
    }
}
