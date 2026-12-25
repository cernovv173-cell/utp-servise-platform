import {
  Banknote,
  ChevronDown,
  CircleDollarSign,
  CreditCard,
  Plus,
  Printer,
  ShieldCheck,
  Trash2,
} from "lucide-react";
import { type FormEvent, useState } from "react";

import { SectionCard } from "@/components/app-shell";

import {
  formatSamuraiDate,
  formatSamuraiMoney,
  fromDateInputValue,
  getProjectBalanceKopecks,
  getProjectExpenseKopecks,
  getProjectMarginKopecks,
  getProjectPaidKopecks,
  paymentKindLabels,
  rublesToKopecks,
} from "@/features/admin/samurai-workspace-model";
import {
  createSamuraiRecordId,
  samuraiInputClassName,
} from "@/features/admin/samurai-workspace-ui";

import type { SamuraiWorkspaceProject, SamuraiWorkspaceProjectDetails } from "@/lib/api";

const today = () => new Date().toLocaleDateString("en-CA");

export const SamuraiProjectMoneyPanel = ({
  project,
  saving,
  onSave,
  onPrintEstimate,
}: {
  project: SamuraiWorkspaceProject;
  saving: boolean;
  onSave: (details: SamuraiWorkspaceProjectDetails) => void;
  onPrintEstimate: () => void;
}) => {
  const [paymentAmount, setPaymentAmount] = useState("");
  const [paymentKind, setPaymentKind] = useState<"ADVANCE" | "PARTIAL" | "FINAL">("PARTIAL");
  const [paymentDate, setPaymentDate] = useState(today);
  const [paymentNote, setPaymentNote] = useState("");
  const [expenseTitle, setExpenseTitle] = useState("");
  const [expenseAmount, setExpenseAmount] = useState("");
  const [expenseDate, setExpenseDate] = useState(today);
  const [estimateTitle, setEstimateTitle] = useState("");
  const [estimateAmount, setEstimateAmount] = useState("");
  const [showPaymentPreview, setShowPaymentPreview] = useState(false);
  const details = project.details;
  const paid = getProjectPaidKopecks(project);
  const balance = getProjectBalanceKopecks(project);
  const expenses = getProjectExpenseKopecks(project);
  const estimatedMargin = getProjectMarginKopecks(project);
  const estimateTotal = details.estimateItems.reduce(
    (sum, item) => sum + BigInt(item.amountKopecks),
    0n,
  );

  const addPayment = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const amountKopecks = rublesToKopecks(paymentAmount);
    const paidAt = fromDateInputValue(paymentDate);
    if (!amountKopecks || BigInt(amountKopecks) <= 0n || !paidAt) return;
    onSave({
      ...details,
      payments: [
        ...details.payments,
        {
          id: createSamuraiRecordId(),
          amountKopecks,
          kind: paymentKind,
          paidAt,
          note: paymentNote.trim(),
        },
      ].sort((left, right) => Date.parse(right.paidAt) - Date.parse(left.paidAt)),
    });
    setPaymentAmount("");
    setPaymentNote("");
  };

  const addExpense = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const amountKopecks = rublesToKopecks(expenseAmount);
    const spentAt = fromDateInputValue(expenseDate);
    if (!amountKopecks || BigInt(amountKopecks) <= 0n || !spentAt || !expenseTitle.trim()) return;
    onSave({
      ...details,
      expenses: [
        ...details.expenses,
        {
          id: createSamuraiRecordId(),
          title: expenseTitle.trim(),
          amountKopecks,
          spentAt,
        },
      ].sort((left, right) => Date.parse(right.spentAt) - Date.parse(left.spentAt)),
    });
    setExpenseTitle("");
    setExpenseAmount("");
  };

  const addEstimateItem = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const amountKopecks = rublesToKopecks(estimateAmount);
    if (!amountKopecks || BigInt(amountKopecks) <= 0n || !estimateTitle.trim()) return;
    onSave({
      ...details,
      estimateItems: [
        ...details.estimateItems,
        {
          id: createSamuraiRecordId(),
          title: estimateTitle.trim(),
          amountKopecks,
        },
      ],
    });
    setEstimateTitle("");
    setEstimateAmount("");
  };

  const removeItem = (kind: "payment" | "expense" | "estimate", id: string, label: string) => {
    if (!window.confirm(`Удалить запись «${label}»?`)) return;
    if (kind === "payment")
      onSave({ ...details, payments: details.payments.filter((item) => item.id !== id) });
    if (kind === "expense")
      onSave({ ...details, expenses: details.expenses.filter((item) => item.id !== id) });
    if (kind === "estimate")
      onSave({ ...details, estimateItems: details.estimateItems.filter((item) => item.id !== id) });
  };

  return (
    <div className="space-y-4">
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        {[
          ["Стоимость проекта", formatSamuraiMoney(project.totalKopecks)],
          ["Получено", formatSamuraiMoney(paid)],
          [
            balance >= 0n ? "Остаток к оплате" : "Переплата",
            formatSamuraiMoney(balance >= 0n ? balance : -balance),
          ],
          [
            "Расходы · оценка остатка",
            `${formatSamuraiMoney(expenses)} · ${formatSamuraiMoney(estimatedMargin)}`,
          ],
        ].map(([label, value]) => (
          <SectionCard
            key={label}
            className="border-[#e9dece] bg-[#fffdf8] p-4 dark:border-[#42372f] dark:bg-[#211e1b]"
          >
            <p className="text-xs font-semibold text-[#81766b]">{label}</p>
            <p className="mt-2 text-lg font-semibold text-[#352d26] dark:text-[#f2e9dc]">{value}</p>
          </SectionCard>
        ))}
      </div>
      <p className="text-xs leading-5 text-[#81766b]">
        Остаток — договорная стоимость минус внесённые оплаты. «Оценка остатка» — стоимость проекта
        минус записанные расходы; это ориентир, не бухгалтерская прибыль.
      </p>

      <SectionCard className="border-[#ead9b6] bg-[#fff8e8] p-4 dark:border-[#5d4b30] dark:bg-[#2e281d]">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <span className="grid size-9 place-items-center rounded-xl bg-[#f3e9d9] text-[#8e5d1c] dark:bg-[#3a3022] dark:text-[#e4c47d]">
              <CreditCard size={17} aria-hidden="true" />
            </span>
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <h3 className="font-semibold">Оплата по ссылке</h3>
                <span className="rounded-full bg-[#ead9b6] px-2 py-0.5 text-[10px] font-bold tracking-wide text-[#6c542d] dark:bg-[#493b27] dark:text-[#e2c98f]">
                  МАКЕТ
                </span>
              </div>
              <p className="mt-0.5 text-xs text-[#81766b]">
                Провайдер не подключён, ссылка не создаётся
              </p>
            </div>
          </div>
          <button
            type="button"
            aria-expanded={showPaymentPreview}
            onClick={() => setShowPaymentPreview((current) => !current)}
            className="inline-flex min-h-9 items-center gap-1.5 rounded-lg border border-[#d8c6ae] px-3 text-xs font-semibold text-[#6b4237] hover:bg-white/60 dark:border-[#51433a] dark:text-[#ecc2b8]"
          >
            {showPaymentPreview ? "Скрыть макет" : "Посмотреть макет"}
            <ChevronDown
              size={14}
              aria-hidden="true"
              className={showPaymentPreview ? "rotate-180 transition" : "transition"}
            />
          </button>
        </div>
        {showPaymentPreview && (
          <div className="mt-4 grid gap-3 border-t border-[#ead9b6] pt-4 sm:grid-cols-[1.2fr_0.8fr] dark:border-[#5d4b30]">
            <div className="rounded-2xl border border-[#eee5d8] bg-[#fffdf8] p-4 dark:border-[#3c332d] dark:bg-[#211e1b]">
              <p className="text-[10px] font-bold tracking-[0.14em] text-[#81766b] uppercase">
                Счёт за услугу · макет
              </p>
              <p className="mt-2 font-semibold">{project.title}</p>
              {project.clientName && (
                <p className="mt-1 text-sm text-[#81766b]">{project.clientName}</p>
              )}
              <div className="mt-4 flex items-center justify-between gap-3 border-t border-[#eee5d8] pt-3 dark:border-[#3c332d]">
                <span className="text-sm">{balance > 0n ? "К оплате" : "Баланс закрыт"}</span>
                <span className="text-lg font-bold text-[#8e5d1c]">
                  {balance > 0n ? formatSamuraiMoney(balance) : formatSamuraiMoney(0n)}
                </span>
              </div>
              <p className="mt-2 text-xs text-[#81766b]">
                Возможные способы: банковская карта · СБП
              </p>
            </div>
            <div className="rounded-2xl bg-[#eef2e7] p-4 dark:bg-[#293124]">
              <div className="flex items-center gap-2 font-semibold text-[#52683f] dark:text-[#c4d7a9]">
                <ShieldCheck size={17} aria-hidden="true" />
                Чек НПД
              </div>
              <p className="mt-2 text-xs leading-5 text-[#637451] dark:text-[#c0cda9]">
                Возможный будущий сценарий: после подключения провайдера и интеграции с «Моим
                налогом» чек передаётся клиенту автоматически.
              </p>
            </div>
            <p className="text-xs leading-5 text-[#776b5f] sm:col-span-2 dark:text-[#c0b5a6]">
              Сейчас это только предпросмотр: сайт не отправляет сумму или данные клиента платёжному
              сервису, не создаёт ссылку и не оформляет чек. Запись поступления ниже по-прежнему
              выполняется вручную после фактической оплаты.
            </p>
          </div>
        )}
      </SectionCard>

      <div className="grid gap-4 xl:grid-cols-2">
        <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
          <div className="mb-4 flex items-center gap-3">
            <span className="grid size-10 place-items-center rounded-xl bg-[#f3e5d4] text-[#a34438] dark:bg-[#392a25]">
              <Banknote size={18} aria-hidden="true" />
            </span>
            <div>
              <h3 className="font-semibold">Поступления</h3>
              <p className="text-xs text-[#81766b]">Фактически полученные суммы</p>
            </div>
          </div>
          <form onSubmit={addPayment} className="grid gap-2 sm:grid-cols-2">
            <label className="grid gap-1 text-xs font-semibold">
              <span>Сумма, ₽</span>
              <input
                required
                type="number"
                min="0.01"
                step="0.01"
                inputMode="decimal"
                value={paymentAmount}
                onChange={(event) => setPaymentAmount(event.target.value)}
                className={samuraiInputClassName}
                placeholder="0,00"
              />
            </label>
            <label className="grid gap-1 text-xs font-semibold">
              <span>Вид оплаты</span>
              <select
                value={paymentKind}
                onChange={(event) => setPaymentKind(event.target.value as typeof paymentKind)}
                className={samuraiInputClassName}
              >
                {Object.entries(paymentKindLabels).map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </select>
            </label>
            <label className="grid gap-1 text-xs font-semibold">
              <span>Дата</span>
              <input
                required
                type="date"
                value={paymentDate}
                onChange={(event) => setPaymentDate(event.target.value)}
                className={samuraiInputClassName}
              />
            </label>
            <label className="grid gap-1 text-xs font-semibold">
              <span>Примечание</span>
              <input
                maxLength={500}
                value={paymentNote}
                onChange={(event) => setPaymentNote(event.target.value)}
                className={samuraiInputClassName}
                placeholder="Например, по счёту № 2"
              />
            </label>
            <button
              type="submit"
              disabled={saving}
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl bg-[#a83c31] px-4 text-sm font-semibold text-white disabled:opacity-50 sm:col-span-2"
            >
              <Plus size={16} aria-hidden="true" />
              Добавить поступление
            </button>
          </form>
          {details.payments.length ? (
            <ul className="mt-4 divide-y divide-[#eee5d8] dark:divide-[#3c332d]">
              {details.payments.map((payment) => (
                <li key={payment.id} className="flex items-center gap-3 py-2.5">
                  <span className="grid size-8 shrink-0 place-items-center rounded-lg bg-[#eef2e7] text-[#557444] dark:bg-[#293124]">
                    <CircleDollarSign size={16} aria-hidden="true" />
                  </span>
                  <div className="min-w-0 flex-1">
                    <p className="font-semibold">
                      {formatSamuraiMoney(payment.amountKopecks)} ·{" "}
                      {paymentKindLabels[payment.kind]}
                    </p>
                    <p className="truncate text-xs text-[#81766b]">
                      {formatSamuraiDate(payment.paidAt)}
                      {payment.note ? ` · ${payment.note}` : ""}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={() =>
                      removeItem(
                        "payment",
                        payment.id,
                        `оплата ${formatSamuraiMoney(payment.amountKopecks)}`,
                      )
                    }
                    disabled={saving}
                    className="grid size-9 place-items-center rounded-lg text-[#8b7c6e] hover:bg-[#f5e8e3] hover:text-[#9f372d]"
                    aria-label="Удалить оплату"
                  >
                    <Trash2 size={15} aria-hidden="true" />
                  </button>
                </li>
              ))}
            </ul>
          ) : (
            <p className="mt-4 text-sm text-[#81766b]">Оплат пока нет.</p>
          )}
        </SectionCard>

        <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
          <div className="mb-4">
            <h3 className="font-semibold">Расходы проекта</h3>
            <p className="text-xs text-[#81766b]">Материалы, подрядчики и другие прямые затраты</p>
          </div>
          <form onSubmit={addExpense} className="grid gap-2 sm:grid-cols-2">
            <label className="grid gap-1 text-xs font-semibold sm:col-span-2">
              <span>Что оплачено</span>
              <input
                required
                maxLength={160}
                value={expenseTitle}
                onChange={(event) => setExpenseTitle(event.target.value)}
                className={samuraiInputClassName}
                placeholder="Например, иллюстрации"
              />
            </label>
            <label className="grid gap-1 text-xs font-semibold">
              <span>Сумма, ₽</span>
              <input
                required
                type="number"
                min="0.01"
                step="0.01"
                inputMode="decimal"
                value={expenseAmount}
                onChange={(event) => setExpenseAmount(event.target.value)}
                className={samuraiInputClassName}
                placeholder="0,00"
              />
            </label>
            <label className="grid gap-1 text-xs font-semibold">
              <span>Дата</span>
              <input
                required
                type="date"
                value={expenseDate}
                onChange={(event) => setExpenseDate(event.target.value)}
                className={samuraiInputClassName}
              />
            </label>
            <button
              type="submit"
              disabled={saving}
              className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl border border-[#d8c6ae] px-4 text-sm font-semibold text-[#6b4237] hover:bg-[#f8efe2] disabled:opacity-50 sm:col-span-2 dark:border-[#51433a] dark:text-[#ecc2b8]"
            >
              <Plus size={16} aria-hidden="true" />
              Добавить расход
            </button>
          </form>
          {details.expenses.length ? (
            <ul className="mt-4 divide-y divide-[#eee5d8] dark:divide-[#3c332d]">
              {details.expenses.map((expense) => (
                <li key={expense.id} className="flex items-center gap-3 py-2.5">
                  <div className="min-w-0 flex-1">
                    <p className="truncate font-semibold">{expense.title}</p>
                    <p className="text-xs text-[#81766b]">{formatSamuraiDate(expense.spentAt)}</p>
                  </div>
                  <span className="text-sm font-semibold">
                    −{formatSamuraiMoney(expense.amountKopecks)}
                  </span>
                  <button
                    type="button"
                    onClick={() => removeItem("expense", expense.id, expense.title)}
                    disabled={saving}
                    className="grid size-9 place-items-center rounded-lg text-[#8b7c6e] hover:bg-[#f5e8e3] hover:text-[#9f372d]"
                    aria-label={`Удалить расход «${expense.title}»`}
                  >
                    <Trash2 size={15} aria-hidden="true" />
                  </button>
                </li>
              ))}
            </ul>
          ) : (
            <p className="mt-4 text-sm text-[#81766b]">Расходы не записаны.</p>
          )}
        </SectionCard>
      </div>

      <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <h3 className="font-semibold">Позиции сметы</h3>
            <p className="mt-1 text-xs text-[#81766b]">
              Черновая смета для печати или сохранения в PDF из браузера
            </p>
          </div>
          <button
            type="button"
            onClick={onPrintEstimate}
            className="inline-flex min-h-10 items-center gap-2 rounded-xl border border-[#d8c6ae] px-3 text-sm font-semibold text-[#6b4237] hover:bg-[#f8efe2] dark:border-[#51433a] dark:text-[#ecc2b8]"
          >
            <Printer size={16} aria-hidden="true" />
            Печать / PDF
          </button>
        </div>
        <form onSubmit={addEstimateItem} className="mt-4 grid gap-2 sm:grid-cols-[1fr_12rem_auto]">
          <input
            required
            maxLength={160}
            aria-label="Название позиции сметы"
            value={estimateTitle}
            onChange={(event) => setEstimateTitle(event.target.value)}
            className={samuraiInputClassName}
            placeholder="Работы или услуга"
          />
          <input
            required
            type="number"
            min="0.01"
            step="0.01"
            inputMode="decimal"
            aria-label="Стоимость позиции сметы в рублях"
            value={estimateAmount}
            onChange={(event) => setEstimateAmount(event.target.value)}
            className={samuraiInputClassName}
            placeholder="Цена, ₽"
          />
          <button
            type="submit"
            disabled={saving}
            className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl border border-[#d8c6ae] px-4 text-sm font-semibold text-[#6b4237] hover:bg-[#f8efe2] disabled:opacity-50 dark:border-[#51433a] dark:text-[#ecc2b8]"
          >
            <Plus size={16} aria-hidden="true" />
            Позиция
          </button>
        </form>
        {details.estimateItems.length ? (
          <>
            <ul className="mt-3 divide-y divide-[#eee5d8] dark:divide-[#3c332d]">
              {details.estimateItems.map((item, index) => (
                <li key={item.id} className="flex items-center gap-3 py-2.5">
                  <span className="w-7 text-xs text-[#81766b]">{index + 1}.</span>
                  <span className="min-w-0 flex-1 truncate text-sm">{item.title}</span>
                  <span className="text-sm font-semibold">
                    {formatSamuraiMoney(item.amountKopecks)}
                  </span>
                  <button
                    type="button"
                    onClick={() => removeItem("estimate", item.id, item.title)}
                    disabled={saving}
                    className="grid size-9 place-items-center rounded-lg text-[#8b7c6e] hover:bg-[#f5e8e3] hover:text-[#9f372d]"
                    aria-label={`Удалить позицию «${item.title}»`}
                  >
                    <Trash2 size={15} aria-hidden="true" />
                  </button>
                </li>
              ))}
            </ul>
            <p className="mt-3 border-t border-[#eee5d8] pt-3 text-right font-semibold dark:border-[#3c332d]">
              Итого по позициям: {formatSamuraiMoney(estimateTotal)}
            </p>
          </>
        ) : (
          <p className="mt-4 text-sm text-[#81766b]">
            Добавьте позиции, если нужна подробная смета. Иначе в печатной форме будет только общая
            стоимость проекта.
          </p>
        )}
      </SectionCard>
    </div>
  );
};
