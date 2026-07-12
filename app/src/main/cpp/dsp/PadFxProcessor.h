#pragma once
#include <atomic>
#include <cmath>
#include <cstring>
#include "FilterEffect.h"

namespace dcmdj {

/**
 * Pad FX types — matching WeDJ default set.
 */
enum class PadFxType : int {
    NONE    = 0,
    SWEEP   = 1,
    FLANGER = 2,
    ECHO    = 3,
    TRANS   = 4
};

/**
 * PadFxProcessor — per-deck pad FX engine.
 * Processes stereo interleaved audio in-place.
 *
 * Behavior (WeDJ style):
 * - Press & Hold: FX active (wet)
 * - Release: FX off (dry), except echo tail fades naturally
 *
 * Signal chain: DeckPlayer::render() → PadFxProcessor::process() → Mixer
 */
class PadFxProcessor {
public:
    PadFxProcessor() = default;

    void setup(int sampleRate);

    /** Set which FX type is loaded on this deck's pad */
    void setType(PadFxType type);

    /** Press (true) or release (false) the pad */
    void setActive(bool active);

    /** Set BPM for beat-synced effects (echo, trans) */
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

    std::atomic<PadFxType> mType{PadFxType::NONE};
    std::atomic<bool>      mActive{false};

    // ── Anti-click fade ──────────────────────────────────────────────────────
    float mWetGain{0.f};          // current wet level (smoothed)
    static constexpr float kFadeSpeed = 0.002f;  // ~2ms fade at 48kHz

    // ── SWEEP state ──────────────────────────────────────────────────────────
    BiquadFilter mSweepL, mSweepR;
    float mSweepCutoff{20000.f};
    static constexpr float kSweepMin = 200.f;
    static constexpr float kSweepMax = 20000.f;
    static constexpr float kSweepQ   = 2.0f;
    float mSweepDecayPerSample{0.f};  // computed in setup()

    // ── FLANGER state ────────────────────────────────────────────────────────
    static constexpr int kFlangerBufSize = 2048;  // ~42ms @ 48kHz
    float mFlangerBufL[kFlangerBufSize]{};
    float mFlangerBufR[kFlangerBufSize]{};
    int   mFlangerWritePos{0};
    float mLfoPhase{0.f};
    static constexpr float kLfoRate     = 0.3f;   // Hz
    static constexpr float kLfoDepthMs  = 2.0f;   // ms
    static constexpr float kLfoBaseMs   = 2.5f;   // center delay ms
    static constexpr float kFlangerFeedback = 0.5f;
    static constexpr float kFlangerWet  = 0.5f;

    // ── ECHO state ───────────────────────────────────────────────────────────
    static constexpr int kEchoBufSize = 96000;  // 2 sec @ 48kHz
    float mEchoBufL[kEchoBufSize]{};
    float mEchoBufR[kEchoBufSize]{};
    int   mEchoWritePos{0};
    int   mEchoDelaySamples{24000};  // 1 beat @ 120 BPM, 48kHz
    static constexpr float kEchoFeedback = 0.5f;
    static constexpr float kEchoWet      = 0.5f;
    bool  mEchoTailing{false};  // true after release — let tail fade
    BiquadFilter mEchoHpfL, mEchoHpfR;  // HPF on feedback path

    // ── TRANS state ──────────────────────────────────────────────────────────
    float mTransPhase{0.f};
    float mTransPhaseInc{0.f};  // computed from BPM
    static constexpr float kTransSubdivision = 4.f;  // 16th notes
    static constexpr float kTransDuty = 0.5f;
    static constexpr float kTransSmoothSamples = 96.f;  // ~2ms @ 48kHz

    // ── Internal helpers ─────────────────────────────────────────────────────
    void processSweep(float* buffer, int32_t numFrames);
    void processFlanger(float* buffer, int32_t numFrames);
    void processEcho(float* buffer, int32_t numFrames);
    void processTrans(float* buffer, int32_t numFrames);
    void updateEchoDelay();
    void updateTransPhaseInc();
};

} // namespace dcmdj
