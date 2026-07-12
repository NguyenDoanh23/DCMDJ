#include "PadFxProcessor.h"
#include <algorithm>

namespace dcmdj {

void PadFxProcessor::setup(int sampleRate) {
    mSampleRate = sampleRate;

    // SWEEP: decay speed — go from 20kHz to 200Hz in ~2 seconds
    // Using multiplicative decay per sample: cutoff *= decayFactor each sample
    // 20000 * factor^(sr*2) = 200 → factor = (200/20000)^(1/(sr*2))
    float sweepDurationSamples = static_cast<float>(sampleRate) * 2.f;
    mSweepDecayPerSample = std::pow(kSweepMin / kSweepMax, 1.f / sweepDurationSamples);

    // ECHO: HPF on feedback path (remove bass buildup)
    mEchoHpfL.setup(BiquadFilter::Type::HighPass, 80.f, static_cast<float>(sampleRate), 0.707f);
    mEchoHpfR.setup(BiquadFilter::Type::HighPass, 80.f, static_cast<float>(sampleRate), 0.707f);

    // Initialize delay times
    updateEchoDelay();
    updateTransPhaseInc();

    // Clear buffers
    std::memset(mFlangerBufL, 0, sizeof(mFlangerBufL));
    std::memset(mFlangerBufR, 0, sizeof(mFlangerBufR));
    std::memset(mEchoBufL, 0, sizeof(mEchoBufL));
    std::memset(mEchoBufR, 0, sizeof(mEchoBufR));
}

void PadFxProcessor::setType(PadFxType type) {
    if (mType.load() != type) {
        mType = type;
        // Reset state when switching type
        mSweepCutoff = kSweepMax;
        mLfoPhase = 0.f;
        mTransPhase = 0.f;
        mEchoTailing = false;
    }
}

void PadFxProcessor::setActive(bool active) {
    bool wasActive = mActive.load();
    mActive = active;

    if (active && !wasActive) {
        // Just pressed — reset sweep cutoff to max
        mSweepCutoff = kSweepMax;
        mEchoTailing = false;
    }
    if (!active && wasActive) {
        // Just released
        if (mType.load() == PadFxType::ECHO) {
            // Echo: don't cut immediately, let tail fade
            mEchoTailing = true;
        }
    }
}

void PadFxProcessor::setBpm(float bpm) {
    if (bpm > 0.f && bpm != mBpm) {
        mBpm = bpm;
        updateEchoDelay();
        updateTransPhaseInc();
    }
}

void PadFxProcessor::process(float* buffer, int32_t numFrames) {
    PadFxType type = mType.load();
    bool active = mActive.load();

    // NONE or inactive (except echo tailing) → passthrough
    if (type == PadFxType::NONE) return;
    if (!active && !mEchoTailing && mWetGain <= 0.001f) return;

    switch (type) {
        case PadFxType::SWEEP:   processSweep(buffer, numFrames);   break;
        case PadFxType::FLANGER: processFlanger(buffer, numFrames); break;
        case PadFxType::ECHO:    processEcho(buffer, numFrames);    break;
        case PadFxType::TRANS:   processTrans(buffer, numFrames);   break;
        default: break;
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// SWEEP — Biquad LPF with decaying cutoff
// ─────────────────────────────────────────────────────────────────────────────
void PadFxProcessor::processSweep(float* buffer, int32_t numFrames) {
    bool active = mActive.load();
    float sr = static_cast<float>(mSampleRate);

    // Update wet gain (smooth fade in/out)
    float targetWet = active ? 1.f : 0.f;

    for (int i = 0; i < numFrames; ++i) {
        // Smooth wet gain
        mWetGain += (targetWet - mWetGain) * kFadeSpeed;

        if (mWetGain < 0.001f) {
            // Fully dry — skip processing
            continue;
        }

        // Decay cutoff while active
        if (active) {
            mSweepCutoff *= mSweepDecayPerSample;
            if (mSweepCutoff < kSweepMin) mSweepCutoff = kSweepMin;
        } else {
            // Release: sweep back up quickly
            mSweepCutoff *= 1.001f;
            if (mSweepCutoff > kSweepMax) mSweepCutoff = kSweepMax;
        }

        // Update filter coefficients every 64 samples (avoid per-sample overhead)
        if ((i & 63) == 0) {
            mSweepL.setup(BiquadFilter::Type::LowPass, mSweepCutoff, sr, kSweepQ);
            mSweepR.setup(BiquadFilter::Type::LowPass, mSweepCutoff, sr, kSweepQ);
        }

        float dryL = buffer[i * 2];
        float dryR = buffer[i * 2 + 1];
        float wetL = mSweepL.process(dryL);
        float wetR = mSweepR.process(dryR);

        buffer[i * 2]     = dryL + (wetL - dryL) * mWetGain;
        buffer[i * 2 + 1] = dryR + (wetR - dryR) * mWetGain;
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// FLANGER — LFO-modulated delay line + feedback
// ─────────────────────────────────────────────────────────────────────────────
void PadFxProcessor::processFlanger(float* buffer, int32_t numFrames) {
    bool active = mActive.load();
    float targetWet = active ? kFlangerWet : 0.f;
    float sr = static_cast<float>(mSampleRate);
    float lfoInc = kLfoRate / sr;

    for (int i = 0; i < numFrames; ++i) {
        mWetGain += (targetWet - mWetGain) * kFadeSpeed;

        float dryL = buffer[i * 2];
        float dryR = buffer[i * 2 + 1];

        // Write to delay buffer (with feedback)
        int readBack = (mFlangerWritePos - 1 + kFlangerBufSize) % kFlangerBufSize;
        mFlangerBufL[mFlangerWritePos] = dryL + mFlangerBufL[readBack] * kFlangerFeedback;
        mFlangerBufR[mFlangerWritePos] = dryR + mFlangerBufR[readBack] * kFlangerFeedback;

        // LFO → delay time
        float lfoVal = std::sin(2.f * static_cast<float>(M_PI) * mLfoPhase);
        float delayMs = kLfoBaseMs + lfoVal * kLfoDepthMs;
        float delaySamples = delayMs * 0.001f * sr;

        // Read from delay buffer with linear interpolation
        float readPos = static_cast<float>(mFlangerWritePos) - delaySamples;
        if (readPos < 0.f) readPos += static_cast<float>(kFlangerBufSize);
        int idx0 = static_cast<int>(readPos) % kFlangerBufSize;
        int idx1 = (idx0 + 1) % kFlangerBufSize;
        float frac = readPos - std::floor(readPos);

        float delayedL = mFlangerBufL[idx0] + frac * (mFlangerBufL[idx1] - mFlangerBufL[idx0]);
        float delayedR = mFlangerBufR[idx0] + frac * (mFlangerBufR[idx1] - mFlangerBufR[idx0]);

        // Mix
        buffer[i * 2]     = dryL + (delayedL - dryL) * mWetGain;
        buffer[i * 2 + 1] = dryR + (delayedR - dryR) * mWetGain;

        // Advance LFO
        if (active) {
            mLfoPhase += lfoInc;
            if (mLfoPhase >= 1.f) mLfoPhase -= 1.f;
        }

        mFlangerWritePos = (mFlangerWritePos + 1) % kFlangerBufSize;
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ECHO — Beat-synced delay with feedback + HPF
// ─────────────────────────────────────────────────────────────────────────────
void PadFxProcessor::processEcho(float* buffer, int32_t numFrames) {
    bool active = mActive.load();
    // Echo: wet stays up while active OR tailing
    float targetWet = (active || mEchoTailing) ? kEchoWet : 0.f;

    for (int i = 0; i < numFrames; ++i) {
        mWetGain += (targetWet - mWetGain) * kFadeSpeed;

        float dryL = buffer[i * 2];
        float dryR = buffer[i * 2 + 1];

        // Read from delay buffer
        int readPos = (mEchoWritePos - mEchoDelaySamples + kEchoBufSize) % kEchoBufSize;
        if (readPos < 0) readPos += kEchoBufSize;
        float echoL = mEchoBufL[readPos];
        float echoR = mEchoBufR[readPos];

        // HPF on feedback to prevent bass buildup
        float fbL = mEchoHpfL.process(echoL) * kEchoFeedback;
        float fbR = mEchoHpfR.process(echoR) * kEchoFeedback;

        // Write to delay buffer: input + feedback (only feed input when active)
        if (active) {
            mEchoBufL[mEchoWritePos] = dryL + fbL;
            mEchoBufR[mEchoWritePos] = dryR + fbR;
        } else {
            // Tailing: no new input, only feedback recirculates
            mEchoBufL[mEchoWritePos] = fbL;
            mEchoBufR[mEchoWritePos] = fbR;
        }

        mEchoWritePos = (mEchoWritePos + 1) % kEchoBufSize;

        // Mix echo into output
        buffer[i * 2]     = dryL + echoL * mWetGain;
        buffer[i * 2 + 1] = dryR + echoR * mWetGain;

        // Check if echo tail has faded enough to stop
        if (mEchoTailing && !active) {
            float energy = echoL * echoL + echoR * echoR;
            if (energy < 1e-8f) {
                mEchoTailing = false;
                targetWet = 0.f;
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// TRANS — Volume gate synced to beat subdivision
// ─────────────────────────────────────────────────────────────────────────────
void PadFxProcessor::processTrans(float* buffer, int32_t numFrames) {
    bool active = mActive.load();
    float targetWet = active ? 1.f : 0.f;

    for (int i = 0; i < numFrames; ++i) {
        mWetGain += (targetWet - mWetGain) * kFadeSpeed;

        if (mWetGain < 0.001f) continue;

        // Gate value: 0 or 1 based on phase within subdivision
        float gateRaw = (mTransPhase < kTransDuty) ? 1.f : 0.f;

        // Smooth gate to avoid clicks (simple one-pole)
        // We use the gate directly but with the wet mix providing the fade
        float gate = 1.f - (1.f - gateRaw) * mWetGain;

        buffer[i * 2]     *= gate;
        buffer[i * 2 + 1] *= gate;

        // Advance phase
        if (active) {
            mTransPhase += mTransPhaseInc;
            if (mTransPhase >= 1.f) mTransPhase -= 1.f;
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────────────────────────────────────
void PadFxProcessor::updateEchoDelay() {
    if (mBpm <= 0.f) return;
    // 1 beat in samples: (60/BPM) * sampleRate
    float beatSec = 60.f / mBpm;
    mEchoDelaySamples = static_cast<int>(beatSec * static_cast<float>(mSampleRate));
    // Clamp to buffer size
    if (mEchoDelaySamples >= kEchoBufSize) mEchoDelaySamples = kEchoBufSize - 1;
    if (mEchoDelaySamples < 1) mEchoDelaySamples = 1;
}

void PadFxProcessor::updateTransPhaseInc() {
    if (mBpm <= 0.f || mSampleRate <= 0) return;
    // Phase increment per sample for 1/4 beat (16th note) gate cycle
    // Frequency of gate = BPM/60 * subdivision
    float gateFreq = (mBpm / 60.f) * kTransSubdivision;
    mTransPhaseInc = gateFreq / static_cast<float>(mSampleRate);
}

} // namespace dcmdj
