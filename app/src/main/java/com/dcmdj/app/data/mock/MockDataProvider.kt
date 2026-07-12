package com.dcmdj.app.data.mock

import com.dcmdj.app.data.repository.WaveformCache
import com.dcmdj.app.domain.model.*
import kotlin.math.sin
import kotlin.random.Random

/**
 * Provides mock track data and waveform for testing UI without real audio files.
 * Remove this file when real Add Track is implemented.
 */
object MockDataProvider {

    /** Generate a list of fake tracks for Library */
    fun generateMockTracks(): List<Track> = listOf(
        Track(
            id = "mock_001", title = "Midnight Drive", artist = "DJ Shadow",
            bpm = 128f, key = "Am", durationMs = 312_000L, filePath = ""
        ),
        Track(
            id = "mock_002", title = "Neon Lights", artist = "Synthwave",
            bpm = 130f, key = "Cm", durationMs = 245_000L, filePath = ""
        ),
        Track(
            id = "mock_003", title = "Bass Drop", artist = "Heavy Bass",
            bpm = 140f, key = "Em", durationMs = 198_000L, filePath = ""
        ),
        Track(
            id = "mock_004", title = "Summer Vibes", artist = "Tropical House",
            bpm = 124f, key = "Dbm", durationMs = 276_000L, filePath = ""
        ),
        Track(
            id = "mock_005", title = "Dark Matter", artist = "Techno Lab",
            bpm = 136f, key = "Fm", durationMs = 420_000L, filePath = ""
        ),
        Track(
            id = "mock_006", title = "Euphoria", artist = "Trance Nation",
            bpm = 138f, key = "Gm", durationMs = 356_000L, filePath = ""
        ),
        Track(
            id = "mock_007", title = "Groove Machine", artist = "Funky DJ",
            bpm = 122f, key = "Bb", durationMs = 289_000L, filePath = ""
        ),
        Track(
            id = "mock_008", title = "Afterhours", artist = "Deep House",
            bpm = 126f, key = "Dm", durationMs = 334_000L, filePath = ""
        )
    )

    /**
     * Generate mock waveform data (3-band coloured ARGB + amplitude).
     * Simulates a typical EDM track with intro → build → drop → outro.
     */
    fun generateMockWaveform(
        trackId: String,
        bpm: Float = 128f,
        durationMs: Long = 300_000L,
        resolution: Int = 2048
    ): WaveformCache {
        val random = Random(trackId.hashCode())

        val colorPixels = IntArray(resolution)
        val amplitude   = FloatArray(resolution)

        for (i in 0 until resolution) {
            val t = i.toFloat() / resolution  // 0..1 position in track

            // Simulate energy curve: intro(low) → build → drop(high) → outro(low)
            val energy = when {
                t < 0.1f  -> t / 0.1f * 0.3f                    // intro ramp
                t < 0.25f -> 0.3f + (t - 0.1f) / 0.15f * 0.4f  // build
                t < 0.6f  -> 0.7f + sin(t * 20.0).toFloat() * 0.3f  // drop (high energy)
                t < 0.75f -> 0.7f - (t - 0.6f) / 0.15f * 0.3f  // breakdown
                t < 0.9f  -> 0.4f + sin(t * 15.0).toFloat() * 0.2f  // second drop
                else      -> 0.4f * (1f - (t - 0.9f) / 0.1f)    // outro fade
            }.coerceIn(0f, 1f)

            // Add random variation
            val noise = random.nextFloat() * 0.15f
            val amp = (energy + noise).coerceIn(0f, 1f)
            amplitude[i] = amp

            // 3-band colour simulation
            val low  = (amp * 0.8f + random.nextFloat() * 0.2f).coerceIn(0f, 1f)
            val mid  = (amp * 0.6f + random.nextFloat() * 0.3f).coerceIn(0f, 1f)
            val high = (amp * 0.4f + random.nextFloat() * 0.4f).coerceIn(0f, 1f)

            // Boost for visual impact
            val r = (low * 255).toInt().coerceIn(0, 255)
            val g = (mid * 255).toInt().coerceIn(0, 255)
            val b = (high * 255).toInt().coerceIn(0, 255)
            val a = (amp * 255).toInt().coerceIn(80, 255)

            colorPixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }

        // Generate beat grid
        val beatIntervalMs = (60_000.0 / bpm).toLong()
        val beatGrid = mutableListOf<Long>()
        var beatTime = 0L
        while (beatTime <= durationMs) {
            beatGrid.add(beatTime)
            beatTime += beatIntervalMs
        }

        // Generate phrase labels from amplitude data
        val phraseLabels = com.dcmdj.app.analysis.PhraseAnalyzer.analyze(
            amplitude = amplitude,
            bpm = bpm,
            durationMs = durationMs
        )

        return WaveformCache(
            colorPixels  = colorPixels,
            amplitude    = amplitude,
            beatGrid     = beatGrid.toLongArray(),
            resolution   = resolution,
            phraseLabels = phraseLabels
        )
    }
}
