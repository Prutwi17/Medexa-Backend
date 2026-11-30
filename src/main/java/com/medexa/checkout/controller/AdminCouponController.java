package com.medexa.checkout.controller;

import com.medexa.checkout.dto.CouponDtos.CouponResponse;
import com.medexa.checkout.dto.CouponDtos.CreateCouponRequest;
import com.medexa.checkout.dto.CouponDtos.UpdateCouponRequest;
import com.medexa.checkout.service.CouponService;
import com.medexa.common.api.ApiResponse;
import com.medexa.config.OpenApiConfig;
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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/coupons")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Admin Coupons", description = "Create, update, list, and delete discount coupons")
public class AdminCouponController {

    private final CouponService couponService;

    @GetMapping
    @Operation(summary = "List all coupons paginated")
    public ApiResponse<List<CouponResponse>> list(Pageable pageable) {
        Page<CouponResponse> page = couponService.listCoupons(pageable);
        return ApiResponse.paged("Coupons fetched.", page);
    }

    @GetMapping("/{couponId}")
    @Operation(summary = "Get coupon details")
    public ApiResponse<CouponResponse> getOne(@PathVariable Long couponId) {
        return ApiResponse.ok(couponService.getCoupon(couponId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new discount coupon")
    public ApiResponse<CouponResponse> create(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @Valid @RequestBody CreateCouponRequest request) {
        return ApiResponse.ok(
                "Coupon created.",
                couponService.createCoupon(principal.getUserId(), request)
        );
    }

    @PutMapping("/{couponId}")
    @Operation(summary = "Update an existing coupon")
    public ApiResponse<CouponResponse> update(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long couponId,
            @Valid @RequestBody UpdateCouponRequest request) {
        return ApiResponse.ok(
                "Coupon updated.",
                couponService.updateCoupon(principal.getUserId(), couponId, request)
        );
    }

    @DeleteMapping("/{couponId}")
    @Operation(summary = "Delete a coupon")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long couponId) {
        couponService.deleteCoupon(principal.getUserId(), couponId);
        return ApiResponse.ok("Coupon deleted.", null);
    }
}
