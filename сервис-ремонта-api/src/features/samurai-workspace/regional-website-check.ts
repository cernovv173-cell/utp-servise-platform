import { isIP } from "node:net";
import { z } from "zod";

import { HttpError } from "../../lib/http/http-error.js";

export const regionalWebsiteRegions = ["RU", "KZ", "DE", "US"] as const;
export type RegionalWebsiteRegion = (typeof regionalWebsiteRegions)[number];

const regionLabels: Record<RegionalWebsiteRegion, string> = {
  RU: "Россия",
  KZ: "Казахстан",
  DE: "Германия",
  US: "США",
};

export const regionalWebsiteCheckRequestSchema = z
  .object({
    origin: z.string().trim().url().max(512),
    regions: z
      .array(z.enum(regionalWebsiteRegions))
      .min(1)
      .max(regionalWebsiteRegions.length)
      .refine((regions) => new Set(regions).size === regions.length),
  })
  .strict()
  .superRefine(({ origin }, context) => {
    let parsed: URL;
    try {
      parsed = new URL(origin);
    } catch {
      context.addIssue({
        code: "custom",
        path: ["origin"],
        message: "Invalid origin.",
      });
      return;
    }
    const hostname = parsed.hostname.replace(/^\[|\]$/gu, "").toLowerCase();
    if (
      !["http:", "https:"].includes(parsed.protocol) ||
      parsed.username ||
      parsed.password ||
      (parsed.pathname !== "/" && parsed.pathname !== "") ||
      parsed.search ||
      parsed.hash ||
      parsed.port ||
      hostname === "localhost" ||
      hostname.endsWith(".localhost") ||
      hostname.endsWith(".local") ||
      (isIP(hostname) === 0 && !hostname.includes("."))
    ) {
      context.addIssue({
        code: "custom",
        path: ["origin"],
        message: "Only a public HTTP or HTTPS site origin is allowed.",
      });
    }
  });

const probeReplySchema = z.object({
  reachable: z.boolean(),
  httpStatus: z.number().int().min(100).max(599).nullable(),
  latencyMs: z.number().finite().min(0).max(120_000).nullable(),
  tlsValid: z.boolean().nullable(),
  tlsExpiresAt: z.string().datetime().nullable(),
  errorCode: z
    .enum(["network_error", "tls_error", "dns_error"])
    .nullable()
    .optional(),
});

type ProbeReply = z.infer<typeof probeReplySchema>;
type RegionResult = {
  readonly region: RegionalWebsiteRegion;
  readonly label: string;
  readonly state: "checked" | "not_configured" | "unavailable";
  readonly reachable: boolean | null;
  readonly httpStatus: number | null;
  readonly latencyMs: number | null;
  readonly tlsValid: boolean | null;
  readonly tlsExpiresAt: string | null;
  readonly errorCode: ProbeReply["errorCode"] | null;
};

type ProbeRequest = {
  readonly endpoint: string;
  readonly token: string;
  readonly origin: string;
  readonly environment: NodeJS.ProcessEnv;
};
type ProbeTransport = (request: ProbeRequest) => Promise<unknown>;

type CreateRegionalWebsiteCheckerOptions = {
  readonly environment?: NodeJS.ProcessEnv;
  readonly transport?: ProbeTransport;
  readonly now?: () => number;
  readonly cooldownMs?: number;
};

const unavailable = (
  region: RegionalWebsiteRegion,
  state: RegionResult["state"] = "unavailable",
): RegionResult => ({
  region,
  label: regionLabels[region],
  state,
  reachable: null,
  httpStatus: null,
  latencyMs: null,
  tlsValid: null,
  tlsExpiresAt: null,
  errorCode: null,
});

const configuredEndpoint = (value: string): string | null => {
  try {
    const url = new URL(value);
    if (
      url.protocol !== "https:" ||
      !url.hostname.includes(".") ||
      url.username ||
      url.password ||
      url.search ||
      url.hash ||
      url.hostname === "localhost" ||
      url.hostname.endsWith(".localhost") ||
      url.hostname.endsWith(".local") ||
      isIP(url.hostname.replace(/^\[|\]$/gu, "")) !== 0
    ) {
      return null;
    }
    return url.toString();
  } catch {
    return null;
  }
};

const readLimitedBody = async (
  response: Response,
  maxBytes = 8_192,
): Promise<string> => {
  if (!response.body) return "";
  const reader = response.body.getReader();
  const chunks: Uint8Array[] = [];
  let totalBytes = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      totalBytes += value.byteLength;
      if (totalBytes > maxBytes) {
        await reader.cancel();
        throw new Error("Probe response exceeded the size limit.");
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }
  return Buffer.concat(chunks).toString("utf8");
};

const requestThroughAmaziProxy: ProbeTransport = async ({
  endpoint,
  token,
  origin,
  environment,
}) => {
  const proxyUrlValue = environment.AMAZI_PROXY_URL;
  const proxyKey = environment.AMAZI_PROXY_KEY;
  if (!proxyUrlValue || !proxyKey)
    throw new Error("Outbound proxy is not configured.");

  const proxyBase = new URL(proxyUrlValue);
  if (
    proxyBase.protocol !== "https:" ||
    proxyBase.username ||
    proxyBase.password
  ) {
    throw new Error("Outbound proxy configuration is invalid.");
  }
  const response = await fetch(new URL("/v1/outbound-proxy", proxyBase), {
    method: "POST",
    redirect: "manual",
    signal: AbortSignal.timeout(18_000),
    headers: {
      authorization: `Bearer ${proxyKey}`,
      "content-type": "application/json",
    },
    body: JSON.stringify({
      url: endpoint,
      method: "POST",
      headers: {
        authorization: `Bearer ${token}`,
        "content-type": "application/json",
      },
      body: JSON.stringify({ origin }),
    }),
  });
  const body = await readLimitedBody(response);
  if (!response.ok) throw new Error("Regional probe request failed.");
  return JSON.parse(body) as unknown;
};

export const createRegionalWebsiteChecker = ({
  environment = process.env,
  transport = requestThroughAmaziProxy,
  now = Date.now,
  cooldownMs = 30_000,
}: CreateRegionalWebsiteCheckerOptions = {}) => {
  const lastCheckByDevice = new Map<string, number>();

  return async (
    deviceId: string,
    origin: string,
    regions: readonly RegionalWebsiteRegion[],
  ): Promise<readonly RegionResult[]> => {
    const currentTime = now();
    const previousCheck = lastCheckByDevice.get(deviceId);
    if (
      previousCheck !== undefined &&
      currentTime - previousCheck < cooldownMs
    ) {
      throw new HttpError(
        429,
        "REGIONAL_WEBSITE_CHECK_COOLDOWN",
        "Подождите немного перед следующей региональной проверкой.",
      );
    }
    lastCheckByDevice.set(deviceId, currentTime);
    for (const [id, checkedAt] of lastCheckByDevice) {
      if (currentTime - checkedAt > Math.max(cooldownMs * 10, 5 * 60_000)) {
        lastCheckByDevice.delete(id);
      }
    }

    return Promise.all(
      regions.map(async (region): Promise<RegionResult> => {
        const endpointValue = environment[`WEBSITE_PROBE_${region}_URL`];
        const token = environment[`WEBSITE_PROBE_${region}_TOKEN`];
        if (!endpointValue && !token)
          return unavailable(region, "not_configured");
        if (!endpointValue || !token || token.length < 32)
          return unavailable(region);
        const endpoint = configuredEndpoint(endpointValue);
        if (!endpoint) return unavailable(region);

        try {
          const parsed = probeReplySchema.safeParse(
            await transport({ endpoint, token, origin, environment }),
          );
          if (!parsed.success) return unavailable(region);
          return {
            region,
            label: regionLabels[region],
            state: "checked",
            reachable: parsed.data.reachable,
            httpStatus: parsed.data.httpStatus,
            latencyMs: parsed.data.latencyMs,
            tlsValid: parsed.data.tlsValid,
            tlsExpiresAt: parsed.data.tlsExpiresAt,
            errorCode: parsed.data.errorCode ?? null,
          };
        } catch {
          return unavailable(region);
        }
      }),
    );
  };
};

export type RegionalWebsiteChecker = ReturnType<
  typeof createRegionalWebsiteChecker
>;
