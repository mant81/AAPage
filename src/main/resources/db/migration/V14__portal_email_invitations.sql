CREATE TABLE dim_portal_email_invites (
 id VARCHAR(36) NOT NULL PRIMARY KEY,
 owner_id VARCHAR(36) NOT NULL,
 portal_id VARCHAR(36) NOT NULL,
 email VARCHAR(254) NOT NULL,
 created_ms BIGINT NOT NULL,
 expires_ms BIGINT NOT NULL,
 UNIQUE(portal_id,email),
 FOREIGN KEY(portal_id,owner_id) REFERENCES dim_customer_portals(id,owner_id) ON DELETE CASCADE
);
CREATE INDEX idx_portal_email ON dim_portal_email_invites(email,expires_ms);
