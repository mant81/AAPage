CREATE TABLE dim_page_shares (
 id VARCHAR(36) PRIMARY KEY,
 owner_id VARCHAR(36) NOT NULL,
 page_id VARCHAR(100) NOT NULL,
 member_id VARCHAR(36) NOT NULL REFERENCES dim_users(id),
 state VARCHAR(16) NOT NULL,
 created_ms BIGINT NOT NULL,
 expires_ms BIGINT NOT NULL,
 UNIQUE(owner_id,page_id,member_id),
 FOREIGN KEY(owner_id,page_id) REFERENCES dim_pages(owner_id,id)
);
CREATE INDEX idx_shares_member ON dim_page_shares(member_id,state);
