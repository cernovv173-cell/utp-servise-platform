import { repairDeviceTypeLabel } from "@/features/catalog/catalog-model";

import type { CompanyInfo, RepairOrder, RepairReceipt, RepairWarranty } from "@/lib/api";

export type RepairReceiptOrderDetails = Pick<
  RepairOrder,
  | "serviceNumber"
  | "deviceType"
  | "deviceBrand"
  | "deviceModel"
  | "address"
  | "repairLocation"
  | "assignedTechnician"
  | "warranty"
>;

export type RepairReceiptContext = {
  company?: Pick<CompanyInfo, "name" | "address" | "requisites">;
  administratorName?: string | null;
};

export const repairReceiptPaymentMethodLabels: Record<
  NonNullable<RepairReceipt["paymentMethod"]>,
  string
> = {
  CASH: "Наличные",
  CARD_TERMINAL: "Карта через терминал",
  BANK_TRANSFER: "Банковский перевод",
  OTHER: "Другое",
};

export const formatRepairReceiptRubles = (amount: number) => `${amount.toLocaleString("ru-RU")} ₽`;

export const formatRepairReceiptDateTime = (value: string) =>
  new Date(value).toLocaleString("ru-RU", { dateStyle: "short", timeStyle: "short" });

const formatWarrantyDate = (value: string) => {
  const date = value.slice(0, 10);
  const [year, month, day] = date.split("-");
  return /^\d{4}-\d{2}-\d{2}$/u.test(date) ? `${day}.${month}.${year}` : date;
};

const formatWarrantyDuration = (days: number) => {
  if (days === 365 || days === 366) return "1 год";

  const remainder100 = days % 100;
  const remainder10 = days % 10;
  const unit =
    remainder100 >= 11 && remainder100 <= 14
      ? "дней"
      : remainder10 === 1
        ? "день"
        : remainder10 >= 2 && remainder10 <= 4
          ? "дня"
          : "дней";
  return `${days} ${unit}`;
};

const buildWarrantyDocument = (
  warranty: RepairWarranty | null | undefined,
  order: RepairReceiptOrderDetails,
) => {
  if (!warranty) return null;

  return {
    number: warranty.warrantyNumber,
    customerName: warranty.customerName,
    deviceDescription: [
      repairDeviceTypeLabel(warranty.deviceType),
      order.deviceBrand?.trim(),
      order.deviceModel?.trim(),
    ]
      .filter(Boolean)
      .join(" · "),
    repairSummary: warranty.repairSummary.trim() || "Работы указаны в заявке.",
    durationLabel: formatWarrantyDuration(warranty.warrantyDays),
    issuedAtLabel: formatWarrantyDate(warranty.issuedAt),
    expiresAtLabel: formatWarrantyDate(warranty.expiresAt),
    terms: warranty.terms.trim() || "Условия гарантии не указаны.",
  };
};

export const getRepairReceiptDocumentModel = (
  order: RepairReceiptOrderDetails,
  receipt: RepairReceipt,
  context: RepairReceiptContext = {},
) => {
  const isPaid = receipt.paymentStatus === "PAID";
  const deviceDescription = [
    repairDeviceTypeLabel(order.deviceType),
    order.deviceBrand?.trim(),
    order.deviceModel?.trim(),
  ]
    .filter(Boolean)
    .join(" · ");

  return {
    documentTitle: isPaid ? "Подтверждение оплаты сервису" : "Предварительный расчёт",
    documentNumber: receipt.receiptNumber,
    serviceNumber: receipt.serviceNumber,
    issuedAtLabel: formatRepairReceiptDateTime(receipt.issuedAt),
    customerName: receipt.customerName,
    customerPhone: receipt.customerPhone,
    customerAddress: order.address.trim() || "Не указан в заявке",
    serviceName: context.company?.name.trim() || "ЕНОТ СЕРВИС",
    serviceAddress: context.company?.address.trim() || "Не указан в настройках сервиса",
    companyRequisites: context.company?.requisites.trim() || "",
    technicianName: order.assignedTechnician?.displayName.trim() || "Не назначен",
    administratorName: context.administratorName?.trim() || "",
    deviceDescription,
    items: receipt.itemsSnapshot,
    totalRub: receipt.totalRub,
    bonusDiscountRub: receipt.bonusDiscountRub,
    bonusLineLabel: isPaid ? "Списано бонусных баллов" : "Предварительно учтено бонусами",
    amountRub: receipt.totalRub - receipt.bonusDiscountRub,
    amountLabel: isPaid ? "Фактически оплачено" : "Предварительно к оплате",
    statusLabel: isPaid ? "Оплачено" : "Ожидает оплаты",
    isPaid,
    paidAtLabel: receipt.paidAt ? formatRepairReceiptDateTime(receipt.paidAt) : null,
    paymentMethodLabel:
      isPaid && receipt.paymentMethod
        ? repairReceiptPaymentMethodLabels[receipt.paymentMethod]
        : null,
    warranty: buildWarrantyDocument(order.warranty, order),
  };
};

export type RepairReceiptDocumentModel = ReturnType<typeof getRepairReceiptDocumentModel>;
