CREATE TABLE supplement_plans (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    title VARCHAR(120) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_supplement_plan_user FOREIGN KEY (user_id) REFERENCES users(id),
    UNIQUE KEY uk_supplement_plan_user (user_id)
);

CREATE TABLE supplement_items (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    plan_id BIGINT NOT NULL,
    name VARCHAR(120) NOT NULL,
    daily_dose VARCHAR(120) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_supplement_item_plan FOREIGN KEY (plan_id) REFERENCES supplement_plans(id) ON DELETE CASCADE,
    INDEX idx_supplement_item_plan_order (plan_id, sort_order)
);
