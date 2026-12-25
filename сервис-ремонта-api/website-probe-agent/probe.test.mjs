import assert from "node:assert/strict";
import test from "node:test";

import { isPublicAddress, parsePublicOrigin } from "./probe.mjs";

test("public address filter rejects private, loopback, reserved and mapped ranges", () => {
  for (const address of [
    "0.0.0.0",
    "10.0.0.1",
    "100.64.0.1",
    "127.0.0.1",
    "169.254.1.1",
    "172.16.0.1",
    "192.168.1.1",
    "198.18.0.1",
    "203.0.113.5",
    "224.0.0.1",
    "::",
    "::1",
    "::ffff:192.168.1.1",
    "fc00::1",
    "fe80::1",
    "2001:db8::1",
    "ff02::1",
  ]) {
    assert.equal(isPublicAddress(address), false, address);
  }
  assert.equal(isPublicAddress("1.1.1.1"), true);
  assert.equal(isPublicAddress("2606:4700:4700::1111"), true);
});

test("origin parser accepts only a public root HTTP or HTTPS origin", () => {
  assert.equal(parsePublicOrigin("https://example.org").host, "example.org");
  assert.equal(parsePublicOrigin("http://1.1.1.1/").host, "1.1.1.1");
  for (const origin of [
    "https://example.org/private/path",
    "https://example.org/?secret=value",
    "https://user:password@example.org/",
    "https://example.org:8443/",
    "http://localhost/",
    "http://127.0.0.1/",
    "http://192.168.1.2/",
    "http://example.local/",
    "ftp://example.org/",
  ]) {
    assert.throws(() => parsePublicOrigin(origin), origin);
  }
});
