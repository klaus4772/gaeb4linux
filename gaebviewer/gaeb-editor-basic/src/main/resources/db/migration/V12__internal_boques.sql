CREATE TABLE gaeb_internal_boq (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    is_master BOOLEAN NOT NULL
);

ALTER TABLE gaeb_internal_service ADD COLUMN boq_id UUID;
ALTER TABLE gaeb_internal_service ADD COLUMN unit VARCHAR(20);
ALTER TABLE gaeb_internal_service ADD COLUMN quantity NUMERIC(18,4);
ALTER TABLE gaeb_internal_service ADD COLUMN unit_price NUMERIC(18,4);
ALTER TABLE gaeb_internal_service ALTER COLUMN short_text TYPE VARCHAR(100000);
ALTER TABLE gaeb_internal_service ALTER COLUMN long_text TYPE VARCHAR(100000);
ALTER TABLE gaeb_editor_position ADD COLUMN internal_service_id UUID;
