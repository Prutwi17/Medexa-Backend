package com.medexa.review.controller;

import com.medexa.common.api.ApiResponse;
import com.medexa.config.OpenApiConfig;
import com.medexa.review.dto.ReviewDtos.CreateReviewRequest;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customer/reviews")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Customer Reviews", description = "Submit and view verified pharmacy order reviews")
public class CustomerReviewController {

    private final ReviewService reviewService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Submit a verified review for a delivered order")
    public ApiResponse<ReviewResponse> create(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @Valid @RequestBody CreateReviewRequest request) {
        return ApiResponse.ok(
                "Review submitted successfully.",
                reviewService.createReview(principal.getUserId(), request)
        );
    }

    @GetMapping
    @Operation(summary = "List reviews submitted by the authenticated customer")
    public ApiResponse<List<ReviewResponse>> list(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            Pageable pageable) {
        Page<ReviewResponse> page = reviewService.listCustomerReviews(principal.getUserId(), pageable);
        return ApiResponse.paged("Customer reviews fetched.", page);
    }
}
