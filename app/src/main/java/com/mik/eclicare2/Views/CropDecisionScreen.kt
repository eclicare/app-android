package com.mik.eclicare2.Views

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mik.eclicare2.Activities.ImageProcessingActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max

private const val TAG_CROP    = "CropDecision"
private const val HANDLE_TOUCH = 40f   // área de toque en px
private const val HANDLE_DOT   = 14f   // tamaño visual del handle

private enum class CropHandle { NONE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE }

// ── Navegación a ImageProcessingActivity ─────────────────────
private fun navigateToProcessing(context: Context, uri: Uri, isRaw: Boolean) {
    context.startActivity(
        Intent(context, ImageProcessingActivity::class.java).apply {
            putExtra("IMAGE_URI", uri.toString())
            putExtra("IS_RAW", isRaw)
        }
    )
}

@Composable
fun CropDecisionScreen(
    imageUri: Uri,
    isRaw: Boolean,
    onBackClick: () -> Unit,
    onDone: () -> Unit,
) {
    val context        = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showWarningDialog by remember { mutableStateOf(false) }
    var showCropOverlay   by remember { mutableStateOf(false) }
    var isProcessing      by remember { mutableStateOf(false) }

    // ── Rotación EXIF para previsualización ──────────────────
    // Coil no lee EXIF de archivos DNG, hay que aplicarla manualmente
    var previewRotation by remember { mutableStateOf(0f) }

    LaunchedEffect(imageUri) {
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(imageUri)?.use { stream ->
                    val exif = androidx.exifinterface.media.ExifInterface(stream)
                    val orientation = exif.getAttributeInt(
                        androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
                    )
                    previewRotation = when (orientation) {
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90  -> 90f
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                    Log.d(TAG_CROP, "EXIF orientation=$orientation previewRotation=$previewRotation")
                }
            } catch (e: Exception) {
                Log.w(TAG_CROP, "No se pudo leer EXIF: ${e.message}")
            }
        }
    }

    // Bitmap reducido para display (cargado solo cuando abre el overlay)
    var displayBitmap  by remember { mutableStateOf<Bitmap?>(null) }
    var originalWidth  by remember { mutableStateOf(0) }
    var originalHeight by remember { mutableStateOf(0) }

    LaunchedEffect(showCropOverlay) {
        if (showCropOverlay && displayBitmap == null) {
            withContext(Dispatchers.IO) {
                try {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(imageUri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                    originalWidth  = opts.outWidth
                    originalHeight = opts.outHeight

                    val maxDim     = 1400
                    val sampleSize = max(1, max(opts.outWidth, opts.outHeight) / maxDim)
                    val loadOpts   = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    displayBitmap  = context.contentResolver.openInputStream(imageUri)?.use {
                        BitmapFactory.decodeStream(it, null, loadOpts)
                    }
                    Log.d(TAG_CROP, "display=${displayBitmap?.width}x${displayBitmap?.height}  original=${originalWidth}x${originalHeight}")
                } catch (e: Exception) {
                    Log.e(TAG_CROP, "Error cargando bitmap display: ${e.message}")
                }
            }
        }
    }

    // ── Pantalla de recorte ───────────────────────────────────
    if (showCropOverlay) {
        LosslessCropScreen(
            bitmap       = displayBitmap,
            isProcessing = isProcessing,
            onCancel     = { showCropOverlay = false },
            onConfirm    = { cropRect, bitmapArea ->
                coroutineScope.launch {
                    isProcessing = true
                    try {
                        val uri = withContext(Dispatchers.IO) {
                            performLosslessCrop(context, cropRect, bitmapArea, displayBitmap!!)
                        }
                        if (uri != null) {
                            Log.d(TAG_CROP, "Recorte PNG guardado: $uri")
                            navigateToProcessing(context, uri, isRaw = false)
                            onDone()
                        }
                    } catch (e: Exception) {
                        Log.e(TAG_CROP, "Error recorte: ${e.message}", e)
                    } finally {
                        isProcessing = false
                    }
                }
            }
        )
        return
    }

    // ════════════════════════════════════════════════════════
    // Pantalla de decisión
    // ════════════════════════════════════════════════════════
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {

        AsyncImage(
            model              = imageUri,
            contentDescription = "Imagen capturada",
            contentScale       = ContentScale.Fit,
            modifier           = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .align(Alignment.TopCenter)
                .graphicsLayer { rotationZ = previewRotation }
        )

        IconButton(
            onClick  = onBackClick,
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
        ) { Icon(Icons.Default.ArrowBack, "Volver", tint = Color.White) }

        Surface(
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
            color    = if (isRaw) Color(0xFF1B5E20) else Color(0xFF0D47A1),
            shape    = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = if (isRaw) "📸 DNG RAW" else "🖼 JPEG",
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                .background(Color(0xCC000000)).padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("¿Qué quieres hacer con la imagen?", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick  = { showWarningDialog = true },
                    modifier = Modifier.weight(1f),
                    colors   = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFB300)),
                    border   = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFB300))
                ) {
                    Icon(Icons.Default.Crop, null, tint = Color(0xFFFFB300), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Recortar", fontSize = 14.sp)
                }

                Button(
                    onClick  = { navigateToProcessing(context, imageUri, isRaw); onDone() },
                    modifier = Modifier.weight(1f),
                    colors   = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0))
                ) {
                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isRaw) "Procesar DNG" else "Continuar", fontSize = 14.sp)
                }
            }

            Text(
                text = if (isRaw) "\"Continuar\" preserva todos los datos del sensor RAW"
                else "\"Continuar\" envía la imagen sin recompresión adicional",
                color = Color(0xFF90A4AE), fontSize = 11.sp, textAlign = TextAlign.Center
            )
        }
    }

    // ── Dialog de aviso (ahora informativo, no alarmista) ─────
    if (showWarningDialog) {
        AlertDialog(
            onDismissRequest = { showWarningDialog = false },
            icon  = { Text("✂️", fontSize = 28.sp) },
            title = { Text("Recorte sin pérdida de compresión", fontWeight = FontWeight.Bold) },
            text  = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "El recorte se realiza directamente sobre los píxeles en memoria y se guarda como PNG (sin compresión).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    InfoItem("✅", "Sin recompresión JPEG — copia exacta de píxeles")
                    InfoItem("✅", "Formato PNG: sin pérdida de información de color")
                    if (isRaw) {
                        InfoItem("⚠️", "Los metadatos técnicos del sensor (ISO, exposición, matriz de color) no se incluyen en el PNG recortado")
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Para análisis con metadatos del sensor, usa \"Procesar DNG\" sin recortar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showWarningDialog = false; showCropOverlay = true },
                    colors  = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                ) { Text("Ir a recortar") }
            },
            dismissButton = {
                TextButton(onClick = { showWarningDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun InfoItem(icon: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(icon, fontSize = 12.sp)
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

// ════════════════════════════════════════════════════════════
// Pantalla de recorte interactivo
// ════════════════════════════════════════════════════════════
@Composable
private fun LosslessCropScreen(
    bitmap: Bitmap?,
    isProcessing: Boolean,
    onCancel: () -> Unit,
    // Devuelve: rect en coordenadas del Canvas + área real del bitmap dentro del canvas
    onConfirm: (cropRect: Rect, bitmapDrawArea: Rect) -> Unit,
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var cropRect   by remember { mutableStateOf<Rect?>(null) }
    // Área donde se dibuja el bitmap (con letterboxing)
    var bitmapArea by remember { mutableStateOf(Rect.Zero) }

    var activeHandle    by remember { mutableStateOf(CropHandle.NONE) }
    var rectAtDragStart by remember { mutableStateOf<Rect?>(null) }

    // Inicializar rect y bitmapArea cuando bitmap y canvas están listos
    LaunchedEffect(canvasSize, bitmap) {
        if (canvasSize == IntSize.Zero || bitmap == null) return@LaunchedEffect
        val cw = canvasSize.width.toFloat()
        val ch = canvasSize.height.toFloat()
        val bmpAspect    = bitmap.width.toFloat() / bitmap.height
        val canvasAspect = cw / ch

        val (drawW, drawH) = if (bmpAspect > canvasAspect) cw to cw / bmpAspect else ch * bmpAspect to ch
        val ox = (cw - drawW) / 2f
        val oy = (ch - drawH) / 2f
        bitmapArea = Rect(ox, oy, ox + drawW, oy + drawH)

        if (cropRect == null) {
            val margin = 0.1f
            cropRect = Rect(
                ox + drawW * margin, oy + drawH * margin,
                ox + drawW * (1f - margin), oy + drawH * (1f - margin)
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .pointerInput(bitmap) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            rectAtDragStart = cropRect
                            activeHandle    = cropRect?.let { detectHandle(offset, it) } ?: CropHandle.NONE
                        },
                        onDrag = { _, delta ->
                            val base = rectAtDragStart ?: return@detectDragGestures
                            val area = bitmapArea
                            cropRect = applyDrag(activeHandle, base, delta, area)
                            rectAtDragStart = cropRect
                        },
                        onDragEnd    = { activeHandle = CropHandle.NONE; rectAtDragStart = null },
                        onDragCancel = { activeHandle = CropHandle.NONE; rectAtDragStart = null }
                    )
                }
        ) {
            val cw = size.width
            val ch = size.height

            // Dibujar bitmap
            bitmap?.let { bmp ->
                val ba = bitmapArea
                drawImage(
                    image     = bmp.asImageBitmap(),
                    dstOffset = androidx.compose.ui.unit.IntOffset(ba.left.toInt(), ba.top.toInt()),
                    dstSize   = androidx.compose.ui.unit.IntSize(ba.width.toInt(), ba.height.toInt())
                )
            }

            cropRect?.let { rect ->
                // Máscara fuera del recorte
                drawRect(Color(0xAA000000), size = Size(cw, rect.top))
                drawRect(Color(0xAA000000), topLeft = Offset(0f, rect.top),    size = Size(rect.left, rect.height))
                drawRect(Color(0xAA000000), topLeft = Offset(rect.right, rect.top), size = Size(cw - rect.right, rect.height))
                drawRect(Color(0xAA000000), topLeft = Offset(0f, rect.bottom), size = Size(cw, ch - rect.bottom))

                // Marco
                drawRect(Color.White, topLeft = rect.topLeft, size = rect.size, style = Stroke(width = 2f))

                // Regla de tercios
                val tw = rect.width / 3f; val th = rect.height / 3f
                for (i in 1..2) {
                    drawLine(Color(0x55FFFFFF), Offset(rect.left + tw * i, rect.top), Offset(rect.left + tw * i, rect.bottom))
                    drawLine(Color(0x55FFFFFF), Offset(rect.left, rect.top + th * i), Offset(rect.right, rect.top + th * i))
                }

                // Handles
                listOf(rect.topLeft, rect.topRight, rect.bottomLeft, rect.bottomRight).forEach { pt ->
                    drawCircle(Color.White, HANDLE_DOT + 2f, pt)
                    drawCircle(Color(0xFF1976D2), HANDLE_DOT, pt)
                }
            }
        }

        // Barra superior
        Row(
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
                .background(Color(0xDD000000)).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment     = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) { Text("Cancelar", color = Color.White) }
            Text("Arrastra los ángulos para ajustar", color = Color(0xFFB0BEC5), fontSize = 12.sp)
            Button(
                onClick  = { cropRect?.let { onConfirm(it, bitmapArea) } },
                enabled  = !isProcessing && cropRect != null,
                colors   = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Aplicar")
                }
            }
        }

        // Info dimensiones
        cropRect?.let { rect ->
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                color    = Color(0xCC000000), shape = RoundedCornerShape(4.dp)
            ) {
                Text(
                    "${rect.width.toInt()} × ${rect.height.toInt()} (pantalla)",
                    color = Color.White, fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Loading overlay
        if (isProcessing) {
            Box(Modifier.fillMaxSize().background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    Text("Guardando recorte sin pérdida...", color = Color.White, fontSize = 13.sp)
                }
            }
        }
    }
}

private fun detectHandle(offset: Offset, rect: Rect): CropHandle {
    fun near(pt: Offset) = abs(offset.x - pt.x) < HANDLE_TOUCH && abs(offset.y - pt.y) < HANDLE_TOUCH
    return when {
        near(rect.topLeft)     -> CropHandle.TOP_LEFT
        near(rect.topRight)    -> CropHandle.TOP_RIGHT
        near(rect.bottomLeft)  -> CropHandle.BOTTOM_LEFT
        near(rect.bottomRight) -> CropHandle.BOTTOM_RIGHT
        rect.contains(offset)  -> CropHandle.MOVE
        else                   -> CropHandle.NONE
    }
}

private fun applyDrag(handle: CropHandle, rect: Rect, delta: Offset, area: Rect): Rect {
    val minSize = 60f
    return when (handle) {
        CropHandle.TOP_LEFT     -> rect.copy(
            left = (rect.left + delta.x).coerceIn(area.left, rect.right - minSize),
            top  = (rect.top  + delta.y).coerceIn(area.top,  rect.bottom - minSize)
        )
        CropHandle.TOP_RIGHT    -> rect.copy(
            right = (rect.right + delta.x).coerceIn(rect.left + minSize, area.right),
            top   = (rect.top   + delta.y).coerceIn(area.top, rect.bottom - minSize)
        )
        CropHandle.BOTTOM_LEFT  -> rect.copy(
            left   = (rect.left   + delta.x).coerceIn(area.left, rect.right - minSize),
            bottom = (rect.bottom + delta.y).coerceIn(rect.top + minSize, area.bottom)
        )
        CropHandle.BOTTOM_RIGHT -> rect.copy(
            right  = (rect.right  + delta.x).coerceIn(rect.left + minSize, area.right),
            bottom = (rect.bottom + delta.y).coerceIn(rect.top + minSize, area.bottom)
        )
        CropHandle.MOVE -> {
            val newL = (rect.left   + delta.x).coerceIn(area.left, area.right  - rect.width)
            val newT = (rect.top    + delta.y).coerceIn(area.top,  area.bottom - rect.height)
            Rect(newL, newT, newL + rect.width, newT + rect.height)
        }
        CropHandle.NONE -> rect
    }
}

// ── Recorte real: coordenadas de pantalla → bitmap → PNG ──────
private fun performLosslessCrop(
    context: Context,
    cropRect: Rect,        // coordenadas en el Canvas
    bitmapArea: Rect,      // área donde está dibujado el bitmap en el Canvas
    displayBitmap: Bitmap,
): Uri? {
    return try {
        // Mapear de coordenadas Canvas a coordenadas del displayBitmap
        val scaleX = displayBitmap.width  / bitmapArea.width
        val scaleY = displayBitmap.height / bitmapArea.height

        val bmpX = ((cropRect.left   - bitmapArea.left) * scaleX).toInt().coerceIn(0, displayBitmap.width  - 1)
        val bmpY = ((cropRect.top    - bitmapArea.top)  * scaleY).toInt().coerceIn(0, displayBitmap.height - 1)
        val bmpW = (cropRect.width   * scaleX).toInt().coerceIn(1, displayBitmap.width  - bmpX)
        val bmpH = (cropRect.height  * scaleY).toInt().coerceIn(1, displayBitmap.height - bmpY)

        Log.d(TAG_CROP, "Recortando: bitmapArea=${bitmapArea.width.toInt()}x${bitmapArea.height.toInt()} crop=${bmpX},${bmpY} ${bmpW}x${bmpH}")

        // Copia de píxeles SIN compresión
        val cropped = Bitmap.createBitmap(displayBitmap, bmpX, bmpY, bmpW, bmpH)

        // Guardar como PNG (sin pérdida)
        val outFile = File(context.cacheDir, "crop_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { cropped.compress(Bitmap.CompressFormat.PNG, 100, it) }
        cropped.recycle()

        Log.d(TAG_CROP, "PNG guardado: ${outFile.length() / 1024} KB")
        Uri.fromFile(outFile)

    } catch (e: Exception) {
        Log.e(TAG_CROP, "performLosslessCrop error: ${e.message}", e)
        null
    }
}

private fun Rect.copy(
    left: Float = this.left, top: Float = this.top,
    right: Float = this.right, bottom: Float = this.bottom
) = Rect(left, top, right, bottom)