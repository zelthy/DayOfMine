package com.dayofmine.interview;

import com.dayofmine.activity.ActivityService;
import com.dayofmine.auth.CurrentUser;
import com.dayofmine.job.ApplicationStatus;
import com.dayofmine.job.ApplicationStatusRepository;
import com.dayofmine.job.JobApplicationRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class InterviewController {
    private final InterviewRepository repo;
    private final JobApplicationRepository jobs;
    private final ApplicationStatusRepository statuses;
    private final InterviewOptionRepository options;
    private final ActivityService activity;

    public InterviewController(InterviewRepository repo, JobApplicationRepository jobs,
                               ApplicationStatusRepository statuses, InterviewOptionRepository options,
                               ActivityService activity) {
        this.repo = repo;
        this.jobs = jobs;
        this.statuses = statuses;
        this.options = options;
        this.activity = activity;
    }

    public record Input(@NotNull Long applicationId, Integer roundNumber,
                        String roundStageCode, String roundName,
                        String interviewStatus, Instant scheduledAt,
                        String formatCode, String format, String locationOrLink,
                        String interviewer, String questions, String answers,
                        @Min(1) @Max(10) Integer score, String retrospective,
                        String result, String nextAction, Instant followUpAt,
                        String notes, String interviewTypeCode, String interviewType,
                        @Min(1) @Max(600) Integer durationMinutes) {}

    @GetMapping("/interviews")
    public List<Interview> list(@RequestParam(required = false) Long applicationId, Authentication authentication) {
        Long userId = CurrentUser.id(authentication);
        if (applicationId == null) return repo.findAllByUserIdOrderByScheduledAtDesc(userId);
        jobs.findByIdAndUserId(applicationId, userId)
                .orElseThrow(() -> new NoSuchElementException("求职申请不存在"));
        return repo.findAllByApplicationIdAndUserIdOrderByRoundNumberAscIdAsc(applicationId, userId);
    }

    @PostMapping("/interviews")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Interview create(@Valid @RequestBody Input b, Authentication authentication) {
        Long userId = CurrentUser.id(authentication);
        jobs.findByIdAndUserId(b.applicationId(), userId)
                .orElseThrow(() -> new NoSuchElementException("求职申请不存在"));
        Interview interview = new Interview();
        interview.userId = userId;
        interview.applicationId = b.applicationId();
        interview.roundNumber = nextRound(userId, b.applicationId(), b.roundNumber());
        apply(interview, b, userId);
        interview = repo.save(interview);
        activity.add(userId, "INTERVIEW_CREATED", "INTERVIEW", interview.id,
                "新增面试：" + interview.roundName);

        return interview;
    }

    @PutMapping("/interviews/{id}")
    @Transactional
    public Interview update(@PathVariable Long id, @Valid @RequestBody Input b, Authentication authentication) {
        Long userId = CurrentUser.id(authentication);
        Interview interview = repo.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NoSuchElementException("面试记录不存在"));
        jobs.findByIdAndUserId(b.applicationId(), userId)
                .orElseThrow(() -> new NoSuchElementException("求职申请不存在"));
        interview.roundNumber = b.roundNumber() == null ? interview.roundNumber : b.roundNumber();
        apply(interview, b, userId);
        interview = repo.save(interview);

        return interview;
    }

    @DeleteMapping("/interviews/{id}")
    @Transactional
    public void delete(@PathVariable Long id, Authentication authentication) {
        Interview interview = repo.findByIdAndUserId(id, CurrentUser.id(authentication))
                .orElseThrow(() -> new NoSuchElementException("面试记录不存在"));
        repo.delete(interview);
    }

    private void apply(Interview interview, Input b, Long userId) {
        interview.applicationId = b.applicationId();
        applyRoundStage(interview, b, userId);
        interview.interviewStatus = normalizeInterviewStatus(b.interviewStatus(), b.scheduledAt());
        interview.scheduledAt = b.scheduledAt();

        InterviewOption format = resolveOption(userId, InterviewOptionController.TYPE_FORMAT,
                b.formatCode(), b.format(), "面试形式");
        interview.formatCode = format.optionValue;
        interview.format = format.optionLabel;

        InterviewOption interviewType = resolveOption(userId, InterviewOptionController.TYPE_INTERVIEW,
                b.interviewTypeCode(), b.interviewType(), "面试类型");
        interview.interviewTypeCode = interviewType.optionValue;
        interview.interviewType = interviewType.optionLabel;

        interview.locationOrLink = b.locationOrLink();
        interview.interviewer = b.interviewer();
        interview.questions = b.questions();
        interview.answers = b.answers();
        interview.score = b.score();
        interview.retrospective = b.retrospective();
        interview.result = b.result();
        interview.nextAction = b.nextAction();
        interview.followUpAt = b.followUpAt();
        interview.notes = b.notes();
        interview.durationMinutes = b.durationMinutes();
    }

    private void applyRoundStage(Interview interview, Input b, Long userId) {
        String code = b.roundStageCode() == null ? null : b.roundStageCode().trim();
        if (code != null && code.isEmpty()) code = null;
        // Preserve historical progress and its display snapshot when unchanged.
        if (interview.id != null && java.util.Objects.equals(code, interview.roundStageCode)
                && (code != null || java.util.Objects.equals(b.roundName(), interview.roundName))) return;
        if (code == null) throw new IllegalArgumentException("请选择本次进度");
        ApplicationStatus stage = statuses.findByCodeAndUserId(code, userId)
                .orElseThrow(() -> new IllegalArgumentException("本次进度不存在"));
        if (!"interviewing".equals(stage.boardStage) && !"hired".equals(stage.boardStage))
            throw new IllegalArgumentException("本次进度只能选择面试中或已录取分类下的进度");
        interview.roundStageCode = stage.code;
        interview.roundName = switch (stage.name) {
            case "收藏" -> "待关注";
            case "Offer" -> "已录取";
            case "放弃" -> "已放弃";
            default -> stage.name;
        };
    }

    private InterviewOption resolveOption(Long userId, String type, String code, String label, String fieldName) {
        if (code != null && !code.isBlank()) {
            return options.findByUserIdAndOptionTypeAndOptionValueAndEnabledTrue(userId, type, code.trim())
                    .orElseThrow(() -> new IllegalArgumentException(fieldName + "不存在或已停用"));
        }
        if (label != null && !label.isBlank()) {
            return options.findFirstByUserIdAndOptionTypeAndOptionLabelIgnoreCaseAndEnabledTrue(userId, type, label.trim())
                    .orElseThrow(() -> new IllegalArgumentException(fieldName + "必须来自可用选项"));
        }
        throw new IllegalArgumentException("请选择" + fieldName);
    }

    private int nextRound(Long userId, Long applicationId, Integer requested) {
        if (requested != null && requested > 0) return requested;
        return repo.findAllByApplicationIdAndUserIdOrderByRoundNumberAscIdAsc(applicationId, userId)
                .stream().mapToInt(item -> item.roundNumber == null ? 0 : item.roundNumber).max().orElse(0) + 1;
    }

    private String normalizeInterviewStatus(String value, Instant scheduledAt) {
        if (value == null || value.isBlank()) return scheduledAt == null ? "WAITING" : "SCHEDULED";
        String normalized = value.trim().toUpperCase();
        if (!List.of("WAITING", "SCHEDULED", "COMPLETED", "CANCELLED").contains(normalized)) {
            throw new IllegalArgumentException("面试状态不存在");
        }
        return normalized;
    }
}
