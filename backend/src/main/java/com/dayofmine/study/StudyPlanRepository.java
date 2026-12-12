package com.dayofmine.study;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface StudyPlanRepository extends JpaRepository<StudyPlan, Long> {
  List<StudyPlan> findAllByUserIdOrderBySortOrderAscCreatedAtAscIdAsc(Long userId);
  List<StudyPlan> findAllByDirectionIdAndUserIdOrderBySortOrderAscCreatedAtAscIdAsc(Long directionId, Long userId);
  List<StudyPlan> findAllByDirectionIdAndUserId(Long directionId, Long userId);
  Optional<StudyPlan> findByIdAndUserId(Long id, Long userId);
}