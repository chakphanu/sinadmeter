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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import th.`in`.jane.sinadmeter.dsp.MetricsSnapshot

/**
 * Time series graph showing SINAD and Level history
 * Two lines: Green for SINAD, Yellow for Level
 */
@Composable
fun TimeSeriesGraph(
    history: List<MetricsSnapshot>,
    modifier: Modifier = Modifier
) {
    // Colors
    val bgColor = Color(0xFF0A0A12)
    val gridColor = Color(0xFF1A1A2A)
    val sinadColor = Color(0xFF00FF88)  // Green for SINAD
    val levelColor = Color(0xFFFFCC00)  // Yellow for Level
    val thresholdColor = Color(0xFFFF4444)  // Red for 12dB threshold

    // Scale ranges
    val sinadMin = 0f
    val sinadMax = 30f
    val levelMin = -60f
    val levelMax = 0f

    // Pre-allocate Paint objects (expensive to create)
    val sinadLabelPaint = remember {
        android.graphics.Paint().apply {
            color = sinadColor.toArgb()
            textSize = 20f
            textAlign = android.graphics.Paint.Align.RIGHT
        }
    }
    val thresholdLabelPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.RED
            textSize = 20f
            textAlign = android.graphics.Paint.Align.RIGHT
        }
    }
    val levelLabelPaint = remember {
        android.graphics.Paint().apply {
            color = levelColor.toArgb()
            textSize = 20f
            textAlign = android.graphics.Paint.Align.LEFT
        }
    }
    val timeLabelPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.GRAY
            textSize = 18f
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    val sinadLegendPaint = remember {
        android.graphics.Paint().apply {
            color = sinadColor.toArgb()
            textSize = 20f
            textAlign = android.graphics.Paint.Align.LEFT
            isFakeBoldText = true
        }
    }
    val levelLegendPaint = remember {
        android.graphics.Paint().apply {
            color = levelColor.toArgb()
            textSize = 20f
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
        val rightPadding = 40f
        val topPadding = 10f
        val bottomPadding = 20f

        val graphWidth = width - leftPadding - rightPadding
        val graphHeight = height - topPadding - bottomPadding

        // Draw horizontal grid lines (SINAD scale: 0, 12, 20, 30)
        val sinadGridLines = listOf(0, 12, 20, 30)
        for (db in sinadGridLines) {
            val y = topPadding + graphHeight * (1f - (db - sinadMin) / (sinadMax - sinadMin))
            val lineColor = if (db == 12) thresholdColor.copy(alpha = 0.5f) else gridColor
            drawLine(
                color = lineColor,
                start = Offset(leftPadding, y),
                end = Offset(width - rightPadding, y),
                strokeWidth = if (db == 12) 2f else 1f
            )
            // SINAD label (left side)
            drawContext.canvas.nativeCanvas.apply {
                val paint = if (db == 12) thresholdLabelPaint else sinadLabelPaint
                drawText("$db", leftPadding - 5f, y + 6f, paint)
            }
        }

        // Level scale labels (right side)
        val levelGridLines = listOf(-60, -40, -20, 0)
        for (db in levelGridLines) {
            val y = topPadding + graphHeight * (1f - (db - levelMin) / (levelMax - levelMin))
            drawContext.canvas.nativeCanvas.apply {
                drawText("$db", width - rightPadding + 5f, y + 6f, levelLabelPaint)
            }
        }

        // Draw vertical time grid lines (every 10 seconds)
        val timeWindow = 30f  // 30 seconds
        for (sec in listOf(10, 20, 30)) {
            val x = leftPadding + graphWidth * (sec / timeWindow)
            drawLine(
                color = gridColor,
                start = Offset(x, topPadding),
                end = Offset(x, height - bottomPadding),
                strokeWidth = 1f
            )
            // Time label
            drawContext.canvas.nativeCanvas.apply {
                drawText("-${30 - sec}s", x, height - 4f, timeLabelPaint)
            }
        }

        // Draw data lines
        if (history.size >= 2) {
            val now = System.currentTimeMillis()

            // SINAD line (green)
            val sinadPath = Path()
            var firstPoint = true
            for (snapshot in history) {
                val age = (now - snapshot.timestamp) / 1000f  // Age in seconds
                if (age > timeWindow) continue

                val x = leftPadding + graphWidth * (1f - age / timeWindow)
                val sinadNorm = (snapshot.sinadDb.coerceIn(sinadMin, sinadMax) - sinadMin) / (sinadMax - sinadMin)
                val y = topPadding + graphHeight * (1f - sinadNorm)

                if (firstPoint) {
                    sinadPath.moveTo(x, y)
                    firstPoint = false
                } else {
                    sinadPath.lineTo(x, y)
                }
            }
            drawPath(
                path = sinadPath,
                color = sinadColor,
                style = Stroke(width = 2.5f)
            )

            // Level line (yellow)
            val levelPath = Path()
            firstPoint = true
            for (snapshot in history) {
                val age = (now - snapshot.timestamp) / 1000f
                if (age > timeWindow) continue

                val x = leftPadding + graphWidth * (1f - age / timeWindow)
                val levelNorm = (snapshot.inputLevelDb.coerceIn(levelMin, levelMax) - levelMin) / (levelMax - levelMin)
                val y = topPadding + graphHeight * (1f - levelNorm)

                if (firstPoint) {
                    levelPath.moveTo(x, y)
                    firstPoint = false
                } else {
                    levelPath.lineTo(x, y)
                }
            }
            drawPath(
                path = levelPath,
                color = levelColor,
                style = Stroke(width = 2f)
            )
        }

        // Draw border
        drawRect(
            color = Color(0xFF333344),
            topLeft = Offset(leftPadding, topPadding),
            size = Size(graphWidth, graphHeight),
            style = Stroke(width = 1f)
        )

        // Legend
        drawContext.canvas.nativeCanvas.apply {
            // SINAD legend
            drawText("SINAD", leftPadding + 5f, topPadding + 18f, sinadLegendPaint)
            // Level legend
            drawText("LEVEL", leftPadding + 80f, topPadding + 18f, levelLegendPaint)
        }
    }
}
