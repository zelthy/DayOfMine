package com.dayofmine.interview;

import com.dayofmine.auth.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.NoSuchElementException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class InterviewReviewController {
    private final InterviewRepository interviews;
    private final InterviewReviewRepository reviews;

    public InterviewReviewController(InterviewRepository interviews, InterviewReviewRepository reviews) {
        this.interviews = interviews;
        this.reviews = reviews;
    }

    public record Input(@Min(0) @Max(10) Integer score, String strengths, String improvements, String nextAction) {}

    @GetMapping("/interviews/{interviewId}/review")
    public ResponseEntity<InterviewReview> get(@PathVariable Long interviewId, Authentication auth) {
        Long userId = CurrentUser.id(auth);
        requireRound(interviewId, userId);
        return reviews.findByInterviewIdAndUserId(interviewId, userId).map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping("/interviews/{interviewId}/review")
    @Transactional
    public InterviewReview save(@PathVariable Long interviewId, @Valid @RequestBody Input input, Authentication auth) {
        Long userId = CurrentUser.id(auth);
        requireRound(interviewId, userId);
        InterviewReview review = reviews.findByInterviewIdAndUserId(interviewId, userId).orElseGet(InterviewReview::new);
        review.userId = userId;
        review.interviewId = interviewId;
        review.score = input.score();
        review.strengths = clean(input.strengths());
        review.improvements = clean(input.improvements());
        review.nextAction = clean(input.nextAction());
        return reviews.save(review);
    }

    @DeleteMapping("/interviews/{interviewId}/review")
    @Transactional
    public void delete(@PathVariable Long interviewId, Authentication auth) {
        Long userId = CurrentUser.id(auth);
        requireRound(interviewId, userId);
        reviews.deleteByInterviewIdAndUserId(interviewId, userId);
    }

    private void requireRound(Long interviewId, Long userId) {
        interviews.findByIdAndUserId(interviewId, userId)
            .orElseThrow(() -> new NoSuchElementException("面试记录不存在"));
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}