package com.dcmdj.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import com.dcmdj.app.ui.theme.DCMDJTheme
import com.dcmdj.app.ui.screen.DJMainScreen
import com.dcmdj.app.ui.viewmodel.DJViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        // After user responds to permission dialog, refresh library
        val granted = results.values.any { it }
        if (granted) {
            // Trigger library reload with real tracks
            ViewModelProvider(this)[DJViewModel::class.java].refreshLibrary()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Install splash screen BEFORE super.onCreate / setContent
        installSplashScreen()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()

        // Request audio permissions on startup
        requestAudioPermissions()

        setContent {
            DCMDJTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    DJMainScreen()
                }
            }
        }
    }

    private fun requestAudioPermissions() {
        val permissions = buildList {
            // Audio recording (for Oboe stream)
            add(Manifest.permission.RECORD_AUDIO)
            // Storage read
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_AUDIO)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        permissionLauncher.launch(permissions.toTypedArray())
    }
}
