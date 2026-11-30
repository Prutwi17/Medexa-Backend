package com.medexa.review.service;

import com.medexa.common.audit.AuditService;
import com.medexa.common.exception.BusinessRuleException;
import com.medexa.common.exception.ConflictException;
import com.medexa.common.exception.ResourceNotFoundException;
import com.medexa.order.Order;
import com.medexa.order.OrderRepository;
import com.medexa.order.OrderStatus;
import com.medexa.pharmacy.Pharmacy;
import com.medexa.pharmacy.PharmacyRepository;
import com.medexa.review.Review;
import com.medexa.review.ReviewRepository;
import com.medexa.review.dto.ReviewDtos.CreateReviewRequest;
import com.medexa.review.dto.ReviewDtos.ModerateReviewRequest;
import com.medexa.review.dto.ReviewDtos.PharmacyRatingResponse;
import com.medexa.review.dto.ReviewDtos.ReviewResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final OrderRepository orderRepository;
    private final PharmacyRepository pharmacyRepository;
    private final AuditService auditService;

    @Transactional
    public ReviewResponse createReview(Long customerUserId, CreateReviewRequest request) {
        Order order = orderRepository.findByIdAndCustomerId(request.orderId(), customerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));

        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new BusinessRuleException("Reviews can only be submitted for delivered orders.");
        }
        if (reviewRepository.existsByOrderId(order.getId())) {
            throw new ConflictException("A review has already been submitted for this order.");
        }

        Review review = Review.builder()
                .order(order)
                .customer(order.getCustomer())
                .pharmacy(order.getPharmacy())
                .rating(request.rating())
                .title(trimToNull(request.title()))
                .comment(trimToNull(request.comment()))
                .verifiedPurchase(true)
                .approved(true)
                .build();

        Review saved = reviewRepository.save(review);

        auditService.log(
                customerUserId,
                "CUSTOMER",
                order.getCustomer().getFullName(),
                "REVIEW_CREATED",
                "REVIEW",
                saved.getId(),
                "Submitted " + saved.getRating() + "-star review for pharmacy "
                        + order.getPharmacy().getId() + " order " + order.getOrderNumber(),
                null
        );

        return ReviewResponse.from(saved);
    }

    @Transactional
    public ReviewResponse moderate(Long adminUserId, Long reviewId, ModerateReviewRequest request) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found."));

        boolean approved = Boolean.TRUE.equals(request.approved());
        review.setApproved(approved);
        review.setModeratedBy(adminUserId);
        review.setModeratedAt(Instant.now());

        Review saved = reviewRepository.save(review);

        auditService.log(
                adminUserId,
                "ADMIN",
                null,
                "REVIEW_MODERATED",
                "REVIEW",
                saved.getId(),
                "Review " + saved.getId() + " approved=" + approved,
                null
        );

        return ReviewResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<ReviewResponse> listCustomerReviews(Long customerUserId, Pageable pageable) {
        return reviewRepository.findByCustomerIdOrderByCreatedAtDesc(customerUserId, pageable)
                .map(ReviewResponse::from);
    }

    @Transactional(readOnly = true)
    public Page<ReviewResponse> listPublicPharmacyReviews(Long pharmacyId, Pageable pageable) {
        if (!pharmacyRepository.existsById(pharmacyId)) {
            throw new ResourceNotFoundException("Pharmacy not found.");
        }
        return reviewRepository.findByPharmacyIdAndApprovedTrueOrderByCreatedAtDesc(pharmacyId, pageable)
                .map(ReviewResponse::from);
    }

    @Transactional(readOnly = true)
    public PharmacyRatingResponse getPharmacyRating(Long pharmacyId) {
        Pharmacy pharmacy = pharmacyRepository.findById(pharmacyId)
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy not found."));
        Double avgRaw = reviewRepository.findAverageRatingByPharmacyId(pharmacyId);
        long total = reviewRepository.countByPharmacyIdAndApprovedTrue(pharmacyId);
        double avg = total == 0 || avgRaw == null
                ? 0.0
                : BigDecimal.valueOf(avgRaw).setScale(2, RoundingMode.HALF_UP).doubleValue();
        return new PharmacyRatingResponse(
                pharmacy.getId(),
                pharmacy.getPharmacyName(),
                avg,
                total
        );
    }

    @Transactional(readOnly = true)
    public Page<ReviewResponse> listAdminReviews(Long pharmacyId, Boolean approved, Pageable pageable) {
        return reviewRepository.findForAdmin(pharmacyId, approved, pageable)
                .map(ReviewResponse::from);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
