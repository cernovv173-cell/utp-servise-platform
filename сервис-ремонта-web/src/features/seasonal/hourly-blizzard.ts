export const BLIZZARD_WINDOW_MINUTES = 20;

export const isBlizzardScheduledAt = (date: Date): boolean =>
  date.getMinutes() < BLIZZARD_WINDOW_MINUTES;

export const millisecondsUntilNextMinute = (date: Date): number =>
  60_000 - date.getSeconds() * 1_000 - date.getMilliseconds();
