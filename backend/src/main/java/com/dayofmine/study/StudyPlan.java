package com.dayofmine.study;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.*;
import java.time.LocalDate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Entity
@Table(name = "study_plans")
public class StudyPlan extends BaseEntity {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Column(name = "user_id", nullable = false) public Long userId;
  @Column(name = "direction_id", nullable = false) public Long directionId;
  @Column(nullable = false, length = 180) public String title;
  public LocalDate startDate; public LocalDate targetDate; public LocalDate actualDate;
  @Column(nullable = false, length = 24) public String status = "NOT_STARTED";
  @Column(nullable = false, length = 24) public String priority = "MEDIUM";
  @Column(nullable = false) public int progress;
  @Column(name = "sort_order", nullable = false) public int sortOrder;
  @Column(columnDefinition = "TEXT") private String resources;
  @Column(columnDefinition = "TEXT") public String notes;

  public String getResources() {
    return referenceLinks(resources);
  }

  void setResources(String value) {
    resources = referenceLinks(value);
  }

  private static String referenceLinks(String value) {
    if (value == null || !value.stripLeading().startsWith("[")) return value;

    JsonNode links;
    try {
      links = JSON.readTree(value);
    } catch (JacksonException ignored) {
      // The UI also accepts legacy plain-text links.
      return value;
    }

    boolean changed = false;
    for (JsonNode item : links) {
      if (item instanceof ObjectNode link) {
        int size = link.size();
        link.retain("label", "title", "url");
        changed |= link.size() != size;
      }
    }
    return changed ? JSON.writeValueAsString(links) : value;
  }
}