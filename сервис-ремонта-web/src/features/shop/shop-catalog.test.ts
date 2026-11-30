import { describe, expect, it } from "vitest";

import type { ShopCraftItem, ShopProduct } from "@/lib/api";

import { combineShopCatalog, filterShopCatalog } from "./shop-catalog";

const product = (
  id: string,
  name: string,
  options: Partial<Pick<ShopProduct, "description" | "unitPriceRub" | "availability">> = {},
): ShopProduct => ({
  id,
  name,
  description: options.description ?? null,
  imageObjectIds: [],
  unitPriceRub: options.unitPriceRub ?? 100,
  availability: options.availability ?? "IN_STOCK",
});

const craft = (
  id: string,
  title: string,
  options: Partial<Pick<ShopCraftItem, "description" | "priceRub" | "stockQuantity">> = {},
): ShopCraftItem => ({
  id,
  title,
  description: options.description ?? "",
  priceRub: options.priceRub ?? 100,
  imageObjectId: null,
  imageObjectIds: [],
  stockQuantity: options.stockQuantity ?? 1,
  customOrderAvailable: false,
});

describe("unified shop catalog", () => {
  it("mixes products and ready handmade items in one alphabetized list", () => {
    const catalog = combineShopCatalog(
      [product("product-2", "Чехол"), product("product-1", "Зарядное устройство")],
      [craft("craft-1", "Брелок ручной работы")],
    );

    expect(
      catalog.map((item) => (item.kind === "PRODUCT" ? item.product.name : item.craft.title)),
    ).toEqual(["Брелок ручной работы", "Зарядное устройство", "Чехол"]);
    expect(catalog.map((item) => item.kind)).toEqual(["CRAFT", "PRODUCT", "PRODUCT"]);
  });

  it("returns an empty catalog only when both sources are empty", () => {
    expect(combineShopCatalog([], [])).toEqual([]);
    expect(combineShopCatalog([product("product-1", "Мышь")], [])).toHaveLength(1);
    expect(combineShopCatalog([], [craft("craft-1", "Сувенир")])).toHaveLength(1);
  });

  it("filters by item kind, availability, and name or description", () => {
    const catalog = combineShopCatalog(
      [
        product("product-in", "Зарядка", { description: "USB-C адаптер" }),
        product("product-out", "Чехол", { availability: "OUT_OF_STOCK" }),
        product("product-check", "Аккумулятор", {
          availability: "ADMIN_CONFIRMATION_REQUIRED",
        }),
      ],
      [craft("craft-in", "Брелок", { description: "Кожаный аксессуар" })],
    );

    expect(
      filterShopCatalog(catalog, {
        query: "usb-c",
        kind: "ALL",
        availability: "ALL",
        sort: "NAME_ASC",
      }).map((item) => item.kind === "PRODUCT" && item.product.id),
    ).toEqual(["product-in"]);
    expect(
      filterShopCatalog(catalog, {
        query: "",
        kind: "CRAFT",
        availability: "ALL",
        sort: "NAME_ASC",
      }).map((item) => item.kind),
    ).toEqual(["CRAFT"]);
    expect(
      filterShopCatalog(catalog, {
        query: "",
        kind: "ALL",
        availability: "OUT_OF_STOCK",
        sort: "NAME_ASC",
      }).map((item) => (item.kind === "PRODUCT" ? item.product.id : item.craft.id)),
    ).toEqual(["product-out"]);
    expect(
      filterShopCatalog(catalog, {
        query: "",
        kind: "ALL",
        availability: "CHECK_REQUIRED",
        sort: "NAME_ASC",
      }).map((item) => (item.kind === "PRODUCT" ? item.product.id : item.craft.id)),
    ).toEqual(["product-check"]);
  });

  it("sorts by price while keeping name order for equal prices", () => {
    const catalog = combineShopCatalog(
      [
        product("product-1", "Чехол", { unitPriceRub: 300 }),
        product("product-2", "Кабель", { unitPriceRub: 100 }),
      ],
      [craft("craft-1", "Брелок", { priceRub: 100 })],
    );
    const getName = (item: (typeof catalog)[number]) =>
      item.kind === "PRODUCT" ? item.product.name : item.craft.title;

    expect(
      filterShopCatalog(catalog, {
        query: "",
        kind: "ALL",
        availability: "ALL",
        sort: "PRICE_ASC",
      }).map(getName),
    ).toEqual(["Брелок", "Кабель", "Чехол"]);
    expect(
      filterShopCatalog(catalog, {
        query: "",
        kind: "ALL",
        availability: "ALL",
        sort: "PRICE_DESC",
      }).map(getName),
    ).toEqual(["Чехол", "Брелок", "Кабель"]);
  });
});
