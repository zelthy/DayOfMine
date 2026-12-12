package com.dayofmine.job;
import java.time.*;import java.util.*;import org.springframework.data.domain.*;import org.springframework.data.jpa.repository.JpaRepository;
public interface JobApplicationRepository extends JpaRepository<JobApplication,Long>{Page<JobApplication> findByUserIdAndCompanyNameContainingIgnoreCase(Long userId,String search,Pageable p);Optional<JobApplication> findByIdAndUserId(Long id,Long userId);List<JobApplication> findAllByUserIdOrderByCreatedAtDesc(Long userId);long countByUserId(Long userId);long countByUserIdAndStatusCode(Long u,String s); long countByUserIdAndBoardStage(Long u,String s);List<JobApplication> findTop5ByUserIdAndFollowUpDateGreaterThanEqualOrderByFollowUpDateAsc(Long u,LocalDate d);}

