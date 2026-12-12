CREATE TABLE supplements (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    name VARCHAR(120) NOT NULL,
    brand VARCHAR(120) NULL,
    form VARCHAR(20) NOT NULL DEFAULT 'OTHER',
    daily_amount DECIMAL(12,3) NOT NULL,
    unit VARCHAR(20) NOT NULL,
    time_of_day VARCHAR(30) NOT NULL DEFAULT 'CUSTOM',
    time_text VARCHAR(120) NULL,
    description VARCHAR(500) NULL,
    remark VARCHAR(500) NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    sort_order INT NOT NULL DEFAULT 0,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_supplement_user FOREIGN KEY (user_id) REFERENCES users(id),
    INDEX idx_supplement_user_order (user_id, deleted, sort_order, id)
);

CREATE TABLE supplement_ingredients (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    supplement_id BIGINT NOT NULL,
    ingredient_key VARCHAR(120) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    amount_per_unit DECIMAL(14,6) NOT NULL,
    unit VARCHAR(20) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_supplement_ingredient_supplement FOREIGN KEY (supplement_id) REFERENCES supplements(id) ON DELETE CASCADE,
    UNIQUE KEY uk_supplement_ingredient_key (supplement_id, ingredient_key),
    INDEX idx_supplement_ingredient_order (supplement_id, sort_order, id)
);

INSERT INTO supplements (user_id, name, brand, form, daily_amount, unit, time_of_day, time_text, description, remark, status, sort_order, deleted, created_at, updated_at)
SELECT p.user_id, i.name, NULL, 'OTHER', 1, '份', 'CUSTOM', NULL,
       LEFT(CONCAT('来自旧补剂计划：', p.title), 500),
       LEFT(CONCAT('旧数据每日剂量：', i.daily_dose), 500),
       'ACTIVE', i.sort_order, FALSE, i.created_at, i.updated_at
FROM supplement_items i
JOIN supplement_plans p ON p.id = i.plan_id;

DROP TABLE supplement_items;
DROP TABLE supplement_plans;
