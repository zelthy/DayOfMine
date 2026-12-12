package com.dayofmine.todo;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TodoService {
    private static final String NONE = "NONE";
    private static final List<String> UNITS = List.of(NONE, "DAY", "WEEK", "MONTH", "YEAR");

    private final TodoRepository todos;
    private final Clock clock;

    public TodoService(TodoRepository todos, Clock clock) {
        this.todos = todos;
        this.clock = clock;
    }

    public record Input(String title, LocalDate dueDate, LocalTime dueTime, String repeatRule,
                        Integer repeatInterval, String repeatUnit) {}

    public record View(Long id, String title, LocalDate dueDate, String dueTime,
                       String repeatRule, Integer repeatInterval, String repeatUnit,
                       String repeatLabel, String repeatDetail, String section,
                       LocalDate occurrenceDate, boolean completed, int sortOrder) {}

    public List<View> list(Long userId) {
        LocalDate today = LocalDate.now(clock);
        List<View> result = new ArrayList<>();
        for (TodoItem item : todos.findAllByUserIdOrderBySortOrderAscCreatedAtAscIdAsc(userId)) {
            View view = project(item, today);
            if (view != null) result.add(view);
        }
        result.sort(Comparator
                .comparingInt((View item) -> sectionOrder(item.section))
                .thenComparingInt(View::sortOrder)
                .thenComparing(View::occurrenceDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(View::dueTime, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(View::id));
        return result;
    }

    @Transactional
    public View create(Long userId, Input input) {
        TodoItem item = new TodoItem();
        item.userId = userId;
        item.sortOrder = todos.findMinSortOrderByUserId(userId) - 1;
        apply(item, input);
        TodoItem saved = todos.save(item);

        return project(saved, LocalDate.now(clock));
    }

    @Transactional
    public View update(Long userId, Long id, Input input) {
        TodoItem item = find(userId, id);
        LocalDate prevCompletedOn = item.completedOn;
        LocalDate today = LocalDate.now(clock);
        apply(item, input);
        item.completedOn = prevCompletedOn;
        View projected = project(item, today);
        if (projected != null && "UPCOMING".equals(projected.section())) {
            item.completedOn = null;
        }
        TodoItem saved = todos.save(item);

        return project(saved, today);
    }

    @Transactional
    public View toggle(Long userId, Long id, boolean completed) {
        TodoItem item = find(userId, id);
        LocalDate today = LocalDate.now(clock);
        LocalDate occurrence = occurrenceFor(item, today);
        item.completedOn = completed ? (occurrence != null ? occurrence : today) : null;
        TodoItem saved = todos.save(item);
        return project(saved, today);
    }

    @Transactional
    public void delete(Long userId, Long id) {
        TodoItem item = find(userId, id);
        todos.delete(item);
    }

    @Transactional
    public View move(Long userId, Long id, int targetIndex) {
        LocalDate today = LocalDate.now(clock);
        List<TodoItem> ordered = new ArrayList<>(todos.findAllByUserIdOrderBySortOrderAscCreatedAtAscIdAsc(userId));
        TodoItem moved = ordered.stream()
                .filter(item -> item.id.equals(id))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("事项不存在"));
        View movedView = project(moved, today);
        if (movedView == null) throw new NoSuchElementException("事项不存在");

        List<TodoItem> sectionItems = new ArrayList<>();
        for (TodoItem item : ordered) {
            View view = project(item, today);
            if (view != null && movedView.section().equals(view.section())) sectionItems.add(item);
        }
        int sourceIndex = -1;
        for (int i = 0; i < sectionItems.size(); i++) {
            if (sectionItems.get(i).id.equals(id)) { sourceIndex = i; break; }
        }
        if (sourceIndex < 0) throw new NoSuchElementException("事项不存在");
        TodoItem selected = sectionItems.remove(sourceIndex);
        int safeIndex = Math.max(0, Math.min(targetIndex, sectionItems.size()));
        sectionItems.add(safeIndex, selected);

        int sectionIndex = 0;
        for (int i = 0; i < ordered.size(); i++) {
            View view = project(ordered.get(i), today);
            if (view != null && movedView.section().equals(view.section())) {
                ordered.set(i, sectionItems.get(sectionIndex++));
            }
        }
        for (int i = 0; i < ordered.size(); i++) ordered.get(i).sortOrder = i;
        todos.saveAll(ordered);

        return project(moved, today);
    }

    private void apply(TodoItem item, Input input) {
        if (input.title() == null || input.title().isBlank()) {
            throw new IllegalArgumentException("事项不能为空");
        }
        String requestedRule = normalizeRule(input.repeatRule());
        String unit = normalizeUnit(input.repeatUnit());
        int interval = input.repeatInterval() == null ? 1 : input.repeatInterval();
        if (interval < 1 || interval > 999) throw new IllegalArgumentException("重复周期应为 1 到 999");

        if ("DAILY".equals(requestedRule)) { unit = "DAY"; interval = 1; }
        if ("WEEKLY".equals(requestedRule)) { unit = "WEEK"; interval = 1; }
        if ("MONTHLY".equals(requestedRule)) { unit = "MONTH"; interval = 1; }
        if ("NONE".equals(requestedRule) && NONE.equals(unit)) interval = 1;
        if (!NONE.equals(unit) && input.dueDate() == null) {
            throw new IllegalArgumentException("重复事项需要填写开始日期");
        }

        item.title = input.title().trim();
        item.dueDate = input.dueDate();
        item.dueTime = toMinute(input.dueTime());
        item.repeatInterval = interval;
        item.repeatUnit = unit;
        item.repeatRule = legacyRule(unit, interval);
    }

    private String normalizeRule(String value) {
        String rule = value == null || value.isBlank() ? NONE : value.toUpperCase(Locale.ROOT);
        if (!List.of(NONE, "DAILY", "WEEKLY", "MONTHLY", "CUSTOM").contains(rule)) {
            throw new IllegalArgumentException("重复规则不支持");
        }
        return rule;
    }

    private String normalizeUnit(String value) {
        String unit = value == null || value.isBlank() ? NONE : value.toUpperCase(Locale.ROOT);
        if (!UNITS.contains(unit)) throw new IllegalArgumentException("重复时间单位不支持");
        return unit;
    }

    private String legacyRule(String unit, int interval) {
        if (interval != 1) return NONE;
        return switch (unit) {
            case "DAY" -> "DAILY";
            case "WEEK" -> "WEEKLY";
            case "MONTH" -> "MONTHLY";
            default -> NONE;
        };
    }

    private TodoItem find(Long userId, Long id) {
        return todos.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NoSuchElementException("事项不存在"));
    }

    private View project(TodoItem item, LocalDate today) {
        String unit = itemUnit(item);
        int interval = itemInterval(item);
        if (NONE.equals(unit)) {
            if (item.dueDate == null) {
                return view(item, unit, interval, "PENDING", null, item.completedOn != null);
            }
            String section = item.dueDate.isAfter(today) ? "UPCOMING" : "TODAY";
            return view(item, unit, interval, section, item.dueDate, item.completedOn != null);
        }
        LocalDate current = latestOccurrence(item.dueDate, today, unit, interval);
        if (current != null && current.equals(today)) {
            return view(item, unit, interval, "TODAY", current, current.equals(item.completedOn));
        }
        LocalDate next = current == null ? item.dueDate : add(current, unit, interval, item.dueDate.getDayOfMonth());
        return next == null ? null : view(item, unit, interval, "UPCOMING", next, false);
    }

    private static Integer toMinute(LocalTime value) {
        return value == null ? null : value.getHour() * 60 + value.getMinute();
    }

    private static String formatMinute(Integer value) {
        return value == null ? null : String.format(java.util.Locale.ROOT, "%02d:%02d", value / 60, value % 60);
    }

    private View view(TodoItem item, String unit, int interval, String section,
                      LocalDate occurrenceDate, boolean completed) {
        return new View(item.id, item.title, item.dueDate, formatMinute(item.dueTime),
                displayRule(unit, interval), interval, unit, repeatLabel(unit, interval),
                repeatDetail(unit, interval, occurrenceDate), section, occurrenceDate, completed, item.sortOrder);
    }

    private LocalDate occurrenceFor(TodoItem item, LocalDate date) {
        String unit = itemUnit(item);
        if (NONE.equals(unit)) return item.dueDate;
        LocalDate occurrence = latestOccurrence(item.dueDate, date, unit, itemInterval(item));
        return occurrence != null && occurrence.equals(date) ? occurrence : null;
    }

    private LocalDate latestOccurrence(LocalDate anchor, LocalDate date, String unit, int interval) {
        if (anchor == null || date.isBefore(anchor)) return null;
        long index;
        if ("DAY".equals(unit)) {
            index = ChronoUnit.DAYS.between(anchor, date) / interval;
        } else if ("WEEK".equals(unit)) {
            index = ChronoUnit.DAYS.between(anchor, date) / (7L * interval);
        } else if ("MONTH".equals(unit)) {
            index = ChronoUnit.MONTHS.between(YearMonth.from(anchor), YearMonth.from(date)) / interval;
        } else if ("YEAR".equals(unit)) {
            index = ChronoUnit.YEARS.between(anchor, date) / interval;
        } else {
            return null;
        }
        LocalDate candidate = add(anchor, unit, Math.max(0, index) * interval, anchor.getDayOfMonth());
        if (candidate.isAfter(date)) {
            candidate = add(anchor, unit, Math.max(0, index - 1) * interval, anchor.getDayOfMonth());
        }
        return candidate;
    }

    private LocalDate add(LocalDate date, String unit, long amount, int dayOfMonth) {
        return switch (unit) {
            case "DAY" -> date.plusDays(amount);
            case "WEEK" -> date.plusWeeks(amount);
            case "MONTH" -> clampDay(date.plusMonths(amount), dayOfMonth);
            case "YEAR" -> clampDay(date.plusYears(amount), date.getMonthValue(), dayOfMonth);
            default -> date;
        };
    }

    private LocalDate clampDay(LocalDate date, int day) {
        return date.withDayOfMonth(Math.min(day, date.lengthOfMonth()));
    }

    private LocalDate clampDay(LocalDate date, int month, int day) {
        LocalDate target = LocalDate.of(date.getYear(), month, 1);
        return target.withDayOfMonth(Math.min(day, target.lengthOfMonth()));
    }

    private String itemUnit(TodoItem item) {
        if (item.repeatUnit != null && !item.repeatUnit.isBlank()) return item.repeatUnit;
        return switch (item.repeatRule == null ? NONE : item.repeatRule) {
            case "DAILY" -> "DAY";
            case "WEEKLY" -> "WEEK";
            case "MONTHLY" -> "MONTH";
            default -> NONE;
        };
    }

    private int itemInterval(TodoItem item) { return item.repeatInterval < 1 ? 1 : item.repeatInterval; }

    private String displayRule(String unit, int interval) {
        if (NONE.equals(unit)) return NONE;
        if (interval == 1) {
            return switch (unit) {
                case "DAY" -> "DAILY";
                case "WEEK" -> "WEEKLY";
                case "MONTH" -> "MONTHLY";
                default -> "CUSTOM";
            };
        }
        return "CUSTOM";
    }

    private String repeatLabel(String unit, int interval) {
        return switch (unit) {
            case "DAY" -> interval == 1 ? "每天" : "每 " + interval + " 天";
            case "WEEK" -> interval == 1 ? "每周" : "每 " + interval + " 周";
            case "MONTH" -> interval == 1 ? "每月" : "每 " + interval + " 个月";
            case "YEAR" -> interval == 1 ? "每年" : "每 " + interval + " 年";
            default -> "";
        };
    }

    private String repeatDetail(String unit, int interval, LocalDate occurrenceDate) {
        if (NONE.equals(unit) || occurrenceDate == null) return "";
        String label = repeatLabel(unit, interval);
        if ("WEEK".equals(unit)) return label + " · 周" + weekday(occurrenceDate.getDayOfWeek());
        if ("MONTH".equals(unit)) return label + " · " + occurrenceDate.getDayOfMonth() + " 日";
        if ("YEAR".equals(unit)) return label + " · " + occurrenceDate.getMonthValue() + "/" + occurrenceDate.getDayOfMonth();
        return label;
    }

    private String weekday(DayOfWeek day) {
        return switch (day) {
            case MONDAY -> "一";
            case TUESDAY -> "二";
            case WEDNESDAY -> "三";
            case THURSDAY -> "四";
            case FRIDAY -> "五";
            case SATURDAY -> "六";
            case SUNDAY -> "日";
        };
    }

    private int sectionOrder(String section) {
        return switch (section) {
            case "TODAY" -> 0;
            case "UPCOMING" -> 1;
            case "COMPLETED" -> 3;
            default -> 2;
        };
    }
}
