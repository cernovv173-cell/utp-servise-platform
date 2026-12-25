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

enum class EstimateStage(val label: String) {
    DRAFT("Черновик сметы"),
    SENT("Смета отправлена"),
    APPROVED("Смета согласована"),
    INVOICE_SENT("Счёт отправлен"),
}

enum class ClientPipelineStage(val label: String) {
    NEW("Новый"),
    CONTACT("Связаться"),
    ESTIMATE_SENT("Смета отправлена"),
    IN_PROGRESS("В работе"),
    COMPLETED("Завершён"),
}

fun parseClientPipelineStage(value: String?): ClientPipelineStage =
    ClientPipelineStage.entries.firstOrNull { it.name == value } ?: ClientPipelineStage.NEW

enum class ProjectDeadlineFilter(val label: String) {
    ALL("Любой срок"),
    WITH_DEADLINE("Срок задан"),
    OVERDUE("Просрочено"),
    WITHOUT_DEADLINE("Без срока"),
}

fun matchesProjectSearch(project: WorkProject, query: String): Boolean {
    val normalizedQuery = query.trim()
    if (normalizedQuery.isEmpty()) return true
    return listOf(
        project.title,
        project.clientName,
        project.phone,
        project.website,
        project.clientAddress,
        project.notes,
        project.nextAction,
    ).any { it.contains(normalizedQuery, ignoreCase = true) }
}

fun matchesProjectDeadlineFilter(
    project: WorkProject,
    filter: ProjectDeadlineFilter,
    now: Long = System.currentTimeMillis(),
): Boolean = when (filter) {
    ProjectDeadlineFilter.ALL -> true
    ProjectDeadlineFilter.WITH_DEADLINE -> project.deadlineAt != null
    ProjectDeadlineFilter.OVERDUE -> project.isOverdueAt(now)
    ProjectDeadlineFilter.WITHOUT_DEADLINE -> project.deadlineAt == null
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
    val plannedMinutes: Int = 0,
    val estimateStage: EstimateStage = EstimateStage.DRAFT,
    val websiteMonitoringEnabled: Boolean = false,
    val clientPipelineStage: ClientPipelineStage = ClientPipelineStage.NEW,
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
    val pipelineStage: ClientPipelineStage = ClientPipelineStage.NEW,
)

data class ClientContact(
    val id: String,
    val clientId: String,
    val name: String,
    val phone: String,
    val createdAt: Long,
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
    val plannedMinutes: Int = 0,
    val estimateStage: EstimateStage = EstimateStage.DRAFT,
    val websiteMonitoringEnabled: Boolean = false,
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

data class ClientInteraction(
    val id: String,
    val clientId: String,
    val summary: String,
    val happenedAt: Long,
    val nextAction: String = "",
    val reminderAt: Long? = null,
)

data class ServiceRenewal(
    val id: String,
    val clientId: String,
    val serviceName: String,
    val dueAt: Long,
    val priceKopecks: Long,
    val intervalMonths: Int = 0,
    val notes: String = "",
)

enum class ReminderRepeatRule(val label: String) {
    NONE("Не повторять"),
    DAILY("Каждый день"),
    WEEKLY("Каждую неделю"),
    MONTHLY("Каждый месяц"),
}

data class PersonalReminder(
    val id: String,
    val title: String,
    val dueAt: Long,
    val repeatRule: ReminderRepeatRule = ReminderRepeatRule.NONE,
    val repeatAnchorAt: Long = dueAt,
)

/** Returns the next local-calendar occurrence strictly after [now], preserving the chosen time. */
fun nextPersonalReminderOccurrence(
    dueAt: Long,
    repeatRule: ReminderRepeatRule,
    now: Long,
): Long? {
    if (repeatRule == ReminderRepeatRule.NONE) return null
    val next = java.util.Calendar.getInstance().apply { timeInMillis = dueAt }
    when (repeatRule) {
        ReminderRepeatRule.NONE -> return null
        ReminderRepeatRule.DAILY -> while (next.timeInMillis <= now) next.add(java.util.Calendar.DAY_OF_MONTH, 1)
        ReminderRepeatRule.WEEKLY -> while (next.timeInMillis <= now) next.add(java.util.Calendar.DAY_OF_MONTH, 7)
        ReminderRepeatRule.MONTHLY -> {
            val anchorDay = next.get(java.util.Calendar.DAY_OF_MONTH)
            val anchorMonth = java.util.Calendar.getInstance().apply {
                timeInMillis = dueAt
                set(java.util.Calendar.DAY_OF_MONTH, 1)
            }
            var monthsAfterStart = 1
            do {
                next.timeInMillis = anchorMonth.timeInMillis
                next.add(java.util.Calendar.MONTH, monthsAfterStart++)
                next.set(
                    java.util.Calendar.DAY_OF_MONTH,
                    minOf(anchorDay, next.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)),
                )
            } while (next.timeInMillis <= now)
        }
    }
    return next.timeInMillis
}

data class ProjectTimeEntry(
    val id: String,
    val projectId: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val note: String = "",
) {
    fun durationMillis(now: Long = System.currentTimeMillis()): Long =
        ((endedAt ?: now) - startedAt).coerceAtLeast(0L)
}

data class EstimateItem(
    val id: String,
    val projectId: String,
    val title: String,
    val amountKopecks: Long,
)

enum class OverviewReminderKind(val label: String, val dateOnly: Boolean) {
    PROJECT_ACTION("Следующий шаг", false),
    PROJECT_DEADLINE("Срок проекта", true),
    CLIENT_FOLLOW_UP("Напоминание клиенту", false),
    SERVICE_RENEWAL("Продление услуги", true),
}

data class OverviewReminder(
    val id: String,
    val projectId: String,
    val clientName: String,
    val projectTitle: String,
    val kind: OverviewReminderKind,
    val title: String,
    val dueAt: Long,
) {
    fun isDueTodayAt(now: Long): Boolean {
        val dueDay = java.util.Calendar.getInstance().apply {
            timeInMillis = dueAt
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val today = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return dueDay.get(java.util.Calendar.YEAR) == today.get(java.util.Calendar.YEAR) &&
            dueDay.get(java.util.Calendar.DAY_OF_YEAR) == today.get(java.util.Calendar.DAY_OF_YEAR)
    }

    fun isOverdueAt(now: Long): Boolean {
        if (!kind.dateOnly) return dueAt < now
        val endOfDueDay = java.util.Calendar.getInstance().apply {
            timeInMillis = dueAt
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            add(java.util.Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
        return now >= endOfDueDay
    }
}

data class MonthlyCashSummary(
    val receivedKopecks: Long,
    val expensesKopecks: Long,
) {
    val netKopecks: Long get() = receivedKopecks - expensesKopecks
}

enum class MonthlyCashEventKind(val label: String, val expected: Boolean) {
    PAYMENT("Получено", false),
    EXPENSE("Расход", false),
    PROJECT_BALANCE("Ожидаемая оплата", true),
    SERVICE_RENEWAL("Продление услуги", true),
}

data class MonthlyCashEvent(
    val id: String,
    val kind: MonthlyCashEventKind,
    val title: String,
    val detail: String,
    val amountKopecks: Long,
    val occurredAt: Long,
)

data class MonthlyCashSnapshot(
    val actual: MonthlyCashSummary,
    val expectedProjectCollectionsKopecks: Long,
    val serviceRenewalsKopecks: Long,
)

fun summarizeMonthlyCash(events: List<MonthlyCashEvent>): MonthlyCashSnapshot = MonthlyCashSnapshot(
    actual = MonthlyCashSummary(
        receivedKopecks = events.filter { it.kind == MonthlyCashEventKind.PAYMENT }.sumOf { it.amountKopecks },
        expensesKopecks = events.filter { it.kind == MonthlyCashEventKind.EXPENSE }.sumOf { it.amountKopecks },
    ),
    expectedProjectCollectionsKopecks = events.filter { it.kind == MonthlyCashEventKind.PROJECT_BALANCE }.sumOf { it.amountKopecks },
    serviceRenewalsKopecks = events.filter { it.kind == MonthlyCashEventKind.SERVICE_RENEWAL }.sumOf { it.amountKopecks },
)

fun recurringDateInRange(firstDueAt: Long, intervalMonths: Int, startAt: Long, endAt: Long): Long? {
    require(intervalMonths >= 0 && startAt < endAt)
    val occurrence = java.util.Calendar.getInstance().apply { timeInMillis = firstDueAt }
    if (intervalMonths > 0) {
        while (occurrence.timeInMillis < startAt) occurrence.add(java.util.Calendar.MONTH, intervalMonths)
    }
    return occurrence.timeInMillis.takeIf { it >= startAt && it < endAt }
}

data class WorkspaceSnapshot(
    val clients: List<ClientRecord>,
    val projects: List<ProjectRecord>,
    val payments: List<PaymentRecord>,
    val expenses: List<ProjectExpense> = emptyList(),
    val tasks: List<ProjectTask> = emptyList(),
    val links: List<ProjectLink> = emptyList(),
    val attachments: List<ProjectAttachment> = emptyList(),
    val interactions: List<ClientInteraction> = emptyList(),
    val renewals: List<ServiceRenewal> = emptyList(),
    val timeEntries: List<ProjectTimeEntry> = emptyList(),
    val estimateItems: List<EstimateItem> = emptyList(),
    val clientContacts: List<ClientContact> = emptyList(),
    val personalReminders: List<PersonalReminder> = emptyList(),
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

fun parsePlannedMinutes(input: String): Int? {
    val normalized = input.filterNot(Char::isWhitespace).replace(',', '.')
    if (normalized.isEmpty()) return 0
    return try {
        val hours = java.math.BigDecimal(normalized)
        if (hours < java.math.BigDecimal.ZERO || hours > java.math.BigDecimal(24 * 365)) return null
        hours.multiply(java.math.BigDecimal(60))
            .setScale(0, java.math.RoundingMode.HALF_UP)
            .intValueExact()
    } catch (_: ArithmeticException) {
        null
    } catch (_: NumberFormatException) {
        null
    }
}

fun normalizePhoneKey(phone: String): String = phone.filter(Char::isDigit)

fun clientContactValidationError(name: String, phone: String): String? {
    val cleanName = name.trim()
    val cleanPhone = phone.trim()
    return when {
        cleanName.isBlank() -> "Введите ФИО."
        cleanName.length > 120 -> "ФИО должно быть не длиннее 120 символов."
        cleanPhone.length > 40 || normalizePhoneKey(cleanPhone).length < 5 -> "Проверьте номер телефона."
        else -> null
    }
}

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
