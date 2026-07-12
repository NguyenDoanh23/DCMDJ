package com.dcmdj.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcmdj.app.domain.model.DeckState
import com.dcmdj.app.ui.theme.*

/**
 * Deck A header — icon button bên trái mở section overlay.
 *
 *  [⊞ MIXER]  Title  00:00  Em
 *
 * Khi nhấn icon → DJMainScreen xử lý hiển thị SectionOverlayA
 * đè lên phần trên của waveform area.
 */
@Composable
fun WeDJTrackHeaderA(
    deckState: DeckState,
    activeSection: String,
    sectionOpen: Boolean,
    onToggleSection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = deckState.track

    Row(
        modifier = modifier
            .background(DJBackground)
            .padding(horizontal = 8.dp)
            .height(44.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Section icon button
        SectionIconButton(
            label   = activeSection,
            isOpen  = sectionOpen,
            onClick = onToggleSection
        )

        // Track title
        Text(
            text       = track?.title ?: "— No Track —",
            color      = if (track != null) DJTextPrimary else DJTextMuted,
            fontSize   = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines   = 1,
            overflow   = TextOverflow.Ellipsis,
            modifier   = Modifier.weight(1f)
        )

        // Elapsed time
        Text(
            text       = formatTimeHeader(deckState.elapsedMs),
            color      = DJTextPrimary,
            fontSize   = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        // Key
        Text(
            text       = track?.key ?: "--",
            color      = DJTextSecondary,
            fontSize   = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Deck B header — icon button bên phải mở section overlay.
 *
 *  Em  00:00  Title  [⊞ MIXER]
 *
 * Khi nhấn → SectionOverlayB xuất hiện ở phần dưới waveform.
 */
@Composable
fun WeDJTrackHeaderB(
    deckState: DeckState,
    activeSection: String,
    sectionOpen: Boolean,
    onToggleSection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = deckState.track

    Row(
        modifier = modifier
            .background(DJBackground)
            .padding(horizontal = 8.dp)
            .height(44.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Key
        Text(
            text       = track?.key ?: "--",
            color      = DJTextSecondary,
            fontSize   = 11.sp,
            fontWeight = FontWeight.Medium
        )

        // Elapsed time
        Text(
            text       = formatTimeHeader(deckState.elapsedMs),
            color      = DJTextPrimary,
            fontSize   = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        // Track title
        Text(
            text       = track?.title ?: "— No Track —",
            color      = if (track != null) DJTextPrimary else DJTextMuted,
            fontSize   = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines   = 1,
            overflow   = TextOverflow.Ellipsis,
            modifier   = Modifier.weight(1f)
        )

        // Section icon button
        SectionIconButton(
            label   = activeSection,
            isOpen  = sectionOpen,
            onClick = onToggleSection
        )
    }
}

// ── Section icon button ───────────────────────────────────────────────────────
@Composable
private fun SectionIconButton(
    label: String,
    isOpen: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (isOpen) Color(0xFF252525) else Color(0xFF181818))
            .border(
                width = 1.dp,
                color = if (isOpen) DJAccentPurple.copy(alpha = 0.7f) else Color(0xFF333333),
                shape = RoundedCornerShape(5.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Grid icon (⊞ approximation using text)
        Text(
            text      = "⊞",
            color     = if (isOpen) DJAccentPurple else DJTextMuted,
            fontSize  = 12.sp
        )
        Text(
            text       = label,
            color      = if (isOpen) DJAccentPurple else DJTextSecondary,
            fontSize   = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.3.sp
        )
    }
}

internal fun formatTimeHeader(ms: Long): String {
    if (ms <= 0) return "0:00"
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
