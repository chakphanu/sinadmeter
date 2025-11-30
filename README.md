# SINAD Meter

An Android application for measuring SINAD (Signal plus Noise And Distortion) - a key metric used in amateur radio to evaluate receiver audio quality.

> **Vibe Coding Project** - Built with AI assistance (Claude). Because life's too short to write boilerplate code manually.

## What is SINAD?

SINAD is a comprehensive measurement that evaluates receiver performance by analyzing the ratio between the desired signal and unwanted noise/distortion components. It takes into account any non-linear operation, irregularities, or deficiencies in the IF, detector, and audio stages.

The industry standard uses **12 dB SINAD** as the sensitivity threshold - at this point, the signal reaches 25% distortion, which is considered the minimum usable audio quality for voice communication.

## Features

- Real-time SINAD measurement via device microphone
- Spectrum analyzer display (FFT-based)
- Input level meter (dBFS)
- Test mode with reference audio files (12dB, 20dB, 30dB SINAD)
- Audio device selection (for USB audio interfaces)
- Dark theme optimized for field use

## How It Works

### Measurement Method

1. Audio is captured at 48 kHz sample rate
2. **Bandpass filter** (300-3000 Hz) isolates the voice frequency range per EIA standard
3. **Notch filter** (1000 Hz, Q=10) removes the test tone
4. SINAD is calculated as: `20 * log10(RMS_total / RMS_noise)`

### DSP Pipeline

```
Microphone -> Bandpass (300-3000 Hz) -> Total RMS
                    |
                    v
              Notch (1000 Hz) -> Noise RMS

SINAD (dB) = 20 * log10(Total RMS / Noise RMS)
```

## Project Structure

```
app/src/main/
├── java/th/in/jane/sinadmeter/
│   ├── MainActivity.kt          # Entry point, permissions, lifecycle
│   ├── audio/
│   │   ├── AudioDeviceRepository.kt  # Audio device enumeration
│   │   ├── DualOutputPlayer.kt       # Test audio playback + DSP routing
│   │   └── TestSoundPlayer.kt        # Test sound enum definitions
│   ├── dsp/
│   │   ├── BiquadIirFilter.kt   # IIR filter (bandpass, notch)
│   │   ├── FftAnalyzer.kt       # FFT spectrum analysis
│   │   ├── KissFFTNative.kt     # JNI wrapper for KissFFT
│   │   └── SinadEngine.kt       # Core SINAD calculation engine
│   ├── ui/
│   │   ├── SinadMeterUi.kt      # Main UI (gauges, controls)
│   │   └── theme/               # Material 3 dark theme
│   └── utils/
│       └── WavFileUtils.kt      # WAV file reader
├── cpp/
│   ├── kissfft_jni.cpp          # JNI bridge for FFT
│   └── kissfft/                 # KissFFT library (Mark Borgerding)
└── res/
    ├── raw/                     # Test audio files
    └── drawable/                # App icons
```

## Technical Details

| Parameter | Value |
|-----------|-------|
| Sample Rate | 48,000 Hz |
| FFT Size | 4,096 samples |
| Bandpass | 300-3000 Hz (Butterworth) |
| Notch Filter | 1000 Hz, Q=10 |
| Window | Hann (spectrum display) |
| SINAD Threshold | 12 dB (standard) |

## Build

```bash
# Debug build
./gradlew assembleDebug

# Release build (requires signing)
./gradlew assembleRelease

# Run tests
./gradlew test
```

### Requirements

- Android Studio Hedgehog or later
- NDK 26.1.10909125
- CMake 3.22.1
- Min SDK: 29 (Android 10)
- Target SDK: 34 (Android 14)

## Usage

### Basic Measurement

1. Connect your radio's audio output to the phone's microphone (use appropriate adapter/attenuator)
2. Inject a 1000 Hz test tone into the receiver
3. Read the SINAD value on the gauge

### Test Mode

Use built-in test audio files to verify the app's measurement accuracy:
- **12dB**: Reference signal at sensitivity threshold
- **20dB**: Good quality signal
- **30dB**: Excellent quality signal

## References

- [Measuring Receiver Sensitivity](https://www.repeater-builder.com/tech-info/measuring-sensitivity/measuring-sensitivity.html) - Repeater Builder
- [EIA/TIA-603](https://www.tiaonline.org/) - Land Mobile FM Radio Standard
- [KissFFT](https://github.com/mborgerding/kissfft) - Mark Borgerding's FFT library

## License

MIT License

## Author

E24OUW
