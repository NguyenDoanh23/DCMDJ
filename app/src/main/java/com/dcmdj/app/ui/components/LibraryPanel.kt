package com.dcmdj.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcmdj.app.domain.model.LibraryState
import com.dcmdj.app.domain.model.Track
import com.dcmdj.app.ui.theme.*

// ── Library tabs ──────────────────────────────────────────────────────────────
private enum class LibraryTab { ALL_TRACKS, ADD_TRACK, REC }

@Composable
fun LibraryPanel(
    libraryState: LibraryState,
    onSearch: (String) -> Unit,
    onLoadToA: (Track) -> Unit,
    onLoadToB: (Track) -> Unit,
    onDismiss: () -> Unit,
    onAddTracks: (List<android.net.Uri>) -> Unit = {},
    onRemoveTrack: (Track) -> Unit = {},
    recordings: List<com.dcmdj.app.data.local.RecordingEntity> = emptyList(),
    onDeleteRecording: (com.dcmdj.app.data.local.RecordingEntity) -> Unit = {},
    onSaveRecording: (com.dcmdj.app.data.local.RecordingEntity) -> Unit = {},
    onLoadRecordingToA: (com.dcmdj.app.data.local.RecordingEntity) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeTab     by remember { mutableStateOf(LibraryTab.ALL_TRACKS) }
    var selectedTrack by remember { mutableStateOf<Track?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xF2080808))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // ── Header ────────────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(Color(0xFF0D0D0D))
                    .padding(horizontal = 16.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text          = "LIBRARY",
                    color         = DJTextPrimary,
                    fontSize      = 14.sp,
                    fontWeight    = FontWeight.ExtraBold,
                    letterSpacing = 3.sp
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = DJTextSecondary)
                }
            }

            // ── Tab bar: ALL TRACKS · ADD TRACK · REC ─────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .background(Color(0xFF111111)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LibraryTabItem(
                    icon      = Icons.Default.LibraryMusic,
                    label     = "ALL TRACKS",
                    isActive  = activeTab == LibraryTab.ALL_TRACKS,
                    onClick   = { activeTab = LibraryTab.ALL_TRACKS },
                    modifier  = Modifier.weight(1f)
                )
                // Divider
                Box(Modifier.width(1.dp).height(24.dp).background(DJBorder))

                LibraryTabItem(
                    icon      = Icons.Default.Add,
                    label     = "ADD TRACK",
                    isActive  = activeTab == LibraryTab.ADD_TRACK,
                    onClick   = { activeTab = LibraryTab.ADD_TRACK },
                    modifier  = Modifier.weight(1f)
                )
                Box(Modifier.width(1.dp).height(24.dp).background(DJBorder))

                LibraryTabItem(
                    icon      = Icons.Default.FiberManualRecord,
                    label     = "REC",
                    isActive  = activeTab == LibraryTab.REC,
                    activeColor = DJAccentRed,
                    onClick   = { activeTab = LibraryTab.REC },
                    modifier  = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = DJBorder, thickness = 1.dp)

            // ── Tab content ───────────────────────────────────────────────────
            when (activeTab) {
                LibraryTab.ALL_TRACKS -> AllTracksTab(
                    libraryState  = libraryState,
                    selectedTrack = selectedTrack,
                    onSearch      = onSearch,
                    onSelect      = { selectedTrack = it },
                    onLoadToA     = onLoadToA,
                    onLoadToB     = onLoadToB,
                    onRemoveTrack = onRemoveTrack
                )
                LibraryTab.ADD_TRACK  -> AddTrackTab(
                    onTracksAdded = onAddTracks
                )
                LibraryTab.REC        -> RecTab(
                    recordings = recordings,
                    onDelete   = onDeleteRecording,
                    onLoadToA  = onLoadRecordingToA,
                    onSave     = onSaveRecording
                )
            }
        }
    }
}

// ── Tab item ──────────────────────────────────────────────────────────────────
@Composable
private fun LibraryTabItem(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    activeColor: Color = DJAccentOrange,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(if (isActive) Color(0xFF1A1A1A) else Color.Transparent)
            .clickable(onClick = onClick)
            .then(
                if (isActive) Modifier.border(
                    width = 0.dp, color = Color.Transparent,
                    shape = RoundedCornerShape(0.dp)
                ) else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        // Active indicator line at bottom
        if (isActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(activeColor)
                    .align(Alignment.BottomCenter)
            )
        }
        Row(
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector        = icon,
                contentDescription = label,
                tint               = if (isActive) activeColor else DJTextMuted,
                modifier           = Modifier.size(14.dp)
            )
            Text(
                text       = label,
                color      = if (isActive) activeColor else DJTextMuted,
                fontSize   = 9.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                letterSpacing = 0.5.sp
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ALL TRACKS tab
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun AllTracksTab(
    libraryState: LibraryState,
    selectedTrack: Track?,
    onSearch: (String) -> Unit,
    onSelect: (Track) -> Unit,
    onLoadToA: (Track) -> Unit,
    onLoadToB: (Track) -> Unit,
    onRemoveTrack: (Track) -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Search bar
        OutlinedTextField(
            value         = libraryState.searchQuery,
            onValueChange = onSearch,
            placeholder   = { Text("Search tracks…", color = DJTextMuted, fontSize = 12.sp) },
            leadingIcon   = {
                Icon(Icons.Default.Search, contentDescription = null,
                    tint = DJTextMuted, modifier = Modifier.size(18.dp))
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor   = DJAccentOrange,
                unfocusedBorderColor = DJBorder,
                focusedTextColor     = DJTextPrimary,
                unfocusedTextColor   = DJTextPrimary,
                cursorColor          = DJAccentOrange
            ),
            singleLine = true,
            modifier   = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )

        // Column headers
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111111))
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Text("TITLE",  color = DJTextMuted, fontSize = 8.sp, modifier = Modifier.weight(2f))
            Text("ARTIST", color = DJTextMuted, fontSize = 8.sp, modifier = Modifier.weight(1.5f))
            Text("BPM",    color = DJTextMuted, fontSize = 8.sp, modifier = Modifier.weight(0.6f))
            Text("KEY",    color = DJTextMuted, fontSize = 8.sp, modifier = Modifier.weight(0.5f))
            Text("TIME",   color = DJTextMuted, fontSize = 8.sp, modifier = Modifier.weight(0.6f))
            Spacer(modifier = Modifier.weight(0.8f))
        }

        val filtered = libraryState.tracks.filter {
            libraryState.searchQuery.isBlank() ||
            it.title.contains(libraryState.searchQuery, ignoreCase = true) ||
            it.artist.contains(libraryState.searchQuery, ignoreCase = true)
        }

        if (libraryState.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = DJAccentOrange)
            }
        } else if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No tracks found", color = DJTextMuted, fontSize = 12.sp)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filtered, key = { it.id }) { track ->
                    TrackRow(
                        track      = track,
                        isSelected = selectedTrack?.id == track.id,
                        onSelect   = { onSelect(track) },
                        onLoadToA  = { onLoadToA(track) },
                        onLoadToB  = { onLoadToB(track) },
                        onRemove   = { onRemoveTrack(track) }
                    )
                    HorizontalDivider(color = DJBorder, thickness = 0.5.dp)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ADD TRACK tab — SAF file picker
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun AddTrackTab(onTracksAdded: (List<android.net.Uri>) -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current

    // SAF launcher — pick multiple audio files
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            // Take persistable permission for each URI
            uris.forEach { uri ->
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (e: Exception) {
                    // Some URIs don't support persistable permission — ignore
                }
            }
            onTracksAdded(uris)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Tap to browse
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(DJSurfaceVar)
                    .border(2.dp, DJAccentOrange.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .clickable {
                        launcher.launch(arrayOf(
                            "audio/mpeg",   // MP3
                            "audio/wav",    // WAV
                            "audio/x-wav",
                            "audio/flac",   // FLAC
                            "audio/x-flac",
                            "audio/aac",    // AAC
                            "audio/mp4",    // M4A
                            "audio/*"       // all audio
                        ))
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector        = Icons.Default.Add,
                        contentDescription = "Browse files",
                        tint               = DJAccentOrange,
                        modifier           = Modifier.size(40.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Browse Files", color = DJAccentOrange, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold)
                }
            }

            Text(
                text       = "Tap to browse audio files",
                color      = DJTextSecondary,
                fontSize   = 11.sp,
                textAlign  = androidx.compose.ui.text.style.TextAlign.Center
            )

            // Supported formats
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("MP3", "WAV", "FLAC", "AAC", "M4A").forEach { fmt ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(DJSurfaceVar)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(fmt, color = DJTextSecondary, fontSize = 9.sp,
                            fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// REC tab
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun RecTab(
    recordings: List<com.dcmdj.app.data.local.RecordingEntity> = emptyList(),
    onDelete: (com.dcmdj.app.data.local.RecordingEntity) -> Unit = {},
    onLoadToA: (com.dcmdj.app.data.local.RecordingEntity) -> Unit = {},
    onSave: (com.dcmdj.app.data.local.RecordingEntity) -> Unit = {}
) {
    if (recordings.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector        = Icons.Default.FiberManualRecord,
                    contentDescription = "No recordings",
                    tint               = DJTextMuted,
                    modifier           = Modifier.size(40.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text("No recordings yet", color = DJTextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Text("Tap REC button to start recording", color = DJTextMuted, fontSize = 10.sp)
            }
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(recordings, key = { it.id }) { rec ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onLoadToA(rec) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Red dot
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(DJAccentRed.copy(alpha = 0.7f))
                    )
                    Spacer(Modifier.width(10.dp))

                    // File name + duration
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text     = rec.fileName,
                            color    = DJTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text     = formatMs(rec.durationMs) + " • " +
                                       "%.1f MB".format(rec.fileSizeBytes / 1_048_576f),
                            color    = DJTextSecondary,
                            fontSize = 9.sp
                        )
                    }

                    // Save button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(DJAccentPurple.copy(alpha = 0.15f))
                            .clickable { onSave(rec) }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("💾", fontSize = 9.sp)
                    }

                    Spacer(Modifier.width(6.dp))

                    // Delete button
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(DJAccentRed.copy(alpha = 0.15f))
                            .clickable { onDelete(rec) }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", color = DJAccentRed, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
                HorizontalDivider(color = DJBorder, thickness = 0.5.dp)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Track row
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun TrackRow(
    track: Track,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onLoadToA: () -> Unit,
    onLoadToB: () -> Unit,
    onRemove: () -> Unit = {}
) {
    var showConfirm by remember { mutableStateOf(false) }

    // Confirm dialog
    if (showConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text("Xóa bài hát?", color = DJTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
            text  = { Text(track.title, color = DJTextSecondary, fontSize = 12.sp, maxLines = 2) },
            confirmButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(DJAccentRed.copy(alpha = 0.2f))
                        .clickable { showConfirm = false; onRemove() }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Xóa", color = DJAccentRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(DJSurfaceVar)
                        .clickable { showConfirm = false }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Hủy", color = DJTextSecondary, fontSize = 12.sp)
                }
            },
            containerColor = Color(0xFF1A1A1A),
            tonalElevation = 0.dp
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) DJSurfaceVar else DJBackground)
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(track.title,  color = DJTextPrimary,   fontSize = 11.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(2f))
        Text(track.artist, color = DJTextSecondary, fontSize = 10.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.5f))
        Text(
            text     = if (track.bpm > 0f) "%.1f".format(track.bpm) else "--",
            color    = DJAccentGold,
            fontSize = 10.sp,
            modifier = Modifier.weight(0.6f)
        )
        Text(track.key,    color = DJAccentCyan,    fontSize = 10.sp,
            modifier = Modifier.weight(0.5f))
        Text(formatMs(track.durationMs), color = DJTextSecondary, fontSize = 10.sp,
            modifier = Modifier.weight(0.6f))
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            SmallLoadButton("A", DJAccentOrange, onLoadToA)
            SmallLoadButton("B", DJAccentCyan,   onLoadToB)
            // Nút xóa — icon thùng rác nhỏ
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(DJAccentRed.copy(alpha = 0.15f))
                    .clickable { showConfirm = true }
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("✕", color = DJAccentRed, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SmallLoadButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(color.copy(alpha = 0.2f))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}

private fun formatMs(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
