CREATE TABLE IF NOT EXISTS dim_auth_devices (
 owner_id VARCHAR(36) NOT NULL REFERENCES dim_users(id),
 device_hash VARCHAR(64) NOT NULL,
 created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 last_seen_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(owner_id, device_hash)
);
CREATE INDEX IF NOT EXISTS idx_auth_token_owner ON dim_auth_tokens(owner_id,purpose);
CREATE INDEX IF NOT EXISTS idx_auth_token_expiry ON dim_auth_tokens(expires_at);
CREATE INDEX IF NOT EXISTS idx_audit_owner_time ON dim_audit(owner_id,occurred_at);
