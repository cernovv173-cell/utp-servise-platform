import type { DatabaseClient } from "../../lib/database/database.js";
import { createLogger } from "../../lib/logger.js";
import { sendPushNotification } from "../notifications/push-notifications.js";

const logger = createLogger();
const WORKER_INTERVAL_MILLISECONDS = 60_000;
const DELIVERY_LOCK_MILLISECONDS = 90_000;
const REMINDER_DELAY_MILLISECONDS = 24 * 60 * 60 * 1_000;
const MAX_ATTEMPTS_PER_TICK = 50;
const MAX_DELIVERY_ATTEMPTS = 8;

type ClaimedReminder = {
  readonly id: string;
  readonly order_id: string;
  readonly customer_id: string;
  readonly service_number: string;
  readonly attempt_count: number;
  readonly locked_until: Date;
};

export const getRepairReadyReminderAt = (readyAt: Date = new Date()): Date =>
  new Date(readyAt.getTime() + REMINDER_DELAY_MILLISECONDS);

const claimDueReminders = (database: DatabaseClient) =>
  database.$transaction(
    (transaction) =>
      transaction.$queryRaw<ClaimedReminder[]>`
      WITH due AS (
        SELECT reminder.id
        FROM repair_ready_reminders AS reminder
        JOIN repair_orders AS repair_order ON repair_order.id = reminder.order_id
        JOIN users AS customer ON customer.id = repair_order.customer_id
        WHERE reminder.status = 'PENDING'
          AND reminder.scheduled_at <= CURRENT_TIMESTAMP
          AND reminder.next_attempt_at <= CURRENT_TIMESTAMP
          AND (reminder.locked_until IS NULL OR reminder.locked_until < CURRENT_TIMESTAMP)
          AND repair_order.status = 'READY_FOR_PICKUP'
          AND customer.role = 'CUSTOMER'
          AND customer.active = TRUE
        ORDER BY reminder.next_attempt_at ASC, reminder.created_at ASC
        FOR UPDATE OF reminder SKIP LOCKED
        LIMIT ${MAX_ATTEMPTS_PER_TICK}
      )
      UPDATE repair_ready_reminders AS reminder
      SET locked_until = CURRENT_TIMESTAMP + (${DELIVERY_LOCK_MILLISECONDS} * INTERVAL '1 millisecond'),
          attempt_count = reminder.attempt_count + 1
      FROM due, repair_orders AS repair_order
      WHERE reminder.id = due.id
        AND repair_order.id = reminder.order_id
      RETURNING reminder.id, reminder.order_id, repair_order.customer_id,
        repair_order.service_number, reminder.attempt_count, reminder.locked_until
    `,
  );

export const runRepairReadyReminderWorkerOnce = async (
  database: DatabaseClient,
  now = new Date(),
  sendNotification: typeof sendPushNotification = sendPushNotification,
): Promise<void> => {
  await database.repairReadyReminder.updateMany({
    where: {
      status: "PENDING",
      order: { status: { not: "READY_FOR_PICKUP" } },
    },
    data: { status: "CANCELLED", lockedUntil: null },
  });

  const reminders = await claimDueReminders(database);
  for (const reminder of reminders) {
    try {
      const delivered = await sendNotification(
        database,
        [reminder.customer_id],
        {
          title: "Техника готова к выдаче",
          body: `Напоминаем: устройство по заявке ${reminder.service_number} всё ещё ждёт вас в сервисе. Свяжитесь с нами, чтобы согласовать получение.`,
          data: {
            type: "repair_ready_reminder",
            orderId: reminder.order_id,
            reminderId: reminder.id,
          },
          androidTag: `repair-ready-reminder-${reminder.id}`,
        },
      );
      const exhausted = reminder.attempt_count >= MAX_DELIVERY_ATTEMPTS;
      await database.repairReadyReminder.updateMany({
        where: {
          id: reminder.id,
          status: "PENDING",
          lockedUntil: reminder.locked_until,
        },
        data: delivered
          ? { status: "SENT", sentAt: now, lockedUntil: null, lastError: null }
          : {
              status: exhausted ? "FAILED" : "PENDING",
              nextAttemptAt: new Date(now.getTime() + 10 * 60 * 1_000),
              lockedUntil: null,
              lastError:
                "Push delivery failed; will retry when attempts remain.",
            },
      });
    } catch {
      const exhausted = reminder.attempt_count >= MAX_DELIVERY_ATTEMPTS;
      await database.repairReadyReminder.updateMany({
        where: {
          id: reminder.id,
          status: "PENDING",
          lockedUntil: reminder.locked_until,
        },
        data: {
          status: exhausted ? "FAILED" : "PENDING",
          nextAttemptAt: new Date(now.getTime() + 10 * 60 * 1_000),
          lockedUntil: null,
          lastError:
            "Ready reminder processing failed; will retry when attempts remain.",
        },
      });
      logger.warn(
        { code: "REPAIR_READY_REMINDER_FAILED", reminderId: reminder.id },
        "repair_ready_reminder_will_retry",
      );
    }
  }
};

export const startRepairReadyReminderWorker = (
  database: DatabaseClient,
): (() => void) => {
  let running = false;
  const tick = async () => {
    if (running) return;
    running = true;
    try {
      await runRepairReadyReminderWorkerOnce(database);
    } catch {
      logger.warn(
        { code: "REPAIR_READY_REMINDER_WORKER_UNAVAILABLE" },
        "repair_ready_reminder_worker_will_retry",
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
