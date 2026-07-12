package com.dcmdj.app.domain.model

// ── Track ────────────────────────────────────────────────────────────────────
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val bpm: Float,
    val key: String,           // e.g. "Em", "C#m", "8A" (Camelot)
    val durationMs: Long,
    val filePath: String,
    val waveformData: FloatArray = FloatArray(0),  // normalised [-1,1] samples
    val beatGrid: List<Long>    = emptyList(),      // beat timestamps in ms
    val cuePoints: List<CuePoint> = emptyList(),
    val phraseLabels: List<PhraseLabel> = emptyList()
) {
    override fun equals(other: Any?) = other is Track && id == other.id
    override fun hashCode() = id.hashCode()
}

data class CuePoint(
    val id: Int,
    val positionMs: Long,
    val color: Long = 0xFFFF6B00L,
    val label: String = ""
)

data class PhraseLabel(
    val positionMs: Long,
    val label: String,          // "INTRO", "VERSE", "DROP", "OUTRO"
    val color: Long = 0xFFFF6B35L
)

// ── Deck State ───────────────────────────────────────────────────────────────
enum class DeckId { A, B }

enum class SyncState { OFF, SYNCED, MASTER }

data class DeckState(
    val deckId: DeckId,
    val track: Track? = null,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,   // true while decoding/analyzing
    val positionMs: Long = 0L,
    val bpm: Float = 0f,
    val pitchPercent: Float = 0f,
    val syncState: SyncState = SyncState.OFF,
    val gain: Float = 1f,
    val isCueActive: Boolean = false,
    val isCuePreviewing: Boolean = false,  // true khi đang giữ CUE (preview mode)
    val cuePositionMs: Long = 0L,          // vị trí cue point hiện tại
    val zoomLevel: Float = 1f,
    val scrollOffsetMs: Long = 0L,
    val hotCuePoints: List<CuePoint> = emptyList()  // HOT CUE markers hiển thị trên waveform
) {
    val elapsedMs: Long get() = positionMs
    val remainingMs: Long get() = (track?.durationMs ?: 0L) - positionMs
}

// ── Mix State ────────────────────────────────────────────────────────────────
enum class TransitionMode { MANUAL, FILTER_MIX, AUTO_MIX, PHRASE_SYNC }

data class MixState(
    val crossfader: Float = 0.5f,       // 0.0 = full A, 1.0 = full B
    val gainA: Float = 1f,
    val gainB: Float = 1f,
    val masterGain: Float = 1f,
    val headphoneCue: DeckId? = null,
    val transitionMode: TransitionMode = TransitionMode.MANUAL,
    val filterMixActive: Boolean = false,
    val filterMixValue: Float = 0.5f,   // 0 = low-pass, 1 = high-pass
    val fxAActive: Boolean = false,
    val fxBActive: Boolean = false,
    val phraseSyncActive: Boolean = false,
    // EQ per deck — normalized [0,1], default 0.5 = unity (×1.0 gain after ×1.5 scale)
    val eqLowA: Float = 0.5f,
    val eqMidA: Float = 0.5f,
    val eqHiA: Float = 0.5f,
    val eqLowB: Float = 0.5f,
    val eqMidB: Float = 0.5f,
    val eqHiB: Float = 0.5f,
    // Channel fader per deck — normalized [0,1], default 1.0 = full volume
    val chFaderA: Float = 1f,
    val chFaderB: Float = 1f
)

// ── Library ──────────────────────────────────────────────────────────────────
data class LibraryState(
    val tracks: List<Track> = emptyList(),
    val isLoading: Boolean = false,
    val searchQuery: String = "",
    val selectedTrack: Track? = null
)

// ── Recording ────────────────────────────────────────────────────────────────
data class RecordState(
    val isRecording: Boolean = false,
    val durationMs: Long = 0L,
    val outputPath: String = ""
)
