import { Check, Clock3, ExternalLink, Link2, Plus, Timer, Trash2 } from "lucide-react";
import { type FormEvent, useEffect, useState } from "react";

import { SectionCard } from "@/components/app-shell";

import { formatSamuraiDateTime } from "@/features/admin/samurai-workspace-model";
import {
  createSamuraiRecordId,
  samuraiInputClassName,
} from "@/features/admin/samurai-workspace-ui";

import type { SamuraiWorkspaceProject, SamuraiWorkspaceProjectDetails } from "@/lib/api";

export const SamuraiProjectWorkPanel = ({
  project,
  saving,
  activeTimerElsewhere,
  onSave,
}: {
  project: SamuraiWorkspaceProject;
  saving: boolean;
  activeTimerElsewhere: boolean;
  onSave: (details: SamuraiWorkspaceProjectDetails) => void;
}) => {
  const [taskTitle, setTaskTitle] = useState("");
  const [now, setNow] = useState(() => Date.parse(project.updatedAt) || 0);
  const [linkTitle, setLinkTitle] = useState("");
  const [linkUrl, setLinkUrl] = useState("");
  const details = project.details;
  const activeTimer = details.timeEntries.find((entry) => !entry.endedAt);
  useEffect(() => {
    const interval = window.setInterval(() => setNow(Date.now()), 60_000);
    return () => window.clearInterval(interval);
  }, []);
  const trackedMinutes = details.timeEntries.reduce((sum, entry) => {
    const end = entry.endedAt ? Date.parse(entry.endedAt) : now;
    return sum + Math.max(0, Math.floor((end - Date.parse(entry.startedAt)) / 60_000));
  }, 0);
  const submitTask = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const title = taskTitle.trim();
    if (!title) return;
    onSave({
      ...details,
      tasks: [
        ...details.tasks,
        {
          id: createSamuraiRecordId(),
          title,
          completed: false,
          createdAt: new Date().toISOString(),
        },
      ],
    });
    setTaskTitle("");
  };
  const submitLink = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const title = linkTitle.trim();
    const url = linkUrl.trim();
    if (!title || !url) return;
    let normalized = url;
    try {
      normalized = new URL(/^https?:\/\//iu.test(url) ? url : `https://${url}`).toString();
    } catch {
      return;
    }
    onSave({
      ...details,
      links: [...details.links, { id: createSamuraiRecordId(), title, url: normalized }],
    });
    setLinkTitle("");
    setLinkUrl("");
  };
  const toggleTask = (taskId: string) =>
    onSave({
      ...details,
      tasks: details.tasks.map((task) =>
        task.id === taskId ? { ...task, completed: !task.completed } : task,
      ),
    });
  const startTimer = () => {
    if (activeTimer || activeTimerElsewhere) return;
    onSave({
      ...details,
      timeEntries: [
        ...details.timeEntries,
        {
          id: createSamuraiRecordId(),
          startedAt: new Date().toISOString(),
          endedAt: null,
          note: "",
        },
      ],
    });
  };
  const stopTimer = () =>
    activeTimer &&
    onSave({
      ...details,
      timeEntries: details.timeEntries.map((entry) =>
        entry.id === activeTimer.id ? { ...entry, endedAt: new Date().toISOString() } : entry,
      ),
    });
  const deleteLink = (linkId: string) => {
    if (window.confirm("Удалить эту ссылку из проекта?"))
      onSave({ ...details, links: details.links.filter((link) => link.id !== linkId) });
  };
  const deleteTask = (taskId: string) => {
    if (window.confirm("Удалить задачу из чек-листа?"))
      onSave({ ...details, tasks: details.tasks.filter((task) => task.id !== taskId) });
  };

  return (
    <div className="grid gap-4 xl:grid-cols-2">
      <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h3 className="font-semibold">Чек-лист работы</h3>
            <p className="mt-1 text-xs text-[#81766b]">
              {details.tasks.filter((task) => task.completed).length} из {details.tasks.length}{" "}
              выполнено
            </p>
          </div>
          <span className="rounded-full bg-[#f3e9d9] px-3 py-1 text-xs font-semibold text-[#755528] dark:bg-[#3a3022] dark:text-[#e4c47d]">
            {details.tasks.length
              ? Math.round(
                  (details.tasks.filter((task) => task.completed).length / details.tasks.length) *
                    100,
                )
              : 0}
            %
          </span>
        </div>
        <form onSubmit={submitTask} className="mt-4 flex gap-2">
          <input
            aria-label="Новая задача"
            maxLength={240}
            value={taskTitle}
            onChange={(event) => setTaskTitle(event.target.value)}
            className={samuraiInputClassName}
            placeholder="Добавить этап или задачу"
          />
          <button
            disabled={saving || !taskTitle.trim()}
            className="grid size-11 shrink-0 place-items-center rounded-xl bg-[#a83c31] text-white disabled:opacity-50"
            aria-label="Добавить задачу"
          >
            <Plus size={18} aria-hidden="true" />
          </button>
        </form>
        {details.tasks.length ? (
          <ul className="mt-3 divide-y divide-[#eee5d8] dark:divide-[#3c332d]">
            {details.tasks.map((task) => (
              <li key={task.id} className="flex items-center gap-3 py-2.5">
                <button
                  type="button"
                  onClick={() => toggleTask(task.id)}
                  disabled={saving}
                  aria-label={
                    task.completed ? "Вернуть задачу в работу" : "Отметить задачу выполненной"
                  }
                  className={`grid size-6 shrink-0 place-items-center rounded-md border ${task.completed ? "border-[#a83c31] bg-[#a83c31] text-white" : "border-[#cbbba6] text-transparent hover:border-[#a83c31]"}`}
                >
                  <Check size={14} aria-hidden="true" />
                </button>
                <span
                  className={`min-w-0 flex-1 text-sm ${task.completed ? "text-[#8d8276] line-through" : ""}`}
                >
                  {task.title}
                </span>
                <button
                  type="button"
                  onClick={() => deleteTask(task.id)}
                  disabled={saving}
                  aria-label={`Удалить задачу «${task.title}»`}
                  className="grid size-8 place-items-center rounded-lg text-[#8b7c6e] hover:bg-[#f5e8e3] hover:text-[#9f372d]"
                >
                  <Trash2 size={15} aria-hidden="true" />
                </button>
              </li>
            ))}
          </ul>
        ) : (
          <p className="mt-4 text-sm text-[#81766b]">
            Пока пусто. Выберите шаблон при создании или добавьте задачи вручную.
          </p>
        )}
      </SectionCard>

      <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
        <div className="flex items-start justify-between gap-3">
          <div>
            <h3 className="font-semibold">Учёт времени</h3>
            <p className="mt-1 text-xs text-[#81766b]">
              План {Math.floor(project.plannedMinutes / 60)} ч {project.plannedMinutes % 60} мин ·
              факт {Math.floor(trackedMinutes / 60)} ч {trackedMinutes % 60} мин
            </p>
          </div>
          <span className="grid size-10 place-items-center rounded-xl bg-[#f4ead6] text-[#8e5d1c] dark:bg-[#3a3022] dark:text-[#e4c47d]">
            <Clock3 size={18} aria-hidden="true" />
          </span>
        </div>
        <div className="mt-4 rounded-2xl bg-[#f7f0e5] p-4 dark:bg-[#2b2621]">
          <div className="flex items-center justify-between gap-3">
            <div>
              <p className="text-xs font-bold tracking-[0.12em] text-[#83776a] uppercase">
                {activeTimer ? "Таймер идёт" : "Таймер остановлен"}
              </p>
              <p className="mt-1 font-semibold">
                {activeTimer
                  ? `С ${formatSamuraiDateTime(activeTimer.startedAt)}`
                  : activeTimerElsewhere
                    ? "Учёт времени идёт в другом проекте"
                    : "Готов к следующей сессии"}
              </p>
            </div>
            <Timer
              size={21}
              className={activeTimer ? "animate-pulse text-[#a83c31]" : "text-[#8e5d1c]"}
              aria-hidden="true"
            />
          </div>
          {activeTimerElsewhere && !activeTimer && (
            <p className="mt-3 text-xs text-[#8d5d23]">
              Сначала остановите таймер в другом проекте — одновременно учитывается одна рабочая
              сессия.
            </p>
          )}
          <button
            type="button"
            disabled={saving || (!activeTimer && activeTimerElsewhere)}
            onClick={activeTimer ? stopTimer : startTimer}
            className={`mt-4 min-h-11 w-full rounded-xl px-4 text-sm font-semibold ${activeTimer ? "border border-[#d8c6ae] text-[#6b4237] hover:bg-white/60 dark:border-[#51433a] dark:text-[#ecc2b8]" : "bg-[#a83c31] text-white hover:bg-[#8f3028]"}`}
          >
            {saving ? "Сохраняем…" : activeTimer ? "Остановить таймер" : "Начать работу"}
          </button>
        </div>
        <p className="mt-3 text-xs leading-5 text-[#81766b]">
          Учёт времени хранится только в веб-версии. Это фактическая длительность записанных сессий,
          не расчёт прибыли.
        </p>
      </SectionCard>

      <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 xl:col-span-2 dark:border-[#42372f] dark:bg-[#211e1b]">
        <div className="mb-3 flex items-center gap-2">
          <Link2 size={17} className="text-[#a34438]" aria-hidden="true" />
          <div>
            <h3 className="font-semibold">Рабочие ссылки</h3>
            <p className="text-xs text-[#81766b]">
              Макет, тестовая среда, панель управления — без проверки доступности сайта.
            </p>
          </div>
        </div>
        <form onSubmit={submitLink} className="grid gap-2 sm:grid-cols-[0.7fr_1.3fr_auto]">
          <input
            aria-label="Название ссылки"
            required
            maxLength={120}
            value={linkTitle}
            onChange={(event) => setLinkTitle(event.target.value)}
            className={samuraiInputClassName}
            placeholder="Например, макет"
          />
          <input
            aria-label="Адрес ссылки"
            required
            maxLength={1000}
            type="url"
            inputMode="url"
            value={linkUrl}
            onChange={(event) => setLinkUrl(event.target.value)}
            className={samuraiInputClassName}
            placeholder="https://example.ru"
          />
          <button
            type="submit"
            disabled={saving}
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl border border-[#d8c6ae] px-4 text-sm font-semibold text-[#6b4237] hover:bg-[#f8efe2] disabled:opacity-50"
          >
            <Plus size={16} aria-hidden="true" />
            Добавить
          </button>
        </form>
        {details.links.length ? (
          <ul className="mt-3 grid gap-2 md:grid-cols-2">
            {details.links.map((link) => (
              <li
                key={link.id}
                className="flex items-center justify-between gap-3 rounded-xl border border-[#eee5d8] px-3 py-2 dark:border-[#3c332d]"
              >
                <a
                  href={link.url}
                  target="_blank"
                  rel="noreferrer"
                  className="flex min-w-0 items-center gap-2 text-sm font-medium text-[#8c3f35] hover:underline"
                >
                  <ExternalLink size={15} aria-hidden="true" />
                  <span className="truncate">{link.title}</span>
                </a>
                <button
                  type="button"
                  onClick={() => deleteLink(link.id)}
                  disabled={saving}
                  aria-label={`Удалить ссылку «${link.title}»`}
                  className="grid size-8 place-items-center rounded-lg text-[#8b7c6e] hover:bg-[#f5e8e3] hover:text-[#9f372d]"
                >
                  <Trash2 size={15} aria-hidden="true" />
                </button>
              </li>
            ))}
          </ul>
        ) : (
          <p className="mt-3 text-sm text-[#81766b]">
            Добавьте адреса, чтобы держать материалы проекта под рукой.
          </p>
        )}
      </SectionCard>
      <div className="rounded-xl border border-dashed border-[#ded1be] px-4 py-3 text-sm text-[#81766b] xl:col-span-2 dark:border-[#4a4038]">
        Фото и документы проекта пока остаются в Android-приложении; эта веб-версия их не загружает
        и не хранит.
      </div>
    </div>
  );
};
