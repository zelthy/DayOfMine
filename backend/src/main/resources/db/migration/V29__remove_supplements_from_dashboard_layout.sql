UPDATE dashboard_layout_preferences
SET top_level_card_order = TRIM(BOTH ',' FROM REPLACE(CONCAT(',', top_level_card_order, ','), ',supplements,', ','))
WHERE top_level_card_order LIKE '%supplements%';
