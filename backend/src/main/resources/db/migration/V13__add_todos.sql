CREATE TABLE todos (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL,
  due_date DATE,
  due_time TIME,
  repeat_rule VARCHAR(16) NOT NULL DEFAULT 'NONE',
  completed_on DATE,
  created_at TIMESTAMP(6) NOT NULL,
  updated_at TIMESTAMP(6) NOT NULL,
  CONSTRAINT fk_todo_user FOREIGN KEY(user_id) REFERENCES users(id),
  INDEX idx_todo_user_date(user_id, due_date),
  INDEX idx_todo_user_completed(user_id, completed_on)
);
