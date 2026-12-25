import type { RequestHandler } from "express";
import { Router } from "express";
import { createHash, randomBytes, randomUUID } from "node:crypto";
import { z } from "zod";

import { Prisma } from "../../generated/prisma/client.js";
import type { DatabaseClient } from "../../lib/database/database.js";
import { HttpError } from "../../lib/http/http-error.js";
import {
  createRequireAuth,
  getAuthenticatedUser,
} from "../auth/auth.middleware.js";
import { isFullAdmin } from "../auth/staff-permissions.js";

const PAIRING_CODE_TTL_MS = 5 * 60 * 1000;
const pairingCodeSchema = z
  .object({
    code: z.string().trim().min(16).max(16),
    deviceName: z.string().trim().min(1).max(80),
  })
  .strict();
const phoneSchema = z.string().trim().min(5).max(32);
const clientFieldsSchema = z
  .object({
    name: z.string().trim().min(1).max(120),
    phone: phoneSchema,
    website: z.string().trim().max(255).default(""),
    address: z.string().trim().max(500).default(""),
  })
  .strict();
const createClientSchema = clientFieldsSchema;
const createProjectSchema = z
  .object({
    clientId: z.string().uuid(),
    title: z.string().trim().min(1).max(160),
    totalKopecks: z.string().regex(/^[1-9]\d{0,15}$/u),
    deadlineAt: z.string().datetime().nullable().optional(),
    nextAction: z.string().trim().max(500).default(""),
    nextActionAt: z.string().datetime().nullable().optional(),
    notes: z.string().trim().max(5000).default(""),
  })
  .strict();
const updateProjectPlanSchema = z
  .object({
    expectedRevision: z.number().int().min(0).max(2_147_483_646),
    nextAction: z.string().trim().max(500),
    nextActionAt: z.string().datetime().nullable(),
  })
  .strict();
const projectParamsSchema = z.object({ projectId: z.string().uuid() }).strict();
const dateTimeSchema = z.string().datetime();
const syncClientSchema = clientFieldsSchema
  .extend({
    id: z.string().uuid(),
    createdAt: dateTimeSchema,
    revision: z.number().int().min(0).default(0),
  })
  .strict();
const syncProjectSchema = z
  .object({
    id: z.string().uuid(),
    clientId: z.string().uuid(),
    title: z.string().trim().min(1).max(160),
    totalKopecks: z.string().regex(/^[1-9]\d{0,15}$/u),
    status: z.enum(["ACCEPTED", "REVISION", "COMPLETED"]),
    createdAt: dateTimeSchema,
    deadlineAt: dateTimeSchema.nullable(),
    nextAction: z.string().trim().max(500),
    nextActionAt: dateTimeSchema.nullable(),
    notes: z.string().trim().max(5000),
    plannedMinutes: z.number().int().min(0).max(525600),
    estimateStage: z.enum(["DRAFT", "SENT", "APPROVED", "INVOICE_SENT"]),
    websiteMonitoringEnabled: z.boolean(),
    revision: z.number().int().min(0).default(0),
  })
  .strict();
const syncSnapshotSchema = z
  .object({
    clients: z.array(syncClientSchema).max(500).default([]),
    projects: z.array(syncProjectSchema).max(1000).default([]),
  })
  .strict();
const uuidParamsSchema = z.object({ deviceId: z.string().uuid() }).strict();

const hashSecret = (secret: string) =>
  createHash("sha256").update(secret).digest("hex");
const normalizePhoneKey = (phone: string) => phone.replace(/\D/gu, "");
const parseBody = <T>(schema: z.ZodType<T>, body: unknown): T => {
  const parsed = schema.safeParse(body);
  if (!parsed.success) {
    throw new HttpError(
      400,
      "VALIDATION_ERROR",
      "Проверьте заполненные данные.",
      parsed.error.flatten(),
    );
  }
  return parsed.data;
};
const throwPhoneConflict = () =>
  new HttpError(
    409,
    "SAMURAI_PHONE_ALREADY_EXISTS",
    "Клиент с таким номером уже есть в этом личном инструменте.",
  );
const throwSyncConflict = () =>
  new HttpError(
    409,
    "SAMURAI_SYNC_CONFLICT",
    "Данные изменились и на телефоне, и на сайте. Ничего не перезаписано; сначала откройте актуальные данные на обоих устройствах и повторите синхронизацию.",
  );

const fullAdminOnly: RequestHandler = (_request, response, next) => {
  const user = getAuthenticatedUser(response);
  if (!isFullAdmin(user)) {
    next(
      new HttpError(
        403,
        "FULL_ADMIN_REQUIRED",
        "Доступно только полному администратору.",
      ),
    );
    return;
  }
  if (user.mustChangePassword) {
    next(
      new HttpError(
        403,
        "PASSWORD_CHANGE_REQUIRED",
        "Сначала смените временный пароль.",
      ),
    );
    return;
  }
  next();
};

type SyncDeviceContext = {
  readonly id: string;
  readonly ownerUserId: string;
};
type SyncDeviceLocals = ResponseLocals & {
  samuraiSyncDevice?: SyncDeviceContext;
};
type ResponseLocals = Record<string, unknown>;

const createRequireSyncDevice =
  (database: DatabaseClient): RequestHandler =>
  async (request, response, next) => {
    const bearer = request
      .header("authorization")
      ?.match(/^Bearer ([A-Za-z0-9_-]{43,})$/u)?.[1];
    if (!bearer) {
      next(
        new HttpError(
          401,
          "SAMURAI_SYNC_AUTH_REQUIRED",
          "Сначала подключите приложение.",
        ),
      );
      return;
    }
    const device = await database.samuraiSyncDevice.findUnique({
      where: { tokenHash: hashSecret(bearer) },
      include: {
        owner: {
          select: {
            role: true,
            isAdminAssistant: true,
            active: true,
            terminatedAt: true,
            mustChangePassword: true,
          },
        },
      },
    });
    if (
      !device ||
      device.revokedAt ||
      !device.owner.active ||
      device.owner.terminatedAt
    ) {
      next(
        new HttpError(
          401,
          "SAMURAI_SYNC_TOKEN_INVALID",
          "Подключение приложения отозвано или завершено.",
        ),
      );
      return;
    }
    if (!isFullAdmin(device.owner) || device.owner.mustChangePassword) {
      next(
        new HttpError(
          403,
          "FULL_ADMIN_REQUIRED",
          "Для синхронизации нужен активный полный администратор.",
        ),
      );
      return;
    }
    (response.locals as SyncDeviceLocals).samuraiSyncDevice = {
      id: device.id,
      ownerUserId: device.ownerUserId,
    };
    next();
  };

const getSyncDevice = (
  response: import("express").Response,
): SyncDeviceContext => {
  const device = (response.locals as SyncDeviceLocals).samuraiSyncDevice;
  if (!device)
    throw new HttpError(
      401,
      "SAMURAI_SYNC_AUTH_REQUIRED",
      "Сначала подключите приложение.",
    );
  return device;
};

const mapClient = (client: {
  id: string;
  name: string;
  phone: string;
  website: string;
  address: string;
  createdAt: Date;
  updatedAt: Date;
  revision: number;
}) => ({
  id: client.id,
  name: client.name,
  phone: client.phone,
  website: client.website,
  address: client.address,
  createdAt: client.createdAt.toISOString(),
  updatedAt: client.updatedAt.toISOString(),
  revision: client.revision,
});
const mapProject = (project: {
  id: string;
  clientId: string;
  title: string;
  totalKopecks: bigint;
  status: string;
  createdAt: Date;
  deadlineAt: Date | null;
  nextAction: string;
  nextActionAt: Date | null;
  notes: string;
  plannedMinutes: number;
  estimateStage: string;
  websiteMonitoringEnabled: boolean;
  updatedAt: Date;
  revision: number;
}) => ({
  id: project.id,
  clientId: project.clientId,
  title: project.title,
  totalKopecks: project.totalKopecks.toString(),
  status: project.status,
  createdAt: project.createdAt.toISOString(),
  deadlineAt: project.deadlineAt?.toISOString() ?? null,
  nextAction: project.nextAction,
  nextActionAt: project.nextActionAt?.toISOString() ?? null,
  notes: project.notes,
  plannedMinutes: project.plannedMinutes,
  estimateStage: project.estimateStage,
  websiteMonitoringEnabled: project.websiteMonitoringEnabled,
  updatedAt: project.updatedAt.toISOString(),
  revision: project.revision,
});

const sameClient = (
  existing: {
    name: string;
    phone: string;
    phoneKey: string;
    website: string;
    address: string;
    createdAt: Date;
  },
  input: z.infer<typeof syncClientSchema>,
  phoneKey: string,
) =>
  existing.name === input.name &&
  existing.phone === input.phone &&
  existing.phoneKey === phoneKey &&
  existing.website === input.website &&
  existing.address === input.address &&
  existing.createdAt.getTime() === new Date(input.createdAt).getTime();
const sameProject = (
  existing: {
    clientId: string;
    title: string;
    totalKopecks: bigint;
    status: string;
    createdAt: Date;
    deadlineAt: Date | null;
    nextAction: string;
    nextActionAt: Date | null;
    notes: string;
    plannedMinutes: number;
    estimateStage: string;
    websiteMonitoringEnabled: boolean;
  },
  input: z.infer<typeof syncProjectSchema>,
) => {
  const dateMs = (value: string | null) =>
    value ? new Date(value).getTime() : null;
  return (
    existing.clientId === input.clientId &&
    existing.title === input.title &&
    existing.totalKopecks === BigInt(input.totalKopecks) &&
    existing.status === input.status &&
    existing.createdAt.getTime() === new Date(input.createdAt).getTime() &&
    (existing.deadlineAt?.getTime() ?? null) === dateMs(input.deadlineAt) &&
    existing.nextAction === input.nextAction &&
    (existing.nextActionAt?.getTime() ?? null) === dateMs(input.nextActionAt) &&
    existing.notes === input.notes &&
    existing.plannedMinutes === input.plannedMinutes &&
    existing.estimateStage === input.estimateStage &&
    existing.websiteMonitoringEnabled === input.websiteMonitoringEnabled
  );
};

const toDate = (value?: string | null) => (value ? new Date(value) : null);

export const createSamuraiWorkspaceRouter = (
  database: DatabaseClient,
): Router => {
  const router = Router();
  const requireAuth = createRequireAuth(database);
  const requireFullAdmin = [requireAuth, fullAdminOnly];
  const requireSyncDevice = createRequireSyncDevice(database);

  router.get(
    "/admin/samurai-workspace",
    ...requireFullAdmin,
    async (_request, response) => {
      const ownerUserId = getAuthenticatedUser(response).id;
      const [clients, projects] = await Promise.all([
        database.samuraiWorkspaceClient.findMany({
          where: { ownerUserId },
          orderBy: { updatedAt: "desc" },
        }),
        database.samuraiWorkspaceProject.findMany({
          where: { ownerUserId },
          include: { client: { select: { name: true } } },
          orderBy: { updatedAt: "desc" },
        }),
      ]);
      response.setHeader("Cache-Control", "private, no-store");
      response.json({
        clients: clients.map(mapClient),
        projects: projects.map((project) => ({
          ...mapProject(project),
          clientName: project.client.name,
        })),
      });
    },
  );

  router.post(
    "/admin/samurai-workspace/clients",
    ...requireFullAdmin,
    async (request, response) => {
      const input = parseBody(createClientSchema, request.body);
      const ownerUserId = getAuthenticatedUser(response).id;
      const phoneKey = normalizePhoneKey(input.phone);
      if (phoneKey.length < 5) {
        throw new HttpError(
          400,
          "INVALID_PHONE",
          "Укажите корректный номер телефона.",
        );
      }
      try {
        const client = await database.samuraiWorkspaceClient.create({
          data: { id: randomUUID(), ownerUserId, ...input, phoneKey },
        });
        response.status(201).json({ client: mapClient(client) });
      } catch (error) {
        if (
          error instanceof Prisma.PrismaClientKnownRequestError &&
          error.code === "P2002"
        ) {
          throw throwPhoneConflict();
        }
        throw error;
      }
    },
  );

  router.post(
    "/admin/samurai-workspace/projects",
    ...requireFullAdmin,
    async (request, response) => {
      const input = parseBody(createProjectSchema, request.body);
      const ownerUserId = getAuthenticatedUser(response).id;
      const client = await database.samuraiWorkspaceClient.findFirst({
        where: { id: input.clientId, ownerUserId },
        select: { id: true },
      });
      if (!client)
        throw new HttpError(
          404,
          "SAMURAI_CLIENT_NOT_FOUND",
          "Клиент не найден.",
        );
      const project = await database.samuraiWorkspaceProject.create({
        data: {
          id: randomUUID(),
          ownerUserId,
          clientId: client.id,
          title: input.title,
          totalKopecks: BigInt(input.totalKopecks),
          status: "ACCEPTED",
          deadlineAt: toDate(input.deadlineAt),
          nextAction: input.nextAction,
          nextActionAt: toDate(input.nextActionAt),
          notes: input.notes,
        },
      });
      response.status(201).json({ project: mapProject(project) });
    },
  );

  router.patch(
    "/admin/samurai-workspace/projects/:projectId/plan",
    ...requireFullAdmin,
    async (request, response) => {
      const { projectId } = parseBody(projectParamsSchema, request.params);
      const input = parseBody(updateProjectPlanSchema, request.body);
      const ownerUserId = getAuthenticatedUser(response).id;
      const current = await database.samuraiWorkspaceProject.findFirst({
        where: { id: projectId, ownerUserId },
        select: { id: true, revision: true },
      });
      if (!current)
        throw new HttpError(
          404,
          "SAMURAI_PROJECT_NOT_FOUND",
          "Проект не найден.",
        );
      if (current.revision !== input.expectedRevision)
        throw new HttpError(
          409,
          "SAMURAI_PROJECT_CHANGED",
          "Проект уже изменился. Обновите список и повторите действие.",
        );

      const updated = await database.samuraiWorkspaceProject.updateMany({
        where: { id: projectId, ownerUserId, revision: input.expectedRevision },
        data: {
          nextAction: input.nextAction,
          nextActionAt: toDate(input.nextActionAt),
          revision: { increment: 1 },
        },
      });
      if (updated.count !== 1)
        throw new HttpError(
          409,
          "SAMURAI_PROJECT_CHANGED",
          "Проект уже изменился. Обновите список и повторите действие.",
        );

      const project = await database.samuraiWorkspaceProject.findFirst({
        where: { id: projectId, ownerUserId },
        include: { client: { select: { name: true } } },
      });
      if (!project)
        throw new HttpError(
          404,
          "SAMURAI_PROJECT_NOT_FOUND",
          "Проект не найден.",
        );
      response.json({
        project: { ...mapProject(project), clientName: project.client.name },
      });
    },
  );

  router.post(
    "/admin/samurai-sync/pairing-code",
    ...requireFullAdmin,
    async (_request, response) => {
      const ownerUserId = getAuthenticatedUser(response).id;
      const code = randomBytes(12).toString("base64url");
      const now = new Date();
      await database.$transaction(async (tx) => {
        await tx.samuraiSyncPairingCode.deleteMany({
          where: { ownerUserId, usedAt: null },
        });
        await tx.samuraiSyncPairingCode.create({
          data: {
            ownerUserId,
            codeHash: hashSecret(code),
            expiresAt: new Date(now.getTime() + PAIRING_CODE_TTL_MS),
          },
        });
      });
      response.setHeader("Cache-Control", "private, no-store");
      response.status(201).json({
        code,
        expiresAt: new Date(now.getTime() + PAIRING_CODE_TTL_MS).toISOString(),
      });
    },
  );

  router.get(
    "/admin/samurai-sync/devices",
    ...requireFullAdmin,
    async (_request, response) => {
      const ownerUserId = getAuthenticatedUser(response).id;
      const devices = await database.samuraiSyncDevice.findMany({
        where: { ownerUserId },
        orderBy: { createdAt: "desc" },
        take: 30,
        select: {
          id: true,
          name: true,
          createdAt: true,
          lastSyncAt: true,
          revokedAt: true,
        },
      });
      response.setHeader("Cache-Control", "private, no-store");
      response.json({
        devices: devices.map((device) => ({
          ...device,
          createdAt: device.createdAt.toISOString(),
          lastSyncAt: device.lastSyncAt?.toISOString() ?? null,
          revokedAt: device.revokedAt?.toISOString() ?? null,
        })),
      });
    },
  );

  router.delete(
    "/admin/samurai-sync/devices/:deviceId",
    ...requireFullAdmin,
    async (request, response) => {
      const { deviceId } = parseBody(uuidParamsSchema, request.params);
      const ownerUserId = getAuthenticatedUser(response).id;
      const result = await database.samuraiSyncDevice.updateMany({
        where: { id: deviceId, ownerUserId, revokedAt: null },
        data: { revokedAt: new Date() },
      });
      if (result.count === 0)
        throw new HttpError(
          404,
          "SAMURAI_DEVICE_NOT_FOUND",
          "Подключённое устройство не найдено.",
        );
      response.json({ revoked: true });
    },
  );

  router.post("/samurai-sync/pair", async (request, response) => {
    const input = parseBody(pairingCodeSchema, request.body);
    const codeHash = hashSecret(input.code);
    const token = randomBytes(32).toString("base64url");
    const now = new Date();
    const deviceId = randomUUID();
    try {
      await database.$transaction(async (tx) => {
        const pairing = await tx.samuraiSyncPairingCode.findFirst({
          where: { codeHash, usedAt: null, expiresAt: { gt: now } },
          select: { id: true, ownerUserId: true },
        });
        if (!pairing)
          throw new HttpError(
            401,
            "SAMURAI_PAIRING_CODE_INVALID",
            "Код подключения недействителен или уже истёк.",
          );
        const claimed = await tx.samuraiSyncPairingCode.updateMany({
          where: { id: pairing.id, usedAt: null, expiresAt: { gt: now } },
          data: { usedAt: now },
        });
        if (claimed.count !== 1)
          throw new HttpError(
            401,
            "SAMURAI_PAIRING_CODE_INVALID",
            "Код подключения уже использован.",
          );
        await tx.samuraiSyncDevice.create({
          data: {
            id: deviceId,
            ownerUserId: pairing.ownerUserId,
            tokenHash: hashSecret(token),
            name: input.deviceName,
          },
        });
      });
    } catch (error) {
      if (error instanceof HttpError) throw error;
      throw error;
    }
    response.setHeader("Cache-Control", "no-store");
    response.status(201).json({ token, deviceId });
  });

  router.get(
    "/samurai-sync/snapshot",
    requireSyncDevice,
    async (_request, response) => {
      const device = getSyncDevice(response);
      const [clients, projects] = await Promise.all([
        database.samuraiWorkspaceClient.findMany({
          where: { ownerUserId: device.ownerUserId },
          orderBy: { createdAt: "asc" },
        }),
        database.samuraiWorkspaceProject.findMany({
          where: { ownerUserId: device.ownerUserId },
          orderBy: { createdAt: "asc" },
        }),
      ]);
      response.setHeader("Cache-Control", "no-store");
      response.json({
        clients: clients.map(mapClient),
        projects: projects.map(mapProject),
      });
    },
  );

  router.post(
    "/samurai-sync/snapshot",
    requireSyncDevice,
    async (request, response) => {
      const device = getSyncDevice(response);
      const input = parseBody(syncSnapshotSchema, request.body);
      try {
        const snapshot = await database.$transaction(async (tx) => {
          for (const client of input.clients) {
            const phoneKey = normalizePhoneKey(client.phone);
            if (phoneKey.length < 5)
              throw new HttpError(
                400,
                "INVALID_PHONE",
                "В записи клиента указан некорректный номер.",
              );
            const existing = await tx.samuraiWorkspaceClient.findFirst({
              where: { id: client.id, ownerUserId: device.ownerUserId },
            });
            if (!existing) {
              if (client.revision !== 0) throw throwSyncConflict();
              await tx.samuraiWorkspaceClient.create({
                data: {
                  id: client.id,
                  ownerUserId: device.ownerUserId,
                  name: client.name,
                  phone: client.phone,
                  phoneKey,
                  website: client.website,
                  address: client.address,
                  createdAt: new Date(client.createdAt),
                },
              });
              continue;
            }
            if (sameClient(existing, client, phoneKey)) continue;
            if (client.revision !== existing.revision)
              throw throwSyncConflict();
            const updated = await tx.samuraiWorkspaceClient.updateMany({
              where: {
                id: existing.id,
                ownerUserId: device.ownerUserId,
                revision: existing.revision,
              },
              data: {
                name: client.name,
                phone: client.phone,
                phoneKey,
                website: client.website,
                address: client.address,
                createdAt: new Date(client.createdAt),
                revision: { increment: 1 },
              },
            });
            if (updated.count !== 1) throw throwSyncConflict();
          }

          for (const project of input.projects) {
            const client = await tx.samuraiWorkspaceClient.findFirst({
              where: { id: project.clientId, ownerUserId: device.ownerUserId },
              select: { id: true },
            });
            if (!client)
              throw new HttpError(
                409,
                "SAMURAI_PROJECT_CLIENT_MISSING",
                "Сначала синхронизируйте клиента проекта.",
              );
            const existing = await tx.samuraiWorkspaceProject.findFirst({
              where: { id: project.id, ownerUserId: device.ownerUserId },
            });
            if (!existing) {
              if (project.revision !== 0) throw throwSyncConflict();
              await tx.samuraiWorkspaceProject.create({
                data: {
                  id: project.id,
                  ownerUserId: device.ownerUserId,
                  clientId: project.clientId,
                  title: project.title,
                  totalKopecks: BigInt(project.totalKopecks),
                  status: project.status,
                  createdAt: new Date(project.createdAt),
                  deadlineAt: toDate(project.deadlineAt),
                  nextAction: project.nextAction,
                  nextActionAt: toDate(project.nextActionAt),
                  notes: project.notes,
                  plannedMinutes: project.plannedMinutes,
                  estimateStage: project.estimateStage,
                  websiteMonitoringEnabled: project.websiteMonitoringEnabled,
                },
              });
              continue;
            }
            if (sameProject(existing, project)) continue;
            if (project.revision !== existing.revision)
              throw throwSyncConflict();
            const updated = await tx.samuraiWorkspaceProject.updateMany({
              where: {
                id: existing.id,
                ownerUserId: device.ownerUserId,
                revision: existing.revision,
              },
              data: {
                clientId: project.clientId,
                title: project.title,
                totalKopecks: BigInt(project.totalKopecks),
                status: project.status,
                createdAt: new Date(project.createdAt),
                deadlineAt: toDate(project.deadlineAt),
                nextAction: project.nextAction,
                nextActionAt: toDate(project.nextActionAt),
                notes: project.notes,
                plannedMinutes: project.plannedMinutes,
                estimateStage: project.estimateStage,
                websiteMonitoringEnabled: project.websiteMonitoringEnabled,
                revision: { increment: 1 },
              },
            });
            if (updated.count !== 1) throw throwSyncConflict();
          }

          const [clients, projects] = await Promise.all([
            tx.samuraiWorkspaceClient.findMany({
              where: { ownerUserId: device.ownerUserId },
              orderBy: { createdAt: "asc" },
            }),
            tx.samuraiWorkspaceProject.findMany({
              where: { ownerUserId: device.ownerUserId },
              orderBy: { createdAt: "asc" },
            }),
          ]);
          await tx.samuraiSyncDevice.update({
            where: { id: device.id },
            data: { lastSyncAt: new Date() },
          });
          return { clients, projects };
        });
        response.setHeader("Cache-Control", "no-store");
        response.json({
          clients: snapshot.clients.map(mapClient),
          projects: snapshot.projects.map(mapProject),
        });
      } catch (error) {
        if (error instanceof HttpError) throw error;
        if (
          error instanceof Prisma.PrismaClientKnownRequestError &&
          error.code === "P2002"
        ) {
          throw throwPhoneConflict();
        }
        throw error;
      }
    },
  );

  router.delete(
    "/samurai-sync/device",
    requireSyncDevice,
    async (_request, response) => {
      const device = getSyncDevice(response);
      await database.samuraiSyncDevice.updateMany({
        where: {
          id: device.id,
          ownerUserId: device.ownerUserId,
          revokedAt: null,
        },
        data: { revokedAt: new Date() },
      });
      response.json({ revoked: true });
    },
  );

  return router;
};
