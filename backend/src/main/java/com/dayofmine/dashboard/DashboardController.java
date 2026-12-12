package com.dayofmine.dashboard;

import com.dayofmine.auth.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {
    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping
    DashboardService.Summary get(Authentication authentication) {
        return service.get(CurrentUser.id(authentication));
    }

    @GetMapping(params = "includeDetails=false")
    DashboardService.Overview getOverview(Authentication authentication) {
        return service.getOverview(CurrentUser.id(authentication));
    }
}
