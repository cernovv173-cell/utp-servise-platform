import assert from "node:assert/strict";
import express from "express";
import { once } from "node:events";
import test from "node:test";

import { hashSessionToken } from "../src/features/auth/auth.middleware.js";
import { createRepairArrivalEtaRouter } from "../src/features/orders/repair-arrival-eta.routes.js";
import type { DatabaseClient } from "../src/lib/database/database.js";
import { errorHandler } from "../src/lib/http/error-handler.js";

const orderId = "11111111-1111-4111-8111-111111111111";
const technicianId = "22222222-2222-4222-8222-222222222222";
const customerId = "33333333-3333-4333-8333-333333333333";
const technicianToken = "T".repeat(48);
const administratorToken = "A".repeat(48);

const startEtaApp = async (
  options: {
    assignedTechnicianId?: string | null;
    repairLocation?: "CUSTOMER_ADDRESS" | "SERVICE_CENTER" | null;
    status?: string;
  } = {},
) => {
  const order = {
    id: orderId,
    serviceNumber: "SRV-2026-000001",
    customerId,
    assignedTechnicianId: options.assignedTechnicianId ?? technicianId,
    status: options.status ?? "ASSIGNED",
    repairLocation: options.repairLocation ?? "CUSTOMER_ADDRESS",
    technicianArrivalEtaAt: null as Date | null,
  };
  const technician = {
    id: technicianId,
    role: "TECHNICIAN" as const,
    email: null,
    login: null,
    displayName: "Мастер",
    phoneNumber: null,
    gender: null,
    birthDate: null,
    telegramChatId: null,
    maxUserId: null,
    avatarObjectId: null,
    active: true,
    terminatedAt: null,
    mustChangePassword: false,
  };
  const administrator = {
    ...technician,
    id: "44444444-4444-4444-8444-444444444444",
    role: "ADMIN" as const,
    isAdminAssistant: false,
  };
  const transaction = {
    $queryRaw: async () => [],
    repairOrder: {
      findUnique: async () => ({ ...order }),
      updateMany: async ({
        where,
        data,
      }: {
        where: { id: string; technicianArrivalEtaAt: Date | null };
        data: { technicianArrivalEtaAt: Date | null };
      }) => {
        const sameEta =
          where.technicianArrivalEtaAt?.getTime() ===
          order.technicianArrivalEtaAt?.getTime();
        if (where.id !== orderId || !sameEta) return { count: 0 };
        order.technicianArrivalEtaAt = data.technicianArrivalEtaAt;
        return { count: 1 };
      },
      findUniqueOrThrow: async () => ({ ...order }),
    },
  };
  const database = {
    $transaction: async <T>(callback: (client: typeof transaction) => Promise<T>) =>
      callback(transaction),
    session: {
      findUnique: async ({ where }: { where: { tokenHash: string } }) => {
        const user =
          where.tokenHash === hashSessionToken(technicianToken)
            ? technician
            : where.tokenHash === hashSessionToken(administratorToken)
              ? administrator
              : null;
        return user
          ? { expiresAt: new Date(Date.now() + 60_000), user }
          : null;
      },
    },
    user: { findMany: async () => [] },
    pushDeviceToken: { findMany: async () => [] },
  };
  const app = express();
  app.use(express.json());
  app.use(
    "/api",
    createRepairArrivalEtaRouter(database as unknown as DatabaseClient),
  );
  app.use(errorHandler);
  const server = app.listen(0);
  await once(server, "listening");
  const address = server.address();
  assert.ok(address && typeof address !== "string");
  return {
    baseUrl: `http://127.0.0.1:${address.port}/api`,
    close: () => server.close(),
    order,
  };
};

const updateEta = (
  baseUrl: string,
  token: string,
  eta: string | null,
) =>
  fetch(`${baseUrl}/orders/${orderId}/arrival-eta`, {
    method: "PATCH",
    headers: {
      authorization: `Bearer ${token}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({ technicianArrivalEtaAt: eta }),
  });

test("the assigned technician can set an approximate arrival time", async (t) => {
  const app = await startEtaApp();
  t.after(() => app.close());
  const eta = new Date(Date.now() + 60 * 60 * 1000).toISOString();

  const response = await updateEta(app.baseUrl, technicianToken, eta);

  assert.equal(response.status, 200);
  assert.equal(app.order.technicianArrivalEtaAt?.toISOString(), eta);
});

test("a different technician cannot set an order arrival time", async (t) => {
  const app = await startEtaApp({ assignedTechnicianId: "someone-else" });
  t.after(() => app.close());

  const response = await updateEta(
    app.baseUrl,
    technicianToken,
    new Date(Date.now() + 60 * 60 * 1000).toISOString(),
  );

  assert.equal(response.status, 404);
  assert.equal(app.order.technicianArrivalEtaAt, null);
});

test("the full administrator can set the arrival time for any field order", async (t) => {
  const app = await startEtaApp({ assignedTechnicianId: "someone-else" });
  t.after(() => app.close());
  const eta = new Date(Date.now() + 60 * 60 * 1000).toISOString();

  const response = await updateEta(app.baseUrl, administratorToken, eta);

  assert.equal(response.status, 200);
  assert.equal(app.order.technicianArrivalEtaAt?.toISOString(), eta);
});

test("service-center orders cannot receive an arrival ETA", async (t) => {
  const app = await startEtaApp({ repairLocation: "SERVICE_CENTER" });
  t.after(() => app.close());

  const response = await updateEta(
    app.baseUrl,
    technicianToken,
    new Date(Date.now() + 60 * 60 * 1000).toISOString(),
  );

  assert.equal(response.status, 409);
  assert.equal(app.order.technicianArrivalEtaAt, null);
});

test("past arrival times are rejected", async (t) => {
  const app = await startEtaApp();
  t.after(() => app.close());

  const response = await updateEta(
    app.baseUrl,
    technicianToken,
    new Date(Date.now() - 60 * 1000).toISOString(),
  );

  assert.equal(response.status, 400);
  assert.equal(app.order.technicianArrivalEtaAt, null);
});
