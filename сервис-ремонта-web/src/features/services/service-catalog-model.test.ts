import { describe, expect, it } from "vitest";

import type { PublicService } from "@/lib/api";

import { filterServices, getServiceDeviceLabels } from "./service-catalog-model";

const services: PublicService[] = [
  {
    id: "laptop-cleaning",
    name: "Чистка ноутбука от пыли",
    deviceTypes: ["LAPTOP"],
    serviceCategory: null,
  },
  {
    id: "windows",
    name: "Установка Windows 11",
    deviceTypes: ["COMPUTER", "LAPTOP", "MONOBLOCK"],
    serviceCategory: "SOFTWARE",
  },
  {
    id: "pc-battery",
    name: "Замена батарейки на материнской плате",
    deviceTypes: ["COMPUTER"],
    serviceCategory: null,
  },
];

describe("service catalog filters", () => {
  it("shows every published service by default", () => {
    expect(filterServices(services, "ALL", "")).toEqual(services);
  });

  it("filters by device and by software category", () => {
    expect(filterServices(services, "LAPTOP", "").map(({ id }) => id)).toEqual([
      "laptop-cleaning",
      "windows",
    ]);
    expect(filterServices(services, "SOFTWARE", "").map(({ id }) => id)).toEqual(["windows"]);
  });

  it("combines a case-insensitive search with the selected filter", () => {
    expect(filterServices(services, "LAPTOP", "  ЧИСТКА ").map(({ id }) => id)).toEqual([
      "laptop-cleaning",
    ]);
    expect(filterServices(services, "ALL", "неизвестная услуга")).toEqual([]);
  });

  it("returns readable device labels in a consistent order", () => {
    expect(getServiceDeviceLabels(["MONOBLOCK", "COMPUTER", "LAPTOP"])).toEqual([
      "Компьютер",
      "Ноутбук",
      "Моноблок",
    ]);
  });
});
