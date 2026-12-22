import type { PublicService, RepairDeviceType, StoredRepairDeviceType } from "@/lib/api";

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

export const filterServices = (
  services: PublicService[],
  filter: ServiceCatalogFilter,
  searchTerm: string,
): PublicService[] => {
  const normalizedSearch = searchTerm.trim().toLocaleLowerCase("ru-RU");

  return services.filter((service) => {
    const matchesFilter =
      filter === "ALL" ||
      (filter === "SOFTWARE"
        ? service.serviceCategory === "SOFTWARE"
        : service.deviceTypes.includes(filter));
    const matchesSearch = service.name.toLocaleLowerCase("ru-RU").includes(normalizedSearch);

    return matchesFilter && matchesSearch;
  });
};
