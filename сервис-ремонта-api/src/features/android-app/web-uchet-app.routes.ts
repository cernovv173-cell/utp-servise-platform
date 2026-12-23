import express, { type RequestHandler, Router } from "express";
import { createHash } from "node:crypto";
import { Readable } from "node:stream";
import { pipeline } from "node:stream/promises";
import { z } from "zod";

import { Prisma } from "../../generated/prisma/client.js";
import type { DatabaseClient } from "../../lib/database/database.js";
import { HttpError } from "../../lib/http/http-error.js";
import {
  type AuthenticatedUser,
  createRequireAuth,
} from "../auth/auth.middleware.js";
import { isFullAdmin } from "../auth/staff-permissions.js";
import {
  type AndroidApkMetadataReader,
  readAndroidApkMetadata,
} from "./android-apk-metadata.js";
import {
  deleteProjectApk,
  downloadProjectApk,
  uploadProjectApk,
} from "./android-app.storage.js";

export const WEB_UCHET_APK_CONTENT_TYPE =
  "application/vnd.android.package-archive";
export const WEB_UCHET_MAX_APK_BYTES = 100 * 1024 * 1024;
export const WEB_UCHET_PACKAGE_NAME = "ru.utp.webuchet";
const SETTING_KEY = "web_uchet_android_apk";
const FILE_NAME = "VebUchet.apk";

const activeRecordSchema = z
  .object({
    status: z.literal("available"),
    objectId: z.string().trim().min(1).max(255),
    sizeBytes: z.number().int().positive().max(WEB_UCHET_MAX_APK_BYTES),
    sha256: z.string().regex(/^[a-f0-9]{64}$/u),
    versionCode: z.number().int().positive().max(2_147_483_647),
    versionName: z.string().trim().min(1).max(100),
    uploadedAt: z.string().datetime(),
    pendingDeletionObjectIds: z
      .array(z.string().trim().min(1).max(255))
      .max(100),
  })
  .strict();
const deletedRecordSchema = z
  .object({
    status: z.literal("deleted"),
    deletedAt: z.string().datetime(),
    pendingDeletionObjectIds: z
      .array(z.string().trim().min(1).max(255))
      .max(100),
  })
  .strict();
const recordSchema = z.discriminatedUnion("status", [
  activeRecordSchema,
  deletedRecordSchema,
]);
type ApkRecord = z.infer<typeof recordSchema>;
type ActiveApkRecord = z.infer<typeof activeRecordSchema>;

type WebUchetApkStorage = {
  upload: typeof uploadProjectApk;
  delete: typeof deleteProjectApk;
  download: typeof downloadProjectApk;
};
type StorageDownload = WebUchetApkStorage["download"];

const storage: WebUchetApkStorage = {
  upload: uploadProjectApk,
  delete: deleteProjectApk,
  download: downloadProjectApk,
};

const apkBody: RequestHandler = express.raw({
  type: WEB_UCHET_APK_CONTENT_TYPE,
  limit: WEB_UCHET_MAX_APK_BYTES,
});

const fullAdminOnly: RequestHandler = (_request, response, next) => {
  const user = response.locals.authUser as AuthenticatedUser | undefined;
  if (!user) {
    next(new HttpError(401, "AUTHENTICATION_REQUIRED", "Войдите в аккаунт."));
    return;
  }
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

const findRecord = async (
  database: DatabaseClient,
): Promise<ApkRecord | null> => {
  const setting = await database.appSetting.findUnique({
    where: { key: SETTING_KEY },
  });
  if (!setting) return null;
  const parsed = recordSchema.safeParse(setting.value);
  if (!parsed.success) {
    throw new HttpError(
      500,
      "WEB_UCHET_APK_SETTINGS_INVALID",
      "Не удалось прочитать состояние APK ВебУчёта.",
    );
  }
  return parsed.data;
};

const saveRecord = async (
  database: DatabaseClient,
  record: ApkRecord,
): Promise<void> => {
  await database.appSetting.upsert({
    where: { key: SETTING_KEY },
    create: { key: SETTING_KEY, value: record as Prisma.InputJsonValue },
    update: { value: record as Prisma.InputJsonValue },
  });
};

const cleanupRetiredObjects = async (
  database: DatabaseClient,
  deleteObject: WebUchetApkStorage["delete"],
  record: ApkRecord,
): Promise<ApkRecord> => {
  const failed: string[] = [];
  for (const objectId of record.pendingDeletionObjectIds) {
    try {
      await deleteObject(objectId);
    } catch {
      failed.push(objectId);
    }
  }
  if (failed.length === record.pendingDeletionObjectIds.length) return record;
  const updated = { ...record, pendingDeletionObjectIds: failed } as ApkRecord;
  await saveRecord(database, updated);
  return updated;
};

const recordInfo = (record: ApkRecord | null) => {
  if (!record || record.status === "deleted") {
    return {
      state:
        record?.status === "deleted"
          ? ("deleted" as const)
          : ("unavailable" as const),
      fileName: null,
      sizeBytes: null,
      sha256: null,
      versionCode: null,
      versionName: null,
      uploadedAt: record?.status === "deleted" ? record.deletedAt : null,
      pendingDeletionCount: record?.pendingDeletionObjectIds.length ?? 0,
    };
  }
  return {
    state: "available" as const,
    fileName: FILE_NAME,
    sizeBytes: record.sizeBytes,
    sha256: record.sha256,
    versionCode: record.versionCode,
    versionName: record.versionName,
    uploadedAt: record.uploadedAt,
    pendingDeletionCount: record.pendingDeletionObjectIds.length,
  };
};

const readUpload = (request: express.Request): Buffer => {
  if (
    request.header("content-type")?.split(";", 1)[0]?.trim().toLowerCase() !==
    WEB_UCHET_APK_CONTENT_TYPE
  ) {
    throw new HttpError(400, "INVALID_APK", "Выберите APK-файл ВебУчёта.");
  }
  const bytes = Buffer.isBuffer(request.body) ? request.body : Buffer.alloc(0);
  if (
    bytes.length < 4 ||
    bytes[0] !== 0x50 ||
    bytes[1] !== 0x4b ||
    bytes[2] !== 0x03 ||
    bytes[3] !== 0x04
  ) {
    throw new HttpError(
      400,
      "INVALID_APK",
      "Выберите корректный APK-файл приложения Android.",
    );
  }
  if (bytes.length > WEB_UCHET_MAX_APK_BYTES) {
    throw new HttpError(
      413,
      "APK_TOO_LARGE",
      "Размер APK не должен превышать 100 МБ.",
    );
  }
  return bytes;
};

export const createWebUchetApkRouter = (
  database: DatabaseClient,
  apkStorage: WebUchetApkStorage = storage,
  readApkMetadata: AndroidApkMetadataReader = readAndroidApkMetadata,
): Router => {
  const router = Router();
  const requireAuth = createRequireAuth(database);
  const requireFullAdmin: RequestHandler[] = [requireAuth, fullAdminOnly];

  router.get(
    "/admin/web-uchet-app",
    ...requireFullAdmin,
    async (_request, response) => {
      response.setHeader("Cache-Control", "private, no-store");
      response.json({ apk: recordInfo(await findRecord(database)) });
    },
  );

  router.get(
    "/admin/web-uchet-app/download",
    ...requireFullAdmin,
    async (_request, response) => {
      const record = await findRecord(database);
      if (record?.status !== "available") {
        throw new HttpError(
          404,
          "WEB_UCHET_APK_NOT_FOUND",
          "APK ВебУчёта ещё не загружен.",
        );
      }
      const file = await apkStorage.download(record.objectId);
      if (!file.ok || !file.body) {
        throw new HttpError(
          502,
          "WEB_UCHET_APK_DOWNLOAD_FAILED",
          "Не удалось скачать APK ВебУчёта.",
        );
      }
      response.status(200);
      response.setHeader("Cache-Control", "private, no-store");
      response.setHeader("Content-Type", WEB_UCHET_APK_CONTENT_TYPE);
      response.setHeader(
        "Content-Disposition",
        `attachment; filename="${FILE_NAME}"`,
      );
      response.setHeader("Content-Length", String(record.sizeBytes));
      await pipeline(
        Readable.fromWeb(
          file.body as import("node:stream/web").ReadableStream<Uint8Array>,
        ),
        response,
      );
    },
  );

  router.post(
    "/admin/web-uchet-app",
    ...requireFullAdmin,
    apkBody,
    async (request, response) => {
      const bytes = readUpload(request);
      const metadata = await readApkMetadata(bytes);
      if (metadata.packageName !== WEB_UCHET_PACKAGE_NAME) {
        throw new HttpError(
          400,
          "WRONG_APK_PACKAGE",
          "Этот файл не является приложением «ВебУчёт».",
        );
      }
      if (
        !Number.isSafeInteger(metadata.versionCode) ||
        metadata.versionCode <= 0 ||
        !metadata.versionName.trim() ||
        metadata.versionName.length > 100
      ) {
        throw new HttpError(
          400,
          "INVALID_APP_VERSION",
          "Не удалось прочитать версию из APK.",
        );
      }
      const previous = await findRecord(database);
      if (
        previous?.status === "available" &&
        metadata.versionCode <= previous.versionCode
      ) {
        throw new HttpError(
          409,
          "APP_VERSION_NOT_NEWER",
          "Номер сборки должен быть выше текущего.",
        );
      }
      const objectId = await apkStorage.upload(bytes);
      const uploadedAt = new Date().toISOString();
      const nextRecord: ActiveApkRecord = {
        status: "available",
        objectId,
        sizeBytes: bytes.length,
        sha256: createHash("sha256").update(bytes).digest("hex"),
        versionCode: metadata.versionCode,
        versionName: metadata.versionName.trim(),
        uploadedAt,
        pendingDeletionObjectIds: [
          ...new Set([
            ...(previous?.pendingDeletionObjectIds ?? []),
            ...(previous?.status === "available" ? [previous.objectId] : []),
          ]),
        ],
      };
      try {
        await saveRecord(database, nextRecord);
      } catch (failure) {
        await apkStorage.delete(objectId).catch(() => undefined);
        throw failure;
      }
      const cleaned = await cleanupRetiredObjects(
        database,
        apkStorage.delete,
        nextRecord,
      );
      response.json({
        apk: recordInfo(cleaned),
        cleanupPending: cleaned.pendingDeletionObjectIds.length > 0,
      });
    },
  );

  router.post(
    "/admin/web-uchet-app/cleanup",
    ...requireFullAdmin,
    async (_request, response) => {
      const record = await findRecord(database);
      if (!record) {
        response.json({ cleanupPending: false, pendingDeletionCount: 0 });
        return;
      }
      const cleaned = await cleanupRetiredObjects(
        database,
        apkStorage.delete,
        record,
      );
      response.json({
        cleanupPending: cleaned.pendingDeletionObjectIds.length > 0,
        pendingDeletionCount: cleaned.pendingDeletionObjectIds.length,
      });
    },
  );

  router.delete(
    "/admin/web-uchet-app",
    ...requireFullAdmin,
    async (_request, response) => {
      const previous = await findRecord(database);
      const record: ApkRecord = {
        status: "deleted",
        deletedAt: new Date().toISOString(),
        pendingDeletionObjectIds: [
          ...new Set([
            ...(previous?.pendingDeletionObjectIds ?? []),
            ...(previous?.status === "available" ? [previous.objectId] : []),
          ]),
        ],
      };
      await saveRecord(database, record);
      const cleaned = await cleanupRetiredObjects(
        database,
        apkStorage.delete,
        record,
      );
      response.json({
        apk: recordInfo(cleaned),
        cleanupPending: cleaned.pendingDeletionObjectIds.length > 0,
      });
    },
  );

  return router;
};

export type { StorageDownload };
