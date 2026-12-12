package com.dayofmine.dashboard;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "dashboard_layout_preferences", uniqueConstraints = @UniqueConstraint(name = "uk_dashboard_layout_user", columnNames = "user_id"))
public class DashboardLayoutPreference extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    public Long userId;

    @Column(name = "learning_order", nullable = false, length = 2000)
    public String learningOrder = "";

    @Column(name = "todo_section_order", nullable = false, length = 64)
    public String todoSectionOrder = "TODAY,UPCOMING,PENDING";

    @Column(name = "top_level_card_order", nullable = false, length = 256)
    public String topLevelCardOrder = "stats-learning,stats-applications,stats-interview,learning,todo,supplements";
}
