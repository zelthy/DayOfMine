package com.dayofmine.supplement;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupplementNutrientOrderRepository extends JpaRepository<SupplementNutrientOrder, Long> {
    List<SupplementNutrientOrder> findByUserIdOrderBySortOrderAscIdAsc(Long userId);
}
