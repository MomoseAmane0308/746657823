package com.vpnsentinel.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpnsentinel.app.data.AppRuleEntry
import com.vpnsentinel.app.data.BlockedIpEntry
import com.vpnsentinel.app.ui.theme.*

@Composable
fun ListsScreen(
    blacklist: List<AppRuleEntry>,
    whitelist: List<AppRuleEntry>,
    blockedIps: List<BlockedIpEntry>,
    blockedDomains: List<String>,
    onAddBlacklist: (String, String) -> Unit,
    onRemoveBlacklist: (String) -> Unit,
    onAddWhitelist: (String, String) -> Unit,
    onRemoveWhitelist: (String) -> Unit,
    onUnblockIp: (String) -> Unit,
    onAddDomain: (String) -> Unit,
    onRemoveDomain: (String) -> Unit
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    val tabs = listOf("Чёрный список", "Белый список", "Блок IP", "Домены")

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
            Text("Списки и правила", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (tabIndex != 2) {
                FilledTonalIconButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Добавить")
                }
            }
        }

        ScrollableTabRow(
            selectedTabIndex = tabIndex,
            containerColor = ObsidianBg,
            contentColor = CyanAccent,
            edgePadding = 0.dp
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = tabIndex == idx,
                    onClick = { tabIndex = idx },
                    text = { Text(title, fontSize = 12.sp) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        when (tabIndex) {
            0 -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2B1117)),
                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.padding(bottom = 10.dp)
                ) {
                    Text(
                        text = "Предупреждение: экосистема Яндекса, ВКонтакте и мессенджер MAX включены заранее. При их запуске виджет подсветит угрозу, а система отправит уведомление.",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                RuleList(blacklist, CrimsonAlert, onRemoveBlacklist)
            }
            1 -> RuleList(whitelist, EmeraldSafe, onRemoveWhitelist)
            2 -> BlockedIpList(blockedIps, onUnblockIp)
            3 -> DomainList(blockedDomains, onRemoveDomain)
        }
    }

    if (showAddDialog) {
        var inputValue by remember { mutableStateOf("") }
        var inputLabel by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = CardBg,
            title = {
                Text(
                    text = when (tabIndex) {
                        0 -> "Добавить в Чёрный список"
                        1 -> "Добавить в Белый список"
                        else -> "Добавить домен-ловушку"
                    },
                    color = TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = inputValue,
                        onValueChange = { inputValue = it },
                        label = {
                            Text(if (tabIndex == 3) "Домен (напр. youtube.com)" else "Имя пакета (напр. ru.yandex.*)")
                        },
                        singleLine = true
                    )
                    if (tabIndex != 3) {
                        OutlinedTextField(
                            value = inputLabel,
                            onValueChange = { inputLabel = it },
                            label = { Text("Название (напр. Мой VPN)") },
                            singleLine = true
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = inputValue.trim()
                    if (v.isNotEmpty()) {
                        when (tabIndex) {
                            0 -> onAddBlacklist(v, inputLabel.ifBlank { v })
                            1 -> onAddWhitelist(v, inputLabel.ifBlank { v })
                            3 -> onAddDomain(v)
                        }
                    }
                    showAddDialog = false
                }) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun RuleList(
    items: List<AppRuleEntry>,
    accent: Color,
    onRemove: (String) -> Unit
) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = { it.pattern }) { entry ->
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.displayName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(entry.pattern, color = accent, fontSize = 11.sp)
                        if (entry.note.isNotBlank()) {
                            Text(entry.note, color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                    IconButton(onClick = { onRemove(entry.pattern) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockedIpList(items: List<BlockedIpEntry>, onUnblock: (String) -> Unit) {
    if (items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Заблокированных IP пока нет", color = TextSecondary, fontSize = 14.sp)
        }
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(items, key = { it.ip }) { entry ->
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.ip, color = CrimsonAlert, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Домен: ${entry.domain} • ${entry.appName}", color = TextPrimary, fontSize = 12.sp)
                    }
                    TextButton(onClick = { onUnblock(entry.ip) }) {
                        Text("Снять", color = CyanAccent, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun DomainList(domains: List<String>, onRemove: (String) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(domains, key = { it }) { domain ->
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(domain, color = TextPrimary, fontSize = 14.sp)
                    IconButton(onClick = { onRemove(domain) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = TextSecondary)
                    }
                }
            }
        }
    }
}
