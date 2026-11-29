import { useMutation } from "@tanstack/react-query";
import { useState } from "react";
import { toast } from "sonner";

import { useAuth } from "@/features/auth/auth-context";
import { hasPermission, isFullAdministrator } from "@/features/auth/staff-access";

import {
  type RepairDeliveryChecklist,
  type RepairOrder,
  saveRepairCompletionChecklist,
  saveRepairDeliveryChecklist,
} from "@/lib/api";

type ChecklistChoice = boolean | null;

const deliveryRows: { key: keyof RepairDeliveryChecklist; label: string }[] = [
  { key: "devicePowersOn", label: "Устройство включается" },
  { key: "basicFunctionsChecked", label: "Основные функции проверены" },
  { key: "accessoriesMatched", label: "Комплектность сверена с актом приёма" },
  { key: "appearanceReviewed", label: "Внешнее состояние проверено при выдаче" },
  { key: "warrantyCardIssued", label: "Гарантийный талон выдан" },
];

const emptyDeliveryChecklist: RepairDeliveryChecklist = {
  devicePowersOn: null,
  basicFunctionsChecked: null,
  accessoriesMatched: null,
  appearanceReviewed: null,
  warrantyCardIssued: null,
};

const ChoiceRow = ({
  label,
  value,
  disabled,
  onChange,
}: {
  label: string;
  value: ChecklistChoice;
  disabled: boolean;
  onChange: (value: ChecklistChoice) => void;
}) => (
  <li className="grid gap-2 rounded-xl border border-slate-200 p-3 sm:grid-cols-[minmax(0,1fr)_auto_auto] sm:items-center dark:border-slate-700">
    <span className="text-sm font-medium">{label}</span>
    <label className="inline-flex min-h-9 items-center gap-2 text-xs">
      <input
        type="checkbox"
        checked={value === true}
        disabled={disabled}
        onChange={(event) => onChange(event.target.checked ? true : null)}
        className="size-4 accent-emerald-600"
      />
      Выполнено
    </label>
    <label className="inline-flex min-h-9 items-center gap-2 text-xs">
      <input
        type="checkbox"
        checked={value === false}
        disabled={disabled}
        onChange={(event) => onChange(event.target.checked ? false : null)}
        className="size-4 accent-slate-600"
      />
      Не выполнено
    </label>
  </li>
);

export const RepairOrderChecklists = ({
  order,
  token,
  onRefresh,
}: {
  order: RepairOrder;
  token: string;
  onRefresh: () => Promise<unknown>;
}) => {
  const { user } = useAuth();
  const isStaff = user?.role === "ADMIN" || user?.role === "TECHNICIAN";
  const canEdit = Boolean(
    user &&
    (isFullAdministrator(user) ||
      (user.role === "TECHNICIAN" &&
        hasPermission(user, "repairs") &&
        order.assignedTechnicianId === user.id)),
  );
  const canEditDelivery = canEdit && order.status === "READY_FOR_PICKUP";
  const savedCompletion = order.completionChecklist ?? [];
  const savedCompletionById = new Map(
    savedCompletion.map((item) => [item.orderItemId, item.completed]),
  );
  const [completionDraft, setCompletionDraft] = useState(() =>
    order.items.map((item) => ({
      orderItemId: item.id,
      completed: savedCompletionById.get(item.id) ?? null,
    })),
  );
  const [deliveryDraft, setDeliveryDraft] = useState<
    Record<keyof RepairDeliveryChecklist, ChecklistChoice>
  >(() => ({ ...emptyDeliveryChecklist, ...order.deliveryChecklist }));
  const completionSave = useMutation({
    mutationFn: () =>
      saveRepairCompletionChecklist(
        token,
        order.id,
        completionDraft.map((item) => ({
          orderItemId: item.orderItemId,
          completed: item.completed === true,
        })),
      ),
    onSuccess: async () => {
      toast.success("Отчёт о выполненных работах сохранён.");
      await onRefresh();
    },
    onError: (error) =>
      toast.error(error instanceof Error ? error.message : "Не удалось сохранить отчёт."),
  });
  const deliverySave = useMutation({
    mutationFn: () =>
      saveRepairDeliveryChecklist(token, order.id, deliveryDraft as RepairDeliveryChecklist),
    onSuccess: async () => {
      toast.success("Чек-лист выдачи сохранён.");
      await onRefresh();
    },
    onError: (error) =>
      toast.error(error instanceof Error ? error.message : "Не удалось сохранить чек-лист выдачи."),
  });
  const canViewCompletion =
    order.items.length > 0 && (canEdit || savedCompletion.length > 0 || !isStaff);
  const canViewDelivery =
    Boolean(order.deliveryChecklist) || (canEdit && order.status === "READY_FOR_PICKUP");
  const completionComplete =
    completionDraft.length > 0 && completionDraft.every((item) => item.completed !== null);
  const deliveryComplete = Object.values(deliveryDraft).every((value) => value !== null);

  if (!canViewCompletion && !canViewDelivery) return null;

  return (
    <section className="mt-4 grid gap-4 rounded-2xl border border-emerald-200 bg-emerald-50/50 p-4 dark:border-emerald-900 dark:bg-emerald-950/15">
      {canViewCompletion && (
        <div className="grid gap-3">
          <div>
            <h3 className="text-sm font-semibold">Отчёт о ремонте</h3>
            <p className="mt-1 text-xs text-slate-600 dark:text-slate-300">
              Отметьте по каждой строке, выполнена работа или нет. Фото и свободный отчёт не нужны.
            </p>
          </div>
          <ul className="grid gap-2" aria-label="Выполненные и невыполненные работы">
            {order.items.map((item, index) => (
              <ChoiceRow
                key={item.id}
                label={`${item.name} · ${item.quantity} шт.`}
                value={completionDraft[index]?.completed ?? null}
                disabled={!canEdit}
                onChange={(value) =>
                  setCompletionDraft((current) =>
                    current.map((entry, entryIndex) =>
                      entryIndex === index ? { ...entry, completed: value } : entry,
                    ),
                  )
                }
              />
            ))}
          </ul>
          {canEdit && (
            <button
              type="button"
              disabled={!completionComplete || completionSave.isPending}
              onClick={() => completionSave.mutate()}
              className="min-h-10 w-fit rounded-lg bg-emerald-700 px-4 text-sm font-semibold text-white disabled:opacity-50"
            >
              {completionSave.isPending ? "Сохраняем…" : "Сохранить отчёт о ремонте"}
            </button>
          )}
        </div>
      )}

      {canViewDelivery && (
        <div className="grid gap-3 border-t border-emerald-200 pt-4 dark:border-emerald-900">
          <div>
            <h3 className="text-sm font-semibold">Проверка перед выдачей</h3>
            <p className="mt-1 text-xs text-slate-600 dark:text-slate-300">
              Список для проверки устройства и комплектности. Фотографии не требуются.
            </p>
          </div>
          <ul className="grid gap-2" aria-label="Чек-лист выдачи устройства">
            {deliveryRows.map((row) => (
              <ChoiceRow
                key={row.key}
                label={row.label}
                value={deliveryDraft[row.key]}
                disabled={!canEditDelivery}
                onChange={(value) =>
                  setDeliveryDraft((current) => ({ ...current, [row.key]: value }))
                }
              />
            ))}
          </ul>
          {canEditDelivery && (
            <button
              type="button"
              disabled={!deliveryComplete || deliverySave.isPending}
              onClick={() => deliverySave.mutate()}
              className="min-h-10 w-fit rounded-lg border border-emerald-700 px-4 text-sm font-semibold text-emerald-800 disabled:opacity-50 dark:border-emerald-700 dark:text-emerald-200"
            >
              {deliverySave.isPending ? "Сохраняем…" : "Сохранить чек-лист выдачи"}
            </button>
          )}
        </div>
      )}
    </section>
  );
};
