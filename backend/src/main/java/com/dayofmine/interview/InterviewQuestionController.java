package com.dayofmine.interview;

import com.dayofmine.auth.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class InterviewQuestionController {
    private final InterviewRepository interviews;
    private final InterviewQuestionRepository questions;

    public InterviewQuestionController(InterviewRepository interviews, InterviewQuestionRepository questions) {
        this.interviews = interviews;
        this.questions = questions;
    }

    public record Input(@NotBlank String category, @NotBlank String questionText, String answerStatus, String answerNote) {}

    @GetMapping("/interviews/{interviewId}/questions")
    public List<InterviewQuestion> list(@PathVariable Long interviewId, Authentication auth) {
        Long userId = CurrentUser.id(auth);
        requireRound(interviewId, userId);
        return questions.findAllByInterviewIdAndUserIdOrderByCreatedAtAsc(interviewId, userId);
    }

    @PostMapping("/interviews/{interviewId}/questions")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public InterviewQuestion create(@PathVariable Long interviewId, @Valid @RequestBody Input input, Authentication auth) {
        Long userId = CurrentUser.id(auth);
        requireRound(interviewId, userId);
        InterviewQuestion item = new InterviewQuestion();
        item.userId = userId;
        item.interviewId = interviewId;
        apply(item, input);
        return questions.save(item);
    }

    @PutMapping("/interviews/{interviewId}/questions/{id}")
    @Transactional
    public InterviewQuestion update(@PathVariable Long interviewId, @PathVariable Long id, @Valid @RequestBody Input input, Authentication auth) {
        Long userId = CurrentUser.id(auth);
        requireRound(interviewId, userId);
        InterviewQuestion item = questions.findByIdAndInterviewIdAndUserId(id, interviewId, userId)
            .orElseThrow(() -> new NoSuchElementException("面试题不存在"));
        apply(item, input);
        return questions.save(item);
    }

    @DeleteMapping("/interviews/{interviewId}/questions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable Long interviewId, @PathVariable Long id, Authentication auth) {
        Long userId = CurrentUser.id(auth);
        requireRound(interviewId, userId);
        InterviewQuestion item = questions.findByIdAndInterviewIdAndUserId(id, interviewId, userId)
            .orElseThrow(() -> new NoSuchElementException("面试题不存在"));
        questions.delete(item);
    }

    private void requireRound(Long interviewId, Long userId) {
        interviews.findByIdAndUserId(interviewId, userId)
            .orElseThrow(() -> new NoSuchElementException("面试记录不存在"));
    }

    private void apply(InterviewQuestion item, Input input) {
        item.category = input.category().trim();
        item.questionText = input.questionText().trim();
        item.answerStatus = input.answerStatus() == null || input.answerStatus().isBlank() ? "TODO" : input.answerStatus().trim();
        item.answerNote = input.answerNote() == null ? null : input.answerNote().trim();
    }
}