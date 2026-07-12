package com.dcmdj.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class DJApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("dcmdj_engine")
        com.dcmdj.app.audio.AudioEngine.create()
        // Clear in-memory bitmap cache on start (resolution may have changed)
        com.dcmdj.app.ui.render.WaveformBitmapCache.evictAll()
    }
}
