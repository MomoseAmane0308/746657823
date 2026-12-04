package com.vpnsentinel.app.data

enum class ScanMode(val title: String, val subtitle: String) {
    SELECTIVE(
        title = "Выборочная проверка",
        subtitle = "Лёгкий режим: проверка только активного приложения и свежих DNS/SNI-запросов"
    ),
    FULL(
        title = "Полная проверка",
        subtitle = "Глубокий аудит: все пакеты, права, эвристики проверки VPN и сокеты"
    )
}

enum class EventType(val label: String) {
    BLOCKED_DOMAIN_PROBE("Запрос к заблокированному домену"),
    IP_BLOCKED("IP заблокирован"),
    VPN_CHECK_DETECTED("Запрос статуса VPN"),
    BLACKLIST_ACTIVE("Активно приложение из ЧС"),
    FULL_AUDIT("Полный аудит")
}

enum class ThreatSeverity {
    INFO,
    WARNING,
    CRITICAL
}

data class SecurityEvent(
    val id: Long,
    val timestamp: Long,
    val packageName: String,
    val appName: String,
    val type: EventType,
    val severity: ThreatSeverity,
    val domain: String? = null,
    val ipAddress: String? = null,
    val details: String
)

data class RepeatedOffender(
    val packageName: String,
    val appName: String,
    val hitCount: Int,
    val lastDomain: String?,
    val lastIp: String?,
    val isBlacklisted: Boolean,
    val lastSeen: Long
)

data class AppRuleEntry(
    val pattern: String,
    val displayName: String,
    val note: String = "",
    val isBuiltIn: Boolean = false
)

data class BlockedIpEntry(
    val ip: String,
    val domain: String,
    val packageName: String,
    val appName: String,
    val blockedAt: Long
)

data class ActiveAppSnapshot(
    val packageName: String,
    val appName: String,
    val isBlacklisted: Boolean,
    val isWhitelisted: Boolean,
    val detectedAt: Long
)

data class MonitorState(
    val isVpnInspectorRunning: Boolean = false,
    val isUsageWatcherRunning: Boolean = false,
    val scanMode: ScanMode = ScanMode.SELECTIVE,
    val autoBlockIp: Boolean = true,
    val rootModeEnabled: Boolean = false,
    val alertThreshold: Int = 3,
    val currentForegroundApp: ActiveAppSnapshot? = null,
    val activeBlacklistedApps: List<ActiveAppSnapshot> = emptyList(),
    val mostSuspiciousActiveApp: RepeatedOffender? = null,
    val externalVpnDetected: Boolean = false
)
