package th.`in`.jane.sinadmeter.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

/**
 * Data class representing a simplified audio input device for UI display
 */
data class AudioInputDevice(
    val id: Int,
    val name: String,
    val type: Int,
    val deviceInfo: AudioDeviceInfo
)

/**
 * Repository to get a list of available audio input devices.
 */
class AudioDeviceRepository(context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    /**
     * Gets a list of all available audio input devices (sources).
     *
     * @return A list of AudioDeviceInfo objects representing microphones, USB devices, etc.
     */
    fun getInputDevices(): List<AudioDeviceInfo> {
        return audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).toList()
    }

    /**
     * Gets a list of simplified audio input devices for UI display.
     */
    fun getInputDeviceList(): List<AudioInputDevice> {
        return getInputDevices().map { device ->
            AudioInputDevice(
                id = device.id,
                name = getDeviceName(device),
                type = device.type,
                deviceInfo = device
            )
        }
    }

    /**
     * Get a human-readable name for the device
     */
    private fun getDeviceName(device: AudioDeviceInfo): String {
        val productName = device.productName?.toString()?.takeIf { it.isNotBlank() }
        val typeName = getTypeName(device.type)

        return when {
            productName != null -> "$productName ($typeName)"
            else -> typeName
        }
    }

    /**
     * Get device type name
     */
    private fun getTypeName(type: Int): String {
        return when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Built-in Mic"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
            AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio"
            AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
            AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB Accessory"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
            AudioDeviceInfo.TYPE_TELEPHONY -> "Telephony"
            AudioDeviceInfo.TYPE_LINE_ANALOG -> "Line In (Analog)"
            AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Line In (Digital)"
            AudioDeviceInfo.TYPE_AUX_LINE -> "AUX Line"
            AudioDeviceInfo.TYPE_IP -> "IP Audio"
            AudioDeviceInfo.TYPE_BUS -> "Audio Bus"
            AudioDeviceInfo.TYPE_REMOTE_SUBMIX -> "Remote Submix"
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "BLE Headset"
            AudioDeviceInfo.TYPE_HDMI -> "HDMI"
            AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
            AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI eARC"
            else -> "Unknown ($type)"
        }
    }
}