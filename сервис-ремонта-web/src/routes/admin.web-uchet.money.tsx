import { Link, createFileRoute } from "@tanstack/react-router";
import {
  ArrowDownRight,
  ArrowUpRight,
  CalendarDays,
  CircleDollarSign,
  RotateCcw,
} from "lucide-react";
import { useMemo, useState } from "react";

import { AppShell, PageTitle, SectionCard } from "@/components/app-shell";

import { AdminBackLink } from "@/features/admin/admin-back-link";
import {
  SamuraiWorkspaceBoundaryNote,
  SamuraiWorkspaceEmptyState,
  SamuraiWorkspaceNavigation,
} from "@/features/admin/samurai-workspace-chrome";
import {
  formatSamuraiDate,
  formatSamuraiMoney,
  getProjectBalanceKopecks,
} from "@/features/admin/samurai-workspace-model";
import { useSamuraiWorkspaceQuery } from "@/features/admin/samurai-workspace-query";
import { useAuth } from "@/features/auth/auth-context";
import { isFullAdministrator } from "@/features/auth/staff-access";

const monthValue = (date: Date) =>
  `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}`;
const monthLabel = (value: string) => {
  const [year, month] = value.split("-").map(Number);
  return new Date(year, month - 1, 1).toLocaleDateString("ru-RU", {
    month: "long",
    year: "numeric",
  });
};
const isInMonth = (dateValue: string, month: string) => {
  const date = new Date(dateValue);
  return Number.isFinite(date.getTime()) && monthValue(date) === month;
};

const MoneyPage = () => {
  const { user } = useAuth();
  const { query } = useSamuraiWorkspaceQuery();
  const [month, setMonth] = useState(() => monthValue(new Date()));
  const isFullAdmin = isFullAdministrator(user);
  const projects = useMemo(() => query.data?.projects ?? [], [query.data?.projects]);
  const cashEvents = useMemo(
    () =>
      projects
        .flatMap((project) => [
          ...project.details.payments.map((payment) => ({
            id: payment.id,
            projectId: project.id,
            projectTitle: project.title,
            date: payment.paidAt,
            label:
              payment.note ||
              (payment.kind === "ADVANCE"
                ? "Аванс"
                : payment.kind === "FINAL"
                  ? "Полный расчёт"
                  : "Оплата"),
            amount: BigInt(payment.amountKopecks),
            kind: "INCOME" as const,
          })),
          ...project.details.expenses.map((expense) => ({
            id: expense.id,
            projectId: project.id,
            projectTitle: project.title,
            date: expense.spentAt,
            label: expense.title,
            amount: BigInt(expense.amountKopecks),
            kind: "EXPENSE" as const,
          })),
        ])
        .filter((event) => isInMonth(event.date, month))
        .sort((left, right) => Date.parse(right.date) - Date.parse(left.date)),
    [month, projects],
  );
  const clients = query.data?.clients ?? [];
  const renewalEvents = clients
    .flatMap((client) => client.details.renewals.map((renewal) => ({ client, renewal })))
    .filter(({ renewal }) => isInMonth(renewal.dueAt, month))
    .sort((left, right) => Date.parse(left.renewal.dueAt) - Date.parse(right.renewal.dueAt));
  const totalIncome = cashEvents
    .filter((event) => event.kind === "INCOME")
    .reduce((sum, event) => sum + event.amount, 0n);
  const totalExpense = cashEvents
    .filter((event) => event.kind === "EXPENSE")
    .reduce((sum, event) => sum + event.amount, 0n);
  const outstanding = projects
    .filter((project) => project.status !== "COMPLETED")
    .reduce((sum, project) => {
      const balance = getProjectBalanceKopecks(project);
      return sum + (balance > 0n ? balance : 0n);
    }, 0n);

  if (!isFullAdmin)
    return (
      <AppShell active="/admin">
        <PageTitle
          eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ"
          title="Денежный календарь"
          action={<AdminBackLink />}
        />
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
        <PageTitle
          eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ"
          title="Денежный календарь"
          action={<AdminBackLink />}
        />
        <SectionCard>
          <p className="text-sm text-[#71665a]">Загружаем оплаты и расходы…</p>
        </SectionCard>
      </AppShell>
    );
  if (query.isError || !query.data)
    return (
      <AppShell active="/admin">
        <PageTitle
          eyebrow="ЛИЧНЫЙ ИНСТРУМЕНТ"
          title="Денежный календарь"
          action={<AdminBackLink />}
        />
        <SectionCard>
          <p role="alert" className="text-sm text-rose-700">
            Не удалось загрузить денежный календарь.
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
        title="Денежный календарь"
        description="Фактические поступления и расходы отдельно от ориентиров и предстоящих продлений."
        action={<AdminBackLink />}
      />
      <div className="space-y-5">
        <SamuraiWorkspaceNavigation />
        <SamuraiWorkspaceBoundaryNote />
        <div className="flex flex-wrap items-end justify-between gap-3 rounded-2xl border border-[#e9dece] bg-[#fffdf8] p-4 dark:border-[#42372f] dark:bg-[#211e1b]">
          <div>
            <p className="text-xs font-bold tracking-[0.16em] text-[#a34438] uppercase">Период</p>
            <p className="mt-1 text-lg font-semibold capitalize">{monthLabel(month)}</p>
          </div>
          <label className="flex items-center gap-2 text-sm font-semibold">
            <CalendarDays size={17} className="text-[#a34438]" aria-hidden="true" />
            <span className="sr-only">Выбрать месяц</span>
            <input
              type="month"
              value={month}
              onChange={(event) => {
                if (/^\d{4}-\d{2}$/u.test(event.target.value)) setMonth(event.target.value);
              }}
              className="min-h-10 rounded-xl border border-[#e4d8c7] bg-[#fffefa] px-3 text-sm dark:border-[#4b4037] dark:bg-[#191715]"
            />
          </label>
        </div>

        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          {[
            ["Поступило фактически", formatSamuraiMoney(totalIncome), ArrowDownRight],
            ["Расходы фактически", formatSamuraiMoney(totalExpense), ArrowUpRight],
            [
              "Разница поступлений и расходов",
              formatSamuraiMoney(totalIncome - totalExpense),
              CircleDollarSign,
            ],
            ["Остаток по договорам", formatSamuraiMoney(outstanding), RotateCcw],
          ].map(([label, value, Icon]) => (
            <SectionCard
              key={label as string}
              className="border-[#e9dece] bg-[#fffdf8] p-4 dark:border-[#42372f] dark:bg-[#211e1b]"
            >
              <div className="flex items-center justify-between gap-2">
                <p className="text-xs font-semibold text-[#81766b]">{label as string}</p>
                <Icon size={17} className="text-[#a34438]" aria-hidden="true" />
              </div>
              <p className="mt-2 text-lg font-semibold">{value as string}</p>
              {label === "Остаток по договорам" && (
                <p className="mt-1 text-xs text-[#81766b]">
                  Ориентир, не гарантированное поступление в выбранном месяце
                </p>
              )}
            </SectionCard>
          ))}
        </div>

        <div className="grid gap-4 xl:grid-cols-[1.1fr_0.9fr]">
          <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
            <div className="mb-4">
              <p className="text-xs font-bold tracking-[0.16em] text-[#a34438] uppercase">Факт</p>
              <h2 className="mt-1 text-lg font-semibold">Движение денег</h2>
            </div>
            {cashEvents.length ? (
              <ul className="divide-y divide-[#eee5d8] dark:divide-[#3c332d]">
                {cashEvents.map((event) => (
                  <li
                    key={`${event.kind}-${event.id}`}
                    className="flex flex-wrap items-center gap-3 py-3"
                  >
                    <span
                      className={`grid size-9 shrink-0 place-items-center rounded-xl ${event.kind === "INCOME" ? "bg-[#eef2e7] text-[#557444] dark:bg-[#293124]" : "bg-[#f7e7e2] text-[#9b4639] dark:bg-[#392a25]"}`}
                    >
                      {event.kind === "INCOME" ? (
                        <ArrowDownRight size={17} aria-hidden="true" />
                      ) : (
                        <ArrowUpRight size={17} aria-hidden="true" />
                      )}
                    </span>
                    <div className="min-w-0 flex-1">
                      <Link
                        to="/admin/web-uchet/projects/$projectId"
                        params={{ projectId: event.projectId }}
                        className="font-semibold hover:text-[#a83c31]"
                      >
                        {event.projectTitle}
                      </Link>
                      <p className="truncate text-xs text-[#81766b]">
                        {event.label} · {formatSamuraiDate(event.date)}
                      </p>
                    </div>
                    <span
                      className={`text-sm font-semibold ${event.kind === "INCOME" ? "text-[#557444]" : "text-[#9b4639]"}`}
                    >
                      {event.kind === "INCOME" ? "+" : "−"}
                      {formatSamuraiMoney(event.amount)}
                    </span>
                  </li>
                ))}
              </ul>
            ) : (
              <SamuraiWorkspaceEmptyState
                title="Операций за месяц нет"
                description="Запишите фактическую оплату или расход в карточке проекта — календарь соберёт их здесь."
              />
            )}
          </SectionCard>
          <SectionCard className="border-[#e9dece] bg-[#fffdf8] p-4 sm:p-5 dark:border-[#42372f] dark:bg-[#211e1b]">
            <div className="mb-4">
              <p className="text-xs font-bold tracking-[0.16em] text-[#a34438] uppercase">План</p>
              <h2 className="mt-1 text-lg font-semibold">Продления в этом месяце</h2>
            </div>
            {renewalEvents.length ? (
              <ul className="space-y-2">
                {renewalEvents.map(({ client, renewal }) => (
                  <li
                    key={renewal.id}
                    className="rounded-xl bg-[#f8f2e8] px-3 py-3 dark:bg-[#2b2621]"
                  >
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <Link
                          to="/admin/web-uchet/clients/$clientId"
                          params={{ clientId: client.id }}
                          className="font-semibold hover:text-[#a83c31]"
                        >
                          {renewal.serviceName}
                        </Link>
                        <p className="mt-1 text-xs text-[#81766b]">
                          {client.name} · до {formatSamuraiDate(renewal.dueAt)}
                        </p>
                        {renewal.notes && (
                          <p className="mt-1 text-xs text-[#81766b]">{renewal.notes}</p>
                        )}
                      </div>
                      {renewal.priceKopecks !== "0" && (
                        <span className="shrink-0 text-sm font-semibold">
                          ≈ {formatSamuraiMoney(renewal.priceKopecks)}
                        </span>
                      )}
                    </div>
                  </li>
                ))}
              </ul>
            ) : (
              <SamuraiWorkspaceEmptyState
                title="Продлений на этот месяц нет"
                description="Укажите даты продления в карточке клиента, чтобы увидеть их здесь."
              />
            )}
            <p className="mt-4 text-xs leading-5 text-[#81766b]">
              Продления — только напоминания. Они не считаются оплатой и не проверяют доступность
              сайта.
            </p>
          </SectionCard>
        </div>
      </div>
    </AppShell>
  );
};

export const Route = createFileRoute("/admin/web-uchet/money")({ component: MoneyPage });
