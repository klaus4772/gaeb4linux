CREATE TABLE gaeb_allowed_unit (
    id        UUID PRIMARY KEY,
    unit      VARCHAR(20) NOT NULL UNIQUE,
    dimension INTEGER NOT NULL CHECK (dimension BETWEEN 0 AND 3)
);

ALTER TABLE gaeb_editor_position
    ADD COLUMN internal_unit VARCHAR(20);
