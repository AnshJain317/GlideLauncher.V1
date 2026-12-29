package com.example.pixelclonelauncher

import android.app.Application

class PixelCloneLauncherApp : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) {
            appContainer.iconCache.clear()
            com.example.pixelclonelauncher.ui.theme.ThemedIconRenderer.clear()
        }
    }
}
