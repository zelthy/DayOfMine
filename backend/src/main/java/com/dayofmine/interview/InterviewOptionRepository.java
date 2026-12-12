package com.dayofmine.interview;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InterviewOptionRepository extends JpaRepository<InterviewOption, Long> {
    List<InterviewOption> findAllByUserIdAndEnabledTrueOrderByOptionTypeAscSortOrderAscIdAsc(Long userId);
    List<InterviewOption> findAllByUserIdAndOptionTypeAndEnabledTrueOrderBySortOrderAscIdAsc(Long userId, String optionType);
    Optional<InterviewOption> findByIdAndUserId(Long id, Long userId);
    Optional<InterviewOption> findByUserIdAndOptionTypeAndOptionValueAndEnabledTrue(Long userId, String optionType, String optionValue);
    Optional<InterviewOption> findFirstByUserIdAndOptionTypeAndOptionLabelIgnoreCaseAndEnabledTrue(Long userId, String optionType, String optionLabel);
    boolean existsByUserIdAndOptionTypeAndOptionValue(Long userId, String optionType, String optionValue);
}
