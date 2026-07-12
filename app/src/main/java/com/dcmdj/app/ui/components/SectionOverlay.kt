package com.dcmdj.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcmdj.app.ui.theme.*

val kAllSections = listOf("MIXER", "PAD FX", "HOT CUE", "COMBO FX")

// ── Màu nền panel content — xanh xám như ảnh ─────────────────────────────────
private val ContentPanelBg = Color(0xFF2A3040)

// ─────────────────────────────────────────────────────────────────────────────
// Deck A — tab bar ở trên, content panel tách riêng bên dưới, slide DOWN
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun SectionOverlayA(
    visible: Boolean,
    activeSection: String,
    onSelect: (String) -> Unit,
    onClose: () -> Unit,
    deckIndex: Int = 0,
    onEqBand: (Int, Int, Float) -> Unit = { _, _, _ -> },
    onChannelFader: (Int, Float) -> Unit = { _, _ -> },
    onHotCue: (Int, Int) -> Unit = { _, _ -> },
    onClearHotCue: (Int, Int) -> Unit = { _, _ -> },
    hotCueSlots: Set<Int> = emptySet(),
    onPadFxActive: (Int, Boolean) -> Unit = { _, _ -> },
    onPadFxPress: (Int, String) -> Unit = { _, _ -> },
    onPadFxRelease: (Int) -> Unit = { _ -> },
    onComboFxTouchDown: (Int, Float, Float) -> Unit = { _, _, _ -> },
    onComboFxTouchMove: (Int, Float, Float) -> Unit = { _, _, _ -> },
    onComboFxTouchUp: (Int) -> Unit = { _ -> },
    onComboFxTypeX: (Int, Int) -> Unit = { _, _ -> },
    onComboFxTypeY: (Int, Int) -> Unit = { _, _ -> },
    mixerChFader: Float = 1.0f,
    mixerLow: Float = 0.5f,
    mixerMid: Float = 0.5f,
    mixerHi: Float = 0.5f,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible  = visible,
        enter    = slideInVertically(tween(200)) { -it } + fadeIn(tween(200)),
        exit     = slideOutVertically(tween(180)) { -it } + fadeOut(tween(180)),
        modifier = modifier
    ) {
        Box(
            modifier         = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            var openContent by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(activeSection) { openContent = null }

            Column(
                modifier         = Modifier
                    .fillMaxWidth(0.56f)
                    .pointerInput(Unit) { detectTapGestures { /* consume */ } },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // ── Content panel ở TRÊN tab bar ──────────────────────────────
                AnimatedVisibility(
                    visible = openContent != null,
                    enter   = expandVertically(tween(180)) + fadeIn(tween(180)),
                    exit    = shrinkVertically(tween(150)) + fadeOut(tween(150))
                ) {
                    ContentBox(
                        section = openContent,
                        deckIndex = deckIndex,
                        onEqBand = onEqBand,
                        onChannelFader = onChannelFader,
                        onHotCue = onHotCue,
                        onClearHotCue = onClearHotCue,
                        hotCueSlots = hotCueSlots,
                        onPadFxActive = onPadFxActive,
                        onPadFxPress = onPadFxPress,
                        onPadFxRelease = onPadFxRelease,
                        onComboFxTouchDown = onComboFxTouchDown,
                        onComboFxTouchMove = onComboFxTouchMove,
                        onComboFxTouchUp = onComboFxTouchUp,
                        onComboFxTypeX = onComboFxTypeX,
                        onComboFxTypeY = onComboFxTypeY,
                        mixerChFader = mixerChFader,
                        mixerLow = mixerLow,
                        mixerMid = mixerMid,
                        mixerHi = mixerHi
                    )
                }

                Spacer(Modifier.height(4.dp))

                // ── Tab bar ───────────────────────────────────────────────────
                TabBar(
                    activeSection = activeSection,
                    openContent   = openContent,
                    onTabClick    = { tab ->
                        if (openContent == tab) openContent = null
                        else { onSelect(tab); openContent = tab }
                    },
                    onClose = onClose
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Deck B — content panel tách riêng bên TRÊN tab bar, slide UP
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun SectionOverlayB(
    visible: Boolean,
    activeSection: String,
    onSelect: (String) -> Unit,
    onClose: () -> Unit,
    deckIndex: Int = 1,
    onEqBand: (Int, Int, Float) -> Unit = { _, _, _ -> },
    onChannelFader: (Int, Float) -> Unit = { _, _ -> },
    onHotCue: (Int, Int) -> Unit = { _, _ -> },
    onClearHotCue: (Int, Int) -> Unit = { _, _ -> },
    hotCueSlots: Set<Int> = emptySet(),
    onPadFxActive: (Int, Boolean) -> Unit = { _, _ -> },
    onPadFxPress: (Int, String) -> Unit = { _, _ -> },
    onPadFxRelease: (Int) -> Unit = { _ -> },
    onComboFxTouchDown: (Int, Float, Float) -> Unit = { _, _, _ -> },
    onComboFxTouchMove: (Int, Float, Float) -> Unit = { _, _, _ -> },
    onComboFxTouchUp: (Int) -> Unit = { _ -> },
    onComboFxTypeX: (Int, Int) -> Unit = { _, _ -> },
    onComboFxTypeY: (Int, Int) -> Unit = { _, _ -> },
    mixerChFader: Float = 1.0f,
    mixerLow: Float = 0.5f,
    mixerMid: Float = 0.5f,
    mixerHi: Float = 0.5f,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible  = visible,
        enter    = slideInVertically(tween(200)) { it } + fadeIn(tween(200)),
        exit     = slideOutVertically(tween(180)) { it } + fadeOut(tween(180)),
        modifier = modifier
    ) {
        Box(
            modifier         = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.BottomCenter
        ) {
            var openContent by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(activeSection) { openContent = null }

            Column(
                modifier            = Modifier
                    .fillMaxWidth(0.56f)
                    .pointerInput(Unit) { detectTapGestures { /* consume */ } },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Content panel ở TRÊN tab bar (Deck B)
                AnimatedVisibility(
                    visible = openContent != null,
                    enter   = expandVertically(tween(180)) + fadeIn(tween(180)),
                    exit    = shrinkVertically(tween(150)) + fadeOut(tween(150))
                ) {
                    ContentBox(
                        section = openContent,
                        deckIndex = deckIndex,
                        onEqBand = onEqBand,
                        onChannelFader = onChannelFader,
                        onHotCue = onHotCue,
                        onClearHotCue = onClearHotCue,
                        hotCueSlots = hotCueSlots,
                        onPadFxActive = onPadFxActive,
                        onPadFxPress = onPadFxPress,
                        onPadFxRelease = onPadFxRelease,
                        onComboFxTouchDown = onComboFxTouchDown,
                        onComboFxTouchMove = onComboFxTouchMove,
                        onComboFxTouchUp = onComboFxTouchUp,
                        onComboFxTypeX = onComboFxTypeX,
                        onComboFxTypeY = onComboFxTypeY,
                        mixerChFader = mixerChFader,
                        mixerLow = mixerLow,
                        mixerMid = mixerMid,
                        mixerHi = mixerHi
                    )
                }

                Spacer(Modifier.height(4.dp))

                TabBar(
                    activeSection = activeSection,
                    openContent   = openContent,
                    onTabClick    = { tab ->
                        if (openContent == tab) openContent = null
                        else { onSelect(tab); openContent = tab }
                    },
                    onClose = onClose
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Tab bar — 70% width, height 44dp
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun TabBar(
    activeSection: String,
    openContent: String?,
    onTabClick: (String) -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0E0E0E))
            .border(1.dp, Color(0xFF282828), RoundedCornerShape(8.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        kAllSections.forEach { tab ->
            val isExpanded = tab == openContent
            val isSelected = tab == activeSection

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(
                        when {
                            isExpanded -> Color(0xFF222222)
                            isSelected -> Color(0xFF1A1A1A)
                            else       -> Color.Transparent
                        }
                    )
                    .clickable { onTabClick(tab) },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text       = tab,
                        color      = when {
                            isExpanded -> DJTextPrimary
                            isSelected -> DJTextSecondary
                            else       -> DJTextMuted
                        },
                        fontSize   = 9.sp,
                        fontWeight = if (isExpanded) FontWeight.Bold else FontWeight.Normal,
                        letterSpacing = 0.3.sp
                    )
                    Text(
                        text     = if (isExpanded) "▲" else "▼",
                        color    = if (isExpanded) DJAccentPurple else DJTextMuted,
                        fontSize = 6.sp
                    )
                }
            }
        }

        // Close ✕
        Box(
            modifier = Modifier
                .padding(end = 6.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(Color(0xFF2A2A2A))
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center
        ) {
            Text("✕", color = DJTextSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Content box — kết nối AudioEngine thông qua callbacks
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun ContentBox(
    section: String?,
    deckIndex: Int = 0,
    onEqBand: (Int, Int, Float) -> Unit = { _, _, _ -> },
    onChannelFader: (Int, Float) -> Unit = { _, _ -> },
    onHotCue: (Int, Int) -> Unit = { _, _ -> },
    onClearHotCue: (Int, Int) -> Unit = { _, _ -> },
    hotCueSlots: Set<Int> = emptySet(),
    onPadFxActive: (Int, Boolean) -> Unit = { _, _ -> },
    onPadFxPress: (Int, String) -> Unit = { _, _ -> },
    onPadFxRelease: (Int) -> Unit = { _ -> },
    onComboFxTouchDown: (Int, Float, Float) -> Unit = { _, _, _ -> },
    onComboFxTouchMove: (Int, Float, Float) -> Unit = { _, _, _ -> },
    onComboFxTouchUp: (Int) -> Unit = { _ -> },
    onComboFxTypeX: (Int, Int) -> Unit = { _, _ -> },
    onComboFxTypeY: (Int, Int) -> Unit = { _, _ -> },
    mixerChFader: Float = 1.0f,
    mixerLow: Float = 0.5f,
    mixerMid: Float = 0.5f,
    mixerHi: Float = 0.5f
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(ContentPanelBg)
            .pointerInput(Unit) { detectTapGestures { /* consume */ } }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        when (section) {
            "MIXER" -> MixerPanel(
                deckIndex = deckIndex,
                onEqBand = onEqBand,
                onChannelFader = onChannelFader,
                externalChFader = mixerChFader,
                externalLow = mixerLow,
                externalMid = mixerMid,
                externalHi = mixerHi,
                modifier = Modifier.fillMaxWidth()
            )
            "PAD FX" -> PadFxPanel(
                deckIndex = deckIndex,
                onPadFxActive = onPadFxActive,
                onPadFxPress = onPadFxPress,
                onPadFxRelease = onPadFxRelease,
                modifier = Modifier.fillMaxWidth()
            )
            "HOT CUE" -> HotCuesPanel(
                deckIndex = deckIndex,
                hotCueSlots = hotCueSlots,
                onHotCue = onHotCue,
                onClearHotCue = onClearHotCue,
                modifier = Modifier.fillMaxWidth()
            )
            "COMBO FX" -> ComboFxXYPad(
                deckIndex = deckIndex,
                onTouchDown = onComboFxTouchDown,
                onTouchMove = onComboFxTouchMove,
                onTouchUp = onComboFxTouchUp,
                onTypeXChange = onComboFxTypeX,
                onTypeYChange = onComboFxTypeY,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            )
        }
    }
}
