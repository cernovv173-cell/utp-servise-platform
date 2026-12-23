package ru.utp.webuchet.data

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppLockSettings(
    val pinRecord: PinRecord? = null,
    val biometricEnabled: Boolean = false,
    val autoLockMinutes: Int = DEFAULT_AUTO_LOCK_MINUTES,
    val failedAttempts: Int = 0,
    val lockedUntilElapsedMillis: Long = 0L,
) {
    val hasPin: Boolean get() = pinRecord != null
    val pinLength: Int get() = pinRecord?.pinLength ?: 0

    companion object {
        const val DEFAULT_AUTO_LOCK_MINUTES = 1

        /** -1 means "only ask for the PIN after a cold start", other values are minutes in background. */
        val AUTO_LOCK_OPTIONS = listOf(1, 5, 15, -1)
    }
}

/** Keeps the PIN hash and lock preferences in private SharedPreferences (excluded from Android backup). */
internal class AppLockStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): AppLockSettings {
        val record = readPinRecord()
        return AppLockSettings(
            pinRecord = record,
            biometricEnabled = record != null && preferences.getBoolean(KEY_BIOMETRIC, false),
            autoLockMinutes = preferences.getInt(KEY_AUTO_LOCK, AppLockSettings.DEFAULT_AUTO_LOCK_MINUTES)
                .takeIf { it in AppLockSettings.AUTO_LOCK_OPTIONS }
                ?: AppLockSettings.DEFAULT_AUTO_LOCK_MINUTES,
            failedAttempts = preferences.getInt(KEY_FAILED_ATTEMPTS, 0)
                .coerceIn(0, AppLockPolicy.MAX_ATTEMPTS - 1),
            lockedUntilElapsedMillis = preferences.getLong(KEY_LOCKED_UNTIL, 0L),
        )
    }

    fun save(settings: AppLockSettings) {
        preferences.edit {
            val record = settings.pinRecord
            if (record == null) {
                remove(KEY_PIN_VERSION)
                remove(KEY_PIN_LENGTH)
                remove(KEY_PIN_ITERATIONS)
                remove(KEY_PIN_SALT)
                remove(KEY_PIN_HASH)
            } else {
                putInt(KEY_PIN_VERSION, record.version)
                putInt(KEY_PIN_LENGTH, record.pinLength)
                putInt(KEY_PIN_ITERATIONS, record.iterations)
                putString(KEY_PIN_SALT, record.saltBase64)
                putString(KEY_PIN_HASH, record.hashBase64)
            }
            putBoolean(KEY_BIOMETRIC, settings.biometricEnabled)
            putInt(KEY_AUTO_LOCK, settings.autoLockMinutes)
            putInt(KEY_FAILED_ATTEMPTS, settings.failedAttempts)
            putLong(KEY_LOCKED_UNTIL, settings.lockedUntilElapsedMillis)
        }
    }

    private fun readPinRecord(): PinRecord? {
        val hash = preferences.getString(KEY_PIN_HASH, null) ?: return null
        val salt = preferences.getString(KEY_PIN_SALT, null) ?: return null
        val version = preferences.getInt(KEY_PIN_VERSION, 0)
        val length = preferences.getInt(KEY_PIN_LENGTH, 0)
        val iterations = preferences.getInt(KEY_PIN_ITERATIONS, 0)
        if (version != RECORD_VERSION) return null
        if (length !in AppLockPolicy.MIN_PIN_LENGTH..AppLockPolicy.MAX_PIN_LENGTH) return null
        if (iterations <= 0) return null
        return PinRecord(version, length, iterations, salt, hash)
    }

    private companion object {
        const val PREFERENCES_NAME = "app_lock"
        const val RECORD_VERSION = 1
        const val KEY_PIN_VERSION = "pin_version"
        const val KEY_PIN_LENGTH = "pin_length"
        const val KEY_PIN_ITERATIONS = "pin_iterations"
        const val KEY_PIN_SALT = "pin_salt"
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_BIOMETRIC = "biometric_enabled"
        const val KEY_AUTO_LOCK = "auto_lock_minutes"
        const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        const val KEY_LOCKED_UNTIL = "locked_until_elapsed"
    }
}

/**
 * Single source of truth for the app lock. Lives in the Application so the "unlocked" flag is
 * never shared between process runs: after Android kills and restarts the process the app is locked.
 */
class AppLockController(application: Application) : DefaultLifecycleObserver {
    private val store = AppLockStore(application)

    var settings by mutableStateOf(store.load())
        private set

    var unlocked by mutableStateOf(!settings.hasPin)
        private set

    private var backgroundedAtElapsedMillis: Long? = null
    private var externalFlows = 0

    init {
        val now = SystemClock.elapsedRealtime()
        // elapsedRealtime restarts with the device, so an old lockout timestamp can be in the future.
        if (settings.lockedUntilElapsedMillis > now + AppLockPolicy.LOCKOUT_MILLIS) {
            update(settings.copy(lockedUntilElapsedMillis = 0L))
        }
    }

    val isLocked: Boolean get() = settings.hasPin && !unlocked

    fun setPin(pin: CharSequence) {
        val record = AppLockPolicy.createRecord(pin)
        update(settings.copy(pinRecord = record, failedAttempts = 0, lockedUntilElapsedMillis = 0L))
        markUnlocked()
    }

    fun clearPin() {
        update(settings.copy(pinRecord = null, biometricEnabled = false, failedAttempts = 0, lockedUntilElapsedMillis = 0L))
        markUnlocked()
    }

    fun matchesPin(pin: CharSequence): Boolean {
        val record = settings.pinRecord ?: return false
        return AppLockPolicy.verify(pin, record)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        update(settings.copy(biometricEnabled = enabled && settings.hasPin))
    }

    fun setAutoLockMinutes(minutes: Int) {
        require(minutes in AppLockSettings.AUTO_LOCK_OPTIONS) { "Недопустимый интервал автоблокировки." }
        update(settings.copy(autoLockMinutes = minutes))
    }

    fun lock() {
        if (settings.hasPin) {
            unlocked = false
            backgroundedAtElapsedMillis = null
        }
    }

    /** Called right before a system picker opens: coming back from it must not trigger auto-lock. */
    fun beginExternalFlow() {
        externalFlows += 1
    }

    fun endExternalFlow() {
        externalFlows = (externalFlows - 1).coerceAtLeast(0)
    }

    suspend fun verifyPin(pin: CharSequence): PinCheckResult {
        val record = settings.pinRecord ?: return PinCheckResult.Success
        val now = SystemClock.elapsedRealtime()
        val lockedUntil = settings.lockedUntilElapsedMillis
        if (lockedUntil > now) return PinCheckResult.Locked(lockedUntil - now)

        val matches = withContext(Dispatchers.Default) { AppLockPolicy.verify(pin, record) }
        if (matches) {
            update(settings.copy(failedAttempts = 0, lockedUntilElapsedMillis = 0L))
            markUnlocked()
            return PinCheckResult.Success
        }

        val attempts = settings.failedAttempts + 1
        if (attempts >= AppLockPolicy.MAX_ATTEMPTS) {
            update(settings.copy(failedAttempts = 0, lockedUntilElapsedMillis = now + AppLockPolicy.LOCKOUT_MILLIS))
            return PinCheckResult.Locked(AppLockPolicy.LOCKOUT_MILLIS)
        }
        update(settings.copy(failedAttempts = attempts))
        return PinCheckResult.Wrong(AppLockPolicy.MAX_ATTEMPTS - attempts)
    }

    fun onBiometricSucceeded() {
        if (!settings.hasPin) return
        update(settings.copy(failedAttempts = 0, lockedUntilElapsedMillis = 0L))
        markUnlocked()
    }

    override fun onStop(owner: LifecycleOwner) {
        if (settings.hasPin) backgroundedAtElapsedMillis = SystemClock.elapsedRealtime()
    }

    override fun onStart(owner: LifecycleOwner) {
        val leftAt = backgroundedAtElapsedMillis
        backgroundedAtElapsedMillis = null
        if (leftAt == null || !settings.hasPin || !unlocked || externalFlows > 0) return
        val timeoutMinutes = settings.autoLockMinutes
        if (timeoutMinutes < 0) return
        val elapsed = SystemClock.elapsedRealtime() - leftAt
        if (elapsed >= timeoutMinutes * 60_000L) {
            unlocked = false
        }
    }

    private fun markUnlocked() {
        unlocked = true
        backgroundedAtElapsedMillis = null
    }

    private fun update(newSettings: AppLockSettings) {
        settings = newSettings
        store.save(newSettings)
    }
}
