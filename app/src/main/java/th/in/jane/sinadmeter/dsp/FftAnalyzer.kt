package th.`in`.jane.sinadmeter.dsp

import android.util.Log
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * FFT Analyzer with native KissFFT backend for high performance.
 * Falls back to pure Kotlin implementation if native library fails to load.
 */
class FftAnalyzer(val fftSize: Int = 2048) {

    companion object {
        private const val TAG = "FftAnalyzer"

        /**
         * Calculate optimal FFT size for given sample count
         */
        fun nextPowerOf2(n: Int): Int {
            var v = n - 1
            v = v or (v shr 1)
            v = v or (v shr 2)
            v = v or (v shr 4)
            v = v or (v shr 8)
            v = v or (v shr 16)
            return v + 1
        }
    }

    init {
        require(fftSize > 0 && (fftSize and (fftSize - 1)) == 0) {
            "FFT size must be a power of 2"
        }
    }

    // Native FFT implementation
    private var nativeFFT: KissFFTNative? = null
    private var useNative = false

    // Fallback: Pre-computed Hann window for reducing spectral leakage
    // Using fftSize (not fftSize-1) for proper periodic windowing
    private val hannWindow = FloatArray(fftSize) { i ->
        (0.5f * (1.0f - cos(2.0f * PI.toFloat() * i / fftSize)))
    }

    // Fallback: Pre-computed twiddle factors for FFT (cos/sin lookup)
    private val twiddleReal = FloatArray(fftSize / 2)
    private val twiddleImag = FloatArray(fftSize / 2)

    // Working buffers (reused to avoid allocation)
    private val real = FloatArray(fftSize)
    private val imag = FloatArray(fftSize)

    // Output magnitude spectrum in dB (half of FFT size = Nyquist)
    private val magnitudeDb = FloatArray(fftSize / 2)

    init {
        // Try to initialize native FFT
        try {
            nativeFFT = KissFFTNative()
            useNative = nativeFFT?.init(fftSize) == true
            if (useNative) {
                Log.i(TAG, "Using native KissFFT (size=$fftSize)")
            } else {
                Log.w(TAG, "Native FFT init failed, using Kotlin fallback")
            }
        } catch (e: UnsatisfiedLinkError) {
            Log.w(TAG, "Native library not available, using Kotlin fallback: ${e.message}")
            useNative = false
        }

        // Pre-compute twiddle factors for fallback
        for (i in 0 until fftSize / 2) {
            val angle = -2.0 * PI * i / fftSize
            twiddleReal[i] = cos(angle).toFloat()
            twiddleImag[i] = sin(angle).toFloat()
        }
    }

    /**
     * Release native resources
     */
    fun release() {
        nativeFFT?.release()
        nativeFFT = null
    }

    /**
     * Analyze audio samples and return magnitude spectrum in dB.
     * @param samples Input audio samples (16-bit PCM as ShortArray)
     * @param offset Start offset in samples array
     * @param length Number of samples to process (will be zero-padded if < fftSize)
     * @return FloatArray of magnitude values in dB (size = fftSize/2)
     */
    fun analyze(samples: ShortArray, offset: Int = 0, length: Int = samples.size): FloatArray {
        // Try native FFT first
        if (useNative) {
            val result = nativeFFT?.analyze(samples, offset, length)
            if (result != null) {
                return result
            }
        }

        // Fallback to Kotlin implementation
        val copyLen = minOf(length, fftSize, samples.size - offset)
        for (i in 0 until copyLen) {
            // Normalize to [-1, 1] and apply Hann window
            real[i] = (samples[offset + i] / 32768f) * hannWindow[i]
            imag[i] = 0f
        }
        // Zero-pad if needed
        for (i in copyLen until fftSize) {
            real[i] = 0f
            imag[i] = 0f
        }

        // Perform in-place FFT
        fft(real, imag)

        // Calculate magnitude spectrum in dB
        computeMagnitudeDb()

        return magnitudeDb
    }

    /**
     * Analyze float samples (already normalized to [-1, 1])
     */
    fun analyzeFloat(samples: FloatArray, offset: Int = 0, length: Int = samples.size): FloatArray {
        // Try native FFT first
        if (useNative) {
            val result = nativeFFT?.analyzeFloat(samples, offset, length)
            if (result != null) {
                return result
            }
        }

        // Fallback to Kotlin implementation
        val copyLen = minOf(length, fftSize, samples.size - offset)
        for (i in 0 until copyLen) {
            real[i] = samples[offset + i] * hannWindow[i]
            imag[i] = 0f
        }
        for (i in copyLen until fftSize) {
            real[i] = 0f
            imag[i] = 0f
        }

        fft(real, imag)
        computeMagnitudeDb()

        return magnitudeDb
    }

    /**
     * In-place Cooley-Tukey radix-2 FFT
     */
    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size

        // Bit-reversal permutation
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit

            if (i < j) {
                // Swap
                var temp = re[i]
                re[i] = re[j]
                re[j] = temp
                temp = im[i]
                im[i] = im[j]
                im[j] = temp
            }
        }

        // Cooley-Tukey iterative FFT
        var len = 2
        while (len <= n) {
            val halfLen = len / 2
            val tableStep = n / len

            var i = 0
            while (i < n) {
                var k = 0
                for (jj in 0 until halfLen) {
                    val tRe = twiddleReal[k]
                    val tIm = twiddleImag[k]

                    val uRe = re[i + jj]
                    val uIm = im[i + jj]

                    val vRe = re[i + jj + halfLen] * tRe - im[i + jj + halfLen] * tIm
                    val vIm = re[i + jj + halfLen] * tIm + im[i + jj + halfLen] * tRe

                    re[i + jj] = uRe + vRe
                    im[i + jj] = uIm + vIm
                    re[i + jj + halfLen] = uRe - vRe
                    im[i + jj + halfLen] = uIm - vIm

                    k += tableStep
                }
                i += len
            }
            len = len shl 1
        }
    }

    /**
     * Compute magnitude spectrum in dB from FFT output
     */
    private fun computeMagnitudeDb() {
        val scale = 2.0f / fftSize  // Normalize amplitude
        val minDb = -120f

        for (i in 0 until fftSize / 2) {
            val re = real[i] * scale
            val im = imag[i] * scale
            val magnitude = sqrt(re * re + im * im)

            // Convert to dB (20 * log10)
            magnitudeDb[i] = if (magnitude > 0f) {
                maxOf(minDb, 20f * log10(magnitude))
            } else {
                minDb
            }
        }
    }

    /**
     * Get frequency for a given bin index
     */
    fun binToFrequency(binIndex: Int, sampleRate: Int): Float {
        return binIndex.toFloat() * sampleRate / fftSize
    }

    /**
     * Get bin index for a given frequency
     */
    fun frequencyToBin(frequency: Float, sampleRate: Int): Int {
        return (frequency * fftSize / sampleRate).toInt().coerceIn(0, fftSize / 2 - 1)
    }
}
