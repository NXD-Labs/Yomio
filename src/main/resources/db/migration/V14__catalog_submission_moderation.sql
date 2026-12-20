ALTER TABLE catalog_submissions ADD COLUMN rejection_reason VARCHAR(1000);
ALTER TABLE catalog_submissions ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
