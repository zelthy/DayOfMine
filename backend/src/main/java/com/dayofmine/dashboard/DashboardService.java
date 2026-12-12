package com.dayofmine.dashboard;

import com.dayofmine.activity.*;
import com.dayofmine.interview.InterviewRepository;
import com.dayofmine.job.*;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class DashboardService {
    private final JobApplicationRepository jobs;
    private final InterviewRepository interviews;
    private final ActivityRepository activities;
    private final Clock clock;

    public DashboardService(JobApplicationRepository j, InterviewRepository i, ActivityRepository a, Clock clock) {
        jobs = j;
        interviews = i;
        activities = a;
        this.clock = clock;
    }

    public record Summary(
        long applications,
        long interviews,
        long offers,
        List<JobApplication> followUps,
        List<ActivityLog> activities,
        Map<String, Long> jobFunnel
    ) {}

    public record Overview(
        long applications,
        long interviews,
        long offers,
        Map<String, Long> jobFunnel
    ) {}

    public Summary get(Long userId) {
        var overview = getOverview(userId);
        return new Summary(
            overview.applications(),
            overview.interviews(),
            overview.offers(),
            jobs.findTop5ByUserIdAndFollowUpDateGreaterThanEqualOrderByFollowUpDateAsc(
                userId,
                LocalDate.now(clock)
            ),
            activities.findTop20ByUserIdOrderByCreatedAtDesc(userId),
            overview.jobFunnel()
        );
    }

    public Overview getOverview(Long userId) {
        var funnel = new LinkedHashMap<String, Long>();
        for (String code : List.of(
            "FAVORITE",
            "APPLIED",
            "WRITTEN_TEST",
            "INTERVIEW_1",
            "INTERVIEW_2",
            "FINAL_INTERVIEW",
            "HR_INTERVIEW",
            "OFFER",
            "REJECTED"
        )) {
            funnel.put(code, jobs.countByUserIdAndStatusCode(userId, code));
        }

        funnel.put("BOARD_WAITING", jobs.countByUserIdAndBoardStage(userId, "waiting"));
        funnel.put("BOARD_SUBMITTED", jobs.countByUserIdAndBoardStage(userId, "submitted"));
        funnel.put("BOARD_INTERVIEWING", jobs.countByUserIdAndBoardStage(userId, "interviewing"));
        funnel.put("BOARD_HIRED", jobs.countByUserIdAndBoardStage(userId, "hired"));

        return new Overview(
            jobs.countByUserId(userId),
            interviews.countByUserId(userId),
            funnel.get("BOARD_HIRED"),
            funnel
        );
    }
}
