package com.vpnsentinel.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.vpnsentinel.app.MainActivity
import com.vpnsentinel.app.R
import com.vpnsentinel.app.data.SentinelRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SuspiciousActiveWidgetProvider : AppWidgetProvider() {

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
                android.content.ComponentName(context, SuspiciousActiveWidgetProvider::class.java)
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
            val state = repo.monitorState.value
            val suspect = state.mostSuspiciousActiveApp
            val blockedCount = repo.blockedIps.value.size
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

            val openIntent = PendingIntent.getActivity(
                context, 101,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val refreshIntent = PendingIntent.getBroadcast(
                context, 102,
                Intent(WidgetUpdater.ACTION_REFRESH_WIDGETS).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_suspicious_active)
                views.setTextViewText(R.id.tv_suspicious_time, timeStr)
                views.setTextViewText(R.id.tv_suspicious_hits, "Заблокировано IP: $blockedCount")

                if (suspect != null) {
                    val badge = if (suspect.isBlacklisted) "ТРЕВОГА • ЧС" else "ПОДОЗРИТЕЛЬНО • ${suspect.hitCount}x"
                    views.setTextViewText(R.id.tv_suspicious_badge, badge)
                    views.setTextViewText(R.id.tv_suspicious_app, suspect.appName)
                    val domainPart = suspect.lastDomain?.let { "Домен: $it" } ?: suspect.packageName
                    val ipPart = suspect.lastIp?.let { " • IP: $it" } ?: ""
                    views.setTextViewText(R.id.tv_suspicious_detail, "$domainPart$ipPart")
                } else {
                    val fg = state.currentForegroundApp?.appName ?: "Ожидание активности"
                    views.setTextViewText(R.id.tv_suspicious_badge, "RADAR • ЧИСТО")
                    views.setTextViewText(R.id.tv_suspicious_app, "Подозрительных нет")
                    views.setTextViewText(R.id.tv_suspicious_detail, "Сейчас активно: $fg")
                }

                views.setOnClickPendingIntent(R.id.widget_suspicious_root, openIntent)
                views.setOnClickPendingIntent(R.id.btn_suspicious_refresh, refreshIntent)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
