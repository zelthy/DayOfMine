package com.dayofmine.dashboard;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DashboardLayoutPreferenceRepository extends JpaRepository<DashboardLayoutPreference, Long> {
    Optional<DashboardLayoutPreference> findByUserId(Long userId);
}
