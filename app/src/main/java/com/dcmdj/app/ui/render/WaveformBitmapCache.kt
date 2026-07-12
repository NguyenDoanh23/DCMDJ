package com.dcmdj.app.ui.render

import android.graphics.Bitmap
import android.util.LruCache
import android.util.Log

/**
 * Byte-based LRU cache for pre-rendered waveform bitmaps.
 *
 * Max memory: 32MB (enough for ~8 full-resolution bitmaps).
 * Bitmaps are recycled on eviction to free GPU/native memory immediately.
 *
 * Key format:
 *   Main:  "{trackId}_{width}_{height}_{N|F}"
 *   Mini:  "mini_{trackId}_{width}_{height}"
 */
object WaveformBitmapCache {

    private const val TAG = "WaveformBitmapCache"
    private const val MAX_BYTES = 32 * 1024 * 1024  // 32 MB

    private val cache = object : LruCache<String, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            value.allocationByteCount

        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: Bitmap,
            newValue: Bitmap?
        ) {
            if (!oldValue.isRecycled) {
                oldValue.recycle()
                Log.d(TAG, "Recycled bitmap: $key (evicted=$evicted)")
            }
        }
    }

    // ── Main waveform ─────────────────────────────────────────────────────────

    fun key(trackId: String, width: Int, height: Int, flipped: Boolean): String =
        "${trackId}_${width}_${height}_${if (flipped) "F" else "N"}"

    fun get(trackId: String, width: Int, height: Int, flipped: Boolean): Bitmap? {
        val bmp = cache.get(key(trackId, width, height, flipped))
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun put(trackId: String, width: Int, height: Int, flipped: Boolean, bitmap: Bitmap) {
        cache.put(key(trackId, width, height, flipped), bitmap)
    }

    // ── Mini waveform ─────────────────────────────────────────────────────────

    fun getMini(trackId: String, width: Int, height: Int): Bitmap? {
        val bmp = cache.get("mini_${trackId}_${width}_${height}")
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun putMini(trackId: String, width: Int, height: Int, bitmap: Bitmap) {
        cache.put("mini_${trackId}_${width}_${height}", bitmap)
    }

    // ── Eviction ──────────────────────────────────────────────────────────────

    /** Evict all bitmaps for a specific track (when unloading from deck) */
    fun evictTrack(trackId: String) {
        cache.snapshot().keys
            .filter { it.contains(trackId) }
            .forEach { cache.remove(it) }
        Log.d(TAG, "Evicted track: $trackId")
    }

    /** Evict everything (app going to background, memory pressure) */
    fun evictAll() {
        cache.evictAll()
        Log.d(TAG, "Evicted all bitmaps")
    }

    /** Trim cache when system reports low memory */
    fun trimToSize(maxBytes: Int) {
        cache.trimToSize(maxBytes)
    }

    // ── Stats (for profiling) ─────────────────────────────────────────────────

    fun currentSizeBytes(): Int = cache.size()
    fun maxSizeBytes(): Int = cache.maxSize()
    fun hitCount(): Int = cache.hitCount()
    fun missCount(): Int = cache.missCount()

    fun logStats() {
        Log.i(TAG, "Cache: ${currentSizeBytes() / 1024}KB / ${maxSizeBytes() / 1024}KB, " +
                "hits=${hitCount()}, misses=${missCount()}")
    }
}
