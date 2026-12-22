import { Router } from "express";
import { z } from "zod";

import type { DatabaseClient } from "../../lib/database/database.js";
import { HttpError } from "../../lib/http/http-error.js";
import { validateRequest } from "../../lib/http/validate-request.js";
import {
  createRequireAuth,
  getAuthenticatedUser,
  requireRoles,
  requireStaffPermission,
} from "../auth/auth.middleware.js";
import { hasStaffPermission, isFullAdmin } from "../auth/staff-permissions.js";
import { readCatalogVisibility } from "../company/catalog-visibility-settings.js";
import {
  type MediaStorage,
  projectMediaStorage,
} from "../media/media-storage.js";
import { isInventoryCatalogItem } from "./catalog-policy.js";
import { supportedRepairDeviceTypes } from "./repair-device-types.js";

const catalogItemIdParams = z.object({
  catalogItemId: z.string().uuid(),
});
const itemType = z.enum(["SERVICE", "SPARE_PART", "PRODUCT"]);
const deviceType = z.enum(supportedRepairDeviceTypes);
const serviceCategory = z.enum(["SOFTWARE"]);
const servicePriceQuery = z
  .object({ deviceType: deviceType.optional() })
  .strict();
const catalogCreateBody = z
  .object({
    type: itemType,
    deviceTypes: z.array(deviceType).min(1).optional(),
    serviceCategory: serviceCategory.nullable().optional(),
    name: z.string().trim().min(2).max(160),
    description: z.string().trim().max(2000).nullable().optional(),
    unitPriceRub: z.number().int().min(0).max(10_000_000),
    stockQuantity: z.number().int().min(0).max(2_147_483_647).optional(),
    minimumStockQuantity: z.number().int().min(0).max(2_147_483_647).optional(),
  })
  .strict()
  .refine((body) => body.type === "PRODUCT" || body.description == null, {
    message: "Описание доступно только для товаров.",
    path: ["description"],
  })
  .refine((body) => body.type === "SERVICE" || body.serviceCategory == null, {
    message: "Группу ПО можно указать только для услуги.",
    path: ["serviceCategory"],
  })
  .refine(
    (body) =>
      isInventoryCatalogItem(body.type) || body.stockQuantity === undefined,
    {
      message: "Услуги не учитываются на складе.",
      path: ["stockQuantity"],
    },
  )
  .refine(
    (body) =>
      isInventoryCatalogItem(body.type) ||
      body.minimumStockQuantity === undefined,
    {
      message: "Порог остатка задаётся только для товара или запчасти.",
      path: ["minimumStockQuantity"],
    },
  );
const catalogUpdateBody = z
  .object({
    type: itemType.optional(),
    deviceTypes: z.array(deviceType).min(1).optional(),
    serviceCategory: serviceCategory.nullable().optional(),
    name: z.string().trim().min(2).max(160).optional(),
    description: z.string().trim().max(2000).nullable().optional(),
    unitPriceRub: z.number().int().min(0).max(10_000_000).optional(),
    stockQuantity: z.number().int().min(0).max(2_147_483_647).optional(),
    minimumStockQuantity: z.number().int().min(0).max(2_147_483_647).optional(),
    active: z.boolean().optional(),
  })
  .strict()
  .refine((body) => Object.keys(body).length > 0)
  .refine(
    (body) => body.type !== "SERVICE" || body.stockQuantity === undefined,
    {
      message: "Услуги не учитываются на складе.",
      path: ["stockQuantity"],
    },
  )
  .refine(
    (body) =>
      body.type !== "SERVICE" || body.minimumStockQuantity === undefined,
    {
      message: "Порог остатка задаётся только для товара или запчасти.",
      path: ["minimumStockQuantity"],
    },
  );
const inventoryUpdateBody = z
  .object({
    stockQuantity: z.number().int().min(0).max(2_147_483_647).optional(),
    minimumStockQuantity: z.number().int().min(0).max(2_147_483_647).optional(),
  })
  .strict()
  .refine((body) => Object.keys(body).length > 0);

const bodyOf = <T>(response: { locals: { input?: unknown } }): T =>
  (response.locals.input as { readonly body: T }).body;
const paramsOf = <T>(response: { locals: { input?: unknown } }): T =>
  (response.locals.input as { readonly params: T }).params;

export const createCatalogRouter = (
  database: DatabaseClient,
  storage: MediaStorage = projectMediaStorage,
): Router => {
  const router = Router();
  const requireAuth = createRequireAuth(database);

  router.get(
    "/customer/service-prices",
    requireAuth,
    requireRoles("CUSTOMER"),
    validateRequest({ query: servicePriceQuery }),
    async (_request, response) => {
      response.set("Cache-Control", "no-store");
      const { deviceType: requestedDeviceType } = (
        response.locals.input as {
          readonly query: z.infer<typeof servicePriceQuery>;
        }
      ).query;
      if (!(await readCatalogVisibility(database)).servicesVisible) {
        response.json({ prices: [] });
        return;
      }
      const prices = await database.repairCatalogItem.findMany({
        where: {
          type: "SERVICE",
          active: true,
          deviceTypes: { hasSome: [...supportedRepairDeviceTypes] },
          ...(requestedDeviceType
            ? { deviceTypes: { has: requestedDeviceType } }
            : {}),
        },
        select: {
          id: true,
          name: true,
          unitPriceRub: true,
          deviceTypes: true,
          serviceCategory: true,
        },
        orderBy: { name: "asc" },
      });
      response.json({ prices });
    },
  );

  router.get(
    "/public/service-prices",
    validateRequest({ query: servicePriceQuery }),
    async (_request, response) => {
      response.set("Cache-Control", "no-store");
      const { deviceType: requestedDeviceType } = (
        response.locals.input as {
          readonly query: z.infer<typeof servicePriceQuery>;
        }
      ).query;
      if (!(await readCatalogVisibility(database)).servicesVisible) {
        response.json({ prices: [] });
        return;
      }
      const prices = await database.repairCatalogItem.findMany({
        where: {
          type: "SERVICE",
          active: true,
          deviceTypes: { hasSome: [...supportedRepairDeviceTypes] },
          ...(requestedDeviceType
            ? { deviceTypes: { has: requestedDeviceType } }
            : {}),
        },
        select: {
          id: true,
          name: true,
          unitPriceRub: true,
          deviceTypes: true,
          serviceCategory: true,
        },
        orderBy: { name: "asc" },
        take: 100,
      });
      response.json({ prices });
    },
  );

  router.get(
    "/public/services",
    validateRequest({ query: servicePriceQuery }),
    async (_request, response) => {
      response.set("Cache-Control", "no-store");
      const { deviceType: requestedDeviceType } = (
        response.locals.input as {
          readonly query: z.infer<typeof servicePriceQuery>;
        }
      ).query;
      if (!(await readCatalogVisibility(database)).servicesVisible) {
        response.json({ services: [] });
        return;
      }
      const services = await database.repairCatalogItem.findMany({
        where: {
          type: "SERVICE",
          active: true,
          deviceTypes: { hasSome: [...supportedRepairDeviceTypes] },
          ...(requestedDeviceType
            ? { deviceTypes: { has: requestedDeviceType } }
            : {}),
        },
        select: {
          id: true,
          name: true,
          deviceTypes: true,
          serviceCategory: true,
        },
        orderBy: { name: "asc" },
        take: 100,
      });
      response.json({ services });
    },
  );

  router.get(
    "/catalog",
    requireAuth,
    requireStaffPermission("inventory", "repairs"),
    async (_request, response) => {
      const user = getAuthenticatedUser(response);
      const inventoryOnly =
        user.role !== "ADMIN" &&
        hasStaffPermission(user, "inventory") &&
        !hasStaffPermission(user, "repairs");
      const catalogItems = await database.repairCatalogItem.findMany({
        where:
          user.role === "ADMIN"
            ? {}
            : inventoryOnly
              ? { active: true, type: { in: ["SPARE_PART", "PRODUCT"] } }
              : { active: true },
        orderBy: [{ type: "asc" }, { name: "asc" }],
        take: 250,
      });
      response.json({ catalogItems });
    },
  );

  router.patch(
    "/catalog/:catalogItemId/inventory",
    requireAuth,
    requireStaffPermission("inventory"),
    validateRequest({
      params: catalogItemIdParams,
      body: inventoryUpdateBody,
    }),
    async (_request, response) => {
      const actor = getAuthenticatedUser(response);
      const { catalogItemId } =
        paramsOf<z.infer<typeof catalogItemIdParams>>(response);
      const input = bodyOf<z.infer<typeof inventoryUpdateBody>>(response);
      const catalogItem = await database.$transaction(async (transaction) => {
        await transaction.$queryRaw`
          SELECT "id" FROM "repair_catalog_items" WHERE "id" = ${catalogItemId}::uuid FOR UPDATE
        `;
        const existing = await transaction.repairCatalogItem.findUnique({
          where: { id: catalogItemId },
          select: { id: true, type: true, active: true },
        });
        if (
          !existing ||
          (!existing.active && !isFullAdmin(actor)) ||
          !isInventoryCatalogItem(existing.type)
        ) {
          throw new HttpError(
            404,
            "INVENTORY_ITEM_NOT_FOUND",
            "Активная запчасть или товар не найдены.",
          );
        }
        return transaction.repairCatalogItem.update({
          where: { id: catalogItemId },
          data: input,
        });
      });
      response.json({ catalogItem });
    },
  );

  router.post(
    "/catalog",
    requireAuth,
    requireStaffPermission("inventory"),
    validateRequest({ body: catalogCreateBody }),
    async (_request, response) => {
      const user = getAuthenticatedUser(response);
      const input = bodyOf<z.infer<typeof catalogCreateBody>>(response);
      const catalogItem = await database.repairCatalogItem.create({
        data: {
          ...input,
          deviceTypes: input.deviceTypes ?? [...supportedRepairDeviceTypes],
          serviceCategory:
            input.type === "SERVICE" ? (input.serviceCategory ?? null) : null,
          stockQuantity: isInventoryCatalogItem(input.type)
            ? (input.stockQuantity ?? 0)
            : null,
          minimumStockQuantity: isInventoryCatalogItem(input.type)
            ? (input.minimumStockQuantity ?? 3)
            : null,
          createdById: user.id,
        },
      });
      response.status(201).json({ catalogItem });
    },
  );

  router.patch(
    "/catalog/:catalogItemId",
    requireAuth,
    requireStaffPermission("inventory"),
    validateRequest({
      params: catalogItemIdParams,
      body: catalogUpdateBody,
    }),
    async (_request, response) => {
      const { catalogItemId } =
        paramsOf<z.infer<typeof catalogItemIdParams>>(response);
      const input = bodyOf<z.infer<typeof catalogUpdateBody>>(response);
      const catalogItem = await database.$transaction(async (transaction) => {
        await transaction.$queryRaw`
          SELECT "id" FROM "repair_catalog_items" WHERE "id" = ${catalogItemId}::uuid FOR UPDATE
        `;
        const existing = await transaction.repairCatalogItem.findUnique({
          where: { id: catalogItemId },
          select: {
            id: true,
            type: true,
            stockQuantity: true,
            deviceTypes: true,
          },
        });
        if (!existing)
          throw new HttpError(
            404,
            "CATALOG_ITEM_NOT_FOUND",
            "Позиция каталога не найдена.",
          );
        const nextType = input.type ?? existing.type;
        if (input.serviceCategory != null && nextType !== "SERVICE") {
          throw new HttpError(
            400,
            "SERVICE_CATEGORY_NOT_SUPPORTED",
            "Группу ПО можно указать только для услуги.",
          );
        }
        if (input.description !== undefined && nextType !== "PRODUCT") {
          throw new HttpError(
            400,
            "CATALOG_DESCRIPTION_NOT_SUPPORTED",
            "Описание можно задать только для товара.",
          );
        }
        if (
          input.stockQuantity !== undefined &&
          !isInventoryCatalogItem(nextType)
        ) {
          throw new HttpError(
            400,
            "SERVICE_STOCK_NOT_SUPPORTED",
            "Остаток можно указать только для товара или запчасти.",
          );
        }
        if (
          input.minimumStockQuantity !== undefined &&
          !isInventoryCatalogItem(nextType)
        ) {
          throw new HttpError(
            400,
            "SERVICE_STOCK_NOT_SUPPORTED",
            "Порог остатка задаётся только для товара или запчасти.",
          );
        }
        if (
          input.type !== undefined &&
          input.type !== existing.type &&
          (await transaction.shopOrderItem.findFirst({
            where: {
              catalogItemId,
              stockDeducted: true,
              order: { status: "CONFIRMED" },
            },
            select: { id: true },
          }))
        ) {
          throw new HttpError(
            409,
            "SHOP_STOCK_RESERVED",
            "Нельзя менять тип товара, пока подтверждённый заказ удерживает его остаток.",
          );
        }
        if (
          input.type === "SERVICE" &&
          isInventoryCatalogItem(existing.type) &&
          existing.stockQuantity !== null &&
          existing.stockQuantity > 0
        ) {
          throw new HttpError(
            409,
            "CATALOG_STOCK_NOT_EMPTY",
            "Сначала обнулите остаток, затем измените тип позиции.",
          );
        }
        return transaction.repairCatalogItem.update({
          where: { id: catalogItemId },
          data: {
            ...input,
            ...(nextType !== "SERVICE" ? { serviceCategory: null } : {}),
            ...(input.deviceTypes === undefined
              ? {}
              : {
                  deviceTypes: [
                    ...input.deviceTypes,
                    ...(existing.deviceTypes ?? []).filter(
                      (deviceType) =>
                        deviceType === "PHONE" || deviceType === "TABLET",
                    ),
                  ],
                }),
            ...(input.type === "SERVICE"
              ? { stockQuantity: null, minimumStockQuantity: null }
              : input.type !== undefined &&
                  isInventoryCatalogItem(input.type) &&
                  existing.type === "SERVICE"
                ? {
                    stockQuantity: input.stockQuantity ?? 0,
                    minimumStockQuantity: input.minimumStockQuantity ?? 3,
                  }
                : {}),
          },
        });
      });
      response.json({ catalogItem });
    },
  );

  router.delete(
    "/catalog/:catalogItemId",
    requireAuth,
    requireStaffPermission("inventory"),
    validateRequest({ params: catalogItemIdParams }),
    async (_request, response) => {
      const { catalogItemId } =
        paramsOf<z.infer<typeof catalogItemIdParams>>(response);
      const imageObjectIds = await database.$transaction(
        async (transaction) => {
          await transaction.$queryRaw`
          SELECT "id" FROM "repair_catalog_items" WHERE "id" = ${catalogItemId}::uuid FOR UPDATE
        `;
          const existing = await transaction.repairCatalogItem.findUnique({
            where: { id: catalogItemId },
            select: {
              id: true,
              type: true,
              stockQuantity: true,
              imageObjectIds: true,
            },
          });
          if (!existing) {
            throw new HttpError(
              404,
              "CATALOG_ITEM_NOT_FOUND",
              "Позиция каталога не найдена.",
            );
          }
          if (existing.type !== "SERVICE" && existing.stockQuantity !== 0) {
            throw new HttpError(
              409,
              "CATALOG_STOCK_NOT_EMPTY",
              "Сначала укажите фактический остаток товара или запчасти и установите его в 0.",
            );
          }

          const openRepairItem = await transaction.repairOrderItem.findFirst({
            where: {
              catalogItemId,
              order: { status: { notIn: ["COMPLETED", "CANCELLED"] } },
            },
            select: { id: true },
          });
          if (openRepairItem) {
            throw new HttpError(
              409,
              "CATALOG_ITEM_IN_OPEN_REPAIR",
              "Нельзя удалить позицию, пока она используется в незавершённом ремонте. Сначала завершите или отмените ремонт.",
            );
          }

          const pendingEstimates = await transaction.repairEstimate.findMany({
            where: {
              status: "PENDING",
              order: { status: { notIn: ["COMPLETED", "CANCELLED"] } },
            },
            select: { itemsSnapshot: true },
          });
          const itemInPendingEstimate = pendingEstimates.some(
            ({ itemsSnapshot }) =>
              Array.isArray(itemsSnapshot) &&
              itemsSnapshot.some(
                (entry) =>
                  typeof entry === "object" &&
                  entry !== null &&
                  !Array.isArray(entry) &&
                  "catalogItemId" in entry &&
                  entry.catalogItemId === catalogItemId,
              ),
          );
          if (itemInPendingEstimate) {
            throw new HttpError(
              409,
              "CATALOG_ITEM_IN_PENDING_ESTIMATE",
              "Нельзя удалить позицию, пока её содержит смета, ожидающая подтверждения администратора. Сначала обработайте или замените эту смету.",
            );
          }

          const openShopOrderItem = await transaction.shopOrderItem.findFirst({
            where: {
              catalogItemId,
              order: { status: { in: ["PENDING", "CONFIRMED"] } },
            },
            select: { id: true },
          });
          if (openShopOrderItem) {
            throw new HttpError(
              409,
              "CATALOG_ITEM_IN_OPEN_SHOP_ORDER",
              "Нельзя удалить позицию, пока есть ожидающий или подтверждённый заказ магазина. Сначала завершите или отмените заказ.",
            );
          }

          await transaction.repairCatalogItem.delete({
            where: { id: catalogItemId },
          });
          return existing.imageObjectIds;
        },
      );

      await Promise.all(
        imageObjectIds.map((objectId) =>
          storage.delete(objectId).catch(() => undefined),
        ),
      );
      response.status(204).end();
    },
  );

  return router;
};
