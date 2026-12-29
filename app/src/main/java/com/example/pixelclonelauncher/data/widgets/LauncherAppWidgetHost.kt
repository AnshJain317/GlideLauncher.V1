package com.example.pixelclonelauncher.data.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context

/**
 * Custom [AppWidgetHost] for PixelCloneLauncher using a fixed unique host ID.
 */
class LauncherAppWidgetHost(
    context: Context
) : AppWidgetHost(context.applicationContext, APPWIDGET_HOST_ID) {

    override fun onCreateView(
        context: Context,
        appWidgetId: Int,
        appWidget: AppWidgetProviderInfo?
    ): AppWidgetHostView = LauncherAppWidgetHostView(context)

    companion object {
        const val APPWIDGET_HOST_ID = 0x50495845
    }
}
