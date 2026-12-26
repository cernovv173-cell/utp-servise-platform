package ru.utp.webuchet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class WorkspaceModelsTest {
    @Test
    fun validatesAdditionalClientContactsWithoutRequiringUniquePhones() {
        assertNull(clientContactValidationError("Мария Иванова", "+7 (495) 123-45-67"))
        assertNull(clientContactValidationError("Иван Петров", "+7 (495) 123-45-67"))
        assertEquals("Введите ФИО.", clientContactValidationError("   ", "+7 495 123-45-67"))
        assertEquals("Проверьте номер телефона.", clientContactValidationError("Мария Иванова", "12-3"))
        assertEquals("ФИО должно быть не длиннее 120 символов.", clientContactValidationError("А".repeat(121), "+7 495 123-45-67"))
    }

    @Test
    fun deadlineIsNotOverdueUntilTheFollowingLocalDay() {
        val due = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, 2)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val deadlineStart = due.timeInMillis
        val endOfDueDay = Calendar.getInstance().apply {
            timeInMillis = deadlineStart
            add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
        val project = project(deadlineAt = deadlineStart)

        assertFalse(project.isOverdueAt(deadlineStart))
        assertFalse(project.isOverdueAt(endOfDueDay - 1))
        assertTrue(project.isOverdueAt(endOfDueDay))
    }

    @Test
    fun calendarDateReminderIsNotOverdueUntilTheFollowingDay() {
        val dueStart = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, 2)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val reminder = OverviewReminder(
            id = "deadline",
            projectId = "project",
            clientName = "Client",
            projectTitle = "Site",
            kind = OverviewReminderKind.PROJECT_DEADLINE,
            title = "Site",
            dueAt = dueStart,
        )
        val endOfDueDay = Calendar.getInstance().apply {
            timeInMillis = dueStart
            add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis

        assertFalse(reminder.isOverdueAt(dueStart))
        assertFalse(reminder.isOverdueAt(endOfDueDay - 1))
        assertTrue(reminder.isOverdueAt(endOfDueDay))
    }

    @Test
    fun reminderIsDueTodayUsingTheLocalCalendarDay() {
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val reminder = OverviewReminder(
            id = "today",
            projectId = "project",
            clientName = "Client",
            projectTitle = "Site",
            kind = OverviewReminderKind.PROJECT_DEADLINE,
            title = "Site",
            dueAt = today.timeInMillis + 12 * 60 * 60 * 1000L,
        )

        assertTrue(reminder.isDueTodayAt(today.timeInMillis))
        assertFalse(reminder.isDueTodayAt(today.timeInMillis - 1L))
    }

    @Test
    fun timedReminderIsOverdueOnlyAfterItsScheduledTime() {
        val dueAt = System.currentTimeMillis() + 60_000L
        val reminder = OverviewReminder(
            id = "follow-up",
            projectId = "project",
            clientName = "Client",
            projectTitle = "Site",
            kind = OverviewReminderKind.CLIENT_FOLLOW_UP,
            title = "Позвонить",
            dueAt = dueAt,
        )

        assertFalse(reminder.isOverdueAt(dueAt))
        assertTrue(reminder.isOverdueAt(dueAt + 1L))
    }

    @Test
    fun completedProjectIsNotMarkedOverdue() {
        val project = project(
            deadlineAt = 1L,
            status = WorkStatus.COMPLETED,
        )

        assertFalse(project.isOverdueAt(Long.MAX_VALUE))
    }

    @Test
    fun projectsOnRevisionRemainActiveForDeadlineTracking() {
        val project = project(deadlineAt = 1L, status = WorkStatus.REVISION)

        assertTrue(project.status.isActive)
        assertTrue(project.isOverdueAt(Long.MAX_VALUE))
    }

    @Test
    fun statusLabelsMatchTheRequestedWorkflow() {
        assertEquals(
            listOf("Принят в работу", "На доработке", "Готово"),
            WorkStatus.entries.map { it.label },
        )
    }

    @Test
    fun legacyStatusValuesRemainCompatibleWithOldBackups() {
        assertEquals(WorkStatus.ACCEPTED, parseWorkStatus("IN_PROGRESS"))
        assertEquals(WorkStatus.COMPLETED, parseWorkStatus("COMPLETED"))
    }

    @Test
    fun clientPipelineStagesHaveReadableLabelsAndUnknownValuesDefaultToNew() {
        assertEquals("Новый", parseClientPipelineStage("NEW").label)
        assertEquals("Связаться", parseClientPipelineStage("CONTACT").label)
        assertEquals(ClientPipelineStage.NEW, parseClientPipelineStage("unknown"))
    }

    @Test
    fun projectSearchIncludesNotesAndNextAction() {
        val project = project(notes = "Проверить DNS до запуска", nextAction = "Отправить смету")

        assertTrue(matchesProjectSearch(project, "dns"))
        assertTrue(matchesProjectSearch(project, "СМЕТУ"))
        assertFalse(matchesProjectSearch(project, "не найдено"))
    }

    @Test
    fun deadlineFiltersDistinguishOverdueDatedAndUndatedProjects() {
        val overdue = project(deadlineAt = 1L)
        val withoutDeadline = project()
        val now = 3 * 24 * 60 * 60 * 1000L

        assertTrue(matchesProjectDeadlineFilter(overdue, ProjectDeadlineFilter.OVERDUE, now))
        assertTrue(matchesProjectDeadlineFilter(overdue, ProjectDeadlineFilter.WITH_DEADLINE, now))
        assertFalse(matchesProjectDeadlineFilter(overdue, ProjectDeadlineFilter.WITHOUT_DEADLINE, now))
        assertTrue(matchesProjectDeadlineFilter(withoutDeadline, ProjectDeadlineFilter.WITHOUT_DEADLINE, now))
        assertFalse(matchesProjectDeadlineFilter(withoutDeadline, ProjectDeadlineFilter.OVERDUE, now))
    }

    @Test
    fun syncConflictDetectionFlagsSharedRecordsWithDifferentContent() {
        val clientId = "client-id"
        val localClient = syncClient(id = clientId, name = "Имя на телефоне", revision = 1)
        val siteClient = syncClient(id = clientId, name = "Имя на сайте", revision = 2)
        val localProject = syncProject(id = "project-id", title = "Локальное название", revision = 3)
        val siteProject = syncProject(id = "project-id", title = "Название сайта", revision = 4)

        val conflicts = findSamuraiSyncConflicts(
            SamuraiSyncSnapshot(listOf(localClient), listOf(localProject)),
            SamuraiSyncSnapshot(listOf(siteClient), listOf(siteProject)),
        )

        assertEquals(
            listOf("client:$clientId", "project:project-id"),
            conflicts.map { it.key },
        )
    }

    @Test
    fun syncConflictsStayWithinOneProjectWhenClientHasSeveralProjects() {
        val firstProjectOnPhone = syncProject(id = "project-one", title = "Первый проект", revision = 1)
        val firstProjectOnSite = firstProjectOnPhone.copy(title = "Исправление первого проекта", revision = 2)
        val secondProjectOnPhone = syncProject(id = "project-two", title = "Второй проект", revision = 4)
        val secondProjectOnSite = secondProjectOnPhone.copy(revision = 5)

        val conflicts = findSamuraiSyncConflicts(
            SamuraiSyncSnapshot(emptyList(), listOf(firstProjectOnPhone, secondProjectOnPhone)),
            SamuraiSyncSnapshot(emptyList(), listOf(firstProjectOnSite, secondProjectOnSite)),
        )

        assertEquals(listOf("project:project-one"), conflicts.map { it.key })
    }

    @Test
    fun syncConflictDetectionIgnoresDifferentIdsAndIdenticalContent() {
        val localOnlyClient = syncClient(id = "phone-only", name = "Телефон", revision = 0)
        val siteOnlyClient = syncClient(id = "site-only", name = "Сайт", revision = 2)
        val sameClientOnPhone = syncClient(id = "shared-client", name = "Одинаково", revision = 1)
        val sameClientOnSite = sameClientOnPhone.copy(revision = 2)
        val localProject = syncProject(id = "project-id", title = "Один проект", revision = 3)
        val siteProject = localProject.copy(revision = 4)

        val conflicts = findSamuraiSyncConflicts(
            SamuraiSyncSnapshot(listOf(localOnlyClient, sameClientOnPhone), listOf(localProject)),
            SamuraiSyncSnapshot(listOf(siteOnlyClient, sameClientOnSite), listOf(siteProject)),
        )

        assertTrue(conflicts.isEmpty())
    }

    @Test
    fun autoSyncConsentIsNeededOnlyForMissingOrChangedPhoneRecords() {
        val phoneOnly = syncClient(id = "phone-only", name = "Телефон", revision = 0)
        val siteOnly = syncClient(id = "site-only", name = "Сайт", revision = 1)
        val sameOnPhone = syncClient(id = "shared", name = "Одинаково", revision = 0)
        val sameOnSite = sameOnPhone.copy(revision = 3)

        assertTrue(
            hasUnuploadedSamuraiSyncChanges(
                SamuraiSyncSnapshot(listOf(phoneOnly, sameOnPhone), emptyList()),
                SamuraiSyncSnapshot(listOf(siteOnly, sameOnSite), emptyList()),
            ),
        )
        assertFalse(
            hasUnuploadedSamuraiSyncChanges(
                SamuraiSyncSnapshot(listOf(sameOnPhone), emptyList()),
                SamuraiSyncSnapshot(listOf(sameOnSite), emptyList()),
            ),
        )
        assertFalse(
            hasUnuploadedSamuraiSyncChanges(
                SamuraiSyncSnapshot(emptyList(), emptyList()),
                SamuraiSyncSnapshot(listOf(siteOnly), emptyList()),
            ),
        )
        assertTrue(
            hasUnuploadedSamuraiSyncChanges(
                SamuraiSyncSnapshot(listOf(sameOnPhone.copy(name = "Изменено на телефоне")), emptyList()),
                SamuraiSyncSnapshot(listOf(sameOnSite), emptyList()),
            ),
        )
    }

    @Test
    fun syncConflictDetectionProtectsDownloadOnlyWhenContentDiffersAtSameRevision() {
        val local = syncClient(id = "client-id", name = "Локальная версия", revision = 1)
        val site = syncClient(id = "client-id", name = "Версия сайта", revision = 1)

        val conflicts = findSamuraiSyncConflicts(
            SamuraiSyncSnapshot(listOf(local), emptyList()),
            SamuraiSyncSnapshot(listOf(site), emptyList()),
        )

        assertEquals(listOf("client:client-id"), conflicts.map { it.key })
    }

    @Test
    fun expectedProfitAndMarginUseProjectCostMinusExpenses() {
        val project = project(totalKopecks = 100_000L, expensesKopecks = 30_000L)

        assertEquals(70_000L, project.plannedProfitKopecks)
        assertEquals(70, project.plannedProfitMarginPercent)
    }

    @Test
    fun monthlyNetCashFlowSubtractsExpensesFromPayments() {
        assertEquals(42_500L, MonthlyCashSummary(100_000L, 57_500L).netKopecks)
        assertEquals(-1_000L, MonthlyCashSummary(500L, 1_500L).netKopecks)
    }

    @Test
    fun monthlyCashSeparatesRecordedMovementFromExpectedAmounts() {
        val snapshot = summarizeMonthlyCash(
            listOf(
                MonthlyCashEvent("p1", MonthlyCashEventKind.PAYMENT, "Оплата", "Проект", 25_000L, 1L),
                MonthlyCashEvent("e1", MonthlyCashEventKind.EXPENSE, "Расход", "Проект", 5_000L, 2L),
                MonthlyCashEvent("b1", MonthlyCashEventKind.PROJECT_BALANCE, "Остаток", "Проект", 40_000L, 3L),
                MonthlyCashEvent("r1", MonthlyCashEventKind.SERVICE_RENEWAL, "Домен", "Клиент", 2_000L, 4L),
            ),
        )

        assertEquals(25_000L, snapshot.actual.receivedKopecks)
        assertEquals(5_000L, snapshot.actual.expensesKopecks)
        assertEquals(20_000L, snapshot.actual.netKopecks)
        assertEquals(40_000L, snapshot.expectedProjectCollectionsKopecks)
        assertEquals(2_000L, snapshot.serviceRenewalsKopecks)
    }

    @Test
    fun recurringRenewalIsProjectedIntoSelectedMonthWithoutChangingStoredDate() {
        val firstDue = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 15, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val start = Calendar.getInstance().apply {
            set(2026, Calendar.APRIL, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val end = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val expected = Calendar.getInstance().apply {
            set(2026, Calendar.APRIL, 15, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertEquals(expected, recurringDateInRange(firstDue, 3, start, end))
        assertEquals(null, recurringDateInRange(firstDue, 0, start, end))
        assertEquals(firstDue, recurringDateInRange(firstDue, 0, firstDue - 1, firstDue + 1))
    }

    @Test
    fun plannedHoursConvertToMinutesAndAcceptCommaDecimals() {
        assertEquals(750, parsePlannedMinutes("12,5"))
        assertEquals(90, parsePlannedMinutes("1.5"))
        assertEquals(0, parsePlannedMinutes(""))
    }

    @Test
    fun plannedHoursRejectNegativeAndOverYearValues() {
        assertEquals(null, parsePlannedMinutes("-1"))
        assertEquals(null, parsePlannedMinutes("8760.1"))
        assertEquals(null, parsePlannedMinutes("много"))
    }

    @Test
    fun personalReminderRecurrencePreservesChosenLocalTime() {
        val dueAt = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 14, 9, 35, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val nextAt = requireNotNull(nextPersonalReminderOccurrence(dueAt, ReminderRepeatRule.DAILY, now))
        val next = Calendar.getInstance().apply { timeInMillis = nextAt }

        assertEquals(16, next.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, next.get(Calendar.HOUR_OF_DAY))
        assertEquals(35, next.get(Calendar.MINUTE))
    }

    @Test
    fun monthlyPersonalReminderClampsShortMonthsAndReturnsToAnchorDay() {
        val dueAt = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 31, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val afterFebruary = Calendar.getInstance().apply {
            set(2026, Calendar.FEBRUARY, 28, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val nextAt = requireNotNull(nextPersonalReminderOccurrence(dueAt, ReminderRepeatRule.MONTHLY, afterFebruary))
        val next = Calendar.getInstance().apply { timeInMillis = nextAt }

        assertEquals(Calendar.MARCH, next.get(Calendar.MONTH))
        assertEquals(31, next.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, next.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun snoozedMonthlyReminderKeepsItsOriginalRecurrenceAnchor() {
        val originalAnchor = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 31, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val snoozedUntil = Calendar.getInstance().apply {
            set(2026, Calendar.FEBRUARY, 28, 9, 10, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val afterSnooze = Calendar.getInstance().apply {
            set(2026, Calendar.FEBRUARY, 28, 9, 20, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val nextAt = requireNotNull(
            nextPersonalReminderOccurrence(originalAnchor, ReminderRepeatRule.MONTHLY, afterSnooze),
        )
        val next = Calendar.getInstance().apply { timeInMillis = nextAt }

        assertTrue(snoozedUntil > originalAnchor)
        assertEquals(Calendar.MARCH, next.get(Calendar.MONTH))
        assertEquals(31, next.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, next.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun completingRecurringReminderEarlyAdvancesPastItsDueOccurrence() {
        val dueAt = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 16, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val completedAt = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val nextAt = requireNotNull(
            nextPersonalReminderOccurrence(dueAt, ReminderRepeatRule.DAILY, maxOf(completedAt, dueAt)),
        )
        val next = Calendar.getInstance().apply { timeInMillis = nextAt }

        assertEquals(17, next.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, next.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun renewalReminderScheduleUsesThirtyFourteenSevenOneAndZeroDays() {
        val dueAt = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, 60)
            set(Calendar.HOUR_OF_DAY, 17)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val reminders = ProjectReminders.renewalNoticeTimes(dueAt)

        assertEquals(listOf(30, 14, 7, 1, 0), reminders.map { it.first })
        reminders.forEach { (daysBefore, reminderAt) ->
            val reminder = Calendar.getInstance().apply { timeInMillis = reminderAt }
            val expected = Calendar.getInstance().apply {
                timeInMillis = dueAt
                add(Calendar.DAY_OF_MONTH, -daysBefore)
            }
            assertEquals(expected.get(Calendar.YEAR), reminder.get(Calendar.YEAR))
            assertEquals(expected.get(Calendar.DAY_OF_YEAR), reminder.get(Calendar.DAY_OF_YEAR))
            assertEquals(9, reminder.get(Calendar.HOUR_OF_DAY))
            assertEquals(0, reminder.get(Calendar.MINUTE))
        }
    }

    @Test
    fun projectDeadlineReminderScheduleIncludesSevenOneAndZeroDays() {
        val dueAt = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, 30)
            set(Calendar.HOUR_OF_DAY, 16)
            set(Calendar.MINUTE, 0)
        }.timeInMillis
        val reminders = ProjectReminders.deadlineNoticeTimes(dueAt)
        assertEquals(listOf(7, 1, 0), reminders.map { it.first })
        reminders.forEach { (_, reminderAt) ->
            assertEquals(9, Calendar.getInstance().apply { timeInMillis = reminderAt }.get(Calendar.HOUR_OF_DAY))
        }
    }

    private fun syncClient(
        id: String,
        name: String,
        revision: Int,
    ) = SamuraiSyncClientRecord(
        id = id,
        name = name,
        phone = "+1 555 010 0200",
        website = "https://example.test",
        address = "",
        createdAt = 1_000L,
        revision = revision,
    )

    private fun syncProject(
        id: String,
        title: String,
        revision: Int,
    ) = SamuraiSyncProject(
        id = id,
        clientId = "client-id",
        title = title,
        totalKopecks = 25_000L,
        status = WorkStatus.ACCEPTED,
        createdAt = 1_000L,
        deadlineAt = null,
        nextAction = "",
        nextActionAt = null,
        notes = "",
        plannedMinutes = 0,
        estimateStage = EstimateStage.DRAFT,
        websiteMonitoringEnabled = false,
        revision = revision,
    )


    private fun project(
        totalKopecks: Long = 100_000L,
        expensesKopecks: Long = 0L,
        deadlineAt: Long? = null,
        status: WorkStatus = WorkStatus.ACCEPTED,
        notes: String = "",
        nextAction: String = "",
    ) = WorkProject(
        id = "project",
        clientId = "client",
        clientName = "Client",
        phone = "",
        website = "",
        clientAddress = "",
        title = "Site",
        totalKopecks = totalKopecks,
        paidKopecks = 0L,
        expensesKopecks = expensesKopecks,
        status = status,
        createdAt = 0L,
        deadlineAt = deadlineAt,
        nextAction = nextAction,
        nextActionAt = null,
        notes = notes,
    )
}
