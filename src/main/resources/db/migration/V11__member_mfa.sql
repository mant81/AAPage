CREATE TABLE dim_member_mfa (
 owner_id VARCHAR(36) PRIMARY KEY REFERENCES dim_users(id),
 secret_cipher VARCHAR(500),
 enabled BOOLEAN NOT NULL DEFAULT FALSE,
 pending_cipher VARCHAR(500),
 pending_binding VARCHAR(64),
 pending_until BIGINT NOT NULL DEFAULT 0,
 last_counter BIGINT NOT NULL DEFAULT -1,
 failures INTEGER NOT NULL DEFAULT 0,
 locked_until BIGINT NOT NULL DEFAULT 0
);
CREATE TABLE dim_member_recovery (
 owner_id VARCHAR(36) NOT NULL REFERENCES dim_member_mfa(owner_id),
 code_hash VARCHAR(64) NOT NULL,
 used_ms BIGINT,
 PRIMARY KEY(owner_id,code_hash)
);
