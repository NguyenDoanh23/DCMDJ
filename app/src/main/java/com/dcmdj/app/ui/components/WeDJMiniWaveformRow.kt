package com.dcmdj.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dcmdj.app.data.repository.WaveformCache
import com.dcmdj.app.domain.model.DeckState
import com.dcmdj.app.ui.render.BitmapMiniWaveformView
import com.dcmdj.app.ui.theme.*

/**
 * Mini waveform overview row — Deck A left, Deck B right.
 *
 * Uses pre-rendered bitmap from WaveformCache for performance.
 * Falls back to empty state if cache not yet available.
 *
 * Features:
 *  - Full track overview (bitmap drawn once, cached)
 *  - White playhead line at current position
 *  - Semi-transparent highlight showing visible region of main waveform
 *  - Tap to seek anywhere in track
 *  - Drag to scrub
 */
@Composable
fun WeDJMiniWaveformRow(
    deckA: DeckState,
    deckB: DeckState,
    waveformCacheA: WaveformCache? = null,
    waveformCacheB: WaveformCache? = null,
    onSeekA: (Long) -> Unit = {},
    onSeekB: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.background(DJBackground)
    ) {
        // ── Deck A — left half ────────────────────────────────────────────────
        BitmapMiniWaveformView(
            trackId     = deckA.track?.id,
            colorPixels = waveformCacheA?.colorPixels,
            amplitude   = waveformCacheA?.amplitude,
            positionMs  = deckA.positionMs,
            durationMs  = deckA.track?.durationMs ?: 1L,
            bpm         = deckA.bpm,
            onSeek      = onSeekA,
            modifier    = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        // Centre divider
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(DJBorder)
        )

        // ── Deck B — right half ───────────────────────────────────────────────
        BitmapMiniWaveformView(
            trackId     = deckB.track?.id,
            colorPixels = waveformCacheB?.colorPixels,
            amplitude   = waveformCacheB?.amplitude,
            positionMs  = deckB.positionMs,
            durationMs  = deckB.track?.durationMs ?: 1L,
            bpm         = deckB.bpm,
            onSeek      = onSeekB,
            modifier    = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}
