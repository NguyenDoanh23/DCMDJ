#pragma once
#include "FilterEffect.h"
#include <atomic>

namespace dcmdj {

/**
 * Simple FX chain per deck: HP filter → echo → (future: reverb, flanger).
 */
class FxChain {
public:
    FxChain() = default;

    void setup(int sampleRate);
    void setEnabled(bool enabled);
    void process(float* bufferL, float* bufferR, int numFrames);

private:
    std::atomic<bool> mEnabled{false};
    BiquadFilter      mHpL, mHpR;

    // Simple echo
    static constexpr int kEchoMaxSamples = 48000; // 1 sec at 48 kHz
    float mEchoBufferL[kEchoMaxSamples]{};
    float mEchoBufferR[kEchoMaxSamples]{};
    int   mEchoWritePos{0};
    int   mEchoDelaySamples{24000}; // 500 ms
    float mEchoFeedback{0.4f};
};

} // namespace dcmdj
