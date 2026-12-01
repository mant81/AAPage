ALTER TABLE dim_users ADD COLUMN IF NOT EXISTS status_revision BIGINT NOT NULL DEFAULT 0;
CREATE TABLE dim_admin_roles (
 owner_id VARCHAR(36) PRIMARY KEY REFERENCES dim_users(id),
 role_name VARCHAR(20) NOT NULL DEFAULT 'OPERATOR',
 enabled BOOLEAN NOT NULL DEFAULT TRUE,
 revision BIGINT NOT NULL DEFAULT 1,
 secret_cipher VARCHAR(500),
 last_counter BIGINT NOT NULL DEFAULT -1,
 pending_cipher VARCHAR(500),
 pending_session VARCHAR(64),
 pending_until BIGINT,
 failures INTEGER NOT NULL DEFAULT 0,
 locked_until BIGINT NOT NULL DEFAULT 0,
 created_ms BIGINT NOT NULL
);
CREATE TABLE dim_admin_recovery (
 owner_id VARCHAR(36) NOT NULL REFERENCES dim_admin_roles(owner_id),
 code_hash VARCHAR(64) NOT NULL,
 used_ms BIGINT,
 PRIMARY KEY(owner_id,code_hash)
);
CREATE TABLE dim_admin_audit (
 id VARCHAR(36) PRIMARY KEY,
 actor_id VARCHAR(36) NOT NULL,
 target_id VARCHAR(36),
 action VARCHAR(40) NOT NULL,
 outcome VARCHAR(16) NOT NULL,
 reason_code VARCHAR(40),
 occurred_ms BIGINT NOT NULL
);
CREATE INDEX dim_admin_audit_time ON dim_admin_audit(occurred_ms,id);
