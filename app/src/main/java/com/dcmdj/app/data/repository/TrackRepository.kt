package com.dcmdj.app.data.repository

import com.dcmdj.app.data.local.AnalysisState
import com.dcmdj.app.data.local.TrackDao
import com.dcmdj.app.data.local.TrackEntity
import com.dcmdj.app.data.local.WaveformCacheEntity
import com.dcmdj.app.domain.model.Track
import com.dcmdj.app.domain.model.CuePoint
import com.dcmdj.app.domain.model.PhraseLabel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrackRepository @Inject constructor(
    private val dao: TrackDao
) {
    // ── Tracks ────────────────────────────────────────────────────────────────

    fun getAllTracks(): Flow<List<Track>> =
        dao.getAllTracks().map { list -> list.map { it.toDomain() } }

    /** Lấy snapshot danh sách tracks từ DB (không observe) */
    suspend fun getAllTracksSnapshot(): List<Track> {
        val entities = dao.getAllTracksSnapshot()
        return entities.map { it.toDomain() }
    }

    suspend fun insertTrack(track: TrackEntity) = dao.insertTrack(track)

    /** Lấy BPM đã analyze từ DB. Trả về null nếu chưa có hoặc chưa analyze. */
    suspend fun getAnalyzedBpm(trackId: String): Float? {
        val bpm = dao.getBpmById(trackId)
        return if (bpm != null && bpm > 0f) bpm else null
    }

    /** Lấy key đã analyze từ DB. */
    suspend fun getAnalyzedKey(trackId: String): String? {
        val key = dao.getKeyById(trackId)
        return if (key != null && key != "--" && key.isNotBlank()) key else null
    }

    /**
     * Merge danh sách track từ MediaStore với BPM/key đã analyze trong DB.
     * Query từ waveform_cache (luôn có data sau khi analyze, không cần track insert vào DB).
     */
    suspend fun mergeWithAnalyzedData(tracks: List<Track>): List<Track> {
        return tracks.map { track ->
            val cachedBpm = dao.getCachedBpm(track.id)
            val cachedKey = dao.getCachedKey(track.id)
            track.copy(
                bpm = if (cachedBpm != null && cachedBpm > 0f) cachedBpm else track.bpm,
                key = if (!cachedKey.isNullOrBlank() && cachedKey != "--") cachedKey else track.key
            )
        }
    }

    suspend fun deleteTrack(id: String) {
        dao.getTrackById(id)?.let { dao.deleteTrack(it) }
        dao.deleteWaveformCache(id)
    }

    // ── Recordings ────────────────────────────────────────────────────────────
    suspend fun getRecordings(): List<com.dcmdj.app.data.local.RecordingEntity> =
        dao.getAllRecordings()

    suspend fun insertRecording(recording: com.dcmdj.app.data.local.RecordingEntity) =
        dao.insertRecording(recording)

    suspend fun deleteRecording(id: String) =
        dao.deleteRecording(id)

    suspend fun updateAnalysisState(id: String, state: String) =
        dao.updateAnalysisState(id, state)

    suspend fun updateBpmAndState(id: String, bpm: Float, firstBeatMs: Long) =
        dao.updateBpmAndState(id, bpm, firstBeatMs, AnalysisState.DONE)

    // ── Waveform cache ────────────────────────────────────────────────────────

    suspend fun saveWaveformCache(
        trackId: String,
        colorPixels: IntArray,
        amplitude: FloatArray,
        beatGrid: LongArray,
        bpm: Float = 0f,
        key: String = "--"
    ) {
        dao.insertWaveformCache(
            WaveformCacheEntity(
                trackId         = trackId,
                colorPixelsBlob = colorPixels.toByteArray(),
                amplitudeBlob   = amplitude.toByteArray(),
                beatGridBlob    = beatGrid.toByteArray(),
                resolution      = colorPixels.size,
                bpm             = bpm,
                key             = key
            )
        )
    }

    suspend fun getWaveformCache(trackId: String): WaveformCache? {
        val entity = dao.getWaveformCache(trackId) ?: return null
        val amplitude = entity.amplitudeBlob.toFloatArray()
        val bpm = entity.bpm

        // Generate phrase labels from cached amplitude data
        val durationMs = if (entity.beatGridBlob.size >= 8) {
            val beatGrid = entity.beatGridBlob.toLongArray()
            if (beatGrid.isNotEmpty() && bpm > 0f)
                beatGrid.last() + (60_000L / bpm.toLong().coerceAtLeast(1L))
            else 0L
        } else 0L

        val phraseLabels = if (durationMs > 0L && bpm > 0f) {
            com.dcmdj.app.analysis.PhraseAnalyzer.analyze(amplitude, bpm, durationMs)
        } else emptyList()

        return WaveformCache(
            colorPixels  = entity.colorPixelsBlob.toIntArray(),
            amplitude    = amplitude,
            beatGrid     = entity.beatGridBlob.toLongArray(),
            resolution   = entity.resolution,
            bpm          = bpm,
            key          = entity.key,
            phraseLabels = phraseLabels
        )
    }

    // ── Serialization helpers ─────────────────────────────────────────────────

    private fun IntArray.toByteArray(): ByteArray {
        val buf = ByteBuffer.allocate(size * 4)
        forEach { buf.putInt(it) }
        return buf.array()
    }

    private fun ByteArray.toIntArray(): IntArray {
        val buf = ByteBuffer.wrap(this)
        return IntArray(size / 4) { buf.getInt() }
    }

    private fun FloatArray.toByteArray(): ByteArray {
        val buf = ByteBuffer.allocate(size * 4)
        forEach { buf.putFloat(it) }
        return buf.array()
    }

    private fun ByteArray.toFloatArray(): FloatArray {
        val buf = ByteBuffer.wrap(this)
        return FloatArray(size / 4) { buf.getFloat() }
    }

    private fun LongArray.toByteArray(): ByteArray {
        val buf = ByteBuffer.allocate(size * 8)
        forEach { buf.putLong(it) }
        return buf.array()
    }

    private fun ByteArray.toLongArray(): LongArray {
        val buf = ByteBuffer.wrap(this)
        return LongArray(size / 8) { buf.getLong() }
    }

    // ── Domain mapping ────────────────────────────────────────────────────────

    private fun TrackEntity.toDomain() = Track(
        id          = id,
        title       = title,
        artist      = artist,
        bpm         = bpm,
        key         = key,
        durationMs  = durationMs,
        filePath    = contentUri,
        waveformData = FloatArray(0),   // loaded separately from cache
        beatGrid    = emptyList(),
        cuePoints   = emptyList(),
        phraseLabels = emptyList()
    )
}

data class WaveformCache(
    val colorPixels: IntArray,
    val amplitude: FloatArray,
    val beatGrid: LongArray,
    val resolution: Int,
    val bpm: Float = 0f,
    val key: String = "--",
    val phraseLabels: List<com.dcmdj.app.domain.model.PhraseLabel> = emptyList()
)
