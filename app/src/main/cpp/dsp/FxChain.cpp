#include "FxChain.h"
#include <cstring>

namespace dcmdj {

void FxChain::setup(int sampleRate) {
    mHpL.setup(BiquadFilter::Type::HighPass, 200.f, static_cast<float>(sampleRate));
    mHpR.setup(BiquadFilter::Type::HighPass, 200.f, static_cast<float>(sampleRate));
    mEchoDelaySamples = sampleRate / 2; // 500 ms
    std::memset(mEchoBufferL, 0, sizeof(mEchoBufferL));
    std::memset(mEchoBufferR, 0, sizeof(mEchoBufferR));
}

void FxChain::setEnabled(bool enabled) { mEnabled = enabled; }

void FxChain::process(float* bufL, float* bufR, int numFrames) {
    if (!mEnabled) return;

    for (int i = 0; i < numFrames; ++i) {
        // HP filter
        float l = mHpL.process(bufL[i]);
        float r = mHpR.process(bufR[i]);

        // Echo
        int readPos = (mEchoWritePos - mEchoDelaySamples + kEchoMaxSamples) % kEchoMaxSamples;
        float echoL = mEchoBufferL[readPos];
        float echoR = mEchoBufferR[readPos];

        mEchoBufferL[mEchoWritePos] = l + echoL * mEchoFeedback;
        mEchoBufferR[mEchoWritePos] = r + echoR * mEchoFeedback;
        mEchoWritePos = (mEchoWritePos + 1) % kEchoMaxSamples;

        bufL[i] = l + echoL * 0.5f;
        bufR[i] = r + echoR * 0.5f;
    }
}

} // namespace dcmdj
