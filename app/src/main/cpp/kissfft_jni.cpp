#include <jni.h>
#include <cmath>
#include <android/log.h>

#include "kissfft/kiss_fft.h"
#include "kissfft/kiss_fftr.h"

#define LOG_TAG "KissFFT"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Hann window coherent gain = 0.5
const float HANN_COHERENT_GAIN = 0.5f;

// RAII wrapper for JNI short array - prevents memory leaks on early return
class JniShortArrayGuard {
public:
    JniShortArrayGuard(JNIEnv* env, jshortArray arr)
        : env_(env), arr_(arr), ptr_(nullptr) {
        if (arr_) {
            ptr_ = env_->GetShortArrayElements(arr_, nullptr);
        }
    }
    ~JniShortArrayGuard() {
        if (ptr_ && arr_) {
            env_->ReleaseShortArrayElements(arr_, ptr_, JNI_ABORT);
        }
    }
    jshort* get() const { return ptr_; }
    explicit operator bool() const { return ptr_ != nullptr; }
private:
    JNIEnv* env_;
    jshortArray arr_;
    jshort* ptr_;
};

// RAII wrapper for JNI float array - prevents memory leaks on early return
class JniFloatArrayGuard {
public:
    JniFloatArrayGuard(JNIEnv* env, jfloatArray arr)
        : env_(env), arr_(arr), ptr_(nullptr) {
        if (arr_) {
            ptr_ = env_->GetFloatArrayElements(arr_, nullptr);
        }
    }
    ~JniFloatArrayGuard() {
        if (ptr_ && arr_) {
            env_->ReleaseFloatArrayElements(arr_, ptr_, JNI_ABORT);
        }
    }
    jfloat* get() const { return ptr_; }
    explicit operator bool() const { return ptr_ != nullptr; }
private:
    JNIEnv* env_;
    jfloatArray arr_;
    jfloat* ptr_;
};

// Hann window pre-computation
static float* g_hannWindow = nullptr;
static int g_windowSize = 0;

// FFT config cache
static kiss_fftr_cfg g_fftConfig = nullptr;
static int g_fftSize = 0;

// Output buffers
static kiss_fft_cpx* g_freqData = nullptr;
static float* g_magnitudeDb = nullptr;

extern "C" {

/**
 * Initialize KissFFT with specified size
 */
JNIEXPORT jboolean JNICALL
Java_th_in_jane_sinadmeter_dsp_KissFFTNative_init(JNIEnv* env, jobject thiz, jint fftSize) {
    // Validate FFT size (must be power of 2 and even)
    if (fftSize <= 0 || (fftSize & (fftSize - 1)) != 0) {
        LOGE("Invalid FFT size: %d (must be power of 2)", fftSize);
        return JNI_FALSE;
    }

    // Clean up existing resources
    if (g_fftConfig) {
        kiss_fftr_free(g_fftConfig);
        g_fftConfig = nullptr;
    }
    if (g_hannWindow) {
        delete[] g_hannWindow;
        g_hannWindow = nullptr;
    }
    if (g_freqData) {
        delete[] g_freqData;
        g_freqData = nullptr;
    }
    if (g_magnitudeDb) {
        delete[] g_magnitudeDb;
        g_magnitudeDb = nullptr;
    }

    // Allocate FFT config
    g_fftConfig = kiss_fftr_alloc(fftSize, 0, nullptr, nullptr);
    if (!g_fftConfig) {
        LOGE("Failed to allocate FFT config");
        return JNI_FALSE;
    }

    g_fftSize = fftSize;
    g_windowSize = fftSize;

    // Pre-compute Hann window (periodic: divide by N, not N-1)
    g_hannWindow = new float[fftSize];
    const double pi = 3.14159265358979323846;
    for (int i = 0; i < fftSize; i++) {
        g_hannWindow[i] = 0.5f * (1.0f - cosf(2.0f * pi * i / fftSize));
    }

    // Allocate output buffers
    g_freqData = new kiss_fft_cpx[fftSize / 2 + 1];
    g_magnitudeDb = new float[fftSize / 2];

    LOGI("KissFFT initialized with size %d", fftSize);
    return JNI_TRUE;
}

/**
 * Perform FFT on audio samples and return magnitude spectrum in dB
 */
JNIEXPORT jfloatArray JNICALL
Java_th_in_jane_sinadmeter_dsp_KissFFTNative_analyze(JNIEnv* env, jobject thiz,
                                                      jshortArray samples, jint offset, jint length) {
    if (!g_fftConfig || !g_hannWindow || !g_freqData || !g_magnitudeDb) {
        LOGE("FFT not initialized");
        return nullptr;
    }

    // RAII guard for JNI array - auto-releases on scope exit
    JniShortArrayGuard inputGuard(env, samples);
    if (!inputGuard) {
        LOGE("Failed to get input samples");
        return nullptr;
    }
    jshort* inputSamples = inputGuard.get();

    int inputLen = env->GetArrayLength(samples);
    int copyLen = (length > 0 && offset + length <= inputLen) ? length : (inputLen - offset);
    if (copyLen > g_fftSize) copyLen = g_fftSize;
    if (copyLen <= 0) {
        return nullptr;
    }

    // Prepare input buffer with windowing
    float* timeData = new float[g_fftSize];

    // Copy and apply Hann window, normalize to [-1, 1]
    for (int i = 0; i < copyLen; i++) {
        timeData[i] = (inputSamples[offset + i] / 32768.0f) * g_hannWindow[i];
    }
    // Zero-pad if necessary
    for (int i = copyLen; i < g_fftSize; i++) {
        timeData[i] = 0.0f;
    }

    // Perform FFT
    kiss_fftr(g_fftConfig, timeData, g_freqData);

    // Calculate magnitude spectrum in dB
    // Scale factor: 2/N for single-sided spectrum, divided by coherent gain to compensate window
    const float scale = 2.0f / (g_fftSize * HANN_COHERENT_GAIN);
    const float minDb = -120.0f;
    const int numBins = g_fftSize / 2;

    for (int i = 0; i < numBins; i++) {
        float re = g_freqData[i].r * scale;
        float im = g_freqData[i].i * scale;
        float magnitude = sqrtf(re * re + im * im);

        if (magnitude > 0.0f) {
            g_magnitudeDb[i] = 20.0f * log10f(magnitude);
            if (g_magnitudeDb[i] < minDb) g_magnitudeDb[i] = minDb;
        } else {
            g_magnitudeDb[i] = minDb;
        }
    }

    delete[] timeData;

    // Create output array
    jfloatArray result = env->NewFloatArray(numBins);
    if (result) {
        env->SetFloatArrayRegion(result, 0, numBins, g_magnitudeDb);
    }

    return result;
}

/**
 * Analyze float samples (already normalized to [-1, 1])
 */
JNIEXPORT jfloatArray JNICALL
Java_th_in_jane_sinadmeter_dsp_KissFFTNative_analyzeFloat(JNIEnv* env, jobject thiz,
                                                          jfloatArray samples, jint offset, jint length) {
    if (!g_fftConfig || !g_hannWindow || !g_freqData || !g_magnitudeDb) {
        LOGE("FFT not initialized");
        return nullptr;
    }

    // RAII guard for JNI array - auto-releases on scope exit
    JniFloatArrayGuard inputGuard(env, samples);
    if (!inputGuard) {
        LOGE("Failed to get input samples");
        return nullptr;
    }
    jfloat* inputSamples = inputGuard.get();

    int inputLen = env->GetArrayLength(samples);
    int copyLen = (length > 0 && offset + length <= inputLen) ? length : (inputLen - offset);
    if (copyLen > g_fftSize) copyLen = g_fftSize;
    if (copyLen <= 0) {
        return nullptr;
    }

    // Prepare input buffer with windowing
    float* timeData = new float[g_fftSize];

    for (int i = 0; i < copyLen; i++) {
        timeData[i] = inputSamples[offset + i] * g_hannWindow[i];
    }
    for (int i = copyLen; i < g_fftSize; i++) {
        timeData[i] = 0.0f;
    }

    // Perform FFT
    kiss_fftr(g_fftConfig, timeData, g_freqData);

    // Calculate magnitude spectrum in dB
    // Scale factor: 2/N for single-sided spectrum, divided by coherent gain to compensate window
    const float scale = 2.0f / (g_fftSize * HANN_COHERENT_GAIN);
    const float minDb = -120.0f;
    const int numBins = g_fftSize / 2;

    for (int i = 0; i < numBins; i++) {
        float re = g_freqData[i].r * scale;
        float im = g_freqData[i].i * scale;
        float magnitude = sqrtf(re * re + im * im);

        if (magnitude > 0.0f) {
            g_magnitudeDb[i] = 20.0f * log10f(magnitude);
            if (g_magnitudeDb[i] < minDb) g_magnitudeDb[i] = minDb;
        } else {
            g_magnitudeDb[i] = minDb;
        }
    }

    delete[] timeData;

    // Create output array
    jfloatArray result = env->NewFloatArray(numBins);
    if (result) {
        env->SetFloatArrayRegion(result, 0, numBins, g_magnitudeDb);
    }

    return result;
}

/**
 * Clean up resources
 */
JNIEXPORT void JNICALL
Java_th_in_jane_sinadmeter_dsp_KissFFTNative_release(JNIEnv* env, jobject thiz) {
    if (g_fftConfig) {
        kiss_fftr_free(g_fftConfig);
        g_fftConfig = nullptr;
    }
    if (g_hannWindow) {
        delete[] g_hannWindow;
        g_hannWindow = nullptr;
    }
    if (g_freqData) {
        delete[] g_freqData;
        g_freqData = nullptr;
    }
    if (g_magnitudeDb) {
        delete[] g_magnitudeDb;
        g_magnitudeDb = nullptr;
    }
    g_fftSize = 0;
    g_windowSize = 0;
    LOGI("KissFFT released");
}

} // extern "C"
