package com.medexa.review.controller;

import com.medexa.common.api.ApiResponse;
import com.medexa.config.OpenApiConfig;
import com.medexa.review.dto.ReviewDtos.ModerateReviewRequest;
import com.medexa.review.dto.ReviewDtos.ReviewResponse;
import com.medexa.review.service.ReviewService;
import com.medexa.security.MedexaUserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/reviews")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Admin Reviews", description = "Review moderation and oversight")
public class AdminReviewController {

    private final ReviewService reviewService;

    @GetMapping
    @Operation(summary = "List customer reviews for moderation")
    public ApiResponse<List<ReviewResponse>> list(
            @RequestParam(required = false) Long pharmacyId,
            @RequestParam(required = false) Boolean approved,
            Pageable pageable) {
        Page<ReviewResponse> page = reviewService.listAdminReviews(pharmacyId, approved, pageable);
        return ApiResponse.paged("Reviews fetched.", page);
    }

    @PutMapping("/{reviewId}/moderate")
    @Operation(summary = "Approve or hide a customer review")
    public ApiResponse<ReviewResponse> moderate(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long reviewId,
            @Valid @RequestBody ModerateReviewRequest request) {
        return ApiResponse.ok(
                "Review moderation saved.",
                reviewService.moderate(principal.getUserId(), reviewId, request)
        );
    }
}
