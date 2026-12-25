package ru.utp.webuchet

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.utp.webuchet.data.ReminderRepeatRule
import ru.utp.webuchet.data.WorkProject
import ru.utp.webuchet.data.normalizePhoneKey
import ru.utp.webuchet.data.normalizeWebsite
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal enum class SamuraiQuickAction {
    CLIENT,
    REMINDER,
}

internal data class QuickActionRequest(
    val action: SamuraiQuickAction,
    val nonce: Long,
)

@Composable
internal fun HomeQuickActionsCard(
    onAddProject: () -> Unit,
    onAddClient: () -> Unit,
    onAddReminder: () -> Unit,
    onAddPersonalReminder: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Быстро добавить", color = SamuraiThemeRuntime.palette.ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onAddProject, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
                    Text("＋ Проект", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = onAddClient, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
                    Text("＋ Клиент", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = onAddReminder, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
                    Text("◷ Шаг", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = onAddPersonalReminder, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)) {
                    Text("◉ Личное", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
internal fun QuickClientDialog(
    onDismiss: () -> Unit,
    onSave: suspend (name: String, phone: String, website: String, address: String) -> String?,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Новый клиент") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(120) }, modifier = Modifier.fillMaxWidth(), label = { Text("Имя клиента") }, singleLine = true)
                OutlinedTextField(phone, { phone = it.take(40) }, modifier = Modifier.fillMaxWidth(), label = { Text("Телефон") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                OutlinedTextField(website, { website = it.take(240) }, modifier = Modifier.fillMaxWidth(), label = { Text("Сайт (необязательно)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), singleLine = true)
                OutlinedTextField(address, { address = it.take(300) }, modifier = Modifier.fillMaxWidth(), label = { Text("Адрес (необязательно)") }, minLines = 1, maxLines = 2)
                if (error.isNotBlank()) Text(error, color = SamuraiThemeRuntime.palette.danger, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                val cleanName = name.trim()
                val cleanPhone = phone.trim()
                val cleanWebsite = normalizeWebsite(website)
                when {
                    cleanName.isBlank() -> error = "Введите имя клиента."
                    normalizePhoneKey(cleanPhone).length < 5 -> error = "Проверьте номер телефона."
                    cleanWebsite == null -> error = "Укажите корректный адрес сайта или оставьте поле пустым."
                    else -> scope.launch {
                        saving = true
                        error = onSave(cleanName, cleanPhone, cleanWebsite, address.trim()).orEmpty()
                        saving = false
                        if (error.isBlank()) {
                            onDismiss()
                            onSaved()
                        }
                    }
                }
            }) { Text(if (saving) "Сохраняем…" else "Сохранить") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
internal fun QuickReminderDialog(
    projects: List<WorkProject>,
    onDismiss: () -> Unit,
    onSave: suspend (projectId: String, action: String, reminderAt: Long) -> String?,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeProjects = remember(projects) { projects.filter { it.status.isActive } }
    var selectedProjectId by remember { mutableStateOf(activeProjects.firstOrNull()?.id.orEmpty()) }
    var action by remember { mutableStateOf("") }
    var reminderAt by remember { mutableStateOf(System.currentTimeMillis() + 60 * 60 * 1000L) }
    var projectMenu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(activeProjects) {
        if (activeProjects.none { it.id == selectedProjectId }) selectedProjectId = activeProjects.firstOrNull()?.id.orEmpty()
    }
    val selectedProject = activeProjects.firstOrNull { it.id == selectedProjectId }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Новое напоминание") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeProjects.isEmpty()) {
                    Text("Нет активных проектов", color = SamuraiThemeRuntime.palette.muted, style = MaterialTheme.typography.bodySmall)
                } else {
                    Box {
                        OutlinedButton(onClick = { projectMenu = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(selectedProject?.let { "${it.clientName} · ${it.title}" } ?: "Выберите проект", maxLines = 2)
                        }
                        DropdownMenu(expanded = projectMenu, onDismissRequest = { projectMenu = false }) {
                            activeProjects.forEach { project ->
                                DropdownMenuItem(
                                    text = { Text("${project.clientName} · ${project.title}", maxLines = 2) },
                                    onClick = { selectedProjectId = project.id; projectMenu = false },
                                )
                            }
                        }
                    }
                    OutlinedTextField(action, { action = it.take(160) }, modifier = Modifier.fillMaxWidth(), label = { Text("О чём напомнить") }, singleLine = true)
                    OutlinedButton(onClick = { pickQuickDateTime(context, reminderAt) { reminderAt = it } }, modifier = Modifier.fillMaxWidth()) {
                        Text("Напомнить: ${formatQuickDateTime(reminderAt)}")
                    }
                }
                if (error.isNotBlank()) Text(error, color = SamuraiThemeRuntime.palette.danger, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && activeProjects.isNotEmpty(),
                onClick = {
                    if (action.isBlank()) error = "Напишите короткий следующий шаг."
                    else if (reminderAt <= System.currentTimeMillis()) error = "Выберите время в будущем."
                    else if (selectedProject == null) error = "Выберите действующий проект."
                    else scope.launch {
                        saving = true
                        error = onSave(selectedProject.id, action.trim(), reminderAt).orEmpty()
                        saving = false
                        if (error.isBlank()) {
                            onDismiss()
                            onSaved()
                        }
                    }
                },
            ) { Text(if (saving) "Сохраняем…" else "Добавить") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
internal fun PersonalReminderDialog(
    onDismiss: () -> Unit,
    onSave: suspend (title: String, dueAt: Long, repeatRule: ReminderRepeatRule) -> String?,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var dueAt by remember { mutableStateOf(System.currentTimeMillis() + 60 * 60 * 1000L) }
    var repeatRule by remember { mutableStateOf(ReminderRepeatRule.NONE) }
    var repeatMenu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Личное напоминание") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(180) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Важное дело или событие") },
                    singleLine = true,
                )
                OutlinedButton(onClick = { pickQuickDateTime(context, dueAt) { dueAt = it } }, modifier = Modifier.fillMaxWidth()) {
                    Text("Когда: ${formatQuickDateTime(dueAt)}")
                }
                Box {
                    OutlinedButton(onClick = { repeatMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Повтор: ${repeatRule.label}")
                    }
                    DropdownMenu(expanded = repeatMenu, onDismissRequest = { repeatMenu = false }) {
                        ReminderRepeatRule.entries.forEach { rule ->
                            DropdownMenuItem(
                                text = { Text(rule.label) },
                                onClick = { repeatRule = rule; repeatMenu = false },
                            )
                        }
                    }
                }
                Text("Уведомление можно отложить на 10 минут или отметить выполненным.", color = SamuraiThemeRuntime.palette.muted, style = MaterialTheme.typography.bodySmall)
                if (error.isNotBlank()) Text(error, color = SamuraiThemeRuntime.palette.danger, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                when {
                    title.trim().isBlank() -> error = "Напишите, о чём напомнить."
                    dueAt <= System.currentTimeMillis() -> error = "Выберите время в будущем."
                    else -> scope.launch {
                        saving = true
                        error = onSave(title.trim(), dueAt, repeatRule).orEmpty()
                        saving = false
                        if (error.isBlank()) {
                            onDismiss()
                            onSaved()
                        }
                    }
                }
            }) { Text(if (saving) "Сохраняем…" else "Добавить") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Отмена") } },
    )
}

private fun pickQuickDateTime(context: android.content.Context, initialAt: Long, onSelected: (Long) -> Unit) {
    val initial = Calendar.getInstance().apply { timeInMillis = initialAt }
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

private fun formatQuickDateTime(timeMillis: Long): String =
    SimpleDateFormat("d MMM, HH:mm", Locale("ru", "RU")).format(Date(timeMillis))
