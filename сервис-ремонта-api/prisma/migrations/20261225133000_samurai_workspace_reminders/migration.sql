CREATE TABLE "samurai_workspace_reminders" (
    "id" UUID NOT NULL,
    "owner_user_id" UUID NOT NULL,
    "title" VARCHAR(180) NOT NULL,
    "due_at" TIMESTAMPTZ(3) NOT NULL,
    "repeat_anchor_at" TIMESTAMPTZ(3) NOT NULL,
    "repeat_rule" VARCHAR(10) NOT NULL,
    "created_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "samurai_workspace_reminders_pkey" PRIMARY KEY ("id"),
    CONSTRAINT "samurai_workspace_reminders_repeat_rule_check" CHECK ("repeat_rule" IN ('NONE', 'DAILY', 'WEEKLY', 'MONTHLY')),
    CONSTRAINT "samurai_workspace_reminders_owner_user_id_fkey" FOREIGN KEY ("owner_user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE INDEX "samurai_workspace_reminders_owner_user_id_due_at_idx" ON "samurai_workspace_reminders"("owner_user_id", "due_at");
