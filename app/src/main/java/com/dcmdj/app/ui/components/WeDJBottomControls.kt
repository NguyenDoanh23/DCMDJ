package com.dcmdj.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcmdj.app.domain.model.DeckState
import com.dcmdj.app.domain.model.MixState
import com.dcmdj.app.domain.model.SyncState
import com.dcmdj.app.ui.theme.*

/**
 * Bottom section — 2 rows:
 *
 * Row 1 (controls):
 *   [CUE] [▶/‖] [SYNC]   [FILTER MIX]   [SYNC] [CUE] [▶/‖]
 *
 * Row 2 (crossfader):
 *   ════════════════○════════════════
 *
 * Spec từ ảnh:
 *  • CUE   — circle lớn 58dp, viền VÀNG 2dp, bg tối, text trắng
 *  • ▶/‖   — circle lớn 58dp, viền XANH LÁ 2dp, icon xanh lá
 *  • SYNC  — circle nhỏ 42dp, viền xám, text xám
 *  • FILTER MIX — rect tối, text trắng, không có nút EDIT
 *  • Crossfader — track xám mỏng, thumb trắng tròn lớn
 */
@Composable
fun WeDJBottomControls(
    deckA: DeckState,
    deckB: DeckState,
    mix: MixState,
    onCueA: () -> Unit,
    onPlayPauseA: () -> Unit,
    onSyncA: () -> Unit,
    onCueHoldStartA: () -> Unit = {},
    onCueHoldEndA: () -> Unit = {},
    onCueB: () -> Unit,
    onPlayPauseB: () -> Unit,
    onSyncB: () -> Unit,
    onCueHoldStartB: () -> Unit = {},
    onCueHoldEndB: () -> Unit = {},
    onFilterMix: () -> Unit,
    onFilterValue: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.background(DJBackground)
    ) {
        // ── Row 1: Transport controls + Filter Mix ────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Deck A: CUE · ▶/‖ · SYNC
            Row(
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WeDJCueButton(
                    onClick    = onCueA,
                    onHoldStart = onCueHoldStartA,
                    onHoldEnd   = onCueHoldEndA
                )
                WeDJPlayPauseButton(isPlaying = deckA.isPlaying, onClick = onPlayPauseA)
                WeDJSyncButton(
                    isSynced = deckA.syncState != SyncState.OFF,
                    onClick  = onSyncA
                )
            }

            // Centre: FILTER MIX only (no EDIT)
            WeDJFilterMixButton(
                isActive = mix.filterMixActive,
                onClick  = onFilterMix
            )

            // Deck B: SYNC · CUE · ▶/‖
            Row(
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                WeDJSyncButton(
                    isSynced = deckB.syncState != SyncState.OFF,
                    onClick  = onSyncB
                )
                WeDJCueButton(
                    onClick    = onCueB,
                    onHoldStart = onCueHoldStartB,
                    onHoldEnd   = onCueHoldEndB
                )
                WeDJPlayPauseButton(isPlaying = deckB.isPlaying, onClick = onPlayPauseB)
            }
        }

        // ── Row 2: Crossfader (ngắn, căn giữa) ──────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
            contentAlignment = Alignment.Center
        ) {
            WeDJCrossfaderBar(
                value    = mix.crossfader,
                onChange = onFilterValue,
                isFilterMix = mix.filterMixActive,
                // Chỉ chiếm 55% chiều rộng màn hình — ngắn như ảnh
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(36.dp)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// CUE button — large, gold border
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun WeDJCueButton(
    onClick: () -> Unit,
    onHoldStart: () -> Unit = {},
    onHoldEnd: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(58.dp)
            .clip(CircleShape)
            .background(Color(0xFF111111))
            .border(2.dp, DJAccentGold, CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onClick() },
                    onPress = { offset ->
                        // Chờ 300ms — nếu vẫn giữ → hold mode
                        val held = tryAwaitRelease()
                        // tryAwaitRelease returns false if released before timeout
                        // Dùng approach khác: detect thời gian giữ
                    }
                )
            }
            .pointerInput(Unit) {
                // Custom hold detection: press > 300ms = hold
                awaitPointerEventScope {
                    while (true) {
                        // Wait for press
                        val downEvent = awaitPointerEvent()
                        val downChange = downEvent.changes.firstOrNull { it.pressed } ?: continue
                        
                        val pressTime = System.currentTimeMillis()
                        var wasHold = false
                        
                        // Track until release
                        while (true) {
                            val event = awaitPointerEvent()
                            val released = event.changes.all { !it.pressed }
                            
                            if (!wasHold && System.currentTimeMillis() - pressTime > 300L) {
                                wasHold = true
                                onHoldStart()
                            }
                            
                            if (released) {
                                if (wasHold) {
                                    onHoldEnd()
                                } else {
                                    onClick()
                                }
                                break
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text          = "CUE",
            color         = DJTextPrimary,
            fontSize      = 12.sp,
            fontWeight    = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Play/Pause button — large, green border + green icon
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun WeDJPlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(58.dp)
            .clip(CircleShape)
            .background(Color(0xFF111111))
            .border(2.dp, DJAccentGreen, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text       = if (isPlaying) "⏸" else "▶/⏸",
            color      = DJAccentGreen,
            fontSize   = if (isPlaying) 18.sp else 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// SYNC button — smaller, grey border
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun WeDJSyncButton(
    isSynced: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = if (isSynced) DJAccentCyan else Color(0xFF444444),
        label = "syncBorder"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSynced) DJAccentCyan else Color(0xFF888888),
        label = "syncText"
    )

    Box(
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color(0xFF111111))
            .border(1.5.dp, borderColor, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text          = "SYNC",
            color         = textColor,
            fontSize      = 8.sp,
            fontWeight    = FontWeight.Bold,
            letterSpacing = 0.3.sp
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// FILTER MIX button — WeDJ style: khi bật hiển thị rõ ràng với viền sáng + glow
// Khi tắt: rect tối, text xám
// Khi bật: viền vàng sáng, text trắng, indicator dot
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun WeDJFilterMixButton(
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (isActive) Color(0xFF2A2200) else Color(0xFF1C1C1C),
        label = "filterBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isActive) DJAccentGold else Color(0xFF333333),
        label = "filterBorder"
    )
    val textColor by animateColorAsState(
        targetValue = if (isActive) DJAccentGold else DJTextSecondary,
        label = "filterText"
    )

    Box(
        modifier = modifier
            .height(34.dp)
            .widthIn(min = 120.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .border(
                width = if (isActive) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(5.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Active indicator dot
            if (isActive) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(DJAccentGold)
                )
            }
            Text(
                text          = "FILTER MIX",
                color         = textColor,
                fontSize      = 11.sp,
                fontWeight    = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            if (isActive) {
                Text(
                    text = "ON",
                    color = DJAccentGold.copy(alpha = 0.8f),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Crossfader bar
// Normal mode: center detent + snap — ở giữa cả 2 deck full, kéo ra mới giảm
// Filter Mix mode: full-range, KHÔNG center detent — kéo full về deck đó mới sạch
//   cf=0 (full trái) → deck A sạch, deck B bị filter max
//   cf=1 (full phải) → deck B sạch, deck A bị filter max
// ─────────────────────────────────────────────────────────────────────────────
private const val CF_CENTER = 0.5f
private const val CF_SNAP = 0.03f  // snap threshold ±3% (chỉ normal mode)

@Composable
fun WeDJCrossfaderBar(
    value: Float,
    onChange: (Float) -> Unit,
    isFilterMix: Boolean = false,
    modifier: Modifier = Modifier
) {
    // Snap to center CHỈ khi normal mode (không filter mix)
    val processValue = { raw: Float ->
        if (!isFilterMix && (raw - CF_CENTER) * (raw - CF_CENTER) < CF_SNAP * CF_SNAP) CF_CENTER
        else raw
    }

    val isAtCenter = (value - CF_CENTER) * (value - CF_CENTER) < 0.001f

    BoxWithConstraints(
        modifier = modifier.background(DJBackground),
        contentAlignment = Alignment.Center
    ) {
        val trackWidthDp = maxWidth * 0.7f
        val trackStartDp = (maxWidth - trackWidthDp) / 2
        val thumbSize    = 28.dp

        // ── Track background ──────────────────────────────────────────────────
        if (isFilterMix) {
            // Filter Mix mode: full-range gradient track
            // Trái = cam (deck A sạch ở đây), Phải = cyan (deck B sạch ở đây)
            // Hiển thị mức filter cho mỗi deck dựa trên vị trí crossfader
            Row(
                modifier = Modifier
                    .width(trackWidthDp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .align(Alignment.Center)
            ) {
                // Phần trái — cam (deck A territory)
                // Khi value gần 0 → deck A sạch (sáng), xa 0 → deck A bị filter (tối)
                val aDeckFilterAmount = value  // 0=sạch, 1=filter max
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(DJAccentOrange.copy(alpha = 0.12f + (1f - aDeckFilterAmount) * 0.4f))
                )
                // Phần phải — cyan (deck B territory)
                // Khi value gần 1 → deck B sạch (sáng), xa 1 → deck B bị filter (tối)
                val bDeckFilterAmount = 1f - value  // 0=sạch, 1=filter max
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(DJAccentCyan.copy(alpha = 0.12f + (1f - bDeckFilterAmount) * 0.4f))
                )
            }

            // Filter intensity indicator — fill cho thấy deck nào đang bị filter
            // Deck A bị filter: fill cam từ phải sang (theo value)
            if (value > 0.02f) {
                val filterWidth = trackWidthDp * value
                Box(
                    modifier = Modifier
                        .offset(x = trackStartDp)
                        .width(filterWidth)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(DJAccentOrange.copy(alpha = value * 0.5f))
                        .align(Alignment.CenterStart)
                )
            }
            // Deck B bị filter: fill cyan từ trái sang (theo 1-value)
            if (value < 0.98f) {
                val filterWidth = trackWidthDp * (1f - value)
                Box(
                    modifier = Modifier
                        .offset(x = trackStartDp + trackWidthDp * value)
                        .width(filterWidth)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(DJAccentCyan.copy(alpha = (1f - value) * 0.5f))
                        .align(Alignment.CenterStart)
                )
            }
        } else {
            // Normal mode: track xám mỏng
            Box(
                modifier = Modifier
                    .width(trackWidthDp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF666666))
                    .align(Alignment.Center)
            )
        }

        // ── Center detent marker — CHỈ hiển thị ở normal mode ─────────────────
        if (!isFilterMix) {
            Box(
                modifier = Modifier
                    .offset(x = trackStartDp + trackWidthDp * 0.5f - 1.dp)
                    .width(2.dp)
                    .height(10.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Color.White.copy(alpha = if (isAtCenter) 0.9f else 0.5f))
                    .align(Alignment.CenterStart)
            )
        }

        // ── Touch area (invisible, covers full track width) ───────────────────
        Box(
            modifier = Modifier
                .width(trackWidthDp)
                .height(36.dp)
                .align(Alignment.Center)
                .pointerInput(isFilterMix) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val raw = (offset.x / size.width).coerceIn(0f, 1f)
                            onChange(processValue(raw))
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val raw = (change.position.x / size.width).coerceIn(0f, 1f)
                            onChange(processValue(raw))
                        }
                    )
                }
                .pointerInput("cf_tap_$isFilterMix") {
                    detectTapGestures { offset ->
                        val raw = (offset.x / size.width).coerceIn(0f, 1f)
                        onChange(processValue(raw))
                    }
                }
        )

        // ── Thumb ─────────────────────────────────────────────────────────────
        val thumbColor = when {
            isFilterMix && value < 0.3f -> DJAccentOrange   // gần deck A = A sạch
            isFilterMix && value > 0.7f -> DJAccentCyan     // gần deck B = B sạch
            isFilterMix -> DJAccentGold                      // giữa = cả 2 bị filter
            else -> Color.White
        }
        Box(
            modifier = Modifier
                .offset(x = trackStartDp + trackWidthDp * value - thumbSize / 2)
                .size(thumbSize)
                .clip(CircleShape)
                .background(Color(0xFF111111))
                .border(2.dp, thumbColor, CircleShape)
                .align(Alignment.CenterStart)
        )

        // ── Labels ở 2 đầu track ─────────────────────────────────────────────
        if (isFilterMix) {
            // Filter mix: hiển thị deck nào sạch ở đầu nào
            Text(
                text = "A",
                color = DJAccentOrange.copy(alpha = if (value < 0.2f) 1f else 0.5f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = trackStartDp - 16.dp)
            )
            Text(
                text = "B",
                color = DJAccentCyan.copy(alpha = if (value > 0.8f) 1f else 0.5f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = -(trackStartDp - 16.dp))
            )
        }
    }
}
