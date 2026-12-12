package com.dayofmine.interview;
import java.util.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface InterviewRepository extends JpaRepository<Interview,Long>{List<Interview> findAllByApplicationIdAndUserIdOrderByRoundNumberAscIdAsc(Long app,Long user);Optional<Interview> findByIdAndUserId(Long id,Long user);List<Interview> findAllByUserIdOrderByScheduledAtDesc(Long user);long countByUserId(Long user);void deleteAllByApplicationIdAndUserId(Long app,Long user);}
