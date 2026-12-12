package com.dayofmine.activity;
import jakarta.persistence.*; import java.time.Instant;
@Entity @Table(name="activity_logs") public class ActivityLog{@Id @GeneratedValue(strategy=GenerationType.IDENTITY)public Long id;public Long userId;@Column(nullable=false,length=64)public String type;public String entityType;public Long entityId;@Column(nullable=false,length=500)public String summary;@Column(nullable=false)public Instant createdAt;@PrePersist void create(){createdAt=Instant.now();}}

