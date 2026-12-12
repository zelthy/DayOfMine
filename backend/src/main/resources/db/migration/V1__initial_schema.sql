CREATE TABLE users (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(64) NOT NULL UNIQUE,
  email VARCHAR(255) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  display_name VARCHAR(100) NOT NULL,
  role VARCHAR(32) NOT NULL DEFAULT 'ADMIN',
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6)
);
CREATE TABLE study_directions (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, name VARCHAR(120) NOT NULL, description TEXT, goal TEXT, color VARCHAR(16), status VARCHAR(24) NOT NULL, sort_order INT NOT NULL DEFAULT 0, archived BOOLEAN NOT NULL DEFAULT FALSE, created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_direction_user FOREIGN KEY(user_id) REFERENCES users(id), INDEX idx_direction_user_status(user_id,status)
);
CREATE TABLE study_plans (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, direction_id BIGINT NOT NULL, title VARCHAR(180) NOT NULL, description TEXT, start_date DATE, target_date DATE, actual_date DATE, status VARCHAR(24) NOT NULL, priority VARCHAR(24) NOT NULL, progress INT NOT NULL DEFAULT 0, tags VARCHAR(500), notes TEXT, created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_plan_user FOREIGN KEY(user_id) REFERENCES users(id), CONSTRAINT fk_plan_direction FOREIGN KEY(direction_id) REFERENCES study_directions(id), INDEX idx_plan_user_status(user_id,status)
);
CREATE TABLE study_chapters (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, plan_id BIGINT NOT NULL, title VARCHAR(180) NOT NULL, description TEXT, sort_order INT NOT NULL DEFAULT 0, progress INT NOT NULL DEFAULT 0, status VARCHAR(24) NOT NULL, created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_chapter_user FOREIGN KEY(user_id) REFERENCES users(id), CONSTRAINT fk_chapter_plan FOREIGN KEY(plan_id) REFERENCES study_plans(id)
);
CREATE TABLE study_tasks (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, direction_id BIGINT, plan_id BIGINT, chapter_id BIGINT, title VARCHAR(200) NOT NULL, description TEXT, status VARCHAR(24) NOT NULL, priority VARCHAR(24) NOT NULL, planned_date DATE, due_date DATE, completed_at TIMESTAMP(6), estimated_minutes INT NOT NULL DEFAULT 0, actual_minutes INT NOT NULL DEFAULT 0, progress INT NOT NULL DEFAULT 0, tags VARCHAR(500), resource_url VARCHAR(1000), notes TEXT, sort_order INT NOT NULL DEFAULT 0, version BIGINT NOT NULL DEFAULT 0, created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_task_user FOREIGN KEY(user_id) REFERENCES users(id), INDEX idx_task_user_status_date(user_id,status,planned_date), INDEX idx_task_due(user_id,due_date)
);
CREATE TABLE study_records (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, task_id BIGINT, started_at TIMESTAMP(6), ended_at TIMESTAMP(6), duration_minutes INT NOT NULL, content TEXT NOT NULL, notes TEXT, gains TEXT, problems TEXT, next_action TEXT, study_date DATE NOT NULL, created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_record_user FOREIGN KEY(user_id) REFERENCES users(id), INDEX idx_record_user_date(user_id,study_date)
);
CREATE TABLE tags (id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, name VARCHAR(80) NOT NULL, color VARCHAR(16), created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL, UNIQUE KEY uk_tag(user_id,name));
CREATE TABLE study_task_tags (task_id BIGINT NOT NULL, tag_id BIGINT NOT NULL, PRIMARY KEY(task_id,tag_id), CONSTRAINT fk_stt_task FOREIGN KEY(task_id) REFERENCES study_tasks(id), CONSTRAINT fk_stt_tag FOREIGN KEY(tag_id) REFERENCES tags(id));
CREATE TABLE companies (id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, name VARCHAR(180) NOT NULL, short_name VARCHAR(80), created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL, INDEX idx_company_user_name(user_id,name));
CREATE TABLE recruitment_types (id BIGINT PRIMARY KEY AUTO_INCREMENT, code VARCHAR(32) NOT NULL UNIQUE, name VARCHAR(64) NOT NULL, sort_order INT NOT NULL);
CREATE TABLE application_statuses (id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NULL, code VARCHAR(32) NOT NULL, name VARCHAR(64) NOT NULL, color VARCHAR(16), sort_order INT NOT NULL, is_default BOOLEAN NOT NULL DEFAULT FALSE, created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL, UNIQUE KEY uk_status_user_code(user_id,code));
CREATE TABLE job_applications (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, company_name VARCHAR(180) NOT NULL, company_short_name VARCHAR(80), position_name VARCHAR(180) NOT NULL, recruitment_type VARCHAR(32) NOT NULL, location VARCHAR(120), salary_range VARCHAR(120), jd_text MEDIUMTEXT, jd_url VARCHAR(1000), channel VARCHAR(120), resume_version VARCHAR(120), applied_date DATE, deadline DATE, status_code VARCHAR(32) NOT NULL, contact_name VARCHAR(120), contact_details VARCHAR(255), next_action TEXT, follow_up_date DATE, priority VARCHAR(24) NOT NULL, notes TEXT, version BIGINT NOT NULL DEFAULT 0, created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_job_user FOREIGN KEY(user_id) REFERENCES users(id), INDEX idx_job_user_status(user_id,status_code), INDEX idx_job_search(user_id,company_name,position_name), INDEX idx_job_followup(user_id,follow_up_date)
);
CREATE TABLE application_status_histories (id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, application_id BIGINT NOT NULL, from_status VARCHAR(32), to_status VARCHAR(32) NOT NULL, changed_at TIMESTAMP(6) NOT NULL, note VARCHAR(500), CONSTRAINT fk_history_job FOREIGN KEY(application_id) REFERENCES job_applications(id), INDEX idx_history_job(application_id,changed_at));
CREATE TABLE interviews (
  id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, application_id BIGINT NOT NULL, round_name VARCHAR(80) NOT NULL, scheduled_at TIMESTAMP(6), format VARCHAR(32) NOT NULL, location_or_link VARCHAR(1000), interviewer VARCHAR(120), questions TEXT, answers TEXT, score INT, retrospective TEXT, result VARCHAR(32), next_action TEXT, follow_up_at TIMESTAMP(6), notes TEXT, created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_interview_job FOREIGN KEY(application_id) REFERENCES job_applications(id), INDEX idx_interview_user_time(user_id,scheduled_at)
);
CREATE TABLE resumes (id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, name VARCHAR(120) NOT NULL, version VARCHAR(80), file_url VARCHAR(1000), created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL);
CREATE TABLE activity_logs (id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, type VARCHAR(64) NOT NULL, entity_type VARCHAR(64), entity_id BIGINT, summary VARCHAR(500) NOT NULL, created_at TIMESTAMP(6) NOT NULL, INDEX idx_activity_user_time(user_id,created_at));
CREATE TABLE ai_analysis_records (id BIGINT PRIMARY KEY AUTO_INCREMENT, user_id BIGINT NOT NULL, request_id VARCHAR(100) NOT NULL, type VARCHAR(40) NOT NULL, status VARCHAR(32) NOT NULL, input_json JSON, output_json JSON, model VARCHAR(120), tokens_used INT, duration_ms BIGINT, error_message VARCHAR(1000), created_at TIMESTAMP(6) NOT NULL, updated_at TIMESTAMP(6) NOT NULL, UNIQUE KEY uk_ai_request(user_id,request_id));
INSERT INTO recruitment_types(code,name,sort_order) VALUES ('DAILY_INTERNSHIP','日常实习',1),('SUMMER_INTERNSHIP','暑期实习',2),('SPRING','春招',3),('AUTUMN','秋招',4),('SOCIAL','社招',5);
INSERT INTO application_statuses(user_id,code,name,color,sort_order,is_default,created_at,updated_at) VALUES
(NULL,'FAVORITE','收藏','#64748b',1,TRUE,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),(NULL,'PREPARING','准备投递','#d97706',2,TRUE,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),(NULL,'APPLIED','已投递','#2563eb',3,TRUE,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),(NULL,'WRITTEN_TEST','笔试','#0891b2',4,TRUE,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),(NULL,'INTERVIEW_1','一面','#475569',5,TRUE,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),(NULL,'INTERVIEW_2','二面','#475569',6,TRUE,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),(NULL,'FINAL_INTERVIEW','终面','#475569',7,TRUE,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),(NULL,'HR_INTERVIEW','HR 面','#d97706',8,TRUE,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),(NULL,'OFFER','Offer','#16a34a',9,TRUE,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),(NULL,'REJECTED','拒绝','#dc2626',10,TRUE,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6)),(NULL,'WITHDRAWN','放弃','#94a3b8',11,TRUE,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6));
