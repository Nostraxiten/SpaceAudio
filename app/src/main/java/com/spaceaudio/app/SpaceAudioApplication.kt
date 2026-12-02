package com.spaceaudio.app

import android.app.Application
import com.spaceaudio.app.core.PythonRuntime
import com.spaceaudio.app.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SpaceAudioApplication : Application() {

    lateinit var appContainer: AppContainer
        private set

    // Coroutine scope tied to the Application lifecycle
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)

        // Force ProfileManager to initialize immediately so AppThemeState.accentColor
        // is loaded from SharedPreferences before any screen renders.
        // Without this, the lazy val only triggers when ProfileScreen is opened,
        // leaving the app with the default color until then.
        appContainer.profileManager

        // Pre-warm Python + yt-dlp so the first download is instant.
        // PythonRuntime.warmUp() starts Python on the Main thread (Chaquopy requirement)
        // then loads yt-dlp extractors on an IO thread — all invisible to the user.
        appScope.launch {
            appContainer.youtubeClientsConfigRepository.refresh()
            appContainer.updateManager.maybeCheckOnOpen()
            PythonRuntime.warmUp(applicationContext)
        }
    }
}
