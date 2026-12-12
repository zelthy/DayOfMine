ALTER TABLE interviews ADD COLUMN interview_type VARCHAR(64);
ALTER TABLE interviews ADD COLUMN duration_minutes INT;

CREATE TABLE IF NOT EXISTS interview_questions (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL,
  interview_id BIGINT NOT NULL,
  category VARCHAR(64) NOT NULL,
  question_text TEXT NOT NULL,
  answer_status VARCHAR(24) NOT NULL DEFAULT 'TODO',
  answer_note TEXT,
  CONSTRAINT fk_interview_questions_round FOREIGN KEY (interview_id) REFERENCES interviews(id) ON DELETE CASCADE,
  INDEX idx_interview_questions_round (user_id, interview_id, created_at)
);

CREATE TABLE IF NOT EXISTS interview_reviews (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  user_id BIGINT NOT NULL,
  interview_id BIGINT NOT NULL,
  score INT,
  strengths TEXT,
  improvements TEXT,
  next_action TEXT,
  CONSTRAINT uq_interview_reviews_round UNIQUE (user_id, interview_id),
  CONSTRAINT fk_interview_reviews_round FOREIGN KEY (interview_id) REFERENCES interviews(id) ON DELETE CASCADE
);