CREATE TABLE dim_data_transfers (
 owner_id VARCHAR(36) NOT NULL REFERENCES dim_workspaces(owner_id),
 id VARCHAR(36) NOT NULL,
 kind VARCHAR(16) NOT NULL,
 state VARCHAR(16) NOT NULL,
 token_hash VARCHAR(64) NOT NULL,
 created_ms BIGINT NOT NULL,
 expires_ms BIGINT NOT NULL,
 base_hash VARCHAR(64),
 payload LONGTEXT,
 receipt LONGTEXT NOT NULL,
 PRIMARY KEY(owner_id,id)
);
CREATE INDEX dim_transfers_expiry ON dim_data_transfers(expires_ms);
