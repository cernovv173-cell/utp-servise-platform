import type { DatabaseClient } from "../../lib/database/database.js";
import { createLogger } from "../../lib/logger.js";
import { sendPushNotification } from "../notifications/push-notifications.js";

const logger = createLogger();
const WORKER_INTERVAL_MILLISECONDS = 60_000;
const CALL_REMINDER_DELAY_MILLISECONDS = 60 * 60 * 1_000;
const RETRY_DELAY_MILLISECONDS = 10 * 60 * 1_000;
const MAX_ESTIMATES_PER_TICK = 50;

type PendingEstimate = {
  readonly id: string;
  readonly orderId: string;
  readonly version: number;
  readonly submittedAt: Date;
  readonly order: {
    readonly id: string;
    readonly serviceNumber: string;
    readonly customerId: string;
    readonly assignedTechnicianId: string | null;
  };
};

export const runRepairEstimateCallReminderWorkerOnce = async (
  database: DatabaseClient,
  now = new Date(),
  sendNotification: typeof sendPushNotification = sendPushNotification,
): Promise<void> => {
  const [estimates, administrators] = await Promise.all([
    database.repairEstimate.findMany({
      where: {
        status: "PENDING",
        callReminderSentAt: null,
        submittedAt: {
          lte: new Date(now.getTime() - CALL_REMINDER_DELAY_MILLISECONDS),
        },
        callReminderNextAttemptAt: { lte: now },
      },
      orderBy: { submittedAt: "asc" },
      take: MAX_ESTIMATES_PER_TICK,
      select: {
        id: true,
        orderId: true,
        version: true,
        submittedAt: true,
        order: {
          select: {
            id: true,
            serviceNumber: true,
            customerId: true,
            assignedTechnicianId: true,
          },
        },
      },
    }),
    database.user.findMany({
      where: { role: "ADMIN", active: true, isAdminAssistant: false },
      select: { id: true },
    }),
  ]);

  if (administrators.length === 0) return;

  for (const estimate of estimates) {
    const claimed = await database.repairEstimate.updateMany({
      where: {
        id: estimate.id,
        status: "PENDING",
        callReminderSentAt: null,
        callReminderNextAttemptAt: { lte: now },
        submittedAt: {
          lte: new Date(now.getTime() - CALL_REMINDER_DELAY_MILLISECONDS),
        },
      },
      data: {
        callReminderAttemptCount: { increment: 1 },
        callReminderNextAttemptAt: new Date(
          now.getTime() + RETRY_DELAY_MILLISECONDS,
        ),
      },
    });
    if (claimed.count !== 1) continue;

    try {
      const delivered = await sendNotification(
        database,
        [
          estimate.order.customerId,
          estimate.order.assignedTechnicianId,
          ...administrators.map(({ id }) => id),
        ].filter((id): id is string => id !== null),
        {
          title: "Смета ждёт ответа",
          body: `По заявке ${estimate.order.serviceNumber} нет ответа больше часа. Ремонт приостановлен; администратору нужно связаться с клиентом.`,
          data: { type: "repair_order_update", orderId: estimate.orderId },
          androidTag: `repair-estimate-call-${estimate.id}`,
        },
      );
      if (delivered) {
        await database.repairEstimate.updateMany({
          where: {
            id: estimate.id,
            status: "PENDING",
            callReminderSentAt: null,
          },
          data: { callReminderSentAt: now },
        });
      }
    } catch {
      logger.warn(
        {
          code: "REPAIR_ESTIMATE_CALL_REMINDER_FAILED",
          estimateId: estimate.id,
        },
        "repair_estimate_call_reminder_will_retry",
      );
    }
  }
};

export const startRepairEstimateCallReminderWorker = (
  database: DatabaseClient,
): (() => void) => {
  let running = false;
  const tick = async () => {
    if (running) return;
    running = true;
    try {
      await runRepairEstimateCallReminderWorkerOnce(database);
    } catch {
      logger.warn(
        { code: "REPAIR_ESTIMATE_CALL_REMINDER_WORKER_UNAVAILABLE" },
        "repair_estimate_call_reminder_worker_will_retry",
      );
    } finally {
      running = false;
    }
  };

  const interval = setInterval(() => void tick(), WORKER_INTERVAL_MILLISECONDS);
  interval.unref();
  void tick();
  return () => clearInterval(interval);
};
