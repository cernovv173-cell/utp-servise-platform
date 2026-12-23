package ru.utp.webuchet.data

import java.util.Locale

enum class WorkStatus(val label: String) {
    ACCEPTED("Принят в работу"),
    REVISION("На доработке"),
    COMPLETED("Готово");

    val isActive: Boolean get() = this != COMPLETED
}

/** Supports older database and backup values written before workflow statuses were introduced. */
fun parseWorkStatus(value: String): WorkStatus = when (value) {
    "IN_PROGRESS" -> WorkStatus.ACCEPTED
    "COMPLETED" -> WorkStatus.COMPLETED
    else -> WorkStatus.valueOf(value)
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
    val clientAddress: String,
    val title: String,
    val totalKopecks: Long,
    val paidKopecks: Long,
    val expensesKopecks: Long,
    val status: WorkStatus,
    val createdAt: Long,
    val deadlineAt: Long?,
    val nextAction: String,
    val nextActionAt: Long?,
    val notes: String,
) {
    val balanceKopecks: Long get() = (totalKopecks - paidKopecks).coerceAtLeast(0L)
    val overpaidKopecks: Long get() = (paidKopecks - totalKopecks).coerceAtLeast(0L)
    val plannedProfitKopecks: Long get() = totalKopecks - expensesKopecks
    val plannedProfitMarginPercent: Int get() =
        if (totalKopecks <= 0L) 0 else (plannedProfitKopecks.toDouble() / totalKopecks * 100).toInt()

    val isOverdue: Boolean get() = isOverdueAt(System.currentTimeMillis())

    fun isOverdueAt(now: Long): Boolean {
        val deadline = deadlineAt ?: return false
        val endOfDeadlineDay = java.util.Calendar.getInstance().apply {
            timeInMillis = deadline
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            add(java.util.Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
        return status.isActive && now >= endOfDeadlineDay
    }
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
    val address: String = "",
    val regRuLogin: String = "",
    val regRuPassword: String = "",
)

data class ClientCredentials(
    val regRuLogin: String = "",
    val regRuPassword: String = "",
)

data class ProjectRecord(
    val id: String,
    val clientId: String,
    val title: String,
    val totalKopecks: Long,
    val status: WorkStatus,
    val createdAt: Long,
    val deadlineAt: Long? = null,
    val nextAction: String = "",
    val nextActionAt: Long? = null,
    val notes: String = "",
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

data class ProjectExpense(
    val id: String,
    val projectId: String,
    val title: String,
    val amountKopecks: Long,
    val spentAt: Long,
)

data class ProjectTask(
    val id: String,
    val projectId: String,
    val title: String,
    val completed: Boolean,
    val createdAt: Long,
)

data class ProjectLink(
    val id: String,
    val projectId: String,
    val title: String,
    val url: String,
    val createdAt: Long,
)

data class ProjectAttachment(
    val id: String,
    val projectId: String,
    val displayName: String,
    val relativePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAt: Long,
)

data class MonthlyCashSummary(
    val receivedKopecks: Long,
    val expensesKopecks: Long,
) {
    val netKopecks: Long get() = receivedKopecks - expensesKopecks
}

data class WorkspaceSnapshot(
    val clients: List<ClientRecord>,
    val projects: List<ProjectRecord>,
    val payments: List<PaymentRecord>,
    val expenses: List<ProjectExpense> = emptyList(),
    val tasks: List<ProjectTask> = emptyList(),
    val links: List<ProjectLink> = emptyList(),
    val attachments: List<ProjectAttachment> = emptyList(),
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
