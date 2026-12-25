package ru.utp.webuchet

import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ru.utp.webuchet.data.AppLockController
import ru.utp.webuchet.data.AppLockPolicy
import ru.utp.webuchet.data.PinCheckResult
import java.util.Locale

private val LockCanvas get() = SamuraiThemeRuntime.palette.canvas
private val LockInk get() = SamuraiThemeRuntime.palette.ink
private val LockMuted get() = SamuraiThemeRuntime.palette.muted
private val LockRed get() = SamuraiThemeRuntime.palette.danger

/** Full-screen lock with a numeric keypad and optional fingerprint/biometric shortcut. */
@Composable
internal fun LockScreen(appLock: AppLockController) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val scope = rememberCoroutineScope()
    val pinLength = appLock.settings.pinLength
        .coerceIn(AppLockPolicy.MIN_PIN_LENGTH, AppLockPolicy.MAX_PIN_LENGTH)
    val biometricsAvailable = remember(context) { isBiometricLoginAvailable(context) }
    val biometricEnabled = appLock.settings.biometricEnabled && biometricsAvailable && activity != null

    var pin by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var biometricBlocked by remember { mutableStateOf(false) }
    var lockedUntilElapsed by remember { mutableStateOf(appLock.settings.lockedUntilElapsedMillis) }
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    val remainingMillis = (lockedUntilElapsed - nowElapsed).coerceAtLeast(0L)
    val inputEnabled = remainingMillis == 0L && !checking

    LaunchedEffect(lockedUntilElapsed) {
        nowElapsed = SystemClock.elapsedRealtime()
        while (lockedUntilElapsed > nowElapsed) {
            delay(200L)
            nowElapsed = SystemClock.elapsedRealtime()
        }
    }

    val prompt = remember(activity) {
        val owner = activity ?: return@remember null
        BiometricPrompt(
            owner,
            ContextCompat.getMainExecutor(owner),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    appLock.onBiometricSucceeded()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    when (errorCode) {
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_CANCELED,
                        -> Unit
                        BiometricPrompt.ERROR_LOCKOUT,
                        BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
                        -> {
                            biometricBlocked = true
                            message = "Слишком много попыток отпечатка. Введите ПИН-код."
                        }
                        else -> message = "Вход по отпечатку сейчас недоступен. Введите ПИН-код."
                    }
                }
            },
        )
    }
    val promptInfo = remember {
        BiometricPrompt.PromptInfo.Builder()
            .setTitle("Жизнь самурая")
            .setSubtitle("Подтвердите личность, чтобы открыть данные")
            .setNegativeButtonText("Ввести ПИН-код")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .setConfirmationRequired(false)
            .build()
    }

    LaunchedEffect(biometricEnabled, prompt) {
        if (biometricEnabled && prompt != null) {
            // Let the lock screen and its activity resume before asking the system for biometrics.
            delay(350L)
            runCatching { prompt.authenticate(promptInfo) }
                .onFailure { message = "Вход по отпечатку сейчас недоступен. Введите ПИН-код." }
        }
    }

    fun submit(candidate: String) {
        checking = true
        scope.launch {
            when (val result = appLock.verifyPin(candidate)) {
                PinCheckResult.Success -> Unit
                is PinCheckResult.Wrong -> {
                    pin = ""
                    message = "Неверный ПИН-код. Осталось попыток: ${result.remainingAttempts}"
                }
                is PinCheckResult.Locked -> {
                    pin = ""
                    message = null
                    lockedUntilElapsed = SystemClock.elapsedRealtime() + result.remainingMillis
                }
            }
            checking = false
        }
    }

    fun onDigit(digit: Char) {
        if (!inputEnabled || pin.length >= pinLength) return
        message = null
        val next = pin + digit
        pin = next
        if (next.length == pinLength) submit(next)
    }

    fun onBackspace() {
        if (!inputEnabled || pin.isEmpty()) return
        message = null
        pin = pin.dropLast(1)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LockCanvas)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(84.dp).clip(RoundedCornerShape(24.dp)),
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Жизнь самурая", style = MaterialTheme.typography.titleLarge, color = LockInk, fontWeight = FontWeight.Bold)
                Text(
                    if (biometricEnabled && !biometricBlocked) "Приложите палец или введите ПИН-код" else "Введите ПИН-код",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LockMuted,
                    textAlign = TextAlign.Center,
                )
            }
            PinDots(length = pinLength, filled = pin.length)
            Text(
                text = when {
                    remainingMillis > 0L -> "Слишком много попыток. Повторите через ${formatLockout(remainingMillis)}"
                    checking -> "Проверка…"
                    message != null -> message.orEmpty()
                    else -> ""
                },
                color = if (remainingMillis > 0L || message != null) LockRed else LockMuted,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp),
            )
            PinKeypad(
                enabled = inputEnabled,
                showBiometric = biometricEnabled && !biometricBlocked && prompt != null,
                onBiometric = {
                    message = null
                    runCatching { prompt?.authenticate(promptInfo) }
                        .onFailure { message = "Вход по отпечатку сейчас недоступен. Введите ПИН-код." }
                },
                onDigit = ::onDigit,
                onBackspace = ::onBackspace,
            )
        }
    }
}

@Composable
private fun PinDots(length: Int, filled: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(length) { index ->
            val isFilled = index < filled
            Box(
                Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(if (isFilled) LockInk else Color.Transparent)
                    .border(1.5.dp, if (isFilled) LockInk else LockMuted, CircleShape),
            )
        }
    }
}

@Composable
private fun PinKeypad(
    enabled: Boolean,
    showBiometric: Boolean,
    onBiometric: () -> Unit,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("biometric", "0", "backspace"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { key ->
                    when (key) {
                        "biometric" -> if (showBiometric) {
                            KeypadButton("☝", enabled = true, onClick = onBiometric)
                        } else {
                            Box(Modifier.size(width = 78.dp, height = 62.dp))
                        }
                        "backspace" -> KeypadButton("⌫", enabled = enabled, onClick = onBackspace)
                        else -> KeypadButton(key, enabled = enabled, onClick = { onDigit(key[0]) })
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 78.dp, height = 62.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(SamuraiThemeRuntime.palette.surface)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = if (label.length == 1) 24.sp else 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) LockInk else LockMuted.copy(alpha = 0.4f),
        )
    }
}

internal fun isBiometricLoginAvailable(context: Context): Boolean =
    BiometricManager.from(context)
        .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

internal fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return null
}

private fun formatLockout(remainingMillis: Long): String {
    val totalSeconds = (remainingMillis + 999L) / 1000L
    return String.format(Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60)
}
