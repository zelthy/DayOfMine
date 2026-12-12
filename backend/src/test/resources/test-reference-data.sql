-- H2 tests disable Flyway. Seed the reference states supplied by production
-- migrations V1, V2, V6, V12 and V21 so API tests exercise the same status validation.
INSERT INTO application_statuses
  (user_id, code, name, color, board_stage, sort_order, is_default, enabled, created_at, updated_at)
VALUES
  (NULL, 'FAVORITE', '待关注', '#64748b', 'waiting', 1, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'WAITING', '待投递', '#d97706', 'waiting', 2, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'APPLIED', '已投递', '#2563eb', 'submitted', 3, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'WRITTEN_TEST', '笔试', '#0891b2', 'submitted', 4, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'INTERVIEW_1', '一面', '#475569', 'interviewing', 5, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'INTERVIEW_2', '二面', '#475569', 'interviewing', 6, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'FINAL_INTERVIEW', '终面', '#475569', 'interviewing', 7, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'HR_INTERVIEW', 'HR 面', '#d97706', 'interviewing', 8, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'OFFER', 'Offer', '#16a34a', 'hired', 9, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'REJECTED', '拒绝', '#dc2626', 'submitted', 10, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'WITHDRAWN', '放弃', '#94a3b8', 'submitted', 11, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'INTERVIEWING', '面试中', '#52525b', 'interviewing', 5, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
  (NULL, 'ENDED', '已结束', '#71717a', 'submitted', 12, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
