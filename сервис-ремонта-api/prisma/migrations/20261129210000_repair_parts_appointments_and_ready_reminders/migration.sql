ALTER TYPE "RepairStatus" ADD VALUE 'WAITING_FOR_PARTS';

CREATE TYPE "RepairReadyReminderStatus" AS ENUM (
  'PENDING',
  'SENT',
  'FAILED',
  'CANCELLED'
);

ALTER TABLE "repair_orders"
ADD COLUMN "confirmed_appointment_at" TIMESTAMPTZ(3),
ADD COLUMN "pickup_requested_at" TIMESTAMPTZ(3),
ADD COLUMN "pickup_confirmed_at" TIMESTAMPTZ(3),
ADD COLUMN "parts_wait_description" VARCHAR(500),
ADD COLUMN "parts_expected_at" TIMESTAMPTZ(3),
ADD COLUMN "parts_received_at" TIMESTAMPTZ(3);

CREATE TABLE "repair_ready_reminders" (
  "id" UUID NOT NULL,
  "order_id" UUID NOT NULL,
  "status" "RepairReadyReminderStatus" NOT NULL DEFAULT 'PENDING',
  "scheduled_at" TIMESTAMPTZ(3) NOT NULL,
  "attempt_count" INTEGER NOT NULL DEFAULT 0,
  "next_attempt_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "locked_until" TIMESTAMPTZ(3),
  "sent_at" TIMESTAMPTZ(3),
  "last_error" VARCHAR(500),
  "created_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "repair_ready_reminders_pkey" PRIMARY KEY ("id"),
  CONSTRAINT "repair_ready_reminders_order_id_fkey"
    FOREIGN KEY ("order_id") REFERENCES "repair_orders"("id") ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE UNIQUE INDEX "repair_ready_reminders_order_id_key" ON "repair_ready_reminders"("order_id");
CREATE INDEX "repair_ready_reminders_status_scheduled_next_lock_idx"
  ON "repair_ready_reminders"("status", "scheduled_at", "next_attempt_at", "locked_until");
