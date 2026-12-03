import { describe, expect, it, vi } from "vitest";

import {
  COOKIE_CONSENT_STORAGE_KEY,
  COOKIE_CONSENT_VERSION,
  hasActiveCookieConsent,
  readCookieConsent,
  saveCookieConsent,
} from "@/features/legal/cookie-consent";

const createStorage = (initial: string | null = null) => {
  let value = initial;
  return {
    getItem: vi.fn(() => value),
    setItem: vi.fn((_key: string, next: string) => {
      value = next;
    }),
  };
};

describe("cookie consent", () => {
  it("treats an empty storage as no consent", () => {
    expect(hasActiveCookieConsent(createStorage())).toBe(false);
    expect(hasActiveCookieConsent(null)).toBe(false);
  });

  it("reads a stored consent record of the current version", () => {
    const storage = createStorage(
      JSON.stringify({ version: COOKIE_CONSENT_VERSION, acceptedAt: "2026-12-03T10:00:00.000Z" }),
    );

    expect(readCookieConsent(storage)).toEqual({
      version: COOKIE_CONSENT_VERSION,
      acceptedAt: "2026-12-03T10:00:00.000Z",
    });
    expect(hasActiveCookieConsent(storage)).toBe(true);
  });

  it("ignores malformed records and records from an older version", () => {
    expect(hasActiveCookieConsent(createStorage("{not json"))).toBe(false);
    expect(
      hasActiveCookieConsent(createStorage(JSON.stringify({ acceptedAt: "2026-12-03" }))),
    ).toBe(false);
    expect(
      hasActiveCookieConsent(
        createStorage(JSON.stringify({ version: COOKIE_CONSENT_VERSION - 1, acceptedAt: "x" })),
      ),
    ).toBe(false);
  });

  it("saves the acceptance time and version", () => {
    const storage = createStorage();
    const acceptedAt = new Date("2026-12-03T10:00:00.000Z");

    expect(saveCookieConsent(storage, acceptedAt)).toEqual({
      version: COOKIE_CONSENT_VERSION,
      acceptedAt: "2026-12-03T10:00:00.000Z",
    });
    expect(storage.setItem).toHaveBeenCalledWith(
      COOKIE_CONSENT_STORAGE_KEY,
      JSON.stringify({ version: COOKIE_CONSENT_VERSION, acceptedAt: "2026-12-03T10:00:00.000Z" }),
    );
    expect(hasActiveCookieConsent(storage)).toBe(true);
  });

  it("does not throw when the browser blocks storage", () => {
    const blockedStorage = {
      getItem: vi.fn(() => {
        throw new Error("blocked");
      }),
      setItem: vi.fn(() => {
        throw new Error("blocked");
      }),
    };

    expect(readCookieConsent(blockedStorage)).toBeNull();
    expect(saveCookieConsent(blockedStorage)).toBeNull();
  });
});
