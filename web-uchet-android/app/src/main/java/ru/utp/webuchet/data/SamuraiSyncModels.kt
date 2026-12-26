package ru.utp.webuchet.data

internal data class SamuraiSyncClientRecord(
    val id: String,
    val name: String,
    val phone: String,
    val website: String,
    val address: String,
    val createdAt: Long,
    val revision: Int,
)

internal data class SamuraiSyncProject(
    val id: String,
    val clientId: String,
    val title: String,
    val totalKopecks: Long,
    val status: WorkStatus,
    val createdAt: Long,
    val deadlineAt: Long?,
    val nextAction: String,
    val nextActionAt: Long?,
    val notes: String,
    val plannedMinutes: Int,
    val estimateStage: EstimateStage,
    val websiteMonitoringEnabled: Boolean,
    val revision: Int,
)

internal data class SamuraiSyncSnapshot(
    val clients: List<SamuraiSyncClientRecord>,
    val projects: List<SamuraiSyncProject>,
)

internal data class SamuraiSyncMergeResult(
    val clientsApplied: Int,
    val projectsApplied: Int,
    val clientsSkipped: Int,
    val projectsSkipped: Int,
)

internal class SamuraiSyncLocalChangedException : IllegalStateException(
    "Записи на телефоне изменились во время синхронизации. Повторите проверку; данные не заменены.",
)

internal enum class SamuraiSyncEntityType { CLIENT, PROJECT }

internal enum class SamuraiSyncResolution { KEEP_PHONE, KEEP_SITE }

internal data class SamuraiSyncConflict(
    val entityType: SamuraiSyncEntityType,
    val id: String,
    val title: String,
) {
    val key: String get() = "${entityType.name.lowercase()}:$id"
}

internal fun findSamuraiSyncConflicts(
    local: SamuraiSyncSnapshot,
    remote: SamuraiSyncSnapshot,
): List<SamuraiSyncConflict> {
    val remoteClients = remote.clients.associateBy(SamuraiSyncClientRecord::id)
    val remoteProjects = remote.projects.associateBy(SamuraiSyncProject::id)
    return buildList {
        local.clients.forEach { client ->
            val serverClient = remoteClients[client.id] ?: return@forEach
            if (client.copy(revision = 0) != serverClient.copy(revision = 0)) {
                add(SamuraiSyncConflict(SamuraiSyncEntityType.CLIENT, client.id, client.name))
            }
        }
        local.projects.forEach { project ->
            val serverProject = remoteProjects[project.id] ?: return@forEach
            if (project.copy(revision = 0) != serverProject.copy(revision = 0)) {
                add(SamuraiSyncConflict(SamuraiSyncEntityType.PROJECT, project.id, project.title))
            }
        }
    }
}
