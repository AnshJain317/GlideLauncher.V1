package com.example.pixelclonelauncher

import android.app.Application

class PixelCloneLauncherApp : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        appContainer.iconCache.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_CRITICAL) {
            com.example.pixelclonelauncher.ui.theme.ThemedIconRenderer.clear()
        }
    }
}
