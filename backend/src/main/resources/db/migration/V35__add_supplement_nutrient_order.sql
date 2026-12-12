CREATE TABLE supplement_nutrient_orders (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    nutrient_key VARCHAR(180) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_supplement_nutrient_order_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT uk_supplement_nutrient_order_user_key UNIQUE (user_id, nutrient_key),
    INDEX idx_supplement_nutrient_order_user_order (user_id, sort_order, id)
);
