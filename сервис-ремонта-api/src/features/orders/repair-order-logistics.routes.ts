import { Router } from "express";
import { z } from "zod";

import type { DatabaseClient } from "../../lib/database/database.js";
import { HttpError } from "../../lib/http/http-error.js";
import { validateRequest } from "../../lib/http/validate-request.js";
import {
  createRequireAuth,
  getAuthenticatedUser,
  requireRoles,
} from "../auth/auth.middleware.js";
import { hasStaffPermission, isFullAdmin } from "../auth/staff-permissions.js";
import { sendRepairOrderNotification } from "../notifications/push-notifications.js";

const orderIdParams = z.object({ orderId: z.string().uuid() });
const partsWaitBody = z
  .object({
    description: z.string().trim().min(2).max(500),
    expectedAt: z.string().datetime({ offset: true }).nullable(),
  })
  .strict();
const pickupRequestBody = z
  .object({ requestedAt: z.string().datetime({ offset: true }) })
  .strict();
const appointmentBody = z
  .object({
    kind: z.enum(["VISIT", "PICKUP"]),
    appointmentAt: z.string().datetime({ offset: true }),
  })
  .strict();

const paramsOf = <T>(response: { locals: { input?: unknown } }): T =>
  (response.locals.input as { readonly params: T }).params;
const bodyOf = <T>(response: { locals: { input?: unknown } }): T =>
  (response.locals.input as { readonly body: T }).body;

const formatMoscowDate = (value: Date): string =>
  value.toLocaleString("ru-RU", {
    timeZone: "Europe/Moscow",
    dateStyle: "short",
    timeStyle: "short",
  });

const canManageOrder = (
  user: ReturnType<typeof getAuthenticatedUser>,
  order: { assignedTechnicianId: string | null },
): boolean =>
  isFullAdmin(user) ||
  (hasStaffPermission(user, "repairs") &&
    (user.role === "ADMIN" || order.assignedTechnicianId === user.id));

export const createRepairOrderLogisticsRouter = (
  database: DatabaseClient,
): Router => {
  const router = Router();
  const requireAuth = createRequireAuth(database);

  router.post(
    "/orders/:orderId/parts-wait",
    requireAuth,
    requireRoles("TECHNICIAN", "ADMIN"),
    validateRequest({ params: orderIdParams, body: partsWaitBody }),
    async (_request, response) => {
      const { orderId } = paramsOf<z.infer<typeof orderIdParams>>(response);
      const { description, expectedAt } =
        bodyOf<z.infer<typeof partsWaitBody>>(response);
      const user = getAuthenticatedUser(response);
      const expectedDate = expectedAt ? new Date(expectedAt) : null;
      if (expectedDate && expectedDate <= new Date()) {
        throw new HttpError(
          400,
          "PARTS_EXPECTED_AT_MUST_BE_FUTURE",
          "Укажите будущую ориентировочную дату поступления запчасти.",
        );
      }

      const order = await database.$transaction(async (transaction) => {
        await transaction.$queryRaw`
          SELECT "id" FROM "repair_orders" WHERE "id" = ${orderId}::uuid FOR UPDATE
        `;
        const current = await transaction.repairOrder.findUnique({
          where: { id: orderId },
          select: {
            id: true,
            status: true,
            serviceNumber: true,
            customerId: true,
            assignedTechnicianId: true,
          },
        });
        if (!current || !canManageOrder(user, current)) {
          throw new HttpError(404, "ORDER_NOT_FOUND", "Заявка не найдена.");
        }
        if (current.status !== "IN_PROGRESS") {
          throw new HttpError(
            409,
            "PARTS_WAIT_NOT_AVAILABLE",
            "Ожидание запчасти можно указать только во время ремонта.",
          );
        }
        const updated = await transaction.repairOrder.update({
          where: { id: orderId },
          data: {
            status: "WAITING_FOR_PARTS",
            partsWaitDescription: description,
            partsExpectedAt: expectedDate,
            partsReceivedAt: null,
          },
          select: {
            id: true,
            status: true,
            serviceNumber: true,
            customerId: true,
            assignedTechnicianId: true,
          },
        });
        await transaction.repairStatusEvent.create({
          data: {
            orderId,
            actorId: user.id,
            from: current.status,
            to: "WAITING_FOR_PARTS",
            note: expectedDate
              ? `Ремонт ожидает запчасть: ${description}. Ориентир поступления: ${formatMoscowDate(expectedDate)}.`
              : `Ремонт ожидает запчасть: ${description}. Срок поступления уточняется.`,
          },
        });
        return updated;
      });

      await sendRepairOrderNotification(
        database,
        order,
        user.id,
        expectedDate
          ? `Для заявки ${order.serviceNumber} заказана запчасть: ${description}. Ориентировочный срок поступления — ${formatMoscowDate(expectedDate)}.`
          : `Для заявки ${order.serviceNumber} заказана запчасть: ${description}. Сервис сообщит, когда она поступит.`,
        "Ремонт ожидает запчасть",
      );
      response.json({ order });
    },
  );

  router.post(
    "/orders/:orderId/parts-received",
    requireAuth,
    requireRoles("TECHNICIAN", "ADMIN"),
    validateRequest({ params: orderIdParams }),
    async (_request, response) => {
      const { orderId } = paramsOf<z.infer<typeof orderIdParams>>(response);
      const user = getAuthenticatedUser(response);
      const order = await database.$transaction(async (transaction) => {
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
            partsWaitDescription: true,
          },
        });
        if (!current || !canManageOrder(user, current)) {
          throw new HttpError(404, "ORDER_NOT_FOUND", "Заявка не найдена.");
        }
        if (current.status !== "WAITING_FOR_PARTS") {
          throw new HttpError(
            409,
            "PARTS_RECEIVED_NOT_AVAILABLE",
            "Заявка не ожидает запчасть.",
          );
        }
        const updated = await transaction.repairOrder.update({
          where: { id: orderId },
          data: { status: "IN_PROGRESS", partsReceivedAt: new Date() },
          select: {
            id: true,
            serviceNumber: true,
            customerId: true,
            assignedTechnicianId: true,
          },
        });
        await transaction.repairStatusEvent.create({
          data: {
            orderId,
            actorId: user.id,
            from: current.status,
            to: "IN_PROGRESS",
            note: `Запчасть поступила: ${current.partsWaitDescription ?? "запчасть для ремонта"}. Ремонт продолжен.`,
          },
        });
        return updated;
      });

      await sendRepairOrderNotification(
        database,
        order,
        user.id,
        `Запчасть по заявке ${order.serviceNumber} поступила. Мастер продолжит ремонт.`,
        "Запчасть поступила",
      );
      response.json({ order });
    },
  );

  router.post(
    "/orders/:orderId/pickup-appointment",
    requireAuth,
    requireRoles("CUSTOMER"),
    validateRequest({ params: orderIdParams, body: pickupRequestBody }),
    async (_request, response) => {
      const { orderId } = paramsOf<z.infer<typeof orderIdParams>>(response);
      const { requestedAt } =
        bodyOf<z.infer<typeof pickupRequestBody>>(response);
      const customer = getAuthenticatedUser(response);
      const requestedDate = new Date(requestedAt);
      if (requestedDate <= new Date()) {
        throw new HttpError(
          400,
          "PICKUP_APPOINTMENT_MUST_BE_FUTURE",
          "Выберите будущее время получения техники.",
        );
      }
      const order = await database.$transaction(async (transaction) => {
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
          },
        });
        if (!current || current.customerId !== customer.id) {
          throw new HttpError(404, "ORDER_NOT_FOUND", "Заявка не найдена.");
        }
        if (current.status !== "READY_FOR_PICKUP") {
          throw new HttpError(
            409,
            "PICKUP_APPOINTMENT_NOT_AVAILABLE",
            "Записаться на получение можно, когда ремонт готов.",
          );
        }
        const updated = await transaction.repairOrder.update({
          where: { id: orderId },
          data: { pickupRequestedAt: requestedDate, pickupConfirmedAt: null },
          select: {
            id: true,
            serviceNumber: true,
            customerId: true,
            assignedTechnicianId: true,
          },
        });
        await transaction.repairStatusEvent.create({
          data: {
            orderId,
            actorId: customer.id,
            from: current.status,
            to: current.status,
            note: `Клиент запросил получение техники: ${formatMoscowDate(requestedDate)}. Ожидает подтверждения сервиса.`,
          },
        });
        return updated;
      });
      await sendRepairOrderNotification(
        database,
        order,
        customer.id,
        `Клиент выбрал время получения по заявке ${order.serviceNumber}: ${formatMoscowDate(requestedDate)}. Подтвердите время или предложите перенос.`,
        "Клиент записался за техникой",
      );
      response.json({ order });
    },
  );

  router.patch(
    "/orders/:orderId/appointment",
    requireAuth,
    requireRoles("TECHNICIAN", "ADMIN"),
    validateRequest({ params: orderIdParams, body: appointmentBody }),
    async (_request, response) => {
      const { orderId } = paramsOf<z.infer<typeof orderIdParams>>(response);
      const { kind, appointmentAt } =
        bodyOf<z.infer<typeof appointmentBody>>(response);
      const user = getAuthenticatedUser(response);
      const appointmentDate = new Date(appointmentAt);
      if (appointmentDate <= new Date()) {
        throw new HttpError(
          400,
          "APPOINTMENT_MUST_BE_FUTURE",
          "Укажите будущее время записи.",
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
            preferredAt: true,
            confirmedAppointmentAt: true,
            pickupRequestedAt: true,
            pickupConfirmedAt: true,
          },
        });
        if (!current || !canManageOrder(user, current)) {
          throw new HttpError(404, "ORDER_NOT_FOUND", "Заявка не найдена.");
        }
        if (
          kind === "VISIT" &&
          (!current.preferredAt ||
            !["ASSIGNED", "IN_PROGRESS"].includes(current.status))
        ) {
          throw new HttpError(
            409,
            "VISIT_APPOINTMENT_NOT_AVAILABLE",
            "Для заявки нет активного запроса на визит.",
          );
        }
        if (
          kind === "PICKUP" &&
          (current.status !== "READY_FOR_PICKUP" || !current.pickupRequestedAt)
        ) {
          throw new HttpError(
            409,
            "PICKUP_APPOINTMENT_NOT_AVAILABLE",
            "Клиент ещё не запросил время получения техники.",
          );
        }
        const previousDate =
          kind === "VISIT"
            ? current.confirmedAppointmentAt
            : current.pickupConfirmedAt;
        if (previousDate?.getTime() === appointmentDate.getTime()) {
          return {
            order: current,
            appointmentAt: previousDate.toISOString(),
            changed: false,
          };
        }
        const order = await transaction.repairOrder.update({
          where: { id: orderId },
          data:
            kind === "VISIT"
              ? { confirmedAppointmentAt: appointmentDate }
              : { pickupConfirmedAt: appointmentDate },
          select: {
            id: true,
            status: true,
            serviceNumber: true,
            customerId: true,
            assignedTechnicianId: true,
          },
        });
        await transaction.repairStatusEvent.create({
          data: {
            orderId,
            actorId: user.id,
            from: current.status,
            to: current.status,
            note: `${kind === "VISIT" ? "Визит" : "Получение техники"} ${previousDate ? "перенесено" : "подтверждено"}: ${formatMoscowDate(appointmentDate)}.`,
          },
        });
        return {
          order,
          appointmentAt: appointmentDate.toISOString(),
          changed: true,
        };
      });
      if (result.changed) {
        await sendRepairOrderNotification(
          database,
          result.order,
          user.id,
          `${kind === "VISIT" ? "Визит" : "Получение техники"} по заявке ${result.order.serviceNumber}: ${formatMoscowDate(appointmentDate)}.`,
          "Время записи подтверждено",
        );
      }
      response.json({
        order: result.order,
        appointmentAt: result.appointmentAt,
        changed: result.changed,
      });
    },
  );

  return router;
};
