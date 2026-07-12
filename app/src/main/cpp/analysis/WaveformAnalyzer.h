#pragma once
#include <vector>
#include <cstdint>

namespace dcmdj {

/**
 * 3-band spectral waveform analyzer.
 *
 * For each frame of audio (FFT_SIZE samples, hop HOP_SIZE):
 *   - Compute FFT magnitude spectrum
 *   - Split into Low (20–250 Hz), Mid (250–4kHz), High (4–20kHz)
 *   - Blend into ARGB colour: R=low, G=mid, B=high, A=amplitude
 *
 * Output is a pre-computed IntArray (ARGB) ready for Bitmap.setPixels().
 * Also outputs amplitude FloatArray for mini waveform.
 */
struct WaveformData {
    std::vector<int32_t> colorPixels;  // ARGB, one per column
    std::vector<float>   amplitude;    // normalised [0,1] RMS per column
    int                  resolution;   // number of columns
    bool                 ok = false;
};

class WaveformAnalyzer {
public:
    static constexpr int DEFAULT_RESOLUTION = 2048;
    static constexpr int FFT_SIZE           = 1024;
    static constexpr int HOP_SIZE           = 512;

    /**
     * Analyse stereo interleaved PCM.
     * @param pcm        Interleaved stereo float [-1,1]
     * @param numSamples Total sample count (frames * 2)
     * @param sampleRate Sample rate of pcm
     * @param resolution Number of output columns (pixels)
     */
    static WaveformData analyse(const float* pcm,
                                int          numSamples,
                                int          sampleRate,
                                int          resolution = DEFAULT_RESOLUTION);

    // Legacy single-band interface (kept for DeckPlayer compatibility)
    static std::vector<float> analyseMono(const float* pcm,
                                          int          numSamples,
                                          int          resolution = DEFAULT_RESOLUTION);
};

} // namespace dcmdj
