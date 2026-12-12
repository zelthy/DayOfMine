ALTER TABLE study_plans ADD COLUMN sort_order INT NOT NULL DEFAULT 0;
ALTER TABLE study_plans ADD COLUMN resources TEXT;

UPDATE study_plans p
JOIN (
  SELECT id, sort_order
  FROM (
    SELECT id,
           ROW_NUMBER() OVER (PARTITION BY direction_id ORDER BY created_at ASC, id ASC) - 1 AS sort_order
    FROM study_plans
  ) ranked
) ordered ON ordered.id = p.id
SET p.sort_order = ordered.sort_order;
