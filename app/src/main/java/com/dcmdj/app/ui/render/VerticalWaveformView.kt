package com.dcmdj.app.ui.render

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.dcmdj.app.domain.model.CuePoint
import com.dcmdj.app.domain.model.DeckId
import com.dcmdj.app.domain.model.PhraseLabel
import com.dcmdj.app.ui.theme.*

/**
 * Vertical waveform — sóng chạy từ DƯỚI LÊN TRÊN.
 *
 * Visual:
 *  - Bars vẽ NGANG (amplitude trái-phải từ center)
 *  - Thời gian: future ở dưới, past ở trên
 *  - Beat grid = đường NGANG
 *  - Playhead = đường NGANG cố định ở giữa chiều cao
 *  - Cue marker = đường NGANG
 */
@Composable
fun VerticalBitmapWaveformView(
    trackId: String?,
    colorPixels: IntArray?,
    amplitude: FloatArray?,
    beatGrid: List<Long>,
    cuePoints: List<CuePoint>,
    phraseLabels: List<PhraseLabel> = emptyList(),
    positionMs: Long,
    durationMs: Long,
    bpm: Float,
    deckId: DeckId,
    onSeek: (Long) -> Unit,
    cuePositionMs: Long = -1L,
    zoomLevel: Float = 1f,
    modifier: Modifier = Modifier
) {
    // Cố định 16 beats hiển thị (giống giao diện ngang nhưng compact hơn cho dọc)
    val targetWindowMs = remember(bpm) {
        if (bpm > 0f) (16f * 60_000f / bpm).coerceAtLeast(500f)
        else 8_000f
    }
    val windowMs by animateFloatAsState(targetWindowMs, tween(200), label = "vWindowMs")
    val posF = positionMs.toFloat()
    val durF = durationMs.toFloat().coerceAtLeast(1f)

    val currentPosMs by rememberUpdatedState(positionMs)
    val currentWindowMs by rememberUpdatedState(windowMs)
    val currentDurMs by rememberUpdatedState(durationMs)

    Canvas(
        modifier = modifier
            .background(DJBackground)
            .pointerInput(deckId) {
                detectTapGestures { offset ->
                    val h = size.height.toFloat()
                    // Tap: vị trí Y → time offset (dưới = future, trên = past)
                    val ratio = 0.5f - offset.y / h  // 0.5 = center = current pos
                    val seekMs = (currentPosMs + (ratio * currentWindowMs).toLong())
                        .coerceIn(0L, currentDurMs)
                    onSeek(seekMs)
                }
            }
            .pointerInput(deckId) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragStartPos = currentPosMs
                    verticalDrag(down.id) { change ->
                        val h = size.height.toFloat()
                        if (h <= 0f) return@verticalDrag
                        val dy = change.positionChange().y
                        // Drag lên = tiến, drag xuống = lùi
                        val deltaMs = (dy / h) * currentWindowMs
                        dragStartPos = (dragStartPos + deltaMs.toLong())
                            .coerceIn(0L, currentDurMs)
                        onSeek(dragStartPos)
                        change.consume()
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val iw = w.toInt()
        val ih = h.toInt()

        if (trackId == null || iw <= 0 || ih <= 0) {
            drawLine(DJBorder.copy(alpha = 0.3f), Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), 0.5f)
            return@Canvas
        }

        if (colorPixels == null || amplitude == null) {
            drawLine(DJBorder.copy(alpha = 0.3f), Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), 0.5f)
            return@Canvas
        }

        // ── Vẽ waveform bars ngang ────────────────────────────────────────────
        val resolution = amplitude.size
        val msPerPy = windowMs / h
        val viewStartMs = posF - windowMs / 2f
        val centerX = w / 2f
        val maxBarW = w * 0.42f  // max bar extends 42% of half-width

        for (py in 0 until ih) {
            // Y=0 = top = past, Y=h = bottom = future
            // Invert: Y=0 → furthest past, Y=h → furthest future
            val timeMs = viewStartMs + (h - py) * msPerPy  // bottom-to-top
            if (timeMs < 0f || timeMs > durF) continue

            val sampleIdx = ((timeMs / durF) * resolution).toInt().coerceIn(0, resolution - 1)
            val amp = amplitude[sampleIdx].coerceIn(0f, 1f)
            val barW = amp * maxBarW

            if (barW < 0.5f) continue

            val color = Color(colorPixels[sampleIdx])

            // Symmetric bars: extend left and right from center
            drawLine(
                color       = color,
                start       = Offset(centerX - barW, py.toFloat()),
                end         = Offset(centerX + barW, py.toFloat()),
                strokeWidth = 1.5f
            )
        }

        // ── Beat grid (đường ngang — WeDJ style, giống giao diện ngang) ──────────
        // Extrapolate beat lines to cover full visible window (not just beatGrid array)
        if (bpm > 0f) {
            val beatIntervalMs = 60_000f / bpm
            val viewEndMs = viewStartMs + windowMs

            // Find the first beat reference point
            val firstBeatMs = if (beatGrid.isNotEmpty()) beatGrid[0].toFloat() else 0f

            // Calculate how many beats back from firstBeatMs we need to go
            val beatsBeforeFirst = ((firstBeatMs - viewStartMs) / beatIntervalMs).toInt() + 1
            val drawStartBeatMs = firstBeatMs - beatsBeforeFirst * beatIntervalMs

            // Global offset for bar detection (every 4 beats = bar)
            val globalOffset = beatsBeforeFirst % 4

            var currentBeatMs = drawStartBeatMs
            var localIdx = 0
            while (currentBeatMs <= viewEndMs) {
                val py = h - (currentBeatMs - viewStartMs) / msPerPy  // bottom-to-top

                if (py >= -2f && py <= h + 2f) {
                    // Determine if this is a bar line (every 4 beats aligned to original grid)
                    val isBar = if (beatGrid.isNotEmpty()) {
                        ((localIdx + (4 - globalOffset)) % 4) == 0
                    } else {
                        localIdx % 4 == 0
                    }

                    // Beat grid horizontal lines — FULL WIDTH, clearly visible
                    drawLine(
                        color       = if (isBar) Color.White.copy(alpha = 0.5f)
                                      else Color.White.copy(alpha = 0.22f),
                        start       = Offset(0f, py),
                        end         = Offset(w, py),
                        strokeWidth = if (isBar) 1.5f else 0.8f
                    )

                    // Red tick triangles at LEFT and RIGHT edges (giống ngang có ở top/bottom)
                    val triSize = 4f
                    // LEFT edge tick
                    drawPath(
                        path = Path().apply {
                            moveTo(0f, py)
                            lineTo(triSize * 2f, py - triSize)
                            lineTo(triSize * 2f, py + triSize)
                            close()
                        },
                        color = if (isBar) Color(0xFFFF3333).copy(alpha = 0.95f)
                                else Color(0xFFFF3333).copy(alpha = 0.6f)
                    )
                    // RIGHT edge tick
                    drawPath(
                        path = Path().apply {
                            moveTo(w, py)
                            lineTo(w - triSize * 2f, py - triSize)
                            lineTo(w - triSize * 2f, py + triSize)
                            close()
                        },
                        color = if (isBar) Color(0xFFFF3333).copy(alpha = 0.95f)
                                else Color(0xFFFF3333).copy(alpha = 0.6f)
                    )
                }

                currentBeatMs += beatIntervalMs
                localIdx++
            }
        }

        // ── Cue marker (đường ngang vàng) ─────────────────────────────────────
        if (cuePositionMs >= 0L) {
            val cuePy = h - (cuePositionMs - viewStartMs) / msPerPy
            if (cuePy in 0f..h) {
                drawLine(Color.White.copy(alpha = 0.9f), Offset(0f, cuePy), Offset(w, cuePy), 2f)
                drawLine(Color.White.copy(alpha = 0.2f), Offset(0f, cuePy), Offset(w, cuePy), 8f)
            }
        }

        // ── Hot cue markers ───────────────────────────────────────────────────
        for (cue in cuePoints) {
            val py = h - (cue.positionMs - viewStartMs) / msPerPy
            if (py < 0f || py > h) continue
            val cc = Color(cue.color)
            drawLine(cc.copy(alpha = 0.5f), Offset(0f, py), Offset(w, py), 1.5f)
        }

        // ── Phrase bands (dọc — giống giao diện ngang) ────────────────────────
        // Deck A: phrase band ở cạnh PHẢI (gần center divider)
        // Deck B: phrase band ở cạnh TRÁI (gần center divider)
        val phraseBandW = 20f
        val phraseBandX = if (deckId == DeckId.A) w - phraseBandW else 0f

        for ((pIdx, phrase) in phraseLabels.withIndex()) {
            val pyStart = h - (phrase.positionMs - viewStartMs) / msPerPy  // bottom-to-top
            // Calculate height: from this phrase to next phrase (or end of visible area)
            val nextPhraseMs = if (pIdx < phraseLabels.size - 1)
                phraseLabels[pIdx + 1].positionMs
            else
                (posF + windowMs / 2f).toLong() + 1000L

            val pyEnd = h - (nextPhraseMs - viewStartMs) / msPerPy  // bottom-to-top

            // pyStart is lower (larger Y), pyEnd is higher (smaller Y) because bottom-to-top
            val top = pyEnd.coerceAtLeast(0f)
            val bottom = pyStart.coerceAtMost(h)

            // Skip if entirely off-screen
            if (bottom < 0f || top > h) continue
            val bandHeight = (bottom - top).coerceAtLeast(1f)

            val phraseColor = Color(phrase.color)

            // Draw colored band background
            drawRect(
                color   = phraseColor.copy(alpha = 0.75f),
                topLeft = Offset(phraseBandX, top),
                size    = Size(phraseBandW, bandHeight)
            )

            // Draw phrase label text (rotated concept — draw vertically)
            if (bandHeight > 30f) {
                drawIntoCanvas { canvas ->
                    canvas.save()
                    val textX = phraseBandX + phraseBandW / 2f
                    val textY = top + bandHeight / 2f + 12f
                    canvas.nativeCanvas.drawText(
                        phrase.label,
                        textX - 8f,
                        textY,
                        android.graphics.Paint().apply {
                            color = android.graphics.Color.WHITE
                            textSize = 11f
                            isFakeBoldText = true
                            isAntiAlias = true
                            textAlign = android.graphics.Paint.Align.CENTER
                            setShadowLayer(2f, 0f, 1f, android.graphics.Color.BLACK)
                        }
                    )
                    canvas.restore()
                }
            }
        }

        // ── Beat counter within current phrase ────────────────────────────────
        if (bpm > 0f && phraseLabels.isNotEmpty()) {
            val beatIntervalMs = 60_000f / bpm

            // Find current phrase
            var currentPhraseStartMs = 0L
            for (phrase in phraseLabels) {
                if (phrase.positionMs <= positionMs) {
                    currentPhraseStartMs = phrase.positionMs
                } else break
            }

            // Calculate beat number within current phrase (1-based)
            val msIntoPhraseF = (positionMs - currentPhraseStartMs).toFloat()
            val beatInPhrase = if (beatIntervalMs > 0f)
                ((msIntoPhraseF / beatIntervalMs).toInt() + 1)
            else 1

            // Draw beat counter near playhead (center of height)
            val counterX = if (deckId == DeckId.A) w * 0.25f else w * 0.75f
            val counterY = h / 2f - 12f

            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(
                    "$beatInPhrase",
                    counterX,
                    counterY,
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(180, 255, 255, 255)
                        textSize = 18f
                        isFakeBoldText = true
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.CENTER
                        setShadowLayer(3f, 0f, 1f, android.graphics.Color.BLACK)
                        typeface = android.graphics.Typeface.MONOSPACE
                    }
                )
            }
        }
    }
}
