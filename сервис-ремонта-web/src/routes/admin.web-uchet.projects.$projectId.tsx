import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Link, createFileRoute } from "@tanstack/react-router";
import { ArrowLeft, BriefcaseBusiness, Save } from "lucide-react";
import { type FormEvent, useState } from "react";
import { toast } from "sonner";

import { AppShell, PageTitle, SectionCard } from "@/components/app-shell";

import { printSamuraiProjectEstimate } from "@/features/admin/samurai-project-estimate-print";
import { SamuraiProjectMoneyPanel } from "@/features/admin/samurai-project-money-panel";
import { SamuraiProjectWorkPanel } from "@/features/admin/samurai-project-work-panel";
import {
  SamuraiWorkspaceBoundaryNote,
  SamuraiWorkspaceNavigation,
} from "@/features/admin/samurai-workspace-chrome";
import {
  estimateStageLabels,
  formatSamuraiDate,
  formatSamuraiDateTime,
  formatSamuraiMoney,
  fromDateInputValue,
  fromDateTimeLocalValue,
  getProjectBalanceKopecks,
  getProjectPaidKopecks,
  projectStatusLabels,
  rublesToKopecks,
  toDateInputValue,
  toDateTimeLocalValue,
} from "@/features/admin/samurai-workspace-model";
import { useSamuraiWorkspaceQuery } from "@/features/admin/samurai-workspace-query";
import { playSamuraiCompletionChimeIfEnabled } from "@/features/admin/samurai-workspace-sounds";
import { samuraiInputClassName } from "@/features/admin/samurai-workspace-ui";
import { useAuth } from "@/features/auth/auth-context";
import { isFullAdministrator } from "@/features/auth/staff-access";

import {
  type SamuraiWorkspaceProject,
  type SamuraiWorkspaceProjectDetails,
  updateAdminSamuraiProject,
  updateAdminSamuraiProjectDetails,
} from "@/lib/api";

export const Route = createFileRoute("/admin/web-uchet/projects/$projectId")({
  component: ProjectPage,
});

type ProjectFormValues = {
  title: string;
  totalRubles: string;
  status: SamuraiWorkspaceProject["status"];
  deadline: string;
  nextAction: string;
  nextActionAt: string;
  notes: string;
  plannedMinutes: string;
  estimateStage: SamuraiWorkspaceProject["estimateStage"];
};

const projectFormValues = (project: SamuraiWorkspaceProject): ProjectFormValues => ({
  title: project.title,
  totalRubles: (Number(project.totalKopecks) / 100).toFixed(2),
  status: project.status,
  deadline: toDateInputValue(project.deadlineAt),
  nextAction: project.nextAction,
  nextActionAt: toDateTimeLocalValue(project.nextActionAt),
  notes: project.notes,
  plannedMinutes: String(project.plannedMinutes),
  estimateStage: project.estimateStage,
});

const ProjectProfile = ({
  project,
  token,
  activeTimerElsewhere,
}: {
  project: SamuraiWorkspaceProject;
  token: string;
  activeTimerElsewhere: boolean;
}) => {
  const queryClient = useQueryClient();
  const [values, setValues] = useState(() => projectFormValues(project));
  const [editing, setEditing] = useState(false);
  const queryKey = ["admin-samurai-workspace", token] as const;
  const paid = getProjectPaidKopecks(project);
  const balance = getProjectBalanceKopecks(project);

  const projectMutation = useMutation({
    mutationFn: () => {
      const totalKopecks = rublesToKopecks(values.totalRubles);
      if (!totalKopecks || BigInt(totalKopecks) <= 0n) {
        throw new Error("Укажите положительную стоимость проекта.");
      }
      const plannedMinutes = Number(values.plannedMinutes);
      if (!Number.isInteger(plannedMinutes) || plannedMinutes < 0 || plannedMinutes > 525_600) {
        throw new Error("Плановое время должно быть от 0 до 525 600 минут.");
      }
      return updateAdminSamuraiProject(token, project.id, {
        expectedRevision: project.revision,
        title: values.title.trim(),
        totalKopecks,
        status: values.status,
        deadlineAt: fromDateInputValue(values.deadline),
        nextAction: values.nextAction.trim(),
        nextActionAt: fromDateTimeLocalValue(values.nextActionAt),
        notes: values.notes.trim(),
        plannedMinutes,
        estimateStage: values.estimateStage,
      });
    },
    onSuccess: async () => {
      if (project.status !== "COMPLETED" && values.status === "COMPLETED") {
        playSamuraiCompletionChimeIfEnabled();
      }
      setEditing(false);
      await queryClient.invalidateQueries({ queryKey });
      toast.success("Проект обновлён.");
    },
    onError: async (error) => {
      await queryClient.invalidateQueries({ queryKey });
      toast.error(error instanceof Error ? error.message : "Не удалось обновить проект.");
    },
  });

  const detailsMutation = useMutation({
    mutationFn: (details: SamuraiWorkspaceProjectDetails) =>
      updateAdminSamuraiProjectDetails(token, project.id, {
        expectedDetailsRevision: project.detailsRevision,
        details,
      }),
    onSuccess: async (_result, updatedDetails) => {
      const completedTask = updatedDetails.tasks.some(
        (task) =>
          task.completed &&
          !project.details.tasks.some(
            (previousTask) => previousTask.id === task.id && previousTask.completed,
          ),
      );
      const paymentRecorded = updatedDetails.payments.some(
        (payment) =>
          !project.details.payments.some((previousPayment) => previousPayment.id === payment.id),
      );
      if (completedTask || paymentRecorded) playSamuraiCompletionChimeIfEnabled();
      await queryClient.invalidateQueries({ queryKey });
    },
    onError: async (error) => {
      await queryClient.invalidateQueries({ queryKey });
      toast.error(error instanceof Error ? error.message : "Не удалось сохранить данные проекта.");
    },
  });

  const saveDetails = (details: SamuraiWorkspaceProjectDetails) => detailsMutation.mutate(details);

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!values.title.trim()) return;
    projectMutation.mutate();
  };

  const printEstimate = () => {
    try {
      printSamuraiProjectEstimate(project);
    } catch (error) {
      toast.error(error instanceof Error ? error.message : "Не удалось открыть смету для печати.");
    }
  };

  return (
    <AppShell active="/admin">
      <PageTitle
        eyebrow="КАРТОЧКА ПРОЕКТА"
        title={project.title}
        description={`${project.clientName ?? "Клиент"} · следующий шаг: ${project.nextAction || "не назначен"}`}
        action={
          <Link
            to="/admin/web-uchet/projects"
            className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-[#d8c6ae] bg-[#fffdf8] px-3 text-sm font-semibold text-[#6b4237] hover:bg-[#f8efe2] dark:border-[#51433a] dark:bg-[#211e1b] dark:text-[#ecc2b8]"
          >
            <ArrowLeft size={16} aria-hidden="true" />К проектам
          </Link>
        }
      />
      <div className="space-y-4">
        <SamuraiWorkspaceNavigation />
        <SamuraiWorkspaceBoundaryNote />

        <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
          <div className="flex flex-wrap items-start justify-between gap-4">
            <div className="flex min-w-0 items-start gap-3">
              <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-[#f3e5d4] text-[#a34438] dark:bg-[#392a25]">
                <BriefcaseBusiness size={18} aria-hidden="true" />
              </span>
              <div>
                <p className="font-semibold">{project.clientName ?? "Клиент"}</p>
                <p className="mt-1 text-sm text-[#776b5f]">
                  {projectStatusLabels[project.status]} ·{" "}
                  {estimateStageLabels[project.estimateStage]} · срок{" "}
                  {formatSamuraiDate(project.deadlineAt)}
                </p>
                <p className="mt-2 text-xs text-[#81766b]">
                  Получено {formatSamuraiMoney(paid)} · остаток{" "}
                  {formatSamuraiMoney(balance > 0n ? balance : 0n)}
                </p>
                <Link
                  to="/admin/web-uchet/clients/$clientId"
                  params={{ clientId: project.clientId }}
                  className="mt-2 inline-flex text-sm font-semibold text-[#a34438] hover:underline"
                >
                  Открыть карточку клиента →
                </Link>
              </div>
            </div>
            <button
              type="button"
              aria-expanded={editing}
              onClick={() => setEditing((current) => !current)}
              className="min-h-10 rounded-xl border border-[#d8c6ae] px-3 text-sm font-semibold text-[#6b4237] hover:bg-[#f8efe2] dark:border-[#51433a] dark:text-[#ecc2b8]"
            >
              {editing ? "Свернуть" : "Параметры проекта"}
            </button>
          </div>
          {project.nextAction && (
            <p className="mt-4 rounded-xl bg-[#f8f2e8] px-3 py-2.5 text-sm text-[#6d5844] dark:bg-[#2b2621] dark:text-[#d5c9b7]">
              <strong>Следующий шаг:</strong> {project.nextAction}
              {project.nextActionAt ? ` · ${formatSamuraiDateTime(project.nextActionAt)}` : ""}
            </p>
          )}
          {editing && (
            <form
              onSubmit={submit}
              className="mt-4 grid gap-3 border-t border-[#eee5d8] pt-4 sm:grid-cols-2 dark:border-[#3c332d]"
            >
              <label className="grid gap-1 text-xs font-semibold sm:col-span-2">
                <span>Название проекта</span>
                <input
                  required
                  maxLength={160}
                  value={values.title}
                  onChange={(event) =>
                    setValues((current) => ({ ...current, title: event.target.value }))
                  }
                  className={samuraiInputClassName}
                />
              </label>
              <label className="grid gap-1 text-xs font-semibold">
                <span>Стоимость, ₽</span>
                <input
                  required
                  type="number"
                  min="0.01"
                  step="0.01"
                  inputMode="decimal"
                  value={values.totalRubles}
                  onChange={(event) =>
                    setValues((current) => ({ ...current, totalRubles: event.target.value }))
                  }
                  className={samuraiInputClassName}
                />
              </label>
              <label className="grid gap-1 text-xs font-semibold">
                <span>Статус проекта</span>
                <select
                  value={values.status}
                  onChange={(event) =>
                    setValues((current) => ({
                      ...current,
                      status: event.target.value as ProjectFormValues["status"],
                    }))
                  }
                  className={samuraiInputClassName}
                >
                  {Object.entries(projectStatusLabels).map(([value, label]) => (
                    <option key={value} value={value}>
                      {label}
                    </option>
                  ))}
                </select>
              </label>
              <label className="grid gap-1 text-xs font-semibold">
                <span>Срок проекта</span>
                <input
                  type="date"
                  value={values.deadline}
                  onChange={(event) =>
                    setValues((current) => ({ ...current, deadline: event.target.value }))
                  }
                  className={samuraiInputClassName}
                />
              </label>
              <label className="grid gap-1 text-xs font-semibold">
                <span>Этап сметы</span>
                <select
                  value={values.estimateStage}
                  onChange={(event) =>
                    setValues((current) => ({
                      ...current,
                      estimateStage: event.target.value as ProjectFormValues["estimateStage"],
                    }))
                  }
                  className={samuraiInputClassName}
                >
                  {Object.entries(estimateStageLabels).map(([value, label]) => (
                    <option key={value} value={value}>
                      {label}
                    </option>
                  ))}
                </select>
              </label>
              <label className="grid gap-1 text-xs font-semibold sm:col-span-2">
                <span>Следующий шаг</span>
                <input
                  maxLength={500}
                  value={values.nextAction}
                  onChange={(event) =>
                    setValues((current) => ({ ...current, nextAction: event.target.value }))
                  }
                  className={samuraiInputClassName}
                />
              </label>
              <label className="grid gap-1 text-xs font-semibold">
                <span>Напомнить о следующем шаге</span>
                <input
                  type="datetime-local"
                  value={values.nextActionAt}
                  onChange={(event) =>
                    setValues((current) => ({ ...current, nextActionAt: event.target.value }))
                  }
                  className={samuraiInputClassName}
                />
              </label>
              <label className="grid gap-1 text-xs font-semibold">
                <span>Плановое время, минут</span>
                <input
                  type="number"
                  min="0"
                  max="525600"
                  value={values.plannedMinutes}
                  onChange={(event) =>
                    setValues((current) => ({ ...current, plannedMinutes: event.target.value }))
                  }
                  className={samuraiInputClassName}
                />
              </label>
              <label className="grid gap-1 text-xs font-semibold sm:col-span-2">
                <span>Заметки и условия</span>
                <textarea
                  rows={3}
                  maxLength={5000}
                  value={values.notes}
                  onChange={(event) =>
                    setValues((current) => ({ ...current, notes: event.target.value }))
                  }
                  className={samuraiInputClassName}
                />
              </label>
              <button
                type="submit"
                disabled={projectMutation.isPending}
                className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#a83c31] px-4 text-sm font-semibold text-white disabled:opacity-50 sm:col-span-2"
              >
                <Save size={16} aria-hidden="true" />
                {projectMutation.isPending ? "Сохраняем…" : "Сохранить проект"}
              </button>
            </form>
          )}
        </SectionCard>

        <SamuraiProjectWorkPanel
          project={project}
          saving={detailsMutation.isPending}
          activeTimerElsewhere={activeTimerElsewhere}
          onSave={saveDetails}
        />
        <SamuraiProjectMoneyPanel
          project={project}
          saving={detailsMutation.isPending}
          onSave={saveDetails}
          onPrintEstimate={printEstimate}
        />
      </div>
    </AppShell>
  );
};

function ProjectPage() {
  const { user } = useAuth();
  const { projectId } = Route.useParams();
  const { query, token } = useSamuraiWorkspaceQuery();
  const isFullAdmin = isFullAdministrator(user);
  const projects = query.data?.projects ?? [];
  const project = projects.find((item) => item.id === projectId);

  if (!isFullAdmin)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Проект" />
        <SectionCard>
          <p className="text-sm text-slate-500">
            Этот раздел доступен только полному администратору.
          </p>
        </SectionCard>
      </AppShell>
    );
  if (query.isLoading)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Проект" />
        <SectionCard>
          <p className="text-sm text-[#71665a]">Загружаем проект…</p>
        </SectionCard>
      </AppShell>
    );
  if (query.isError || !query.data || !token)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Проект" />
        <SectionCard>
          <p role="alert" className="text-sm text-rose-700">
            Не удалось загрузить проект.
          </p>
          <button
            type="button"
            onClick={() => void query.refetch()}
            className="mt-3 rounded-xl border border-slate-200 px-4 py-2 text-sm font-semibold"
          >
            Повторить
          </button>
        </SectionCard>
      </AppShell>
    );
  if (!project)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Проект не найден" />
        <SectionCard>
          <p className="text-sm text-[#71665a]">Проект удалён или недоступен.</p>
          <Link
            to="/admin/web-uchet/projects"
            className="mt-3 inline-flex min-h-10 items-center gap-2 text-sm font-semibold text-[#a34438] hover:underline"
          >
            <ArrowLeft size={16} aria-hidden="true" />К списку проектов
          </Link>
        </SectionCard>
      </AppShell>
    );

  const activeTimerElsewhere = projects.some(
    (item) => item.id !== project.id && item.details.timeEntries.some((entry) => !entry.endedAt),
  );
  return (
    <ProjectProfile
      key={`${project.id}:${project.revision}`}
      project={project}
      token={token}
      activeTimerElsewhere={activeTimerElsewhere}
    />
  );
}
