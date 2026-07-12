package com.dcmdj.app.data.mediastore

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.dcmdj.app.domain.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "MediaStoreScanner"

@Singleton
class MediaStoreScanner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    /**
     * Scan all audio files from MediaStore.
     * Returns Track with filePath = accessible file path.
     *
     * On Android 10+ (scoped storage): copies file to app cache dir
     * so dr_libs can open it directly via file path.
     */
    fun scanAllTracks(): List<Track> {
        val tracks = mutableListOf<Track>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.MIME_TYPE
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} = 1 AND " +
                "${MediaStore.Audio.Media.DURATION} > 30000"

        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        try {
            context.contentResolver.query(
                collection, projection, selection, null, sortOrder
            )?.use { cursor ->
                val idCol       = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol    = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol   = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol     = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)

                while (cursor.moveToNext()) {
                    val id       = cursor.getLong(idCol)
                    val title    = cursor.getString(titleCol) ?: "Unknown"
                    val artist   = cursor.getString(artistCol) ?: "Unknown Artist"
                    val duration = cursor.getLong(durationCol)
                    val dataPath = cursor.getString(dataCol) ?: ""

                    val contentUri = Uri.withAppendedPath(collection, id.toString())

                    // Resolve accessible file path
                    val accessiblePath = resolveAccessiblePath(contentUri, dataPath, id)

                    if (accessiblePath.isNotBlank()) {
                        tracks.add(
                            Track(
                                id           = "ms_$id",
                                title        = title,
                                artist       = artist,
                                bpm          = 0f,
                                key          = "--",
                                durationMs   = duration,
                                filePath     = accessiblePath,
                                waveformData = FloatArray(0),
                                beatGrid     = emptyList(),
                                cuePoints    = emptyList(),
                                phraseLabels = emptyList()
                            )
                        )
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission denied: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Scan failed: ${e.message}", e)
        }

        Log.i(TAG, "Scanned ${tracks.size} tracks")
        return tracks
    }

    /**
     * Resolve a file path that dr_libs can open directly.
     *
     * Strategy:
     * 1. Try DATA path directly (works on Android 9 and some Android 10+ ROMs)
     * 2. If not accessible, copy via content URI to app cache dir
     */
    private fun resolveAccessiblePath(
        contentUri: Uri,
        dataPath: String,
        mediaId: Long
    ): String {
        // Try direct path first (fastest)
        if (dataPath.isNotBlank() && File(dataPath).canRead()) {
            return dataPath
        }

        // Fallback: copy to app-private cache dir
        return copyToCacheDir(contentUri, mediaId)
    }

    /**
     * Copy audio file from content URI to app cache directory.
     * Cache dir is always accessible to native code.
     * Files are named by media ID to avoid re-copying.
     */
    private fun copyToCacheDir(contentUri: Uri, mediaId: Long): String {
        val cacheDir = File(context.cacheDir, "audio").also { it.mkdirs() }

        // Determine extension from MIME type
        val ext = getMimeExtension(contentUri) ?: "mp3"
        val cacheFile = File(cacheDir, "track_$mediaId.$ext")

        // Return cached file if already exists
        if (cacheFile.exists() && cacheFile.length() > 0) {
            return cacheFile.absolutePath
        }

        return try {
            context.contentResolver.openInputStream(contentUri)?.use { input ->
                cacheFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (cacheFile.exists() && cacheFile.length() > 0) {
                Log.i(TAG, "Cached: ${cacheFile.absolutePath} (${cacheFile.length()} bytes)")
                cacheFile.absolutePath
            } else {
                Log.e(TAG, "Cache file empty for $contentUri")
                ""
            }
        } catch (e: Exception) {
            Log.e(TAG, "Copy failed for $contentUri: ${e.message}")
            ""
        }
    }

    private fun getMimeExtension(uri: Uri): String? {
        val mime = context.contentResolver.getType(uri) ?: return null
        return when {
            mime.contains("mp3")  || mime.contains("mpeg") -> "mp3"
            mime.contains("wav")                           -> "wav"
            mime.contains("flac")                          -> "flac"
            mime.contains("aac")                           -> "aac"
            mime.contains("mp4")  || mime.contains("m4a")  -> "m4a"
            mime.contains("ogg")                           -> "ogg"
            else                                           -> "mp3"
        }
    }

    fun getExtension(filePath: String): String {
        val dot = filePath.lastIndexOf('.')
        return if (dot >= 0) filePath.substring(dot + 1).lowercase() else "mp3"
    }
}
