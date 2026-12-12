package com.dayofmine.interview;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "interviews")
public class Interview extends BaseEntity {
    @Column(name = "user_id", nullable = false)
    public Long userId;

    @Column(name = "application_id", nullable = false)
    public Long applicationId;

    @Column(name = "round_number", nullable = false)
    public Integer roundNumber = 1;

    @Column(name = "round_stage_code", length = 64)
    public String roundStageCode;

    @Column(name = "round_name", nullable = false, length = 64)
    public String roundName;

    @Column(name = "interview_status", nullable = false, length = 24)
    public String interviewStatus = "WAITING";

    @Column(name = "scheduled_at")
    public Instant scheduledAt;

    @Column(name = "format", nullable = false, length = 64)
    public String format;

    @Column(name = "format_code", length = 64)
    public String formatCode;

    @Column(name = "interview_type", length = 64)
    public String interviewType;

    @Column(name = "interview_type_code", length = 64)
    public String interviewTypeCode;

    @Column(name = "duration_minutes")
    public Integer durationMinutes;

    @Column(name = "location_or_link", length = 1000)
    public String locationOrLink;

    @Column(name = "interviewer")
    public String interviewer;

    @Column(name = "questions", columnDefinition = "TEXT")
    public String questions;

    @Column(name = "answers", columnDefinition = "TEXT")
    public String answers;

    @Column(name = "score")
    public Integer score;

    @Column(name = "retrospective", columnDefinition = "TEXT")
    public String retrospective;

    @Column(name = "result")
    public String result;

    @Column(name = "next_action", columnDefinition = "TEXT")
    public String nextAction;

    @Column(name = "follow_up_at")
    public Instant followUpAt;

    @Column(name = "notes", columnDefinition = "TEXT")
    public String notes;
}
