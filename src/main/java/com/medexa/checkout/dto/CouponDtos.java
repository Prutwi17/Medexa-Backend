package com.medexa.checkout.dto;

import com.medexa.checkout.Coupon;
import com.medexa.checkout.DiscountType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class CouponDtos {

    private CouponDtos() {
    }

    public record CouponResponse(
            Long id,
            String code,
            String description,
            DiscountType discountType,
            BigDecimal discountValue,
            BigDecimal minOrderAmount,
            BigDecimal maxDiscountAmount,
            Instant validFrom,
            Instant validUntil,
            Integer usageLimit,
            Integer usedCount,
            Integer maxUsesPerCustomer,
            boolean active,
            Instant createdAt
    ) {
        public static CouponResponse from(Coupon coupon) {
            return new CouponResponse(
                    coupon.getId(),
                    coupon.getCode(),
                    coupon.getDescription(),
                    coupon.getDiscountType(),
                    coupon.getDiscountValue(),
                    coupon.getMinOrderAmount(),
                    coupon.getMaxDiscountAmount(),
                    coupon.getValidFrom(),
                    coupon.getValidUntil(),
                    coupon.getUsageLimit(),
                    coupon.getUsedCount(),
                    coupon.getMaxUsesPerCustomer(),
                    coupon.isActive(),
                    coupon.getCreatedAt()
            );
        }
    }

    public record CreateCouponRequest(
            @NotBlank(message = "Coupon code is required.")
            @Size(max = 40)
            String code,

            @NotBlank(message = "Description is required.")
            @Size(max = 255)
            String description,

            @NotNull(message = "Discount type is required.")
            DiscountType discountType,

            @NotNull(message = "Discount value is required.")
            @DecimalMin(value = "0.01", message = "Discount value must be greater than zero.")
            BigDecimal discountValue,

            @DecimalMin(value = "0.00", message = "Minimum order amount cannot be negative.")
            BigDecimal minOrderAmount,

            @DecimalMin(value = "0.00", message = "Max discount amount cannot be negative.")
            BigDecimal maxDiscountAmount,

            @NotNull(message = "Valid-from timestamp is required.")
            Instant validFrom,

            @NotNull(message = "Valid-until timestamp is required.")
            Instant validUntil,

            @Min(1)
            Integer usageLimit,

            @Min(1)
            Integer maxUsesPerCustomer,

            Boolean active
    ) {
    }

    public record UpdateCouponRequest(
            @Size(max = 255)
            String description,

            DiscountType discountType,

            @DecimalMin(value = "0.01", message = "Discount value must be greater than zero.")
            BigDecimal discountValue,

            @DecimalMin(value = "0.00", message = "Minimum order amount cannot be negative.")
            BigDecimal minOrderAmount,

            @DecimalMin(value = "0.00", message = "Max discount amount cannot be negative.")
            BigDecimal maxDiscountAmount,

            Instant validFrom,

            Instant validUntil,

            @Min(1)
            Integer usageLimit,

            @Min(1)
            Integer maxUsesPerCustomer,

            Boolean active
    ) {
    }
}
