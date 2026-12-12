-- Unify the built-in status code with the user-facing "待投递" wording.
UPDATE application_statuses
SET code = 'WAITING', name = '待投递'
WHERE code = 'PREPARING';

UPDATE job_applications
SET status_code = 'WAITING'
WHERE status_code = 'PREPARING';

UPDATE application_status_histories
SET from_status = 'WAITING'
WHERE from_status = 'PREPARING';

UPDATE application_status_histories
SET to_status = 'WAITING'
WHERE to_status = 'PREPARING';
