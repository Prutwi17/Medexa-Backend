package com.medexa.review.dto;

import com.medexa.review.Review;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class ReviewDtos {

    private ReviewDtos() {
    }

    public record ReviewResponse(
            Long id,
            Long orderId,
            String orderNumber,
            Long customerId,
            String customerName,
            Long pharmacyId,
            String pharmacyName,
            int rating,
            String title,
            String comment,
            boolean verifiedPurchase,
            boolean approved,
            Long moderatedBy,
            Instant moderatedAt,
            Instant createdAt
    ) {
        public static ReviewResponse from(Review r) {
            return new ReviewResponse(
                    r.getId(),
                    r.getOrder().getId(),
                    r.getOrder().getOrderNumber(),
                    r.getCustomer().getId(),
                    r.getCustomer().getFullName(),
                    r.getPharmacy().getId(),
                    r.getPharmacy().getPharmacyName(),
                    r.getRating(),
                    r.getTitle(),
                    r.getComment(),
                    r.isVerifiedPurchase(),
                    r.isApproved(),
                    r.getModeratedBy(),
                    r.getModeratedAt(),
                    r.getCreatedAt()
            );
        }
    }

    public record CreateReviewRequest(
            @NotNull(message = "Order ID is required.")
            Long orderId,

            @NotNull(message = "Rating is required.")
            @Min(value = 1, message = "Rating must be at least 1.")
            @Max(value = 5, message = "Rating must be at most 5.")
            Integer rating,

            @Size(max = 150)
            String title,

            @Size(max = 2000)
            String comment
    ) {
    }

    public record ModerateReviewRequest(
            @NotNull(message = "Approval status is required.")
            Boolean approved
    ) {
    }

    public record PharmacyRatingResponse(
            Long pharmacyId,
            String pharmacyName,
            double averageRating,
            long totalReviews
    ) {
    }
}
