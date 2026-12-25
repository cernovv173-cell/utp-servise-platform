import { lookup as dnsLookup } from "node:dns/promises";
import { request as httpRequest } from "node:http";
import { isIP, BlockList } from "node:net";
import { request as httpsRequest } from "node:https";

const blockedIpv4 = new BlockList();
const blockedIpv6 = new BlockList();
for (const [network, prefix, family] of [
  ["0.0.0.0", 8, "ipv4"],
  ["10.0.0.0", 8, "ipv4"],
  ["100.64.0.0", 10, "ipv4"],
  ["127.0.0.0", 8, "ipv4"],
  ["169.254.0.0", 16, "ipv4"],
  ["172.16.0.0", 12, "ipv4"],
  ["192.0.0.0", 24, "ipv4"],
  ["192.0.2.0", 24, "ipv4"],
  ["192.88.99.0", 24, "ipv4"],
  ["192.168.0.0", 16, "ipv4"],
  ["198.18.0.0", 15, "ipv4"],
  ["198.51.100.0", 24, "ipv4"],
  ["203.0.113.0", 24, "ipv4"],
  ["224.0.0.0", 4, "ipv4"],
  ["240.0.0.0", 4, "ipv4"],
  ["::", 128, "ipv6"],
  ["::1", 128, "ipv6"],
  ["::ffff:0:0", 96, "ipv6"],
  ["64:ff9b::", 96, "ipv6"],
  ["100::", 64, "ipv6"],
  ["2001::", 23, "ipv6"],
  ["2001:db8::", 32, "ipv6"],
  ["2002::", 16, "ipv6"],
  ["3fff::", 20, "ipv6"],
  ["fc00::", 7, "ipv6"],
  ["fe80::", 10, "ipv6"],
  ["ff00::", 8, "ipv6"],
]) {
  (family === "ipv4" ? blockedIpv4 : blockedIpv6).addSubnet(network, prefix, family);
}

const globalIpv6 = new BlockList();
globalIpv6.addSubnet("2000::", 3, "ipv6");

export const isPublicAddress = (address) => {
  const family = isIP(address);
  if (family === 4) return !blockedIpv4.check(address, "ipv4");
  if (family === 6) {
    return globalIpv6.check(address, "ipv6") && !blockedIpv6.check(address, "ipv6");
  }
  return false;
};

export const parsePublicOrigin = (input) => {
  let url;
  try {
    url = new URL(input);
  } catch {
    throw new Error("invalid_origin");
  }
  const host = url.hostname.replace(/^\[|\]$/gu, "").toLowerCase();
  if (
    !["http:", "https:"].includes(url.protocol) ||
    url.username ||
    url.password ||
    url.pathname !== "/" ||
    url.search ||
    url.hash ||
    url.port ||
    host === "localhost" ||
    host.endsWith(".localhost") ||
    host.endsWith(".local") ||
    host.endsWith(".internal") ||
    (isIP(host) === 0 && !host.includes(".")) ||
    (isIP(host) !== 0 && !isPublicAddress(host)) ||
    (input !== url.origin && input !== `${url.origin}/`)
  ) {
    throw new Error("invalid_origin");
  }
  return { url, host };
};

const resolvePublicAddresses = async (host) => {
  const literalFamily = isIP(host);
  let addresses;
  if (literalFamily) {
    addresses = [{ address: host, family: literalFamily }];
  } else {
    let timer;
    try {
      addresses = await Promise.race([
        dnsLookup(host, { all: true, verbatim: true }),
        new Promise((_, reject) => {
          timer = setTimeout(() => reject(new Error("dns_timeout")), 5_000);
          timer.unref?.();
        }),
      ]);
    } finally {
      clearTimeout(timer);
    }
  }
  if (addresses.length === 0 || addresses.some(({ address }) => !isPublicAddress(address))) {
    throw new Error("unsafe_address");
  }
  return addresses;
};

const performRequest = (url, host, addresses, method, startedAt) =>
  new Promise((resolve) => {
    const pinnedLookup = (_hostname, options, callback) => {
      if (typeof options === "function") {
        callback = options;
        options = {};
      }
      if (options?.all) {
        callback(null, addresses.map(({ address, family }) => ({ address, family })));
        return;
      }
      const selected = addresses[0];
      callback(null, selected.address, selected.family);
    };
    const isHttps = url.protocol === "https:";
    const client = isHttps ? httpsRequest : httpRequest;
    const request = client(url, {
      method,
      lookup: pinnedLookup,
      servername: isIP(host) ? undefined : host,
      rejectUnauthorized: true,
      timeout: 8_000,
      headers: {
        "user-agent": "ZhiznSamuraya-RegionalCheck/1.0",
        connection: "close",
        ...(method === "GET" ? { range: "bytes=0-0" } : {}),
      },
    }, (response) => {
      const certificate = isHttps ? response.socket.getPeerCertificate() : null;
      const tlsExpiresAt = certificate?.valid_to
        ? new Date(certificate.valid_to).toISOString()
        : null;
      const result = {
        reachable: Number(response.statusCode) >= 200 && Number(response.statusCode) < 500,
        httpStatus: response.statusCode ?? null,
        latencyMs: Math.max(0, Date.now() - startedAt),
        tlsValid: isHttps ? response.socket.authorized === true : null,
        tlsExpiresAt,
        errorCode: null,
      };
      response.destroy();
      resolve({ result, retryGet: method === "HEAD" && [405, 501].includes(response.statusCode) });
    });
    request.on("timeout", () => {
      const error = new Error("request_timeout");
      error.code = "ETIMEDOUT";
      request.destroy(error);
    });
    request.on("error", (error) => {
      const tlsError = isHttps && (
        String(error.code ?? "").includes("CERT") ||
        String(error.code ?? "").startsWith("ERR_TLS") ||
        ["UNABLE_TO_VERIFY_LEAF_SIGNATURE", "DEPTH_ZERO_SELF_SIGNED_CERT"].includes(error.code)
      );
      resolve({
        result: {
          reachable: false,
          httpStatus: null,
          latencyMs: Math.max(0, Date.now() - startedAt),
          tlsValid: tlsError ? false : (isHttps ? null : null),
          tlsExpiresAt: null,
          errorCode: tlsError ? "tls_error" : "network_error",
        },
        retryGet: false,
      });
    });
    request.end();
  });

export const probeWebsite = async (origin) => {
  let parsed;
  try {
    parsed = parsePublicOrigin(origin);
  } catch {
    return null;
  }
  const startedAt = Date.now();
  let addresses;
  try {
    addresses = await resolvePublicAddresses(parsed.host);
  } catch {
    return {
      reachable: false,
      httpStatus: null,
      latencyMs: Math.max(0, Date.now() - startedAt),
      tlsValid: null,
      tlsExpiresAt: null,
      errorCode: "dns_error",
    };
  }

  const first = await performRequest(parsed.url, parsed.host, addresses, "HEAD", startedAt);
  if (!first.retryGet) return first.result;
  return (await performRequest(parsed.url, parsed.host, addresses, "GET", startedAt)).result;
};
