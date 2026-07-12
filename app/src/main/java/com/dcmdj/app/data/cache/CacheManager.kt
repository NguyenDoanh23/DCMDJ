package com.dcmdj.app.data.cache

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "CacheManager"
private const val MAX_CACHE_BYTES = 500L * 1024 * 1024  // 500 MB

/**
 * Manages audio cache directory.
 * - Limits total size to 500MB
 * - LRU eviction: deletes oldest files first
 * - Cleanup on app start
 */
@Singleton
class CacheManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val cacheDir: File
        get() = File(context.cacheDir, "audio").also { it.mkdirs() }

    /** Run cleanup — call on app start or when adding new files */
    fun cleanup() {
        val dir = cacheDir
        if (!dir.exists()) return

        val files = dir.listFiles() ?: return
        val totalSize = files.sumOf { it.length() }

        if (totalSize <= MAX_CACHE_BYTES) {
            Log.i(TAG, "Cache OK: ${totalSize / 1024 / 1024}MB / ${MAX_CACHE_BYTES / 1024 / 1024}MB")
            return
        }

        // Sort by last modified (oldest first)
        val sorted = files.sortedBy { it.lastModified() }
        var freed = 0L
        val target = totalSize - MAX_CACHE_BYTES * 80 / 100  // free down to 80%

        for (file in sorted) {
            if (freed >= target) break
            val size = file.length()
            if (file.delete()) {
                freed += size
                Log.i(TAG, "Evicted: ${file.name} (${size / 1024}KB)")
            }
        }

        Log.i(TAG, "Cleanup done: freed ${freed / 1024 / 1024}MB")
    }

    /** Get current cache size in bytes */
    fun getCacheSizeBytes(): Long {
        val files = cacheDir.listFiles() ?: return 0L
        return files.sumOf { it.length() }
    }

    /** Get cache size as human-readable string */
    fun getCacheSizeString(): String {
        val bytes = getCacheSizeBytes()
        return when {
            bytes < 1024        -> "${bytes}B"
            bytes < 1024 * 1024 -> "${bytes / 1024}KB"
            else                -> "${bytes / 1024 / 1024}MB"
        }
    }

    /** Delete all cached audio files */
    fun clearAll() {
        cacheDir.listFiles()?.forEach { it.delete() }
        Log.i(TAG, "All cache cleared")
    }
}
