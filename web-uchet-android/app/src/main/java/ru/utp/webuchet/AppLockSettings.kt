package ru.utp.webuchet

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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

private val SettingsInk get() = SamuraiThemeRuntime.palette.ink
private val SettingsMuted get() = SamuraiThemeRuntime.palette.muted
private val SettingsTeal get() = SamuraiThemeRuntime.palette.primary
private val SettingsRed get() = SamuraiThemeRuntime.palette.danger
private val SettingsBorder get() = SamuraiThemeRuntime.palette.border

/** App settings: the entry protection section (PIN, biometrics, auto-lock) and app info. */
@Composable
internal fun SettingsScreen(
    appLock: AppLockController,
    versionLabel: String,
    currentSkin: SamuraiSkin,
    onSkinChange: (SamuraiSkin) -> Unit,
    onOpenBackup: () -> Unit,
    onOpenHelp: () -> Unit,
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
    WorkspaceSectionHeading("Настройки", "Оформление, вход и безопасность")
    SamuraiAppearanceCard(currentSkin = currentSkin, onSkinChange = onSkinChange)
    ReminderSettingsCard()

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenBackup),
        colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Копия и синхронизация", color = SettingsInk, fontWeight = FontWeight.SemiBold)
            Text("›", color = SettingsTeal, fontWeight = FontWeight.Bold)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenHelp),
        colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Справка", color = SettingsInk, fontWeight = FontWeight.SemiBold)
            Text("›", color = SettingsTeal, fontWeight = FontWeight.Bold)
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Защита входа", style = MaterialTheme.typography.titleMedium, color = SettingsInk, fontWeight = FontWeight.Bold)
            if (!settings.hasPin) {
                Text("Защита выключена", color = SettingsMuted, style = MaterialTheme.typography.bodySmall)
                Button(
                    onClick = { showSetPin = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Установить ПИН-код") }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("ПИН-код включён", color = SettingsInk, fontWeight = FontWeight.SemiBold)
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
                        Text("Биометрия", color = SettingsInk, fontWeight = FontWeight.SemiBold)
                        if (!biometricsAvailable) Text("Недоступно", color = SettingsMuted, style = MaterialTheme.typography.bodySmall)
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
                        "Автоблокировка",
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
                OutlinedButton(
                    onClick = { appLock.lock() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Заблокировать сейчас") }
            }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("О приложении", color = SettingsInk, fontWeight = FontWeight.SemiBold)
            Text("Жизнь самурая · $versionLabel", color = SettingsMuted, style = MaterialTheme.typography.bodySmall)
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

@Composable
private fun ReminderSettingsCard() {
    val context = LocalContext.current
    var reminderSound by remember(context) { mutableStateOf(ru.utp.webuchet.data.ReminderPreferences.reminderSoundEnabled(context)) }
    var completionSound by remember(context) { mutableStateOf(ru.utp.webuchet.data.ReminderPreferences.completionSoundEnabled(context)) }
    var quietHours by remember(context) { mutableStateOf(ru.utp.webuchet.data.ReminderPreferences.quietHoursEnabled(context)) }
    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Напоминания и звуки", style = MaterialTheme.typography.titleMedium, color = SettingsInk, fontWeight = FontWeight.Bold)
            PreferenceSwitchRow("Мягкий звук напоминаний", "Короткий тихий звон", reminderSound, {
                reminderSound = it
                ru.utp.webuchet.data.ReminderPreferences.setReminderSoundEnabled(context, it)
            })
            HorizontalDivider(color = SettingsBorder)
            PreferenceSwitchRow("Звук «Готово»", "После завершения дела, проекта или записи оплаты", completionSound, {
                completionSound = it
                ru.utp.webuchet.data.ReminderPreferences.setCompletionSoundEnabled(context, it)
            })
            HorizontalDivider(color = SettingsBorder)
            PreferenceSwitchRow("Тихие часы", "Без звука с 22:00 до 08:00", quietHours, {
                quietHours = it
                ru.utp.webuchet.data.ReminderPreferences.setQuietHoursEnabled(context, it)
            })
            Text("Android может задержать уведомление в режиме энергосбережения. Разрешения приложения и настройки звука телефона остаются главными.", color = SettingsMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PreferenceSwitchRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = SettingsInk, fontWeight = FontWeight.SemiBold)
            Text(description, color = SettingsMuted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SamuraiAppearanceCard(currentSkin: SamuraiSkin, onSkinChange: (SamuraiSkin) -> Unit) {
    val palette = SamuraiThemeRuntime.palette
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Стиль приложения", style = MaterialTheme.typography.titleMedium, color = SettingsInk, fontWeight = FontWeight.Bold)
            SamuraiSkin.entries.forEach { option ->
                val selected = option == currentSkin
                val colors = option.palette
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onSkinChange(option) },
                    colors = CardDefaults.cardColors(containerColor = if (selected) colors.softPrimary else palette.softSurface),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(option.title, modifier = Modifier.weight(1f), color = SettingsInk, fontWeight = FontWeight.SemiBold)
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(colors.canvas, colors.primary, colors.secondary).forEach { swatch ->
                                    Box(Modifier.size(12.dp).background(swatch, CircleShape))
                                }
                            }
                            if (selected) Text("✓", color = palette.secondary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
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
