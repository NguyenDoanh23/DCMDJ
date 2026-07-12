package com.dcmdj.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val contentUri: String,      // content:// URI — kept with persistable permission
    val durationMs: Long,
    val sampleRate: Int,
    val bpm: Float,
    val firstBeatMs: Long,
    val key: String,
    val addedAt: Long = System.currentTimeMillis(),
    val analysisState: String = AnalysisState.PENDING  // PENDING | ANALYZING | DONE | ERROR
)

object AnalysisState {
    const val PENDING   = "PENDING"
    const val ANALYZING = "ANALYZING"
    const val DONE      = "DONE"
    const val ERROR     = "ERROR"
}
