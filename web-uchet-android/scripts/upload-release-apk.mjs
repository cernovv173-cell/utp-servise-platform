#!/usr/bin/env node

import { createHash } from "node:crypto";
import { readFile, stat } from "node:fs/promises";
import { existsSync } from "node:fs";
import { homedir } from "node:os";
import { dirname, isAbsolute, join, resolve } from "node:path";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";

const API_BASE_URL =
  "https://610ebc12-f799-5493-b3c4-7a08382e538c.projects.amazi.pro/api";
const PACKAGE_NAME = "ru.utp.webuchet";
const APK_CONTENT_TYPE = "application/vnd.android.package-archive";
const MAX_APK_BYTES = 100 * 1024 * 1024;
const ACTIVE_SIGNER_SHA256 =
  "e9fb0faea04de06ef79b514d6f7b6bda941a13d77329647c90a02af291557593";
const PROJECT_DIR = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const DEFAULT_APK_PATH = join(
  PROJECT_DIR,
  "app/build/outputs/apk/release/app-release.apk",
);

const argumentList = process.argv.slice(2);
const verifyOnly = argumentList.includes("--verify-only");
const apkArgument = argumentList.find((argument) => !argument.startsWith("--"));
const apkPath = resolve(apkArgument ?? DEFAULT_APK_PATH);

const findBuildTool = (environmentKey, executableName) => {
  const candidates = [
    process.env[environmentKey],
    process.env.ANDROID_HOME &&
      join(process.env.ANDROID_HOME, "build-tools/36.0.0", executableName),
    process.env.ANDROID_SDK_ROOT &&
      join(process.env.ANDROID_SDK_ROOT, "build-tools/36.0.0", executableName),
    join(homedir(), "Android/Sdk/build-tools/36.0.0", executableName),
    executableName,
  ].filter(Boolean);

  return (
    candidates.find((candidate) =>
      isAbsolute(candidate)
        ? existsSync(candidate)
        : candidate === executableName,
    ) ?? executableName
  );
};

const runTool = (executable, args) => {
  const result = spawnSync(executable, args, { encoding: "utf8" });
  if (result.error || result.status !== 0) {
    throw new Error(
      `Не удалось проверить APK инструментом ${executable}. Установите Android Build Tools 36.0.0 или задайте путь через AAPT/APKSIGNER.`,
    );
  }
  return result.stdout;
};

const inspectApk = async (path) => {
  const fileInfo = await stat(path).catch(() => null);
  if (
    !fileInfo?.isFile() ||
    fileInfo.size <= 0 ||
    fileInfo.size > MAX_APK_BYTES
  ) {
    throw new Error("APK не найден или его размер превышает 100 МБ.");
  }

  const aapt = findBuildTool("AAPT", "aapt");
  const apksigner = findBuildTool("APKSIGNER", "apksigner");
  const badging = runTool(aapt, ["dump", "badging", path]);
  const packageLine = badging.match(
    /^package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'/mu,
  );
  if (!packageLine) throw new Error("Не удалось прочитать версию APK.");

  const [, packageName, rawVersionCode, versionName] = packageLine;
  const versionCode = Number(rawVersionCode);
  if (
    packageName !== PACKAGE_NAME ||
    !Number.isSafeInteger(versionCode) ||
    versionCode <= 0 ||
    versionCode > 2_147_483_647 ||
    !versionName.trim()
  ) {
    throw new Error("APK имеет неверный пакет или некорректную версию.");
  }

  const signerOutput = runTool(apksigner, ["verify", "--print-certs", path]);
  const signerMatch = signerOutput.match(
    /Signer #1 certificate SHA-256 digest:\s*([a-f0-9]{64})/iu,
  );
  const signerSha256 = signerMatch?.[1]?.toLowerCase();
  if (!signerSha256)
    throw new Error("APK не подписан распознаваемым сертификатом.");
  if (signerSha256 !== ACTIVE_SIGNER_SHA256) {
    throw new Error(
      "Подпись APK не совпадает с ключом текущего приложения. Загрузка отменена, чтобы не сломать установку обновления поверх существующей версии.",
    );
  }

  const bytes = await readFile(path);
  return {
    path,
    packageName,
    versionCode,
    versionName: versionName.trim(),
    sizeBytes: bytes.length,
    sha256: createHash("sha256").update(bytes).digest("hex"),
    signerSha256,
    bytes,
  };
};

const readJson = async (response, label) => {
  const text = await response.text();
  let payload = {};
  if (text) {
    try {
      payload = JSON.parse(text);
    } catch {
      throw new Error(`${label}: сервер вернул некорректный ответ.`);
    }
  }
  if (!response.ok) {
    const message = payload?.error?.message;
    throw new Error(
      typeof message === "string" && message.trim()
        ? message
        : `${label}: HTTP ${response.status}.`,
    );
  }
  return payload;
};

const requestJson = async (path, { method = "GET", token, body } = {}) => {
  const headers = { Accept: "application/json" };
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined)
    headers["Content-Type"] = "application/json; charset=utf-8";

  const response = await fetch(`${API_BASE_URL}${path}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
    redirect: "error",
  });
  return readJson(response, "Не удалось выполнить запрос к API");
};

const uploadApk = async (artifact, token) => {
  const response = await fetch(`${API_BASE_URL}/admin/web-uchet-app`, {
    method: "POST",
    headers: {
      Accept: "application/json",
      Authorization: `Bearer ${token}`,
      "Content-Type": APK_CONTENT_TYPE,
    },
    body: artifact.bytes,
    redirect: "error",
  });
  return readJson(response, "Не удалось загрузить APK");
};

try {
  if (new URL(API_BASE_URL).protocol !== "https:") {
    throw new Error("Загрузка APK разрешена только через HTTPS.");
  }

  const artifact = await inspectApk(apkPath);
  if (verifyOnly) {
    console.log(
      JSON.stringify(
        {
          packageName: artifact.packageName,
          versionName: artifact.versionName,
          versionCode: artifact.versionCode,
          sizeBytes: artifact.sizeBytes,
          sha256: artifact.sha256,
          signerSha256: artifact.signerSha256,
        },
        null,
        2,
      ),
    );
    process.exit(0);
  }

  const identifier = process.env.WEBUCHET_ADMIN_IDENTIFIER?.trim();
  const password = process.env.WEBUCHET_ADMIN_PASSWORD;
  if (!identifier || !password) {
    throw new Error(
      "Для загрузки нужны WEBUCHET_ADMIN_IDENTIFIER и WEBUCHET_ADMIN_PASSWORD. Передавайте их только через защищённое окружение.",
    );
  }

  const login = await requestJson("/auth/login", {
    method: "POST",
    body: { email: identifier, password, portal: "STAFF" },
  });
  const token = login.accessToken;
  const user = login.user;
  if (
    typeof token !== "string" ||
    token.length < 40 ||
    user?.role !== "ADMIN" ||
    user?.isAdminAssistant !== false ||
    user?.mustChangePassword !== false
  ) {
    if (typeof token === "string" && token.length >= 40) {
      await requestJson("/auth/logout", { method: "POST", token }).catch(
        () => undefined,
      );
    }
    throw new Error(
      "Для загрузки требуется полный аккаунт администратора без временного пароля.",
    );
  }

  try {
    const current = await requestJson("/admin/web-uchet-app", { token });
    const currentApk = current.apk;
    const currentVersionCode =
      currentApk?.state === "available" ? Number(currentApk.versionCode) : 0;
    if (
      currentApk?.state === "available" &&
      (!Number.isSafeInteger(currentVersionCode) || currentVersionCode <= 0)
    ) {
      throw new Error("Сайт вернул некорректную версию установленного APK.");
    }
    if (artifact.versionCode <= currentVersionCode) {
      throw new Error(
        `На сайте уже размещена сборка ${currentVersionCode}; APK ${artifact.versionCode} не новее. Увеличьте versionCode перед выпуском.`,
      );
    }

    const result = await uploadApk(artifact, token);
    const uploaded = result.apk;
    if (
      uploaded?.state !== "available" ||
      uploaded.versionCode !== artifact.versionCode ||
      uploaded.versionName !== artifact.versionName ||
      uploaded.sizeBytes !== artifact.sizeBytes ||
      uploaded.sha256 !== artifact.sha256
    ) {
      throw new Error("Сайт не подтвердил точное совпадение загруженного APK.");
    }

    console.log(
      `Загружено в закрытый канал обновлений: ${artifact.versionName} (${artifact.versionCode}), ${artifact.sizeBytes} байт. SHA-256: ${artifact.sha256}`,
    );
  } finally {
    await requestJson("/auth/logout", { method: "POST", token }).catch(
      () => undefined,
    );
  }
} catch (error) {
  console.error(
    error instanceof Error ? error.message : "Не удалось обработать APK.",
  );
  process.exitCode = 1;
}
