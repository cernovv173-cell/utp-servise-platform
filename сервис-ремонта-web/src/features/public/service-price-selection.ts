/**
 * Popular works shown on the guest home page. Only names that exist in the active
 * public service catalog are used, so the page never shows an unpublished service.
 */
export const featuredHomeServiceNames = [
  "Диагностика ПК",
  "Диагностика ноутбука",
  "Чистка ноутбука от пыли",
  "Замена матрицы ноутбука",
  "Замена блока питания",
  "Установка Windows 11",
  "Замена термопасты в ноутбуке",
  "Сборка ПК под заказ",
  "Клонирование диска",
  "Вызов к заказчику",
] as const;

const minimumFeaturedServices = 3;

export const pickHomeServices = <T extends { name: string }>(services: T[], limit = 10): T[] => {
  const byName = new Map(services.map((service) => [service.name, service]));
  const featured = featuredHomeServiceNames
    .map((name) => byName.get(name))
    .filter((service): service is T => Boolean(service));
  const selected = featured.length >= minimumFeaturedServices ? featured : services;
  return selected.slice(0, limit);
};
