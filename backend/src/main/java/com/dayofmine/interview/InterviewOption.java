package com.dayofmine.interview;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "interview_options")
public class InterviewOption extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    public Long userId;

    @Column(name = "option_type", nullable = false, length = 32)
    public String optionType;

    @Column(name = "option_value", nullable = false, length = 64)
    public String optionValue;

    @Column(name = "option_label", nullable = false, length = 64)
    public String optionLabel;

    @Column(name = "system_option", nullable = false)
    public boolean systemOption;

    @Column(nullable = false)
    public boolean enabled = true;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder;
}
