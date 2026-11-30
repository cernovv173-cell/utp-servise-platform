import { describe, expect, it } from "vitest";

import { isBlizzardScheduledAt, millisecondsUntilNextMinute } from "./hourly-blizzard";

const localTime = (hour: number, minute: number, second = 0, millisecond = 0) =>
  new Date(2026, 0, 15, hour, minute, second, millisecond);

describe("hourly blizzard schedule", () => {
  it.each([0, 1, 19])("is active during minute %i of each local hour", (minute) => {
    expect(isBlizzardScheduledAt(localTime(14, minute))).toBe(true);
  });

  it.each([20, 30, 59])("is inactive from minute %i onward", (minute) => {
    expect(isBlizzardScheduledAt(localTime(14, minute))).toBe(false);
  });

  it("switches at the 20-minute mark even when seconds have elapsed", () => {
    expect(isBlizzardScheduledAt(localTime(0, 19, 59, 999))).toBe(true);
    expect(isBlizzardScheduledAt(localTime(0, 20, 0, 0))).toBe(false);
  });

  it("calculates the next local minute boundary", () => {
    expect(millisecondsUntilNextMinute(localTime(14, 10, 12, 250))).toBe(47_750);
    expect(millisecondsUntilNextMinute(localTime(14, 10, 59, 999))).toBe(1);
    expect(millisecondsUntilNextMinute(localTime(14, 10))).toBe(60_000);
  });
});
