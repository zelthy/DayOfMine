CREATE TABLE note_images (
    id VARCHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    content_type VARCHAR(64) NOT NULL,
    original_name VARCHAR(255) NOT NULL DEFAULT '',
    byte_size BIGINT NOT NULL,
    content MEDIUMBLOB NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_note_image_user FOREIGN KEY (user_id) REFERENCES users(id),
    INDEX idx_note_images_user (user_id, created_at)
);
