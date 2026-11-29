ALTER TYPE "CustomerApprovalMethod" ADD VALUE 'CUSTOMER_PORTAL';

CREATE TYPE "RepairEstimateCallOutcome" AS ENUM (
  'APPROVED',
  'DECLINED',
  'NO_ANSWER',
  'CALLBACK_LATER'
);

ALTER TABLE "repair_orders"
ADD COLUMN "completion_checklist" JSONB,
ADD COLUMN "completion_checklist_updated_at" TIMESTAMPTZ(3),
ADD COLUMN "completion_checklist_updated_by_id" UUID,
ADD COLUMN "delivery_checklist" JSONB,
ADD COLUMN "delivery_checklist_updated_at" TIMESTAMPTZ(3),
ADD COLUMN "delivery_checklist_updated_by_id" UUID;

ALTER TABLE "repair_order_intakes"
ADD COLUMN "checklist" JSONB;

ALTER TABLE "repair_estimates"
ADD COLUMN "call_reminder_sent_at" TIMESTAMPTZ(3),
ADD COLUMN "call_reminder_attempt_count" INTEGER NOT NULL DEFAULT 0,
ADD COLUMN "call_reminder_next_attempt_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
ADD COLUMN "call_history" JSONB NOT NULL DEFAULT '[]'::JSONB;

CREATE INDEX "repair_estimates_status_call_reminder_idx"
ON "repair_estimates" (
  "status",
  "call_reminder_sent_at",
  "call_reminder_next_attempt_at",
  "submitted_at"
);
