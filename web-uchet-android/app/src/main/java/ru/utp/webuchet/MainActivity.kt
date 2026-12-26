package ru.utp.webuchet

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collect
import ru.utp.webuchet.data.AppLockController
import ru.utp.webuchet.data.BackupEncryption
import ru.utp.webuchet.data.BackupHealthStore
import ru.utp.webuchet.data.BackupPassphraseStore
import ru.utp.webuchet.data.BackupSyncScheduler
import ru.utp.webuchet.data.SamuraiAutoSyncScheduler
import ru.utp.webuchet.data.SamuraiSyncCoordinator
import ru.utp.webuchet.data.ClientContact
import ru.utp.webuchet.data.ClientCredentials
import ru.utp.webuchet.data.ClientInteraction
import ru.utp.webuchet.data.ClientPipelineStage
import ru.utp.webuchet.data.ClientRecord
import ru.utp.webuchet.data.EstimateItem
import ru.utp.webuchet.data.EstimateStage
import ru.utp.webuchet.data.EstimatePdfGenerator
import ru.utp.webuchet.data.ProjectAttachmentType
import ru.utp.webuchet.data.LocalBackupManager
import ru.utp.webuchet.data.LocalDatabase
import ru.utp.webuchet.data.MonthlyCashEvent
import ru.utp.webuchet.data.MonthlyCashEventKind
import ru.utp.webuchet.data.summarizeMonthlyCash
import ru.utp.webuchet.data.OverviewReminder
import ru.utp.webuchet.data.PersonalReminders
import ru.utp.webuchet.data.PleasantSounds
import ru.utp.webuchet.data.ReminderRepeatRule
import ru.utp.webuchet.data.PaymentKind
import ru.utp.webuchet.data.PickedContact
import ru.utp.webuchet.data.ProjectAttachment
import ru.utp.webuchet.data.ProjectAttachmentStorage
import ru.utp.webuchet.data.ProjectDeadlineFilter
import ru.utp.webuchet.data.ProjectExpense
import ru.utp.webuchet.data.ProjectLink
import ru.utp.webuchet.data.ProjectPayment
import ru.utp.webuchet.data.ProjectReminders
import ru.utp.webuchet.data.ProjectWebsiteMonitorScheduler
import ru.utp.webuchet.data.ProjectTask
import ru.utp.webuchet.data.ProjectTimeEntry
import ru.utp.webuchet.data.ServiceRenewal
import ru.utp.webuchet.data.UpdateSessionStore
import ru.utp.webuchet.data.WorkProject
import ru.utp.webuchet.data.WorkStatus
import ru.utp.webuchet.data.formatMoney
import ru.utp.webuchet.data.matchesProjectDeadlineFilter
import ru.utp.webuchet.data.matchesProjectSearch
import ru.utp.webuchet.data.normalizePhoneKey
import ru.utp.webuchet.data.normalizeWebsite
import ru.utp.webuchet.data.parseMoneyKopecks
import ru.utp.webuchet.data.readPickedContact
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle

private val Canvas get() = SamuraiThemeRuntime.palette.canvas
private val Ink get() = SamuraiThemeRuntime.palette.ink
private val Muted get() = SamuraiThemeRuntime.palette.muted
private val Teal get() = SamuraiThemeRuntime.palette.primary
private val PaleTeal get() = SamuraiThemeRuntime.palette.softPrimary
private val Amber get() = SamuraiThemeRuntime.palette.secondary
private val PaleAmber get() = SamuraiThemeRuntime.palette.softSecondary
private val Danger get() = SamuraiThemeRuntime.palette.danger
private val SoftSurface get() = SamuraiThemeRuntime.palette.softSurface
private val Success get() = SamuraiThemeRuntime.palette.success
private val SoftSuccess get() = SamuraiThemeRuntime.palette.softSuccess
private const val OVERVIEW_REMINDER_PAGE_SIZE = 12

private sealed class DatabaseStartupState {
    object Loading : DatabaseStartupState()
    object Failed : DatabaseStartupState()
    data class Ready(val database: LocalDatabase) : DatabaseStartupState()
}

class MainActivity : FragmentActivity() {
    private var databaseStartupState by mutableStateOf<DatabaseStartupState>(DatabaseStartupState.Loading)
    private var quickActionRequest by mutableStateOf<QuickActionRequest?>(null)
    private var databaseJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        quickActionRequest = quickActionFrom(intent)
        val backupManager = LocalBackupManager(applicationContext)
        val updateSessionStore = UpdateSessionStore(applicationContext)
        val backupPassphraseStore = BackupPassphraseStore(applicationContext)
        val appearanceStore = SamuraiAppearanceStore(applicationContext)
        SamuraiThemeRuntime.skin = appearanceStore.load()
        val appLock = (application as WebUchetApplication).appLock
        setContent {
            val palette = SamuraiThemeRuntime.palette
            MaterialTheme(colorScheme = palette.colorScheme()) {
                SideEffect {
                    window.statusBarColor = palette.canvas.toArgb()
                    window.navigationBarColor = palette.canvas.toArgb()
                    WindowInsetsControllerCompat(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !palette.isDark
                        isAppearanceLightNavigationBars = !palette.isDark
                    }
                }
                Surface(modifier = Modifier.fillMaxSize(), color = palette.canvas) {
                    when (val state = databaseStartupState) {
                        DatabaseStartupState.Loading -> DatabaseStartupScreen(loading = true, onRetry = ::openLocalDatabase)
                        DatabaseStartupState.Failed -> DatabaseStartupScreen(loading = false, onRetry = ::openLocalDatabase)
                        is DatabaseStartupState.Ready -> AppLockGate(appLock) {
                            WebUchetApp(
                                state.database, backupManager, updateSessionStore, backupPassphraseStore, appLock, appearanceStore,
                                quickActionRequest = quickActionRequest,
                                onQuickActionConsumed = { quickActionRequest = null },
                            )
                        }
                    }
                }
            }
        }
        openLocalDatabase()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        quickActionRequest = quickActionFrom(intent)
    }

    private fun quickActionFrom(intent: Intent): QuickActionRequest? = when (intent.action) {
        SamuraiQuickAddWidgetProvider.ACTION_QUICK_ADD_CLIENT -> QuickActionRequest(SamuraiQuickAction.CLIENT, System.nanoTime())
        SamuraiQuickAddWidgetProvider.ACTION_QUICK_ADD_REMINDER -> QuickActionRequest(SamuraiQuickAction.REMINDER, System.nanoTime())
        else -> null
    }

    private fun openLocalDatabase() {
        if (databaseJob?.isActive == true) return
        databaseStartupState = DatabaseStartupState.Loading
        databaseJob = lifecycleScope.launch {
            try {
                val database = withContext(Dispatchers.IO) {
                    (application as WebUchetApplication).localDatabase()
                }
                databaseStartupState = DatabaseStartupState.Ready(database)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                databaseStartupState = DatabaseStartupState.Failed
            }
        }
    }
}

@Composable
private fun DatabaseStartupScreen(loading: Boolean, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Жизнь самурая", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        if (loading) {
            CircularProgressIndicator()
            Spacer(Modifier.height(14.dp))
            Text("Открываем защищённые данные. Первый запуск после обновления может занять немного времени.", color = Muted)
        } else {
            Text("Не удалось открыть защищённую базу данных.", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text("Данные не удалены. Повторите запуск; если ошибка сохранится, восстановите копию .wubak. Не удаляйте данные приложения.", color = Muted)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry, shape = RoundedCornerShape(12.dp)) { Text("Повторить") }
        }
    }
}

/**
 * Shows the lock screen until the PIN or biometrics unlock the app. While the lock is active the
 * workspace is not composed, so client data is not rendered into the app-switcher preview either
 * (Android 13+ additionally masks the recents thumbnail while a PIN is set).
 */
@Composable
private fun AppLockGate(appLock: AppLockController, content: @Composable () -> Unit) {
    val saveableState = rememberSaveableStateHolder()
    val hasPin = appLock.settings.hasPin
    val activity = LocalContext.current.findFragmentActivity()
    LaunchedEffect(hasPin) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && activity != null) {
            activity.setRecentsScreenshotEnabled(!hasPin)
        }
    }
    if (appLock.isLocked) {
        LockScreen(appLock)
    } else {
        saveableState.SaveableStateProvider("workspace") { content() }
    }
}

private data class LoadedWorkspace(
    val clients: List<ClientRecord>,
    val clientContacts: List<ClientContact>,
    val projects: List<WorkProject>,
    val overviewReminders: List<OverviewReminder>,
    val personalReminders: List<ru.utp.webuchet.data.PersonalReminder>,
    val hasMoreOverviewReminders: Boolean,
    val payments: List<ProjectPayment>,
    val expenses: List<ProjectExpense>,
    val tasks: List<ProjectTask>,
    val links: List<ProjectLink>,
    val attachments: List<ProjectAttachment>,
    val interactions: List<ClientInteraction>,
    val renewals: List<ServiceRenewal>,
    val estimateItems: List<EstimateItem>,
    val timeEntries: List<ProjectTimeEntry>,
    val activeTimeEntry: ProjectTimeEntry?,
)

private data class LoadedProjectDetails(
    val clientId: String?,
    val payments: List<ProjectPayment>,
    val expenses: List<ProjectExpense>,
    val tasks: List<ProjectTask>,
    val links: List<ProjectLink>,
    val attachments: List<ProjectAttachment>,
    val interactions: List<ClientInteraction>,
    val renewals: List<ServiceRenewal>,
    val estimateItems: List<EstimateItem>,
    val timeEntries: List<ProjectTimeEntry>,
    val activeTimeEntry: ProjectTimeEntry?,
    val clientCredentials: ClientCredentials,
    val clientCredentialsLoadFailed: Boolean,
)

private data class ProjectTemplate(val label: String, val projectTitle: String, val tasks: List<String>)

private val ProjectTemplates = listOf(
    ProjectTemplate("Сайт с нуля", "Создание сайта", listOf(
        "Уточнить требования и материалы", "Согласовать структуру и дизайн", "Собрать страницы сайта",
        "Проверить мобильную версию и формы", "Подключить домен и хостинг", "Передать проект клиенту",
    )),
    ProjectTemplate("Доработка сайта", "Доработка сайта", listOf(
        "Уточнить задачу и воспроизвести проблему", "Согласовать решение", "Внести изменения",
        "Проверить сайт на телефоне и компьютере", "Показать результат клиенту",
    )),
    ProjectTemplate("Технические работы", "Технические работы", listOf(
        "Сделать резервную копию", "Выполнить технические изменения", "Проверить сайт и основные функции",
        "Сообщить клиенту о результате",
    )),
    ProjectTemplate("Абонентское обслуживание", "Ежемесячное обслуживание сайта", listOf(
        "Проверить доступность сайта и формы", "Установить обновления и проверить резервную копию",
        "Проверить домен, хостинг и SSL", "Согласовать список работ с клиентом", "Отправить отчёт и зафиксировать оплату",
    )),
    ProjectTemplate("Перенос сайта", "Перенос сайта на новый хостинг", listOf(
        "Согласовать окно переноса и доступы", "Создать и проверить резервную копию",
        "Перенести файлы и базу данных", "Проверить DNS, SSL, формы и мобильную версию", "Получить подтверждение клиента",
    )),
    ProjectTemplate("SEO и контент", "SEO и обновление контента", listOf(
        "Согласовать список страниц и ключевые темы", "Подготовить тексты и метаданные",
        "Обновить страницы и внутренние ссылки", "Проверить отображение на телефоне", "Согласовать результат с клиентом",
    )),
)

private enum class MainTab(val label: String, val mark: String) {
    OVERVIEW("Сегодня", "⌂"),
    PROJECTS("Проекты", "▤"),
    CLIENTS("Клиенты", "◎"),
    MONEY("Деньги", "₽"),
    MORE("Ещё", "•••"),
    BACKUP("Копия", "↥"),
}

@Composable
private fun WebUchetApp(
    database: LocalDatabase,
    backupManager: LocalBackupManager,
    updateSessionStore: UpdateSessionStore,
    backupPassphraseStore: BackupPassphraseStore,
    appLock: AppLockController,
    appearanceStore: SamuraiAppearanceStore,
    quickActionRequest: QuickActionRequest?,
    onQuickActionConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val attachmentStorage = remember(context) { ProjectAttachmentStorage(context) }
    val backupHealthStore = remember(context) { BackupHealthStore(context) }
    val snackbar = remember { SnackbarHostState() }
    var clients by remember { mutableStateOf(emptyList<ClientRecord>()) }
    var clientContacts by remember { mutableStateOf(emptyList<ClientContact>()) }
    var projects by remember { mutableStateOf(emptyList<WorkProject>()) }
    var overviewReminders by remember { mutableStateOf(emptyList<OverviewReminder>()) }
    var personalReminders by remember { mutableStateOf(emptyList<ru.utp.webuchet.data.PersonalReminder>()) }
    var hasMoreOverviewReminders by remember { mutableStateOf(false) }
    var isLoadingMoreOverviewReminders by remember { mutableStateOf(false) }
    var payments by remember { mutableStateOf(emptyList<ProjectPayment>()) }
    var expenses by remember { mutableStateOf(emptyList<ProjectExpense>()) }
    var tasks by remember { mutableStateOf(emptyList<ProjectTask>()) }
    var links by remember { mutableStateOf(emptyList<ProjectLink>()) }
    var attachments by remember { mutableStateOf(emptyList<ProjectAttachment>()) }
    var interactions by remember { mutableStateOf(emptyList<ClientInteraction>()) }
    var renewals by remember { mutableStateOf(emptyList<ServiceRenewal>()) }
    var estimateItems by remember { mutableStateOf(emptyList<EstimateItem>()) }
    var timeEntries by remember { mutableStateOf(emptyList<ProjectTimeEntry>()) }
    var activeTimeEntry by remember { mutableStateOf<ProjectTimeEntry?>(null) }
    var lastVerifiedBackupAt by remember { mutableStateOf(backupHealthStore.lastVerifiedAt) }
    var clientCredentials by remember { mutableStateOf(ClientCredentials()) }
    var clientCredentialsForClientId by remember { mutableStateOf<String?>(null) }
    var clientCredentialsLoadFailed by remember { mutableStateOf(false) }
    var monthlyCashEvents by remember { mutableStateOf(emptyList<MonthlyCashEvent>()) }
    var loadedCashMonthKey by remember { mutableStateOf<String?>(null) }
    var cashReloadToken by remember { mutableStateOf(0) }
    var selectedCashMonthKey by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var selectedProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var clientSearch by rememberSaveable { mutableStateOf("") }
    var clientStageFilter by rememberSaveable { mutableStateOf("ALL") }
    var backupOpenedFromSettings by rememberSaveable { mutableStateOf(false) }
    var helpOpenedFromMore by rememberSaveable { mutableStateOf(false) }
    var currentTab by rememberSaveable(
        stateSaver = Saver(save = { it.name }, restore = { MainTab.valueOf(it) }),
    ) { mutableStateOf(MainTab.OVERVIEW) }
    var search by rememberSaveable { mutableStateOf("") }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var pickedContact by remember { mutableStateOf<PickedContact?>(null) }
    var showProjectForm by remember { mutableStateOf(false) }
    var showQuickClientDialog by remember { mutableStateOf(false) }
    var clientContactClientId by remember { mutableStateOf<String?>(null) }
    var showQuickReminderDialog by remember { mutableStateOf(false) }
    var showPersonalReminderDialog by remember { mutableStateOf(false) }
    var showClientAccessDialog by remember { mutableStateOf(false) }
    var showPaymentForm by remember { mutableStateOf(false) }
    var deletePaymentId by remember { mutableStateOf<String?>(null) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePassphrase by remember { mutableStateOf("") }
    var cloudRestoreFile by remember { mutableStateOf<File?>(null) }
    var cloudRestorePassphrase by remember { mutableStateOf("") }
    var cloudRestoreError by remember { mutableStateOf<String?>(null) }
    var dictatedNoteText by remember { mutableStateOf("") }
    var showExportPassphraseDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var confirmExportPassphrase by remember { mutableStateOf("") }
    var selectedReceiptUri by remember { mutableStateOf<Uri?>(null) }
    var attachmentProjectId by remember { mutableStateOf<String?>(null) }
    var projectStatusFilter by rememberSaveable { mutableStateOf("ALL") }
    var clientPipelineFilter by rememberSaveable { mutableStateOf("ALL") }
    var deadlineFilter by rememberSaveable { mutableStateOf(ProjectDeadlineFilter.ALL.name) }

    suspend fun reload() {
        val selectedId = selectedProjectId
        val data = withContext(Dispatchers.IO) {
            val selected = selectedId?.let(database::getProject)
            val reminderPage = database.listOverviewReminders(limit = OVERVIEW_REMINDER_PAGE_SIZE + 1)
            LoadedWorkspace(
                clients = database.listClients(),
                clientContacts = database.listClientContacts(),
                projects = database.listProjects(),
                overviewReminders = reminderPage.take(OVERVIEW_REMINDER_PAGE_SIZE),
                personalReminders = database.listPersonalReminders(),
                hasMoreOverviewReminders = reminderPage.size > OVERVIEW_REMINDER_PAGE_SIZE,
                payments = selectedId?.let(database::listPayments).orEmpty(),
                expenses = selectedId?.let(database::listProjectExpenses).orEmpty(),
                tasks = selectedId?.let(database::listProjectTasks).orEmpty(),
                links = selectedId?.let(database::listProjectLinks).orEmpty(),
                attachments = selectedId?.let(database::listProjectAttachments).orEmpty(),
                interactions = selected?.let { database.listClientInteractions(it.clientId) }.orEmpty(),
                renewals = selected?.let { database.listServiceRenewals(it.clientId) }.orEmpty(),
                estimateItems = selectedId?.let(database::listEstimateItems).orEmpty(),
                timeEntries = selectedId?.let(database::listProjectTimeEntries).orEmpty(),
                activeTimeEntry = database.activeProjectTimeEntry(),
            )
        }
        clients = data.clients
        clientContacts = data.clientContacts
        projects = data.projects
        overviewReminders = data.overviewReminders
        personalReminders = data.personalReminders
        hasMoreOverviewReminders = data.hasMoreOverviewReminders
        isLoadingMoreOverviewReminders = false
        payments = data.payments
        expenses = data.expenses
        tasks = data.tasks
        links = data.links
        attachments = data.attachments
        interactions = data.interactions
        renewals = data.renewals
        estimateItems = data.estimateItems
        timeEntries = data.timeEntries
        activeTimeEntry = data.activeTimeEntry
        cashReloadToken += 1
    }

    suspend fun loadMoreOverviewReminders() {
        if (!hasMoreOverviewReminders || isLoadingMoreOverviewReminders) return
        isLoadingMoreOverviewReminders = true
        try {
            val offset = overviewReminders.size
            val nextPage = withContext(Dispatchers.IO) {
                database.listOverviewReminders(
                    limit = OVERVIEW_REMINDER_PAGE_SIZE + 1,
                    offset = offset,
                )
            }
            overviewReminders = (overviewReminders + nextPage.take(OVERVIEW_REMINDER_PAGE_SIZE))
                .distinctBy(OverviewReminder::id)
            hasMoreOverviewReminders = nextPage.size > OVERVIEW_REMINDER_PAGE_SIZE
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            snackbar.showSnackbar("Не удалось загрузить остальные дела. Попробуйте ещё раз.")
        } finally {
            isLoadingMoreOverviewReminders = false
        }
    }

    suspend fun refreshAfterChange(successMessage: String) {
        reload()
        BackupSyncScheduler.scheduleIfConfigured(context)
        SamuraiAutoSyncScheduler.scheduleAfterLocalChange(context)
        snackbar.showSnackbar(successMessage)
    }

    LaunchedEffect(Unit) {
        reload()
        BackupSyncScheduler.scheduleIfConfigured(context)
        SamuraiAutoSyncScheduler.ensureScheduled(context)
        launch {
            SamuraiSyncCoordinator.workspaceUpdates.collect { reload() }
        }
        withContext(Dispatchers.IO) {
            ProjectReminders.rescheduleAll(context, database)
            PersonalReminders.rescheduleAll(context, database)
            ProjectWebsiteMonitorScheduler.rescheduleEnabled(context, database)
        }
    }
    LaunchedEffect(selectedCashMonthKey, cashReloadToken) {
        val monthKey = selectedCashMonthKey
        runCatching {
            val month = YearMonth.parse(monthKey)
            withContext(Dispatchers.IO) { database.listMonthlyCashEvents(monthStartAt(month)) }
        }.onSuccess { events ->
            monthlyCashEvents = events
            loadedCashMonthKey = monthKey
        }.onFailure {
            snackbar.showSnackbar("Не удалось загрузить календарь денег за выбранный месяц.")
        }
    }
    LaunchedEffect(quickActionRequest?.nonce) {
        when (quickActionRequest?.action) {
            SamuraiQuickAction.CLIENT -> {
                selectedProjectId = null
                currentTab = MainTab.OVERVIEW
                showSettings = false
                showHelp = false
                showQuickClientDialog = true
                onQuickActionConsumed()
            }
            SamuraiQuickAction.REMINDER -> {
                selectedProjectId = null
                currentTab = MainTab.OVERVIEW
                showSettings = false
                showHelp = false
                showQuickReminderDialog = true
                onQuickActionConsumed()
            }
            null -> Unit
        }
    }
    LaunchedEffect(selectedProjectId) {
        val projectId = selectedProjectId
        val detailData = withContext(Dispatchers.IO) {
            val clientId = projectId?.let(database::getProject)?.clientId
            val credentialsResult = clientId?.let { id -> runCatching { database.getClientCredentials(id) } }
            LoadedProjectDetails(
                clientId = clientId,
                payments = projectId?.let(database::listPayments).orEmpty(),
                expenses = projectId?.let(database::listProjectExpenses).orEmpty(),
                tasks = projectId?.let(database::listProjectTasks).orEmpty(),
                links = projectId?.let(database::listProjectLinks).orEmpty(),
                attachments = projectId?.let(database::listProjectAttachments).orEmpty(),
                interactions = clientId?.let(database::listClientInteractions).orEmpty(),
                renewals = clientId?.let(database::listServiceRenewals).orEmpty(),
                estimateItems = projectId?.let(database::listEstimateItems).orEmpty(),
                timeEntries = projectId?.let(database::listProjectTimeEntries).orEmpty(),
                activeTimeEntry = database.activeProjectTimeEntry(),
                clientCredentials = credentialsResult?.getOrNull() ?: ClientCredentials(),
                clientCredentialsLoadFailed = credentialsResult?.isFailure == true,
            )
        }
        payments = detailData.payments
        expenses = detailData.expenses
        tasks = detailData.tasks
        links = detailData.links
        attachments = detailData.attachments
        interactions = detailData.interactions
        renewals = detailData.renewals
        estimateItems = detailData.estimateItems
        timeEntries = detailData.timeEntries
        activeTimeEntry = detailData.activeTimeEntry
        clientCredentials = detailData.clientCredentials
        clientCredentialsForClientId = detailData.clientId
        clientCredentialsLoadFailed = detailData.clientCredentialsLoadFailed
        if (detailData.clientCredentialsLoadFailed) {
            snackbar.showSnackbar("Не удалось прочитать доступ REG.RU. Его можно заменить вручную или восстановить из резервной копии.")
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        appLock.endExternalFlow()
        selectedReceiptUri = uri
    }
    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        appLock.endExternalFlow()
        val projectId = attachmentProjectId
        attachmentProjectId = null
        if (uri != null && projectId != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val attachment = attachmentStorage.import(projectId, uri)
                        try {
                            database.addProjectAttachment(attachment)
                            attachment
                        } catch (failure: Exception) {
                            attachmentStorage.delete(attachment.relativePath)
                            throw failure
                        }
                    }
                }
                result.fold(
                    { refreshAfterChange("Файл добавлен к проекту.") },
                    { failure -> snackbar.showSnackbar("Не удалось добавить файл: ${failure.message ?: "проверьте формат и размер"}") },
                )
            }
        }
    }
    val pickPhoneIntent = remember {
        Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        appLock.endExternalFlow()
        val uri = result.data?.data
        if (uri != null) {
            scope.launch {
                val contact = withContext(Dispatchers.IO) { readPickedContact(context.contentResolver, uri) }
                if (contact == null) {
                    snackbar.showSnackbar("Не удалось прочитать выбранный номер. Выберите контакт ещё раз.")
                } else {
                    pickedContact = contact
                }
            }
        }
    }
    val speechRecognizer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        appLock.endExternalFlow()
        dictatedNoteText = if (result.resultCode == android.app.Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        } else ""
        if (dictatedNoteText.isBlank()) scope.launch { snackbar.showSnackbar("Не удалось распознать речь. Можно продолжить вводить заметку вручную.") }
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        appLock.endExternalFlow()
        if (uri != null) {
            val selectedPassphrase = exportPassphrase
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { backupManager.exportEncryptedTo(uri, database, selectedPassphrase) }
                }
                exportPassphrase = ""
                confirmExportPassphrase = ""
                result.fold(
                    onSuccess = {
                        lastVerifiedBackupAt = backupHealthStore.lastVerifiedAt
                        snackbar.showSnackbar("Копия сохранена и проверена — её можно восстановить.")
                    },
                    onFailure = { failure -> snackbar.showSnackbar("Не удалось сохранить копию: ${failure.message ?: "ошибка файла"}") },
                )
            }
        } else {
            exportPassphrase = ""
            confirmExportPassphrase = ""
        }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        appLock.endExternalFlow()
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

    // System pickers (contacts, PDF, backup file) briefly background the app; returning from them
    // should not trigger auto-lock, so the lock controller is told when such a flow starts and ends.
    fun launchExternalFlow(launch: () -> Unit) {
        appLock.beginExternalFlow()
        try {
            launch()
        } catch (failure: Exception) {
            appLock.endExternalFlow()
            scope.launch { snackbar.showSnackbar(failure.message ?: "Не удалось открыть системное окно.") }
        }
    }

    fun pickClientPhoneFromContacts() {
        launchExternalFlow { contactPicker.launch(pickPhoneIntent) }
    }

    fun startNoteDictation() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Продиктуйте заметку к проекту")
        }
        launchExternalFlow { speechRecognizer.launch(intent) }
    }

    fun chooseProjectAttachment(projectId: String) {
        attachmentProjectId = projectId
        launchExternalFlow {
            attachmentPicker.launch(arrayOf("application/pdf", "application/x-pdf", "application/octet-stream", "image/*"))
        }
    }

    fun launchClientIntent(intent: Intent, failureMessage: String) {
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            scope.launch { snackbar.showSnackbar(failureMessage) }
        }
    }

    fun shareEstimatePdf(attachment: ProjectAttachment, project: WorkProject) {
        try {
            val file = attachmentStorage.resolve(attachment.relativePath)
                ?: throw IllegalStateException("PDF-смета не найдена в защищённой папке проекта.")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Смета · ${project.title}")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Здравствуйте, ${project.clientName}. Направляю PDF-смету по проекту «${project.title}». Посмотрите, пожалуйста, и сообщите, если нужны уточнения.",
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                clipData = ClipData.newUri(context.contentResolver, attachment.displayName, uri)
            }
            launchClientIntent(
                Intent.createChooser(send, "Поделиться PDF-сметой").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                "Не удалось открыть список приложений для отправки PDF.",
            )
        } catch (failure: Exception) {
            scope.launch { snackbar.showSnackbar(failure.message ?: "Не удалось подготовить PDF для отправки.") }
        }
    }

    fun copyToClipboard(label: String, value: String) {
        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
        scope.launch { snackbar.showSnackbar("$label скопирован.") }
    }

    val selectedProject = projects.firstOrNull { it.id == selectedProjectId }
    val selectedDeadlineFilter = ProjectDeadlineFilter.entries.firstOrNull { it.name == deadlineFilter }
        ?: ProjectDeadlineFilter.ALL
    val visibleProjects = projects.filter { project ->
        val matchesQuery = matchesProjectSearch(project, search)
        val matchesStatus = when (projectStatusFilter) {
            "ACTIVE" -> project.status.isActive
            "COMPLETED" -> project.status == WorkStatus.COMPLETED
            else -> true
        }
        val matchesClientPipeline = clientPipelineFilter == "ALL" || project.clientPipelineStage.name == clientPipelineFilter
        val matchesDeadline = matchesProjectDeadlineFilter(project, selectedDeadlineFilter)
        matchesQuery && matchesStatus && matchesClientPipeline && matchesDeadline
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = WindowInsets.navigationBars,
        bottomBar = {
            NavigationBar(containerColor = SamuraiThemeRuntime.palette.surface) {
                MainTab.entries.filterNot { it == MainTab.BACKUP }.forEach { tab ->
                    NavigationBarItem(
                        selected = !showSettings && currentTab == tab,
                        onClick = {
                            selectedProjectId = null
                            showSettings = false
                            showHelp = false
                            currentTab = tab
                        },
                        icon = { Text(tab.mark, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                    )
                }
            }
        },
        containerColor = Canvas,
    ) { insets ->
        Column(modifier = Modifier.fillMaxSize().padding(insets)) {
            AppHeader(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                onOpenSettings = {
                    if (currentTab == MainTab.BACKUP) currentTab = MainTab.MORE
                    showSettings = true
                    showHelp = false
                    helpOpenedFromMore = false
                },
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showSettings) {
                    if (showHelp) {
                        HelpScreen(onBack = {
                            showHelp = false
                            if (helpOpenedFromMore) {
                                showSettings = false
                                helpOpenedFromMore = false
                            }
                        })
                    } else {
                        SettingsScreen(
                            appLock = appLock,
                            versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            currentSkin = SamuraiThemeRuntime.skin,
                            onSkinChange = { skin ->
                                appearanceStore.save(skin)
                                SamuraiThemeRuntime.skin = skin
                            },
                            onOpenBackup = {
                                backupOpenedFromSettings = true
                                showSettings = false
                                currentTab = MainTab.BACKUP
                            },
                            onOpenHelp = {
                                helpOpenedFromMore = false
                                showHelp = true
                            },
                            onBack = { showSettings = false },
                        )
                    }
                } else {
                    AppUpdateFeature(
                        sessionStore = updateSessionStore,
                        visible = currentTab == MainTab.BACKUP,
                        onSessionChanged = { hasSession ->
                            if (hasSession) BackupSyncScheduler.scheduleIfConfigured(context)
                            else BackupSyncScheduler.cancel(context)
                        },
                    )
                    when {
                        selectedProjectId != null && selectedProject != null -> {
                            ProjectDetails(
                                project = selectedProject,
                                payments = payments,
                                expenses = expenses,
                                tasks = tasks,
                                links = links,
                                attachments = attachments,
                                interactions = interactions,
                                renewals = renewals,
                                estimateItems = estimateItems,
                                timeEntries = timeEntries,
                                activeTimerProjectId = activeTimeEntry?.projectId,
                                clientCredentials = if (clientCredentialsForClientId == selectedProject.clientId) clientCredentials else ClientCredentials(),
                                clientCredentialsLoadFailed = clientCredentialsForClientId == selectedProject.clientId && clientCredentialsLoadFailed,
                                onBack = { selectedProjectId = null },
                                onEditClientAccess = { showClientAccessDialog = true },
                                onClientPipelineStageChange = { stage ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { database.setClientPipelineStage(selectedProject.clientId, stage) }
                                        refreshAfterChange("Этап клиента обновлён.")
                                    }
                                },
                                onStatusChange = { status ->
                                    scope.launch {
                                        val updated = withContext(Dispatchers.IO) {
                                            database.setProjectStatus(selectedProject.id, status)
                                            database.getProject(selectedProject.id)
                                        }
                                        updated?.let {
                                            if (selectedProject.status != WorkStatus.COMPLETED && status == WorkStatus.COMPLETED) PleasantSounds.playCompletion(context)
                                            ProjectReminders.schedule(context, it)
                                            if (it.websiteMonitoringEnabled && it.status.isActive) ProjectWebsiteMonitorScheduler.schedule(context, it.id)
                                            else ProjectWebsiteMonitorScheduler.cancel(context, it.id)
                                        }
                                        refreshAfterChange("Статус проекта обновлён.")
                                    }
                                },
                                onSavePlan = { deadlineAt, nextAction, nextActionAt, notes, plannedMinutes ->
                                    scope.launch {
                                        val updated = withContext(Dispatchers.IO) {
                                            database.updateProjectPlan(selectedProject.id, deadlineAt, nextAction, nextActionAt, notes, plannedMinutes)
                                            database.getProject(selectedProject.id)
                                        }
                                        updated?.let { project ->
                                            ProjectReminders.schedule(context, project)
                                            if (ProjectReminders.hasUpcomingReminder(project)) requestNotificationPermissionIfNeeded()
                                        }
                                        refreshAfterChange("План проекта сохранён.")
                                    }
                                },
                                onDictationStarted = ::startNoteDictation,
                                dictatedText = dictatedNoteText,
                                onDictatedTextConsumed = { dictatedNoteText = "" },
                                onEstimateStageChange = { stage ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { database.setEstimateStage(selectedProject.id, stage) }
                                        refreshAfterChange("Этап сметы обновлён.")
                                    }
                                },
                                onWebsiteMonitoringToggle = { enabled ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { database.setWebsiteMonitoringEnabled(selectedProject.id, enabled) }
                                        if (enabled && selectedProject.status.isActive) {
                                            ProjectWebsiteMonitorScheduler.schedule(context, selectedProject.id)
                                            requestNotificationPermissionIfNeeded()
                                        } else {
                                            ProjectWebsiteMonitorScheduler.cancel(context, selectedProject.id)
                                        }
                                        refreshAfterChange(if (enabled) "Проверка сайта включена." else "Проверка сайта выключена.")
                                    }
                                },
                                onWebsiteCheckNow = { ProjectWebsiteMonitorScheduler.checkNow(context, selectedProject.id) },
                                onAddTask = { title ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { database.addProjectTask(selectedProject.id, title) }
                                        refreshAfterChange("Задача добавлена.")
                                    }
                                },
                                onToggleTask = { taskId, completed ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { database.setProjectTaskCompleted(taskId, completed) }
                                        if (completed) PleasantSounds.playCompletion(context)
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
                                onAddAttachment = { chooseProjectAttachment(selectedProject.id) },
                                onOpenAttachment = { attachment ->
                                    openProjectAttachment(context, attachment, attachmentStorage, snackbar, scope)
                                },
                                onDeleteAttachment = { attachment ->
                                    scope.launch {
                                        val path = withContext(Dispatchers.IO) { database.deleteProjectAttachment(attachment.id) }
                                        path?.let(attachmentStorage::delete)
                                        refreshAfterChange("Файл удалён.")
                                    }
                                },
                                onAddInteraction = { summary, nextAction, reminderAt ->
                                    scope.launch {
                                        val interaction = withContext(Dispatchers.IO) {
                                            val id = database.addClientInteraction(selectedProject.clientId, summary, nextAction, reminderAt)
                                            database.listClientInteractions(selectedProject.clientId).firstOrNull { it.id == id }
                                        }
                                        interaction?.let { saved ->
                                            ProjectReminders.scheduleInteraction(context, saved, selectedProject.clientName)
                                            if (saved.reminderAt?.let { it > System.currentTimeMillis() } == true) requestNotificationPermissionIfNeeded()
                                        }
                                        refreshAfterChange("Запись общения сохранена.")
                                    }
                                },
                                onDeleteInteraction = { interaction ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { database.deleteClientInteraction(interaction.id) }
                                        ProjectReminders.cancelInteraction(context, interaction.id)
                                        refreshAfterChange("Запись общения удалена.")
                                    }
                                },
                                onAddRenewal = { serviceName, priceKopecks, dueAt, intervalMonths, notes ->
                                    scope.launch {
                                        val renewal = withContext(Dispatchers.IO) {
                                            val draft = ServiceRenewal("", selectedProject.clientId, serviceName, dueAt, priceKopecks, intervalMonths, notes)
                                            val id = database.addServiceRenewal(draft)
                                            draft.copy(id = id)
                                        }
                                        ProjectReminders.scheduleRenewal(context, renewal, selectedProject.clientName)
                                        if (ProjectReminders.hasUpcomingRenewalReminder(renewal)) requestNotificationPermissionIfNeeded()
                                        refreshAfterChange("Продление добавлено.")
                                    }
                                },
                                onDeleteRenewal = { renewal ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { database.deleteServiceRenewal(renewal.id) }
                                        ProjectReminders.cancelRenewal(context, renewal.id)
                                        refreshAfterChange("Продление удалено.")
                                    }
                                },
                                onRenewService = { renewal ->
                                    scope.launch {
                                        val updated = withContext(Dispatchers.IO) { database.markServiceRenewalComplete(renewal.id) }
                                        if (updated != null) {
                                            ProjectReminders.scheduleRenewal(context, updated, selectedProject.clientName)
                                            if (ProjectReminders.hasUpcomingRenewalReminder(updated)) requestNotificationPermissionIfNeeded()
                                            refreshAfterChange("Следующая дата продления обновлена.")
                                        } else {
                                            snackbar.showSnackbar("Не удалось продлить запись. Проверьте её интервал.")
                                        }
                                    }
                                },
                                onStartTimer = {
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            runCatching { database.startProjectTimer(selectedProject.id) }
                                        }
                                        result.fold(
                                            onSuccess = { refreshAfterChange("Учёт времени начат.") },
                                            onFailure = { failure -> snackbar.showSnackbar(failure.message ?: "Не удалось запустить таймер.") },
                                        )
                                    }
                                },
                                onStopTimer = { entry ->
                                    scope.launch {
                                        val stopped = withContext(Dispatchers.IO) { database.stopProjectTimer(entry.id) }
                                        refreshAfterChange(if (stopped) "Сессия времени сохранена." else "Таймер уже остановлен.")
                                    }
                                },
                                onAddEstimateItem = { title, amountKopecks ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { database.addEstimateItem(selectedProject.id, title, amountKopecks) }
                                        refreshAfterChange("Позиция добавлена в смету.")
                                    }
                                },
                                onDeleteEstimateItem = { item ->
                                    scope.launch {
                                        withContext(Dispatchers.IO) { database.deleteEstimateItem(item.id) }
                                        refreshAfterChange("Позиция удалена из сметы.")
                                    }
                                },
                                onCreateEstimatePdf = {
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            runCatching {
                                                val temporary = File.createTempFile("estimate-", ".pdf", context.cacheDir)
                                                try {
                                                    val savedItems = database.listEstimateItems(selectedProject.id)
                                                    EstimatePdfGenerator.write(temporary, selectedProject, savedItems)
                                                    val fileDate = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                                                    val attachment = attachmentStorage.importGeneratedPdf(
                                                        selectedProject.id,
                                                        temporary,
                                                        "Смета_$fileDate.pdf",
                                                    )
                                                    try {
                                                        database.addProjectAttachment(attachment)
                                                        attachment
                                                    } catch (failure: Exception) {
                                                        attachmentStorage.delete(attachment.relativePath)
                                                        throw failure
                                                    }
                                                } finally {
                                                    temporary.delete()
                                                }
                                            }
                                        }
                                        result.fold(
                                            onSuccess = { attachment ->
                                                refreshAfterChange("PDF прикреплён к проекту. Выберите приложение и отправьте смету вручную.")
                                                shareEstimatePdf(attachment, selectedProject)
                                            },
                                            onFailure = { failure -> snackbar.showSnackbar("Не удалось создать PDF-смету: ${failure.message ?: "ошибка файла"}") },
                                        )
                                    }
                                },
                                onCallClient = {
                                    launchClientIntent(
                                        Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", selectedProject.phone, null)),
                                        "Не удалось открыть приложение для звонков.",
                                    )
                                },
                                onMessageClient = {
                                    launchClientIntent(
                                        Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", selectedProject.phone, null)),
                                        "Не удалось открыть приложение для сообщений.",
                                    )
                                },
                                onCopyPhone = { copyToClipboard("Телефон", selectedProject.phone) },
                                onOpenClientMap = {
                                    val mapUri = Uri.parse("geo:0,0?q=${Uri.encode(selectedProject.clientAddress)}")
                                    launchClientIntent(Intent(Intent.ACTION_VIEW, mapUri), "Не удалось открыть карту.")
                                },
                                onCopyClientAddress = { copyToClipboard("Адрес", selectedProject.clientAddress) },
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
                        currentTab == MainTab.OVERVIEW -> TodayDashboardScreen(
                            clients = clients,
                            projects = projects,
                            agenda = overviewReminders,
                            hasMoreAgenda = hasMoreOverviewReminders,
                            isLoadingMoreAgenda = isLoadingMoreOverviewReminders,
                            onLoadMoreAgenda = { scope.launch { loadMoreOverviewReminders() } },
                            personalReminders = personalReminders,
                            onFinishPersonalReminder = { reminderId ->
                                scope.launch {
                                    withContext(Dispatchers.IO) { PersonalReminders.finish(context, database, reminderId) }
                                    PleasantSounds.playCompletion(context)
                                    reload()
                                    snackbar.showSnackbar("Напоминание отмечено как выполненное.")
                                }
                            },
                            onSnoozePersonalReminder = { reminderId ->
                                scope.launch {
                                    withContext(Dispatchers.IO) { PersonalReminders.snooze(context, database, reminderId) }
                                    reload()
                                    snackbar.showSnackbar("Напоминание отложено на 10 минут.")
                                }
                            },
                            onDeletePersonalReminder = { reminderId ->
                                scope.launch {
                                    withContext(Dispatchers.IO) { PersonalReminders.delete(context, database, reminderId) }
                                    reload()
                                    snackbar.showSnackbar("Напоминание удалено.")
                                }
                            },
                            lockEnabled = appLock.settings.hasPin,
                            onOpenProject = { selectedProjectId = it },
                            onAddClient = { showQuickClientDialog = true },
                            onAddReminder = { showQuickReminderDialog = true },
                            onAddPersonalReminder = { showPersonalReminderDialog = true },
                            onAddProject = { pickedContact = null; showProjectForm = true },
                            onOpenSettings = { showSettings = true },
                        )
                        currentTab == MainTab.PROJECTS -> ProjectsScreen(
                            projects = visibleProjects,
                            query = search,
                            statusFilter = projectStatusFilter,
                            onStatusFilterChange = { projectStatusFilter = it },
                            clientPipelineFilter = clientPipelineFilter,
                            onClientPipelineFilterChange = { clientPipelineFilter = it },
                            deadlineFilter = selectedDeadlineFilter,
                            onDeadlineFilterChange = { deadlineFilter = it.name },
                            onQueryChange = { search = it },
                            onOpenProject = { selectedProjectId = it },
                            onAddProject = { pickedContact = null; showProjectForm = true },
                        )
                        currentTab == MainTab.CLIENTS -> ClientDirectoryScreen(
                            clients = clients,
                            projects = projects,
                            contacts = clientContacts,
                            query = clientSearch,
                            onQueryChange = { clientSearch = it },
                            stageFilter = clientStageFilter,
                            onStageFilterChange = { clientStageFilter = it },
                            onOpenProject = { selectedProjectId = it },
                            onAddClient = { showQuickClientDialog = true },
                            onAddProject = { pickedContact = null; showProjectForm = true },
                            onAddContact = { clientId -> clientContactClientId = clientId },
                            onStageChange = { clientId, stage ->
                                scope.launch {
                                    withContext(Dispatchers.IO) { database.setClientPipelineStage(clientId, stage) }
                                    refreshAfterChange("Этап клиента обновлён.")
                                }
                            },
                            onCall = { phone ->
                                launchClientIntent(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)), "Не удалось открыть приложение для звонков.")
                            },
                            onMessage = { phone ->
                                launchClientIntent(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", phone, null)), "Не удалось открыть приложение для сообщений.")
                            },
                        )
                        currentTab == MainTab.MONEY -> MoneyDashboardScreen(
                            events = monthlyCashEvents.takeIf { loadedCashMonthKey == selectedCashMonthKey }.orEmpty(),
                            month = YearMonth.parse(selectedCashMonthKey),
                            loading = loadedCashMonthKey != selectedCashMonthKey,
                            totalDebtKopecks = projects.sumOf { it.balanceKopecks },
                            completedDebtKopecks = projects.filter { it.status == WorkStatus.COMPLETED }.sumOf { it.balanceKopecks },
                            onMonthChange = { selectedCashMonthKey = it.toString() },
                        )
                        currentTab == MainTab.MORE -> MoreHubScreen(
                            versionLabel = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            onOpenBackup = {
                                backupOpenedFromSettings = false
                                showSettings = false
                                currentTab = MainTab.BACKUP
                            },
                            onOpenSettings = {
                                helpOpenedFromMore = false
                                showSettings = true
                            },
                            onOpenHelp = {
                                helpOpenedFromMore = true
                                showSettings = true
                                showHelp = true
                            },
                        )
                        currentTab == MainTab.BACKUP -> BackupScreen(
                            database = database,
                            onWorkspaceChanged = {
                                scope.launch {
                                    reload()
                                    withContext(Dispatchers.IO) {
                                        ProjectReminders.rescheduleAll(context, database)
                                        ProjectWebsiteMonitorScheduler.rescheduleEnabled(context, database)
                                    }
                                }
                            },
                            sessionStore = updateSessionStore,
                            passphraseStore = backupPassphraseStore,
                            lastVerifiedAt = lastVerifiedBackupAt,
                            onBack = {
                                currentTab = MainTab.MORE
                                showSettings = backupOpenedFromSettings
                                backupOpenedFromSettings = false
                            },
                            onRemoteBackupReady = { file ->
                                cloudRestoreFile?.delete()
                                cloudRestoreFile = file
                                cloudRestorePassphrase = ""
                                cloudRestoreError = null
                            },
                            onCreateBackup = { showExportPassphraseDialog = true },
                            onRestoreBackup = {
                                launchExternalFlow { importPicker.launch(arrayOf("application/octet-stream", "application/zip")) }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showClientAccessDialog && selectedProject != null) {
        ClientAccessDialog(
            credentials = if (clientCredentialsForClientId == selectedProject.clientId) clientCredentials else ClientCredentials(),
            credentialsLoadFailed = clientCredentialsForClientId == selectedProject.clientId && clientCredentialsLoadFailed,
            onDismiss = { showClientAccessDialog = false },
            onSave = { login, password ->
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { database.saveClientCredentials(selectedProject.clientId, login, password) }
                    }
                    result.fold(
                        onSuccess = {
                            clientCredentials = ClientCredentials(login.trim(), password)
                            clientCredentialsForClientId = selectedProject.clientId
                            clientCredentialsLoadFailed = false
                            showClientAccessDialog = false
                            refreshAfterChange("Доступ REG.RU сохранён в зашифрованном виде.")
                        },
                        onFailure = { failure ->
                            snackbar.showSnackbar("Не удалось сохранить доступ: ${failure.message ?: "ошибка шифрования"}")
                        },
                    )
                }
            },
        )
    }

    if (showQuickClientDialog) {
        QuickClientDialog(
            onDismiss = { showQuickClientDialog = false },
            onSave = { name, phone, website, address ->
                val result = withContext(Dispatchers.IO) {
                    runCatching { database.createClient(name, phone, website, address) }
                }
                if (result.isSuccess) {
                    reload()
                    BackupSyncScheduler.scheduleIfConfigured(context)
                    SamuraiAutoSyncScheduler.scheduleAfterLocalChange(context)
                    null
                } else {
                    "Не удалось сохранить клиента. Возможно, номер уже используется — проверьте список клиентов и попробуйте снова."
                }
            },
            onSaved = { scope.launch { snackbar.showSnackbar("Клиент сохранён на телефоне.") } },
        )
    }

    if (showQuickReminderDialog) {
        QuickReminderDialog(
            projects = projects,
            onDismiss = { showQuickReminderDialog = false },
            onSave = { projectId, action, reminderAt ->
                val project = projects.firstOrNull { it.id == projectId }
                val interaction = try {
                    if (project == null) null else withContext(Dispatchers.IO) {
                        val interactionId = database.addClientInteraction(
                            clientId = project.clientId,
                            summary = "Быстрое напоминание",
                            nextAction = action,
                            reminderAt = reminderAt,
                        )
                        ClientInteraction(
                            id = interactionId,
                            clientId = project.clientId,
                            summary = "Быстрое напоминание",
                            happenedAt = System.currentTimeMillis(),
                            nextAction = action,
                            reminderAt = reminderAt,
                        )
                    }
                } catch (_: Exception) {
                    null
                }
                if (project == null || interaction == null) {
                    "Не удалось сохранить напоминание. Проверьте, что выбранный проект ещё существует."
                } else {
                    ProjectReminders.scheduleInteraction(context, interaction, project.clientName)
                    requestNotificationPermissionIfNeeded()
                    reload()
                    BackupSyncScheduler.scheduleIfConfigured(context)
                    null
                }
            },
            onSaved = { scope.launch { snackbar.showSnackbar("Напоминание сохранено отдельно и добавлено в план дня.") } },
        )
    }

    if (showPersonalReminderDialog) {
        PersonalReminderDialog(
            onDismiss = { showPersonalReminderDialog = false },
            onSave = { title, dueAt, repeatRule ->
                val saved = withContext(Dispatchers.IO) {
                    runCatching { database.addPersonalReminder(title, dueAt, repeatRule) }
                }
                saved.fold(
                    onSuccess = { reminder ->
                        PersonalReminders.schedule(context, reminder)
                        reload()
                        requestNotificationPermissionIfNeeded()
                        null
                    },
                    onFailure = { "Не удалось сохранить напоминание. Проверьте время и попробуйте ещё раз." },
                )
            },
            onSaved = { scope.launch { snackbar.showSnackbar("Личное напоминание сохранено.") } },
        )
    }

    if (showProjectForm) {
        ProjectFormDialog(
            clients = clients,
            pickedContact = pickedContact,
            onPickedContactConsumed = { pickedContact = null },
            onPickContact = ::pickClientPhoneFromContacts,
            onDismiss = { showProjectForm = false; pickedContact = null },
            onSave = { existingClientId, name, phone, website, address, login, password, title, total, initialTasks ->
                if (title.isBlank() || total == null || (existingClientId == null && (name.isBlank() || phone.isBlank() || normalizePhoneKey(phone).length < 5))) {
                    scope.launch { snackbar.showSnackbar("Заполните данные клиента, название проекта и корректную сумму.") }
                    return@ProjectFormDialog
                }
                val normalizedWebsite = if (existingClientId == null) normalizeWebsite(website) else ""
                if (existingClientId == null && normalizedWebsite == null) {
                    scope.launch { snackbar.showSnackbar("Проверьте адрес сайта. Например: example.ru") }
                    return@ProjectFormDialog
                }
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            if (existingClientId != null) {
                                database.createProjectForClient(existingClientId, title, total, initialTasks)
                            } else {
                                database.createProject(name, phone, normalizedWebsite.orEmpty(), address, login, password, title, total, initialTasks)
                            }
                        }
                    }
                    result.fold(
                        onSuccess = { projectId ->
                            showProjectForm = false
                            pickedContact = null
                            selectedProjectId = projectId
                            currentTab = MainTab.PROJECTS
                            refreshAfterChange("Проект добавлен.")
                        },
                        onFailure = { failure ->
                            snackbar.showSnackbar("Не удалось сохранить проект: ${failure.message ?: "ошибка шифрования"}")
                        },
                    )
                }
            },
        )
    }

    if (showPaymentForm && selectedProject != null) {
        PaymentFormDialog(
            onDismiss = { showPaymentForm = false; selectedReceiptUri = null },
            receiptName = selectedReceiptUri?.let { displayName(context, it) }.orEmpty(),
            onChoosePdf = { launchExternalFlow { pdfPicker.launch(arrayOf("application/pdf", "application/x-pdf", "application/octet-stream")) } },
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
                        { PleasantSounds.playCompletion(context); refreshAfterChange("Оплата записана.") },
                        { snackbar.showSnackbar("Не удалось сохранить оплату: ${it.message ?: "проверьте PDF и свободное место"}") },
                    )
                }
            },
        )
    }

    clientContactClientId?.let { clientId ->
        NewClientContactDialog(
            clientName = clients.firstOrNull { it.id == clientId }?.name ?: "Клиент",
            onDismiss = { clientContactClientId = null },
            onSave = { name, phone ->
                try {
                    withContext(Dispatchers.IO) { database.addClientContact(clientId, name, phone) }
                    ""
                } catch (failure: Exception) {
                    failure.message ?: "Не удалось сохранить дополнительный номер."
                }
            },
            onSaved = {
                scope.launch { refreshAfterChange("Дополнительный номер добавлен.") }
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
                }) { Text("Удалить", color = Danger) }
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
                        launchExternalFlow { exportPicker.launch("ZhiznSamuraya-backup.wubak") }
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
                                withContext(Dispatchers.IO) {
                                    ProjectReminders.rescheduleAll(context, database)
                                    ProjectWebsiteMonitorScheduler.rescheduleEnabled(context, database)
                                }
                                selectedProjectId = null
                                refreshAfterChange("Данные восстановлены на этом телефоне.")
                            },
                            { snackbar.showSnackbar("Не удалось восстановить архив: ${it.message ?: "файл повреждён"}") },
                        )
                    }
                }) { Text("Заменить данные") }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null; restorePassphrase = "" }) { Text("Отмена") } },
        )
    }

    cloudRestoreFile?.let { remoteFile ->
        AlertDialog(
            onDismissRequest = {
                remoteFile.delete()
                cloudRestoreFile = null
                cloudRestorePassphrase = ""
                cloudRestoreError = null
            },
            title = { Text("Восстановить копию с OneDash?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Это заменит все текущие проекты, оплаты и вложения на этом телефоне. Данные не объединяются. Сначала сохраните отдельную копию текущих записей, если хотите их оставить.")
                    OutlinedTextField(
                        value = cloudRestorePassphrase,
                        onValueChange = { cloudRestorePassphrase = it; cloudRestoreError = null },
                        label = { Text("Парольная фраза резервной копии") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    cloudRestoreError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Text("Файл загружен и сверена его контрольная сумма. Для расшифровки нужна та же фраза, что использовалась при создании копии.", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = cloudRestorePassphrase.isNotBlank(),
                    onClick = {
                        val selectedPassphrase = cloudRestorePassphrase
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching { backupManager.restoreEncryptedFile(remoteFile, database, selectedPassphrase) }
                            }
                            result.fold(
                                onSuccess = {
                                    remoteFile.delete()
                                    cloudRestoreFile = null
                                    cloudRestorePassphrase = ""
                                    cloudRestoreError = null
                                    withContext(Dispatchers.IO) {
                                        ProjectReminders.rescheduleAll(context, database)
                                        ProjectWebsiteMonitorScheduler.rescheduleEnabled(context, database)
                                    }
                                    selectedProjectId = null
                                    refreshAfterChange("Зашифрованная копия восстановлена на этом телефоне.")
                                },
                                onFailure = { failure ->
                                    cloudRestorePassphrase = ""
                                    cloudRestoreError = failure.message ?: "Не удалось расшифровать или восстановить копию."
                                },
                            )
                        }
                    },
                ) { Text("Заменить данные") }
            },
            dismissButton = {
                TextButton(onClick = {
                    remoteFile.delete()
                    cloudRestoreFile = null
                    cloudRestorePassphrase = ""
                    cloudRestoreError = null
                }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun AppHeader(modifier: Modifier = Modifier, onOpenSettings: () -> Unit) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(
            painter = painterResource(R.drawable.ic_launcher),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text("Жизнь самурая", style = MaterialTheme.typography.titleMedium, color = Ink, fontWeight = FontWeight.Bold)
            Text("РАБОЧАЯ МАСТЕРСКАЯ", style = MaterialTheme.typography.labelSmall, color = Muted, fontWeight = FontWeight.Medium)
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.semantics { contentDescription = "Настройки" },
        ) {
            Text("⚙", color = Teal, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun OverviewScreen(
    clients: List<ClientRecord>,
    projects: List<WorkProject>,
    agenda: List<OverviewReminder>,
    hasMoreAgenda: Boolean,
    isLoadingMoreAgenda: Boolean,
    onLoadMoreAgenda: () -> Unit,
    monthlyCashEvents: List<MonthlyCashEvent>,
    cashMonth: YearMonth,
    cashMonthLoading: Boolean,
    onCashMonthChange: (YearMonth) -> Unit,
    lockEnabled: Boolean,
    onOpenProject: (String) -> Unit,
    onAddClient: () -> Unit,
    onAddReminder: () -> Unit,
    onAddPersonalReminder: () -> Unit,
    onAddProject: () -> Unit,
    onShowProjects: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val completedDebt = projects.filter { it.status == WorkStatus.COMPLETED }.sumOf { it.balanceKopecks }
    val allDebt = projects.sumOf { it.balanceKopecks }
    val overdueItems = agenda.filter { it.isOverdueAt(now) }
    val todayItems = agenda.filter { !it.isOverdueAt(now) && it.isDueTodayAt(now) }
    val upcomingItems = agenda.filter { !it.isOverdueAt(now) && !it.isDueTodayAt(now) }
    var upcomingExpanded by rememberSaveable { mutableStateOf(false) }

    Text("Сегодня", style = MaterialTheme.typography.titleMedium, color = Ink, fontWeight = FontWeight.Bold)
    if (agenda.isEmpty()) {
        Text("На сегодня дел нет", color = Muted, style = MaterialTheme.typography.bodySmall)
    } else {
        if (overdueItems.isNotEmpty()) {
            Text("Просрочено · ${overdueItems.size}", color = Danger, fontWeight = FontWeight.Bold)
            overdueItems.forEach { ReminderAgendaCard(it, overdue = true, onOpenProject = onOpenProject) }
        }
        if (todayItems.isNotEmpty()) {
            Text("Сегодня · ${todayItems.size}", color = Ink, fontWeight = FontWeight.Bold)
            todayItems.forEach { ReminderAgendaCard(it, overdue = false, onOpenProject = onOpenProject) }
        } else {
            Text("На сегодня дел нет", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
    ProjectFocusQueue(projects = projects, onOpenProject = onOpenProject)
    HomeQuickActionsCard(
        onAddProject = onAddProject,
        onAddClient = onAddClient,
        onAddReminder = onAddReminder,
        onAddPersonalReminder = onAddPersonalReminder,
    )
    if (!lockEnabled) {
        Card(
            modifier = Modifier.fillMaxWidth().clickable { onOpenSettings() },
            colors = CardDefaults.cardColors(containerColor = PaleTeal),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text("🔒 Включить ПИН-код", Modifier.padding(12.dp), color = Ink, fontWeight = FontWeight.SemiBold)
        }
    }
    if (upcomingItems.isNotEmpty() || hasMoreAgenda || isLoadingMoreAgenda) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface),
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable { upcomingExpanded = !upcomingExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (upcomingItems.isEmpty()) "Ещё дела" else "Дальше · ближайшие 30 дней", color = Ink, fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            isLoadingMoreAgenda -> "Загружаем…"
                            upcomingExpanded -> "Свернуть"
                            upcomingItems.isEmpty() -> "Открыть"
                            else -> "${upcomingItems.size}${if (hasMoreAgenda) "+" else ""}"
                        },
                        color = Teal,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                if (upcomingExpanded) {
                    upcomingItems.forEach { ReminderAgendaCard(it, overdue = false, onOpenProject = onOpenProject) }
                    if (hasMoreAgenda || isLoadingMoreAgenda) {
                        OutlinedButton(
                            onClick = onLoadMoreAgenda,
                            enabled = !isLoadingMoreAgenda,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (isLoadingMoreAgenda) "Загружаем…" else "Показать ещё дела")
                        }
                    }
                }
            }
        }
    }
    MonthlyCashCalendarCard(
        events = monthlyCashEvents,
        month = cashMonth,
        loading = cashMonthLoading,
        totalDebtKopecks = allDebt,
        completedDebtKopecks = completedDebt,
        onMonthChange = onCashMonthChange,
    )
    ClientPipelineSummary(clients)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Недавние проекты", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        TextButton(onClick = onShowProjects) { Text("Все") }
    }
    if (projects.isEmpty()) EmptyState("Пока нет проектов", "")
    projects.take(4).forEach { ProjectCard(it, onOpenProject) }
}

@Composable
private fun MonthlyCashCalendarCard(
    events: List<MonthlyCashEvent>,
    month: YearMonth,
    loading: Boolean,
    totalDebtKopecks: Long,
    completedDebtKopecks: Long,
    onMonthChange: (YearMonth) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val snapshot = summarizeMonthlyCash(events)
    val expectedTotal = snapshot.expectedProjectCollectionsKopecks + snapshot.serviceRenewalsKopecks
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Деньги", color = Ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(if (expanded) "Свернуть" else "Календарь", color = Teal, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
            MoneyLine("Осталось получить", formatMoney(totalDebtKopecks), emphasize = true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("По готовым", color = Muted, style = MaterialTheme.typography.bodySmall)
                Text(formatMoney(completedDebtKopecks), color = Amber, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Поток · ${monthTitle(month)}", color = Muted, style = MaterialTheme.typography.bodySmall)
                Text(if (loading) "…" else formatMoney(snapshot.actual.netKopecks), color = Ink, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("План · не гарантия", color = Muted, style = MaterialTheme.typography.bodySmall)
                Text(if (loading) "…" else formatMoney(expectedTotal), color = Amber, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            if (expanded) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { onMonthChange(month.minusMonths(1)) }) { Text("‹ Раньше") }
                    Text(monthTitle(month), color = Ink, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { onMonthChange(month.plusMonths(1)) }) { Text("Дальше ›") }
                }
                MoneyLine("Получено по записям", if (loading) "…" else formatMoney(snapshot.actual.receivedKopecks))
                MoneyLine("Фактические расходы", if (loading) "…" else formatMoney(snapshot.actual.expensesKopecks))
                MoneyLine("Денежный поток", if (loading) "…" else formatMoney(snapshot.actual.netKopecks), emphasize = true)
                MoneyLine("Остатки по проектам со сроком в месяце", if (loading) "…" else formatMoney(snapshot.expectedProjectCollectionsKopecks))
                MoneyLine("Плановые продления", if (loading) "…" else formatMoney(snapshot.serviceRenewalsKopecks))
                Text("Ожидаемые суммы — не гарантия", color = Muted, style = MaterialTheme.typography.labelSmall)
                when {
                    loading -> Text("Загружаем календарь…", color = Muted, style = MaterialTheme.typography.bodySmall)
                    events.isEmpty() -> Text("На этот месяц пока нет оплат, расходов, долгов со сроком или продлений.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    else -> {
                        Text("По датам", color = Ink, fontWeight = FontWeight.SemiBold)
                        events.takeLast(40).forEach { event ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(formatProjectDate(event.occurredAt), color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.34f))
                                Column(Modifier.weight(0.66f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(event.title, color = Ink, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(event.detail, color = Muted, style = MaterialTheme.typography.labelSmall)
                                    val signedAmount = if (event.kind == MonthlyCashEventKind.EXPENSE) -event.amountKopecks else event.amountKopecks
                                    Text(
                                        "${if (event.kind.expected) "План · " else ""}${formatMoney(signedAmount)}",
                                        color = when (event.kind) {
                                            MonthlyCashEventKind.EXPENSE -> Danger
                                            MonthlyCashEventKind.PROJECT_BALANCE, MonthlyCashEventKind.SERVICE_RENEWAL -> Amber
                                            MonthlyCashEventKind.PAYMENT -> Teal
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        if (events.size > 40) Text("Показаны последние 40 событий; суммы учитывают все записи месяца.", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

private fun monthTitle(month: YearMonth): String {
    val locale = Locale("ru", "RU")
    val name = month.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    return "$name ${month.year}"
}

private fun monthStartAt(month: YearMonth): Long =
    month.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

@Composable
internal fun ReminderAgendaCard(reminder: OverviewReminder, overdue: Boolean, onOpenProject: (String) -> Unit) {
    val dueLabel = if (reminder.kind.dateOnly) formatProjectDate(reminder.dueAt) else formatProjectDateTime(reminder.dueAt)
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onOpenProject(reminder.projectId) },
        colors = CardDefaults.cardColors(containerColor = if (overdue) SamuraiThemeRuntime.palette.softDanger else SamuraiThemeRuntime.palette.surface),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(reminder.title, color = Ink, fontWeight = FontWeight.SemiBold)
            Text("${reminder.clientName} · ${reminder.projectTitle}", color = Muted, style = MaterialTheme.typography.bodySmall)
            Text(
                "${if (overdue) "Просрочено · " else ""}${reminder.kind.label} · $dueLabel",
                color = if (overdue) Danger else Amber,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (overdue) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun ClientPipelineSummary(clients: List<ClientRecord>) {
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("Воронка клиентов", color = Ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                ClientPipelineStage.entries.forEach { stage ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stage.label, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        Text(
                            clients.count { it.pipelineStage == stage }.toString(),
                            color = Ink,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClientPipelineCard(stage: ClientPipelineStage, onStageChange: (ClientPipelineStage) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Этап клиента", color = Ink, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ClientPipelineStage.entries.forEach { option ->
                    FilterChip(
                        selected = stage == option,
                        onClick = { onStageChange(option) },
                        label = { Text(option.label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectsScreen(
    projects: List<WorkProject>,
    query: String,
    statusFilter: String,
    onStatusFilterChange: (String) -> Unit,
    clientPipelineFilter: String,
    onClientPipelineFilterChange: (String) -> Unit,
    deadlineFilter: ProjectDeadlineFilter,
    onDeadlineFilterChange: (ProjectDeadlineFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenProject: (String) -> Unit,
    onAddProject: () -> Unit,
) {
    var additionalFiltersExpanded by rememberSaveable { mutableStateOf(false) }
    val selectedExtraFilterCount = (if (deadlineFilter == ProjectDeadlineFilter.ALL) 0 else 1) +
        (if (clientPipelineFilter == "ALL") 0 else 1)

    WorkspaceSectionHeading(
        title = "Проекты",
        supporting = "${projects.size} в списке",
        onAction = onAddProject,
        actionLabel = "＋ Создать",
    )
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Проект, клиент или сайт") },
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
    )
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf("ALL" to "Все", "ACTIVE" to "В работе", "COMPLETED" to "Готово").forEach { (value, label) ->
            FilterChip(
                selected = statusFilter == value,
                onClick = { onStatusFilterChange(value) },
                label = { Text(label) },
            )
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { additionalFiltersExpanded = !additionalFiltersExpanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Дополнительные фильтры", color = Ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text("Срок проекта и этап клиента", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selectedExtraFilterCount > 0) {
                        Surface(color = SamuraiThemeRuntime.palette.softPrimary, shape = CircleShape) {
                            Text(
                                selectedExtraFilterCount.toString(),
                                Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                color = Teal,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Text(if (additionalFiltersExpanded) "⌃" else "⌄", color = Teal, fontWeight = FontWeight.Bold)
                }
            }
            if (additionalFiltersExpanded) {
                Text("Срок", style = MaterialTheme.typography.labelMedium, color = Muted)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ProjectDeadlineFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = deadlineFilter == filter,
                            onClick = { onDeadlineFilterChange(filter) },
                            label = { Text(filter.label) },
                        )
                    }
                }
                Text("Этап клиента", style = MaterialTheme.typography.labelMedium, color = Muted)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = clientPipelineFilter == "ALL",
                        onClick = { onClientPipelineFilterChange("ALL") },
                        label = { Text("Все") },
                    )
                    ClientPipelineStage.entries.forEach { stage ->
                        FilterChip(
                            selected = clientPipelineFilter == stage.name,
                            onClick = { onClientPipelineFilterChange(stage.name) },
                            label = { Text(stage.label) },
                        )
                    }
                }
                if (selectedExtraFilterCount > 0) {
                    TextButton(
                        onClick = {
                            onDeadlineFilterChange(ProjectDeadlineFilter.ALL)
                            onClientPipelineFilterChange("ALL")
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) { Text("Сбросить") }
                }
            }
        }
    }

    if (projects.isEmpty()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface),
            shape = RoundedCornerShape(22.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Здесь пока пусто", color = Ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Проверьте фильтры или создайте проект — его карточка появится в этом списке.", color = Muted, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = onAddProject) { Text("＋ Новый проект") }
            }
        }
    }
    projects.forEach { ProjectCard(it, onOpenProject) }
}

@Composable
internal fun ProjectCard(project: WorkProject, onOpenProject: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onOpenProject(project.id) },
        colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(project.title, modifier = Modifier.weight(1f), color = Ink, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                StatusPill(project.status)
            }
            Text(project.clientName, color = Muted, style = MaterialTheme.typography.bodyMedium)
            Text("Клиент · ${project.clientPipelineStage.label}", color = Muted, style = MaterialTheme.typography.labelSmall)
            project.deadlineAt?.let { deadline ->
                Text(
                    "Срок ${formatProjectDate(deadline)}${if (project.isOverdue) " · просрочен" else ""}",
                    color = if (project.isOverdue) Danger else Muted,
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
                Text("Остаток ${formatMoney(project.balanceKopecks)}", color = if (project.balanceKopecks > 0) Amber else Success, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun StatusPill(status: WorkStatus) {
    val (tint, foreground) = when (status) {
        WorkStatus.ACCEPTED -> PaleTeal to Teal
        WorkStatus.REVISION -> PaleAmber to Amber
        WorkStatus.COMPLETED -> SoftSuccess to Success
    }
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
    attachments: List<ProjectAttachment>,
    interactions: List<ClientInteraction>,
    renewals: List<ServiceRenewal>,
    estimateItems: List<EstimateItem>,
    timeEntries: List<ProjectTimeEntry>,
    activeTimerProjectId: String?,
    clientCredentials: ClientCredentials,
    clientCredentialsLoadFailed: Boolean,
    onBack: () -> Unit,
    onEditClientAccess: () -> Unit,
    onClientPipelineStageChange: (ClientPipelineStage) -> Unit,
    onStatusChange: (WorkStatus) -> Unit,
    onSavePlan: (Long?, String, Long?, String, Int) -> Unit,
    onDictationStarted: () -> Unit,
    dictatedText: String,
    onDictatedTextConsumed: () -> Unit,
    onEstimateStageChange: (EstimateStage) -> Unit,
    onWebsiteMonitoringToggle: (Boolean) -> Unit,
    onWebsiteCheckNow: () -> Unit,
    onAddTask: (String) -> Unit,
    onToggleTask: (String, Boolean) -> Unit,
    onDeleteTask: (String) -> Unit,
    onAddExpense: (String, Long) -> Unit,
    onDeleteExpense: (String) -> Unit,
    onSaveNotes: (String) -> Unit,
    onAddLink: (String, String) -> Unit,
    onOpenLink: (String) -> Unit,
    onDeleteLink: (String) -> Unit,
    onAddAttachment: () -> Unit,
    onOpenAttachment: (ProjectAttachment) -> Unit,
    onDeleteAttachment: (ProjectAttachment) -> Unit,
    onAddInteraction: (String, String, Long?) -> Unit,
    onDeleteInteraction: (ClientInteraction) -> Unit,
    onAddRenewal: (String, Long, Long, Int, String) -> Unit,
    onDeleteRenewal: (ServiceRenewal) -> Unit,
    onRenewService: (ServiceRenewal) -> Unit,
    onStartTimer: () -> Unit,
    onStopTimer: (ProjectTimeEntry) -> Unit,
    onAddEstimateItem: (String, Long) -> Unit,
    onDeleteEstimateItem: (EstimateItem) -> Unit,
    onCreateEstimatePdf: () -> Unit,
    onCallClient: () -> Unit,
    onMessageClient: () -> Unit,
    onCopyPhone: () -> Unit,
    onOpenClientMap: () -> Unit,
    onCopyClientAddress: () -> Unit,
    onAddPayment: () -> Unit,
    onOpenReceipt: (ProjectPayment) -> Unit,
    onDeletePayment: (String) -> Unit,
) {
    var statusMenu by remember(project.id) { mutableStateOf(false) }
    val context = LocalContext.current
    TextButton(onClick = onBack) { Text("←  Все проекты") }
    Card(
        colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.brandPanel),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(project.title, color = SamuraiThemeRuntime.palette.brandText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(project.clientName, color = SamuraiThemeRuntime.palette.brandText.copy(alpha = 0.76f), style = MaterialTheme.typography.bodyMedium)
                }
                Box {
                    TextButton(onClick = { statusMenu = true }) {
                        Text(project.status.label + "  ▾", color = SamuraiThemeRuntime.palette.brandAccent, fontWeight = FontWeight.SemiBold)
                    }
                    DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                        WorkStatus.entries.forEach { status ->
                            DropdownMenuItem(text = { Text(status.label) }, onClick = { statusMenu = false; onStatusChange(status) })
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("СЛЕДУЮЩИЙ ШАГ", color = SamuraiThemeRuntime.palette.brandAccent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    project.nextAction.ifBlank { "Пока не задан — откройте раздел «Работа», чтобы спланировать действие." },
                    color = SamuraiThemeRuntime.palette.brandText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                project.nextActionAt?.let {
                    Text("Напомнить · ${formatProjectDateTime(it)}", color = SamuraiThemeRuntime.palette.brandText.copy(alpha = 0.74f), style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("СРОК", color = SamuraiThemeRuntime.palette.brandText.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                    Text(project.deadlineAt?.let(::formatProjectDate) ?: "Не задан", color = SamuraiThemeRuntime.palette.brandText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("ОСТАТОК", color = SamuraiThemeRuntime.palette.brandText.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                    Text(formatMoney(project.balanceKopecks), color = SamuraiThemeRuntime.palette.brandAccent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    ProjectDetailSection(
        projectId = project.id,
        title = "Работа",
        summary = if (tasks.isEmpty()) "Задачи не добавлены" else "${tasks.count { it.completed }} из ${tasks.size} задач",
    ) {
        ProjectPlanningCard(project, onSavePlan)
        ProjectWebsiteMonitorCard(project, onWebsiteMonitoringToggle, onWebsiteCheckNow)
        ProjectChecklistCard(tasks, onAddTask, onToggleTask, onDeleteTask)
        ProjectTimeTrackingCard(
            entries = timeEntries,
            projectTotalKopecks = project.totalKopecks,
            plannedMinutes = project.plannedMinutes,
            activeElsewhere = activeTimerProjectId != null && activeTimerProjectId != project.id,
            onStart = onStartTimer,
            onStop = onStopTimer,
        )
    }
    ProjectDetailSection(
        projectId = project.id,
        title = "Деньги",
        summary = "${formatMoney(project.balanceKopecks)} осталось · ${payments.size} оплат",
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                MoneyLine("Стоимость проекта", formatMoney(project.totalKopecks))
                MoneyLine("Получено", formatMoney(project.paidKopecks))
                MoneyLine("Осталось оплатить", formatMoney(project.balanceKopecks), emphasize = true)
                if (project.overpaidKopecks > 0) Text("Переплата: ${formatMoney(project.overpaidKopecks)}", color = Teal, style = MaterialTheme.typography.bodySmall)
            }
        }
        ProjectEstimateCard(
            items = estimateItems,
            projectTotalKopecks = project.totalKopecks,
            paidKopecks = project.paidKopecks,
            stage = project.estimateStage,
            onStageChange = onEstimateStageChange,
            onAdd = onAddEstimateItem,
            onDelete = onDeleteEstimateItem,
            onCreatePdf = onCreateEstimatePdf,
        )
        ProjectExpensesCard(
            expenses = expenses,
            totalKopecks = project.expensesKopecks,
            plannedProfitKopecks = project.plannedProfitKopecks,
            plannedProfitMarginPercent = project.plannedProfitMarginPercent,
            onAdd = onAddExpense,
            onDelete = onDeleteExpense,
        )
        ProjectPaymentLinkPreviewCard(project)
        Button(onClick = onAddPayment, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
            Text("＋  Записать оплату")
        }
        Text("История оплат", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (payments.isEmpty()) EmptyState("Платежей пока нет", "")
        payments.forEach { payment ->
            Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
                        TextButton(onClick = { onDeletePayment(payment.id) }) { Text("Удалить", color = Danger) }
                    }
                }
            }
        }
    }
    ProjectDetailSection(
        projectId = project.id,
        title = "Клиент",
        summary = "Этап · ${project.clientPipelineStage.label} · общение ${interactions.size}",
    ) {
        if (project.phone.isNotBlank() || project.clientAddress.isNotBlank() || project.website.isNotBlank()) {
            Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (project.phone.isNotBlank()) Text(project.phone, color = Ink)
                    if (project.clientAddress.isNotBlank()) Text(project.clientAddress, color = Muted, style = MaterialTheme.typography.bodySmall)
                    if (project.website.isNotBlank()) {
                        Text(project.website, color = Teal, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clickable { openWebsite(context, project.website) })
                    }
                }
            }
        }
        ClientPipelineCard(project.clientPipelineStage, onClientPipelineStageChange)
        ClientHistoryCard(interactions, onAddInteraction, onDeleteInteraction)
        ServiceRenewalsCard(renewals, onAddRenewal, onDeleteRenewal, onRenewService)
        ClientQuickActionsCard(
            hasAddress = project.clientAddress.isNotBlank(),
            onCall = onCallClient,
            onMessage = onMessageClient,
            onCopyPhone = onCopyPhone,
            onOpenMap = onOpenClientMap,
            onCopyAddress = onCopyClientAddress,
        )
        ClientAccessCard(project.clientId, clientCredentials, clientCredentialsLoadFailed, onEditClientAccess)
    }
    ProjectDetailSection(
        projectId = project.id,
        title = "Файлы и заметки",
        summary = "${attachments.size} файлов · ${links.size} ссылок · заметка ${if (project.notes.isBlank()) "нет" else "есть"}",
    ) {
        ProjectNotesCard(project.notes, dictatedText, onDictatedTextConsumed, onDictationStarted, onSaveNotes)
        ProjectLinksCard(links, onAddLink, onOpenLink, onDeleteLink)
        ProjectAttachmentsCard(attachments, onAddAttachment, onOpenAttachment, onDeleteAttachment)
    }
}

@Composable
private fun ProjectDetailSection(
    projectId: String,
    title: String,
    summary: String,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable(projectId, title) { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, color = Ink, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(if (expanded) "Свернуть" else "Открыть", color = Teal, style = MaterialTheme.typography.labelMedium)
            }
            if (summary.isNotBlank()) Text(summary, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
    if (expanded) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
}

@Composable
private fun ClientAccessCard(
    clientId: String,
    credentials: ClientCredentials,
    credentialsLoadFailed: Boolean,
    onEdit: () -> Unit,
) {
    var passwordVisible by remember(clientId) { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Доступ к REG.RU", color = Ink, fontWeight = FontWeight.SemiBold)
            if (credentialsLoadFailed) {
                Text("Не удалось расшифровать сохранённый доступ. Можно ввести его заново или восстановить из резервной копии.", color = Danger, style = MaterialTheme.typography.bodySmall)
            } else if (credentials.regRuLogin.isBlank() && credentials.regRuPassword.isBlank()) {
                Text("Логин и пароль ещё не добавлены.", color = Muted, style = MaterialTheme.typography.bodySmall)
            } else {
                Text("Логин: ${credentials.regRuLogin.ifBlank { "не указан" }}", color = Ink, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Пароль: ${when {
                        credentials.regRuPassword.isBlank() -> "не сохранён"
                        passwordVisible -> credentials.regRuPassword
                        else -> "••••••••"
                    }}",
                    color = Muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (credentials.regRuPassword.isNotBlank()) {
                    TextButton(onClick = { passwordVisible = !passwordVisible }) {
                        Text(if (passwordVisible) "Скрыть пароль" else "Показать пароль")
                    }
                }
            }
            TextButton(onClick = onEdit) { Text("Изменить доступ") }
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
private fun BackupScreen(
    database: LocalDatabase,
    onWorkspaceChanged: () -> Unit,
    sessionStore: UpdateSessionStore,
    passphraseStore: BackupPassphraseStore,
    lastVerifiedAt: Long?,
    onBack: () -> Unit,
    onRemoteBackupReady: (File) -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
) {
    TextButton(onClick = onBack) { Text("←  Настройки") }
    Text("Резервная копия", style = MaterialTheme.typography.headlineSmall, color = Ink, fontWeight = FontWeight.Bold)
    SamuraiSyncFeature(database, onWorkspaceChanged)
    BackupAutoSyncFeature(sessionStore, passphraseStore, onRemoteBackupReady)
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Локальная база зашифрована", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("Последняя проверенная копия", color = Ink, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
            Text(
                lastVerifiedAt?.let { SimpleDateFormat("d MMM yyyy, HH:mm", Locale("ru", "RU")).format(Date(it)) }
                    ?: "Пока не создавалась на этом устройстве",
                color = if (lastVerifiedAt == null) Amber else Teal,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    Text("Переносная копия", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    Button(onClick = onCreateBackup, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Text("Создать переносную копию")
    }
    OutlinedButton(onClick = onRestoreBackup, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
        Text("Восстановить копию")
    }
}

@Composable
private fun EmptyState(title: String, message: String) {
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Ink)
            if (message.isNotBlank()) Text(message, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ProjectFormDialog(
    clients: List<ClientRecord>,
    pickedContact: PickedContact?,
    onPickedContactConsumed: () -> Unit,
    onPickContact: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, String, String, String, String, String, Long?, List<String>) -> Unit,
) {
    var selectedClientId by rememberSaveable { mutableStateOf("") }
    var clientMenu by remember { mutableStateOf(false) }
    val selectedClient = clients.firstOrNull { it.id == selectedClientId }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var regRuLogin by remember { mutableStateOf("") }
    var regRuPassword by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var selectedTemplate by remember { mutableStateOf(ProjectTemplates.first()) }
    var templateMenu by remember { mutableStateOf(false) }

    // The system contact picker returns after this dialog was briefly hidden; fill the fields once.
    LaunchedEffect(pickedContact) {
        val contact = pickedContact ?: return@LaunchedEffect
        selectedClientId = ""
        if (contact.phone.isNotBlank()) phone = contact.phone
        if (name.isBlank() && contact.name.isNotBlank()) name = contact.name
        onPickedContactConsumed()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый проект") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (clients.isNotEmpty()) {
                    Box {
                        OutlinedButton(onClick = { clientMenu = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Text(if (selectedClient == null) "Новый клиент" else "Клиент: ${selectedClient.name}")
                        }
                        DropdownMenu(expanded = clientMenu, onDismissRequest = { clientMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("＋ Новый клиент") },
                                onClick = { selectedClientId = ""; clientMenu = false },
                            )
                            clients.forEach { client ->
                                DropdownMenuItem(
                                    text = { Text("${client.name} · ${client.phone}") },
                                    onClick = { selectedClientId = client.id; clientMenu = false },
                                )
                            }
                        }
                    }
                }
                if (selectedClient != null) {
                    Card(colors = CardDefaults.cardColors(containerColor = PaleTeal), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(selectedClient.name, color = Ink, fontWeight = FontWeight.SemiBold)
                            Text(selectedClient.phone, color = Muted, style = MaterialTheme.typography.bodySmall)
                            if (selectedClient.website.isNotBlank()) Text(selectedClient.website, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    OutlinedButton(onClick = onPickContact, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Text("📇 Выбрать из контактов")
                    }
                    FormField(name, { name = it }, "ФИО клиента")
                    FormField(phone, { phone = it }, "Номер телефона", KeyboardType.Phone)
                    FormField(website, { website = it }, "Домен / адрес сайта (если уже есть)")
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it.take(500) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Адрес клиента / будущего офиса") },
                        placeholder = { Text("Город, улица, дом") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(12.dp),
                    )
                    Text("Доступ к REG.RU для этого клиента", color = Ink, fontWeight = FontWeight.SemiBold)
                    FormField(regRuLogin, { regRuLogin = it }, "Логин REG.RU")
                    SecretField(regRuPassword, { regRuPassword = it }, "Пароль REG.RU")
                }
                Box {
                    OutlinedButton(onClick = { templateMenu = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Text("Шаблон: ${selectedTemplate.label}  ▾")
                    }
                    DropdownMenu(expanded = templateMenu, onDismissRequest = { templateMenu = false }) {
                        ProjectTemplates.forEach { template ->
                            DropdownMenuItem(
                                text = { Text(template.label) },
                                onClick = {
                                    if (title.isBlank() || title == selectedTemplate.projectTitle) title = template.projectTitle
                                    selectedTemplate = template
                                    templateMenu = false
                                },
                            )
                        }
                    }
                }
                FormField(title, { title = it }, "Название проекта")
                FormField(amount, { amount = it }, "Стоимость, ₽", KeyboardType.Decimal)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(selectedClient?.id, name, phone, website, address, regRuLogin, regRuPassword, title, parseMoneyKopecks(amount), selectedTemplate.tasks)
            }) { Text("Создать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.94f),
    )
}

@Composable
private fun ClientAccessDialog(
    credentials: ClientCredentials,
    credentialsLoadFailed: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var login by remember(credentials) { mutableStateOf(credentials.regRuLogin) }
    var password by remember(credentials) { mutableStateOf(credentials.regRuPassword) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Доступ к REG.RU") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                FormField(login, { login = it }, "Логин")
                SecretField(password, { password = it }, "Пароль")
                if (credentialsLoadFailed) {
                    Text(
                        "Существующий доступ прочитать не удалось. Сохранение заменит его введёнными значениями.",
                        color = Danger,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(login, password) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.94f),
    )
}

@Composable
private fun SecretField(value: String, onValueChange: (String) -> Unit, label: String) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton(onClick = { visible = !visible }) { Text(if (visible) "Скрыть" else "Показать") }
        },
        shape = RoundedCornerShape(12.dp),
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
    val directory = File(context.filesDir, "receipts").apply { mkdirs() }
    val temporary = File.createTempFile("receipt-", ".tmp", directory)
    try {
        val header = ByteArray(1024)
        var headerSize = 0
        var total = 0L
        val source = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Не удалось открыть выбранный PDF.")
        source.use { input ->
            java.io.FileOutputStream(temporary).buffered().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    total += count
                    require(total <= MAX_PDF_BYTES) { "PDF-чек должен быть меньше 25 МБ." }
                    val headerCount = minOf(count, header.size - headerSize)
                    if (headerCount > 0) {
                        buffer.copyInto(header, destinationOffset = headerSize, startIndex = 0, endIndex = headerCount)
                        headerSize += headerCount
                    }
                    output.write(buffer, 0, count)
                }
            }
        }
        require(ProjectAttachmentType.detect(header.copyOf(headerSize)) == ProjectAttachmentType.PDF) {
            "Выбранный файл не похож на PDF."
        }
        val name = displayName(context, uri).ifBlank { "check.pdf" }.take(120)
        val file = File(directory, "${UUID.randomUUID()}.pdf")
        check(temporary.renameTo(file)) { "Не удалось сохранить PDF-чек." }
        return "receipts/${file.name}" to name
    } finally {
        temporary.delete()
    }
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

private fun openProjectAttachment(
    context: android.content.Context,
    attachment: ProjectAttachment,
    storage: ProjectAttachmentStorage,
    snackbar: SnackbarHostState,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    scope.launch {
        try {
            val file = storage.resolve(attachment.relativePath)
                ?: throw IllegalStateException("Файл не найден на телефоне.")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, attachment.mimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .apply { clipData = ClipData.newUri(context.contentResolver, attachment.displayName, uri) }
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            snackbar.showSnackbar("На телефоне нет приложения для просмотра этого файла.")
        } catch (failure: Exception) {
            snackbar.showSnackbar(failure.message ?: "Не удалось открыть файл проекта.")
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

private const val MAX_PDF_BYTES = 25L * 1024 * 1024
