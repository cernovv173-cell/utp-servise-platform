import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Link, createFileRoute, useNavigate } from "@tanstack/react-router";
import { CirclePlus, Search } from "lucide-react";
import { type FormEvent, useMemo, useState } from "react";
import { toast } from "sonner";

import { AppShell, PageTitle, SectionCard } from "@/components/app-shell";

import { AdminBackLink } from "@/features/admin/admin-back-link";
import {
  SamuraiWorkspaceBoundaryNote,
  SamuraiWorkspaceEmptyState,
  SamuraiWorkspaceNavigation,
} from "@/features/admin/samurai-workspace-chrome";
import {
  estimateStageLabels,
  formatSamuraiDate,
  formatSamuraiMoney,
  fromDateInputValue,
  fromDateTimeLocalValue,
  getProjectBalanceKopecks,
  projectStatusLabels,
  projectTemplates,
  rublesToKopecks,
} from "@/features/admin/samurai-workspace-model";
import { useSamuraiWorkspaceQuery } from "@/features/admin/samurai-workspace-query";
import { useAuth } from "@/features/auth/auth-context";
import { isFullAdministrator } from "@/features/auth/staff-access";

import { type SamuraiWorkspaceClient, createAdminSamuraiProject } from "@/lib/api";

const inputClass =
  "min-h-11 w-full rounded-xl border border-[#e4d8c7] bg-[#fffefa] px-3 py-2 text-sm text-[#312923] outline-none transition placeholder:text-[#a79a8b] focus:border-[#ad4b3d] focus:ring-2 focus:ring-[#ad4b3d]/10 dark:border-[#4b4037] dark:bg-[#191715] dark:text-[#f4ead8]";

const ProjectCreateForm = ({
  clients,
  token,
  onCreated,
}: {
  clients: SamuraiWorkspaceClient[];
  token: string;
  onCreated: (projectId: string) => void;
}) => {
  const queryClient = useQueryClient();
  const [clientId, setClientId] = useState(clients[0]?.id ?? "");
  const [templateId, setTemplateId] = useState("");
  const [title, setTitle] = useState("");
  const [total, setTotal] = useState("");
  const [plannedMinutes, setPlannedMinutes] = useState("0");
  const [deadline, setDeadline] = useState("");
  const [nextAction, setNextAction] = useState("");
  const [reminderAt, setReminderAt] = useState("");
  const [notes, setNotes] = useState("");
  const [open, setOpen] = useState(false);
  const template = projectTemplates.find((item) => item.id === templateId);
  const mutation = useMutation({
    mutationFn: ({
      token: requestToken,
      input,
    }: {
      token: string;
      input: Parameters<typeof createAdminSamuraiProject>[1];
    }) => createAdminSamuraiProject(requestToken, input),
    onSuccess: async ({ project }) => {
      await queryClient.invalidateQueries({ queryKey: ["admin-samurai-workspace", token] });
      toast.success("Проект создан. Можно вести задачи и оплаты в его карточке.");
      onCreated(project.id);
    },
    onError: (error) =>
      toast.error(error instanceof Error ? error.message : "Не удалось создать проект."),
  });
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const totalKopecks = rublesToKopecks(total);
    if (!totalKopecks || BigInt(totalKopecks) <= 0n) {
      toast.error("Укажите положительную стоимость проекта.");
      return;
    }
    mutation.mutate({
      token,
      input: {
        clientId,
        title: title.trim(),
        totalKopecks,
        deadlineAt: fromDateInputValue(deadline),
        nextAction: nextAction.trim(),
        nextActionAt: fromDateTimeLocalValue(reminderAt),
        notes: notes.trim(),
        plannedMinutes: Number(plannedMinutes),
        initialTasks: template?.tasks ? [...template.tasks] : [],
      },
    });
  };
  const selectTemplate = (id: string) => {
    setTemplateId(id);
    const selected = projectTemplates.find((item) => item.id === id);
    if (selected) {
      setTitle((current) => (current.trim() ? current : selected.title));
      setNotes((current) => (current.trim() ? current : selected.notes));
      setPlannedMinutes((current) => (current === "0" ? String(selected.plannedMinutes) : current));
    }
  };

  return (
    <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
      <button
        type="button"
        aria-expanded={open}
        onClick={() => setOpen((current) => !current)}
        className="flex w-full items-center justify-between gap-3 text-left"
      >
        <span className="flex items-center gap-3">
          <span className="grid size-10 place-items-center rounded-xl bg-[#f3e5d4] text-[#a34438] dark:bg-[#392a25]">
            <CirclePlus size={19} aria-hidden="true" />
          </span>
          <span>
            <span className="block font-semibold">Новый проект</span>
            <span className="mt-0.5 block text-xs text-[#81766b]">
              Шаблон при желании добавит этапы в чек-лист
            </span>
          </span>
        </span>
        <span className="rounded-lg border border-[#d8c6ae] px-3 py-2 text-xs font-semibold text-[#6b4237] dark:border-[#51433a] dark:text-[#ecc2b8]">
          {open ? "Свернуть" : "Добавить"}
        </span>
      </button>
      {open &&
        (clients.length === 0 ? (
          <SamuraiWorkspaceEmptyState
            title="Сначала добавьте клиента"
            description="Проект привязывается к карточке клиента, чтобы контакты и история оставались рядом."
          />
        ) : (
          <form onSubmit={submit} className="mt-4 grid gap-3 sm:grid-cols-2">
            <label className="grid gap-1.5 text-sm font-medium sm:col-span-2">
              <span>Клиент&nbsp;*</span>
              <select
                required
                value={clientId}
                onChange={(event) => setClientId(event.target.value)}
                className={inputClass}
              >
                {clients.map((client) => (
                  <option key={client.id} value={client.id}>
                    {client.name} · {client.phone}
                  </option>
                ))}
              </select>
            </label>
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Шаблон</span>
              <select
                value={templateId}
                onChange={(event) => selectTemplate(event.target.value)}
                className={inputClass}
              >
                <option value="">Без шаблона</option>
                {projectTemplates.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.title}
                  </option>
                ))}
              </select>
            </label>
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Стоимость, ₽&nbsp;*</span>
              <input
                required
                type="number"
                min="0.01"
                step="0.01"
                inputMode="decimal"
                value={total}
                onChange={(event) => setTotal(event.target.value)}
                className={inputClass}
                placeholder="0,00"
              />
            </label>
            <label className="grid gap-1.5 text-sm font-medium sm:col-span-2">
              <span>Название проекта&nbsp;*</span>
              <input
                required
                maxLength={160}
                value={title}
                onChange={(event) => setTitle(event.target.value)}
                className={inputClass}
                placeholder="Например, сайт компании"
              />
            </label>
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Срок проекта</span>
              <input
                type="date"
                value={deadline}
                onChange={(event) => setDeadline(event.target.value)}
                className={inputClass}
              />
            </label>
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Плановое время, минут</span>
              <input
                type="number"
                min="0"
                max="525600"
                value={plannedMinutes}
                onChange={(event) => setPlannedMinutes(event.target.value)}
                className={inputClass}
              />
            </label>
            <label className="grid gap-1.5 text-sm font-medium sm:col-span-2">
              <span>Следующий шаг</span>
              <input
                maxLength={500}
                value={nextAction}
                onChange={(event) => setNextAction(event.target.value)}
                className={inputClass}
                placeholder="Например, согласовать структуру"
              />
            </label>
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Напомнить</span>
              <input
                type="datetime-local"
                value={reminderAt}
                onChange={(event) => setReminderAt(event.target.value)}
                className={inputClass}
              />
            </label>
            <label className="grid gap-1.5 text-sm font-medium sm:col-span-2">
              <span>Заметки и условия</span>
              <textarea
                maxLength={5000}
                rows={3}
                value={notes}
                onChange={(event) => setNotes(event.target.value)}
                className={inputClass}
                placeholder="Важные договорённости, результат и границы работ"
              />
            </label>
            {template && (
              <p className="text-xs text-[#81766b] sm:col-span-2">
                Шаблон добавит {template.tasks.length} задач в проект. Сам шаблон — заготовка, сроки
                и стоимость вы задаёте сами.
              </p>
            )}
            <button
              type="submit"
              disabled={mutation.isPending || !clientId}
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#a83c31] px-4 text-sm font-semibold text-white transition hover:bg-[#8f3028] disabled:opacity-50 sm:col-span-2"
            >
              {mutation.isPending ? "Создаём…" : "Создать проект"}
            </button>
          </form>
        ))}
    </SectionCard>
  );
};

const ProjectsPage = () => {
  const { user } = useAuth();
  const { query, token } = useSamuraiWorkspaceQuery();
  const navigate = useNavigate();
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("ALL");
  const isFullAdmin = isFullAdministrator(user);
  const projects = useMemo(() => query.data?.projects ?? [], [query.data?.projects]);
  const filteredProjects = useMemo(
    () =>
      projects
        .filter((project) => {
          const matchesStatus = status === "ALL" || project.status === status;
          const content =
            `${project.title} ${project.clientName ?? ""} ${project.nextAction} ${project.notes}`.toLocaleLowerCase(
              "ru",
            );
          return matchesStatus && content.includes(search.trim().toLocaleLowerCase("ru"));
        })
        .sort(
          (left, right) =>
            (left.deadlineAt ? Date.parse(left.deadlineAt) : Infinity) -
            (right.deadlineAt ? Date.parse(right.deadlineAt) : Infinity),
        ),
    [projects, search, status],
  );

  if (!isFullAdmin)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Проекты" action={<AdminBackLink />} />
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
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Проекты" action={<AdminBackLink />} />
        <SectionCard>
          <p className="text-sm text-[#71665a]">Загружаем проекты…</p>
        </SectionCard>
      </AppShell>
    );
  if (query.isError || !query.data || !token)
    return (
      <AppShell active="/admin">
        <PageTitle eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ" title="Проекты" action={<AdminBackLink />} />
        <SectionCard>
          <p role="alert" className="text-sm text-rose-700">
            Не удалось загрузить проекты. Проверьте соединение и попробуйте ещё раз.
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

  return (
    <AppShell active="/admin">
      <PageTitle
        eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ"
        title="Проекты"
        description="Статусы, сроки, этапы сметы и остаток по каждому проекту."
        action={<AdminBackLink />}
      />
      <div className="space-y-5">
        <SamuraiWorkspaceNavigation />
        <SamuraiWorkspaceBoundaryNote />
        <div className="space-y-4">
          <ProjectCreateForm
            clients={query.data.clients}
            token={token}
            onCreated={(projectId) =>
              void navigate({ to: "/admin/web-uchet/projects/$projectId", params: { projectId } })
            }
          />
          <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
            <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
              <div>
                <p className="text-xs font-bold tracking-[0.16em] text-[#a34438] uppercase">
                  Рабочий список
                </p>
                <h2 className="mt-1 text-lg font-semibold">Проекты · {projects.length}</h2>
              </div>
              <label className="flex min-h-10 min-w-56 items-center gap-2 rounded-xl border border-[#e4d8c7] bg-[#fffefa] px-3 dark:border-[#4b4037] dark:bg-[#191715]">
                <Search size={16} className="text-[#918476]" aria-hidden="true" />
                <input
                  aria-label="Поиск проекта"
                  value={search}
                  onChange={(event) => setSearch(event.target.value)}
                  className="w-full bg-transparent text-sm outline-none"
                  placeholder="Название, клиент, действие"
                />
              </label>
            </div>
            <div className="mb-4 flex flex-wrap gap-2">
              <select
                aria-label="Фильтр по статусу"
                value={status}
                onChange={(event) => setStatus(event.target.value)}
                className={`${inputClass} min-h-9 w-auto py-1`}
              >
                <option value="ALL">Все статусы</option>
                <option value="ACCEPTED">В работе</option>
                <option value="REVISION">На доработке</option>
                <option value="COMPLETED">Готово</option>
              </select>
              <span className="self-center text-xs text-[#81766b]">Порядок: ближайший срок</span>
            </div>
            {filteredProjects.length === 0 ? (
              <SamuraiWorkspaceEmptyState
                title={projects.length ? "Ничего не найдено" : "Проектов пока нет"}
                description={
                  projects.length
                    ? "Попробуйте другой запрос или фильтр."
                    : "Создайте первый проект — здесь появятся сроки, статус и остаток."
                }
              />
            ) : (
              <ul className="space-y-2">
                {filteredProjects.map((project) => {
                  const balance = getProjectBalanceKopecks(project);
                  return (
                    <li key={project.id}>
                      <Link
                        to="/admin/web-uchet/projects/$projectId"
                        params={{ projectId: project.id }}
                        className="block rounded-2xl border border-[#eee5d8] bg-[#fffefa] p-3.5 transition hover:border-[#c8887b] hover:shadow-sm dark:border-[#3c332d] dark:bg-[#191715] dark:hover:border-[#9c554c]"
                      >
                        <div className="flex flex-wrap items-start justify-between gap-3">
                          <div className="min-w-0">
                            <p className="truncate font-semibold text-[#352d26] dark:text-[#f2e9dc]">
                              {project.title}
                            </p>
                            <p className="mt-1 text-xs text-[#81766b]">
                              {project.clientName ?? "Клиент"} · срок{" "}
                              {formatSamuraiDate(project.deadlineAt)}
                            </p>
                          </div>
                          <span className="rounded-full bg-[#f3e9d9] px-2.5 py-1 text-xs font-semibold text-[#755528] dark:bg-[#3a3022] dark:text-[#e4c47d]">
                            {projectStatusLabels[project.status]}
                          </span>
                        </div>
                        <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-[#f0e8dc] pt-3 text-xs dark:border-[#342d27]">
                          <span>{estimateStageLabels[project.estimateStage]}</span>
                          <span className="font-semibold">
                            Остаток {formatSamuraiMoney(balance > 0n ? balance : 0n)}
                          </span>
                        </div>
                        <p className="mt-2 truncate text-xs text-[#81766b]">
                          {project.nextAction
                            ? `Следом: ${project.nextAction}`
                            : "Следующий шаг не назначен"}
                        </p>
                      </Link>
                    </li>
                  );
                })}
              </ul>
            )}
          </SectionCard>
        </div>
      </div>
    </AppShell>
  );
};

export const Route = createFileRoute("/admin/web-uchet/projects")({ component: ProjectsPage });
