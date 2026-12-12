package com.dayofmine.supplement;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "user_supplement_ui_preferences", uniqueConstraints = @UniqueConstraint(
        name = "uk_user_supplement_ui_preference",
        columnNames = {"user_id", "supplement_id"}))
public class SupplementUiPreference extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    public Long userId;

    @Column(name = "supplement_id", nullable = false)
    public Long supplementId;

    @Column(name = "ingredients_expanded", nullable = false)
    public boolean ingredientsExpanded = false;
}
