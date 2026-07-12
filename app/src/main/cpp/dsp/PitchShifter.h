#pragma once
#include <vector>
#include <cstdint>

namespace dcmdj {

/**
 * Phase-vocoder pitch shifter stub.
 * Full implementation: overlap-add STFT with phase accumulation.
 * Currently passes audio through unchanged (rate = 1.0).
 */
class PitchShifter {
public:
    PitchShifter() = default;

    void setup(int sampleRate, int fftSize = 2048, int hopSize = 512);

    /** pitchRatio: 1.0 = no shift, 2.0 = octave up, 0.5 = octave down */
    void setPitchRatio(float ratio);

    /** Process in-place. numSamples must be multiple of hopSize. */
    void process(float* buffer, int numSamples);

private:
    int   mSampleRate{48000};
    int   mFftSize{2048};
    int   mHopSize{512};
    float mPitchRatio{1.f};
};

} // namespace dcmdj
