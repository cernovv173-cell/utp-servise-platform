import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { BellRing, Check, Clock3, Plus, Trash2, Volume2 } from "lucide-react";
import { type FormEvent, useEffect, useRef, useState } from "react";
import { toast } from "sonner";

import { SectionCard } from "@/components/app-shell";

import {
  formatSamuraiDateTime,
  fromDateTimeLocalValue,
  toDateTimeLocalValue,
} from "@/features/admin/samurai-workspace-model";
import { samuraiInputClassName } from "@/features/admin/samurai-workspace-ui";

import {
  type SamuraiWorkspaceReminder,
  type SamuraiWorkspaceReminderRepeatRule,
  createAdminSamuraiReminder,
  deleteAdminSamuraiReminder,
  getAdminSamuraiReminders,
  updateAdminSamuraiReminder,
} from "@/lib/api";

import {
  nextSamuraiReminderOccurrence,
  reminderRepeatLabels,
} from "./samurai-workspace-reminder-model";
import { isSamuraiQuietHoursNow, playSamuraiSoftChime } from "./samurai-workspace-sounds";

const STORAGE_PREFIX = "samurai-workspace-reminders-v1";
const SOUND_KEY = `${STORAGE_PREFIX}:sound`;
const COMPLETION_SOUND_KEY = `${STORAGE_PREFIX}:completion-sound`;
const QUIET_HOURS_KEY = `${STORAGE_PREFIX}:quiet-hours`;
const NOTIFIED_KEY_PREFIX = `${STORAGE_PREFIX}:notified:`;
const REPEAT_RULES: SamuraiWorkspaceReminderRepeatRule[] = ["NONE", "DAILY", "WEEKLY", "MONTHLY"];
const EMPTY_REMINDERS: SamuraiWorkspaceReminder[] = [];

const readStoredBoolean = (key: string, fallback: boolean) => {
  try {
    const saved = window.localStorage.getItem(key);
    return saved === null ? fallback : saved === "true";
  } catch {
    return fallback;
  }
};

const saveStoredBoolean = (key: string, value: boolean) => {
  try {
    window.localStorage.setItem(key, String(value));
  } catch {
    // The reminder still works in this tab when browser storage is unavailable.
  }
};

const canUseBrowserNotifications = () =>
  typeof window !== "undefined" && window.isSecureContext && "Notification" in window;

export const SamuraiWorkspaceReminders = ({ token }: { token: string | null }) => {
  const queryClient = useQueryClient();
  const queryKey = ["admin-samurai-workspace-reminders", token] as const;
  const remindersQuery = useQuery({
    queryKey,
    queryFn: ({ signal }) => {
      if (!token) throw new Error("Не удалось определить сеанс администратора.");
      return getAdminSamuraiReminders(token, signal);
    },
    enabled: Boolean(token),
    refetchInterval: 30_000,
    refetchIntervalInBackground: false,
  });
  const reminders = remindersQuery.data?.reminders ?? EMPTY_REMINDERS;
  const [composerOpen, setComposerOpen] = useState(false);
  const [title, setTitle] = useState("");
  const [dueAt, setDueAt] = useState(() =>
    toDateTimeLocalValue(new Date(Date.now() + 60 * 60_000).toISOString()),
  );
  const [repeatRule, setRepeatRule] = useState<SamuraiWorkspaceReminderRepeatRule>("NONE");
  const [soundEnabled, setSoundEnabled] = useState(() => readStoredBoolean(SOUND_KEY, true));
  const [completionSoundEnabled, setCompletionSoundEnabled] = useState(() =>
    readStoredBoolean(COMPLETION_SOUND_KEY, true),
  );
  const [quietHoursEnabled, setQuietHoursEnabled] = useState(() =>
    readStoredBoolean(QUIET_HOURS_KEY, true),
  );
  const [notificationPermission, setNotificationPermission] = useState(() =>
    canUseBrowserNotifications() ? Notification.permission : "unsupported",
  );
  const [clock, setClock] = useState<number | null>(null);
  const notifiedInTab = useRef(new Set<string>());

  useEffect(() => {
    const updateClock = () => setClock(Date.now());
    updateClock();
    const interval = window.setInterval(updateClock, 15_000);
    return () => window.clearInterval(interval);
  }, []);
  useEffect(() => saveStoredBoolean(SOUND_KEY, soundEnabled), [soundEnabled]);
  useEffect(
    () => saveStoredBoolean(COMPLETION_SOUND_KEY, completionSoundEnabled),
    [completionSoundEnabled],
  );
  useEffect(() => saveStoredBoolean(QUIET_HOURS_KEY, quietHoursEnabled), [quietHoursEnabled]);

  useEffect(() => {
    reminders.forEach((reminder) => {
      if (clock === null || Date.parse(reminder.dueAt) > clock) return;
      const storageKey = `${NOTIFIED_KEY_PREFIX}${reminder.id}`;
      const dueKey = `${reminder.id}:${reminder.dueAt}`;
      if (notifiedInTab.current.has(dueKey)) return;
      try {
        if (window.localStorage.getItem(storageKey) === reminder.dueAt) {
          notifiedInTab.current.add(dueKey);
          return;
        }
        window.localStorage.setItem(storageKey, reminder.dueAt);
      } catch {
        // Keep an in-memory guard so a restricted storage mode does not repeat the alert.
      }
      notifiedInTab.current.add(dueKey);
      toast.info(`Пора: ${reminder.title}`, {
        description: `Срок ${formatSamuraiDateTime(reminder.dueAt)}`,
      });
      if (soundEnabled && !(quietHoursEnabled && isSamuraiQuietHoursNow())) playSamuraiSoftChime();
      if (canUseBrowserNotifications() && Notification.permission === "granted") {
        try {
          const notification = new Notification(reminder.title, {
            body: `Напоминание · ${formatSamuraiDateTime(reminder.dueAt)}`,
          });
          notification.onclick = () => {
            window.focus();
            notification.close();
          };
        } catch {
          // The in-page alert remains available if the operating system rejects this notification.
        }
      }
    });
  }, [clock, quietHoursEnabled, reminders, soundEnabled]);

  const refreshReminders = () => queryClient.invalidateQueries({ queryKey });
  const createMutation = useMutation({
    mutationFn: async (input: {
      title: string;
      dueAt: string;
      repeatRule: SamuraiWorkspaceReminderRepeatRule;
    }) => {
      if (!token) throw new Error("Не удалось определить сеанс администратора.");
      return createAdminSamuraiReminder(token, input);
    },
    onSuccess: async () => {
      await refreshReminders();
      setTitle("");
      setDueAt(toDateTimeLocalValue(new Date(Date.now() + 60 * 60_000).toISOString()));
      setRepeatRule("NONE");
      setComposerOpen(false);
      toast.success("Напоминание сохранено.");
    },
    onError: (error) =>
      toast.error(error instanceof Error ? error.message : "Не удалось сохранить напоминание."),
  });
  const actionMutation = useMutation({
    mutationFn: async (input: {
      reminder: SamuraiWorkspaceReminder;
      action: "done" | "snooze";
    }) => {
      if (!token) throw new Error("Не удалось определить сеанс администратора.");
      return updateAdminSamuraiReminder(
        token,
        input.reminder.id,
        input.action === "snooze"
          ? { action: "snooze" }
          : {
              action: "done",
              nextDueAt: nextSamuraiReminderOccurrence(
                input.reminder.repeatAnchorAt,
                input.reminder.repeatRule,
                Math.max(Date.now(), Date.parse(input.reminder.dueAt)),
              ),
            },
      );
    },
    onSuccess: async (_result, input) => {
      await refreshReminders();
      if (input.action === "done") {
        if (completionSoundEnabled && !(quietHoursEnabled && isSamuraiQuietHoursNow()))
          playSamuraiSoftChime();
        toast.success(
          input.reminder.repeatRule === "NONE"
            ? "Дело выполнено."
            : "Готово — следующее напоминание запланировано.",
        );
      } else {
        toast.success("Напоминание отложено на 10 минут.");
      }
    },
    onError: (error) =>
      toast.error(error instanceof Error ? error.message : "Не удалось обновить напоминание."),
  });
  const deleteMutation = useMutation({
    mutationFn: async (reminderId: string) => {
      if (!token) throw new Error("Не удалось определить сеанс администратора.");
      return deleteAdminSamuraiReminder(token, reminderId);
    },
    onSuccess: async () => {
      await refreshReminders();
      toast.success("Напоминание удалено.");
    },
    onError: (error) =>
      toast.error(error instanceof Error ? error.message : "Не удалось удалить напоминание."),
  });

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const cleanTitle = title.trim();
    const dueAtIso = fromDateTimeLocalValue(dueAt);
    if (!cleanTitle || !dueAtIso) return;
    if (Date.parse(dueAtIso) <= Date.now()) {
      toast.error("Выберите время в будущем.");
      return;
    }
    createMutation.mutate({ title: cleanTitle, dueAt: dueAtIso, repeatRule });
  };

  const requestNotifications = async () => {
    if (!canUseBrowserNotifications()) {
      toast.error("Системные уведомления браузера здесь недоступны.");
      return;
    }
    try {
      const permission = await Notification.requestPermission();
      setNotificationPermission(permission);
      if (permission === "granted") toast.success("Уведомления браузера разрешены.");
      else if (permission === "denied")
        toast.error("Разрешите уведомления для сайта в настройках браузера.");
      else toast.info("Разрешение на уведомления не выдано.");
    } catch {
      toast.error("Не удалось запросить разрешение браузера.");
    }
  };

  const notificationButtonLabel =
    notificationPermission === "granted"
      ? "Уведомления браузера включены"
      : notificationPermission === "denied"
        ? "Уведомления запрещены в браузере"
        : notificationPermission === "unsupported"
          ? "Системные уведомления недоступны"
          : "Включить уведомления браузера";

  return (
    <SectionCard className="space-y-4 border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="text-xs font-bold tracking-[0.16em] text-[#a34438] uppercase">Личное</p>
          <h2 className="mt-1 text-lg font-semibold">Важные дела и напоминания</h2>
          <p className="mt-1 max-w-2xl text-xs leading-5 text-[#81766b] dark:text-[#b8ad9f]">
            Повторяющиеся даты, мягкий сигнал, «Готово» и отсрочка на 10 минут. Сайт проверяет
            сроки, пока эта страница открыта; для уведомлений вне вкладки разрешите браузеру
            показывать их.
          </p>
        </div>
        <button
          type="button"
          onClick={() => setComposerOpen((open) => !open)}
          aria-expanded={composerOpen}
          className="inline-flex min-h-10 items-center gap-2 rounded-xl bg-[#a83c31] px-3.5 text-sm font-semibold text-white transition hover:bg-[#94342b]"
        >
          <Plus size={16} aria-hidden="true" />
          Добавить
        </button>
      </div>

      <div className="flex flex-wrap items-center gap-x-5 gap-y-2 rounded-xl bg-[#f8f2e8] px-3 py-2.5 text-xs text-[#594d42] dark:bg-[#2b2621] dark:text-[#d8ccbd]">
        <label className="inline-flex items-center gap-2">
          <input
            type="checkbox"
            checked={soundEnabled}
            onChange={(event) => setSoundEnabled(event.target.checked)}
          />
          <Volume2 size={15} aria-hidden="true" />
          Мягкий сигнал напоминания
        </label>
        <label className="inline-flex items-center gap-2">
          <input
            type="checkbox"
            checked={completionSoundEnabled}
            onChange={(event) => setCompletionSoundEnabled(event.target.checked)}
          />
          <Check size={15} aria-hidden="true" />
          Сигнал за выполненное дело
        </label>
        <label className="inline-flex items-center gap-2">
          <input
            type="checkbox"
            checked={quietHoursEnabled}
            onChange={(event) => setQuietHoursEnabled(event.target.checked)}
          />
          Тишина с 22:00 до 08:00
        </label>
        {notificationPermission !== "granted" &&
          notificationPermission !== "denied" &&
          notificationPermission !== "unsupported" && (
            <button
              type="button"
              onClick={() => void requestNotifications()}
              className="font-semibold text-[#a34438] underline-offset-2 hover:underline"
            >
              {notificationButtonLabel}
            </button>
          )}
        {notificationPermission === "denied" && (
          <span>{notificationButtonLabel} · измените разрешение в браузере</span>
        )}
        {notificationPermission === "granted" && (
          <span aria-live="polite">Системные уведомления разрешены</span>
        )}
        {notificationPermission === "unsupported" && (
          <span>В этой среде доступны только сигналы открытой страницы</span>
        )}
      </div>

      {composerOpen && (
        <form
          onSubmit={submit}
          className="grid gap-3 rounded-xl border border-[#eee5d8] p-3 sm:grid-cols-2 lg:grid-cols-[1.3fr_1fr_0.9fr_auto] lg:items-end dark:border-[#3c332d]"
        >
          <label className="grid gap-1.5 text-sm font-medium">
            <span>Что важно сделать</span>
            <input
              required
              maxLength={180}
              value={title}
              onChange={(event) => setTitle(event.target.value)}
              className={samuraiInputClassName}
              placeholder="Например, позвонить или оплатить домен"
            />
          </label>
          <label className="grid gap-1.5 text-sm font-medium">
            <span>Дата и время</span>
            <input
              required
              type="datetime-local"
              min={toDateTimeLocalValue(new Date().toISOString())}
              value={dueAt}
              onChange={(event) => setDueAt(event.target.value)}
              className={samuraiInputClassName}
            />
          </label>
          <label className="grid gap-1.5 text-sm font-medium">
            <span>Повтор</span>
            <select
              value={repeatRule}
              onChange={(event) =>
                setRepeatRule(event.target.value as SamuraiWorkspaceReminderRepeatRule)
              }
              className={samuraiInputClassName}
            >
              {REPEAT_RULES.map((rule) => (
                <option key={rule} value={rule}>
                  {reminderRepeatLabels[rule]}
                </option>
              ))}
            </select>
          </label>
          <button
            type="submit"
            disabled={createMutation.isPending}
            className="min-h-11 rounded-xl bg-[#a83c31] px-4 text-sm font-semibold text-white disabled:opacity-50"
          >
            {createMutation.isPending ? "Сохраняем…" : "Сохранить"}
          </button>
        </form>
      )}

      {remindersQuery.isLoading ? (
        <p className="text-sm text-[#81766b]">Загружаем напоминания…</p>
      ) : remindersQuery.isError ? (
        <div
          role="alert"
          className="rounded-xl border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800"
        >
          <p>Не удалось загрузить личные напоминания.</p>
          <button
            type="button"
            onClick={() => void remindersQuery.refetch()}
            className="mt-2 font-semibold underline"
          >
            Попробовать ещё раз
          </button>
        </div>
      ) : reminders.length === 0 ? (
        <div className="rounded-xl border border-dashed border-[#ded2c2] px-4 py-5 text-center dark:border-[#51463c]">
          <BellRing className="mx-auto text-[#a34438]" size={20} aria-hidden="true" />
          <p className="mt-2 text-sm font-semibold">Пока нет личных напоминаний</p>
          <p className="mt-1 text-xs text-[#81766b]">
            Добавьте важную дату или небольшое дело — сайт поможет не упустить срок.
          </p>
        </div>
      ) : (
        <ul className="divide-y divide-[#eee5d8] dark:divide-[#3c332d]">
          {reminders.map((reminder) => {
            const overdue = clock !== null && Date.parse(reminder.dueAt) <= clock;
            const busy = actionMutation.isPending || deleteMutation.isPending;
            return (
              <li
                key={reminder.id}
                className="flex flex-wrap items-center justify-between gap-3 py-3 first:pt-0 last:pb-0"
              >
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-semibold text-[#352d26] dark:text-[#f2e9dc]">
                    {reminder.title}
                  </p>
                  <p
                    className={`mt-1 inline-flex items-center gap-1.5 text-xs ${overdue ? "font-semibold text-[#a83c31]" : "text-[#81766b] dark:text-[#b8ad9f]"}`}
                  >
                    <Clock3 size={13} aria-hidden="true" />
                    {formatSamuraiDateTime(reminder.dueAt)}
                    <span aria-hidden="true">·</span>
                    {reminderRepeatLabels[reminder.repeatRule]}
                    {overdue && <span className="ml-1">· пора</span>}
                  </p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => actionMutation.mutate({ reminder, action: "snooze" })}
                    className="min-h-9 rounded-lg border border-[#ded2c2] px-3 text-xs font-semibold text-[#594d42] hover:bg-[#f8f2e8] disabled:opacity-50 dark:border-[#51463c] dark:text-[#e2d6c7] dark:hover:bg-[#302a25]"
                  >
                    Отложить 10 мин
                  </button>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => actionMutation.mutate({ reminder, action: "done" })}
                    className="inline-flex min-h-9 items-center gap-1.5 rounded-lg bg-[#39735a] px-3 text-xs font-semibold text-white hover:bg-[#2e614b] disabled:opacity-50"
                  >
                    <Check size={14} aria-hidden="true" />
                    Готово
                  </button>
                  <button
                    type="button"
                    disabled={busy}
                    aria-label={`Удалить напоминание: ${reminder.title}`}
                    onClick={() => {
                      if (window.confirm(`Удалить напоминание «${reminder.title}»?`))
                        deleteMutation.mutate(reminder.id);
                    }}
                    className="grid size-9 place-items-center rounded-lg text-[#807469] hover:bg-rose-50 hover:text-rose-700 disabled:opacity-50 dark:hover:bg-[#3a2524] dark:hover:text-rose-300"
                  >
                    <Trash2 size={15} aria-hidden="true" />
                  </button>
                </div>
              </li>
            );
          })}
        </ul>
      )}
    </SectionCard>
  );
};
