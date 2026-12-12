ALTER TABLE interviews
    ADD COLUMN round_stage_code VARCHAR(64) NULL AFTER round_number,
    ADD COLUMN interview_type_code VARCHAR(64) NULL AFTER interview_type,
    ADD COLUMN format_code VARCHAR(64) NULL AFTER format;

UPDATE interviews SET round_stage_code = CASE round_name
    WHEN '待关注' THEN 'FAVORITE'
    WHEN '待投递' THEN 'WAITING'
    WHEN '已投递' THEN 'APPLIED'
    WHEN '笔试' THEN 'WRITTEN_TEST'
    WHEN '一面' THEN 'INTERVIEW_1'
    WHEN '二面' THEN 'INTERVIEW_2'
    WHEN '终面' THEN 'FINAL_INTERVIEW'
    WHEN '面试中' THEN 'INTERVIEWING'
    WHEN '已录取' THEN 'OFFER'
    WHEN '拒绝' THEN 'REJECTED'
    WHEN '已放弃' THEN 'WITHDRAWN'
    ELSE NULL END
WHERE round_stage_code IS NULL;

UPDATE interviews SET interview_type_code = CASE interview_type
    WHEN '技术面' THEN 'TECHNICAL'
    WHEN 'HR 面' THEN 'HR'
    WHEN '业务面' THEN 'BUSINESS'
    WHEN '主管面' THEN 'MANAGER'
    WHEN '综合面' THEN 'COMPREHENSIVE'
    WHEN '电话面' THEN 'PHONE'
    WHEN '其他' THEN 'OTHER'
    ELSE NULL END
WHERE interview_type_code IS NULL;

UPDATE interviews SET format_code = CASE format
    WHEN '视频面试' THEN 'VIDEO'
    WHEN '现场面试' THEN 'ONSITE'
    WHEN '电话面试' THEN 'PHONE'
    ELSE NULL END
WHERE format_code IS NULL;

CREATE TABLE interview_options (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    user_id BIGINT NOT NULL,
    option_type VARCHAR(32) NOT NULL,
    option_value VARCHAR(64) NOT NULL,
    option_label VARCHAR(64) NOT NULL,
    system_option BIT(1) NOT NULL DEFAULT b'0',
    enabled BIT(1) NOT NULL DEFAULT b'1',
    sort_order INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_interview_option_user_type_value (user_id, option_type, option_value),
    KEY idx_interview_option_user_type_enabled_sort (user_id, option_type, enabled, sort_order)
);
