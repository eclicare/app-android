package com.mik.eclicare2.Utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.InputStream
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import kotlin.random.Random

object ImageUtils {

    // Variables para almacenar la configuración del área de selección
    private var selectionRadius: Float = 100f
    private var useAreaSelection: Boolean = true

    /**
     * Carga un bitmap desde URI y asegura que sea mutable y en ARGB_8888 para acceso a píxeles.
     */
    fun loadBitmapFromUri(uri: Uri, context: Context): Bitmap? {
        try {
            val originalBitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, source ->
                    // Esto es crucial: le indicamos a ImageDecoder que queremos un bitmap mutable
                    decoder.isMutableRequired = true
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            }

            if (originalBitmap == null) {
                Log.e("ImageUtils", "Bitmap nulo después de cargar desde URI.")
                return null
            }

            // Si el bitmap no es ARGB_8888 o no es mutable, creamos una copia compatible
            if (originalBitmap.config != Bitmap.Config.ARGB_8888 || !originalBitmap.isMutable) {
                Log.d("ImageUtils", "Bitmap original no es ARGB_8888 o no es mutable. Creando copia compatible.")
                val compatibleBitmap = originalBitmap.copy(Bitmap.Config.ARGB_8888, true)
                // Es una buena práctica reciclar el bitmap original si ya no se va a usar
                if (originalBitmap != compatibleBitmap) { // Para evitar reciclar si ya era el mismo
                    originalBitmap.recycle()
                }
                return compatibleBitmap
            } else {
                Log.d("ImageUtils", "Bitmap ya es ARGB_8888 y mutable.")
                return originalBitmap
            }
        } catch (e: Exception) {
            Log.e("ImageUtils", "Error cargando y procesando bitmap desde URI: ${e.message}", e)
            return null
        }
    }

    /**
     * Calcula el porcentaje promedio de luminancia (Y) usando el espacio CIE XYZ.
     * Se convierte cada píxel a linear RGB, se aplica la transformación a XYZ y se extrae Y.
     * Se asume que Y está en el rango [0,1] y se escala a porcentaje.
     */
    fun percentageLuminanceXYZ(bitmap: Bitmap): Float {
        // Añadir una comprobación de mutabilidad para evitar crashes si el bitmap no fue preparado
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en percentageLuminanceXYZ. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en percentageLuminanceXYZ")
        }
        val width = bitmap.width
        val height = bitmap.height
        var sumY = 0.0
        val totalPixels = width * height

        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel) / 255.0
                val g = Color.green(pixel) / 255.0
                val b = Color.blue(pixel) / 255.0
                // Conversión a linear RGB
                val rLin = if (r <= 0.04045) r / 12.92 else ((r + 0.055) / 1.055).pow(2.4)
                val gLin = if (g <= 0.04045) g / 12.92 else ((g + 0.055) / 1.055).pow(2.4)
                val bLin = if (b <= 0.04045) b / 12.92 else ((b + 0.055) / 1.055).pow(2.4)
                // Conversión a XYZ (usando coeficientes aproximados de Rec. 709)
                val Y = 0.2126 * rLin + 0.7152 * gLin + 0.0722 * bLin
                sumY += Y
            }
        }
        val avgY = sumY / totalPixels
        return (avgY * 100).toFloat()  // Se devuelve en porcentaje (0 a 100)
    }

    /**
     * Calcula el porcentaje promedio de luminosidad (L*) usando el espacio CIE L*ab.
     * Se convierte cada píxel de sRGB a linear RGB, luego a XYZ y finalmente a Lab.
     * Se extrae L* (que varía entre 0 y 100) y se promedia.
     */
    fun percentageLightnessLab(bitmap: Bitmap): Float {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en percentageLightnessLab. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en percentageLightnessLab")
        }
        val width = bitmap.width
        val height = bitmap.height
        var sumL = 0.0
        val totalPixels = width * height

        // Valores de blanco de referencia D65 (normalizados)
        val Xn = 0.95047
        val Yn = 1.0
        // val Zn = 1.08883  // No es necesario para calcular L*

        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel) / 255.0
                val g = Color.green(pixel) / 255.0
                val b = Color.blue(pixel) / 255.0
                // Conversión a linear RGB
                val rLin = if (r <= 0.04045) r / 12.92 else ((r + 0.055) / 1.055).pow(2.4)
                val gLin = if (g <= 0.04045) g / 12.92 else ((g + 0.055) / 1.055).pow(2.4)
                val bLin = if (b <= 0.04045) b / 12.92 else ((b + 0.055) / 1.055).pow(2.4)
                // Conversión a XYZ
                val X = 0.4124564 * rLin + 0.3575761 * gLin + 0.1804375 * bLin
                val Y = 0.2126729 * rLin + 0.7151522 * gLin + 0.0721750 * bLin
                // Conversión de Y a L* según la fórmula de CIE Lab:
                // L* = 116 * f(Y/Yn) - 16, donde f(t) = t^(1/3) para t > 0.008856, o f(t) = 7.787*t + 16/116 en caso contrario
                fun f(t: Double): Double = if (t > 0.008856) cbrt(t) else (7.787 * t) + (16.0 / 116.0)
                val fY = f(Y / Yn)
                val L = 116 * fY - 16
                sumL += L
            }
        }
        val avgL = sumL / totalPixels
        return avgL.toFloat()  // L* ya está en el rango 0-100
    }

    /**
     * Convierte a HSV y cuenta cuántos píxeles están dentro de un rango.
     * Ejemplo: rango rojo (hMin=0, hMax=10, sMin=100, sMax=255, vMin=100, vMax=255)
     */
    fun countPixelsInHsvRange(bitmap: Bitmap, hMin: Float, hMax: Float,
                              sMin: Float, sMax: Float,
                              vMin: Float, vMax: Float): Int {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en countPixelsInHsvRange. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en countPixelsInHsvRange")
        }
        var count = 0
        val width = bitmap.width
        val height = bitmap.height

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val hsv = FloatArray(3)
        for (pixel in pixels) {
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)

            Color.RGBToHSV(r, g, b, hsv)

            val h = hsv[0]  // 0..360
            val s = hsv[1] * 255f // Convertimos a 0..255, opcional
            val v = hsv[2] * 255f // Convertimos a 0..255, opcional

            if (h in hMin..hMax && s in sMin..sMax && v in vMin..vMax) {
                count++
            }
        }
        return count
    }

    fun percentageValueHSV(bitmap: Bitmap): Float {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en percentageValueHSV. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en percentageValueHSV")
        }
        val width = bitmap.width
        val height = bitmap.height
        val totalPixels = width * height
        if (totalPixels == 0) return 0f

        var sumV = 0f
        val hsv = FloatArray(3)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                // Extraer R, G y B del píxel
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                // Convertir de RGB a HSV. La función coloca el resultado en el arreglo hsv:
                // hsv[0] = matiz, hsv[1] = saturación, hsv[2] = valor (brillo)
                Color.RGBToHSV(r, g, b, hsv)
                sumV += hsv[2]  // El valor (V) está entre 0 y 1
            }
        }
        val avgV = sumV / totalPixels
        return avgV * 100f  // Convertir a porcentaje (0 a 100)
    }

    fun averageRedChannel(bitmap: Bitmap): Float {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en averageRedChannel. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en averageRedChannel")
        }
        val width = bitmap.width
        val height = bitmap.height
        val totalPixels = width * height
        if (totalPixels == 0) return 0f

        var sumRed = 0L
        for (y in 0 until height) {
            for (x in 0 until width) {
                // Extrae el valor rojo: el canal rojo se encuentra en los bits 16-23
                val red = Color.red(bitmap.getPixel(x, y))
                sumRed += red
            }
        }
        // Devuelve el promedio, que estará en el rango 0..255
        return sumRed.toFloat() / totalPixels
    }

    fun percentageRedPixels(bitmap: Bitmap, threshold: Int = 150): Float {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en percentageRedPixels. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en percentageRedPixels")
        }
        val width = bitmap.width
        val height = bitmap.height
        val totalPixels = width * height
        if (totalPixels == 0) return 0f

        var redCount = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                // Extraer el valor del canal rojo
                val red = Color.red(pixel)
                if (red >= threshold) {
                    redCount++
                }
            }
        }
        return (redCount.toFloat() / totalPixels) * 100f
    }

    // Función mejorada para porcentaje de píxeles rojos (usando HSV para mejor precisión)
    fun percentageRedPixelsImproved(bitmap: Bitmap): Float {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en percentageRedPixelsImproved. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en percentageRedPixelsImproved")
        }
        var redPixelsCount = 0
        val hsv = FloatArray(3)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)

        for (pixel in pixels) {
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)

            Color.RGBToHSV(r, g, b, hsv) // Usamos android.graphics.Color para la conversión

            val hue = hsv[0]
            val saturation = hsv[1]
            val value = hsv[2]

            // Definimos un rango de tono (hue) para el rojo, considerando que el rojo está en ambos extremos.
            // Los rangos pueden ajustarse según la tonalidad de rojo que esperes.
            val isRedHue = (hue >= 0 && hue <= 20) || (hue >= 340 && hue <= 360)

            // Umbrales para saturación y valor (brillo) para asegurar que sea un rojo "vivo" y no grisáceo o muy oscuro.
            val isSaturated = saturation >= 0.4 // Ajusta este valor si es necesario
            val isBrightEnough = value >= 0.3 // Ajusta este valor si es necesario

            if (isRedHue && isSaturated && isBrightEnough) {
                redPixelsCount++
            }
        }
        return (redPixelsCount.toFloat() / pixels.size) * 100f
    }


    fun averageSaturationHSV(bitmap: Bitmap): Float {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en averageSaturationHSV. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en averageSaturationHSV")
        }
        val width = bitmap.width
        val height = bitmap.height
        val totalPixels = width * height
        if (totalPixels == 0) return 0f

        var sumSaturation = 0f
        val hsv = FloatArray(3)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                // Convierte el píxel de RGB a HSV
                Color.RGBToHSV(
                    Color.red(pixel),
                    Color.green(pixel),
                    Color.blue(pixel),
                    hsv
                )
                // hsv[1] es la saturación, valor entre 0 y 1
                sumSaturation += hsv[1]
            }
        }
        // Promedio de saturación en [0, 1]; multiplicamos por 100 para obtener un porcentaje.
        return (sumSaturation / totalPixels) * 100f
    }

    fun luminanceStdDev(bitmap: Bitmap): Float {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en luminanceStdDev. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en luminanceStdDev")
        }
        val width = bitmap.width
        val height = bitmap.height
        val totalPixels = width * height
        if (totalPixels == 0) return 0f

        var sumY = 0.0
        var sumYSquared = 0.0

        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel) / 255.0
                val g = Color.green(pixel) / 255.0
                val b = Color.blue(pixel) / 255.0

                // Conversión a RGB lineal
                val rLin = if (r <= 0.04045) r / 12.92 else ((r + 0.055) / 1.055).pow(2.4)
                val gLin = if (g <= 0.04045) g / 12.92 else ((g + 0.055) / 1.055).pow(2.4)
                val bLin = if (b <= 0.04045) b / 12.92 else ((b + 0.055) / 1.055).pow(2.4)

                // Conversión a luminancia (Y) usando coeficientes de Rec. 709
                val luminance = 0.2126 * rLin + 0.7152 * gLin + 0.0722 * bLin

                // AQUÍ ESTABA EL ERROR: Hay que acumular la luminancia
                sumY += luminance
                sumYSquared += luminance * luminance
            }
        }

        val meanY = sumY / totalPixels
        val variance = (sumYSquared / totalPixels) - (meanY * meanY)
        val stdDev = sqrt(variance)

        // Devuelve la desviación estándar como porcentaje (0-100)
        return (stdDev * 100).toFloat()
    }


    /**
     * Calcula el porcentaje de un color en un rango HSV.
     */
    fun percentageColorHsv(bitmap: Bitmap,
                           hMin: Float, hMax: Float,
                           sMin: Float, sMax: Float,
                           vMin: Float, vMax: Float
    ): Float {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en percentageColorHsv. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en percentageColorHsv")
        }
        val totalPixels = bitmap.width * bitmap.height
        if (totalPixels == 0) return 0f

        val count = countPixelsInHsvRange(bitmap, hMin, hMax, sMin, sMax, vMin, vMax)
        return (count.toFloat() / totalPixels) * 100f
    }

    /**
     * Extensión para capturar foto en modo 'suspend'.
     */
    suspend fun ImageCapture.takePictureSuspend(
        outputFileOptions: ImageCapture.OutputFileOptions,
        executor: Executor
    ): ImageCapture.OutputFileResults {
        return suspendCancellableCoroutine { continuation ->
            takePicture(outputFileOptions, executor, object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    if (continuation.isActive) {
                        continuation.resume(outputFileResults)
                    }
                }
                override fun onError(exception: ImageCaptureException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception)
                    }
                }
            })
        }
    }

    /**
     * Convierte un color sRGB (r, g, b) a valores Lab.
     * Devuelve un Triple(L, a, b)
     */
    fun rgbToLab(r: Int, g: Int, b: Int): Triple<Double, Double, Double> {
        // Normaliza a [0, 1]
        val sr = r / 255.0
        val sg = g / 255.0
        val sb = b / 255.0

        // Convierte sRGB a RGB lineal
        val rLin = if (sr > 0.04045) ((sr + 0.055) / 1.055).pow(2.4) else sr / 12.92
        val gLin = if (sg > 0.04045) ((sg + 0.055) / 1.055).pow(2.4) else sg / 12.92
        val bLin = if (sb > 0.04045) ((sb + 0.055) / 1.055).pow(2.4) else sb / 12.92

        // Convierte RGB lineal a XYZ (usando el observador D65 y la referencia en porcentaje)
        val X = (rLin * 0.4124564 + gLin * 0.3575761 + bLin * 0.1804375) * 100.0
        val Y = (rLin * 0.2126729 + gLin * 0.7151522 + bLin * 0.0721750) * 100.0
        val Z = (rLin * 0.0193339 + gLin * 0.1191920 + bLin * 0.9503041) * 100.0

        // Valores de referencia para D65
        val refX = 95.047
        val refY = 100.0
        val refZ = 108.883

        fun f(t: Double): Double {
            return if (t > 0.008856) t.pow(1.0 / 3.0) else (7.787 * t + 16.0 / 116.0)
        }

        val fx = f(X / refX)
        val fy = f(Y / refY)
        val fz = f(Z / refZ)

        val L = 116 * fy - 16
        val a = 500 * (fx - fy)
        val bVal = 200 * (fy - fz)

        return Triple(L, a, bVal)
    }

    /**
     * Calcula el porcentaje de píxeles de [bitmap] cuyo color (convertido a Lab) se
     * encuentre dentro de una distancia [threshold] del [selectedColor].
     *
     * @param bitmap Imagen en formato sRGB.
     * @param selectedColor Color de referencia (en Compose Color) a comparar.
     * @param threshold Umbral en el espacio Lab (por defecto 10.0).
     * @return Porcentaje de píxeles que se consideran "similares" al color seleccionado.
     */
    fun percentageColorLab(
        bitmap: Bitmap,
        selectedColor: ComposeColor,
        threshold: Double = 10.0
    ): Float {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en percentageColorLab. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en percentageColorLab")
        }
        // Convierte el color seleccionado a Lab
        val selectedR = (selectedColor.red * 255).toInt()
        val selectedG = (selectedColor.green * 255).toInt()
        val selectedB = (selectedColor.blue * 255).toInt()
        val selectedLab = rgbToLab(selectedR, selectedG, selectedB)

        var matchingCount = 0L
        val width = bitmap.width
        val height = bitmap.height
        val totalPixels = width * height

        // Itera sobre cada píxel de la imagen
        for (x in 0 until width) {
            for (y in 0 until height) {
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                val lab = rgbToLab(r, g, b)

                // Calcula la distancia Euclidiana en Lab
                val deltaL = lab.first - selectedLab.first
                val deltaA = lab.second - selectedLab.second
                val deltaB = lab.third - selectedLab.third
                val distance = sqrt(deltaL * deltaL + deltaA * deltaA + deltaB * deltaB)

                if (distance < threshold) {
                    matchingCount++
                }
            }
        }

        return (matchingCount.toFloat() / totalPixels.toFloat()) * 100f
    }

    /**
     * Calcula el RMS brightness de una imagen.
     *
     * Se recorre cada píxel, se convierte a RGB lineal, se calcula la luminancia (Y) y se
     * obtiene la raíz cuadrada del promedio de los cuadrados de Y.
     *
     * @param bitmap La imagen a procesar.
     * @return El valor RMS de la luminancia en el rango [0,1]. Multiplica por 100 si lo deseas en porcentaje.
     */
    fun rmsBrightness(bitmap: Bitmap): Float {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en rmsBrightness. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en rmsBrightness")
        }
        val width = bitmap.width
        val height = bitmap.height
        val totalPixels = width * height
        if (totalPixels == 0) return 0f

        var sumSquaredLuminance = 0.0

        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                // Extraemos los canales y normalizamos a [0,1]
                val r = Color.red(pixel) / 255.0
                val g = Color.green(pixel) / 255.0
                val b = Color.blue(pixel) / 255.0

                // Convertimos sRGB a RGB lineal
                val rLin = if (r <= 0.04045) r / 12.92 else ((r + 0.055) / 1.055).pow(2.4)
                val gLin = if (g <= 0.04045) g / 12.92 else ((g + 0.055) / 1.055).pow(2.4)
                val bLin = if (b <= 0.04045) b / 12.92 else ((b + 0.055) / 1.055).pow(2.4)

                // Calculamos la luminancia (Y) usando los coeficientes de Rec. 709
                val luminance = 0.2126 * rLin + 0.7152 * gLin + 0.0722 * bLin

                // Sumamos el cuadrado de la luminancia
                sumSquaredLuminance += luminance * luminance
            }
        }

        // Calculamos el promedio de los cuadrados y luego la raíz cuadrada
        val meanSquare = sumSquaredLuminance / totalPixels
        return sqrt(meanSquare).toFloat()
    }

    /**
     * Calcula el pico del histograma del canal rojo de un Bitmap.
     *
     * Recorre todos los píxeles de la imagen, construye un histograma (array de 256 posiciones)
     * donde cada posición corresponde a un valor de rojo (0–255) y se cuenta cuántos píxeles tienen
     * ese valor. Finalmente, devuelve un Pair donde el primer valor es la intensidad de rojo con mayor frecuencia
     * (peakIntensity) y el segundo valor es la cantidad de píxeles (peakFrequency) que tienen ese valor.
     *
     * @param bitmap La imagen a procesar.
     * @return Pair(peakIntensity, peakFrequency)
     */

    fun histogramRedPeakPercentage(bitmap: Bitmap): Float {
        val (peakIntensity, peakFrequency) = histogramRedPeak(bitmap)
        val totalPixels = bitmap.width * bitmap.height
        return (peakFrequency.toFloat() / totalPixels.toFloat()) * 100f
    }

    fun histogramRedPeak(bitmap: Bitmap): Pair<Int, Int> {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en histogramRedPeak. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en histogramRedPeak")
        }
        val width = bitmap.width
        val height = bitmap.height
        val histogram = IntArray(256) { 0 }  // Inicializa un arreglo de 256 enteros

        // Recorremos todos los píxeles para construir el histograma del canal rojo
        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)
                // Extraemos el canal rojo (los 8 bits que ocupan la posición 16 a 23)
                val red = Color.red(pixel)
                histogram[red]++
            }
        }

        // Buscamos el valor de rojo con mayor frecuencia
        var peakIntensity = 0
        var peakFrequency = 0
        for (i in histogram.indices) {
            if (histogram[i] > peakFrequency) {
                peakFrequency = histogram[i]
                peakIntensity = i
            }
        }

        return Pair(peakIntensity, peakFrequency)
    }

    /**
     * Implementación de K-means clustering para detectar colores dominantes
     * y calcular el porcentaje del color más cercano al seleccionado.
     */
    fun percentageColorKMeans(bitmap: Bitmap, selectedColor: ComposeColor, k: Int = 5): Float {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en percentageColorKMeans. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en percentageColorKMeans")
        }
        // Convertir el color seleccionado a RGB
        val targetR = (selectedColor.red * 255).toInt()
        val targetG = (selectedColor.green * 255).toInt()
        val targetB = (selectedColor.blue * 255).toInt()

        // Extraer muestra de píxeles (para optimizar rendimiento)
        val sampleSize = minOf(10000, bitmap.width * bitmap.height)
        val pixels = samplePixels(bitmap, sampleSize)

        // Aplicar K-means
        val clusters = kMeansClustering(pixels, k)

        // Encontrar el cluster más cercano al color seleccionado
        var closestCluster = clusters[0]
        var minDistance = colorDistance(closestCluster.center, Triple(targetR, targetG, targetB))

        for (cluster in clusters) {
            val distance = colorDistance(cluster.center, Triple(targetR, targetG, targetB))
            if (distance < minDistance) {
                minDistance = distance
                closestCluster = cluster
            }
        }

        // Calcular porcentaje de píxeles en el cluster más cercano
        return (closestCluster.pixels.size.toFloat() / pixels.size.toFloat()) * 100f
    }

    /**
     * Estructura para representar un cluster de colores
     */
    data class ColorCluster(
        var center: Triple<Int, Int, Int>, // RGB center
        val pixels: MutableList<Triple<Int, Int, Int>> = mutableListOf()
    )

    /**
     * Extrae una muestra aleatoria de píxeles del bitmap
     */
    private fun samplePixels(bitmap: Bitmap, sampleSize: Int): List<Triple<Int, Int, Int>> {
        if (!bitmap.isMutable) { // Aunque esta es privada, es bueno tener la comprobación
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en samplePixels")
        }
        val pixels = mutableListOf<Triple<Int, Int, Int>>()
        val width = bitmap.width
        val height = bitmap.height
        val totalPixels = width * height

        if (sampleSize >= totalPixels) {
            // Si el tamaño de muestra es mayor o igual al total, tomar todos
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val pixel = bitmap.getPixel(x, y)
                    val r = Color.red(pixel)
                    val g = Color.green(pixel)
                    val b = Color.blue(pixel)
                    pixels.add(Triple(r, g, b))
                }
            }
        } else {
            // Muestreo aleatorio uniforme
            val random = Random.Default
            val step = totalPixels / sampleSize
            var count = 0

            for (y in 0 until height) {
                for (x in 0 until width) {
                    if (count % step == 0 && pixels.size < sampleSize) {
                        val pixel = bitmap.getPixel(x, y)
                        val r = Color.red(pixel)
                        val g = Color.green(pixel)
                        val b = Color.blue(pixel)
                        pixels.add(Triple(r, g, b))
                    }
                    count++
                }
            }
        }

        return pixels
    }


    /**
     * Aplica corrección gamma inversa al bitmap.
     * Esta implementación aplica una corrección simple asumiendo gamma = 2.2 (por ejemplo).
     */
    fun applyInverseGamma(bitmap: Bitmap, gamma: Double = 2.2): Bitmap? {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en applyInverseGamma. Intenta usar loadBitmapFromUri.")
            throw IllegalStateException("Bitmap debe ser mutable para acceso a píxeles en applyInverseGamma")
        }
        val width = bitmap.width
        val height = bitmap.height
        val corrected = bitmap.config?.let { Bitmap.createBitmap(width, height, it) }
        val invGamma = 1.0 / gamma
        val lut = IntArray(256) { i ->
            (255 * ((i / 255.0).pow(invGamma))).toInt().coerceIn(0, 255)
        }
        for (x in 0 until width) {
            for (y in 0 until height) {
                val pixel = bitmap.getPixel(x, y)
                val a = Color.alpha(pixel)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                val rCorrected = lut[r]
                val gCorrected = lut[g]
                val bCorrected = lut[b]
                corrected?.setPixel(x, y, (a shl 24) or (rCorrected shl 16) or (gCorrected shl 8) or bCorrected)
            }
        }
        return corrected
    }

    /**
     * Extrae fotogramas de un vídeo en [uri], llamando a [onFrame] por cada frame obtenido.
     * @param frameIntervalMs intervalo entre fotogramas en milisegundos (por defecto 100ms).
     */
    fun extractFrames(
        uri: Uri,
        context: Context,
        frameIntervalMs: Long = 100L,
        onFrame: (Bitmap) -> Unit
    ) {
        val retriever = MediaMetadataRetriever().apply {
            setDataSource(context, uri)
        }
        // Duración en microsegundos
        val durationUs = retriever
            .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
            ?.times(1_000)
            ?: 0L

        var timeUs = 0L
        while (timeUs < durationUs) {
            val bitmap = retriever.getFrameAtTime(
                timeUs,
                MediaMetadataRetriever.OPTION_CLOSEST
            )
            // Asegurarse de que el bitmap extraído sea mutable antes de pasarlo
            val mutableBitmap = if (bitmap != null && (bitmap.config != Bitmap.Config.ARGB_8888 || !bitmap.isMutable)) {
                bitmap.copy(Bitmap.Config.ARGB_8888, true)
            } else {
                bitmap
            }
            if (mutableBitmap != null) {
                onFrame(mutableBitmap)
            }
            timeUs += frameIntervalMs * 1_000
        }
        retriever.release()
    }


    /**
     * Implementación del algoritmo K-means para clustering de colores
     */
    private fun kMeansClustering(pixels: List<Triple<Int, Int, Int>>, k: Int, maxIterations: Int = 20): List<ColorCluster> {
        if (pixels.isEmpty()) return emptyList()

        // Inicialización aleatoria de centroides
        val random = Random.Default
        val clusters = mutableListOf<ColorCluster>()

        repeat(k) {
            val randomPixel = pixels[random.nextInt(pixels.size)]
            clusters.add(ColorCluster(randomPixel))
        }

        // Algoritmo K-means - cambiar repeat por for
        for (iteration in 0 until maxIterations) {
            // Limpiar asignaciones anteriores
            clusters.forEach { it.pixels.clear() }

            // Asignar cada píxel al cluster más cercano
            for (pixel in pixels) {
                var closestCluster = clusters[0]
                var minDistance = colorDistance(pixel, closestCluster.center)

                for (cluster in clusters) {
                    val distance = colorDistance(pixel, cluster.center)
                    if (distance < minDistance) {
                        minDistance = distance
                        closestCluster = cluster
                    }
                }

                closestCluster.pixels.add(pixel)
            }

            // Actualizar centroides
            var converged = true
            for (cluster in clusters) {
                if (cluster.pixels.isNotEmpty()) {
                    val avgR = cluster.pixels.map { it.first }.average().toInt()
                    val avgG = cluster.pixels.map { it.second }.average().toInt()
                    val avgB = cluster.pixels.map { it.third }.average().toInt()

                    val newCenter = Triple(avgR, avgG, avgB)
                    if (cluster.center != newCenter) {
                        cluster.center = newCenter
                        converged = false
                    }
                }
            }

            if (converged) break
        }

        return clusters
    }

    /**
     * Calcula la distancia euclidiana entre dos colores RGB
     */
    private fun colorDistance(color1: Triple<Int, Int, Int>, color2: Triple<Int, Int, Int>): Double {
        val dr = color1.first - color2.first
        val dg = color1.second - color2.second
        val db = color1.third - color2.third
        return sqrt((dr * dr + dg * dg + db * db).toDouble())
    }

    /**
     * Aplica filtros y ajustes de exportación avanzados al bitmap.
     *
     * @param bitmap Bitmap original
     * @param brightness Ajuste de brillo (-100 a 100)
     * @param contrast Ajuste de contraste (-100 a 100)
     * @param saturation Ajuste de saturación (0.0 a 2.0, donde 1.0 es normal)
     * @param gamma Corrección gamma (0.1 a 3.0, donde 1.0 es normal)
     * @param temperature Temperatura de color (-100 a 100, negativo = más frío, positivo = más cálido)
     * @param sharpen Intensidad de enfoque (0.0 a 2.0)
     * @return Bitmap procesado o null si hay error
     */
    fun applyExportSettings(
        bitmap: Bitmap,
        brightness: Float = 0f,        // -100 to 100
        contrast: Float = 0f,          // -100 to 100
        saturation: Float = 1f,        // 0.0 to 2.0
        gamma: Float = 1f,             // 0.1 to 3.0
        temperature: Float = 0f,       // -100 to 100
        sharpen: Float = 0f            // 0.0 to 2.0
    ): Bitmap? {
        try {
            var processedBitmap = bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, true)

            // 1. Aplicar corrección gamma si es necesario
            if (gamma != 1f) {
                processedBitmap = applyGammaCorrection(processedBitmap, gamma.toDouble()) ?: processedBitmap
            }

            // 2. Aplicar ajustes de brillo, contraste y saturación usando ColorMatrix
            if (brightness != 0f || contrast != 0f || saturation != 1f) {
                processedBitmap = applyColorAdjustments(processedBitmap, brightness, contrast, saturation) ?: processedBitmap
            }

            // 3. Aplicar temperatura de color
            if (temperature != 0f) {
                processedBitmap = applyTemperatureAdjustment(processedBitmap, temperature) ?: processedBitmap
            }

            // 4. Aplicar enfoque si es necesario
            if (sharpen > 0f) {
                processedBitmap = applySharpenFilter(processedBitmap, sharpen) ?: processedBitmap
            }

            return processedBitmap

        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    /**
     * Aplica corrección gamma mejorada
     */
    private fun applyGammaCorrection(bitmap: Bitmap, gamma: Double): Bitmap? {
        val width = bitmap.width
        val height = bitmap.height
        val corrected = Bitmap.createBitmap(width, height, bitmap.config ?: Bitmap.Config.ARGB_8888)

        // Crear tabla de lookup para optimizar
        val invGamma = 1.0 / gamma
        val lut = IntArray(256) { i ->
            (255 * ((i / 255.0).pow(invGamma))).toInt().coerceIn(0, 255)
        }

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        for (i in pixels.indices) {
            val pixel = pixels[i]
            val a = pixel shr 24 and 0xFF
            val r = pixel shr 16 and 0xFF
            val g = pixel shr 8 and 0xFF
            val b = pixel and 0xFF

            pixels[i] = (a shl 24) or (lut[r] shl 16) or (lut[g] shl 8) or lut[b]
        }

        corrected.setPixels(pixels, 0, width, 0, 0, width, height)
        return corrected
    }

    /**
     * Aplica ajustes de brillo, contraste y saturación usando ColorMatrix
     */
    private fun applyColorAdjustments(bitmap: Bitmap, brightness: Float, contrast: Float, saturation: Float): Bitmap? {
        // No necesitamos comprobar la mutabilidad aquí, ya que drawBitmap creará una copia si es necesario,
        // y el Bitmap.createBitmap ya asegura ARGB_8888 y mutabilidad.
        val result = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint()

        // Crear matriz de color combinada
        val colorMatrix = ColorMatrix()

        // Saturación
        colorMatrix.setSaturation(saturation)

        // Brillo y contraste
        val brightnessValue = brightness / 100f * 255f
        val contrastValue = (contrast + 100f) / 100f

        val brightnessMatrix = ColorMatrix(floatArrayOf(
            contrastValue, 0f, 0f, 0f, brightnessValue,
            0f, contrastValue, 0f, 0f, brightnessValue,
            0f, 0f, contrastValue, 0f, brightnessValue,
            0f, 0f, 0f, 1f, 0f
        ))

        colorMatrix.postConcat(brightnessMatrix)

        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)

        return result
    }

    /**
     * Aplica ajuste de temperatura de color
     */
    private fun applyTemperatureAdjustment(bitmap: Bitmap, temperature: Float): Bitmap? {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en applyTemperatureAdjustment. Debe serlo para el procesamiento.")
            return null // O lanzar una excepción
        }
        val result = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint()

        // Convertir temperatura a valores de matriz
        val tempFactor = temperature / 100f

        val redAdjust = if (tempFactor > 0) tempFactor * 0.2f else 0f
        val blueAdjust = if (tempFactor < 0) -tempFactor * 0.2f else 0f

        val colorMatrix = ColorMatrix(floatArrayOf(
            1f + redAdjust, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f + blueAdjust, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        ))

        paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)

        return result
    }

    /**
     * Aplica un filtro de enfoque.
     * Esto es una implementación básica y puede no ser la más eficiente o de mayor calidad.
     * Para un enfoque avanzado se suelen usar operaciones de convolución con kernels complejos.
     * Aquí simulamos un efecto simple de aumento de contraste local.
     */
    private fun applySharpenFilter(bitmap: Bitmap, sharpenAmount: Float): Bitmap? {
        if (!bitmap.isMutable) {
            Log.e("ImageUtils", "Bitmap no es mutable en applySharpenFilter. Debe serlo para el procesamiento.")
            return null // O lanzar una excepción
        }

        val result = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val width = bitmap.width
        val height = bitmap.height

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val tempPixels = IntArray(width * height)

        val weight = 1 + 4 * sharpenAmount // Coeficiente central
        val offset = -sharpenAmount // Coeficiente de los vecinos

        // Kernel de enfoque simple (Laplacianlike)
        // [ 0   -offset   0 ]
        // [-offset  weight -offset ]
        // [ 0   -offset   0 ]

        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                var red = 0f
                var green = 0f
                var blue = 0f

                // Pixel central
                val centerPixel = pixels[y * width + x]
                red += Color.red(centerPixel) * weight
                green += Color.green(centerPixel) * weight
                blue += Color.blue(centerPixel) * weight

                // Vecinos
                red += Color.red(pixels[y * width + (x - 1)]) * offset
                green += Color.green(pixels[y * width + (x - 1)]) * offset
                blue += Color.blue(pixels[y * width + (x - 1)]) * offset

                red += Color.red(pixels[y * width + (x + 1)]) * offset
                green += Color.green(pixels[y * width + (x + 1)]) * offset
                blue += Color.blue(pixels[y * width + (x + 1)]) * offset

                red += Color.red(pixels[(y - 1) * width + x]) * offset
                green += Color.green(pixels[(y - 1) * width + x]) * offset
                blue += Color.blue(pixels[(y - 1) * width + x]) * offset

                red += Color.red(pixels[(y + 1) * width + x]) * offset
                green += Color.green(pixels[(y + 1) * width + x]) * offset
                blue += Color.blue(pixels[(y + 1) * width + x]) * offset

                // Clamp y asignar
                val newRed = red.roundToInt().coerceIn(0, 255)
                val newGreen = green.roundToInt().coerceIn(0, 255)
                val newBlue = blue.roundToInt().coerceIn(0, 255)
                val alpha = Color.alpha(centerPixel)

                tempPixels[y * width + x] = Color.argb(alpha, newRed, newGreen, newBlue)
            }
        }
        result.setPixels(tempPixels, 0, width, 0, 0, width, height)
        return result
    }

    fun applyPreRenderingSettings(
        bitmap: Bitmap,
        gain: Float = 0f,
        shadows: Float = 0f,
        contrast: Float = 0f,
        saturation: Float = 1f,
        temperature: Int = 5500,
        tint: Float = 0f,
        detail: Float = 50f,
        whitePoint: Float = 100f,
        blackPoint: Float = 0f
    ): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val processedBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = bitmap.getPixel(x, y)

                var r = Color.red(pixel) / 255f
                var g = Color.green(pixel) / 255f
                var b = Color.blue(pixel) / 255f

                // Aplicar ganancia (exposure)
                if (gain != 0f) {
                    val factor = Math.pow(2.0, gain.toDouble()).toFloat()
                    r *= factor
                    g *= factor
                    b *= factor
                }

                // Aplicar ajuste de sombras
                if (shadows != 0f) {
                    val shadowFactor = 1f + (shadows / 100f)
                    val luminance = 0.299f * r + 0.587f * g + 0.114f * b
                    if (luminance < 0.5f) { // Aplicar solo a tonos oscuros
                        r *= shadowFactor
                        g *= shadowFactor
                        b *= shadowFactor
                    }
                }

                // Aplicar contraste
                if (contrast != 0f) {
                    val contrastFactor = 1f + (contrast / 100f)
                    r = ((r - 0.5f) * contrastFactor + 0.5f)
                    g = ((g - 0.5f) * contrastFactor + 0.5f)
                    b = ((b - 0.5f) * contrastFactor + 0.5f)
                }

                // Aplicar saturación
                if (saturation != 1f) {
                    val luminance = 0.299f * r + 0.587f * g + 0.114f * b
                    r = luminance + (r - luminance) * saturation
                    g = luminance + (g - luminance) * saturation
                    b = luminance + (b - luminance) * saturation
                }

                // Aplicar temperatura de color (simplificado)
                if (temperature != 5500) {
                    val tempFactor = when {
                        temperature < 5500 -> { // Más cálido
                            val factor = (5500 - temperature) / 3000f
                            r *= (1f + factor * 0.3f)
                            b *= (1f - factor * 0.3f)
                        }
                        temperature > 5500 -> { // Más frío
                            val factor = (temperature - 5500) / 2500f
                            r *= (1f - factor * 0.3f)
                            b *= (1f + factor * 0.3f)
                        }
                        else -> { /* No change */ }
                    }
                }

                // Aplicar tint (ajuste magenta/verde)
                if (tint != 0f) {
                    val tintFactor = tint / 100f
                    if (tintFactor > 0) { // Hacia magenta
                        r += tintFactor * 0.1f
                        b += tintFactor * 0.1f
                    } else { // Hacia verde
                        g += Math.abs(tintFactor) * 0.1f
                    }
                }

                // Aplicar puntos blanco y negro
                val range = (whitePoint - blackPoint) / 100f
                if (range > 0) {
                    r = (r - blackPoint/100f) / range
                    g = (g - blackPoint/100f) / range
                    b = (b - blackPoint/100f) / range
                }

                // Clamp valores
                r = r.coerceIn(0f, 1f)
                g = g.coerceIn(0f, 1f)
                b = b.coerceIn(0f, 1f)

                // Aplicar detalle/sharpening (simplificado)
                if (detail != 50f) {
                    val detailFactor = (detail - 50f) / 50f
                    if (detailFactor > 0) {
                        // Simplified sharpening
                        val sharpness = detailFactor * 0.2f
                        r = (r + sharpness).coerceIn(0f, 1f)
                        g = (g + sharpness).coerceIn(0f, 1f)
                        b = (b + sharpness).coerceIn(0f, 1f)
                    }
                }

                val newPixel = Color.argb(
                    Color.alpha(pixel),
                    (r * 255).toInt(),
                    (g * 255).toInt(),
                    (b * 255).toInt()
                )

                processedBitmap.setPixel(x, y, newPixel)
            }
        }

        return processedBitmap
    }
}
