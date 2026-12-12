package com.dayofmine.study;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name = "study_roadmaps")
public class StudyRoadmap extends BaseEntity {
  @Column(name = "user_id", nullable = false) public Long userId;
  @Column(nullable = false, length = 120) public String name;
  @Column(name = "sort_order", nullable = false) public int sortOrder;
  @Column(columnDefinition = "TEXT") public String goal;
  @Column(name = "quick_links_json", columnDefinition = "TEXT") public String quickLinksJson;
}
