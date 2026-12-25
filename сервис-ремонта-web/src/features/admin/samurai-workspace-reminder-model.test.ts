import { describe, expect, it } from "vitest";

import { nextSamuraiReminderOccurrence } from "./samurai-workspace-reminder-model";

describe("nextSamuraiReminderOccurrence", () => {
  it("keeps the selected local time for daily repetitions", () => {
    const anchor = new Date(2026, 5, 14, 9, 35, 0, 0);
    const after = new Date(2026, 5, 15, 10, 0, 0, 0);
    const next = new Date(
      nextSamuraiReminderOccurrence(anchor.toISOString(), "DAILY", after.getTime()) ?? "",
    );

    expect(next.getDate()).toBe(16);
    expect(next.getHours()).toBe(9);
    expect(next.getMinutes()).toBe(35);
  });

  it("returns to the 31st after February and keeps the original anchor after a snooze", () => {
    const anchor = new Date(2026, 0, 31, 9, 0, 0, 0);
    const afterSnooze = new Date(2026, 1, 28, 9, 20, 0, 0);
    const next = new Date(
      nextSamuraiReminderOccurrence(anchor.toISOString(), "MONTHLY", afterSnooze.getTime()) ?? "",
    );

    expect(next.getMonth()).toBe(2);
    expect(next.getDate()).toBe(31);
    expect(next.getHours()).toBe(9);
  });

  it("does not schedule an occurrence for a one-time reminder", () => {
    expect(nextSamuraiReminderOccurrence(new Date().toISOString(), "NONE")).toBeNull();
  });

  it("skips the current occurrence when a repeating reminder is completed early", () => {
    const anchor = new Date(2026, 5, 16, 9, 0, 0, 0);
    const completedEarly = new Date(2026, 5, 15, 8, 0, 0, 0);
    const next = new Date(
      nextSamuraiReminderOccurrence(
        anchor.toISOString(),
        "DAILY",
        Math.max(completedEarly.getTime(), anchor.getTime()),
      ) ?? "",
    );

    expect(next.getDate()).toBe(17);
    expect(next.getHours()).toBe(9);
  });
});
