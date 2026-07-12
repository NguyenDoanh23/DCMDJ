package com.dcmdj.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.dcmdj.app.domain.model.DeckId
import com.dcmdj.app.domain.model.DeckState
import com.dcmdj.app.ui.theme.*

/**
 * Main waveform area — matches WeDJ layout exactly:
 *
 * ┌──────────────────────────────────────────────────────────────┐
 * │[BPM  ][VU│  Waveform A (scrolling, colour bars)  │VU][  BPM]│
 * │[pitch][  │  beat grid + cue markers               │  ][pitch]│
 * │       │  │──── "1 Beats" label ────────────────── │  │      │
 * │       │  │  Waveform B (flipped)                  │  │      │
 * │       │  │  phrase band "INTRO"                   │  │      │
 * └──────────────────────────────────────────────────────────────┘
 *
 * Fixed white playhead at horizontal centre.
 * BPM + pitch offset shown outside left/right edges.
 * VU meter bars on inner sides of BPM columns.
 */
@Composable
fun WeDJMainWaveformArea(
    deckA: DeckState,
    deckB: DeckState,
    onSeekA: (Long) -> Unit,
    onSeekB: (Long) -> Unit,
    onZoomA: (Float) -> Unit,
    onZoomB: (Float) -> Unit,
    onPitchA: (Float) -> Unit = {},
    onPitchB: (Float) -> Unit = {},
    onResetPitchA: () -> Unit = {},
    onResetPitchB: () -> Unit = {},
    isVertical: Boolean = false,
    waveformCacheA: com.dcmdj.app.data.repository.WaveformCache? = null,
    waveformCacheB: com.dcmdj.app.data.repository.WaveformCache? = null,
    modifier: Modifier = Modifier
) {
    // Dùng Box tổng thể — overlay đè lên waveform, không đẩy layout
    Box(modifier = modifier.background(DJBackground)) {

        // ── Layer 1: Row cố định — BPM columns + waveform ────────────────────
        Row(modifier = Modifier.fillMaxSize()) {

            // BPM column A (không còn triangle button)
            BpmPitchColumn(
                deckState    = deckA,
                onPitch      = onPitchA,
                onResetPitch = onResetPitchA,
                onZoom       = onZoomA,
                modifier     = Modifier.width(58.dp).fillMaxHeight()
            )

            // Waveform — weight(1f) không thay đổi dù panel mở
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                if (isVertical) {
                    WeDJVerticalWaveform(
                        deckA           = deckA,
                        deckB           = deckB,
                        onSeekA         = onSeekA,
                        onSeekB         = onSeekB,
                        waveformCacheA  = waveformCacheA,
                        waveformCacheB  = waveformCacheB,
                        modifier        = Modifier.fillMaxSize()
                    )
                } else {
                    WeDJDualWaveform(
                        deckA   = deckA,
                        deckB   = deckB,
                        onSeekA = onSeekA,
                        onSeekB = onSeekB,
                        onZoomA = onZoomA,
                        onZoomB = onZoomB,
                        waveformCacheA = waveformCacheA,
                        waveformCacheB = waveformCacheB,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // BPM column B (không còn triangle button)
            BpmPitchColumn(
                deckState    = deckB,
                alignEnd     = true,
                onPitch      = onPitchB,
                onResetPitch = onResetPitchB,
                onZoom       = onZoomB,
                modifier     = Modifier.width(58.dp).fillMaxHeight()
            )
        }
    }
}

// ── BPM + Pitch column (left or right) ───────────────────────────────────────
//
// Layout (theo ảnh WeDJ):
//
//  ┌──────────────────────┐
//  │ ┌────────┐  [▼]      │  ← BPM box + dropdown arrow
//  │ │ 136.2  │           │
//  │ │  0.9%  │           │
//  │ └────────┘           │
//  │                      │
//  │   │  ← VU meter dọc  │
//  │   │    (mỏng, sát    │
//  │   │     waveform)    │
//  │                      │
//  │  ┌──┐  ← pitch fader │
//  │  │  │    track dọc   │
//  │  │██│  ← thumb       │
//  │  │  │                │
//  │  └──┘                │
//  │  [──]  ← reset btn   │
//  └──────────────────────┘
//
@Composable
private fun BpmPitchColumn(
    deckState: DeckState,
    alignEnd: Boolean = false,
    onPitch: (Float) -> Unit = {},
    onResetPitch: () -> Unit = {},
    onZoom: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isA = deckState.deckId == DeckId.A

    Box(
        modifier = modifier.background(DJBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start  = if (isA) 4.dp else 0.dp,
                    end    = if (isA) 0.dp else 4.dp,
                    top    = 4.dp,
                    bottom = 4.dp
                ),
            horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.SpaceBetween
        ) {

            // ── Top: BPM box + dropdown arrow ─────────────────────────────────
            var showZoomMenu by remember { mutableStateOf(false) }
            val zoomOptions = listOf(
                "1 Beat" to 64f, "2 Beats" to 32f, "4 Beats" to 16f,
                "8 Beats" to 8f, "16 Beats" to 4f, "32 Beats" to 2f, "64 Beats" to 1f
            )

            Row(
                modifier              = Modifier.offset(y = (-4).dp),
                verticalAlignment     = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (alignEnd) {
                    // Deck B: zoom button first, then BPM box
                    Box {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .border(1.dp, DJTextSecondary.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                                .clickable { showZoomMenu = !showZoomMenu }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text     = "▼",
                                color    = DJTextSecondary,
                                fontSize = 9.sp
                            )
                        }
                        androidx.compose.material3.DropdownMenu(
                            expanded         = showZoomMenu,
                            onDismissRequest = { showZoomMenu = false },
                            modifier         = Modifier.background(Color(0xFF1A1A1A))
                        ) {
                            zoomOptions.forEach { (label, zoom) ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = {
                                        Text(
                                            text  = label,
                                            color = if (deckState.zoomLevel == zoom) DJAccentPurple else DJTextPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = if (deckState.zoomLevel == zoom) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        onZoom(zoom)
                                        showZoomMenu = false
                                    }
                                )
                            }
                        }
                    }
                }

                // BPM value box — white border rectangle
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(DJBackground)
                        .border(1.dp, DJTextSecondary.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 5.dp, vertical = 3.dp)
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        // BPM — large bold
                        Text(
                            text       = if (deckState.bpm > 0f)
                                             "%.1f".format(deckState.bpm)
                                         else "--.-",
                            color      = DJTextPrimary,
                            fontSize   = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = (-0.5).sp
                        )
                        // Pitch % — small below
                        Text(
                            text      = if (deckState.pitchPercent >= 0f)
                                            "+%.1f%%".format(deckState.pitchPercent)
                                        else
                                            "%.1f%%".format(deckState.pitchPercent),
                            color     = DJTextSecondary,
                            fontSize  = 8.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                if (!alignEnd) {
                    // Deck A: BPM box first, then zoom button
                    Box {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .border(1.dp, DJTextSecondary.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                                .clickable { showZoomMenu = !showZoomMenu }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text     = "▼",
                                color    = DJTextSecondary,
                                fontSize = 9.sp
                            )
                        }
                        androidx.compose.material3.DropdownMenu(
                            expanded         = showZoomMenu,
                            onDismissRequest = { showZoomMenu = false },
                            modifier         = Modifier.background(Color(0xFF1A1A1A))
                        ) {
                            zoomOptions.forEach { (label, zoom) ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = {
                                        Text(
                                            text  = label,
                                            color = if (deckState.zoomLevel == zoom) DJAccentPurple else DJTextPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = if (deckState.zoomLevel == zoom) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        onZoom(zoom)
                                        showZoomMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // ── Middle: VU meter (thin vertical bar) ──────────────────────────
            Canvas(
                modifier = Modifier
                    .width(6.dp)
                    .weight(1f)
                    .padding(vertical = 6.dp)
                    .align(if (alignEnd) Alignment.End else Alignment.Start)
            ) {
                val w = size.width
                val h = size.height
                val segCount = 20
                val segH = h / segCount
                val gap = 1.5f

                for (i in 0 until segCount) {
                    // Simulate VU level — placeholder uses 60% fill
                    val filled = i < (segCount * 0.6f).toInt()
                    val segColor = when {
                        i > segCount * 0.85f -> DJAccentRed
                        i > segCount * 0.65f -> DJAccentGold
                        else                 -> if (filled) DJAccentGreen.copy(alpha = 0.8f)
                                                else DJSurfaceVar
                    }
                    val y = h - (i + 1) * segH + gap / 2
                    drawRect(
                        color   = segColor,
                        topLeft = Offset(0f, y),
                        size    = Size(w, segH - gap)
                    )
                }
            }

            // ── Bottom: Pitch fader track + thumb + reset button ──────────────
            Column(
                horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Pitch fader — vùng touch rộng 40dp cho dễ thao tác mobile
                val currentPitch by rememberUpdatedState(deckState.pitchPercent)

                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(100.dp)
                        .align(if (alignEnd) Alignment.End else Alignment.Start)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { _, dragAmount ->
                                // 100dp track = 16% range (-8% đến +8%)
                                // Kéo xuống = pitch tăng (BPM nhanh hơn) — chuẩn Pioneer
                                // Sensitivity giảm 40% cho dễ thao tác chính xác
                                val pxPerPercent = size.height / 16f
                                val delta = dragAmount / pxPerPercent * 0.6f
                                val newPitch = (currentPitch + delta).coerceIn(-8f, 8f)
                                onPitch(newPitch)
                            }
                        }
                ) {
                    // Track (thin centre line)
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .align(Alignment.Center)
                            .background(DJSurfaceVar)
                    )
                    // Thumb (wide flat rectangle)
                    val thumbOffsetFraction = (deckState.pitchPercent / 8f).coerceIn(-0.5f, 0.5f)
                    Box(
                        modifier = Modifier
                            .width(32.dp)
                            .height(18.dp)
                            .align(Alignment.Center)
                            .offset(y = (thumbOffsetFraction * 80).dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(DJTextSecondary)
                    )
                }

                // Reset / lock button — tap để reset pitch về 0
                Box(
                    modifier = Modifier
                        .width(33.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(DJSurfaceVar)
                        .border(1.dp, DJBorder, RoundedCornerShape(2.dp))
                        .clickable { onResetPitch() }
                )
            }
        }
    }
}

// ── Dual waveform canvas (WeDJ-style: parallel decks, red playhead) ───────────
@Composable
private fun WeDJDualWaveform(
    deckA: DeckState,
    deckB: DeckState,
    onSeekA: (Long) -> Unit,
    onSeekB: (Long) -> Unit,
    onZoomA: (Float) -> Unit,
    onZoomB: (Float) -> Unit,
    waveformCacheA: com.dcmdj.app.data.repository.WaveformCache? = null,
    waveformCacheB: com.dcmdj.app.data.repository.WaveformCache? = null,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.background(DJBackground)) {
        // Deck A — top half (with bottom padding for gap)
        com.dcmdj.app.ui.render.BitmapWaveformView(
            trackId      = deckA.track?.id,
            colorPixels  = waveformCacheA?.colorPixels,
            amplitude    = waveformCacheA?.amplitude,
            beatGrid     = waveformCacheA?.beatGrid?.toList()
                ?: deckA.track?.beatGrid ?: emptyList(),
            cuePoints    = deckA.hotCuePoints.ifEmpty { deckA.track?.cuePoints ?: emptyList() },
            phraseLabels = waveformCacheA?.phraseLabels
                ?: deckA.track?.phraseLabels ?: emptyList(),
            positionMs   = deckA.positionMs,
            durationMs   = deckA.track?.durationMs ?: 1L,
            bpm          = deckA.bpm,
            flipped      = false,
            deckId       = com.dcmdj.app.domain.model.DeckId.A,
            onSeek       = onSeekA,
            cuePositionMs = deckA.cuePositionMs,
            zoomLevel    = deckA.zoomLevel,
            modifier     = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.485f)
                .align(Alignment.TopCenter)
        )

        // Deck B — bottom half (with top padding for gap)
        com.dcmdj.app.ui.render.BitmapWaveformView(
            trackId      = deckB.track?.id,
            colorPixels  = waveformCacheB?.colorPixels,
            amplitude    = waveformCacheB?.amplitude,
            beatGrid     = waveformCacheB?.beatGrid?.toList()
                ?: deckB.track?.beatGrid ?: emptyList(),
            cuePoints    = deckB.hotCuePoints.ifEmpty { deckB.track?.cuePoints ?: emptyList() },
            phraseLabels = waveformCacheB?.phraseLabels
                ?: deckB.track?.phraseLabels ?: emptyList(),
            positionMs   = deckB.positionMs,
            durationMs   = deckB.track?.durationMs ?: 1L,
            bpm          = deckB.bpm,
            flipped      = true,
            deckId       = com.dcmdj.app.domain.model.DeckId.B,
            onSeek       = onSeekB,
            cuePositionMs = deckB.cuePositionMs,
            zoomLevel    = deckB.zoomLevel,
            modifier     = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.485f)
                .align(Alignment.BottomCenter)
        )

        // ── Shared overlay: RED playhead + gap divider ─────────────────────────
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midX = size.width / 2f
            val midY = size.height / 2f
            val gapHalf = 4f  // 3% gap between decks = ~4px each side

            // Gap area — draw black strip in the middle to separate decks
            drawRect(
                color   = DJBackground,
                topLeft = Offset(0f, midY - gapHalf),
                size    = Size(size.width, gapHalf * 2f)
            )

            // Horizontal divider lines at edges of gap
            drawLine(
                color       = DJBorder.copy(alpha = 0.8f),
                start       = Offset(0f, midY - gapHalf),
                end         = Offset(size.width, midY - gapHalf),
                strokeWidth = 1f
            )
            drawLine(
                color       = DJBorder.copy(alpha = 0.8f),
                start       = Offset(0f, midY + gapHalf),
                end         = Offset(size.width, midY + gapHalf),
                strokeWidth = 1f
            )

            // RED playhead line — prominent, full height (like WeDJ reference)
            drawLine(
                color       = DJAccentRed,
                start       = Offset(midX, 0f),
                end         = Offset(midX, size.height),
                strokeWidth = 2.5f
            )

            // Small gold/orange triangle at top of playhead (Deck A indicator)
            val triSize = 6f
            drawPath(
                path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(midX, 0f)
                    lineTo(midX - triSize, triSize * 1.5f)
                    lineTo(midX + triSize, triSize * 1.5f)
                    close()
                },
                color = DJAccentGold
            )

            // Small gold/orange triangle at bottom of playhead (Deck B indicator)
            drawPath(
                path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(midX, size.height)
                    lineTo(midX - triSize, size.height - triSize * 1.5f)
                    lineTo(midX + triSize, size.height - triSize * 1.5f)
                    close()
                },
                color = DJAccentGold
            )
        }

        // Zoom level label — Deck A (top half, left of center)
        val beatsVisibleA = (64f / deckA.zoomLevel.coerceAtLeast(1f)).toInt()
        Text(
            text       = "$beatsVisibleA Beats",
            color      = DJTextSecondary.copy(alpha = 0.7f),
            fontSize   = 10.sp,
            fontWeight = FontWeight.Normal,
            modifier   = Modifier
                .align(Alignment.TopCenter)
                .offset(x = (-40).dp, y = (0).dp)
                .padding(top = 4.dp)
        )

        // Zoom level label — Deck B (bottom half, left of center)
        val beatsVisibleB = (64f / deckB.zoomLevel.coerceAtLeast(1f)).toInt()
        Text(
            text       = "$beatsVisibleB Beats",
            color      = DJTextSecondary.copy(alpha = 0.7f),
            fontSize   = 10.sp,
            fontWeight = FontWeight.Normal,
            modifier   = Modifier
                .align(Alignment.CenterStart)
                .offset(x = 40.dp, y = 20.dp)
        )
    }
}

// ── Single waveform half ──────────────────────────────────────────────────────
@Composable
private fun WeDJWaveformHalf(
    deckState: DeckState,
    flipped: Boolean,
    onSeek: (Long) -> Unit,
    onZoom: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val waveform = deckState.track?.waveformData ?: FloatArray(0)
    val beatGrid = deckState.track?.beatGrid ?: emptyList()
    val cues     = deckState.hotCuePoints.ifEmpty { deckState.track?.cuePoints ?: emptyList() }
    val phrases  = deckState.track?.phraseLabels ?: emptyList()
    val duration = deckState.track?.durationMs?.toFloat() ?: 1f
    val posMs    = deckState.positionMs.toFloat()

    // 64 beats window
    val bpm      = deckState.bpm.takeIf { it > 0f } ?: deckState.track?.bpm ?: 0f
    val windowMs = if (bpm > 0f) (64f * 60_000f / bpm).coerceAtLeast(1000f) else 15_000f

    Canvas(
        modifier = modifier
            .background(DJSurfaceVar)
            .pointerInput(deckState.deckId) {
                detectTransformGestures { _, _, zoomDelta, _ ->
                    onZoom(deckState.zoomLevel * zoomDelta)
                }
            }
            .pointerInput(deckState.deckId) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat()
                    val ratio = offset.x / w - 0.5f
                    val seekMs = (posMs + ratio * windowMs).toLong()
                        .coerceIn(0L, duration.toLong())
                    onSeek(seekMs)
                }
            }
            .pointerInput(deckState.deckId) {
                detectHorizontalDragGestures { _, drag ->
                    val w = size.width.toFloat()
                    val delta = -(drag / w) * windowMs
                    val newPos = (posMs + delta).toLong()
                        .coerceIn(0L, duration.toLong())
                    onSeek(newPos)
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val startMs = posMs - windowMs / 2f
        val msPerPx = windowMs / w

        // ── Phrase bands ──────────────────────────────────────────────────────
        for (phrase in phrases) {
            val px = (phrase.positionMs - startMs) / msPerPx
            if (px > w) continue
            drawRect(
                color   = Color(phrase.color).copy(alpha = 0.35f),
                topLeft = Offset(px.coerceAtLeast(0f), 0f),
                size    = Size(180f, h)
            )
            // Phrase label text drawn via Canvas drawContext (skip for now — use Compose Text overlay)
        }

        // ── Beat grid ─────────────────────────────────────────────────────────
        for ((idx, beatMs) in beatGrid.withIndex()) {
            val px = (beatMs - startMs) / msPerPx
            if (px < 0 || px > w) continue
            val isBar = idx % 4 == 0
            drawLine(
                color       = if (isBar) Color.White.copy(alpha = 0.35f)
                              else DJBorder.copy(alpha = 0.5f),
                start       = Offset(px, 0f),
                end         = Offset(px, h),
                strokeWidth = if (isBar) 1.2f else 0.7f
            )
            // Beat tick marks at top/bottom edge
            if (!isBar) {
                val tickY = if (flipped) h - 4f else 4f
                drawLine(
                    color       = DJAccentRed.copy(alpha = 0.7f),
                    start       = Offset(px, if (flipped) h else 0f),
                    end         = Offset(px, tickY),
                    strokeWidth = 1f
                )
            }
        }

        // ── Waveform bars ─────────────────────────────────────────────────────
        if (waveform.isNotEmpty()) {
            for (px in 0 until w.toInt()) {
                val sampleMs  = startMs + px * msPerPx
                val sampleIdx = ((sampleMs / duration) * waveform.size)
                    .toInt().coerceIn(0, waveform.size - 1)
                val amp  = waveform[sampleIdx].coerceIn(0f, 1f)
                val barH = (amp * h * 0.88f).coerceAtLeast(1f)
                val col  = waveformBarColor(amp, px / w)

                if (flipped) {
                    drawLine(
                        color       = col,
                        start       = Offset(px.toFloat(), 0f),
                        end         = Offset(px.toFloat(), barH),
                        strokeWidth = 1.5f,
                        cap         = StrokeCap.Round
                    )
                } else {
                    drawLine(
                        color       = col,
                        start       = Offset(px.toFloat(), h - barH),
                        end         = Offset(px.toFloat(), h),
                        strokeWidth = 1.5f,
                        cap         = StrokeCap.Round
                    )
                }
            }
        } else {
            // Empty state — flat line
            drawLine(
                color       = DJBorder,
                start       = Offset(0f, h / 2f),
                end         = Offset(w, h / 2f),
                strokeWidth = 1f
            )
        }

        // ── Cue markers ───────────────────────────────────────────────────────
        for (cue in cues) {
            val px = (cue.positionMs - startMs) / msPerPx
            if (px < 0 || px > w) continue
            val cc = Color(cue.color)
            val ts = 7f
            drawPath(
                path = androidx.compose.ui.graphics.Path().apply {
                    if (flipped) {
                        moveTo(px, 0f); lineTo(px - ts, ts); lineTo(px + ts, ts)
                    } else {
                        moveTo(px, h); lineTo(px - ts, h - ts); lineTo(px + ts, h - ts)
                    }
                    close()
                },
                color = cc
            )
            drawLine(
                color = cc.copy(alpha = 0.5f),
                start = Offset(px, 0f),
                end   = Offset(px, h),
                strokeWidth = 1f
            )
        }
    }
}

/** WeDJ-style colour: position in track + amplitude → hue */
private fun waveformBarColor(amp: Float, tPos: Float): Color {
    // Blend between freq-band colours based on position
    val base = when {
        tPos < 0.33f -> lerpColor(DJWaveformLow,  DJWaveformMid,  tPos / 0.33f)
        tPos < 0.66f -> lerpColor(DJWaveformMid,  DJWaveformHigh, (tPos - 0.33f) / 0.33f)
        else         -> lerpColor(DJWaveformHigh, DJWaveformPeak, (tPos - 0.66f) / 0.34f)
    }
    return base.copy(alpha = 0.5f + amp * 0.5f)
}

// ─────────────────────────────────────────────────────────────────────────────
// VERTICAL waveform view — Deck A trái, Deck B phải, scroll dưới lên trên
//
//  ┌──────────┬──────────┐
//  │          │          │
//  │  Deck A  │  Deck B  │
//  │ waveform │ waveform │
//  │  (dọc)   │  (dọc)   │
//  │          │          │
//  │  playhead ngang     │
//  │  ở giữa chiều cao   │
//  └──────────┴──────────┘
//
// Bars vẽ ngang (amplitude trái-phải từ center),
// thời gian chạy từ dưới lên trên.
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun WeDJVerticalWaveform(
    deckA: DeckState,
    deckB: DeckState,
    onSeekA: (Long) -> Unit,
    onSeekB: (Long) -> Unit,
    waveformCacheA: com.dcmdj.app.data.repository.WaveformCache? = null,
    waveformCacheB: com.dcmdj.app.data.repository.WaveformCache? = null,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.background(DJBackground)) {

        // Deck A — left half with gap (vertical waveform, scroll bottom-to-top)
        // Phrase band ở cạnh phải → tạo khoảng trống giữa 2 deck
        com.dcmdj.app.ui.render.VerticalBitmapWaveformView(
            trackId       = deckA.track?.id,
            colorPixels   = waveformCacheA?.colorPixels,
            amplitude     = waveformCacheA?.amplitude,
            beatGrid      = waveformCacheA?.beatGrid?.toList()
                ?: deckA.track?.beatGrid ?: emptyList(),
            cuePoints     = deckA.hotCuePoints.ifEmpty { deckA.track?.cuePoints ?: emptyList() },
            phraseLabels  = waveformCacheA?.phraseLabels
                ?: deckA.track?.phraseLabels ?: emptyList(),
            positionMs    = deckA.positionMs,
            durationMs    = deckA.track?.durationMs ?: 1L,
            bpm           = deckA.bpm,
            deckId        = com.dcmdj.app.domain.model.DeckId.A,
            onSeek        = onSeekA,
            cuePositionMs = deckA.cuePositionMs,
            zoomLevel     = deckA.zoomLevel,
            modifier      = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.48f)  // 48% — để lại 4% gap ở giữa
                .align(Alignment.CenterStart)
        )

        // Deck B — right half with gap (vertical waveform, scroll bottom-to-top)
        // Phrase band ở cạnh trái → tạo khoảng trống giữa 2 deck
        com.dcmdj.app.ui.render.VerticalBitmapWaveformView(
            trackId       = deckB.track?.id,
            colorPixels   = waveformCacheB?.colorPixels,
            amplitude     = waveformCacheB?.amplitude,
            beatGrid      = waveformCacheB?.beatGrid?.toList()
                ?: deckB.track?.beatGrid ?: emptyList(),
            cuePoints     = deckB.hotCuePoints.ifEmpty { deckB.track?.cuePoints ?: emptyList() },
            phraseLabels  = waveformCacheB?.phraseLabels
                ?: deckB.track?.phraseLabels ?: emptyList(),
            positionMs    = deckB.positionMs,
            durationMs    = deckB.track?.durationMs ?: 1L,
            bpm           = deckB.bpm,
            deckId        = com.dcmdj.app.domain.model.DeckId.B,
            onSeek        = onSeekB,
            cuePositionMs = deckB.cuePositionMs,
            zoomLevel     = deckB.zoomLevel,
            modifier      = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.48f)  // 48% — để lại 4% gap ở giữa
                .align(Alignment.CenterEnd)
        )

        // Shared overlays
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midX = size.width / 2f
            val midY = size.height / 2f

            // Vertical centre divider (between Deck A and B)
            drawLine(DJBorder, Offset(midX, 0f), Offset(midX, size.height), 1f)

            // Horizontal playhead (cố định ở giữa chiều cao)
            drawLine(Color.White, Offset(0f, midY), Offset(size.width, midY), 2.5f)

            // Gold arrows at playhead (◄► indicators)
            val arrowSize = 7f
            // Left arrow (Deck A side)
            drawPath(
                path = Path().apply {
                    moveTo(midX - 4f, midY)
                    lineTo(midX - 4f - arrowSize, midY - arrowSize)
                    lineTo(midX - 4f - arrowSize, midY + arrowSize)
                    close()
                },
                color = DJAccentGold
            )
            // Right arrow (Deck B side)
            drawPath(
                path = Path().apply {
                    moveTo(midX + 4f, midY)
                    lineTo(midX + 4f + arrowSize, midY - arrowSize)
                    lineTo(midX + 4f + arrowSize, midY + arrowSize)
                    close()
                },
                color = DJAccentGold
            )

            // Gold diamond at center
            val d = 6f
            drawPath(
                path = Path().apply {
                    moveTo(midX - d, midY)
                    lineTo(midX, midY - d)
                    lineTo(midX + d, midY)
                    lineTo(midX, midY + d)
                    close()
                },
                color = DJAccentGold
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// (VerticalWaveformHalf removed — now using BitmapWaveformView in vertical layout)
// ─────────────────────────────────────────────────────────────────────────────
// Triangle (chevron) trigger button — cạnh BPM column
// Hình tam giác ∧ viền tím, nền đen, như ảnh
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun BpmTriangleButton(
    isOpen: Boolean,
    expandRight: Boolean,   // true = Deck A (panel bật phải), false = Deck B (bật trái)
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(18.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF0A0A0A))
            .border(
                width = 1.dp,
                color = if (isOpen) DJAccentPurple else Color(0xFF333333),
                shape = RoundedCornerShape(3.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // Chevron — ∧ khi đóng, ∨ khi mở (hoặc > / < theo hướng)
        val arrow = when {
            isOpen && expandRight  -> "‹"   // đang mở, Deck A → thu lại
            !isOpen && expandRight -> "›"   // đóng, Deck A → bật phải
            isOpen && !expandRight -> "›"   // đang mở, Deck B → thu lại
            else                   -> "‹"   // đóng, Deck B → bật trái
        }
        Text(
            text       = arrow,
            color      = if (isOpen) DJAccentPurple else DJTextMuted,
            fontSize   = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Pitch sub-panel — 3 nút dọc: + / RST / -
// Bật ra ngang cạnh BPM column
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun PitchSubPanel(
    onPlus: () -> Unit,
    onReset: () -> Unit,
    onMinus: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(44.dp)
            .wrapContentHeight()
            .clip(RoundedCornerShape(5.dp))
            .background(Color(0xFF0D0D0D))
            .border(1.dp, Color(0xFF2A2A2A), RoundedCornerShape(5.dp)),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        // + button
        PitchSubCell(
            label   = "+",
            color   = DJAccentGreen,
            onClick = onPlus
        )

        // Divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0xFF222222))
        )

        // RST button
        PitchSubCell(
            label   = "RST",
            color   = DJTextSecondary,
            onClick = onReset,
            fontSize = 9.sp
        )

        // Divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0xFF222222))
        )

        // - button
        PitchSubCell(
            label   = "−",
            color   = DJAccentRed,
            onClick = onMinus
        )
    }
}

@Composable
private fun PitchSubCell(
    label: String,
    color: Color,
    onClick: () -> Unit,
    fontSize: androidx.compose.ui.unit.TextUnit = 14.sp
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(Color(0xFF111111))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text       = label,
            color      = color,
            fontSize   = fontSize,
            fontWeight = FontWeight.Bold,
            textAlign  = TextAlign.Center
        )
    }
}
