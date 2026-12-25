import type { SamuraiWorkspaceProject } from "@/lib/api";

export const getSamuraiProjectsWithoutNextAction = (
  projects: readonly SamuraiWorkspaceProject[],
  limit = 4,
): SamuraiWorkspaceProject[] =>
  projects
    .filter((project) => project.status !== "COMPLETED" && !project.nextAction.trim())
    .sort((left, right) => {
      const leftDeadline = left.deadlineAt ? Date.parse(left.deadlineAt) : Number.POSITIVE_INFINITY;
      const rightDeadline = right.deadlineAt
        ? Date.parse(right.deadlineAt)
        : Number.POSITIVE_INFINITY;
      return leftDeadline - rightDeadline || left.title.localeCompare(right.title, "ru");
    })
    .slice(0, Math.max(0, limit));
