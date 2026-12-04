package com.vpnsentinel.app.monitor

import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.IBinder
import com.vpnsentinel.app.data.ActiveAppSnapshot
import com.vpnsentinel.app.data.EventType
import com.vpnsentinel.app.data.ScanMode
import com.vpnsentinel.app.data.SentinelRepository
import com.vpnsentinel.app.data.ThreatSeverity
import com.vpnsentinel.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MonitorForegroundService : Service() {

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var watchJob: Job? = null
    private lateinit var repo: SentinelRepository

    override fun onCreate() {
        super.onCreate()
        repo = SentinelRepository.getInstance(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(
            NotificationHelper.SERVICE_NOTIFICATION_ID,
            NotificationHelper.buildServiceNotification(
                this,
                "VPN Sentinel активен",
                "Отслеживание чёрного списка и подозрительных приложений"
            )
        )
        repo.setUsageWatcherRunning(true)

        if (watchJob == null) {
            watchJob = scope.launch {
                var cycleCount = 0
                while (isActive) {
                    val mode = repo.monitorState.value.scanMode
                    checkExternalVpn()
                    inspectRecentUsage()

                    if (mode == ScanMode.FULL && cycleCount % 10 == 0) {
                        FullAuditScanner.runFullAudit(applicationContext)
                    }

                    cycleCount++
                    WidgetUpdater.refreshAll(applicationContext)
                    delay(if (mode == ScanMode.FULL) 4_000L else 6_000L)
                }
            }
        }

        return START_STICKY
    }

    private fun checkExternalVpn() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNet = cm.activeNetwork
        val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null
        val hasVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        repo.setExternalVpnDetected(hasVpn && !repo.monitorState.value.isVpnInspectorRunning)
    }

    private fun inspectRecentUsage() {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val now = System.currentTimeMillis()
        // Check last 2 minutes for active/recently foregrounded apps
        val events = usm.queryEvents(now - 120_000L, now)
        val event = UsageEvents.Event()

        var lastForegroundPkg: String? = null
        var lastForegroundTime = 0L
        val recentActiveMap = LinkedHashMap<String, Long>()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                recentActiveMap[event.packageName] = event.timeStamp
                if (event.timeStamp >= lastForegroundTime) {
                    lastForegroundTime = event.timeStamp
                    lastForegroundPkg = event.packageName
                }
            }
        }

        val fgSnapshot = lastForegroundPkg?.let { pkg ->
            ActiveAppSnapshot(
                packageName = pkg,
                appName = repo.resolveAppName(pkg),
                isBlacklisted = repo.isBlacklisted(pkg),
                isWhitelisted = repo.isWhitelisted(pkg),
                detectedAt = lastForegroundTime
            )
        }

        val activeBlacklisted = recentActiveMap.entries
            .filter { repo.isBlacklisted(it.key) }
            .sortedByDescending { it.value }
            .map { (pkg, ts) ->
                ActiveAppSnapshot(
                    packageName = pkg,
                    appName = repo.resolveAppName(pkg),
                    isBlacklisted = true,
                    isWhitelisted = false,
                    detectedAt = ts
                )
            }

        repo.updateActiveApps(fgSnapshot, activeBlacklisted)

        // Immediate alert if MAX or any Blacklisted app is active right now
        for (bl in activeBlacklisted) {
            val isMax = bl.packageName.contains("max", ignoreCase = true) ||
                bl.packageName.contains("oneme", ignoreCase = true)
            val cooldown = if (isMax) 30_000L else 90_000L
            if (repo.shouldNotifyNow("bl_${bl.packageName}", cooldown)) {
                val ruleNote = repo.getBlacklistEntry(bl.packageName)?.note ?: "В чёрном списке"
                repo.logEvent(
                    packageName = bl.packageName,
                    appName = bl.appName,
                    type = EventType.BLACKLIST_ACTIVE,
                    severity = ThreatSeverity.CRITICAL,
                    details = "Запущено приложение из чёрного списка ($ruleNote). Не потеряйте VPN-сервер!"
                )
                NotificationHelper.sendThreatAlert(
                    context = applicationContext,
                    notificationId = bl.packageName.hashCode(),
                    title = if (isMax) "⚠️ MAX активен! Риск для VPN" else "⚠️ Чёрный список: ${bl.appName}",
                    body = "${bl.appName} (${bl.packageName}) активно сейчас. Отключите или смените сервер, чтобы не скомпрометировать его."
                )
            }
        }
    }

    override fun onDestroy() {
        watchJob?.cancel()
        scope.cancel()
        repo.setUsageWatcherRunning(false)
        WidgetUpdater.refreshAll(applicationContext)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.vpnsentinel.app.STOP_WATCHER"
    }
}
