package com.vpnsentinel.app.monitor

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import com.vpnsentinel.app.data.EventType
import com.vpnsentinel.app.data.SentinelRepository
import com.vpnsentinel.app.data.ThreatSeverity

object FullAuditScanner {

    fun runFullAudit(context: Context): Int {
        val repo = SentinelRepository.getInstance(context)
        val pm = context.packageManager
        val packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        var findings = 0

        for (pkgInfo in packages) {
            val appInfo = pkgInfo.applicationInfo ?: continue
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val pkgName = pkgInfo.packageName
            if (pkgName == context.packageName || repo.isWhitelisted(pkgName)) continue

            val appName = pm.getApplicationLabel(appInfo).toString()
            val perms = pkgInfo.requestedPermissions?.toSet() ?: emptySet()
            val hasNetState = perms.contains(Manifest.permission.ACCESS_NETWORK_STATE)
            val hasQueryAll = perms.contains("android.permission.QUERY_ALL_PACKAGES")
            val isBlacklisted = repo.isBlacklisted(pkgName)

            if (isBlacklisted) {
                findings++
                repo.logEvent(
                    packageName = pkgName,
                    appName = appName,
                    type = EventType.FULL_AUDIT,
                    severity = ThreatSeverity.CRITICAL,
                    details = "Полная проверка: приложение в чёрном списке (риск проверки VPN / утечки сервера)"
                )
            } else if (!isSystem && hasNetState && hasQueryAll) {
                findings++
                repo.logEvent(
                    packageName = pkgName,
                    appName = appName,
                    type = EventType.VPN_CHECK_DETECTED,
                    severity = ThreatSeverity.WARNING,
                    details = "Полная проверка: есть права ACCESS_NETWORK_STATE + QUERY_ALL_PACKAGES (может проверять статус VPN и список VPN-клиентов)"
                )
            }
        }

        if (repo.monitorState.value.rootModeEnabled) {
            val rootSignals = RootFirewallHelper.inspectVpnCheckSignals()
            if (rootSignals.isNotEmpty()) {
                findings += rootSignals.size
                repo.logEvent(
                    packageName = "android.os",
                    appName = "Система / Logcat",
                    type = EventType.VPN_CHECK_DETECTED,
                    severity = ThreatSeverity.INFO,
                    details = "Root-аудит: найдено ${rootSignals.size} системных обращений к TRANSPORT_VPN / ConnectivityService"
                )
            }
        }

        return findings
    }
}
