#include "BpmDetector.h"
#include <cmath>
#include <algorithm>
#include <numeric>
#include <vector>
#include <android/log.h>

#define LOG_TAG "BpmDetector"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace dcmdj {

// ── Onset envelope ────────────────────────────────────────────────────────────
std::vector<float> BpmDetector::computeOnsetEnvelope(
    const float* pcm, int numSamples, int /*sampleRate*/, int hopSize)
{
    std::vector<float> envelope;
    const int stereoFrames = numSamples / 2;
    envelope.reserve(stereoFrames / hopSize);

    float prevEnergy = 0.f;
    for (int i = 0; i + hopSize <= stereoFrames; i += hopSize) {
        float energy = 0.f;
        for (int j = 0; j < hopSize; ++j) {
            float mono = (pcm[(i + j) * 2] + pcm[(i + j) * 2 + 1]) * 0.5f;
            energy += mono * mono;
        }
        energy /= hopSize;
        // Half-wave rectified spectral flux
        float onset = std::max(0.f, energy - prevEnergy);
        envelope.push_back(std::sqrt(onset));
        prevEnergy = energy;
    }
    return envelope;
}

// ── Autocorrelation BPM with multi-candidate scoring ──────────────────────────
float BpmDetector::autocorrelationBpm(const std::vector<float>& envelope,
                                       float envSampleRate) {
    const int n = static_cast<int>(envelope.size());

    // Search range: 50–200 BPM (wider to catch raw peaks before normalization)
    const int lagMin = static_cast<int>(envSampleRate * 60.f / 200.f);
    const int lagMax = static_cast<int>(envSampleRate * 60.f / 50.f);

    // Collect all correlation values
    struct Candidate { int lag; float corr; };
    std::vector<Candidate> candidates;
    candidates.reserve(lagMax - lagMin);

    for (int lag = lagMin; lag <= lagMax && lag < n; ++lag) {
        float corr = 0.f;
        int   cnt  = n - lag;
        for (int i = 0; i < cnt; ++i) {
            corr += envelope[i] * envelope[i + lag];
        }
        corr /= cnt;
        candidates.push_back({lag, corr});
    }

    // Sort by correlation descending
    std::sort(candidates.begin(), candidates.end(),
        [](const Candidate& a, const Candidate& b) { return a.corr > b.corr; });

    if (candidates.empty()) return 120.f;

    // Take raw best BPM
    float rawBpm = 60.f * envSampleRate / static_cast<float>(candidates[0].lag);

    // Generate 3 candidates: raw, raw×2, raw/2
    float finalCandidates[3] = { rawBpm, rawBpm * 2.f, rawBpm / 2.f };
    float bestBpm = rawBpm;
    float bestScore = -1.f;

    for (float candBpm : finalCandidates) {
        if (candBpm < 60.f || candBpm > 200.f) continue;

        // Cross-correlate envelope with ideal pulse train at this BPM
        float score = crossCorrelateWithPulseTrain(envelope, envSampleRate, candBpm);

        // Tempo prior: Gaussian centered at 128 BPM (EDM sweet spot), σ=0.5 octaves
        float logRatio = std::log2(candBpm / 128.f);
        float prior = std::exp(-logRatio * logRatio / (2.f * 0.5f * 0.5f));
        score *= prior;

        // Bonus for common DJ ranges
        if (candBpm >= 120.f && candBpm <= 145.f) score *= 1.15f;  // house/techno
        if (candBpm >= 85.f  && candBpm <= 100.f) score *= 1.05f;  // hip-hop
        if (candBpm >= 170.f && candBpm <= 180.f) score *= 1.05f;  // DnB

        if (score > bestScore) {
            bestScore = score;
            bestBpm   = candBpm;
        }
    }

    // Final normalization: force into 70-180 range
    while (bestBpm > 180.f) bestBpm /= 2.f;
    while (bestBpm <  70.f) bestBpm *= 2.f;

    return bestBpm;
}

// ── Pulse train cross-correlation ─────────────────────────────────────────────
float BpmDetector::crossCorrelateWithPulseTrain(
    const std::vector<float>& envelope, float envSampleRate, float bpm)
{
    const int n = static_cast<int>(envelope.size());
    const float beatHops = envSampleRate * 60.f / bpm;
    if (beatHops <= 0.f) return 0.f;

    // Try multiple phase offsets, pick the best
    const int phaseSteps = 8;
    float bestCorr = 0.f;

    for (int p = 0; p < phaseSteps; ++p) {
        float phase = (static_cast<float>(p) / phaseSteps) * beatHops;
        float corr = 0.f;
        int   hits = 0;

        for (float pos = phase; pos < n; pos += beatHops) {
            int idx = static_cast<int>(pos);
            if (idx >= 0 && idx < n) {
                corr += envelope[idx];
                hits++;
            }
        }
        if (hits > 0) corr /= hits;
        bestCorr = std::max(bestCorr, corr);
    }

    return bestCorr;
}

// ── First beat estimation ─────────────────────────────────────────────────────
int64_t BpmDetector::estimateFirstBeat(const std::vector<float>& envelope,
                                        float envSampleRate, float bpm) {
    if (bpm <= 0.f) return 0;
    const float beatHops = envSampleRate * 60.f / bpm;
    const int   n        = static_cast<int>(envelope.size());

    // Find the hop with highest onset energy in the first 4 beats
    const int searchEnd = std::min(static_cast<int>(beatHops * 4), n);
    int bestHop = 0;
    float bestVal = 0.f;
    for (int i = 0; i < searchEnd; ++i) {
        if (envelope[i] > bestVal) {
            bestVal = envelope[i];
            bestHop = i;
        }
    }
    // Convert hop index → ms
    return static_cast<int64_t>(bestHop / envSampleRate * 1000.f);
}

// ── Public API ────────────────────────────────────────────────────────────────
BpmResult BpmDetector::detect(const float* pcm, int numSamples, int sampleRate) {
    if (numSamples < sampleRate) {  // < 0.5 sec
        return {.bpm = 120.f, .firstBeatMs = 0, .ok = false};
    }

    const int hopSize = 512;
    const float envSr = static_cast<float>(sampleRate) / hopSize;

    auto envelope = computeOnsetEnvelope(pcm, numSamples, sampleRate, hopSize);
    if (envelope.size() < 4) {
        return {.bpm = 120.f, .firstBeatMs = 0, .ok = false};
    }

    float bpm         = autocorrelationBpm(envelope, envSr);
    int64_t firstBeat = estimateFirstBeat(envelope, envSr, bpm);

    LOGI("BPM detected: %.2f, firstBeat: %lld ms", bpm, (long long)firstBeat);
    return {.bpm = bpm, .firstBeatMs = firstBeat, .ok = true};
}

} // namespace dcmdj
