package com.spaceaudio.app

import android.app.Application
import com.spaceaudio.app.di.AppContainer

class SpaceAudioApplication : Application() {

    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
        // Force ProfileManager to initialize immediately so AppThemeState.accentColor
        // is loaded from SharedPreferences before any screen renders.
        // Without this, the lazy val only triggers when ProfileScreen is opened,
        // leaving the app with the default color until then.
        appContainer.profileManager
    }
}
