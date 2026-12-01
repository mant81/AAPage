CREATE TABLE dim_deletion_ledger (
 owner_id VARCHAR(36) PRIMARY KEY,
 requested_ms BIGINT NOT NULL,
 due_ms BIGINT NOT NULL,
 purged_ms BIGINT
);
CREATE INDEX idx_deletion_due ON dim_deletion_ledger(purged_ms,due_ms);
