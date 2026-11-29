import { repairDeviceTypeLabel } from "@/features/catalog/catalog-model";

import type { RepairOrder, RepairReceipt } from "@/lib/api";

export type RepairReceiptOrderDetails = Pick<
  RepairOrder,
  "serviceNumber" | "deviceType" | "deviceBrand" | "deviceModel"
>;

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

export const getRepairReceiptDocumentModel = (
  order: RepairReceiptOrderDetails,
  receipt: RepairReceipt,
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
  };
};

export type RepairReceiptDocumentModel = ReturnType<typeof getRepairReceiptDocumentModel>;
