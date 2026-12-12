package com.dayofmine.supplement;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupplementRepository extends JpaRepository<Supplement, Long> {
    List<Supplement> findByUserIdAndDeletedFalseOrderBySortOrderAscIdAsc(Long userId);
    Optional<Supplement> findByIdAndUserIdAndDeletedFalse(Long id, Long userId);
}
