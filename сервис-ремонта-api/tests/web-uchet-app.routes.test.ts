import express from "express";
import assert from "node:assert/strict";
import { once } from "node:events";
import test from "node:test";

import type { AndroidApkMetadataReader } from "../src/features/android-app/android-apk-metadata.js";
import type { AndroidApkStorage } from "../src/features/android-app/android-app.routes.js";
import {
  WEB_UCHET_APK_CONTENT_TYPE,
  WEB_UCHET_BACKUP_CONTENT_TYPE,
  WEB_UCHET_MAX_BACKUP_BYTES,
  WEB_UCHET_PACKAGE_NAME,
  type WebUchetEncryptedBackupStorage,
  createWebUchetApkRouter,
} from "../src/features/android-app/web-uchet-app.routes.js";
import { hashSessionToken } from "../src/features/auth/auth.middleware.js";
import type { DatabaseClient } from "../src/lib/database/database.js";
import { errorHandler } from "../src/lib/http/error-handler.js";

const zipHeader = Buffer.from([0x50, 0x4b, 0x03, 0x04, 0x14, 0, 0, 0]);
const encryptedBackup = (marker: number) => {
  const bytes = Buffer.alloc(38 + 16 + 1);
  bytes.write("WUBK", 0, "ascii");
  bytes[4] = 1;
  bytes[5] = 1;
  bytes.writeUInt32BE(600_000, 6);
  bytes[38] = marker;
  return bytes;
};

test("Жизнь самурая APK is private, uses its own package, and is restricted to full administrators", async (t) => {
  const tokens = {
    admin: "A".repeat(48),
    assistant: "S".repeat(48),
    customer: "C".repeat(48),
  };
  const users = [
    {
      id: "11111111-1111-4111-8111-111111111111",
      email: "admin@example.test",
      displayName: "Полный администратор",
      phoneNumber: null,
      avatarObjectId: null,
      role: "ADMIN" as const,
      isAdminAssistant: false,
      staffPermissions: [],
      staffPermissionsConfigured: true,
      active: true,
      mustChangePassword: false,
      token: tokens.admin,
    },
    {
      id: "22222222-2222-4222-8222-222222222222",
      email: "assistant@example.test",
      displayName: "Помощник",
      phoneNumber: null,
      avatarObjectId: null,
      role: "ADMIN" as const,
      isAdminAssistant: true,
      staffPermissions: ["staff_management"],
      staffPermissionsConfigured: true,
      active: true,
      mustChangePassword: false,
      token: tokens.assistant,
    },
    {
      id: "33333333-3333-4333-8333-333333333333",
      email: "customer@example.test",
      displayName: "Клиент",
      phoneNumber: null,
      avatarObjectId: null,
      role: "CUSTOMER" as const,
      isAdminAssistant: false,
      staffPermissions: [],
      staffPermissionsConfigured: true,
      active: true,
      mustChangePassword: false,
      token: tokens.customer,
    },
  ];
  const settings = new Map<string, unknown>();
  const objects = new Map<string, Buffer>();
  const backupObjects = new Map<string, Buffer>();
  let nextObjectId = 0;
  const database = {
    session: {
      findUnique: async ({ where }: { where: { tokenHash: string } }) => {
        const user = users.find(
          (candidate) => hashSessionToken(candidate.token) === where.tokenHash,
        );
        return user ? { expiresAt: new Date(Date.now() + 60_000), user } : null;
      },
    },
    appSetting: {
      findUnique: async ({ where }: { where: { key: string } }) => {
        const value = settings.get(where.key);
        return value === undefined ? null : { key: where.key, value };
      },
      upsert: async ({
        where,
        create,
        update,
      }: {
        where: { key: string };
        create: { value: unknown };
        update: { value: unknown };
      }) => {
        const value = settings.has(where.key) ? update.value : create.value;
        settings.set(where.key, value);
        return { key: where.key, value };
      },
    },
  };
  const storage: AndroidApkStorage = {
    upload: async (bytes) => {
      nextObjectId += 1;
      const id = `web-uchet-${nextObjectId}`;
      objects.set(id, Buffer.from(bytes));
      return id;
    },
    delete: async (objectId) => {
      objects.delete(objectId);
    },
    download: async (objectId) => {
      const bytes = objects.get(objectId);
      return bytes
        ? new Response(new Uint8Array(bytes), {
            headers: { "content-type": WEB_UCHET_APK_CONTENT_TYPE },
          })
        : new Response(null, { status: 404 });
    },
  };
  let nextBackupObjectId = 0;
  const backupStorage: WebUchetEncryptedBackupStorage = {
    upload: async (bytes) => {
      nextBackupObjectId += 1;
      const id = `backup-${nextBackupObjectId}`;
      backupObjects.set(id, Buffer.from(bytes));
      return id;
    },
    delete: async (objectId) => {
      backupObjects.delete(objectId);
    },
    download: async (objectId) => {
      const bytes = backupObjects.get(objectId);
      return bytes
        ? new Response(new Uint8Array(bytes), {
            headers: { "content-type": WEB_UCHET_BACKUP_CONTENT_TYPE },
          })
        : new Response(null, { status: 404 });
    },
  };
  const metadataReader: AndroidApkMetadataReader = async (bytes) => ({
    packageName:
      bytes.subarray(zipHeader.length).toString() === "wrong"
        ? "ru.utp.servise"
        : WEB_UCHET_PACKAGE_NAME,
    versionCode: bytes.subarray(zipHeader.length).toString() === "v2" ? 2 : 1,
    versionName:
      bytes.subarray(zipHeader.length).toString() === "v2" ? "1.0.1" : "1.0.0",
  });

  const app = express();
  app.use(express.json());
  app.use(
    "/api",
    createWebUchetApkRouter(
      database as unknown as DatabaseClient,
      storage,
      metadataReader,
      backupStorage,
    ),
  );
  app.use(errorHandler);
  const server = app.listen(0);
  await once(server, "listening");
  t.after(() => server.close());
  const address = server.address();
  assert.ok(address && typeof address !== "string");
  const baseUrl = `http://127.0.0.1:${address.port}/api/admin/web-uchet-app`;
  const authHeaders = (token: string) => ({ authorization: `Bearer ${token}` });
  const uploadHeaders = (token: string) => ({
    ...authHeaders(token),
    "content-type": WEB_UCHET_APK_CONTENT_TYPE,
  });

  assert.equal((await fetch(baseUrl)).status, 401);
  assert.equal(
    (await fetch(baseUrl, { headers: authHeaders(tokens.customer) })).status,
    403,
  );
  assert.equal(
    (await fetch(baseUrl, { headers: authHeaders(tokens.assistant) })).status,
    403,
  );
  assert.equal(
    (
      await fetch(`${baseUrl}/download`, {
        headers: authHeaders(tokens.assistant),
      })
    ).status,
    403,
  );

  const unavailable = await fetch(baseUrl, {
    headers: authHeaders(tokens.admin),
  });
  assert.equal(unavailable.status, 200);
  assert.equal((await unavailable.json()).apk.state, "unavailable");

  const invalid = await fetch(baseUrl, {
    method: "POST",
    headers: uploadHeaders(tokens.admin),
    body: Buffer.from("not an apk"),
  });
  assert.equal(invalid.status, 400);
  assert.equal(objects.size, 0);

  const wrongPackage = await fetch(baseUrl, {
    method: "POST",
    headers: uploadHeaders(tokens.admin),
    body: Buffer.concat([zipHeader, Buffer.from("wrong")]),
  });
  assert.equal(wrongPackage.status, 400);
  assert.equal(objects.size, 0);

  const firstBytes = Buffer.concat([zipHeader, Buffer.from("v1")]);
  const uploaded = await fetch(baseUrl, {
    method: "POST",
    headers: uploadHeaders(tokens.admin),
    body: firstBytes,
  });
  assert.equal(uploaded.status, 200);
  assert.equal((await uploaded.json()).apk.versionName, "1.0.0");
  assert.equal(objects.size, 1);

  const protectedDownload = await fetch(`${baseUrl}/download`, {
    headers: authHeaders(tokens.admin),
  });
  assert.equal(protectedDownload.status, 200);
  assert.equal(
    protectedDownload.headers.get("cache-control"),
    "private, no-store",
  );
  assert.equal(
    protectedDownload.headers.get("content-disposition"),
    'attachment; filename="ZhiznSamuraya.apk"',
  );
  assert.deepEqual(
    Buffer.from(await protectedDownload.arrayBuffer()),
    firstBytes,
  );
  assert.equal((await fetch(`${baseUrl}/download`)).status, 401);

  const older = await fetch(baseUrl, {
    method: "POST",
    headers: uploadHeaders(tokens.admin),
    body: firstBytes,
  });
  assert.equal(older.status, 409);
  assert.equal(objects.size, 1);

  const secondBytes = Buffer.concat([zipHeader, Buffer.from("v2")]);
  const replacement = await fetch(baseUrl, {
    method: "POST",
    headers: uploadHeaders(tokens.admin),
    body: secondBytes,
  });
  assert.equal(replacement.status, 200);
  assert.equal((await replacement.json()).apk.versionCode, 2);
  assert.equal(objects.size, 1);

  const removed = await fetch(baseUrl, {
    method: "DELETE",
    headers: authHeaders(tokens.admin),
  });
  assert.equal(removed.status, 200);
  assert.equal((await removed.json()).apk.state, "deleted");
  assert.equal(objects.size, 0);
  assert.equal(
    (await fetch(`${baseUrl}/download`, { headers: authHeaders(tokens.admin) }))
      .status,
    404,
  );

  const backupsUrl = `${baseUrl.replace("/admin/web-uchet-app", "")}/admin/web-uchet-backups`;
  const backupHeaders = (token: string) => ({
    ...authHeaders(token),
    "content-type": WEB_UCHET_BACKUP_CONTENT_TYPE,
  });
  assert.equal((await fetch(backupsUrl)).status, 401);
  assert.equal(
    (await fetch(backupsUrl, { headers: authHeaders(tokens.assistant) }))
      .status,
    403,
  );
  const noBackups = await fetch(backupsUrl, {
    headers: authHeaders(tokens.admin),
  });
  assert.equal(noBackups.status, 200);
  assert.equal(noBackups.headers.get("cache-control"), "private, no-store");
  assert.deepEqual((await noBackups.json()).backups.backups, []);

  const invalidEncryptedBackup = await fetch(backupsUrl, {
    method: "POST",
    headers: backupHeaders(tokens.admin),
    body: Buffer.from("not an encrypted backup"),
  });
  assert.equal(invalidEncryptedBackup.status, 400);
  assert.equal(backupObjects.size, 0);

  let newestBackupId = "";
  for (let marker = 1; marker <= 6; marker += 1) {
    const uploadedBackup = await fetch(backupsUrl, {
      method: "POST",
      headers: backupHeaders(tokens.admin),
      body: encryptedBackup(marker),
    });
    assert.equal(uploadedBackup.status, 200);
    const payload = await uploadedBackup.json();
    newestBackupId = payload.backups.backups[0].id;
    assert.equal(payload.backups.backups.length, Math.min(marker, 5));
  }
  assert.equal(backupObjects.size, 5);

  const listedBackups = await fetch(backupsUrl, {
    headers: authHeaders(tokens.admin),
  });
  const listedPayload = await listedBackups.json();
  assert.equal(listedPayload.backups.retentionLimit, 5);
  assert.equal(listedPayload.backups.backups.length, 5);
  assert.equal("objectId" in listedPayload.backups.backups[0], false);

  const backupDownload = await fetch(
    `${backupsUrl}/${newestBackupId}/download`,
    { headers: authHeaders(tokens.admin) },
  );
  assert.equal(backupDownload.status, 200);
  assert.equal(
    backupDownload.headers.get("cache-control"),
    "private, no-store",
  );
  assert.equal(
    backupDownload.headers.get("content-type"),
    WEB_UCHET_BACKUP_CONTENT_TYPE,
  );
  assert.equal(
    backupDownload.headers.get("content-disposition"),
    'attachment; filename="ZhiznSamuraya-backup.wubak"',
  );
  assert.deepEqual(
    Buffer.from(await backupDownload.arrayBuffer()),
    encryptedBackup(6),
  );
  assert.equal(
    (await fetch(`${backupsUrl}/${newestBackupId}/download`)).status,
    401,
  );
  assert.equal(
    (
      await fetch(`${backupsUrl}/not-a-uuid`, {
        method: "DELETE",
        headers: authHeaders(tokens.admin),
      })
    ).status,
    404,
  );

  const deleteBackup = await fetch(`${backupsUrl}/${newestBackupId}`, {
    method: "DELETE",
    headers: authHeaders(tokens.admin),
  });
  assert.equal(deleteBackup.status, 200);
  assert.equal((await deleteBackup.json()).backups.backups.length, 4);
  assert.equal(backupObjects.size, 4);
  assert.equal(WEB_UCHET_MAX_BACKUP_BYTES, 110 * 1024 * 1024);
});
