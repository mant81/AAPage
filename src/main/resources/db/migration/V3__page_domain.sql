ALTER TABLE dim_workspaces ADD COLUMN IF NOT EXISTS pages_protocol INTEGER NOT NULL DEFAULT 1;
CREATE TABLE dim_spaces (
 owner_id VARCHAR(36) NOT NULL REFERENCES dim_workspaces(owner_id),
 id VARCHAR(100) NOT NULL,
 name VARCHAR(200) NOT NULL,
 color VARCHAR(20) NOT NULL,
 position INTEGER NOT NULL,
 revision BIGINT NOT NULL,
 deleted_group VARCHAR(100) NULL,
 PRIMARY KEY(owner_id,id)
);
CREATE TABLE dim_pages (
 owner_id VARCHAR(36) NOT NULL,
 id VARCHAR(100) NOT NULL,
 space_id VARCHAR(100) NOT NULL,
 parent_id VARCHAR(100) NULL,
 title VARCHAR(200) NOT NULL,
 body LONGTEXT NOT NULL,
 page_json LONGTEXT NOT NULL,
 revision BIGINT NOT NULL,
 position INTEGER NOT NULL,
 deleted_group VARCHAR(100) NULL,
 updated_at TIMESTAMP NOT NULL,
 PRIMARY KEY(owner_id,id),
 UNIQUE(owner_id,space_id,id),
 FOREIGN KEY(owner_id,space_id) REFERENCES dim_spaces(owner_id,id),
 FOREIGN KEY(owner_id,space_id,parent_id) REFERENCES dim_pages(owner_id,space_id,id)
);
CREATE TABLE dim_page_revisions (
 owner_id VARCHAR(36) NOT NULL,
 page_id VARCHAR(100) NOT NULL,
 revision BIGINT NOT NULL,
 page_json LONGTEXT NOT NULL,
 created_at TIMESTAMP NOT NULL,
 PRIMARY KEY(owner_id,page_id,revision),
 FOREIGN KEY(owner_id,page_id) REFERENCES dim_pages(owner_id,id)
);
CREATE TABLE dim_page_tags (
 owner_id VARCHAR(36) NOT NULL,
 page_id VARCHAR(100) NOT NULL,
 tag VARCHAR(80) NOT NULL,
 PRIMARY KEY(owner_id,page_id,tag),
 FOREIGN KEY(owner_id,page_id) REFERENCES dim_pages(owner_id,id)
);
CREATE TABLE dim_page_visits (
 owner_id VARCHAR(36) NOT NULL,
 page_id VARCHAR(100) NOT NULL,
 visited_at TIMESTAMP NOT NULL,
 PRIMARY KEY(owner_id,page_id),
 FOREIGN KEY(owner_id,page_id) REFERENCES dim_pages(owner_id,id)
);
CREATE INDEX idx_pages_owner_space ON dim_pages(owner_id,space_id,deleted_group,position);
CREATE INDEX idx_visits_owner_time ON dim_page_visits(owner_id,visited_at);
