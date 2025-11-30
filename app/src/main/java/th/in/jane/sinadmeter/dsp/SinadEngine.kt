package th.`in`.jane.sinadmeter.dsp

import android.annotation.SuppressLint
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder.AudioSource
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Data class for time series history
 */
data class MetricsSnapshot(
    val timestamp: Long,
    val sinadDb: Float,
    val inputLevelDb: Float
)

/**
 * SINAD Engine using IIR bandpass + notch filter method
 * FFT is only used for spectrum display
 *
 * Thread-safe implementation with proper synchronization.
 */
class SinadEngine(private val coroutineScope: CoroutineScope) {

    companion object {
        private const val TAG = "SinadEngine"
    }

    private val _sinadDb = MutableStateFlow(0.0f)
    val sinadDb = _sinadDb.asStateFlow()

    private val _inputLevelDb = MutableStateFlow(-120.0f)
    val inputLevelDb = _inputLevelDb.asStateFlow()

    // FFT spectrum data (2048 bins = fftSize/2) - display only
    private val _spectrumDb = MutableStateFlow(FloatArray(2048))
    val spectrumDb = _spectrumDb.asStateFlow()

    // Time series history using circular buffer (30 seconds at 10 samples/sec = 300 samples)
    private val historyMaxSize = 300
    private val historyArray = Array(historyMaxSize) { MetricsSnapshot(0L, 0f, 0f) }
    private var historyWriteIndex = 0
    private var historyCount = 0
    private val _metricsHistory = MutableStateFlow<List<MetricsSnapshot>>(emptyList())
    val metricsHistory = _metricsHistory.asStateFlow()

    private var audioRecord: AudioRecord? = null
    private var processingJob: Job? = null

    private val sampleRate = 48000
    private val bufferSize = AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT
    ) * 2

    // Preferred input device (null = system default)
    private var preferredDevice: AudioDeviceInfo? = null

    // Thread safety lock for filter operations
    private val filterLock = Any()

    // IIR Filters for SINAD calculation - 4th-order Butterworth bandpass (300-3000Hz)
    private val bandpassFilter = CascadedBiquadFilter.createBandpass4thOrder(
        sampleRate.toFloat(), 300f, 3000f
    )
    private val notchFilter = BiquadIirFilter.createNotch(sampleRate.toFloat(), 1000f, 10f)

    // FFT Analyzer for spectrum display only (4096 points)
    private val fftAnalyzer = FftAnalyzer(4096)
    private val fftBuffer = ShortArray(4096)
    private var fftBufferIndex = 0
    private var fftUpdateCounter = 0
    private val fftUpdateInterval = 5  // Update FFT every N audio chunks

    // History sampling
    private var historyCounter = 0
    private val historySampleInterval = 5  // Store history every N audio chunks (~10 samples/sec)

    // SINAD smoothing buffer
    private val sinadBufferSize = 10
    private val sinadBuffer = FloatArray(sinadBufferSize)
    private var sinadBufferIndex = 0
    private var isBufferFull = false

    /**
     * Set preferred input device and restart recording if currently running
     * @param device AudioDeviceInfo to use, or null for system default
     */
    fun setPreferredDevice(device: AudioDeviceInfo?) {
        val wasRunning = processingJob?.isActive == true
        preferredDevice = device
        // Clear history when switching devices
        clearHistory()
        if (wasRunning) {
            stop()
            start()
        }
    }

    /**
     * Resets all filter states to prevent transients.
     */
    private fun resetFilters() {
        synchronized(filterLock) {
            bandpassFilter.reset()
            notchFilter.reset()
        }
    }

    /**
     * Clears history buffer.
     */
    private fun clearHistory() {
        historyWriteIndex = 0
        historyCount = 0
        _metricsHistory.value = emptyList()
    }

    // --- Live Microphone Processing ---
    @SuppressLint("MissingPermission")
    fun start() {
        if (processingJob?.isActive == true) return
        stop()

        // Reset filters before starting new recording
        resetFilters()

        audioRecord = AudioRecord(
            AudioSource.UNPROCESSED,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )

        if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord failed to initialize: state=${audioRecord?.state}")
            audioRecord?.release()
            audioRecord = null
            return
        }

        // Set preferred device if specified
        preferredDevice?.let { device ->
            audioRecord?.preferredDevice = device
        }

        processingJob = coroutineScope.launch(Dispatchers.IO) {
            audioRecord?.startRecording()
            val audioBuffer = ShortArray(bufferSize / 2)

            while (isActive) {
                val readResult = audioRecord?.read(audioBuffer, 0, audioBuffer.size) ?: -1
                when {
                    readResult > 0 -> processAudio(audioBuffer, readResult)
                    readResult == AudioRecord.ERROR_INVALID_OPERATION ->
                        Log.e(TAG, "AudioRecord read error: not initialized")
                    readResult == AudioRecord.ERROR_BAD_VALUE ->
                        Log.e(TAG, "AudioRecord read error: bad parameters")
                    readResult == AudioRecord.ERROR_DEAD_OBJECT -> {
                        Log.e(TAG, "AudioRecord dead object, will need restart")
                        break
                    }
                    readResult < 0 ->
                        Log.w(TAG, "AudioRecord read returned: $readResult")
                }
            }
        }
    }

    fun stop() {
        processingJob?.cancel()
        processingJob = null
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null
        _sinadDb.value = 0.0f
        _inputLevelDb.value = -120.0f
    }

    fun release() {
        stop()
        fftAnalyzer.release()
    }

    /**
     * Process audio samples - thread-safe with synchronized filter access.
     */
    fun processAudio(buffer: ShortArray, samplesRead: Int) {
        // Calculate input level and SINAD using IIR method
        var sumSquaresRaw = 0.0
        var sumSquaresTotal = 0.0
        var sumSquaresNoise = 0.0

        // Synchronized block for thread-safe filter access
        synchronized(filterLock) {
            for (i in 0 until samplesRead) {
                val sampleFloat = buffer[i] / 32768.0f
                sumSquaresRaw += sampleFloat * sampleFloat

                val bandpassedSample = bandpassFilter.process(sampleFloat)
                sumSquaresTotal += bandpassedSample * bandpassedSample

                val notchedSample = notchFilter.process(bandpassedSample)
                sumSquaresNoise += notchedSample * notchedSample
            }
        }

        val rmsRaw = sqrt(sumSquaresRaw / samplesRead).toFloat()
        val inputDb = if (rmsRaw > 0) 20 * log10(rmsRaw) else -120.0f

        val rmsTotal = sqrt(sumSquaresTotal / samplesRead).toFloat()
        val rmsNoise = sqrt(sumSquaresNoise / samplesRead).toFloat()

        val sinad = if (rmsNoise > 0) rmsTotal / rmsNoise else Float.MAX_VALUE
        val sinadDb = 20 * log10(sinad)

        val smoothedSinad = applySmoothing(sinadDb)
        _sinadDb.value = smoothedSinad
        _inputLevelDb.value = inputDb

        // Accumulate samples for FFT spectrum display (no copy needed - direct write)
        val copyLen = minOf(samplesRead, fftBuffer.size - fftBufferIndex)
        System.arraycopy(buffer, 0, fftBuffer, fftBufferIndex, copyLen)
        fftBufferIndex += copyLen

        // Update FFT spectrum when buffer is full
        fftUpdateCounter++
        if (fftBufferIndex >= fftBuffer.size && fftUpdateCounter >= fftUpdateInterval) {
            val spectrum = fftAnalyzer.analyze(fftBuffer)
            // Direct reference - spectrum array is read-only by UI
            _spectrumDb.value = spectrum
            fftBufferIndex = 0
            fftUpdateCounter = 0
        }

        // Update history at regular intervals
        historyCounter++
        if (historyCounter >= historySampleInterval) {
            addHistorySnapshot(smoothedSinad, inputDb)
            historyCounter = 0
        }
    }

    /**
     * Add history snapshot using circular buffer pattern (O(1) operation).
     */
    private fun addHistorySnapshot(sinad: Float, level: Float) {
        historyArray[historyWriteIndex] = MetricsSnapshot(
            timestamp = System.currentTimeMillis(),
            sinadDb = sinad,
            inputLevelDb = level
        )
        historyWriteIndex = (historyWriteIndex + 1) % historyMaxSize
        historyCount = minOf(historyCount + 1, historyMaxSize)

        // Emit ordered history list
        _metricsHistory.value = getHistoryList()
    }

    /**
     * Get history list in chronological order from circular buffer.
     */
    private fun getHistoryList(): List<MetricsSnapshot> {
        return if (historyCount < historyMaxSize) {
            // Buffer not full yet - return from start
            historyArray.take(historyCount)
        } else {
            // Buffer is full - oldest at writeIndex, wrap around
            buildList(historyMaxSize) {
                for (i in 0 until historyMaxSize) {
                    add(historyArray[(historyWriteIndex + i) % historyMaxSize])
                }
            }
        }
    }

    private fun applySmoothing(newValue: Float): Float {
        sinadBuffer[sinadBufferIndex] = newValue
        sinadBufferIndex = (sinadBufferIndex + 1) % sinadBufferSize
        if (sinadBufferIndex == 0) isBufferFull = true
        val count = if (isBufferFull) sinadBufferSize else sinadBufferIndex
        var sum = 0.0f
        for (i in 0 until count) sum += sinadBuffer[i]
        return if (count > 0) sum / count else 0.0f
    }
}
