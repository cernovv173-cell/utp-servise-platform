package ru.utp.webuchet.data

import java.net.IDN
import java.net.URI
import java.util.Locale

internal enum class RegionalWebsiteRegion(val id: String, val label: String) {
    RU("RU", "Россия"),
    KZ("KZ", "Казахстан"),
    DE("DE", "Германия"),
    US("US", "США"),
}

internal enum class RegionalWebsiteCheckState {
    CHECKED,
    NOT_CONFIGURED,
    UNAVAILABLE,
}

internal data class RegionalWebsiteCheckResult(
    val region: RegionalWebsiteRegion,
    val state: RegionalWebsiteCheckState,
    val reachable: Boolean?,
    val httpStatus: Int?,
    val latencyMs: Long?,
    val tlsValid: Boolean?,
    val tlsExpiresAt: Long?,
    val errorCode: String?,
)

internal data class RegionalWebsiteCheckPayload(
    val regionId: String,
    val state: String,
    val reachable: Boolean?,
    val httpStatus: Int?,
    val latencyMs: Long?,
    val tlsValid: Boolean?,
    val tlsExpiresAt: Long?,
    val errorCode: String?,
)

internal fun regionalWebsiteOrigin(website: String): String? {
    val trimmed = website.trim()
    if (trimmed.isEmpty()) return null
    val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    return try {
        val uri = URI(candidate)
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme !in setOf("http", "https") || uri.userInfo != null) return null
        val authority = uri.rawAuthority?.takeIf(String::isNotBlank) ?: return null
        if ('@' in authority) return null

        val rawHost: String
        val port: Int
        if (authority.startsWith("[")) {
            val closingBracket = authority.indexOf(']')
            if (closingBracket < 0) return null
            rawHost = authority.substring(1, closingBracket)
            val remainder = authority.substring(closingBracket + 1)
            port = when {
                remainder.isEmpty() -> -1
                remainder.startsWith(":") -> remainder.substring(1).toIntOrNull() ?: return null
                else -> return null
            }
        } else {
            val lastColon = authority.lastIndexOf(':')
            if (lastColon >= 0 && authority.indexOf(':') == lastColon) {
                val possiblePort = authority.substring(lastColon + 1)
                if (possiblePort.all(Char::isDigit)) {
                    rawHost = authority.substring(0, lastColon)
                    port = possiblePort.toIntOrNull() ?: return null
                } else {
                    rawHost = authority
                    port = -1
                }
            } else {
                rawHost = authority
                port = -1
            }
        }
        if (rawHost.isBlank() || port !in setOf(-1, if (scheme == "https") 443 else 80)) return null
        val host = if (rawHost.contains(':')) rawHost else IDN.toASCII(rawHost)
        val authorityHost = if (host.contains(':')) "[$host]" else host
        "$scheme://$authorityHost"
    } catch (_: Exception) {
        null
    }
}

internal fun parseRegionalWebsiteCheckResults(
    payloads: List<RegionalWebsiteCheckPayload>,
    requestedRegions: Set<RegionalWebsiteRegion>,
): List<RegionalWebsiteCheckResult> {
    val parsed = payloads.map { payload ->
        val region = RegionalWebsiteRegion.entries.firstOrNull { it.id == payload.regionId }
            ?: throw SamuraiSyncException(null, "Сайт вернул неизвестный регион проверки.")
        val state = when (payload.state) {
            "checked" -> RegionalWebsiteCheckState.CHECKED
            "not_configured" -> RegionalWebsiteCheckState.NOT_CONFIGURED
            "unavailable" -> RegionalWebsiteCheckState.UNAVAILABLE
            else -> throw SamuraiSyncException(null, "Сайт вернул некорректное состояние проверки.")
        }
        if (payload.httpStatus != null && payload.httpStatus !in 100..599) {
            throw SamuraiSyncException(null, "HTTP-код региональной проверки некорректен.")
        }
        if (payload.latencyMs != null && payload.latencyMs !in 0L..120_000L) {
            throw SamuraiSyncException(null, "Время региональной проверки некорректно.")
        }
        if (state == RegionalWebsiteCheckState.CHECKED && payload.reachable == null) {
            throw SamuraiSyncException(null, "В региональном ответе отсутствует результат доступности.")
        }
        if (payload.errorCode != null && payload.errorCode !in setOf("network_error", "tls_error", "dns_error")) {
            throw SamuraiSyncException(null, "Код ошибки региональной проверки некорректен.")
        }
        RegionalWebsiteCheckResult(
            region = region,
            state = state,
            reachable = payload.reachable,
            httpStatus = payload.httpStatus,
            latencyMs = payload.latencyMs,
            tlsValid = payload.tlsValid,
            tlsExpiresAt = payload.tlsExpiresAt,
            errorCode = payload.errorCode,
        )
    }
    if (parsed.map { it.region }.toSet() != requestedRegions || parsed.size != requestedRegions.size) {
        throw SamuraiSyncException(null, "Сайт вернул неполный или повторяющийся список регионов.")
    }
    return parsed
}
