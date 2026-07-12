#pragma once
#include <string>
#include <cstdint>

namespace dcmdj {

struct KeyResult {
    std::string key;        // e.g. "Am", "C", "F#m"
    std::string camelot;    // e.g. "8A", "8B", "2A"
    float       confidence; // 0.0–1.0
    bool        ok;
};

/**
 * Musical key detection using Krumhansl-Schmuckler algorithm.
 * Analyses chroma features from PCM → correlates with key profiles.
 */
class KeyDetector {
public:
    /**
     * Detect key from stereo interleaved PCM.
     * @param pcm        Interleaved stereo float [-1,1]
     * @param numSamples Total sample count (frames * 2)
     * @param sampleRate Sample rate
     */
    static KeyResult detect(const float* pcm, int numSamples, int sampleRate);

private:
    static void computeChroma(const float* pcm, int numSamples, int sampleRate,
                              float chroma[12]);
};

} // namespace dcmdj
