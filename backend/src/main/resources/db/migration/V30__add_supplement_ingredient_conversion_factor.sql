ALTER TABLE supplement_ingredients ADD COLUMN conversion_factor_to_mg DECIMAL(18,9) NULL;

UPDATE supplement_ingredients
SET conversion_factor_to_mg = CASE
    WHEN LOWER(unit) IN ('iu', '国际单位') THEN NULL
    ELSE 1
END
WHERE conversion_factor_to_mg IS NULL;
