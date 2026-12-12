package com.dayofmine.job;

import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface ApplicationStatusRepository extends JpaRepository<ApplicationStatus,Long> {
    List<ApplicationStatus> findAllByUserIdIsNullOrderBySortOrder();
    List<ApplicationStatus> findAllByUserIdOrderBySortOrder(Long userId);
    long countByUserId(Long userId);
    Optional<ApplicationStatus> findByCodeAndUserId(String code,Long userId);
    Optional<ApplicationStatus> findByCodeAndUserIdIsNull(String code);
}
