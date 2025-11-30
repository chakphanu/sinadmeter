package th.`in`.jane.sinadmeter.audio

/**
 * Test sound types for SINAD measurement.
 * Only DBS (sine) variants are used in the UI.
 */
class TestSoundPlayer {
    enum class TestSound {
        AUDIO_12DBS,
        AUDIO_12DBQ,
        AUDIO_20DBS,
        AUDIO_20DBQ,
        AUDIO_30DBS,
        AUDIO_30DBQ
    }
}
