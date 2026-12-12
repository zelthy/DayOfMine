package com.dayofmine.activity;
import java.util.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface ActivityRepository extends JpaRepository<ActivityLog,Long>{List<ActivityLog> findTop20ByUserIdOrderByCreatedAtDesc(Long userId);}

