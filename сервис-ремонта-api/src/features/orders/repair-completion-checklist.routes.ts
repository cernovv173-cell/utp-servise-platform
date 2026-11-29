import { Router } from "express";
import { z } from "zod";

import { Prisma } from "../../generated/prisma/client.js";
import type { DatabaseClient } from "../../lib/database/database.js";
import { HttpError } from "../../lib/http/http-error.js";
import { validateRequest } from "../../lib/http/validate-request.js";
import {
  createRequireAuth,
  getAuthenticatedUser,
  requireRoles,
} from "../auth/auth.middleware.js";
import { hasStaffPermission, isFullAdmin } from "../auth/staff-permissions.js";
import {
  repairCompletionChecklistSchema,
  repairDeliveryChecklistSchema,
} from "./repair-checklists.js";

const paramsSchema = z.object({ orderId: z.string().uuid() });
const bodySchema = z
  .object({ items: repairCompletionChecklistSchema })
  .strict();

export const createRepairCompletionChecklistRouter = (
  database: DatabaseClient,
): Router => {
  const router = Router();
  const requireAuth = createRequireAuth(database);

  router.put(
    "/orders/:orderId/completion-checklist",
    requireAuth,
    requireRoles("TECHNICIAN", "ADMIN"),
    validateRequest({ params: paramsSchema, body: bodySchema }),
    async (_request, response) => {
      const user = getAuthenticatedUser(response);
      const { orderId } = (
        response.locals.input as {
          readonly params: z.infer<typeof paramsSchema>;
        }
      ).params;
      const { items } = (
        response.locals.input as { readonly body: z.infer<typeof bodySchema> }
      ).body;

      const saved = await database.$transaction(async (transaction) => {
        await transaction.$queryRaw`
          SELECT "id" FROM "repair_orders" WHERE "id" = ${orderId}::uuid FOR UPDATE
        `;
        const order = await transaction.repairOrder.findUnique({
          where: { id: orderId },
          select: {
            id: true,
            status: true,
            assignedTechnicianId: true,
            items: { orderBy: { createdAt: "asc" }, select: { id: true } },
          },
        });

        const isOwner = isFullAdmin(user);
        const isAssignedTechnician =
          user.role === "TECHNICIAN" &&
          order?.assignedTechnicianId === user.id &&
          hasStaffPermission(user, "repairs");
        if (!order || (!isOwner && !isAssignedTechnician)) {
          throw new HttpError(404, "ORDER_NOT_FOUND", "Заявка не найдена.");
        }
        if (
          !["ASSIGNED", "IN_PROGRESS", "READY_FOR_PICKUP"].includes(
            order.status,
          )
        ) {
          throw new HttpError(
            409,
            "COMPLETION_CHECKLIST_NOT_AVAILABLE",
            "Отчёт о выполненных работах доступен после назначения мастера.",
          );
        }
        if (order.items.length === 0) {
          throw new HttpError(
            409,
            "COMPLETION_CHECKLIST_NO_ITEMS",
            "Сначала добавьте работы или материалы в заявку.",
          );
        }
        const submittedIds = new Set(
          items.map(({ orderItemId }) => orderItemId),
        );
        if (
          submittedIds.size !== order.items.length ||
          order.items.some(({ id }) => !submittedIds.has(id))
        ) {
          throw new HttpError(
            409,
            "COMPLETION_CHECKLIST_ITEMS_CHANGED",
            "Состав заявки изменился. Обновите список перед сохранением.",
          );
        }

        const updatedAt = new Date();
        return transaction.repairOrder.update({
          where: { id: orderId },
          data: {
            completionChecklist: items as Prisma.InputJsonValue,
            completionChecklistUpdatedAt: updatedAt,
            completionChecklistUpdatedById: user.id,
          },
          select: {
            id: true,
            completionChecklist: true,
            completionChecklistUpdatedAt: true,
            completionChecklistUpdatedById: true,
          },
        });
      });

      response.json({ completionChecklist: saved });
    },
  );

  router.put(
    "/orders/:orderId/delivery-checklist",
    requireAuth,
    requireRoles("TECHNICIAN", "ADMIN"),
    validateRequest({
      params: paramsSchema,
      body: z.object({ checklist: repairDeliveryChecklistSchema }).strict(),
    }),
    async (_request, response) => {
      const user = getAuthenticatedUser(response);
      const { orderId } = (
        response.locals.input as {
          readonly params: z.infer<typeof paramsSchema>;
        }
      ).params;
      const { checklist } = (
        response.locals.input as {
          readonly body: {
            checklist: z.infer<typeof repairDeliveryChecklistSchema>;
          };
        }
      ).body;

      const saved = await database.$transaction(async (transaction) => {
        await transaction.$queryRaw`
          SELECT "id" FROM "repair_orders" WHERE "id" = ${orderId}::uuid FOR UPDATE
        `;
        const order = await transaction.repairOrder.findUnique({
          where: { id: orderId },
          select: { id: true, status: true, assignedTechnicianId: true },
        });
        const isOwner = isFullAdmin(user);
        const isAssignedTechnician =
          user.role === "TECHNICIAN" &&
          order?.assignedTechnicianId === user.id &&
          hasStaffPermission(user, "repairs");
        if (!order || (!isOwner && !isAssignedTechnician)) {
          throw new HttpError(404, "ORDER_NOT_FOUND", "Заявка не найдена.");
        }
        if (order.status !== "READY_FOR_PICKUP") {
          throw new HttpError(
            409,
            "DELIVERY_CHECKLIST_NOT_AVAILABLE",
            "Чек-лист выдачи доступен, когда устройство готово к выдаче.",
          );
        }

        const updatedAt = new Date();
        return transaction.repairOrder.update({
          where: { id: orderId },
          data: {
            deliveryChecklist: checklist as Prisma.InputJsonValue,
            deliveryChecklistUpdatedAt: updatedAt,
            deliveryChecklistUpdatedById: user.id,
          },
          select: {
            id: true,
            deliveryChecklist: true,
            deliveryChecklistUpdatedAt: true,
            deliveryChecklistUpdatedById: true,
          },
        });
      });

      response.json({ deliveryChecklist: saved });
    },
  );

  return router;
};
