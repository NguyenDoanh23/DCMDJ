package com.dcmdj.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcmdj.app.ui.theme.*

/**
 * Top bar layout:
 *
 *  [≡ Library]   [WAVE]          DCMDJ          [● REC]
 */
@Composable
fun WeDJTopBar(
    isRecording: Boolean,
    onLibrary: () -> Unit,
    onRecord: () -> Unit,
    onWaveView: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(DJBackground)
            .padding(horizontal = 14.dp)
    ) {
        // ── Left: Library icon ────────────────────────────────────────────────
        Icon(
            imageVector        = Icons.Default.Menu,
            contentDescription = "Library",
            tint               = DJTextSecondary,
            modifier           = Modifier
                .size(20.dp)
                .align(Alignment.CenterStart)
                .clickable(onClick = onLibrary)
        )

        // ── Centre: WAVE button + DCMDJ title ─────────────────────────────────
        Row(
            modifier              = Modifier.align(Alignment.Center),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // WAVE button — pill shape
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(DJSurfaceVar)
                    .border(1.dp, DJBorder, RoundedCornerShape(4.dp))
                    .clickable(onClick = onWaveView)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text       = "WAVE",
                    color      = DJAccentPurple,
                    fontSize   = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }

            // App title
            Text(
                text          = "DCMDJ",
                color         = DJTextPrimary,
                fontSize      = 15.sp,
                fontWeight    = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }

        // ── Right: REC button (luôn hiển thị, đỏ khi đang ghi) ───────────────
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .clip(RoundedCornerShape(4.dp))
                .background(if (isRecording) DJAccentRed.copy(alpha = 0.2f) else DJSurfaceVar)
                .border(1.dp, if (isRecording) DJAccentRed else DJBorder, RoundedCornerShape(4.dp))
                .clickable(onClick = onRecord)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Red dot
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (isRecording) DJAccentRed else DJTextMuted)
                )
                Text(
                    text       = "REC",
                    color      = if (isRecording) DJAccentRed else DJTextMuted,
                    fontSize   = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
