package com.dcmdj.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Stores pre-computed waveform data as binary blobs.
 * colorPixelsBlob: serialized IntArray (ARGB, 2048 ints = 8KB)
 * amplitudeBlob:   serialized FloatArray (2048 floats = 8KB)
 * beatGridBlob:    serialized LongArray  (variable, ~1–2KB for 5min track)
 */
@Entity(tableName = "waveform_cache")
data class WaveformCacheEntity(
    @PrimaryKey val trackId: String,
    val colorPixelsBlob: ByteArray,
    val amplitudeBlob: ByteArray,
    val beatGridBlob: ByteArray,
    val resolution: Int = 2048,
    val bpm: Float = 0f,         // BPM detected từ analysis
    val key: String = "--"       // Key detected từ analysis
) {
    override fun equals(other: Any?) = other is WaveformCacheEntity && trackId == other.trackId
    override fun hashCode() = trackId.hashCode()
}
