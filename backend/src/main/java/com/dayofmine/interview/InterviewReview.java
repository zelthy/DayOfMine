package com.dayofmine.interview;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name="interview_reviews")
public class InterviewReview extends BaseEntity {
    @Column(nullable=false) public Long userId;
    @Column(nullable=false) public Long interviewId;
    public Integer score;
    @Column(columnDefinition="TEXT") public String strengths;
    @Column(columnDefinition="TEXT") public String improvements;
    @Column(name="next_action", columnDefinition="TEXT") public String nextAction;
}