#pragma once
#include <vector>
#include <cstdint>

namespace dcmdj {

/**
 * Generates beat timestamps from BPM + first beat offset.
 * For production: replace with onset-detection beat tracker.
 */
class BeatGridAnalyzer {
public:
    BeatGridAnalyzer() = default;

    /**
     * @param bpm           Track BPM
     * @param firstBeatMs   Timestamp of first beat in ms
     * @param durationMs    Total track duration in ms
     * @return              List of beat timestamps in ms
     */
    std::vector<int64_t> generate(
        float   bpm,
        int64_t firstBeatMs,
        int64_t durationMs);
};

} // namespace dcmdj
