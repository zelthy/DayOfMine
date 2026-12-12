ALTER TABLE dashboard_layout_preferences
    ADD COLUMN top_level_card_order VARCHAR(256) NOT NULL
        DEFAULT 'stats-learning,stats-applications,stats-interview,learning,todo,supplements';
