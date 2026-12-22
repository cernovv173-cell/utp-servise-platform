import { describe, expect, it } from "vitest";

import type { CustomerServicePrice } from "@/lib/api";

import { filterServicePrices, getServiceDeviceLabels } from "./service-catalog-model";

const prices: CustomerServicePrice[] = [
  {
    id: "laptop-cleaning",
    name: "Чистка ноутбука от пыли",
    unitPriceRub: 650,
    deviceTypes: ["LAPTOP"],
    serviceCategory: null,
  },
  {
    id: "windows",
    name: "Установка Windows 11",
    unitPriceRub: 2700,
    deviceTypes: ["COMPUTER", "LAPTOP", "MONOBLOCK"],
    serviceCategory: "SOFTWARE",
  },
  {
    id: "pc-battery",
    name: "Замена батарейки на материнской плате",
    unitPriceRub: 350,
    deviceTypes: ["COMPUTER"],
    serviceCategory: null,
  },
];

describe("service catalog filters", () => {
  it("shows every active price by default", () => {
    expect(filterServicePrices(prices, "ALL", "")).toEqual(prices);
  });

  it("filters by device and by software category", () => {
    expect(filterServicePrices(prices, "LAPTOP", "").map(({ id }) => id)).toEqual([
      "laptop-cleaning",
      "windows",
    ]);
    expect(filterServicePrices(prices, "SOFTWARE", "").map(({ id }) => id)).toEqual(["windows"]);
  });

  it("combines a case-insensitive search with the selected filter", () => {
    expect(filterServicePrices(prices, "LAPTOP", "  ЧИСТКА ").map(({ id }) => id)).toEqual([
      "laptop-cleaning",
    ]);
    expect(filterServicePrices(prices, "ALL", "неизвестная услуга")).toEqual([]);
  });

  it("returns readable device labels in a consistent order", () => {
    expect(getServiceDeviceLabels(["MONOBLOCK", "COMPUTER", "LAPTOP"])).toEqual([
      "Компьютер",
      "Ноутбук",
      "Моноблок",
    ]);
  });
});
