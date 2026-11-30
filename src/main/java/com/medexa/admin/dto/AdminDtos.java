package com.medexa.admin.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public final class AdminDtos {

    private AdminDtos() {
    }

    public record PharmacyVerificationRequest(
            @NotNull(message = "Approval decision is required.")
            Boolean approved,

            @Size(max = 500)
            String notes
    ) {
    }

    public record PharmacyStatusUpdateRequest(
            @NotNull(message = "Suspension flag is required.")
            Boolean suspended,

            @Size(max = 500)
            String reason
    ) {
    }

    public record DashboardStatsResponse(
            long totalUsers,
            long totalCustomers,
            long totalPharmacies,
            long approvedPharmacies,
            long pendingPharmacies,
            long suspendedPharmacies,
            long totalRiders,
            long approvedRiders,
            long pendingRiders,
            long totalMedicines,
            long approvedMedicines,
            long pendingMedicines,
            long lowStockMedicines,
            long totalPrescriptions,
            long pendingPrescriptions,
            long totalOrders,
            long placedOrders,
            long activeOrders,
            long deliveredOrders,
            long cancelledOrders,
            BigDecimal totalPaidOrderRevenue,
            BigDecimal totalPlatformCommission,
            long activeDeliveries,
            long completedDeliveries,
            long failedDeliveries,
            long capturedPaymentsCount,
            BigDecimal totalCapturedPaymentAmount,
            long pendingRefundsCount,
            long processedRefundsCount,
            long pendingPayoutsCount,
            long approvedPayoutsCount,
            BigDecimal pendingPayoutsAmount,
            BigDecimal paidPayoutsAmount,
            long pendingRiderStatementsCount,
            long approvedRiderStatementsCount
    ) {
    }
}
