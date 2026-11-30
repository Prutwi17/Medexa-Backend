package com.medexa.payout.controller;

import com.medexa.common.api.ApiResponse;
import com.medexa.config.OpenApiConfig;
import com.medexa.payout.PayoutStatus;
import com.medexa.payout.dto.PayoutDtos.ApprovePayoutRequest;
import com.medexa.payout.dto.PayoutDtos.GeneratePayoutRequest;
import com.medexa.payout.dto.PayoutDtos.MarkPayoutPaidRequest;
import com.medexa.payout.dto.PayoutDtos.PayoutResponse;
import com.medexa.payout.service.PharmacyPayoutService;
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
@RequestMapping("/api/v1/admin/payouts")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Admin Pharmacy Payouts", description = "Generate, approve, and settle pharmacy payouts")
public class AdminPayoutController {

    private final PharmacyPayoutService payoutService;

    @GetMapping
    @Operation(summary = "List pharmacy payouts with optional pharmacy and status filters")
    public ApiResponse<List<PayoutResponse>> list(
            @RequestParam(required = false) Long pharmacyId,
            @RequestParam(required = false) PayoutStatus status,
            Pageable pageable) {
        Page<PayoutResponse> page = payoutService.listForAdmin(pharmacyId, status, pageable);
        return ApiResponse.paged("Pharmacy payouts fetched.", page);
    }

    @GetMapping("/{payoutId}")
    @Operation(summary = "Get pharmacy payout details")
    public ApiResponse<PayoutResponse> getOne(@PathVariable Long payoutId) {
        return ApiResponse.ok(payoutService.getForAdmin(payoutId));
    }

    @PostMapping("/generate")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Generate a payout statement from DELIVERED + PAID orders for a period")
    public ApiResponse<PayoutResponse> generate(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @Valid @RequestBody GeneratePayoutRequest request) {
        return ApiResponse.ok(
                "Pharmacy payout generated.",
                payoutService.generatePayout(principal.getUserId(), request)
        );
    }

    @PostMapping("/{payoutId}/approve")
    @Operation(summary = "Approve or reject a pending pharmacy payout")
    public ApiResponse<PayoutResponse> approve(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long payoutId,
            @Valid @RequestBody ApprovePayoutRequest request) {
        return ApiResponse.ok(
                "Pharmacy payout decision saved.",
                payoutService.approvePayout(principal.getUserId(), payoutId, request)
        );
    }

    @PostMapping("/{payoutId}/mark-paid")
    @Operation(summary = "Mark an approved pharmacy payout as paid with payment reference")
    public ApiResponse<PayoutResponse> markPaid(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long payoutId,
            @Valid @RequestBody MarkPayoutPaidRequest request) {
        return ApiResponse.ok(
                "Pharmacy payout marked as paid.",
                payoutService.markPaid(principal.getUserId(), payoutId, request)
        );
    }
}
