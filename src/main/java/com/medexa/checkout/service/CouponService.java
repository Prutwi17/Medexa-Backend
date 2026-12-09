package com.medexa.checkout.service;

import com.medexa.checkout.CheckoutSession;
import com.medexa.checkout.Coupon;
import com.medexa.checkout.CouponRepository;
import com.medexa.checkout.CouponUsage;
import com.medexa.checkout.CouponUsageRepository;
import com.medexa.checkout.DiscountType;
import com.medexa.checkout.dto.CouponDtos.CouponResponse;
import com.medexa.checkout.dto.CouponDtos.CreateCouponRequest;
import com.medexa.checkout.dto.CouponDtos.UpdateCouponRequest;
import com.medexa.common.audit.AuditService;
import com.medexa.common.exception.BusinessRuleException;
import com.medexa.common.exception.ConflictException;
import com.medexa.common.exception.ResourceNotFoundException;
import com.medexa.user.User;
import com.medexa.user.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CouponService {

    private final CouponRepository couponRepository;
    private final CouponUsageRepository couponUsageRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public record CouponEvaluation(
            Coupon coupon,
            String appliedCode,
            BigDecimal discountAmount,
            String message
    ) {
    }

    @Transactional(readOnly = true)
    public CouponEvaluation evaluate(String rawCode, BigDecimal itemsSubtotal, boolean throwOnInvalid) {
        return evaluate(rawCode, itemsSubtotal, null, throwOnInvalid);
    }

    @Transactional(readOnly = true)
    public CouponEvaluation evaluate(
            String rawCode,
            BigDecimal itemsSubtotal,
            Long customerId,
            boolean throwOnInvalid) {
        if (rawCode == null || rawCode.isBlank()) {
            return new CouponEvaluation(null, null, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), null);
        }

        String code = rawCode.trim().toUpperCase(Locale.ROOT);
        Optional<Coupon> opt = couponRepository.findByCodeIgnoreCase(code);
        if (opt.isEmpty()) {
            return handleInvalid("Coupon code '" + code + "' was not found.", throwOnInvalid);
        }

        Coupon coupon = opt.get();
        Instant now = Instant.now();
        if (!coupon.isActive()) {
            return handleInvalid("Coupon '" + code + "' is currently inactive.", throwOnInvalid);
        }
        if (now.isBefore(coupon.getValidFrom()) || now.isAfter(coupon.getValidUntil())) {
            return handleInvalid("Coupon '" + code + "' is expired or not yet active.", throwOnInvalid);
        }
        if (coupon.getUsageLimit() != null && coupon.getUsedCount() >= coupon.getUsageLimit()) {
            return handleInvalid("Coupon '" + code + "' has reached its redemption limit.", throwOnInvalid);
        }
        if (customerId != null && coupon.getMaxUsesPerCustomer() != null) {
            long customerUses = couponUsageRepository.countByCouponIdAndCustomerId(coupon.getId(), customerId);
            if (customerUses >= coupon.getMaxUsesPerCustomer()) {
                return handleInvalid(
                        "You have already reached the usage limit for coupon '" + code + "'.",
                        throwOnInvalid
                );
            }
        }
        if (itemsSubtotal.compareTo(coupon.getMinOrderAmount()) < 0) {
            return handleInvalid(
                    "Minimum medicine subtotal of ₹" + coupon.getMinOrderAmount().toPlainString()
                            + " is required for coupon '" + code + "'.",
                    throwOnInvalid
            );
        }

        BigDecimal discount;
        if (coupon.getDiscountType() == DiscountType.PERCENTAGE) {
            discount = itemsSubtotal
                    .multiply(coupon.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        } else {
            discount = coupon.getDiscountValue().setScale(2, RoundingMode.HALF_UP);
        }

        if (coupon.getMaxDiscountAmount() != null && discount.compareTo(coupon.getMaxDiscountAmount()) > 0) {
            discount = coupon.getMaxDiscountAmount().setScale(2, RoundingMode.HALF_UP);
        }
        if (discount.compareTo(itemsSubtotal) > 0) {
            discount = itemsSubtotal.setScale(2, RoundingMode.HALF_UP);
        }

        return new CouponEvaluation(coupon, coupon.getCode(), discount, coupon.getDescription());
    }

    @Transactional
    public void incrementUsage(String code) {
        recordUsage(code, null, null, BigDecimal.ZERO);
    }

    @Transactional
    public void recordUsage(
            String code,
            Long customerId,
            CheckoutSession session,
            BigDecimal discountAmount) {
        if (code == null || code.isBlank()) {
            return;
        }
        couponRepository.findByCodeIgnoreCaseForUpdate(code.trim()).ifPresent(coupon -> {
            int used = coupon.getUsedCount() != null ? coupon.getUsedCount() : 0;
            if (coupon.getUsageLimit() != null && used >= coupon.getUsageLimit()) {
                throw new BusinessRuleException("Coupon '" + coupon.getCode() + "' has reached its redemption limit.");
            }
            if (customerId != null && coupon.getMaxUsesPerCustomer() != null) {
                long customerUses = couponUsageRepository.countByCouponIdAndCustomerId(coupon.getId(), customerId);
                if (customerUses >= coupon.getMaxUsesPerCustomer()) {
                    throw new BusinessRuleException(
                            "You have already reached the usage limit for coupon '" + coupon.getCode() + "'."
                    );
                }
            }
            coupon.setUsedCount(used + 1);
            Coupon savedCoupon = couponRepository.save(coupon);

            if (customerId != null) {
                User customer = userRepository.findById(customerId).orElse(null);
                if (customer != null) {
                    CouponUsage usage = CouponUsage.builder()
                            .coupon(savedCoupon)
                            .customer(customer)
                            .checkoutSession(session)
                            .discountAmount(
                                    discountAmount != null
                                            ? discountAmount.setScale(2, RoundingMode.HALF_UP)
                                            : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                            .usedAt(Instant.now())
                            .build();
                    couponUsageRepository.save(usage);
                }
            }
        });
    }

    @Transactional(readOnly = true)
    public Page<CouponResponse> listCoupons(Pageable pageable) {
        return couponRepository.findAllByOrderByCreatedAtDesc(pageable).map(CouponResponse::from);
    }

    @Transactional(readOnly = true)
    public CouponResponse getCoupon(Long couponId) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found."));
        return CouponResponse.from(coupon);
    }

    @Transactional
    public CouponResponse createCoupon(Long adminUserId, CreateCouponRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (couponRepository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Coupon code '" + code + "' already exists.");
        }
        validateCouponWindowAndDiscount(
                request.discountType(),
                request.discountValue(),
                request.validFrom(),
                request.validUntil()
        );

        Coupon coupon = Coupon.builder()
                .code(code)
                .description(request.description().trim())
                .discountType(request.discountType())
                .discountValue(request.discountValue().setScale(2, RoundingMode.HALF_UP))
                .minOrderAmount(
                        request.minOrderAmount() != null
                                ? request.minOrderAmount().setScale(2, RoundingMode.HALF_UP)
                                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                .maxDiscountAmount(
                        request.maxDiscountAmount() != null
                                ? request.maxDiscountAmount().setScale(2, RoundingMode.HALF_UP)
                                : null)
                .validFrom(request.validFrom())
                .validUntil(request.validUntil())
                .usageLimit(request.usageLimit())
                .usedCount(0)
                .maxUsesPerCustomer(request.maxUsesPerCustomer())
                .active(!Boolean.FALSE.equals(request.active()))
                .build();

        Coupon saved = couponRepository.save(coupon);

        auditService.log(
                adminUserId,
                "ADMIN",
                null,
                "COUPON_CREATED",
                "COUPON",
                saved.getId(),
                "Created coupon " + saved.getCode() + " type=" + saved.getDiscountType(),
                null
        );

        return CouponResponse.from(saved);
    }

    @Transactional
    public CouponResponse updateCoupon(Long adminUserId, Long couponId, UpdateCouponRequest request) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found."));

        if (request.description() != null && !request.description().isBlank()) {
            coupon.setDescription(request.description().trim());
        }
        DiscountType effectiveType = request.discountType() != null ? request.discountType() : coupon.getDiscountType();
        BigDecimal effectiveValue = request.discountValue() != null
                ? request.discountValue().setScale(2, RoundingMode.HALF_UP)
                : coupon.getDiscountValue();
        Instant effectiveFrom = request.validFrom() != null ? request.validFrom() : coupon.getValidFrom();
        Instant effectiveUntil = request.validUntil() != null ? request.validUntil() : coupon.getValidUntil();

        validateCouponWindowAndDiscount(effectiveType, effectiveValue, effectiveFrom, effectiveUntil);

        coupon.setDiscountType(effectiveType);
        coupon.setDiscountValue(effectiveValue);
        coupon.setValidFrom(effectiveFrom);
        coupon.setValidUntil(effectiveUntil);

        if (request.minOrderAmount() != null) {
            coupon.setMinOrderAmount(request.minOrderAmount().setScale(2, RoundingMode.HALF_UP));
        }
        if (request.maxDiscountAmount() != null) {
            coupon.setMaxDiscountAmount(request.maxDiscountAmount().setScale(2, RoundingMode.HALF_UP));
        }
        if (request.usageLimit() != null) {
            coupon.setUsageLimit(request.usageLimit());
        }
        if (request.maxUsesPerCustomer() != null) {
            coupon.setMaxUsesPerCustomer(request.maxUsesPerCustomer());
        }
        if (request.active() != null) {
            coupon.setActive(request.active());
        }

        Coupon saved = couponRepository.save(coupon);

        auditService.log(
                adminUserId,
                "ADMIN",
                null,
                "COUPON_UPDATED",
                "COUPON",
                saved.getId(),
                "Updated coupon " + saved.getCode() + " active=" + saved.isActive(),
                null
        );

        return CouponResponse.from(saved);
    }

    @Transactional
    public void deleteCoupon(Long adminUserId, Long couponId) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found."));
        String code = coupon.getCode();
        couponRepository.delete(coupon);

        auditService.log(
                adminUserId,
                "ADMIN",
                null,
                "COUPON_DELETED",
                "COUPON",
                couponId,
                "Deleted coupon " + code,
                null
        );
    }

    private void validateCouponWindowAndDiscount(
            DiscountType type,
            BigDecimal value,
            Instant validFrom,
            Instant validUntil) {
        if (!validUntil.isAfter(validFrom)) {
            throw new BusinessRuleException("Coupon validUntil must be after validFrom.");
        }
        if (type == DiscountType.PERCENTAGE && value.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BusinessRuleException("Percentage coupon discount cannot exceed 100%.");
        }
    }

    private CouponEvaluation handleInvalid(String reason, boolean throwOnInvalid) {
        if (throwOnInvalid) {
            throw new BusinessRuleException(reason);
        }
        return new CouponEvaluation(null, null, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), reason);
    }
}
