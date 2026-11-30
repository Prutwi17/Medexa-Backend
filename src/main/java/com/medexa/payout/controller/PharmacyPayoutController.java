package com.medexa.payout.controller;

import com.medexa.common.api.ApiResponse;
import com.medexa.config.OpenApiConfig;
import com.medexa.payout.PayoutStatus;
import com.medexa.payout.dto.PayoutDtos.PayoutResponse;
import com.medexa.payout.service.PharmacyPayoutService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/pharmacy/payouts")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Pharmacy Payouts", description = "Pharmacy settlement payout statements")
public class PharmacyPayoutController {

    private final PharmacyPayoutService payoutService;

    @GetMapping
    @Operation(summary = "List payouts for the authenticated pharmacy")
    public ApiResponse<List<PayoutResponse>> list(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @RequestParam(required = false) PayoutStatus status,
            Pageable pageable) {
        Page<PayoutResponse> page = payoutService.listForPharmacy(principal.getUserId(), status, pageable);
        return ApiResponse.paged("Pharmacy payouts fetched.", page);
    }

    @GetMapping("/{payoutId}")
    @Operation(summary = "Get payout detail for the authenticated pharmacy")
    public ApiResponse<PayoutResponse> getOne(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long payoutId) {
        return ApiResponse.ok(payoutService.getForPharmacy(principal.getUserId(), payoutId));
    }
}
