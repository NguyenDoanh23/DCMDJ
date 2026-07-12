package com.dcmdj.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dcmdj.app.audio.AudioEngine
import com.dcmdj.app.data.mock.MockDataProvider
import com.dcmdj.app.data.local.AnalysisState
import com.dcmdj.app.data.local.TrackEntity
import com.dcmdj.app.data.repository.TrackRepository
import com.dcmdj.app.data.repository.WaveformCache
import com.dcmdj.app.domain.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class DJViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackRepository: TrackRepository,
    private val mediaStoreScanner: com.dcmdj.app.data.mediastore.MediaStoreScanner,
    private val trackAnalyzer: com.dcmdj.app.data.analyzer.TrackAnalyzer
) : ViewModel() {

    // ── UI State ──────────────────────────────────────────────────────────────
    private val _deckA = MutableStateFlow(DeckState(DeckId.A))
    val deckA: StateFlow<DeckState> = _deckA.asStateFlow()

    private val _deckB = MutableStateFlow(DeckState(DeckId.B))
    val deckB: StateFlow<DeckState> = _deckB.asStateFlow()

    private val _mix = MutableStateFlow(MixState())
    val mix: StateFlow<MixState> = _mix.asStateFlow()

    // ── Waveform cache per deck (loaded from DB or mock) ──────────────────────
    private val _waveformCacheA = MutableStateFlow<WaveformCache?>(null)
    val waveformCacheA: StateFlow<WaveformCache?> = _waveformCacheA.asStateFlow()

    private val _waveformCacheB = MutableStateFlow<WaveformCache?>(null)
    val waveformCacheB: StateFlow<WaveformCache?> = _waveformCacheB.asStateFlow()

    private val _library = MutableStateFlow(LibraryState())
    val library: StateFlow<LibraryState> = _library.asStateFlow()

    private val _record = MutableStateFlow(RecordState())
    val record: StateFlow<RecordState> = _record.asStateFlow()

    private val _showLibrary = MutableStateFlow(false)
    val showLibrary: StateFlow<Boolean> = _showLibrary.asStateFlow()

    // ── Position polling (vsync-aligned ~60fps) ─────────────────────────────────
    private var positionJob: Job? = null

    init {
        startPositionPolling()
        loadLibrary()
        loadRecordings()
    }

    /** Load tracks từ DB — chỉ hiển thị tracks mà user đã chủ động thêm.
     *  Không tự động scan MediaStore nữa. */
    private fun loadLibrary() {
        viewModelScope.launch(Dispatchers.IO) {
            _library.update { it.copy(isLoading = true) }
            try {
                // Lấy tracks đã lưu trong DB (user đã thêm trước đó)
                val tracks = trackRepository.getAllTracksSnapshot()
                if (tracks.isNotEmpty()) {
                    val mergedTracks = trackRepository.mergeWithAnalyzedData(tracks)
                    _library.update { it.copy(tracks = mergedTracks, isLoading = false) }
                    backgroundAnalyzeBpm(mergedTracks)
                } else {
                    _library.update { it.copy(tracks = emptyList(), isLoading = false) }
                }
            } catch (e: Exception) {
                _library.update { it.copy(tracks = emptyList(), isLoading = false) }
            }
        }
    }

    /** Background analyze BPM cho tracks chưa có — progressive update UI */
    private fun backgroundAnalyzeBpm(tracks: List<Track>) {
        viewModelScope.launch(Dispatchers.IO) {
            val unanalyzed = tracks.filter { it.bpm <= 0f && it.filePath.isNotBlank() && !it.id.startsWith("mock") }
            if (unanalyzed.isEmpty()) return@launch

            for (track in unanalyzed) {
                try {
                    val cache = trackAnalyzer.analyzeTrack(track.id, track.filePath)
                    val bpm = cache?.bpm ?: 0f
                    val key = cache?.key ?: "--"
                    if (bpm > 0f) {
                        // Update library list progressively
                        _library.update { lib ->
                            lib.copy(tracks = lib.tracks.map { t ->
                                if (t.id == track.id) t.copy(bpm = bpm, key = if (key != "--") key else t.key)
                                else t
                            })
                        }
                    }
                } catch (_: Exception) { /* skip failed tracks */ }
                // Rate limit: 100ms delay giữa mỗi track để không lag UI
                delay(100L)
            }
        }
    }

    private fun startPositionPolling() {
        positionJob = viewModelScope.launch(Dispatchers.Main) {
            var syncCorrectionCounter = 0
            while (true) {
                // Đọc cả 2 position trước, rồi emit cùng lúc để tránh recompose lẻ
                val posA = withContext(Dispatchers.Default) { AudioEngine.getPositionMs(0) }
                val posB = withContext(Dispatchers.Default) { AudioEngine.getPositionMs(1) }
                _deckA.update { it.copy(positionMs = posA) }
                _deckB.update { it.copy(positionMs = posB) }

                // ── Continuous phase correction (mỗi ~160ms = 10 frames) ──────
                // Giống Traktor/rekordbox: khi SYNC bật, liên tục micro-correct phase drift
                syncCorrectionCounter++
                if (syncCorrectionCounter >= 10) {
                    syncCorrectionCounter = 0
                    continuousSyncCorrection()
                }

                delay(16L)
            }
        }
    }

    /**
     * Continuous sync correction — chạy mỗi ~160ms khi có deck đang SYNCED.
     * Giống cách Traktor/rekordbox/Serato hoạt động:
     * - Nếu phase drift > threshold → micro-adjust playback rate tạm thời
     * - Nếu drift quá lớn (> nửa beat) → hard seek snap
     * - Chỉ correct khi CẢ HAI deck đang playing
     */
    private fun continuousSyncCorrection() {
        val stateA = _deckA.value
        val stateB = _deckB.value

        // Chỉ correct khi cả 2 deck đang playing
        if (!stateA.isPlaying || !stateB.isPlaying) return

        val masterBpm: Float
        val slaveDeckIndex: Int
        val slavePos: Long
        val masterPos: Long
        val slaveBeatGrid: List<Long>
        val masterBeatGrid: List<Long>

        when {
            stateA.syncState == SyncState.SYNCED && stateB.syncState != SyncState.SYNCED -> {
                // A is slave, B is master
                masterBpm = stateB.bpm.takeIf { it > 0f } ?: return
                slaveDeckIndex = 0
                slavePos = stateA.positionMs
                masterPos = stateB.positionMs
                slaveBeatGrid = stateA.track?.beatGrid?.ifEmpty { null }
                    ?: _waveformCacheA.value?.beatGrid?.toList() ?: emptyList()
                masterBeatGrid = stateB.track?.beatGrid?.ifEmpty { null }
                    ?: _waveformCacheB.value?.beatGrid?.toList() ?: emptyList()
            }
            stateB.syncState == SyncState.SYNCED && stateA.syncState != SyncState.SYNCED -> {
                // B is slave, A is master
                masterBpm = stateA.bpm.takeIf { it > 0f } ?: return
                slaveDeckIndex = 1
                slavePos = stateB.positionMs
                masterPos = stateA.positionMs
                slaveBeatGrid = stateB.track?.beatGrid?.ifEmpty { null }
                    ?: _waveformCacheB.value?.beatGrid?.toList() ?: emptyList()
                masterBeatGrid = stateA.track?.beatGrid?.ifEmpty { null }
                    ?: _waveformCacheA.value?.beatGrid?.toList() ?: emptyList()
            }
            stateA.syncState == SyncState.SYNCED && stateB.syncState == SyncState.SYNCED -> {
                // Cả 2 đều SYNCED — A là slave (B là master mặc định)
                masterBpm = stateB.bpm.takeIf { it > 0f } ?: return
                slaveDeckIndex = 0
                slavePos = stateA.positionMs
                masterPos = stateB.positionMs
                slaveBeatGrid = stateA.track?.beatGrid?.ifEmpty { null }
                    ?: _waveformCacheA.value?.beatGrid?.toList() ?: emptyList()
                masterBeatGrid = stateB.track?.beatGrid?.ifEmpty { null }
                    ?: _waveformCacheB.value?.beatGrid?.toList() ?: emptyList()
            }
            else -> return // Không có deck nào SYNCED
        }

        val beatIntervalMs = (60_000.0 / masterBpm).toLong()
        if (beatIntervalMs <= 0L) return

        // Tính phase của master dựa trên beat grid thực tế
        val masterPhase = getBeatPhase(masterPos, masterBeatGrid, beatIntervalMs)
        val slavePhase = getBeatPhase(slavePos, slaveBeatGrid, beatIntervalMs)

        // Phase difference (trong khoảng -halfBeat..+halfBeat)
        var phaseDiff = masterPhase - slavePhase
        if (phaseDiff > beatIntervalMs / 2) phaseDiff -= beatIntervalMs
        if (phaseDiff < -beatIntervalMs / 2) phaseDiff += beatIntervalMs

        // Threshold: chỉ correct nếu drift > 5ms (tránh jitter liên tục)
        if (kotlin.math.abs(phaseDiff) <= 5L) return

        if (kotlin.math.abs(phaseDiff) > beatIntervalMs / 3) {
            // Drift quá lớn (> 1/3 beat) → hard seek snap
            val correctedPos = (slavePos + phaseDiff).coerceAtLeast(0L)
            AudioEngine.seek(slaveDeckIndex, correctedPos)
            if (slaveDeckIndex == 0) {
                _deckA.update { it.copy(positionMs = correctedPos) }
            } else {
                _deckB.update { it.copy(positionMs = correctedPos) }
            }
        } else {
            // Drift nhỏ (5ms–1/3 beat) → micro-adjust playback rate tạm thời
            // Tăng/giảm rate 0.5% trong 1 cycle để bù drift dần dần (mượt hơn seek)
            val currentBpm = if (slaveDeckIndex == 0) stateA.bpm else stateB.bpm
            val baseBpm = if (slaveDeckIndex == 0) stateA.track?.bpm else stateB.track?.bpm
            if (currentBpm <= 0f || baseBpm == null || baseBpm <= 0f) return

            // Nudge: thêm/bớt 0.3% rate để bù phase
            val nudgeFactor = if (phaseDiff > 0) 0.003f else -0.003f
            val nudgedRate = (currentBpm / baseBpm) + nudgeFactor
            val nudgedPitchPercent = (nudgedRate - 1f) * 100f

            AudioEngine.setPitchPercent(slaveDeckIndex, nudgedPitchPercent)

            // Schedule restore rate sau 80ms (1 correction cycle)
            viewModelScope.launch {
                delay(80L)
                // Restore về BPM sync gốc (nếu vẫn đang SYNCED)
                val currentState = if (slaveDeckIndex == 0) _deckA.value else _deckB.value
                if (currentState.syncState == SyncState.SYNCED) {
                    val targetPitchPercent = (currentBpm / baseBpm - 1f) * 100f
                    AudioEngine.setPitchPercent(slaveDeckIndex, targetPitchPercent)
                }
            }
        }
    }

    /**
     * Tính beat phase (vị trí trong beat interval) dựa trên beat grid thực tế.
     * Nếu có beat grid → dùng firstBeat làm reference point.
     * Nếu không có → fallback về positionMs % beatIntervalMs.
     */
    private fun getBeatPhase(positionMs: Long, beatGrid: List<Long>, beatIntervalMs: Long): Long {
        if (beatIntervalMs <= 0L) return 0L

        // Dùng first beat trong beat grid làm reference point
        val firstBeatMs = if (beatGrid.isNotEmpty()) beatGrid[0] else 0L

        // Phase = khoảng cách từ position đến beat gần nhất (có thể âm)
        val offsetFromFirst = positionMs - firstBeatMs
        var phase = offsetFromFirst % beatIntervalMs
        if (phase < 0) phase += beatIntervalMs  // normalize to [0, beatInterval)
        return phase
    }

    /**
     * Phase alignment khi bấm SYNC — dùng beat grid thực tế của cả 2 deck.
     * Snap slave deck đến vị trí sao cho beat phase khớp với master.
     */
    private fun alignPhaseToMaster(
        slaveDeckIndex: Int,
        slaveDeck: MutableStateFlow<DeckState>,
        masterDeck: MutableStateFlow<DeckState>,
        masterBpm: Float
    ) {
        val masterPos = masterDeck.value.positionMs
        val slavePos = slaveDeck.value.positionMs
        val beatIntervalMs = (60_000.0 / masterBpm).toLong()
        if (beatIntervalMs <= 0L) return

        // Lấy beat grid từ track hoặc waveform cache
        val masterBeatGrid = masterDeck.value.track?.beatGrid?.ifEmpty { null }
            ?: (if (masterDeck == _deckA) _waveformCacheA else _waveformCacheB).value?.beatGrid?.toList()
            ?: emptyList()
        val slaveBeatGrid = slaveDeck.value.track?.beatGrid?.ifEmpty { null }
            ?: (if (slaveDeck == _deckA) _waveformCacheA else _waveformCacheB).value?.beatGrid?.toList()
            ?: emptyList()

        // Tính phase dựa trên beat grid thực tế
        val masterPhase = getBeatPhase(masterPos, masterBeatGrid, beatIntervalMs)
        val slavePhase = getBeatPhase(slavePos, slaveBeatGrid, beatIntervalMs)

        // Phase difference — snap đến beat gần nhất
        var offset = masterPhase - slavePhase
        if (offset > beatIntervalMs / 2) offset -= beatIntervalMs
        if (offset < -beatIntervalMs / 2) offset += beatIntervalMs

        // Chỉ align nếu offset đáng kể (> 5ms) — tránh seek không cần thiết
        if (kotlin.math.abs(offset) > 5L) {
            val alignedPos = (slavePos + offset).coerceAtLeast(0L)
            AudioEngine.seek(slaveDeckIndex, alignedPos)
            slaveDeck.update { it.copy(positionMs = alignedPos) }
        }
    }

    // ── Deck A actions ────────────────────────────────────────────────────────
    fun playPauseA() {
        val state = _deckA.value
        if (state.isCuePreviewing) {
            // Stutter start: đang preview CUE + nhấn PLAY → tiếp tục play, cancel preview
            _deckA.update { it.copy(isCuePreviewing = false) }
            return
        }
        if (state.isPlaying) {
            AudioEngine.pause(0)
            _deckA.update { it.copy(isPlaying = false) }
        } else {
            AudioEngine.play(0)
            _deckA.update { it.copy(isPlaying = true) }
        }
    }

    fun cueA() {
        val state = _deckA.value
        if (state.isPlaying) {
            // Đang phát → jump về cue point + pause (Pioneer CDJ standard)
            AudioEngine.jumpToCue(0)
            AudioEngine.pause(0)
            _deckA.update { it.copy(
                isPlaying = false,
                isCueActive = true,
                positionMs = it.cuePositionMs
            ) }
        } else {
            // Đang dừng → set cue tại vị trí hiện tại
            AudioEngine.setCue(0, state.positionMs)
            _deckA.update { it.copy(isCueActive = true, cuePositionMs = state.positionMs) }
        }
    }

    /** Hold CUE — preview mode: play từ cue, thả sẽ quay về cue + pause */
    fun cueHoldStartA() {
        AudioEngine.jumpToCue(0)
        AudioEngine.play(0)
        _deckA.update { it.copy(isPlaying = true, isCueActive = true, isCuePreviewing = true) }
    }

    fun cueHoldEndA() {
        if (_deckA.value.isCuePreviewing) {
            AudioEngine.jumpToCue(0)
            AudioEngine.pause(0)
            _deckA.update { it.copy(
                isPlaying = false,
                isCuePreviewing = false,
                positionMs = it.cuePositionMs
            ) }
        }
    }

    fun syncA() {
        // Toggle: nếu đang SYNCED thì tắt sync — GIỮ NGUYÊN BPM + pitch (theo Pioneer CDJ)
        if (_deckA.value.syncState == SyncState.SYNCED) {
            _deckA.update { it.copy(syncState = SyncState.OFF) }
            return
        }

        // Sync A theo BPM của B (master = B)
        val masterBpm = _deckB.value.bpm.takeIf { it > 0f }
            ?: _deckB.value.track?.bpm
            ?: return
        if (masterBpm <= 0f) return

        val baseBpm = _deckA.value.track?.bpm?.takeIf { it > 0f } ?: return

        // Tính pitch percent tương ứng với BPM mới
        val newPitchPercent = ((masterBpm / baseBpm) - 1f) * 100f

        AudioEngine.syncToBpm(0, masterBpm)
        _deckA.update { it.copy(
            syncState = SyncState.SYNCED,
            bpm = masterBpm,
            pitchPercent = newPitchPercent.coerceIn(-50f, 50f)
        ) }

        // ── Phase alignment dựa trên beat grid thực tế ────────────────────────
        // Tìm phase của master (B) dựa trên beat grid thực tế
        alignPhaseToMaster(
            slaveDeckIndex = 0,
            slaveDeck = _deckA,
            masterDeck = _deckB,
            masterBpm = masterBpm
        )
    }

    fun seekA(positionMs: Long) {
        // Seek trực tiếp — không beat-snap khi drag (tránh giật)
        AudioEngine.seek(0, positionMs)
        _deckA.update { it.copy(positionMs = positionMs) }
    }

    fun setZoomA(zoom: Float) = _deckA.update { it.copy(zoomLevel = zoom.coerceIn(0.5f, 8f)) }

    /** Pitch fader: percent trong khoảng -8% đến +8% (±8% range như Pioneer) */
    fun setPitchA(pitchPercent: Float) {
        val clamped  = pitchPercent.coerceIn(-8f, 8f)
        val baseBpm  = _deckA.value.track?.bpm?.takeIf { it > 0f } ?: return
        val newBpm   = baseBpm * (1f + clamped / 100f)
        AudioEngine.setPitchPercent(0, clamped)
        // Kéo pitch fader → tắt SYNC tự động (user override)
        _deckA.update { it.copy(pitchPercent = clamped, bpm = newBpm, syncState = SyncState.OFF) }
    }

    fun resetPitchA() {
        val baseBpm = _deckA.value.track?.bpm?.takeIf { it > 0f } ?: return
        AudioEngine.setPitchPercent(0, 0f)
        _deckA.update { it.copy(pitchPercent = 0f, bpm = baseBpm, syncState = SyncState.OFF) }
    }

    fun loadTrackToDeckA(track: Track) {
        // Lưu BPM gốc từ library/track — KHÔNG dùng DeckState.bpm (có thể đã bị adjusted)
        val originalBpm = track.bpm
        _deckA.update { it.copy(track = track, bpm = originalBpm, positionMs = 0L, pitchPercent = 0f, syncState = SyncState.OFF, isLoading = true) }
        viewModelScope.launch(Dispatchers.IO) {
            if (track.filePath.isNotBlank()) {
                AudioEngine.loadTrack(0, track.filePath, 44100)
                // Reset pitch về 0% ở native layer khi load track mới
                AudioEngine.setPitchPercent(0, 0f)
                // Set BPM gốc ngay lập tức để sync/pitch hoạt động được ngay
                // (không cần chờ analysis xong)
                if (originalBpm > 0f) {
                    AudioEngine.setBpm(0, originalBpm)
                }
            }

            val realDuration = if (track.filePath.isNotBlank())
                AudioEngine.getDurationMs(0).takeIf { it > 0L } ?: track.durationMs
            else track.durationMs

            _deckA.update { it.copy(track = track.copy(durationMs = realDuration), isLoading = false) }

            val cache = if (track.filePath.isNotBlank() && !track.id.startsWith("mock")) {
                trackAnalyzer.analyzeTrack(track.id, track.filePath)
            } else null

            _waveformCacheA.value = cache ?: MockDataProvider.generateMockWaveform(
                trackId = track.id, bpm = originalBpm, durationMs = realDuration
            )

            // Set BPM vào native DeckPlayer sau khi analysis xong
            // Luôn dùng BPM từ analysis hoặc BPM gốc của track — KHÔNG dùng DeckState.bpm
            // vì DeckState.bpm có thể đã bị thay đổi bởi pitch/sync trong lúc analysis chạy
            val analyzedBpm = cache?.bpm?.takeIf { it > 0f }
                ?: originalBpm.takeIf { it > 0f }
                ?: 0f
            if (analyzedBpm > 0f) {
                AudioEngine.setBpm(0, analyzedBpm)
                _deckA.update { it.copy(bpm = analyzedBpm, track = it.track?.copy(bpm = analyzedBpm) ?: it.track) }
                // Cập nhật BPM gốc (analyzed) trong library — chỉ ghi BPM gốc, KHÔNG ghi BPM adjusted
                _library.update { lib ->
                    lib.copy(tracks = lib.tracks.map { t ->
                        if (t.id == track.id) t.copy(bpm = analyzedBpm) else t
                    })
                }
            }
        }
    }

    // ── Deck B actions ────────────────────────────────────────────────────────
    fun playPauseB() {
        val state = _deckB.value
        if (state.isCuePreviewing) {
            // Stutter start: cancel preview, tiếp tục play
            _deckB.update { it.copy(isCuePreviewing = false) }
            return
        }
        if (state.isPlaying) {
            AudioEngine.pause(1)
            _deckB.update { it.copy(isPlaying = false) }
        } else {
            AudioEngine.play(1)
            _deckB.update { it.copy(isPlaying = true) }
        }
    }

    fun cueB() {
        val state = _deckB.value
        if (state.isPlaying) {
            // Đang phát → jump về cue point + pause
            AudioEngine.jumpToCue(1)
            AudioEngine.pause(1)
            _deckB.update { it.copy(
                isPlaying = false,
                isCueActive = true,
                positionMs = it.cuePositionMs
            ) }
        } else {
            // Đang dừng → set cue tại vị trí hiện tại
            AudioEngine.setCue(1, state.positionMs)
            _deckB.update { it.copy(isCueActive = true, cuePositionMs = state.positionMs) }
        }
    }

    /** Hold CUE — preview mode */
    fun cueHoldStartB() {
        AudioEngine.jumpToCue(1)
        AudioEngine.play(1)
        _deckB.update { it.copy(isPlaying = true, isCueActive = true, isCuePreviewing = true) }
    }

    fun cueHoldEndB() {
        if (_deckB.value.isCuePreviewing) {
            AudioEngine.jumpToCue(1)
            AudioEngine.pause(1)
            _deckB.update { it.copy(
                isPlaying = false,
                isCuePreviewing = false,
                positionMs = it.cuePositionMs
            ) }
        }
    }

    fun syncB() {
        // Toggle: nếu đang SYNCED thì tắt sync — GIỮ NGUYÊN BPM + pitch
        if (_deckB.value.syncState == SyncState.SYNCED) {
            _deckB.update { it.copy(syncState = SyncState.OFF) }
            return
        }

        // Sync B theo BPM của A (master = A)
        val masterBpm = _deckA.value.bpm.takeIf { it > 0f }
            ?: _deckA.value.track?.bpm
            ?: return
        if (masterBpm <= 0f) return

        val baseBpm = _deckB.value.track?.bpm?.takeIf { it > 0f } ?: return

        // Tính pitch percent tương ứng
        val newPitchPercent = ((masterBpm / baseBpm) - 1f) * 100f

        AudioEngine.syncToBpm(1, masterBpm)
        _deckB.update { it.copy(
            syncState = SyncState.SYNCED,
            bpm = masterBpm,
            pitchPercent = newPitchPercent.coerceIn(-50f, 50f)
        ) }

        // ── Phase alignment dựa trên beat grid thực tế ────────────────────────
        alignPhaseToMaster(
            slaveDeckIndex = 1,
            slaveDeck = _deckB,
            masterDeck = _deckA,
            masterBpm = masterBpm
        )
    }

    fun seekB(positionMs: Long) {
        // Seek trực tiếp — không beat-snap khi drag (tránh giật)
        AudioEngine.seek(1, positionMs)
        _deckB.update { it.copy(positionMs = positionMs) }
    }

    fun setZoomB(zoom: Float) = _deckB.update { it.copy(zoomLevel = zoom.coerceIn(0.5f, 8f)) }

    /** Pitch fader: percent trong khoảng -8% đến +8% */
    fun setPitchB(pitchPercent: Float) {
        val clamped  = pitchPercent.coerceIn(-8f, 8f)
        val baseBpm  = _deckB.value.track?.bpm?.takeIf { it > 0f } ?: return
        val newBpm   = baseBpm * (1f + clamped / 100f)
        AudioEngine.setPitchPercent(1, clamped)
        _deckB.update { it.copy(pitchPercent = clamped, bpm = newBpm, syncState = SyncState.OFF) }
    }

    fun resetPitchB() {
        val baseBpm = _deckB.value.track?.bpm?.takeIf { it > 0f } ?: return
        AudioEngine.setPitchPercent(1, 0f)
        _deckB.update { it.copy(pitchPercent = 0f, bpm = baseBpm, syncState = SyncState.OFF) }
    }

    fun loadTrackToDeckB(track: Track) {
        // Lưu BPM gốc từ library/track — KHÔNG dùng DeckState.bpm (có thể đã bị adjusted)
        val originalBpm = track.bpm
        _deckB.update { it.copy(track = track, bpm = originalBpm, positionMs = 0L, pitchPercent = 0f, syncState = SyncState.OFF) }
        viewModelScope.launch(Dispatchers.IO) {
            if (track.filePath.isNotBlank()) {
                AudioEngine.loadTrack(1, track.filePath, 44100)
                // Reset pitch về 0% ở native layer khi load track mới
                AudioEngine.setPitchPercent(1, 0f)
                // Set BPM gốc ngay lập tức để sync/pitch hoạt động được ngay
                if (originalBpm > 0f) {
                    AudioEngine.setBpm(1, originalBpm)
                }
            }

            val realDuration = if (track.filePath.isNotBlank())
                AudioEngine.getDurationMs(1).takeIf { it > 0L } ?: track.durationMs
            else track.durationMs

            _deckB.update { it.copy(track = track.copy(durationMs = realDuration)) }

            val cache = if (track.filePath.isNotBlank() && !track.id.startsWith("mock")) {
                trackAnalyzer.analyzeTrack(track.id, track.filePath)
            } else null

            _waveformCacheB.value = cache ?: MockDataProvider.generateMockWaveform(
                trackId = track.id, bpm = originalBpm, durationMs = realDuration
            )

            // Set BPM vào native DeckPlayer sau khi analysis xong
            // Luôn dùng BPM từ analysis hoặc BPM gốc của track — KHÔNG dùng DeckState.bpm
            val analyzedBpm = cache?.bpm?.takeIf { it > 0f }
                ?: originalBpm.takeIf { it > 0f }
                ?: 0f
            if (analyzedBpm > 0f) {
                AudioEngine.setBpm(1, analyzedBpm)
                _deckB.update { it.copy(bpm = analyzedBpm, track = it.track?.copy(bpm = analyzedBpm) ?: it.track) }
                // Cập nhật BPM gốc (analyzed) trong library — chỉ ghi BPM gốc, KHÔNG ghi BPM adjusted
                _library.update { lib ->
                    lib.copy(tracks = lib.tracks.map { t ->
                        if (t.id == track.id) t.copy(bpm = analyzedBpm) else t
                    })
                }
            }
        }
    }

    // ── Mix actions ───────────────────────────────────────────────────────────
    fun setCrossfader(value: Float) {
        AudioEngine.setCrossfader(value)
        _mix.update { it.copy(crossfader = value) }
    }

    fun setGainA(gain: Float) {
        AudioEngine.setGain(0, gain)
        _mix.update { it.copy(gainA = gain) }
    }

    fun setGainB(gain: Float) {
        AudioEngine.setGain(1, gain)
        _mix.update { it.copy(gainB = gain) }
    }

    fun setMasterGain(gain: Float) {
        AudioEngine.setMasterGain(gain)
        _mix.update { it.copy(masterGain = gain) }
    }

    /** Set EQ band for a deck. band: 0=low, 1=mid, 2=high. gain: 0.0–1.5 */
    fun setEqBand(deckIndex: Int, band: Int, gain: Float) {
        AudioEngine.setEqBand(deckIndex, band, gain)
        // Lưu normalized value [0,1] vào MixState (gain / 1.5)
        val normalized = (gain / 1.5f).coerceIn(0f, 1f)
        _mix.update {
            when {
                deckIndex == 0 && band == 0 -> it.copy(eqLowA = normalized)
                deckIndex == 0 && band == 1 -> it.copy(eqMidA = normalized)
                deckIndex == 0 && band == 2 -> it.copy(eqHiA = normalized)
                deckIndex == 1 && band == 0 -> it.copy(eqLowB = normalized)
                deckIndex == 1 && band == 1 -> it.copy(eqMidB = normalized)
                deckIndex == 1 && band == 2 -> it.copy(eqHiB = normalized)
                else -> it
            }
        }
    }

    fun toggleFilterMix() {
        val active = !_mix.value.filterMixActive
        AudioEngine.setFilterMixEnabled(active)
        _mix.update { it.copy(filterMixActive = active) }
    }

    fun setFilterMixValue(value: Float) {
        AudioEngine.setFilterMix(value)
        _mix.update { it.copy(filterMixValue = value) }
    }

    fun toggleFxA() {
        val active = !_mix.value.fxAActive
        AudioEngine.setFxEnabled(0, active)
        _mix.update { it.copy(fxAActive = active) }
    }

    fun toggleFxB() {
        val active = !_mix.value.fxBActive
        AudioEngine.setFxEnabled(1, active)
        _mix.update { it.copy(fxBActive = active) }
    }

    fun setTransitionMode(mode: TransitionMode) = _mix.update { it.copy(transitionMode = mode) }

    fun togglePhraseSync() = _mix.update { it.copy(phraseSyncActive = !it.phraseSyncActive) }

    // ── Library ───────────────────────────────────────────────────────────────
    fun toggleLibrary() = _showLibrary.update { !it }

    /** Reload tracks từ DB */
    fun refreshLibrary() {
        loadLibrary()
    }

    fun searchLibrary(query: String) = _library.update { it.copy(searchQuery = query) }

    fun removeTrack(track: Track) {
        viewModelScope.launch(Dispatchers.IO) {
            // Xóa waveform cache khỏi DB
            trackRepository.deleteTrack(track.id)
            // Xóa khỏi danh sách hiển thị ngay lập tức
            _library.update { lib ->
                lib.copy(tracks = lib.tracks.filter { it.id != track.id })
            }
        }
    }

    /** Add tracks from SAF URIs (ADD TRACK tab) */
    fun addTracksFromUris(uris: List<android.net.Uri>) {
        viewModelScope.launch(Dispatchers.IO) {
            val newTracks = uris.mapNotNull { uri ->
                try {
                    val cursor = context.contentResolver.query(
                        uri,
                        arrayOf(
                            android.provider.OpenableColumns.DISPLAY_NAME,
                            android.provider.OpenableColumns.SIZE
                        ),
                        null, null, null
                    )
                    val name = cursor?.use {
                        if (it.moveToFirst())
                            it.getString(it.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME))
                        else null
                    } ?: uri.lastPathSegment ?: "Unknown"

                    val title = name.substringBeforeLast('.')
                    val ext   = name.substringAfterLast('.', "mp3").lowercase()

                    // Copy to cache dir for native access
                    val cacheDir = java.io.File(context.cacheDir, "audio").also { it.mkdirs() }
                    val cacheFile = java.io.File(cacheDir, "saf_${uri.hashCode()}.$ext")
                    if (!cacheFile.exists()) {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            cacheFile.outputStream().use { output -> input.copyTo(output) }
                        }
                    }

                    if (cacheFile.exists() && cacheFile.length() > 0) {
                        // Extract metadata via MediaMetadataRetriever
                        val mmr = android.media.MediaMetadataRetriever()
                        var artist = "Unknown"
                        var durationMs = 0L
                        var metaTitle = title
                        try {
                            mmr.setDataSource(cacheFile.absolutePath)
                            metaTitle = mmr.extractMetadata(
                                android.media.MediaMetadataRetriever.METADATA_KEY_TITLE
                            ) ?: title
                            artist = mmr.extractMetadata(
                                android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST
                            ) ?: "Unknown"
                            durationMs = mmr.extractMetadata(
                                android.media.MediaMetadataRetriever.METADATA_KEY_DURATION
                            )?.toLongOrNull() ?: 0L
                        } catch (_: Exception) {} finally { mmr.release() }

                        Track(
                            id         = "saf_${uri.hashCode()}",
                            title      = metaTitle,
                            artist     = artist,
                            bpm        = 0f,
                            key        = "--",
                            durationMs = durationMs,
                            filePath   = cacheFile.absolutePath
                        )
                    } else null
                } catch (e: Exception) {
                    null
                }
            }

            if (newTracks.isNotEmpty()) {
                // Lưu vào DB để persist
                for (track in newTracks) {
                    trackRepository.insertTrack(
                        TrackEntity(
                            id            = track.id,
                            title         = track.title,
                            artist        = track.artist,
                            contentUri    = track.filePath,
                            durationMs    = track.durationMs,
                            sampleRate    = 44100,
                            bpm           = track.bpm,
                            firstBeatMs   = 0L,
                            key           = track.key,
                            addedAt       = System.currentTimeMillis(),
                            analysisState = AnalysisState.PENDING
                        )
                    )
                }
                _library.update { state ->
                    state.copy(tracks = state.tracks + newTracks)
                }
            }
        }
    }

    // ── Recording ─────────────────────────────────────────────────────────────
    private val _recordings = MutableStateFlow<List<com.dcmdj.app.data.local.RecordingEntity>>(emptyList())
    val recordings: StateFlow<List<com.dcmdj.app.data.local.RecordingEntity>> = _recordings.asStateFlow()

    private var recordingStartTime = 0L
    private var recordingTimerJob: Job? = null

    fun toggleRecording() {
        val state = _record.value
        if (state.isRecording) {
            // Stop recording
            AudioEngine.stopRecording()
            recordingTimerJob?.cancel()
            val durationMs = System.currentTimeMillis() - recordingStartTime
            _record.update { it.copy(isRecording = false, durationMs = durationMs) }

            // Save recording entry to DB
            val path = state.outputPath
            if (path.isNotBlank()) {
                viewModelScope.launch(Dispatchers.IO) {
                    val file = java.io.File(path)
                    val entity = com.dcmdj.app.data.local.RecordingEntity(
                        id            = "rec_${System.currentTimeMillis()}",
                        fileName      = file.name,
                        filePath      = path,
                        durationMs    = durationMs,
                        fileSizeBytes = if (file.exists()) file.length() else 0L
                    )
                    trackRepository.insertRecording(entity)
                    loadRecordings()

                    // Scan MediaStore để file hiện trong Files app
                    android.media.MediaScannerConnection.scanFile(
                        context, arrayOf(path), arrayOf("audio/wav"), null
                    )
                }
            }
        } else {
            // Start recording
            val dir = java.io.File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_MUSIC), "DCMDJ")
            dir.mkdirs()
            val timestamp = java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.US)
                .format(java.util.Date())
            val fileName = "DCMDJ_Mix_$timestamp.wav"
            val path = java.io.File(dir, fileName).absolutePath

            AudioEngine.startRecording(path)
            recordingStartTime = System.currentTimeMillis()
            _record.update { it.copy(isRecording = true, outputPath = path, durationMs = 0L) }

            // Timer update mỗi giây
            recordingTimerJob = viewModelScope.launch {
                while (true) {
                    delay(1000L)
                    _record.update { it.copy(durationMs = System.currentTimeMillis() - recordingStartTime) }
                }
            }
        }
    }

    fun loadRecordings() {
        viewModelScope.launch(Dispatchers.IO) {
            _recordings.value = trackRepository.getRecordings()
        }
    }

    fun deleteRecording(recording: com.dcmdj.app.data.local.RecordingEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            // Xóa file
            val file = java.io.File(recording.filePath)
            if (file.exists()) file.delete()
            // Xóa DB entry
            trackRepository.deleteRecording(recording.id)
            loadRecordings()
        }
    }

    fun saveRecordingToDownloads(recording: com.dcmdj.app.data.local.RecordingEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val sourceFile = java.io.File(recording.filePath)
            if (!sourceFile.exists()) return@launch

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                // Android 10+ — dùng MediaStore để lưu vào Downloads
                val contentValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Downloads.DISPLAY_NAME, recording.fileName)
                    put(android.provider.MediaStore.Downloads.MIME_TYPE, "audio/wav")
                    put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    contentValues
                ) ?: return@launch

                resolver.openOutputStream(uri)?.use { outputStream ->
                    sourceFile.inputStream().use { inputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
                contentValues.clear()
                contentValues.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)

                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        context, "Đã lưu vào Downloads: ${recording.fileName}",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            } else {
                // Android 9 trở xuống — copy trực tiếp vào thư mục Downloads
                val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_DOWNLOADS
                )
                val destFile = java.io.File(downloadsDir, recording.fileName)
                sourceFile.copyTo(destFile, overwrite = true)

                // Scan để hiện trong Files app
                android.media.MediaScannerConnection.scanFile(
                    context, arrayOf(destFile.absolutePath), arrayOf("audio/wav"), null
                )

                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        context, "Đã lưu vào Downloads: ${recording.fileName}",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    // ── Hot Cue actions ──────────────────────────────────────────────────────
    // Màu tương ứng từng slot (A–H) — hiển thị trên waveform
    private val hotCueColors = longArrayOf(
        0xFF0088FFL, 0xFFFF6600L, 0xFF00CC44L, 0xFFFF2255L,
        0xFFAA44FFL, 0xFFFFCC00L, 0xFF00DDCCL, 0xFFFF44AAL
    )
    private val hotCueLabels = arrayOf("A", "B", "C", "D", "E", "F", "G", "H")

    /**
     * Set or jump to hot cue.
     * - Nếu slot chưa set → set cue tại vị trí hiện tại + thêm marker vào waveform
     * - Nếu slot đã set → jump đến vị trí đó (quay về điểm HOT CUE)
     */
    fun hotCueAction(deckIndex: Int, slot: Int) {
        val deck = if (deckIndex == 0) _deckA else _deckB
        val currentCues = deck.value.hotCuePoints
        val existingCue = currentCues.find { it.id == slot }

        if (existingCue != null) {
            // Slot đã set → jump về điểm HOT CUE đó
            AudioEngine.jumpToHotCue(deckIndex, slot)
            if (deckIndex == 0) _deckA.update { it.copy(positionMs = existingCue.positionMs) }
            else _deckB.update { it.copy(positionMs = existingCue.positionMs) }
        } else {
            // Slot chưa set → set hot cue tại vị trí hiện tại
            val positionMs = deck.value.positionMs
            AudioEngine.setHotCue(deckIndex, slot, positionMs)

            // Thêm CuePoint vào hotCuePoints → waveform sẽ hiển thị marker
            val newCue = CuePoint(
                id = slot,
                positionMs = positionMs,
                color = hotCueColors[slot.coerceIn(0, 7)],
                label = hotCueLabels[slot.coerceIn(0, 7)]
            )
            val updatedCues = currentCues + newCue
            if (deckIndex == 0) {
                _deckA.update { it.copy(hotCuePoints = updatedCues) }
            } else {
                _deckB.update { it.copy(hotCuePoints = updatedCues) }
            }
        }
    }

    fun clearHotCue(deckIndex: Int, slot: Int) {
        AudioEngine.clearHotCue(deckIndex, slot)

        // Xóa CuePoint khỏi hotCuePoints → waveform sẽ xóa marker
        val deck = if (deckIndex == 0) _deckA else _deckB
        val updatedCues = deck.value.hotCuePoints.filter { it.id != slot }
        if (deckIndex == 0) {
            _deckA.update { it.copy(hotCuePoints = updatedCues) }
        } else {
            _deckB.update { it.copy(hotCuePoints = updatedCues) }
        }
    }

    // ── EQ per deck ──────────────────────────────────────────────────────────
    /** Set channel fader (volume) for a deck. gain: 0.0–1.5 */
    fun setChannelFader(deckIndex: Int, gain: Float) {
        AudioEngine.setGain(deckIndex, gain.coerceIn(0f, 1.5f))
        // Lưu normalized value [0,1] vào MixState (gain / 1.5)
        val normalized = (gain / 1.5f).coerceIn(0f, 1f)
        if (deckIndex == 0) _mix.update { it.copy(gainA = gain, chFaderA = normalized) }
        else _mix.update { it.copy(gainB = gain, chFaderB = normalized) }
    }

    // ── Pad FX per deck (WeDJ style: press & hold) ─────────────────────────
    /** User presses pad → set FX type + activate */
    fun padFxPress(deckIndex: Int, fxName: String) {
        val fxType = when (fxName) {
            "SWEEP"   -> 1
            "FLANGER" -> 2
            "ECHO"    -> 3
            "TRANS"   -> 4
            else      -> 0
        }
        AudioEngine.setFxType(deckIndex, fxType)
        AudioEngine.setFxActive(deckIndex, true)
        // Sync BPM for beat-synced effects
        val bpm = if (deckIndex == 0) _deckA.value.bpm else _deckB.value.bpm
        if (bpm > 0f) AudioEngine.setFxBpm(deckIndex, bpm)
        // Update UI state
        if (deckIndex == 0) _mix.update { it.copy(fxAActive = true) }
        else _mix.update { it.copy(fxBActive = true) }
    }

    /** User releases pad → deactivate FX */
    fun padFxRelease(deckIndex: Int) {
        AudioEngine.setFxActive(deckIndex, false)
        if (deckIndex == 0) _mix.update { it.copy(fxAActive = false) }
        else _mix.update { it.copy(fxBActive = false) }
    }

    fun setPadFxActive(deckIndex: Int, active: Boolean) {
        AudioEngine.setFxEnabled(deckIndex, active)
        if (deckIndex == 0) _mix.update { it.copy(fxAActive = active) }
        else _mix.update { it.copy(fxBActive = active) }
    }

    // ── Combo FX (XY Pad) ────────────────────────────────────────────────────
    /** Set effect type for X axis. type: 0=FILTER, 1=ECHO, 2=FLANGER, 3=REVERB, 4=NOISE, 5=SPIRAL */
    fun setComboFxTypeX(deckIndex: Int, fxType: Int) {
        AudioEngine.setComboFxTypeX(deckIndex, fxType)
    }

    /** Set effect type for Y axis */
    fun setComboFxTypeY(deckIndex: Int, fxType: Int) {
        AudioEngine.setComboFxTypeY(deckIndex, fxType)
    }

    /** Touch down on XY pad */
    fun comboFxTouchDown(deckIndex: Int, x: Float, y: Float) {
        AudioEngine.setComboFxPosition(deckIndex, x, y)
        AudioEngine.setComboFxActive(deckIndex, true)
        // Sync BPM
        val bpm = if (deckIndex == 0) _deckA.value.bpm else _deckB.value.bpm
        if (bpm > 0f) AudioEngine.setComboFxBpm(deckIndex, bpm)
    }

    /** Drag on XY pad */
    fun comboFxTouchMove(deckIndex: Int, x: Float, y: Float) {
        AudioEngine.setComboFxPosition(deckIndex, x, y)
    }

    /** Touch up on XY pad */
    fun comboFxTouchUp(deckIndex: Int) {
        AudioEngine.setComboFxActive(deckIndex, false)
    }

    override fun onCleared() {
        positionJob?.cancel()
        recordingTimerJob?.cancel()
        super.onCleared()
    }
}
