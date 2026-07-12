#pragma once
#include <vector>
#include <cstdint>

namespace dcmdj {

struct BpmResult {
    float   bpm;           // detected BPM (60–180 range)
    int64_t firstBeatMs;   // estimated first beat offset in ms
    bool    ok;
};

/**
 * BPM detector using onset envelope autocorrelation + tempogram refinement.
 * Accuracy target: < 0.5 BPM error on typical electronic music.
 */
class BpmDetector {
public:
    /**
     * Analyse mono PCM (or stereo — will mix to mono internally).
     * @param pcm        Interleaved stereo float PCM
     * @param numSamples Total sample count (frames * 2)
     * @param sampleRate Sample rate
     */
    static BpmResult detect(const float* pcm, int numSamples, int sampleRate);

private:
    static std::vector<float> computeOnsetEnvelope(
        const float* pcm, int numSamples, int sampleRate, int hopSize);

    static float autocorrelationBpm(const std::vector<float>& envelope,
                                     float envSampleRate);

    static float crossCorrelateWithPulseTrain(
        const std::vector<float>& envelope, float envSampleRate, float bpm);

    static int64_t estimateFirstBeat(const std::vector<float>& envelope,
                                      float envSampleRate, float bpm);
};

} // namespace dcmdj
