package com.medexa.payout.dto;

import com.medexa.payout.PayoutStatus;
import com.medexa.payout.PharmacyPayout;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class PayoutDtos {

    private PayoutDtos() {
    }

    public record PayoutResponse(
            Long id,
            String payoutReference,
            Long pharmacyId,
            String pharmacyName,
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal totalSales,
            BigDecimal platformCommission,
            BigDecimal refundAdjustments,
            BigDecimal netPayable,
            PayoutStatus status,
            Long approvedBy,
            Instant approvedAt,
            String paymentReference,
            String paymentMethod,
            Instant paidAt,
            String notes,
            Instant createdAt
    ) {
        public static PayoutResponse from(PharmacyPayout payout) {
            return new PayoutResponse(
                    payout.getId(),
                    payout.getPayoutReference(),
                    payout.getPharmacy().getId(),
                    payout.getPharmacy().getPharmacyName(),
                    payout.getPeriodStart(),
                    payout.getPeriodEnd(),
                    payout.getTotalSales(),
                    payout.getPlatformCommission(),
                    payout.getRefundAdjustments(),
                    payout.getNetPayable(),
                    payout.getStatus(),
                    payout.getApprovedBy(),
                    payout.getApprovedAt(),
                    payout.getPaymentReference(),
                    payout.getPaymentMethod(),
                    payout.getPaidAt(),
                    payout.getNotes(),
                    payout.getCreatedAt()
            );
        }
    }

    public record GeneratePayoutRequest(
            @NotNull(message = "Pharmacy ID is required.")
            Long pharmacyId,

            @NotNull(message = "Period start date is required.")
            LocalDate periodStart,

            @NotNull(message = "Period end date is required.")
            LocalDate periodEnd,

            @Size(max = 500)
            String notes
    ) {
    }

    public record ApprovePayoutRequest(
            @NotNull(message = "Approval decision is required.")
            Boolean approved,

            @Size(max = 500)
            String notes
    ) {
    }

    public record MarkPayoutPaidRequest(
            @NotBlank(message = "Payment reference is required.")
            @Size(max = 120)
            String paymentReference,

            @Size(max = 60)
            String paymentMethod,

            @Size(max = 500)
            String notes
    ) {
    }
}
