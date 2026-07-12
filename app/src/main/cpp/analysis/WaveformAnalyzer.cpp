#include "WaveformAnalyzer.h"
// KissFFT must be included before C++ STL headers to avoid linkage conflicts
#include "../fft/kiss_fft.h"
#include <cmath>
#include <algorithm>
#include <numeric>
#include <android/log.h>

#define LOG_TAG "WaveformAnalyzer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace dcmdj {

// ── Band boundary helpers ─────────────────────────────────────────────────────
static int freqToBin(float freqHz, int fftSize, int sampleRate) {
    return static_cast<int>(freqHz * fftSize / sampleRate);
}

// ── Hann window ───────────────────────────────────────────────────────────────
static void applyHann(float* buf, int n) {
    for (int i = 0; i < n; ++i) {
        float w = 0.5f * (1.f - std::cos(2.f * M_PI * i / (n - 1)));
        buf[i] *= w;
    }
}

// ── Pack ARGB ─────────────────────────────────────────────────────────────────
static int32_t toArgb(float r, float g, float b, float a) {
    auto clamp = [](float v) -> uint8_t {
        return static_cast<uint8_t>(std::max(0.f, std::min(1.f, v)) * 255.f);
    };
    return (static_cast<int32_t>(clamp(a)) << 24) |
           (static_cast<int32_t>(clamp(r)) << 16) |
           (static_cast<int32_t>(clamp(g)) << 8)  |
           (static_cast<int32_t>(clamp(b)));
}

// ── Main analysis ─────────────────────────────────────────────────────────────
WaveformData WaveformAnalyzer::analyse(const float* pcm,
                                        int          numSamples,
                                        int          sampleRate,
                                        int          resolution) {
    WaveformData result;
    result.resolution = resolution;

    if (numSamples < FFT_SIZE * 2 || sampleRate <= 0) {
        result.colorPixels.assign(resolution, toArgb(0.2f, 0.2f, 0.2f, 0.5f));
        result.amplitude.assign(resolution, 0.f);
        result.ok = true;
        return result;
    }

    const int stereoFrames = numSamples / 2;

    // Band boundaries in FFT bins
    const int lowMin  = freqToBin(20.f,   FFT_SIZE, sampleRate);
    const int lowMax  = freqToBin(250.f,  FFT_SIZE, sampleRate);
    const int midMax  = freqToBin(4000.f, FFT_SIZE, sampleRate);
    const int highMax = std::min(freqToBin(20000.f, FFT_SIZE, sampleRate), FFT_SIZE / 2);

    // KissFFT setup
    kiss_fft_cfg cfg = kiss_fft_alloc(FFT_SIZE, 0, nullptr, nullptr);
    if (!cfg) {
        result.ok = false;
        return result;
    }

    std::vector<kiss_fft_cpx> fftIn(FFT_SIZE);
    std::vector<kiss_fft_cpx> fftOut(FFT_SIZE);
    std::vector<float>        window(FFT_SIZE);

    // Per-column accumulators
    const float framesPerCol = static_cast<float>(stereoFrames) / resolution;
    const int   hopFrames    = HOP_SIZE;

    // Collect per-hop band energies, then downsample to resolution
    const int totalHops = (stereoFrames - FFT_SIZE) / hopFrames + 1;
    std::vector<float> hopLow(totalHops), hopMid(totalHops),
                       hopHigh(totalHops), hopAmp(totalHops);

    for (int hop = 0; hop < totalHops; ++hop) {
        int startFrame = hop * hopFrames;

        // Mix stereo → mono into window buffer
        for (int i = 0; i < FFT_SIZE; ++i) {
            int f = startFrame + i;
            float mono = (pcm[f * 2] + pcm[f * 2 + 1]) * 0.5f;
            window[i] = mono;
        }
        applyHann(window.data(), FFT_SIZE);

        // Fill FFT input
        for (int i = 0; i < FFT_SIZE; ++i) {
            fftIn[i].r = window[i];
            fftIn[i].i = 0.f;
        }
        kiss_fft(cfg, fftIn.data(), fftOut.data());

        // Compute band energies from magnitude spectrum
        float low = 0, mid = 0, high = 0, total = 0;
        for (int b = 1; b < FFT_SIZE / 2; ++b) {
            float mag = std::sqrt(fftOut[b].r * fftOut[b].r +
                                  fftOut[b].i * fftOut[b].i);
            total += mag;
            if      (b >= lowMin && b < lowMax)  low  += mag;
            else if (b >= lowMax && b < midMax)  mid  += mag;
            else if (b >= midMax && b < highMax) high += mag;
        }
        hopLow[hop]  = low;
        hopMid[hop]  = mid;
        hopHigh[hop] = high;
        hopAmp[hop]  = total;
    }
    kiss_fft_free(cfg);

    // Normalise each band globally
    auto normalise = [](std::vector<float>& v) {
        float mx = *std::max_element(v.begin(), v.end());
        if (mx > 0.f) for (auto& x : v) x /= mx;
    };
    normalise(hopLow);
    normalise(hopMid);
    normalise(hopHigh);
    normalise(hopAmp);

    // Downsample hops → resolution columns
    result.colorPixels.resize(resolution);
    result.amplitude.resize(resolution);

    const float hopsPerCol = static_cast<float>(totalHops) / resolution;
    for (int col = 0; col < resolution; ++col) {
        int h0 = static_cast<int>(col * hopsPerCol);
        int h1 = std::min(static_cast<int>((col + 1) * hopsPerCol), totalHops - 1);
        float low = 0, mid = 0, high = 0, amp = 0;
        int   cnt = h1 - h0 + 1;
        for (int h = h0; h <= h1; ++h) {
            low  += hopLow[h];
            mid  += hopMid[h];
            high += hopHigh[h];
            amp  += hopAmp[h];
        }
        low  /= cnt; mid  /= cnt; high /= cnt; amp /= cnt;

        // Boost colours for visual impact (gamma ~0.6)
        auto boost = [](float v) { return std::pow(v, 0.6f); };

        // WeDJ-style: Low=red/orange, Mid=green, High=blue/cyan
        float r = boost(low)  * 1.0f + boost(high) * 0.1f;
        float g = boost(mid)  * 0.9f + boost(high) * 0.3f;
        float b = boost(high) * 1.0f + boost(mid)  * 0.1f;
        float a = std::max({low, mid, high, 0.3f});  // min alpha so empty is visible

        result.colorPixels[col] = toArgb(r, g, b, a);
        result.amplitude[col]   = amp;
    }

    result.ok = true;
    LOGI("WaveformAnalyzer: %d hops → %d columns, sr=%d", totalHops, resolution, sampleRate);
    return result;
}

// ── Legacy single-band (kept for DeckPlayer) ──────────────────────────────────
std::vector<float> WaveformAnalyzer::analyseMono(const float* pcm,
                                                   int          numSamples,
                                                   int          resolution) {
    std::vector<float> result(resolution, 0.f);
    if (numSamples == 0) return result;
    const int stereoFrames = numSamples / 2;
    const float framesPerBucket = static_cast<float>(stereoFrames) / resolution;
    float maxRms = 0.f;
    for (int b = 0; b < resolution; ++b) {
        int start = static_cast<int>(b * framesPerBucket);
        int end   = static_cast<int>((b + 1) * framesPerBucket);
        end = std::min(end, stereoFrames);
        float sumSq = 0.f;
        for (int f = start; f < end; ++f) {
            float mono = (pcm[f * 2] + pcm[f * 2 + 1]) * 0.5f;
            sumSq += mono * mono;
        }
        float rms = (end > start) ? std::sqrt(sumSq / (end - start)) : 0.f;
        result[b] = rms;
        maxRms = std::max(maxRms, rms);
    }
    if (maxRms > 0.f) for (auto& v : result) v /= maxRms;
    return result;
}

} // namespace dcmdj
