package ru.utp.webuchet.data

import java.util.Locale

enum class WorkStatus(val label: String) {
    IN_PROGRESS("В работе"),
    COMPLETED("Готов"),
}

enum class PaymentKind(val label: String) {
    ADVANCE("Аванс"),
    PARTIAL("Частичная оплата"),
    FINAL("Полный расчёт"),
}

data class WorkProject(
    val id: String,
    val clientId: String,
    val clientName: String,
    val phone: String,
    val website: String,
    val title: String,
    val totalKopecks: Long,
    val paidKopecks: Long,
    val status: WorkStatus,
    val createdAt: Long,
) {
    val balanceKopecks: Long get() = (totalKopecks - paidKopecks).coerceAtLeast(0L)
    val overpaidKopecks: Long get() = (paidKopecks - totalKopecks).coerceAtLeast(0L)
}

data class ProjectPayment(
    val id: String,
    val projectId: String,
    val amountKopecks: Long,
    val kind: PaymentKind,
    val paidAt: Long,
    val note: String,
    val receiptPath: String,
    val receiptName: String,
)

data class ClientRecord(
    val id: String,
    val name: String,
    val phone: String,
    val phoneKey: String,
    val website: String,
    val createdAt: Long,
)

data class ProjectRecord(
    val id: String,
    val clientId: String,
    val title: String,
    val totalKopecks: Long,
    val status: WorkStatus,
    val createdAt: Long,
)

data class PaymentRecord(
    val id: String,
    val projectId: String,
    val amountKopecks: Long,
    val kind: PaymentKind,
    val paidAt: Long,
    val note: String,
    val receiptPath: String,
    val receiptName: String,
)

data class WorkspaceSnapshot(
    val clients: List<ClientRecord>,
    val projects: List<ProjectRecord>,
    val payments: List<PaymentRecord>,
)

fun formatMoney(kopecks: Long): String {
    val absolute = kotlin.math.abs(kopecks)
    val rubles = absolute / 100
    val remainder = absolute % 100
    val sign = if (kopecks < 0) "−" else ""
    val grouped = String.format(Locale("ru", "RU"), "%,d", rubles)
        .replace(',', ' ')
        .replace('\u00A0', ' ')
        .replace('\u202F', ' ')
    val fraction = if (remainder == 0L) "" else ",%02d".format(Locale.ROOT, remainder)
    return "$sign$grouped$fraction ₽"
}

fun parseMoneyKopecks(input: String): Long? {
    val normalized = input
        .filterNot { it.isWhitespace() || it == '\u00A0' || it == '\u202F' }
        .replace(',', '.')
    if (normalized.isEmpty()) return null
    return try {
        val value = java.math.BigDecimal(normalized)
        if (value <= java.math.BigDecimal.ZERO) return null
        value.setScale(2, java.math.RoundingMode.UNNECESSARY)
            .movePointRight(2)
            .longValueExact()
    } catch (_: ArithmeticException) {
        null
    } catch (_: NumberFormatException) {
        null
    }
}

fun normalizePhoneKey(phone: String): String = phone.filter(Char::isDigit)

fun normalizeWebsite(value: String): String? {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return ""
    val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    return try {
        val parsed = java.net.URI(candidate)
        if (parsed.scheme !in setOf("http", "https") || parsed.host.isNullOrBlank()) null
        else parsed.toASCIIString().trimEnd('/')
    } catch (_: Exception) {
        null
    }
}
