package ru.utp.webuchet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class WorkspaceModelsTest {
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

    private fun project(
        totalKopecks: Long = 100_000L,
        expensesKopecks: Long = 0L,
        deadlineAt: Long? = null,
        status: WorkStatus = WorkStatus.ACCEPTED,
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
        nextAction = "",
        nextActionAt = null,
        notes = "",
    )
}
