package com.dcmdj.app.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import androidx.core.app.NotificationCompat

/**
 * Foreground service that keeps the Oboe audio engine alive.
 * The native engine is managed via JNI calls to AudioEngine.kt.
 */
class AudioEngineService : Service() {

    private val binder = LocalBinder()

    inner class LocalBinder : Binder() {
        fun getService(): AudioEngineService = this@AudioEngineService
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification())
        AudioEngine.create()
    }

    override fun onDestroy() {
        AudioEngine.destroy()
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder = binder

    // ── Notification ─────────────────────────────────────────────────────────
    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID, "DJ Audio Engine",
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Keeps audio engine running" }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("DCMDJ")
            .setContentText("Audio engine active")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setSilent(true)
            .build()

    companion object {
        private const val CHANNEL_ID = "dcmdj_audio"
        private const val NOTIF_ID   = 1001
    }
}
