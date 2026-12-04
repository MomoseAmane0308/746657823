package com.vpnsentinel.app

import android.Manifest
import android.app.AppOpsManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.vpnsentinel.app.data.SentinelRepository
import com.vpnsentinel.app.monitor.FullAuditScanner
import com.vpnsentinel.app.monitor.MonitorForegroundService
import com.vpnsentinel.app.monitor.RootFirewallHelper
import com.vpnsentinel.app.monitor.SentinelVpnService
import com.vpnsentinel.app.ui.screens.DashboardScreen
import com.vpnsentinel.app.ui.screens.ListsScreen
import com.vpnsentinel.app.ui.screens.LogsScreen
import com.vpnsentinel.app.ui.screens.WidgetsAndSetupScreen
import com.vpnsentinel.app.ui.theme.CyanAccent
import com.vpnsentinel.app.ui.theme.SlateSurface
import com.vpnsentinel.app.ui.theme.VpnSentinelTheme
import com.vpnsentinel.app.widget.BlacklistAlertWidgetProvider
import com.vpnsentinel.app.widget.SuspiciousActiveWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var repo: SentinelRepository

    private val vpnPrepareLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            startVpnInspector()
        } else {
            Toast.makeText(this, "Разрешение на локальный VPN не выдано", Toast.LENGTH_SHORT).show()
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        Toast.makeText(
            this,
            if (granted) "Уведомления включены" else "Уведомления отклонены",
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = SentinelRepository.getInstance(this)
        requestNotificationsIfNeeded()

        setContent {
            VpnSentinelTheme {
                val monitorState by repo.monitorState.collectAsState()
                val events by repo.events.collectAsState()
                val offenders by repo.repeatedOffenders.collectAsState()
                val whitelist by repo.whitelist.collectAsState()
                val blacklist by repo.blacklist.collectAsState()
                val blockedIps by repo.blockedIps.collectAsState()
                val blockedDomains by repo.blockedDomains.collectAsState()

                var currentTab by remember { mutableIntStateOf(0) }
                val scope = rememberCoroutineScope()

                Scaffold(
                    bottomBar = {
                        NavigationBar(containerColor = SlateSurface) {
                            NavigationBarItem(
                                selected = currentTab == 0,
                                onClick = { currentTab = 0 },
                                icon = { Icon(Icons.Default.Radar, contentDescription = null) },
                                label = { Text("Радар") },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = CyanAccent, selectedTextColor = CyanAccent)
                            )
                            NavigationBarItem(
                                selected = currentTab == 1,
                                onClick = { currentTab = 1 },
                                icon = { Icon(Icons.Default.List, contentDescription = null) },
                                label = { Text("Логи") },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = CyanAccent, selectedTextColor = CyanAccent)
                            )
                            NavigationBarItem(
                                selected = currentTab == 2,
                                onClick = { currentTab = 2 },
                                icon = { Icon(Icons.Default.Shield, contentDescription = null) },
                                label = { Text("Списки") },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = CyanAccent, selectedTextColor = CyanAccent)
                            )
                            NavigationBarItem(
                                selected = currentTab == 3,
                                onClick = { currentTab = 3 },
                                icon = { Icon(Icons.Default.Widgets, contentDescription = null) },
                                label = { Text("Виджеты") },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = CyanAccent, selectedTextColor = CyanAccent)
                            )
                        }
                    }
                ) { padding ->
                    Box(modifier = Modifier.padding(padding)) {
                        when (currentTab) {
                            0 -> DashboardScreen(
                                state = monitorState,
                                offenders = offenders,
                                blockedIpsCount = blockedIps.size,
                                onToggleVpnInspector = {
                                    if (monitorState.isVpnInspectorRunning) {
                                        stopService(Intent(this@MainActivity, SentinelVpnService::class.java).apply {
                                            action = SentinelVpnService.ACTION_STOP
                                        })
                                    } else {
                                        val prep = VpnService.prepare(this@MainActivity)
                                        if (prep != null) vpnPrepareLauncher.launch(prep) else startVpnInspector()
                                    }
                                },
                                onToggleUsageWatcher = {
                                    if (monitorState.isUsageWatcherRunning) {
                                        stopService(Intent(this@MainActivity, MonitorForegroundService::class.java).apply {
                                            action = MonitorForegroundService.ACTION_STOP
                                        })
                                    } else {
                                        if (!hasUsageStatsPermission()) {
                                            Toast.makeText(this@MainActivity, "Выдайте доступ к статистике использования", Toast.LENGTH_LONG).show()
                                            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                        } else {
                                            ContextCompat.startForegroundService(
                                                this@MainActivity,
                                                Intent(this@MainActivity, MonitorForegroundService::class.java)
                                            )
                                        }
                                    }
                                },
                                onSelectScanMode = { repo.setScanMode(it) },
                                onRunFullAuditNow = {
                                    scope.launch(Dispatchers.IO) {
                                        val count = FullAuditScanner.runFullAudit(this@MainActivity)
                                        launch(Dispatchers.Main) {
                                            Toast.makeText(
                                                this@MainActivity,
                                                "Полная проверка завершена: найдено $count записей",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                onToggleAutoBlock = { repo.setAutoBlockIp(it) },
                                onToggleRootMode = { enabled ->
                                    if (enabled) {
                                        scope.launch(Dispatchers.IO) {
                                            val ok = RootFirewallHelper.isRootAvailable()
                                            repo.setRootMode(ok)
                                            launch(Dispatchers.Main) {
                                                Toast.makeText(
                                                    this@MainActivity,
                                                    if (ok) "Root-доступ подтверждён" else "Root не найден",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    } else {
                                        repo.setRootMode(false)
                                    }
                                },
                                onAddToWhitelist = { pkg, name ->
                                    repo.addToWhitelist(pkg, name)
                                    Toast.makeText(this@MainActivity, "$name добавлен в белый список", Toast.LENGTH_SHORT).show()
                                }
                            )
                            1 -> LogsScreen(
                                events = events,
                                onClearLogs = { repo.clearLogs() },
                                onBlockIp = { ip, dom, pkg, app ->
                                    repo.blockIp(ip, dom, pkg, app)
                                    if (monitorState.rootModeEnabled) {
                                        scope.launch(Dispatchers.IO) { RootFirewallHelper.blockIpWithIptables(ip) }
                                    }
                                }
                            )
                            2 -> ListsScreen(
                                blacklist = blacklist,
                                whitelist = whitelist,
                                blockedIps = blockedIps,
                                blockedDomains = blockedDomains,
                                onAddBlacklist = { p, n -> repo.addToBlacklist(p, n) },
                                onRemoveBlacklist = { repo.removeFromBlacklist(it) },
                                onAddWhitelist = { p, n -> repo.addToWhitelist(p, n) },
                                onRemoveWhitelist = { repo.removeFromWhitelist(it) },
                                onUnblockIp = { ip ->
                                    repo.unblockIp(ip)
                                    if (monitorState.rootModeEnabled) {
                                        scope.launch(Dispatchers.IO) { RootFirewallHelper.unblockIpWithIptables(ip) }
                                    }
                                },
                                onAddDomain = { repo.addBlockedDomain(it) },
                                onRemoveDomain = { repo.removeBlockedDomain(it) }
                            )
                            3 -> WidgetsAndSetupScreen(
                                hasUsageStatsPermission = hasUsageStatsPermission(),
                                onOpenUsageAccessSettings = {
                                    startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                },
                                onRequestNotificationPermission = { requestNotificationsIfNeeded() },
                                onPinSuspiciousWidget = { pinWidget(SuspiciousActiveWidgetProvider::class.java) },
                                onPinBlacklistWidget = { pinWidget(BlacklistAlertWidgetProvider::class.java) }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun startVpnInspector() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, SentinelVpnService::class.java)
        )
    }

    private fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun hasUsageStatsPermission(): Boolean {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun pinWidget(providerClass: Class<*>) {
        val mgr = AppWidgetManager.getInstance(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && mgr.isRequestPinAppWidgetSupported) {
            val provider = ComponentName(this, providerClass)
            mgr.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(
                this,
                "Добавьте виджет вручную через долгое нажатие на рабочий стол",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
