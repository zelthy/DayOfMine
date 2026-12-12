package com.dayofmine.supplement;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupplementIngredientRepository extends JpaRepository<SupplementIngredient, Long> {
    List<SupplementIngredient> findBySupplementIdOrderBySortOrderAscIdAsc(Long supplementId);
    void deleteAllBySupplementId(Long supplementId);
}
