CREATE TYPE "UserConsentKind" AS ENUM (
  'PRIVACY_POLICY_ACKNOWLEDGED',
  'PERSONAL_DATA_PROCESSING',
  'PERSONAL_DATA_DISTRIBUTION'
);

CREATE TYPE "UserConsentSource" AS ENUM ('WEB', 'ANDROID', 'IOS');

CREATE TABLE "user_consents" (
  "id" UUID NOT NULL,
  "user_id" UUID NOT NULL,
  "kind" "UserConsentKind" NOT NULL,
  "document_version" VARCHAR(32) NOT NULL,
  "source" "UserConsentSource" NOT NULL DEFAULT 'WEB',
  "accepted_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

  CONSTRAINT "user_consents_pkey" PRIMARY KEY ("id")
);

CREATE INDEX "user_consents_user_id_kind_accepted_at_idx"
  ON "user_consents" ("user_id", "kind", "accepted_at");

ALTER TABLE "user_consents"
  ADD CONSTRAINT "user_consents_user_id_fkey"
  FOREIGN KEY ("user_id") REFERENCES "users"("id")
  ON DELETE CASCADE ON UPDATE CASCADE;
