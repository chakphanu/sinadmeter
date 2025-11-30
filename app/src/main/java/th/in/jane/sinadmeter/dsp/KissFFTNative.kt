package th.`in`.jane.sinadmeter.dsp

/**
 * Native KissFFT wrapper for high-performance FFT computation.
 * Uses KissFFT library via JNI for optimized real-valued FFT.
 */
class KissFFTNative {

    companion object {
        init {
            System.loadLibrary("kissfft_jni")
        }
    }

    /**
     * Initialize FFT with specified size.
     * @param fftSize FFT size (must be power of 2)
     * @return true if initialization successful
     */
    external fun init(fftSize: Int): Boolean

    /**
     * Analyze audio samples and return magnitude spectrum in dB.
     * @param samples Input audio samples (16-bit PCM)
     * @param offset Start offset in samples array
     * @param length Number of samples to process
     * @return FloatArray of magnitude values in dB (size = fftSize/2)
     */
    external fun analyze(samples: ShortArray, offset: Int, length: Int): FloatArray?

    /**
     * Analyze float samples (already normalized to [-1, 1]).
     * @param samples Input audio samples as float
     * @param offset Start offset in samples array
     * @param length Number of samples to process
     * @return FloatArray of magnitude values in dB (size = fftSize/2)
     */
    external fun analyzeFloat(samples: FloatArray, offset: Int, length: Int): FloatArray?

    /**
     * Release native resources.
     */
    external fun release()
}
