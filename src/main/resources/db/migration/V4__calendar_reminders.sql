CREATE TABLE dim_reminders (
 owner_id VARCHAR(36) NOT NULL REFERENCES dim_workspaces(owner_id),
 id VARCHAR(36) NOT NULL,
 resource_type VARCHAR(16) NOT NULL,
 resource_id VARCHAR(100) NOT NULL,
 occurrence_key VARCHAR(100) NOT NULL,
 occurrence_ms BIGINT NOT NULL,
 due_ms BIGINT NOT NULL,
 scheduled_ms BIGINT NOT NULL,
 state VARCHAR(16) NOT NULL,
 attempts INTEGER NOT NULL DEFAULT 0,
 snoozed BOOLEAN NOT NULL DEFAULT FALSE,
 snooze_minutes INTEGER NOT NULL DEFAULT 0,
 PRIMARY KEY(owner_id,id)
);
CREATE INDEX idx_reminders_due ON dim_reminders(state,due_ms);
CREATE TABLE dim_notifications (
 owner_id VARCHAR(36) NOT NULL REFERENCES dim_workspaces(owner_id),
 id VARCHAR(100) NOT NULL,
 reminder_id VARCHAR(36) NULL,
 notification_json LONGTEXT NOT NULL,
 created_ms BIGINT NOT NULL,
 read_ms BIGINT NULL,
 PRIMARY KEY(owner_id,id),
 UNIQUE(owner_id,reminder_id),
 FOREIGN KEY(owner_id,reminder_id) REFERENCES dim_reminders(owner_id,id)
);
CREATE INDEX idx_notifications_owner_time ON dim_notifications(owner_id,created_ms);
