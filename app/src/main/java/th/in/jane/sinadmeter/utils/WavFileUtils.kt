package th.`in`.jane.sinadmeter.utils

import android.content.Context
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

object WavFileUtils {

    private const val WAV_HEADER_SIZE = 44

    /**
     * Reads a WAV file from the raw resources, skips the header, and returns the PCM data as a ShortArray.
     *
     * This assumes the WAV file is in a standard 16-bit PCM format.
     *
     * @param context The application context.
     * @param resourceId The resource ID of the WAV file in res/raw.
     * @return A ShortArray containing the PCM audio data, or null on error.
     */
    fun readWavFile(context: Context, resourceId: Int): ShortArray? {
        return try {
            context.resources.openRawResource(resourceId).use { inputStream ->
                // Skip the 44-byte WAV header
                inputStream.skip(WAV_HEADER_SIZE.toLong())

                // Read the rest of the file into a byte array
                val bytes = inputStream.readBytes()

                // Allocate a short buffer and convert bytes to shorts (assuming Little Endian)
                val shorts = ShortArray(bytes.size / 2)
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)

                shorts
            }
        } catch (e: IOException) {
            e.printStackTrace()
            null
        }
    }
}