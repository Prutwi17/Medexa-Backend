package com.medexa.admin.controller;

import com.medexa.admin.dto.AdminDtos.DashboardStatsResponse;
import com.medexa.admin.service.AdminDashboardService;
import com.medexa.common.api.ApiResponse;
import com.medexa.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Admin Dashboard", description = "Platform-wide operational and financial summary metrics")
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    @GetMapping("/stats")
    @Operation(summary = "Get aggregated platform statistics for admin dashboard")
    public ApiResponse<DashboardStatsResponse> getStats() {
        return ApiResponse.ok("Dashboard stats fetched.", adminDashboardService.getStats());
    }
}
