package com.dayofmine.interview;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InterviewQuestionRepository extends JpaRepository<InterviewQuestion, Long> {
    List<InterviewQuestion> findAllByInterviewIdAndUserIdOrderByCreatedAtAsc(Long interviewId, Long userId);
    Optional<InterviewQuestion> findByIdAndInterviewIdAndUserId(Long id, Long interviewId, Long userId);
}