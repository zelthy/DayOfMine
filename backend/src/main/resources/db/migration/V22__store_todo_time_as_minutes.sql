ALTER TABLE todos ADD COLUMN due_time_minute SMALLINT NULL;
UPDATE todos SET due_time_minute = HOUR(due_time) * 60 + MINUTE(due_time) WHERE due_time IS NOT NULL;
ALTER TABLE todos DROP COLUMN due_time;
ALTER TABLE todos CHANGE COLUMN due_time_minute due_time SMALLINT NULL;
