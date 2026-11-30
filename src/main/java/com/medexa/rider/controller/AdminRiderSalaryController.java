package com.medexa.rider.controller;

import com.medexa.common.api.ApiResponse;
import com.medexa.config.OpenApiConfig;
import com.medexa.rider.RiderStatementStatus;
import com.medexa.rider.dto.RiderSalaryDtos.ApproveRiderStatementRequest;
import com.medexa.rider.dto.RiderSalaryDtos.GenerateRiderStatementRequest;
import com.medexa.rider.dto.RiderSalaryDtos.MarkStatementPaidRequest;
import com.medexa.rider.dto.RiderSalaryDtos.RiderMonthlyStatementResponse;
import com.medexa.rider.dto.RiderSalaryDtos.RiderSalaryConfigRequest;
import com.medexa.rider.dto.RiderSalaryDtos.RiderSalaryConfigResponse;
import com.medexa.rider.service.RiderSalaryService;
import com.medexa.security.MedexaUserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/riders/salary")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Admin Rider Salary", description = "Configure rider compensation and manage monthly salary statements")
public class AdminRiderSalaryController {

    private final RiderSalaryService riderSalaryService;

    @PostMapping("/configs")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create or update effective salary configuration for a rider")
    public ApiResponse<RiderSalaryConfigResponse> configureSalary(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @Valid @RequestBody RiderSalaryConfigRequest request) {
        return ApiResponse.ok(
                "Rider salary configuration saved.",
                riderSalaryService.configureSalary(principal.getUserId(), request)
        );
    }

    @GetMapping("/configs/{riderId}")
    @Operation(summary = "List salary configuration history for a rider")
    public ApiResponse<List<RiderSalaryConfigResponse>> listConfigs(@PathVariable Long riderId) {
        return ApiResponse.ok(riderSalaryService.listConfigsForRider(riderId));
    }

    @GetMapping("/statements")
    @Operation(summary = "List monthly rider salary statements")
    public ApiResponse<List<RiderMonthlyStatementResponse>> listStatements(
            @RequestParam(required = false) Long riderId,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) RiderStatementStatus status,
            Pageable pageable) {
        Page<RiderMonthlyStatementResponse> page = riderSalaryService.listForAdmin(
                riderId, year, month, status, pageable);
        return ApiResponse.paged("Rider monthly statements fetched.", page);
    }

    @GetMapping("/statements/{statementId}")
    @Operation(summary = "Get monthly salary statement details")
    public ApiResponse<RiderMonthlyStatementResponse> getStatement(@PathVariable Long statementId) {
        return ApiResponse.ok(riderSalaryService.getForAdmin(statementId));
    }

    @PostMapping("/statements/generate")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Generate a rider monthly salary statement from deliveries and salary config")
    public ApiResponse<RiderMonthlyStatementResponse> generateStatement(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @Valid @RequestBody GenerateRiderStatementRequest request) {
        return ApiResponse.ok(
                "Rider monthly statement generated.",
                riderSalaryService.generateStatement(principal.getUserId(), request)
        );
    }

    @PostMapping("/statements/{statementId}/approve")
    @Operation(summary = "Approve a draft or pending-approval monthly salary statement")
    public ApiResponse<RiderMonthlyStatementResponse> approveStatement(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long statementId,
            @RequestBody(required = false) @Valid ApproveRiderStatementRequest request) {
        return ApiResponse.ok(
                "Rider monthly statement approved.",
                riderSalaryService.approve(principal.getUserId(), statementId, request)
        );
    }

    @PostMapping("/statements/{statementId}/mark-paid")
    @Operation(summary = "Mark an approved monthly salary statement as paid")
    public ApiResponse<RiderMonthlyStatementResponse> markPaid(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long statementId,
            @Valid @RequestBody MarkStatementPaidRequest request) {
        return ApiResponse.ok(
                "Rider monthly statement marked as paid.",
                riderSalaryService.markPaid(principal.getUserId(), statementId, request)
        );
    }
}
