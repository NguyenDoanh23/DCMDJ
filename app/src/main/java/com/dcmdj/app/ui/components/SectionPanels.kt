package com.dcmdj.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcmdj.app.ui.theme.*

// ── Fader fill colour (legacy — replaced by center detent system below) ──────

// ─────────────────────────────────────────────────────────────────────────────
// MIXER panel — CH FADER · LOW · MID · HI
// Cải thiện: vùng chạm rộng hơn (track 6dp, thumb 18dp radius), drag mượt hơn
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun MixerPanel(
    deckIndex: Int = 0,
    onEqBand: (Int, Int, Float) -> Unit = { _, _, _ -> },
    onChannelFader: (Int, Float) -> Unit = { _, _ -> },
    compact: Boolean = false,
    // External state from ViewModel — giữ nguyên khi close/reopen, đồng bộ ngang-dọc
    externalChFader: Float = 1.0f,
    externalLow: Float = 0.5f,
    externalMid: Float = 0.5f,
    externalHi: Float = 0.5f,
    modifier: Modifier = Modifier
) {
    // Dùng external state trực tiếp — không dùng local remember nữa
    // Khi user thao tác → gọi callback → ViewModel update → recompose với giá trị mới

    // compact mode: giảm núm 20%, tăng chiều cao track 20%
    val faderHeight = if (compact) 144.dp else 120.dp

    Row(
        modifier              = modifier.height(faderHeight),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment     = Alignment.CenterVertically
    ) {
        MixerFader(
            label   = "CH\nFADER",
            value   = externalChFader,
            onValue = { v ->
                onChannelFader(deckIndex, v * 1.5f)
            },
            compact = compact,
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
        MixerFader(
            label   = "LOW",
            value   = externalLow,
            onValue = { v ->
                onEqBand(deckIndex, 0, v * 1.5f)
            },
            compact = compact,
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
        MixerFader(
            label   = "MID",
            value   = externalMid,
            onValue = { v ->
                onEqBand(deckIndex, 1, v * 1.5f)
            },
            compact = compact,
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
        MixerFader(
            label   = "HI",
            value   = externalHi,
            onValue = { v ->
                onEqBand(deckIndex, 2, v * 1.5f)
            },
            compact = compact,
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
    }
}

// ── Center detent constants ───────────────────────────────────────────────────
private const val CENTER_VALUE = 0.5f
private const val SNAP_THRESHOLD = 0.03f  // snap to center khi trong khoảng ±3%
private val CenterDetentColor = Color(0xFFFFFFFF)  // vạch trắng đánh dấu center
private val FaderFillActive = Color(0xFF4A5AE8)    // màu khi đã rời center
private val FaderFillCenter = Color(0xFF2A3A6A)    // màu nhạt khi ở center (mặc định)

/** Snap value to center if within threshold */
private fun snapToCenter(raw: Float): Float {
    return if ((raw - CENTER_VALUE).let { it * it } < SNAP_THRESHOLD * SNAP_THRESHOLD) {
        CENTER_VALUE
    } else raw
}

@Composable
private fun MixerFader(
    label: String,
    value: Float,
    onValue: (Float) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    // compact: núm giảm 20% (16dp→13dp), track giữ nguyên
    val thumbR = if (compact) 13.dp else 16.dp
    val trackW = if (compact) 5.dp else 6.dp
    val borderW = if (compact) 2.dp else 2.5.dp

    // Xác định fader có đang ở center hay không → đổi màu fill
    val isAtCenter = (value - CENTER_VALUE).let { it * it } < 0.001f
    val currentFillColor = if (isAtCenter) FaderFillCenter else FaderFillActive

    Column(
        modifier            = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Label
        Text(
            text       = label,
            color      = DJTextPrimary,
            fontSize   = 9.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 12.sp,
            textAlign  = TextAlign.Center
        )

        // Fader track area — vùng chạm TOÀN BỘ chiều rộng column (dễ thao tác hơn)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // Vùng chạm rộng: toàn bộ box đều nhận drag, không chỉ track 2dp
                .pointerInput(label) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            val raw = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                            onValue(snapToCenter(raw))
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val raw = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                            onValue(snapToCenter(raw))
                        }
                    )
                }
                // Tap anywhere on track → jump to position (with snap)
                .pointerInput(label + "_tap") {
                    detectTapGestures { offset ->
                        val raw = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                        onValue(snapToCenter(raw))
                    }
                }
        ) {
            val trackH = maxHeight
            val thumbFraction = 1f - value.coerceIn(0f, 1f)

            // ── Track (wider for easier touch) ────────────────────────────────
            Box(
                modifier = Modifier
                    .width(trackW)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF1A1A1A))
                    .align(Alignment.Center)
            )

            // ── Center detent marker — vạch ngang ở giữa track ───────────────
            Box(
                modifier = Modifier
                    .width(trackW + 8.dp)
                    .height(2.dp)
                    .offset(y = trackH * 0.5f - 1.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(CenterDetentColor.copy(alpha = 0.7f))
                    .align(Alignment.TopCenter)
            )

            // ── Fill: from center outward (chỉ hiển thị phần lệch khỏi center) ─
            if (!isAtCenter) {
                if (value > CENTER_VALUE) {
                    // Fill từ center lên trên (boost)
                    val fillFraction = value - CENTER_VALUE
                    Box(
                        modifier = Modifier
                            .width(trackW)
                            .fillMaxHeight(fillFraction)
                            .offset(y = trackH * (1f - value) )
                            .clip(RoundedCornerShape(3.dp))
                            .background(currentFillColor)
                            .align(Alignment.TopCenter)
                    )
                } else {
                    // Fill từ center xuống dưới (cut)
                    val fillFraction = CENTER_VALUE - value
                    Box(
                        modifier = Modifier
                            .width(trackW)
                            .fillMaxHeight(fillFraction)
                            .offset(y = trackH * 0.5f)
                            .clip(RoundedCornerShape(3.dp))
                            .background(currentFillColor.copy(alpha = 0.6f))
                            .align(Alignment.TopCenter)
                    )
                }
            }

            // ── Thumb ─────────────────────────────────────────────────────────
            Box(
                modifier = Modifier
                    .size(thumbR * 2)
                    .offset(y = trackH * thumbFraction - thumbR)
                    .clip(CircleShape)
                    .background(Color(0xFF0A0A0A))
                    .border(borderW, if (isAtCenter) CenterDetentColor else Color.White, CircleShape)
                    .align(Alignment.TopCenter)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// PAD FX panel — SWEEP · FLANGER · ECHO · TRANS
// Cải thiện: hỗ trợ nhấn đồng thời nhiều FX (multi-active), press & hold
// ECHO: hiệu ứng echo repeat — giữ để active, thả để tắt
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun PadFxPanel(
    deckIndex: Int = 0,
    onPadFxActive: (Int, Boolean) -> Unit = { _, _ -> },
    onPadFxPress: (Int, String) -> Unit = { _, _ -> },
    onPadFxRelease: (Int) -> Unit = { _ -> },
    modifier: Modifier = Modifier
) {
    val fxList = listOf("SWEEP", "FLANGER", "ECHO", "TRANS")
    // Multi-active: mỗi FX có state riêng, cho phép kết hợp nhiều FX cùng lúc
    val activeFxSet = remember { mutableStateListOf<String>() }

    Row(
        modifier              = modifier.height(72.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment     = Alignment.CenterVertically
    ) {
        fxList.forEach { fx ->
            val isActive = fx in activeFxSet
            val bg by animateColorAsState(
                targetValue = if (isActive) DJAccentPurple.copy(alpha = 0.25f)
                              else Color(0xFF1A1A1A),
                label = "fxBg_$fx"
            )
            val border by animateColorAsState(
                targetValue = if (isActive) DJAccentPurple else Color(0xFF333333),
                label = "fxBorder_$fx"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(6.dp))
                    .background(bg)
                    .border(1.5.dp, border, RoundedCornerShape(6.dp))
                    .pointerInput(fx) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitFirstDown(requireUnconsumed = false)
                                // Press: thêm FX vào set active (multi-touch)
                                if (fx !in activeFxSet) activeFxSet.add(fx)
                                onPadFxPress(deckIndex, fx)
                                waitForUpOrCancellation()
                                // Release: xóa FX khỏi set active
                                activeFxSet.remove(fx)
                                onPadFxRelease(deckIndex)
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text       = fx,
                        color      = if (isActive) DJAccentPurple else DJTextSecondary,
                        fontSize   = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                    // Hiển thị mô tả ngắn cho ECHO
                    if (fx == "ECHO" && isActive) {
                        Text(
                            text = "REPEAT",
                            color = DJAccentPurple.copy(alpha = 0.7f),
                            fontSize = 7.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// HOT CUES panel — 8 ô A → H
// Cải thiện: thêm nút xóa (✕) hiển thị khi cue đã set, tap pad → set/jump,
// tap ✕ → xóa cue point. Waveform markers có màu tương ứng.
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun HotCuesPanel(
    deckIndex: Int = 0,
    hotCueSlots: Set<Int> = emptySet(),
    onHotCue: (Int, Int) -> Unit = { _, _ -> },
    onClearHotCue: (Int, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val labels = listOf("A", "B", "C", "D", "E", "F", "G", "H")
    val colors = listOf(
        Color(0xFF0088FF), Color(0xFFFF6600), Color(0xFF00CC44), Color(0xFFFF2255),
        Color(0xFFAA44FF), Color(0xFFFFCC00), Color(0xFF00DDCC), Color(0xFFFF44AA)
    )
    // Sync local state với ViewModel state
    val cueSet = remember { mutableStateListOf(*Array(8) { false }) }
    LaunchedEffect(hotCueSlots) {
        for (i in 0..7) { cueSet[i] = i in hotCueSlots }
    }

    Row(
        modifier              = modifier.height(72.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        labels.forEachIndexed { i, label ->
            val isSet = cueSet[i]
            val col   = colors[i]

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (isSet) col.copy(alpha = 0.18f) else Color(0xFF181818))
                    .border(
                        1.5.dp,
                        if (isSet) col else Color(0xFF2E2E2E),
                        RoundedCornerShape(5.dp)
                    )
                    .clickable {
                        // Tap: set cue (nếu chưa set) hoặc jump (nếu đã set)
                        cueSet[i] = true
                        onHotCue(deckIndex, i)
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize().padding(2.dp)
                ) {
                    // Label + color indicator
                    Text(
                        text       = label,
                        color      = if (isSet) col else Color(0xFF666666),
                        fontSize   = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    if (isSet) {
                        Spacer(Modifier.height(2.dp))
                        // Color dot (hiển thị trên waveform cùng màu)
                        Box(
                            Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(col)
                        )
                        Spacer(Modifier.height(3.dp))
                        // ── Nút xóa ✕ ────────────────────────────────────────
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF3A1515))
                                .border(1.dp, Color(0xFFFF4444).copy(alpha = 0.6f), CircleShape)
                                .clickable {
                                    cueSet[i] = false
                                    onClearHotCue(deckIndex, i)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✕",
                                color = Color(0xFFFF4444),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
