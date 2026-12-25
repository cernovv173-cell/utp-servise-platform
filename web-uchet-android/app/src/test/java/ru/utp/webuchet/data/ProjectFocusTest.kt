package ru.utp.webuchet.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectFocusTest {
    @Test
    fun missingNextStepsPrioritizeOverdueAndNearestDeadlines() {
        val projects = listOf(
            project("no-deadline"),
            project("later", deadlineAt = 10L * DAY),
            project("overdue", deadlineAt = 1L),
            project("earlier", deadlineAt = 5L * DAY),
            project("planned", nextAction = "Позвонить"),
            project("completed", status = WorkStatus.COMPLETED, deadlineAt = 1L),
            project("revision", status = WorkStatus.REVISION, deadlineAt = 20L * DAY),
        )

        assertEquals(
            listOf("overdue", "earlier", "later"),
            projectsWithoutNextStep(projects, now = 4L * DAY).map { it.id },
        )
    }

    @Test
    fun whitespaceCountsAsMissingAndLimitCanHideTheQueue() {
        val projects = listOf(
            project("blank", nextAction = "   "),
            project("next", createdAt = 2L),
        )

        assertEquals(
            listOf("next"),
            projectsWithoutNextStep(projects, now = 4L * DAY, limit = 1).map { it.id },
        )
        assertEquals(emptyList<WorkProject>(), projectsWithoutNextStep(projects, limit = 0))
    }

    private fun project(
        id: String,
        status: WorkStatus = WorkStatus.ACCEPTED,
        deadlineAt: Long? = null,
        nextAction: String = "",
        createdAt: Long = 1L,
    ) = WorkProject(
        id = id,
        clientId = "client-$id",
        clientName = "Клиент $id",
        phone = "",
        website = "",
        clientAddress = "",
        title = "Проект $id",
        totalKopecks = 10_000L,
        paidKopecks = 0L,
        expensesKopecks = 0L,
        status = status,
        createdAt = createdAt,
        deadlineAt = deadlineAt,
        nextAction = nextAction,
        nextActionAt = null,
        notes = "",
    )

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
