package ru.utp.webuchet

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.utp.webuchet.data.BackupEncryption
import ru.utp.webuchet.data.LocalBackupManager
import ru.utp.webuchet.data.LocalDatabase
import ru.utp.webuchet.data.MonthlyCashSummary
import ru.utp.webuchet.data.PaymentKind
import ru.utp.webuchet.data.ProjectExpense
import ru.utp.webuchet.data.ProjectLink
import ru.utp.webuchet.data.ProjectPayment
import ru.utp.webuchet.data.ProjectReminders
import ru.utp.webuchet.data.ProjectTask
import ru.utp.webuchet.data.UpdateSessionStore
import ru.utp.webuchet.data.WorkProject
import ru.utp.webuchet.data.WorkStatus
import ru.utp.webuchet.data.formatMoney
import ru.utp.webuchet.data.normalizePhoneKey
import ru.utp.webuchet.data.normalizeWebsite
import ru.utp.webuchet.data.parseMoneyKopecks
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val Canvas = Color(0xFFF6F4EF)
private val Ink = Color(0xFF222D35)
private val Muted = Color(0xFF67747A)
private val Teal = Color(0xFF4E766F)
private val PaleTeal = Color(0xFFE5EFEC)
private val Amber = Color(0xFFB57739)
private val PaleAmber = Color(0xFFF5EBDD)
private val Border = Color(0xFFE5E2DB)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = LocalDatabase(this)
        val backupManager = LocalBackupManager(this)
        val updateSessionStore = UpdateSessionStore(this)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Teal,
                    onPrimary = Color.White,
                    secondary = Amber,
                    background = Canvas,
                    surface = Color.White,
                    onSurface = Ink,
                    onBackground = Ink,
                    outline = Border,
                ),
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = Canvas) {
                    WebUchetApp(database, backupManager, updateSessionStore)
                }
            }
        }
    }
}

private data class LoadedWorkspace(
    val projects: List<WorkProject>,
    val payments: List<ProjectPayment>,
    val expenses: List<ProjectExpense>,
    val tasks: List<ProjectTask>,
    val links: List<ProjectLink>,
    val monthSummary: MonthlyCashSummary,
)

private data class LoadedProjectDetails(
    val payments: List<ProjectPayment>,
    val expenses: List<ProjectExpense>,
    val tasks: List<ProjectTask>,
    val links: List<ProjectLink>,
)

private enum class MainTab(val label: String, val mark: String) {
    OVERVIEW("Обзор", "⌂"),
    PROJECTS("Проекты", "▤"),
    BACKUP("Копия", "↥"),
}

@Composable
private fun WebUchetApp(
    database: LocalDatabase,
    backupManager: LocalBackupManager,
    updateSessionStore: UpdateSessionStore,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var projects by remember { mutableStateOf(emptyList<WorkProject>()) }
    var payments by remember { mutableStateOf(emptyList<ProjectPayment>()) }
    var expenses by remember { mutableStateOf(emptyList<ProjectExpense>()) }
    var tasks by remember { mutableStateOf(emptyList<ProjectTask>()) }
    var links by remember { mutableStateOf(emptyList<ProjectLink>()) }
    var monthSummary by remember { mutableStateOf(MonthlyCashSummary(0, 0)) }
    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var currentTab by remember { mutableStateOf(MainTab.OVERVIEW) }
    var search by remember { mutableStateOf("") }
    var showProjectForm by remember { mutableStateOf(false) }
    var showPaymentForm by remember { mutableStateOf(false) }
    var deletePaymentId by remember { mutableStateOf<String?>(null) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePassphrase by remember { mutableStateOf("") }
    var showExportPassphraseDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var confirmExportPassphrase by remember { mutableStateOf("") }
    var selectedReceiptUri by remember { mutableStateOf<Uri?>(null) }

    suspend fun reload() {
        val selectedId = selectedProjectId
        val data = withContext(Dispatchers.IO) {
            LoadedWorkspace(
                projects = database.listProjects(),
                payments = selectedId?.let(database::listPayments).orEmpty(),
                expenses = selectedId?.let(database::listProjectExpenses).orEmpty(),
                tasks = selectedId?.let(database::listProjectTasks).orEmpty(),
                links = selectedId?.let(database::listProjectLinks).orEmpty(),
                monthSummary = database.currentMonthCashSummary(),
            )
        }
        projects = data.projects
        payments = data.payments
        expenses = data.expenses
        tasks = data.tasks
        links = data.links
        monthSummary = data.monthSummary
    }

    suspend fun saveLocalBackup() {
        withContext(Dispatchers.IO) { backupManager.writeLatest(database) }
    }

    suspend fun refreshAfterChange(successMessage: String) {
        reload()
        val backupFailure = runCatching { saveLocalBackup() }.exceptionOrNull()
        snackbar.showSnackbar(
            if (backupFailure == null) successMessage
            else "$successMessage Не удалось обновить резервную копию: ${backupFailure.message ?: "проверьте свободное место"}"
        )
    }

    LaunchedEffect(Unit) {
        reload()
        runCatching { saveLocalBackup() }
        withContext(Dispatchers.IO) { ProjectReminders.rescheduleAll(context, database) }
    }
    LaunchedEffect(selectedProjectId) {
        val projectId = selectedProjectId
        val detailData = withContext(Dispatchers.IO) {
            LoadedProjectDetails(
                payments = projectId?.let(database::listPayments).orEmpty(),
                expenses = projectId?.let(database::listProjectExpenses).orEmpty(),
                tasks = projectId?.let(database::listProjectTasks).orEmpty(),
                links = projectId?.let(database::listProjectLinks).orEmpty(),
            )
        }
        payments = detailData.payments
        expenses = detailData.expenses
        tasks = detailData.tasks
        links = detailData.links
    }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        selectedReceiptUri = uri
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            val selectedPassphrase = exportPassphrase
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { backupManager.exportEncryptedTo(uri, database, selectedPassphrase) }
                }
                exportPassphrase = ""
                confirmExportPassphrase = ""
                snackbar.showSnackbar(result.fold({ "Зашифрованная копия сохранена в выбранную папку." }, { "Не удалось сохранить копию: ${it.message ?: "ошибка файла"}" }))
            }
        } else {
            exportPassphrase = ""
            confirmExportPassphrase = ""
        }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            restorePassphrase = ""
            restoreUri = uri
        }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) scope.launch {
            snackbar.showSnackbar("Напоминание сохранено в приложении, но Android не разрешил показывать уведомления.")
        }
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val selectedProject = projects.firstOrNull { it.id == selectedProjectId }
    val visibleProjects = projects.filter { project ->
        val query = search.trim().lowercase(Locale.getDefault())
        query.isBlank() || listOf(project.title, project.clientName, project.phone, project.website)
            .any { it.lowercase(Locale.getDefault()).contains(query) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets.navigationBars,
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab && selectedProjectId == null,
                        onClick = {
                            selectedProjectId = null
                            currentTab = tab
                        },
                        icon = { Text(tab.mark, fontWeight = FontWeight.Bold) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
        containerColor = Canvas,
    ) { insets ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppHeader()
            AppUpdateFeature(
                sessionStore = updateSessionStore,
                visible = currentTab == MainTab.BACKUP,
            )
            when {
                selectedProjectId != null && selectedProject != null -> {
                    ProjectDetails(
                        project = selectedProject,
                        payments = payments,
                        expenses = expenses,
                        tasks = tasks,
                        links = links,
                        onBack = { selectedProjectId = null },
                        onStatusChange = { status ->
                            scope.launch {
                                val updated = withContext(Dispatchers.IO) {
                                    database.setProjectStatus(selectedProject.id, status)
                                    database.getProject(selectedProject.id)
                                }
                                updated?.let { ProjectReminders.schedule(context, it) }
                                refreshAfterChange("Статус проекта обновлён.")
                            }
                        },
                        onSavePlan = { deadlineAt, nextAction, nextActionAt, notes ->
                            scope.launch {
                                val updated = withContext(Dispatchers.IO) {
                                    database.updateProjectPlan(selectedProject.id, deadlineAt, nextAction, nextActionAt, notes)
                                    database.getProject(selectedProject.id)
                                }
                                updated?.let { project ->
                                    ProjectReminders.schedule(context, project)
                                    if (ProjectReminders.hasUpcomingReminder(project)) requestNotificationPermissionIfNeeded()
                                }
                                refreshAfterChange("План проекта сохранён.")
                            }
                        },
                        onAddTask = { title ->
                            scope.launch {
                                withContext(Dispatchers.IO) { database.addProjectTask(selectedProject.id, title) }
                                refreshAfterChange("Задача добавлена.")
                            }
                        },
                        onToggleTask = { taskId, completed ->
                            scope.launch {
                                withContext(Dispatchers.IO) { database.setProjectTaskCompleted(taskId, completed) }
                                refreshAfterChange(if (completed) "Задача выполнена." else "Задача возвращена в работу.")
                            }
                        },
                        onDeleteTask = { taskId ->
                            scope.launch {
                                withContext(Dispatchers.IO) { database.deleteProjectTask(taskId) }
                                refreshAfterChange("Задача удалена.")
                            }
                        },
                        onAddExpense = { title, amount ->
                            scope.launch {
                                withContext(Dispatchers.IO) { database.addProjectExpense(selectedProject.id, title, amount) }
                                refreshAfterChange("Расход записан.")
                            }
                        },
                        onDeleteExpense = { expenseId ->
                            scope.launch {
                                withContext(Dispatchers.IO) { database.deleteProjectExpense(expenseId) }
                                refreshAfterChange("Расход удалён.")
                            }
                        },
                        onSaveNotes = { notes ->
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    database.updateProjectPlan(
                                        selectedProject.id,
                                        selectedProject.deadlineAt,
                                        selectedProject.nextAction,
                                        selectedProject.nextActionAt,
                                        notes,
                                    )
                                }
                                refreshAfterChange("Заметка сохранена.")
                            }
                        },
                        onAddLink = { title, url ->
                            val normalized = normalizeWebsite(url)
                            if (normalized == null) {
                                scope.launch { snackbar.showSnackbar("Проверьте адрес ссылки.") }
                            } else {
                                scope.launch {
                                    withContext(Dispatchers.IO) { database.addProjectLink(selectedProject.id, title, normalized) }
                                    refreshAfterChange("Ссылка добавлена.")
                                }
                            }
                        },
                        onOpenLink = { url -> openWebsite(context, url) },
                        onDeleteLink = { linkId ->
                            scope.launch {
                                withContext(Dispatchers.IO) { database.deleteProjectLink(linkId) }
                                refreshAfterChange("Ссылка удалена.")
                            }
                        },
                        onAddPayment = { selectedReceiptUri = null; showPaymentForm = true },
                        onOpenReceipt = { payment -> openReceipt(context, payment.receiptPath, snackbar, scope) },
                        onDeletePayment = { paymentId -> deletePaymentId = paymentId },
                    )
                }
                currentTab == MainTab.OVERVIEW -> OverviewScreen(
                    projects = projects,
                    monthSummary = monthSummary,
                    onOpenProject = { selectedProjectId = it },
                    onAddProject = { showProjectForm = true },
                    onShowProjects = { currentTab = MainTab.PROJECTS },
                )
                currentTab == MainTab.PROJECTS -> ProjectsScreen(
                    projects = visibleProjects,
                    query = search,
                    onQueryChange = { search = it },
                    onOpenProject = { selectedProjectId = it },
                    onAddProject = { showProjectForm = true },
                )
                else -> BackupScreen(
                    onCreateBackup = { showExportPassphraseDialog = true },
                    onRestoreBackup = { importPicker.launch(arrayOf("application/octet-stream", "application/zip")) },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showProjectForm) {
        ProjectFormDialog(
            onDismiss = { showProjectForm = false },
            onSave = { name, phone, website, title, total ->
                if (name.isBlank() || phone.isBlank() || normalizePhoneKey(phone).length < 5 || title.isBlank() || total == null) {
                    scope.launch { snackbar.showSnackbar("Заполните ФИО, телефон, название проекта и корректную сумму.") }
                    return@ProjectFormDialog
                }
                val normalizedWebsite = normalizeWebsite(website)
                if (normalizedWebsite == null) {
                    scope.launch { snackbar.showSnackbar("Проверьте адрес сайта. Например: example.ru") }
                    return@ProjectFormDialog
                }
                scope.launch {
                    showProjectForm = false
                    val projectId = withContext(Dispatchers.IO) {
                        database.createProject(name, phone, normalizedWebsite, title, total)
                    }
                    selectedProjectId = projectId
                    currentTab = MainTab.PROJECTS
                    refreshAfterChange("Проект добавлен.")
                }
            },
        )
    }

    if (showPaymentForm && selectedProject != null) {
        PaymentFormDialog(
            onDismiss = { showPaymentForm = false; selectedReceiptUri = null },
            receiptName = selectedReceiptUri?.let { displayName(context, it) }.orEmpty(),
            onChoosePdf = { pdfPicker.launch(arrayOf("application/pdf")) },
            onSave = { amount, kind, note ->
                val kopecks = parseMoneyKopecks(amount)
                if (kopecks == null) {
                    scope.launch { snackbar.showSnackbar("Введите сумму больше нуля, например 15 000 или 15 000,50.") }
                    return@PaymentFormDialog
                }
                val pickedUri = selectedReceiptUri
                scope.launch {
                    showPaymentForm = false
                    selectedReceiptUri = null
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val receipt = pickedUri?.let { copyPdfIntoPrivateStorage(context, it) }
                            try {
                                database.addPayment(
                                    projectId = selectedProject.id,
                                    amountKopecks = kopecks,
                                    kind = kind,
                                    paidAt = System.currentTimeMillis(),
                                    note = note,
                                    receiptPath = receipt?.first.orEmpty(),
                                    receiptName = receipt?.second.orEmpty(),
                                )
                            } catch (failure: Exception) {
                                receipt?.first?.let { File(context.filesDir, it).delete() }
                                throw failure
                            }
                        }
                    }
                    result.fold(
                        { refreshAfterChange("Оплата записана.") },
                        { snackbar.showSnackbar("Не удалось сохранить оплату: ${it.message ?: "проверьте PDF и свободное место"}") },
                    )
                }
            },
        )
    }

    if (deletePaymentId != null) {
        AlertDialog(
            onDismissRequest = { deletePaymentId = null },
            title = { Text("Удалить эту оплату?") },
            text = { Text("Запись об оплате и прикреплённый PDF-чек будут удалены с телефона.") },
            confirmButton = {
                TextButton(onClick = {
                    val id = deletePaymentId ?: return@TextButton
                    deletePaymentId = null
                    scope.launch {
                        val oldPath = withContext(Dispatchers.IO) { database.deletePayment(id) }
                        oldPath?.let { File(context.filesDir, it).delete() }
                        refreshAfterChange("Оплата удалена.")
                    }
                }) { Text("Удалить", color = Color(0xFFAD493D)) }
            },
            dismissButton = { TextButton(onClick = { deletePaymentId = null }) { Text("Отмена") } },
        )
    }

    if (showExportPassphraseDialog) {
        AlertDialog(
            onDismissRequest = {
                showExportPassphraseDialog = false
                exportPassphrase = ""
                confirmExportPassphrase = ""
            },
            title = { Text("Защитить резервную копию") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Придумайте длинную парольную фразу и сохраните её отдельно. Без неё восстановить файл будет невозможно.")
                    OutlinedTextField(
                        value = exportPassphrase,
                        onValueChange = { exportPassphrase = it },
                        label = { Text("Парольная фраза") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    OutlinedTextField(
                        value = confirmExportPassphrase,
                        onValueChange = { confirmExportPassphrase = it },
                        label = { Text("Повторите фразу") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    Text(
                        "Минимум ${BackupEncryption.MIN_PASSPHRASE_LENGTH} символов. Приложение работает офлайн: эта фраза никуда не отправляется.",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = exportPassphrase.length >= BackupEncryption.MIN_PASSPHRASE_LENGTH &&
                        exportPassphrase == confirmExportPassphrase,
                    onClick = {
                        showExportPassphraseDialog = false
                        exportPicker.launch("ZhiznSamuraya-backup.wubak")
                    },
                ) { Text("Выбрать место") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showExportPassphraseDialog = false
                    exportPassphrase = ""
                    confirmExportPassphrase = ""
                }) { Text("Отмена") }
            },
        )
    }

    if (restoreUri != null) {
        AlertDialog(
            onDismissRequest = { restoreUri = null; restorePassphrase = "" },
            title = { Text("Заменить текущие данные?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Восстановление полностью заменит текущие проекты, оплаты и чеки. Сначала сохраните отдельную копию текущих записей, если хотите их оставить.")
                    OutlinedTextField(
                        value = restorePassphrase,
                        onValueChange = { restorePassphrase = it },
                        label = { Text("Парольная фраза для .wubak") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    Text("Для старого ZIP-архива оставьте поле пустым. Для новой зашифрованной копии пароль обязателен.", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val uri = restoreUri ?: return@TextButton
                    val selectedPassphrase = restorePassphrase
                    restoreUri = null
                    restorePassphrase = ""
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching { backupManager.restoreFrom(uri, database, selectedPassphrase) }
                        }
                        result.fold(
                            {
                                withContext(Dispatchers.IO) { ProjectReminders.rescheduleAll(context, database) }
                                selectedProjectId = null
                                reload()
                                snackbar.showSnackbar("Данные восстановлены на этом телефоне.")
                            },
                            { snackbar.showSnackbar("Не удалось восстановить архив: ${it.message ?: "файл повреждён"}") },
                        )
                    }
                }) { Text("Заменить данные") }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null; restorePassphrase = "" }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun AppHeader() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(
            painter = painterResource(R.drawable.ic_launcher),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)),
        )
        Column {
            Text("Жизнь самурая", style = MaterialTheme.typography.titleLarge, color = Ink, fontWeight = FontWeight.Bold)
            Text("проекты · оплаты", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}

@Composable
private fun OverviewScreen(
    projects: List<WorkProject>,
    monthSummary: MonthlyCashSummary,
    onOpenProject: (String) -> Unit,
    onAddProject: () -> Unit,
    onShowProjects: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val weekAhead = now + 7L * 24 * 60 * 60 * 1000
    val completedDebt = projects.filter { it.status == WorkStatus.COMPLETED }.sumOf { it.balanceKopecks }
    val allDebt = projects.sumOf { it.balanceKopecks }
    val inProgress = projects.count { it.status == WorkStatus.IN_PROGRESS }
    val completed = projects.count { it.status == WorkStatus.COMPLETED }
    val attentionProjects = projects.filter { project ->
        project.status == WorkStatus.IN_PROGRESS && (
            project.isOverdue ||
                project.deadlineAt?.let { it < weekAhead } == true ||
                project.nextActionAt?.let { it <= weekAhead } == true
            )
    }.sortedWith(
        compareBy<WorkProject> { if (it.isOverdue) 0 else 1 }
            .thenBy { listOfNotNull(it.nextActionAt, it.deadlineAt).minOrNull() ?: Long.MAX_VALUE },
    ).take(3)

    Text("Ваши проекты", style = MaterialTheme.typography.headlineSmall, color = Ink, fontWeight = FontWeight.Bold)
    Text("Учёт хранится только в приложении на этом устройстве.", color = Muted, style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricCard("В работе", inProgress.toString(), PaleTeal, Modifier.weight(1f))
        MetricCard("Готово", completed.toString(), PaleAmber, Modifier.weight(1f))
    }
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Осталось получить", color = Muted, style = MaterialTheme.typography.labelLarge)
            Text(formatMoney(allDebt), color = Ink, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("По готовым проектам: ${formatMoney(completedDebt)}", color = Amber, style = MaterialTheme.typography.bodyMedium)
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Движение денег · этот месяц", color = Ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            MoneyLine("Получено от клиентов", formatMoney(monthSummary.receivedKopecks))
            MoneyLine("Расходы", formatMoney(monthSummary.expensesKopecks))
            MoneyLine("Поступления минус расходы", formatMoney(monthSummary.netKopecks), emphasize = true)
            Text("По датам оплат и расходов за месяц; это денежный поток, а не прибыль проектов.", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (attentionProjects.isNotEmpty()) {
        Text("Сроки и ближайшие дела", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        attentionProjects.forEach { project ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onOpenProject(project.id) },
                colors = CardDefaults.cardColors(containerColor = if (project.isOverdue) PaleAmber else Color.White),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(project.title, color = Ink, fontWeight = FontWeight.SemiBold)
                    Text(project.clientName, color = Muted, style = MaterialTheme.typography.bodySmall)
                    when {
                        project.isOverdue -> Text("Срок просрочен · ${project.deadlineAt?.let(::formatProjectDate).orEmpty()}", color = Color(0xFFAD493D), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        project.nextActionAt != null && project.nextActionAt <= now -> Text("Пора: ${project.nextAction.ifBlank { "действие по проекту" }}", color = Amber, style = MaterialTheme.typography.bodySmall)
                        project.deadlineAt != null && project.deadlineAt < weekAhead -> Text("Срок: ${formatProjectDate(project.deadlineAt)}", color = Amber, style = MaterialTheme.typography.bodySmall)
                        project.nextActionAt != null -> Text("${project.nextAction.ifBlank { "Следующее действие" }} · ${formatProjectDateTime(project.nextActionAt)}", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    Button(onClick = onAddProject, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Text("＋  Новый проект")
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Недавние проекты", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        TextButton(onClick = onShowProjects) { Text("Все") }
    }
    if (projects.isEmpty()) EmptyState("Пока нет проектов", "Добавьте клиента и согласованную стоимость сайта.")
    projects.take(4).forEach { ProjectCard(it, onOpenProject) }
}

@Composable
private fun MetricCard(label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = tint), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, color = Muted, style = MaterialTheme.typography.bodySmall)
            Text(value, color = Ink, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ProjectsScreen(
    projects: List<WorkProject>,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenProject: (String) -> Unit,
    onAddProject: () -> Unit,
) {
    Text("Проекты", style = MaterialTheme.typography.headlineSmall, color = Ink, fontWeight = FontWeight.Bold)
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Поиск по клиенту, сайту или проекту") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
    )
    Button(onClick = onAddProject, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Text("＋  Новый проект")
    }
    if (projects.isEmpty()) EmptyState("Ничего не найдено", "Попробуйте изменить запрос или добавьте новый проект.")
    projects.forEach { ProjectCard(it, onOpenProject) }
}

@Composable
private fun ProjectCard(project: WorkProject, onOpenProject: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onOpenProject(project.id) },
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(project.title, modifier = Modifier.weight(1f), color = Ink, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                StatusPill(project.status)
            }
            Text(project.clientName, color = Muted, style = MaterialTheme.typography.bodyMedium)
            project.deadlineAt?.let { deadline ->
                Text(
                    "Срок ${formatProjectDate(deadline)}${if (project.isOverdue) " · просрочен" else ""}",
                    color = if (project.isOverdue) Color(0xFFAD493D) else Muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (project.nextAction.isNotBlank()) {
                Text("Далее: ${project.nextAction}", color = Ink, style = MaterialTheme.typography.bodySmall)
            }
            project.nextActionAt?.let { reminder ->
                Text("Напомнить ${formatProjectDateTime(reminder)}", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Стоимость ${formatMoney(project.totalKopecks)}", color = Muted, style = MaterialTheme.typography.bodySmall)
                Text("Остаток ${formatMoney(project.balanceKopecks)}", color = if (project.balanceKopecks > 0) Amber else Teal, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun StatusPill(status: WorkStatus) {
    val tint = if (status == WorkStatus.IN_PROGRESS) PaleTeal else PaleAmber
    val foreground = if (status == WorkStatus.IN_PROGRESS) Teal else Amber
    Surface(color = tint, shape = RoundedCornerShape(50)) {
        Text(status.label, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = foreground, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ProjectDetails(
    project: WorkProject,
    payments: List<ProjectPayment>,
    expenses: List<ProjectExpense>,
    tasks: List<ProjectTask>,
    links: List<ProjectLink>,
    onBack: () -> Unit,
    onStatusChange: (WorkStatus) -> Unit,
    onSavePlan: (Long?, String, Long?, String) -> Unit,
    onAddTask: (String) -> Unit,
    onToggleTask: (String, Boolean) -> Unit,
    onDeleteTask: (String) -> Unit,
    onAddExpense: (String, Long) -> Unit,
    onDeleteExpense: (String) -> Unit,
    onSaveNotes: (String) -> Unit,
    onAddLink: (String, String) -> Unit,
    onOpenLink: (String) -> Unit,
    onDeleteLink: (String) -> Unit,
    onAddPayment: () -> Unit,
    onOpenReceipt: (ProjectPayment) -> Unit,
    onDeletePayment: (String) -> Unit,
) {
    var statusMenu by remember(project.id) { mutableStateOf(false) }
    val context = LocalContext.current
    TextButton(onClick = onBack) { Text("←  Все проекты") }
    Text(project.title, style = MaterialTheme.typography.headlineSmall, color = Ink, fontWeight = FontWeight.Bold)
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(project.clientName, color = Ink, fontWeight = FontWeight.SemiBold)
            Text(project.phone, color = Muted)
            if (project.website.isNotBlank()) {
                Text(
                    project.website,
                    color = Teal,
                    modifier = Modifier.clickable { openWebsite(context, project.website) },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Статус: ", color = Muted)
                Box {
                    TextButton(onClick = { statusMenu = true }) { Text(project.status.label + "  ▾") }
                    DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                        WorkStatus.entries.forEach { status ->
                            DropdownMenuItem(text = { Text(status.label) }, onClick = { statusMenu = false; onStatusChange(status) })
                        }
                    }
                }
            }
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            MoneyLine("Стоимость проекта", formatMoney(project.totalKopecks))
            MoneyLine("Получено", formatMoney(project.paidKopecks))
            MoneyLine("Осталось оплатить", formatMoney(project.balanceKopecks), emphasize = true)
            if (project.overpaidKopecks > 0) Text("Переплата: ${formatMoney(project.overpaidKopecks)}", color = Teal, style = MaterialTheme.typography.bodySmall)
        }
    }
    ProjectPlanningCard(project, onSavePlan)
    ProjectChecklistCard(tasks, onAddTask, onToggleTask, onDeleteTask)
    ProjectExpensesCard(
        expenses = expenses,
        totalKopecks = project.expensesKopecks,
        plannedProfitKopecks = project.plannedProfitKopecks,
        plannedProfitMarginPercent = project.plannedProfitMarginPercent,
        onAdd = onAddExpense,
        onDelete = onDeleteExpense,
    )
    ProjectNotesCard(project.notes, onSaveNotes)
    ProjectLinksCard(links, onAddLink, onOpenLink, onDeleteLink)
    Button(onClick = onAddPayment, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Text("＋  Записать оплату")
    }
    Text("История оплат", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    if (payments.isEmpty()) EmptyState("Платежей пока нет", "Добавьте аванс или оплату — остаток пересчитается автоматически.")
    payments.forEach { payment ->
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(payment.kind.label, color = Ink, fontWeight = FontWeight.SemiBold)
                        Text(formatDate(payment.paidAt), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(formatMoney(payment.amountKopecks), color = Teal, fontWeight = FontWeight.Bold)
                }
                if (payment.note.isNotBlank()) Text(payment.note, color = Muted, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (payment.receiptPath.isNotBlank()) {
                        TextButton(onClick = { onOpenReceipt(payment) }) { Text("PDF-чек · ${payment.receiptName}") }
                    }
                    TextButton(onClick = { onDeletePayment(payment.id) }) { Text("Удалить", color = Color(0xFFAD493D)) }
                }
            }
        }
    }
}

@Composable
private fun MoneyLine(label: String, value: String, emphasize: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (emphasize) Ink else Muted, fontWeight = if (emphasize) FontWeight.SemiBold else FontWeight.Normal)
        Text(value, color = if (emphasize) Amber else Ink, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BackupScreen(onCreateBackup: () -> Unit, onRestoreBackup: () -> Unit) {
    Text("Резервная копия", style = MaterialTheme.typography.headlineSmall, color = Ink, fontWeight = FontWeight.Bold)
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Рабочие данные остаются на телефоне", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Клиенты, проекты, оплаты и чеки не синхронизируются с сайтом. Сайт используется только для проверки и загрузки обновления приложения после входа администратора; резервную копию .wubak вы по-прежнему создаёте и переносите вручную.",
                color = Muted,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Для резервной копии задаётся отдельная парольная фраза; сайт хранит только зашифрованный файл. Не теряйте фразу: без неё восстановление невозможно.",
                color = Teal,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    Button(onClick = onCreateBackup, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Text("Создать зашифрованную копию")
    }
    OutlinedButton(onClick = onRestoreBackup, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Text("Восстановить копию")
    }
    Text("Восстановление заменит текущие записи. Сначала сохраните отдельную копию, если хотите оставить их.", color = Muted, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun EmptyState(title: String, message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(message, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ProjectFormDialog(onDismiss: () -> Unit, onSave: (String, String, String, String, Long?) -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый проект") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FormField(name, { name = it }, "ФИО клиента")
                FormField(phone, { phone = it }, "Номер телефона", KeyboardType.Phone)
                FormField(website, { website = it }, "Адрес сайта (если уже есть)")
                FormField(title, { title = it }, "Название проекта")
                FormField(amount, { amount = it }, "Стоимость, ₽", KeyboardType.Decimal)
                Text("Телефон используется, чтобы связывать новые проекты с тем же клиентом.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name, phone, website, title, parseMoneyKopecks(amount)) }) { Text("Создать") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.94f),
    )
}

@Composable
private fun PaymentFormDialog(onDismiss: () -> Unit, receiptName: String, onChoosePdf: () -> Unit, onSave: (String, PaymentKind, String) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(PaymentKind.ADVANCE) }
    var kindMenu by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новая оплата") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                FormField(amount, { amount = it }, "Сумма, ₽", KeyboardType.Decimal)
                Box {
                    OutlinedButton(onClick = { kindMenu = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Text("Тип: ${kind.label}  ▾")
                    }
                    DropdownMenu(expanded = kindMenu, onDismissRequest = { kindMenu = false }) {
                        PaymentKind.entries.forEach { option ->
                            DropdownMenuItem(text = { Text(option.label) }, onClick = { kind = option; kindMenu = false })
                        }
                    }
                }
                FormField(note, { note = it }, "Комментарий (необязательно)")
                OutlinedButton(onClick = onChoosePdf, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text(if (receiptName.isBlank()) "Прикрепить PDF-чек" else "Выбран PDF: $receiptName")
                }
                Text("Чек хранится внутри приложения на этом телефоне.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(amount, kind, note) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.94f),
    )
}

@Composable
private fun FormField(value: String, onValueChange: (String) -> Unit, label: String, keyboardType: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(12.dp),
    )
}

private fun copyPdfIntoPrivateStorage(context: android.content.Context, uri: Uri): Pair<String, String> {
    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= MAX_PDF_BYTES) { "PDF-чек должен быть меньше 25 МБ." }
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    } ?: throw IllegalStateException("Не удалось открыть выбранный PDF.")
    require(bytes.size >= 5 && String(bytes, 0, 5, Charsets.US_ASCII) == "%PDF-") { "Выбранный файл не похож на PDF." }
    val name = displayName(context, uri).ifBlank { "chek.pdf" }.take(120)
    val directory = File(context.filesDir, "receipts").apply { mkdirs() }
    val file = File(directory, "${UUID.randomUUID()}.pdf")
    file.writeBytes(bytes)
    return "receipts/${file.name}" to name
}

private fun displayName(context: android.content.Context, uri: Uri): String =
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
    }.orEmpty()

private fun openReceipt(
    context: android.content.Context,
    relativePath: String,
    snackbar: SnackbarHostState,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    scope.launch {
        try {
            val file = File(context.filesDir, relativePath)
            require(file.canonicalPath.startsWith(File(context.filesDir, "receipts").canonicalPath + File.separator) && file.isFile)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            snackbar.showSnackbar("На телефоне нет приложения для просмотра PDF.")
        } catch (failure: Exception) {
            snackbar.showSnackbar(failure.message ?: "Не удалось открыть PDF-чек.")
        }
    }
}

private fun openWebsite(context: android.content.Context, value: String) {
    val normalized = normalizeWebsite(value) ?: return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)))
    } catch (_: Exception) {
        // The project data stays available even when no browser is installed.
    }
}

private fun formatDate(timeMillis: Long): String =
    SimpleDateFormat("d MMM yyyy", Locale("ru", "RU")).format(Date(timeMillis))

private const val MAX_PDF_BYTES = 25 * 1024 * 1024
