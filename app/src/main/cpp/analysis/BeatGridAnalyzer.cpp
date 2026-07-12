#include "BeatGridAnalyzer.h"

namespace dcmdj {

std::vector<int64_t> BeatGridAnalyzer::generate(
    float   bpm,
    int64_t firstBeatMs,
    int64_t durationMs)
{
    std::vector<int64_t> beats;
    if (bpm <= 0.f) return beats;

    const int64_t beatIntervalMs = static_cast<int64_t>(60000.0 / bpm);
    int64_t t = firstBeatMs;
    while (t <= durationMs) {
        beats.push_back(t);
        t += beatIntervalMs;
    }
    return beats;
}

} // namespace dcmdj
