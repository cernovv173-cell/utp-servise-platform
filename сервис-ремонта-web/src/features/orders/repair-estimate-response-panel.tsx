import { useMutation } from "@tanstack/react-query";
import { Phone } from "lucide-react";
import { useEffect, useState } from "react";
import { toast } from "sonner";

import { useAuth } from "@/features/auth/auth-context";
import { hasPermission } from "@/features/auth/staff-access";

import { type RepairEstimate, type RepairOrder, reviewRepairEstimate } from "@/lib/api";

const callOutcomeLabels: Record<
  NonNullable<RepairEstimate["callHistory"]>[number]["outcome"],
  string
> = {
  APPROVED: "Согласовано по телефону",
  DECLINED: "Клиент отказался",
  NO_ANSWER: "Клиент не ответил — ремонт на паузе",
  CALLBACK_LATER: "Нужно перезвонить позже",
};

export const RepairEstimateResponsePanel = ({
  order,
  estimate,
  token,
  onRefresh,
}: {
  order: RepairOrder;
  estimate: RepairEstimate;
  token: string;
  onRefresh: () => Promise<unknown>;
}) => {
  const { user } = useAuth();
  const [now, setNow] = useState(() => Date.now());
  const [note, setNote] = useState("");
  const [phoneConsentConfirmed, setPhoneConsentConfirmed] = useState(false);
  const submittedAt = new Date(estimate.submittedAt).getTime();
  const callRequired = now - submittedAt >= 60 * 60 * 1_000;
  const isFullAdministrator = user?.role === "ADMIN" && !user.isAdminAssistant;
  const isAssignedTechnician =
    user?.role === "TECHNICIAN" &&
    hasPermission(user, "repairs") &&
    order.assignedTechnicianId === user.id;
  const canRecordPhoneResponse =
    (isFullAdministrator || isAssignedTechnician) &&
    ["ASSIGNED", "IN_PROGRESS"].includes(order.status);
  const canRespondAsCustomer = user?.role === "CUSTOMER";

  useEffect(() => {
    const interval = window.setInterval(() => setNow(Date.now()), 30_000);
    return () => window.clearInterval(interval);
  }, []);

  const review = useMutation({
    mutationFn: ({
      decision,
      approvalMethod,
    }: {
      decision: "APPROVED" | "DECLINED" | "NO_ANSWER" | "CALLBACK_LATER";
      approvalMethod: "PHONE" | "CUSTOMER_PORTAL";
    }) =>
      reviewRepairEstimate(
        token,
        order.id,
        estimate.id,
        decision,
        note.trim() || undefined,
        approvalMethod,
      ),
    onSuccess: async (_result, variables) => {
      const messages: Record<typeof variables.decision, string> = {
        APPROVED:
          variables.approvalMethod === "PHONE"
            ? "Согласие по звонку записано."
            : "Смета согласована.",
        DECLINED: "Отказ клиента записан. Новые работы не добавлены.",
        NO_ANSWER: "Звонок записан. Ремонт остаётся на паузе до ответа клиента.",
        CALLBACK_LATER: "Повторный звонок отмечен. Ремонт остаётся на паузе.",
      };
      toast.success(messages[variables.decision]);
      setNote("");
      setPhoneConsentConfirmed(false);
      await onRefresh();
    },
    onError: (error) =>
      toast.error(error instanceof Error ? error.message : "Не удалось сохранить ответ по смете."),
  });

  const submit = (
    decision: "APPROVED" | "DECLINED" | "NO_ANSWER" | "CALLBACK_LATER",
    approvalMethod: "PHONE" | "CUSTOMER_PORTAL",
  ) => review.mutate({ decision, approvalMethod });

  const phoneHref = order.contactPhone?.replace(/[^\d+]/g, "");

  return (
    <div className="mt-4 rounded-xl border border-amber-200 bg-white p-4 dark:border-amber-900 dark:bg-slate-950">
      <p className="text-sm font-semibold">Смета №{estimate.version}</p>
      <p className="mt-1 text-xs leading-5 text-slate-600 dark:text-slate-300">
        До ответа клиента ремонт приостановлен. Молчание не считается согласием.
      </p>

      {canRespondAsCustomer && (
        <div className="mt-3 flex flex-wrap gap-2">
          <button
            type="button"
            disabled={review.isPending}
            onClick={() => submit("APPROVED", "CUSTOMER_PORTAL")}
            className="min-h-10 rounded-lg bg-emerald-600 px-4 text-sm font-semibold text-white disabled:opacity-50"
          >
            Согласен с работами и суммой
          </button>
          <button
            type="button"
            disabled={review.isPending}
            onClick={() => submit("DECLINED", "CUSTOMER_PORTAL")}
            className="min-h-10 rounded-lg border border-rose-200 px-4 text-sm font-semibold text-rose-700 disabled:opacity-50 dark:border-rose-900 dark:text-rose-300"
          >
            Отклонить смету
          </button>
        </div>
      )}

      {canRecordPhoneResponse && !isFullAdministrator && (
        <>
          <label className="mt-3 flex items-start gap-2 text-xs leading-5">
            <input
              type="checkbox"
              checked={phoneConsentConfirmed}
              onChange={(event) => setPhoneConsentConfirmed(event.target.checked)}
              className="mt-1 size-4 shrink-0 accent-emerald-600"
            />
            Клиент явно подтвердил по телефону состав и сумму либо сообщил об отказе.
          </label>
          <div className="mt-3 flex flex-wrap gap-2">
            <button
              type="button"
              disabled={review.isPending || !phoneConsentConfirmed}
              onClick={() => submit("APPROVED", "PHONE")}
              className="min-h-10 rounded-lg bg-emerald-600 px-4 text-sm font-semibold text-white disabled:opacity-50"
            >
              Согласовано с клиентом по телефону
            </button>
            <button
              type="button"
              disabled={review.isPending || !phoneConsentConfirmed}
              onClick={() => submit("DECLINED", "PHONE")}
              className="min-h-10 rounded-lg border border-rose-200 px-4 text-sm font-semibold text-rose-700 disabled:opacity-50 dark:border-rose-900 dark:text-rose-300"
            >
              Клиент отказался
            </button>
          </div>
        </>
      )}

      {canRecordPhoneResponse && isFullAdministrator && callRequired && (
        <div className="mt-3 grid gap-3">
          {phoneHref ? (
            <a
              href={`tel:${phoneHref}`}
              className="inline-flex min-h-10 w-fit items-center gap-2 rounded-lg border border-blue-300 px-4 text-sm font-semibold text-blue-700 dark:border-blue-800 dark:text-blue-200"
            >
              <Phone size={16} aria-hidden="true" /> Позвонить клиенту · {order.contactPhone}
            </a>
          ) : (
            <p className="text-xs text-amber-700 dark:text-amber-300">
              В заявке не указан номер телефона клиента.
            </p>
          )}
          <label className="grid gap-1 text-xs font-medium">
            Примечание к звонку (необязательно)
            <textarea
              value={note}
              onChange={(event) => setNote(event.target.value)}
              maxLength={500}
              rows={2}
              className="rounded-lg border border-slate-200 bg-white p-3 text-sm font-normal dark:border-slate-700 dark:bg-slate-900"
            />
          </label>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              disabled={review.isPending}
              onClick={() => submit("APPROVED", "PHONE")}
              className="min-h-10 rounded-lg bg-emerald-600 px-4 text-sm font-semibold text-white disabled:opacity-50"
            >
              Согласовано с клиентом по звонку
            </button>
            <button
              type="button"
              disabled={review.isPending}
              onClick={() => submit("DECLINED", "PHONE")}
              className="min-h-10 rounded-lg border border-rose-200 px-4 text-sm font-semibold text-rose-700 disabled:opacity-50 dark:border-rose-900 dark:text-rose-300"
            >
              Клиент отказался
            </button>
            <button
              type="button"
              disabled={review.isPending}
              onClick={() => submit("NO_ANSWER", "PHONE")}
              className="min-h-10 rounded-lg border border-slate-300 px-4 text-sm font-semibold disabled:opacity-50 dark:border-slate-700"
            >
              Не ответил — оставить на паузе
            </button>
            <button
              type="button"
              disabled={review.isPending}
              onClick={() => submit("CALLBACK_LATER", "PHONE")}
              className="min-h-10 rounded-lg border border-slate-300 px-4 text-sm font-semibold disabled:opacity-50 dark:border-slate-700"
            >
              Перезвонить позже
            </button>
          </div>
        </div>
      )}

      {canRecordPhoneResponse && isFullAdministrator && !callRequired && (
        <p className="mt-3 text-xs text-slate-500">
          Через час без ответа задача на звонок появится администратору. Сейчас осталось примерно{" "}
          {Math.max(1, Math.ceil((60 * 60 * 1_000 - (now - submittedAt)) / 60_000))} мин.
        </p>
      )}

      {estimate.callHistory && estimate.callHistory.length > 0 && (
        <ul className="mt-4 grid gap-2 border-t border-slate-100 pt-3 text-xs dark:border-slate-800">
          {[...estimate.callHistory]
            .reverse()
            .slice(0, 5)
            .map((attempt, index) => (
              <li key={`${attempt.createdAt}-${index}`}>
                <span className="font-semibold">{callOutcomeLabels[attempt.outcome]}</span>
                {" · "}
                {attempt.actorName}
                {" · "}
                {new Date(attempt.createdAt).toLocaleString("ru-RU")}
                {attempt.note ? ` · ${attempt.note}` : ""}
              </li>
            ))}
        </ul>
      )}
    </div>
  );
};
