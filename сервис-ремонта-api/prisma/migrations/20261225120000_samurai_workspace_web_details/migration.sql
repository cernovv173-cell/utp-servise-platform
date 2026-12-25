ALTER TABLE "samurai_workspace_clients"
  ADD COLUMN "web_details" JSONB NOT NULL DEFAULT '{}'::jsonb,
  ADD COLUMN "web_details_revision" INTEGER NOT NULL DEFAULT 1;

ALTER TABLE "samurai_workspace_projects"
  ADD COLUMN "web_details" JSONB NOT NULL DEFAULT '{}'::jsonb,
  ADD COLUMN "web_details_revision" INTEGER NOT NULL DEFAULT 1;
