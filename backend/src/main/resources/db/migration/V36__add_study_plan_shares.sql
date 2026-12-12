CREATE TABLE study_plan_shares (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    plan_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    intro VARCHAR(500),
    tags VARCHAR(500),
    status VARCHAR(16) NOT NULL DEFAULT 'PUBLIC',
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_study_plan_share_plan FOREIGN KEY (plan_id) REFERENCES study_plans(id) ON DELETE CASCADE,
    CONSTRAINT fk_study_plan_share_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    UNIQUE KEY uk_study_plan_share_plan_user (plan_id, user_id),
    INDEX idx_study_plan_share_status_time (status, created_at)
);
