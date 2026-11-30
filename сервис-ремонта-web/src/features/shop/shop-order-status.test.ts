import { describe, expect, it } from "vitest";

import { getCustomerShopOrderStatusLabel } from "./shop-order-status";

const status = (overrides: Partial<Parameters<typeof getCustomerShopOrderStatusLabel>[0]> = {}) =>
  getCustomerShopOrderStatusLabel({
    status: "PENDING",
    deliveryMethod: "PICKUP",
    deliveryFeeRub: null,
    deliveryWindow: null,
    deliveryOfferAcceptedAt: null,
    ...overrides,
  });

describe("customer shop order status", () => {
  it("explains pending pickup and courier steps", () => {
    expect(status()).toBe("Проверяем наличие");
    expect(status({ deliveryMethod: "COURIER" })).toBe("Уточняем условия доставки");
    expect(
      status({
        deliveryMethod: "COURIER",
        deliveryFeeRub: 350,
        deliveryWindow: "Завтра после 16:00",
      }),
    ).toBe("Ожидает вашего согласия по доставке");
    expect(
      status({ deliveryMethod: "COURIER", deliveryOfferAcceptedAt: "2026-11-30T10:00:00.000Z" }),
    ).toBe("Согласие получено · проверяем наличие");
  });

  it("distinguishes ready, delivered, picked-up, and cancelled orders", () => {
    expect(status({ status: "CONFIRMED" })).toBe("Готов к получению");
    expect(status({ status: "CONFIRMED", deliveryMethod: "COURIER" })).toBe(
      "Доставка подтверждена",
    );
    expect(status({ status: "COMPLETED" })).toBe("Выдан");
    expect(status({ status: "COMPLETED", deliveryMethod: "COURIER" })).toBe("Доставлен");
    expect(status({ status: "CANCELLED" })).toBe("Отменён");
  });
});
