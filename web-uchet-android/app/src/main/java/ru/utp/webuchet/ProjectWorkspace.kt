package ru.utp.webuchet

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import ru.utp.webuchet.data.ProjectAttachment
import ru.utp.webuchet.data.ProjectExpense
import ru.utp.webuchet.data.ProjectLink
import ru.utp.webuchet.data.ProjectTask
import ru.utp.webuchet.data.WorkProject
import ru.utp.webuchet.data.formatMoney
import ru.utp.webuchet.data.parseMoneyKopecks
import ru.utp.webuchet.data.parsePlannedMinutes
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val WorkspaceInk get() = SamuraiThemeRuntime.palette.ink
private val WorkspaceMuted get() = SamuraiThemeRuntime.palette.muted
private val WorkspaceTeal get() = SamuraiThemeRuntime.palette.primary
private val WorkspaceAmber get() = SamuraiThemeRuntime.palette.secondary
private val WorkspaceRed get() = SamuraiThemeRuntime.palette.danger

private fun formatHours(minutes: Int): String = String.format(Locale("ru", "RU"), "%.1f", minutes / 60.0).removeSuffix(",0")

@Composable
fun ProjectPlanningCard(
    project: WorkProject,
    onSave: (deadlineAt: Long?, nextAction: String, nextActionAt: Long?, notes: String, plannedMinutes: Int) -> Unit,
) {
    val context = LocalContext.current
    var showDialog by remember(project.id) { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Сроки и следующий шаг", color = WorkspaceInk, fontWeight = FontWeight.SemiBold)
            if (project.deadlineAt != null || project.nextAction.isNotBlank() || project.nextActionAt != null || project.plannedMinutes > 0) {
                project.deadlineAt?.let { due ->
                    Text(
                        "Срок: ${formatProjectDate(due)}${if (project.isOverdue) " · просрочен" else ""}",
                        color = if (project.isOverdue) WorkspaceRed else WorkspaceMuted,
                        fontWeight = if (project.isOverdue) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
                if (project.nextAction.isNotBlank()) Text("Далее: ${project.nextAction}", color = WorkspaceInk)
                project.nextActionAt?.let {
                    Text("Напомнить: ${formatProjectDateTime(it)}", color = WorkspaceMuted, style = MaterialTheme.typography.bodySmall)
                }
                if (project.plannedMinutes > 0) Text("План работ: ${formatHours(project.plannedMinutes)} ч", color = WorkspaceTeal, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = { showDialog = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text(if (project.deadlineAt == null && project.nextAction.isBlank() && project.nextActionAt == null && project.plannedMinutes == 0) "Добавить план проекта" else "Изменить план")
            }
        }
    }
    if (showDialog) {
        ProjectPlanDialog(
            project = project,
            onDismiss = { showDialog = false },
            onSave = { deadline, action, actionAt, plannedMinutes ->
                onSave(deadline, action, actionAt, project.notes, plannedMinutes)
                showDialog = false
            },
            onPickDeadline = { current, callback -> pickDate(context, current, callback) },
            onPickActionAt = { current, callback -> pickDateTime(context, current, callback) },
        )
    }
}

@Composable
private fun ProjectPlanDialog(
    project: WorkProject,
    onDismiss: () -> Unit,
    onSave: (Long?, String, Long?, Int) -> Unit,
    onPickDeadline: (Long?, (Long?) -> Unit) -> Unit,
    onPickActionAt: (Long?, (Long?) -> Unit) -> Unit,
) {
    var deadlineAt by remember(project.id) { mutableStateOf(project.deadlineAt) }
    var nextAction by remember(project.id) { mutableStateOf(project.nextAction) }
    var nextActionAt by remember(project.id) { mutableStateOf(project.nextActionAt) }
    var plannedHours by remember(project.id) {
        mutableStateOf(if (project.plannedMinutes == 0) "" else formatHours(project.plannedMinutes))
    }
    var error by remember(project.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("План проекта") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { onPickDeadline(deadlineAt) { deadlineAt = it } }, modifier = Modifier.fillMaxWidth()) {
                    Text(deadlineAt?.let { "Срок: ${formatProjectDate(it)}" } ?: "Выбрать срок")
                }
                if (deadlineAt != null) TextButton(onClick = { deadlineAt = null }) { Text("Убрать срок") }
                OutlinedTextField(
                    value = nextAction,
                    onValueChange = { nextAction = it.take(160) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Следующее действие") },
                    placeholder = { Text("Например: отправить макет клиенту") },
                    singleLine = true,
                )
                OutlinedButton(
                    onClick = { onPickActionAt(nextActionAt) { nextActionAt = it } },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(nextActionAt?.let { "Напомнить: ${formatProjectDateTime(it)}" } ?: "Добавить напоминание")
                }
                if (nextActionAt != null) TextButton(onClick = { nextActionAt = null }) { Text("Убрать напоминание") }
                OutlinedTextField(
                    value = plannedHours,
                    onValueChange = { plannedHours = it.filter { char -> char.isDigit() || char == '.' || char == ',' }.take(8); error = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("План, часов") },
                    placeholder = { Text("Например, 12,5") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                if (error.isNotBlank()) Text(error, color = WorkspaceRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = {
            val plannedMinutes = parsePlannedMinutes(plannedHours)
            if (plannedMinutes == null) error = "Введите число от 0 до 8 760 часов."
            else onSave(deadlineAt, nextAction.trim(), nextActionAt, plannedMinutes)
        }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.94f),
    )
}

@Composable
fun ProjectChecklistCard(
    tasks: List<ProjectTask>,
    onAdd: (String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Задачи", color = WorkspaceInk, fontWeight = FontWeight.SemiBold)
                Text("${tasks.count { it.completed }}/${tasks.size}", color = WorkspaceMuted, style = MaterialTheme.typography.bodySmall)
            }
            tasks.forEach { task ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = task.completed, onCheckedChange = { onToggle(task.id, it) })
                    Text(
                        task.title,
                        modifier = Modifier.weight(1f),
                        color = if (task.completed) WorkspaceMuted else WorkspaceInk,
                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                    )
                    TextButton(onClick = { onDelete(task.id) }) { Text("Удалить", color = WorkspaceRed) }
                }
            }
            OutlinedButton(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Добавить задачу") }
        }
    }
    if (showAddDialog) SimpleTextDialog(
        title = "Новая задача",
        label = "Что нужно сделать?",
        confirmLabel = "Добавить",
        maxLength = 160,
        onDismiss = { showAddDialog = false },
        onSave = { title -> onAdd(title); showAddDialog = false },
    )
}

@Composable
fun ProjectExpensesCard(
    expenses: List<ProjectExpense>,
    totalKopecks: Long,
    plannedProfitKopecks: Long,
    plannedProfitMarginPercent: Int,
    onAdd: (String, Long) -> Unit,
    onDelete: (String) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Расходы и прибыль", color = WorkspaceInk, fontWeight = FontWeight.SemiBold)
            SummaryLine("Расходы по проекту", formatMoney(totalKopecks))
            SummaryLine("Плановая прибыль", formatMoney(plannedProfitKopecks), emphasized = true, negative = plannedProfitKopecks < 0)
            SummaryLine("Маржа от стоимости", "$plannedProfitMarginPercent%")
            expenses.forEach { expense ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(expense.title, color = WorkspaceInk, fontWeight = FontWeight.Medium)
                        Text(formatProjectDate(expense.spentAt), color = WorkspaceMuted, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(formatMoney(expense.amountKopecks), color = WorkspaceInk, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = { onDelete(expense.id) }) { Text("Удалить", color = WorkspaceRed) }
                }
            }
            OutlinedButton(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Добавить расход") }
        }
    }
    if (showAddDialog) ExpenseDialog(
        onDismiss = { showAddDialog = false },
        onSave = { title, amount -> onAdd(title, amount); showAddDialog = false },
    )
}

@Composable
private fun SummaryLine(label: String, value: String, emphasized: Boolean = false, negative: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = WorkspaceMuted)
        Text(value, color = if (negative) WorkspaceRed else if (emphasized) WorkspaceTeal else WorkspaceInk, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ExpenseDialog(onDismiss: () -> Unit, onSave: (String, Long) -> Unit) {
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Записать расход") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it.take(120) }, label = { Text("Что оплачено") }, placeholder = { Text("Домен, хостинг, подрядчик") }, singleLine = true)
                OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("Сумма, ₽") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                if (error.isNotBlank()) Text(error, color = WorkspaceRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = parseMoneyKopecks(amountText)
                if (title.isBlank() || amount == null) error = "Укажите назначение и сумму больше нуля."
                else onSave(title.trim(), amount)
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
fun ClientQuickActionsCard(
    hasAddress: Boolean,
    onCall: () -> Unit,
    onMessage: () -> Unit,
    onCopyPhone: () -> Unit,
    onOpenMap: () -> Unit,
    onCopyAddress: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Быстрые действия", color = WorkspaceInk, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onCall, modifier = Modifier.weight(1f)) { Text("Позвонить") }
                OutlinedButton(onClick = onMessage, modifier = Modifier.weight(1f)) { Text("Сообщение") }
            }
            OutlinedButton(onClick = onCopyPhone, modifier = Modifier.fillMaxWidth()) { Text("Скопировать телефон") }
            if (hasAddress) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenMap, modifier = Modifier.weight(1f)) { Text("На карте") }
                    OutlinedButton(onClick = onCopyAddress, modifier = Modifier.weight(1f)) { Text("Скопировать адрес") }
                }
            }
        }
    }
}

@Composable
fun ProjectAttachmentsCard(
    attachments: List<ProjectAttachment>,
    onAdd: () -> Unit,
    onOpen: (ProjectAttachment) -> Unit,
    onDelete: (ProjectAttachment) -> Unit,
) {
    var deleteTarget by remember { mutableStateOf<ProjectAttachment?>(null) }
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Файлы и фото", color = WorkspaceInk, fontWeight = FontWeight.SemiBold)
            attachments.forEach { attachment ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(attachment.displayName, color = WorkspaceInk, fontWeight = FontWeight.Medium)
                        Text("${if (attachment.mimeType == "application/pdf") "PDF" else "Фото"} · ${formatAttachmentSize(attachment.sizeBytes)}", color = WorkspaceMuted, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { onOpen(attachment) }) { Text("Открыть") }
                    TextButton(onClick = { deleteTarget = attachment }) { Text("Удалить", color = WorkspaceRed) }
                }
            }
            OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text("＋  Добавить PDF или фото")
            }
        }
    }
    deleteTarget?.let { attachment ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить файл проекта?") },
            text = { Text("«${attachment.displayName}» будет удалён с этого телефона.") },
            confirmButton = {
                TextButton(onClick = { deleteTarget = null; onDelete(attachment) }) { Text("Удалить", color = WorkspaceRed) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Отмена") } },
        )
    }
}

private fun formatAttachmentSize(bytes: Long): String = when {
    bytes < 1024L -> "$bytes Б"
    bytes < 1024L * 1024L -> "${bytes / 1024L} КБ"
    else -> String.format(Locale("ru", "RU"), "%.1f МБ", bytes / (1024.0 * 1024.0))
}

@Composable
fun ProjectNotesCard(
    notes: String,
    dictatedText: String,
    onDictatedTextConsumed: () -> Unit,
    onStartDictation: () -> Unit,
    onSave: (String) -> Unit,
) {
    var showDialog by remember { mutableStateOf(false) }
    var draft by remember(notes) { mutableStateOf(notes) }
    LaunchedEffect(dictatedText) {
        if (dictatedText.isNotBlank()) {
            draft = listOf(draft.trim(), dictatedText.trim()).filter(String::isNotBlank).joinToString("\n").take(5000)
            showDialog = true
            onDictatedTextConsumed()
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Заметки", color = WorkspaceInk, fontWeight = FontWeight.SemiBold)
            Text(notes.ifBlank { "Заметок нет" }, color = if (notes.isBlank()) WorkspaceMuted else WorkspaceInk, style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { showDialog = true }, modifier = Modifier.fillMaxWidth()) { Text(if (notes.isBlank()) "Добавить заметку" else "Изменить заметку") }
            OutlinedButton(onClick = { draft = notes; showDialog = true; onStartDictation() }, modifier = Modifier.fillMaxWidth()) { Text("🎙  Добавить голосом") }
        }
    }
    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Заметки проекта") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(5000) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Требования и договорённости") },
                        minLines = 4,
                        maxLines = 8,
                    )
                    OutlinedButton(onClick = onStartDictation, modifier = Modifier.fillMaxWidth()) { Text("🎙  Продиктовать") }
                }
            },
            confirmButton = { TextButton(onClick = { onSave(draft.trim()); showDialog = false }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Отмена") } },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.fillMaxWidth(0.94f),
        )
    }
}

@Composable
fun ProjectLinksCard(
    links: List<ProjectLink>,
    onAdd: (String, String) -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Важные ссылки", color = WorkspaceInk, fontWeight = FontWeight.SemiBold)
            links.forEach { link ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { onOpen(link.url) }) {
                        Text(link.title, color = WorkspaceTeal, fontWeight = FontWeight.Medium)
                        Text(link.url, color = WorkspaceMuted, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { onDelete(link.id) }) { Text("Удалить", color = WorkspaceRed) }
                }
            }
            OutlinedButton(onClick = { showAddDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Добавить ссылку") }
        }
    }
    if (showAddDialog) LinkDialog(
        onDismiss = { showAddDialog = false },
        onSave = { title, url -> onAdd(title, url); showAddDialog = false },
    )
}

@Composable
private fun LinkDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Важная ссылка") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it.take(100) }, label = { Text("Название") }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it.take(500) }, label = { Text("Адрес сайта") }, placeholder = { Text("example.ru") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                if (error.isNotBlank()) Text(error, color = WorkspaceRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val normalized = ru.utp.webuchet.data.normalizeWebsite(url)
                if (title.isBlank() || normalized.isNullOrBlank()) error = "Укажите название и корректный адрес сайта."
                else onSave(title.trim(), normalized)
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun SimpleTextDialog(
    title: String,
    label: String,
    confirmLabel: String,
    maxLength: Int,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var value by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = value, onValueChange = { value = it.take(maxLength) }, label = { Text(label) }, singleLine = true)
                if (error.isNotBlank()) Text(error, color = WorkspaceRed, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (value.isBlank()) error = "Заполните название." else onSave(value.trim()) }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

private fun pickDate(context: android.content.Context, initialAt: Long?, onSelected: (Long?) -> Unit) {
    val initial = Calendar.getInstance().apply { if (initialAt != null) timeInMillis = initialAt }
    DatePickerDialog(
        context,
        { _, year, month, day ->
            val selected = Calendar.getInstance().apply {
                set(year, month, day, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            onSelected(selected.timeInMillis)
        },
        initial.get(Calendar.YEAR),
        initial.get(Calendar.MONTH),
        initial.get(Calendar.DAY_OF_MONTH),
    ).show()
}

private fun pickDateTime(context: android.content.Context, initialAt: Long?, onSelected: (Long?) -> Unit) {
    val initial = Calendar.getInstance().apply { if (initialAt != null) timeInMillis = initialAt }
    DatePickerDialog(
        context,
        { _, year, month, day ->
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    val selected = Calendar.getInstance().apply {
                        set(year, month, day, hour, minute, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    onSelected(selected.timeInMillis)
                },
                initial.get(Calendar.HOUR_OF_DAY),
                initial.get(Calendar.MINUTE),
                true,
            ).show()
        },
        initial.get(Calendar.YEAR),
        initial.get(Calendar.MONTH),
        initial.get(Calendar.DAY_OF_MONTH),
    ).show()
}

fun formatProjectDate(timeMillis: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale("ru", "RU")).format(Date(timeMillis))

fun formatProjectDateTime(timeMillis: Long): String =
    SimpleDateFormat("d MMM, HH:mm", Locale("ru", "RU")).format(Date(timeMillis))
