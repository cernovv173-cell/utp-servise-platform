import type { ShopOrder } from "@/lib/api";

type CustomerOrderStatusContext = Pick<
  ShopOrder,
  "status" | "deliveryMethod" | "deliveryFeeRub" | "deliveryWindow" | "deliveryOfferAcceptedAt"
>;

export const getCustomerShopOrderStatusLabel = ({
  status,
  deliveryMethod,
  deliveryFeeRub,
  deliveryWindow,
  deliveryOfferAcceptedAt,
}: CustomerOrderStatusContext): string => {
  if (status === "CANCELLED") return "Отменён";
  if (status === "COMPLETED") return deliveryMethod === "COURIER" ? "Доставлен" : "Выдан";
  if (status === "CONFIRMED") {
    return deliveryMethod === "COURIER" ? "Доставка подтверждена" : "Готов к получению";
  }
  if (deliveryMethod !== "COURIER") return "Проверяем наличие";
  if (deliveryOfferAcceptedAt) return "Согласие получено · проверяем наличие";
  if (deliveryFeeRub !== null && deliveryWindow) return "Ожидает вашего согласия по доставке";
  return "Уточняем условия доставки";
};
