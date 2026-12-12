CREATE TABLE homepage_states (
 user_id BIGINT PRIMARY KEY,
 revision BIGINT NOT NULL DEFAULT 0,
 document_json LONGTEXT NOT NULL,
 mutation_id VARCHAR(36),
 mutation_hash VARCHAR(64),
 CONSTRAINT fk_homepage_state_user FOREIGN KEY (user_id) REFERENCES users(id)
);
CREATE TABLE homepage_assets (
 id VARCHAR(36) PRIMARY KEY,
 user_id BIGINT NOT NULL,
 sha256 VARCHAR(64) NOT NULL,
 byte_size BIGINT NOT NULL,
 content MEDIUMBLOB NOT NULL,
 CONSTRAINT fk_homepage_asset_user FOREIGN KEY (user_id) REFERENCES users(id),
 INDEX idx_homepage_assets_user (user_id)
);
