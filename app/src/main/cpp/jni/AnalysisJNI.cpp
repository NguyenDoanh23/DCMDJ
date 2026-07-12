// All C++ STL includes MUST be before extern "C" to avoid linkage errors
#include <string>
#include <vector>
#include <unordered_map>
#include <mutex>
#include <cstdint>

#include <jni.h>
#include "codec/AudioDecoder.h"
#include "analysis/WaveformAnalyzer.h"
#include "analysis/KeyDetector.h"
#include "dsp/BpmDetector.h"
#include "analysis/BeatGridAnalyzer.h"
#include <android/log.h>

#define LOG_TAG "AnalysisJNI"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// ── PCM buffer store (outside extern "C") ────────────────────────────────────
struct PcmBuffer {
    std::vector<float> pcm;
    int     sampleRate;
    int64_t durationMs;
};

static std::unordered_map<int64_t, PcmBuffer> gPcmBuffers;
static std::mutex  gMutex;
static int64_t     gNextHandle = 1;

// ── JNI functions ─────────────────────────────────────────────────────────────
extern "C" {

JNIEXPORT jlong JNICALL
Java_com_dcmdj_app_audio_AnalysisEngine_decodeAudioFile(
    JNIEnv* env, jobject, jstring jPath)
{
    const char* path = env->GetStringUTFChars(jPath, nullptr);
    auto result = dcmdj::AudioDecoder::decode(path, 44100);
    env->ReleaseStringUTFChars(jPath, path);
    if (!result.ok) { LOGE("decodeAudioFile: %s", result.error.c_str()); return -1L; }
    std::lock_guard<std::mutex> lock(gMutex);
    int64_t h = gNextHandle++;
    gPcmBuffers[h] = {std::move(result.pcmStereo), result.sampleRate, result.durationMs};
    return static_cast<jlong>(h);
}

JNIEXPORT jlong JNICALL
Java_com_dcmdj_app_audio_AnalysisEngine_decodeAudioBytes(
    JNIEnv* env, jobject, jbyteArray jData, jstring jExt)
{
    jsize  len   = env->GetArrayLength(jData);
    jbyte* bytes = env->GetByteArrayElements(jData, nullptr);
    const char* ext = env->GetStringUTFChars(jExt, nullptr);
    auto result = dcmdj::AudioDecoder::decodeMemory(
        reinterpret_cast<const uint8_t*>(bytes), static_cast<size_t>(len), ext, 44100);
    env->ReleaseByteArrayElements(jData, bytes, JNI_ABORT);
    env->ReleaseStringUTFChars(jExt, ext);
    if (!result.ok) { LOGE("decodeAudioBytes: %s", result.error.c_str()); return -1L; }
    std::lock_guard<std::mutex> lock(gMutex);
    int64_t h = gNextHandle++;
    gPcmBuffers[h] = {std::move(result.pcmStereo), result.sampleRate, result.durationMs};
    return static_cast<jlong>(h);
}

JNIEXPORT jlong JNICALL
Java_com_dcmdj_app_audio_AnalysisEngine_getDecodedDurationMs(
    JNIEnv*, jobject, jlong handle)
{
    std::lock_guard<std::mutex> lock(gMutex);
    auto it = gPcmBuffers.find(handle);
    return (it != gPcmBuffers.end()) ? it->second.durationMs : -1L;
}

JNIEXPORT jintArray JNICALL
Java_com_dcmdj_app_audio_AnalysisEngine_analyzeWaveformColors(
    JNIEnv* env, jobject, jlong handle, jint resolution)
{
    std::lock_guard<std::mutex> lock(gMutex);
    auto it = gPcmBuffers.find(handle);
    if (it == gPcmBuffers.end()) return nullptr;
    const auto& buf = it->second;
    auto data = dcmdj::WaveformAnalyzer::analyse(
        buf.pcm.data(), static_cast<int>(buf.pcm.size()), buf.sampleRate, resolution);
    if (!data.ok) return nullptr;
    jintArray arr = env->NewIntArray(resolution);
    env->SetIntArrayRegion(arr, 0, resolution,
        reinterpret_cast<const jint*>(data.colorPixels.data()));
    return arr;
}

JNIEXPORT jfloatArray JNICALL
Java_com_dcmdj_app_audio_AnalysisEngine_analyzeWaveformAmplitude(
    JNIEnv* env, jobject, jlong handle, jint resolution)
{
    std::lock_guard<std::mutex> lock(gMutex);
    auto it = gPcmBuffers.find(handle);
    if (it == gPcmBuffers.end()) return nullptr;
    const auto& buf = it->second;
    auto data = dcmdj::WaveformAnalyzer::analyse(
        buf.pcm.data(), static_cast<int>(buf.pcm.size()), buf.sampleRate, resolution);
    if (!data.ok) return nullptr;
    jfloatArray arr = env->NewFloatArray(resolution);
    env->SetFloatArrayRegion(arr, 0, resolution, data.amplitude.data());
    return arr;
}

JNIEXPORT jfloatArray JNICALL
Java_com_dcmdj_app_audio_AnalysisEngine_detectBpm(
    JNIEnv* env, jobject, jlong handle)
{
    std::lock_guard<std::mutex> lock(gMutex);
    auto it = gPcmBuffers.find(handle);
    if (it == gPcmBuffers.end()) return nullptr;
    const auto& buf = it->second;
    auto result = dcmdj::BpmDetector::detect(
        buf.pcm.data(), static_cast<int>(buf.pcm.size()), buf.sampleRate);
    if (!result.ok) return nullptr;
    jfloatArray arr = env->NewFloatArray(2);
    float vals[2] = {result.bpm, static_cast<float>(result.firstBeatMs)};
    env->SetFloatArrayRegion(arr, 0, 2, vals);
    return arr;
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AnalysisEngine_releasePcmBuffer(
    JNIEnv*, jobject, jlong handle)
{
    std::lock_guard<std::mutex> lock(gMutex);
    gPcmBuffers.erase(handle);
}

/**
 * Detect musical key. Returns String "Am" / "C" / etc, or null.
 * Kotlin: native fun detectKey(handle: Long): String?
 */
JNIEXPORT jstring JNICALL
Java_com_dcmdj_app_audio_AnalysisEngine_detectKey(
    JNIEnv* env, jobject, jlong handle)
{
    std::lock_guard<std::mutex> lock(gMutex);
    auto it = gPcmBuffers.find(handle);
    if (it == gPcmBuffers.end()) return nullptr;
    const auto& buf = it->second;
    auto result = dcmdj::KeyDetector::detect(
        buf.pcm.data(), static_cast<int>(buf.pcm.size()), buf.sampleRate);
    if (!result.ok) return nullptr;
    return env->NewStringUTF(result.key.c_str());
}

} // extern "C"
