package th.`in`.jane.sinadmeter.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A Biquad IIR filter for audio processing.
 *
 * This class implements a general-purpose biquad (two-pole, two-zero)
 * Infinite Impulse Response filter. It can be configured to act as
 * various filter types (lowpass, highpass, bandpass, notch).
 *
 * The transfer function is:
 *
 *        b0 + b1*z^-1 + b2*z^-2
 * H(z) = ------------------------
 *        a0 + a1*z^-1 + a2*z^-2
 *
 * For our implementation, a0 is normalized to 1.
 */
class BiquadIirFilter(
    private val b0: Float, private val b1: Float, private val b2: Float,
    private val a1: Float, private val a2: Float
) {

    // Filter state (delay elements)
    private var x1: Float = 0.0f // Input delay
    private var x2: Float = 0.0f
    private var y1: Float = 0.0f // Output delay
    private var y2: Float = 0.0f

    /**
     * Processes a single audio sample through the filter.
     * @param input The input sample.
     * @return The filtered output sample.
     */
    fun process(input: Float): Float {
        // Direct Form 1 implementation
        val result = b0 * input + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2

        // Update state
        x2 = x1
        x1 = input
        y2 = y1
        y1 = result

        return result
    }

    /**
     * Resets filter state to zero.
     * Call this when switching audio sources to avoid transients.
     */
    fun reset() {
        x1 = 0.0f
        x2 = 0.0f
        y1 = 0.0f
        y2 = 0.0f
    }

    companion object {
        /**
         * Creates a Bandpass filter.
         * @param sampleRate The sampling rate of the audio.
         * @param centerFrequency The center frequency of the band.
         * @param q The quality factor of the filter.
         */
        fun createBandpass(sampleRate: Float, centerFrequency: Float, q: Float): BiquadIirFilter {
            val w0 = 2.0 * PI * centerFrequency / sampleRate
            val alpha = sin(w0) / (2.0 * q)

            val b0 = alpha
            val b1 = 0.0
            val b2 = -alpha
            val a0 = 1.0 + alpha
            val a1 = -2.0 * cos(w0)
            val a2 = 1.0 - alpha

            // Normalize by a0 (idiomatic type casting)
            return BiquadIirFilter(
                (b0 / a0).toFloat(),
                (b1 / a0).toFloat(),
                (b2 / a0).toFloat(),
                (a1 / a0).toFloat(),
                (a2 / a0).toFloat()
            )
        }

        /**
         * Creates a Notch (band-stop) filter.
         * @param sampleRate The sampling rate of the audio.
         * @param notchFrequency The center frequency of the notch.
         * @param q The quality factor of the filter.
         */
        fun createNotch(sampleRate: Float, notchFrequency: Float, q: Float): BiquadIirFilter {
            val w0 = 2.0 * PI * notchFrequency / sampleRate
            val alpha = sin(w0) / (2.0 * q)

            val b0 = 1.0
            val b1 = -2.0 * cos(w0)
            val b2 = 1.0
            val a0 = 1.0 + alpha
            val a1 = -2.0 * cos(w0)
            val a2 = 1.0 - alpha

            // Normalize by a0 (idiomatic type casting)
            return BiquadIirFilter(
                (b0 / a0).toFloat(),
                (b1 / a0).toFloat(),
                (b2 / a0).toFloat(),
                (a1 / a0).toFloat(),
                (a2 / a0).toFloat()
            )
        }
    }
}

/**
 * Cascaded biquad filter for higher-order filtering.
 * Chains multiple BiquadIirFilter stages for steeper rolloff.
 */
class CascadedBiquadFilter(private val filters: List<BiquadIirFilter>) {

    /**
     * Processes a single sample through all filter stages.
     */
    fun process(input: Float): Float {
        var output = input
        for (filter in filters) {
            output = filter.process(output)
        }
        return output
    }

    /**
     * Resets all filter stages.
     */
    fun reset() {
        filters.forEach { it.reset() }
    }

    companion object {
        /**
         * Creates a 4th-order Butterworth bandpass filter.
         * Uses cascade of 2 second-order sections for optimal response.
         *
         * @param sampleRate The sampling rate in Hz
         * @param lowFreq Lower cutoff frequency in Hz
         * @param highFreq Upper cutoff frequency in Hz
         */
        fun createBandpass4thOrder(
            sampleRate: Float,
            lowFreq: Float,
            highFreq: Float
        ): CascadedBiquadFilter {
            // Geometric center frequency for bandpass
            val centerFreq = sqrt(lowFreq * highFreq)
            val bandwidth = highFreq - lowFreq
            val baseQ = centerFreq / bandwidth

            // Butterworth 4th-order poles: Q multipliers for each section
            // These values come from Butterworth polynomial factorization
            val q1 = baseQ * 0.5412f  // First section (closer to real axis)
            val q2 = baseQ * 1.3066f  // Second section (closer to jw axis)

            return CascadedBiquadFilter(
                listOf(
                    BiquadIirFilter.createBandpass(sampleRate, centerFreq, q1),
                    BiquadIirFilter.createBandpass(sampleRate, centerFreq, q2)
                )
            )
        }
    }
}
