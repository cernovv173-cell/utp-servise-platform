package ru.utp.webuchet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.utp.webuchet.data.ClientContact
import ru.utp.webuchet.data.ClientPipelineStage
import ru.utp.webuchet.data.ClientRecord
import ru.utp.webuchet.data.clientContactValidationError
import ru.utp.webuchet.data.MonthlyCashEvent
import ru.utp.webuchet.data.MonthlyCashEventKind
import ru.utp.webuchet.data.OverviewReminder
import ru.utp.webuchet.data.PersonalReminder
import ru.utp.webuchet.data.WorkProject
import ru.utp.webuchet.data.formatMoney
import java.text.SimpleDateFormat
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
internal fun TodayDashboardScreen(
    clients: List<ClientRecord>,
    projects: List<WorkProject>,
    agenda: List<OverviewReminder>,
    hasMoreAgenda: Boolean,
    isLoadingMoreAgenda: Boolean,
    onLoadMoreAgenda: () -> Unit,
    personalReminders: List<PersonalReminder>,
    onFinishPersonalReminder: (String) -> Unit,
    onSnoozePersonalReminder: (String) -> Unit,
    onDeletePersonalReminder: (String) -> Unit,
    lockEnabled: Boolean,
    onOpenProject: (String) -> Unit,
    onAddClient: () -> Unit,
    onAddReminder: () -> Unit,
    onAddPersonalReminder: () -> Unit,
    onAddProject: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val overdueItems = agenda.filter { it.isOverdueAt(now) }
    val todayItems = agenda.filter { !it.isOverdueAt(now) && it.isDueTodayAt(now) }
    val upcomingItems = agenda.filter { !it.isOverdueAt(now) && !it.isDueTodayAt(now) }
    var upcomingExpanded by rememberSaveable { mutableStateOf(false) }
    var agendaExpanded by rememberSaveable { mutableStateOf(false) }
    val activeProjects = projects.count { it.status.isActive }

    StudioGreetingCard(
        activeProjects = activeProjects,
        clientCount = clients.size,
        taskCount = overdueItems.size + todayItems.size,
    )

    HomeQuickActionsCard(
        onAddProject = onAddProject,
        onAddClient = onAddClient,
        onAddReminder = onAddReminder,
        onAddPersonalReminder = onAddPersonalReminder,
    )

    if (overdueItems.isNotEmpty() || todayItems.isNotEmpty()) {
        WorkspaceSectionHeading(
            title = "Повестка дня",
            supporting = when {
                overdueItems.isNotEmpty() -> "Сначала — просроченное"
                else -> "Всё важное на сегодня"
            },
            count = overdueItems.size + todayItems.size,
            countIsUrgent = overdueItems.isNotEmpty(),
        )
        val orderedAgenda = overdueItems.map { it to true } + todayItems.map { it to false }
        val visibleAgenda = if (agendaExpanded) orderedAgenda else orderedAgenda.take(3)
        visibleAgenda.forEach { (reminder, overdue) ->
            ReminderAgendaCard(reminder, overdue = overdue, onOpenProject = onOpenProject)
        }
        if (orderedAgenda.size > visibleAgenda.size) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { agendaExpanded = true }) {
                    Text("Показать ещё ${orderedAgenda.size - visibleAgenda.size}")
                }
            }
        } else if (agendaExpanded && orderedAgenda.size > 3) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { agendaExpanded = false }) {
                    Text("Свернуть дела")
                }
            }
        }
        if (agendaExpanded && hasMoreAgenda) {
            OutlinedButton(onClick = onLoadMoreAgenda, enabled = !isLoadingMoreAgenda, modifier = Modifier.fillMaxWidth()) {
                Text(if (isLoadingMoreAgenda) "Загружаем…" else "Загрузить следующие дела")
            }
        }
    } else {
        WorkspaceSectionHeading("Повестка дня", "Пока свободно — можно спокойно заняться планом")
        CalmEmptyCard("На сегодня дел нет", "Новые напоминания появятся здесь.")
    }

    if (personalReminders.isNotEmpty()) {
        WorkspaceSectionHeading("Личные напоминания", "Ваши дела и важные даты", count = personalReminders.size)
        personalReminders.forEach { reminder ->
            PersonalReminderAgendaCard(
                reminder = reminder,
                onDone = { onFinishPersonalReminder(reminder.id) },
                onSnooze = { onSnoozePersonalReminder(reminder.id) },
                onDelete = { onDeletePersonalReminder(reminder.id) },
            )
        }
    }

    ProjectFocusQueue(projects = projects, onOpenProject = onOpenProject)

    if (upcomingItems.isNotEmpty() || hasMoreAgenda || isLoadingMoreAgenda) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface),
            shape = RoundedCornerShape(20.dp),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { upcomingExpanded = !upcomingExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Дальше", color = SamuraiThemeRuntime.palette.ink, fontWeight = FontWeight.SemiBold)
                        Text("Ближайшие 30 дней", color = SamuraiThemeRuntime.palette.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        when {
                            isLoadingMoreAgenda -> "Загружаем…"
                            upcomingExpanded -> "Свернуть"
                            else -> "${upcomingItems.size}${if (hasMoreAgenda) "+" else ""}  ›"
                        },
                        color = SamuraiThemeRuntime.palette.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (upcomingExpanded) {
                    upcomingItems.forEach { ReminderAgendaCard(it, overdue = false, onOpenProject = onOpenProject) }
                    if (hasMoreAgenda || isLoadingMoreAgenda) {
                        OutlinedButton(onClick = onLoadMoreAgenda, enabled = !isLoadingMoreAgenda, modifier = Modifier.fillMaxWidth()) {
                            Text(if (isLoadingMoreAgenda) "Загружаем…" else "Показать ещё")
                        }
                    }
                }
            }
        }
    }

    if (!lockEnabled) {
        Card(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onOpenSettings),
            colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.softPrimary),
            shape = RoundedCornerShape(14.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("⌑", color = SamuraiThemeRuntime.palette.primary, fontWeight = FontWeight.Bold)
                Text("Включить ПИН-код", color = SamuraiThemeRuntime.palette.ink, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("Настроить ›", color = SamuraiThemeRuntime.palette.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun StudioGreetingCard(activeProjects: Int, clientCount: Int, taskCount: Int) {
    val palette = SamuraiThemeRuntime.palette
    val locale = Locale("ru", "RU")
    val date = SimpleDateFormat("EEE, d MMM", locale).format(Date()).replaceFirstChar { it.titlecase(locale) }
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val greeting = when {
        hour < 12 -> "Доброе утро"
        hour < 18 -> "Добрый день"
        else -> "Добрый вечер"
    }
    Card(colors = CardDefaults.cardColors(containerColor = palette.brandPanel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(greeting, color = palette.brandText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(date, color = palette.brandAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroMetric("$activeProjects", "в работе", Modifier.weight(1f), palette)
                HeroMetric("$taskCount", "дела", Modifier.weight(1f), palette)
                HeroMetric("$clientCount", "клиенты", Modifier.weight(1f), palette)
            }
        }
    }
}

@Composable
private fun HeroMetric(value: String, label: String, modifier: Modifier, palette: SamuraiPalette) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(value, color = palette.brandText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, color = palette.brandText.copy(alpha = 0.72f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PersonalReminderAgendaCard(
    reminder: PersonalReminder,
    onDone: () -> Unit,
    onSnooze: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = SamuraiThemeRuntime.palette
    val dueLabel = SimpleDateFormat("d MMM, HH:mm", Locale("ru", "RU")).format(Date(reminder.dueAt))
    var confirmDelete by rememberSaveable(reminder.id) { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = palette.surface), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(reminder.title, color = palette.ink, fontWeight = FontWeight.SemiBold)
            Text(
                dueLabel + if (reminder.repeatRule == ru.utp.webuchet.data.ReminderRepeatRule.NONE) "" else " · ${reminder.repeatRule.label}",
                color = palette.muted,
                style = MaterialTheme.typography.bodySmall,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSnooze, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    Text("Отложить 10 мин", maxLines = 1, style = MaterialTheme.typography.labelSmall)
                }
                Button(onClick = onDone, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                    Text("Готово", maxLines = 1, style = MaterialTheme.typography.labelSmall)
                }
            }
            TextButton(onClick = { confirmDelete = true }, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                Text("Удалить напоминание", color = palette.muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить напоминание?") },
            text = { Text("Повторение тоже будет отменено. Это действие нельзя отменить.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Оставить") }
            },
        )
    }
}

@Composable
internal fun ClientDirectoryScreen(
    clients: List<ClientRecord>,
    projects: List<WorkProject>,
    contacts: List<ClientContact>,
    query: String,
    onQueryChange: (String) -> Unit,
    stageFilter: String,
    onStageFilterChange: (String) -> Unit,
    onOpenProject: (String) -> Unit,
    onAddClient: () -> Unit,
    onAddProject: () -> Unit,
    onAddContact: (String) -> Unit,
    onStageChange: (String, ClientPipelineStage) -> Unit,
    onCall: (String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val projectGroups = projects.groupBy { it.clientId }
    val contactGroups = contacts.groupBy { it.clientId }
    val filteredClients = clients.asSequence()
        .filter { stageFilter == "ALL" || it.pipelineStage.name == stageFilter }
        .filter { client ->
            query.isBlank() || listOf(client.name, client.phone, client.website, client.address)
                .any { it.contains(query.trim(), ignoreCase = true) } ||
                contactGroups[client.id].orEmpty().any { contact ->
                    contact.name.contains(query.trim(), ignoreCase = true) ||
                        contact.phone.contains(query.trim(), ignoreCase = true)
                }
        }
        .sortedByDescending { it.createdAt }
        .toList()

    WorkspaceSectionHeading("Клиенты", "${clients.size} карточек", onAction = onAddClient, actionLabel = "+ Клиент")
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Имя, телефон или сайт") },
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
    )
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = stageFilter == "ALL", onClick = { onStageFilterChange("ALL") }, label = { Text("Все") })
        ClientPipelineStage.entries.forEach { stage ->
            FilterChip(selected = stageFilter == stage.name, onClick = { onStageFilterChange(stage.name) }, label = { Text(stage.label) })
        }
    }
    if (filteredClients.isEmpty()) {
        CalmEmptyCard(
            title = if (clients.isEmpty()) "Пока нет клиентов" else "Ничего не найдено",
            message = if (clients.isEmpty()) "Создайте первую карточку — контакты и проекты будут собраны в одном месте." else "Измените поиск или выберите другой этап.",
            actionLabel = if (clients.isEmpty()) "Добавить клиента" else null,
            onAction = onAddClient,
        )
    } else {
        filteredClients.forEach { client ->
            ClientDirectoryCard(
                client = client,
                projects = projectGroups[client.id].orEmpty().sortedWith(compareBy<WorkProject> { !it.status.isActive }.thenByDescending { it.createdAt }),
                contacts = contactGroups[client.id].orEmpty(),
                onOpenProject = onOpenProject,
                onAddProject = onAddProject,
                onAddContact = { onAddContact(client.id) },
                onStageChange = { stage -> onStageChange(client.id, stage) },
                onCall = onCall,
                onMessage = { onMessage(client.phone) },
            )
        }
    }
}

@Composable
private fun ClientDirectoryCard(
    client: ClientRecord,
    projects: List<WorkProject>,
    contacts: List<ClientContact>,
    onOpenProject: (String) -> Unit,
    onAddProject: () -> Unit,
    onAddContact: () -> Unit,
    onStageChange: (ClientPipelineStage) -> Unit,
    onCall: (String) -> Unit,
    onMessage: () -> Unit,
) {
    var expanded by rememberSaveable(client.id) { mutableStateOf(false) }
    val palette = SamuraiThemeRuntime.palette
    Card(colors = CardDefaults.cardColors(containerColor = palette.surface), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(palette.softPrimary), contentAlignment = Alignment.Center) {
                    Text(client.name.firstOrNull()?.uppercase() ?: "•", color = palette.primary, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(client.name, color = palette.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        client.phone.ifBlank { client.website.ifBlank { "Контакт не указан" } },
                        color = palette.muted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StageBadge(client.pipelineStage)
                    Text(if (expanded) "Свернуть" else "Открыть", color = palette.primary, style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (projects.isEmpty()) "Проектов пока нет" else "${projects.size} ${projectCountLabel(projects.size)}", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                client.website.takeIf(String::isNotBlank)?.let { Text(it.removePrefix("https://").removePrefix("http://").trimEnd('/'), color = palette.primary, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (expanded) {
                if (client.address.isNotBlank()) Text(client.address, color = palette.muted, style = MaterialTheme.typography.bodySmall)
                Text("Этап клиента", color = palette.ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ClientPipelineStage.entries.forEach { stage ->
                        FilterChip(selected = client.pipelineStage == stage, onClick = { onStageChange(stage) }, label = { Text(stage.label) })
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onCall(client.phone) }, enabled = client.phone.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Позвонить") }
                    OutlinedButton(onClick = onMessage, enabled = client.phone.isNotBlank(), modifier = Modifier.weight(1f)) { Text("Написать") }
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        if (contacts.isEmpty()) "Дополнительные номера" else "Дополнительные номера · ${contacts.size}",
                        color = palette.ink,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    contacts.forEach { contact ->
                        ClientExtraContactRow(contact = contact, onCall = { onCall(contact.phone) })
                    }
                    OutlinedButton(onClick = onAddContact, modifier = Modifier.fillMaxWidth()) {
                        Text("＋ Добавить номер")
                    }
                }
                if (projects.isNotEmpty()) {
                    Text("Проекты", color = palette.ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    projects.forEach { project ->
                        ClientProjectRow(project = project, onClick = { onOpenProject(project.id) })
                    }
                }
                TextButton(onClick = onAddProject, modifier = Modifier.fillMaxWidth()) { Text("＋ Новый проект") }
            }
        }
    }
}

@Composable
private fun ClientProjectRow(project: WorkProject, onClick: () -> Unit) {
    val palette = SamuraiThemeRuntime.palette
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.softSurface).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(project.title, color = palette.ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(project.status.label, color = palette.muted, style = MaterialTheme.typography.labelSmall)
        }
        Text(formatMoney(project.balanceKopecks), color = if (project.balanceKopecks > 0) palette.secondary else palette.success, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Text("›", color = palette.primary, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ClientExtraContactRow(contact: ClientContact, onCall: () -> Unit) {
    val palette = SamuraiThemeRuntime.palette
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.softSurface).padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(contact.name, color = palette.ink, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(contact.phone, color = palette.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TextButton(onClick = onCall) { Text("Позвонить") }
    }
}

@Composable
internal fun NewClientContactDialog(
    clientName: String,
    onDismiss: () -> Unit,
    onSave: suspend (name: String, phone: String) -> String?,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    var saving by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Дополнительный номер") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(clientName, color = SamuraiThemeRuntime.palette.muted, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(120); error = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("ФИО") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(40); error = "" },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Номер телефона") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                )
                Text("Сохранится в зашифрованной базе этого телефона.", color = SamuraiThemeRuntime.palette.muted, style = MaterialTheme.typography.bodySmall)
                if (error.isNotBlank()) Text(error, color = SamuraiThemeRuntime.palette.danger, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                clientContactValidationError(name, phone)?.let {
                    error = it
                    return@TextButton
                }
                scope.launch {
                    saving = true
                    error = onSave(name.trim(), phone.trim()).orEmpty()
                    saving = false
                    if (error.isBlank()) {
                        onDismiss()
                        onSaved()
                    }
                }
            }) { Text(if (saving) "Сохраняем…" else "Сохранить") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun StageBadge(stage: ClientPipelineStage) {
    val palette = SamuraiThemeRuntime.palette
    val tint = if (stage == ClientPipelineStage.COMPLETED) palette.softSuccess else palette.softPrimary
    val ink = if (stage == ClientPipelineStage.COMPLETED) palette.success else palette.primary
    Box(Modifier.clip(CircleShape).background(tint).padding(horizontal = 9.dp, vertical = 5.dp)) {
        Text(stage.label, color = ink, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun MoneyDashboardScreen(
    events: List<MonthlyCashEvent>,
    month: YearMonth,
    loading: Boolean,
    totalDebtKopecks: Long,
    completedDebtKopecks: Long,
    onMonthChange: (YearMonth) -> Unit,
) {
    val palette = SamuraiThemeRuntime.palette
    val snapshot = ru.utp.webuchet.data.summarizeMonthlyCash(events)
    val plannedTotal = snapshot.expectedProjectCollectionsKopecks + snapshot.serviceRenewalsKopecks
    WorkspaceSectionHeading("Деньги", "Фактическое и ожидаемое отдельно")

    Card(colors = CardDefaults.cardColors(containerColor = palette.brandPanel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ДЕНЕЖНЫЙ ПОТОК · ${cashMonthTitle(month).uppercase(Locale("ru", "RU"))}", color = palette.brandAccent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Text(if (loading) "…" else formatMoney(snapshot.actual.netKopecks), color = palette.brandText, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Записанные поступления минус расходы", color = palette.brandText.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MoneyMetric("Получено", if (loading) "…" else formatMoney(snapshot.actual.receivedKopecks), palette.success, Modifier.weight(1f))
        MoneyMetric("Расходы", if (loading) "…" else formatMoney(snapshot.actual.expensesKopecks), palette.danger, Modifier.weight(1f))
    }

    Card(colors = CardDefaults.cardColors(containerColor = palette.surface), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Остаток по проектам", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                    Text(formatMoney(totalDebtKopecks), color = palette.ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Text("₽", color = palette.secondary, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("По готовым проектам", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                Text(formatMoney(completedDebtKopecks), color = palette.secondary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Ожидается в этом месяце", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                Text(if (loading) "…" else formatMoney(plannedTotal), color = palette.secondary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            Text("Остатки и продления — ориентир, не гарантия поступления.", color = palette.muted, style = MaterialTheme.typography.labelSmall)
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = palette.surface), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onMonthChange(month.minusMonths(1)) }) { Text("‹") }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(cashMonthTitle(month), color = palette.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Движение по датам", color = palette.muted, style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = { onMonthChange(month.plusMonths(1)) }) { Text("›") }
            }
            when {
                loading -> Text("Загружаем события…", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                events.isEmpty() -> Text("На этот месяц записей нет. Оплаты и расходы появятся после внесения в проекты.", color = palette.muted, style = MaterialTheme.typography.bodySmall)
                else -> events.sortedBy { it.occurredAt }.takeLast(60).forEach { event -> CashEventRow(event) }
            }
            if (!loading && events.size > 60) Text("Показаны последние 60 событий.", color = palette.muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun MoneyMetric(title: String, amount: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val palette = SamuraiThemeRuntime.palette
    Card(modifier, colors = CardDefaults.cardColors(containerColor = palette.surface), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = palette.muted, style = MaterialTheme.typography.labelMedium)
            Text(amount, color = color, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CashEventRow(event: MonthlyCashEvent) {
    val palette = SamuraiThemeRuntime.palette
    val tint = when (event.kind) {
        MonthlyCashEventKind.PAYMENT -> palette.success
        MonthlyCashEventKind.EXPENSE -> palette.danger
        MonthlyCashEventKind.PROJECT_BALANCE, MonthlyCashEventKind.SERVICE_RENEWAL -> palette.secondary
    }
    val amount = if (event.kind == MonthlyCashEventKind.EXPENSE) -event.amountKopecks else event.amountKopecks
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(formatProjectDate(event.occurredAt), color = palette.muted, style = MaterialTheme.typography.labelSmall)
            Text(event.title, color = palette.ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (event.detail.isNotBlank()) Text(event.detail, color = palette.muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (event.kind.expected) Text("Плановая запись", color = tint, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
        }
        Text(formatMoney(amount), color = tint, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun MoreHubScreen(
    versionLabel: String,
    onOpenBackup: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHelp: () -> Unit,
) {
    WorkspaceSectionHeading("Ещё", "Настройки, копии и помощь")
    MoreHubItem(
        mark = "↥",
        title = "Копия и синхронизация",
        subtitle = "Переносная копия, облачный архив и ручное подключение сайта",
        onClick = onOpenBackup,
    )
    MoreHubItem(
        mark = "⚙",
        title = "Настройки приложения",
        subtitle = "Оформление, ПИН-код, биометрия и автоблокировка",
        onClick = onOpenSettings,
    )
    MoreHubItem(
        mark = "?",
        title = "Справка",
        subtitle = "Как устроены проекты, оплаты, файлы и защита данных",
        onClick = onOpenHelp,
    )
    Spacer(Modifier.height(4.dp))
    Text("Жизнь самурая · $versionLabel", color = SamuraiThemeRuntime.palette.muted, style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun MoreHubItem(mark: String, title: String, subtitle: String, onClick: () -> Unit) {
    val palette = SamuraiThemeRuntime.palette
    Card(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(palette.softPrimary), contentAlignment = Alignment.Center) {
                Text(mark, color = palette.primary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = palette.ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = palette.muted, style = MaterialTheme.typography.bodySmall)
            }
            Text("›", color = palette.primary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun WorkspaceSectionHeading(
    title: String,
    supporting: String? = null,
    count: Int? = null,
    countIsUrgent: Boolean = false,
    onAction: (() -> Unit)? = null,
    actionLabel: String? = null,
) {
    val palette = SamuraiThemeRuntime.palette
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = palette.ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            supporting?.let { Text(it, color = palette.muted, style = MaterialTheme.typography.bodySmall) }
        }
        if (count != null) {
            Box(Modifier.clip(CircleShape).background(if (countIsUrgent) palette.softDanger else palette.softSurface).padding(horizontal = 9.dp, vertical = 4.dp)) {
                Text(count.toString(), color = if (countIsUrgent) palette.danger else palette.ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
        if (onAction != null && actionLabel != null) {
            Button(onClick = onAction, shape = RoundedCornerShape(14.dp)) { Text(actionLabel, maxLines = 1) }
        }
    }
}

@Composable
private fun CalmEmptyCard(title: String, message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    val palette = SamuraiThemeRuntime.palette
    Card(colors = CardDefaults.cardColors(containerColor = palette.surface), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = palette.ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(message, color = palette.muted, style = MaterialTheme.typography.bodySmall)
            if (actionLabel != null && onAction != null) OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

private fun projectCountLabel(count: Int): String = when {
    count % 100 in 11..14 -> "проектов"
    count % 10 == 1 -> "проект"
    count % 10 in 2..4 -> "проекта"
    else -> "проектов"
}

private fun cashMonthTitle(month: YearMonth): String {
    val locale = Locale("ru", "RU")
    val monthName = month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    return "$monthName ${month.year}"
}
