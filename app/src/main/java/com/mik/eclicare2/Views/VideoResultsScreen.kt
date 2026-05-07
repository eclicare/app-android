package com.mik.eclicare2.Views

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.Description
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.mik.eclicare2.Activities.MainActivity

class VideoResultsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoResultsScreen(
    results: List<Float>,
    metricName: String,
    analysisMode: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Resultados de Análisis", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "$metricName - $analysisMode",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Atrás")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        context.startActivity(Intent(context, MainActivity::class.java))
                    }) {
                        Icon(Icons.Filled.Home, contentDescription = "Inicio")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            // Estadísticas resumidas
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        "Estadísticas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(8.dp))

                    if (results.isNotEmpty()) {
                        val min = results.minOrNull() ?: 0f
                        val max = results.maxOrNull() ?: 0f
                        val avg = results.average().toFloat()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatCard("Mínimo", String.format("%.2f", min))
                            StatCard("Máximo", String.format("%.2f", max))
                            StatCard("Promedio", String.format("%.2f", avg))
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                "Gráfico temporal:",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))

            // Gráfico de líneas
            AndroidView(
                factory = { ctx -> LineChart(ctx) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
            ) { chart ->
                if (results.isNotEmpty()) {
                    val entries = results.mapIndexed { index, value ->
                        Entry(index.toFloat(), value)
                    }
                    val dataSet = LineDataSet(entries, metricName).apply {
                        lineWidth = 2f
                        circleRadius = 3f
                        setDrawValues(false)
                        color = android.graphics.Color.BLUE
                        setCircleColor(android.graphics.Color.BLUE)
                    }
                    chart.data = LineData(dataSet)
                    chart.description = Description().apply { text = "" }
                    chart.invalidate()
                }
            }

            Spacer(Modifier.height(16.dp))

            // Lista detallada
            Text(
                "Valores detallados:",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))

            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(results) { index, value ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Frame ${index + 1}")
                            Text(
                                String.format("%.3f", value),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}