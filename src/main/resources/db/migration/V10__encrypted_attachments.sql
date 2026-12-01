CREATE TABLE dim_attachments (
 owner_id VARCHAR(36) NOT NULL,
 id VARCHAR(100) NOT NULL,
 page_id VARCHAR(100) NOT NULL,
 label VARCHAR(80) NOT NULL,
 envelope LONGTEXT NOT NULL,
 digest VARCHAR(64) NOT NULL,
 byte_size BIGINT NOT NULL,
 created_ms BIGINT NOT NULL,
 PRIMARY KEY(owner_id,id),
 FOREIGN KEY(owner_id,page_id) REFERENCES dim_pages(owner_id,id)
);
CREATE INDEX idx_attachments_page ON dim_attachments(owner_id,page_id);
