package com.vpnsentinel.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpnsentinel.app.data.MonitorState
import com.vpnsentinel.app.data.RepeatedOffender
import com.vpnsentinel.app.data.ScanMode
import com.vpnsentinel.app.ui.theme.*

@Composable
fun DashboardScreen(
    state: MonitorState,
    offenders: List<RepeatedOffender>,
    blockedIpsCount: Int,
    onToggleVpnInspector: () -> Unit,
    onToggleUsageWatcher: () -> Unit,
    onSelectScanMode: (ScanMode) -> Unit,
    onRunFullAuditNow: () -> Unit,
    onToggleAutoBlock: (Boolean) -> Unit,
    onToggleRootMode: (Boolean) -> Unit,
    onAddToWhitelist: (String, String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "VPN SENTINEL",
                        color = CyanAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Text(
                        text = "Радар утечек и ЧС",
                        color = TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (state.isVpnInspectorRunning || state.isUsageWatcherRunning)
                                EmeraldSafe.copy(alpha = 0.16f)
                            else CrimsonAlert.copy(alpha = 0.16f)
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (state.isVpnInspectorRunning || state.isUsageWatcherRunning) "АКТИВЕН" else "ОСТАНОВЛЕН",
                        color = if (state.isVpnInspectorRunning || state.isUsageWatcherRunning) EmeraldSafe else CrimsonAlert,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Active Blacklist Alert Banner
        if (state.activeBlacklistedApps.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2B1117)),
                    border = BorderStroke(1.dp, CrimsonAlert),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = CrimsonAlert,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "РИСК ПОТЕРИ VPN-СЕРВЕРА",
                                color = CrimsonAlert,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "Сейчас активно: ${state.activeBlacklistedApps.joinToString { it.appName }}. Отключите или смените сервер!",
                                color = TextPrimary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        // External VPN info card
        if (state.externalVpnDetected) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0E252D)),
                    border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "Обнаружен ваш основной VPN. Используйте «Фоновый контроль ЧС», чтобы следить за Яндекс/ВК/MAX параллельно, не отключая сервер.",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Control buttons
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onToggleUsageWatcher,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isUsageWatcherRunning) CrimsonAlert else EmeraldSafe
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isUsageWatcherRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (state.isUsageWatcherRunning) "Стоп ЧС-радар" else "Старт ЧС-радар",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = onToggleVpnInspector,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isVpnInspectorRunning) CrimsonAlert else CyanAccent
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (state.isVpnInspectorRunning) "Стоп DNS/IP" else "Локальный VPN",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatChip("Заблок. IP", blockedIpsCount.toString(), CrimsonAlert)
                        StatChip("Повторов", offenders.count { it.hitCount >= 2 }.toString(), AmberWarn)
                        StatChip("Активно", state.currentForegroundApp?.appName?.take(12) ?: "—", CyanAccent)
                    }
                }
            }
        }

        // Scan Mode Card (Selective vs Full)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Режим проверки", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    ScanMode.values().forEach { mode ->
                        val selected = state.scanMode == mode
                        Surface(
                            onClick = { onSelectScanMode(mode) },
                            color = if (selected) CyanAccent.copy(alpha = 0.14f) else SlateSurface,
                            border = BorderStroke(1.dp, if (selected) CyanAccent else BorderSubtle),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selected, onClick = { onSelectScanMode(mode) })
                                Column(modifier = Modifier.padding(start = 6.dp)) {
                                    Text(mode.title, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(mode.subtitle, color = TextSecondary, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onRunFullAuditNow,
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, CyanAccent),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Запустить полную проверку сейчас", color = CyanAccent, fontSize = 12.sp)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Автоблокировка IP при ответе сайта", color = TextPrimary, fontSize = 13.sp)
                        Switch(checked = state.autoBlockIp, onCheckedChange = onToggleAutoBlock)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Root / iptables (для внешнего VPN)", color = TextPrimary, fontSize = 13.sp)
                        Switch(checked = state.rootModeEnabled, onCheckedChange = onToggleRootMode)
                    }
                }
            }
        }

        // Repeated suspicious activity summary shown upon entering the app
        item {
            Text(
                text = "Часто повторяющиеся подозрения",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (offenders.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardBg),
                    border = BorderStroke(1.dp, BorderSubtle),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "Повторяющихся подозрительных запросов пока не зафиксировано.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(offenders.take(15), key = { it.packageName }) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardBg),
                    border = BorderStroke(
                        1.dp,
                        if (item.isBlacklisted) CrimsonAlert else AmberWarn.copy(alpha = 0.6f)
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (item.isBlacklisted) CrimsonAlert else AmberWarn)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = item.appName,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Text(
                                text = "${item.hitCount}x",
                                color = if (item.isBlacklisted) CrimsonAlert else AmberWarn,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        Text(item.packageName, color = TextSecondary, fontSize = 11.sp)
                        item.lastDomain?.let {
                            Text("Последний домен: $it ${item.lastIp?.let { ip -> "($ip)" } ?: ""}", color = CyanAccent, fontSize = 12.sp)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { onAddToWhitelist(item.packageName, item.appName) }) {
                                Text("В белый список", color = EmeraldSafe, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, color: Color) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SlateSurface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(label, color = TextSecondary, fontSize = 10.sp)
    }
}
