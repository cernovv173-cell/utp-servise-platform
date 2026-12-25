package ru.utp.webuchet

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import ru.utp.webuchet.data.ClientInteraction
import ru.utp.webuchet.data.EstimateItem
import ru.utp.webuchet.data.EstimateStage
import ru.utp.webuchet.data.ProjectTimeEntry
import ru.utp.webuchet.data.ServiceRenewal
import ru.utp.webuchet.data.formatMoney
import ru.utp.webuchet.data.parseMoneyKopecks
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

private val ToolInk get() = SamuraiThemeRuntime.palette.ink
private val ToolMuted get() = SamuraiThemeRuntime.palette.muted
private val ToolTeal get() = SamuraiThemeRuntime.palette.primary
private val ToolAmber get() = SamuraiThemeRuntime.palette.secondary
private val ToolRed get() = SamuraiThemeRuntime.palette.danger

@Composable
fun ClientHistoryCard(
    interactions: List<ClientInteraction>,
    onAdd: (String, String, Long?) -> Unit,
    onDelete: (ClientInteraction) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("История общения", color = ToolInk, fontWeight = FontWeight.SemiBold)
            interactions.forEach { entry ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(formatToolDateTime(entry.happenedAt), color = ToolMuted, style = MaterialTheme.typography.labelSmall)
                        Text(entry.summary, color = ToolInk)
                        if (entry.nextAction.isNotBlank()) Text("Следующий шаг: ${entry.nextAction}", color = ToolTeal, style = MaterialTheme.typography.bodySmall)
                        entry.reminderAt?.let { Text("Напомнить ${formatToolDateTime(it)}", color = ToolAmber, style = MaterialTheme.typography.bodySmall) }
                    }
                    TextButton(onClick = { onDelete(entry) }) { Text("Удалить", color = ToolRed) }
                }
            }
            OutlinedButton(onClick = { showDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("＋  Добавить запись") }
        }
    }
    if (showDialog) InteractionDialog(
        onDismiss = { showDialog = false },
        onSave = { summary, nextAction, reminderAt -> onAdd(summary, nextAction, reminderAt); showDialog = false },
    )
}

@Composable
private fun InteractionDialog(onDismiss: () -> Unit, onSave: (String, String, Long?) -> Unit) {
    val context = LocalContext.current
    var summary by remember { mutableStateOf("") }
    var nextAction by remember { mutableStateOf("") }
    var reminderAt by remember { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Запись общения") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(summary, { summary = it.take(1500) }, modifier = Modifier.fillMaxWidth(), label = { Text("Что обсудили") }, minLines = 2, maxLines = 5)
                OutlinedTextField(nextAction, { nextAction = it.take(160) }, modifier = Modifier.fillMaxWidth(), label = { Text("Следующий шаг (необязательно)") }, singleLine = true)
                OutlinedButton(onClick = { pickToolDateTime(context, reminderAt) { reminderAt = it } }, modifier = Modifier.fillMaxWidth()) {
                    Text(reminderAt?.let { "Напомнить: ${formatToolDateTime(it)}" } ?: "Добавить напоминание")
                }
                if (reminderAt != null) TextButton(onClick = { reminderAt = null }) { Text("Убрать напоминание") }
                if (error.isNotBlank()) Text(error, color = ToolRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = {
            if (summary.isBlank()) error = "Коротко запишите, о чём договорились."
            else if (reminderAt != null && nextAction.isBlank()) error = "Добавьте следующий шаг для напоминания."
            else onSave(summary.trim(), nextAction.trim(), reminderAt)
        }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
fun ServiceRenewalsCard(
    renewals: List<ServiceRenewal>,
    onAdd: (String, Long, Long, Int, String) -> Unit,
    onDelete: (ServiceRenewal) -> Unit,
    onRenewed: (ServiceRenewal) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Продления услуг", color = ToolInk, fontWeight = FontWeight.SemiBold)
            renewals.forEach { renewal ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(renewal.serviceName, color = ToolInk, fontWeight = FontWeight.Medium)
                        Text("До ${formatToolDate(renewal.dueAt)} · ${formatMoney(renewal.priceKopecks)}", color = ToolMuted, style = MaterialTheme.typography.bodySmall)
                        Text(if (renewal.intervalMonths > 0) "Повтор: каждые ${renewal.intervalMonths} мес." else "Разовое продление", color = ToolMuted, style = MaterialTheme.typography.labelSmall)
                        if (renewal.notes.isNotBlank()) Text(renewal.notes, color = ToolMuted, style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (renewal.intervalMonths > 0) TextButton(onClick = { onRenewed(renewal) }) { Text("Продлил", color = ToolTeal) }
                        TextButton(onClick = { onDelete(renewal) }) { Text("Удалить", color = ToolRed) }
                    }
                }
            }
            OutlinedButton(onClick = { showDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("＋  Добавить продление") }
        }
    }
    if (showDialog) RenewalDialog(
        onDismiss = { showDialog = false },
        onSave = { name, amount, dueAt, interval, notes -> onAdd(name, amount, dueAt, interval, notes); showDialog = false },
    )
}

@Composable
private fun RenewalDialog(onDismiss: () -> Unit, onSave: (String, Long, Long, Int, String) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var dueAt by remember { mutableStateOf<Long?>(null) }
    var interval by remember { mutableStateOf("12") }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новое продление") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(120) }, modifier = Modifier.fillMaxWidth(), label = { Text("Услуга") }, placeholder = { Text("Домен, хостинг, SSL") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Ориентировочная сумма, ₽") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedButton(onClick = { pickToolDate(context, dueAt) { dueAt = it } }, modifier = Modifier.fillMaxWidth()) {
                    Text(dueAt?.let { "Продлить до: ${formatToolDate(it)}" } ?: "Выбрать дату продления")
                }
                OutlinedTextField(interval, { interval = it.filter(Char::isDigit).take(3) }, modifier = Modifier.fillMaxWidth(), label = { Text("Повтор каждые N месяцев (0 — разово)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(notes, { notes = it.take(300) }, modifier = Modifier.fillMaxWidth(), label = { Text("Примечание (необязательно)") }, singleLine = true)
                if (error.isNotBlank()) Text(error, color = ToolRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = {
            val parsedAmount = parseMoneyKopecks(amount)
            val months = interval.toIntOrNull()
            when {
                name.isBlank() || parsedAmount == null || dueAt == null -> error = "Укажите услугу, дату и сумму больше нуля."
                months == null || months !in 0..120 -> error = "Интервал должен быть от 0 до 120 месяцев."
                else -> onSave(name.trim(), parsedAmount, dueAt!!, months, notes.trim())
            }
        }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
fun ProjectTimeTrackingCard(
    entries: List<ProjectTimeEntry>,
    projectTotalKopecks: Long,
    plannedMinutes: Int,
    activeElsewhere: Boolean,
    onStart: () -> Unit,
    onStop: (ProjectTimeEntry) -> Unit,
) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val active = entries.firstOrNull { it.endedAt == null }
    LaunchedEffect(active?.id) {
        while (active != null) {
            now = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val totalMillis = entries.sumOf { it.durationMillis(now) }
    val hours = totalMillis / 3_600_000.0
    val rate = if (hours > 0.0) (projectTotalKopecks / hours).roundToLong() else null
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Учёт времени", color = ToolInk, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Факт по проекту", color = ToolMuted)
                Text(formatDuration(totalMillis), color = ToolInk, fontWeight = FontWeight.SemiBold)
            }
            if (plannedMinutes > 0) {
                val plannedMillis = plannedMinutes.toLong() * 60_000L
                val remainingMinutes = ((plannedMillis - totalMillis).coerceAtLeast(0L) / 60_000L)
                val overrunMinutes = ((totalMillis - plannedMillis).coerceAtLeast(0L) / 60_000L)
                Text(
                    if (overrunMinutes > 0L) "План: ${formatDuration(plannedMillis)} · превышение ${formatDuration(overrunMinutes * 60_000L)}"
                    else "План: ${formatDuration(plannedMillis)} · осталось ${formatDuration(remainingMinutes * 60_000L)}",
                    color = if (overrunMinutes > 0L) ToolAmber else ToolTeal,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                )
            }
            rate?.let { Text("Оценка ставки: ${formatMoney(it)}/ч", color = ToolMuted, style = MaterialTheme.typography.bodySmall) }
            when {
                active != null -> {
                    Text("Таймер идёт с ${formatToolDateTime(active.startedAt)}", color = ToolTeal)
                    Button(onClick = { onStop(active) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("Остановить · ${formatDuration(active.durationMillis(now))}") }
                }
                activeElsewhere -> Text("Таймер активен в другом проекте", color = ToolAmber, style = MaterialTheme.typography.bodySmall)
                else -> OutlinedButton(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("Начать") }
            }
            if (entries.any { it.endedAt != null }) {
                Text("Последние сессии", color = ToolMuted, style = MaterialTheme.typography.labelMedium)
                entries.filter { it.endedAt != null }.take(3).forEach { entry ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatToolDate(entry.startedAt), color = ToolMuted, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.width(8.dp))
                        Text(formatDuration(entry.durationMillis(now)), color = ToolInk, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun ProjectEstimateCard(
    items: List<EstimateItem>,
    projectTotalKopecks: Long,
    paidKopecks: Long,
    stage: EstimateStage,
    onStageChange: (EstimateStage) -> Unit,
    onAdd: (String, Long) -> Unit,
    onDelete: (EstimateItem) -> Unit,
    onCreatePdf: () -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }
    var stageMenu by remember { mutableStateOf(false) }
    val estimateTotal = items.takeIf { it.isNotEmpty() }?.sumOf { it.amountKopecks } ?: projectTotalKopecks
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Смета, согласование и оплата", color = ToolInk, fontWeight = FontWeight.SemiBold)
            androidx.compose.foundation.layout.Box {
                OutlinedButton(onClick = { stageMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("Этап: ${stage.label}  ▾") }
                DropdownMenu(expanded = stageMenu, onDismissRequest = { stageMenu = false }) {
                    EstimateStage.entries.forEach { choice ->
                        DropdownMenuItem(text = { Text(choice.label) }, onClick = { stageMenu = false; onStageChange(choice) })
                    }
                }
            }
            items.forEach { item ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(item.title, Modifier.weight(1f), color = ToolInk)
                    Text(formatMoney(item.amountKopecks), color = ToolInk, fontWeight = FontWeight.Medium)
                    TextButton(onClick = { onDelete(item) }) { Text("×", color = ToolRed) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (items.isEmpty()) "Сумма проекта" else "Итого по смете", color = ToolMuted)
                Text(formatMoney(estimateTotal), color = ToolTeal, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Получено по проекту", color = ToolMuted)
                Text(formatMoney(paidKopecks), color = ToolInk, fontWeight = FontWeight.Medium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Остаток по смете", color = ToolMuted)
                Text(formatMoney((estimateTotal - paidKopecks).coerceAtLeast(0L)), color = ToolAmber, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(onClick = { showDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("＋  Позиция") }
            Button(onClick = onCreatePdf, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text(if (stage == EstimateStage.INVOICE_SENT) "PDF-счёт" else "PDF-смета")
            }
        }
    }
    if (showDialog) EstimateItemDialog(
        onDismiss = { showDialog = false },
        onSave = { title, amount -> onAdd(title, amount); showDialog = false },
    )
}

@Composable
private fun EstimateItemDialog(onDismiss: () -> Unit, onSave: (String, Long) -> Unit) {
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Позиция сметы") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(160) }, modifier = Modifier.fillMaxWidth(), label = { Text("Работа или услуга") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Стоимость, ₽") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                if (error.isNotBlank()) Text(error, color = ToolRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = {
            val value = parseMoneyKopecks(amount)
            if (title.isBlank() || value == null) error = "Укажите название и сумму больше нуля."
            else onSave(title.trim(), value)
        }) { Text("Добавить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

private fun pickToolDateTime(context: android.content.Context, initialAt: Long?, onSelected: (Long?) -> Unit) {
    val initial = Calendar.getInstance().apply { if (initialAt != null) timeInMillis = initialAt }
    DatePickerDialog(context, { _, year, month, day ->
        TimePickerDialog(context, { _, hour, minute ->
            val selected = Calendar.getInstance().apply {
                set(year, month, day, hour, minute, 0)
                set(Calendar.MILLISECOND, 0)
            }
            onSelected(selected.timeInMillis)
        }, initial.get(Calendar.HOUR_OF_DAY), initial.get(Calendar.MINUTE), true).show()
    }, initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH)).show()
}

private fun pickToolDate(context: android.content.Context, initialAt: Long?, onSelected: (Long?) -> Unit) {
    val initial = Calendar.getInstance().apply { if (initialAt != null) timeInMillis = initialAt }
    DatePickerDialog(context, { _, year, month, day ->
        val selected = Calendar.getInstance().apply {
            set(year, month, day, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        onSelected(selected.timeInMillis)
    }, initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH)).show()
}

private fun formatToolDate(timeMillis: Long): String = SimpleDateFormat("d MMM yyyy", Locale("ru", "RU")).format(Date(timeMillis))
private fun formatToolDateTime(timeMillis: Long): String = SimpleDateFormat("d MMM, HH:mm", Locale("ru", "RU")).format(Date(timeMillis))
private fun formatDuration(durationMillis: Long): String {
    val totalMinutes = durationMillis / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) "$hours ч ${minutes} мин" else "$minutes мин"
}
