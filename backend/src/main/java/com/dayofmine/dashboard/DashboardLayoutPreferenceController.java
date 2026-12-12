package com.dayofmine.dashboard;

import com.dayofmine.auth.CurrentUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard/layout")
public class DashboardLayoutPreferenceController {
    private final DashboardLayoutPreferenceService service;

    public DashboardLayoutPreferenceController(DashboardLayoutPreferenceService service) {
        this.service = service;
    }

    @GetMapping
    public DashboardLayoutPreferenceService.LayoutView get(Authentication authentication) {
        return service.get(CurrentUser.id(authentication));
    }

    @PutMapping
    public DashboardLayoutPreferenceService.LayoutView save(Authentication authentication,
                                                              @RequestBody DashboardLayoutPreferenceService.LayoutRequest request) {
        return service.save(CurrentUser.id(authentication), request);
    }
}
