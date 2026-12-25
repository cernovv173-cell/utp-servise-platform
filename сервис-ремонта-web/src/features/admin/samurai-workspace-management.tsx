import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { BriefcaseBusiness, CircleUserRound, ListTodo, Plus, UserRoundPlus } from "lucide-react";
import { type FormEvent, useState } from "react";
import { toast } from "sonner";

import { SectionCard } from "@/components/app-shell";

import { useAuth } from "@/features/auth/auth-context";

import {
  createAdminSamuraiClient,
  createAdminSamuraiProject,
  getAdminSamuraiWorkspace,
  updateAdminSamuraiProjectPlan,
} from "@/lib/api";

import { getSamuraiProjectsWithoutNextAction } from "./samurai-workspace-focus";

const statusLabels = {
  ACCEPTED: "В работе",
  REVISION: "На доработке",
  COMPLETED: "Готово",
} as const;

const rublesToKopecks = (value: string) => {
  const normalized = value.trim().replace(",", ".");
  if (!/^\d+(?:\.\d{1,2})?$/u.test(normalized)) return null;
  const [rubles = "0", coins = ""] = normalized.split(".");
  const amount = BigInt(rubles) * 100n + BigInt(coins.padEnd(2, "0"));
  return amount > 0n && amount.toString().length <= 16 ? amount.toString() : null;
};

const formatMoney = (kopecks: string) =>
  new Intl.NumberFormat("ru-RU", {
    style: "currency",
    currency: "RUB",
    maximumFractionDigits: 2,
  }).format(Number(kopecks) / 100);

const formatDate = (value: string) => new Date(value).toLocaleDateString("ru-RU");
const formatDateTime = (value: string) =>
  new Date(value).toLocaleString("ru-RU", { dateStyle: "short", timeStyle: "short" });
const toDateTimeLocalValue = (value: string | null) => {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return new Date(date.getTime() - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
};
const fieldClassName =
  "min-h-10 w-full rounded-xl border border-slate-200 bg-white px-3 py-2 text-sm outline-none transition focus:border-blue-400 focus:ring-2 focus:ring-blue-100 dark:border-slate-700 dark:bg-slate-950 dark:focus:border-blue-700 dark:focus:ring-blue-950";

export const SamuraiWorkspaceManagement = () => {
  const { token } = useAuth();
  const queryClient = useQueryClient();
  const queryKey = ["admin-samurai-workspace", token];
  const query = useQuery({
    queryKey,
    queryFn: ({ signal }) => getAdminSamuraiWorkspace(token!, signal),
    enabled: Boolean(token),
  });
  const [clientName, setClientName] = useState("");
  const [clientPhone, setClientPhone] = useState("");
  const [clientWebsite, setClientWebsite] = useState("");
  const [clientAddress, setClientAddress] = useState("");
  const [selectedClientId, setSelectedClientId] = useState("");
  const [projectTitle, setProjectTitle] = useState("");
  const [projectTotal, setProjectTotal] = useState("");
  const [projectDeadline, setProjectDeadline] = useState("");
  const [projectNextAction, setProjectNextAction] = useState("");
  const [projectReminderAt, setProjectReminderAt] = useState("");
  const [editingProjectId, setEditingProjectId] = useState<string | null>(null);
  const [planNextAction, setPlanNextAction] = useState("");
  const [planReminderAt, setPlanReminderAt] = useState("");
  const clients = query.data?.clients ?? [];
  const projects = query.data?.projects ?? [];
  const projectsWithoutNextAction = getSamuraiProjectsWithoutNextAction(projects);
  const missingPlanCount = projects.filter(
    (project) => project.status !== "COMPLETED" && !project.nextAction.trim(),
  ).length;
  const projectNeedingPlan = projects.find((project) => project.id === editingProjectId);
  const selectedProjectClientId = clients.some((client) => client.id === selectedClientId)
    ? selectedClientId
    : (clients[0]?.id ?? "");

  const refresh = async () => queryClient.invalidateQueries({ queryKey });

  const createClient = useMutation({
    mutationFn: (input: { name: string; phone: string; website: string; address: string }) =>
      createAdminSamuraiClient(token!, input),
    onSuccess: async ({ client }) => {
      setClientName("");
      setClientPhone("");
      setClientWebsite("");
      setClientAddress("");
      setSelectedClientId(client.id);
      toast.success("Информация о клиенте сохранена.");
      await refresh();
    },
    onError: (failure) =>
      toast.error(failure instanceof Error ? failure.message : "Не удалось сохранить клиента."),
  });

  const createProject = useMutation({
    mutationFn: (input: {
      clientId: string;
      title: string;
      totalKopecks: string;
      deadlineAt?: string;
      nextAction: string;
      nextActionAt: string | null;
    }) => createAdminSamuraiProject(token!, input),
    onSuccess: async () => {
      setProjectTitle("");
      setProjectTotal("");
      setProjectDeadline("");
      setProjectNextAction("");
      setProjectReminderAt("");
      toast.success("Новый проект создан.");
      await refresh();
    },
    onError: (failure) =>
      toast.error(failure instanceof Error ? failure.message : "Не удалось создать проект."),
  });

  const updateProjectPlan = useMutation({
    mutationFn: ({
      projectId,
      ...input
    }: {
      projectId: string;
      expectedRevision: number;
      nextAction: string;
      nextActionAt: string | null;
    }) => updateAdminSamuraiProjectPlan(token!, projectId, input),
    onSuccess: async () => {
      setEditingProjectId(null);
      toast.success("План проекта сохранён.");
      await refresh();
    },
    onError: async (failure) => {
      toast.error(
        failure instanceof Error ? failure.message : "Не удалось сохранить план проекта.",
      );
      await refresh();
    },
  });

  const submitClient = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const website = clientWebsite.trim();
    createClient.mutate({
      name: clientName.trim(),
      phone: clientPhone.trim(),
      website: website && !/^https?:\/\//iu.test(website) ? `https://${website}` : website,
      address: clientAddress.trim(),
    });
  };

  const submitProject = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const totalKopecks = rublesToKopecks(projectTotal);
    if (!totalKopecks) {
      toast.error("Укажите положительную стоимость в рублях, до двух знаков после запятой.");
      return;
    }
    createProject.mutate({
      clientId: selectedProjectClientId,
      title: projectTitle.trim(),
      totalKopecks,
      nextAction: projectNextAction.trim(),
      nextActionAt: projectReminderAt ? new Date(projectReminderAt).toISOString() : null,
      ...(projectDeadline
        ? { deadlineAt: new Date(`${projectDeadline}T00:00:00.000Z`).toISOString() }
        : {}),
    });
  };

  const togglePlanEditor = (project: (typeof projects)[number]) => {
    if (editingProjectId === project.id) {
      setEditingProjectId(null);
      return;
    }
    setEditingProjectId(project.id);
    setPlanNextAction(project.nextAction);
    setPlanReminderAt(toDateTimeLocalValue(project.nextActionAt));
  };

  const submitPlan = (event: FormEvent<HTMLFormElement>, project: (typeof projects)[number]) => {
    event.preventDefault();
    const nextAction = planNextAction.trim();
    updateProjectPlan.mutate({
      projectId: project.id,
      expectedRevision: project.revision,
      nextAction,
      nextActionAt: planReminderAt ? new Date(planReminderAt).toISOString() : null,
    });
  };

  return (
    <div className="space-y-4">
      <SectionCard className="p-4 sm:p-5">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <p className="text-sm text-slate-500 dark:text-slate-400">
              Только краткая карточка клиента и создание проекта — без оплаты, файлов и лишних
              разделов.
            </p>
          </div>
          <div className="flex gap-2">
            <div className="rounded-xl bg-slate-100 px-3 py-2 dark:bg-slate-800">
              <span className="text-lg font-bold">{query.isLoading ? "—" : clients.length}</span>
              <span className="ml-2 text-xs text-slate-500">клиентов</span>
            </div>
            <div className="rounded-xl bg-slate-100 px-3 py-2 dark:bg-slate-800">
              <span className="text-lg font-bold">{query.isLoading ? "—" : projects.length}</span>
              <span className="ml-2 text-xs text-slate-500">проектов</span>
            </div>
          </div>
        </div>
      </SectionCard>

      {query.isError && (
        <SectionCard>
          <p role="alert" className="text-sm text-rose-600">
            Не удалось загрузить список клиентов и проектов. Проверьте подключение и попробуйте ещё
            раз.
          </p>
          <button
            type="button"
            onClick={() => void query.refetch()}
            className="mt-3 min-h-10 rounded-lg border border-slate-200 px-4 text-sm font-semibold hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
          >
            Загрузить ещё раз
          </button>
        </SectionCard>
      )}

      {!query.isLoading && !query.isError && missingPlanCount > 0 && (
        <SectionCard className="p-4 sm:p-5">
          <div className="mb-3 flex items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <ListTodo
                size={18}
                className="text-amber-700 dark:text-amber-300"
                aria-hidden="true"
              />
              <h2 className="text-sm font-semibold">Фокус проектов</h2>
            </div>
            <span className="rounded-full bg-amber-50 px-2.5 py-1 text-xs font-semibold text-amber-800 dark:bg-amber-950/50 dark:text-amber-200">
              Без шага · {missingPlanCount}
            </span>
          </div>
          <ul className="grid gap-2 sm:grid-cols-2">
            {projectsWithoutNextAction.map((project) => (
              <li
                key={project.id}
                className="flex min-w-0 items-center justify-between gap-3 rounded-xl border border-slate-100 px-3 py-2.5 dark:border-slate-800"
              >
                <div className="min-w-0">
                  <p className="truncate text-sm font-semibold">{project.title}</p>
                  <p className="truncate text-xs text-slate-500">{project.clientName}</p>
                  <p className="mt-1 text-xs text-slate-500">
                    {project.deadlineAt
                      ? `Срок · ${formatDate(project.deadlineAt)}`
                      : "Срок не задан"}
                  </p>
                  {project.nextActionAt && (
                    <p className="mt-1 text-xs text-slate-500">
                      Напоминание · {formatDateTime(project.nextActionAt)}
                    </p>
                  )}
                </div>
                <button
                  type="button"
                  aria-expanded={editingProjectId === project.id}
                  onClick={() => togglePlanEditor(project)}
                  className="min-h-9 shrink-0 rounded-lg bg-amber-100 px-3 text-xs font-semibold text-amber-950 hover:bg-amber-200 dark:bg-amber-900/60 dark:text-amber-100 dark:hover:bg-amber-900"
                >
                  {editingProjectId === project.id ? "Закрыть" : "Задать шаг"}
                </button>
              </li>
            ))}
          </ul>
          {missingPlanCount > projectsWithoutNextAction.length && (
            <p className="mt-2 text-xs text-slate-500">
              Показаны ближайшие {projectsWithoutNextAction.length} по сроку.
            </p>
          )}
        </SectionCard>
      )}

      {projectNeedingPlan && (
        <SectionCard className="p-4 sm:p-5">
          <div className="mb-3">
            <h2 className="text-sm font-semibold">План проекта</h2>
            <p className="mt-1 truncate text-xs text-slate-500">
              {projectNeedingPlan.title} · {projectNeedingPlan.clientName}
            </p>
          </div>
          <form
            onSubmit={(event) => submitPlan(event, projectNeedingPlan)}
            className="grid gap-3 sm:grid-cols-2"
          >
            <label className="grid gap-1.5 text-sm font-medium sm:col-span-2">
              <span>Следующий шаг</span>
              <input
                maxLength={500}
                value={planNextAction}
                onChange={(event) => setPlanNextAction(event.target.value)}
                className={fieldClassName}
                placeholder="Например, отправить макет"
              />
            </label>
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Напомнить</span>
              <input
                type="datetime-local"
                value={planReminderAt}
                onChange={(event) => setPlanReminderAt(event.target.value)}
                className={fieldClassName}
              />
            </label>
            <div className="flex items-end gap-2">
              <button
                type="submit"
                disabled={updateProjectPlan.isPending}
                className="min-h-10 rounded-xl bg-blue-700 px-4 text-sm font-semibold text-white hover:bg-blue-800 disabled:opacity-50 dark:bg-blue-600 dark:hover:bg-blue-500"
              >
                {updateProjectPlan.isPending ? "Сохраняем…" : "Сохранить план"}
              </button>
              <button
                type="button"
                onClick={() => setEditingProjectId(null)}
                className="min-h-10 rounded-xl border border-slate-200 px-4 text-sm font-semibold hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
              >
                Отмена
              </button>
            </div>
          </form>
        </SectionCard>
      )}

      <div className="grid gap-4 lg:grid-cols-2">
        <SectionCard className="p-4 sm:p-5">
          <div className="mb-4 flex items-center gap-3">
            <span className="grid size-9 place-items-center rounded-xl bg-emerald-50 text-emerald-700 dark:bg-emerald-950/50 dark:text-emerald-300">
              <UserRoundPlus size={18} aria-hidden="true" />
            </span>
            <div>
              <h2 className="font-semibold">Информация о клиенте</h2>
              <p className="text-xs text-slate-500">Контактные данные для личных проектов</p>
            </div>
          </div>
          <form onSubmit={submitClient} className="grid gap-3">
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Имя или название клиента&nbsp;*</span>
              <input
                required
                maxLength={120}
                value={clientName}
                onChange={(event) => setClientName(event.target.value)}
                className={fieldClassName}
                autoComplete="name"
              />
            </label>
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Телефон&nbsp;*</span>
              <input
                required
                maxLength={32}
                value={clientPhone}
                onChange={(event) => setClientPhone(event.target.value)}
                className={fieldClassName}
                type="tel"
                autoComplete="tel"
              />
            </label>
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Сайт или домен</span>
              <input
                maxLength={255}
                value={clientWebsite}
                onChange={(event) => setClientWebsite(event.target.value)}
                className={fieldClassName}
                placeholder="example.ru"
                inputMode="url"
              />
            </label>
            <label className="grid gap-1.5 text-sm font-medium">
              <span>Адрес или короткая заметка</span>
              <input
                maxLength={500}
                value={clientAddress}
                onChange={(event) => setClientAddress(event.target.value)}
                className={fieldClassName}
                placeholder="Город, офис или удобный контакт"
              />
            </label>
            <button
              type="submit"
              disabled={createClient.isPending}
              className="mt-1 inline-flex min-h-10 items-center justify-center gap-2 rounded-xl bg-emerald-700 px-4 text-sm font-semibold text-white hover:bg-emerald-800 disabled:opacity-50 dark:bg-emerald-600 dark:hover:bg-emerald-500"
            >
              <Plus size={16} aria-hidden="true" />
              {createClient.isPending ? "Сохраняем…" : "Сохранить клиента"}
            </button>
          </form>
        </SectionCard>

        <SectionCard className="p-4 sm:p-5">
          <div className="mb-4 flex items-center gap-3">
            <span className="grid size-9 place-items-center rounded-xl bg-blue-50 text-blue-700 dark:bg-blue-950/50 dark:text-blue-300">
              <BriefcaseBusiness size={18} aria-hidden="true" />
            </span>
            <div>
              <h2 className="font-semibold">Новый проект</h2>
              <p className="text-xs text-slate-500">Клиент, стоимость и при необходимости срок</p>
            </div>
          </div>
          {clients.length === 0 ? (
            <div className="rounded-xl border border-dashed border-slate-300 p-4 text-sm text-slate-500 dark:border-slate-700">
              Сначала сохраните карточку клиента — после этого можно создать для него проект.
            </div>
          ) : (
            <form onSubmit={submitProject} className="grid gap-3">
              <label className="grid gap-1.5 text-sm font-medium">
                <span>Клиент&nbsp;*</span>
                <select
                  required
                  value={selectedProjectClientId}
                  onChange={(event) => setSelectedClientId(event.target.value)}
                  className={fieldClassName}
                >
                  {clients.map((client) => (
                    <option key={client.id} value={client.id}>
                      {client.name} · {client.phone}
                    </option>
                  ))}
                </select>
              </label>
              <label className="grid gap-1.5 text-sm font-medium">
                <span>Название проекта&nbsp;*</span>
                <input
                  required
                  maxLength={160}
                  value={projectTitle}
                  onChange={(event) => setProjectTitle(event.target.value)}
                  className={fieldClassName}
                  placeholder="Например, сайт компании"
                />
              </label>
              <label className="grid gap-1.5 text-sm font-medium">
                <span>Стоимость, ₽&nbsp;*</span>
                <input
                  required
                  min="0.01"
                  step="0.01"
                  value={projectTotal}
                  onChange={(event) => setProjectTotal(event.target.value)}
                  className={fieldClassName}
                  type="number"
                  inputMode="decimal"
                  placeholder="0,00"
                />
              </label>
              <label className="grid gap-1.5 text-sm font-medium">
                <span>Срок проекта</span>
                <input
                  type="date"
                  value={projectDeadline}
                  onChange={(event) => setProjectDeadline(event.target.value)}
                  className={fieldClassName}
                />
              </label>
              <label className="grid gap-1.5 text-sm font-medium">
                <span>Следующий шаг</span>
                <input
                  maxLength={500}
                  value={projectNextAction}
                  onChange={(event) => setProjectNextAction(event.target.value)}
                  className={fieldClassName}
                  placeholder="Например, подготовить макет"
                />
              </label>
              <label className="grid gap-1.5 text-sm font-medium">
                <span>Напомнить</span>
                <input
                  type="datetime-local"
                  value={projectReminderAt}
                  onChange={(event) => setProjectReminderAt(event.target.value)}
                  className={fieldClassName}
                />
              </label>
              <button
                type="submit"
                disabled={createProject.isPending || !selectedProjectClientId}
                className="mt-1 inline-flex min-h-10 items-center justify-center gap-2 rounded-xl bg-blue-700 px-4 text-sm font-semibold text-white hover:bg-blue-800 disabled:opacity-50 dark:bg-blue-600 dark:hover:bg-blue-500"
              >
                <Plus size={16} aria-hidden="true" />
                {createProject.isPending ? "Создаём…" : "Создать проект"}
              </button>
            </form>
          )}
        </SectionCard>
      </div>

      {!query.isLoading && !query.isError && projects.length > 0 && (
        <SectionCard className="p-4 sm:p-5">
          <div className="mb-3 flex items-center gap-2">
            <CircleUserRound size={17} className="text-slate-500" aria-hidden="true" />
            <h2 className="text-sm font-semibold">Последние проекты</h2>
          </div>
          <ul className="grid gap-2 sm:grid-cols-2 xl:grid-cols-3">
            {projects.slice(0, 6).map((project) => (
              <li
                key={project.id}
                className="min-w-0 rounded-xl border border-slate-100 px-3 py-2.5 dark:border-slate-800"
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <p className="truncate text-sm font-semibold">{project.title}</p>
                    <p className="truncate text-xs text-slate-500">{project.clientName}</p>
                  </div>
                  <span className="shrink-0 text-xs text-slate-500">
                    {statusLabels[project.status]}
                  </span>
                </div>
                <p className="mt-1 text-xs font-medium text-slate-700 dark:text-slate-300">
                  {formatMoney(project.totalKopecks)} · срок{" "}
                  {project.deadlineAt ? formatDate(project.deadlineAt) : "не задан"}
                </p>
                {project.nextAction.trim() && (
                  <p className="mt-1 line-clamp-2 text-xs text-slate-600 dark:text-slate-300">
                    Далее · {project.nextAction}
                    {project.nextActionAt ? ` · ${formatDateTime(project.nextActionAt)}` : ""}
                  </p>
                )}
                <button
                  type="button"
                  aria-expanded={editingProjectId === project.id}
                  onClick={() => togglePlanEditor(project)}
                  className="mt-2 min-h-8 rounded-lg border border-slate-200 px-2.5 text-xs font-semibold hover:bg-slate-50 dark:border-slate-700 dark:hover:bg-slate-800"
                >
                  {editingProjectId === project.id
                    ? "Закрыть план"
                    : project.nextAction.trim()
                      ? "Изменить план"
                      : "Задать шаг"}
                </button>
              </li>
            ))}
          </ul>
        </SectionCard>
      )}
    </div>
  );
};
