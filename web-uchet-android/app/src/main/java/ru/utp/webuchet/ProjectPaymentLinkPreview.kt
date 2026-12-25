package ru.utp.webuchet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import ru.utp.webuchet.data.WorkProject
import ru.utp.webuchet.data.formatMoney

@Composable
internal fun ProjectPaymentLinkPreviewCard(project: WorkProject) {
    var showPreview by rememberSaveable(project.id) { mutableStateOf(false) }
    val palette = SamuraiThemeRuntime.palette

    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text("Оплата по ссылке", color = palette.ink, fontWeight = FontWeight.SemiBold)
                Surface(color = palette.softSecondary, shape = RoundedCornerShape(50)) {
                    Text(
                        "МАКЕТ",
                        Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        color = palette.secondary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                "Пока без подключения: ссылка не создаётся, данные не отправляются.",
                color = palette.muted,
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(
                onClick = { showPreview = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Посмотреть макет оплаты")
            }
        }
    }

    if (showPreview) {
        PaymentLinkPreviewDialog(project = project, onDismiss = { showPreview = false })
    }
}

@Composable
private fun PaymentLinkPreviewDialog(project: WorkProject, onDismiss: () -> Unit) {
    val palette = SamuraiThemeRuntime.palette
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Предпросмотр оплаты") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Только локальный макет — настоящая ссылка не создана.",
                    color = palette.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                Card(
                    colors = CardDefaults.cardColors(containerColor = palette.softSurface),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("СЧЁТ ЗА УСЛУГУ", color = palette.muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            project.title,
                            color = palette.ink,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (project.clientName.isNotBlank()) {
                            Text(project.clientName, color = palette.muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(2.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("К оплате", color = palette.ink, fontWeight = FontWeight.Medium)
                            Text(formatMoney(project.balanceKopecks), color = palette.secondary, fontWeight = FontWeight.Bold)
                        }
                        Text("Возможные способы: карта · СБП", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = palette.softSuccess),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Чек НПД", color = palette.ink, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Будущий сценарий: после подтверждения платежа подключённый сервис регистрирует доход и передаёт чек клиенту.",
                            color = palette.ink,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Text(
                    "Сейчас приложение ничего не отправляет и не оформляет налоговый чек. Запись «Записать оплату» продолжает работать вручную.",
                    color = palette.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, enabled = false, shape = RoundedCornerShape(12.dp)) {
                Text("Оплата пока не подключена")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.94f),
    )
}
