package com.dayofmine.todo;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "todos")
public class TodoItem extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    public Long userId;

    @Column(nullable = false, length = 200)
    public String title;

    @Column(name = "due_date")
    public LocalDate dueDate;

    @Column(name = "due_time")
    public Integer dueTime;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder;

    @Column(name = "repeat_rule", nullable = false, length = 16)
    public String repeatRule = "NONE";

    @Column(name = "repeat_interval", nullable = false)
    public int repeatInterval = 1;

    @Column(name = "repeat_unit", nullable = false, length = 8)
    public String repeatUnit = "NONE";

    @Column(name = "completed_on")
    public LocalDate completedOn;
}
