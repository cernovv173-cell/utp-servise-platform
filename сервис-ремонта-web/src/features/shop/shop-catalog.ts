import type { ShopCraftItem, ShopProduct, ShopProductAvailability } from "@/lib/api";

export type ShopCatalogItem =
  { kind: "PRODUCT"; product: ShopProduct } | { kind: "CRAFT"; craft: ShopCraftItem };

export type ShopCatalogFilters = {
  query: string;
  kind: "ALL" | "PRODUCT" | "CRAFT";
  availability: "ALL" | "IN_STOCK" | "OUT_OF_STOCK" | "CHECK_REQUIRED";
  sort: "NAME_ASC" | "PRICE_ASC" | "PRICE_DESC";
};

export const DEFAULT_SHOP_CATALOG_FILTERS: ShopCatalogFilters = {
  query: "",
  kind: "ALL",
  availability: "ALL",
  sort: "NAME_ASC",
};

const catalogCollator = new Intl.Collator("ru", { sensitivity: "base", numeric: true });

const getCatalogItemName = (item: ShopCatalogItem) =>
  item.kind === "PRODUCT" ? item.product.name : item.craft.title;

const getCatalogItemDescription = (item: ShopCatalogItem) =>
  item.kind === "PRODUCT" ? item.product.description : item.craft.description;

const getCatalogItemPrice = (item: ShopCatalogItem) =>
  item.kind === "PRODUCT" ? item.product.unitPriceRub : item.craft.priceRub;

const getCatalogItemAvailability = (item: ShopCatalogItem): ShopProductAvailability =>
  item.kind === "PRODUCT"
    ? item.product.availability
    : item.craft.stockQuantity > 0
      ? "IN_STOCK"
      : "OUT_OF_STOCK";

export const combineShopCatalog = (
  products: readonly ShopProduct[],
  crafts: readonly ShopCraftItem[],
): ShopCatalogItem[] =>
  [
    ...products.map((product) => ({ kind: "PRODUCT" as const, product })),
    ...crafts.map((craft) => ({ kind: "CRAFT" as const, craft })),
  ].sort((left, right) =>
    catalogCollator.compare(getCatalogItemName(left), getCatalogItemName(right)),
  );

export const filterShopCatalog = (
  items: readonly ShopCatalogItem[],
  filters: ShopCatalogFilters,
): ShopCatalogItem[] => {
  const normalizedQuery = filters.query.trim().toLocaleLowerCase("ru-RU");

  return items
    .filter((item) => filters.kind === "ALL" || item.kind === filters.kind)
    .filter((item) => {
      if (filters.availability === "ALL") return true;
      if (filters.availability === "CHECK_REQUIRED") {
        return (
          item.kind === "PRODUCT" && item.product.availability === "ADMIN_CONFIRMATION_REQUIRED"
        );
      }
      return getCatalogItemAvailability(item) === filters.availability;
    })
    .filter((item) => {
      if (!normalizedQuery) return true;
      const searchableText = `${getCatalogItemName(item)} ${getCatalogItemDescription(item) ?? ""}`;
      return searchableText.toLocaleLowerCase("ru-RU").includes(normalizedQuery);
    })
    .sort((left, right) => {
      if (filters.sort === "PRICE_ASC") {
        return (
          getCatalogItemPrice(left) - getCatalogItemPrice(right) ||
          catalogCollator.compare(getCatalogItemName(left), getCatalogItemName(right))
        );
      }
      if (filters.sort === "PRICE_DESC") {
        return (
          getCatalogItemPrice(right) - getCatalogItemPrice(left) ||
          catalogCollator.compare(getCatalogItemName(left), getCatalogItemName(right))
        );
      }
      return catalogCollator.compare(getCatalogItemName(left), getCatalogItemName(right));
    });
};
