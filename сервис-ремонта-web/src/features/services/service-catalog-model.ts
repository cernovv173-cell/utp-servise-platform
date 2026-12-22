import type { CustomerServicePrice, RepairDeviceType, StoredRepairDeviceType } from "@/lib/api";

export const serviceCatalogFilters = [
  { value: "ALL", label: "Все услуги" },
  { value: "COMPUTER", label: "Компьютеры" },
  { value: "LAPTOP", label: "Ноутбуки" },
  { value: "MONOBLOCK", label: "Моноблоки" },
  { value: "SOFTWARE", label: "Программы" },
] as const;

export type ServiceCatalogFilter = (typeof serviceCatalogFilters)[number]["value"];

const deviceLabels: Record<RepairDeviceType, string> = {
  COMPUTER: "Компьютер",
  LAPTOP: "Ноутбук",
  MONOBLOCK: "Моноблок",
};

const deviceOrder: RepairDeviceType[] = ["COMPUTER", "LAPTOP", "MONOBLOCK"];

export const getServiceDeviceLabels = (deviceTypes: StoredRepairDeviceType[]) =>
  deviceOrder.filter((type) => deviceTypes.includes(type)).map((type) => deviceLabels[type]);

export const filterServicePrices = (
  prices: CustomerServicePrice[],
  filter: ServiceCatalogFilter,
  searchTerm: string,
): CustomerServicePrice[] => {
  const normalizedSearch = searchTerm.trim().toLocaleLowerCase("ru-RU");

  return prices.filter((price) => {
    const matchesFilter =
      filter === "ALL" ||
      (filter === "SOFTWARE"
        ? price.serviceCategory === "SOFTWARE"
        : price.deviceTypes.includes(filter));
    const matchesSearch = price.name.toLocaleLowerCase("ru-RU").includes(normalizedSearch);

    return matchesFilter && matchesSearch;
  });
};

export const formatServicePrice = (value: number) => `${value.toLocaleString("ru-RU")} ₽`;
