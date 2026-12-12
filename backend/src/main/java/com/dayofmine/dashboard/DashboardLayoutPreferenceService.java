package com.dayofmine.dashboard;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DashboardLayoutPreferenceService {
    private static final List<String> DEFAULT_TODO_ORDER = List.of("TODAY", "UPCOMING", "PENDING");
    private static final List<String> DEFAULT_TOP_LEVEL_CARD_ORDER = List.of(
            "stats-learning", "stats-applications", "stats-interview", "learning", "todo");

    private final DashboardLayoutPreferenceRepository preferences;

    public DashboardLayoutPreferenceService(DashboardLayoutPreferenceRepository preferences) {
        this.preferences = preferences;
    }

    @Transactional(readOnly = true)
    public LayoutView get(Long userId) {
        return preferences.findByUserId(userId)
                .map(this::toView)
                .orElseGet(() -> new LayoutView(List.of(), DEFAULT_TODO_ORDER, DEFAULT_TOP_LEVEL_CARD_ORDER));
    }

    @Transactional
    public LayoutView save(Long userId, LayoutRequest request) {
        List<Long> learningOrder = normalizeLearningOrder(request == null ? null : request.learningOrder());
        List<String> todoOrder = normalizeTodoOrder(request == null ? null : request.todoSectionOrder());
        List<String> topLevelCardOrder = normalizeTopLevelCardOrder(request == null ? null : request.topLevelCardOrder());
        DashboardLayoutPreference preference = preferences.findByUserId(userId).orElseGet(() -> {
            DashboardLayoutPreference created = new DashboardLayoutPreference();
            created.userId = userId;
            return created;
        });
        preference.learningOrder = learningOrder.stream().map(String::valueOf).collect(Collectors.joining(","));
        preference.todoSectionOrder = String.join(",", todoOrder);
        preference.topLevelCardOrder = String.join(",", topLevelCardOrder);
        return toView(preferences.save(preference));
    }

    private List<Long> normalizeLearningOrder(List<Long> order) {
        if (order == null) return List.of();
        if (order.size() > 100) throw badRequest("学习安排排序项过多");
        Set<Long> seen = new HashSet<>();
        List<Long> normalized = new ArrayList<>();
        for (Long id : order) {
            if (id == null || id <= 0 || !seen.add(id)) throw badRequest("学习安排排序无效");
            normalized.add(id);
        }
        return normalized;
    }

    private List<String> normalizeTopLevelCardOrder(List<String> order) {
        if (order == null || order.isEmpty()) return DEFAULT_TOP_LEVEL_CARD_ORDER;
        if (order.size() > DEFAULT_TOP_LEVEL_CARD_ORDER.size()) {
            throw badRequest("首页卡片排序项过多");
        }
        List<String> normalized = new ArrayList<>();
        for (String card : order) {
            if (!DEFAULT_TOP_LEVEL_CARD_ORDER.contains(card) || !normalized.add(card)) {
                throw badRequest("首页卡片排序无效");
            }
        }
        for (String card : DEFAULT_TOP_LEVEL_CARD_ORDER) {
            if (!normalized.contains(card)) normalized.add(card);
        }
        return normalized;
    }

    private List<String> normalizeTodoOrder(List<String> order) {
        if (order == null || order.isEmpty()) return DEFAULT_TODO_ORDER;
        List<String> normalized = new ArrayList<>();
        for (String section : order) {
            if (!DEFAULT_TODO_ORDER.contains(section) || normalized.contains(section)) {
                throw badRequest("待办与日程排序无效");
            }
            normalized.add(section);
        }
        for (String section : DEFAULT_TODO_ORDER) {
            if (!normalized.contains(section)) normalized.add(section);
        }
        return normalized;
    }

    private LayoutView toView(DashboardLayoutPreference preference) {
        List<Long> learningOrder = new ArrayList<>();
        if (preference.learningOrder != null && !preference.learningOrder.isBlank()) {
            for (String value : preference.learningOrder.split(",")) {
                try { learningOrder.add(Long.parseLong(value)); } catch (NumberFormatException ignored) { }
            }
        }
        List<String> todoOrder = preference.todoSectionOrder == null || preference.todoSectionOrder.isBlank()
                ? DEFAULT_TODO_ORDER : List.of(preference.todoSectionOrder.split(","));
        List<String> topLevelCardOrder = preference.topLevelCardOrder == null || preference.topLevelCardOrder.isBlank()
                ? DEFAULT_TOP_LEVEL_CARD_ORDER : List.of(preference.topLevelCardOrder.split(","));
        return new LayoutView(learningOrder, normalizeTodoOrder(todoOrder), normalizeTopLevelCardOrder(topLevelCardOrder));
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    public record LayoutRequest(List<Long> learningOrder, List<String> todoSectionOrder, List<String> topLevelCardOrder) {}
    public record LayoutView(List<Long> learningOrder, List<String> todoSectionOrder, List<String> topLevelCardOrder) {}
}
