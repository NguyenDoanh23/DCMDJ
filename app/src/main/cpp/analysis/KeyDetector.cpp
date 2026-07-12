#include "KeyDetector.h"
#include <cmath>
#include <algorithm>
#include <android/log.h>

#define LOG_TAG "KeyDetector"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace dcmdj {

// Krumhansl-Kessler key profiles
static const float kMajorProfile[12] = {
    6.35f, 2.23f, 3.48f, 2.33f, 4.38f, 4.09f,
    2.52f, 5.19f, 2.39f, 3.66f, 2.29f, 2.88f
};
static const float kMinorProfile[12] = {
    6.33f, 2.68f, 3.52f, 5.38f, 2.60f, 3.53f,
    2.54f, 4.75f, 3.98f, 2.69f, 3.34f, 3.17f
};

static const char* kNoteNames[12] = {
    "C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"
};

// Camelot wheel mapping
static const char* kCamelotMajor[12] = {
    "8B", "3B", "10B", "5B", "12B", "7B", "2B", "9B", "4B", "11B", "6B", "1B"
};
static const char* kCamelotMinor[12] = {
    "5A", "12A", "7A", "2A", "9A", "4A", "11A", "6A", "1A", "8A", "3A", "10A"
};

// Pearson correlation
static float correlate(const float a[12], const float b[12]) {
    float sumA = 0, sumB = 0;
    for (int i = 0; i < 12; ++i) { sumA += a[i]; sumB += b[i]; }
    float meanA = sumA / 12.f, meanB = sumB / 12.f;

    float num = 0, denA = 0, denB = 0;
    for (int i = 0; i < 12; ++i) {
        float da = a[i] - meanA, db = b[i] - meanB;
        num += da * db;
        denA += da * da;
        denB += db * db;
    }
    float den = std::sqrt(denA * denB);
    return (den > 0.f) ? num / den : 0.f;
}

// Compute chroma vector from PCM using simple spectral folding
void KeyDetector::computeChroma(const float* pcm, int numSamples, int sampleRate,
                                 float chroma[12]) {
    for (int i = 0; i < 12; ++i) chroma[i] = 0.f;

    const int stereoFrames = numSamples / 2;
    const int hopSize = 4096;
    const float freqRes = static_cast<float>(sampleRate) / hopSize;

    // Simple energy-based chroma: for each hop, compute energy in each pitch class
    for (int hop = 0; hop + hopSize <= stereoFrames; hop += hopSize) {
        // Mix to mono
        float mono[4096];
        for (int i = 0; i < hopSize; ++i) {
            mono[i] = (pcm[(hop + i) * 2] + pcm[(hop + i) * 2 + 1]) * 0.5f;
        }

        // Simple DFT at specific frequencies for each pitch class (A4=440Hz)
        for (int note = 0; note < 12; ++note) {
            float energy = 0.f;
            // Check octaves 2-6
            for (int octave = 2; octave <= 6; ++octave) {
                float freq = 440.f * std::pow(2.f, (note - 9 + (octave - 4) * 12) / 12.f);
                // Goertzel-like: compute magnitude at this frequency
                float w = 2.f * M_PI * freq / sampleRate;
                float cosW = std::cos(w), sinW = std::sin(w);
                float s0 = 0, s1 = 0, s2 = 0;
                for (int i = 0; i < hopSize; ++i) {
                    s0 = mono[i] + 2.f * cosW * s1 - s2;
                    s2 = s1; s1 = s0;
                }
                float mag = std::sqrt(s1 * s1 + s2 * s2 - 2.f * cosW * s1 * s2);
                energy += mag;
            }
            chroma[note] += energy;
        }
    }

    // Normalize
    float maxC = *std::max_element(chroma, chroma + 12);
    if (maxC > 0.f) for (int i = 0; i < 12; ++i) chroma[i] /= maxC;
}

KeyResult KeyDetector::detect(const float* pcm, int numSamples, int sampleRate) {
    if (numSamples < sampleRate * 2) {  // need at least 1 second
        return {.key = "--", .camelot = "--", .confidence = 0.f, .ok = false};
    }

    float chroma[12];
    computeChroma(pcm, numSamples, sampleRate, chroma);

    // Correlate with all 24 keys (12 major + 12 minor)
    float bestCorr = -2.f;
    int   bestNote = 0;
    bool  bestMajor = true;

    for (int root = 0; root < 12; ++root) {
        // Rotate profile to match root
        float rotatedMajor[12], rotatedMinor[12];
        for (int i = 0; i < 12; ++i) {
            rotatedMajor[i] = kMajorProfile[(i + 12 - root) % 12];
            rotatedMinor[i] = kMinorProfile[(i + 12 - root) % 12];
        }

        float corrMaj = correlate(chroma, rotatedMajor);
        float corrMin = correlate(chroma, rotatedMinor);

        if (corrMaj > bestCorr) { bestCorr = corrMaj; bestNote = root; bestMajor = true; }
        if (corrMin > bestCorr) { bestCorr = corrMin; bestNote = root; bestMajor = false; }
    }

    std::string keyStr = std::string(kNoteNames[bestNote]) + (bestMajor ? "" : "m");
    std::string camelot = bestMajor ? kCamelotMajor[bestNote] : kCamelotMinor[bestNote];

    LOGI("Key detected: %s (%s), confidence=%.3f", keyStr.c_str(), camelot.c_str(), bestCorr);
    return {.key = keyStr, .camelot = camelot, .confidence = bestCorr, .ok = true};
}

} // namespace dcmdj
