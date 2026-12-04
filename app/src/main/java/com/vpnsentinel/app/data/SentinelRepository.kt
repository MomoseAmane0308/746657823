package com.vpnsentinel.app.data

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class SentinelRepository private constructor(private val context: Context) {

    private val prefs = context.getSharedPreferences("vpn_sentinel_prefs", Context.MODE_PRIVATE)
    private val lock = Any()

    private val _monitorState = MutableStateFlow(loadInitialMonitorState())
    val monitorState: StateFlow<MonitorState> = _monitorState.asStateFlow()

    private val _events = MutableStateFlow<List<SecurityEvent>>(loadEvents())
    val events: StateFlow<List<SecurityEvent>> = _events.asStateFlow()

    private val _whitelist = MutableStateFlow<List<AppRuleEntry>>(loadList(KEY_WHITELIST, defaultWhitelist()))
    val whitelist: StateFlow<List<AppRuleEntry>> = _whitelist.asStateFlow()

    private val _blacklist = MutableStateFlow<List<AppRuleEntry>>(loadList(KEY_BLACKLIST, defaultBlacklist()))
    val blacklist: StateFlow<List<AppRuleEntry>> = _blacklist.asStateFlow()

    private val _blockedDomains = MutableStateFlow<List<String>>(loadStringList(KEY_DOMAINS, defaultBlockedDomains()))
    val blockedDomains: StateFlow<List<String>> = _blockedDomains.asStateFlow()

    private val _blockedIps = MutableStateFlow<List<BlockedIpEntry>>(loadBlockedIps())
    val blockedIps: StateFlow<List<BlockedIpEntry>> = _blockedIps.asStateFlow()

    private val _repeatedOffenders = MutableStateFlow<List<RepeatedOffender>>(emptyList())
    val repeatedOffenders: StateFlow<List<RepeatedOffender>> = _repeatedOffenders.asStateFlow()

    private val hitCounter = ConcurrentHashMap<String, Int>()
    private val lastNotificationTime = ConcurrentHashMap<String, Long>()

    init {
        recomputeOffenders()
    }

    fun isWhitelisted(packageName: String): Boolean =
        _whitelist.value.any { matchesPattern(packageName, it.pattern) }

    fun isBlacklisted(packageName: String): Boolean =
        _blacklist.value.any { matchesPattern(packageName, it.pattern) }

    fun getBlacklistEntry(packageName: String): AppRuleEntry? =
        _blacklist.value.firstOrNull { matchesPattern(packageName, it.pattern) }

    fun isBlockedDomain(host: String): Boolean {
        val clean = host.trim().lowercase().trimEnd('.')
        if (clean.isEmpty()) return false
        return _blockedDomains.value.any { domain ->
            clean == domain || clean.endsWith(".$domain")
        }
    }

    fun isIpBlocked(ip: String): Boolean =
        _blockedIps.value.any { it.ip == ip }

    fun setScanMode(mode: ScanMode) {
        prefs.edit().putString(KEY_SCAN_MODE, mode.name).apply()
        _monitorState.update { it.copy(scanMode = mode) }
    }

    fun setAutoBlockIp(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_BLOCK, enabled).apply()
        _monitorState.update { it.copy(autoBlockIp = enabled) }
    }

    fun setRootMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ROOT_MODE, enabled).apply()
        _monitorState.update { it.copy(rootModeEnabled = enabled) }
    }

    fun setVpnInspectorRunning(running: Boolean) {
        _monitorState.update { it.copy(isVpnInspectorRunning = running) }
    }

    fun setUsageWatcherRunning(running: Boolean) {
        _monitorState.update { it.copy(isUsageWatcherRunning = running) }
    }

    fun setExternalVpnDetected(detected: Boolean) {
        _monitorState.update { it.copy(externalVpnDetected = detected) }
    }

    fun updateActiveApps(
        foreground: ActiveAppSnapshot?,
        activeBlacklisted: List<ActiveAppSnapshot>
    ) {
        _monitorState.update {
            it.copy(
                currentForegroundApp = foreground,
                activeBlacklistedApps = activeBlacklisted
            )
        }
    }

    fun recordHitAndCheckThreshold(packageName: String): Int {
        val count = (hitCounter[packageName] ?: 0) + 1
        hitCounter[packageName] = count
        return count
    }

    fun shouldNotifyNow(key: String, cooldownMs: Long = 45_000L): Boolean {
        val now = System.currentTimeMillis()
        val last = lastNotificationTime[key] ?: 0L
        return if (now - last >= cooldownMs) {
            lastNotificationTime[key] = now
            true
        } else {
            false
        }
    }

    fun logEvent(
        packageName: String,
        appName: String,
        type: EventType,
        severity: ThreatSeverity,
        domain: String? = null,
        ipAddress: String? = null,
        details: String
    ) {
        synchronized(lock) {
            val event = SecurityEvent(
                id = System.nanoTime(),
                timestamp = System.currentTimeMillis(),
                packageName = packageName,
                appName = appName,
                type = type,
                severity = severity,
                domain = domain,
                ipAddress = ipAddress,
                details = details
            )
            val updated = (listOf(event) + _events.value).take(MAX_LOG_SIZE)
            _events.value = updated
            saveEvents(updated)
            recomputeOffenders()
        }
    }

    fun blockIp(ip: String, domain: String, packageName: String, appName: String): Boolean {
        if (ip.isBlank() || ip.startsWith("10.") || ip.startsWith("127.")) return false
        synchronized(lock) {
            if (_blockedIps.value.any { it.ip == ip }) return false
            val entry = BlockedIpEntry(
                ip = ip,
                domain = domain,
                packageName = packageName,
                appName = appName,
                blockedAt = System.currentTimeMillis()
            )
            val updated = (listOf(entry) + _blockedIps.value).take(MAX_BLOCKED_IPS)
            _blockedIps.value = updated
            saveBlockedIps(updated)
            return true
        }
    }

    fun unblockIp(ip: String) {
        synchronized(lock) {
            val updated = _blockedIps.value.filterNot { it.ip == ip }
            _blockedIps.value = updated
            saveBlockedIps(updated)
        }
    }

    fun addToWhitelist(pattern: String, displayName: String, note: String = "Добавлено пользователем") {
        val clean = pattern.trim()
        if (clean.isEmpty()) return
        synchronized(lock) {
            if (_whitelist.value.none { it.pattern.equals(clean, ignoreCase = true) }) {
                val updated = _whitelist.value + AppRuleEntry(clean, displayName, note, isBuiltIn = false)
                _whitelist.value = updated
                saveList(KEY_WHITELIST, updated)
            }
        }
    }

    fun removeFromWhitelist(pattern: String) {
        synchronized(lock) {
            val updated = _whitelist.value.filterNot { it.pattern == pattern }
            _whitelist.value = updated
            saveList(KEY_WHITELIST, updated)
        }
    }

    fun addToBlacklist(pattern: String, displayName: String, note: String = "Риск компрометации VPN-сервера") {
        val clean = pattern.trim()
        if (clean.isEmpty()) return
        synchronized(lock) {
            if (_blacklist.value.none { it.pattern.equals(clean, ignoreCase = true) }) {
                val updated = _blacklist.value + AppRuleEntry(clean, displayName, note, isBuiltIn = false)
                _blacklist.value = updated
                saveList(KEY_BLACKLIST, updated)
            }
        }
    }

    fun removeFromBlacklist(pattern: String) {
        synchronized(lock) {
            val updated = _blacklist.value.filterNot { it.pattern == pattern }
            _blacklist.value = updated
            saveList(KEY_BLACKLIST, updated)
        }
    }

    fun addBlockedDomain(domain: String) {
        val clean = domain.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore("/")
        if (clean.isEmpty()) return
        synchronized(lock) {
            if (_blockedDomains.value.none { it == clean }) {
                val updated = _blockedDomains.value + clean
                _blockedDomains.value = updated
                saveStringList(KEY_DOMAINS, updated)
            }
        }
    }

    fun removeBlockedDomain(domain: String) {
        synchronized(lock) {
            val updated = _blockedDomains.value.filterNot { it == domain }
            _blockedDomains.value = updated
            saveStringList(KEY_DOMAINS, updated)
        }
    }

    fun clearLogs() {
        synchronized(lock) {
            _events.value = emptyList()
            hitCounter.clear()
            saveEvents(emptyList())
            recomputeOffenders()
        }
    }

    fun resolveAppName(packageName: String): String {
        return try {
            val pm = context.packageManager
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private fun recomputeOffenders() {
        val grouped = _events.value
            .filter { it.type != EventType.FULL_AUDIT && !isWhitelisted(it.packageName) }
            .groupBy { it.packageName }

        val offenders = grouped.map { (pkg, list) ->
            val latest = list.maxByOrNull { it.timestamp }
            RepeatedOffender(
                packageName = pkg,
                appName = latest?.appName ?: pkg,
                hitCount = list.size,
                lastDomain = list.firstNotNullOfOrNull { it.domain },
                lastIp = list.firstNotNullOfOrNull { it.ipAddress },
                isBlacklisted = isBlacklisted(pkg),
                lastSeen = latest?.timestamp ?: 0L
            )
        }.sortedWith(
            compareByDescending<RepeatedOffender> { it.isBlacklisted }
                .thenByDescending { it.hitCount }
                .thenByDescending { it.lastSeen }
        )

        _repeatedOffenders.value = offenders
        _monitorState.update { state ->
            val activePkg = state.currentForegroundApp?.packageName
            val activeSuspicious = offenders.firstOrNull { it.packageName == activePkg && it.hitCount >= 2 }
                ?: offenders.firstOrNull { it.hitCount >= 2 || it.isBlacklisted }
            state.copy(mostSuspiciousActiveApp = activeSuspicious)
        }
    }

    private fun matchesPattern(packageName: String, pattern: String): Boolean {
        return if (pattern.endsWith("*")) {
            packageName.startsWith(pattern.dropLast(1), ignoreCase = true)
        } else {
            packageName.equals(pattern, ignoreCase = true)
        }
    }

    private fun loadInitialMonitorState(): MonitorState {
        val modeName = prefs.getString(KEY_SCAN_MODE, ScanMode.SELECTIVE.name) ?: ScanMode.SELECTIVE.name
        val mode = runCatching { ScanMode.valueOf(modeName) }.getOrDefault(ScanMode.SELECTIVE)
        return MonitorState(
            scanMode = mode,
            autoBlockIp = prefs.getBoolean(KEY_AUTO_BLOCK, true),
            rootModeEnabled = prefs.getBoolean(KEY_ROOT_MODE, false)
        )
    }

    private fun saveEvents(list: List<SecurityEvent>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("ts", e.timestamp)
                put("pkg", e.packageName)
                put("app", e.appName)
                put("type", e.type.name)
                put("sev", e.severity.name)
                put("dom", e.domain ?: "")
                put("ip", e.ipAddress ?: "")
                put("det", e.details)
            })
        }
        prefs.edit().putString(KEY_EVENTS, arr.toString()).apply()
    }

    private fun loadEvents(): List<SecurityEvent> {
        val raw = prefs.getString(KEY_EVENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SecurityEvent(
                    id = o.getLong("id"),
                    timestamp = o.getLong("ts"),
                    packageName = o.getString("pkg"),
                    appName = o.getString("app"),
                    type = EventType.valueOf(o.getString("type")),
                    severity = ThreatSeverity.valueOf(o.getString("sev")),
                    domain = o.optString("dom").ifEmpty { null },
                    ipAddress = o.optString("ip").ifEmpty { null },
                    details = o.getString("det")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveList(key: String, list: List<AppRuleEntry>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("p", item.pattern)
                put("n", item.displayName)
                put("note", item.note)
                put("b", item.isBuiltIn)
            })
        }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    private fun loadList(key: String, defaults: List<AppRuleEntry>): List<AppRuleEntry> {
        val raw = prefs.getString(key, null) ?: return defaults
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                AppRuleEntry(
                    pattern = o.getString("p"),
                    displayName = o.getString("n"),
                    note = o.optString("note", ""),
                    isBuiltIn = o.optBoolean("b", false)
                )
            }
        }.getOrDefault(defaults)
    }

    private fun saveStringList(key: String, list: List<String>) {
        val arr = JSONArray(list)
        prefs.edit().putString(key, arr.toString()).apply()
    }

    private fun loadStringList(key: String, defaults: List<String>): List<String> {
        val raw = prefs.getString(key, null) ?: return defaults
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i -> arr.getString(i) }
        }.getOrDefault(defaults)
    }

    private fun saveBlockedIps(list: List<BlockedIpEntry>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("ip", item.ip)
                put("dom", item.domain)
                put("pkg", item.packageName)
                put("app", item.appName)
                put("at", item.blockedAt)
            })
        }
        prefs.edit().putString(KEY_BLOCKED_IPS, arr.toString()).apply()
    }

    private fun loadBlockedIps(): List<BlockedIpEntry> {
        val raw = prefs.getString(KEY_BLOCKED_IPS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                BlockedIpEntry(
                    ip = o.getString("ip"),
                    domain = o.getString("dom"),
                    packageName = o.getString("pkg"),
                    appName = o.getString("app"),
                    blockedAt = o.getLong("at")
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val MAX_LOG_SIZE = 500
        private const val MAX_BLOCKED_IPS = 250
        private const val KEY_SCAN_MODE = "scan_mode"
        private const val KEY_AUTO_BLOCK = "auto_block_ip"
        private const val KEY_ROOT_MODE = "root_mode"
        private const val KEY_EVENTS = "events_ring_buffer"
        private const val KEY_WHITELIST = "whitelist_rules"
        private const val KEY_BLACKLIST = "blacklist_rules"
        private const val KEY_DOMAINS = "blocked_domains"
        private const val KEY_BLOCKED_IPS = "blocked_ips"

        @Volatile
        private var INSTANCE: SentinelRepository? = null

        fun getInstance(context: Context): SentinelRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SentinelRepository(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun defaultBlacklist(): List<AppRuleEntry> = listOf(
            AppRuleEntry("ru.yandex.*", "Экосистема Яндекс", "Высокий риск: поиск, такси, карты, музыка, маркет", true),
            AppRuleEntry("com.yandex.*", "Экосистема Яндекс (com)", "Браузер, лаунчер и сервисы Яндекса", true),
            AppRuleEntry("com.vkontakte.android", "ВКонтакте", "Основной клиент ВК — возможен сбор сетевых метаданных", true),
            AppRuleEntry("com.vk.*", "Экосистема ВКонтакте", "VK Мессенджер, Клипы, Видео, Звонки", true),
            AppRuleEntry("ru.oneme.app", "Мессенджер MAX", "КРИТИЧНО: немедленное уведомление и подсветка на виджете", true),
            AppRuleEntry("ru.vk.max", "Мессенджер MAX (VK)", "КРИТИЧНО: немедленное уведомление и подсветка на виджете", true),
            AppRuleEntry("com.max.*", "Мессенджер MAX (alt)", "КРИТИЧНО: немедленное уведомление и подсветка на виджете", true)
        )

        fun defaultWhitelist(): List<AppRuleEntry> = listOf(
            AppRuleEntry("org.amnezia.vpn", "AmneziaVPN", "VPN-клиент (стучится к своему серверу)", true),
            AppRuleEntry("com.wireguard.android", "WireGuard", "VPN-клиент", true),
            AppRuleEntry("com.v2ray.ang", "v2rayNG", "VPN/Proxy-клиент", true),
            AppRuleEntry("moe.nb4a", "NekoBox", "VPN/Proxy-клиент", true),
            AppRuleEntry("io.nekohasekai.sfa", "sing-box", "VPN/Proxy-клиент", true),
            AppRuleEntry("com.github.kr328.clash", "Clash for Android", "VPN/Proxy-клиент", true),
            AppRuleEntry("de.blinkt.openvpn", "OpenVPN for Android", "VPN-клиент", true),
            AppRuleEntry("net.openvpn.openvpn", "OpenVPN Connect", "VPN-клиент", true),
            AppRuleEntry("com.protonvpn.android", "Proton VPN", "VPN-клиент", true),
            AppRuleEntry("com.mullvad.mullvadvpn", "Mullvad VPN", "VPN-клиент", true),
            AppRuleEntry("com.adguard.vpn", "AdGuard VPN", "VPN-клиент", true),
            AppRuleEntry("com.vpnsentinel.app", "VPN Sentinel", "Собственный процесс мониторинга", true)
        )

        fun defaultBlockedDomains(): List<String> = listOf(
            "youtube.com",
            "youtu.be",
            "googlevideo.com",
            "ytimg.com",
            "instagram.com",
            "cdninstagram.com",
            "facebook.com",
            "fbcdn.net",
            "x.com",
            "twitter.com",
            "discord.com",
            "discordapp.com",
            "linkedin.com",
            "meduza.io",
            "bbc.com",
            "dw.com",
            "rutracker.org"
        )
    }
}
