package com.dayofmine.interview;

import com.dayofmine.common.BaseEntity;
import jakarta.persistence.*;

@Entity
@Table(name="interview_questions")
public class InterviewQuestion extends BaseEntity {
    @Column(nullable=false) public Long userId;
    @Column(nullable=false) public Long interviewId;
    @Column(nullable=false, length=64) public String category;
    @Column(name="question_text", nullable=false, columnDefinition="TEXT") public String questionText;
    @Column(name="answer_status", nullable=false, length=24) public String answerStatus = "TODO";
    @Column(name="answer_note", columnDefinition="TEXT") public String answerNote;
}