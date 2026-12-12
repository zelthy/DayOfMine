ALTER TABLE application_statuses ADD COLUMN board_stage VARCHAR(32) NOT NULL DEFAULT 'submitted';
UPDATE application_statuses SET board_stage = CASE
  WHEN code IN ('FAVORITE', 'PREPARING') THEN 'waiting'
  WHEN code = 'OFFER' THEN 'hired'
  WHEN code IN ('INTERVIEW_1', 'INTERVIEW_2', 'FINAL_INTERVIEW', 'HR_INTERVIEW') THEN 'interviewing'
  ELSE 'submitted'
END;

ALTER TABLE job_applications ADD COLUMN board_stage VARCHAR(32) NOT NULL DEFAULT 'submitted';
UPDATE job_applications SET board_stage = CASE
  WHEN status_code IN ('FAVORITE', 'PREPARING') THEN 'waiting'
  WHEN status_code = 'OFFER' THEN 'hired'
  WHEN status_code IN ('INTERVIEW_1', 'INTERVIEW_2', 'FINAL_INTERVIEW', 'HR_INTERVIEW') THEN 'interviewing'
  ELSE 'submitted'
END;
