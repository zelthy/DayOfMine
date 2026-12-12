package com.dayofmine.supplement;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "supplement_ingredients")
public class SupplementIngredient extends BaseEntity {
    @Column(name = "supplement_id", nullable = false)
    public Long supplementId;

    @Column(name = "ingredient_key", nullable = false, length = 120)
    public String ingredientKey;

    @Column(name = "display_name", nullable = false, length = 120)
    public String displayName;

    @Column(name = "amount_per_unit", nullable = false, precision = 18, scale = 8)
    public BigDecimal amountPerUnit;

    @Column(nullable = false, length = 20)
    public String unit;

    @Column(name = "iu_conversion_factor", precision = 20, scale = 12)
    public BigDecimal iuConversionFactor;

    @Column(name = "iu_conversion_unit", length = 20)
    public String iuConversionUnit;

    @Column(name = "sort_order", nullable = false)
    public Integer sortOrder = 0;
}
