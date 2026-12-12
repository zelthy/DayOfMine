package com.dayofmine.todo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.dayofmine.config.BusinessTimeConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class TodoServiceTest {
    @Test
    void groupsShanghaiCalendarDateAsTodayBeforeUtcMidnight() {
        var zone = new BusinessTimeConfig().businessClock().getZone();
        var clock = Clock.fixed(Instant.parse("2026-11-23T16:30:00Z"), zone);
        var repository = mock(TodoRepository.class);
        var item = new TodoItem();
        item.id = 1L;
        item.userId = 7L;
        item.title = "Today in Shanghai";
        item.dueDate = LocalDate.of(2026, 11, 24);
        when(repository.findAllByUserIdOrderBySortOrderAscCreatedAtAscIdAsc(7L)).thenReturn(List.of(item));

        var result = new TodoService(repository, clock).list(7L);

        assertEquals("TODAY", result.getFirst().section());
        assertEquals(item.dueDate, result.getFirst().occurrenceDate());
    }
}
