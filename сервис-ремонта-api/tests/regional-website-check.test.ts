import assert from "node:assert/strict";
import test from "node:test";

import {
  createRegionalWebsiteChecker,
  regionalWebsiteCheckRequestSchema,
} from "../src/features/samurai-workspace/regional-website-check.js";

test("regional check accepts only a site origin and an explicit unique region list", () => {
  assert.equal(
    regionalWebsiteCheckRequestSchema.safeParse({
      origin: "https://example.org/",
      regions: ["RU", "DE"],
    }).success,
    true,
  );
  for (const origin of [
    "https://example.org/account/path",
    "https://user:secret@example.org/",
    "http://localhost/",
    "https://example.org:8443/",
    "ftp://example.org/",
  ]) {
    assert.equal(
      regionalWebsiteCheckRequestSchema.safeParse({ origin, regions: ["RU"] })
        .success,
      false,
      origin,
    );
  }
  assert.equal(
    regionalWebsiteCheckRequestSchema.safeParse({
      origin: "https://example.org",
      regions: ["RU", "RU"],
    }).success,
    false,
  );
});

test("regional checker sends only configured probes and sanitizes their replies", async () => {
  const calls: Array<{ endpoint: string; token: string; origin: string }> = [];
  const checker = createRegionalWebsiteChecker({
    environment: {
      WEBSITE_PROBE_RU_URL: "https://ru-probe.example.org/v1/check",
      WEBSITE_PROBE_RU_TOKEN: "r".repeat(40),
    },
    transport: async ({ endpoint, token, origin }) => {
      calls.push({ endpoint, token, origin });
      return {
        reachable: true,
        httpStatus: 200,
        latencyMs: 52,
        tlsValid: true,
        tlsExpiresAt: "2027-04-12T23:59:59.000Z",
        errorCode: null,
        leakedPageContent: "must be discarded",
      };
    },
  });

  const result = await checker("paired-device", "https://example.org", [
    "RU",
    "KZ",
  ]);
  assert.deepEqual(calls, [
    {
      endpoint: "https://ru-probe.example.org/v1/check",
      token: "r".repeat(40),
      origin: "https://example.org",
    },
  ]);
  assert.deepEqual(
    result.map(({ region, state }) => ({ region, state })),
    [
      { region: "RU", state: "checked" },
      { region: "KZ", state: "not_configured" },
    ],
  );
  assert.equal("leakedPageContent" in result[0]!, false);
});

test("regional checks enforce a per-device cooldown without saving URLs or results", async () => {
  let currentTime = 1_000;
  const checker = createRegionalWebsiteChecker({
    environment: {
      WEBSITE_PROBE_DE_URL: "https://de-probe.example.org/v1/check",
      WEBSITE_PROBE_DE_TOKEN: "d".repeat(40),
    },
    now: () => currentTime,
    transport: async () => ({
      reachable: false,
      httpStatus: 503,
      latencyMs: 120,
      tlsValid: true,
      tlsExpiresAt: "2027-04-12T23:59:59.000Z",
      errorCode: null,
    }),
  });

  await checker("device-a", "https://example.org", ["DE"]);
  await assert.rejects(
    checker("device-a", "https://another.example.org", ["DE"]),
    (error: unknown) =>
      error instanceof Error && "status" in error && error.status === 429,
  );
  currentTime += 30_001;
  const otherDeviceResult = await checker(
    "device-b",
    "https://another.example.org",
    ["DE"],
  );
  assert.equal(otherDeviceResult[0]?.state, "checked");
});
