package ru.utp.webuchet.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

internal data class WebsiteMonitorResult(
    val checkedAt: Long,
    val reachable: Boolean,
    val httpStatus: Int?,
    val certificateExpiresAt: Long?,
    val message: String,
)

internal class WebsiteMonitorStateStore(context: Context) {
    private val preferences = context.getSharedPreferences("website_monitor_state", Context.MODE_PRIVATE)

    fun read(projectId: String): WebsiteMonitorResult? {
        if (!preferences.contains(key(projectId, "checkedAt"))) return null
        return WebsiteMonitorResult(
            checkedAt = preferences.getLong(key(projectId, "checkedAt"), 0L),
            reachable = preferences.getBoolean(key(projectId, "reachable"), false),
            httpStatus = preferences.getInt(key(projectId, "httpStatus"), -1).takeIf { it >= 0 },
            certificateExpiresAt = preferences.getLong(key(projectId, "certificateExpiresAt"), -1L).takeIf { it >= 0L },
            message = preferences.getString(key(projectId, "message"), "") ?: "",
        )
    }

    fun write(projectId: String, result: WebsiteMonitorResult) {
        preferences.edit()
            .putLong(key(projectId, "checkedAt"), result.checkedAt)
            .putBoolean(key(projectId, "reachable"), result.reachable)
            .putInt(key(projectId, "httpStatus"), result.httpStatus ?: -1)
            .putLong(key(projectId, "certificateExpiresAt"), result.certificateExpiresAt ?: -1L)
            .putString(key(projectId, "message"), result.message.take(240))
            .apply()
    }

    fun certificateNoticeExpiry(projectId: String): Long? =
        preferences.getLong(key(projectId, "certificateNoticeExpiry"), -1L).takeIf { it >= 0L }

    fun markCertificateNotice(projectId: String, expiry: Long) {
        preferences.edit().putLong(key(projectId, "certificateNoticeExpiry"), expiry).apply()
    }

    private fun key(projectId: String, field: String) = "$projectId.$field"
}

internal object ProjectWebsiteMonitorScheduler {
    private const val NOW_PREFIX = "website-monitor-now-"
    private const val PERIODIC_PREFIX = "website-monitor-daily-"
    internal const val INPUT_PROJECT_ID = "project_id"

    fun schedule(context: Context, projectId: String) {
        val manager = WorkManager.getInstance(context)
        val data = Data.Builder().putString(INPUT_PROJECT_ID, projectId).build()
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val immediate = OneTimeWorkRequestBuilder<ProjectWebsiteMonitorWorker>()
            .setInputData(data)
            .setConstraints(constraints)
            .build()
        val periodic = PeriodicWorkRequestBuilder<ProjectWebsiteMonitorWorker>(24, TimeUnit.HOURS)
            .setInputData(data)
            .setConstraints(constraints)
            .build()
        manager.enqueueUniqueWork(NOW_PREFIX + projectId, ExistingWorkPolicy.REPLACE, immediate)
        manager.enqueueUniquePeriodicWork(PERIODIC_PREFIX + projectId, ExistingPeriodicWorkPolicy.UPDATE, periodic)
    }

    fun checkNow(context: Context, projectId: String) {
        val request = OneTimeWorkRequestBuilder<ProjectWebsiteMonitorWorker>()
            .setInputData(Data.Builder().putString(INPUT_PROJECT_ID, projectId).build())
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW_PREFIX + projectId, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(context: Context, projectId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(NOW_PREFIX + projectId)
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_PREFIX + projectId)
    }

    fun rescheduleEnabled(context: Context, database: LocalDatabase) {
        database.listProjects().forEach { project ->
            if (project.websiteMonitoringEnabled && project.status.isActive) schedule(context, project.id)
            else cancel(context, project.id)
        }
    }
}

internal class ProjectWebsiteMonitorWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val projectId = inputData.getString(ProjectWebsiteMonitorScheduler.INPUT_PROJECT_ID)
            ?: return@withContext Result.failure()
        val database = runCatching { LocalDatabase(applicationContext) }.getOrElse { return@withContext Result.retry() }
        try {
            val project = database.getProject(projectId) ?: return@withContext Result.success()
            if (!project.websiteMonitoringEnabled || !project.status.isActive) return@withContext Result.success()
            val normalizedUrl = normalizeWebsite(project.website)?.takeIf(String::isNotBlank)
                ?: return@withContext Result.success()
            val store = WebsiteMonitorStateStore(applicationContext)
            val previous = store.read(projectId)
            val result = checkWebsite(normalizedUrl)
            store.write(projectId, result)
            notifyOnChange(project, previous, result, store)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            database.close()
        }
    }

    private fun notifyOnChange(
        project: WorkProject,
        previous: WebsiteMonitorResult?,
        current: WebsiteMonitorResult,
        store: WebsiteMonitorStateStore,
    ) {
        val statusChanged = previous == null || previous.reachable != current.reachable
        if (statusChanged && !current.reachable) {
            showNotification(
                "Сайт недоступен",
                "${project.title}: ${current.message}",
                project.id.hashCode(),
            )
        } else if (statusChanged && current.reachable && previous != null) {
            showNotification("Сайт снова отвечает", project.title, project.id.hashCode())
        }

        val expiry = current.certificateExpiresAt ?: return
        val remainingMillis = expiry - current.checkedAt
        if (remainingMillis !in 0..THIRTY_DAYS_MILLIS || store.certificateNoticeExpiry(project.id) == expiry) return
        store.markCertificateNotice(project.id, expiry)
        val days = TimeUnit.MILLISECONDS.toDays(remainingMillis)
        showNotification(
            "Скоро истечёт сертификат SSL",
            "${project.title}: осталось примерно $days дн. Проверьте продление сертификата.",
            project.id.hashCode() xor 0x53534c,
        )
    }

    private fun showNotification(title: String, message: String, id: Int) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Проверка сайтов", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(ru.utp.webuchet.R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { manager.notify(id, notification) }
    }

    private fun checkWebsite(address: String): WebsiteMonitorResult {
        val now = System.currentTimeMillis()
        var connection: HttpURLConnection? = null
        return try {
            val uri = Uri.parse(address)
            val host = uri.host?.takeIf(String::isNotBlank)
                ?: return WebsiteMonitorResult(now, false, null, null, "Некорректный адрес сайта")
            require(uri.scheme == "https" || uri.scheme == "http")
            require(uri.userInfo == null && !host.endsWith(".localhost", ignoreCase = true) && !host.endsWith(".local", ignoreCase = true))
            val resolved = InetAddress.getAllByName(host)
            require(resolved.isNotEmpty() && resolved.all(::isPublicAddress)) { "Адрес должен указывать на публичный сайт" }

            var activeConnection = URL(address).openConnection() as HttpURLConnection
            connection = activeConnection
            activeConnection.connectTimeout = 8_000
            activeConnection.readTimeout = 8_000
            activeConnection.instanceFollowRedirects = false
            activeConnection.requestMethod = "HEAD"
            activeConnection.setRequestProperty("User-Agent", "ZhiznSamuraya-SiteCheck/1.0")
            activeConnection.setRequestProperty("Connection", "close")
            var code = activeConnection.responseCode
            if (code == HttpURLConnection.HTTP_BAD_METHOD || code == HttpURLConnection.HTTP_NOT_IMPLEMENTED) {
                activeConnection.disconnect()
                activeConnection = URL(address).openConnection() as HttpURLConnection
                connection = activeConnection
                activeConnection.connectTimeout = 8_000
                activeConnection.readTimeout = 8_000
                activeConnection.instanceFollowRedirects = false
                activeConnection.requestMethod = "GET"
                activeConnection.setRequestProperty("User-Agent", "ZhiznSamuraya-SiteCheck/1.0")
                activeConnection.setRequestProperty("Range", "bytes=0-0")
                code = activeConnection.responseCode
            }
            val certificateExpiration = (activeConnection as? HttpsURLConnection)?.let { https ->
                runCatching { (https.serverCertificates.firstOrNull() as? X509Certificate)?.notAfter?.time }.getOrNull()
            }
            val isReachable = code in 200..499
            WebsiteMonitorResult(
                checkedAt = now,
                reachable = isReachable,
                httpStatus = code,
                certificateExpiresAt = certificateExpiration,
                message = if (isReachable) "HTTP $code" else "Сервер ответил HTTP $code",
            )
        } catch (failure: Exception) {
            WebsiteMonitorResult(
                checkedAt = now,
                reachable = false,
                httpStatus = null,
                certificateExpiresAt = null,
                message = safeFailureMessage(failure),
            )
        } finally {
            connection?.disconnect()
        }
    }

    private fun isPublicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress || address.isSiteLocalAddress || address.isMulticastAddress) return false
        val bytes = address.address.map { it.toInt() and 0xff }
        if (bytes.size == 16 && (bytes[0] and 0xfe) == 0xfc) return false
        if (bytes.size == 4) {
            val first = bytes[0]
            val second = bytes[1]
            if (first == 0 || first == 10 || first == 127 || first >= 224) return false
            if (first == 100 && second in 64..127) return false
            if (first == 169 && second == 254) return false
            if (first == 172 && second in 16..31) return false
            if (first == 192 && second == 168) return false
        }
        return true
    }

    private fun safeFailureMessage(failure: Exception): String = when (failure) {
        is javax.net.ssl.SSLException -> "Ошибка TLS/SSL: сертификат не подтверждён"
        is java.net.SocketTimeoutException -> "Сайт не ответил за 8 секунд"
        is java.net.UnknownHostException -> "Не удалось найти сервер сайта"
        else -> "Проверка не прошла: соединение недоступно"
    }

    companion object {
        private const val CHANNEL_ID = "website_monitor"
        private const val THIRTY_DAYS_MILLIS = 30L * 24L * 60L * 60L * 1000L
    }
}

internal fun formatWebsiteMonitorResult(result: WebsiteMonitorResult): String {
    val date = SimpleDateFormat("d MMM, HH:mm", Locale("ru", "RU")).format(Date(result.checkedAt))
    val state = if (result.reachable) "Доступен" else "Недоступен"
    val status = result.httpStatus?.let { " · HTTP $it" }.orEmpty()
    val certificate = result.certificateExpiresAt?.let {
        " · SSL до ${SimpleDateFormat("d MMM yyyy", Locale("ru", "RU")).format(Date(it))}"
    }.orEmpty()
    return "$state$status$certificate\nПроверено $date${if (result.message.isBlank()) "" else " · ${result.message}"}"
}