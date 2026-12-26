package ru.utp.webuchet.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ru.utp.webuchet.WebUchetApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

internal enum class SamuraiAutoSyncStatus(val storedValue: String, val label: String) {
    IDLE("idle", "Автосинхронизация готова."),
    DISABLED("disabled", "Автоматическая синхронизация выключена."),
    QUEUED("queued", "Синхронизация ожидает подключения к интернету."),
    RUNNING("running", "Синхронизируем карточки…"),
    SUCCESS("success", "Синхронизация с сайтом выполнена."),
    NEEDS_UPLOAD_CONSENT("needs_upload_consent", "Чтобы отправлять новые или изменённые карточки с телефона, подтвердите первую отправку."),
    NEEDS_REVIEW("needs_review", "Есть разные версии карточки на телефоне и сайте. Откройте синхронизацию и выберите, какую оставить."),
    NEEDS_PAIRING("needs_pairing", "Подключение телефона больше не действует. Подключите его к сайту заново."),
    ERROR("error", "Не удалось синхронизировать. Приложение повторит попытку позже.");

    companion object {
        fun fromStoredValue(value: String?): SamuraiAutoSyncStatus =
            entries.firstOrNull { it.storedValue == value } ?: IDLE
    }
}

internal object SamuraiSyncCoordinator {
    val mutex = Mutex()
    val workspaceUpdates = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    fun notifyWorkspaceUpdated() {
        workspaceUpdates.tryEmit(Unit)
    }
}

internal object SamuraiAutoSyncScheduler {
    private const val PERIODIC_WORK_NAME = "samurai-site-sync-periodic"
    private const val IMMEDIATE_WORK_NAME = "samurai-site-sync-immediate"
    private const val PERIOD_MINUTES = 15L
    private const val CHANGE_DEBOUNCE_SECONDS = 20L

    fun ensureScheduled(context: Context) {
        val appContext = context.applicationContext
        val store = SamuraiSyncTokenStore(appContext)
        if (!store.isAutoSyncEnabled() || store.readToken().isNullOrBlank()) return

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val periodic = PeriodicWorkRequestBuilder<SamuraiAutoSyncWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            periodic,
        )
        enqueueImmediate(appContext)
    }

    fun scheduleAfterLocalChange(context: Context) {
        val appContext = context.applicationContext
        val store = SamuraiSyncTokenStore(appContext)
        if (!store.isAutoSyncEnabled() || store.readToken().isNullOrBlank()) return
        enqueueImmediate(appContext)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        val store = SamuraiSyncTokenStore(appContext)
        store.setAutoSyncEnabled(enabled)
        if (enabled) {
            ensureScheduled(appContext)
        } else {
            WorkManager.getInstance(appContext).apply {
                cancelUniqueWork(IMMEDIATE_WORK_NAME)
                cancelUniqueWork(PERIODIC_WORK_NAME)
            }
            store.setAutoSyncStatus(SamuraiAutoSyncStatus.DISABLED)
        }
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).apply {
            cancelUniqueWork(IMMEDIATE_WORK_NAME)
            cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }

    private fun enqueueImmediate(context: Context) {
        val request = OneTimeWorkRequestBuilder<SamuraiAutoSyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInitialDelay(CHANGE_DEBOUNCE_SECONDS, TimeUnit.SECONDS)
            .build()
        val store = SamuraiSyncTokenStore(context)
        if (store.autoSyncStatus() !in setOf(SamuraiAutoSyncStatus.NEEDS_REVIEW, SamuraiAutoSyncStatus.NEEDS_UPLOAD_CONSENT)) {
            store.setAutoSyncStatus(SamuraiAutoSyncStatus.QUEUED)
        }
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }
}

class SamuraiAutoSyncWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        val store = SamuraiSyncTokenStore(context)
        if (!store.isAutoSyncEnabled()) return@withContext Result.success()

        val token = store.readToken()
        if (token.isNullOrBlank()) {
            store.setAutoSyncStatus(SamuraiAutoSyncStatus.NEEDS_PAIRING)
            SamuraiAutoSyncScheduler.cancel(context)
            return@withContext Result.success()
        }

        val app = context as? WebUchetApplication
        val database = app?.localDatabase() ?: LocalDatabase(context)
        try {
            SamuraiSyncCoordinator.mutex.withLock {
                if (!store.isAutoSyncEnabled()) return@withLock Result.success()
                store.setAutoSyncStatus(SamuraiAutoSyncStatus.RUNNING)
                val localSnapshot = database.samuraiSyncSnapshot()
                val remoteSnapshot = if (store.hasUploadConsent()) {
                    try {
                        SamuraiSyncClient.synchronize(token, localSnapshot)
                    } catch (failure: SamuraiSyncException) {
                        if (!failure.isRevisionConflict) throw failure
                        SamuraiSyncClient.fetchSnapshot(token)
                        store.setAutoSyncStatus(SamuraiAutoSyncStatus.NEEDS_REVIEW)
                        return@withLock Result.success()
                    }
                } else {
                    SamuraiSyncClient.fetchSnapshot(token)
                }

                val hasConflicts = findSamuraiSyncConflicts(localSnapshot, remoteSnapshot).isNotEmpty()
                if (hasConflicts) {
                    store.setAutoSyncStatus(SamuraiAutoSyncStatus.NEEDS_REVIEW)
                    return@withLock Result.success()
                }

                val merge = database.applySamuraiSyncSnapshotIfUnchanged(localSnapshot, remoteSnapshot)
                val syncedAt = System.currentTimeMillis()
                store.recordSuccessfulSync(syncedAt)
                val needsUploadConsent = !store.hasUploadConsent() &&
                    hasUnuploadedSamuraiSyncChanges(localSnapshot, remoteSnapshot)
                store.setAutoSyncStatus(
                    if (needsUploadConsent) SamuraiAutoSyncStatus.NEEDS_UPLOAD_CONSENT
                    else SamuraiAutoSyncStatus.SUCCESS,
                )
                if (merge.clientsApplied + merge.projectsApplied > 0) {
                    SamuraiSyncCoordinator.notifyWorkspaceUpdated()
                }
                Result.success()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SamuraiSyncLocalChangedException) {
            store.setAutoSyncStatus(SamuraiAutoSyncStatus.NEEDS_REVIEW)
            Result.success()
        } catch (failure: SamuraiSyncException) {
            if (failure.isAuthenticationRejected) {
                store.clearConnection()
                store.setAutoSyncStatus(SamuraiAutoSyncStatus.NEEDS_PAIRING)
                SamuraiAutoSyncScheduler.cancel(context)
                Result.success()
            } else if (failure.isRevisionConflict) {
                store.setAutoSyncStatus(SamuraiAutoSyncStatus.NEEDS_REVIEW)
                Result.success()
            } else if (failure.isRetryable) {
                store.setAutoSyncStatus(SamuraiAutoSyncStatus.QUEUED)
                Result.retry()
            } else {
                store.setAutoSyncStatus(SamuraiAutoSyncStatus.ERROR)
                Result.failure()
            }
        } catch (_: Exception) {
            store.setAutoSyncStatus(SamuraiAutoSyncStatus.ERROR)
            Result.retry()
        } finally {
            if (app == null) database.close()
        }
    }
}

private val SamuraiSyncException.isRetryable: Boolean
    get() = statusCode == null || statusCode == 408 || statusCode == 425 || statusCode == 429 || statusCode in 500..599

internal fun hasUnuploadedSamuraiSyncChanges(
    local: SamuraiSyncSnapshot,
    remote: SamuraiSyncSnapshot,
): Boolean {
    val remoteClients = remote.clients.associateBy(SamuraiSyncClientRecord::id)
    val remoteProjects = remote.projects.associateBy(SamuraiSyncProject::id)
    return local.clients.any { client ->
        val siteClient = remoteClients[client.id]
        siteClient == null || client.copy(revision = siteClient.revision) != siteClient
    } || local.projects.any { project ->
        val siteProject = remoteProjects[project.id]
        siteProject == null || project.copy(revision = siteProject.revision) != siteProject
    }
}
