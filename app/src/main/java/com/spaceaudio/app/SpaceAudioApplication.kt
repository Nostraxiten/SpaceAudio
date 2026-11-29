package com.spaceaudio.app

import android.app.Application
import android.util.Log
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import com.spaceaudio.app.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SpaceAudioApplication : Application() {

    lateinit var appContainer: AppContainer
        private set

    // Coroutine scope tied to the Application lifecycle
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)

        // Force ProfileManager to initialize immediately so AppThemeState.accentColor
        // is loaded from SharedPreferences before any screen renders.
        // Without this, the lazy val only triggers when ProfileScreen is opened,
        // leaving the app with the default color until then.
        appContainer.profileManager

        // Pre-warm Python + yt-dlp in the background so the first download is instant.
        // This runs on an IO thread and finishes well before the user taps "Download".
        warmUpPython()
    }

    /**
     * Start the Chaquopy Python runtime and load the yt-dlp extractor registry
     * while the user is still on the main library screen.
     * By the time they paste a URL and tap Download, Python is already hot.
     */
    private fun warmUpPython() {
        appScope.launch {
            try {
                if (!Python.isStarted()) {
                    Python.start(AndroidPlatform(applicationContext))
                }
                val result = Python.getInstance()
                    .getModule("youtube_downloader")
                    .callAttr("warmup")
                    .toString()
                Log.d("SpaceAudio", "Python warmup: $result")
            } catch (e: Exception) {
                // Non-fatal — the first download will just start Python cold instead
                Log.w("SpaceAudio", "Python warmup failed (non-fatal): ${e.message}")
            }
        }
    }
}
