package com.mik.eclicare2.Views

import android.content.Intent
import android.net.Uri
import android.util.Log  // CORRECCIÓN: Import faltante
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mik.eclicare2.Views.VideoPlayer
import com.mik.eclicare2.viewmodels.VideoProcessingViewModel
import kotlinx.coroutines.launch
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.media3.common.util.UnstableApi

@UnstableApi
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoAnalysisScreen(
    videoUri: Uri,
    onBack: () -> Unit
) {
    val vm: VideoProcessingViewModel = viewModel()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val databaseSaver = remember { saveVideoResultsToDatabase() }
    val snackbarHostState = remember { SnackbarHostState() }

    // Estados para configuración
    var intervalMs by remember { mutableStateOf(500L) }
    var maxFrames by remember { mutableStateOf(50) }
    var selectedMode by remember { mutableStateOf("fast") } // "fast" o "optimized"
    val intervalOptions = listOf(100L, 250L, 500L, 1000L, 2000L)
    val frameOptions = listOf(30, 50, 100, 200)

    // Métricas disponibles
    val metrics = listOf(
        "Luminosidad L*ab" to vm.labValues,
        "Luminancia XYZ" to vm.xyzValues,
        "Canal V (HSV)" to vm.vValues,
        "Rojo medio" to vm.redAvgValues
    )
    var selectedMetric by remember { mutableStateOf(metrics.first().first) }
    var expanded by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Análisis de Video", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Atrás")
                    }
                },
                actions = {
                    // Botón para cancelar procesamiento
                    if (vm.isProcessing.value) {
                        IconButton(onClick = { vm.cancelProcessing() }) {
                            Icon(Icons.Filled.Stop, contentDescription = "Cancelar")
                        }
                    }
                }
            )
        },
        // NUEVO: Agregar el SnackbarHost
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 16.dp) // Añade espacio al final
        ) {
            item {
                // Reproductor de video
                VideoPlayer(
                    videoUri = videoUri,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .padding(horizontal = 16.dp)
                )
            }

            item {
                // Configuración del análisis
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Configuración del Análisis",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Spacer(Modifier.height(12.dp))

                        // Selector de modo
                        Text(
                            text = "Modo de Análisis",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedMode == "fast",
                                onClick = { selectedMode = "fast" },
                                label = {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Filled.Speed, contentDescription = null)
                                        Text("Rápido", fontSize = 12.sp)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = selectedMode == "optimized",
                                onClick = { selectedMode = "optimized" },
                                label = {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Filled.HighQuality, contentDescription = null)
                                        Text("Completo", fontSize = 12.sp)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        // Configuración según el modo
                        if (selectedMode == "fast") {
                            Text(
                                text = "Máximo de Frames",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(frameOptions) { opt ->
                                    FilterChip(
                                        selected = maxFrames == opt,
                                        onClick = { maxFrames = opt },
                                        label = { Text("$opt") }
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Intervalo de Muestreo",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(intervalOptions) { opt ->
                                    FilterChip(
                                        selected = intervalMs == opt,
                                        onClick = { intervalMs = opt },
                                        label = { Text("${opt}ms") }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // Descripción del modo seleccionado
                        Text(
                            text = if (selectedMode == "fast") {
                                "🚀 Análisis rápido: Procesa máximo $maxFrames frames distribuidos uniformemente. Ideal para vista previa."
                            } else {
                                "🔍 Análisis completo: Procesa cada ${intervalMs}ms del video. Más preciso pero más lento."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(16.dp))

                        // Botón para iniciar análisis
                        Button(
                            onClick = {
                                if (selectedMode == "fast") {
                                    vm.analyzeVideoFast(videoUri, context, maxFrames)
                                } else {
                                    vm.analyzeVideoOptimized(videoUri, context, intervalMs)
                                }
                            },
                            enabled = !vm.isProcessing.value,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (vm.isProcessing.value) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Procesando...")
                            } else {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Iniciar Análisis")
                            }
                        }
                    }
                }
            }

            // Progreso del análisis
            if (vm.isProcessing.value || vm.totalFrames.value > 0) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "Progreso del Análisis",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(8.dp))
                            val progress = if (vm.totalFrames.value > 0) {
                                vm.framesProcessed.value / vm.totalFrames.value.toFloat()
                            } else 0f
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp),
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Frames: ${vm.framesProcessed.value} / ${vm.totalFrames.value}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "${(progress * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Mostrar resultados solo cuando no está procesando Y hay datos
            if (!vm.isProcessing.value && vm.labValues.isNotEmpty()) {
                item {
                    // Selector de métrica
                    ExposedDropdownMenuBox(
                        expanded = expanded,
                        onExpandedChange = { expanded = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        OutlinedTextField(
                            readOnly = true,
                            value = selectedMetric,
                            onValueChange = {},
                            label = { Text("Métrica a visualizar") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false }
                        ) {
                            metrics.forEach { (name, _) ->
                                DropdownMenuItem(
                                    text = { Text(name) },
                                    onClick = {
                                        selectedMetric = name
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                item {
                    // Tabla de datos
                    val data = metrics.first { it.first == selectedMetric }.second
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        Column {
                            // Encabezado de la tabla
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text( "Frame", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text("Valor", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            }
                            HorizontalDivider()
                            // Lista de datos
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 16.dp)
                            ) {
                                itemsIndexed(data) { index, value ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("$index", modifier = Modifier.weight(1f))
                                        Text(String.format("%.2f", value), modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                // Botones de acción al final
                item {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Botón de resultados solo si hay datos y no está procesando
                        val dataToShare = metrics.first { it.first == selectedMetric }.second
                        Button(
                            onClick = {
                                val intent =
                                    Intent(context, VideoResultsActivity::class.java).apply {
                                        putExtra("results", dataToShare.toFloatArray())
                                        putExtra("metric_name", selectedMetric)
                                        putExtra("analysis_mode", selectedMode)
                                    }
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.ShowChart, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Ver Gráficos")
                        }

                        // Botón para guardar resultados en la base de datos
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    try {
                                        databaseSaver.saveVideoResultsToDatabase(
                                            videoUri = videoUri,
                                            context = context,
                                            analysisMode = selectedMode,
                                            labValues = vm.labValues,
                                            xyzValues = vm.xyzValues,
                                            vValues = vm.vValues,
                                            redAvgValues = vm.redAvgValues
                                        )

                                        // Mostrar mensaje de éxito
                                        snackbarHostState.showSnackbar(
                                            message = "✅ Resultados guardados correctamente en la base de datos",
                                            duration = androidx.compose.material3.SnackbarDuration.Long
                                        )

                                        Log.d("VideoAnalysis", "Resultados guardados exitosamente.")
                                    } catch (e: Exception) {
                                        // Mostrar mensaje de error
                                        val result = snackbarHostState.showSnackbar(
                                            message = "❌ Error al guardar: ${e.message}",
                                            actionLabel = "Reintentar",
                                            duration = androidx.compose.material3.SnackbarDuration.Long
                                        )

                                        // Si el usuario presiona "Reintentar"
                                        if (result == SnackbarResult.ActionPerformed) {
                                            // Reintentar el guardado
                                            try {
                                                databaseSaver.saveVideoResultsToDatabase(
                                                    videoUri = videoUri,
                                                    context = context,
                                                    analysisMode = selectedMode,
                                                    labValues = vm.labValues,
                                                    xyzValues = vm.xyzValues,
                                                    vValues = vm.vValues,
                                                    redAvgValues = vm.redAvgValues
                                                )
                                                snackbarHostState.showSnackbar(
                                                    message = "✅ Resultados guardados correctamente",
                                                    duration = androidx.compose.material3.SnackbarDuration.Short
                                                )
                                            } catch (retryException: Exception) {
                                                snackbarHostState.showSnackbar(
                                                    message = "❌ Error persistente: ${retryException.message}",
                                                    duration = androidx.compose.material3.SnackbarDuration.Short
                                                )
                                            }
                                        }

                                        Log.e(
                                            "VideoAnalysis",
                                            "Error al guardar resultados: ${e.message}"
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Guardar Resultados en BD")
                        }
                    }
                }
            }
        }
    }
}