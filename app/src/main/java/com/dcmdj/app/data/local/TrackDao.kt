package com.dcmdj.app.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {

    // ── Tracks ────────────────────────────────────────────────────────────────
    @Query("SELECT * FROM tracks ORDER BY addedAt DESC")
    fun getAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY addedAt DESC")
    suspend fun getAllTracksSnapshot(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE id = :id")
    suspend fun getTrackById(id: String): TrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: TrackEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTrackIfNotExists(track: TrackEntity)

    @Query("SELECT bpm FROM tracks WHERE id = :id")
    suspend fun getBpmById(id: String): Float?

    @Query("SELECT key FROM tracks WHERE id = :id")
    suspend fun getKeyById(id: String): String?

    @Query("SELECT bpm FROM waveform_cache WHERE trackId = :trackId")
    suspend fun getCachedBpm(trackId: String): Float?

    @Query("SELECT `key` FROM waveform_cache WHERE trackId = :trackId")
    suspend fun getCachedKey(trackId: String): String?

    @Delete
    suspend fun deleteTrack(track: TrackEntity)

    @Query("UPDATE tracks SET analysisState = :state WHERE id = :id")
    suspend fun updateAnalysisState(id: String, state: String)

    @Query("UPDATE tracks SET bpm = :bpm, firstBeatMs = :firstBeatMs, analysisState = :state WHERE id = :id")
    suspend fun updateBpmAndState(id: String, bpm: Float, firstBeatMs: Long, state: String)

    // ── Waveform cache ────────────────────────────────────────────────────────
    @Query("SELECT * FROM waveform_cache WHERE trackId = :trackId")
    suspend fun getWaveformCache(trackId: String): WaveformCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWaveformCache(cache: WaveformCacheEntity)

    @Query("DELETE FROM waveform_cache WHERE trackId = :trackId")
    suspend fun deleteWaveformCache(trackId: String)

    // ── Recordings ────────────────────────────────────────────────────────────
    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    suspend fun getAllRecordings(): List<RecordingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecording(recording: RecordingEntity)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteRecording(id: String)
}
