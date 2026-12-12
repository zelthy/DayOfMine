package com.dayofmine.supplement;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "supplement_nutrient_orders")
public class SupplementNutrientOrder extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    public Long userId;

    @Column(name = "nutrient_key", nullable = false, length = 180)
    public String nutrientKey;

    @Column(name = "sort_order", nullable = false)
    public Integer sortOrder = 0;
}
