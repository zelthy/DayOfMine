ALTER TABLE notes ADD COLUMN sort_order INT NOT NULL DEFAULT 0;

UPDATE notes n
JOIN (
    SELECT id, ROW_NUMBER() OVER (PARTITION BY user_id ORDER BY pinned DESC, updated_at DESC, id DESC) - 1 AS new_sort_order
    FROM notes
) ordered ON ordered.id = n.id
SET n.sort_order = ordered.new_sort_order;

CREATE INDEX idx_notes_user_sort ON notes(user_id, sort_order);
