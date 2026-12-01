CREATE TABLE dim_push_subscriptions (
 owner_id VARCHAR(36) NOT NULL REFERENCES dim_users(id),
 id VARCHAR(36) NOT NULL,
 endpoint_hash VARCHAR(64) NOT NULL UNIQUE,
 capsule LONGTEXT NOT NULL,
 created_ms BIGINT NOT NULL,
 PRIMARY KEY(owner_id,id)
);
CREATE TABLE dim_push_jobs (
 owner_id VARCHAR(36) NOT NULL,
 id VARCHAR(36) NOT NULL,
 subscription_id VARCHAR(36) NOT NULL,
 notification_id VARCHAR(100) NOT NULL,
 state VARCHAR(16) NOT NULL,
 due_ms BIGINT NOT NULL,
 lease_ms BIGINT NOT NULL DEFAULT 0,
 attempts INTEGER NOT NULL DEFAULT 0,
 PRIMARY KEY(owner_id,id),
 UNIQUE(owner_id,subscription_id,notification_id),
 FOREIGN KEY(owner_id,subscription_id) REFERENCES dim_push_subscriptions(owner_id,id) ON DELETE CASCADE,
 FOREIGN KEY(owner_id,notification_id) REFERENCES dim_notifications(owner_id,id) ON DELETE CASCADE
);
CREATE INDEX idx_push_due ON dim_push_jobs(state,due_ms,lease_ms);
