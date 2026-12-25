import { createHash, timingSafeEqual } from "node:crypto";
import { createServer } from "node:http";

import { parsePublicOrigin, probeWebsite } from "./probe.mjs";

const token = process.env.WEBSITE_PROBE_TOKEN;
if (!token || token.length < 32) {
  throw new Error("WEBSITE_PROBE_TOKEN must contain at least 32 characters.");
}

const port = Number.parseInt(process.env.PORT ?? "8080", 10);
if (!Number.isInteger(port) || port < 1 || port > 65_535) {
  throw new Error("PORT must be a valid TCP port.");
}

const tokenHash = createHash("sha256").update(token).digest();
const lastCheckByCredential = new Map();
const rateLimitMs = 30_000;
const maxConcurrentChecks = 8;
let activeChecks = 0;

const sendJson = (response, status, body) => {
  response.writeHead(status, {
    "cache-control": "no-store",
    "content-type": "application/json; charset=utf-8",
    "x-content-type-options": "nosniff",
  });
  response.end(JSON.stringify(body));
};

const authorized = (request) => {
  const supplied = request.headers.authorization?.match(/^Bearer (.+)$/u)?.[1];
  if (!supplied) return false;
  const suppliedHash = createHash("sha256").update(supplied).digest();
  return timingSafeEqual(tokenHash, suppliedHash);
};

const readJson = async (request, limit = 2_048) => {
  const chunks = [];
  let bytes = 0;
  for await (const chunk of request) {
    bytes += chunk.length;
    if (bytes > limit) throw new Error("payload_too_large");
    chunks.push(chunk);
  }
  return JSON.parse(Buffer.concat(chunks).toString("utf8"));
};

const server = createServer(async (request, response) => {
  if (request.method === "GET" && request.url === "/health") {
    sendJson(response, 200, { status: "ok" });
    return;
  }
  if (request.method !== "POST" || request.url !== "/v1/check") {
    sendJson(response, 404, { error: "not_found" });
    return;
  }
  if (!authorized(request)) {
    sendJson(response, 401, { error: "unauthorized" });
    return;
  }
  if (activeChecks >= maxConcurrentChecks) {
    sendJson(response, 429, { error: "busy" });
    return;
  }

  activeChecks += 1;
  try {
    let body;
    try {
      body = await readJson(request);
    } catch (error) {
      sendJson(response, error.message === "payload_too_large" ? 413 : 400, { error: "invalid_request" });
      return;
    }
    if (
      !body ||
      typeof body !== "object" ||
      Array.isArray(body) ||
      Object.keys(body).length !== 1 ||
      typeof body.origin !== "string" ||
      body.origin.length > 512
    ) {
      sendJson(response, 400, { error: "invalid_request" });
      return;
    }
    try {
      parsePublicOrigin(body.origin);
    } catch {
      sendJson(response, 400, { error: "invalid_origin" });
      return;
    }

    const credentialId = createHash("sha256").update(request.headers.authorization).digest("hex");
    const now = Date.now();
    const previousCheckAt = lastCheckByCredential.get(credentialId);
    if (previousCheckAt !== undefined && now - previousCheckAt < rateLimitMs) {
      sendJson(response, 429, { error: "cooldown" });
      return;
    }
    lastCheckByCredential.set(credentialId, now);
    for (const [id, checkedAt] of lastCheckByCredential) {
      if (now - checkedAt > 10 * rateLimitMs) lastCheckByCredential.delete(id);
    }

    try {
      const result = await probeWebsite(body.origin);
      if (!result) {
        sendJson(response, 400, { error: "invalid_origin" });
        return;
      }
      sendJson(response, 200, result);
    } catch {
      sendJson(response, 502, { error: "probe_failed" });
    }
  } finally {
    activeChecks -= 1;
  }
});

server.headersTimeout = 10_000;
server.requestTimeout = 12_000;
server.keepAliveTimeout = 5_000;
server.listen(port, "0.0.0.0");

const shutdown = () => server.close(() => process.exit(0));
process.on("SIGTERM", shutdown);
process.on("SIGINT", shutdown);
