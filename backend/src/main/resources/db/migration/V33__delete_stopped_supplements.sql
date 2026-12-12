-- Permanently remove legacy supplements with the retired STOPPED status.
DELETE FROM supplements WHERE status = 'STOPPED';
