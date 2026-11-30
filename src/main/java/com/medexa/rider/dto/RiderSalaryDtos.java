package com.medexa.rider.dto;

import com.medexa.rider.RiderMonthlyStatement;
import com.medexa.rider.RiderSalaryConfig;
import com.medexa.rider.RiderStatementStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public final class RiderSalaryDtos {

    private RiderSalaryDtos() {
    }

    public record RiderSalaryConfigRequest(
            @NotNull(message = "Rider ID is required.")
            Long riderId,

            @NotNull(message = "Base monthly salary is required.")
            @DecimalMin(value = "0.00", message = "Base monthly salary cannot be negative.")
            BigDecimal baseMonthlySalary,

            @NotNull(message = "Per-delivery incentive is required.")
            @DecimalMin(value = "0.00", message = "Per-delivery incentive cannot be negative.")
            BigDecimal perDeliveryIncentive,

            LocalDate effectiveFrom
    ) {
    }

    public record RiderSalaryConfigResponse(
            Long id,
            Long riderId,
            String riderName,
            BigDecimal baseMonthlySalary,
            BigDecimal perDeliveryIncentive,
            LocalDate effectiveFrom,
            Long createdBy,
            Instant createdAt
    ) {
        public static RiderSalaryConfigResponse from(RiderSalaryConfig cfg) {
            return new RiderSalaryConfigResponse(
                    cfg.getId(),
                    cfg.getRider().getId(),
                    cfg.getRider().getUser().getFullName(),
                    cfg.getBaseMonthlySalary(),
                    cfg.getPerDeliveryIncentive(),
                    cfg.getEffectiveFrom(),
                    cfg.getCreatedBy(),
                    cfg.getCreatedAt()
            );
        }
    }

    public record GenerateRiderStatementRequest(
            @NotNull(message = "Rider ID is required.")
            Long riderId,

            @NotNull(message = "Statement year is required.")
            @Min(2020)
            @Max(2100)
            Integer year,

            @NotNull(message = "Statement month is required.")
            @Min(1)
            @Max(12)
            Integer month,

            @DecimalMin("0.00")
            BigDecimal bonusAmount,

            @DecimalMin("0.00")
            BigDecimal deductionsAmount,

            Boolean submitForApproval,

            @Size(max = 500)
            String notes
    ) {
    }

    public record ApproveRiderStatementRequest(
            @Size(max = 500)
            String notes
    ) {
    }

    public record MarkStatementPaidRequest(
            @NotBlank(message = "Payment reference is required.")
            @Size(max = 120)
            String paymentReference,

            @Size(max = 500)
            String notes
    ) {
    }

    public record RiderMonthlyStatementResponse(
            Long id,
            String statementReference,
            Long riderId,
            String riderName,
            Integer statementYear,
            Integer statementMonth,
            Integer totalDeliveries,
            BigDecimal baseSalary,
            BigDecimal deliveryEarnings,
            BigDecimal incentiveTotal,
            BigDecimal bonusAmount,
            BigDecimal deductionsAmount,
            BigDecimal netPayable,
            RiderStatementStatus status,
            Long approvedBy,
            Instant approvedAt,
            String paymentReference,
            Instant paidAt,
            String notes,
            Instant createdAt
    ) {
        public static RiderMonthlyStatementResponse from(RiderMonthlyStatement stmt) {
            return new RiderMonthlyStatementResponse(
                    stmt.getId(),
                    stmt.getStatementReference(),
                    stmt.getRider().getId(),
                    stmt.getRider().getUser().getFullName(),
                    stmt.getStatementYear(),
                    stmt.getStatementMonth(),
                    stmt.getTotalDeliveries(),
                    stmt.getBaseSalary(),
                    stmt.getDeliveryEarnings(),
                    stmt.getIncentiveTotal(),
                    stmt.getBonusAmount(),
                    stmt.getDeductionsAmount(),
                    stmt.getNetPayable(),
                    stmt.getStatus(),
                    stmt.getApprovedBy(),
                    stmt.getApprovedAt(),
                    stmt.getPaymentReference(),
                    stmt.getPaidAt(),
                    stmt.getNotes(),
                    stmt.getCreatedAt()
            );
        }
    }
}
