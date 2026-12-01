import type { SeasonalSeason } from "@/lib/api";

export type SeasonalMotionDensity = "ambient" | "home" | "preview";

const particleCounts: Record<SeasonalSeason, Record<SeasonalMotionDensity, number>> = {
  SPRING: { ambient: 8, home: 15, preview: 3 },
  SUMMER: { ambient: 3, home: 5, preview: 2 },
  AUTUMN: { ambient: 9, home: 16, preview: 3 },
  WINTER: { ambient: 0, home: 0, preview: 4 },
};

export const getSeasonalMotionParticleCount = (
  season: SeasonalSeason,
  density: SeasonalMotionDensity,
) => particleCounts[season][density];

export const AUTUMN_RAIN_INTERVAL_MS = 60 * 60 * 1_000;
export const AUTUMN_RAIN_DURATION_MS = 30 * 60 * 1_000;
export const AUTUMN_RAIN_POLL_INTERVAL_MS = 60 * 1_000;

export const isAutumnRainActiveAtElapsedTime = (elapsedMs: number) => {
  if (!Number.isFinite(elapsedMs) || elapsedMs < AUTUMN_RAIN_INTERVAL_MS) return false;
  return elapsedMs % AUTUMN_RAIN_INTERVAL_MS < AUTUMN_RAIN_DURATION_MS;
};
