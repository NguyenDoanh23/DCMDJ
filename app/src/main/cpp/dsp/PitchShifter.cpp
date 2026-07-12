#include "PitchShifter.h"
#include <cstring>

namespace dcmdj {

void PitchShifter::setup(int sampleRate, int fftSize, int hopSize) {
    mSampleRate = sampleRate;
    mFftSize    = fftSize;
    mHopSize    = hopSize;
}

void PitchShifter::setPitchRatio(float ratio) {
    mPitchRatio = ratio;
}

void PitchShifter::process(float* /*buffer*/, int /*numSamples*/) {
    // TODO: Implement phase-vocoder STFT pitch shifting.
    // For now, pass-through (no pitch change).
}

} // namespace dcmdj
