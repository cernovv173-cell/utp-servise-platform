CREATE TABLE "samurai_sync_pairing_codes" (
  "id" UUID NOT NULL,
  "owner_user_id" UUID NOT NULL,
  "code_hash" CHAR(64) NOT NULL,
  "expires_at" TIMESTAMPTZ(3) NOT NULL,
  "used_at" TIMESTAMPTZ(3),
  "created_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT "samurai_sync_pairing_codes_pkey" PRIMARY KEY ("id"),
  CONSTRAINT "samurai_sync_pairing_codes_owner_user_id_fkey"
    FOREIGN KEY ("owner_user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE UNIQUE INDEX "samurai_sync_pairing_codes_code_hash_key" ON "samurai_sync_pairing_codes"("code_hash");
CREATE INDEX "samurai_sync_pairing_codes_owner_user_id_expires_at_idx"
  ON "samurai_sync_pairing_codes"("owner_user_id", "expires_at");

CREATE TABLE "samurai_sync_devices" (
  "id" UUID NOT NULL,
  "owner_user_id" UUID NOT NULL,
  "token_hash" CHAR(64) NOT NULL,
  "name" VARCHAR(80) NOT NULL,
  "created_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "last_sync_at" TIMESTAMPTZ(3),
  "revoked_at" TIMESTAMPTZ(3),
  CONSTRAINT "samurai_sync_devices_pkey" PRIMARY KEY ("id"),
  CONSTRAINT "samurai_sync_devices_owner_user_id_fkey"
    FOREIGN KEY ("owner_user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE UNIQUE INDEX "samurai_sync_devices_token_hash_key" ON "samurai_sync_devices"("token_hash");
CREATE INDEX "samurai_sync_devices_owner_user_id_created_at_idx"
  ON "samurai_sync_devices"("owner_user_id", "created_at");

CREATE TABLE "samurai_workspace_clients" (
  "id" UUID NOT NULL,
  "owner_user_id" UUID NOT NULL,
  "name" VARCHAR(120) NOT NULL,
  "phone" VARCHAR(32) NOT NULL,
  "phone_key" VARCHAR(32) NOT NULL,
  "website" VARCHAR(255) NOT NULL DEFAULT '',
  "address" VARCHAR(500) NOT NULL DEFAULT '',
  "created_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "updated_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "revision" INTEGER NOT NULL DEFAULT 1,
  CONSTRAINT "samurai_workspace_clients_pkey" PRIMARY KEY ("id"),
  CONSTRAINT "samurai_workspace_clients_owner_user_id_fkey"
    FOREIGN KEY ("owner_user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE
);
CREATE UNIQUE INDEX "samurai_workspace_clients_owner_user_id_phone_key_key"
  ON "samurai_workspace_clients"("owner_user_id", "phone_key");
CREATE INDEX "samurai_workspace_clients_owner_user_id_updated_at_idx"
  ON "samurai_workspace_clients"("owner_user_id", "updated_at");

CREATE TABLE "samurai_workspace_projects" (
  "id" UUID NOT NULL,
  "owner_user_id" UUID NOT NULL,
  "client_id" UUID NOT NULL,
  "title" VARCHAR(160) NOT NULL,
  "total_kopecks" BIGINT NOT NULL,
  "status" VARCHAR(20) NOT NULL DEFAULT 'ACCEPTED',
  "created_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "deadline_at" TIMESTAMPTZ(3),
  "next_action" VARCHAR(500) NOT NULL DEFAULT '',
  "next_action_at" TIMESTAMPTZ(3),
  "notes" VARCHAR(5000) NOT NULL DEFAULT '',
  "planned_minutes" INTEGER NOT NULL DEFAULT 0,
  "estimate_stage" VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
  "website_monitoring_enabled" BOOLEAN NOT NULL DEFAULT FALSE,
  "updated_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
  "revision" INTEGER NOT NULL DEFAULT 1,
  CONSTRAINT "samurai_workspace_projects_pkey" PRIMARY KEY ("id"),
  CONSTRAINT "samurai_workspace_projects_owner_user_id_fkey"
    FOREIGN KEY ("owner_user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT "samurai_workspace_projects_client_id_fkey"
    FOREIGN KEY ("client_id") REFERENCES "samurai_workspace_clients"("id") ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT "samurai_workspace_projects_total_kopecks_check" CHECK ("total_kopecks" > 0),
  CONSTRAINT "samurai_workspace_projects_status_check" CHECK ("status" IN ('ACCEPTED', 'REVISION', 'COMPLETED')),
  CONSTRAINT "samurai_workspace_projects_planned_minutes_check" CHECK ("planned_minutes" >= 0),
  CONSTRAINT "samurai_workspace_projects_estimate_stage_check"
    CHECK ("estimate_stage" IN ('DRAFT', 'SENT', 'APPROVED', 'INVOICE_SENT'))
);
CREATE INDEX "samurai_workspace_projects_owner_user_id_updated_at_idx"
  ON "samurai_workspace_projects"("owner_user_id", "updated_at");
CREATE INDEX "samurai_workspace_projects_client_id_created_at_idx"
  ON "samurai_workspace_projects"("client_id", "created_at");
