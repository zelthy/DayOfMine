CREATE TABLE user_supplement_ui_preferences (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    supplement_id BIGINT NOT NULL,
    ingredients_expanded BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_user_supplement_ui_preference_user
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_user_supplement_ui_preference_supplement
        FOREIGN KEY (supplement_id) REFERENCES supplements(id) ON DELETE CASCADE,
    CONSTRAINT uk_user_supplement_ui_preference
        UNIQUE (user_id, supplement_id),
    INDEX idx_user_supplement_ui_preference_user (user_id),
    INDEX idx_user_supplement_ui_preference_supplement (supplement_id)
);
