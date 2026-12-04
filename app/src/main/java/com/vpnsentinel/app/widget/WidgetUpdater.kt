package com.vpnsentinel.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

object WidgetUpdater {
    const val ACTION_REFRESH_WIDGETS = "com.vpnsentinel.app.ACTION_REFRESH_WIDGETS"

    fun refreshAll(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context)

        val suspiciousIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, SuspiciousActiveWidgetProvider::class.java)
        )
        if (suspiciousIds.isNotEmpty()) {
            SuspiciousActiveWidgetProvider.updateWidgets(context, appWidgetManager, suspiciousIds)
        }

        val blacklistIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, BlacklistAlertWidgetProvider::class.java)
        )
        if (blacklistIds.isNotEmpty()) {
            BlacklistAlertWidgetProvider.updateWidgets(context, appWidgetManager, blacklistIds)
        }

        context.sendBroadcast(Intent(ACTION_REFRESH_WIDGETS).setPackage(context.packageName))
    }
}
