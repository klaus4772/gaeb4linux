CREATE TABLE gaeb_internal_service (
    id             UUID PRIMARY KEY,
    service_number VARCHAR(50) NOT NULL UNIQUE,
    short_text     VARCHAR(255) NOT NULL,
    long_text      VARCHAR(4000) NOT NULL
);

ALTER TABLE gaeb_editor_position
    ADD COLUMN internal_service_number VARCHAR(50);
