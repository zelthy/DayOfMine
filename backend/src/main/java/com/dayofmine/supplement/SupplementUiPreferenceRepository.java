package com.dayofmine.supplement;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupplementUiPreferenceRepository extends JpaRepository<SupplementUiPreference, Long> {
    Optional<SupplementUiPreference> findByUserIdAndSupplementId(Long userId, Long supplementId);

    List<SupplementUiPreference> findByUserIdAndSupplementIdIn(Long userId, Collection<Long> supplementIds);

    void deleteByUserIdAndSupplementId(Long userId, Long supplementId);
}
