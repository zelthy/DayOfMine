package com.dayofmine.job;
import java.util.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface StatusHistoryRepository extends JpaRepository<StatusHistory,Long>{List<StatusHistory> findAllByApplicationIdAndUserIdOrderByChangedAtDesc(Long id,Long userId);void deleteAllByApplicationIdAndUserId(Long id,Long userId);}
