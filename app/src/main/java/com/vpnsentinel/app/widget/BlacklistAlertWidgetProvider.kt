package com.vpnsentinel.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.vpnsentinel.app.MainActivity
import com.vpnsentinel.app.R
import com.vpnsentinel.app.data.SentinelRepository

class BlacklistAlertWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WidgetUpdater.ACTION_REFRESH_WIDGETS) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(
                android.content.ComponentName(context, BlacklistAlertWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) updateWidgets(context, mgr, ids)
        }
    }

    companion object {
        fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val repo = SentinelRepository.getInstance(context)
            val activeBlacklisted = repo.monitorState.value.activeBlacklistedApps

            val openIntent = PendingIntent.getActivity(
                context, 201,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_blacklist_alert)

                if (activeBlacklisted.isNotEmpty()) {
                    views.setInt(
                        R.id.widget_blacklist_root,
                        "setBackgroundResource",
                        R.drawable.widget_bg_blacklist_alert
                    )
                    views.setTextViewText(R.id.tv_blacklist_status, "⚠️ РИСК ПОТЕРИ СЕРВЕРА")
                    views.setTextColor(R.id.tv_blacklist_status, Color.parseColor("#F87171"))

                    val names = activeBlacklisted.joinToString(", ") { it.appName }
                    views.setTextViewText(R.id.tv_blacklist_title, "Включено: $names")
                    views.setTextViewText(
                        R.id.tv_blacklist_apps,
                        "Рекомендуется отключить VPN или сменить сервер перед работой"
                    )
                    views.setTextViewText(
                        R.id.tv_blacklist_hint,
                        "Активных из ЧС: ${activeBlacklisted.size}"
                    )
                } else {
                    views.setInt(
                        R.id.widget_blacklist_root,
                        "setBackgroundResource",
                        R.drawable.widget_bg_blacklist_safe
                    )
                    views.setTextViewText(R.id.tv_blacklist_status, "СЕРВЕР В БЕЗОПАСНОСТИ")
                    views.setTextColor(R.id.tv_blacklist_status, Color.parseColor("#34D399"))
                    views.setTextViewText(R.id.tv_blacklist_title, "Активные из ЧС: нет")
                    views.setTextViewText(
                        R.id.tv_blacklist_apps,
                        "Под контролем: Яндекс, ВКонтакте, MAX"
                    )
                    views.setTextViewText(R.id.tv_blacklist_hint, "Угроз серверу не обнаружено")
                }

                views.setOnClickPendingIntent(R.id.widget_blacklist_root, openIntent)
                views.setOnClickPendingIntent(R.id.btn_blacklist_open, openIntent)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
