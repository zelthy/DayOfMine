package com.dayofmine.job;
import com.dayofmine.common.BaseEntity;import jakarta.persistence.*;
@Entity @Table(name="application_statuses") public class ApplicationStatus extends BaseEntity{public Long userId;@Column(nullable=false,length=32)public String code;@Column(nullable=false,length=64)public String name;public String color;@Column(nullable=false,length=32)public String boardStage="submitted";@Column(nullable=false)public int sortOrder;@Column(name="is_default",nullable=false)public boolean defaultStatus;@Column(nullable=false) public boolean enabled=true;}
