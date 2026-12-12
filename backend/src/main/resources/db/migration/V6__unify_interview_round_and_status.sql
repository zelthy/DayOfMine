ALTER TABLE interviews ADD COLUMN round_number INT NULL AFTER application_id;
ALTER TABLE interviews ADD COLUMN interview_status VARCHAR(24) NOT NULL DEFAULT 'WAITING' AFTER round_name;

UPDATE interviews
SET round_number = CASE
  WHEN LOWER(round_name) LIKE '%三面%' OR LOWER(round_name) LIKE '%third%' THEN 3
  WHEN LOWER(round_name) LIKE '%二面%' OR LOWER(round_name) LIKE '%second%' THEN 2
  WHEN LOWER(round_name) LIKE '%hr%' THEN 99
  ELSE 1
END
WHERE round_number IS NULL;

ALTER TABLE interviews MODIFY COLUMN round_number INT NOT NULL;

INSERT INTO application_statuses(user_id, code, name, color, sort_order, is_default, created_at, updated_at)
SELECT NULL, 'INTERVIEWING', '面试中', '#52525b', 5, TRUE, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)
WHERE NOT EXISTS (SELECT 1 FROM application_statuses WHERE user_id IS NULL AND code = 'INTERVIEWING');

INSERT INTO application_statuses(user_id, code, name, color, sort_order, is_default, created_at, updated_at)
SELECT NULL, 'ENDED', '已结束', '#71717a', 12, TRUE, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)
WHERE NOT EXISTS (SELECT 1 FROM application_statuses WHERE user_id IS NULL AND code = 'ENDED');

UPDATE application_statuses SET board_stage = 'interviewing' WHERE code = 'INTERVIEWING';
UPDATE application_statuses SET board_stage = 'submitted' WHERE code = 'ENDED';
