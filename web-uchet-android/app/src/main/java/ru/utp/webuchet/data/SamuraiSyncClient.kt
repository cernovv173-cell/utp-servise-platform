package ru.utp.webuchet.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.time.Instant
import javax.net.ssl.HttpsURLConnection

internal data class SamuraiPairingResult(val token: String)

internal class SamuraiSyncException(
    val statusCode: Int?,
    override val message: String,
    cause: Throwable? = null,
    val errorCode: String? = null,
) : IOException(message, cause) {
    val isAuthenticationRejected: Boolean get() = statusCode == 401 || statusCode == 403
    val isRevisionConflict: Boolean get() = errorCode == "SAMURAI_SYNC_CONFLICT"
}

/** Uses only the dedicated, record-scoped Samurai sync endpoints and token. */
internal object SamuraiSyncClient {
    private const val API_BASE_URL = "https://610ebc12-f799-5493-b3c4-7a08382e538c.projects.amazi.pro/api"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private val tokenPattern = Regex("[A-Za-z0-9_-]{43}")

    fun pair(code: String, deviceName: String): SamuraiPairingResult {
        val normalizedCode = code.trim()
        if (!Regex("[A-Za-z0-9_-]{16}").matches(normalizedCode)) {
            throw SamuraiSyncException(null, "Введите действующий одноразовый код с сайта.")
        }
        val response = requestJson(
            path = "/samurai-sync/pair",
            method = "POST",
            body = JSONObject().put("code", normalizedCode).put("deviceName", deviceName.trim().take(80)),
        )
        val token = response.optString("token")
        if (!tokenPattern.matches(token)) throw SamuraiSyncException(null, "Сайт вернул некорректный ключ синхронизации.")
        return SamuraiPairingResult(token)
    }

    fun synchronize(token: String, snapshot: SamuraiSyncSnapshot): SamuraiSyncSnapshot {
        require(tokenPattern.matches(token))
        val clients = JSONArray().apply {
            snapshot.clients.forEach { client ->
                put(
                    JSONObject()
                        .put("id", client.id)
                        .put("name", client.name)
                        .put("phone", client.phone)
                        .put("website", client.website)
                        .put("address", client.address)
                        .put("createdAt", Instant.ofEpochMilli(client.createdAt).toString())
                        .put("revision", client.revision),
                )
            }
        }
        val projects = JSONArray().apply {
            snapshot.projects.forEach { project ->
                put(
                    JSONObject()
                        .put("id", project.id)
                        .put("clientId", project.clientId)
                        .put("title", project.title)
                        .put("totalKopecks", project.totalKopecks.toString())
                        .put("status", project.status.name)
                        .put("createdAt", Instant.ofEpochMilli(project.createdAt).toString())
                        .put("deadlineAt", project.deadlineAt?.let { Instant.ofEpochMilli(it).toString() } ?: JSONObject.NULL)
                        .put("nextAction", project.nextAction)
                        .put("nextActionAt", project.nextActionAt?.let { Instant.ofEpochMilli(it).toString() } ?: JSONObject.NULL)
                        .put("notes", project.notes)
                        .put("plannedMinutes", project.plannedMinutes)
                        .put("estimateStage", project.estimateStage.name)
                        .put("websiteMonitoringEnabled", project.websiteMonitoringEnabled)
                        .put("revision", project.revision),
                )
            }
        }
        val response = requestJson(
            path = "/samurai-sync/snapshot",
            method = "POST",
            token = token,
            body = JSONObject().put("clients", clients).put("projects", projects),
        )
        return parseSnapshot(response)
    }

    fun fetchSnapshot(token: String): SamuraiSyncSnapshot {
        require(tokenPattern.matches(token))
        return parseSnapshot(requestJson(path = "/samurai-sync/snapshot", method = "GET", token = token))
    }

    fun checkWebsiteInRegions(
        token: String,
        origin: String,
        regions: Set<RegionalWebsiteRegion>,
    ): List<RegionalWebsiteCheckResult> {
        require(tokenPattern.matches(token))
        require(regions.isNotEmpty())
        require(regionalWebsiteOrigin(origin) == origin)
        val regionIds = JSONArray().apply {
            RegionalWebsiteRegion.entries.filter { it in regions }.forEach { put(it.id) }
        }
        val response = requestJson(
            path = "/samurai-sync/website-check",
            method = "POST",
            token = token,
            body = JSONObject().put("origin", origin).put("regions", regionIds),
        )
        val responseRegions = response.optJSONArray("regions")
            ?: throw SamuraiSyncException(null, "Сайт вернул некорректные региональные результаты.")
        val payloads = (0 until responseRegions.length()).map { index ->
            val item = responseRegions.optJSONObject(index)
                ?: throw SamuraiSyncException(null, "Региональный ответ содержит некорректную запись.")
            RegionalWebsiteCheckPayload(
                regionId = item.requiredString("region"),
                state = item.requiredString("state"),
                reachable = item.nullableBoolean("reachable"),
                httpStatus = item.nullableInt("httpStatus"),
                latencyMs = item.nullableLong("latencyMs"),
                tlsValid = item.nullableBoolean("tlsValid"),
                tlsExpiresAt = item.nullableString("tlsExpiresAt")?.let(::parseInstant),
                errorCode = item.nullableString("errorCode"),
            )
        }
        return parseRegionalWebsiteCheckResults(payloads, regions)
    }

    fun revoke(token: String) {
        require(tokenPattern.matches(token))
        requestJson(path = "/samurai-sync/device", method = "DELETE", token = token)
    }

    private fun parseSnapshot(response: JSONObject): SamuraiSyncSnapshot {
        val clientsJson = response.optJSONArray("clients")
            ?: throw SamuraiSyncException(null, "Сайт вернул некорректный список клиентов.")
        val projectsJson = response.optJSONArray("projects")
            ?: throw SamuraiSyncException(null, "Сайт вернул некорректный список проектов.")
        val clients = (0 until clientsJson.length()).map { index ->
            val item = clientsJson.optJSONObject(index)
                ?: throw SamuraiSyncException(null, "Список клиентов содержит некорректную запись.")
            SamuraiSyncClientRecord(
                id = item.requiredString("id"),
                name = item.requiredString("name"),
                phone = item.requiredString("phone"),
                website = item.optString("website"),
                address = item.optString("address"),
                createdAt = parseInstant(item.requiredString("createdAt")),
                revision = item.optInt("revision", -1).also { if (it < 0) throw SamuraiSyncException(null, "Версия записи клиента некорректна.") },
            )
        }
        val projects = (0 until projectsJson.length()).map { index ->
            val item = projectsJson.optJSONObject(index)
                ?: throw SamuraiSyncException(null, "Список проектов содержит некорректную запись.")
            val status = runCatching { WorkStatus.valueOf(item.requiredString("status")) }
                .getOrElse { throw SamuraiSyncException(null, "Статус проекта на сайте некорректен.", it) }
            val estimateStage = runCatching { EstimateStage.valueOf(item.requiredString("estimateStage")) }
                .getOrElse { throw SamuraiSyncException(null, "Этап сметы на сайте некорректен.", it) }
            SamuraiSyncProject(
                id = item.requiredString("id"),
                clientId = item.requiredString("clientId"),
                title = item.requiredString("title"),
                totalKopecks = item.requiredString("totalKopecks").toLongOrNull()
                    ?: throw SamuraiSyncException(null, "Стоимость проекта на сайте некорректна."),
                status = status,
                createdAt = parseInstant(item.requiredString("createdAt")),
                deadlineAt = item.nullableInstant("deadlineAt"),
                nextAction = item.optString("nextAction"),
                nextActionAt = item.nullableInstant("nextActionAt"),
                notes = item.optString("notes"),
                plannedMinutes = item.optInt("plannedMinutes", -1).also {
                    if (it !in 0..525_600) throw SamuraiSyncException(null, "Плановое время проекта на сайте некорректно.")
                },
                estimateStage = estimateStage,
                websiteMonitoringEnabled = item.optBoolean("websiteMonitoringEnabled", false),
                revision = item.optInt("revision", -1).also { if (it < 0) throw SamuraiSyncException(null, "Версия записи проекта некорректна.") },
            )
        }
        return SamuraiSyncSnapshot(clients, projects)
    }

    private fun requestJson(
        path: String,
        method: String,
        token: String? = null,
        body: JSONObject? = null,
    ): JSONObject {
        val connection = newConnection(path, method, token)
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw SamuraiSyncException(
                    status,
                    errorMessage(text, status),
                    errorCode = errorCode(text),
                )
            }
            if (text.isBlank()) return JSONObject()
            return runCatching { JSONObject(text) }
                .getOrElse { throw SamuraiSyncException(null, "Сайт вернул некорректный ответ синхронизации.", it) }
        } catch (failure: SamuraiSyncException) {
            throw failure
        } catch (failure: Exception) {
            throw SamuraiSyncException(null, "Не удалось подключиться к сайту. Проверьте интернет.", failure)
        } finally {
            connection.disconnect()
        }
    }

    private fun newConnection(path: String, method: String, token: String?): HttpsURLConnection {
        val connection = URL("$API_BASE_URL$path").openConnection() as? HttpsURLConnection
            ?: throw SamuraiSyncException(null, "Синхронизация разрешена только через HTTPS.")
        connection.apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Connection", "close")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
        }
        return connection
    }

    private fun parseInstant(value: String): Long = try {
        Instant.parse(value).toEpochMilli()
    } catch (failure: Exception) {
        throw SamuraiSyncException(null, "Дата записи на сайте некорректна.", failure)
    }

    private fun JSONObject.nullableInstant(name: String): Long? =
        if (isNull(name)) null else parseInstant(requiredString(name))

    private fun JSONObject.nullableBoolean(name: String): Boolean? =
        if (!has(name) || isNull(name)) null else opt(name) as? Boolean
            ?: throw SamuraiSyncException(null, "Поле $name регионального ответа некорректно.")

    private fun JSONObject.nullableInt(name: String): Int? =
        if (!has(name) || isNull(name)) null else opt(name).let { value ->
            val number = value as? Number
                ?: throw SamuraiSyncException(null, "Поле $name регионального ответа некорректно.")
            number.toInt().also {
                if (it.toDouble() != number.toDouble()) {
                    throw SamuraiSyncException(null, "Поле $name регионального ответа некорректно.")
                }
            }
        }

    private fun JSONObject.nullableLong(name: String): Long? =
        if (!has(name) || isNull(name)) null else opt(name).let { value ->
            val number = value as? Number
                ?: throw SamuraiSyncException(null, "Поле $name регионального ответа некорректно.")
            number.toLong().also {
                if (it.toDouble() != number.toDouble()) {
                    throw SamuraiSyncException(null, "Поле $name регионального ответа некорректно.")
                }
            }
        }

    private fun JSONObject.nullableString(name: String): String? =
        if (!has(name) || isNull(name)) null else opt(name) as? String
            ?: throw SamuraiSyncException(null, "Поле $name регионального ответа некорректно.")

    private fun JSONObject.requiredString(name: String): String =
        if (has(name) && !isNull(name)) getString(name) else throw SamuraiSyncException(null, "В ответе сайта отсутствует поле $name.")

    private fun errorMessage(body: String, status: Int): String {
        val message = runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")
        }.getOrNull()?.takeIf(String::isNotBlank)
        return message ?: when (status) {
            401 -> "Ключ синхронизации недействителен или уже отозван. Подключите приложение заново."
            403 -> "Синхронизация недоступна для этой учётной записи."
            409 -> "Данные конфликтуют с версией на сайте. Ничего не перезаписано; обновите данные и повторите попытку."
            else -> "Сайт не смог выполнить синхронизацию. Повторите попытку позже."
        }
    }

    private fun errorCode(body: String): String? = runCatching {
        JSONObject(body).optJSONObject("error")?.optString("code")?.takeIf(String::isNotBlank)
    }.getOrNull()
}
