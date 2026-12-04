package com.vpnsentinel.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpnsentinel.app.data.EventType
import com.vpnsentinel.app.data.SecurityEvent
import com.vpnsentinel.app.data.ThreatSeverity
import com.vpnsentinel.app.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(
    events: List<SecurityEvent>,
    onClearLogs: () -> Unit,
    onBlockIp: (String, String, String, String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf<EventType?>(null) }
    val filtered = remember(events, selectedFilter) {
        if (selectedFilter == null) events else events.filter { it.type == selectedFilter }
    }
    val sdf = remember { SimpleDateFormat("HH:mm:ss dd.MM", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Лёгкий лог событий", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = onClearLogs) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "Очистить", tint = TextSecondary)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedFilter == null,
                onClick = { selectedFilter = null },
                label = { Text("Все (${events.size})", fontSize = 11.sp) }
            )
            EventType.values().forEach { type ->
                FilterChip(
                    selected = selectedFilter == type,
                    onClick = { selectedFilter = if (selectedFilter == type) null else type },
                    label = { Text(type.label, fontSize = 11.sp) }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Записей нет", color = TextSecondary, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filtered, key = { it.id }) { event ->
                    val borderColor = when (event.severity) {
                        ThreatSeverity.CRITICAL -> CrimsonAlert
                        ThreatSeverity.WARNING -> AmberWarn
                        ThreatSeverity.INFO -> BorderSubtle
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardBg),
                        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = event.appName,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = sdf.format(Date(event.timestamp)),
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Text(event.type.label, color = borderColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(event.details, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                            if (event.ipAddress != null && event.type != EventType.IP_BLOCKED) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = {
                                        onBlockIp(
                                            event.ipAddress,
                                            event.domain ?: "unknown",
                                            event.packageName,
                                            event.appName
                                        )
                                    }) {
                                        Text("Заблокировать ${event.ipAddress}", color = CrimsonAlert, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
