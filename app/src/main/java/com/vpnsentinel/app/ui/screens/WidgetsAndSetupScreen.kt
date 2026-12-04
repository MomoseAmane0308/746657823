package com.vpnsentinel.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vpnsentinel.app.ui.theme.*

@Composable
fun WidgetsAndSetupScreen(
    hasUsageStatsPermission: Boolean,
    onOpenUsageAccessSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onPinSuspiciousWidget: () -> Unit,
    onPinBlacklistWidget: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Виджеты и разрешения", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardBg),
                border = BorderStroke(1.dp, if (hasUsageStatsPermission) EmeraldSafe else AmberWarn),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "1. Доступ к статистике использования",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = if (hasUsageStatsPermission)
                            "Выдано: приложение видит активные программы из Чёрного списка (Яндекс, ВК, MAX) даже поверх внешнего VPN."
                        else
                            "Требуется для определения, какое приложение сейчас активно на экране.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Button(
                        onClick = onOpenUsageAccessSettings,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (hasUsageStatsPermission) SlateSurface else AmberWarn
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (hasUsageStatsPermission) "Открыть настройки доступа" else "Выдать доступ UsageStats",
                            color = if (hasUsageStatsPermission) TextPrimary else Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    OutlinedButton(
                        onClick = onRequestNotificationPermission,
                        border = BorderStroke(1.dp, CyanAccent),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Проверить разрешение на уведомления", color = CyanAccent, fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1824)),
                border = BorderStroke(1.dp, CyanAccent),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Виджет 1: Активное подозрительное", color = CyanAccent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        text = "Показывает текущее особо подозрительное приложение, последний заблокированный домен, IP и счётчик блокировок.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Button(
                        onClick = onPinSuspiciousWidget,
                        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Добавить на рабочий стол", color = Color(0xFF042F38), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF211015)),
                border = BorderStroke(1.dp, CrimsonAlert),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Виджет 2: Контроль Чёрного списка", color = CrimsonAlert, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        text = "Заранее подсвечивает включённые приложения из чёрного списка (Яндекс, ВКонтакте, MAX), чтобы вы не потеряли свой VPN-сервер.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Button(
                        onClick = onPinBlacklistWidget,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Добавить на рабочий стол", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
