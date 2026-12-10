import { Router } from "express";
import { z } from "zod";

import type { DatabaseClient } from "../../lib/database/database.js";
import { HttpError } from "../../lib/http/http-error.js";
import { validateRequest } from "../../lib/http/validate-request.js";
import {
  createRequireAuth,
  getAuthenticatedUser,
} from "../auth/auth.middleware.js";
import { hasStaffPermission, isFullAdmin } from "../auth/staff-permissions.js";
import { sendRepairOrderNotification } from "../notifications/push-notifications.js";

const orderIdParams = z.object({ orderId: z.string().uuid() });
const arrivalEtaBody = z
  .object({ technicianArrivalEtaAt: z.string().datetime().nullable() })
  .strict();

const paramsOf = (response: { locals: { input?: unknown } }) =>
  (response.locals.input as { readonly params: z.infer<typeof orderIdParams> })
    .params;

const bodyOf = (response: { locals: { input?: unknown } }) =>
  (response.locals.input as { readonly body: z.infer<typeof arrivalEtaBody> })
    .body;

export const createRepairArrivalEtaRouter = (
  database: DatabaseClient,
): Router => {
  const router = Router();
  const requireAuth = createRequireAuth(database);

  router.patch(
    "/orders/:orderId/arrival-eta",
    requireAuth,
    validateRequest({ params: orderIdParams, body: arrivalEtaBody }),
    async (_request, response) => {
      const { orderId } = paramsOf(response);
      const { technicianArrivalEtaAt } = bodyOf(response);
      const user = getAuthenticatedUser(response);
      const isOwner = isFullAdmin(user);
      if (!isOwner && !hasStaffPermission(user, "repairs")) {
        throw new HttpError(
          403,
          "REPAIR_ARRIVAL_ETA_FORBIDDEN",
          "Ориентир приезда может указать владелец сервиса или сотрудник с доступом к ремонту.",
        );
      }

      const nextEta = technicianArrivalEtaAt
        ? new Date(technicianArrivalEtaAt)
        : null;
      if (nextEta && nextEta <= new Date()) {
        throw new HttpError(
          400,
          "REPAIR_ARRIVAL_ETA_MUST_BE_FUTURE",
          "Укажите будущее ориентировочное время приезда.",
        );
      }

      const result = await database.$transaction(async (transaction) => {
        await transaction.$queryRaw`
          SELECT "id" FROM "repair_orders" WHERE "id" = ${orderId}::uuid FOR UPDATE
        `;
        const current = await transaction.repairOrder.findUnique({
          where: { id: orderId },
          select: {
            id: true,
            serviceNumber: true,
            customerId: true,
            assignedTechnicianId: true,
            status: true,
            repairLocation: true,
            technicianArrivalEtaAt: true,
          },
        });
        if (!current) {
          throw new HttpError(404, "ORDER_NOT_FOUND", "Заявка не найдена.");
        }
        if (!isOwner && current.assignedTechnicianId !== user.id) {
          throw new HttpError(404, "ORDER_NOT_FOUND", "Заявка не найдена.");
        }
        if (current.repairLocation === "SERVICE_CENTER") {
          throw new HttpError(
            409,
            "REPAIR_ARRIVAL_ETA_NOT_APPLICABLE",
            "Ориентир приезда нужен только для выезда к клиенту.",
          );
        }
        if (!["ASSIGNED", "IN_PROGRESS"].includes(current.status)) {
          throw new HttpError(
            409,
            "REPAIR_ARRIVAL_ETA_NOT_EDITABLE",
            "Ориентир приезда можно изменить, пока мастер выполняет выездную заявку.",
          );
        }

        const hasChanged =
          current.technicianArrivalEtaAt?.getTime() !== nextEta?.getTime();
        if (hasChanged) {
          const update = await transaction.repairOrder.updateMany({
            where: {
              id: orderId,
              technicianArrivalEtaAt: current.technicianArrivalEtaAt,
            },
            data: { technicianArrivalEtaAt: nextEta },
          });
          if (update.count !== 1) {
            throw new HttpError(
              409,
              "ORDER_CHANGED",
              "Заявка уже изменилась. Обновите её и попробуйте снова.",
            );
          }
        }

        return {
          hasChanged,
          order: await transaction.repairOrder.findUniqueOrThrow({
            where: { id: orderId },
            include: {
              customer: {
                select: { id: true, displayName: true, avatarObjectId: true },
              },
              assignedTechnician: {
                select: {
                  id: true,
                  displayName: true,
                  avatarObjectId: true,
                  phoneNumber: true,
                },
              },
            },
          }),
        };
      });

      if (result.hasChanged) {
        const etaText = nextEta
          ? nextEta.toLocaleString("ru-RU", {
              timeZone: "Europe/Moscow",
              dateStyle: "short",
              timeStyle: "short",
            })
          : "временно не указан";
        await sendRepairOrderNotification(
          database,
          result.order,
          user.id,
          nextEta
            ? `Ориентир приезда мастера по заявке ${result.order.serviceNumber}: ${etaText}. Время может измениться.`
            : `Ориентир приезда мастера по заявке ${result.order.serviceNumber} больше не указан. Свяжитесь с сервисом, если нужно уточнить визит.`,
          "Ориентир приезда мастера обновлён",
        );
      }

      response.json({
        order: { technicianArrivalEtaAt: result.order.technicianArrivalEtaAt },
      });
    },
  );

  return router;
};
