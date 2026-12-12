-- Finalize the long-term supplement-plan schema without losing user data.
ALTER TABLE supplements
    DROP COLUMN form,
    DROP COLUMN time_of_day,
    DROP COLUMN time_text,
    MODIFY COLUMN daily_amount DECIMAL(12,4) NOT NULL;

ALTER TABLE supplement_ingredients
    CHANGE COLUMN conversion_factor_to_mg iu_conversion_factor DECIMAL(20,12) NULL,
    ADD COLUMN iu_conversion_unit VARCHAR(20) NULL AFTER iu_conversion_factor;

UPDATE supplement_ingredients
SET iu_conversion_unit = 'mg'
WHERE LOWER(unit) IN ('iu', '国际单位')
  AND iu_conversion_factor IS NOT NULL;

UPDATE supplement_ingredients
SET iu_conversion_factor = NULL,
    iu_conversion_unit = NULL
WHERE LOWER(unit) NOT IN ('iu', '国际单位');

-- Recover the structured daily dose that V28 temporarily placed in remark.
UPDATE supplements
SET daily_amount = CAST(SUBSTRING_INDEX(SUBSTRING_INDEX(remark, '每日', -1), '粒', 1) AS DECIMAL(12,4)),
    unit = '粒',
    remark = NULL
WHERE daily_amount = 1
  AND unit = '份'
  AND remark REGEXP '^旧数据每日剂量：每日[0-9]+([.][0-9]+)?粒$';

UPDATE supplements
SET description = NULL
WHERE description LIKE '来自旧补剂计划：%';

-- The migrated D3 row had the old daily-dose token as ingredient name.
UPDATE supplement_ingredients i
JOIN supplements s ON s.id = i.supplement_id
SET i.display_name = s.name,
    i.ingredient_key = LOWER(REPLACE(s.name, ' ', ''))
WHERE i.display_name = '12'
  AND s.name LIKE '%D3%';
