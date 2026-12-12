package com.dayofmine.interview;

import com.dayofmine.auth.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class InterviewOptionController {
    public static final String TYPE_INTERVIEW = "INTERVIEW_TYPE";
    public static final String TYPE_FORMAT = "INTERVIEW_FORMAT";

    private static final List<DefaultOption> DEFAULTS = List.of(
            new DefaultOption(TYPE_INTERVIEW, "TECHNICAL", "技术面", 10),
            new DefaultOption(TYPE_INTERVIEW, "HR", "HR 面", 20),
            new DefaultOption(TYPE_INTERVIEW, "BUSINESS", "业务面", 30),
            new DefaultOption(TYPE_INTERVIEW, "MANAGER", "主管面", 40),
            new DefaultOption(TYPE_INTERVIEW, "COMPREHENSIVE", "综合面", 50),
            new DefaultOption(TYPE_INTERVIEW, "PHONE", "电话面", 60),
            new DefaultOption(TYPE_INTERVIEW, "OTHER", "其他", 70),
            new DefaultOption(TYPE_FORMAT, "VIDEO", "视频面试", 10),
            new DefaultOption(TYPE_FORMAT, "ONSITE", "现场面试", 20),
            new DefaultOption(TYPE_FORMAT, "PHONE", "电话面试", 30)
    );

    private final InterviewOptionRepository repo;

    public InterviewOptionController(InterviewOptionRepository repo) {
        this.repo = repo;
    }

    public record Input(@NotBlank String optionType, @NotBlank String optionLabel) {}

    @GetMapping("/interview-options")
    @Transactional
    public List<InterviewOption> list(@RequestParam(required = false) String type, Authentication authentication) {
        Long userId = CurrentUser.id(authentication);
        ensureDefaults(userId);
        if (type == null || type.isBlank()) {
            return repo.findAllByUserIdAndEnabledTrueOrderByOptionTypeAscSortOrderAscIdAsc(userId);
        }
        return repo.findAllByUserIdAndOptionTypeAndEnabledTrueOrderBySortOrderAscIdAsc(userId, normalizeType(type));
    }

    @PostMapping("/interview-options")
    @Transactional
    public InterviewOption create(@Valid @RequestBody Input input, Authentication authentication) {
        Long userId = CurrentUser.id(authentication);
        ensureDefaults(userId);
        String type = normalizeType(input.optionType());
        String label = normalizeLabel(input.optionLabel());
        var existing = repo.findFirstByUserIdAndOptionTypeAndOptionLabelIgnoreCaseAndEnabledTrue(userId, type, label);
        if (existing.isPresent()) return existing.get();
        InterviewOption option = new InterviewOption();
        option.userId = userId;
        option.optionType = type;
        option.optionValue = "CUSTOM_" + UUID.randomUUID().toString().replace("-", "").toUpperCase();
        option.optionLabel = label;
        option.systemOption = false;
        option.enabled = true;
        option.sortOrder = repo.findAllByUserIdAndOptionTypeAndEnabledTrueOrderBySortOrderAscIdAsc(userId, type)
                .stream().mapToInt(item -> item.sortOrder).max().orElse(0) + 10;
        return repo.save(option);
    }

    @PutMapping("/interview-options/{id}")
    @Transactional
    public InterviewOption update(@PathVariable Long id, @Valid @RequestBody Input input, Authentication authentication) {
        Long userId = CurrentUser.id(authentication);
        InterviewOption option = repo.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NoSuchElementException("面试选项不存在"));
        if (option.systemOption) throw new IllegalArgumentException("系统默认选项不能修改");
        String type = normalizeType(input.optionType());
        if (!type.equals(option.optionType)) throw new IllegalArgumentException("不能修改选项类型");
        option.optionLabel = normalizeLabel(input.optionLabel());
        return repo.save(option);
    }

    @DeleteMapping("/interview-options/{id}")
    @Transactional
    public void delete(@PathVariable Long id, Authentication authentication) {
        Long userId = CurrentUser.id(authentication);
        InterviewOption option = repo.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NoSuchElementException("面试选项不存在"));
        if (!option.enabled) throw new IllegalArgumentException("面试选项已删除");
        option.enabled = false;
        repo.save(option);
    }

    private void ensureDefaults(Long userId) {
        for (DefaultOption item : DEFAULTS) {
            if (repo.existsByUserIdAndOptionTypeAndOptionValue(userId, item.type(), item.value())) continue;
            InterviewOption option = new InterviewOption();
            option.userId = userId;
            option.optionType = item.type();
            option.optionValue = item.value();
            option.optionLabel = item.label();
            option.systemOption = true;
            option.enabled = true;
            option.sortOrder = item.sortOrder();
            repo.save(option);
        }
    }

    private String normalizeType(String value) {
        String type = value == null ? "" : value.trim().toUpperCase();
        if (!List.of(TYPE_INTERVIEW, TYPE_FORMAT).contains(type)) {
            throw new IllegalArgumentException("面试选项类型不合法");
        }
        return type;
    }

    private String normalizeLabel(String value) {
        String label = value == null ? "" : value.trim();
        if (label.isEmpty()) throw new IllegalArgumentException("选项名称不能为空");
        if (label.length() > 64) throw new IllegalArgumentException("选项名称不能超过64个字符");
        return label;
    }

    private record DefaultOption(String type, String value, String label, int sortOrder) {}
}
