package com.dcmdj.app.worker

import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.dcmdj.app.audio.AnalysisEngine
import com.dcmdj.app.data.local.AnalysisState
import com.dcmdj.app.data.repository.TrackRepository
import com.dcmdj.app.analysis.BeatGridBuilder
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Background worker: decode → analyze waveform → detect BPM → save to DB.
 * Triggered after a track is added to the library.
 *
 * Input data keys:
 *   TRACK_ID  — String
 *   TRACK_URI — String (content:// URI)
 *   TRACK_EXT — String (mp3/wav/flac/aac/m4a)
 */
@HiltWorker
class WaveformAnalysisWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted params: WorkerParameters,
    private val repository: TrackRepository
) : CoroutineWorker(ctx, params) {

    companion object {
        const val KEY_TRACK_ID  = "TRACK_ID"
        const val KEY_TRACK_URI = "TRACK_URI"
        const val KEY_TRACK_EXT = "TRACK_EXT"
        const val WAVEFORM_RESOLUTION = 4096

        // Edge case: adaptive resolution
        private const val MIN_RESOLUTION = 512    // tracks < 30s
        private const val MAX_RESOLUTION = 4096   // tracks > 10min

        fun buildRequest(trackId: String, uri: String, ext: String): OneTimeWorkRequest =
            OneTimeWorkRequestBuilder<WaveformAnalysisWorker>()
                .setInputData(
                    workDataOf(
                        KEY_TRACK_ID  to trackId,
                        KEY_TRACK_URI to uri,
                        KEY_TRACK_EXT to ext
                    )
                )
                .setConstraints(Constraints.Builder().build())
                .addTag("waveform_analysis_$trackId")
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    10_000L,  // 10s initial backoff
                    java.util.concurrent.TimeUnit.MILLISECONDS
                )
                .build()

        /** Choose resolution based on track duration */
        fun resolutionForDuration(durationMs: Long): Int = when {
            durationMs < 30_000L   -> MIN_RESOLUTION   // < 30s
            durationMs > 600_000L  -> MAX_RESOLUTION   // > 10min
            else                   -> WAVEFORM_RESOLUTION
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val trackId  = inputData.getString(KEY_TRACK_ID)  ?: return@withContext Result.failure()
        val uriStr   = inputData.getString(KEY_TRACK_URI) ?: return@withContext Result.failure()
        val ext      = inputData.getString(KEY_TRACK_EXT) ?: "mp3"

        repository.updateAnalysisState(trackId, AnalysisState.ANALYZING)

        try {
            // Read bytes from content URI
            val uri   = Uri.parse(uriStr)
            val bytes = applicationContext.contentResolver
                .openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext fail(trackId, "Cannot open URI: $uriStr")

            // Decode PCM via native
            val handle = AnalysisEngine.decodeAudioBytes(bytes, ext)
            if (handle < 0) return@withContext fail(trackId, "Decode failed for $uriStr")

            try {
                // Adaptive resolution based on track duration
                val durationMs = AnalysisEngine.getDecodedDurationMs(handle)
                val resolution = resolutionForDuration(durationMs)

                // Analyze waveform colors (3-band FFT)
                val colors = AnalysisEngine.analyzeWaveformColors(handle, resolution)
                    ?: return@withContext fail(trackId, "Waveform analysis failed")

                val amplitude = AnalysisEngine.analyzeWaveformAmplitude(handle, resolution)
                    ?: FloatArray(resolution)

                // Detect BPM
                val bpmResult   = AnalysisEngine.detectBpm(handle)
                val bpm         = bpmResult?.getOrNull(0) ?: 120f
                val firstBeatMs = bpmResult?.getOrNull(1)?.toLong() ?: 0L

                // Generate beat grid (reuse durationMs from above)
                val beatGrid = BeatGridBuilder.generate(bpm, firstBeatMs, durationMs)

                // Save to DB
                repository.saveWaveformCache(trackId, colors, amplitude, beatGrid)
                repository.updateBpmAndState(trackId, bpm, firstBeatMs)

            } finally {
                AnalysisEngine.releasePcmBuffer(handle)
            }

            Result.success()

        } catch (e: Exception) {
            fail(trackId, e.message ?: "Unknown error")
        }
    }

    private suspend fun fail(trackId: String, reason: String): Result {
        repository.updateAnalysisState(trackId, AnalysisState.ERROR)
        return Result.failure(workDataOf("error" to reason))
    }
}
