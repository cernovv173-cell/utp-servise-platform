import { useMutation } from "@tanstack/react-query";
import { useState } from "react";
import { toast } from "sonner";

import {
  type RepairOrder,
  markRepairPartsReceived,
  requestRepairPickupAppointment,
  saveRepairAppointment,
  setRepairPartsWait,
} from "@/lib/api";

const toLocalDateTime = (value: string | null | undefined): string => {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return new Date(date.getTime() - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
};

const toIsoDateTime = (value: string): string | null =>
  value ? new Date(value).toISOString() : null;

const formatDateTime = (value: string | null | undefined): string =>
  value ? new Date(value).toLocaleString("ru-RU") : "Не указано";

type LogisticsAction =
  | { kind: "parts-wait"; description: string; expectedAt: string | null }
  | { kind: "parts-received" }
  | { kind: "pickup-request"; requestedAt: string }
  | { kind: "appointment"; appointmentKind: "VISIT" | "PICKUP"; appointmentAt: string };

export const RepairOrderLogistics = ({
  order,
  token,
  isCustomer,
  canManage,
  onRefresh,
}: {
  order: RepairOrder;
  token: string;
  isCustomer: boolean;
  canManage: boolean;
  onRefresh: () => Promise<unknown>;
}) => {
  const [partDescription, setPartDescription] = useState(order.partsWaitDescription ?? "");
  const [partsExpectedAt, setPartsExpectedAt] = useState(toLocalDateTime(order.partsExpectedAt));
  const [visitAt, setVisitAt] = useState(
    toLocalDateTime(order.confirmedAppointmentAt ?? order.preferredAt),
  );
  const [pickupAt, setPickupAt] = useState(
    toLocalDateTime(order.pickupConfirmedAt ?? order.pickupRequestedAt),
  );

  const mutation = useMutation({
    mutationFn: (action: LogisticsAction) => {
      if (action.kind === "parts-wait")
        return setRepairPartsWait(token, order.id, action.description, action.expectedAt);
      if (action.kind === "parts-received") return markRepairPartsReceived(token, order.id);
      if (action.kind === "pickup-request")
        return requestRepairPickupAppointment(token, order.id, action.requestedAt);
      return saveRepairAppointment(token, order.id, action.appointmentKind, action.appointmentAt);
    },
    onSuccess: async (_result, action) => {
      toast.success("Информация по заявке обновлена.");
      if (action.kind === "parts-wait") {
        setPartDescription(action.description);
        setPartsExpectedAt(toLocalDateTime(action.expectedAt));
      }
      if (action.kind === "pickup-request") setPickupAt(toLocalDateTime(action.requestedAt));
      if (action.kind === "appointment") {
        if (action.appointmentKind === "VISIT") setVisitAt(toLocalDateTime(action.appointmentAt));
        else setPickupAt(toLocalDateTime(action.appointmentAt));
      }
      await onRefresh();
    },
    onError: (error) =>
      toast.error(error instanceof Error ? error.message : "Не удалось обновить заявку."),
  });

  const showVisit = Boolean(
    order.preferredAt && ["ASSIGNED", "IN_PROGRESS"].includes(order.status),
  );
  const showParts =
    order.status === "WAITING_FOR_PARTS" || (canManage && order.status === "IN_PROGRESS");
  const showPickup =
    (isCustomer && order.status === "READY_FOR_PICKUP") ||
    Boolean(order.pickupRequestedAt || order.pickupConfirmedAt);

  if (!showVisit && !showParts && !showPickup) return null;

  return (
    <section className="mt-3 grid gap-3 rounded-xl border border-slate-200 p-3 dark:border-slate-700">
      <h3 className="text-sm font-semibold">Запчасти и время визита</h3>

      {showVisit && (
        <div className="grid gap-2 rounded-lg bg-slate-50 p-3 text-sm dark:bg-slate-900">
          <p className="font-medium">Визит по заявке</p>
          <p className="text-xs text-slate-500">
            Клиент просил: {formatDateTime(order.preferredAt)}
            {order.confirmedAppointmentAt
              ? ` · Сервис подтвердил: ${formatDateTime(order.confirmedAppointmentAt)}`
              : " · Ожидает подтверждения сервиса"}
          </p>
          {canManage && (
            <form
              className="flex flex-wrap items-end gap-2"
              onSubmit={(event) => {
                event.preventDefault();
                const appointmentAt = toIsoDateTime(visitAt);
                if (appointmentAt)
                  mutation.mutate({ kind: "appointment", appointmentKind: "VISIT", appointmentAt });
              }}
            >
              <label className="grid gap-1 text-xs font-medium">
                Подтвердить или перенести на
                <input
                  required
                  type="datetime-local"
                  value={visitAt}
                  onChange={(event) => setVisitAt(event.target.value)}
                  className="h-10 rounded-lg border border-slate-300 bg-white px-2 dark:border-slate-700 dark:bg-slate-950"
                />
              </label>
              <button
                type="submit"
                disabled={mutation.isPending}
                className="min-h-10 rounded-lg bg-blue-600 px-3 text-xs font-semibold text-white disabled:opacity-50"
              >
                Сохранить время
              </button>
            </form>
          )}
        </div>
      )}

      {showParts && (
        <div className="grid gap-2 rounded-lg bg-slate-50 p-3 text-sm dark:bg-slate-900">
          <p className="font-medium">
            {order.status === "WAITING_FOR_PARTS" ? "Ожидание запчасти" : "Запчасть для ремонта"}
          </p>
          {order.status === "WAITING_FOR_PARTS" && (
            <p className="text-xs text-slate-500">
              {order.partsWaitDescription || "Какая запчасть ожидается, пока не указано."}
              {order.partsExpectedAt && ` · ожидается ${formatDateTime(order.partsExpectedAt)}`}
            </p>
          )}
          {canManage && order.status === "IN_PROGRESS" && (
            <form
              className="grid gap-2 sm:grid-cols-[1fr_auto_auto] sm:items-end"
              onSubmit={(event) => {
                event.preventDefault();
                mutation.mutate({
                  kind: "parts-wait",
                  description: partDescription,
                  expectedAt: toIsoDateTime(partsExpectedAt),
                });
              }}
            >
              <label className="grid gap-1 text-xs font-medium">
                Какая запчасть заказана
                <input
                  required
                  minLength={2}
                  maxLength={500}
                  value={partDescription}
                  onChange={(event) => setPartDescription(event.target.value)}
                  className="h-10 rounded-lg border border-slate-300 bg-white px-3 dark:border-slate-700 dark:bg-slate-950"
                />
              </label>
              <label className="grid gap-1 text-xs font-medium">
                Примерный срок
                <input
                  type="datetime-local"
                  value={partsExpectedAt}
                  onChange={(event) => setPartsExpectedAt(event.target.value)}
                  className="h-10 rounded-lg border border-slate-300 bg-white px-2 dark:border-slate-700 dark:bg-slate-950"
                />
              </label>
              <button
                type="submit"
                disabled={mutation.isPending}
                className="min-h-10 rounded-lg bg-blue-600 px-3 text-xs font-semibold text-white disabled:opacity-50"
              >
                Ожидать запчасть
              </button>
            </form>
          )}
          {canManage && order.status === "WAITING_FOR_PARTS" && (
            <button
              type="button"
              disabled={mutation.isPending}
              onClick={() => mutation.mutate({ kind: "parts-received" })}
              className="min-h-10 justify-self-start rounded-lg bg-blue-600 px-3 text-xs font-semibold text-white disabled:opacity-50"
            >
              Запчасть поступила — продолжить ремонт
            </button>
          )}
        </div>
      )}

      {showPickup && (
        <div className="grid gap-2 rounded-lg bg-slate-50 p-3 text-sm dark:bg-slate-900">
          <p className="font-medium">Получение готовой техники</p>
          {order.pickupRequestedAt && (
            <p className="text-xs text-slate-500">
              Клиент выбрал: {formatDateTime(order.pickupRequestedAt)}
              {order.pickupConfirmedAt
                ? ` · Сервис подтвердил: ${formatDateTime(order.pickupConfirmedAt)}`
                : " · Ожидает подтверждения сервиса"}
            </p>
          )}
          {isCustomer && order.status === "READY_FOR_PICKUP" && (
            <form
              className="flex flex-wrap items-end gap-2"
              onSubmit={(event) => {
                event.preventDefault();
                const requestedAt = toIsoDateTime(pickupAt);
                if (requestedAt) mutation.mutate({ kind: "pickup-request", requestedAt });
              }}
            >
              <label className="grid gap-1 text-xs font-medium">
                Удобное время получения
                <input
                  required
                  type="datetime-local"
                  value={pickupAt}
                  onChange={(event) => setPickupAt(event.target.value)}
                  className="h-10 rounded-lg border border-slate-300 bg-white px-2 dark:border-slate-700 dark:bg-slate-950"
                />
              </label>
              <button
                type="submit"
                disabled={mutation.isPending}
                className="min-h-10 rounded-lg bg-blue-600 px-3 text-xs font-semibold text-white disabled:opacity-50"
              >
                Запросить время
              </button>
            </form>
          )}
          {canManage && order.pickupRequestedAt && order.status === "READY_FOR_PICKUP" && (
            <form
              className="flex flex-wrap items-end gap-2"
              onSubmit={(event) => {
                event.preventDefault();
                const appointmentAt = toIsoDateTime(pickupAt);
                if (appointmentAt)
                  mutation.mutate({
                    kind: "appointment",
                    appointmentKind: "PICKUP",
                    appointmentAt,
                  });
              }}
            >
              <label className="grid gap-1 text-xs font-medium">
                Подтвердить или перенести на
                <input
                  required
                  type="datetime-local"
                  value={pickupAt}
                  onChange={(event) => setPickupAt(event.target.value)}
                  className="h-10 rounded-lg border border-slate-300 bg-white px-2 dark:border-slate-700 dark:bg-slate-950"
                />
              </label>
              <button
                type="submit"
                disabled={mutation.isPending}
                className="min-h-10 rounded-lg bg-blue-600 px-3 text-xs font-semibold text-white disabled:opacity-50"
              >
                Подтвердить время
              </button>
            </form>
          )}
        </div>
      )}
    </section>
  );
};
