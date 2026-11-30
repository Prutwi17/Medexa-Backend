package com.medexa.rider.controller;

import com.medexa.common.api.ApiResponse;
import com.medexa.config.OpenApiConfig;
import com.medexa.rider.dto.RiderSalaryDtos.RiderMonthlyStatementResponse;
import com.medexa.rider.dto.RiderSalaryDtos.RiderSalaryConfigResponse;
import com.medexa.rider.service.RiderSalaryService;
import com.medexa.security.MedexaUserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/rider/salary")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Rider Salary", description = "Authenticated rider's salary configuration and monthly statements")
public class RiderSalaryController {

    private final RiderSalaryService riderSalaryService;

    @GetMapping("/config")
    @Operation(summary = "Get active salary configuration for authenticated rider")
    public ApiResponse<RiderSalaryConfigResponse> getConfig(
            @AuthenticationPrincipal MedexaUserPrincipal principal) {
        return ApiResponse.ok(riderSalaryService.getOwnActiveConfig(principal.getUserId()));
    }

    @GetMapping("/statements")
    @Operation(summary = "List monthly salary statements for authenticated rider")
    public ApiResponse<List<RiderMonthlyStatementResponse>> listStatements(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            Pageable pageable) {
        Page<RiderMonthlyStatementResponse> page = riderSalaryService.listForRider(principal.getUserId(), pageable);
        return ApiResponse.paged("Monthly salary statements fetched.", page);
    }

    @GetMapping("/statements/{statementId}")
    @Operation(summary = "Get a specific monthly salary statement for authenticated rider")
    public ApiResponse<RiderMonthlyStatementResponse> getStatement(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long statementId) {
        return ApiResponse.ok(riderSalaryService.getForRider(principal.getUserId(), statementId));
    }
}
