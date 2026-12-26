package ru.utp.webuchet

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import ru.utp.webuchet.data.LocalDatabase
import ru.utp.webuchet.data.SamuraiAutoSyncScheduler
import ru.utp.webuchet.data.SamuraiAutoSyncStatus
import ru.utp.webuchet.data.SamuraiSyncClient
import ru.utp.webuchet.data.SamuraiSyncCoordinator
import ru.utp.webuchet.data.SamuraiSyncConflict
import ru.utp.webuchet.data.SamuraiSyncEntityType
import ru.utp.webuchet.data.SamuraiSyncException
import ru.utp.webuchet.data.SamuraiSyncResolution
import ru.utp.webuchet.data.SamuraiSyncSnapshot
import ru.utp.webuchet.data.SamuraiSyncTokenStore
import ru.utp.webuchet.data.SamuraiSyncLocalChangedException
import ru.utp.webuchet.data.findSamuraiSyncConflicts
import ru.utp.webuchet.data.hasUnuploadedSamuraiSyncChanges
import ru.utp.webuchet.data.formatMoney
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private val SamuraiSyncMuted get() = SamuraiThemeRuntime.palette.muted
private val SamuraiSyncTeal get() = SamuraiThemeRuntime.palette.primary
private val SamuraiSyncInk get() = SamuraiThemeRuntime.palette.ink

private data class PendingSyncConflicts(
    val localSnapshot: SamuraiSyncSnapshot,
    val remoteSnapshot: SamuraiSyncSnapshot,
    val conflicts: List<SamuraiSyncConflict>,
)

@Composable
internal fun SamuraiSyncFeature(database: LocalDatabase, onWorkspaceChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokenStore = remember(context) { SamuraiSyncTokenStore(context) }
    var token by remember { mutableStateOf(tokenStore.readToken()) }
    var hasUploadConsent by remember { mutableStateOf(tokenStore.hasUploadConsent()) }
    var autoSyncEnabled by remember { mutableStateOf(tokenStore.isAutoSyncEnabled()) }
    var autoSyncStatus by remember { mutableStateOf(tokenStore.autoSyncStatus()) }
    var pairingCode by remember { mutableStateOf("") }
    var deviceName by remember {
        mutableStateOf(listOf(Build.MANUFACTURER, Build.MODEL).filter(String::isNotBlank).distinct().joinToString(" ").take(80))
    }
    var clientCount by remember { mutableStateOf(0) }
    var projectCount by remember { mutableStateOf(0) }
    var isLoadingLocalCounts by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var showUploadConsent by remember { mutableStateOf(false) }
    var showDisconnectConfirm by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var lastSuccessfulSyncAt by remember { mutableStateOf(tokenStore.lastSuccessfulSyncAt()) }
    var lastObservedSyncAt by remember { mutableStateOf(tokenStore.lastSuccessfulSyncAt()) }
    var pendingConflicts by remember { mutableStateOf<PendingSyncConflicts?>(null) }
    var conflictResolutions by remember { mutableStateOf<Map<String, SamuraiSyncResolution>>(emptyMap()) }

    LaunchedEffect(database, token) {
        isLoadingLocalCounts = true
        lastSuccessfulSyncAt = tokenStore.lastSuccessfulSyncAt()
        lastObservedSyncAt = lastSuccessfulSyncAt
        autoSyncEnabled = tokenStore.isAutoSyncEnabled()
        autoSyncStatus = tokenStore.autoSyncStatus()
        try {
            val snapshot = withContext(Dispatchers.IO) { database.samuraiSyncSnapshot() }
            clientCount = snapshot.clients.size
            projectCount = snapshot.projects.size
            isLoadingLocalCounts = false
        } catch (failure: Exception) {
            if (failure is kotlinx.coroutines.CancellationException) throw failure
            error = failure.message ?: "Не удалось прочитать локальные карточки."
            isLoadingLocalCounts = false
        }
    }

    LaunchedEffect(token) {
        while (token != null) {
            autoSyncEnabled = tokenStore.isAutoSyncEnabled()
            autoSyncStatus = tokenStore.autoSyncStatus()
            val latestSyncAt = tokenStore.lastSuccessfulSyncAt()
            if (latestSyncAt != lastObservedSyncAt) {
                lastObservedSyncAt = latestSyncAt
                lastSuccessfulSyncAt = latestSyncAt
                onWorkspaceChanged()
            }
            delay(2_000)
        }
    }

    suspend fun refreshCounts() {
        val snapshot = withContext(Dispatchers.IO) { database.samuraiSyncSnapshot() }
        clientCount = snapshot.clients.size
        projectCount = snapshot.projects.size
    }

    suspend fun completeSynchronization(activeToken: String, uploadLocalData: Boolean) {
        val localSnapshot = withContext(Dispatchers.IO) { database.samuraiSyncSnapshot() }
        val remoteSnapshot = withContext(Dispatchers.IO) {
            if (uploadLocalData) SamuraiSyncClient.synchronize(activeToken, localSnapshot)
            else SamuraiSyncClient.fetchSnapshot(activeToken)
        }
        if (!uploadLocalData) {
            val conflicts = findSamuraiSyncConflicts(localSnapshot, remoteSnapshot)
            if (conflicts.isNotEmpty()) {
                tokenStore.setAutoSyncStatus(SamuraiAutoSyncStatus.NEEDS_REVIEW)
                autoSyncStatus = SamuraiAutoSyncStatus.NEEDS_REVIEW
                pendingConflicts = PendingSyncConflicts(localSnapshot, remoteSnapshot, conflicts)
                conflictResolutions = emptyMap()
                error = null
                message = "Есть карточки с разными версиями на телефоне и сайте. Ничего не заменено — выберите, какие версии оставить."
                return
            }
        }
        val mergeResult = withContext(Dispatchers.IO) {
            database.applySamuraiSyncSnapshotIfUnchanged(localSnapshot, remoteSnapshot)
        }
        val syncedAt = System.currentTimeMillis()
        tokenStore.recordSuccessfulSync(syncedAt)
        lastSuccessfulSyncAt = syncedAt
        lastObservedSyncAt = syncedAt
        autoSyncStatus = when {
            !tokenStore.isAutoSyncEnabled() -> SamuraiAutoSyncStatus.DISABLED
            !uploadLocalData && !hasUploadConsent && hasUnuploadedSamuraiSyncChanges(localSnapshot, remoteSnapshot) ->
                SamuraiAutoSyncStatus.NEEDS_UPLOAD_CONSENT
            else -> SamuraiAutoSyncStatus.SUCCESS
        }
        tokenStore.setAutoSyncStatus(autoSyncStatus)
        pendingConflicts = null
        conflictResolutions = emptyMap()
        refreshCounts()
        onWorkspaceChanged()
        message = buildString {
            append("Синхронизация завершена: ${mergeResult.clientsApplied} клиентов и ${mergeResult.projectsApplied} проектов обработано.")
            if (mergeResult.clientsSkipped + mergeResult.projectsSkipped > 0) {
                append(" Пропущено из-за совпадений или отсутствующих связей: ${mergeResult.clientsSkipped} клиентов, ${mergeResult.projectsSkipped} проектов; локальные записи сохранены.")
            }
        }
    }

    suspend fun handleSyncFailure(activeToken: String, failure: Exception) {
        if (failure is kotlinx.coroutines.CancellationException) throw failure
        if (failure is SamuraiSyncException && failure.isAuthenticationRejected) {
            tokenStore.clearConnection()
            SamuraiAutoSyncScheduler.cancel(context)
            token = null
            hasUploadConsent = false
            autoSyncEnabled = false
            autoSyncStatus = SamuraiAutoSyncStatus.NEEDS_PAIRING
            lastSuccessfulSyncAt = null
            lastObservedSyncAt = null
            error = failure.message ?: SamuraiAutoSyncStatus.NEEDS_PAIRING.label
            return
        }
        if (failure is SamuraiSyncException && failure.isRevisionConflict) {
            tokenStore.setAutoSyncStatus(SamuraiAutoSyncStatus.NEEDS_REVIEW)
            autoSyncStatus = SamuraiAutoSyncStatus.NEEDS_REVIEW
            try {
                val localSnapshot = withContext(Dispatchers.IO) { database.samuraiSyncSnapshot() }
                val remoteSnapshot = withContext(Dispatchers.IO) { SamuraiSyncClient.fetchSnapshot(activeToken) }
                val conflicts = findSamuraiSyncConflicts(localSnapshot, remoteSnapshot)
                if (conflicts.isEmpty()) {
                    pendingConflicts = null
                    conflictResolutions = emptyMap()
                    error = failure.message ?: "Сайт отклонил синхронизацию. Записи не изменены."
                } else {
                    pendingConflicts = PendingSyncConflicts(localSnapshot, remoteSnapshot, conflicts)
                    conflictResolutions = emptyMap()
                    error = null
                    message = "Изменения не перезаписаны. Выберите, какую версию оставить для каждой конфликтующей записи."
                }
            } catch (fetchFailure: Exception) {
                if (fetchFailure is kotlinx.coroutines.CancellationException) throw fetchFailure
                pendingConflicts = null
                conflictResolutions = emptyMap()
                error = fetchFailure.message ?: failure.message ?: "Не удалось получить актуальные данные с сайта."
            }
        } else if (failure is SamuraiSyncLocalChangedException) {
            tokenStore.setAutoSyncStatus(SamuraiAutoSyncStatus.NEEDS_REVIEW)
            autoSyncStatus = SamuraiAutoSyncStatus.NEEDS_REVIEW
            pendingConflicts = null
            conflictResolutions = emptyMap()
            error = failure.message
        } else {
            tokenStore.setAutoSyncStatus(SamuraiAutoSyncStatus.ERROR)
            autoSyncStatus = SamuraiAutoSyncStatus.ERROR
            error = failure.message ?: "Синхронизация не выполнена."
        }
    }

    fun synchronize(uploadLocalData: Boolean) {
        val activeToken = token ?: return
        if (isBusy) return
        isBusy = true
        error = null
        message = null
        tokenStore.setAutoSyncStatus(SamuraiAutoSyncStatus.RUNNING)
        autoSyncStatus = SamuraiAutoSyncStatus.RUNNING
        scope.launch {
            try {
                SamuraiSyncCoordinator.mutex.withLock {
                    completeSynchronization(activeToken, uploadLocalData)
                }
            } catch (failure: Exception) {
                handleSyncFailure(activeToken, failure)
            } finally {
                isBusy = false
            }
        }
    }

    fun resolveConflicts(uploadConsentJustGranted: Boolean = false) {
        val activeToken = token ?: return
        val pending = pendingConflicts ?: return
        val selectedResolutions = conflictResolutions
        if (isBusy || pending.conflicts.any { it.key !in selectedResolutions }) return
        val uploadAllowed = hasUploadConsent || uploadConsentJustGranted
        val keepsPhoneVersion = pending.conflicts.any {
            selectedResolutions[it.key] == SamuraiSyncResolution.KEEP_PHONE
        }
        if (keepsPhoneVersion && !uploadAllowed) {
            showUploadConsent = true
            return
        }
        isBusy = true
        error = null
        message = null
        tokenStore.setAutoSyncStatus(SamuraiAutoSyncStatus.RUNNING)
        autoSyncStatus = SamuraiAutoSyncStatus.RUNNING
        scope.launch {
            try {
                SamuraiSyncCoordinator.mutex.withLock {
                    withContext(Dispatchers.IO) {
                        database.resolveSamuraiSyncConflicts(
                            expectedLocalSnapshot = pending.localSnapshot,
                            remoteSnapshot = pending.remoteSnapshot,
                            conflicts = pending.conflicts,
                            resolutions = selectedResolutions,
                        )
                    }
                    completeSynchronization(activeToken, uploadLocalData = uploadAllowed)
                }
            } catch (failure: Exception) {
                handleSyncFailure(activeToken, failure)
            } finally {
                isBusy = false
            }
        }
    }

    fun pairDevice() {
        if (isBusy) return
        isBusy = true
        error = null
        message = null
        scope.launch {
            try {
                val pairedToken = withContext(Dispatchers.IO) {
                    SamuraiSyncClient.pair(pairingCode, deviceName.ifBlank { "Android" }).token
                }
                tokenStore.saveToken(pairedToken)
                token = pairedToken
                hasUploadConsent = false
                autoSyncEnabled = true
                autoSyncStatus = SamuraiAutoSyncStatus.QUEUED
                SamuraiAutoSyncScheduler.ensureScheduled(context)
                lastSuccessfulSyncAt = null
                lastObservedSyncAt = null
                pairingCode = ""
                message = "Телефон подключён. Автосинхронизация включена, но карточки с телефона не отправятся без отдельного подтверждения первой отправки."
            } catch (failure: Exception) {
                error = failure.message ?: "Не удалось подключить приложение. Проверьте код."
            } finally {
                isBusy = false
            }
        }
    }

    fun revokeDevice() {
        val activeToken = token ?: return
        if (isBusy) return
        isBusy = true
        error = null
        message = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { SamuraiSyncClient.revoke(activeToken) }
                tokenStore.clearConnection()
                SamuraiAutoSyncScheduler.cancel(context)
                token = null
                hasUploadConsent = false
                autoSyncEnabled = false
                lastSuccessfulSyncAt = null
                lastObservedSyncAt = null
                message = "Подключение этого телефона отозвано. Локальные записи не удалены."
            } catch (failure: Exception) {
                error = "Не удалось отозвать доступ через сеть. Подключение осталось на телефоне; при необходимости отзовите его на сайте."
            } finally {
                isBusy = false
                showDisconnectConfirm = false
            }
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Синхронизация с сайтом", style = MaterialTheme.typography.titleMedium, color = SamuraiSyncInk, fontWeight = FontWeight.Bold)

            if (token.isNullOrBlank()) {
                OutlinedTextField(
                    value = pairingCode,
                    onValueChange = {
                        pairingCode = it.filter { char ->
                            char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' || char == '-' || char == '_'
                        }.take(16)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Одноразовый код") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    shape = RoundedCornerShape(12.dp),
                )
                OutlinedTextField(
                    value = deviceName,
                    onValueChange = { deviceName = it.take(80) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Название устройства") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                Button(
                    onClick = ::pairDevice,
                    enabled = !isBusy && pairingCode.length == 16 && deviceName.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(if (isBusy) "Подключаем…" else "Подключить телефон")
                }
            } else {
                Text("Телефон подключён", color = SamuraiSyncTeal, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text("На телефоне: $clientCount клиентов · $projectCount проектов", color = SamuraiSyncMuted, style = MaterialTheme.typography.bodySmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("Автоматическая синхронизация", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        Text("После изменений и примерно каждые 15 минут при наличии сети. Android может задерживать запуск.", style = MaterialTheme.typography.bodySmall, color = SamuraiSyncMuted)
                    }
                    Switch(
                        checked = autoSyncEnabled,
                        onCheckedChange = { enabled ->
                            autoSyncEnabled = enabled
                            SamuraiAutoSyncScheduler.setEnabled(context, enabled)
                            autoSyncStatus = tokenStore.autoSyncStatus()
                        },
                        enabled = !isBusy,
                    )
                }
                Text(autoSyncStatus.label, color = if (autoSyncStatus == SamuraiAutoSyncStatus.NEEDS_REVIEW) MaterialTheme.colorScheme.error else SamuraiSyncMuted, style = MaterialTheme.typography.bodySmall)
                Text("Проекты синхронизируются отдельно: исправление одного проекта не меняет другие проекты этого клиента.", color = SamuraiSyncMuted, style = MaterialTheme.typography.bodySmall)
                if (isLoadingLocalCounts) Text("Читаем список карточек…", color = SamuraiSyncMuted, style = MaterialTheme.typography.bodySmall)
                val lastSyncLabel = lastSuccessfulSyncAt?.let {
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault()).format(Date(it))
                } ?: "Ещё не выполнялась"
                Text("Последняя успешная синхронизация: $lastSyncLabel", color = SamuraiSyncMuted, style = MaterialTheme.typography.bodySmall)
                Text(
                    if (hasUploadConsent) "Отправка разрешена"
                    else "Можно только загрузить данные с сайта",
                    color = SamuraiSyncMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (hasUploadConsent) synchronize(uploadLocalData = true)
                            else if (clientCount + projectCount > 0) showUploadConsent = true
                            else synchronize(uploadLocalData = false)
                        },
                        enabled = !isBusy && !isLoadingLocalCounts,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (isBusy) "Синхронизируем…" else "Синхронизировать")
                    }
                    OutlinedButton(
                        onClick = { showDisconnectConfirm = true },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Отключить")
                    }
                }
            }

            message?.let { Text(it, color = SamuraiSyncTeal, style = MaterialTheme.typography.bodySmall) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }

    if (showUploadConsent) {
        AlertDialog(
            onDismissRequest = { showUploadConsent = false },
            title = { Text("Разрешить первую отправку?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("При согласии будут отправлены $clientCount карточек клиентов и $projectCount основных карточек проектов.")
                    Text("Клиент: имя, телефон, сайт/домен, адрес и дата создания. Проект: название, сумма проекта (не платежи), статус, дата создания и срок, следующий шаг и его дата, заметки, плановое время, этап сметы и настройка проверки сайта.")
                    Text("Пароли REG.RU, этап воронки клиента, отдельные оплаты и расходы, чеки, вложения, история общения, продления, таймеры, позиции смет и задачи не отправляются. После разрешения ограниченные поля карточек смогут автоматически отправляться при включённой автосинхронизации и изменениях на телефоне; автоматическую отправку можно выключить переключателем.")
                    if (pendingConflicts != null) {
                        Text("Чтобы оставить выбранную версию с телефона, требуется разрешить отправку. После согласия синхронизация отправит перечисленные карточки, а не только конфликтующую запись.")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    tokenStore.grantUploadConsent()
                    hasUploadConsent = true
                    showUploadConsent = false
                    if (pendingConflicts != null) resolveConflicts(uploadConsentJustGranted = true)
                    else synchronize(uploadLocalData = true)
                }) { Text("Разрешить и синхронизировать") }
            },
            dismissButton = {
                if (pendingConflicts != null) {
                    TextButton(onClick = { showUploadConsent = false }) { Text("Вернуться к выбору") }
                } else {
                    Row {
                        TextButton(onClick = {
                            showUploadConsent = false
                            synchronize(uploadLocalData = false)
                        }) { Text("Только загрузить с сайта") }
                        TextButton(onClick = { showUploadConsent = false }) { Text("Отмена") }
                    }
                }
            },
        )
    }

    if (showDisconnectConfirm) {
        AlertDialog(
            onDismissRequest = { showDisconnectConfirm = false },
            title = { Text("Отключить этот телефон?") },
            text = { Text("Доступ синхронизации будет отозван на сайте. Записи и отдельные резервные копии на телефоне останутся на месте.") },
            confirmButton = {
                TextButton(onClick = ::revokeDevice, enabled = !isBusy) { Text("Отключить") }
            },
            dismissButton = { TextButton(onClick = { showDisconnectConfirm = false }) { Text("Отмена") } },
        )
    }

    pendingConflicts?.takeUnless { showUploadConsent }?.let { pending ->
        AlertDialog(
            onDismissRequest = {
                if (!isBusy) {
                    pendingConflicts = null
                    conflictResolutions = emptyMap()
                    message = "Конфликты не разрешены. При следующей синхронизации данные будут проверены заново."
                }
            },
            title = { Text("Выберите версию записей") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Эти записи менялись и на телефоне, и на сайте. Пока вы не выберете вариант, синхронизация их не перезапишет.")
                    pending.conflicts.forEach { conflict ->
                        val localDetails = syncConflictDetails(pending.localSnapshot, conflict)
                        val siteDetails = syncConflictDetails(pending.remoteSnapshot, conflict)
                        val resolution = conflictResolutions[conflict.key]
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.softSurface),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Text(
                                    "${if (conflict.entityType == SamuraiSyncEntityType.CLIENT) "Клиент" else "Проект"}: ${conflict.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text("На телефоне · $localDetails", style = MaterialTheme.typography.bodySmall, color = SamuraiSyncInk)
                                Text("На сайте · $siteDetails", style = MaterialTheme.typography.bodySmall, color = SamuraiSyncInk)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = resolution == SamuraiSyncResolution.KEEP_PHONE,
                                        onClick = { conflictResolutions = conflictResolutions + (conflict.key to SamuraiSyncResolution.KEEP_PHONE) },
                                        label = { Text("Оставить телефон") },
                                    )
                                    FilterChip(
                                        selected = resolution == SamuraiSyncResolution.KEEP_SITE,
                                        onClick = { conflictResolutions = conflictResolutions + (conflict.key to SamuraiSyncResolution.KEEP_SITE) },
                                        label = { Text("Оставить сайт") },
                                    )
                                }
                            }
                        }
                    }
                    Text("Выбор применяется только к перечисленным карточкам клиента и основным полям проекта. Оплаты, пароли и вложения не участвуют в синхронизации.", style = MaterialTheme.typography.bodySmall, color = SamuraiSyncMuted)
                    error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = ::resolveConflicts,
                    enabled = !isBusy && pending.conflicts.all { it.key in conflictResolutions },
                ) { Text(if (isBusy) "Сохраняем…" else "Применить выбор") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (!isBusy) {
                            pendingConflicts = null
                            conflictResolutions = emptyMap()
                            message = "Конфликты не разрешены. При следующей синхронизации данные будут проверены заново."
                        }
                    },
                    enabled = !isBusy,
                ) { Text("Не сейчас") }
            },
        )
    }
}

private fun syncConflictDetails(snapshot: SamuraiSyncSnapshot, conflict: SamuraiSyncConflict): String = when (conflict.entityType) {
    SamuraiSyncEntityType.CLIENT -> snapshot.clients.firstOrNull { it.id == conflict.id }?.let { client ->
        listOfNotNull(
            "имя: ${client.name}",
            "телефон: ${client.phone}",
            client.website.takeIf(String::isNotBlank)?.let { "сайт: $it" },
            client.address.takeIf(String::isNotBlank)?.let { "адрес: $it" },
        ).joinToString(" · ")
    }
    SamuraiSyncEntityType.PROJECT -> snapshot.projects.firstOrNull { it.id == conflict.id }?.let { project ->
        listOfNotNull(
            "проект: ${project.title}",
            "сумма: ${formatMoney(project.totalKopecks)}",
            "статус: ${project.status.label}",
            project.deadlineAt?.let { "срок: ${DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()).format(Date(it))}" },
            project.nextAction.takeIf(String::isNotBlank)?.let { "следующий шаг: ${it.take(100)}" },
            project.notes.takeIf(String::isNotBlank)?.let { "заметка: ${it.take(100)}" },
        ).joinToString(" · ")
    }
} ?: "Запись уже отсутствует в одной из версий"
