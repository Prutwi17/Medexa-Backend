package com.medexa.review.controller;

import com.medexa.common.api.ApiResponse;
import com.medexa.review.dto.ReviewDtos.PharmacyRatingResponse;
import com.medexa.review.dto.ReviewDtos.ReviewResponse;
import com.medexa.review.service.ReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/pharmacies/{pharmacyId}/reviews")
@RequiredArgsConstructor
@Tag(name = "Public Pharmacy Reviews", description = "Publicly visible approved pharmacy ratings and reviews")
public class PublicReviewController {

    private final ReviewService reviewService;

    @GetMapping
    @Operation(summary = "List approved reviews for a pharmacy")
    public ApiResponse<List<ReviewResponse>> list(
            @PathVariable Long pharmacyId,
            Pageable pageable) {
        Page<ReviewResponse> page = reviewService.listPublicPharmacyReviews(pharmacyId, pageable);
        return ApiResponse.paged("Pharmacy reviews fetched.", page);
    }

    @GetMapping("/summary")
    @Operation(summary = "Get aggregate rating summary for a pharmacy")
    public ApiResponse<PharmacyRatingResponse> summary(@PathVariable Long pharmacyId) {
        return ApiResponse.ok(reviewService.getPharmacyRating(pharmacyId));
    }
}
