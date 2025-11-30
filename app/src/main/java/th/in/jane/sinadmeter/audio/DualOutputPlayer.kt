package th.`in`.jane.sinadmeter.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Plays audio through speaker (AudioTrack) while simultaneously
 * sending chunks to DSP for SINAD measurement.
 * No special permissions required.
 *
 * Uses AudioTrack.WRITE_BLOCKING to ensure real-time playback speed.
 *
 * @param lifecycleScope CoroutineScope tied to Activity/ViewModel lifecycle
 * @param onAudioChunk Callback for DSP processing
 */
class DualOutputPlayer(
    private val lifecycleScope: CoroutineScope,
    private val onAudioChunk: (ShortArray, Int) -> Unit
) {
    private var audioTrack: AudioTrack? = null
    private var playbackJob: Job? = null

    private val sampleRate = 48000
    // Smaller chunk for lower latency DSP updates (~85ms per chunk)
    private val chunkSize = 4096

    /**
     * Play audio data. Stops any existing playback first.
     */
    fun play(audioData: ShortArray) {
        stop()  // Synchronous stop first
        setupAudioTrack()
        startPlayback(audioData)
    }

    private fun setupAudioTrack() {
        val minBufferSize = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        // Use minimum buffer for lower latency
        val bufferSize = minBufferSize

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val audioFormat = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .build()

        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(audioAttributes)
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    private fun startPlayback(audioData: ShortArray) {
        audioTrack?.play()

        // Must use Dispatchers.IO - WRITE_BLOCKING blocks the thread
        playbackJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                var offset = 0
                while (offset < audioData.size && isActive) {
                    val remaining = audioData.size - offset
                    val currentChunkSize = minOf(chunkSize, remaining)
                    val chunk = audioData.copyOfRange(offset, offset + currentChunkSize)

                    // Write to speaker - WRITE_BLOCKING ensures real-time pacing
                    // This blocks until the audio hardware consumes the data
                    val written = audioTrack?.write(
                        chunk,
                        0,
                        currentChunkSize,
                        AudioTrack.WRITE_BLOCKING
                    ) ?: 0

                    // Send to DSP for SINAD measurement (same chunk, same timing)
                    if (written > 0) {
                        onAudioChunk(chunk, written)
                    }

                    offset += currentChunkSize
                }
                // Loop: restart from beginning for continuous test tone
            }
        }
    }

    /**
     * Stop playback - synchronous, safe to call from any thread.
     * Cancels the playback job immediately.
     */
    fun stop() {
        // Cancel job first - this is thread-safe
        playbackJob?.cancel()
        playbackJob = null
        // Stop and release AudioTrack
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: IllegalStateException) {
            // AudioTrack may already be released
        }
        audioTrack = null
    }

    /**
     * Release all resources.
     * Call this when the player is no longer needed.
     */
    fun release() {
        stop()
    }
}
