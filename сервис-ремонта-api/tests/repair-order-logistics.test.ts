import express from "express";
import assert from "node:assert/strict";
import { once } from "node:events";
import test from "node:test";

import { hashSessionToken } from "../src/features/auth/auth.middleware.js";
import { createRepairOrderLogisticsRouter } from "../src/features/orders/repair-order-logistics.routes.js";
import type { DatabaseClient } from "../src/lib/database/database.js";
import { errorHandler } from "../src/lib/http/error-handler.js";

test("parts, pickup requests, and staff appointment confirmations update one order", async (t) => {
  const technicianToken = "T".repeat(48);
  const customerToken = "C".repeat(48);
  const technicianId = "22222222-2222-4222-8222-222222222222";
  const customerId = "11111111-1111-4111-8111-111111111111";
  const orderId = "33333333-3333-4333-8333-333333333333";
  const order: Record<string, unknown> = {
    id: orderId,
    serviceNumber: "SRV-2026-000081",
    customerId,
    assignedTechnicianId: technicianId,
    status: "IN_PROGRESS",
    partsWaitDescription: null,
    partsExpectedAt: null,
    partsReceivedAt: null,
    preferredAt: new Date("2026-12-01T10:00:00.000Z"),
    confirmedAppointmentAt: null,
    pickupRequestedAt: null,
    pickupConfirmedAt: null,
  };
  const events: Record<string, unknown>[] = [];
  const technician = {
    id: technicianId,
    email: "technician@example.test",
    displayName: "Мастер",
    phoneNumber: null,
    avatarObjectId: null,
    role: "TECHNICIAN" as const,
    isAdminAssistant: false,
    staffPermissionsConfigured: false,
    staffPermissions: null,
    active: true,
    mustChangePassword: false,
  };
  const customer = {
    id: customerId,
    email: "customer@example.test",
    displayName: "Клиент",
    phoneNumber: null,
    avatarObjectId: null,
    role: "CUSTOMER" as const,
    isAdminAssistant: false,
    staffPermissionsConfigured: false,
    staffPermissions: null,
    active: true,
    mustChangePassword: false,
  };
  const transaction = {
    $queryRaw: async () => [],
    repairOrder: {
      findUnique: async () => order,
      update: async ({ data }: { data: Record<string, unknown> }) =>
        Object.assign(order, data),
    },
    repairStatusEvent: {
      create: async ({ data }: { data: Record<string, unknown> }) => {
        events.push(data);
        return data;
      },
    },
  };
  const database = {
    session: {
      findUnique: async ({ where }: { where: { tokenHash: string } }) => {
        const user =
          where.tokenHash === hashSessionToken(technicianToken)
            ? technician
            : where.tokenHash === hashSessionToken(customerToken)
              ? customer
              : null;
        return user ? { expiresAt: new Date(Date.now() + 60_000), user } : null;
      },
    },
    user: { findMany: async () => [] },
    pushDeviceToken: { findMany: async () => [] },
    $transaction: async (
      callback: (client: typeof transaction) => Promise<unknown>,
    ) => callback(transaction),
  };

  const app = express();
  app.use(express.json());
  app.use((request, _response, next) => {
    request.log = { error: () => undefined } as typeof request.log;
    next();
  });
  app.use(
    "/api",
    createRepairOrderLogisticsRouter(database as unknown as DatabaseClient),
  );
  app.use(errorHandler);
  const server = app.listen(0);
  await once(server, "listening");
  t.after(() => server.close());
  const address = server.address();
  assert.ok(address && typeof address !== "string");
  const endpoint = `http://127.0.0.1:${address.port}/api/orders/${orderId}`;
  const headersFor = (token: string) => ({
    authorization: `Bearer ${token}`,
    "content-type": "application/json",
  });
  const expectedAt = new Date(
    Date.now() + 2 * 24 * 60 * 60 * 1_000,
  ).toISOString();

  const waiting = await fetch(`${endpoint}/parts-wait`, {
    method: "POST",
    headers: headersFor(technicianToken),
    body: JSON.stringify({ description: "Матрица", expectedAt }),
  });
  assert.equal(waiting.status, 200);
  assert.equal(order.status, "WAITING_FOR_PARTS");
  assert.equal(order.partsWaitDescription, "Матрица");

  const received = await fetch(`${endpoint}/parts-received`, {
    method: "POST",
    headers: headersFor(technicianToken),
    body: JSON.stringify({}),
  });
  assert.equal(received.status, 200);
  assert.equal(order.status, "IN_PROGRESS");

  order.status = "READY_FOR_PICKUP";
  const requestedAt = new Date(
    Date.now() + 3 * 24 * 60 * 60 * 1_000,
  ).toISOString();
  const pickupRequest = await fetch(`${endpoint}/pickup-appointment`, {
    method: "POST",
    headers: headersFor(customerToken),
    body: JSON.stringify({ requestedAt }),
  });
  assert.equal(pickupRequest.status, 200);
  assert.ok(order.pickupRequestedAt instanceof Date);
  assert.equal((order.pickupRequestedAt as Date).toISOString(), requestedAt);

  const confirmedAt = new Date(
    Date.now() + 4 * 24 * 60 * 60 * 1_000,
  ).toISOString();
  const confirmation = await fetch(`${endpoint}/appointment`, {
    method: "PATCH",
    headers: headersFor(technicianToken),
    body: JSON.stringify({ kind: "PICKUP", appointmentAt: confirmedAt }),
  });
  assert.equal(confirmation.status, 200);
  assert.ok(order.pickupConfirmedAt instanceof Date);
  assert.equal((order.pickupConfirmedAt as Date).toISOString(), confirmedAt);
  assert.equal(events.length, 4);
});
