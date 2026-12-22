import { describe, expect, it } from "vitest";

import {
  featuredHomeServiceNames,
  pickHomeServices,
} from "@/features/public/service-price-selection";

const service = (name: string) => ({ id: name, name });

describe("home service selection", () => {
  it("keeps the popular works in the configured order", () => {
    const services = featuredHomeServiceNames.map(service).reverse();

    expect(pickHomeServices(services).map((entry) => entry.name)).toEqual([
      ...featuredHomeServiceNames,
    ]);
  });

  it("skips names that are missing from the active service catalog", () => {
    const services = [
      service("Диагностика ПК"),
      service("Замена блока питания"),
      service("Установка Windows 11"),
      service("Установка Windows Server"),
    ];

    expect(pickHomeServices(services).map((entry) => entry.name)).toEqual([
      "Диагностика ПК",
      "Замена блока питания",
      "Установка Windows 11",
    ]);
  });

  it("falls back to the published catalog when popular works are unavailable", () => {
    const services = [service("Пайка деталей"), service("Разборка ноутбука")];

    expect(pickHomeServices(services).map((entry) => entry.name)).toEqual([
      "Пайка деталей",
      "Разборка ноутбука",
    ]);
  });

  it("respects the limit and empty responses", () => {
    const services = [
      service("Пайка деталей"),
      service("Разборка ноутбука"),
      service("Клонирование диска"),
      service("Установка драйверов"),
    ];

    expect(pickHomeServices(services, 3).map((entry) => entry.name)).toEqual([
      "Пайка деталей",
      "Разборка ноутбука",
      "Клонирование диска",
    ]);
    expect(pickHomeServices([], 10)).toEqual([]);
  });
});
