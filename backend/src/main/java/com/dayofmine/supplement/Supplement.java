package com.dayofmine.supplement;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "supplements")
public class Supplement extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    public Long userId;

    @Column(nullable = false, length = 120)
    public String name;

    @Column(name = "daily_amount", nullable = false, precision = 12, scale = 4)
    public BigDecimal dailyAmount;

    @Column(nullable = false, length = 20)
    public String unit;

    @Column(length = 500)
    public String description;

    @Column(length = 500)
    public String remark;

    @Column(nullable = false, length = 20)
    public String status = "ACTIVE";

    @Column(name = "sort_order", nullable = false)
    public Integer sortOrder = 0;

    @Column(nullable = false)
    public boolean deleted = false;
}
