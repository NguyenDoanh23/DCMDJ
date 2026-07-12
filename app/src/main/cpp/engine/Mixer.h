#pragma once
#include <atomic>
#include <string>
#include <cstdint>
#include <cstdio>
#include "../dsp/FilterEffect.h"

namespace dcmdj {

/**
 * Stereo mixer: crossfader, per-channel gain, master gain, EQ, filter mix.
 * Also handles WAV recording of the master output.
 *
 * Filter Mix mode (like Traktor/djay Pro/rekordbox):
 * When enabled, the crossfader controls resonant LP/HP filters per deck
 * instead of simple volume crossfade. Moving crossfader right applies LP
 * to deck A (muffles it) while deck B stays full. Moving left does the
 * opposite. At center, both decks are full frequency with equal power.
 */
class Mixer {
public:
    Mixer();
    ~Mixer();

    void setCrossfader(float value);
    void setGain(int deckIndex, float gain);
    void setMasterGain(float gain);
    void setFilterMix(float value);

    /** Enable/disable Filter Mix mode on the crossfader */
    void setFilterMixEnabled(bool enabled);

    /** Set filter resonance (Q) for filter mix. range: 0.5–4.0 */
    void setFilterMixResonance(float q);

    /** Set EQ band gain. band: 0=low, 1=mid, 2=high. gain: 0.0–1.5 */
    void setEqBand(int deckIndex, int band, float gain);

    void process(
        const float* bufA,
        const float* bufB,
        float*       output,
        int32_t      numFrames,
        int32_t      channelCount);

    bool startRecording(const char* outputPath);
    void stopRecording();

private:
    std::atomic<float> mCrossfader{0.5f};
    std::atomic<float> mGainA{1.f};
    std::atomic<float> mGainB{1.f};
    std::atomic<float> mMasterGain{1.f};
    std::atomic<float> mFilterMix{0.5f};

    // EQ per deck: [deck][band] — 0=low, 1=mid, 2=high
    std::atomic<float> mEqGain[2][3] = {
        {{1.f}, {1.f}, {1.f}},
        {{1.f}, {1.f}, {1.f}}
    };
    // Biquad filters: [deck][band][channel L/R]
    BiquadFilter mEqFilters[2][3][2];  // [deckIdx][bandIdx][L=0/R=1]
    bool mEqInitialized{false};

    void initEq(int sampleRate);

    // Recording
    FILE*    mRecordFile{nullptr};
    uint32_t mRecordSampleCount{0};
    void writeWavHeader(FILE* f, int sampleRate, int channels);
    void finaliseWavHeader(FILE* f, uint32_t sampleCount);

    // ── Filter Mix mode ───────────────────────────────────────────────────────
    // When enabled, crossfader drives per-deck resonant filters instead of
    // simple volume crossfade.
    std::atomic<bool>  mFilterMixEnabled{false};
    std::atomic<float> mFilterMixQ{1.2f};  // resonance (Q factor)

    // Per-deck filter mix biquads: [deck][L/R]
    BiquadFilter mFilterMixLP[2][2];  // Low-pass per deck per channel
    BiquadFilter mFilterMixHP[2][2];  // High-pass per deck per channel
    float mFilterMixCutoffA{20000.f}; // current cutoff for deck A
    float mFilterMixCutoffB{20000.f}; // current cutoff for deck B
    float mSampleRate{48000.f};

    // Smoothing for cutoff to avoid zipper noise
    float mSmoothedCutoffA{20000.f};
    float mSmoothedCutoffB{20000.f};

    // Legacy filter mix state (used when filter mix mode is OFF)
    float mLpStateL{0.f}, mLpStateR{0.f};
};

} // namespace dcmdj
