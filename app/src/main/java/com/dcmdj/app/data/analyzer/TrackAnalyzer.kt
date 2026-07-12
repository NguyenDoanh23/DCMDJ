package com.dcmdj.app.data.analyzer

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import com.dcmdj.app.analysis.BeatGridBuilder
import com.dcmdj.app.analysis.PhraseAnalyzer
import com.dcmdj.app.audio.AnalysisEngine
import com.dcmdj.app.data.repository.TrackRepository
import com.dcmdj.app.data.repository.WaveformCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "TrackAnalyzer"
private const val RESOLUTION = 4096

/**
 * Orchestrates track analysis:
 *   1. Decode audio (dr_libs for MP3/WAV/FLAC, MediaCodec for AAC/M4A)
 *   2. Analyze waveform (3-band FFT via native)
 *   3. Detect BPM
 *   4. Generate beat grid
 *   5. Cache results in Room DB
 *
 * All work runs on Dispatchers.IO.
 */
@Singleton
class TrackAnalyzer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: TrackRepository
) {
    /**
     * Analyze a track and return WaveformCache.
     * If already cached in DB, returns immediately.
     *
     * @param trackId  Unique track ID
     * @param filePath Absolute file path (from MediaStore DATA column)
     * @return WaveformCache or null on failure
     */
    suspend fun analyzeTrack(trackId: String, filePath: String): WaveformCache? =
        withContext(Dispatchers.IO) {
            // Check DB cache first
            repository.getWaveformCache(trackId)?.let { return@withContext it }

            val ext = filePath.substringAfterLast('.', "mp3").lowercase()
            Log.i(TAG, "Analyzing: $filePath (ext=$ext)")

            val result: AnalysisResult? = when (ext) {
                "mp3", "wav", "flac" -> analyzeWithDrLibs(filePath)
                "aac", "m4a", "mp4", "ogg" -> analyzeWithMediaCodec(filePath)
                else -> analyzeWithDrLibs(filePath) // try dr_libs as fallback
            }

            if (result == null) {
                Log.e(TAG, "Analysis failed for $filePath")
                return@withContext null
            }

            // Save to DB — lưu cả BPM và key vào waveform_cache để merge sau
            repository.saveWaveformCache(
                trackId, result.colorPixels, result.amplitude, result.beatGrid,
                bpm = result.bpm, key = result.key
            )
            repository.updateBpmAndState(trackId, result.bpm, result.firstBeatMs)

            // Generate phrase labels from amplitude energy analysis
            val phraseLabels = PhraseAnalyzer.analyze(
                amplitude = result.amplitude,
                bpm = result.bpm,
                durationMs = result.durationMs
            )

            WaveformCache(
                colorPixels  = result.colorPixels,
                amplitude    = result.amplitude,
                beatGrid     = result.beatGrid,
                resolution   = result.colorPixels.size,
                bpm          = result.bpm,
                key          = result.key,
                phraseLabels = phraseLabels
            )
        }

    // ── dr_libs path (MP3/WAV/FLAC) ──────────────────────────────────────────
    private fun analyzeWithDrLibs(filePath: String): AnalysisResult? {
        val handle = AnalysisEngine.decodeAudioFile(filePath)
        if (handle < 0L) {
            Log.e(TAG, "dr_libs decode failed: $filePath")
            return null
        }
        return try {
            extractAnalysis(handle)
        } finally {
            AnalysisEngine.releasePcmBuffer(handle)
        }
    }

    // ── MediaCodec path (AAC/M4A/OGG) ────────────────────────────────────────
    private fun analyzeWithMediaCodec(filePath: String): AnalysisResult? {
        val pcmBytes = decodeWithMediaCodec(filePath) ?: return null
        // Convert byte[] PCM (16-bit signed LE) → float[]
        val shortBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val floatPcm = FloatArray(shortBuf.remaining())
        for (i in floatPcm.indices) {
            floatPcm[i] = shortBuf.get(i) / 32768f
        }

        // Pass to native via memory decode (treat as WAV-like raw PCM)
        val handle = AnalysisEngine.decodeAudioBytes(pcmBytes, "wav")
        if (handle < 0L) {
            Log.e(TAG, "Native decode of MediaCodec output failed")
            return null
        }
        return try {
            extractAnalysis(handle)
        } finally {
            AnalysisEngine.releasePcmBuffer(handle)
        }
    }

    // ── Common analysis extraction ────────────────────────────────────────────
    private fun extractAnalysis(handle: Long): AnalysisResult? {
        val durationMs = AnalysisEngine.getDecodedDurationMs(handle)
        val resolution = when {
            durationMs < 30_000L  -> 1024   // < 30s: 1024 columns
            durationMs > 600_000L -> 8192   // > 10min: 8192 columns
            else                  -> RESOLUTION  // default 4096
        }

        val colors = AnalysisEngine.analyzeWaveformColors(handle, resolution) ?: return null
        val amplitude = AnalysisEngine.analyzeWaveformAmplitude(handle, resolution)
            ?: FloatArray(resolution)

        val bpmResult   = AnalysisEngine.detectBpm(handle)
        val bpm         = bpmResult?.getOrNull(0) ?: 120f
        val firstBeatMs = bpmResult?.getOrNull(1)?.toLong() ?: 0L

        // Key detection
        val key = AnalysisEngine.detectKey(handle) ?: "--"

        val beatGrid = BeatGridBuilder.generate(bpm, firstBeatMs, durationMs)

        return AnalysisResult(colors, amplitude, beatGrid, bpm, firstBeatMs, key, durationMs)
    }

    // ── MediaCodec decoder ────────────────────────────────────────────────────
    private fun decodeWithMediaCodec(filePath: String): ByteArray? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(filePath)

            // Find audio track
            var audioTrackIdx = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    format = f
                    break
                }
            }
            if (audioTrackIdx < 0 || format == null) {
                Log.e(TAG, "No audio track found in $filePath")
                return null
            }

            extractor.selectTrack(audioTrackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val outputBytes = mutableListOf<Byte>()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            val timeoutUs = 10_000L

            while (true) {
                // Feed input
                if (!inputDone) {
                    val inputIdx = codec.dequeueInputBuffer(timeoutUs)
                    if (inputIdx >= 0) {
                        val inputBuf = codec.getInputBuffer(inputIdx)!!
                        val sampleSize = extractor.readSampleData(inputBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inputIdx, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inputIdx, 0, sampleSize,
                                extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                // Drain output
                val outputIdx = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
                if (outputIdx >= 0) {
                    val outputBuf = codec.getOutputBuffer(outputIdx)!!
                    val chunk = ByteArray(bufferInfo.size)
                    outputBuf.get(chunk)
                    outputBytes.addAll(chunk.toList())
                    codec.releaseOutputBuffer(outputIdx, false)

                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        break
                    }
                } else if (outputIdx == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    break
                }
            }

            codec.stop()
            codec.release()
            outputBytes.toByteArray()

        } catch (e: Exception) {
            Log.e(TAG, "MediaCodec decode failed: ${e.message}", e)
            null
        } finally {
            extractor.release()
        }
    }
}

private data class AnalysisResult(
    val colorPixels: IntArray,
    val amplitude: FloatArray,
    val beatGrid: LongArray,
    val bpm: Float,
    val firstBeatMs: Long,
    val key: String = "--",
    val durationMs: Long = 0L
)
