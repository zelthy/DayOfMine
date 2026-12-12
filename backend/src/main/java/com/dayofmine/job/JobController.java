package com.dayofmine.job;

import com.dayofmine.activity.ActivityService;
import com.dayofmine.auth.CurrentUser;
import com.dayofmine.interview.InterviewRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
public class JobController {
    private final JobApplicationRepository jobs;
    private final ApplicationStatusRepository statuses;
    private final StatusHistoryRepository histories;
    private final ActivityService activity;
    private final InterviewRepository interviews;

    public JobController(JobApplicationRepository j, ApplicationStatusRepository s,
                         StatusHistoryRepository h, ActivityService a,
                         InterviewRepository i) {
        jobs = j; statuses = s; histories = h; activity = a; interviews = i;
    }

    public record JobInput(@NotBlank String companyName, String companyShortName,
        @NotBlank String positionName, @NotBlank String recruitmentType, String location,
        String salaryRange, String jdText, String jdUrl, String channel, String resumeVersion,
        LocalDate appliedDate, LocalDate deadline, String statusCode, String contactName,
        String contactDetails, LocalDate followUpDate, String priority,
        String notes, Long version, String boardStage) {}
    public record StatusChange(@NotBlank String statusCode, @NotNull Long version, String note, String boardStage) {} public record BoardOrderInput(@NotNull List<Long> jobIds) {}
    public record StatusInput(@NotBlank String code, @NotBlank String name, String color,
                              Integer sortOrder, String boardStage) {}

    @GetMapping("/job-applications")
    Page<JobApplication> list(@RequestParam(defaultValue = "") String search,
        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
        Authentication a) {
        return jobs.findByUserIdAndCompanyNameContainingIgnoreCase(CurrentUser.id(a), search,
            PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Order.desc("appliedDate"), Sort.Order.desc("updatedAt"))));
    }

    @PutMapping("/job-applications/board-order")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void boardOrder(@Valid @RequestBody BoardOrderInput b, Authentication a) {
        Long userId = CurrentUser.id(a);
        List<JobApplication> owned = jobs.findAllByUserIdOrderByCreatedAtDesc(userId);
        for (int index = 0; index < b.jobIds().size(); index++) {
            Long jobId = b.jobIds().get(index);
            int order = index;
            owned.stream()
                .filter(job -> Objects.equals(job.id, jobId))
                .findFirst()
                .ifPresent(job -> {
                    job.boardSortOrder = order;
                    jobs.save(job);
                });
        }
    }

    @PostMapping("/job-applications")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    JobApplication create(@Valid @RequestBody JobInput b, Authentication a) {
        Long userId = CurrentUser.id(a);
        List<ApplicationStatus> available = ensureStatuses(userId);
        validateStatus(available, b.statusCode);
        var x = new JobApplication(); x.userId = userId;
        apply(x, b, available.isEmpty() ? "WAITING" : available.get(0).code);
        x = jobs.save(x);
        activity.add(x.userId, "JOB_APPLICATION_CREATED", "JOB_APPLICATION", x.id,
            "新增投递：" + x.companyName + " · " + x.positionName);
        return x;
    }

    @PutMapping("/job-applications/{id}")
    @Transactional
    JobApplication update(@PathVariable Long id, @Valid @RequestBody JobInput b, Authentication a) {
        Long userId = CurrentUser.id(a); List<ApplicationStatus> available = ensureStatuses(userId);
        var x = jobs.findByIdAndUserId(id, userId)
            .orElseThrow(() -> new NoSuchElementException("求职申请不存在"));
        if (b.version != null && !Objects.equals(b.version, x.version))
            throw new IllegalArgumentException("数据已被更新，请刷新后重试");
        validateStatus(available, b.statusCode); apply(x, b, x.statusCode);
        return jobs.save(x);
    }

    @DeleteMapping("/job-applications/{id}")
    @Transactional
    void delete(@PathVariable Long id, Authentication a) {
        var x = jobs.findByIdAndUserId(id, CurrentUser.id(a))
            .orElseThrow(() -> new NoSuchElementException("求职申请不存在"));
        interviews.deleteAllByApplicationIdAndUserId(x.id, x.userId);
            histories.deleteAllByApplicationIdAndUserId(x.id, x.userId);
    jobs.delete(x);
    }

    @PatchMapping("/job-applications/{id}/status")
    @Transactional
    JobApplication status(@PathVariable Long id, @Valid @RequestBody StatusChange b,
                           Authentication a) {
        var x = jobs.findByIdAndUserId(id, CurrentUser.id(a))
            .orElseThrow(() -> new NoSuchElementException("求职申请不存在"));
        if (!Objects.equals(x.version, b.version))
            throw new IllegalArgumentException("看板数据已变化，请刷新后重试");
        List<ApplicationStatus> available = ensureStatuses(x.userId);
        var selectedStatus = available.stream().filter(s -> s.code.equals(b.statusCode)).findFirst().orElse(null);
        if (selectedStatus == null)
            throw new IllegalArgumentException("求职状态不存在");
        if (b.boardStage != null && !b.boardStage.isBlank()
            && !statusAllowedForBoardStage(selectedStatus, b.boardStage))
            throw new IllegalArgumentException("所选列表进度不属于目标看板列");
        var h = new StatusHistory(); h.userId = x.userId; h.applicationId = x.id;
        h.fromStatus = x.statusCode; h.toStatus = b.statusCode; h.note = b.note; histories.save(h);
        x.statusCode = b.statusCode;
        x.boardStage = validBoardStage(b.boardStage) ? b.boardStage : x.boardStage;
        activity.add(x.userId, "JOB_STATUS_CHANGED", "JOB_APPLICATION", x.id,
            x.companyName + " 状态更新为 " + displayStatusName(b.statusCode, available));
        return x;
    }

    @GetMapping("/job-applications/{id}/status-history")
    List<StatusHistory> history(@PathVariable Long id, Authentication a) {
        Long u = CurrentUser.id(a);
        jobs.findByIdAndUserId(id, u).orElseThrow(() -> new NoSuchElementException("求职申请不存在"));
        return histories.findAllByApplicationIdAndUserIdOrderByChangedAtDesc(id, u);
    }

    @GetMapping("/application-statuses")
    @Transactional
    List<ApplicationStatus> statuses(Authentication a) { return ensureStatuses(CurrentUser.id(a)).stream().filter(status -> status.enabled).toList(); }

    @PostMapping("/application-statuses")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ApplicationStatus createStatus(@Valid @RequestBody StatusInput b, Authentication a) {
        Long userId = CurrentUser.id(a); List<ApplicationStatus> current = ensureStatuses(userId);
        var x = new ApplicationStatus(); x.userId = userId;
        x.code = b.code.toUpperCase(Locale.ROOT); if (!x.enabled) throw new IllegalArgumentException("求职进度已停用"); x.name = b.name;
        x.color = b.color == null ? "#64748b" : b.color;
        x.boardStage = normalizeBoardStage(b.boardStage, defaultBoardStage(x.code));
        x.sortOrder = b.sortOrder == null ? current.size() : b.sortOrder; x.defaultStatus = false;
        return statuses.save(x);
    }

    @PutMapping("/application-statuses/{id}")
    @Transactional
    ApplicationStatus updateStatus(@PathVariable Long id, @Valid @RequestBody StatusInput b,
                                   Authentication a) {
        Long userId = CurrentUser.id(a); ensureStatuses(userId);
        var x = statuses.findById(id).filter(s -> Objects.equals(s.userId, userId))
            .orElseThrow(() -> new NoSuchElementException("求职进度不存在"));
        x.name = b.name; if (b.color != null) x.color = b.color;
        if (b.boardStage != null && !b.boardStage.isBlank()) x.boardStage = normalizeBoardStage(b.boardStage, x.boardStage);
        if (b.sortOrder != null) x.sortOrder = b.sortOrder; return statuses.save(x);
    }

    @DeleteMapping("/application-statuses/{id}")
    @Transactional
    public StatusDeleteResponse deleteStatus(@PathVariable Long id, Authentication a) {
        Long userId = CurrentUser.id(a);
        ensureStatuses(userId);
        ApplicationStatus x = statuses.findById(id)
                .filter(status -> Objects.equals(status.userId, userId))
                .orElseThrow(() -> new NoSuchElementException("求职进度不存在"));
        if (!x.enabled) throw new IllegalArgumentException("求职进度已停用");
        boolean referenced = jobs.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .anyMatch(job -> Objects.equals(job.statusCode, x.code));
        boolean systemDefault = statuses.findByCodeAndUserIdIsNull(x.code).isPresent();
        if (referenced || systemDefault) {
            x.enabled = false;
            statuses.save(x);
            return new StatusDeleteResponse("disabled", "进度已停用，历史岗位不受影响");
        }
        statuses.delete(x);
        return new StatusDeleteResponse("deleted", "进度已删除");
    }

    public record StatusDeleteResponse(String action, String message) {}

    private List<ApplicationStatus> ensureStatuses(Long userId) {
        List<ApplicationStatus> current = statuses.findAllByUserIdOrderBySortOrder(userId);
        List<ApplicationStatus> defaults = statuses.findAllByUserIdIsNullOrderBySortOrder();
        var missing = defaults.stream()
            .filter(source -> current.stream().noneMatch(item -> item.code.equals(source.code)))
            .map(source -> {
                var copy = new ApplicationStatus();
                copy.userId = userId;
                copy.code = source.code;
                copy.name = source.name;
                copy.color = source.color;
                copy.boardStage = source.boardStage;
                copy.sortOrder = source.sortOrder;
                copy.defaultStatus = false;
                return copy;
            }).toList();
        if (missing.isEmpty()) return current;

        var merged = new java.util.ArrayList<ApplicationStatus>(current);
        merged.addAll(statuses.saveAll(missing));
        return merged;
    }

    private void validateStatus(List<ApplicationStatus> available, String code) {
        if (code != null && !code.isBlank() && available.stream().noneMatch(s -> s.enabled && s.code.equals(code)))
            throw new IllegalArgumentException("求职状态不存在");
    }

    private String displayStatusName(String code, List<ApplicationStatus> available) {
        String builtIn = switch (code) {
            case "FAVORITE" -> "待关注";
            case "WAITING" -> "待投递";
            case "APPLIED" -> "已投递";
            case "WRITTEN_TEST" -> "笔试";
            case "INTERVIEW_1" -> "一面";
            case "INTERVIEW_2" -> "二面";
            case "FINAL_INTERVIEW" -> "终面";
            case "HR_INTERVIEW" -> "HR 面";
            case "INTERVIEWING" -> "面试中";
            case "ENDED" -> "已结束";
            case "OFFER" -> "已录取";
            case "REJECTED" -> "拒绝";
            case "WITHDRAWN" -> "已放弃";
            default -> null;
        };
        if (builtIn != null) return builtIn;
        return available.stream().filter(status -> status.code.equals(code))
            .map(status -> status.name).findFirst().orElse(code);
    }

    private void apply(JobApplication x, JobInput b, String fallbackStatus) {
        x.companyName = b.companyName; x.companyShortName = b.companyShortName;
        x.positionName = b.positionName; x.recruitmentType = b.recruitmentType;
        x.location = b.location; x.salaryRange = b.salaryRange; x.jdText = b.jdText;
        x.jdUrl = b.jdUrl; x.channel = b.channel; x.resumeVersion = b.resumeVersion;
        x.appliedDate = b.appliedDate; x.deadline = b.deadline;
        x.statusCode = blank(b.statusCode, fallbackStatus);
        x.boardStage = normalizeBoardStage(b.boardStage, x.boardStage == null || x.boardStage.isBlank()
            ? defaultBoardStage(x.statusCode) : x.boardStage);
        x.contactName = b.contactName;
        x.contactDetails = b.contactDetails;
        x.followUpDate = b.followUpDate; x.priority = blank(b.priority, "MEDIUM"); x.notes = b.notes;
    }

    private String blank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private boolean validBoardStage(String stage) {
        return "waiting".equals(stage) || "submitted".equals(stage)
            || "interviewing".equals(stage) || "hired".equals(stage);
    }

    private String normalizeBoardStage(String value, String fallback) {
        if (value == null || value.isBlank()) return fallback;
        if (!validBoardStage(value)) throw new IllegalArgumentException("看板状态不存在");
        return value;
    }

    private String defaultBoardStage(String code) {
        if ("FAVORITE".equals(code) || "WAITING".equals(code)) return "waiting";
        if ("OFFER".equals(code)) return "hired";
        if (code != null && (code.contains("INTERVIEW") || code.contains("面试"))) return "interviewing";
        return "submitted";
    }

    private boolean statusAllowedForBoardStage(ApplicationStatus status, String boardStage) {
        String statusStage = normalizeBoardStage(status.boardStage, defaultBoardStage(status.code));
        return Objects.equals(statusStage, boardStage);
    }
}
