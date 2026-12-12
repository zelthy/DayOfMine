CREATE TABLE study_direction_shares (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    direction_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    intro VARCHAR(500),
    tags VARCHAR(500),
    status VARCHAR(16) NOT NULL DEFAULT 'PUBLIC',
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_study_direction_share_direction FOREIGN KEY (direction_id) REFERENCES study_directions(id) ON DELETE CASCADE,
    CONSTRAINT fk_study_direction_share_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    UNIQUE KEY uk_study_direction_share_direction_user (direction_id, user_id),
    INDEX idx_study_direction_share_status_time (status, created_at)
);
