package com.dayofmine.study;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "study_directions")
public class StudyDirection extends BaseEntity {
  @Column(name = "user_id", nullable = false) public Long userId;
  @Column(name = "roadmap_id") public Long roadmapId;
  @Column(name = "stage_code", nullable = false, length = 32) public String stageCode = "";
  @Column(nullable = false, length = 120) public String name;
  @Column(columnDefinition = "TEXT") public String goal;
  @Column(length = 16) public String color = "#2563eb";
  @Column(nullable = false, length = 24) public String status = "ACTIVE";
  @Column(name = "sort_order", nullable = false) public int sortOrder;
  @Column(nullable = false) public boolean archived;
}
