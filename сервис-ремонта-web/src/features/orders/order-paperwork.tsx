import { useMutation, useQueryClient } from "@tanstack/react-query";
import { FileText, Printer, ShieldCheck } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";

import { Modal, ModalContent, ModalDescription, ModalHeader, ModalTitle } from "@/components/modal";

import { repairDeviceTypeLabel } from "@/features/catalog/catalog-model";
import { type OrderDocumentKind, printOrderDocument } from "@/features/orders/order-document-print";

import {
  type RepairIntakeChecklist,
  type RepairOrder,
  type RepairOrderIntake,
  saveOrderIntake,
} from "@/lib/api";

const defaults = (intake: RepairOrderIntake | null | undefined) => ({
  checklist: intake?.checklist ?? emptyIntakeChecklist,
  serialNumber: intake?.serialNumber ?? "",
});

const emptyIntakeChecklist: RepairIntakeChecklist = {
  devicePowersOn: null,
  screenDamage: null,
  caseDamage: null,
  moistureSigns: null,
  chargerIncluded: null,
  powerCableIncluded: null,
  carryingCaseIncluded: null,
  otherAccessoriesIncluded: null,
};

const intakeChecklistRows: {
  key: keyof RepairIntakeChecklist;
  label: string;
  yesLabel: string;
  noLabel: string;
}[] = [
  { key: "devicePowersOn", label: "Устройство включается", yesLabel: "Да", noLabel: "Нет" },
  { key: "screenDamage", label: "Повреждения экрана", yesLabel: "Есть", noLabel: "Нет" },
  { key: "caseDamage", label: "Повреждения корпуса", yesLabel: "Есть", noLabel: "Нет" },
  { key: "moistureSigns", label: "Следы влаги или окисления", yesLabel: "Есть", noLabel: "Нет" },
  {
    key: "chargerIncluded",
    label: "Зарядное устройство",
    yesLabel: "Передано",
    noLabel: "Не передано",
  },
  {
    key: "powerCableIncluded",
    label: "Кабель питания",
    yesLabel: "Передан",
    noLabel: "Не передан",
  },
  {
    key: "carryingCaseIncluded",
    label: "Сумка или чехол",
    yesLabel: "Переданы",
    noLabel: "Не переданы",
  },
  {
    key: "otherAccessoriesIncluded",
    label: "Другие аксессуары",
    yesLabel: "Переданы",
    noLabel: "Не переданы",
  },
];

const deliveryChecklistRows: {
  key: keyof NonNullable<RepairOrder["deliveryChecklist"]>;
  label: string;
}[] = [
  { key: "devicePowersOn", label: "Устройство включается" },
  { key: "basicFunctionsChecked", label: "Основные функции проверены" },
  { key: "accessoriesMatched", label: "Комплектность сверена с актом приёма" },
  { key: "appearanceReviewed", label: "Внешнее состояние проверено при выдаче" },
  { key: "warrantyCardIssued", label: "Гарантийный талон выдан" },
];

const documentTabs = [
  ["intake", "Акт приёма"],
  ["work-order", "Заказ-наряд"],
  ["repair-report", "Отчёт и выдача"],
  ["warranty", "Гарантийный талон"],
] as const;

export const OrderPaperwork = ({
  order,
  token,
  canEditIntake,
}: {
  order: RepairOrder;
  token: string;
  canEditIntake: boolean;
}) => {
  const queryClient = useQueryClient();
  const isVisitOrder = (order.visitScenarioVersion ?? 0) > 0;
  const isOnsiteVisit = isVisitOrder && order.repairLocation === "CUSTOMER_ADDRESS";
  const [open, setOpen] = useState(false);
  const [documentSelection, setDocumentSelection] = useState<{
    orderId: string;
    isOnsiteVisit: boolean;
    kind: OrderDocumentKind;
  }>({
    orderId: order.id,
    isOnsiteVisit,
    kind: isOnsiteVisit ? "work-order" : "intake",
  });
  const document =
    documentSelection.orderId === order.id && documentSelection.isOnsiteVisit === isOnsiteVisit
      ? documentSelection.kind
      : isOnsiteVisit
        ? "work-order"
        : "intake";
  const setDocument = (kind: OrderDocumentKind) =>
    setDocumentSelection({ orderId: order.id, isOnsiteVisit, kind });
  const [previousIntake, setPreviousIntake] = useState(order.intake);
  const [draft, setDraft] = useState(() => defaults(order.intake));
  if (previousIntake !== order.intake) {
    setPreviousIntake(order.intake);
    setDraft(defaults(order.intake));
  }
  const invalidateOrders = () => queryClient.invalidateQueries({ queryKey: ["orders", token] });
  const save = useMutation({
    mutationFn: () =>
      saveOrderIntake(token, order.id, {
        checklist: draft.checklist,
        serialNumber: draft.serialNumber,
      }),
    onSuccess: async () => {
      toast.success("Акт приёма сохранён.");
      await invalidateOrders();
    },
    onError: () => toast.error("Не удалось сохранить акт приёма. Проверьте отметки и повторите."),
  });
  const print = (kind: OrderDocumentKind) => {
    void printOrderDocument(kind, order, order.intake ?? null, order.warranty ?? null).catch(
      (error: unknown) => {
        toast.error(
          error instanceof Error ? error.message : "Не удалось подготовить документ к печати.",
        );
      },
    );
  };
  const inputClass =
    "min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm dark:border-slate-700 dark:bg-slate-950";

  return (
    <Modal open={open} onOpenChange={setOpen}>
      <button
        type="button"
        onClick={() => setOpen(true)}
        className="inline-flex min-h-9 items-center gap-2 rounded-lg border border-slate-200 px-3 text-xs font-semibold dark:border-slate-700"
      >
        <FileText size={15} aria-hidden="true" />
        Документы
      </button>
      <ModalContent className="max-w-3xl dark:border-slate-700 dark:bg-slate-900 dark:text-white">
        <ModalHeader>
          <ModalTitle>Документы · {order.serviceNumber}</ModalTitle>
          <ModalDescription className="dark:text-slate-400">
            {isOnsiteVisit
              ? "Для выездной заявки акт приёма-передачи не оформляется. Здесь доступны заказ-наряд, отчёт и гарантийный талон."
              : "Акт приёма, отчёт о ремонте и выдача — только списки с отметками. Фотографии в эти документы не добавляются."}
          </ModalDescription>
        </ModalHeader>
        <div className="mt-4 flex flex-wrap gap-2" role="tablist" aria-label="Документы заявки">
          {documentTabs
            .filter(([value]) => !isOnsiteVisit || value !== "intake")
            .map(([value, label]) => (
              <button
                key={value}
                type="button"
                role="tab"
                aria-selected={document === value}
                onClick={() => setDocument(value)}
                className={`min-h-10 rounded-lg border px-3 text-sm font-medium ${document === value ? "border-cyan-400 bg-cyan-50 text-cyan-900 dark:bg-cyan-950/50 dark:text-cyan-100" : "border-slate-200 dark:border-slate-700"}`}
              >
                {label}
              </button>
            ))}
        </div>

        {!isOnsiteVisit && document === "intake" && (
          <section className="mt-4 grid gap-4">
            <p className="text-xs leading-5 text-slate-500">
              Для каждой строки отметьте один вариант. Неотмеченная строка считается непроверенной.
              Фото и свободные описания в акт не добавляются.
            </p>
            <ul className="grid gap-2" aria-label="Состояние и комплектность при приёме">
              {intakeChecklistRows.map((row) => {
                const value = draft.checklist[row.key];
                const setValue = (next: boolean | null) =>
                  setDraft((current) => ({
                    ...current,
                    checklist: { ...current.checklist, [row.key]: next },
                  }));
                return (
                  <li
                    key={row.key}
                    className="grid gap-2 rounded-xl border border-slate-200 p-3 sm:grid-cols-[minmax(0,1fr)_auto_auto] sm:items-center dark:border-slate-700"
                  >
                    <span className="text-sm font-medium">{row.label}</span>
                    <label className="inline-flex min-h-9 items-center gap-2 text-xs">
                      <input
                        type="checkbox"
                        checked={value === true}
                        disabled={!canEditIntake}
                        onChange={(event) => setValue(event.target.checked ? true : null)}
                        className="size-4 accent-blue-600"
                      />
                      {row.yesLabel}
                    </label>
                    <label className="inline-flex min-h-9 items-center gap-2 text-xs">
                      <input
                        type="checkbox"
                        checked={value === false}
                        disabled={!canEditIntake}
                        onChange={(event) => setValue(event.target.checked ? false : null)}
                        className="size-4 accent-blue-600"
                      />
                      {row.noLabel}
                    </label>
                  </li>
                );
              })}
            </ul>
            <label className="grid gap-1 text-sm font-medium">
              Серийный номер
              <input
                value={draft.serialNumber}
                maxLength={160}
                disabled={!canEditIntake}
                onChange={(event) =>
                  setDraft((value) => ({ ...value, serialNumber: event.target.value }))
                }
                className={inputClass}
              />
            </label>
            <div className="flex flex-wrap gap-2">
              {canEditIntake && (
                <button
                  type="button"
                  disabled={save.isPending}
                  onClick={() => save.mutate()}
                  className="min-h-10 rounded-lg bg-blue-600 px-4 text-sm font-semibold text-white disabled:opacity-50"
                >
                  {save.isPending ? "Сохраняем…" : "Сохранить акт приёма"}
                </button>
              )}
              {order.intake && (
                <button
                  type="button"
                  onClick={() => print("intake")}
                  className="inline-flex min-h-10 items-center gap-2 rounded-lg border border-slate-200 px-4 text-sm font-medium dark:border-slate-700"
                >
                  <Printer size={15} aria-hidden="true" />
                  Печать акта
                </button>
              )}
            </div>
          </section>
        )}

        {document === "work-order" && (
          <section className="mt-4 grid gap-3 rounded-xl border border-slate-200 p-4 dark:border-slate-700">
            <h2 className="text-lg font-semibold">Заказ-наряд · {order.serviceNumber}</h2>
            <p className="text-sm text-slate-500">
              Клиент: {order.customer?.displayName ?? "—"} ·{" "}
              {order.contactPhone ?? "телефон не указан"}
            </p>
            <p className="text-sm">
              Устройство: {repairDeviceTypeLabel(order.deviceType)}
              {!isVisitOrder && ` · серийный номер: ${order.intake?.serialNumber ?? "не указан"}`}
            </p>
            <p className="text-sm">Заявленная неисправность: {order.problem}</p>
            <h3 className="font-semibold">Работы и материалы</h3>
            {order.items.length ? (
              <ul className="grid gap-2 text-sm">
                {order.items.map((item) => (
                  <li
                    key={item.id}
                    className="flex justify-between gap-3 border-b border-slate-100 pb-2 dark:border-slate-800"
                  >
                    <span>
                      {item.name} · {item.quantity} × {item.unitPriceRub} ₽
                    </span>
                    <b>{item.quantity * item.unitPriceRub} ₽</b>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="text-sm text-slate-500">Состав работ пока не указан.</p>
            )}
            {isVisitOrder ? (
              <p className="text-sm">
                Согласие клиента на перевозку:{" "}
                {order.visitPickupAgreedAt ? "подтверждено" : "не зафиксировано"}
              </p>
            ) : (
              <div className="grid gap-1 text-sm">
                <h3 className="font-semibold">Состояние и комплектность при приёме</h3>
                {intakeChecklistRows.map((row) => {
                  const value = order.intake?.checklist?.[row.key];
                  return (
                    <p key={row.key}>
                      {value === true ? "☑" : value === false ? "☒" : "☐"} {row.label}:{" "}
                      {value === true
                        ? row.yesLabel
                        : value === false
                          ? row.noLabel
                          : "не отмечено"}
                    </p>
                  );
                })}
              </div>
            )}
            <button
              type="button"
              onClick={() => print("work-order")}
              className="inline-flex min-h-10 w-fit items-center gap-2 rounded-lg border border-slate-200 px-4 text-sm font-medium dark:border-slate-700"
            >
              <Printer size={15} aria-hidden="true" />
              Печать заказ-наряда
            </button>
          </section>
        )}

        {document === "repair-report" && (
          <section className="mt-4 grid gap-4 rounded-xl border border-slate-200 p-4 dark:border-slate-700">
            <div>
              <h2 className="text-lg font-semibold">
                Отчёт о ремонте и выдаче · {order.serviceNumber}
              </h2>
              <p className="mt-1 text-sm text-slate-500">
                Список работ и проверок с отметками. Фотографии не требуются.
              </p>
            </div>
            <div className="grid gap-2">
              <h3 className="font-semibold">Работы и материалы</h3>
              {order.items.length ? (
                order.items.map((item) => {
                  const completed = order.completionChecklist?.find(
                    (entry) => entry.orderItemId === item.id,
                  )?.completed;
                  return (
                    <p key={item.id} className="text-sm">
                      {completed === undefined ? "☐" : completed ? "☑" : "☒"} {item.name} ·{" "}
                      {item.quantity} шт. ·{" "}
                      {completed === undefined
                        ? "не отмечено"
                        : completed
                          ? "выполнено"
                          : "не выполнено"}
                    </p>
                  );
                })
              ) : (
                <p className="text-sm text-slate-500">Работы пока не добавлены.</p>
              )}
            </div>
            <div className="grid gap-2">
              <h3 className="font-semibold">Проверка перед выдачей</h3>
              {deliveryChecklistRows.map((row) => {
                const value = order.deliveryChecklist?.[row.key];
                return (
                  <p key={row.key} className="text-sm">
                    {value === true ? "☑" : value === false ? "☒" : "☐"} {row.label}:{" "}
                    {value === true ? "Да" : value === false ? "Нет" : "не отмечено"}
                  </p>
                );
              })}
            </div>
            <button
              type="button"
              onClick={() => print("repair-report")}
              className="inline-flex min-h-10 w-fit items-center gap-2 rounded-lg border border-slate-200 px-4 text-sm font-medium dark:border-slate-700"
            >
              <Printer size={15} aria-hidden="true" /> Печать отчёта и выдачи
            </button>
          </section>
        )}

        {document === "warranty" && (
          <section className="mt-4 grid gap-3 rounded-xl border border-slate-200 p-4 dark:border-slate-700">
            {order.warranty ? (
              <>
                <h2 className="inline-flex items-center gap-2 text-lg font-semibold">
                  <ShieldCheck size={19} aria-hidden="true" />
                  Гарантийный талон {order.warranty.warrantyNumber}
                </h2>
                <p className="text-sm">Клиент: {order.warranty.customerName}</p>
                <p className="text-sm">
                  Устройство: {repairDeviceTypeLabel(order.warranty.deviceType)} · работы:{" "}
                  {order.warranty.repairSummary}
                </p>
                <p className="text-sm">
                  Срок:{" "}
                  {order.warranty.warrantyDays === 365 || order.warranty.warrantyDays === 366
                    ? "1 год"
                    : `${order.warranty.warrantyDays} дней`}{" "}
                  · до {new Date(order.warranty.expiresAt).toLocaleDateString("ru-RU")}
                </p>
                <p className="text-sm">
                  Выдан: {new Date(order.warranty.issuedAt).toLocaleDateString("ru-RU")}
                </p>
                <p className="text-sm whitespace-pre-wrap">Условия: {order.warranty.terms}</p>
                <button
                  type="button"
                  onClick={() => print("warranty")}
                  className="inline-flex min-h-10 w-fit items-center gap-2 rounded-lg border border-slate-200 px-4 text-sm font-medium dark:border-slate-700"
                >
                  <Printer size={15} aria-hidden="true" />
                  Печать талона
                </button>
              </>
            ) : (
              <p className="text-sm text-slate-500">
                Талон сформируется автоматически при выдаче заказа. Единый срок гарантии — 1 год.
              </p>
            )}
          </section>
        )}
      </ModalContent>
    </Modal>
  );
};
