import { describe, expect, it } from "vitest";

import {
  AUTUMN_RAIN_DURATION_MS,
  AUTUMN_RAIN_INTERVAL_MS,
  getSeasonalMotionParticleCount,
  isAutumnRainActiveAtElapsedTime,
} from "./seasonal-motion";

describe("seasonal motion density", () => {
  it("uses a stronger effect on the home page and a compact settings preview", () => {
    expect(getSeasonalMotionParticleCount("SPRING", "home")).toBeGreaterThan(
      getSeasonalMotionParticleCount("SPRING", "ambient"),
    );
    expect(getSeasonalMotionParticleCount("AUTUMN", "preview")).toBeLessThan(
      getSeasonalMotionParticleCount("AUTUMN", "ambient"),
    );
    expect(getSeasonalMotionParticleCount("WINTER", "preview")).toBeGreaterThan(0);
  });
});

describe("autumn rain cycle", () => {
  it("starts after one hour and lasts for the first half of each hourly cycle", () => {
    expect(isAutumnRainActiveAtElapsedTime(AUTUMN_RAIN_INTERVAL_MS - 1)).toBe(false);
    expect(isAutumnRainActiveAtElapsedTime(AUTUMN_RAIN_INTERVAL_MS)).toBe(true);
    expect(
      isAutumnRainActiveAtElapsedTime(AUTUMN_RAIN_INTERVAL_MS + AUTUMN_RAIN_DURATION_MS - 1),
    ).toBe(true);
    expect(isAutumnRainActiveAtElapsedTime(AUTUMN_RAIN_INTERVAL_MS + AUTUMN_RAIN_DURATION_MS)).toBe(
      false,
    );
    expect(isAutumnRainActiveAtElapsedTime(AUTUMN_RAIN_INTERVAL_MS * 2)).toBe(true);
  });

  it("does not schedule rain for an invalid elapsed time", () => {
    expect(isAutumnRainActiveAtElapsedTime(-1)).toBe(false);
    expect(isAutumnRainActiveAtElapsedTime(Number.NaN)).toBe(false);
  });
});
