package com.dayofmine.study;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "study_plans")
public class StudyPlan extends BaseEntity {
  @Column(name = "user_id", nullable = false) public Long userId;
  @Column(name = "direction_id", nullable = false) public Long directionId;
  @Column(nullable = false, length = 180) public String title;
  public LocalDate startDate; public LocalDate targetDate; public LocalDate actualDate;
  @Column(nullable = false, length = 24) public String status = "NOT_STARTED";
  @Column(nullable = false, length = 24) public String priority = "MEDIUM";
  @Column(nullable = false) public int progress;
  @Column(name = "sort_order", nullable = false) public int sortOrder;
  @Column(columnDefinition = "TEXT") public String resources;
  @Column(columnDefinition = "TEXT") public String notes;
}