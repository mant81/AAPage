CREATE TABLE dim_templates (
 owner_id VARCHAR(36) NOT NULL REFERENCES dim_workspaces(owner_id),
 id VARCHAR(100) NOT NULL,
 revision BIGINT NOT NULL,
 template_json LONGTEXT NOT NULL,
 updated_ms BIGINT NOT NULL,
 PRIMARY KEY(owner_id,id)
);
