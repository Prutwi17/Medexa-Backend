package com.medexa.admin.dto;

import com.medexa.user.AccountStatus;
import com.medexa.user.AuthProvider;
import com.medexa.user.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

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

    public record AdminUserResponse(
            Long id,
            String fullName,
            String email,
            String phoneNumber,
            UserRole role,
            AccountStatus accountStatus,
            AuthProvider authProvider,
            boolean emailVerified,
            Instant lastLoginAt,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record AdminUserUpdateRequest(
            @NotBlank(message = "Full name is required.")
            @Size(min = 2, max = 150, message = "Full name must be between 2 and 150 characters.")
            String fullName,

            @NotBlank(message = "Email is required.")
            @Email(message = "Provide a valid email address.")
            @Size(max = 190)
            String email,

            @Size(max = 30, message = "Phone number must be at most 30 characters.")
            String phoneNumber,

            Boolean emailVerified,

            @Size(max = 500)
            String reason
    ) {
    }

    public record AdminUserStatusUpdateRequest(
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
