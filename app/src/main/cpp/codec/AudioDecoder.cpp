// AudioDecoder.cpp
// Implements MP3/WAV/FLAC decoding using dr_libs single-header libraries.
// Each decoder is compiled in exactly once via the IMPLEMENTATION define.

#define DR_MP3_IMPLEMENTATION
#define DR_MP3_FLOAT_OUTPUT
#include "dr_mp3.h"

#define DR_WAV_IMPLEMENTATION
#include "dr_wav.h"

#define DR_FLAC_IMPLEMENTATION
#include "dr_flac.h"

#include "AudioDecoder.h"
#include <cstring>
#include <cmath>
#include <cctype>
#include <android/log.h>

#define LOG_TAG "AudioDecoder"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)

namespace dcmdj {

// ── Helpers ───────────────────────────────────────────────────────────────────

/** Ensure output is stereo interleaved float. */
static std::vector<float> toStereoFloat(const float* src, uint64_t frames,
                                         uint32_t srcChannels) {
    std::vector<float> out(frames * 2);
    if (srcChannels == 1) {
        for (uint64_t i = 0; i < frames; ++i) {
            out[i * 2]     = src[i];
            out[i * 2 + 1] = src[i];
        }
    } else if (srcChannels == 2) {
        std::memcpy(out.data(), src, frames * 2 * sizeof(float));
    } else {
        // Mix down to stereo (take first 2 channels)
        for (uint64_t i = 0; i < frames; ++i) {
            out[i * 2]     = src[i * srcChannels];
            out[i * 2 + 1] = src[i * srcChannels + 1];
        }
    }
    return out;
}

/** Linear resampler — for analysis only, not playback quality. */
std::vector<float> AudioDecoder::resample(const std::vector<float>& src,
                                           int srcRate, int dstRate) {
    if (srcRate == dstRate) return src;
    const int srcFrames = static_cast<int>(src.size() / 2);
    const int dstFrames = static_cast<int>(
        static_cast<double>(srcFrames) * dstRate / srcRate);
    std::vector<float> dst(dstFrames * 2);
    const double ratio = static_cast<double>(srcFrames) / dstFrames;
    for (int i = 0; i < dstFrames; ++i) {
        double srcPos = i * ratio;
        int    idx0   = static_cast<int>(srcPos);
        int    idx1   = std::min(idx0 + 1, srcFrames - 1);
        float  t      = static_cast<float>(srcPos - idx0);
        dst[i * 2]     = src[idx0 * 2]     + t * (src[idx1 * 2]     - src[idx0 * 2]);
        dst[i * 2 + 1] = src[idx0 * 2 + 1] + t * (src[idx1 * 2 + 1] - src[idx0 * 2 + 1]);
    }
    return dst;
}

// ── MP3 ───────────────────────────────────────────────────────────────────────
DecodeResult AudioDecoder::decodeMp3(const char* path, int targetSr) {
    drmp3_config cfg{};
    drmp3_uint64 frameCount = 0;
    float* raw = drmp3_open_file_and_read_pcm_frames_f32(
        path, &cfg, &frameCount, nullptr);
    if (!raw) {
        return {.ok = false, .error = "dr_mp3: failed to open " + std::string(path)};
    }
    auto stereo = toStereoFloat(raw, frameCount, cfg.channels);
    drmp3_free(raw, nullptr);

    int outRate = cfg.sampleRate;
    if (targetSr > 0 && targetSr != outRate) {
        stereo  = resample(stereo, outRate, targetSr);
        outRate = targetSr;
    }
    int64_t durMs = static_cast<int64_t>(frameCount) * 1000 / cfg.sampleRate;
    LOGI("MP3 decoded: %llu frames, %d Hz, %lld ms", (unsigned long long)frameCount,
         cfg.sampleRate, (long long)durMs);
    return {.pcmStereo = std::move(stereo), .sampleRate = outRate,
            .channels = 2, .durationMs = durMs, .ok = true};
}

// ── WAV ───────────────────────────────────────────────────────────────────────
DecodeResult AudioDecoder::decodeWav(const char* path, int targetSr) {
    unsigned int channels = 0, sampleRate = 0;
    drwav_uint64 frameCount = 0;
    float* raw = drwav_open_file_and_read_pcm_frames_f32(
        path, &channels, &sampleRate, &frameCount, nullptr);
    if (!raw) {
        return {.ok = false, .error = "dr_wav: failed to open " + std::string(path)};
    }
    auto stereo = toStereoFloat(raw, frameCount, channels);
    drwav_free(raw, nullptr);

    int outRate = static_cast<int>(sampleRate);
    if (targetSr > 0 && targetSr != outRate) {
        stereo  = resample(stereo, outRate, targetSr);
        outRate = targetSr;
    }
    int64_t durMs = static_cast<int64_t>(frameCount) * 1000 / sampleRate;
    LOGI("WAV decoded: %llu frames, %u Hz, %lld ms", (unsigned long long)frameCount,
         sampleRate, (long long)durMs);
    return {.pcmStereo = std::move(stereo), .sampleRate = outRate,
            .channels = 2, .durationMs = durMs, .ok = true};
}

// ── FLAC ──────────────────────────────────────────────────────────────────────
DecodeResult AudioDecoder::decodeFlac(const char* path, int targetSr) {
    unsigned int channels = 0, sampleRate = 0;
    drflac_uint64 frameCount = 0;
    float* raw = drflac_open_file_and_read_pcm_frames_f32(
        path, &channels, &sampleRate, &frameCount, nullptr);
    if (!raw) {
        return {.ok = false, .error = "dr_flac: failed to open " + std::string(path)};
    }
    auto stereo = toStereoFloat(raw, frameCount, channels);
    drflac_free(raw, nullptr);

    int outRate = static_cast<int>(sampleRate);
    if (targetSr > 0 && targetSr != outRate) {
        stereo  = resample(stereo, outRate, targetSr);
        outRate = targetSr;
    }
    int64_t durMs = static_cast<int64_t>(frameCount) * 1000 / sampleRate;
    LOGI("FLAC decoded: %llu frames, %u Hz, %lld ms", (unsigned long long)frameCount,
         sampleRate, (long long)durMs);
    return {.pcmStereo = std::move(stereo), .sampleRate = outRate,
            .channels = 2, .durationMs = durMs, .ok = true};
}

// ── Public API ────────────────────────────────────────────────────────────────
DecodeResult AudioDecoder::decode(const char* filePath, int targetSampleRate) {
    std::string path(filePath);
    // Determine format by extension (case-insensitive)
    auto ext = path.substr(path.rfind('.') + 1);
    for (auto& c : ext) c = static_cast<char>(std::tolower(c));

    if (ext == "mp3")        return decodeMp3(filePath, targetSampleRate);
    if (ext == "wav")        return decodeWav(filePath, targetSampleRate);
    if (ext == "flac")       return decodeFlac(filePath, targetSampleRate);

    // AAC/M4A/OGG: not handled here — use Android MediaCodec via JNI
    LOGE("Unsupported format: %s (use MediaCodec for AAC/M4A)", ext.c_str());
    return {.ok = false, .error = "Unsupported format: " + ext +
            ". Use MediaCodec for AAC/M4A."};
}

DecodeResult AudioDecoder::decodeMemory(const uint8_t* data, size_t size,
                                         const char* ext, int targetSampleRate) {
    std::string extStr(ext);
    for (auto& c : extStr) c = static_cast<char>(std::tolower(c));

    if (extStr == "mp3") {
        drmp3_config cfg{};
        drmp3_uint64 frameCount = 0;
        float* raw = drmp3_open_memory_and_read_pcm_frames_f32(
            data, size, &cfg, &frameCount, nullptr);
        if (!raw) return {.ok = false, .error = "dr_mp3 memory decode failed"};
        auto stereo = toStereoFloat(raw, frameCount, cfg.channels);
        drmp3_free(raw, nullptr);
        int outRate = cfg.sampleRate;
        if (targetSampleRate > 0 && targetSampleRate != outRate)
            stereo = resample(stereo, outRate, targetSampleRate), outRate = targetSampleRate;
        return {.pcmStereo = std::move(stereo), .sampleRate = outRate,
                .channels = 2,
                .durationMs = static_cast<int64_t>(frameCount) * 1000 / cfg.sampleRate,
                .ok = true};
    }
    if (extStr == "wav") {
        unsigned int ch = 0, sr = 0;
        drwav_uint64 fc = 0;
        float* raw = drwav_open_memory_and_read_pcm_frames_f32(data, size, &ch, &sr, &fc, nullptr);
        if (!raw) return {.ok = false, .error = "dr_wav memory decode failed"};
        auto stereo = toStereoFloat(raw, fc, ch);
        drwav_free(raw, nullptr);
        int outRate = static_cast<int>(sr);
        if (targetSampleRate > 0 && targetSampleRate != outRate)
            stereo = resample(stereo, outRate, targetSampleRate), outRate = targetSampleRate;
        return {.pcmStereo = std::move(stereo), .sampleRate = outRate,
                .channels = 2,
                .durationMs = static_cast<int64_t>(fc) * 1000 / sr,
                .ok = true};
    }
    return {.ok = false, .error = "decodeMemory: unsupported ext " + extStr};
}

} // namespace dcmdj
