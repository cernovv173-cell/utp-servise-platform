package ru.utp.webuchet.data

import java.util.Locale

fun projectsWithoutNextStep(
    projects: List<WorkProject>,
    now: Long = System.currentTimeMillis(),
    limit: Int = 3,
): List<WorkProject> {
    if (limit <= 0) return emptyList()

    return projects
        .asSequence()
        .filter { it.status.isActive && it.nextAction.isBlank() }
        .sortedWith(
            compareBy<WorkProject> { !it.isOverdueAt(now) }
                .thenBy { it.deadlineAt ?: Long.MAX_VALUE }
                .thenByDescending { it.createdAt }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )
        .take(limit)
        .toList()
}
