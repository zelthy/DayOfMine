package com.dayofmine.interview;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InterviewReviewRepository extends JpaRepository<InterviewReview, Long> {
    Optional<InterviewReview> findByInterviewIdAndUserId(Long interviewId, Long userId);
    void deleteByInterviewIdAndUserId(Long interviewId, Long userId);
}