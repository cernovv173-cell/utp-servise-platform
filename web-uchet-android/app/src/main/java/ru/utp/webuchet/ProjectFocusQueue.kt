package ru.utp.webuchet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.utp.webuchet.data.WorkProject
import ru.utp.webuchet.data.projectsWithoutNextStep

@Composable
internal fun ProjectFocusQueue(
    projects: List<WorkProject>,
    onOpenProject: (String) -> Unit,
) {
    val now = System.currentTimeMillis()
    val projectsToPlan = projectsWithoutNextStep(projects, now)
    val totalCount = projects.count { it.status.isActive && it.nextAction.isBlank() }
    if (totalCount == 0) return

    val palette = SamuraiThemeRuntime.palette
    Card(
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "Нужен следующий шаг",
                    color = palette.ink,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    totalCount.toString(),
                    color = palette.secondary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            projectsToPlan.forEach { project ->
                val deadline = project.deadlineAt
                val overdue = project.isOverdueAt(now)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenProject(project.id) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        project.title,
                        color = palette.ink,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        project.clientName,
                        color = palette.muted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        when {
                            deadline == null -> "Срок не задан · добавить план"
                            overdue -> "Просрочен · ${formatProjectDate(deadline)}"
                            else -> "Срок · ${formatProjectDate(deadline)}"
                        },
                        color = if (overdue) palette.danger else palette.secondary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (overdue) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    project.nextActionAt?.let { reminderAt ->
                        Text(
                            "Напоминание · ${formatProjectDateTime(reminderAt)}",
                            color = palette.muted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
            if (totalCount > projectsToPlan.size) {
                Text(
                    "Показаны ближайшие ${projectsToPlan.size}",
                    color = palette.muted,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}
