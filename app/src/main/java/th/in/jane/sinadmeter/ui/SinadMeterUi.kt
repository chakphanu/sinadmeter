package th.`in`.jane.sinadmeter.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import th.`in`.jane.sinadmeter.audio.AudioInputDevice
import th.`in`.jane.sinadmeter.audio.TestSoundPlayer
import th.`in`.jane.sinadmeter.dsp.MetricsSnapshot
import kotlin.math.cos
import kotlin.math.sin

enum class ScaleMode { FOCUS_12DB, FOCUS_20DB }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SinadMeterScreen(
    sinadDb: Float,
    inputLevelDb: Float,
    spectrumDb: FloatArray,
    metricsHistory: List<MetricsSnapshot>,
    isTestMode: Boolean,
    onTestModeToggle: (Boolean) -> Unit,
    onTestSoundSelected: (TestSoundPlayer.TestSound) -> Unit,
    availableDevices: List<AudioInputDevice>,
    selectedDevice: AudioInputDevice?,
    onDeviceSelected: (AudioInputDevice?) -> Unit,
    onExit: () -> Unit = {}
) {
    var scaleMode by remember { mutableStateOf(ScaleMode.FOCUS_12DB) }
    var showDeviceDialog by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D0D1A))
            .verticalScroll(scrollState)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Main analog SINAD meter - full width, close to top
        AnalogSinadMeter(
            value = sinadDb,
            scaleMode = scaleMode,
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
        )

        // Digital readout with both values - compact
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "SINAD",
                    fontSize = 10.sp,
                    color = Color.Gray
                )
                Text(
                    text = "%.1f dB".format(sinadDb),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (sinadDb >= 12f) Color(0xFF00FF88) else Color(0xFFFF4444)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "LEVEL",
                    fontSize = 10.sp,
                    color = Color.Gray
                )
                Text(
                    text = "%.1f dBFS".format(inputLevelDb),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        inputLevelDb > -6f -> Color(0xFFFF4444)
                        inputLevelDb > -12f -> Color(0xFFFFAA00)
                        else -> Color(0xFFFFCC00)
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // FFT Spectrum Graph
        FFTSpectrumGraph(
            spectrumDb = spectrumDb,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Time Series Graph
        TimeSeriesGraph(
            history = metricsHistory,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Scale mode selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = "Scale", fontSize = 10.sp, color = Color.Gray)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.height(32.dp)) {
                    SegmentedButton(
                        selected = scaleMode == ScaleMode.FOCUS_12DB,
                        onClick = { scaleMode = ScaleMode.FOCUS_12DB },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("12dB", fontSize = 11.sp)
                    }
                    SegmentedButton(
                        selected = scaleMode == ScaleMode.FOCUS_20DB,
                        onClick = { scaleMode = ScaleMode.FOCUS_20DB },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("20dB", fontSize = 11.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Mode toggle and test buttons - compact
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(
                onClick = { onTestModeToggle(!isTestMode) },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(if (isTestMode) "Exit Test" else "Test Mode", fontSize = 12.sp)
            }

            if (!isTestMode) {
                Button(
                    onClick = { showDeviceDialog = true },
                    modifier = Modifier.height(36.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    val deviceName = selectedDevice?.name?.take(12) ?: "Default"
                    Text(deviceName, fontSize = 12.sp)
                }
            }
        }

        // Test sound selection
        if (isTestMode) {
            Spacer(modifier = Modifier.height(4.dp))
            TestSoundSelectionCompact(onSoundSelected = onTestSoundSelected)
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Exit button
        Button(
            onClick = onExit,
            modifier = Modifier.height(36.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF442222)
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Text("Exit", fontSize = 12.sp)
        }

        Spacer(modifier = Modifier.weight(1f))

        // Credit - small gimmick at bottom
        Text(
            text = "E24OUW",
            fontSize = 9.sp,
            color = Color(0xFF333344),
            modifier = Modifier.padding(bottom = 4.dp)
        )
    }

    // Device Selection Dialog
    if (showDeviceDialog) {
        DeviceSelectionDialog(
            devices = availableDevices,
            selectedDevice = selectedDevice,
            onDeviceSelected = { device ->
                onDeviceSelected(device)
                showDeviceDialog = false
            },
            onDismiss = { showDeviceDialog = false }
        )
    }
}

@Composable
fun DeviceSelectionDialog(
    devices: List<AudioInputDevice>,
    selectedDevice: AudioInputDevice?,
    onDeviceSelected: (AudioInputDevice?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Input Device") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 300.dp)
            ) {
                // Default (system default) option
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onDeviceSelected(null) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedDevice == null,
                            onClick = { onDeviceSelected(null) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("System Default")
                    }
                }

                // Available devices
                items(devices) { device ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onDeviceSelected(device) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedDevice?.id == device.id,
                            onClick = { onDeviceSelected(device) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(device.name)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun AnalogSinadMeter(
    value: Float,
    scaleMode: ScaleMode,
    modifier: Modifier = Modifier
) {
    // Scale: 0 to 30 dB
    // Non-linear scale: expanded around focus point (12 dB or 20 dB)
    val minValue = 0f
    val maxValue = 30f
    val clampedValue = value.coerceIn(minValue, maxValue)

    // Select scale function and tick marks based on mode
    val valueToAngle: (Float) -> Float = when (scaleMode) {
        ScaleMode.FOCUS_12DB -> ::valueToAngle12dBFocus
        ScaleMode.FOCUS_20DB -> ::valueToAngle20dBFocus
    }
    val focusValue = when (scaleMode) {
        ScaleMode.FOCUS_12DB -> 12
        ScaleMode.FOCUS_20DB -> 20
    }
    val majorTicks = when (scaleMode) {
        ScaleMode.FOCUS_12DB -> listOf(0, 5, 10, 12, 15, 20, 25, 30)
        ScaleMode.FOCUS_20DB -> listOf(0, 5, 10, 15, 20, 25, 30)
    }
    // 1dB ticks in expanded zone
    val minorTicks = when (scaleMode) {
        ScaleMode.FOCUS_12DB -> listOf(7, 8, 9, 11, 13, 14, 16, 17)
        ScaleMode.FOCUS_20DB -> listOf(16, 17, 18, 19, 21, 22, 23, 24)
    }
    // 0.5dB ticks for extra precision
    val halfDbTicks = when (scaleMode) {
        ScaleMode.FOCUS_12DB -> (7..16).map { it + 0.5f }
        ScaleMode.FOCUS_20DB -> (15..24).map { it + 0.5f }
    }

    // Pre-allocate Paint objects - these are expensive to create
    val labelPaintNormal = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 26f
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    val labelPaintFocus = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.RED
            textSize = 38f
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
    }
    val sinadLabelPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 40f
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
    }
    val dbLabelPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.DKGRAY
            textSize = 28f
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }

    Canvas(modifier = modifier) {
        val centerX = size.width / 2
        // Use full width for radius, center at bottom
        val radius = (size.width / 2) * 0.92f
        val centerY = size.height * 0.95f

        // Professional meter background with radial gradient
        val meterGradient = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFFAF0),  // Warm white center
                Color(0xFFF5EED8),  // Cream
                Color(0xFFE8DFC8)   // Darker edge
            ),
            center = Offset(centerX, centerY - radius * 0.3f),
            radius = radius * 1.2f
        )
        drawArc(
            brush = meterGradient,
            startAngle = -160f,
            sweepAngle = 140f,
            useCenter = true,
            topLeft = Offset(centerX - radius, centerY - radius),
            size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2)
        )

        // Chrome outer ring with gradient
        val rimGradient = Brush.linearGradient(
            colors = listOf(
                Color(0xFF4A4A4A),
                Color(0xFF2A2A2A),
                Color(0xFF1A1A1A),
                Color(0xFF3A3A3A)
            )
        )
        drawArc(
            brush = rimGradient,
            startAngle = -160f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(centerX - radius, centerY - radius),
            size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
            style = Stroke(width = 6f)
        )

        // Inner shadow for depth
        drawArc(
            color = Color(0x33000000),
            startAngle = -160f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(centerX - radius * 0.98f, centerY - radius * 0.98f),
            size = androidx.compose.ui.geometry.Size(radius * 1.96f, radius * 1.96f),
            style = Stroke(width = 4f)
        )

        // Draw scale marks - major ticks with labels
        for (scaleValue in majorTicks) {
            val angle = valueToAngle(scaleValue.toFloat())
            val angleRad = Math.toRadians(angle.toDouble())

            val innerRadius = radius * 0.72f
            val outerRadius = radius * 0.9f
            val labelRadius = radius * 0.55f

            val startX = centerX + (innerRadius * cos(angleRad)).toFloat()
            val startY = centerY + (innerRadius * sin(angleRad)).toFloat()
            val endX = centerX + (outerRadius * cos(angleRad)).toFloat()
            val endY = centerY + (outerRadius * sin(angleRad)).toFloat()

            // Tick mark - thicker for focus value (threshold)
            val tickWidth = if (scaleValue == focusValue) 4f else 2f
            val tickColor = if (scaleValue == focusValue) Color.Red else Color(0xFF333333)
            drawLine(
                color = tickColor,
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = tickWidth
            )

            // Draw labels
            val labelX = centerX + (labelRadius * cos(angleRad)).toFloat()
            val labelY = centerY + (labelRadius * sin(angleRad)).toFloat()

            drawContext.canvas.nativeCanvas.apply {
                val paint = if (scaleValue == focusValue) labelPaintFocus else labelPaintNormal
                drawText(scaleValue.toString(), labelX, labelY + 10f, paint)
            }
        }

        // Draw minor ticks around focus value (fine 1 dB marks)
        for (scaleValue in minorTicks) {
            val angle = valueToAngle(scaleValue.toFloat())
            val angleRad = Math.toRadians(angle.toDouble())

            val innerRadius = radius * 0.80f
            val outerRadius = radius * 0.9f

            val startX = centerX + (innerRadius * cos(angleRad)).toFloat()
            val startY = centerY + (innerRadius * sin(angleRad)).toFloat()
            val endX = centerX + (outerRadius * cos(angleRad)).toFloat()
            val endY = centerY + (outerRadius * sin(angleRad)).toFloat()

            drawLine(
                color = Color(0xFF555555),
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = 1.5f
            )
        }

        // Draw 0.5dB fine ticks for precision
        for (scaleValue in halfDbTicks) {
            val angle = valueToAngle(scaleValue)
            val angleRad = Math.toRadians(angle.toDouble())

            val innerRadius = radius * 0.85f
            val outerRadius = radius * 0.9f

            val startX = centerX + (innerRadius * cos(angleRad)).toFloat()
            val startY = centerY + (innerRadius * sin(angleRad)).toFloat()
            val endX = centerX + (outerRadius * cos(angleRad)).toFloat()
            val endY = centerY + (outerRadius * sin(angleRad)).toFloat()

            drawLine(
                color = Color(0xFF888888),
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = 1f
            )
        }

        // Draw "SINAD" label
        drawContext.canvas.nativeCanvas.apply {
            drawText("SINAD", centerX, centerY - radius * 0.15f, sinadLabelPaint)
        }

        // Draw "dB" label
        drawContext.canvas.nativeCanvas.apply {
            drawText("dB", centerX, centerY + radius * 0.05f, dbLabelPaint)
        }

        // Draw needle
        val needleAngle = valueToAngle(clampedValue)
        val needleAngleRad = Math.toRadians(needleAngle.toDouble())
        val needleLength = radius * 0.85f

        val needleEndX = centerX + (needleLength * cos(needleAngleRad)).toFloat()
        val needleEndY = centerY + (needleLength * sin(needleAngleRad)).toFloat()

        // Needle shadow (offset for depth)
        drawLine(
            color = Color(0x55000000),
            start = Offset(centerX + 3f, centerY + 3f),
            end = Offset(needleEndX + 3f, needleEndY + 3f),
            strokeWidth = 5f,
            cap = StrokeCap.Round
        )

        // Needle body with gradient effect (draw as path for better look)
        val needlePath = Path().apply {
            // Triangular needle shape
            val perpAngle = needleAngleRad + Math.PI / 2
            val baseWidth = 4f
            moveTo(
                centerX + (baseWidth * cos(perpAngle)).toFloat(),
                centerY + (baseWidth * sin(perpAngle)).toFloat()
            )
            lineTo(needleEndX, needleEndY)
            lineTo(
                centerX - (baseWidth * cos(perpAngle)).toFloat(),
                centerY - (baseWidth * sin(perpAngle)).toFloat()
            )
            close()
        }
        drawPath(
            path = needlePath,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFEE2222),  // Bright red
                    Color(0xFFAA0000)   // Dark red
                ),
                start = Offset(centerX, centerY),
                end = Offset(needleEndX, needleEndY)
            )
        )

        // Needle highlight line
        drawLine(
            color = Color(0x44FFFFFF),
            start = Offset(centerX, centerY),
            end = Offset(
                centerX + (needleLength * 0.7f * cos(needleAngleRad)).toFloat(),
                centerY + (needleLength * 0.7f * sin(needleAngleRad)).toFloat()
            ),
            strokeWidth = 1f,
            cap = StrokeCap.Round
        )

        // Needle center cap with chrome effect
        val capGradient = Brush.radialGradient(
            colors = listOf(
                Color(0xFF555555),
                Color(0xFF333333),
                Color(0xFF1A1A1A)
            ),
            center = Offset(centerX - 2f, centerY - 2f),
            radius = 14f
        )
        drawCircle(
            brush = capGradient,
            radius = 14f,
            center = Offset(centerX, centerY)
        )
        // Red center dot
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFEE3333), Color(0xFFAA0000)),
                center = Offset(centerX - 1f, centerY - 1f),
                radius = 8f
            ),
            radius = 7f,
            center = Offset(centerX, centerY)
        )
        // Highlight on cap
        drawCircle(
            color = Color(0x33FFFFFF),
            radius = 4f,
            center = Offset(centerX - 3f, centerY - 3f)
        )

        // Glass reflection overlay (subtle arc)
        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0x22FFFFFF),
                    Color(0x00FFFFFF)
                ),
                start = Offset(centerX - radius, centerY - radius),
                end = Offset(centerX + radius, centerY)
            ),
            startAngle = -150f,
            sweepAngle = 60f,
            useCenter = true,
            topLeft = Offset(centerX - radius * 0.9f, centerY - radius * 0.9f),
            size = androidx.compose.ui.geometry.Size(radius * 1.8f, radius * 1.8f)
        )
    }
}

// Non-linear scale: 12 dB at center, expanded 7-17 dB range
// Angle range: -160 (left) to -20 (right), total 140 degrees
// Center (-90) = 12 dB
private fun valueToAngle12dBFocus(value: Float): Float {
    // 0-7 dB: left section (35 degrees)
    // 7-17 dB: center expanded section (70 degrees, 7 deg per dB)
    // 17-30 dB: right section (35 degrees)
    return when {
        value <= 7f -> {
            // 0-7 maps to -160 to -125 (35 degrees)
            -160f + (value / 7f) * 35f
        }
        value <= 17f -> {
            // 7-17 maps to -125 to -55 (70 degrees, 7 deg per dB)
            -125f + ((value - 7f) / 10f) * 70f
        }
        else -> {
            // 17-30 maps to -55 to -20 (35 degrees)
            -55f + ((value - 17f) / 13f) * 35f
        }
    }
}

// Non-linear scale: 20 dB at center, expanded 15-25 dB range
// Angle range: -160 (left) to -20 (right), total 140 degrees
// Center (-90) = 20 dB
private fun valueToAngle20dBFocus(value: Float): Float {
    // 0-15 dB: left section (35 degrees)
    // 15-25 dB: center expanded section (70 degrees, 7 deg per dB)
    // 25-30 dB: right section (35 degrees)
    return when {
        value <= 15f -> {
            // 0-15 maps to -160 to -125 (35 degrees)
            -160f + (value / 15f) * 35f
        }
        value <= 25f -> {
            // 15-25 maps to -125 to -55 (70 degrees, 7 deg per dB)
            -125f + ((value - 15f) / 10f) * 70f
        }
        else -> {
            // 25-30 maps to -55 to -20 (35 degrees)
            -55f + ((value - 25f) / 5f) * 35f
        }
    }
}

@Composable
fun TestSoundSelectionCompact(onSoundSelected: (TestSoundPlayer.TestSound) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Test:", fontSize = 10.sp, color = Color.Gray)
        Button(
            onClick = { onSoundSelected(TestSoundPlayer.TestSound.AUDIO_12DBS) },
            modifier = Modifier.height(30.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
        ) { Text("12dB", fontSize = 11.sp) }
        Button(
            onClick = { onSoundSelected(TestSoundPlayer.TestSound.AUDIO_20DBS) },
            modifier = Modifier.height(30.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
        ) { Text("20dB", fontSize = 11.sp) }
        Button(
            onClick = { onSoundSelected(TestSoundPlayer.TestSound.AUDIO_30DBS) },
            modifier = Modifier.height(30.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
        ) { Text("30dB", fontSize = 11.sp) }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun SinadMeterScreenPreview() {
    SinadMeterScreen(
        sinadDb = 12.5f,
        inputLevelDb = -18.4f,
        spectrumDb = FloatArray(2048) { -60f + (it % 50) },
        metricsHistory = emptyList(),
        isTestMode = false,
        onTestModeToggle = {},
        onTestSoundSelected = {},
        availableDevices = emptyList(),
        selectedDevice = null,
        onDeviceSelected = {},
        onExit = {}
    )
}
