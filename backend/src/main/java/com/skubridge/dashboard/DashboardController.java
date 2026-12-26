package com.skubridge.dashboard;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class DashboardController {
    private final DashboardService service;

    DashboardController(DashboardService service) { this.service = service; }

    @GetMapping("/api/dashboard")
    DashboardService.Summary dashboard() { return service.summary(); }
}
