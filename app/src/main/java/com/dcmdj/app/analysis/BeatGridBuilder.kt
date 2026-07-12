package com.dcmdj.app.analysis

/**
 * Generates beat timestamps from BPM + first beat offset.
 * Kotlin wrapper around the C++ BeatGridAnalyzer logic.
 */
object BeatGridBuilder {
    fun generate(bpm: Float, firstBeatMs: Long, durationMs: Long): LongArray {
        if (bpm <= 0f || durationMs <= 0L) return LongArray(0)
        val beatIntervalMs = (60_000.0 / bpm).toLong()
        val beats = mutableListOf<Long>()
        var t = firstBeatMs
        while (t <= durationMs) {
            beats.add(t)
            t += beatIntervalMs
        }
        return beats.toLongArray()
    }
}
