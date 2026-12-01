-- Phase 9 / Storefront Catalog Upgrade: Central Medicine Catalog + Pharmacy Inventory

ALTER TABLE medicines ADD COLUMN generic_name VARCHAR(200) NULL;
ALTER TABLE medicines ADD COLUMN strength VARCHAR(80) NULL;
ALTER TABLE medicines MODIFY COLUMN pharmacy_id BIGINT NULL;

CREATE INDEX idx_medicines_generic_name ON medicines (generic_name);

CREATE TABLE IF NOT EXISTS pharmacy_inventory (
    id BIGINT NOT NULL AUTO_INCREMENT,
    pharmacy_id BIGINT NOT NULL,
    medicine_id BIGINT NOT NULL,
    selling_price DECIMAL(10, 2) NOT NULL,
    mrp_price DECIMAL(10, 2) NOT NULL,
    available_quantity INT NOT NULL DEFAULT 0,
    minimum_stock INT NOT NULL DEFAULT 10,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_pharmacy_inventory PRIMARY KEY (id),
    CONSTRAINT uk_pharmacy_inventory_pharma_med UNIQUE (pharmacy_id, medicine_id),
    CONSTRAINT fk_pharmacy_inventory_pharmacy FOREIGN KEY (pharmacy_id) REFERENCES pharmacies (id) ON DELETE RESTRICT,
    CONSTRAINT fk_pharmacy_inventory_medicine FOREIGN KEY (medicine_id) REFERENCES medicines (id) ON DELETE RESTRICT,
    INDEX idx_pharmacy_inventory_med_active (medicine_id, is_active, available_quantity),
    INDEX idx_pharmacy_inventory_pharma_active (pharmacy_id, is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE medicine_batches ADD COLUMN inventory_id BIGINT NULL;
ALTER TABLE medicine_batches ADD CONSTRAINT fk_batches_inventory FOREIGN KEY (inventory_id) REFERENCES pharmacy_inventory (id) ON DELETE SET NULL;
CREATE INDEX idx_batches_inventory ON medicine_batches (inventory_id);

-- Backfill pharmacy_inventory for any existing pharmacy-owned medicines
INSERT INTO pharmacy_inventory (pharmacy_id, medicine_id, selling_price, mrp_price, available_quantity, minimum_stock, is_active)
SELECT m.pharmacy_id, m.id, m.selling_price, m.mrp_price, m.total_available_quantity, 10, m.is_active
FROM medicines m
WHERE m.pharmacy_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM pharmacy_inventory pi
      WHERE pi.pharmacy_id = m.pharmacy_id AND pi.medicine_id = m.id
  );
