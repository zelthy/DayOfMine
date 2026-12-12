package com.dayofmine.todo;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TodoRepository extends JpaRepository<TodoItem, Long> {
    List<TodoItem> findAllByUserIdOrderBySortOrderAscCreatedAtAscIdAsc(Long userId);
    Optional<TodoItem> findByIdAndUserId(Long id, Long userId);

    @Query("SELECT COALESCE(MIN(t.sortOrder), 0) FROM TodoItem t WHERE t.userId = :userId")
    int findMinSortOrderByUserId(@Param("userId") Long userId);
}
