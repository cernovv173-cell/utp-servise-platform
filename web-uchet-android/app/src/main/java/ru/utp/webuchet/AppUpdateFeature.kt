package ru.utp.webuchet

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.utp.webuchet.data.RemoteAppUpdate
import ru.utp.webuchet.data.UpdateSessionStore
import ru.utp.webuchet.data.WebUchetUpdateClient
import ru.utp.webuchet.data.WebUchetUpdateException
import java.io.File

private const val APK_CONTENT_TYPE = "application/vnd.android.package-archive"

@Composable
internal fun AppUpdateFeature(
    sessionStore: UpdateSessionStore,
    visible: Boolean,
    onSessionChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var token by remember(sessionStore) { mutableStateOf(sessionStore.readToken()) }
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var update by remember { mutableStateOf<RemoteAppUpdate?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var isLoggingIn by remember { mutableStateOf(false) }
    var isChecking by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var checkRequest by remember { mutableIntStateOf(0) }
    var showUpdatePrompt by remember { mutableStateOf(false) }
    var pendingInstall by remember { mutableStateOf<File?>(null) }

    fun showFailure(failure: Throwable, defaultMessage: String) {
        val updateFailure = failure as? WebUchetUpdateException
        if (updateFailure?.isAuthenticationRejected == true) {
            sessionStore.clear()
            token = null
            onSessionChanged(false)
        }
        statusIsError = true
        statusMessage = failure.message?.takeIf { it.isNotBlank() } ?: defaultMessage
    }

    @Suppress("DEPRECATION")
    fun launchInstaller(file: File) {
        try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.files",
                file,
            )
            val installIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                setDataAndType(contentUri, APK_CONTENT_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            statusIsError = false
            statusMessage = "Передайте установку Android и подтвердите её в системном окне."
        } catch (failure: ActivityNotFoundException) {
            statusIsError = true
            statusMessage = "На устройстве не найден установщик APK. Скачайте файл из админки сайта."
        } catch (failure: Exception) {
            statusIsError = true
            statusMessage = failure.message ?: "Не удалось открыть системный установщик Android."
        }
    }

    val installSourceSettings = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val file = pendingInstall
        pendingInstall = null
        if (file == null) return@rememberLauncherForActivityResult
        if (context.packageManager.canRequestPackageInstalls()) {
            launchInstaller(file)
        } else {
            statusIsError = true
            statusMessage = "Разрешение не включено. Разрешите установку для этого приложения и повторите попытку."
        }
    }

    fun startDownload(availableUpdate: RemoteAppUpdate) {
        val activeToken = token ?: return
        isDownloading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    WebUchetUpdateClient.downloadUpdate(
                        activeToken,
                        availableUpdate,
                        context.cacheDir,
                    )
                }
            }
            isDownloading = false
            result.fold(
                onSuccess = { apkFile ->
                    statusIsError = false
                    statusMessage = "APK скачан и проверен. Android запросит подтверждение установки."
                    if (context.packageManager.canRequestPackageInstalls()) {
                        launchInstaller(apkFile)
                    } else {
                        pendingInstall = apkFile
                        try {
                            installSourceSettings.launch(
                                Intent(
                                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    "package:${context.packageName}".toUri(),
                                ),
                            )
                        } catch (failure: ActivityNotFoundException) {
                            pendingInstall = null
                            statusIsError = true
                            statusMessage = "Разрешите установку APK для приложения в настройках Android, затем повторите попытку."
                        }
                    }
                },
                onFailure = { failure ->
                    showFailure(failure, "Не удалось скачать обновление.")
                },
            )
        }
    }

    LaunchedEffect(token, checkRequest) {
        val activeToken = token ?: return@LaunchedEffect
        isChecking = true
        try {
            val result = withContext(Dispatchers.IO) {
                runCatching { WebUchetUpdateClient.checkForUpdate(activeToken) }
            }
            result.fold(
                onSuccess = { availableUpdate ->
                    update = availableUpdate
                    statusIsError = false
                    statusMessage = if (availableUpdate == null) {
                        "Установлена последняя доступная версия."
                    } else {
                        "Доступна версия ${availableUpdate.versionName}."
                    }
                    showUpdatePrompt = availableUpdate != null
                },
                onFailure = { failure -> showFailure(failure, "Не удалось проверить обновления.") },
            )
        } finally {
            isChecking = false
        }
    }

    if (visible) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Обновление приложения",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Закрытая проверка для администратора",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Данные клиентов, проектов, оплат и чеков остаются на телефоне. Если отдельно включить автокопирование, на OneDash отправляется только зашифрованный файл .wubak; парольная фраза не отправляется. Сайт также проверяет наличие обновлений APK.",
                        style = MaterialTheme.typography.bodyMedium,
                    )

                    if (token == null) {
                        OutlinedTextField(
                            value = identifier,
                            onValueChange = { identifier = it },
                            label = { Text("Email или логин администратора") },
                            singleLine = true,
                            enabled = !isLoggingIn,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Пароль") },
                            singleLine = true,
                            enabled = !isLoggingIn,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                val selectedIdentifier = identifier.trim()
                                val selectedPassword = password
                                password = ""
                                isLoggingIn = true
                                statusMessage = null
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching {
                                            WebUchetUpdateClient.loginFullAdministrator(
                                                selectedIdentifier,
                                                selectedPassword,
                                            )
                                        }
                                    }
                                    isLoggingIn = false
                                    result.fold(
                                        onSuccess = { newToken ->
                                            runCatching { sessionStore.saveToken(newToken) }
                                                .onSuccess {
                                                    token = newToken
                                                    onSessionChanged(true)
                                                    statusIsError = false
                                                    statusMessage = "Вы вошли. Проверяем наличие обновлений…"
                                                }
                                                .onFailure { failure ->
                                                    runCatching {
                                                        withContext(Dispatchers.IO) {
                                                            WebUchetUpdateClient.logout(newToken)
                                                        }
                                                    }
                                                    showFailure(
                                                        failure,
                                                        "Не удалось безопасно сохранить сессию на телефоне.",
                                                    )
                                                }
                                        },
                                        onFailure = { failure ->
                                            showFailure(failure, "Не удалось войти в аккаунт администратора.")
                                        },
                                    )
                                }
                            },
                            enabled = !isLoggingIn && identifier.isNotBlank() && password.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(if (isLoggingIn) "Входим…" else "Войти и включить проверку")
                        }
                        Text(
                            "Нужен полный аккаунт администратора сайта. Пароль не сохраняется; токен доступа хранится зашифрованным на телефоне.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        Text(
                            "Аккаунт подключён. Проверка выполняется при запуске приложения; для установки Android попросит отдельное подтверждение.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    showUpdatePrompt = false
                                    checkRequest += 1
                                },
                                enabled = !isChecking && !isDownloading,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text(if (isChecking) "Проверяем…" else "Проверить сейчас")
                            }
                            TextButton(
                                onClick = {
                                    val oldToken = token
                                    token = null
                                    update = null
                                    showUpdatePrompt = false
                                    sessionStore.clear()
                                    onSessionChanged(false)
                                    statusMessage = "Сессия обновлений удалена с телефона."
                                    statusIsError = false
                                    if (oldToken != null) {
                                        scope.launch {
                                            withContext(Dispatchers.IO) {
                                                runCatching { WebUchetUpdateClient.logout(oldToken) }
                                            }
                                        }
                                    }
                                },
                                enabled = !isLoggingIn && !isDownloading,
                            ) {
                                Text("Выйти")
                            }
                        }
                        update?.let { availableUpdate ->
                            Text(
                                "Доступно обновление ${availableUpdate.versionName} (сборка ${availableUpdate.versionCode}).",
                                fontWeight = FontWeight.SemiBold,
                            )
                            Button(
                                onClick = { startDownload(availableUpdate) },
                                enabled = !isDownloading && !isChecking,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text(if (isDownloading) "Скачиваем и проверяем APK…" else "Скачать и установить")
                            }
                        }
                    }

                    statusMessage?.let { message ->
                        Text(
                            message,
                            color = if (statusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }

    if (showUpdatePrompt && update != null) {
        val availableUpdate = update!!
        AlertDialog(
            onDismissRequest = { showUpdatePrompt = false },
            title = { Text("Доступно обновление") },
            text = {
                Text(
                    "«Жизнь самурая» ${availableUpdate.versionName} готово к установке. APK будет загружен с закрытого раздела сайта, проверен по SHA-256, а установку нужно будет подтвердить в Android.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showUpdatePrompt = false
                    startDownload(availableUpdate)
                }) {
                    Text("Скачать и установить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUpdatePrompt = false }) { Text("Позже") }
            },
        )
    }
}
