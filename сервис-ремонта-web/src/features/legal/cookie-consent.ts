export const COOKIE_CONSENT_STORAGE_KEY = "enot-cookie-consent";
export const COOKIE_CONSENT_VERSION = 1;

export type CookieConsentRecord = {
  version: number;
  acceptedAt: string;
};

type ReadableStorage = Pick<Storage, "getItem">;
type WritableStorage = Pick<Storage, "setItem">;

const isConsentRecord = (value: unknown): value is CookieConsentRecord => {
  if (typeof value !== "object" || value === null) return false;
  const record = value as Record<string, unknown>;
  return typeof record.version === "number" && typeof record.acceptedAt === "string";
};

export const readCookieConsent = (storage: ReadableStorage | null): CookieConsentRecord | null => {
  if (!storage) return null;

  try {
    const raw = storage.getItem(COOKIE_CONSENT_STORAGE_KEY);
    if (!raw) return null;

    const parsed: unknown = JSON.parse(raw);
    return isConsentRecord(parsed) ? parsed : null;
  } catch {
    return null;
  }
};

export const hasActiveCookieConsent = (storage: ReadableStorage | null): boolean =>
  readCookieConsent(storage)?.version === COOKIE_CONSENT_VERSION;

export const saveCookieConsent = (
  storage: WritableStorage | null,
  acceptedAt: Date = new Date(),
): CookieConsentRecord | null => {
  if (!storage) return null;

  const record: CookieConsentRecord = {
    version: COOKIE_CONSENT_VERSION,
    acceptedAt: acceptedAt.toISOString(),
  };

  try {
    storage.setItem(COOKIE_CONSENT_STORAGE_KEY, JSON.stringify(record));
    return record;
  } catch {
    return null;
  }
};

export const getCookieConsentStorage = (): Storage | null => {
  if (typeof window === "undefined") return null;

  try {
    return window.localStorage;
  } catch {
    return null;
  }
};
