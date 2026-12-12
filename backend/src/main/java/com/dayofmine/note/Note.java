package com.dayofmine.note;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "notes")
public class Note extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    public Long userId;
    @Column(nullable = false, length = 180)
    public String title = "";
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    public String body = "";
    @Column(nullable = false)
    public boolean pinned;
    @Column(nullable = false)
    public boolean archived;
    @Column(nullable = false)
    public boolean deleted;
    @Column(name = "sort_order", nullable = false)
    public int sortOrder = 0;
    @Version
    @Column(nullable = false)
    public Long version;
}
