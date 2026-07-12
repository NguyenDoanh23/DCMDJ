#include "Mixer.h"
#include <cmath>
#include <cstring>
#include <algorithm>
#include <vector>
#include <android/log.h>

#define LOG_TAG "Mixer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)

namespace dcmdj {

Mixer::Mixer() = default;

Mixer::~Mixer() {
    stopRecording();
}

void Mixer::setCrossfader(float v) { mCrossfader = std::clamp(v, 0.f, 1.f); }
void Mixer::setGain(int deck, float g) {
    if (deck == 0) mGainA = g; else mGainB = g;
}
void Mixer::setMasterGain(float g) { mMasterGain = g; }
void Mixer::setFilterMix(float v)  { mFilterMix  = std::clamp(v, 0.f, 1.f); }

void Mixer::setFilterMixEnabled(bool enabled) {
    mFilterMixEnabled = enabled;
    if (enabled) {
        // Reset filter states when enabling to avoid pops
        for (int d = 0; d < 2; ++d) {
            for (int ch = 0; ch < 2; ++ch) {
                mFilterMixLP[d][ch].setup(BiquadFilter::Type::LowPass, 20000.f, mSampleRate, mFilterMixQ.load());
                mFilterMixHP[d][ch].setup(BiquadFilter::Type::HighPass, 20.f, mSampleRate, mFilterMixQ.load());
            }
        }
        mSmoothedCutoffA = 20000.f;
        mSmoothedCutoffB = 20000.f;
    }
}

void Mixer::setFilterMixResonance(float q) {
    mFilterMixQ = std::clamp(q, 0.5f, 4.0f);
}

void Mixer::setEqBand(int deckIndex, int band, float gain) {
    if (deckIndex < 0 || deckIndex > 1 || band < 0 || band > 2) return;
    mEqGain[deckIndex][band] = std::clamp(gain, 0.f, 1.5f);
}

void Mixer::initEq(int sampleRate) {
    mSampleRate = static_cast<float>(sampleRate);
    // Deck A + B, Low/Mid/High, L/R
    for (int d = 0; d < 2; ++d) {
        // Low: low-shelf at 250 Hz
        mEqFilters[d][0][0].setup(BiquadFilter::Type::LowPass, 250.f, mSampleRate, 0.7f);
        mEqFilters[d][0][1].setup(BiquadFilter::Type::LowPass, 250.f, mSampleRate, 0.7f);
        // Mid: band-pass at 1kHz
        mEqFilters[d][1][0].setup(BiquadFilter::Type::BandPass, 1000.f, mSampleRate, 1.0f);
        mEqFilters[d][1][1].setup(BiquadFilter::Type::BandPass, 1000.f, mSampleRate, 1.0f);
        // High: high-pass at 4kHz
        mEqFilters[d][2][0].setup(BiquadFilter::Type::HighPass, 4000.f, mSampleRate, 0.7f);
        mEqFilters[d][2][1].setup(BiquadFilter::Type::HighPass, 4000.f, mSampleRate, 0.7f);
    }

    // Init filter mix biquads
    for (int d = 0; d < 2; ++d) {
        for (int ch = 0; ch < 2; ++ch) {
            mFilterMixLP[d][ch].setup(BiquadFilter::Type::LowPass, 20000.f, mSampleRate, 1.2f);
            mFilterMixHP[d][ch].setup(BiquadFilter::Type::HighPass, 20.f, mSampleRate, 1.2f);
        }
    }

    mEqInitialized = true;
}

// ── Audio thread process ──────────────────────────────────────────────────────
void Mixer::process(
    const float* bufA,
    const float* bufB,
    float*       output,
    int32_t      numFrames,
    int32_t      channelCount)
{
    if (!mEqInitialized) initEq(48000);

    const float cf     = mCrossfader.load();
    const float halfPi = 1.5707963f;
    const float master = mMasterGain.load();
    const float filt   = mFilterMix.load();
    const bool  filterMixMode = mFilterMixEnabled.load();
    const float filterQ = mFilterMixQ.load();

    // Read EQ gains
    float eqA[3] = { mEqGain[0][0].load(), mEqGain[0][1].load(), mEqGain[0][2].load() };
    float eqB[3] = { mEqGain[1][0].load(), mEqGain[1][1].load(), mEqGain[1][2].load() };

    // ── Filter Mix Mode: crossfader drives per-deck resonant filters ──────────
    // Full-range filter: KHÔNG có center detent.
    // cf=0 (full trái) → deck A sạch (không filter), deck B bị filter max
    // cf=1 (full phải) → deck B sạch (không filter), deck A bị filter max
    // Ở giữa → cả 2 deck đều bị filter một phần
    // Chỉ khi kéo full về hướng deck đó thì âm thanh mới về mặc định.
    if (filterMixMode) {
        const float minFreq = 60.f;
        const float maxFreq = 20000.f;
        const float logMin  = std::log(minFreq);
        const float logMax  = std::log(maxFreq);

        // Deck A: cf=0 → open (20kHz), cf=1 → fully filtered (60Hz)
        // Map cf [0, 1] → cutoff [maxFreq, minFreq]
        float tA = cf;  // 0→1 as crossfader goes left→right
        tA = tA * tA;   // quadratic curve for musical response
        float targetCutoffA = std::exp(logMax - tA * (logMax - logMin));

        // Deck B: cf=1 → open (20kHz), cf=0 → fully filtered (60Hz)
        // Map cf [1, 0] → cutoff [maxFreq, minFreq]
        float tB = 1.f - cf;  // 0→1 as crossfader goes right→left
        tB = tB * tB;   // quadratic curve
        float targetCutoffB = std::exp(logMax - tB * (logMax - logMin));

        // Smooth cutoff changes to avoid zipper noise (1-pole smoothing)
        const float smoothCoeff = 0.005f;  // ~3ms at 48kHz

        // Equal-power gain: both decks always at full volume in filter mix mode
        const float gainA = mGainA.load();
        const float gainB = mGainB.load();

        for (int i = 0; i < numFrames * channelCount; i += channelCount) {
            // Smooth cutoff
            mSmoothedCutoffA += smoothCoeff * (targetCutoffA - mSmoothedCutoffA);
            mSmoothedCutoffB += smoothCoeff * (targetCutoffB - mSmoothedCutoffB);

            // Update filter coefficients (only when cutoff changes significantly)
            if (std::abs(mSmoothedCutoffA - mFilterMixCutoffA) > 1.f) {
                mFilterMixCutoffA = mSmoothedCutoffA;
                mFilterMixLP[0][0].setup(BiquadFilter::Type::LowPass, mFilterMixCutoffA, mSampleRate, filterQ);
                mFilterMixLP[0][1].setup(BiquadFilter::Type::LowPass, mFilterMixCutoffA, mSampleRate, filterQ);
            }
            if (std::abs(mSmoothedCutoffB - mFilterMixCutoffB) > 1.f) {
                mFilterMixCutoffB = mSmoothedCutoffB;
                mFilterMixLP[1][0].setup(BiquadFilter::Type::LowPass, mFilterMixCutoffB, mSampleRate, filterQ);
                mFilterMixLP[1][1].setup(BiquadFilter::Type::LowPass, mFilterMixCutoffB, mSampleRate, filterQ);
            }

            // Apply 3-band EQ to deck A
            float aL = bufA[i], aR = bufA[i+1];
            if (eqA[0] != 1.f || eqA[1] != 1.f || eqA[2] != 1.f) {
                float lowL  = mEqFilters[0][0][0].process(aL) * eqA[0];
                float lowR  = mEqFilters[0][0][1].process(aR) * eqA[0];
                float midL  = mEqFilters[0][1][0].process(aL) * eqA[1];
                float midR  = mEqFilters[0][1][1].process(aR) * eqA[1];
                float highL = mEqFilters[0][2][0].process(aL) * eqA[2];
                float highR = mEqFilters[0][2][1].process(aR) * eqA[2];
                aL = lowL + midL + highL;
                aR = lowR + midR + highR;
            }

            // Apply 3-band EQ to deck B
            float bL = bufB[i], bR = bufB[i+1];
            if (eqB[0] != 1.f || eqB[1] != 1.f || eqB[2] != 1.f) {
                float lowL  = mEqFilters[1][0][0].process(bL) * eqB[0];
                float lowR  = mEqFilters[1][0][1].process(bR) * eqB[0];
                float midL  = mEqFilters[1][1][0].process(bL) * eqB[1];
                float midR  = mEqFilters[1][1][1].process(bR) * eqB[1];
                float highL = mEqFilters[1][2][0].process(bL) * eqB[2];
                float highR = mEqFilters[1][2][1].process(bR) * eqB[2];
                bL = lowL + midL + highL;
                bR = lowR + midR + highR;
            }

            // Apply per-deck LP filter (the filter mix effect)
            float filtAL = mFilterMixLP[0][0].process(aL);
            float filtAR = mFilterMixLP[0][1].process(aR);
            float filtBL = mFilterMixLP[1][0].process(bL);
            float filtBR = mFilterMixLP[1][1].process(bR);

            // Blend: when cutoff is at max (20kHz), use dry signal to avoid
            // any coloration. Smoothly blend to filtered as cutoff drops.
            float blendA = (mSmoothedCutoffA >= 19000.f) ? 0.f :
                           std::clamp((19000.f - mSmoothedCutoffA) / 1000.f, 0.f, 1.f);
            float blendB = (mSmoothedCutoffB >= 19000.f) ? 0.f :
                           std::clamp((19000.f - mSmoothedCutoffB) / 1000.f, 0.f, 1.f);

            aL = aL + blendA * (filtAL - aL);
            aR = aR + blendA * (filtAR - aR);
            bL = bL + blendB * (filtBL - bL);
            bR = bR + blendB * (filtBR - bR);

            // Mix both decks at equal volume (filter does the transition)
            float L = aL * gainA + bL * gainB;
            float R = aR * gainA + bR * gainB;

            output[i]   = L * master;
            output[i+1] = R * master;
        }
    }
    // ── Normal crossfade mode ─────────────────────────────────────────────────
    // Center (0.5) = cả 2 deck full volume (âm thanh mặc định).
    // Kéo sang phải (>0.5) → deck A giảm dần, deck B giữ nguyên.
    // Kéo sang trái (<0.5) → deck B giảm dần, deck A giữ nguyên.
    else {
        // Center-detent crossfade: at center both decks are at full gain.
        // Moving away from center only REDUCES the opposite deck.
        float cfGainA, cfGainB;
        if (cf >= 0.5f) {
            // Right of center: A fades out, B stays full
            float t = (cf - 0.5f) * 2.f;  // 0→1 as cf goes 0.5→1.0
            cfGainA = std::cos(t * halfPi);  // 1→0
            cfGainB = 1.f;
        } else {
            // Left of center: B fades out, A stays full
            float t = (0.5f - cf) * 2.f;  // 0→1 as cf goes 0.5→0.0
            cfGainA = 1.f;
            cfGainB = std::cos(t * halfPi);  // 1→0
        }
        const float gainA  = mGainA.load() * cfGainA;
        const float gainB  = mGainB.load() * cfGainB;
        const float lpCoeff = 0.02f + filt * 0.98f;

        for (int i = 0; i < numFrames * channelCount; i += channelCount) {
            // Apply 3-band EQ to deck A
            float aL = bufA[i], aR = bufA[i+1];
            if (eqA[0] != 1.f || eqA[1] != 1.f || eqA[2] != 1.f) {
                float lowL  = mEqFilters[0][0][0].process(aL) * eqA[0];
                float lowR  = mEqFilters[0][0][1].process(aR) * eqA[0];
                float midL  = mEqFilters[0][1][0].process(aL) * eqA[1];
                float midR  = mEqFilters[0][1][1].process(aR) * eqA[1];
                float highL = mEqFilters[0][2][0].process(aL) * eqA[2];
                float highR = mEqFilters[0][2][1].process(aR) * eqA[2];
                aL = lowL + midL + highL;
                aR = lowR + midR + highR;
            }

            // Apply 3-band EQ to deck B
            float bL = bufB[i], bR = bufB[i+1];
            if (eqB[0] != 1.f || eqB[1] != 1.f || eqB[2] != 1.f) {
                float lowL  = mEqFilters[1][0][0].process(bL) * eqB[0];
                float lowR  = mEqFilters[1][0][1].process(bR) * eqB[0];
                float midL  = mEqFilters[1][1][0].process(bL) * eqB[1];
                float midR  = mEqFilters[1][1][1].process(bR) * eqB[1];
                float highL = mEqFilters[1][2][0].process(bL) * eqB[2];
                float highR = mEqFilters[1][2][1].process(bR) * eqB[2];
                bL = lowL + midL + highL;
                bR = lowR + midR + highR;
            }

            // Crossfade
            float L = aL * gainA + bL * gainB;
            float R = aR * gainA + bR * gainB;

            // Legacy filter mix (manual knob, post-crossfade)
            mLpStateL += lpCoeff * (L - mLpStateL);
            mLpStateR += lpCoeff * (R - mLpStateR);
            float filtBlend = std::abs(filt - 0.5f) * 2.f;
            L = mLpStateL + filtBlend * (L - mLpStateL);
            R = mLpStateR + filtBlend * (R - mLpStateR);

            output[i]   = L * master;
            output[i+1] = R * master;
        }
    }

    // Write to recording if active
    if (mRecordFile) {
        // Convert float to int16 and write
        static thread_local std::vector<int16_t> pcm16;
        pcm16.resize(numFrames * channelCount);
        for (int i = 0; i < numFrames * channelCount; ++i) {
            float s = std::clamp(output[i], -1.f, 1.f);
            pcm16[i] = static_cast<int16_t>(s * 32767.f);
        }
        fwrite(pcm16.data(), sizeof(int16_t), pcm16.size(), mRecordFile);
        mRecordSampleCount += numFrames;
    }
}

// ── Recording ─────────────────────────────────────────────────────────────────
bool Mixer::startRecording(const char* outputPath) {
    stopRecording();
    mRecordFile = fopen(outputPath, "wb");
    if (!mRecordFile) return false;
    mRecordSampleCount = 0;
    writeWavHeader(mRecordFile, 48000, 2);
    LOGI("Recording started: %s", outputPath);
    return true;
}

void Mixer::stopRecording() {
    if (mRecordFile) {
        finaliseWavHeader(mRecordFile, mRecordSampleCount);
        fclose(mRecordFile);
        mRecordFile = nullptr;
        LOGI("Recording stopped. %u frames written.", mRecordSampleCount);
    }
}

void Mixer::writeWavHeader(FILE* f, int sampleRate, int channels) {
    // Placeholder 44-byte WAV header (sizes filled in on close)
    uint8_t header[44] = {};
    fwrite(header, 1, 44, f);
}

void Mixer::finaliseWavHeader(FILE* f, uint32_t sampleCount) {
    const int channels   = 2;
    const int sampleRate = 48000;
    const int bitsPerSample = 16;
    uint32_t dataSize   = sampleCount * channels * (bitsPerSample / 8);
    uint32_t chunkSize  = 36 + dataSize;

    fseek(f, 0, SEEK_SET);

    // RIFF header
    fwrite("RIFF", 1, 4, f);
    fwrite(&chunkSize, 4, 1, f);
    fwrite("WAVE", 1, 4, f);

    // fmt chunk
    fwrite("fmt ", 1, 4, f);
    uint32_t fmtSize = 16;
    fwrite(&fmtSize, 4, 1, f);
    uint16_t audioFmt = 1; // PCM
    fwrite(&audioFmt, 2, 1, f);
    uint16_t ch = channels;
    fwrite(&ch, 2, 1, f);
    uint32_t sr = sampleRate;
    fwrite(&sr, 4, 1, f);
    uint32_t byteRate = sampleRate * channels * bitsPerSample / 8;
    fwrite(&byteRate, 4, 1, f);
    uint16_t blockAlign = channels * bitsPerSample / 8;
    fwrite(&blockAlign, 2, 1, f);
    uint16_t bps = bitsPerSample;
    fwrite(&bps, 2, 1, f);

    // data chunk header
    fwrite("data", 1, 4, f);
    fwrite(&dataSize, 4, 1, f);
}

} // namespace dcmdj
