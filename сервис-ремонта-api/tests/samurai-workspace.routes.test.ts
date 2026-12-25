import express from "express";
import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import { once } from "node:events";
import test from "node:test";

import { hashSessionToken } from "../src/features/auth/auth.middleware.js";
import { createSamuraiWorkspaceRouter } from "../src/features/samurai-workspace/samurai-workspace.routes.js";
import type { DatabaseClient } from "../src/lib/database/database.js";
import { errorHandler } from "../src/lib/http/error-handler.js";

const hash = (value: string) =>
  createHash("sha256").update(value).digest("hex");

const createHarness = async (t: { after: (callback: () => void) => void }) => {
  const tokens = { admin: "A".repeat(48), assistant: "S".repeat(48) };
  const ownerId = "11111111-1111-4111-8111-111111111111";
  const assistantId = "22222222-2222-4222-8222-222222222222";
  const users = [
    {
      id: ownerId,
      role: "ADMIN" as const,
      isAdminAssistant: false,
      staffPermissions: [],
      staffPermissionsConfigured: true,
      active: true,
      terminatedAt: null,
      mustChangePassword: false,
    },
    {
      id: assistantId,
      role: "ADMIN" as const,
      isAdminAssistant: true,
      staffPermissions: ["staff_management"],
      staffPermissionsConfigured: true,
      active: true,
      terminatedAt: null,
      mustChangePassword: false,
    },
  ];
  const pairings: Array<Record<string, unknown>> = [];
  const devices: Array<Record<string, any>> = [];
  const workspaceClients: Array<Record<string, any>> = [];
  const workspaceProjects: Array<Record<string, any>> = [];
  const clientReads: Array<Record<string, unknown>> = [];
  const projectReads: Array<Record<string, unknown>> = [];
  const database = {
    session: {
      findUnique: async ({ where }: { where: { tokenHash: string } }) => {
        const token = Object.entries(tokens).find(
          ([, value]) => hashSessionToken(value) === where.tokenHash,
        )?.[0];
        const user = token
          ? users.find(
              (candidate) =>
                candidate.id === (token === "admin" ? ownerId : assistantId),
            )
          : null;
        return user ? { user, expiresAt: new Date(Date.now() + 60_000) } : null;
      },
    },
    $transaction: async (
      work: (transaction: typeof database) => Promise<unknown>,
    ) => work(database),
    samuraiSyncPairingCode: {
      deleteMany: async ({
        where,
      }: {
        where: { ownerUserId: string; usedAt: null };
      }) => {
        const before = pairings.length;
        for (let index = pairings.length - 1; index >= 0; index--) {
          if (
            pairings[index]?.ownerUserId === where.ownerUserId &&
            pairings[index]?.usedAt === null
          )
            pairings.splice(index, 1);
        }
        return { count: before - pairings.length };
      },
      create: async ({ data }: { data: Record<string, unknown> }) => {
        const pairing = {
          id: `pair-${pairings.length + 1}`,
          usedAt: null,
          ...data,
        };
        pairings.push(pairing);
        return pairing;
      },
      findFirst: async ({
        where,
      }: {
        where: { codeHash: string; usedAt: null; expiresAt: { gt: Date } };
      }) =>
        pairings.find(
          (pairing) =>
            pairing.codeHash === where.codeHash &&
            pairing.usedAt === null &&
            (pairing.expiresAt as Date) > where.expiresAt.gt,
        ) ?? null,
      updateMany: async ({
        where,
        data,
      }: {
        where: { id: string; usedAt: null; expiresAt: { gt: Date } };
        data: Record<string, unknown>;
      }) => {
        const pairing = pairings.find(
          (item) =>
            item.id === where.id &&
            item.usedAt === null &&
            (item.expiresAt as Date) > where.expiresAt.gt,
        );
        if (!pairing) return { count: 0 };
        Object.assign(pairing, data);
        return { count: 1 };
      },
    },
    samuraiSyncDevice: {
      create: async ({ data }: { data: Record<string, unknown> }) => {
        const device = { revokedAt: null, lastSyncAt: null, ...data };
        devices.push(device);
        return device;
      },
      findUnique: async ({ where }: { where: { tokenHash: string } }) => {
        const device = devices.find(
          (candidate) => candidate.tokenHash === where.tokenHash,
        );
        if (!device) return null;
        const owner = users.find(
          (candidate) => candidate.id === device.ownerUserId,
        );
        return owner ? { ...device, owner } : null;
      },
      findMany: async () => devices,
      update: async ({
        where,
        data,
      }: {
        where: { id: string };
        data: Record<string, unknown>;
      }) => {
        const device = devices.find((candidate) => candidate.id === where.id);
        if (!device) throw new Error("device missing");
        Object.assign(device, data);
        return device;
      },
      updateMany: async ({
        where,
        data,
      }: {
        where: { id: string; ownerUserId: string; revokedAt: null };
        data: Record<string, unknown>;
      }) => {
        const device = devices.find(
          (candidate) =>
            candidate.id === where.id &&
            candidate.ownerUserId === where.ownerUserId &&
            candidate.revokedAt === null,
        );
        if (!device) return { count: 0 };
        Object.assign(device, data);
        return { count: 1 };
      },
    },
    samuraiWorkspaceClient: {
      findMany: async ({ where }: { where: Record<string, unknown> }) => {
        clientReads.push(where);
        return workspaceClients.filter(
          (client) => client.ownerUserId === where.ownerUserId,
        );
      },
      findFirst: async ({ where }: { where: Record<string, unknown> }) =>
        workspaceClients.find(
          (client) =>
            client.ownerUserId === where.ownerUserId &&
            (where.id === undefined || client.id === where.id),
        ) ?? null,
      create: async ({ data }: { data: Record<string, unknown> }) => {
        const client = {
          createdAt: new Date(),
          updatedAt: new Date(),
          revision: 1,
          ...data,
        };
        workspaceClients.push(client);
        return client;
      },
      updateMany: async ({
        where,
        data,
      }: {
        where: Record<string, any>;
        data: Record<string, any>;
      }) => {
        const client = workspaceClients.find(
          (candidate) =>
            candidate.id === where.id &&
            candidate.ownerUserId === where.ownerUserId &&
            candidate.revision === where.revision,
        );
        if (!client) return { count: 0 };
        const { revision, ...fields } = data;
        Object.assign(client, fields, {
          revision: client.revision + (revision?.increment ?? 0),
          updatedAt: new Date(),
        });
        return { count: 1 };
      },
    },
    samuraiWorkspaceProject: {
      findMany: async ({ where }: { where: Record<string, unknown> }) => {
        projectReads.push(where);
        return workspaceProjects.filter(
          (project) => project.ownerUserId === where.ownerUserId,
        );
      },
      findFirst: async ({
        where,
        include,
      }: {
        where: Record<string, unknown>;
        include?: Record<string, unknown>;
      }) => {
        const project = workspaceProjects.find(
          (candidate) =>
            candidate.ownerUserId === where.ownerUserId &&
            (where.id === undefined || candidate.id === where.id),
        );
        if (!project) return null;
        if (include?.client) {
          const client = workspaceClients.find(
            (candidate) => candidate.id === project.clientId,
          );
          return { ...project, client: client ? { name: client.name } : null };
        }
        return project;
      },
      create: async ({ data }: { data: Record<string, unknown> }) => {
        const project = {
          createdAt: new Date(),
          updatedAt: new Date(),
          deadlineAt: null,
          nextAction: "",
          nextActionAt: null,
          notes: "",
          plannedMinutes: 0,
          estimateStage: "DRAFT",
          websiteMonitoringEnabled: false,
          revision: 1,
          ...data,
        };
        workspaceProjects.push(project);
        return project;
      },
      updateMany: async ({
        where,
        data,
      }: {
        where: Record<string, any>;
        data: Record<string, any>;
      }) => {
        const project = workspaceProjects.find(
          (candidate) =>
            candidate.id === where.id &&
            candidate.ownerUserId === where.ownerUserId &&
            candidate.revision === where.revision,
        );
        if (!project) return { count: 0 };
        const { revision, ...fields } = data;
        Object.assign(project, fields, {
          revision: project.revision + (revision?.increment ?? 0),
          updatedAt: new Date(),
        });
        return { count: 1 };
      },
    },
  };
  const app = express();
  app.use(express.json());
  app.use(
    "/api",
    createSamuraiWorkspaceRouter(database as unknown as DatabaseClient),
  );
  app.use(errorHandler);
  const server = app.listen(0);
  await once(server, "listening");
  t.after(() => server.close());
  const address = server.address();
  assert.ok(address && typeof address !== "string");
  return {
    baseUrl: `http://127.0.0.1:${address.port}/api`,
    tokens,
    ownerId,
    assistantId,
    pairings,
    devices,
    clientReads,
    projectReads,
    workspaceClients,
    workspaceProjects,
  };
};

test("Samurai sync pairing is full-admin-only, one-use, and separate from website sessions", async (t) => {
  const harness = await createHarness(t);
  const authHeaders = (token: string) => ({ authorization: `Bearer ${token}` });
  const codeUrl = `${harness.baseUrl}/admin/samurai-sync/pairing-code`;

  assert.equal((await fetch(codeUrl, { method: "POST" })).status, 401);
  assert.equal(
    (
      await fetch(codeUrl, {
        method: "POST",
        headers: authHeaders(harness.tokens.assistant),
      })
    ).status,
    403,
  );

  const generated = await fetch(codeUrl, {
    method: "POST",
    headers: authHeaders(harness.tokens.admin),
  });
  assert.equal(generated.status, 201);
  const generatedBody = (await generated.json()) as {
    code: string;
    expiresAt: string;
  };
  assert.match(generatedBody.code, /^[A-Za-z0-9_-]{16}$/u);
  assert.equal(
    new Date(generatedBody.expiresAt).getTime() - Date.now() <= 5 * 60_000,
    true,
  );
  assert.notEqual(harness.pairings[0]?.codeHash, generatedBody.code);
  assert.equal(harness.pairings[0]?.codeHash, hash(generatedBody.code));

  const pairUrl = `${harness.baseUrl}/samurai-sync/pair`;
  const pair = await fetch(pairUrl, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      code: generatedBody.code,
      deviceName: "Test phone",
    }),
  });
  assert.equal(pair.status, 201);
  const paired = (await pair.json()) as { token: string; deviceId: string };
  assert.match(paired.token, /^[A-Za-z0-9_-]{43}$/u);
  assert.notEqual(harness.devices[0]?.tokenHash, paired.token);
  assert.equal(harness.devices[0]?.tokenHash, hash(paired.token));

  const secondUse = await fetch(pairUrl, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      code: generatedBody.code,
      deviceName: "Second phone",
    }),
  });
  assert.equal(secondUse.status, 401);

  const websiteOnlyEndpoint = await fetch(
    `${harness.baseUrl}/admin/samurai-workspace`,
    {
      headers: authHeaders(paired.token),
    },
  );
  assert.equal(websiteOnlyEndpoint.status, 401);

  const workspace = await fetch(`${harness.baseUrl}/admin/samurai-workspace`, {
    headers: authHeaders(harness.tokens.admin),
  });
  assert.equal(workspace.status, 200);
  assert.deepEqual(harness.clientReads[0], { ownerUserId: harness.ownerId });
  assert.deepEqual(harness.projectReads[0], { ownerUserId: harness.ownerId });
});

test("Samurai sync rejects data outside the explicitly allowed client and project fields", async (t) => {
  const harness = await createHarness(t);
  const generated = await fetch(
    `${harness.baseUrl}/admin/samurai-sync/pairing-code`,
    {
      method: "POST",
      headers: { authorization: `Bearer ${harness.tokens.admin}` },
    },
  );
  const { code } = (await generated.json()) as { code: string };
  const pair = await fetch(`${harness.baseUrl}/samurai-sync/pair`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ code, deviceName: "Test phone" }),
  });
  const { token } = (await pair.json()) as { token: string };

  const withSecret = await fetch(`${harness.baseUrl}/samurai-sync/snapshot`, {
    method: "POST",
    headers: {
      authorization: `Bearer ${token}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({
      clients: [
        {
          id: "33333333-3333-4333-8333-333333333333",
          name: "Example",
          phone: "+1 555 123 4567",
          website: "",
          address: "",
          createdAt: new Date().toISOString(),
          revision: 0,
          regRuPassword: "must never be accepted",
        },
      ],
      projects: [],
    }),
  });
  assert.equal(withSecret.status, 400);

  const emptySnapshot = await fetch(
    `${harness.baseUrl}/samurai-sync/snapshot`,
    {
      method: "POST",
      headers: {
        authorization: `Bearer ${token}`,
        "content-type": "application/json",
      },
      body: JSON.stringify({ clients: [], projects: [] }),
    },
  );
  assert.equal(emptySnapshot.status, 200);
  assert.deepEqual(await emptySnapshot.json(), { clients: [], projects: [] });
});

test("Samurai sync snapshot download requires a paired device and is scoped to its owner", async (t) => {
  const harness = await createHarness(t);
  const generated = await fetch(
    `${harness.baseUrl}/admin/samurai-sync/pairing-code`,
    {
      method: "POST",
      headers: { authorization: `Bearer ${harness.tokens.admin}` },
    },
  );
  const { code } = (await generated.json()) as { code: string };
  const pair = await fetch(`${harness.baseUrl}/samurai-sync/pair`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ code, deviceName: "Test phone" }),
  });
  const { token } = (await pair.json()) as { token: string };
  const snapshotUrl = `${harness.baseUrl}/samurai-sync/snapshot`;

  assert.equal((await fetch(snapshotUrl)).status, 401);

  const downloaded = await fetch(snapshotUrl, {
    headers: { authorization: `Bearer ${token}` },
  });
  assert.equal(downloaded.status, 200);
  assert.equal(downloaded.headers.get("cache-control"), "no-store");
  assert.deepEqual(await downloaded.json(), { clients: [], projects: [] });
  assert.deepEqual(harness.clientReads, [{ ownerUserId: harness.ownerId }]);
  assert.deepEqual(harness.projectReads, [{ ownerUserId: harness.ownerId }]);
});

test("Samurai sync uploads only the allowed client and project snapshot", async (t) => {
  const harness = await createHarness(t);
  const generated = await fetch(
    `${harness.baseUrl}/admin/samurai-sync/pairing-code`,
    {
      method: "POST",
      headers: { authorization: `Bearer ${harness.tokens.admin}` },
    },
  );
  const { code } = (await generated.json()) as { code: string };
  const pair = await fetch(`${harness.baseUrl}/samurai-sync/pair`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ code, deviceName: "Test phone" }),
  });
  const { token } = (await pair.json()) as { token: string };
  const clientId = "33333333-3333-4333-8333-333333333333";
  const projectId = "44444444-4444-4444-8444-444444444444";
  const createdAt = new Date("2026-12-24T12:00:00.000Z");
  const uploaded = await fetch(`${harness.baseUrl}/samurai-sync/snapshot`, {
    method: "POST",
    headers: {
      authorization: `Bearer ${token}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({
      clients: [
        {
          id: clientId,
          name: "Тестовый клиент",
          phone: "+7 999 123 45 67",
          website: "https://example.test",
          address: "Пушкино",
          createdAt: createdAt.toISOString(),
          revision: 0,
        },
      ],
      projects: [
        {
          id: projectId,
          clientId,
          title: "Новый сайт",
          totalKopecks: "125500",
          status: "ACCEPTED",
          createdAt: createdAt.toISOString(),
          deadlineAt: null,
          nextAction: "Отправить макет",
          nextActionAt: null,
          notes: "Согласовать главную страницу",
          plannedMinutes: 480,
          estimateStage: "SENT",
          websiteMonitoringEnabled: true,
          revision: 0,
        },
      ],
    }),
  });

  assert.equal(uploaded.status, 200);
  const snapshot = (await uploaded.json()) as {
    clients: Array<{
      id: string;
      name: string;
      phone: string;
      website: string;
      address: string;
      createdAt: string;
      updatedAt: string;
      revision: number;
    }>;
    projects: Array<{
      id: string;
      revision: number;
      totalKopecks: string;
      nextAction: string;
      websiteMonitoringEnabled: boolean;
    }>;
  };
  assert.equal(snapshot.clients.length, 1);
  assert.equal(snapshot.clients[0]?.id, clientId);
  assert.equal(snapshot.clients[0]?.name, "Тестовый клиент");
  assert.equal(snapshot.clients[0]?.phone, "+7 999 123 45 67");
  assert.equal(snapshot.clients[0]?.website, "https://example.test");
  assert.equal(snapshot.clients[0]?.address, "Пушкино");
  assert.equal(snapshot.clients[0]?.createdAt, createdAt.toISOString());
  assert.ok(Date.parse(snapshot.clients[0]?.updatedAt ?? "") > 0);
  assert.equal(snapshot.clients[0]?.revision, 1);
  assert.equal(snapshot.projects[0]?.id, projectId);
  assert.equal(snapshot.projects[0]?.revision, 1);
  assert.equal(snapshot.projects[0]?.totalKopecks, "125500");
  assert.equal(snapshot.projects[0]?.nextAction, "Отправить макет");
  assert.equal(snapshot.projects[0]?.websiteMonitoringEnabled, true);
  assert.equal(harness.workspaceClients[0]?.phoneKey, "79991234567");
  assert.equal(harness.workspaceProjects[0]?.ownerUserId, harness.ownerId);
  assert.ok(harness.devices[0]?.lastSyncAt instanceof Date);
});

test("Samurai sync refuses a stale phone revision without overwriting the site record", async (t) => {
  const harness = await createHarness(t);
  const clientId = "33333333-3333-4333-8333-333333333333";
  harness.workspaceClients.push({
    id: clientId,
    ownerUserId: harness.ownerId,
    name: "Актуальное имя на сайте",
    phone: "+7 999 123 45 67",
    phoneKey: "79991234567",
    website: "",
    address: "",
    createdAt: new Date("2026-12-24T12:00:00.000Z"),
    updatedAt: new Date("2026-12-24T13:00:00.000Z"),
    revision: 2,
  });
  const generated = await fetch(
    `${harness.baseUrl}/admin/samurai-sync/pairing-code`,
    {
      method: "POST",
      headers: { authorization: `Bearer ${harness.tokens.admin}` },
    },
  );
  const { code } = (await generated.json()) as { code: string };
  const pair = await fetch(`${harness.baseUrl}/samurai-sync/pair`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ code, deviceName: "Test phone" }),
  });
  const { token } = (await pair.json()) as { token: string };
  const staleUpload = await fetch(`${harness.baseUrl}/samurai-sync/snapshot`, {
    method: "POST",
    headers: {
      authorization: `Bearer ${token}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({
      clients: [
        {
          id: clientId,
          name: "Устаревшее имя с телефона",
          phone: "+7 999 123 45 67",
          website: "",
          address: "",
          createdAt: "2026-12-24T12:00:00.000Z",
          revision: 1,
        },
      ],
      projects: [],
    }),
  });
  const body = (await staleUpload.json()) as {
    error: { code: string };
  };

  assert.equal(staleUpload.status, 409);
  assert.equal(body.error.code, "SAMURAI_SYNC_CONFLICT");
  assert.equal(harness.workspaceClients[0]?.name, "Актуальное имя на сайте");
  assert.equal(harness.workspaceClients[0]?.revision, 2);
});

test("Samurai workspace plan edits are owner-scoped and reject stale revisions", async (t) => {
  const harness = await createHarness(t);
  const authHeaders = (token: string) => ({
    authorization: `Bearer ${token}`,
    "content-type": "application/json",
  });
  const clientResponse = await fetch(
    `${harness.baseUrl}/admin/samurai-workspace/clients`,
    {
      method: "POST",
      headers: authHeaders(harness.tokens.admin),
      body: JSON.stringify({
        name: "Тестовый клиент",
        phone: "+7 999 123-45-67",
      }),
    },
  );
  assert.equal(clientResponse.status, 201);
  const { client } = (await clientResponse.json()) as {
    client: { id: string };
  };

  const projectResponse = await fetch(
    `${harness.baseUrl}/admin/samurai-workspace/projects`,
    {
      method: "POST",
      headers: authHeaders(harness.tokens.admin),
      body: JSON.stringify({
        clientId: client.id,
        title: "Сайт компании",
        totalKopecks: "125500",
      }),
    },
  );
  assert.equal(projectResponse.status, 201);
  const { project } = (await projectResponse.json()) as {
    project: { id: string; revision: number };
  };
  const planUrl = `${harness.baseUrl}/admin/samurai-workspace/projects/${project.id}/plan`;
  const nextActionAt = "2026-12-28T12:00:00.000Z";
  const saved = await fetch(planUrl, {
    method: "PATCH",
    headers: authHeaders(harness.tokens.admin),
    body: JSON.stringify({
      expectedRevision: project.revision,
      nextAction: "Позвонить клиенту",
      nextActionAt,
    }),
  });

  assert.equal(saved.status, 200);
  const { project: updated } = (await saved.json()) as {
    project: {
      nextAction: string;
      nextActionAt: string | null;
      revision: number;
      clientName: string;
    };
  };
  assert.equal(updated.nextAction, "Позвонить клиенту");
  assert.equal(updated.nextActionAt, nextActionAt);
  assert.equal(updated.revision, project.revision + 1);
  assert.equal(updated.clientName, "Тестовый клиент");
  assert.equal(harness.workspaceProjects[0]?.nextAction, "Позвонить клиенту");

  const stale = await fetch(planUrl, {
    method: "PATCH",
    headers: authHeaders(harness.tokens.admin),
    body: JSON.stringify({
      expectedRevision: project.revision,
      nextAction: "Перезаписать актуальный шаг",
      nextActionAt: null,
    }),
  });
  assert.equal(stale.status, 409);
  assert.equal(
    ((await stale.json()) as { error: { code: string } }).error.code,
    "SAMURAI_PROJECT_CHANGED",
  );
  assert.equal(harness.workspaceProjects[0]?.nextAction, "Позвонить клиенту");

  const invalidPlan = await fetch(planUrl, {
    method: "PATCH",
    headers: authHeaders(harness.tokens.admin),
    body: JSON.stringify({
      expectedRevision: updated.revision,
      nextAction: "",
      nextActionAt: "not-a-date",
    }),
  });
  assert.equal(invalidPlan.status, 400);

  const reminderOnly = await fetch(planUrl, {
    method: "PATCH",
    headers: authHeaders(harness.tokens.admin),
    body: JSON.stringify({
      expectedRevision: updated.revision,
      nextAction: "",
      nextActionAt,
    }),
  });
  assert.equal(reminderOnly.status, 200);
  const { project: reminderOnlyProject } = (await reminderOnly.json()) as {
    project: {
      nextAction: string;
      nextActionAt: string | null;
      revision: number;
    };
  };
  assert.equal(reminderOnlyProject.nextAction, "");
  assert.equal(reminderOnlyProject.nextActionAt, nextActionAt);
  assert.equal(reminderOnlyProject.revision, updated.revision + 1);

  const assistantAttempt = await fetch(planUrl, {
    method: "PATCH",
    headers: authHeaders(harness.tokens.assistant),
    body: JSON.stringify({
      expectedRevision: reminderOnlyProject.revision,
      nextAction: "Изменение помощником",
      nextActionAt: null,
    }),
  });
  assert.equal(assistantAttempt.status, 403);
  assert.equal(harness.workspaceProjects[0]?.nextAction, "");

  Object.assign(harness.workspaceProjects[0] ?? {}, {
    ownerUserId: "99999999-9999-4999-8999-999999999999",
  });
  const otherOwnerAttempt = await fetch(planUrl, {
    method: "PATCH",
    headers: authHeaders(harness.tokens.admin),
    body: JSON.stringify({
      expectedRevision: reminderOnlyProject.revision,
      nextAction: "Чужой проект",
      nextActionAt: null,
    }),
  });
  assert.equal(otherOwnerAttempt.status, 404);
});
