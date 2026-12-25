package ru.utp.webuchet.data

import android.content.Context
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

internal data class BackupSyncState(
    val enabled: Boolean,
    val status: String,
    val lastSuccessAt: Long?,
    val lastError: String?,
)

internal class BackupSyncStateStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun read(): BackupSyncState = BackupSyncState(
        enabled = preferences.getBoolean(ENABLED_KEY, false),
        status = preferences.getString(STATUS_KEY, STATUS_IDLE) ?: STATUS_IDLE,
        lastSuccessAt = preferences.getLong(LAST_SUCCESS_KEY, 0L).takeIf { it > 0L },
        lastError = preferences.getString(LAST_ERROR_KEY, null),
    )

    fun setEnabled(enabled: Boolean) {
        preferences.edit {
            putBoolean(ENABLED_KEY, enabled)
            putString(STATUS_KEY, if (enabled) STATUS_IDLE else STATUS_DISABLED)
            remove(LAST_ERROR_KEY)
        }
    }

    fun setStatus(status: String, error: String? = null) {
        preferences.edit {
            putString(STATUS_KEY, status)
            if (error.isNullOrBlank()) remove(LAST_ERROR_KEY) else putString(LAST_ERROR_KEY, error.take(MAX_ERROR_LENGTH))
        }
    }

    fun markSuccess(timeMillis: Long = System.currentTimeMillis()) {
        preferences.edit {
            putLong(LAST_SUCCESS_KEY, timeMillis)
            putString(STATUS_KEY, STATUS_SUCCESS)
            remove(LAST_ERROR_KEY)
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "automatic_backup_sync"
        const val ENABLED_KEY = "enabled"
        const val STATUS_KEY = "status"
        const val LAST_SUCCESS_KEY = "last_success_at"
        const val LAST_ERROR_KEY = "last_error"
        const val MAX_ERROR_LENGTH = 240
    }
}

internal object BackupSyncScheduler {
    const val UNIQUE_WORK_NAME = "webuchet-encrypted-backup-upload"
    private const val AUTOMATIC_DELAY_SECONDS = 25L

    fun scheduleIfConfigured(context: Context) {
        val appContext = context.applicationContext
        if (!BackupSyncStateStore(appContext).read().enabled) return
        if (UpdateSessionStore(appContext).readToken().isNullOrBlank()) return
        if (BackupPassphraseStore(appContext).readPassphrase().isNullOrBlank()) return
        enqueue(appContext, manual = false)
    }

    fun scheduleManual(context: Context) {
        val appContext = context.applicationContext
        if (UpdateSessionStore(appContext).readToken().isNullOrBlank()) {
            BackupSyncStateStore(appContext).setStatus(STATUS_NEEDS_LOGIN)
            return
        }
        if (BackupPassphraseStore(appContext).readPassphrase().isNullOrBlank()) {
            BackupSyncStateStore(appContext).setStatus(STATUS_NEEDS_PASSPHRASE)
            return
        }
        enqueue(appContext, manual = true)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_WORK_NAME)
    }

    private fun enqueue(context: Context, manual: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (manual) NetworkType.CONNECTED else NetworkType.UNMETERED)
            .build()
        val request = OneTimeWorkRequestBuilder<BackupSyncWorker>()
            .setInputData(workDataOf(BackupSyncWorker.INPUT_MANUAL to manual))
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .apply {
                if (!manual) setInitialDelay(AUTOMATIC_DELAY_SECONDS, TimeUnit.SECONDS)
            }
            .build()
        BackupSyncStateStore(context).setStatus(STATUS_QUEUED)
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}

class BackupSyncWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        val stateStore = BackupSyncStateStore(context)
        val isManual = inputData.getBoolean(INPUT_MANUAL, false)
        if (!isManual && !stateStore.read().enabled) return@withContext Result.success()

        val token = UpdateSessionStore(context).readToken()
        if (token.isNullOrBlank()) {
            stateStore.setStatus(STATUS_NEEDS_LOGIN)
            return@withContext Result.failure()
        }
        val passphrase = BackupPassphraseStore(context).readPassphrase()
        if (passphrase.isNullOrBlank()) {
            stateStore.setStatus(STATUS_NEEDS_PASSPHRASE)
            return@withContext Result.failure()
        }

        stateStore.setStatus(STATUS_RUNNING)
        var encryptedFile: File? = null
        try {
            val database = LocalDatabase(context)
            try {
                val backupManager = LocalBackupManager(context)
                encryptedFile = backupManager.createEncryptedTemporaryFile(database, passphrase)
                WebUchetUpdateClient.uploadEncryptedBackup(token, encryptedFile)
                backupManager.deleteLegacyLocalBackup()
                stateStore.markSuccess()
                Result.success()
            } finally {
                database.close()
            }
        } catch (failure: WebUchetUpdateException) {
            if (failure.isAuthenticationRejected) {
                UpdateSessionStore(context).clear()
                stateStore.setStatus(STATUS_NEEDS_LOGIN, failure.message)
                Result.failure()
            } else if (failure.isRetryable) {
                stateStore.setStatus(STATUS_WAITING_RETRY, failure.message)
                Result.retry()
            } else {
                stateStore.setStatus(STATUS_FAILED, failure.message)
                Result.failure()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            stateStore.setStatus(STATUS_FAILED, failure.message ?: "Не удалось создать зашифрованную копию.")
            Result.failure()
        } finally {
            encryptedFile?.delete()
        }
    }

    internal companion object {
        const val INPUT_MANUAL = "manual"
    }
}

internal const val STATUS_IDLE = "idle"
internal const val STATUS_DISABLED = "disabled"
internal const val STATUS_QUEUED = "queued"
internal const val STATUS_RUNNING = "running"
internal const val STATUS_WAITING_RETRY = "waiting_retry"
internal const val STATUS_SUCCESS = "success"
internal const val STATUS_NEEDS_LOGIN = "needs_login"
internal const val STATUS_NEEDS_PASSPHRASE = "needs_passphrase"
internal const val STATUS_FAILED = "failed"
