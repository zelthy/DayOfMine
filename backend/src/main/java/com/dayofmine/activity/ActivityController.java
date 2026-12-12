package com.dayofmine.activity;
import com.dayofmine.auth.CurrentUser;import java.util.*;import org.springframework.security.core.Authentication;import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/activities")public class ActivityController{private final ActivityRepository repo;public ActivityController(ActivityRepository r){repo=r;}@GetMapping List<ActivityLog> list(Authentication a){return repo.findTop20ByUserIdOrderByCreatedAtDesc(CurrentUser.id(a));}}
