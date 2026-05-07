package com.mik.eclicare2.viewmodels

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mik.eclicare2.Utils.ImageUtils
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.math.min

class VideoProcessingViewModel : ViewModel() {

    // Métricas por frame
    val labValues = mutableStateListOf<Float>()
    val xyzValues = mutableStateListOf<Float>()
    val vValues = mutableStateListOf<Float>()
    val redAvgValues = mutableStateListOf<Float>()

    // Progreso
    var totalFrames = mutableStateOf(0)
        private set
    var framesProcessed = mutableStateOf(0)
        private set
    var isProcessing = mutableStateOf(false)
        private set

    // Job para cancelar procesamiento
    private var processingJob: Job? = null

    // Configuración de optimización
    private val MAX_BITMAP_SIZE = 512 // Redimensionar frames grandes
    private val BATCH_SIZE = 10 // Procesar en lotes
    private val MAX_CONCURRENT_FRAMES = 4 // Frames concurrentes

    /**
     * Estructura para datos de frame procesado
     */
    data class FrameMetrics(
        val lab: Float,
        val xyz: Float,
        val v: Float,
        val redAvg: Float
    )

    /**
     * Procesa un bitmap optimizado - calcula todas las métricas de una vez
     */
    private fun processBitmapFrameOptimized(bitmap: Bitmap): FrameMetrics {
        // Redimensionar si es muy grande
        val processedBitmap = if (bitmap.width > MAX_BITMAP_SIZE || bitmap.height > MAX_BITMAP_SIZE) {
            val scale = MAX_BITMAP_SIZE.toFloat() / maxOf(bitmap.width, bitmap.height)
            val newWidth = (bitmap.width * scale).toInt()
            val newHeight = (bitmap.height * scale).toInt()
            Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, false)
        } else {
            bitmap
        }

        try {
            // Procesar una sola vez accediendo a los píxeles
            return processPixelsOnce(processedBitmap)
        } finally {
            // Limpiar memoria si creamos bitmap redimensionado
            if (processedBitmap != bitmap) {
                processedBitmap.recycle()
            }
        }
    }

    /**
     * Procesa todos los píxeles de una vez para todas las métricas
     */
    private fun processPixelsOnce(bitmap: Bitmap): FrameMetrics {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        var labSum = 0f
        var xyzSum = 0f
        var vSum = 0f
        var redSum = 0f
        val totalPixels = pixels.size

        for (pixel in pixels) {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF

            // Cálculos optimizados inline
            redSum += r

            // HSV V component (simplified)
            vSum += maxOf(r, g, b)

            // LAB L component (simplified)
            val gray = (0.299 * r + 0.587 * g + 0.114 * b).toFloat()
            labSum += gray

            // XYZ Y component (simplified)
            xyzSum += gray
        }

        return FrameMetrics(
            lab = (labSum / totalPixels) / 255f * 100f,
            xyz = (xyzSum / totalPixels) / 255f * 100f,
            v = (vSum / totalPixels) / 255f * 100f,
            redAvg = redSum / totalPixels
        )
    }

    /**
     * Versión optimizada del análisis de video
     */
    fun analyzeVideoOptimized(uri: Uri, context: Context, intervalMs: Long = 500L) {
        // Cancelar procesamiento anterior
        processingJob?.cancel()

        processingJob = viewModelScope.launch(Dispatchers.IO) {
            isProcessing.value = true

            try {
                // Limpiar datos anteriores
                clearMetrics()
                framesProcessed.value = 0

                // Configurar extractor
                val retriever = MediaMetadataRetriever().apply {
                    setDataSource(context, uri)
                }

                val durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L

                if (durationMs == 0L) return@launch

                // Calcular timestamps de frames a extraer
                val timestamps = generateTimestamps(durationMs, intervalMs)
                totalFrames.value = timestamps.size

                // Procesar en lotes concurrentes
                processFramesInBatches(retriever, timestamps)

                retriever.release()

            } catch (e: CancellationException) {
                // Procesamiento cancelado
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                isProcessing.value = false
            }
        }
    }

    /**
     * Genera lista de timestamps optimizada
     */
    private fun generateTimestamps(durationMs: Long, intervalMs: Long): List<Long> {
        val timestamps = mutableListOf<Long>()
        var timeMs = 0L
        while (timeMs < durationMs) {
            timestamps.add(timeMs)
            timeMs += intervalMs
        }
        return timestamps
    }

    /**
     * Procesa frames en lotes concurrentes
     */
    private suspend fun processFramesInBatches(
        retriever: MediaMetadataRetriever,
        timestamps: List<Long>
    ) = coroutineScope {
        val results = mutableListOf<FrameMetrics>()

        // Procesar en chunks para evitar sobrecarga de memoria
        timestamps.chunked(BATCH_SIZE).forEach { batch ->
            // Procesar lote de manera concurrente
            val batchResults = batch.map { timestamp ->
                async(Dispatchers.IO) {
                    try {
                        val bitmap = retriever.getFrameAtTime(
                            timestamp * 1_000, // ms a microsegundos
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        )

                        bitmap?.let { bmp ->
                            val metrics = processBitmapFrameOptimized(bmp)
                            bmp.recycle() // Liberar memoria inmediatamente
                            metrics
                        }
                    } catch (e: Exception) {
                        null
                    }
                }
            }.awaitAll()

            // Agregar resultados válidos
            batchResults.filterNotNull().forEach { metrics ->
                results.add(metrics)
            }

            // Actualizar progreso y UI cada lote (no cada frame)
            withContext(Dispatchers.Main) {
                framesProcessed.value = results.size

                // Agregar métricas a las listas
                results.takeLast(batchResults.filterNotNull().size).forEach { metrics ->
                    labValues.add(metrics.lab)
                    xyzValues.add(metrics.xyz)
                    vValues.add(metrics.v)
                    redAvgValues.add(metrics.redAvg)
                }
            }

            // Limpiar resultados procesados para liberar memoria
            results.clear()

            // Verificar cancelación
            ensureActive()
        }
    }

    /**
     * Versión más rápida para análisis en tiempo real
     */
    fun analyzeVideoFast(uri: Uri, context: Context, maxFrames: Int = 50) {
        processingJob?.cancel()

        processingJob = viewModelScope.launch(Dispatchers.IO) {
            isProcessing.value = true

            try {
                clearMetrics()

                val retriever = MediaMetadataRetriever().apply {
                    setDataSource(context, uri)
                }

                val durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L

                // Calcular intervalo basado en duración total y máximo de frames
                val intervalMs = maxOf(durationMs / maxFrames, 100L) // Mínimo 100ms entre frames
                val timestamps = generateTimestamps(durationMs, intervalMs)

                totalFrames.value = min(timestamps.size, maxFrames)

                // Procesar con mayor concurrencia para análisis rápido
                processFramesFast(retriever, timestamps.take(maxFrames))

                retriever.release()

            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                isProcessing.value = false
            }
        }
    }

    /**
     * Procesamiento rápido con mayor concurrencia
     */
    private suspend fun processFramesFast(
        retriever: MediaMetadataRetriever,
        timestamps: List<Long>
    ) = coroutineScope {
        // Usar semáforo para controlar concurrencia
        val semaphore = Semaphore(MAX_CONCURRENT_FRAMES)

        val results = timestamps.mapIndexed { index, timestamp ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    try {
                        val bitmap = retriever.getFrameAtTime(
                            timestamp * 1_000,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        )

                        bitmap?.let { bmp ->
                            val metrics = processBitmapFrameOptimized(bmp)
                            bmp.recycle()

                            // Actualizar progreso inmediatamente para análisis rápido
                            withContext(Dispatchers.Main) {
                                framesProcessed.value = index + 1
                            }

                            metrics
                        }
                    } catch (e: Exception) {
                        null
                    }
                }
            }
        }.awaitAll()

        // Agregar resultados finales
        withContext(Dispatchers.Main) {
            results.filterNotNull().forEach { metrics ->
                labValues.add(metrics.lab)
                xyzValues.add(metrics.xyz)
                vValues.add(metrics.v)
                redAvgValues.add(metrics.redAvg)
            }
        }
    }

    private fun clearMetrics() {
        labValues.clear()
        xyzValues.clear()
        vValues.clear()
        redAvgValues.clear()
    }

    fun cancelProcessing() {
        processingJob?.cancel()
        isProcessing.value = false
    }

    override fun onCleared() {
        super.onCleared()
        cancelProcessing()
    }
}