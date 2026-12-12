package com.dayofmine.job;
import jakarta.persistence.*;import java.time.Instant;
@Entity @Table(name="application_status_histories")public class StatusHistory{@Id @GeneratedValue(strategy=GenerationType.IDENTITY)public Long id;public Long userId;public Long applicationId;public String fromStatus;@Column(nullable=false)public String toStatus;@Column(nullable=false)public Instant changedAt;public String note;@PrePersist void create(){changedAt=Instant.now();}}

