import { CalendarClock, Check, MessageSquareText, Plus, RotateCcw, Trash2 } from "lucide-react";
import { type FormEvent, useState } from "react";

import { SectionCard } from "@/components/app-shell";

import {
  formatSamuraiDate,
  formatSamuraiDateTime,
  formatSamuraiMoney,
  fromDateInputValue,
  fromDateTimeLocalValue,
  rublesToKopecks,
} from "@/features/admin/samurai-workspace-model";
import {
  createSamuraiRecordId,
  samuraiInputClassName,
} from "@/features/admin/samurai-workspace-ui";

import type { SamuraiWorkspaceClient, SamuraiWorkspaceClientDetails } from "@/lib/api";

const today = () => new Date().toLocaleDateString("en-CA");

const addMonths = (value: string, months: number) => {
  const source = new Date(value);
  const day = source.getUTCDate();
  const target = new Date(Date.UTC(source.getUTCFullYear(), source.getUTCMonth() + months, 1));
  const lastDay = new Date(
    Date.UTC(target.getUTCFullYear(), target.getUTCMonth() + 1, 0),
  ).getUTCDate();
  target.setUTCDate(Math.min(day, lastDay));
  return target.toISOString();
};

export const SamuraiClientHistoryPanel = ({
  client,
  saving,
  onSave,
}: {
  client: SamuraiWorkspaceClient;
  saving: boolean;
  onSave: (details: SamuraiWorkspaceClientDetails) => void;
}) => {
  const [summary, setSummary] = useState("");
  const [happenedAt, setHappenedAt] = useState(today);
  const [nextAction, setNextAction] = useState("");
  const [reminderAt, setReminderAt] = useState("");
  const [serviceName, setServiceName] = useState("");
  const [dueAt, setDueAt] = useState("");
  const [price, setPrice] = useState("");
  const [intervalMonths, setIntervalMonths] = useState("12");
  const [renewalNotes, setRenewalNotes] = useState("");
  const details = client.details;

  const addInteraction = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const happenedAtIso = fromDateInputValue(happenedAt);
    const reminderAtIso = fromDateTimeLocalValue(reminderAt);
    if (!summary.trim() || !happenedAtIso) return;
    if (reminderAtIso && !nextAction.trim()) return;
    onSave({
      ...details,
      interactions: [
        ...details.interactions,
        {
          id: createSamuraiRecordId(),
          summary: summary.trim(),
          happenedAt: happenedAtIso,
          nextAction: nextAction.trim(),
          reminderAt: reminderAtIso,
        },
      ].sort((left, right) => Date.parse(right.happenedAt) - Date.parse(left.happenedAt)),
    });
    setSummary("");
    setNextAction("");
    setReminderAt("");
  };

  const addRenewal = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const dueAtIso = fromDateInputValue(dueAt);
    const priceKopecks = price.trim() ? rublesToKopecks(price) : "0";
    if (!serviceName.trim() || !dueAtIso || priceKopecks === null) return;
    onSave({
      ...details,
      renewals: [
        ...details.renewals,
        {
          id: createSamuraiRecordId(),
          serviceName: serviceName.trim(),
          dueAt: dueAtIso,
          priceKopecks,
          intervalMonths: intervalMonths ? Number(intervalMonths) : null,
          notes: renewalNotes.trim(),
        },
      ].sort((left, right) => Date.parse(left.dueAt) - Date.parse(right.dueAt)),
    });
    setServiceName("");
    setDueAt("");
    setPrice("");
    setRenewalNotes("");
  };

  const removeInteraction = (id: string) => {
    if (window.confirm("Удалить эту запись из истории клиента?")) {
      onSave({ ...details, interactions: details.interactions.filter((entry) => entry.id !== id) });
    }
  };

  const removeRenewal = (id: string, name: string) => {
    if (window.confirm(`Удалить напоминание «${name}»?`)) {
      onSave({ ...details, renewals: details.renewals.filter((renewal) => renewal.id !== id) });
    }
  };

  const markRenewed = (id: string) => {
    const renewal = details.renewals.find((item) => item.id === id);
    if (!renewal?.intervalMonths) return;
    if (
      !window.confirm(
        `Сдвинуть дату «${renewal.serviceName}» на ${renewal.intervalMonths} мес. вперёд? Это отметка вручную — сайт не проверяется.`,
      )
    )
      return;
    onSave({
      ...details,
      renewals: details.renewals
        .map((item) =>
          item.id === id
            ? { ...item, dueAt: addMonths(item.dueAt, renewal.intervalMonths!) }
            : item,
        )
        .sort((left, right) => Date.parse(left.dueAt) - Date.parse(right.dueAt)),
    });
  };

  return (
    <div className="grid gap-4 xl:grid-cols-2">
      <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
        <div className="mb-4 flex items-center gap-3">
          <span className="grid size-10 place-items-center rounded-xl bg-[#f3e5d4] text-[#a34438] dark:bg-[#392a25]">
            <MessageSquareText size={18} aria-hidden="true" />
          </span>
          <div>
            <h3 className="font-semibold">История общения</h3>
            <p className="text-xs text-[#81766b]">
              Звонки, согласования и договорённости с клиентом
            </p>
          </div>
        </div>
        <form onSubmit={addInteraction} className="grid gap-2">
          <label className="grid gap-1 text-xs font-semibold">
            <span>Итог общения</span>
            <textarea
              required
              maxLength={1000}
              rows={3}
              value={summary}
              onChange={(event) => setSummary(event.target.value)}
              className={samuraiInputClassName}
              placeholder="О чём договорились?"
            />
          </label>
          <label className="grid gap-1 text-xs font-semibold">
            <span>Дата</span>
            <input
              required
              type="date"
              value={happenedAt}
              onChange={(event) => setHappenedAt(event.target.value)}
              className={samuraiInputClassName}
            />
          </label>
          <label className="grid gap-1 text-xs font-semibold">
            <span>Следующий шаг (необязательно)</span>
            <input
              maxLength={500}
              value={nextAction}
              onChange={(event) => setNextAction(event.target.value)}
              className={samuraiInputClassName}
              placeholder="Например, отправить смету"
            />
          </label>
          <label className="grid gap-1 text-xs font-semibold">
            <span>Напомнить (необязательно)</span>
            <input
              type="datetime-local"
              value={reminderAt}
              onChange={(event) => setReminderAt(event.target.value)}
              className={samuraiInputClassName}
            />
          </label>
          {reminderAt && !nextAction.trim() && (
            <p className="text-xs text-[#9b4639]">Для напоминания сначала укажите следующий шаг.</p>
          )}
          <button
            type="submit"
            disabled={saving || !summary.trim() || Boolean(reminderAt && !nextAction.trim())}
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#a83c31] px-4 text-sm font-semibold text-white disabled:opacity-50"
          >
            <Plus size={16} aria-hidden="true" />
            Добавить в историю
          </button>
        </form>
        {details.interactions.length ? (
          <ol className="mt-4 space-y-3 border-l border-[#e7d9c6] pl-4 dark:border-[#4a4038]">
            {[...details.interactions]
              .sort((left, right) => Date.parse(right.happenedAt) - Date.parse(left.happenedAt))
              .map((entry) => (
                <li
                  key={entry.id}
                  className="relative rounded-xl bg-[#f8f2e8] p-3 dark:bg-[#2b2621]"
                >
                  <span className="absolute top-4 -left-[1.32rem] size-2 rounded-full bg-[#a83c31]" />
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <p className="text-sm leading-6 whitespace-pre-wrap">{entry.summary}</p>
                      <p className="mt-1 text-xs text-[#81766b]">
                        {formatSamuraiDate(entry.happenedAt)}
                      </p>
                      {entry.nextAction && (
                        <p className="mt-2 text-xs font-semibold text-[#8e5d1c]">
                          Следующий шаг: {entry.nextAction}
                        </p>
                      )}
                      {entry.reminderAt && (
                        <p className="mt-1 text-xs text-[#81766b]">
                          Напомнить: {formatSamuraiDateTime(entry.reminderAt)}
                        </p>
                      )}
                    </div>
                    <button
                      type="button"
                      onClick={() => removeInteraction(entry.id)}
                      disabled={saving}
                      aria-label="Удалить запись истории"
                      className="grid size-8 shrink-0 place-items-center rounded-lg text-[#8b7c6e] hover:bg-[#f5e8e3] hover:text-[#9f372d]"
                    >
                      <Trash2 size={15} aria-hidden="true" />
                    </button>
                  </div>
                </li>
              ))}
          </ol>
        ) : (
          <p className="mt-4 text-sm text-[#81766b]">История пока пустая.</p>
        )}
      </SectionCard>

      <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
        <div className="mb-4 flex items-center gap-3">
          <span className="grid size-10 place-items-center rounded-xl bg-[#f4ead6] text-[#8e5d1c] dark:bg-[#3a3022] dark:text-[#e4c47d]">
            <CalendarClock size={18} aria-hidden="true" />
          </span>
          <div>
            <h3 className="font-semibold">Продления услуг</h3>
            <p className="text-xs text-[#81766b]">
              Домен, хостинг, SSL и поддержка — только ручные напоминания
            </p>
          </div>
        </div>
        <form onSubmit={addRenewal} className="grid gap-2 sm:grid-cols-2">
          <label className="grid gap-1 text-xs font-semibold sm:col-span-2">
            <span>Название услуги</span>
            <input
              required
              maxLength={160}
              value={serviceName}
              onChange={(event) => setServiceName(event.target.value)}
              className={samuraiInputClassName}
              placeholder="Например, хостинг"
            />
          </label>
          <label className="grid gap-1 text-xs font-semibold">
            <span>Дата напоминания</span>
            <input
              required
              type="date"
              value={dueAt}
              onChange={(event) => setDueAt(event.target.value)}
              className={samuraiInputClassName}
            />
          </label>
          <label className="grid gap-1 text-xs font-semibold">
            <span>Ориентир стоимости, ₽</span>
            <input
              type="number"
              min="0"
              step="0.01"
              inputMode="decimal"
              value={price}
              onChange={(event) => setPrice(event.target.value)}
              className={samuraiInputClassName}
              placeholder="Необязательно"
            />
          </label>
          <label className="grid gap-1 text-xs font-semibold">
            <span>Период, месяцев</span>
            <select
              value={intervalMonths}
              onChange={(event) => setIntervalMonths(event.target.value)}
              className={samuraiInputClassName}
            >
              <option value="">Разовое</option>
              {[1, 3, 6, 12, 24, 36].map((months) => (
                <option key={months} value={months}>
                  {months}
                </option>
              ))}
            </select>
          </label>
          <label className="grid gap-1 text-xs font-semibold">
            <span>Примечание</span>
            <input
              maxLength={500}
              value={renewalNotes}
              onChange={(event) => setRenewalNotes(event.target.value)}
              className={samuraiInputClassName}
              placeholder="Не вводите пароли и коды доступа"
            />
          </label>
          <button
            type="submit"
            disabled={saving}
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl border border-[#d8c6ae] px-4 text-sm font-semibold text-[#6b4237] hover:bg-[#f8efe2] disabled:opacity-50 sm:col-span-2 dark:border-[#51433a] dark:text-[#ecc2b8]"
          >
            <Plus size={16} aria-hidden="true" />
            Добавить продление
          </button>
        </form>
        {details.renewals.length ? (
          <ul className="mt-4 space-y-2">
            {[...details.renewals]
              .sort((left, right) => Date.parse(left.dueAt) - Date.parse(right.dueAt))
              .map((renewal) => (
                <li
                  key={renewal.id}
                  className="rounded-xl border border-[#eee5d8] p-3 dark:border-[#3c332d]"
                >
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div className="min-w-0">
                      <p className="font-semibold">{renewal.serviceName}</p>
                      <p className="mt-1 text-xs text-[#81766b]">
                        До {formatSamuraiDate(renewal.dueAt)}
                        {renewal.priceKopecks !== "0"
                          ? ` · ориентир ${formatSamuraiMoney(renewal.priceKopecks)}`
                          : ""}
                        {renewal.intervalMonths ? ` · каждые ${renewal.intervalMonths} мес.` : ""}
                      </p>
                      {renewal.notes && (
                        <p className="mt-1 text-xs text-[#81766b]">{renewal.notes}</p>
                      )}
                    </div>
                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        onClick={() => markRenewed(renewal.id)}
                        disabled={saving || !renewal.intervalMonths}
                        title={
                          renewal.intervalMonths
                            ? "Вручную перенести на следующий период"
                            : "Для переноса выберите период"
                        }
                        className="inline-flex min-h-9 items-center gap-1 rounded-lg border border-[#dfd3c2] px-2.5 text-xs font-semibold text-[#6b4237] hover:bg-[#f8efe2] disabled:opacity-40 dark:border-[#51433a] dark:text-[#ecc2b8]"
                      >
                        <Check size={14} aria-hidden="true" />
                        <RotateCcw size={13} aria-hidden="true" />
                        Продлил
                      </button>
                      <button
                        type="button"
                        onClick={() => removeRenewal(renewal.id, renewal.serviceName)}
                        disabled={saving}
                        aria-label={`Удалить напоминание «${renewal.serviceName}»`}
                        className="grid size-9 place-items-center rounded-lg text-[#8b7c6e] hover:bg-[#f5e8e3] hover:text-[#9f372d]"
                      >
                        <Trash2 size={15} aria-hidden="true" />
                      </button>
                    </div>
                  </div>
                </li>
              ))}
          </ul>
        ) : (
          <p className="mt-4 text-sm text-[#81766b]">Напоминаний пока нет.</p>
        )}
        <p className="mt-4 text-xs leading-5 text-[#81766b]">
          Кнопка «Продлил» только переносит дату по вашему нажатию. Оплата и доступность сайта
          автоматически не проверяются.
        </p>
      </SectionCard>
    </div>
  );
};
