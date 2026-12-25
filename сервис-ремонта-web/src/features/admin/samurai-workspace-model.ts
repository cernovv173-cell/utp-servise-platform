import type {
  SamuraiWorkspaceClientDetails,
  SamuraiWorkspaceProject,
  SamuraiWorkspaceProjectDetails,
} from "@/lib/api";

export const emptyClientDetails: SamuraiWorkspaceClientDetails = {
  pipelineStage: "NEW",
  notes: "",
  interactions: [],
  renewals: [],
  contacts: [],
};

export const emptyProjectDetails: SamuraiWorkspaceProjectDetails = {
  payments: [],
  expenses: [],
  tasks: [],
  links: [],
  timeEntries: [],
  estimateItems: [],
};

export const projectStatusLabels = {
  ACCEPTED: "В работе",
  REVISION: "На доработке",
  COMPLETED: "Готово",
} as const;

export const estimateStageLabels = {
  DRAFT: "Черновик",
  SENT: "Смета отправлена",
  APPROVED: "Согласована",
  INVOICE_SENT: "Счёт отправлен",
} as const;

export const clientStageLabels = {
  NEW: "Новый",
  CONTACT: "Связаться",
  ESTIMATE_SENT: "Смета отправлена",
  IN_PROGRESS: "В работе",
  COMPLETED: "Завершён",
} as const;

export const paymentKindLabels = {
  ADVANCE: "Аванс",
  PARTIAL: "Частичная оплата",
  FINAL: "Полный расчёт",
} as const;

export const projectTemplates = [
  {
    id: "new-site",
    title: "Новый сайт",
    plannedMinutes: 2_400,
    notes: "Согласовать структуру, материалы и порядок приёмки до начала работ.",
    tasks: [
      "Собрать требования",
      "Согласовать структуру",
      "Подготовить макет",
      "Проверить перед запуском",
    ],
  },
  {
    id: "site-move",
    title: "Перенос сайта",
    plannedMinutes: 900,
    notes: "Перед переносом проверить резервную копию и доступность домена.",
    tasks: [
      "Проверить текущий сайт",
      "Подготовить резервную копию",
      "Перенести и проверить",
      "Передать доступы клиенту",
    ],
  },
  {
    id: "support",
    title: "Техническая задача",
    plannedMinutes: 240,
    notes: "Зафиксировать исходное состояние и согласовать ожидаемый результат.",
    tasks: ["Уточнить задачу", "Согласовать оценку", "Выполнить работу", "Проверить результат"],
  },
] as const;

export const formatSamuraiMoney = (kopecks: string | bigint) =>
  new Intl.NumberFormat("ru-RU", {
    style: "currency",
    currency: "RUB",
    maximumFractionDigits: 2,
  }).format(Number(kopecks) / 100);

export const rublesToKopecks = (value: string) => {
  const normalized = value.trim().replace(",", ".");
  if (!/^\d+(?:\.\d{1,2})?$/u.test(normalized)) return null;
  const [rubles = "0", kopecks = ""] = normalized.split(".");
  const amount = BigInt(rubles) * 100n + BigInt(kopecks.padEnd(2, "0"));
  return amount >= 0n && amount.toString().length <= 16 ? amount.toString() : null;
};

export const formatSamuraiDate = (value: string | null | undefined) =>
  value
    ? new Date(value).toLocaleDateString("ru-RU", {
        day: "numeric",
        month: "short",
        year: "numeric",
      })
    : "Без срока";

export const formatSamuraiDateTime = (value: string | null | undefined) =>
  value
    ? new Date(value).toLocaleString("ru-RU", { dateStyle: "short", timeStyle: "short" })
    : "Не назначено";

export const toDateTimeLocalValue = (value: string | null | undefined) => {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return new Date(date.getTime() - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
};

export const fromDateTimeLocalValue = (value: string) =>
  value ? new Date(value).toISOString() : null;

export const toDateInputValue = (value: string | null | undefined) => {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return new Date(date.getTime() - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 10);
};

export const fromDateInputValue = (value: string) =>
  value ? new Date(`${value}T12:00:00`).toISOString() : null;

export const getProjectPaidKopecks = (project: SamuraiWorkspaceProject) =>
  project.details.payments.reduce((sum, payment) => sum + BigInt(payment.amountKopecks), 0n);

export const getProjectBalanceKopecks = (project: SamuraiWorkspaceProject) =>
  BigInt(project.totalKopecks) - getProjectPaidKopecks(project);

export const getProjectExpenseKopecks = (project: SamuraiWorkspaceProject) =>
  project.details.expenses.reduce((sum, expense) => sum + BigInt(expense.amountKopecks), 0n);

export const getProjectMarginKopecks = (project: SamuraiWorkspaceProject) =>
  BigInt(project.totalKopecks) - getProjectExpenseKopecks(project);

export const getNextRenewalDate = (renewal: SamuraiWorkspaceClientDetails["renewals"][number]) => {
  const dueAt = new Date(renewal.dueAt);
  const daysRemaining = Math.ceil((dueAt.getTime() - Date.now()) / 86_400_000);
  return { dueAt, daysRemaining };
};

export const sortProjectsByPriority = (projects: readonly SamuraiWorkspaceProject[]) =>
  [...projects].sort((left, right) => {
    const leftDate = left.nextActionAt ?? left.deadlineAt;
    const rightDate = right.nextActionAt ?? right.deadlineAt;
    return (
      (leftDate ? Date.parse(leftDate) : Number.POSITIVE_INFINITY) -
        (rightDate ? Date.parse(rightDate) : Number.POSITIVE_INFINITY) ||
      left.title.localeCompare(right.title, "ru")
    );
  });
