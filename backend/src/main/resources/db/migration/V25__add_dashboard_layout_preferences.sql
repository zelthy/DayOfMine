CREATE TABLE dashboard_layout_preferences (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    learning_order VARCHAR(2000) NOT NULL,
    todo_section_order VARCHAR(64) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_dashboard_layout_user FOREIGN KEY (user_id) REFERENCES users(id),
    UNIQUE KEY uk_dashboard_layout_user (user_id)
);
