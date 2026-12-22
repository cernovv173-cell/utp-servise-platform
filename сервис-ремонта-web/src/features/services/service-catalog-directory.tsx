import { useQuery } from "@tanstack/react-query";
import { Search } from "lucide-react";

import { CUSTOMER_CATALOG_VISIBILITY_QUERY_KEY } from "@/features/catalog/catalog-visibility";
import {
  filterServicePrices,
  formatServicePrice,
  getServiceDeviceLabels,
  serviceCatalogFilters,
} from "@/features/services/service-catalog-model";
import type { ServiceCatalogFilter } from "@/features/services/service-catalog-model";

import { getCatalogVisibility, getPublicServicePrices } from "@/lib/api";

export const ServiceCatalogDirectory = ({
  filter,
  searchTerm,
  onFilterChange,
  onSearchChange,
}: {
  filter: ServiceCatalogFilter;
  searchTerm: string;
  onFilterChange: (filter: ServiceCatalogFilter) => void;
  onSearchChange: (searchTerm: string) => void;
}) => {
  const pricesQuery = useQuery({
    queryKey: ["public-service-prices"],
    queryFn: ({ signal }) => getPublicServicePrices(signal),
    staleTime: 60_000,
  });
  const visibilityQuery = useQuery({
    queryKey: CUSTOMER_CATALOG_VISIBILITY_QUERY_KEY,
    queryFn: ({ signal }) => getCatalogVisibility(signal),
  });
  const prices = pricesQuery.data?.prices ?? [];
  const visiblePrices = filterServicePrices(prices, filter, searchTerm);

  if (visibilityQuery.data?.servicesVisible === false) return null;

  return (
    <section
      id="price-list"
      aria-labelledby="service-catalog-title"
      className="border-y border-slate-200/70 bg-white/45 dark:border-[#26365f]/70 dark:bg-[#080e20]/30"
    >
      <div className="mx-auto max-w-7xl px-4 py-12 md:px-8">
        <div className="flex flex-col gap-5 md:flex-row md:items-end md:justify-between">
          <div className="max-w-2xl">
            <p className="text-xs font-bold tracking-[0.18em] text-blue-600 uppercase dark:text-cyan-300">
              Действующий прайс
            </p>
            <h2 id="service-catalog-title" className="mt-2 text-3xl font-semibold tracking-tight">
              Все услуги и цены
            </h2>
            <p className="mt-2 text-sm leading-6 text-slate-500 dark:text-slate-400">
              Здесь собраны опубликованные работы сервиса. Стоимость сверена с прайсом; точный
              состав и итог согласуем после диагностики.
            </p>
          </div>
          <label className="relative block w-full md:max-w-sm">
            <span className="sr-only">Найти услугу</span>
            <Search
              size={18}
              aria-hidden="true"
              className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-slate-400"
            />
            <input
              type="search"
              value={searchTerm}
              onChange={(event) => onSearchChange(event.currentTarget.value)}
              placeholder="Например, чистка или Windows"
              className="min-h-12 w-full rounded-xl border border-slate-200 bg-white py-2 pr-4 pl-10 text-sm text-slate-900 transition outline-none placeholder:text-slate-400 focus:border-blue-500 focus:ring-2 focus:ring-blue-100 dark:border-[#405b9c]/50 dark:bg-[#0c142b] dark:text-white dark:focus:border-cyan-300 dark:focus:ring-cyan-300/10"
            />
          </label>
        </div>

        <div className="mt-5 flex flex-wrap gap-2" aria-label="Фильтр услуг">
          {serviceCatalogFilters.map((option) => {
            const selected = filter === option.value;
            return (
              <button
                key={option.value}
                type="button"
                aria-pressed={selected}
                onClick={() => onFilterChange(option.value)}
                className={`min-h-10 rounded-full border px-4 text-sm font-semibold transition focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-500 ${
                  selected
                    ? "border-blue-600 bg-blue-600 text-white dark:border-cyan-300 dark:bg-cyan-300 dark:text-slate-950"
                    : "border-slate-200 bg-white text-slate-600 hover:border-blue-300 hover:text-blue-700 dark:border-[#405b9c]/50 dark:bg-[#0c142b] dark:text-slate-300 dark:hover:border-cyan-300/50 dark:hover:text-cyan-200"
                }`}
              >
                {option.label}
              </button>
            );
          })}
        </div>

        <p className="mt-4 text-sm text-slate-500 dark:text-slate-400" aria-live="polite">
          {pricesQuery.isLoading
            ? "Загружаем опубликованный прайс…"
            : `Показано ${visiblePrices.length} из ${prices.length} услуг`}
        </p>

        {pricesQuery.isError ? (
          <div className="mt-4 rounded-2xl border border-rose-200 bg-rose-50 p-5 text-sm text-rose-800 dark:border-rose-300/20 dark:bg-rose-400/5 dark:text-rose-200">
            <p role="alert">Не удалось загрузить список услуг. Попробуйте ещё раз.</p>
            <button
              type="button"
              onClick={() => void pricesQuery.refetch()}
              className="mt-3 min-h-10 rounded-lg bg-rose-700 px-4 font-semibold text-white transition hover:bg-rose-800"
            >
              Повторить загрузку
            </button>
          </div>
        ) : pricesQuery.isLoading ? (
          <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3" aria-hidden="true">
            {Array.from({ length: 6 }, (_, index) => (
              <div
                key={index}
                className="h-32 animate-pulse rounded-2xl border border-slate-200 bg-white/70 dark:border-[#405b9c]/40 dark:bg-[#0c142b]/70"
              />
            ))}
          </div>
        ) : visiblePrices.length === 0 ? (
          <p className="mt-4 rounded-2xl border border-slate-200 bg-white/80 p-5 text-sm text-slate-600 dark:border-[#405b9c]/40 dark:bg-[#0c142b]/80 dark:text-slate-300">
            {prices.length === 0
              ? "В прайсе пока нет опубликованных услуг."
              : "По этому запросу ничего не найдено. Попробуйте изменить поиск или фильтр."}
          </p>
        ) : (
          <ul className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {visiblePrices.map((price) => (
              <li key={price.id}>
                <article className="flex h-full min-h-36 flex-col justify-between rounded-2xl border border-slate-200 bg-white/90 p-5 shadow-sm dark:border-[#405b9c]/40 dark:bg-[#0c142b]/90">
                  <div>
                    <h3 className="leading-6 font-semibold text-slate-900 dark:text-white">
                      {price.name}
                    </h3>
                    <ul className="mt-3 flex flex-wrap gap-1.5" aria-label="Подходит для">
                      {getServiceDeviceLabels(price.deviceTypes).map((label) => (
                        <li
                          key={label}
                          className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-600 dark:bg-[#17264b] dark:text-slate-300"
                        >
                          {label}
                        </li>
                      ))}
                      {price.serviceCategory === "SOFTWARE" && (
                        <li className="rounded-full bg-blue-50 px-2.5 py-1 text-xs font-medium text-blue-700 dark:bg-blue-400/10 dark:text-cyan-200">
                          Программное обеспечение
                        </li>
                      )}
                    </ul>
                  </div>
                  <p className="mt-4 flex items-baseline justify-between gap-3 border-t border-slate-100 pt-3 dark:border-[#26365f]">
                    <span className="text-xs text-slate-500 dark:text-slate-400">
                      Работа по прайсу
                    </span>
                    <strong className="text-lg font-semibold text-slate-950 tabular-nums dark:text-white">
                      {formatServicePrice(price.unitPriceRub)}
                    </strong>
                  </p>
                </article>
              </li>
            ))}
          </ul>
        )}
      </div>
    </section>
  );
};
