package com.dcmdj.app.audio

/**
 * JNI bridge to the native analysis pipeline (AnalysisJNI.cpp).
 * All heavy work runs on IO dispatcher — never call from main thread.
 */
object AnalysisEngine {
    /** Decode audio file. Returns handle > 0 on success, -1 on failure. */
    external fun decodeAudioFile(path: String): Long

    /** Decode from byte array (for content URI). Returns handle or -1. */
    external fun decodeAudioBytes(data: ByteArray, ext: String): Long

    /** Duration of decoded buffer in ms. */
    external fun getDecodedDurationMs(handle: Long): Long

    /** Returns IntArray of ARGB pixels (length = resolution), or null. */
    external fun analyzeWaveformColors(handle: Long, resolution: Int): IntArray?

    /** Returns FloatArray of amplitude [0,1] (length = resolution), or null. */
    external fun analyzeWaveformAmplitude(handle: Long, resolution: Int): FloatArray?

    /** Returns FloatArray[2] = [bpm, firstBeatMs], or null. */
    external fun detectBpm(handle: Long): FloatArray?

    /** Free native PCM buffer. Must be called after analysis is complete. */
    external fun releasePcmBuffer(handle: Long)

    /** Detect musical key. Returns "Am", "C", etc. or null. */
    external fun detectKey(handle: Long): String?
}
