#pragma once
#include <vector>
#include <string>
#include <cstdint>

namespace dcmdj {

/**
 * Decodes audio files (MP3/WAV/FLAC) to interleaved stereo float PCM.
 * AAC/M4A is handled via Android MediaCodec on the Kotlin side.
 *
 * All output is normalised to [-1, 1] float, resampled to targetSampleRate.
 */
struct DecodeResult {
    std::vector<float> pcmStereo;   // interleaved L/R, size = frames * 2
    int                sampleRate;  // actual output sample rate
    int                channels;    // always 2 after decode
    int64_t            durationMs;
    bool               ok;
    std::string        error;
};

class AudioDecoder {
public:
    /**
     * Decode file at path. Supports .mp3 .wav .flac
     * @param targetSampleRate  Resample to this rate (0 = keep original)
     */
    static DecodeResult decode(const char* filePath, int targetSampleRate = 44100);

    /**
     * Decode from raw bytes already in memory (for content URI flow).
     */
    static DecodeResult decodeMemory(const uint8_t* data, size_t size,
                                     const char* ext,
                                     int targetSampleRate = 44100);

private:
    static DecodeResult decodeMp3(const char* path, int targetSr);
    static DecodeResult decodeWav(const char* path, int targetSr);
    static DecodeResult decodeFlac(const char* path, int targetSr);

    /** Simple linear resampler — good enough for analysis (not playback). */
    static std::vector<float> resample(const std::vector<float>& src,
                                       int srcRate, int dstRate);
};

} // namespace dcmdj
