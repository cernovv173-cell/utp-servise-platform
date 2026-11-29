import assert from "node:assert/strict";
import { test } from "node:test";

import { getRepairReadyReminderAt } from "../src/features/orders/repair-ready-reminder-worker.js";

test("ready-for-pickup reminders are scheduled 24 hours after the status change", () => {
  const readyAt = new Date("2026-11-29T10:30:00.000Z");

  assert.equal(
    getRepairReadyReminderAt(readyAt).toISOString(),
    "2026-11-30T10:30:00.000Z",
  );
});
