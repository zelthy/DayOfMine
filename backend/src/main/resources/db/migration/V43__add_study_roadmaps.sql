CREATE TABLE study_roadmaps (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    name VARCHAR(120) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_study_roadmap_user FOREIGN KEY (user_id) REFERENCES users(id),
    INDEX idx_study_roadmaps_user_sort (user_id, sort_order)
);

ALTER TABLE study_directions ADD COLUMN roadmap_id BIGINT NULL;
ALTER TABLE study_directions ADD COLUMN stage_code VARCHAR(32) NOT NULL DEFAULT '';
ALTER TABLE study_directions ADD COLUMN acceptance_json TEXT NULL;

ALTER TABLE study_directions
    ADD CONSTRAINT fk_study_direction_roadmap FOREIGN KEY (roadmap_id) REFERENCES study_roadmaps(id);

CREATE INDEX idx_study_directions_roadmap ON study_directions(user_id, roadmap_id, sort_order);

INSERT INTO study_roadmaps (user_id, name, sort_order, created_at, updated_at)
SELECT DISTINCT d.user_id, 'Agent开发', 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM study_directions d;

UPDATE study_directions d
JOIN (
    SELECT user_id, MIN(id) AS roadmap_id
    FROM study_roadmaps
    GROUP BY user_id
) r ON r.user_id = d.user_id
SET d.roadmap_id = r.roadmap_id
WHERE d.roadmap_id IS NULL;

UPDATE study_directions d
JOIN (
    SELECT id, ROW_NUMBER() OVER (PARTITION BY user_id ORDER BY sort_order ASC, id ASC) AS seq
    FROM study_directions
) ordered ON ordered.id = d.id
SET d.stage_code = CONCAT('STAGE ', ordered.seq)
WHERE d.stage_code = '';
