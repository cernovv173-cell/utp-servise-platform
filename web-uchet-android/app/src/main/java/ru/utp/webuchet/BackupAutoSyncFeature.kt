package ru.utp.webuchet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.utp.webuchet.data.BackupEncryption
import ru.utp.webuchet.data.BackupPassphraseStore
import ru.utp.webuchet.data.BackupSyncScheduler
import ru.utp.webuchet.data.BackupSyncState
import ru.utp.webuchet.data.BackupSyncStateStore
import ru.utp.webuchet.data.STATUS_DISABLED
import ru.utp.webuchet.data.STATUS_FAILED
import ru.utp.webuchet.data.STATUS_IDLE
import ru.utp.webuchet.data.STATUS_NEEDS_LOGIN
import ru.utp.webuchet.data.STATUS_NEEDS_PASSPHRASE
import ru.utp.webuchet.data.STATUS_QUEUED
import ru.utp.webuchet.data.STATUS_RUNNING
import ru.utp.webuchet.data.STATUS_SUCCESS
import ru.utp.webuchet.data.STATUS_WAITING_RETRY
import ru.utp.webuchet.data.RemoteEncryptedBackup
import ru.utp.webuchet.data.UpdateSessionStore
import ru.utp.webuchet.data.WebUchetUpdateClient
import ru.utp.webuchet.data.WebUchetUpdateException
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BackupMuted get() = SamuraiThemeRuntime.palette.muted
private val BackupTeal get() = SamuraiThemeRuntime.palette.primary
private val BackupInk get() = SamuraiThemeRuntime.palette.ink

@Composable
internal fun BackupAutoSyncFeature(
    sessionStore: UpdateSessionStore,
    passphraseStore: BackupPassphraseStore,
    onRemoteBackupReady: (File) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stateStore = remember(context) { BackupSyncStateStore(context) }
    var state by remember { mutableStateOf(stateStore.read()) }
    var hasAdminSession by remember { mutableStateOf(!sessionStore.readToken().isNullOrBlank()) }
    var hasReadablePassphrase by remember { mutableStateOf(!passphraseStore.readPassphrase().isNullOrBlank()) }
    var showPassphraseDialog by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    var actionError by remember { mutableStateOf<String?>(null) }
    var remoteBackups by remember { mutableStateOf<List<RemoteEncryptedBackup>>(emptyList()) }
    var isLoadingRemoteBackups by remember { mutableStateOf(false) }
    var downloadingBackupId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(context) {
        while (isActive) {
            state = stateStore.read()
            hasAdminSession = !sessionStore.readToken().isNullOrBlank()
            hasReadablePassphrase = !passphraseStore.readPassphrase().isNullOrBlank()
            delay(1500)
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Копия на OneDash", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            state.lastSuccessAt?.let { timestamp ->
                Text(
                    "Последняя копия на сервере: ${formatBackupTimestamp(timestamp)}",
                    color = BackupInk,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                when {
                    !hasAdminSession -> "Для загрузки войдите в аккаунт полного администратора выше."
                    !hasReadablePassphrase -> "Задайте отдельную парольную фразу для серверных копий."
                    else -> syncStatusLabel(state)
                },
                color = if (state.status == STATUS_FAILED) MaterialTheme.colorScheme.error else BackupMuted,
                style = MaterialTheme.typography.bodySmall,
            )
            state.lastError?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            actionError?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.enabled) {
                    Button(
                        onClick = {
                            actionError = null
                            BackupSyncScheduler.scheduleManual(context)
                            state = stateStore.read()
                        },
                        enabled = hasAdminSession && hasReadablePassphrase,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(if (state.status == STATUS_RUNNING) "Создаём копию…" else "Отправить сейчас")
                    }
                    TextButton(
                        onClick = {
                            BackupSyncScheduler.cancel(context)
                            stateStore.setEnabled(false)
                            state = stateStore.read()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Выключить")
                    }
                } else {
                    Button(
                        onClick = {
                            actionError = null
                            if (hasReadablePassphrase) {
                                stateStore.setEnabled(true)
                                BackupSyncScheduler.scheduleIfConfigured(context)
                                state = stateStore.read()
                            } else {
                                showPassphraseDialog = true
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Включить")
                    }
                    if (hasReadablePassphrase && hasAdminSession) {
                        OutlinedButton(
                            onClick = {
                                actionError = null
                                BackupSyncScheduler.scheduleManual(context)
                                state = stateStore.read()
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Копия сейчас")
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = {
                    val token = sessionStore.readToken().orEmpty()
                    if (token.isBlank()) {
                        actionError = "Сначала войдите в аккаунт полного администратора."
                    } else {
                        isLoadingRemoteBackups = true
                        actionError = null
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { runCatching { WebUchetUpdateClient.listEncryptedBackups(token) } }
                            result.fold(
                                onSuccess = { remoteBackups = it; if (it.isEmpty()) actionError = "На OneDash пока нет сохранённых копий." },
                                onFailure = { failure ->
                                    if ((failure as? WebUchetUpdateException)?.isAuthenticationRejected == true) {
                                        sessionStore.clear()
                                        BackupSyncScheduler.cancel(context)
                                        hasAdminSession = false
                                    }
                                    actionError = failure.message ?: "Не удалось загрузить список копий."
                                },
                            )
                            isLoadingRemoteBackups = false
                        }
                    }
                },
                enabled = hasAdminSession && !isLoadingRemoteBackups && downloadingBackupId == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (isLoadingRemoteBackups) "Загружаем список…" else "Показать копии с OneDash")
            }
            remoteBackups.forEach { remote ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(formatRemoteBackupTimestamp(remote.createdAt), color = BackupInk, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
                        Text(formatRemoteBackupSize(remote.sizeBytes), color = BackupMuted, style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(
                        enabled = downloadingBackupId == null,
                        onClick = {
                            val token = sessionStore.readToken().orEmpty()
                            if (token.isBlank()) {
                                actionError = "Сессия администратора завершилась. Войдите снова."
                            } else {
                                downloadingBackupId = remote.id
                                actionError = null
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching { WebUchetUpdateClient.downloadEncryptedBackup(token, remote, context.cacheDir) }
                                    }
                                    result.fold(
                                        onSuccess = onRemoteBackupReady,
                                        onFailure = { failure ->
                                            if ((failure as? WebUchetUpdateException)?.isAuthenticationRejected == true) {
                                                sessionStore.clear()
                                                BackupSyncScheduler.cancel(context)
                                                hasAdminSession = false
                                            }
                                            actionError = failure.message ?: "Не удалось скачать копию."
                                        },
                                    )
                                    downloadingBackupId = null
                                }
                            }
                        },
                    ) { Text(if (downloadingBackupId == remote.id) "Загрузка…" else "Подготовить") }
                }
            }
        }
    }

    if (showPassphraseDialog) {
        AlertDialog(
            onDismissRequest = {
                showPassphraseDialog = false
                passphrase = ""
                confirmPassphrase = ""
            },
            title = { Text("Настроить автокопирование") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("Придумайте уникальную фразу и сохраните её вне телефона. Она понадобится для восстановления с OneDash.")
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Парольная фраза") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    OutlinedTextField(
                        value = confirmPassphrase,
                        onValueChange = { confirmPassphrase = it },
                        label = { Text("Повторите фразу") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    Text(
                        "Минимум ${BackupEncryption.MIN_PASSPHRASE_LENGTH} символов. Фраза шифруется ключом Android Keystore и никогда не отправляется на сервер.",
                        color = BackupMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = passphrase.length >= BackupEncryption.MIN_PASSPHRASE_LENGTH && passphrase == confirmPassphrase,
                    onClick = {
                        val selectedPassphrase = passphrase
                        runCatching { passphraseStore.savePassphrase(selectedPassphrase) }
                            .onSuccess {
                                showPassphraseDialog = false
                                passphrase = ""
                                confirmPassphrase = ""
                                actionError = null
                                hasReadablePassphrase = true
                                stateStore.setEnabled(true)
                                BackupSyncScheduler.scheduleIfConfigured(context)
                                state = stateStore.read()
                            }
                            .onFailure { failure ->
                                actionError = failure.message ?: "Не удалось безопасно сохранить фразу на телефоне."
                            }
                    },
                ) { Text("Сохранить и включить") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPassphraseDialog = false
                    passphrase = ""
                    confirmPassphrase = ""
                }) { Text("Отмена") }
            },
        )
    }
}

private fun syncStatusLabel(state: BackupSyncState): String = when (state.status) {
    STATUS_QUEUED -> "Копия ожидает отправки. Автоматическая загрузка работает только через Wi‑Fi."
    STATUS_RUNNING -> "Шифруем копию и отправляем её на сервер…"
    STATUS_WAITING_RETRY -> "Временная ошибка — приложение повторит отправку автоматически."
    STATUS_SUCCESS -> "Копия зашифрована и подтверждена сервером OneDash."
    STATUS_NEEDS_LOGIN -> "Сессия администратора завершилась. Войдите снова, чтобы продолжить."
    STATUS_NEEDS_PASSPHRASE -> "Парольная фраза недоступна. Настройте её снова."
    STATUS_FAILED -> "Не удалось подготовить или сохранить последнюю копию. Проверьте сообщение об ошибке."
    STATUS_DISABLED -> "Автоматическая отправка выключена."
    STATUS_IDLE -> if (state.enabled) "Автокопирование включено; следующая копия отправится после изменения данных." else "Автокопирование пока выключено."
    else -> "Состояние синхронизации: ${state.status}."
}

private fun formatBackupTimestamp(timestamp: Long): String =
    SimpleDateFormat("d MMM yyyy, HH:mm", Locale("ru", "RU")).format(Date(timestamp))

private fun formatRemoteBackupTimestamp(value: String): String = runCatching {
    SimpleDateFormat("d MMM yyyy, HH:mm", Locale("ru", "RU")).format(java.time.Instant.parse(value).toEpochMilli().let(::Date))
}.getOrElse { "Дата копии неизвестна" }

private fun formatRemoteBackupSize(bytes: Long): String =
    if (bytes < 1024L * 1024L) "${bytes / 1024L} КБ" else String.format(Locale("ru", "RU"), "%.1f МБ", bytes / (1024.0 * 1024.0))
