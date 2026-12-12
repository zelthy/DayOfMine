ALTER TABLE todos
  ADD COLUMN repeat_interval INT NOT NULL DEFAULT 1,
  ADD COLUMN repeat_unit VARCHAR(8) NOT NULL DEFAULT 'NONE';

UPDATE todos
SET repeat_interval = 1,
    repeat_unit = CASE repeat_rule
      WHEN 'DAILY' THEN 'DAY'
      WHEN 'WEEKLY' THEN 'WEEK'
      WHEN 'MONTHLY' THEN 'MONTH'
      ELSE 'NONE'
    END;
