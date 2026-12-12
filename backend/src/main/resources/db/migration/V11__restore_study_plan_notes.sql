SET @study_plan_notes_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'study_plans'
    AND column_name = 'notes'
);

SET @study_plan_notes_sql = IF(
  @study_plan_notes_exists = 0,
  'ALTER TABLE study_plans ADD COLUMN notes TEXT',
  'SELECT 1'
);

PREPARE study_plan_notes_statement FROM @study_plan_notes_sql;
EXECUTE study_plan_notes_statement;
DEALLOCATE PREPARE study_plan_notes_statement;
