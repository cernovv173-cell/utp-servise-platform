package ru.utp.webuchet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.utp.webuchet.data.AppLockController
import ru.utp.webuchet.data.AppLockPolicy
import ru.utp.webuchet.data.AppLockSettings

private val SettingsCanvas = Color(0xFFF6F4EF)
private val SettingsInk = Color(0xFF222D35)
private val SettingsMuted = Color(0xFF67747A)
private val SettingsTeal = Color(0xFF4E766F)
private val SettingsRed = Color(0xFFAD493D)
private val SettingsBorder = Color(0xFFE5E2DB)

/** App settings: the entry protection section (PIN, biometrics, auto-lock) and app info. */
@Composable
internal fun SettingsScreen(
    appLock: AppLockController,
    versionLabel: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val settings = appLock.settings
    val biometricsAvailable = remember(context) { isBiometricLoginAvailable(context) }
    var showSetPin by remember { mutableStateOf(false) }
    var showChangePin by remember { mutableStateOf(false) }
    var showDisablePin by remember { mutableStateOf(false) }
    var autoLockMenu by remember { mutableStateOf(false) }

    LaunchedEffect(biometricsAvailable, settings.biometricEnabled) {
        if (!biometricsAvailable && settings.biometricEnabled) appLock.setBiometricEnabled(false)
    }

    TextButton(onClick = onBack) { Text("←  Назад") }
    Text("Настройки", style = MaterialTheme.typography.headlineSmall, color = SettingsInk, fontWeight = FontWeight.Bold)

    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Защита входа", style = MaterialTheme.typography.titleMedium, color = SettingsInk, fontWeight = FontWeight.Bold)
            if (!settings.hasPin) {
                Text(
                    "Сейчас приложение открывается без защиты. ПИН-код или отпечаток пальца попросят при запуске и после возврата в приложение.",
                    color = SettingsMuted,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = { showSetPin = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Установить ПИН-код") }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("ПИН-код включён", color = SettingsInk, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Код из ${settings.pinLength} цифр · запрашивается при запуске приложения",
                        color = SettingsMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { showChangePin = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Изменить") }
                    OutlinedButton(
                        onClick = { showDisablePin = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Отключить", color = SettingsRed) }
                }
                HorizontalDivider(color = SettingsBorder)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Вход по отпечатку", color = SettingsInk, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (biometricsAvailable) "Биометрия Android: отпечаток или лицо"
                            else "Недоступно: настройте отпечаток в системе Android",
                            color = SettingsMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(
                        checked = settings.biometricEnabled && biometricsAvailable,
                        enabled = biometricsAvailable,
                        onCheckedChange = { appLock.setBiometricEnabled(it) },
                    )
                }
                HorizontalDivider(color = SettingsBorder)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Блокировать после выхода из приложения",
                        color = SettingsInk,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Box {
                        TextButton(onClick = { autoLockMenu = true }) {
                            Text(autoLockLabel(settings.autoLockMinutes) + "  ▾", color = SettingsTeal, fontWeight = FontWeight.SemiBold)
                        }
                        DropdownMenu(expanded = autoLockMenu, onDismissRequest = { autoLockMenu = false }) {
                            AppLockSettings.AUTO_LOCK_OPTIONS.forEach { minutes ->
                                DropdownMenuItem(
                                    text = { Text(autoLockLabel(minutes)) },
                                    onClick = {
                                        autoLockMenu = false
                                        appLock.setAutoLockMinutes(minutes)
                                    },
                                )
                            }
                        }
                    }
                }
                Text(
                    "Если приложение остаётся в фоне дольше выбранного времени, при возврате снова потребуется ПИН-код или отпечаток. После полного закрытия приложения код запрашивается всегда.",
                    color = SettingsMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(
                    onClick = { appLock.lock() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Заблокировать сейчас") }
            }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Как работает защита", color = SettingsInk, fontWeight = FontWeight.SemiBold)
            Text(
                "ПИН-код хранится только на этом телефоне в виде хеша и не попадает ни в резервную копию .wubak, ни на сайт. Восстановить забытый код нельзя.",
                color = SettingsMuted,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Важно: ПИН-код закрывает вход в приложение, но сам по себе не шифрует локальную базу данных. Защищайте телефон блокировкой экрана и не оставляйте его разблокированным.",
                color = SettingsMuted,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "После ${AppLockPolicy.MAX_ATTEMPTS} неверных попыток ввод блокируется на ${AppLockPolicy.LOCKOUT_MILLIS / 1000} секунд. На Android 13+ при включённой защите миниатюра приложения скрыта в списке недавних.",
                color = SettingsMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("О приложении", color = SettingsInk, fontWeight = FontWeight.SemiBold)
            Text("Жизнь самурая · версия $versionLabel", color = SettingsInk, style = MaterialTheme.typography.bodyMedium)
            Text(
                "Клиенты, проекты, оплаты и чеки хранятся только на этом телефоне. Интернет нужен лишь для закрытой проверки обновлений приложения на сайте.",
                color = SettingsMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    if (showSetPin) {
        SetPinDialog(
            onDismiss = { showSetPin = false },
            onSave = { pin ->
                appLock.setPin(pin)
                showSetPin = false
            },
        )
    }
    if (showChangePin) {
        ChangePinDialog(
            checkCurrentPin = { current -> withContext(Dispatchers.Default) { appLock.matchesPin(current) } },
            onDismiss = { showChangePin = false },
            onSave = { pin ->
                appLock.setPin(pin)
                showChangePin = false
            },
        )
    }
    if (showDisablePin) {
        DisablePinDialog(
            checkCurrentPin = { current -> withContext(Dispatchers.Default) { appLock.matchesPin(current) } },
            onDismiss = { showDisablePin = false },
            onConfirm = {
                appLock.clearPin()
                showDisablePin = false
            },
        )
    }
}

private fun autoLockLabel(minutes: Int): String = when (minutes) {
    1 -> "Через 1 минуту"
    5 -> "Через 5 минут"
    15 -> "Через 15 минут"
    -1 -> "Не блокировать"
    else -> "Через $minutes мин"
}

@Composable
private fun SetPinDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый ПИН-код") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PinField(pin, { pin = it; error = null }, "ПИН-код, ${AppLockPolicy.MIN_PIN_LENGTH}–${AppLockPolicy.MAX_PIN_LENGTH} цифр")
                PinField(repeat, { repeat = it; error = null }, "Повторите ПИН-код")
                error?.let { Text(it, color = SettingsRed, style = MaterialTheme.typography.bodySmall) }
                Text(
                    "Не используйте 0000, 1111, 1234 и другие простые сочетания. Запомните код: восстановить его невозможно.",
                    color = SettingsMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val problem = when {
                    !AppLockPolicy.isValidFormat(pin) -> "ПИН-код должен состоять из ${AppLockPolicy.MIN_PIN_LENGTH}–${AppLockPolicy.MAX_PIN_LENGTH} цифр."
                    AppLockPolicy.isWeak(pin) -> "Слишком простой код: не используйте одинаковые или идущие подряд цифры."
                    pin != repeat -> "Коды не совпадают."
                    else -> null
                }
                if (problem != null) error = problem else onSave(pin.toString())
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.94f),
    )
}

@Composable
private fun ChangePinDialog(
    checkCurrentPin: suspend (String) -> Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Изменить ПИН-код") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PinField(current, { current = it; error = null }, "Текущий ПИН-код", enabled = !checking)
                PinField(pin, { pin = it; error = null }, "Новый ПИН-код", enabled = !checking)
                PinField(repeat, { repeat = it; error = null }, "Повторите новый код", enabled = !checking)
                error?.let { Text(it, color = SettingsRed, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = !checking, onClick = {
                scope.launch {
                    checking = true
                    val currentMatches = checkCurrentPin(current.toString())
                    checking = false
                    val problem = when {
                        !currentMatches -> "Текущий ПИН-код неверен."
                        !AppLockPolicy.isValidFormat(pin) -> "Новый код должен состоять из ${AppLockPolicy.MIN_PIN_LENGTH}–${AppLockPolicy.MAX_PIN_LENGTH} цифр."
                        AppLockPolicy.isWeak(pin) -> "Слишком простой код: не используйте одинаковые или идущие подряд цифры."
                        pin != repeat -> "Новые коды не совпадают."
                        else -> null
                    }
                    if (problem != null) error = problem else onSave(pin.toString())
                }
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !checking) { Text("Отмена") } },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.94f),
    )
}

@Composable
private fun DisablePinDialog(
    checkCurrentPin: suspend (String) -> Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Отключить защиту входа?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Приложение снова будет открываться без ПИН-кода и отпечатка. Данные на телефоне останутся на месте.")
                PinField(current, { current = it; error = null }, "Текущий ПИН-код", enabled = !checking)
                error?.let { Text(it, color = SettingsRed, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = !checking, onClick = {
                scope.launch {
                    checking = true
                    val currentMatches = checkCurrentPin(current.toString())
                    checking = false
                    if (currentMatches) onConfirm() else error = "ПИН-код неверен."
                }
            }) { Text("Отключить", color = SettingsRed) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !checking) { Text("Отмена") } },
    )
}

@Composable
private fun PinField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { changed ->
            onValueChange(changed.filter { it in '0'..'9' }.take(AppLockPolicy.MAX_PIN_LENGTH))
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        shape = RoundedCornerShape(12.dp),
    )
}
