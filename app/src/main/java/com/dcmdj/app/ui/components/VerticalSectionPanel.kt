package com.dcmdj.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcmdj.app.ui.theme.*

/**
 * Vertical mode section panel — tab selector + content panel bên dưới.
 * Dùng chung cho cả giao diện ngang (trong SectionOverlay) và dọc.
 *
 * Cải thiện:
 * - MIXER: vùng chạm rộng hơn, drag mượt hơn (không bị khựng)
 * - PAD FX: hỗ trợ nhấn đồng thời nhiều FX, ECHO rõ ràng hơn
 * - HOT CUE: có nút xóa riêng cho từng điểm, hiển thị marker trên waveform
 * - COMBO FX: placeholder (làm sau)
 */
@Composable
fun VerticalSectionPanel(
    activeSection: String,
    onSelect: (String) -> Unit,
    onClose: () -> Unit = {},
    deckIndex: Int = 0,
    onEqBand: (Int, Int, Float) -> Unit = { _, _, _ -> },
    onChannelFader: (Int, Float) -> Unit = { _, _ -> },
    onHotCue: (Int, Int) -> Unit = { _, _ -> },
    onClearHotCue: (Int, Int) -> Unit = { _, _ -> },
    hotCueSlots: Set<Int> = emptySet(),
    onPadFxActive: (Int, Boolean) -> Unit = { _, _ -> },
    onPadFxPress: (Int, String) -> Unit = { _, _ -> },
    onPadFxRelease: (Int) -> Unit = { _ -> },
    // Mixer state from ViewModel — persisted across open/close, synced between layouts
    mixerChFader: Float = 1.0f,
    mixerLow: Float = 0.5f,
    mixerMid: Float = 0.5f,
    mixerHi: Float = 0.5f,
    modifier: Modifier = Modifier
) {
    val sections = listOf(
        listOf("MIXER", "HOT CUE"),
        listOf("PAD FX", "COMBO FX")
    )

    Column(
        modifier = modifier
            .width(270.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF141414))
            .border(1.dp, Color(0xFF2A2A2A), RoundedCornerShape(8.dp))
            .pointerInput(Unit) { detectTapGestures { /* consume touch */ } },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // ── Tab selector grid (2×2) ──────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            sections.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    row.forEach { section ->
                        val isActive = section == activeSection

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(
                                    if (isActive) Color(0xFF2A2A2A) else Color(0xFF0E0E0E)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isActive) DJAccentPurple.copy(alpha = 0.7f)
                                            else Color(0xFF222222),
                                    shape = RoundedCornerShape(5.dp)
                                )
                                .clickable { onSelect(section) },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = section,
                                    color = if (isActive) DJTextPrimary else DJTextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    textAlign = TextAlign.Center
                                )
                                if (isActive) {
                                    Text(
                                        "✓",
                                        color = DJAccentPurple,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Content panel (dùng chung component giao diện ngang, giảm 30%) ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF2A3040))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            when (activeSection) {
                "MIXER" -> MixerPanel(
                    deckIndex = deckIndex,
                    onEqBand = onEqBand,
                    onChannelFader = onChannelFader,
                    externalChFader = mixerChFader,
                    externalLow = mixerLow,
                    externalMid = mixerMid,
                    externalHi = mixerHi,
                    modifier = Modifier.fillMaxWidth().height(84.dp)
                )
                "HOT CUE" -> HotCuesPanel(
                    deckIndex = deckIndex,
                    hotCueSlots = hotCueSlots,
                    onHotCue = onHotCue,
                    onClearHotCue = onClearHotCue,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                )
                "PAD FX" -> PadFxPanel(
                    deckIndex = deckIndex,
                    onPadFxPress = onPadFxPress,
                    onPadFxRelease = onPadFxRelease,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                )
                "COMBO FX" -> VerticalComboFxPlaceholder(modifier = Modifier.fillMaxSize())
            }
        }
    }
}



// ─────────────────────────────────────────────────────────────────────────────
// COMBO FX — XY Pad (WeDJ style)
// Touch the pad to activate 2 effects simultaneously.
// X axis = one effect, Y axis = another effect.
// Center = dry, edges = full wet.
// ─────────────────────────────────────────────────────────────────────────────
@Composable
internal fun VerticalComboFxPlaceholder(modifier: Modifier = Modifier) {
    // Fallback — should not be used anymore, but kept for backward compat
    ComboFxXYPad(
        deckIndex = 0,
        onTouchDown = { _, _, _ -> },
        onTouchMove = { _, _, _ -> },
        onTouchUp = { _ -> },
        onTypeXChange = { _, _ -> },
        onTypeYChange = { _, _ -> },
        modifier = modifier
    )
}

/**
 * Combo FX XY Pad — full implementation.
 * Displays a touch-sensitive grid with:
 * - Crosshair at touch position
 * - Effect labels on axes
 * - Center marker (dry point)
 * - Effect type selectors at top
 */
@Composable
fun ComboFxXYPad(
    deckIndex: Int,
    onTouchDown: (Int, Float, Float) -> Unit,
    onTouchMove: (Int, Float, Float) -> Unit,
    onTouchUp: (Int) -> Unit,
    onTypeXChange: (Int, Int) -> Unit,
    onTypeYChange: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val comboFxNames = listOf("FILTER", "ECHO", "FLANGER", "REVERB", "NOISE", "SPIRAL")
    var selectedX by remember { mutableIntStateOf(0) }  // FILTER
    var selectedY by remember { mutableIntStateOf(1) }  // ECHO
    var isTouching by remember { mutableStateOf(false) }
    var touchX by remember { mutableFloatStateOf(0.5f) }
    var touchY by remember { mutableFloatStateOf(0.5f) }

    Column(
        modifier = modifier.padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // ── Effect selectors (compact row) ───────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // X axis selector
            Text("X:", color = DJAccentPurple, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(20.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF1A1A2A))
                    .border(1.dp, DJAccentPurple.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                    .clickable {
                        val next = (selectedX + 1) % comboFxNames.size
                        if (next == selectedY) {
                            // Swap
                            selectedY = selectedX
                            onTypeYChange(deckIndex, selectedX)
                        }
                        selectedX = next
                        onTypeXChange(deckIndex, next)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(comboFxNames[selectedX], color = DJAccentPurple, fontSize = 7.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.width(4.dp))

            // Y axis selector
            Text("Y:", color = DJAccentCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(20.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF1A2A2A))
                    .border(1.dp, DJAccentCyan.copy(alpha = 0.5f), RoundedCornerShape(3.dp))
                    .clickable {
                        val next = (selectedY + 1) % comboFxNames.size
                        if (next == selectedX) {
                            // Swap
                            selectedX = selectedY
                            onTypeXChange(deckIndex, selectedY)
                        }
                        selectedY = next
                        onTypeYChange(deckIndex, next)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(comboFxNames[selectedY], color = DJAccentCyan, fontSize = 7.sp, fontWeight = FontWeight.Bold)
            }
        }

        // ── XY Pad (touch area) ──────────────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0A0A14))
                .border(
                    1.5.dp,
                    if (isTouching) DJAccentPurple.copy(alpha = 0.6f) else Color(0xFF2A2A3A),
                    RoundedCornerShape(8.dp)
                )
                .pointerInput(deckIndex) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: continue
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            if (w <= 0f || h <= 0f) continue

                            val nx = (change.position.x / w).coerceIn(0f, 1f)
                            val ny = (change.position.y / h).coerceIn(0f, 1f)

                            if (change.pressed && !isTouching) {
                                // Touch down
                                isTouching = true
                                touchX = nx
                                touchY = ny
                                onTouchDown(deckIndex, nx, ny)
                            } else if (change.pressed && isTouching) {
                                // Move
                                touchX = nx
                                touchY = ny
                                onTouchMove(deckIndex, nx, ny)
                            } else if (!change.pressed && isTouching) {
                                // Touch up
                                isTouching = false
                                onTouchUp(deckIndex)
                            }
                            change.consume()
                        }
                    }
                }
        ) {
            // Draw grid + crosshair using Canvas
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f

                // Grid lines (subtle)
                val gridColor = Color(0xFF1A1A2A)
                for (i in 1..3) {
                    val x = w * i / 4f
                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), 0.5f)
                }
                for (i in 1..3) {
                    val y = h * i / 4f
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), 0.5f)
                }

                // Center crosshair (dim)
                drawLine(Color(0xFF333344), Offset(cx, 0f), Offset(cx, h), 1f)
                drawLine(Color(0xFF333344), Offset(0f, cy), Offset(w, cy), 1f)

                // Center dot
                drawCircle(Color(0xFF444466), radius = 4f, center = Offset(cx, cy))

                // Touch indicator
                if (isTouching) {
                    val tx = touchX * w
                    val ty = touchY * h

                    // Crosshair at touch position
                    drawLine(DJAccentPurple.copy(alpha = 0.6f), Offset(tx, 0f), Offset(tx, h), 1.5f)
                    drawLine(DJAccentCyan.copy(alpha = 0.6f), Offset(0f, ty), Offset(w, ty), 1.5f)

                    // Glow circle at intersection
                    drawCircle(DJAccentPurple.copy(alpha = 0.3f), radius = 20f, center = Offset(tx, ty))
                    drawCircle(Color.White.copy(alpha = 0.8f), radius = 6f, center = Offset(tx, ty))
                }
            }

            // Axis labels
            Text(
                text = comboFxNames[selectedX],
                color = DJAccentPurple.copy(alpha = 0.5f),
                fontSize = 7.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp)
            )
            Text(
                text = comboFxNames[selectedY],
                color = DJAccentCyan.copy(alpha = 0.5f),
                fontSize = 7.sp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 2.dp)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Vertical fader — cải thiện touch: vùng chạm toàn bộ column, tap to jump
// Track rộng hơn (4dp), thumb lớn hơn (12dp radius)
// CENTER DETENT: điểm giữ cố định ở 50% — âm thanh mặc định, chỉ khi gạt
// lên/xuống mới thay đổi màu sắc âm thanh (EQ boost/cut)
// ─────────────────────────────────────────────────────────────────────────────
private val FaderFillBlue = Color(0xFF4A5AE8)
private val FaderFillDimBlue = Color(0xFF2A3A6A)  // màu nhạt khi ở center
private const val VERTICAL_CENTER = 0.5f
private const val VERTICAL_SNAP = 0.03f  // snap threshold ±3%

/** Snap to center if within threshold */
private fun verticalSnapToCenter(raw: Float): Float {
    return if ((raw - VERTICAL_CENTER).let { it * it } < VERTICAL_SNAP * VERTICAL_SNAP) {
        VERTICAL_CENTER
    } else raw
}

@Composable
private fun VerticalFader(
    label: String,
    value: Float,
    onValue: (Float) -> Unit,
    fillColor: Color = FaderFillBlue,
    modifier: Modifier = Modifier
) {
    // Xác định fader có đang ở center hay không
    val isAtCenter = (value - VERTICAL_CENTER).let { it * it } < 0.001f

    Column(
        modifier = modifier.padding(horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        // Label — giảm 10% font size
        Text(
            text = label,
            color = DJTextSecondary,
            fontSize = 7.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        // Fader track — vùng chạm toàn bộ chiều rộng, tăng 10% chiều cao
        BoxWithConstraints(
            modifier = Modifier
                .weight(1.1f)
                .fillMaxWidth()
                // Drag mượt: nhận drag trên toàn bộ vùng, không chỉ track nhỏ
                .pointerInput(label) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            val raw = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                            onValue(verticalSnapToCenter(raw))
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val raw = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                            onValue(verticalSnapToCenter(raw))
                        }
                    )
                }
                // Tap to jump (with snap)
                .pointerInput(label + "_tap") {
                    detectTapGestures { offset ->
                        val raw = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                        onValue(verticalSnapToCenter(raw))
                    }
                }
        ) {
            val trackH = maxHeight
            val thumbR = 10.dp  // giảm 15% (từ 12dp)
            val trackW = 4.dp
            val thumbFraction = 1f - value.coerceIn(0f, 1f)

            // Track line (wider for visibility)
            Box(
                modifier = Modifier
                    .width(trackW)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF1A1A1A))
                    .align(Alignment.Center)
            )

            // ── Center detent marker — vạch ngang ở giữa track ───────────────
            Box(
                modifier = Modifier
                    .width(trackW + 6.dp)
                    .height(2.dp)
                    .offset(y = trackH * 0.5f - 1.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Color.White.copy(alpha = 0.7f))
                    .align(Alignment.TopCenter)
            )

            // ── Fill: from center outward (chỉ hiển thị phần lệch khỏi center) ─
            if (!isAtCenter) {
                if (value > VERTICAL_CENTER) {
                    // Fill từ center lên trên (boost)
                    val fillFraction = value - VERTICAL_CENTER
                    Box(
                        modifier = Modifier
                            .width(trackW)
                            .fillMaxHeight(fillFraction)
                            .offset(y = trackH * (1f - value))
                            .clip(RoundedCornerShape(2.dp))
                            .background(fillColor)
                            .align(Alignment.TopCenter)
                    )
                } else {
                    // Fill từ center xuống dưới (cut)
                    val fillFraction = VERTICAL_CENTER - value
                    Box(
                        modifier = Modifier
                            .width(trackW)
                            .fillMaxHeight(fillFraction)
                            .offset(y = trackH * 0.5f)
                            .clip(RoundedCornerShape(2.dp))
                            .background(fillColor.copy(alpha = 0.6f))
                            .align(Alignment.TopCenter)
                    )
                }
            }

            // Thumb (larger for easier grab)
            Box(
                modifier = Modifier
                    .size(thumbR * 2)
                    .offset(y = trackH * thumbFraction - thumbR)
                    .clip(CircleShape)
                    .background(Color(0xFF0A0A0A))
                    .border(2.dp, if (isAtCenter) Color.White else Color.White, CircleShape)
                    .align(Alignment.TopCenter)
            )
        }

        // Value indicator — hiển thị "0" khi ở center (mặc định)
        Text(
            text = if (isAtCenter) "0" else "${((value - 0.5f) * 200).toInt()}",
            color = if (isAtCenter) DJTextMuted else DJTextSecondary,
            fontSize = 6.sp
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// VerticalSectionTabSelector — CHỈ tab selector (compact), không có content panel
// Dùng trong vertical waveform mode — hiển thị bên cạnh waveform
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun VerticalSectionTabSelector(
    activeSection: String,
    onSelect: (String) -> Unit,
    onClose: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val sections = listOf(
        listOf("MIXER", "HOT CUE"),
        listOf("PAD FX", "COMBO FX")
    )

    Column(
        modifier = modifier
            .width(72.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF141414))
            .border(1.dp, Color(0xFF2A2A2A), RoundedCornerShape(6.dp))
            .pointerInput(Unit) { detectTapGestures { /* consume touch */ } },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // ── Tab selector grid (2×2) — compact ────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            sections.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    row.forEach { section ->
                        val isActive = section == activeSection

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (isActive) Color(0xFF2A2A2A) else Color(0xFF0E0E0E)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isActive) DJAccentPurple.copy(alpha = 0.7f)
                                            else Color(0xFF222222),
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .clickable { onSelect(section) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = section.take(3),
                                color = if (isActive) DJTextPrimary else DJTextSecondary,
                                fontSize = 7.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // ── Close button ─────────────────────────────────────────────────────
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color(0xFF2A1515))
                .border(1.dp, Color(0xFFFF4444).copy(alpha = 0.5f), CircleShape)
                .clickable { onClose() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "✕",
                color = Color(0xFFFF4444),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// VerticalSectionContentPanel — Floating panel overlay trên waveform dọc
// Giống hình: deck number + CLOSE button + content (MIXER/HOT CUE/PAD FX)
// Chỉ hiển thị khi user thao tác (tap section button)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun VerticalSectionContentPanel(
    activeSection: String,
    deckIndex: Int = 0,
    onEqBand: (Int, Int, Float) -> Unit = { _, _, _ -> },
    onChannelFader: (Int, Float) -> Unit = { _, _ -> },
    onHotCue: (Int, Int) -> Unit = { _, _ -> },
    onClearHotCue: (Int, Int) -> Unit = { _, _ -> },
    hotCueSlots: Set<Int> = emptySet(),
    onPadFxPress: (Int, String) -> Unit = { _, _ -> },
    onPadFxRelease: (Int) -> Unit = { _ -> },
    onComboFxTouchDown: (Int, Float, Float) -> Unit = { _, _, _ -> },
    onComboFxTouchMove: (Int, Float, Float) -> Unit = { _, _, _ -> },
    onComboFxTouchUp: (Int) -> Unit = { _ -> },
    onComboFxTypeX: (Int, Int) -> Unit = { _, _ -> },
    onComboFxTypeY: (Int, Int) -> Unit = { _, _ -> },
    onClose: () -> Unit = {},
    onSelectSection: (String) -> Unit = {},
    mixerChFader: Float = 1.0f,
    mixerLow: Float = 0.5f,
    mixerMid: Float = 0.5f,
    mixerHi: Float = 0.5f,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .padding(2.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF2A3040))
            .border(1.dp, Color(0xFF4A4A5A), RoundedCornerShape(8.dp))
            .pointerInput(Unit) { detectTapGestures { /* consume touch */ } }
            .padding(8.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ── Header: deck number + CLOSE + section tabs (bám sát) ──────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Deck number
                Text(
                    text = "${deckIndex + 1}",
                    color = DJTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.weight(1f))

                // Section tabs (bám sát CLOSE)
                val sections = listOf("MIXER", "HOT CUE", "PAD FX", "COMBO FX")
                sections.forEach { section ->
                    val isActive = section == activeSection
                    Text(
                        text = section,
                        color = if (isActive) DJTextPrimary else DJTextMuted,
                        fontSize = 7.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .clickable { onSelectSection(section) }
                    )
                }

                Spacer(Modifier.width(4.dp))

                // CLOSE button (giảm 15%)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(0xFF1A1A1A))
                        .border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(3.dp))
                        .clickable { onClose() }
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "CLOSE",
                            color = DJTextSecondary,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "⊗",
                            color = DJTextSecondary,
                            fontSize = 8.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // ── Content ──────────────────────────────────────────────────────
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when (activeSection) {
                    "MIXER" -> MixerPanel(
                        deckIndex = deckIndex,
                        onEqBand = onEqBand,
                        onChannelFader = onChannelFader,
                        compact = true,
                        externalChFader = mixerChFader,
                        externalLow = mixerLow,
                        externalMid = mixerMid,
                        externalHi = mixerHi,
                        modifier = Modifier.fillMaxSize()
                    )
                    "HOT CUE" -> HotCuesPanel(
                        deckIndex = deckIndex,
                        hotCueSlots = hotCueSlots,
                        onHotCue = onHotCue,
                        onClearHotCue = onClearHotCue,
                        modifier = Modifier.fillMaxSize()
                    )
                    "PAD FX" -> PadFxPanel(
                        deckIndex = deckIndex,
                        onPadFxPress = onPadFxPress,
                        onPadFxRelease = onPadFxRelease,
                        modifier = Modifier.fillMaxSize()
                    )
                    "COMBO FX" -> ComboFxXYPad(
                        deckIndex = deckIndex,
                        onTouchDown = onComboFxTouchDown,
                        onTouchMove = onComboFxTouchMove,
                        onTouchUp = onComboFxTouchUp,
                        onTypeXChange = onComboFxTypeX,
                        onTypeYChange = onComboFxTypeY,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
