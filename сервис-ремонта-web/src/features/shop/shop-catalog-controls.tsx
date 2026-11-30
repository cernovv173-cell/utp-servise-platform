import { Search, ShoppingCart } from "lucide-react";

import type { ShopCatalogFilters } from "./shop-catalog";
import { formatShopRub } from "./shop-format";

const kindOptions = [
  { value: "ALL", label: "Всё" },
  { value: "PRODUCT", label: "Товары" },
  { value: "CRAFT", label: "Ручная работа" },
] as const;

export const ShopCatalogControls = ({
  filters,
  onFiltersChange,
  itemCount,
  visibleCount,
  cartCount,
  cartSubtotal,
  onOpenCart,
}: {
  filters: ShopCatalogFilters;
  onFiltersChange: (filters: ShopCatalogFilters) => void;
  itemCount: number;
  visibleCount: number;
  cartCount: number;
  cartSubtotal: number;
  onOpenCart: () => void;
}) => {
  const hasActiveFilters =
    filters.query.trim().length > 0 ||
    filters.kind !== "ALL" ||
    filters.availability !== "ALL" ||
    filters.sort !== "NAME_ASC";

  return (
    <div className="mb-4 grid gap-3 rounded-2xl border border-slate-200 bg-white p-3 shadow-sm dark:border-[#405b9c]/40 dark:bg-[#0c142b]/90">
      <div className="flex flex-wrap gap-2">
        <label className="relative min-w-48 flex-1">
          <span className="sr-only">Поиск по названию или описанию</span>
          <Search
            size={17}
            className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-slate-400"
            aria-hidden="true"
          />
          <input
            type="search"
            value={filters.query}
            onChange={(event) => onFiltersChange({ ...filters, query: event.target.value })}
            placeholder="Найти товар или изделие"
            className="min-h-11 w-full rounded-xl border border-slate-200 bg-white pr-3 pl-10 text-sm outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-500/20 dark:border-slate-700 dark:bg-slate-950"
          />
        </label>
        <button
          type="button"
          onClick={onOpenCart}
          className="inline-flex min-h-11 items-center justify-center gap-2 rounded-xl border border-blue-200 bg-blue-50 px-3 text-sm font-semibold text-blue-800 transition hover:bg-blue-100 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600 dark:border-blue-900 dark:bg-blue-950/40 dark:text-cyan-200 dark:hover:bg-blue-950"
        >
          <ShoppingCart size={17} aria-hidden="true" />
          Корзина · {cartCount}
          <span className="hidden text-xs font-medium sm:inline">
            {formatShopRub(cartSubtotal)}
          </span>
        </button>
      </div>

      <div className="flex flex-wrap items-center gap-2" aria-label="Тип каталога">
        {kindOptions.map((option) => {
          const selected = filters.kind === option.value;
          return (
            <button
              key={option.value}
              type="button"
              aria-pressed={selected}
              onClick={() => onFiltersChange({ ...filters, kind: option.value })}
              className={`min-h-9 rounded-full border px-3 text-sm font-medium transition focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600 ${
                selected
                  ? "border-blue-600 bg-blue-600 text-white"
                  : "border-slate-200 text-slate-700 hover:bg-slate-50 dark:border-slate-700 dark:text-slate-200 dark:hover:bg-slate-800"
              }`}
            >
              {option.label}
            </button>
          );
        })}
      </div>

      <div className="grid gap-2 sm:grid-cols-[minmax(0,1fr)_minmax(0,1fr)_auto] sm:items-end">
        <label className="grid gap-1 text-xs font-medium text-slate-600 dark:text-slate-300">
          Наличие
          <select
            value={filters.availability}
            onChange={(event) =>
              onFiltersChange({
                ...filters,
                availability: event.target.value as ShopCatalogFilters["availability"],
              })
            }
            className="min-h-10 rounded-xl border border-slate-200 bg-white px-3 text-sm text-slate-900 outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-500/20 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
          >
            <option value="ALL">Любое</option>
            <option value="IN_STOCK">Есть в наличии</option>
            <option value="OUT_OF_STOCK">Нет в наличии</option>
            <option value="CHECK_REQUIRED">Нужно уточнить</option>
          </select>
        </label>
        <label className="grid gap-1 text-xs font-medium text-slate-600 dark:text-slate-300">
          Сортировка
          <select
            value={filters.sort}
            onChange={(event) =>
              onFiltersChange({
                ...filters,
                sort: event.target.value as ShopCatalogFilters["sort"],
              })
            }
            className="min-h-10 rounded-xl border border-slate-200 bg-white px-3 text-sm text-slate-900 outline-none focus:border-blue-500 focus:ring-2 focus:ring-blue-500/20 dark:border-slate-700 dark:bg-slate-950 dark:text-white"
          >
            <option value="NAME_ASC">По названию</option>
            <option value="PRICE_ASC">Сначала дешевле</option>
            <option value="PRICE_DESC">Сначала дороже</option>
          </select>
        </label>
        {hasActiveFilters && (
          <button
            type="button"
            onClick={() =>
              onFiltersChange({
                query: "",
                kind: "ALL",
                availability: "ALL",
                sort: "NAME_ASC",
              })
            }
            className="min-h-10 rounded-xl px-3 text-sm font-semibold text-blue-700 hover:bg-blue-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-600 dark:text-cyan-300 dark:hover:bg-blue-950/40"
          >
            Сбросить фильтры
          </button>
        )}
      </div>

      <p className="text-xs text-slate-500" aria-live="polite">
        {visibleCount === itemCount
          ? `В каталоге ${itemCount} позиций`
          : `Показано ${visibleCount} из ${itemCount}`}
      </p>
    </div>
  );
};
