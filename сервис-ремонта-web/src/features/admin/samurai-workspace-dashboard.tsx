import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Link } from "@tanstack/react-router";
import {
  ArrowRight,
  Banknote,
  BellRing,
  BriefcaseBusiness,
  CalendarClock,
  Plus,
  UsersRound,
} from "lucide-react";
import { type FormEvent, useEffect, useState } from "react";
import { toast } from "sonner";

import { SectionCard } from "@/components/app-shell";

import { SamuraiSyncManagement } from "@/features/admin/samurai-sync-management";
import {
  SamuraiWorkspaceBoundaryNote,
  SamuraiWorkspaceEmptyState,
  SamuraiWorkspaceNavigation,
} from "@/features/admin/samurai-workspace-chrome";
import {
  formatSamuraiDate,
  formatSamuraiDateTime,
  formatSamuraiMoney,
  fromDateTimeLocalValue,
  getProjectBalanceKopecks,
  getProjectPaidKopecks,
  sortProjectsByPriority,
} from "@/features/admin/samurai-workspace-model";
import { useSamuraiWorkspaceQuery } from "@/features/admin/samurai-workspace-query";
import { SamuraiWorkspaceReminders } from "@/features/admin/samurai-workspace-reminders";
import {
  createSamuraiRecordId,
  samuraiInputClassName,
} from "@/features/admin/samurai-workspace-ui";
import { useAuth } from "@/features/auth/auth-context";
import { isFullAdministrator } from "@/features/auth/staff-access";

import {
  type SamuraiWorkspaceClient,
  type SamuraiWorkspaceProject,
  updateAdminSamuraiClientDetails,
} from "@/lib/api";

const QuickReminderComposer = ({
  clients,
  projects,
  token,
}: {
  clients: SamuraiWorkspaceClient[];
  projects: SamuraiWorkspaceProject[];
  token: string | null;
}) => {
  const queryClient = useQueryClient();
  const [open, setOpen] = useState(false);
  const [projectId, setProjectId] = useState("");
  const [nextAction, setNextAction] = useState("");
  const [reminderAt, setReminderAt] = useState("");
  const activeProjects = projects.filter((project) => project.status !== "COMPLETED");
  const selectedProjectId = projectId || activeProjects[0]?.id || "";
  const mutation = useMutation({
    mutationFn: async (input: { projectId: string; nextAction: string; reminderAt: string }) => {
      if (!token) throw new Error("Не удалось определить сеанс администратора.");
      const project = activeProjects.find((item) => item.id === input.projectId);
      const client = project && clients.find((item) => item.id === project.clientId);
      const reminderAtIso = fromDateTimeLocalValue(input.reminderAt);
      if (!client || !reminderAtIso) throw new Error("Выберите проект и время напоминания.");
      const details = {
        ...client.details,
        interactions: [
          ...client.details.interactions,
          {
            id: createSamuraiRecordId(),
            summary: "Быстрое напоминание",
            happenedAt: new Date().toISOString(),
            nextAction: input.nextAction,
            reminderAt: reminderAtIso,
          },
        ].sort((left, right) => Date.parse(right.happenedAt) - Date.parse(left.happenedAt)),
      };
      return updateAdminSamuraiClientDetails(token, client.id, {
        expectedDetailsRevision: client.detailsRevision,
        details,
      });
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ["admin-samurai-workspace", token] });
      setNextAction("");
      setReminderAt("");
      setOpen(false);
      toast.success("Напоминание добавлено в карточку клиента.");
    },
    onError: (error) =>
      toast.error(error instanceof Error ? error.message : "Не удалось сохранить напоминание."),
  });
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const action = nextAction.trim();
    if (!selectedProjectId || !action || !reminderAt) return;
    mutation.mutate({ projectId: selectedProjectId, nextAction: action, reminderAt });
  };

  return (
    <div className="space-y-3">
      <button
        type="button"
        disabled={activeProjects.length === 0}
        aria-expanded={open}
        onClick={() => setOpen((value) => !value)}
        className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-[#a83c31] px-4 text-sm font-semibold text-white transition hover:bg-[#94342b] disabled:cursor-not-allowed disabled:opacity-50"
      >
        <BellRing size={17} aria-hidden="true" />
        Напоминание
      </button>
      {open && (
        <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
          <form
            onSubmit={submit}
            className="grid gap-3 sm:grid-cols-[1fr_1fr_1fr_auto] sm:items-end"
          >
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Проект</span>
              <select
                required
                value={selectedProjectId}
                onChange={(event) => setProjectId(event.target.value)}
                className={samuraiInputClassName}
              >
                {activeProjects.map((project) => (
                  <option key={project.id} value={project.id}>
                    {project.title} · {project.clientName ?? "Клиент"}
                  </option>
                ))}
              </select>
            </label>
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Что сделать</span>
              <input
                required
                maxLength={500}
                value={nextAction}
                onChange={(event) => setNextAction(event.target.value)}
                className={samuraiInputClassName}
                placeholder="Например, отправить смету"
              />
            </label>
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Когда напомнить</span>
              <input
                required
                type="datetime-local"
                value={reminderAt}
                onChange={(event) => setReminderAt(event.target.value)}
                className={samuraiInputClassName}
              />
            </label>
            <button
              type="submit"
              disabled={mutation.isPending || !selectedProjectId}
              className="min-h-11 rounded-xl bg-[#a83c31] px-4 text-sm font-semibold text-white disabled:opacity-50"
            >
              {mutation.isPending ? "Сохраняем…" : "Добавить"}
            </button>
            <p className="text-xs text-[#81766b] sm:col-span-4">
              Напоминание появится на панели и в истории клиента. Уведомление браузера не
              отправляется.
            </p>
          </form>
        </SectionCard>
      )}
    </div>
  );
};

const Metric = ({
  label,
  value,
  detail,
  icon: Icon,
}: {
  label: string;
  value: string;
  detail: string;
  icon: typeof BriefcaseBusiness;
}) => (
  <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 dark:border-[#42372f] dark:bg-[#211e1b]">
    <div className="flex items-start justify-between gap-3">
      <div>
        <p className="text-xs font-bold tracking-[0.12em] text-[#83776a] uppercase dark:text-[#bdb0a0]">
          {label}
        </p>
        <p className="mt-2 text-2xl font-semibold tracking-tight text-[#312923] dark:text-[#f4ead8]">
          {value}
        </p>
        <p className="mt-1 text-xs text-[#81766b] dark:text-[#b8ad9f]">{detail}</p>
      </div>
      <span className="grid size-10 shrink-0 place-items-center rounded-xl bg-[#f4e9d7] text-[#9b4639] dark:bg-[#392a25] dark:text-[#e6a294]">
        <Icon size={19} aria-hidden="true" />
      </span>
    </div>
  </SectionCard>
);

export const SamuraiWorkspaceDashboard = () => {
  const { user } = useAuth();
  const { query, token } = useSamuraiWorkspaceQuery();
  const clients = query.data?.clients ?? [];
  const projects = query.data?.projects ?? [];
  const [now, setNow] = useState(query.dataUpdatedAt);
  useEffect(() => {
    const interval = window.setInterval(() => setNow(Date.now()), 60_000);
    return () => window.clearInterval(interval);
  }, []);
  const dateLimit = now + 30 * 86_400_000;
  const activeProjects = projects.filter((project) => project.status !== "COMPLETED");
  const withoutNextStep = sortProjectsByPriority(
    activeProjects.filter((project) => !project.nextAction.trim()),
  ).slice(0, 5);
  const attentionProjects = sortProjectsByPriority(
    activeProjects.filter((project) => {
      const nextActionDue = project.nextActionAt
        ? Date.parse(project.nextActionAt) <= dateLimit
        : false;
      const deadlineDue = project.deadlineAt ? Date.parse(project.deadlineAt) <= dateLimit : false;
      return nextActionDue || deadlineDue;
    }),
  ).slice(0, 6);
  const upcomingRenewals = clients
    .flatMap((client) => client.details.renewals.map((renewal) => ({ client, renewal })))
    .filter(({ renewal }) => Date.parse(renewal.dueAt) <= dateLimit)
    .sort((left, right) => Date.parse(left.renewal.dueAt) - Date.parse(right.renewal.dueAt))
    .slice(0, 5);
  const upcomingClientReminders = clients
    .flatMap((client) =>
      client.details.interactions
        .filter(
          (interaction) =>
            interaction.reminderAt && Date.parse(interaction.reminderAt) <= dateLimit,
        )
        .map((interaction) => ({ client, interaction })),
    )
    .sort(
      (left, right) =>
        Date.parse(left.interaction.reminderAt ?? "") -
        Date.parse(right.interaction.reminderAt ?? ""),
    )
    .slice(0, 5);
  const openTasks = projects
    .flatMap((project) =>
      project.details.tasks.filter((task) => !task.completed).map((task) => ({ project, task })),
    )
    .slice(0, 5);
  const totalReceived = projects.reduce((sum, project) => sum + getProjectPaidKopecks(project), 0n);
  const totalOutstanding = activeProjects.reduce(
    (sum, project) =>
      sum + (getProjectBalanceKopecks(project) > 0n ? getProjectBalanceKopecks(project) : 0n),
    0n,
  );
  const monthlyCash = projects
    .flatMap((project) => project.details.payments)
    .filter(
      (payment) =>
        new Date(payment.paidAt).getMonth() === new Date().getMonth() &&
        new Date(payment.paidAt).getFullYear() === new Date().getFullYear(),
    )
    .reduce((sum, payment) => sum + BigInt(payment.amountKopecks), 0n);
  const isFullAdmin = isFullAdministrator(user);

  if (!isFullAdmin)
    return (
      <SectionCard>
        <p className="text-sm text-slate-500">
          Этот раздел доступен только полному администратору.
        </p>
      </SectionCard>
    );
  if (query.isLoading)
    return (
      <SectionCard>
        <p className="text-sm text-[#71665a]">Загружаем личное пространство…</p>
      </SectionCard>
    );
  if (query.isError)
    return (
      <SectionCard>
        <p role="alert" className="text-sm text-rose-700">
          Не удалось загрузить клиентов и проекты.
        </p>
        <button
          type="button"
          onClick={() => void query.refetch()}
          className="mt-3 rounded-xl border border-slate-200 px-4 py-2 text-sm font-semibold"
        >
          Попробовать ещё раз
        </button>
      </SectionCard>
    );

  return (
    <div className="space-y-5">
      <SamuraiWorkspaceNavigation />
      <SamuraiWorkspaceBoundaryNote />
      <section className="overflow-hidden rounded-[1.75rem] bg-[#192534] p-5 text-[#fff6e6] shadow-md sm:p-7">
        <div className="flex flex-wrap items-end justify-between gap-5">
          <div className="max-w-2xl">
            <p className="text-xs font-bold tracking-[0.22em] text-[#e3b86b] uppercase">
              Рабочий пульт ·{" "}
              {new Date().toLocaleDateString("ru-RU", {
                weekday: "long",
                day: "numeric",
                month: "long",
              })}
            </p>
            <h2 className="mt-2 text-2xl font-semibold tracking-tight sm:text-3xl">
              Сначала важное. Остальное — по порядку.
            </h2>
            <p className="mt-2 max-w-xl text-sm leading-6 text-[#d5d0c7]">
              Сроки, договорённости и проекты собраны так, чтобы следующий шаг не терялся в списке.
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            <Link
              to="/admin/web-uchet/projects"
              className="inline-flex min-h-11 items-center gap-2 rounded-xl bg-[#b44336] px-4 text-sm font-semibold text-white transition hover:bg-[#c25243]"
            >
              <Plus size={17} aria-hidden="true" />
              Новый проект
            </Link>
            <Link
              to="/admin/web-uchet/clients"
              className="inline-flex min-h-11 items-center gap-2 rounded-xl border border-white/20 px-4 text-sm font-semibold text-white transition hover:bg-white/10"
            >
              <UsersRound size={17} aria-hidden="true" />
              Клиент
            </Link>
          </div>
        </div>
      </section>

      <QuickReminderComposer clients={clients} projects={projects} token={token ?? null} />
      <SamuraiWorkspaceReminders token={token ?? null} />

      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <Metric
          label="Активные проекты"
          value={String(activeProjects.length)}
          detail={`${projects.length} всего`}
          icon={BriefcaseBusiness}
        />
        <Metric
          label="Клиенты"
          value={String(clients.length)}
          detail="В вашей базе"
          icon={UsersRound}
        />
        <Metric
          label="Получено всего"
          value={formatSamuraiMoney(totalReceived)}
          detail={`${formatSamuraiMoney(monthlyCash)} за этот месяц`}
          icon={Banknote}
        />
        <Metric
          label="Остаток к оплате"
          value={formatSamuraiMoney(totalOutstanding)}
          detail="По незакрытым проектам"
          icon={CalendarClock}
        />
      </div>

      <div className="grid gap-4 xl:grid-cols-[1.25fr_0.75fr]">
        <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
          <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
            <div>
              <p className="text-xs font-bold tracking-[0.16em] text-[#a34438] uppercase">Фокус</p>
              <h2 className="mt-1 text-lg font-semibold">Что требует внимания</h2>
            </div>
            <Link
              to="/admin/web-uchet/projects"
              className="inline-flex items-center gap-1 text-sm font-semibold text-[#a34438] hover:underline"
            >
              Все проекты <ArrowRight size={15} aria-hidden="true" />
            </Link>
          </div>
          {attentionProjects.length === 0 ? (
            <SamuraiWorkspaceEmptyState
              title="Срочных проектов нет"
              description="Когда приблизится срок или напоминание, проект появится здесь."
            />
          ) : (
            <ul className="divide-y divide-[#eee5d8] dark:divide-[#3c332d]">
              {attentionProjects.map((project) => {
                const overdue = Boolean(
                  (project.nextActionAt && Date.parse(project.nextActionAt) < now) ||
                  (project.deadlineAt && Date.parse(project.deadlineAt) < now),
                );
                return (
                  <li
                    key={project.id}
                    className="flex flex-wrap items-center justify-between gap-3 py-3 first:pt-0 last:pb-0"
                  >
                    <div className="min-w-0">
                      <Link
                        to="/admin/web-uchet/projects/$projectId"
                        params={{ projectId: project.id }}
                        className="font-semibold text-[#352d26] hover:text-[#a83c31] dark:text-[#f2e9dc]"
                      >
                        {project.title}
                      </Link>
                      <p className="mt-1 truncate text-xs text-[#807469] dark:text-[#b8ad9e]">
                        {project.clientName} · {project.nextAction || "Следующий шаг не задан"}
                      </p>
                    </div>
                    <span
                      className={`rounded-full px-2.5 py-1 text-xs font-semibold ${overdue ? "bg-[#f7e1dc] text-[#9f372d] dark:bg-[#482b29] dark:text-[#f0aaa0]" : "bg-[#f4ead6] text-[#76581e] dark:bg-[#3c3324] dark:text-[#e7c782]"}`}
                    >
                      {project.nextActionAt
                        ? formatSamuraiDateTime(project.nextActionAt)
                        : formatSamuraiDate(project.deadlineAt)}
                    </span>
                  </li>
                );
              })}
            </ul>
          )}
          {withoutNextStep.length > 0 && (
            <div className="mt-4 rounded-xl border border-[#ead9b6] bg-[#fff7e5] p-3 dark:border-[#5d4b30] dark:bg-[#30281c]">
              <div className="flex items-center gap-2 text-sm font-semibold text-[#755a28]">
                <BellRing size={16} aria-hidden="true" />
                Без следующего шага ·{" "}
                {activeProjects.filter((project) => !project.nextAction.trim()).length}
              </div>
              <p className="mt-1 text-xs text-[#7d6a4b]">
                {withoutNextStep.map((project) => project.title).join(" · ")}
              </p>
            </div>
          )}
        </SectionCard>

        <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
          <div className="mb-4">
            <p className="text-xs font-bold tracking-[0.16em] text-[#a34438] uppercase">
              Напоминания
            </p>
            <h2 className="mt-1 text-lg font-semibold">Ближайшие дела</h2>
          </div>
          {openTasks.length === 0 &&
          upcomingRenewals.length === 0 &&
          upcomingClientReminders.length === 0 ? (
            <SamuraiWorkspaceEmptyState
              title="Пока всё спокойно"
              description="Незакрытые задачи, договорённости и продления появятся здесь."
            />
          ) : (
            <ul className="space-y-2">
              {upcomingClientReminders.map(({ client, interaction }) => (
                <li
                  key={interaction.id}
                  className="rounded-xl border border-[#ead9b6] bg-[#fff7e5] px-3 py-2.5 dark:border-[#5d4b30] dark:bg-[#30281c]"
                >
                  <Link
                    to="/admin/web-uchet/clients/$clientId"
                    params={{ clientId: client.id }}
                    className="block text-sm font-semibold hover:text-[#a83c31]"
                  >
                    {interaction.nextAction}
                  </Link>
                  <p className="mt-1 text-xs text-[#81766b]">
                    {client.name} · напомнить {formatSamuraiDateTime(interaction.reminderAt)}
                  </p>
                </li>
              ))}
              {openTasks.map(({ project, task }) => (
                <li key={task.id} className="rounded-xl bg-[#f8f2e8] px-3 py-2.5 dark:bg-[#2b2621]">
                  <Link
                    to="/admin/web-uchet/projects/$projectId"
                    params={{ projectId: project.id }}
                    className="block text-sm font-semibold hover:text-[#a83c31]"
                  >
                    {task.title}
                  </Link>
                  <p className="mt-1 text-xs text-[#81766b]">
                    {project.title} · задача не завершена
                  </p>
                </li>
              ))}
              {upcomingRenewals.map(({ client, renewal }) => (
                <li
                  key={renewal.id}
                  className="rounded-xl bg-[#f8f2e8] px-3 py-2.5 dark:bg-[#2b2621]"
                >
                  <Link
                    to="/admin/web-uchet/clients/$clientId"
                    params={{ clientId: client.id }}
                    className="block text-sm font-semibold hover:text-[#a83c31]"
                  >
                    {renewal.serviceName}
                  </Link>
                  <p className="mt-1 text-xs text-[#81766b]">
                    {client.name} · продление {formatSamuraiDate(renewal.dueAt)}
                  </p>
                </li>
              ))}
            </ul>
          )}
          <Link
            to="/admin/web-uchet/money"
            className="mt-4 inline-flex items-center gap-1 text-sm font-semibold text-[#a34438] hover:underline"
          >
            Открыть денежный календарь <ArrowRight size={15} aria-hidden="true" />
          </Link>
        </SectionCard>
      </div>

      <div className="grid gap-4 lg:grid-cols-2">
        <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
          <div className="flex items-center gap-3">
            <span className="grid size-10 place-items-center rounded-xl bg-[#f3e5d4] text-[#a34438] dark:bg-[#392a25]">
              <BriefcaseBusiness size={18} aria-hidden="true" />
            </span>
            <div>
              <h2 className="font-semibold">Проекты без следующего шага</h2>
              <p className="text-xs text-[#81766b]">Лучше назначить один маленький следующий ход</p>
            </div>
          </div>
          {withoutNextStep.length ? (
            <ul className="mt-3 space-y-2">
              {withoutNextStep.map((project) => (
                <li
                  key={project.id}
                  className="flex items-center justify-between gap-3 rounded-xl border border-[#eee5d8] px-3 py-2.5 dark:border-[#3c332d]"
                >
                  <div className="min-w-0">
                    <Link
                      to="/admin/web-uchet/projects/$projectId"
                      params={{ projectId: project.id }}
                      className="truncate text-sm font-semibold hover:text-[#a83c31]"
                    >
                      {project.title}
                    </Link>
                    <p className="text-xs text-[#81766b]">
                      {project.clientName} · срок {formatSamuraiDate(project.deadlineAt)}
                    </p>
                  </div>
                  <Link
                    to="/admin/web-uchet/projects/$projectId"
                    params={{ projectId: project.id }}
                    className="shrink-0 rounded-lg bg-[#a83c31] px-3 py-2 text-xs font-semibold text-white"
                  >
                    Задать шаг
                  </Link>
                </li>
              ))}
            </ul>
          ) : (
            <p className="mt-3 text-sm text-[#81766b]">
              У каждого активного проекта уже есть следующий шаг.
            </p>
          )}
        </SectionCard>
        <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="font-semibold">Подключение телефона</h2>
              <p className="mt-1 text-xs text-[#81766b]">
                Только вручную и в прежнем, ограниченном наборе полей
              </p>
            </div>
            <Link
              to="/admin/web-uchet-files"
              className="text-sm font-semibold text-[#a34438] hover:underline"
            >
              APK и копии →
            </Link>
          </div>
          <div className="mt-3">
            <SamuraiSyncManagement />
          </div>
        </SectionCard>
      </div>
    </div>
  );
};
