package th.`in`.jane.sinadmeter

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import th.`in`.jane.sinadmeter.audio.AudioDeviceRepository
import th.`in`.jane.sinadmeter.audio.AudioInputDevice
import th.`in`.jane.sinadmeter.audio.DualOutputPlayer
import th.`in`.jane.sinadmeter.audio.TestSoundPlayer
import th.`in`.jane.sinadmeter.dsp.SinadEngine
import th.`in`.jane.sinadmeter.ui.SinadMeterScreen
import th.`in`.jane.sinadmeter.ui.theme.SINADMeterTheme
import th.`in`.jane.sinadmeter.utils.WavFileUtils

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SINADMeterTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    SinadMeterApp()
                }
            }
        }
    }
}

@Composable
fun SinadMeterApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember { mutableStateOf(
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    ) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted -> hasPermission = isGranted }
    )

    val coroutineScope = rememberCoroutineScope()
    val sinadEngine = remember { SinadEngine(coroutineScope) }
    val sinadDb by sinadEngine.sinadDb.collectAsState()
    val inputLevelDb by sinadEngine.inputLevelDb.collectAsState()
    val spectrumDb by sinadEngine.spectrumDb.collectAsState()
    val metricsHistory by sinadEngine.metricsHistory.collectAsState()

    var isTestMode by remember { mutableStateOf(false) }

    // Audio device selection
    val audioDeviceRepository = remember { AudioDeviceRepository(context) }
    var availableDevices by remember { mutableStateOf<List<AudioInputDevice>>(emptyList()) }
    var selectedDevice by remember { mutableStateOf<AudioInputDevice?>(null) }

    // Refresh available devices when permission is granted or app resumes
    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            availableDevices = audioDeviceRepository.getInputDeviceList()
        }
    }

    // DualOutputPlayer for digital loopback (no permission required)
    // Pass coroutineScope for lifecycle-aware playback
    val dualOutputPlayer = remember {
        DualOutputPlayer(coroutineScope) { chunk, size ->
            sinadEngine.processAudio(chunk, size)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                sinadEngine.stop()
                dualOutputPlayer.stop()
            }
            if (event == Lifecycle.Event.ON_RESUME && hasPermission && !isTestMode) {
                sinadEngine.start()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            sinadEngine.release()
            dualOutputPlayer.release()
        }
    }

    if (hasPermission) {
        LaunchedEffect(isTestMode) {
            if (!isTestMode) {
                dualOutputPlayer.stop()
                sinadEngine.start()
            } else {
                sinadEngine.stop()
            }
        }

        SinadMeterScreen(
            sinadDb = sinadDb,
            inputLevelDb = inputLevelDb,
            spectrumDb = spectrumDb,
            metricsHistory = metricsHistory,
            isTestMode = isTestMode,
            onTestModeToggle = {
                isTestMode = it
                if (!it) {
                    dualOutputPlayer.stop()
                }
            },
            onTestSoundSelected = { sound ->
                // Read WAV and play through DualOutputPlayer (speaker + DSP)
                val resourceId = sound.toResourceId()
                WavFileUtils.readWavFile(context, resourceId)?.let { audioData ->
                    dualOutputPlayer.play(audioData)
                }
            },
            availableDevices = availableDevices,
            selectedDevice = selectedDevice,
            onDeviceSelected = { device ->
                selectedDevice = device
                sinadEngine.setPreferredDevice(device?.deviceInfo)
            },
            onExit = {
                (context as? android.app.Activity)?.finish()
            }
        )
    } else {
        PermissionRequestScreen { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
    }
}

// Helper to get resource ID from enum
fun TestSoundPlayer.TestSound.toResourceId(): Int {
    return when (this) {
        TestSoundPlayer.TestSound.AUDIO_12DBS -> R.raw.audio_12dbs
        TestSoundPlayer.TestSound.AUDIO_12DBQ -> R.raw.audio_12dbq
        TestSoundPlayer.TestSound.AUDIO_20DBS -> R.raw.audio_20dbs
        TestSoundPlayer.TestSound.AUDIO_20DBQ -> R.raw.audio_20dbq
        TestSoundPlayer.TestSound.AUDIO_30DBS -> R.raw.audio_30dbs
        TestSoundPlayer.TestSound.AUDIO_30DBQ -> R.raw.audio_30dbq
    }
}


@Composable
fun PermissionRequestScreen(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Microphone Permission Required",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "This app needs to access the microphone to analyze audio and calculate SINAD. Please grant the permission to continue.",
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(onClick = onRequestPermission) { Text("Grant Permission") }
    }
}
