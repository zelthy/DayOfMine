package com.dayofmine.note;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "note_images")
public class NoteImage {
    @Id
    @Column(length = 36)
    public String id;

    @Column(name = "user_id", nullable = false)
    public Long userId;

    @Column(name = "content_type", nullable = false, length = 64)
    public String contentType;

    @Column(name = "original_name", nullable = false, length = 255)
    public String originalName = "";

    @Column(name = "byte_size", nullable = false)
    public long byteSize;

    @Lob
    @Column(nullable = false, columnDefinition = "MEDIUMBLOB")
    public byte[] content;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt = Instant.now();
}
