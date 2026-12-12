package com.dayofmine.study;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudyDirectionRepository extends JpaRepository<StudyDirection, Long> {
  List<StudyDirection> findAllByUserIdOrderBySortOrderAsc(Long userId);
  List<StudyDirection> findAllByRoadmapIdAndUserIdOrderBySortOrderAscIdAsc(Long roadmapId, Long userId);
  List<StudyDirection> findAllByRoadmapIdAndUserId(Long roadmapId, Long userId);
  Optional<StudyDirection> findByIdAndUserId(Long id, Long userId);
}
