import type { SamuraiWorkspaceReminderRepeatRule } from "@/lib/api";

export const reminderRepeatLabels: Record<SamuraiWorkspaceReminderRepeatRule, string> = {
  NONE: "Не повторять",
  DAILY: "Каждый день",
  WEEKLY: "Каждую неделю",
  MONTHLY: "Каждый месяц",
};

/** Builds the next occurrence from the original local-calendar anchor, not a snoozed due time. */
export const nextSamuraiReminderOccurrence = (
  repeatAnchorAt: string,
  repeatRule: SamuraiWorkspaceReminderRepeatRule,
  after = Date.now(),
): string | null => {
  if (repeatRule === "NONE") return null;
  const anchor = new Date(repeatAnchorAt);
  if (Number.isNaN(anchor.getTime())) return null;

  if (repeatRule === "DAILY" || repeatRule === "WEEKLY") {
    const occurrence = new Date(anchor);
    const dayStep = repeatRule === "DAILY" ? 1 : 7;
    while (occurrence.getTime() <= after) occurrence.setDate(occurrence.getDate() + dayStep);
    return occurrence.toISOString();
  }

  const anchorDay = anchor.getDate();
  let monthsAfterStart = 1;
  let occurrence = new Date(anchor);
  do {
    occurrence = new Date(anchor);
    occurrence.setDate(1);
    occurrence.setMonth(anchor.getMonth() + monthsAfterStart++);
    const daysInMonth = new Date(occurrence.getFullYear(), occurrence.getMonth() + 1, 0).getDate();
    occurrence.setDate(Math.min(anchorDay, daysInMonth));
  } while (occurrence.getTime() <= after);

  return occurrence.toISOString();
};
