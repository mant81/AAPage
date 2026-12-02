CREATE TABLE dim_customer_portals (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 owner_id VARCHAR(36) NOT NULL REFERENCES dim_users(id),
 project_id VARCHAR(80) NOT NULL,
 name VARCHAR(200) NOT NULL,
 next_number BIGINT NOT NULL DEFAULT 1,
 created_ms BIGINT NOT NULL,
 UNIQUE(owner_id,project_id),
 UNIQUE(id,owner_id)
);
CREATE TABLE dim_portal_members (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 owner_id VARCHAR(36) NOT NULL,
 portal_id VARCHAR(36) NOT NULL,
 member_id VARCHAR(36) NOT NULL REFERENCES dim_users(id),
 state VARCHAR(16) NOT NULL,
 created_ms BIGINT NOT NULL,
 expires_ms BIGINT NOT NULL,
 UNIQUE(portal_id,member_id),
 FOREIGN KEY(portal_id,owner_id) REFERENCES dim_customer_portals(id,owner_id) ON DELETE CASCADE
);
CREATE INDEX idx_portal_member ON dim_portal_members(member_id,state);
CREATE TABLE dim_portal_qas (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 owner_id VARCHAR(36) NOT NULL,
 portal_id VARCHAR(36) NOT NULL,
 reporter_id VARCHAR(36) NOT NULL REFERENCES dim_users(id),
 sequence_no BIGINT NOT NULL,
 title VARCHAR(200) NOT NULL,
 details LONGTEXT NOT NULL,
 kind VARCHAR(20) NOT NULL,
 status VARCHAR(24) NOT NULL,
 revision BIGINT NOT NULL,
 created_ms BIGINT NOT NULL,
 updated_ms BIGINT NOT NULL,
 UNIQUE(portal_id,sequence_no),
 FOREIGN KEY(portal_id,owner_id) REFERENCES dim_customer_portals(id,owner_id) ON DELETE CASCADE
);
CREATE INDEX idx_portal_qa_reporter ON dim_portal_qas(reporter_id);
