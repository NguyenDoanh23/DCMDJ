#include "ComboFxProcessor.h"
#include <algorithm>
#include <cmath>

namespace dcmdj {

void ComboFxProcessor::setup(int sampleRate) {
    mSampleRate = sampleRate;

    // Echo HPF on feedback
    mEchoHpfL.setup(BiquadFilter::Type::HighPass, 100.f, static_cast<float>(sampleRate), 0.707f);
    mEchoHpfR.setup(BiquadFilter::Type::HighPass, 100.f, static_cast<float>(sampleRate), 0.707f);

    updateEchoDelay();

    // Clear all buffers
    std::memset(mEchoBufL, 0, sizeof(mEchoBufL));
    std::memset(mEchoBufR, 0, sizeof(mEchoBufR));
    std::memset(mFlangerBufL, 0, sizeof(mFlangerBufL));
    std::memset(mFlangerBufR, 0, sizeof(mFlangerBufR));
    std::memset(mRevBufL, 0, sizeof(mRevBufL));
    std::memset(mRevBufR, 0, sizeof(mRevBufR));
    for (int i = 0; i < 4; ++i) {
        std::memset(mCombBufL[i], 0, sizeof(mCombBufL[i]));
        std::memset(mCombBufR[i], 0, sizeof(mCombBufR[i]));
        mCombPos[i] = 0;
    }
    for (int i = 0; i < 2; ++i) {
        std::memset(mApBufL[i], 0, sizeof(mApBufL[i]));
        std::memset(mApBufR[i], 0, sizeof(mApBufR[i]));
        mApPos[i] = 0;
    }
}

void ComboFxProcessor::setTypeX(ComboFxType type) { mTypeX = type; }
void ComboFxProcessor::setTypeY(ComboFxType type) { mTypeY = type; }

void ComboFxProcessor::setActive(bool active) { mActive = active; }

void ComboFxProcessor::setPosition(float x, float y) {
    mPosX = std::max(0.f, std::min(1.f, x));
    mPosY = std::max(0.f, std::min(1.f, y));
}

void ComboFxProcessor::setBpm(float bpm) {
    if (bpm > 0.f && bpm != mBpm) {
        mBpm = bpm;
        updateEchoDelay();
    }
}

void ComboFxProcessor::process(float* buffer, int32_t numFrames) {
    bool active = mActive.load();

    // Compute target intensities from position
    if (active) {
        float px = mPosX.load();
        float py = mPosY.load();
        mTargetIntensityX = std::abs(px - 0.5f) * 2.f;
        mTargetIntensityY = std::abs(py - 0.5f) * 2.f;
    } else {
        mTargetIntensityX = 0.f;
        mTargetIntensityY = 0.f;
    }

    // Early exit if fully inactive and already faded
    if (!active && mIntensityX < 0.001f && mIntensityY < 0.001f) return;

    // Smooth intensities
    for (int i = 0; i < numFrames; ++i) {
        mIntensityX += (mTargetIntensityX - mIntensityX) * kSmoothCoeff;
        mIntensityY += (mTargetIntensityY - mIntensityY) * kSmoothCoeff;
    }

    // Clamp
    float intX = std::max(0.f, std::min(1.f, mIntensityX));
    float intY = std::max(0.f, std::min(1.f, mIntensityY));

    // Process X-axis effect
    if (intX > 0.001f) {
        processEffect(mTypeX.load(), intX, buffer, numFrames, true);
    }

    // Process Y-axis effect
    if (intY > 0.001f) {
        processEffect(mTypeY.load(), intY, buffer, numFrames, false);
    }
}

void ComboFxProcessor::processEffect(ComboFxType type, float intensity, float* buffer, int32_t numFrames, bool /*isX*/) {
    switch (type) {
        case ComboFxType::FILTER:  processFilter(intensity, buffer, numFrames);  break;
        case ComboFxType::ECHO:    processEcho(intensity, buffer, numFrames);    break;
        case ComboFxType::FLANGER: processFlanger(intensity, buffer, numFrames); break;
        case ComboFxType::REVERB:  processReverb(intensity, buffer, numFrames);  break;
        case ComboFxType::NOISE:   processNoise(intensity, buffer, numFrames);   break;
        case ComboFxType::SPIRAL:  processSpiral(intensity, buffer, numFrames);  break;
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// FILTER — LP/HP sweep based on intensity (0=flat, 1=extreme cut)
// ─────────────────────────────────────────────────────────────────────────────
void ComboFxProcessor::processFilter(float intensity, float* buffer, int32_t numFrames) {
    float sr = static_cast<float>(mSampleRate);
    // Map intensity to cutoff: 0 = 20kHz (flat), 1 = 200Hz (heavy LP)
    float cutoff = 20000.f * std::pow(200.f / 20000.f, intensity);
    cutoff = std::max(80.f, std::min(20000.f, cutoff));

    mFilterL.setup(BiquadFilter::Type::LowPass, cutoff, sr, 1.5f);
    mFilterR.setup(BiquadFilter::Type::LowPass, cutoff, sr, 1.5f);

    for (int i = 0; i < numFrames; ++i) {
        float dryL = buffer[i * 2];
        float dryR = buffer[i * 2 + 1];
        float wetL = mFilterL.process(dryL);
        float wetR = mFilterR.process(dryR);
        buffer[i * 2]     = dryL + (wetL - dryL) * intensity;
        buffer[i * 2 + 1] = dryR + (wetR - dryR) * intensity;
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ECHO — Beat-synced delay, wet mix proportional to intensity
// ─────────────────────────────────────────────────────────────────────────────
void ComboFxProcessor::processEcho(float intensity, float* buffer, int32_t numFrames) {
    float wet = intensity * 0.6f;
    float feedback = kEchoFeedback * intensity;

    for (int i = 0; i < numFrames; ++i) {
        float dryL = buffer[i * 2];
        float dryR = buffer[i * 2 + 1];

        int readPos = (mEchoWritePos - mEchoDelaySamples + kEchoBufSize) % kEchoBufSize;
        float echoL = mEchoBufL[readPos];
        float echoR = mEchoBufR[readPos];

        float fbL = mEchoHpfL.process(echoL) * feedback;
        float fbR = mEchoHpfR.process(echoR) * feedback;

        mEchoBufL[mEchoWritePos] = dryL + fbL;
        mEchoBufR[mEchoWritePos] = dryR + fbR;
        mEchoWritePos = (mEchoWritePos + 1) % kEchoBufSize;

        buffer[i * 2]     = dryL + echoL * wet;
        buffer[i * 2 + 1] = dryR + echoR * wet;
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// FLANGER — LFO-modulated delay, depth proportional to intensity
// ─────────────────────────────────────────────────────────────────────────────
void ComboFxProcessor::processFlanger(float intensity, float* buffer, int32_t numFrames) {
    float sr = static_cast<float>(mSampleRate);
    float lfoInc = kLfoRate / sr;
    float wet = intensity * 0.6f;
    float depth = kLfoDepthMs * intensity;

    for (int i = 0; i < numFrames; ++i) {
        float dryL = buffer[i * 2];
        float dryR = buffer[i * 2 + 1];

        mFlangerBufL[mFlangerWritePos] = dryL + mFlangerBufL[(mFlangerWritePos - 1 + kFlangerBufSize) % kFlangerBufSize] * kFlangerFeedback * intensity;
        mFlangerBufR[mFlangerWritePos] = dryR + mFlangerBufR[(mFlangerWritePos - 1 + kFlangerBufSize) % kFlangerBufSize] * kFlangerFeedback * intensity;

        float lfoVal = std::sin(2.f * static_cast<float>(M_PI) * mLfoPhase);
        float delayMs = kLfoBaseMs + lfoVal * depth;
        float delaySamples = delayMs * 0.001f * sr;

        float readPos = static_cast<float>(mFlangerWritePos) - delaySamples;
        if (readPos < 0.f) readPos += static_cast<float>(kFlangerBufSize);
        int idx0 = static_cast<int>(readPos) % kFlangerBufSize;
        int idx1 = (idx0 + 1) % kFlangerBufSize;
        float frac = readPos - std::floor(readPos);

        float delayedL = mFlangerBufL[idx0] + frac * (mFlangerBufL[idx1] - mFlangerBufL[idx0]);
        float delayedR = mFlangerBufR[idx0] + frac * (mFlangerBufR[idx1] - mFlangerBufR[idx0]);

        buffer[i * 2]     = dryL + (delayedL - dryL) * wet;
        buffer[i * 2 + 1] = dryR + (delayedR - dryR) * wet;

        mLfoPhase += lfoInc;
        if (mLfoPhase >= 1.f) mLfoPhase -= 1.f;
        mFlangerWritePos = (mFlangerWritePos + 1) % kFlangerBufSize;
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// REVERB — Simple Schroeder reverb (4 comb + 2 allpass)
// ─────────────────────────────────────────────────────────────────────────────
void ComboFxProcessor::processReverb(float intensity, float* buffer, int32_t numFrames) {
    float wet = intensity * 0.5f;
    float feedback = kCombFeedback + intensity * 0.15f;  // 0.7 – 0.85

    for (int i = 0; i < numFrames; ++i) {
        float inputL = buffer[i * 2];
        float inputR = buffer[i * 2 + 1];
        float combOutL = 0.f, combOutR = 0.f;

        // 4 parallel comb filters
        for (int c = 0; c < 4; ++c) {
            int delay = kCombDelays[c];
            int readPos = (mCombPos[c] - delay + 2048) % 2048;
            float outL = mCombBufL[c][readPos];
            float outR = mCombBufR[c][readPos];
            mCombBufL[c][mCombPos[c]] = inputL + outL * feedback;
            mCombBufR[c][mCombPos[c]] = inputR + outR * feedback;
            mCombPos[c] = (mCombPos[c] + 1) % 2048;
            combOutL += outL;
            combOutR += outR;
        }
        combOutL *= 0.25f;
        combOutR *= 0.25f;

        // 2 series allpass filters
        for (int a = 0; a < 2; ++a) {
            int delay = kApDelays[a];
            int readPos = (mApPos[a] - delay + 1024) % 1024;
            float bufL = mApBufL[a][readPos];
            float bufR = mApBufR[a][readPos];
            float outL = -kApGain * combOutL + bufL;
            float outR = -kApGain * combOutR + bufR;
            mApBufL[a][mApPos[a]] = combOutL + kApGain * outL;
            mApBufR[a][mApPos[a]] = combOutR + kApGain * outR;
            mApPos[a] = (mApPos[a] + 1) % 1024;
            combOutL = outL;
            combOutR = outR;
        }

        buffer[i * 2]     = inputL + combOutL * wet;
        buffer[i * 2 + 1] = inputR + combOutR * wet;
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// NOISE — White noise blend proportional to intensity
// ─────────────────────────────────────────────────────────────────────────────
void ComboFxProcessor::processNoise(float intensity, float* buffer, int32_t numFrames) {
    float noiseLevel = intensity * 0.4f;  // max 40% noise blend

    for (int i = 0; i < numFrames; ++i) {
        float n = nextNoise();
        buffer[i * 2]     += n * noiseLevel;
        buffer[i * 2 + 1] += n * noiseLevel;
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// SPIRAL — Rising/falling resonant filter sweep
// ─────────────────────────────────────────────────────────────────────────────
void ComboFxProcessor::processSpiral(float intensity, float* buffer, int32_t numFrames) {
    float sr = static_cast<float>(mSampleRate);
    float phaseInc = kSpiralRate / sr;

    for (int i = 0; i < numFrames; ++i) {
        mSpiralPhase += phaseInc;
        if (mSpiralPhase >= 1.f) mSpiralPhase -= 1.f;

        // Sweep cutoff using sine LFO: 200Hz – 8000Hz
        float sweep = 0.5f + 0.5f * std::sin(2.f * static_cast<float>(M_PI) * mSpiralPhase);
        float cutoff = 200.f + sweep * 7800.f;
        float q = 2.0f + intensity * 4.0f;  // resonance increases with intensity

        if ((i & 31) == 0) {
            mSpiralL.setup(BiquadFilter::Type::BandPass, cutoff, sr, q);
            mSpiralR.setup(BiquadFilter::Type::BandPass, cutoff, sr, q);
        }

        float dryL = buffer[i * 2];
        float dryR = buffer[i * 2 + 1];
        float wetL = mSpiralL.process(dryL);
        float wetR = mSpiralR.process(dryR);

        buffer[i * 2]     = dryL + (wetL - dryL) * intensity;
        buffer[i * 2 + 1] = dryR + (wetR - dryR) * intensity;
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────────────────────────────────────
void ComboFxProcessor::updateEchoDelay() {
    if (mBpm <= 0.f) return;
    float beatSec = 60.f / mBpm;
    mEchoDelaySamples = static_cast<int>(beatSec * static_cast<float>(mSampleRate));
    if (mEchoDelaySamples >= kEchoBufSize) mEchoDelaySamples = kEchoBufSize - 1;
    if (mEchoDelaySamples < 1) mEchoDelaySamples = 1;
}

float ComboFxProcessor::nextNoise() {
    // xorshift32
    mNoiseState ^= mNoiseState << 13;
    mNoiseState ^= mNoiseState >> 17;
    mNoiseState ^= mNoiseState << 5;
    return static_cast<float>(static_cast<int32_t>(mNoiseState)) / 2147483648.f;
}

} // namespace dcmdj
