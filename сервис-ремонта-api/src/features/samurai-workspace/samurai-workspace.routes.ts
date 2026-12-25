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
import {
  type RegionalWebsiteChecker,
  createRegionalWebsiteChecker,
  regionalWebsiteCheckRequestSchema,
} from "./regional-website-check.js";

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
    plannedMinutes: z.number().int().min(0).max(525_600).default(0),
    initialTasks: z
      .array(z.string().trim().min(1).max(240))
      .max(100)
      .default([]),
  })
  .strict();
const updateProjectPlanSchema = z
  .object({
    expectedRevision: z.number().int().min(0).max(2_147_483_646),
    nextAction: z.string().trim().max(500),
    nextActionAt: z.string().datetime().nullable(),
  })
  .strict();
const updateProjectSchema = z
  .object({
    expectedRevision: z.number().int().min(1).max(2_147_483_646),
    title: z.string().trim().min(1).max(160),
    totalKopecks: z.string().regex(/^[1-9]\d{0,15}$/u),
    status: z.enum(["ACCEPTED", "REVISION", "COMPLETED"]),
    deadlineAt: z.string().datetime().nullable(),
    nextAction: z.string().trim().max(500),
    nextActionAt: z.string().datetime().nullable(),
    notes: z.string().trim().max(5000),
    plannedMinutes: z.number().int().min(0).max(525_600),
    estimateStage: z.enum(["DRAFT", "SENT", "APPROVED", "INVOICE_SENT"]),
  })
  .strict();
const updateClientSchema = z
  .object({
    expectedRevision: z.number().int().min(1).max(2_147_483_646),
    name: z.string().trim().min(1).max(120),
    phone: phoneSchema,
    website: z.string().trim().max(255),
    address: z.string().trim().max(500),
  })
  .strict();
const clientInteractionSchema = z
  .object({
    id: z.string().uuid(),
    summary: z.string().trim().min(1).max(1000),
    happenedAt: z.string().datetime(),
    nextAction: z.string().trim().max(500).default(""),
    reminderAt: z.string().datetime().nullable().default(null),
  })
  .strict();
const clientRenewalSchema = z
  .object({
    id: z.string().uuid(),
    serviceName: z.string().trim().min(1).max(160),
    dueAt: z.string().datetime(),
    priceKopecks: z
      .string()
      .regex(/^(0|[1-9]\d{0,15})$/u)
      .default("0"),
    intervalMonths: z.number().int().min(1).max(120).nullable().default(null),
    notes: z.string().trim().max(500).default(""),
  })
  .strict();
const clientContactSchema = z
  .object({
    id: z.string().uuid(),
    name: z.string().trim().min(1).max(120),
    phone: z
      .string()
      .trim()
      .min(5)
      .max(40)
      .refine((phone) => phone.replace(/\D/gu, "").length >= 5),
  })
  .strict();
const clientDetailsSchema = z
  .object({
    pipelineStage: z
      .enum(["NEW", "CONTACT", "ESTIMATE_SENT", "IN_PROGRESS", "COMPLETED"])
      .default("NEW"),
    notes: z.string().trim().max(3000).default(""),
    interactions: z.array(clientInteractionSchema).max(300).default([]),
    renewals: z.array(clientRenewalSchema).max(100).default([]),
    contacts: z.array(clientContactSchema).max(50).default([]),
  })
  .strict();
const projectPaymentSchema = z
  .object({
    id: z.string().uuid(),
    amountKopecks: z.string().regex(/^[1-9]\d{0,15}$/u),
    kind: z.enum(["ADVANCE", "PARTIAL", "FINAL"]),
    paidAt: z.string().datetime(),
    note: z.string().trim().max(500).default(""),
  })
  .strict();
const projectExpenseSchema = z
  .object({
    id: z.string().uuid(),
    title: z.string().trim().min(1).max(160),
    amountKopecks: z.string().regex(/^[1-9]\d{0,15}$/u),
    spentAt: z.string().datetime(),
  })
  .strict();
const projectTaskSchema = z
  .object({
    id: z.string().uuid(),
    title: z.string().trim().min(1).max(240),
    completed: z.boolean().default(false),
    createdAt: z.string().datetime(),
  })
  .strict();
const projectLinkSchema = z
  .object({
    id: z.string().uuid(),
    title: z.string().trim().min(1).max(120),
    url: z.string().url().max(1000),
  })
  .strict();
const projectTimeEntrySchema = z
  .object({
    id: z.string().uuid(),
    startedAt: z.string().datetime(),
    endedAt: z.string().datetime().nullable(),
    note: z.string().trim().max(500).default(""),
  })
  .strict();
const estimateItemSchema = z
  .object({
    id: z.string().uuid(),
    title: z.string().trim().min(1).max(160),
    amountKopecks: z.string().regex(/^[1-9]\d{0,15}$/u),
  })
  .strict();
const projectDetailsSchema = z
  .object({
    payments: z.array(projectPaymentSchema).max(300).default([]),
    expenses: z.array(projectExpenseSchema).max(300).default([]),
    tasks: z.array(projectTaskSchema).max(300).default([]),
    links: z.array(projectLinkSchema).max(100).default([]),
    timeEntries: z.array(projectTimeEntrySchema).max(1000).default([]),
    estimateItems: z.array(estimateItemSchema).max(100).default([]),
  })
  .strict();
const updateClientDetailsSchema = z
  .object({
    expectedDetailsRevision: z.number().int().min(1).max(2_147_483_646),
    details: clientDetailsSchema,
  })
  .strict();
const updateProjectDetailsSchema = z
  .object({
    expectedDetailsRevision: z.number().int().min(1).max(2_147_483_646),
    details: projectDetailsSchema,
  })
  .strict();
const clientParamsSchema = z.object({ clientId: z.string().uuid() }).strict();
const projectParamsSchema = z.object({ projectId: z.string().uuid() }).strict();
const dateTimeSchema = z.string().datetime();
const reminderRepeatRuleSchema = z.enum(["NONE", "DAILY", "WEEKLY", "MONTHLY"]);
const createReminderSchema = z
  .object({
    title: z.string().trim().min(1).max(180),
    dueAt: dateTimeSchema,
    repeatRule: reminderRepeatRuleSchema,
  })
  .strict();
const reminderParamsSchema = z
  .object({ reminderId: z.string().uuid() })
  .strict();
const reminderActionSchema = z.discriminatedUnion("action", [
  z.object({ action: z.literal("snooze") }).strict(),
  z
    .object({ action: z.literal("done"), nextDueAt: dateTimeSchema.nullable() })
    .strict(),
]);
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
const mapReminder = (reminder: {
  id: string;
  title: string;
  dueAt: Date;
  repeatAnchorAt: Date;
  repeatRule: string;
  createdAt: Date;
  updatedAt: Date;
}) => ({
  id: reminder.id,
  title: reminder.title,
  dueAt: reminder.dueAt.toISOString(),
  repeatAnchorAt: reminder.repeatAnchorAt.toISOString(),
  repeatRule: reminder.repeatRule,
  createdAt: reminder.createdAt.toISOString(),
  updatedAt: reminder.updatedAt.toISOString(),
});
const mapAdminClient = (
  client: Parameters<typeof mapClient>[0] & {
    webDetails?: Prisma.JsonValue;
    webDetailsRevision?: number;
  },
) => ({
  ...mapClient(client),
  details: clientDetailsSchema.parse(client.webDetails ?? {}),
  detailsRevision: client.webDetailsRevision ?? 1,
});
const mapAdminProject = (
  project: Parameters<typeof mapProject>[0] & {
    webDetails?: Prisma.JsonValue;
    webDetailsRevision?: number;
    client: { name: string };
  },
) => ({
  ...mapProject(project),
  clientName: project.client.name,
  details: projectDetailsSchema.parse(project.webDetails ?? {}),
  detailsRevision: project.webDetailsRevision ?? 1,
});

type CreateSamuraiWorkspaceRouterOptions = {
  readonly regionalWebsiteChecker?: RegionalWebsiteChecker;
};

export const createSamuraiWorkspaceRouter = (
  database: DatabaseClient,
  options: CreateSamuraiWorkspaceRouterOptions = {},
): Router => {
  const router = Router();
  const requireAuth = createRequireAuth(database);
  const requireFullAdmin = [requireAuth, fullAdminOnly];
  const requireSyncDevice = createRequireSyncDevice(database);
  const checkWebsiteByRegion =
    options.regionalWebsiteChecker ?? createRegionalWebsiteChecker();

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
        clients: clients.map(mapAdminClient),
        projects: projects.map(mapAdminProject),
      });
    },
  );

  router.get(
    "/admin/samurai-workspace/reminders",
    ...requireFullAdmin,
    async (_request, response) => {
      const ownerUserId = getAuthenticatedUser(response).id;
      const reminders = await database.samuraiWorkspaceReminder.findMany({
        where: { ownerUserId },
        orderBy: [{ dueAt: "asc" }, { createdAt: "asc" }],
        take: 500,
      });
      response.setHeader("Cache-Control", "private, no-store");
      response.json({ reminders: reminders.map(mapReminder) });
    },
  );

  router.post(
    "/admin/samurai-workspace/reminders",
    ...requireFullAdmin,
    async (request, response) => {
      const input = parseBody(createReminderSchema, request.body);
      const ownerUserId = getAuthenticatedUser(response).id;
      const dueAt = new Date(input.dueAt);
      if (dueAt.getTime() <= Date.now()) {
        throw new HttpError(
          400,
          "SAMURAI_REMINDER_MUST_BE_FUTURE",
          "Выберите время напоминания в будущем.",
        );
      }
      const reminder = await database.samuraiWorkspaceReminder.create({
        data: {
          id: randomUUID(),
          ownerUserId,
          title: input.title,
          dueAt,
          repeatAnchorAt: dueAt,
          repeatRule: input.repeatRule,
        },
      });
      response.status(201).json({ reminder: mapReminder(reminder) });
    },
  );

  router.patch(
    "/admin/samurai-workspace/reminders/:reminderId",
    ...requireFullAdmin,
    async (request, response) => {
      const { reminderId } = parseBody(reminderParamsSchema, request.params);
      const input = parseBody(reminderActionSchema, request.body);
      const ownerUserId = getAuthenticatedUser(response).id;
      const current = await database.samuraiWorkspaceReminder.findFirst({
        where: { id: reminderId, ownerUserId },
      });
      if (!current)
        throw new HttpError(
          404,
          "SAMURAI_REMINDER_NOT_FOUND",
          "Напоминание не найдено.",
        );

      if (input.action === "done" && current.repeatRule === "NONE") {
        if (input.nextDueAt !== null) {
          throw new HttpError(
            400,
            "INVALID_REMINDER_OCCURRENCE",
            "Для одноразового напоминания не задаётся повтор.",
          );
        }
        const deleted = await database.samuraiWorkspaceReminder.deleteMany({
          where: { id: reminderId, ownerUserId },
        });
        if (deleted.count !== 1)
          throw new HttpError(
            409,
            "SAMURAI_REMINDER_CHANGED",
            "Напоминание уже изменилось. Обновите страницу.",
          );
        response.json({ reminder: null, deleted: true });
        return;
      }

      const dueAt =
        input.action === "snooze"
          ? new Date(Date.now() + 10 * 60_000)
          : input.nextDueAt
            ? new Date(input.nextDueAt)
            : null;
      if (!dueAt || dueAt.getTime() <= Date.now()) {
        throw new HttpError(
          400,
          "INVALID_REMINDER_OCCURRENCE",
          "Для повторяющегося напоминания укажите следующее время в будущем.",
        );
      }
      const updated = await database.samuraiWorkspaceReminder.updateMany({
        where: { id: reminderId, ownerUserId, dueAt: current.dueAt },
        data: { dueAt },
      });
      if (updated.count !== 1)
        throw new HttpError(
          409,
          "SAMURAI_REMINDER_CHANGED",
          "Напоминание уже изменилось. Обновите страницу.",
        );
      const reminder = await database.samuraiWorkspaceReminder.findFirst({
        where: { id: reminderId, ownerUserId },
      });
      response.json({
        reminder: reminder ? mapReminder(reminder) : null,
        deleted: false,
      });
    },
  );

  router.delete(
    "/admin/samurai-workspace/reminders/:reminderId",
    ...requireFullAdmin,
    async (request, response) => {
      const { reminderId } = parseBody(reminderParamsSchema, request.params);
      const ownerUserId = getAuthenticatedUser(response).id;
      const deleted = await database.samuraiWorkspaceReminder.deleteMany({
        where: { id: reminderId, ownerUserId },
      });
      if (deleted.count !== 1)
        throw new HttpError(
          404,
          "SAMURAI_REMINDER_NOT_FOUND",
          "Напоминание не найдено.",
        );
      response.json({ deleted: true });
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
        response.status(201).json({ client: mapAdminClient(client) });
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
      const created = await database.samuraiWorkspaceProject.create({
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
          plannedMinutes: input.plannedMinutes,
          webDetails: {
            payments: [],
            expenses: [],
            tasks: input.initialTasks.map((title) => ({
              id: randomUUID(),
              title,
              completed: false,
              createdAt: new Date().toISOString(),
            })),
            links: [],
            timeEntries: [],
            estimateItems: [],
          } satisfies Prisma.InputJsonValue,
        },
      });
      const project = await database.samuraiWorkspaceProject.findFirst({
        where: { id: created.id, ownerUserId },
        include: { client: { select: { name: true } } },
      });
      if (!project)
        throw new HttpError(
          404,
          "SAMURAI_PROJECT_NOT_FOUND",
          "Проект не найден.",
        );
      response.status(201).json({ project: mapAdminProject(project) });
    },
  );

  router.patch(
    "/admin/samurai-workspace/clients/:clientId",
    ...requireFullAdmin,
    async (request, response) => {
      const { clientId } = parseBody(clientParamsSchema, request.params);
      const input = parseBody(updateClientSchema, request.body);
      const ownerUserId = getAuthenticatedUser(response).id;
      const phoneKey = normalizePhoneKey(input.phone);
      if (phoneKey.length < 5) {
        throw new HttpError(
          400,
          "INVALID_PHONE",
          "Укажите корректный номер телефона.",
        );
      }
      const current = await database.samuraiWorkspaceClient.findFirst({
        where: { id: clientId, ownerUserId },
        select: { id: true, revision: true },
      });
      if (!current)
        throw new HttpError(
          404,
          "SAMURAI_CLIENT_NOT_FOUND",
          "Клиент не найден.",
        );
      if (current.revision !== input.expectedRevision)
        throw new HttpError(
          409,
          "SAMURAI_CLIENT_CHANGED",
          "Карточка клиента уже изменилась. Обновите страницу и повторите действие.",
        );
      try {
        const updated = await database.samuraiWorkspaceClient.updateMany({
          where: {
            id: clientId,
            ownerUserId,
            revision: input.expectedRevision,
          },
          data: {
            name: input.name,
            phone: input.phone,
            phoneKey,
            website: input.website,
            address: input.address,
            revision: { increment: 1 },
          },
        });
        if (updated.count !== 1)
          throw new HttpError(
            409,
            "SAMURAI_CLIENT_CHANGED",
            "Карточка клиента уже изменилась. Обновите страницу и повторите действие.",
          );
      } catch (error) {
        if (
          error instanceof Prisma.PrismaClientKnownRequestError &&
          error.code === "P2002"
        )
          throw throwPhoneConflict();
        throw error;
      }
      const client = await database.samuraiWorkspaceClient.findFirst({
        where: { id: clientId, ownerUserId },
      });
      if (!client)
        throw new HttpError(
          404,
          "SAMURAI_CLIENT_NOT_FOUND",
          "Клиент не найден.",
        );
      response.json({ client: mapAdminClient(client) });
    },
  );

  router.patch(
    "/admin/samurai-workspace/clients/:clientId/details",
    ...requireFullAdmin,
    async (request, response) => {
      const { clientId } = parseBody(clientParamsSchema, request.params);
      const input = parseBody(updateClientDetailsSchema, request.body);
      const ownerUserId = getAuthenticatedUser(response).id;
      const updated = await database.samuraiWorkspaceClient.updateMany({
        where: {
          id: clientId,
          ownerUserId,
          webDetailsRevision: input.expectedDetailsRevision,
        },
        data: {
          webDetails: input.details as Prisma.InputJsonValue,
          webDetailsRevision: { increment: 1 },
        },
      });
      if (updated.count !== 1)
        throw new HttpError(
          409,
          "SAMURAI_CLIENT_DETAILS_CHANGED",
          "Дополнительные данные клиента уже изменились. Обновите страницу и повторите действие.",
        );
      const client = await database.samuraiWorkspaceClient.findFirst({
        where: { id: clientId, ownerUserId },
      });
      if (!client)
        throw new HttpError(
          404,
          "SAMURAI_CLIENT_NOT_FOUND",
          "Клиент не найден.",
        );
      response.json({ client: mapAdminClient(client) });
    },
  );

  router.patch(
    "/admin/samurai-workspace/projects/:projectId",
    ...requireFullAdmin,
    async (request, response) => {
      const { projectId } = parseBody(projectParamsSchema, request.params);
      const input = parseBody(updateProjectSchema, request.body);
      const ownerUserId = getAuthenticatedUser(response).id;
      const updated = await database.samuraiWorkspaceProject.updateMany({
        where: { id: projectId, ownerUserId, revision: input.expectedRevision },
        data: {
          title: input.title,
          totalKopecks: BigInt(input.totalKopecks),
          status: input.status,
          deadlineAt: toDate(input.deadlineAt),
          nextAction: input.nextAction,
          nextActionAt: toDate(input.nextActionAt),
          notes: input.notes,
          plannedMinutes: input.plannedMinutes,
          estimateStage: input.estimateStage,
          revision: { increment: 1 },
        },
      });
      if (updated.count !== 1) {
        const exists = await database.samuraiWorkspaceProject.findFirst({
          where: { id: projectId, ownerUserId },
          select: { id: true },
        });
        if (!exists)
          throw new HttpError(
            404,
            "SAMURAI_PROJECT_NOT_FOUND",
            "Проект не найден.",
          );
        throw new HttpError(
          409,
          "SAMURAI_PROJECT_CHANGED",
          "Проект уже изменился. Обновите страницу и повторите действие.",
        );
      }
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
      response.json({ project: mapAdminProject(project) });
    },
  );

  router.patch(
    "/admin/samurai-workspace/projects/:projectId/details",
    ...requireFullAdmin,
    async (request, response) => {
      const { projectId } = parseBody(projectParamsSchema, request.params);
      const input = parseBody(updateProjectDetailsSchema, request.body);
      const ownerUserId = getAuthenticatedUser(response).id;
      const updated = await database.samuraiWorkspaceProject.updateMany({
        where: {
          id: projectId,
          ownerUserId,
          webDetailsRevision: input.expectedDetailsRevision,
        },
        data: {
          webDetails: input.details as Prisma.InputJsonValue,
          webDetailsRevision: { increment: 1 },
        },
      });
      if (updated.count !== 1)
        throw new HttpError(
          409,
          "SAMURAI_PROJECT_DETAILS_CHANGED",
          "Дополнительные данные проекта уже изменились. Обновите страницу и повторите действие.",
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
      response.json({ project: mapAdminProject(project) });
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

  router.post(
    "/samurai-sync/website-check",
    requireSyncDevice,
    async (request, response) => {
      const device = getSyncDevice(response);
      const input = parseBody(regionalWebsiteCheckRequestSchema, request.body);
      const regions = await checkWebsiteByRegion(
        device.id,
        new URL(input.origin).origin,
        input.regions,
      );
      response.setHeader("Cache-Control", "no-store");
      response.json({ regions });
    },
  );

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
