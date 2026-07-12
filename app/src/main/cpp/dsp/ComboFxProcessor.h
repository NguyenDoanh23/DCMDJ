#pragma once
#include <atomic>
#include <cmath>
#include <cstring>
#include "FilterEffect.h"

namespace dcmdj {

/**
 * Combo FX types — available for X/Y axis assignment.
 */
enum class ComboFxType : int {
    FILTER  = 0,   // LP ↔ HP sweep
    ECHO    = 1,   // Beat-synced delay
    FLANGER = 2,   // LFO-modulated delay
    REVERB  = 3,   // Simple reverb (allpass + comb)
    NOISE   = 4,   // White noise blend
    SPIRAL  = 5    // Rising/falling filter sweep
};

/**
 * ComboFxProcessor — per-deck XY pad effect engine.
 * Processes stereo interleaved audio in-place.
 *
 * Behavior (WeDJ Combo FX style):
 * - Touch XY pad: both effects activate, intensity = distance from center
 * - Release: effects deactivate, smooth fade to dry
 * - X axis controls one effect, Y axis controls another
 * - Center (0.5, 0.5) = fully dry
 * - Edge = full wet for that axis
 *
 * Signal chain: DeckPlayer::render() → PadFxProcessor → ComboFxProcessor → Mixer
 */
class ComboFxProcessor {
public:
    ComboFxProcessor() = default;

    void setup(int sampleRate);

    /** Set effect type for X axis (0-5) */
    void setTypeX(ComboFxType type);

    /** Set effect type for Y axis (0-5) */
    void setTypeY(ComboFxType type);

    /** Activate/deactivate (touch down / touch up) */
    void setActive(bool active);

    /** Update XY position (normalized 0.0–1.0, center = 0.5) */
    void setPosition(float x, float y);

    /** Set BPM for beat-synced effects */
    void setBpm(float bpm);

    /**
     * Process stereo interleaved buffer in-place.
     * @param buffer  interleaved L/R samples
     * @param numFrames  number of stereo frames
     */
    void process(float* buffer, int32_t numFrames);

private:
    int   mSampleRate{48000};
    float mBpm{128.f};

    std::atomic<ComboFxType> mTypeX{ComboFxType::FILTER};
    std::atomic<ComboFxType> mTypeY{ComboFxType::ECHO};
    std::atomic<bool>        mActive{false};
    std::atomic<float>       mPosX{0.5f};
    std::atomic<float>       mPosY{0.5f};

    // Smoothed intensities (0.0 = dry, 1.0 = full wet)
    float mIntensityX{0.f};
    float mIntensityY{0.f};
    float mTargetIntensityX{0.f};
    float mTargetIntensityY{0.f};

    // Anti-click fade
    float mWetGainX{0.f};
    float mWetGainY{0.f};
    static constexpr float kSmoothCoeff = 0.005f;  // ~5ms smoothing at 48kHz

    // ── FILTER state ─────────────────────────────────────────────────────────
    BiquadFilter mFilterL, mFilterR;
    float mFilterCutoff{1000.f};

    // ── ECHO state ───────────────────────────────────────────────────────────
    static constexpr int kEchoBufSize = 96000;  // 2 sec @ 48kHz
    float mEchoBufL[kEchoBufSize]{};
    float mEchoBufR[kEchoBufSize]{};
    int   mEchoWritePos{0};
    int   mEchoDelaySamples{24000};
    static constexpr float kEchoFeedback = 0.45f;
    BiquadFilter mEchoHpfL, mEchoHpfR;

    // ── FLANGER state ────────────────────────────────────────────────────────
    static constexpr int kFlangerBufSize = 2048;
    float mFlangerBufL[kFlangerBufSize]{};
    float mFlangerBufR[kFlangerBufSize]{};
    int   mFlangerWritePos{0};
    float mLfoPhase{0.f};
    static constexpr float kLfoRate    = 0.4f;
    static constexpr float kLfoDepthMs = 2.5f;
    static constexpr float kLfoBaseMs  = 3.0f;
    static constexpr float kFlangerFeedback = 0.55f;

    // ── REVERB state (simple Schroeder) ──────────────────────────────────────
    static constexpr int kRevBufSize = 48000;  // 1 sec @ 48kHz
    float mRevBufL[kRevBufSize]{};
    float mRevBufR[kRevBufSize]{};
    int   mRevWritePos{0};
    // Comb filter delays (in samples @ 48kHz)
    static constexpr int kCombDelays[4] = {1557, 1617, 1491, 1422};
    static constexpr float kCombFeedback = 0.7f;
    // Allpass delays
    static constexpr int kApDelays[2] = {225, 556};
    static constexpr float kApGain = 0.5f;
    float mCombBufL[4][2048]{};
    float mCombBufR[4][2048]{};
    int   mCombPos[4]{};
    float mApBufL[2][1024]{};
    float mApBufR[2][1024]{};
    int   mApPos[2]{};

    // ── NOISE state ──────────────────────────────────────────────────────────
    uint32_t mNoiseState{12345};  // xorshift RNG state

    // ── SPIRAL state ─────────────────────────────────────────────────────────
    BiquadFilter mSpiralL, mSpiralR;
    float mSpiralPhase{0.f};
    static constexpr float kSpiralRate = 0.15f;  // Hz — slow sweep

    // ── Internal helpers ─────────────────────────────────────────────────────
    void processEffect(ComboFxType type, float intensity, float* buffer, int32_t numFrames, bool isX);
    void processFilter(float intensity, float* buffer, int32_t numFrames);
    void processEcho(float intensity, float* buffer, int32_t numFrames);
    void processFlanger(float intensity, float* buffer, int32_t numFrames);
    void processReverb(float intensity, float* buffer, int32_t numFrames);
    void processNoise(float intensity, float* buffer, int32_t numFrames);
    void processSpiral(float intensity, float* buffer, int32_t numFrames);
    void updateEchoDelay();
    float nextNoise();
};

} // namespace dcmdj
