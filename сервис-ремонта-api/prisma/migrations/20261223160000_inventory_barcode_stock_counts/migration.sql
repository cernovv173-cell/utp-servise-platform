CREATE TYPE "InventoryStockMovementType" AS ENUM (
  'STOCK_COUNT',
  'MANUAL_ADJUSTMENT',
  'RECEIPT'
);

ALTER TABLE "repair_catalog_items"
  ADD COLUMN "barcode" VARCHAR(64);

CREATE UNIQUE INDEX "repair_catalog_items_barcode_key"
  ON "repair_catalog_items"("barcode");

CREATE TABLE "inventory_stock_movements" (
  "id" UUID NOT NULL,
  "catalog_item_id" UUID,
  "item_type" "RepairOrderItemType" NOT NULL,
  "item_name_snapshot" VARCHAR(160) NOT NULL,
  "barcode_snapshot" VARCHAR(64),
  "movement_type" "InventoryStockMovementType" NOT NULL,
  "before_quantity" INTEGER,
  "after_quantity" INTEGER NOT NULL,
  "note" VARCHAR(500),
  "actor_id" UUID,
  "created_at" TIMESTAMPTZ(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

  CONSTRAINT "inventory_stock_movements_pkey" PRIMARY KEY ("id"),
  CONSTRAINT "inventory_stock_movements_before_quantity_check"
    CHECK ("before_quantity" IS NULL OR "before_quantity" >= 0),
  CONSTRAINT "inventory_stock_movements_after_quantity_check"
    CHECK ("after_quantity" >= 0)
);

CREATE INDEX "inventory_stock_movements_catalog_item_id_created_at_idx"
  ON "inventory_stock_movements"("catalog_item_id", "created_at");
CREATE INDEX "inventory_stock_movements_created_at_idx"
  ON "inventory_stock_movements"("created_at");

ALTER TABLE "inventory_stock_movements"
  ADD CONSTRAINT "inventory_stock_movements_catalog_item_id_fkey"
  FOREIGN KEY ("catalog_item_id") REFERENCES "repair_catalog_items"("id")
  ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE "inventory_stock_movements"
  ADD CONSTRAINT "inventory_stock_movements_actor_id_fkey"
  FOREIGN KEY ("actor_id") REFERENCES "users"("id")
  ON DELETE SET NULL ON UPDATE CASCADE;
