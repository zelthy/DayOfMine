package com.dayofmine.study;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudyRoadmapRepository extends JpaRepository<StudyRoadmap, Long> {
  List<StudyRoadmap> findAllByUserIdOrderBySortOrderAscIdAsc(Long userId);
  Optional<StudyRoadmap> findByIdAndUserId(Long id, Long userId);
}
