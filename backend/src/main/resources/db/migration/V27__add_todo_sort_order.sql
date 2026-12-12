ALTER TABLE todos ADD COLUMN sort_order INT NOT NULL DEFAULT 0;

UPDATE todos t
JOIN (
    SELECT id, ROW_NUMBER() OVER (PARTITION BY user_id ORDER BY created_at ASC, id ASC) - 1 AS new_sort_order
    FROM todos
) ordered ON ordered.id = t.id
SET t.sort_order = ordered.new_sort_order;

CREATE INDEX idx_todo_user_sort ON todos(user_id, sort_order);
