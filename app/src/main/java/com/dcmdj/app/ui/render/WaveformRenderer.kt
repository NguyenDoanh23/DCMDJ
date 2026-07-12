package com.dcmdj.app.ui.render

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalDragOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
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
 * High-performance waveform renderer — WeDJ/rekordbox style.
 *
 * Visual style (matching reference screenshot):
 *  - Deck A (flipped=false): bars grow DOWNWARD from a top baseline (~15% from top)
 *  - Deck B (flipped=true): bars grow DOWNWARD from a top baseline (~15% from top)
 *  - Beat grid: thin white/gray vertical lines, bar lines (every 4 beats) slightly brighter
 *  - Beat tick markers: small red/dark triangles at TOP edge (Deck A) or BOTTOM edge (Deck B)
 *  - Phrase bands: semi-transparent colored horizontal band with label
 *  - Background: pure black
 *  - Cue markers: colored triangles at edge + vertical line
 *
 * States:
 *  - No track (trackId=null): empty flat line
 *  - Analyzing (trackId!=null, colorPixels=null): animated scanning line
 *  - Ready (colorPixels!=null): bitmap scroll + overlays
 */
@Composable
fun BitmapWaveformView(
    trackId: String?,
    colorPixels: IntArray?,
    amplitude: FloatArray?,
    beatGrid: List<Long>,
    cuePoints: List<CuePoint>,
    phraseLabels: List<PhraseLabel>,
    positionMs: Long,
    durationMs: Long,
    bpm: Float,
    flipped: Boolean,
    deckId: DeckId,
    onSeek: (Long) -> Unit,
    cuePositionMs: Long = -1L,
    zoomLevel: Float = 1f,
    modifier: Modifier = Modifier
) {
    val targetWindowMs = remember(bpm, zoomLevel) {
        if (bpm > 0f) ((64f / zoomLevel.coerceAtLeast(1f)) * 60_000f / bpm).coerceAtLeast(500f)
        else 15_000f
    }
    val windowMs by androidx.compose.animation.core.animateFloatAsState(
        targetValue   = targetWindowMs,
        animationSpec = androidx.compose.animation.core.tween(200),
        label         = "windowMs"
    )
    val posF     = positionMs.toFloat()
    val durF     = durationMs.toFloat().coerceAtLeast(1f)

    // rememberUpdatedState: lambda trong pointerInput luôn đọc giá trị mới nhất
    // mà không cần restart gesture detector khi positionMs thay đổi
    val currentPosMs  by rememberUpdatedState(positionMs)
    val currentWindowMs by rememberUpdatedState(windowMs)
    val currentDurMs  by rememberUpdatedState(durationMs)

    val infiniteTransition = rememberInfiniteTransition(label = "waveformScan")
    val scanProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue  = 1f,
        animationSpec = infiniteRepeatable(
            animation  = tween(2500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scanX"
    )

    // Bitmap cache
    var cachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lastKey by remember { mutableStateOf("") }

    Canvas(
        modifier = modifier
            .background(DJBackground)
            .pointerInput(deckId) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat()
                    val ratio = offset.x / w - 0.5f
                    val seekMs = (currentPosMs + (ratio * currentWindowMs).toLong())
                        .coerceIn(0L, currentDurMs)
                    onSeek(seekMs)
                }
            }
            .pointerInput(deckId) {
                // Drag seek: accumulate delta per event, dùng currentPosMs realtime
                // để mỗi drag event tính từ vị trí hiện tại — không bị drift
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dragStartPos = currentPosMs
                    var lastX = down.position.x
                    horizontalDrag(down.id) { change ->
                        val w = size.width.toFloat()
                        if (w <= 0f) return@horizontalDrag
                        val dx = change.positionChange().x
                        val deltaMs = -(dx / w) * currentWindowMs
                        dragStartPos = (dragStartPos + deltaMs.toLong())
                            .coerceIn(0L, currentDurMs)
                        onSeek(dragStartPos)
                        lastX = change.position.x
                        change.consume()
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val iw = w.toInt()
        val ih = h.toInt()

        // ── State 1: No track loaded ──────────────────────────────────────────
        if (trackId == null) {
            // Empty state — just black with subtle center line
            drawLine(DJBorder.copy(alpha = 0.3f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 0.5f)
            return@Canvas
        }

        // ── State 2: Track loaded but analyzing (no waveform data yet) ────────
        if (colorPixels == null || amplitude == null) {
            drawLine(DJBorder.copy(alpha = 0.3f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 0.5f)

            // Scanning line (red/orange, moves left to right)
            val scanX = scanProgress * w
            drawLine(
                color       = DJAccentRed.copy(alpha = 0.6f),
                start       = Offset(scanX, 0f),
                end         = Offset(scanX, h),
                strokeWidth = 2f
            )
            drawRect(
                color   = DJAccentRed.copy(alpha = 0.05f),
                topLeft = Offset((scanX - 40f).coerceAtLeast(0f), 0f),
                size    = Size(80f, h)
            )
            return@Canvas
        }

        // ── State 3: Waveform ready — render bitmap ───────────────────────────
        if (iw <= 0 || ih <= 0) return@Canvas

        // Build/cache bitmap
        val key = WaveformBitmapCache.key(trackId, colorPixels.size, ih, flipped)
        if (key != lastKey || cachedBitmap == null || cachedBitmap?.isRecycled == true) {
            cachedBitmap = WaveformBitmapCache.get(trackId, colorPixels.size, ih, flipped)
            if (cachedBitmap == null) {
                val bmp = WaveformBitmapBuilder.build(
                    colorPixels, amplitude, colorPixels.size, ih, flipped
                )
                WaveformBitmapCache.put(trackId, colorPixels.size, ih, flipped, bmp)
                cachedBitmap = bmp
            }
            lastKey = key
        }

        val bitmap = cachedBitmap ?: return@Canvas
        val bmpW = bitmap.width

        // Calculate visible window in bitmap coordinates.
        // startMs can be negative (near start of track) or beyond durF (near end).
        // In those cases the waveform must NOT be stretched to fill the canvas —
        // instead it starts/ends at the playhead (centre) with black padding on the
        // side that has no audio data.  This keeps the playhead anchored at the
        // centre and the waveform "growing" from it as playback progresses.
        val startMs = posF - windowMs / 2f
        val endMs   = posF + windowMs / 2f

        // How many canvas pixels correspond to the pre-track / post-track silence
        val msPerPx   = windowMs / w
        val dstLeft   = if (startMs < 0f)  ((-startMs) / msPerPx) else 0f
        val dstRight  = if (endMs > durF)  (w - (endMs - durF) / msPerPx) else w

        val srcLeft  = ((startMs.coerceAtLeast(0f) / durF) * bmpW).toInt().coerceIn(0, bmpW - 1)
        val srcRight = ((endMs.coerceAtMost(durF)  / durF) * bmpW).toInt().coerceIn(srcLeft + 1, bmpW)

        // Draw bitmap slice into the valid region only; the rest stays black (DJBackground)
        if (dstLeft < dstRight) {
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawBitmap(
                    bitmap,
                    Rect(srcLeft, 0, srcRight, bitmap.height),
                    Rect(dstLeft.toInt(), 0, dstRight.toInt(), ih),
                    null
                )
            }
        }

        // ── Overlay: Beat grid (WeDJ style — FULL HEIGHT lines, visible everywhere) ─
        // Beat grid lines are drawn across the ENTIRE deck area including silent/empty regions.
        // We extrapolate lines beyond the beat grid array to cover the full visible window.
        val viewStartMs = posF - windowMs / 2f
        val viewEndMs   = posF + windowMs / 2f

        if (bpm > 0f) {
            val beatIntervalMs = 60_000f / bpm

            // Determine the first beat line to draw (may be before beatGrid[0])
            // Find the beat closest to viewStartMs by extrapolating from the first known beat
            val firstBeatMs = if (beatGrid.isNotEmpty()) beatGrid[0].toFloat() else 0f

            // Calculate how many beats back from firstBeatMs we need to go
            val beatsBeforeFirst = ((firstBeatMs - viewStartMs) / beatIntervalMs).toInt() + 1
            val drawStartBeatMs = firstBeatMs - beatsBeforeFirst * beatIntervalMs

            // Calculate the global beat index offset for bar detection (every 4 beats = bar)
            // We want bar lines to align with the original beat grid
            val globalOffset = beatsBeforeFirst % 4

            var currentBeatMs = drawStartBeatMs
            var localIdx = 0
            while (currentBeatMs <= viewEndMs) {
                val px = (currentBeatMs - viewStartMs) / msPerPx

                if (px >= -2f && px <= w + 2f) {
                    // Determine if this is a bar line (every 4 beats aligned to original grid)
                    val globalBeatIdx = localIdx - beatsBeforeFirst
                    val isBar = if (beatGrid.isNotEmpty()) {
                        // Align to original beat grid: beat 0, 4, 8... are bars
                        ((localIdx + (4 - globalOffset)) % 4) == 0
                    } else {
                        localIdx % 4 == 0
                    }

                    // Beat grid vertical lines — FULL HEIGHT, clearly visible
                    drawLine(
                        color       = if (isBar) Color.White.copy(alpha = 0.5f)
                                      else Color.White.copy(alpha = 0.22f),
                        start       = Offset(px, 0f),
                        end         = Offset(px, h),
                        strokeWidth = if (isBar) 1.5f else 0.8f
                    )

                    // Red tick triangles at TOP and BOTTOM edges
                    val triSize = 4f
                    // TOP edge tick
                    drawPath(
                        path = Path().apply {
                            moveTo(px, 0f)
                            lineTo(px - triSize, triSize * 2f)
                            lineTo(px + triSize, triSize * 2f)
                            close()
                        },
                        color = if (isBar) DJAccentRed.copy(alpha = 0.95f)
                                else DJAccentRed.copy(alpha = 0.6f)
                    )
                    // BOTTOM edge tick
                    drawPath(
                        path = Path().apply {
                            moveTo(px, h)
                            lineTo(px - triSize, h - triSize * 2f)
                            lineTo(px + triSize, h - triSize * 2f)
                            close()
                        },
                        color = if (isBar) DJAccentRed.copy(alpha = 0.95f)
                                else DJAccentRed.copy(alpha = 0.6f)
                    )
                }

                currentBeatMs += beatIntervalMs
                localIdx++
            }
        }

        // ── Overlay: Phrase bands (rekordbox/WeDJ style) ──────────────────────
        // Deck A (flipped=false): phrase band at BOTTOM (closer to center divider)
        // Deck B (flipped=true): phrase band at TOP (closer to center divider)
        val phraseBandH = 22f
        val phraseBandY = if (!flipped) h - phraseBandH else 0f

        for ((pIdx, phrase) in phraseLabels.withIndex()) {
            val pxStart = (phrase.positionMs - viewStartMs) / msPerPx
            // Calculate width: from this phrase to next phrase (or end of visible area)
            val nextPhraseMs = if (pIdx < phraseLabels.size - 1)
                phraseLabels[pIdx + 1].positionMs
            else
                (posF + windowMs / 2f).toLong() + 1000L

            val pxEnd = (nextPhraseMs - viewStartMs) / msPerPx

            // Skip if entirely off-screen
            if (pxEnd < 0f || pxStart > w) continue

            val clampedStart = pxStart.coerceAtLeast(0f)
            val clampedEnd = pxEnd.coerceAtMost(w)
            val phraseWidth = (clampedEnd - clampedStart).coerceAtLeast(1f)

            val phraseColor = Color(phrase.color)

            // Draw colored band background
            drawRect(
                color   = phraseColor.copy(alpha = 0.75f),
                topLeft = Offset(clampedStart, phraseBandY),
                size    = Size(phraseWidth, phraseBandH)
            )

            // Draw phrase label text — larger and bolder
            if (pxStart >= -80f && phraseWidth > 35f) {
                val textX = clampedStart + 6f
                val textY = if (!flipped) phraseBandY + phraseBandH - 5f
                            else phraseBandY + phraseBandH - 5f
                drawContext.canvas.nativeCanvas.drawText(
                    phrase.label,
                    textX,
                    textY,
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.WHITE
                        textSize = 16f
                        isFakeBoldText = true
                        isAntiAlias = true
                        setShadowLayer(3f, 0f, 1f, android.graphics.Color.BLACK)
                    }
                )
            }
        }

        // ── Overlay: Cue markers (hot cues) ──────────────────────────────────
        for (cue in cuePoints) {
            val px = (cue.positionMs - viewStartMs) / msPerPx
            if (px < 0f || px > w) continue
            val cc = Color(cue.color)
            val ts = 6f

            // Triangle at edge
            drawPath(
                path = Path().apply {
                    if (flipped) {
                        moveTo(px, h); lineTo(px - ts, h - ts * 1.5f); lineTo(px + ts, h - ts * 1.5f)
                    } else {
                        moveTo(px, 0f); lineTo(px - ts, ts * 1.5f); lineTo(px + ts, ts * 1.5f)
                    }
                    close()
                },
                color = cc
            )
            // Vertical line through waveform
            drawLine(cc.copy(alpha = 0.4f), Offset(px, 0f), Offset(px, h), 1f)
        }

        // ── Overlay: Main CUE marker ──────────────────────────────────────────
        // Đường dọc trắng/vàng nổi bật — vị trí cue chính của deck (set bằng nút CUE)
        if (cuePositionMs >= 0L) {
            val cuePx = (cuePositionMs - viewStartMs) / msPerPx
            if (cuePx >= 0f && cuePx <= w) {
                // Đường dọc trắng đậm
                drawLine(
                    color       = Color.White.copy(alpha = 0.9f),
                    start       = Offset(cuePx, 0f),
                    end         = Offset(cuePx, h),
                    strokeWidth = 2f
                )
                // Glow nhẹ xung quanh
                drawLine(
                    color       = Color.White.copy(alpha = 0.2f),
                    start       = Offset(cuePx, 0f),
                    end         = Offset(cuePx, h),
                    strokeWidth = 8f
                )
                // Tam giác vàng ở mép (Deck A: trên, Deck B: dưới)
                val triSize = 8f
                drawPath(
                    path = Path().apply {
                        if (!flipped) {
                            // Deck A: tam giác ở mép trên, chỉ xuống
                            moveTo(cuePx, 0f)
                            lineTo(cuePx - triSize, triSize * 1.8f)
                            lineTo(cuePx + triSize, triSize * 1.8f)
                        } else {
                            // Deck B: tam giác ở mép dưới, chỉ lên
                            moveTo(cuePx, h)
                            lineTo(cuePx - triSize, h - triSize * 1.8f)
                            lineTo(cuePx + triSize, h - triSize * 1.8f)
                        }
                        close()
                    },
                    color = DJAccentGold
                )
                // Chữ "CUE" nhỏ bên cạnh tam giác
                drawContext.canvas.nativeCanvas.drawText(
                    "CUE",
                    cuePx + triSize + 3f,
                    if (!flipped) triSize * 2.5f else h - triSize * 0.5f,
                    android.graphics.Paint().apply {
                        color = android.graphics.Color.argb(200, 255, 200, 0)
                        textSize = 18f
                        isFakeBoldText = true
                        isAntiAlias = true
                    }
                )
            }
        }

        // ── Overlay: Beat counter within current phrase ───────────────────────
        // Shows which beat number the playhead is at within the current phrase section.
        // Resets to 1 when a new phrase (INTRO/UP/DOWN/CHORUS/OUTRO) starts.
        if (bpm > 0f && phraseLabels.isNotEmpty()) {
            val beatIntervalMs = 60_000f / bpm

            // Find current phrase (the one whose positionMs <= positionMs)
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

            // Draw beat counter text — centered in the waveform area
            val counterText = "$beatInPhrase"
            val counterX = w / 2f + 20f  // slightly right of playhead
            val counterY = h / 2f + 6f   // vertically centered

            drawContext.canvas.nativeCanvas.drawText(
                counterText,
                counterX,
                counterY,
                android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(180, 255, 255, 255)
                    textSize = 22f
                    isFakeBoldText = true
                    isAntiAlias = true
                    setShadowLayer(3f, 0f, 1f, android.graphics.Color.BLACK)
                    typeface = android.graphics.Typeface.MONOSPACE
                }
            )
        }
    }
}

/**
 * Mini waveform renderer — full track bitmap + playhead + visible region.
 */
@Composable
fun BitmapMiniWaveformView(
    trackId: String?,
    colorPixels: IntArray?,
    amplitude: FloatArray?,
    positionMs: Long,
    durationMs: Long,
    bpm: Float,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val durF     = durationMs.toFloat().coerceAtLeast(1f)
    val posF     = positionMs.toFloat()
    val windowMs = if (bpm > 0f) (64f * 60_000f / bpm).coerceAtLeast(1000f) else 15_000f

    var cachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lastKey by remember { mutableStateOf("") }

    Canvas(
        modifier = modifier
            .background(DJSurfaceVar)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val seekMs = (offset.x / size.width * durF).toLong().coerceIn(0L, durationMs)
                    onSeek(seekMs)
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    horizontalDrag(down.id) { change ->
                        val seekMs = (change.position.x / size.width * durF).toLong()
                            .coerceIn(0L, durationMs)
                        onSeek(seekMs)
                        change.consume()
                    }
                }
            }
    ) {
        val w  = size.width
        val h  = size.height
        val iw = w.toInt()
        val ih = h.toInt()

        if (trackId == null || colorPixels == null || amplitude == null || iw <= 0 || ih <= 0) {
            drawLine(DJBorder, Offset(0f, h / 2f), Offset(w, h / 2f), 1f)
            return@Canvas
        }

        // Build/cache mini bitmap
        val key = "mini_${trackId}_${iw}_${ih}"
        if (key != lastKey || cachedBitmap == null || cachedBitmap?.isRecycled == true) {
            cachedBitmap = WaveformBitmapCache.getMini(trackId, iw, ih)
            if (cachedBitmap == null) {
                val bmp = WaveformBitmapBuilder.buildMini(colorPixels, amplitude, iw, ih)
                WaveformBitmapCache.putMini(trackId, iw, ih, bmp)
                cachedBitmap = bmp
            }
            lastKey = key
        }

        val bitmap = cachedBitmap ?: return@Canvas

        // Draw full bitmap
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawBitmap(
                bitmap,
                Rect(0, 0, bitmap.width, bitmap.height),
                Rect(0, 0, iw, ih),
                null
            )
        }

        // Visible region highlight
        val regionStart = ((posF - windowMs / 2f) / durF * w).coerceIn(0f, w)
        val regionEnd   = ((posF + windowMs / 2f) / durF * w).coerceIn(0f, w)
        drawRect(
            color   = Color.White.copy(alpha = 0.08f),
            topLeft = Offset(regionStart, 0f),
            size    = Size(regionEnd - regionStart, h)
        )

        // Playhead
        val playX = (posF / durF * w).coerceIn(0f, w)
        drawLine(Color.White, Offset(playX, 0f), Offset(playX, h), 1.5f)
    }
}
