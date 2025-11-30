package th.`in`.jane.sinadmeter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlin.math.log10
import kotlin.math.pow

/**
 * Professional spectrum analyzer graph
 * Shows FFT magnitude spectrum with gradient bars and peak hold
 */
@Composable
fun FFTSpectrumGraph(
    spectrumDb: FloatArray,
    sampleRate: Int = 48000,
    maxDisplayFreq: Float = 8000f,  // Display up to 8kHz
    modifier: Modifier = Modifier
) {
    val minDb = -80f
    val maxDb = 0f
    val dbRange = maxDb - minDb

    // Frequency labels to display (filtered by maxDisplayFreq)
    val freqLabels = listOf(100, 300, 1000, 3000, 8000).filter { it <= maxDisplayFreq }

    // Colors for professional look
    val bgColor = Color(0xFF0A0A12)
    val gridColor = Color(0xFF1A1A2A)
    val barGradient = listOf(
        Color(0xFF00FF00),  // Green (low level)
        Color(0xFF88FF00),  // Yellow-green
        Color(0xFFFFFF00),  // Yellow
        Color(0xFFFF8800),  // Orange
        Color(0xFFFF0000)   // Red (high level)
    )

    // Pre-allocate Paint objects (expensive to create)
    val dbLabelPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.GRAY
            textSize = 22f
            textAlign = android.graphics.Paint.Align.RIGHT
        }
    }
    val freqLabelPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.GRAY
            textSize = 20f
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    val titlePaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 24f
            textAlign = android.graphics.Paint.Align.LEFT
            isFakeBoldText = true
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
    ) {
        val width = size.width
        val height = size.height
        val leftPadding = 40f
        val rightPadding = 10f
        val topPadding = 10f
        val bottomPadding = 20f

        val graphWidth = width - leftPadding - rightPadding
        val graphHeight = height - topPadding - bottomPadding

        // Draw horizontal grid lines (every 20dB)
        for (db in listOf(-80, -60, -40, -20, 0)) {
            val y = topPadding + graphHeight * (1f - (db - minDb) / dbRange)
            drawLine(
                color = gridColor,
                start = Offset(leftPadding, y),
                end = Offset(width - rightPadding, y),
                strokeWidth = 1f
            )
            // dB label
            drawContext.canvas.nativeCanvas.apply {
                drawText("$db", leftPadding - 5f, y + 6f, dbLabelPaint)
            }
        }

        // Draw vertical grid lines at frequency markers
        val nyquist = sampleRate / 2f
        val displayMaxFreq = minOf(maxDisplayFreq, nyquist)
        val numBins = spectrumDb.size
        for (freq in freqLabels) {
            if (freq > displayMaxFreq) continue
            // Logarithmic frequency scale
            val logFreq = log10(freq.toFloat())
            val logMin = log10(20f)
            val logMax = log10(displayMaxFreq)
            val x = leftPadding + graphWidth * (logFreq - logMin) / (logMax - logMin)

            drawLine(
                color = gridColor,
                start = Offset(x, topPadding),
                end = Offset(x, height - bottomPadding),
                strokeWidth = 1f
            )
            // Frequency label
            drawContext.canvas.nativeCanvas.apply {
                val label = if (freq >= 1000) "${freq/1000}k" else "$freq"
                drawText(label, x, height - 4f, freqLabelPaint)
            }
        }

        // Draw spectrum bars with gradient
        if (spectrumDb.isNotEmpty()) {
            val logMin = log10(20f)
            val logMax = log10(displayMaxFreq)
            val logRange = logMax - logMin

            // Use more bars for detailed display (logarithmic binning)
            val numDisplayBars = 256
            val barWidth = graphWidth / numDisplayBars * 0.9f

            for (i in 0 until numDisplayBars) {
                // Map display bar to logarithmic frequency
                val logFreq = logMin + (i.toFloat() / numDisplayBars) * logRange
                val freq = 10f.pow(logFreq)
                val binIndex = (freq * numBins / nyquist).toInt().coerceIn(0, numBins - 1)

                val db = spectrumDb[binIndex].coerceIn(minDb, maxDb)
                val normalizedLevel = (db - minDb) / dbRange

                val x = leftPadding + (i.toFloat() / numDisplayBars) * graphWidth
                val barHeight = graphHeight * normalizedLevel
                val y = topPadding + graphHeight - barHeight

                // Gradient color based on level
                val colorIndex = (normalizedLevel * (barGradient.size - 1)).toInt()
                    .coerceIn(0, barGradient.size - 1)
                val barColor = barGradient[colorIndex]

                // Draw filled bar with gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(barColor, barColor.copy(alpha = 0.3f)),
                        startY = y,
                        endY = y + barHeight
                    ),
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight)
                )

                // Peak line (brighter top)
                drawLine(
                    color = barColor,
                    start = Offset(x, y),
                    end = Offset(x + barWidth, y),
                    strokeWidth = 2f
                )
            }
        }

        // Draw border
        drawRect(
            color = Color(0xFF333344),
            topLeft = Offset(leftPadding, topPadding),
            size = Size(graphWidth, graphHeight),
            style = Stroke(width = 1f)
        )

        // Title
        drawContext.canvas.nativeCanvas.apply {
            drawText("SPECTRUM", leftPadding + 5f, topPadding + 20f, titlePaint)
        }
    }
}
