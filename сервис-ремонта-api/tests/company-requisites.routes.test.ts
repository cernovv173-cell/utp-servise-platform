import express from "express";
import assert from "node:assert/strict";
import { once } from "node:events";
import test from "node:test";

import { hashSessionToken } from "../src/features/auth/auth.middleware.js";
import { createCompanyRouter } from "../src/features/company/company.routes.js";
import type { DatabaseClient } from "../src/lib/database/database.js";
import { errorHandler } from "../src/lib/http/error-handler.js";

test("company requisites are updated separately and only by authorized staff", async (t) => {
  const adminToken = "A".repeat(48);
  const customerToken = "C".repeat(48);
  const originalCompany = {
    name: "ЕНОТ СЕРВИС",
    description: "Ремонт компьютеров и ноутбуков.",
    history: "",
    services: ["Диагностика"],
    phone: "+7 900 000-00-00",
    email: "service@example.com",
    address: "г. Пушкино, ул. Сервисная, д. 4",
    hours: "Ежедневно",
    socials: [],
    requisites: "Старый текст реквизитов",
    mediaUrls: [],
  };
  const settings = new Map<string, unknown>([
    ["company_info", originalCompany],
  ]);
  const users = new Map([
    [adminToken, { id: "admin", role: "ADMIN" as const }],
    [customerToken, { id: "customer", role: "CUSTOMER" as const }],
  ]);
  const databaseClient = {
    appSetting: {
      findUnique: async ({ where }: { where: { key: string } }) =>
        settings.has(where.key) ? { value: settings.get(where.key) } : null,
      upsert: async ({
        where,
        create,
        update,
      }: {
        where: { key: string };
        create: { key: string; value: unknown };
        update: { value: unknown };
      }) => {
        const value = update.value ?? create.value;
        settings.set(where.key, value);
        return { value };
      },
    },
    session: {
      findUnique: async ({ where }: { where: { tokenHash: string } }) => {
        const entry = [...users.entries()].find(
          ([token]) => hashSessionToken(token) === where.tokenHash,
        )?.[1];
        if (!entry) return null;
        return {
          expiresAt: new Date(Date.now() + 60_000),
          user: {
            id: entry.id,
            role: entry.role,
            active: true,
            terminatedAt: null,
            mustChangePassword: false,
          },
        };
      },
    },
  };
  const app = express();
  app.use(express.json());
  app.use(
    "/api",
    createCompanyRouter(databaseClient as unknown as DatabaseClient),
  );
  app.use(errorHandler);
  const server = app.listen(0);
  await once(server, "listening");
  t.after(() => server.close());
  const address = server.address();
  assert.ok(address && typeof address !== "string");
  const endpoint = `http://127.0.0.1:${address.port}/api`;

  const initial = await fetch(`${endpoint}/about`);
  assert.equal(initial.status, 200);
  assert.equal(
    (await initial.json()).company.requisites,
    "Старый текст реквизитов",
  );

  const forbidden = await fetch(`${endpoint}/admin/company/requisites`, {
    method: "PUT",
    headers: {
      authorization: `Bearer ${customerToken}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({ requisites: "Новые реквизиты" }),
  });
  assert.equal(forbidden.status, 403);

  const requisites = "ООО «ЕНОТ СЕРВИС»\nИНН 5000000000\nОГРН 1205000000000";
  const saved = await fetch(`${endpoint}/admin/company/requisites`, {
    method: "PUT",
    headers: {
      authorization: `Bearer ${adminToken}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({ requisites }),
  });
  assert.equal(saved.status, 200);
  assert.equal(saved.headers.get("cache-control"), "no-store");
  assert.deepEqual(await saved.json(), { requisites });
  assert.deepEqual(settings.get("company_info"), originalCompany);

  const updated = await fetch(`${endpoint}/about`);
  const updatedCompany = (await updated.json()).company;
  assert.equal(updatedCompany.requisites, requisites);
  assert.equal(updatedCompany.name, originalCompany.name);
  assert.equal(updatedCompany.address, originalCompany.address);
});
