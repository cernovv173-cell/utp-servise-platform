package ru.utp.webuchet.data

import org.json.JSONObject
import ru.utp.webuchet.BuildConfig
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

internal data class RemoteAppUpdate(
    val versionCode: Int,
    val versionName: String,
    val sizeBytes: Long,
    val sha256: String,
)

internal data class UploadedEncryptedBackup(
    val id: String,
    val sizeBytes: Long,
    val sha256: String,
)

internal data class RemoteEncryptedBackup(
    val id: String,
    val sizeBytes: Long,
    val sha256: String,
    val createdAt: String,
)

internal class WebUchetUpdateException(
    val statusCode: Int?,
    override val message: String,
    cause: Throwable? = null,
) : IOException(message, cause) {
    val isAuthenticationRejected: Boolean
        get() = statusCode == 401 || statusCode == 403

    val isRetryable: Boolean
        get() = statusCode == null || statusCode in setOf(408, 425, 429) || statusCode >= 500
}

internal object WebUchetUpdateClient {
    private const val API_BASE_URL = "https://610ebc12-f799-5493-b3c4-7a08382e538c.projects.amazi.pro/api"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val BACKUP_UPLOAD_READ_TIMEOUT_MS = 120_000
    private const val MAX_APK_BYTES = 100L * 1024 * 1024
    private const val MAX_BACKUP_BYTES = 110L * 1024 * 1024
    private const val APK_CONTENT_TYPE = "application/vnd.android.package-archive"
    private const val BACKUP_CONTENT_TYPE = "application/vnd.webuchet.backup"

    fun loginFullAdministrator(identifier: String, password: String): String {
        if (identifier.isBlank() || password.isBlank()) {
            throw WebUchetUpdateException(null, "Введите логин и пароль администратора.")
        }
        val body = JSONObject()
            .put("email", identifier.trim())
            .put("password", password)
            .put("portal", "STAFF")
        val response = requestJson("/auth/login", method = "POST", body = body)
        val token = response.optString("accessToken")
        val user = response.optJSONObject("user")
        val role = user?.optString("role")
        val isAssistant = user?.optBoolean("isAdminAssistant", true) ?: true
        val mustChangePassword = user?.optBoolean("mustChangePassword", true) ?: true

        if (!isFullAdministratorAccount(role, isAssistant, mustChangePassword)) {
            if (token.isNotBlank()) runCatching { logout(token) }
            throw WebUchetUpdateException(
                403,
                "Для обновлений нужен аккаунт полного администратора без временного пароля.",
            )
        }
        if (token.length < 40) {
            throw WebUchetUpdateException(null, "Сайт вернул некорректную сессию.")
        }
        return token
    }

    fun checkForUpdate(token: String): RemoteAppUpdate? {
        val response = requestJson("/admin/web-uchet-app", token = token)
        val apk = response.optJSONObject("apk") ?: return null
        if (apk.optString("state") != "available") return null

        val versionCode = apk.optInt("versionCode", 0)
        val versionName = apk.optString("versionName").trim()
        val sizeBytes = apk.optLong("sizeBytes", 0L)
        val sha256 = apk.optString("sha256").lowercase()
        if (
            versionCode <= 0 || versionName.isBlank() ||
            sizeBytes <= 0 || sizeBytes > MAX_APK_BYTES ||
            !sha256.matches(Regex("[a-f0-9]{64}"))
        ) {
            throw WebUchetUpdateException(null, "Сведения об обновлении на сайте некорректны.")
        }
        if (!isNewerAppBuild(BuildConfig.VERSION_CODE, versionCode)) return null

        return RemoteAppUpdate(versionCode, versionName, sizeBytes, sha256)
    }

    fun downloadUpdate(token: String, update: RemoteAppUpdate, cacheDirectory: File): File {
        require(update.sizeBytes in 1..MAX_APK_BYTES)
        require(update.sha256.matches(Regex("[a-f0-9]{64}")))

        val directory = File(cacheDirectory, "updates").apply {
            if (!exists() && !mkdirs()) {
                throw WebUchetUpdateException(null, "Не удалось подготовить место для обновления.")
            }
        }
        val temporaryFile = File.createTempFile("samurai-update-", ".apk.tmp", directory)
        val destination = File(directory, "ZhiznSamuraya-${update.versionCode}.apk")
        val connection = newConnection("/admin/web-uchet-app/download", token = token)
        try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw WebUchetUpdateException(
                    responseCode,
                    readErrorMessage(connection.errorStream, responseCode),
                )
            }
            val contentLength = connection.contentLengthLong
            if (contentLength > MAX_APK_BYTES || (contentLength > 0 && contentLength != update.sizeBytes)) {
                throw WebUchetUpdateException(null, "Размер файла обновления не совпадает с данными сайта.")
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var bytesWritten = 0L
            connection.inputStream.use { input ->
                FileOutputStream(temporaryFile).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        bytesWritten += count
                        if (bytesWritten > MAX_APK_BYTES || bytesWritten > update.sizeBytes) {
                            throw WebUchetUpdateException(null, "Файл обновления превышает допустимый размер.")
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                }
            }

            if (bytesWritten != update.sizeBytes) {
                throw WebUchetUpdateException(null, "Файл обновления скачан не полностью.")
            }
            if (digest.digest().toLowerHex() != update.sha256) {
                throw WebUchetUpdateException(null, "Проверка целостности APK не пройдена. Файл удалён.")
            }
            if (destination.exists() && !destination.delete()) {
                throw WebUchetUpdateException(null, "Не удалось заменить временный файл обновления.")
            }
            if (!temporaryFile.renameTo(destination)) {
                throw WebUchetUpdateException(null, "Не удалось сохранить файл обновления.")
            }
            return destination
        } catch (failure: WebUchetUpdateException) {
            throw failure
        } catch (failure: Exception) {
            throw WebUchetUpdateException(null, "Не удалось скачать APK. Проверьте подключение к сайту.", failure)
        } finally {
            temporaryFile.delete()
            connection.disconnect()
        }
    }

    fun uploadEncryptedBackup(token: String, file: File): UploadedEncryptedBackup {
        if (!file.isFile || file.length() !in 1..MAX_BACKUP_BYTES) {
            throw WebUchetUpdateException(null, "Не удалось подготовить зашифрованную копию для загрузки.")
        }
        val connection = newConnection("/admin/web-uchet-backups", method = "POST", token = token)
        connection.readTimeout = BACKUP_UPLOAD_READ_TIMEOUT_MS
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", BACKUP_CONTENT_TYPE)
        connection.setRequestProperty("Accept", "application/json")
        connection.setFixedLengthStreamingMode(file.length())
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var bytesWritten = 0L
            FileInputStream(file).use { input ->
                connection.outputStream.use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        bytesWritten += count
                        if (bytesWritten > MAX_BACKUP_BYTES || bytesWritten > file.length()) {
                            throw WebUchetUpdateException(null, "Резервная копия превышает допустимый размер.")
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (bytesWritten != file.length()) {
                throw WebUchetUpdateException(null, "Зашифрованная копия отправлена не полностью.")
            }
            val expectedSha256 = digest.digest().toLowerHex()
            val status = connection.responseCode
            val responseStream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = responseStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw WebUchetUpdateException(status, errorMessage(responseText, status))
            }
            val response = try {
                JSONObject(responseText)
            } catch (failure: Exception) {
                throw WebUchetUpdateException(null, "Сайт не подтвердил сохранение резервной копии.", failure)
            }
            val backups = response.optJSONObject("backups")?.optJSONArray("backups")
                ?: throw WebUchetUpdateException(null, "Сайт не подтвердил сохранение резервной копии.")
            val saved = (0 until backups.length())
                .mapNotNull { index -> backups.optJSONObject(index) }
                .firstOrNull { it.optLong("sizeBytes", -1L) == bytesWritten && it.optString("sha256") == expectedSha256 }
                ?: throw WebUchetUpdateException(null, "Проверка загруженной копии на сайте не пройдена.")
            val backupId = saved.optString("id")
            if (backupId.isBlank()) {
                throw WebUchetUpdateException(null, "Сайт вернул некорректный идентификатор резервной копии.")
            }
            return UploadedEncryptedBackup(backupId, bytesWritten, expectedSha256)
        } catch (failure: WebUchetUpdateException) {
            throw failure
        } catch (failure: Exception) {
            throw WebUchetUpdateException(null, "Не удалось загрузить зашифрованную копию. Проверьте подключение к сайту.", failure)
        } finally {
            connection.disconnect()
        }
    }

    fun listEncryptedBackups(token: String): List<RemoteEncryptedBackup> {
        val response = requestJson("/admin/web-uchet-backups", token = token)
        val backups = response.optJSONObject("backups")?.optJSONArray("backups")
            ?: throw WebUchetUpdateException(null, "Сайт вернул некорректный список резервных копий.")
        if (backups.length() > 5) throw WebUchetUpdateException(null, "На сайте вернулся недопустимый список копий.")
        return (0 until backups.length()).map { index ->
            val item = backups.optJSONObject(index)
                ?: throw WebUchetUpdateException(null, "В списке копий есть некорректная запись.")
            val id = item.optString("id")
            val size = item.optLong("sizeBytes", 0L)
            val sha256 = item.optString("sha256").lowercase()
            val createdAt = item.optString("createdAt")
            if (
                !isUuid(id) || size !in 1..MAX_BACKUP_BYTES ||
                !sha256.matches(Regex("[a-f0-9]{64}")) || createdAt.isBlank()
            ) {
                throw WebUchetUpdateException(null, "Сведения о резервной копии на сайте некорректны.")
            }
            RemoteEncryptedBackup(id, size, sha256, createdAt)
        }.sortedByDescending(RemoteEncryptedBackup::createdAt)
    }

    fun downloadEncryptedBackup(token: String, backup: RemoteEncryptedBackup, cacheDirectory: File): File {
        require(isUuid(backup.id))
        require(backup.sizeBytes in 1..MAX_BACKUP_BYTES)
        require(backup.sha256.matches(Regex("[a-f0-9]{64}")))
        val directory = File(cacheDirectory, "restored-backups").apply {
            if (!exists() && !mkdirs()) throw WebUchetUpdateException(null, "Не удалось подготовить место для копии.")
        }
        val temporary = File.createTempFile("remote-backup-", ".wubak.tmp", directory)
        val destination = File(directory, "${backup.id}.wubak")
        val connection = newConnection("/admin/web-uchet-backups/${backup.id}/download", token = token)
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw WebUchetUpdateException(status, readErrorMessage(connection.errorStream, status))
            val contentLength = connection.contentLengthLong
            if (contentLength > MAX_BACKUP_BYTES || (contentLength > 0 && contentLength != backup.sizeBytes)) {
                throw WebUchetUpdateException(null, "Размер резервной копии не совпадает с данными сайта.")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var bytesWritten = 0L
            connection.inputStream.use { input ->
                FileOutputStream(temporary).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        bytesWritten += count
                        if (bytesWritten > MAX_BACKUP_BYTES || bytesWritten > backup.sizeBytes) {
                            throw WebUchetUpdateException(null, "Файл резервной копии превышает допустимый размер.")
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (bytesWritten != backup.sizeBytes || digest.digest().toLowerHex() != backup.sha256) {
                throw WebUchetUpdateException(null, "Проверка целостности резервной копии не пройдена.")
            }
            FileInputStream(temporary).use { input ->
                val prefix = ByteArray(4)
                if (input.read(prefix) != prefix.size || !BackupEncryption.hasEncryptedHeader(prefix)) {
                    throw WebUchetUpdateException(null, "На сервере сохранён файл неизвестного формата.")
                }
            }
            if (destination.exists() && !destination.delete()) {
                throw WebUchetUpdateException(null, "Не удалось заменить временную копию.")
            }
            if (!temporary.renameTo(destination)) throw WebUchetUpdateException(null, "Не удалось сохранить загруженную копию.")
            return destination
        } catch (failure: WebUchetUpdateException) {
            throw failure
        } catch (failure: Exception) {
            throw WebUchetUpdateException(null, "Не удалось скачать резервную копию. Проверьте подключение к сайту.", failure)
        } finally {
            temporary.delete()
            connection.disconnect()
        }
    }

    fun logout(token: String) {
        requestJson("/auth/logout", method = "POST", token = token)
    }

    private fun requestJson(
        path: String,
        method: String = "GET",
        token: String? = null,
        body: JSONObject? = null,
    ): JSONObject {
        val connection = newConnection(path, method, token)
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { output ->
                    output.write(body.toString().toByteArray(Charsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw WebUchetUpdateException(status, errorMessage(text, status))
            }
            if (text.isBlank()) return JSONObject()
            return try {
                JSONObject(text)
            } catch (failure: Exception) {
                throw WebUchetUpdateException(null, "Сайт вернул некорректный ответ.", failure)
            }
        } catch (failure: WebUchetUpdateException) {
            throw failure
        } catch (failure: Exception) {
            throw WebUchetUpdateException(null, "Не удалось подключиться к сайту. Проверьте интернет.", failure)
        } finally {
            connection.disconnect()
        }
    }

    private fun newConnection(
        path: String,
        method: String = "GET",
        token: String? = null,
    ): HttpsURLConnection {
        val connection = URL("$API_BASE_URL$path").openConnection() as? HttpsURLConnection
            ?: throw WebUchetUpdateException(null, "Обновления разрешены только через защищённое HTTPS-соединение.")
        connection.apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Connection", "close")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
        }
        if (path.endsWith("/download")) connection.setRequestProperty("Accept", APK_CONTENT_TYPE)
        return connection
    }

    private fun readErrorMessage(stream: java.io.InputStream?, status: Int): String {
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        return errorMessage(text, status)
    }

    private fun isUuid(value: String): Boolean =
        value.matches(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89aAbB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}"))

    private fun errorMessage(body: String, status: Int): String {
        val serverMessage = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")
        }.getOrNull()?.takeIf { it.isNotBlank() }
        return serverMessage ?: when (status) {
            401 -> "Сессия завершилась. Войдите в аккаунт администратора снова."
            403 -> "Для обновлений нужен полный аккаунт администратора."
            404 -> "На сайте пока нет загруженного APK."
            else -> "Сайт не смог выполнить запрос. Повторите попытку позже."
        }
    }
}

internal fun isFullAdministratorAccount(
    role: String?,
    isAdminAssistant: Boolean,
    mustChangePassword: Boolean,
): Boolean = role == "ADMIN" && !isAdminAssistant && !mustChangePassword

internal fun isNewerAppBuild(currentVersionCode: Int, latestVersionCode: Int): Boolean =
    latestVersionCode > currentVersionCode

private fun ByteArray.toLowerHex(): String =
    joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xff) }
