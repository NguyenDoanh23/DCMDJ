package com.dcmdj.app.analysis

import com.dcmdj.app.domain.model.PhraseLabel

/**
 * Energy-based phrase/section analyzer for DJ tracks.
 *
 * Detects structural sections (INTRO, UP, DOWN, CHORUS, OUTRO) by analyzing
 * amplitude energy over phrase-length windows (typically 16 or 32 beats).
 *
 * Algorithm (inspired by rekordbox/Serato phrase analysis):
 *   1. Divide track into phrase-sized segments (16 bars = 64 beats)
 *   2. Compute average energy per segment from amplitude data
 *   3. Classify each segment based on energy relative to track average:
 *      - Very low energy at start → INTRO
 *      - Rising energy → UP (build-up)
 *      - Peak energy → CHORUS (drop)
 *      - Falling energy → DOWN (breakdown)
 *      - Very low energy at end → OUTRO
 *
 * Colors match rekordbox phrase display:
 *   - INTRO:  blue    (0xFF4A90D9)
 *   - UP:     green   (0xFF50C878)
 *   - CHORUS: red     (0xFFE74C3C)
 *   - DOWN:   yellow  (0xFFF39C12)
 *   - OUTRO:  purple  (0xFF9B59B6)
 */
object PhraseAnalyzer {

    // Phrase colors matching rekordbox/WeDJ style
    private const val COLOR_INTRO  = 0xFF4A90D9L  // blue
    private const val COLOR_UP     = 0xFF50C878L  // green
    private const val COLOR_CHORUS = 0xFFE74C3CL  // red/orange
    private const val COLOR_DOWN   = 0xFFF39C12L  // yellow/amber
    private const val COLOR_OUTRO  = 0xFF9B59B6L  // purple

    /**
     * Analyze track amplitude data and generate phrase labels.
     *
     * @param amplitude   Normalized amplitude array [0,1] from waveform analysis
     * @param bpm         Track BPM
     * @param durationMs  Track duration in milliseconds
     * @param beatsPerPhrase Number of beats per phrase segment (default 64 = 16 bars)
     * @return List of PhraseLabel with position, label text, and color
     */
    fun analyze(
        amplitude: FloatArray,
        bpm: Float,
        durationMs: Long,
        beatsPerPhrase: Int = 64
    ): List<PhraseLabel> {
        if (amplitude.isEmpty() || bpm <= 0f || durationMs <= 0L) return emptyList()

        val beatIntervalMs = 60_000.0 / bpm
        val phraseMs = (beatsPerPhrase * beatIntervalMs).toLong()

        // Need at least 2 phrases to do meaningful analysis
        val phraseCount = (durationMs / phraseMs).toInt()
        if (phraseCount < 2) return emptyList()

        // Calculate average energy per phrase segment
        val phraseEnergies = FloatArray(phraseCount)
        val resolution = amplitude.size

        for (i in 0 until phraseCount) {
            val startFrac = (i * phraseMs).toFloat() / durationMs
            val endFrac = ((i + 1) * phraseMs).toFloat() / durationMs

            val startIdx = (startFrac * resolution).toInt().coerceIn(0, resolution - 1)
            val endIdx = (endFrac * resolution).toInt().coerceIn(startIdx + 1, resolution)

            var sum = 0f
            for (j in startIdx until endIdx) {
                sum += amplitude[j]
            }
            phraseEnergies[i] = sum / (endIdx - startIdx).coerceAtLeast(1)
        }

        // Compute global statistics
        val avgEnergy = phraseEnergies.average().toFloat()
        val maxEnergy = phraseEnergies.maxOrNull() ?: 1f

        // Normalize energies relative to max
        val normalizedEnergies = FloatArray(phraseCount) { phraseEnergies[it] / maxEnergy.coerceAtLeast(0.001f) }

        // Classify each phrase
        val labels = mutableListOf<PhraseLabel>()

        for (i in 0 until phraseCount) {
            val energy = normalizedEnergies[i]
            val prevEnergy = if (i > 0) normalizedEnergies[i - 1] else 0f
            val nextEnergy = if (i < phraseCount - 1) normalizedEnergies[i + 1] else 0f
            val positionMs = (i * phraseMs)

            val (label, color) = classifyPhrase(
                index = i,
                total = phraseCount,
                energy = energy,
                prevEnergy = prevEnergy,
                nextEnergy = nextEnergy,
                avgNormalized = avgEnergy / maxEnergy.coerceAtLeast(0.001f)
            )

            labels.add(PhraseLabel(positionMs = positionMs, label = label, color = color))
        }

        // Post-process: merge consecutive same-type phrases and smooth transitions
        return smoothLabels(labels)
    }

    /**
     * Classify a single phrase segment based on energy context.
     */
    private fun classifyPhrase(
        index: Int,
        total: Int,
        energy: Float,
        prevEnergy: Float,
        nextEnergy: Float,
        avgNormalized: Float
    ): Pair<String, Long> {
        // First phrase with low energy → INTRO
        if (index == 0 && energy < avgNormalized * 0.8f) {
            return "INTRO" to COLOR_INTRO
        }

        // Last phrase(s) with low/declining energy → OUTRO
        if (index >= total - 1 && energy < avgNormalized * 0.8f) {
            return "OUTRO" to COLOR_OUTRO
        }
        if (index >= total - 2 && energy < prevEnergy * 0.7f && energy < avgNormalized * 0.7f) {
            return "OUTRO" to COLOR_OUTRO
        }

        // Second phrase still low → still INTRO
        if (index == 1 && energy < avgNormalized * 0.75f && prevEnergy < avgNormalized * 0.8f) {
            return "INTRO" to COLOR_INTRO
        }

        // High energy (above average * 1.1) → CHORUS
        if (energy > avgNormalized * 1.1f && energy > 0.6f) {
            return "CHORUS" to COLOR_CHORUS
        }

        // Rising energy (current > prev significantly, and next is higher or same) → UP
        if (energy > prevEnergy * 1.15f && nextEnergy >= energy * 0.9f) {
            return "UP" to COLOR_UP
        }

        // Falling energy (current < prev significantly) → DOWN
        if (energy < prevEnergy * 0.8f && energy < avgNormalized * 0.95f) {
            return "DOWN" to COLOR_DOWN
        }

        // Default: if energy is above average → CHORUS, else → UP
        return if (energy >= avgNormalized) {
            "CHORUS" to COLOR_CHORUS
        } else {
            "UP" to COLOR_UP
        }
    }

    /**
     * Smooth labels: avoid rapid alternation between types.
     * If a single phrase is sandwiched between two of the same type, adopt that type.
     */
    private fun smoothLabels(labels: List<PhraseLabel>): List<PhraseLabel> {
        if (labels.size <= 2) return labels

        val result = labels.toMutableList()

        // Smooth pass: if phrase[i] is different from both neighbors which are the same, adopt neighbor type
        for (i in 1 until result.size - 1) {
            val prev = result[i - 1]
            val next = result[i + 1]
            if (prev.label == next.label && result[i].label != prev.label) {
                result[i] = result[i].copy(label = prev.label, color = prev.color)
            }
        }

        return result
    }
}
